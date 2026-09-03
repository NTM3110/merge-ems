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
: "${MAXIEMS_KIOSK_USER:=admin}"
: "${MAXIEMS_ENABLE_GDM_AUTOLOGIN:=false}"
: "${MAXIEMS_ENABLE_CHROMIUM_KIOSK:=false}"
: "${MAXIEMS_ENABLE_GNOME_POWER_SETTINGS:=false}"
: "${MAXIEMS_ENABLE_TOUCH_WAKE:=false}"
[[ "$MAXIEMS_WEB_ROOT" = /* ]] || { echo 'MAXIEMS_WEB_ROOT must be absolute.' >&2; exit 2; }

for setting in MAXIEMS_INITIALIZE_POSTGRES MAXIEMS_ENABLE_GDM_AUTOLOGIN MAXIEMS_ENABLE_CHROMIUM_KIOSK MAXIEMS_ENABLE_GNOME_POWER_SETTINGS MAXIEMS_ENABLE_TOUCH_WAKE; do
	[[ ${!setting} == true || ${!setting} == false ]] || { echo "$setting must be true or false." >&2; exit 2; }
done

kiosk_enabled=false
for setting in MAXIEMS_ENABLE_GDM_AUTOLOGIN MAXIEMS_ENABLE_CHROMIUM_KIOSK MAXIEMS_ENABLE_GNOME_POWER_SETTINGS MAXIEMS_ENABLE_TOUCH_WAKE; do
	[[ ${!setting} == true ]] && kiosk_enabled=true
done
if [[ "$kiosk_enabled" == true ]]; then
	id -u "$MAXIEMS_KIOSK_USER" >/dev/null 2>&1 || { echo "MAXIEMS_KIOSK_USER does not exist: $MAXIEMS_KIOSK_USER" >&2; exit 2; }
	kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
	[[ -n "$kiosk_home" && "$kiosk_home" = /* ]] || { echo "Unable to determine home directory for $MAXIEMS_KIOSK_USER." >&2; exit 2; }
fi

update_gdm_autologin() {
	local gdm_config=/etc/gdm3/custom.conf backup
	install -d -m 0755 -o root -g root /etc/gdm3
	[[ -f "$gdm_config" ]] || install -m 0644 -o root -g root /dev/null "$gdm_config"
	backup="${gdm_config}.maxiems.$(date -u +%Y%m%dT%H%M%SZ).$$.bak"
	cp -p "$gdm_config" "$backup"
	python3 - "$gdm_config" "$MAXIEMS_KIOSK_USER" <<'PY'
import re
import sys

path, user = sys.argv[1:]
lines = open(path, encoding="utf-8").read().splitlines(keepends=True)
daemon_start = next((i for i, line in enumerate(lines) if line.strip().lower() == "[daemon]"), None)
if daemon_start is None:
    lines.extend(["\n", "[daemon]\n"])
    daemon_start = len(lines) - 1
daemon_end = next((i for i in range(daemon_start + 1, len(lines)) if re.match(r"\s*\[.*\]\s*$", lines[i])), len(lines))
values = {"AutomaticLoginEnable": "True", "AutomaticLogin": user}
seen = set()
for i in range(daemon_start + 1, daemon_end):
    match = re.match(r"\s*#?\s*(AutomaticLoginEnable|AutomaticLogin)\s*=.*", lines[i], re.I)
    if match:
        key = next(key for key in values if key.lower() == match.group(1).lower())
        lines[i] = f"{key}={values[key]}\n"
        seen.add(key)
for key, value in values.items():
    if key not in seen:
        lines.insert(daemon_end, f"{key}={value}\n")
        daemon_end += 1
with open(path, "w", encoding="utf-8") as output:
    output.writelines(lines)
PY
	echo "Configured GDM automatic login for $MAXIEMS_KIOSK_USER; saved $backup."
}

run_kiosk_gsettings() {
	local schema=$1 key=$2 value=$3
	runuser -u "$MAXIEMS_KIOSK_USER" -- env HOME="$kiosk_home" XDG_CONFIG_HOME="$kiosk_home/.config" \
		dbus-run-session gsettings set "$schema" "$key" "$value"
}

install_kiosk_assets() {
	install -d -m 0700 -o "$MAXIEMS_KIOSK_USER" -g "$(id -gn "$MAXIEMS_KIOSK_USER")" "$kiosk_home/.config/autostart" "$kiosk_home/.config/systemd/user" "$kiosk_home/.local/bin"
	if [[ "$MAXIEMS_ENABLE_CHROMIUM_KIOSK" == true ]]; then
		command -v chromium >/dev/null 2>&1 || { apt-get update; apt-get install -y chromium; }
		install -m 0644 -o "$MAXIEMS_KIOSK_USER" -g "$(id -gn "$MAXIEMS_KIOSK_USER")" "$target/deploy/kiosk/maxiems-chromium.desktop" "$kiosk_home/.config/autostart/maxiems-chromium.desktop"
	fi
	if [[ "$MAXIEMS_ENABLE_GNOME_POWER_SETTINGS" == true ]]; then
		command -v gsettings >/dev/null 2>&1 || { echo 'gsettings is required for GNOME kiosk power settings.' >&2; exit 1; }
		run_kiosk_gsettings org.gnome.settings-daemon.plugins.power sleep-inactive-ac-type "'nothing'"
		run_kiosk_gsettings org.gnome.desktop.screensaver lock-enabled false
		run_kiosk_gsettings org.gnome.desktop.screensaver ubuntu-lock-on-suspend false
		run_kiosk_gsettings org.gnome.desktop.session idle-delay 0
	fi
	if [[ "$MAXIEMS_ENABLE_TOUCH_WAKE" == true ]]; then
		dpkg-query -W -f='${Status}' python3-evdev 2>/dev/null | grep -qx 'install ok installed' || { apt-get update; apt-get install -y python3-evdev; }
		usermod -a -G input "$MAXIEMS_KIOSK_USER"
		install -m 0755 -o "$MAXIEMS_KIOSK_USER" -g "$(id -gn "$MAXIEMS_KIOSK_USER")" "$target/deploy/kiosk/maxiems-touch-wake.py" "$kiosk_home/.local/bin/maxiems-touch-wake.py"
		install -m 0644 -o "$MAXIEMS_KIOSK_USER" -g "$(id -gn "$MAXIEMS_KIOSK_USER")" "$target/deploy/kiosk/maxiems-touch-wake.service" "$kiosk_home/.config/systemd/user/maxiems-touch-wake.service"
		install -d -m 0700 -o "$MAXIEMS_KIOSK_USER" -g "$(id -gn "$MAXIEMS_KIOSK_USER")" "$kiosk_home/.config/systemd/user/graphical-session.target.wants"
		ln -sfn ../maxiems-touch-wake.service "$kiosk_home/.config/systemd/user/graphical-session.target.wants/maxiems-touch-wake.service"
	fi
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

if [[ "$MAXIEMS_ENABLE_GDM_AUTOLOGIN" == true ]]; then
	update_gdm_autologin
fi
if [[ "$kiosk_enabled" == true ]]; then
	install_kiosk_assets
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
systemctl enable --now maxiems-edge.service
for service in ${MAXIEMS_OPTIONAL_SERVICES:-}; do
    systemctl try-restart "$service" || true
done
echo "Installed MaxiEMS $version. Preserve and provision /etc/maxiems/config before relying on Edge. GPIO alarms remain non-functional."
