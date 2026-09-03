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
	remove_marker_block "$kiosk_home/.bash_profile" '# >>> MaxiEMS Sway kiosk >>>' '# <<< MaxiEMS Sway kiosk <<<'
	remove_marker_block "$kiosk_home/.config/sway/config" '# >>> MaxiEMS Sway kiosk >>>' '# <<< MaxiEMS Sway kiosk <<<'
	rm -f "$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf"
fi
rm -f /etc/systemd/system/getty@tty1.service.d/90-maxiems-autologin.conf /etc/systemd/logind.conf.d/90-maxiems-kiosk.conf
systemctl disable --now maxiems-edge.service 2>/dev/null || true
rm -f /etc/systemd/system/maxiems-edge.service /etc/sudoers.d/maxiems
rm -f /usr/local/sbin/maxiems-netcfg /usr/local/sbin/maxiems-wifi /usr/local/sbin/maxiems-gpio
rm -f /opt/maxiems/current
systemctl daemon-reload
systemctl reload systemd-logind.service || true
systemctl try-restart getty@tty1.service || true
echo 'Removed MaxiEMS service integration and only MaxiEMS-managed Sway kiosk assets; retained /etc/maxiems, /var/lib/maxiems, /var/log/maxiems, the web root, and releases.'
