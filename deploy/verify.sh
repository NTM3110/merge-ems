#!/usr/bin/env bash
set -euo pipefail
release_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
(cd "$release_root" && sha256sum -c SHA256SUMS)
[[ -f "$release_root/deploy/run-migrations.sh" ]] || { echo 'Packaged ConfigAdmin migration runner is missing.' >&2; exit 1; }
[[ -x "$release_root/helpers/wvkbd-mobintl" ]] || { echo 'Packaged AArch64 keyboard binary is missing.' >&2; exit 1; }
bash -n "$release_root/deploy/run-migrations.sh"
bash -n "$release_root/deploy/install.sh"
bash -n "$release_root/deploy/lib/deploy-release.sh"
bash -n "$release_root/deploy/upgrade.sh"
bash -n "$release_root/deploy/uninstall.sh"
bash "$release_root/deploy/tests/test-appliance-bootstrap.sh"
bash "$release_root/deploy/tests/test-keyboard-deployment.sh"
bash "$release_root/deploy/run-migrations.sh" --validate-only
python3 - "$release_root/deploy/config-seed" <<'PY'
import pathlib
import re
import sys

seed = pathlib.Path(sys.argv[1])
bridges = list((seed / "Bridge/Modbus/Serial").glob("*.config"))
expected = {"modbus0": "/dev/ttyS1", "modbus1": "/dev/ttyS7", "modbus2": "/dev/ttyS9"}
actual = {}
for path in bridges:
    text = path.read_text(encoding="utf-8")
    component_id = re.search(r'^id="([^"]+)"$', text, re.MULTILINE)
    port = re.search(r'^portName="([^"]+)"$', text, re.MULTILINE)
    if component_id and port:
        actual[component_id.group(1)] = port.group(1)
if len(bridges) != 3 or actual != expected:
    raise SystemExit(f"Unexpected serial bridge seed: {actual}")
if (seed / "BMS").exists() or (seed / "Controller").exists():
    raise SystemExit("Deployment seed contains forbidden BMS string/controller configuration.")
network = (seed / "io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config").read_text(encoding="utf-8")
for setting in ('wan0Interface="eth1"', 'wan1Interface="eth0"'):
    if setting not in network:
        raise SystemExit(f"Missing dual WAN seed setting: {setting}")
PY
[[ -L /opt/maxiems/current ]] || { echo 'Missing /opt/maxiems/current.' >&2; exit 1; }
[[ -x /usr/local/sbin/maxiems-netcfg ]] || { echo 'Missing maxiems-netcfg helper.' >&2; exit 1; }
[[ -x /usr/local/sbin/maxiems-wifi ]] || { echo 'Missing maxiems-wifi helper.' >&2; exit 1; }
[[ -x /usr/local/sbin/maxiems-gpio ]] || { echo 'Missing maxiems-gpio helper.' >&2; exit 1; }
[[ -x /usr/local/sbin/maxiems-keyboard && -x /opt/maxiems/current/helpers/wvkbd-mobintl ]] || { echo 'Missing virtual keyboard assets.' >&2; exit 1; }
[[ -x /usr/local/sbin/openems-update-modem-ppp ]] || { echo 'Missing optional PPP configuration helper.' >&2; exit 1; }
[[ -f /etc/maxiems/config/Modem/4G/Manager/modem4g0.config ]] || { echo 'Missing modem4g0 ConfigAdmin record.' >&2; exit 1; }
for dynamic_config_dir in /etc/maxiems/config/BMS/Huasu/TA /etc/maxiems/config/BMS/Huasu/TC /etc/maxiems/config/Controller/BmsHuasuTc/BulkCreator; do
	[[ -d "$dynamic_config_dir" && -w "$dynamic_config_dir" ]] || { echo "Missing writable ConfigAdmin directory: $dynamic_config_dir" >&2; exit 1; }
done
visudo -cf /etc/sudoers.d/maxiems >/dev/null
[[ $(stat -c '%U:%G:%a' /etc/sudoers.d/maxiems) == root:root:440 ]] || {
	echo 'MaxiEMS sudoers file must be root:root mode 0440.' >&2
	exit 1
}
verify_sudo_command() {
	sudo -l -U openems -- "$@" >/dev/null || {
		printf 'Missing sudo privilege for:' >&2
		printf ' %q' "$@" >&2
		printf '\n' >&2
		exit 1
	}
}
verify_sudo_command /usr/local/sbin/maxiems-netcfg eth1 dhcp
verify_sudo_command /usr/local/sbin/maxiems-wifi status
verify_sudo_command /usr/local/sbin/maxiems-wifi scan
verify_sudo_command /usr/local/sbin/maxiems-wifi connect 'verification ssid' 00:00:00:00:00:00
verify_sudo_command /usr/local/sbin/maxiems-gpio status
verify_sudo_command /usr/local/sbin/maxiems-gpio save
verify_sudo_command /usr/local/sbin/maxiems-keyboard normal
verify_sudo_command /usr/local/sbin/openems-update-modem-ppp
verify_sudo_command /usr/bin/systemctl reboot --no-block
if sudo -l -U openems -- /usr/bin/systemctl status >/dev/null 2>&1; then
	echo 'Sudoers must not grant generic systemctl access.' >&2
	exit 1
fi
systemctl is-enabled --quiet maxiems-edge.service
env_file=/etc/maxiems/maxiems.env
if [[ -f "$env_file" ]]; then
	# shellcheck disable=SC1090
	source "$env_file"
	: "${MAXIEMS_WEB_ROOT:=/var/www/html}"
	: "${MAXIEMS_KIOSK_USER:=admin}"
	: "${MAXIEMS_ENABLE_SWAY_KIOSK:=false}"
	[[ -f /etc/nginx/sites-available/maxiems && -L /etc/nginx/sites-enabled/maxiems ]] || { echo 'MaxiEMS Nginx site is missing.' >&2; exit 1; }
	python3 - "$MAXIEMS_WEB_ROOT" /etc/nginx/sites-available/maxiems <<'PY'
import pathlib
import sys

web_root, config_path = sys.argv[1:]
escaped_root = web_root.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")
lines = pathlib.Path(config_path).read_text(encoding="utf-8").splitlines()
if f'\troot "{escaped_root}";' not in lines:
    raise SystemExit("MaxiEMS Nginx web root does not match MAXIEMS_WEB_ROOT.")
if "\t\ttry_files $uri $uri/ /index.html;" not in lines:
    raise SystemExit("MaxiEMS Nginx SPA fallback is missing.")
PY
	grep -Eq '^[[:space:]]*server_name[[:space:]]+localhost[[:space:]]+' /etc/nginx/sites-available/maxiems || { echo 'MaxiEMS Nginx host matching is missing.' >&2; exit 1; }
	if grep -Eq '^[[:space:]]*listen.*default_server' /etc/nginx/sites-available/maxiems; then
		echo 'MaxiEMS Nginx site must not declare default_server.' >&2
		exit 1
	fi
	if [[ -f /etc/maxiems/nginx-default-site-link ]]; then
		[[ -s /etc/maxiems/nginx-default-site-link ]] || { echo 'Saved Nginx default-site link is empty.' >&2; exit 1; }
	fi
	nginx -t
	if [[ "$MAXIEMS_ENABLE_SWAY_KIOSK" == true ]]; then
		kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
		[[ -n "$kiosk_home" ]] && command -v sway >/dev/null 2>&1 && command -v chromium >/dev/null 2>&1 && [[ -f "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf" ]] || { echo 'Sway kiosk assets are missing.' >&2; exit 1; }
		grep -Fqx 'include ~/.config/sway/config.d/maxiems-kiosk.conf' "$kiosk_home/.config/sway/config" || { echo 'Sway kiosk include is missing.' >&2; exit 1; }
		grep -Fqx '# >>> MaxiEMS Sway kiosk >>>' "$kiosk_home/.bash_profile" || { echo 'tty1 Sway startup marker is missing.' >&2; exit 1; }
		grep -Fq -- '--password-store=basic' "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf" || { echo 'Chromium basic password store flag is missing.' >&2; exit 1; }
		grep -Fqx 'exec /opt/maxiems/current/helpers/maxiems-keyboard-controller' "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf" || { echo 'Sway keyboard controller is missing.' >&2; exit 1; }
		if grep -Eq -- '--(remote-debugging|remote-allow-origins|enable-logging|vmodule)' "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf"; then
			echo 'Chromium debugging flags must not be enabled.' >&2
			exit 1
		fi
		[[ -f /etc/systemd/system/getty@tty1.service.d/90-maxiems-autologin.conf && -f /etc/systemd/logind.conf.d/90-maxiems-kiosk.conf ]] || { echo 'Sway kiosk system configuration is missing.' >&2; exit 1; }
		systemd-analyze verify maxiems-edge.service getty@tty1.service
		systemd-analyze cat-config systemd/logind.conf >/dev/null
	fi
fi
[[ -s /var/lib/maxiems/deployment-complete ]] || { echo 'MaxiEMS deployment-complete marker is missing.' >&2; exit 1; }
echo 'MaxiEMS release integrity and Edge service checks passed.'
