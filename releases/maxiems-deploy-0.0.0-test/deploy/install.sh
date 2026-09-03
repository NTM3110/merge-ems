#!/usr/bin/env bash
# Install or update the release containing this script. Must be run as root.
set -euo pipefail

[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
release_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
metadata="$release_root/BUILD-METADATA"
[[ -f "$metadata" ]] || { echo "Not a MaxiEMS release: $release_root" >&2; exit 2; }
version=$(awk -F= '$1 == "version" { print $2; exit }' "$metadata")
[[ "$version" =~ ^[A-Za-z0-9][A-Za-z0-9._+-]*$ ]] || { echo 'Invalid release metadata.' >&2; exit 2; }

env_file=/etc/maxiems/maxiems.env
if [[ ! -f "$env_file" ]]; then
    install -D -m 0640 -o root -g root "$release_root/deploy/config-template/maxiems.env.example" "$env_file"
fi
# shellcheck disable=SC1090
source "$env_file"
: "${MAXIEMS_WEB_ROOT:=/var/www/html}"
: "${MAXIEMS_DATABASE_HOST:=localhost}"
: "${MAXIEMS_DATABASE_PORT:=5432}"
: "${MAXIEMS_DATABASE_NAME:=maxiems}"
: "${MAXIEMS_DATABASE_ROLE:=maxiems}"
: "${MAXIEMS_INITIALIZE_POSTGRES:=false}"
[[ "$MAXIEMS_WEB_ROOT" = /* ]] || { echo 'MAXIEMS_WEB_ROOT must be absolute.' >&2; exit 2; }

if ! id -u openems >/dev/null 2>&1; then
    useradd --system --home-dir /var/lib/maxiems --shell /usr/sbin/nologin --user-group openems
fi
chown root:openems "$env_file"
chmod 0640 "$env_file"
install -d -m 0750 -o root -g openems /etc/maxiems /etc/maxiems/config
install -d -m 0750 -o openems -g openems /var/lib/maxiems /var/log/maxiems
install -d -m 0755 -o root -g root /opt/maxiems/releases

target=/opt/maxiems/releases/$version
if [[ ! -d "$target" ]]; then
    install -d -m 0755 -o root -g root "$target"
    cp -a "$release_root/." "$target/"
    chown -R root:root "$target"
    chmod -R go-w "$target"
fi
ln -sfn "$target" /opt/maxiems/current

for helper in maxiems-netcfg maxiems-wifi maxiems-gpio; do
    install -m 0750 -o root -g openems "$target/helpers/$helper" "/usr/local/sbin/$helper"
done
install -m 0440 -o root -g root "$target/deploy/sudoers/maxiems" /etc/sudoers.d/maxiems
visudo -cf /etc/sudoers.d/maxiems >/dev/null
install -m 0644 -o root -g root "$target/deploy/systemd/maxiems-edge.service" /etc/systemd/system/maxiems-edge.service

install -d -m 0755 -o root -g root "$MAXIEMS_WEB_ROOT"
cp -a "$target/ui/." "$MAXIEMS_WEB_ROOT/"

if [[ "$MAXIEMS_INITIALIZE_POSTGRES" == true ]]; then
    command -v psql >/dev/null || { echo 'psql is required for PostgreSQL initialization.' >&2; exit 1; }
    runuser -u postgres -- psql -v ON_ERROR_STOP=1 -d postgres -v role="$MAXIEMS_DATABASE_ROLE" -v database="$MAXIEMS_DATABASE_NAME" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'role') WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = :'role') \gexec
SELECT format('CREATE DATABASE %I OWNER %I', :'database', :'role') WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = :'database') \gexec
SQL
fi

systemctl daemon-reload
systemctl enable --now maxiems-edge.service
for service in ${MAXIEMS_OPTIONAL_SERVICES:-}; do
    systemctl try-restart "$service" || true
done
echo "Installed MaxiEMS $version. Preserve and provision /etc/maxiems/config before relying on Edge."
