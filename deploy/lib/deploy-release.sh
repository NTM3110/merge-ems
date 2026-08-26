#!/usr/bin/env bash
# Shared release deployment implementation. Called by install.sh (fresh) and
# upgrade.sh (existing); it is intentionally not an install entry point.
set -euo pipefail

mode=${1:-}
[[ "$mode" == fresh || "$mode" == upgrade ]] || { echo 'Usage: deploy-release.sh <fresh|upgrade>' >&2; exit 2; }
frontend_mode=${2:-}
[[ -z "$frontend_mode" || "$frontend_mode" == server-only || "$frontend_mode" == kiosk ]] \
	|| { echo 'Usage: deploy-release.sh <fresh|upgrade> [server-only|kiosk]' >&2; exit 2; }

[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
release_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)
metadata="$release_root/BUILD-METADATA"
[[ -f "$metadata" ]] || { echo "Not a MaxiEMS release: $release_root" >&2; exit 2; }
version=$(awk -F= '$1 == "version" { print $2; exit }' "$metadata")
[[ "$version" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || {
	echo 'Invalid release metadata version; expected vX.Y.Z.' >&2
	exit 2
}

env_file=/etc/maxiems/maxiems.env
install -d -m 0750 -o root -g root /var/log/maxiems
deployment_log=/var/log/maxiems/deploy.log
touch "$deployment_log"
chown root:root "$deployment_log"
chmod 0600 "$deployment_log"
phase='initialization'
log_phase() {
	phase=$1
	printf '%s MaxiEMS deployment: %s\n' "$(date -Is)" "$phase" | tee -a "$deployment_log"
}
on_failure() {
	local status=${1:-$?}
	trap - ERR EXIT
	printf '%s MaxiEMS deployment failed during %s (exit %d). Deployment log: %s\n' \
		"$(date -Is)" "$phase" "$status" "$deployment_log" | tee -a "$deployment_log" >&2
	if [[ "$phase" == 'starting MaxiEMS Edge' ]]; then
		printf '%s Recent maxiems-edge.service journal (password fields redacted):\n' "$(date -Is)" | tee -a "$deployment_log" >&2
		journalctl --no-pager -u maxiems-edge.service -n 50 2>&1 | python3 -c '
import re
import sys
for line in sys.stdin:
    print(re.sub(r"(?i)(password|pgpassword|secret)([=:]\\s*)[^\\s,;]+", r"\\1\\2[REDACTED]", line), end="")
' | tee -a "$deployment_log" >&2 || true
	fi
	exit "$status"
}
trap on_failure ERR
trap 'status=$?; if (( status != 0 )); then on_failure "$status"; fi' EXIT
if [[ ! -f "$env_file" ]]; then
	log_phase 'creating deployment environment file'
	install -D -m 0640 -o root -g root "$release_root/deploy/config-template/maxiems.env.example" "$env_file"
fi
# shellcheck disable=SC1090
source "$env_file"
: "${MAXIEMS_WEB_ROOT:=/var/www/html}"
: "${MAXIEMS_DATABASE_HOST:=localhost}"
: "${MAXIEMS_DATABASE_PORT:=5432}"
: "${MAXIEMS_DATABASE_NAME:=maxiems}"
: "${MAXIEMS_DATABASE_ROLE:=maxiems}"
: "${MAXIEMS_DATABASE_PASSWORD:=admin}"
: "${MAXIEMS_INITIALIZE_POSTGRES:=true}"
: "${MAXIEMS_BOOTSTRAP_ADMIN_USERNAME:=admin}"
: "${MAXIEMS_BOOTSTRAP_ADMIN_PASSWORD:=admin}"
: "${MAXIEMS_KIOSK_USER:=admin}"
: "${MAXIEMS_ENABLE_SWAY_KIOSK:=false}"
if [[ -n "$frontend_mode" ]]; then
	if [[ "$frontend_mode" == kiosk ]]; then
		MAXIEMS_ENABLE_SWAY_KIOSK=true
	else
		MAXIEMS_ENABLE_SWAY_KIOSK=false
	fi
	python3 - "$env_file" "$MAXIEMS_ENABLE_SWAY_KIOSK" <<'PY'
import os
import pathlib
import sys
import tempfile

path = pathlib.Path(sys.argv[1])
value = sys.argv[2]
lines = path.read_text(encoding="utf-8").splitlines(keepends=True)
replacement = f"MAXIEMS_ENABLE_SWAY_KIOSK={value}\n"
matches = [index for index, line in enumerate(lines) if line.startswith("MAXIEMS_ENABLE_SWAY_KIOSK=")]
if len(matches) > 1:
    raise SystemExit("MAXIEMS_ENABLE_SWAY_KIOSK occurs more than once in the environment file")
if matches:
    lines[matches[0]] = replacement
else:
    if lines and not lines[-1].endswith("\n"):
        lines[-1] += "\n"
    lines.append(replacement)
fd, temporary = tempfile.mkstemp(prefix=".maxiems-env-", dir=path.parent)
try:
    os.fchmod(fd, 0o640)
    with os.fdopen(fd, "w", encoding="utf-8") as output:
        output.writelines(lines)
        output.flush()
        os.fsync(output.fileno())
    os.chown(temporary, 0, 0)
    os.replace(temporary, path)
finally:
    try:
        os.unlink(temporary)
    except FileNotFoundError:
        pass
PY
fi
[[ "$MAXIEMS_WEB_ROOT" = /* ]] || { echo 'MAXIEMS_WEB_ROOT must be absolute.' >&2; exit 2; }
[[ "$MAXIEMS_WEB_ROOT" != *$'\n'* && "$MAXIEMS_WEB_ROOT" != *$'\r'* ]] || { echo 'MAXIEMS_WEB_ROOT must not contain newlines.' >&2; exit 2; }
for setting in MAXIEMS_INITIALIZE_POSTGRES MAXIEMS_ENABLE_SWAY_KIOSK; do
	[[ ${!setting} == true || ${!setting} == false ]] || { echo "$setting must be true or false." >&2; exit 2; }
done
[[ "$MAXIEMS_DATABASE_HOST" == 'localhost' ]] || { echo 'Only localhost PostgreSQL is supported by appliance bootstrap.' >&2; exit 2; }
[[ "$MAXIEMS_DATABASE_PORT" =~ ^[0-9]+$ && "$MAXIEMS_DATABASE_PORT" -ge 1 && "$MAXIEMS_DATABASE_PORT" -le 65535 ]] || { echo 'MAXIEMS_DATABASE_PORT must be between 1 and 65535.' >&2; exit 2; }
for setting in MAXIEMS_DATABASE_NAME MAXIEMS_DATABASE_ROLE; do
	[[ ${!setting} =~ ^[A-Za-z_][A-Za-z0-9_]{0,62}$ ]] || { echo "$setting must be a PostgreSQL identifier." >&2; exit 2; }
done
for setting in MAXIEMS_DATABASE_PASSWORD MAXIEMS_BOOTSTRAP_ADMIN_USERNAME MAXIEMS_BOOTSTRAP_ADMIN_PASSWORD; do
	[[ -n ${!setting} && ${!setting} != *$'\n'* && ${!setting} != *$'\r'* ]] || { echo "$setting must be non-empty and contain no newlines." >&2; exit 2; }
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

install_nginx_site() {
	local available=/etc/nginx/sites-available/maxiems
	local enabled=/etc/nginx/sites-enabled/maxiems
	local default_enabled=/etc/nginx/sites-enabled/default
	local default_marker=/etc/maxiems/nginx-default-site-link
	local generated available_backup default_target='' enabled_target=''
	local available_existed=false default_removed=false marker_created=false

	install -d -m 0755 -o root -g root /etc/nginx/sites-available /etc/nginx/sites-enabled
	[[ ! -e "$enabled" || -L "$enabled" ]] || { echo "Refusing to replace non-symlink Nginx site: $enabled" >&2; return 1; }
	[[ ! -e "$default_enabled" || -L "$default_enabled" ]] || { echo "Refusing to replace non-symlink Nginx site: $default_enabled" >&2; return 1; }
	if [[ -L "$enabled" ]]; then
		enabled_target=$(readlink "$enabled")
	fi
	generated=$(mktemp /etc/nginx/sites-available/.maxiems.XXXXXX)
	available_backup=$(mktemp /etc/nginx/sites-available/.maxiems-backup.XXXXXX)
	if [[ -f "$available" ]]; then
		cp -p "$available" "$available_backup"
		available_existed=true
	fi
	python3 - "$target/deploy/nginx/maxiems.conf.template" "$generated" "$MAXIEMS_WEB_ROOT" <<'PY'
import pathlib
import sys

source, destination, web_root = map(pathlib.Path, sys.argv[1:])
escaped_root = str(web_root).replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")
template = source.read_text(encoding="utf-8")
if template.count("__MAXIEMS_WEB_ROOT__") != 1:
    raise SystemExit("Nginx template must contain exactly one web-root placeholder")
config = template.replace("__MAXIEMS_WEB_ROOT__", f'"{escaped_root}"')
destination.write_text(config, encoding="utf-8")
PY
	chown root:root "$generated"
	chmod 0644 "$generated"
	mv -f "$generated" "$available"
	ln -sfn /etc/nginx/sites-available/maxiems "$enabled"
	if [[ -L "$default_enabled" ]]; then
		default_target=$(readlink "$default_enabled")
		if [[ -f "$default_marker" ]]; then
			[[ $(<"$default_marker") == "$default_target" ]] || {
				echo "Refusing to disable a changed Nginx default site: $default_enabled" >&2
				if [[ "$available_existed" == true ]]; then cp -p "$available_backup" "$available"; else rm -f "$available"; fi
				if [[ -n "$enabled_target" ]]; then ln -sfn "$enabled_target" "$enabled"; else rm -f "$enabled"; fi
				rm -f "$available_backup"
				return 1
			}
		else
			printf '%s\n' "$default_target" > "$default_marker"
			chown root:root "$default_marker"
			chmod 0600 "$default_marker"
			marker_created=true
		fi
		rm -f "$default_enabled"
		default_removed=true
	fi
	if ! nginx -t; then
		echo 'Nginx validation failed; restoring the previous site configuration.' >&2
		if [[ "$available_existed" == true ]]; then cp -p "$available_backup" "$available"; else rm -f "$available"; fi
		if [[ -n "$enabled_target" ]]; then ln -sfn "$enabled_target" "$enabled"; else rm -f "$enabled"; fi
		if [[ "$default_removed" == true ]]; then ln -sfn "$default_target" "$default_enabled"; fi
		if [[ "$marker_created" == true ]]; then rm -f "$default_marker"; fi
		rm -f "$available_backup"
		nginx -t || true
		return 1
	fi
	rm -f "$available_backup"
}

install_sway_kiosk() {
	local kiosk_group bash_profile sway_config include_file startup_block
	kiosk_group=$(id -gn "$MAXIEMS_KIOSK_USER")
	usermod -a -G openems "$MAXIEMS_KIOSK_USER"
	bash_profile="$kiosk_home/.bash_profile"
	sway_config="$kiosk_home/.config/sway/config"
	include_file="$kiosk_home/.config/sway/config.d/maxiems-kiosk.conf"

	command -v sway >/dev/null 2>&1 && command -v chromium >/dev/null 2>&1 || {
		apt-get update
		apt-get install -y sway chromium
	}
	install -d -m 0700 -o "$MAXIEMS_KIOSK_USER" -g "$kiosk_group" "$(dirname "$include_file")"
	# The controller needs to create its FIFO, while the Edge service must only
	# be able to write through the root-owned helper.
	install -d -m 0750 -o "$MAXIEMS_KIOSK_USER" -g openems /var/lib/maxiems/kbd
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
	rm -rf /var/lib/maxiems/kbd
	chown "$MAXIEMS_KIOSK_USER:$kiosk_group" "$bash_profile" "$sway_config" 2>/dev/null || true
}

write_bootstrap_config_if_missing() {
	local path=$1 kind=$2
	# A dangling symlink is still an existing record.  In particular, do not let a
	# group-writable ConfigAdmin directory turn a root deployment into a symlink
	# write primitive.
	[[ -e "$path" || -L "$path" ]] && { log_phase "retaining existing $kind ConfigAdmin record"; return; }
	log_phase "creating missing $kind ConfigAdmin record"
	install -d -m 0770 -o root -g openems "$(dirname "$path")"
	python3 - "$path" "$kind" 3< <(printf '%s\n' "$MAXIEMS_DATABASE_HOST" "$MAXIEMS_DATABASE_PORT" "$MAXIEMS_DATABASE_NAME" \
		"$MAXIEMS_DATABASE_ROLE" "$MAXIEMS_DATABASE_PASSWORD" "$MAXIEMS_BOOTSTRAP_ADMIN_USERNAME" \
		"$MAXIEMS_BOOTSTRAP_ADMIN_PASSWORD") <<'PY'
import os
import pathlib
import sys
import tempfile
import grp

path = pathlib.Path(sys.argv[1])
kind = sys.argv[2]
with open(3, encoding="utf-8") as values:
    host, port, database, role, password, username, admin_password = [line.rstrip("\n") for line in values]
def quote(value):
    return value.replace("\\", "\\\\").replace('"', '\\"')
if kind == "database":
    text = f'''connectionPoolSize=I"5"
database="{quote(database)}"
pgHost="{quote(host)}"
pgPassword="{quote(password)}"
pgPort=I"{port}"
pgUser="{quote(role)}"
service.pid="io.openems.edge.bms.platform.persistence.BmsDatabaseImpl"
'''
elif kind == "authentication":
    text = f'''bootstrapAdminPassword="{quote(admin_password)}"
bootstrapAdminUsername="{quote(username)}"
importLegacyOpenmucAdministrator=B"false"
legacyOpenmucAccountUrl=""
minimumPasswordLength=I"12"
service.pid="io.openems.edge.bms.platform.auth.PlatformAuthenticationServiceImpl"
sessionLifetimeHours=I"8"
'''
elif kind == "websocket":
    text = '''alias="MaxiEMS BMS Websocket"
enabled=B"true"
id="ctrlApiWebsocket0"
port=I"8085"
service.factoryPid="Controller.Api.Websocket"
service.pid="Controller.Api.Websocket.maxiems-bms"
'''
elif kind == "bms-modbus":
    text = '''alias="BMS Modbus/TCP Server"
enabled=B"true"
id="ctrlBmsModbusTcp0"
port=I"1502"
service.factoryPid="Controller.Bms.ModbusTcp"
service.pid="Controller.Bms.ModbusTcp.maxiems-bms"
unitId=I"1"
'''
elif kind == "modem":
    text = '''alias="4G Modem"
apn="v-internet"
enabled=B"true"
id="modem4g0"
password=""
service.factoryPid="Modem.4G.Manager"
service.pid="Modem.4G.Manager.modem4g0"
username=""
'''
else:
    raise SystemExit(f"Unknown bootstrap config kind: {kind}")
fd, temporary = tempfile.mkstemp(prefix=".maxiems-bootstrap-", dir=path.parent)
try:
    os.fchmod(fd, 0o660)
    os.fchown(fd, 0, grp.getgrnam("openems").gr_gid)
    with os.fdopen(fd, "w", encoding="utf-8") as output:
        output.write(text)
        output.flush()
        os.fsync(output.fileno())
    # link() is an atomic create: it refuses to replace an administrator's
    # record (or a symlink) that appeared after the initial existence check.
    os.link(temporary, path)
finally:
    try:
        os.unlink(temporary)
    except FileNotFoundError:
        pass
PY
}

verify_edge_schema() {
	local attempt schema_query
	# Edge returns from systemd startup before Declarative Services has necessarily
	# completed the database migrations.  Do not report a usable appliance until
	# its platform-authentication tables and every currently packaged feature table
	# are visible through the configured application role.
	schema_query="SELECT NOT EXISTS (SELECT FROM unnest(ARRAY['schema_version','auth_user','auth_user_role','auth_session','auth_audit','bms_string','site_setting','string_threshold','string_operation','asset','asset_soh_history','discharge_calibration_config','discharge_event','discharge_sample','soc_voltage_curve','soh_schedule','latest_value','measurement_raw','measurement_hourly','email_alert_event']) AS table_name WHERE to_regclass('bms.' || table_name) IS NULL);"
	log_phase 'verifying MaxiEMS BMS database schema'
	for attempt in {1..30}; do
		if PGPASSWORD="$MAXIEMS_DATABASE_PASSWORD" psql --no-password -X -qAt -v ON_ERROR_STOP=1 \
			-h "$MAXIEMS_DATABASE_HOST" -p "$MAXIEMS_DATABASE_PORT" -U "$MAXIEMS_DATABASE_ROLE" \
			-d "$MAXIEMS_DATABASE_NAME" -c "$schema_query" 2>/dev/null | grep -Fxq t; then
			return 0
		fi
		sleep 1
	done
	echo 'MaxiEMS Edge did not create the required BMS database schema within 30 seconds.' >&2
	return 1
}

log_phase 'creating service account and installing required packages'
if ! id -u openems >/dev/null 2>&1; then
	useradd --system --home-dir /var/lib/maxiems --shell /usr/sbin/nologin --user-group openems
fi
command -v java >/dev/null 2>&1 && command -v nginx >/dev/null 2>&1 || {
	apt-get update
	apt-get install -y openjdk-21-jre-headless nginx
}
if ! command -v psql >/dev/null 2>&1 || ! id -u postgres >/dev/null 2>&1; then
	apt-get update
	apt-get install -y postgresql
fi
log_phase 'starting PostgreSQL'
systemctl enable --now postgresql.service
getent group dialout >/dev/null 2>&1 && usermod -a -G dialout openems
chown root:openems "$env_file"
chmod 0640 "$env_file"
install -d -m 0750 -o root -g openems /etc/maxiems
# Felix ConfigAdmin persists runtime updates beside the provisioned files.
install -d -m 0770 -o root -g openems /etc/maxiems/config

# A portable release never contains site runtime configuration. Only the fresh
# entry point can seed ConfigAdmin; the upgrade path always preserves it.
shopt -s nullglob dotglob
config_entries=(/etc/maxiems/config/*)
shopt -u nullglob dotglob
if [[ "$mode" == fresh ]] && (( ${#config_entries[@]} == 0 )); then
	cp -a "$release_root/deploy/config-seed/." /etc/maxiems/config/
	chown -R root:openems /etc/maxiems/config
	find /etc/maxiems/config -type d -exec chmod 0770 {} +
	find /etc/maxiems/config -type f -exec chmod 0660 {} +
	echo 'Seeded three serial bridges and dual WAN mapping; no BMS strings were created.'
elif (( ${#config_entries[@]} > 0 )); then
	echo 'Preserving existing MaxiEMS runtime configuration; first-install seeds were not applied.'
fi
install -d -m 0770 -o root -g openems \
	/etc/maxiems/config/BMS/Huasu/TA \
	/etc/maxiems/config/BMS/Huasu/TC \
	/etc/maxiems/config/Controller/BmsHuasuTc/BulkCreator
install -d -m 0750 -o openems -g openems /var/lib/maxiems
install -d -m 0755 -o root -g root /opt/maxiems/releases

target=/opt/maxiems/releases/$version
if [[ ! -d "$target" ]]; then
	install -d -m 0755 -o root -g root "$target"
	cp -a "$release_root/." "$target/"
	chown -R root:root "$target"
	chmod -R go-w "$target"
fi
ln -sfn "$target" /opt/maxiems/current

if [[ "$mode" == fresh && "$MAXIEMS_INITIALIZE_POSTGRES" == true ]]; then
	log_phase 'initializing local PostgreSQL role and database'
	pg_password=${MAXIEMS_DATABASE_PASSWORD//\'/\'\'}
	runuser -u postgres -- psql -v ON_ERROR_STOP=1 -d postgres <<SQL
DO \$\$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '$MAXIEMS_DATABASE_ROLE') THEN
    CREATE ROLE "$MAXIEMS_DATABASE_ROLE" LOGIN PASSWORD '$pg_password';
  END IF;
END
\$\$;
SELECT 'CREATE DATABASE "$MAXIEMS_DATABASE_NAME" OWNER "$MAXIEMS_DATABASE_ROLE"'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '$MAXIEMS_DATABASE_NAME') \gexec
SQL
fi

write_bootstrap_config_if_missing /etc/maxiems/config/io/openems/edge/bms/platform/persistence/BmsDatabaseImpl.config database
write_bootstrap_config_if_missing /etc/maxiems/config/io/openems/edge/bms/platform/auth/PlatformAuthenticationServiceImpl.config authentication
write_bootstrap_config_if_missing /etc/maxiems/config/Controller/Api/Websocket/maxiems-bms.config websocket
write_bootstrap_config_if_missing /etc/maxiems/config/Controller/BmsModbusTcp/maxiems-bms.config bms-modbus
write_bootstrap_config_if_missing /etc/maxiems/config/Modem/4G/Manager/modem4g0.config modem

for helper in maxiems-netcfg maxiems-wifi maxiems-gpio maxiems-keyboard openems-update-modem-ppp; do
	install -m 0750 -o root -g openems "$target/helpers/$helper" "/usr/local/sbin/$helper"
done
# Validate the candidate before replacing the active sudoers policy. A malformed
# release must not leave sudo unusable even though install exits immediately.
visudo -cf "$target/deploy/sudoers/maxiems" >/dev/null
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
log_phase 'installing and validating Nginx site'
install_nginx_site

log_phase 'installing MaxiEMS service and web assets'
systemctl daemon-reload
if [[ "$MAXIEMS_ENABLE_SWAY_KIOSK" == true ]]; then
	systemctl reload systemd-logind.service || true
	systemctl restart getty@tty1.service
else
	systemctl reload systemd-logind.service || true
	systemctl try-restart getty@tty1.service || true
fi
systemctl enable nginx.service
if systemctl is-active --quiet nginx.service; then
	systemctl reload nginx.service
else
	systemctl start nginx.service
fi
systemctl enable maxiems-edge.service
log_phase 'starting MaxiEMS Edge'
systemctl restart maxiems-edge.service
systemctl is-active --quiet maxiems-edge.service
verify_edge_schema
for service in ${MAXIEMS_OPTIONAL_SERVICES:-}; do
	systemctl try-restart "$service" || true
done
complete_marker=/var/lib/maxiems/deployment-complete
marker_temporary=$(mktemp /var/lib/maxiems/.deployment-complete.XXXXXX)
printf '%s\n' "$version" > "$marker_temporary"
chown root:root "$marker_temporary"
chmod 0644 "$marker_temporary"
mv -f "$marker_temporary" "$complete_marker"
log_phase "completed MaxiEMS $version installation"
echo 'First login: admin / admin. Change the MaxiEMS UI and PostgreSQL passwords immediately.'
