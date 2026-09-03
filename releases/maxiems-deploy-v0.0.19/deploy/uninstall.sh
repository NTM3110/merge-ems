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
rm -f /usr/local/sbin/maxiems-netcfg /usr/local/sbin/maxiems-wifi /usr/local/sbin/maxiems-gpio /usr/local/sbin/maxiems-keyboard /usr/local/sbin/openems-update-modem-ppp
rm -rf /var/lib/maxiems/kbd
rm -f /var/lib/maxiems/deployment-complete
rm -f /opt/maxiems/current
default_marker=/etc/maxiems/nginx-default-site-link
if [[ -e /etc/nginx/sites-enabled/maxiems && ! -L /etc/nginx/sites-enabled/maxiems ]]; then
	echo 'Refusing to remove non-symlink /etc/nginx/sites-enabled/maxiems.' >&2
	exit 1
fi
default_restored=false
if [[ -f "$default_marker" ]]; then
	default_target=$(<"$default_marker")
	[[ -n "$default_target" && "$default_target" != *$'\n'* && "$default_target" != *$'\r'* ]] || { echo 'Invalid saved Nginx default-site link.' >&2; exit 1; }
	if [[ ! -e /etc/nginx/sites-enabled/default && ! -L /etc/nginx/sites-enabled/default ]]; then
		default_restored=true
	elif [[ ! -L /etc/nginx/sites-enabled/default || $(readlink /etc/nginx/sites-enabled/default) != "$default_target" ]]; then
		echo 'Refusing to replace a changed /etc/nginx/sites-enabled/default.' >&2
		exit 1
	fi
fi
available_backup=$(mktemp)
available_existed=false
enabled_target=''
if [[ -f /etc/nginx/sites-available/maxiems ]]; then
	cp -p /etc/nginx/sites-available/maxiems "$available_backup"
	available_existed=true
fi
if [[ -L /etc/nginx/sites-enabled/maxiems ]]; then
	enabled_target=$(readlink /etc/nginx/sites-enabled/maxiems)
fi
rm -f /etc/nginx/sites-enabled/maxiems /etc/nginx/sites-available/maxiems
if [[ "$default_restored" == true ]]; then
	ln -s "$default_target" /etc/nginx/sites-enabled/default
	if [[ ! -e /etc/nginx/sites-enabled/default ]]; then
		rm -f /etc/nginx/sites-enabled/default
		if [[ "$available_existed" == true ]]; then cp -p "$available_backup" /etc/nginx/sites-available/maxiems; fi
		if [[ -n "$enabled_target" ]]; then ln -s "$enabled_target" /etc/nginx/sites-enabled/maxiems; fi
		rm -f "$available_backup"
		echo "Saved Nginx default site no longer exists: $default_target" >&2
		exit 1
	fi
fi
if command -v nginx >/dev/null 2>&1; then
	if ! nginx -t; then
		if [[ "$available_existed" == true ]]; then cp -p "$available_backup" /etc/nginx/sites-available/maxiems; fi
		if [[ -n "$enabled_target" ]]; then ln -s "$enabled_target" /etc/nginx/sites-enabled/maxiems; fi
		if [[ "$default_restored" == true ]]; then rm -f /etc/nginx/sites-enabled/default; fi
		rm -f "$available_backup"
		echo 'Nginx validation failed; restored the MaxiEMS site.' >&2
		exit 1
	fi
	if systemctl is-active --quiet nginx.service; then
		systemctl reload nginx.service
	fi
fi
rm -f "$available_backup"
rm -f "$default_marker"
systemctl daemon-reload
systemctl reload systemd-logind.service || true
systemctl try-restart getty@tty1.service || true
echo 'Removed MaxiEMS service integration, Nginx site, and only MaxiEMS-managed Sway kiosk assets; retained /etc/maxiems, /var/lib/maxiems, /var/log/maxiems, the web root, and releases.'
