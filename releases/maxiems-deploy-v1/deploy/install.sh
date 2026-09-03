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
: "${MAXIEMS_INITIALIZE_POSTGRES:=true}"
: "${MAXIEMS_KIOSK_USER:=admin}"
: "${MAXIEMS_ENABLE_SWAY_KIOSK:=true}"
[[ "$MAXIEMS_WEB_ROOT" = /* ]] || { echo 'MAXIEMS_WEB_ROOT must be absolute.' >&2; exit 2; }
for setting in MAXIEMS_INITIALIZE_POSTGRES MAXIEMS_ENABLE_SWAY_KIOSK; do
	[[ ${!setting} == true || ${!setting} == false ]] || { echo "$setting must be true or false." >&2; exit 2; }
done

if [[ "$MAXIEMS_ENABLE_SWAY_KIOSK" == true ]]; then
	[[ "$MAXIEMS_KIOSK_USER" =~ ^[a-z_][a-z0-9_-]*\$?$ ]] || { echo 'MAXIEMS_KIOSK_USER is not a valid local user name.' >&2; exit 2; }
	id -u "$MAXIEMS_KIOSK_USER" >/dev/null 2>&1 || { echo "MAXIEMS_KIOSK_USER does not exist: $MAXIEMS_KIOSK_USER" >&2; exit 2; }
	kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
	kiosk_shell=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f7)
	[[ -n "$kiosk_home" && "$kiosk_home" = /* ]] || { echo "Unable to determine home directory for $MAXIEMS_KIOSK_USER." >&2; exit 2; }
	[[ "$kiosk_shell" == */bash ]] || { echo "MAXIEMS_KIOSK_USER must use Bash for tty1 Sway startup: $MAXIEMS_KIOSK_USER" >&2; exit 2; }
fi

remove_marker_block() {
	local file=$1 begin=$2 end=$3
	[[ -f "$file" ]] || return 0
	python3 - "$file" "$begin" "$end" <<'PY'
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
begin, end = sys.argv[2:]
lines = path.read_text(encoding="utf-8").splitlines(keepends=True)
result, inside = [], False
for line in lines:
    if line.rstrip("\n") == begin:
        inside = True
        continue
    if inside and line.rstrip("\n") == end:
        inside = False
        continue
    if not inside:
        result.append(line)
if inside:
    raise SystemExit(f"Unterminated MaxiEMS marker in {path}")
path.write_text("".join(result), encoding="utf-8")
PY
}

replace_marker_block() {
	local file=$1 begin=$2 end=$3 content=$4 owner=$5 group=$6
	install -d -m 0700 -o "$owner" -g "$group" "$(dirname "$file")"
	if [[ ! -e "$file" ]]; then
		install -m 0644 -o "$owner" -g "$group" /dev/null "$file"
		if [[ "$file" == "$kiosk_home/.bash_profile" ]]; then
			printf '%s\n' 'if [ -f "$HOME/.bash_login" ]; then . "$HOME/.bash_login"; elif [ -f "$HOME/.profile" ]; then . "$HOME/.profile"; fi' >> "$file"
		fi
	fi
	remove_marker_block "$file" "$begin" "$end"
	{
		[[ -s "$file" ]] && printf '\n'
		printf '%s\n%s\n%s\n' "$begin" "$content" "$end"
	} >> "$file"
	chown "$owner:$group" "$file"
}

remove_legacy_gdm_configuration() {
	local marker=/etc/maxiems/kiosk-gdm-backup backup
	[[ -f "$marker" ]] || return 0
	backup=$(<"$marker")
	if [[ -f "$backup" ]]; then
		cp -p "$backup" /etc/gdm3/custom.conf
		rm -f "$marker"
		echo 'Restored the GDM configuration that MaxiEMS saved before its retired kiosk setup.'
	else
		echo "MaxiEMS GDM backup is missing: $backup" >&2
	fi
}

install_sway_kiosk() {
	local kiosk_group bash_profile sway_config include_file startup_block
	kiosk_group=$(id -gn "$MAXIEMS_KIOSK_USER")
	bash_profile="$kiosk_home/.bash_profile"
	sway_config="$kiosk_home/.config/sway/config"
	include_file="$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf"

	command -v sway >/dev/null 2>&1 && command -v chromium >/dev/null 2>&1 || {
		apt-get update
		apt-get install -y sway chromium
	}
	install -d -m 0700 -o "$MAXIEMS_KIOSK_USER" -g "$kiosk_group" "$(dirname "$include_file")"
	install -m 0644 -o "$MAXIEMS_KIOSK_USER" -g "$kiosk_group" "$target/deploy/kiosk/maxiems-sway-kiosk.conf" "$include_file"

	startup_block=$'if [ -z "${WAYLAND_DISPLAY:-}" ] && [ "$(tty 2>/dev/null)" = /dev/tty1 ]; then\n\tsetterm -blank 0 -powerdown 0 -powersave off </dev/tty1 || true\n\texec sway\nfi'
	replace_marker_block "$bash_profile" '# >>> MaxiEMS Sway kiosk >>>' '# <<< MaxiEMS Sway kiosk <<<' "$startup_block" "$MAXIEMS_KIOSK_USER" "$kiosk_group"
	if [[ ! -f "$sway_config" ]]; then
		install -d -m 0700 -o "$MAXIEMS_KIOSK_USER" -g "$kiosk_group" "$(dirname "$sway_config")"
		printf 'include /etc/sway/config\n' > "$sway_config"
		chown "$MAXIEMS_KIOSK_USER:$kiosk_group" "$sway_config"
		chmod 0644 "$sway_config"
	fi
	replace_marker_block "$sway_config" '# >>> MaxiEMS Sway kiosk >>>' '# <<< MaxiEMS Sway kiosk <<<' 'include ~/.config/sway/config.d/maxiems-kiosk.conf' "$MAXIEMS_KIOSK_USER" "$kiosk_group"

	install -d -m 0755 -o root -g root /etc/systemd/system/getty@tty1.service.d /etc/systemd/logind.conf.d
	cat > /etc/systemd/system/getty@tty1.service.d/90-maxiems-autologin.conf <<EOF
# Managed by MaxiEMS. Removed by deploy/uninstall.sh.
[Service]
ExecStart=
ExecStart=-/sbin/agetty --autologin $MAXIEMS_KIOSK_USER --noclear %I \$TERM
Type=idle
EOF
	cat > /etc/systemd/logind.conf.d/90-maxiems-kiosk.conf <<'EOF'
# Managed by MaxiEMS. Keep tty1 and the Sway output available for the kiosk.
[Login]
IdleAction=ignore
HandleLidSwitch=ignore
HandleLidSwitchDocked=ignore
EOF
}

remove_sway_kiosk_assets() {
	local kiosk_group bash_profile sway_config
	rm -f /etc/systemd/system/getty@tty1.service.d/90-maxiems-autologin.conf /etc/systemd/logind.conf.d/90-maxiems-kiosk.conf
	id -u "$MAXIEMS_KIOSK_USER" >/dev/null 2>&1 || return 0
	kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
	[[ -n "$kiosk_home" && "$kiosk_home" = /* ]] || return 0
	kiosk_group=$(id -gn "$MAXIEMS_KIOSK_USER")
	bash_profile="$kiosk_home/.bash_profile"
	sway_config="$kiosk_home/.config/sway/config"
	remove_marker_block "$bash_profile" '# >>> MaxiEMS Sway kiosk >>>' '# <<< MaxiEMS Sway kiosk <<<'
	remove_marker_block "$sway_config" '# >>> MaxiEMS Sway kiosk >>>' '# <<< MaxiEMS Sway kiosk <<<'
	rm -f "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf"
	chown "$MAXIEMS_KIOSK_USER:$kiosk_group" "$bash_profile" "$sway_config" 2>/dev/null || true
}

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

remove_legacy_gdm_configuration
if [[ "$MAXIEMS_ENABLE_SWAY_KIOSK" == true ]]; then
	install_sway_kiosk
else
	remove_sway_kiosk_assets
fi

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
if [[ "$MAXIEMS_ENABLE_SWAY_KIOSK" == true ]]; then
	systemctl reload systemd-logind.service || true
	systemctl restart getty@tty1.service
else
	systemctl reload systemd-logind.service || true
	systemctl try-restart getty@tty1.service || true
fi
systemctl enable --now maxiems-edge.service
for service in ${MAXIEMS_OPTIONAL_SERVICES:-}; do
	systemctl try-restart "$service" || true
done
echo "Installed MaxiEMS $version. Preserve and provision /etc/maxiems/config before relying on Edge. GPIO alarms remain non-functional."
