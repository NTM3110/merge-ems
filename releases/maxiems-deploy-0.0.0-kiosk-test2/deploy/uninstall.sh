#!/usr/bin/env bash
# Remove service integration only. Configuration, database, runtime data, logs, UI,
# and versioned releases are deliberately retained for recovery.
set -euo pipefail
[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
env_file=/etc/maxiems/maxiems.env
MAXIEMS_KIOSK_USER=admin
if [[ -f "$env_file" ]]; then
	# shellcheck disable=SC1090
	source "$env_file"
fi
if id -u "$MAXIEMS_KIOSK_USER" >/dev/null 2>&1; then
	kiosk_home=$(getent passwd "$MAXIEMS_KIOSK_USER" | cut -d: -f6)
	rm -f "$kiosk_home/.config/autostart/maxiems-chromium.desktop"
	rm -f "$kiosk_home/.config/systemd/user/maxiems-touch-wake.service" "$kiosk_home/.config/systemd/user/graphical-session.target.wants/maxiems-touch-wake.service"
	rm -f "$kiosk_home/.local/bin/maxiems-touch-wake.py"
	if [[ -f /etc/gdm3/custom.conf ]]; then
		python3 - /etc/gdm3/custom.conf <<'PY'
import re
import sys
path = sys.argv[1]
lines = open(path, encoding="utf-8").read().splitlines(keepends=True)
in_daemon = False
for index, line in enumerate(lines):
    if re.match(r"\s*\[daemon\]\s*$", line, re.I):
        in_daemon = True
    elif re.match(r"\s*\[.*\]\s*$", line):
        in_daemon = False
    elif in_daemon and re.match(r"\s*(AutomaticLoginEnable|AutomaticLogin)\s*=", line, re.I):
        lines[index] = "# " + line if not line.lstrip().startswith("#") else line
with open(path, "w", encoding="utf-8") as output:
    output.writelines(lines)
PY
	fi
fi
systemctl disable --now maxiems-edge.service 2>/dev/null || true
rm -f /etc/systemd/system/maxiems-edge.service /etc/sudoers.d/maxiems
rm -f /usr/local/sbin/maxiems-netcfg /usr/local/sbin/maxiems-wifi /usr/local/sbin/maxiems-gpio
rm -f /opt/maxiems/current
systemctl daemon-reload
echo 'Removed MaxiEMS service integration and kiosk autostart/touch-wake assets; retained GDM timestamped backups, /etc/maxiems, /var/lib/maxiems, /var/log/maxiems, the web root, and releases.'
