#!/usr/bin/env bash
set -euo pipefail
release_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
(cd "$release_root" && sha256sum -c SHA256SUMS)
[[ -L /opt/maxiems/current ]] || { echo 'Missing /opt/maxiems/current.' >&2; exit 1; }
[[ -x /usr/local/sbin/maxiems-netcfg ]] || { echo 'Missing maxiems-netcfg helper.' >&2; exit 1; }
systemctl is-enabled --quiet maxiems-edge.service
systemctl is-active --quiet maxiems-edge.service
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
	[[ ! -e /etc/nginx/sites-enabled/default && ! -L /etc/nginx/sites-enabled/default ]] || { echo 'The distro default Nginx site is still enabled.' >&2; exit 1; }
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
		if grep -Eq -- '--(remote-debugging|remote-allow-origins|enable-logging|vmodule)' "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf"; then
			echo 'Chromium debugging flags must not be enabled.' >&2
			exit 1
		fi
		[[ -f /etc/systemd/system/getty@tty1.service.d/90-maxiems-autologin.conf && -f /etc/systemd/logind.conf.d/90-maxiems-kiosk.conf ]] || { echo 'Sway kiosk system configuration is missing.' >&2; exit 1; }
		systemd-analyze verify maxiems-edge.service getty@tty1.service
		systemd-analyze cat-config systemd/logind.conf >/dev/null
	fi
fi
echo 'MaxiEMS release integrity and Edge service checks passed.'
