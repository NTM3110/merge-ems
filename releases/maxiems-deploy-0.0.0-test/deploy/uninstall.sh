#!/usr/bin/env bash
# Remove service integration only. Configuration, database, runtime data, logs, UI,
# and versioned releases are deliberately retained for recovery.
set -euo pipefail
[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
systemctl disable --now maxiems-edge.service 2>/dev/null || true
rm -f /etc/systemd/system/maxiems-edge.service /etc/sudoers.d/maxiems
rm -f /usr/local/sbin/maxiems-netcfg /usr/local/sbin/maxiems-wifi /usr/local/sbin/maxiems-gpio
rm -f /opt/maxiems/current
systemctl daemon-reload
echo 'Removed MaxiEMS service integration; retained /etc/maxiems, /var/lib/maxiems, /var/log/maxiems, the web root, and releases.'
