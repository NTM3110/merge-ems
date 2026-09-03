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
	: "${MAXIEMS_KIOSK_USER:=admin}"
	: "${MAXIEMS_ENABLE_CHROMIUM_KIOSK:=false}"
	: "${MAXIEMS_ENABLE_TOUCH_WAKE:=false}"
	if [[ "$MAXIEMS_ENABLE_CHROMIUM_KIOSK" == true ]]; then
		kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
		[[ -x /usr/bin/chromium && -f "$kiosk_home/.config/autostart/maxiems-chromium.desktop" ]] || { echo 'Chromium kiosk autostart is missing.' >&2; exit 1; }
	fi
	if [[ "$MAXIEMS_ENABLE_TOUCH_WAKE" == true ]]; then
		kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
		[[ -x "$kiosk_home/.local/bin/maxiems-touch-wake.py" && -f "$kiosk_home/.config/systemd/user/maxiems-touch-wake.service" ]] || { echo 'Touch wake assets are missing.' >&2; exit 1; }
	fi
fi
echo 'MaxiEMS release integrity and Edge service checks passed.'
