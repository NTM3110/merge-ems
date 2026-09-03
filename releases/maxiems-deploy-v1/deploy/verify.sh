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
	: "${MAXIEMS_ENABLE_SWAY_KIOSK:=false}"
	if [[ "$MAXIEMS_ENABLE_SWAY_KIOSK" == true ]]; then
		kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
		[[ -n "$kiosk_home" ]] && command -v sway >/dev/null 2>&1 && command -v chromium >/dev/null 2>&1 && [[ -f "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf" ]] || { echo 'Sway kiosk assets are missing.' >&2; exit 1; }
		grep -Fqx 'include ~/.config/sway/config.d/maxiems-kiosk.conf' "$kiosk_home/.config/sway/config" || { echo 'Sway kiosk include is missing.' >&2; exit 1; }
		grep -Fqx '# >>> MaxiEMS Sway kiosk >>>' "$kiosk_home/.bash_profile" || { echo 'tty1 Sway startup marker is missing.' >&2; exit 1; }
		[[ -f /etc/systemd/system/getty@tty1.service.d/90-maxiems-autologin.conf && -f /etc/systemd/logind.conf.d/90-maxiems-kiosk.conf ]] || { echo 'Sway kiosk system configuration is missing.' >&2; exit 1; }
		systemd-analyze verify maxiems-edge.service getty@tty1.service
		systemd-analyze cat-config systemd/logind.conf >/dev/null
	fi
fi
echo 'MaxiEMS release integrity and Edge service checks passed.'
