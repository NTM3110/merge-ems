#!/usr/bin/env bash
# Upgrade existing v2 ConfigAdmin data for the v3 serial/network topology.
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
release_root=$(cd -- "$script_dir/../.." && pwd)
config_root=/etc/maxiems/config
backup_root=/var/backups/maxiems
test_mode=${MAXIEMS_MIGRATION_TEST_MODE:-false}

if [[ "$test_mode" == true ]]; then
	while (( $# > 0 )); do
		case "$1" in
		--config-root)
			(( $# >= 2 )) || { echo 'Missing value for --config-root.' >&2; exit 2; }
			config_root=$2
			shift 2
			;;
		--backup-root)
			(( $# >= 2 )) || { echo 'Missing value for --backup-root.' >&2; exit 2; }
			backup_root=$2
			shift 2
			;;
		*)
			echo "Unknown test argument: $1" >&2
			exit 2
			;;
		esac
	done
	config_root=$(realpath -m -- "$config_root")
	backup_root=$(realpath -m -- "$backup_root")
	test_root=$(dirname "$config_root")
	[[ "$config_root" == "$test_root/config" && "$backup_root" == "$test_root/backups" \
		&& -f "$test_root/.maxiems-migration-test-root" && ! -L "$test_root/.maxiems-migration-test-root" ]] || {
		echo 'Test mode requires marked config and backups paths under one non-production test root.' >&2
		exit 2
	}
else
	(( $# == 0 )) || { echo 'Migration arguments are available only in guarded test mode.' >&2; exit 2; }
	[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
	set +e
	systemctl is-active --quiet maxiems-edge.service
	edge_status=$?
	set -e
	if (( edge_status == 0 )); then
		echo 'MaxiEMS Edge must be stopped by upgrade.sh before migrations run.' >&2
		exit 1
	elif (( edge_status != 3 )); then
		echo 'Unable to verify that MaxiEMS Edge is stopped.' >&2
		exit 1
	fi
fi

[[ -d "$config_root" && ! -L "$config_root" ]] || { echo "ConfigAdmin directory is missing or unsafe: $config_root" >&2; exit 1; }
modbus_seed="$release_root/deploy/config-seed/Bridge/Modbus/Serial/4b32d79b-2d24-43ea-89a1-68e16b322ab8.config"
network_seed="$release_root/deploy/config-seed/io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config"
[[ -f "$modbus_seed" && -f "$network_seed" ]] || { echo 'Required v3 migration seeds are missing.' >&2; exit 1; }

backup_path="$backup_root/config-before-v3-migration"
[[ ! -e "$backup_root" || -d "$backup_root" && ! -L "$backup_root" ]] || {
	echo "Refusing unsafe migration backup root: $backup_root" >&2
	exit 1
}
if [[ -d "$backup_root" && "$test_mode" != true && $(stat -c '%u:%g' "$backup_root") != 0:0 ]]; then
	echo "Existing migration backup root is not root-owned: $backup_root" >&2
	exit 1
fi
if [[ ! -e "$backup_path" ]]; then
	install -d -m 0700 "$backup_root"
	if [[ "$test_mode" != true ]]; then
		chown root:root "$backup_root"
	fi
	backup_tmp=$(mktemp -d "$backup_root/.config-before-v3-migration.XXXXXX")
	trap 'rm -rf -- "${backup_tmp:-}"' EXIT
	cp -a "$config_root/." "$backup_tmp/"
	if [[ "$test_mode" != true ]]; then
		chown -R root:root "$backup_tmp"
	fi
	find "$backup_tmp" -type d -exec chmod 0700 {} +
	find "$backup_tmp" -type f -exec chmod 0600 {} +
	mv "$backup_tmp" "$backup_path"
	backup_tmp=
	trap - EXIT
elif [[ ! -d "$backup_path" || -L "$backup_path" ]]; then
	echo "Refusing unsafe migration backup path: $backup_path" >&2
	exit 1
elif [[ "$test_mode" != true && $(stat -c '%u:%g' "$backup_path") != 0:0 ]]; then
	echo "Existing migration backup is not root-owned: $backup_path" >&2
	exit 1
fi
echo "Pre-v3 ConfigAdmin backup: $backup_path"

modbus_dir="$config_root/Bridge/Modbus/Serial"
modbus2_present=false
if [[ -d "$modbus_dir" ]]; then
	shopt -s nullglob
	for config_file in "$modbus_dir"/*.config; do
		if python3 - "$config_file" <<'PY'
import pathlib
import re
import sys

text = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
if re.search(r'^id="modbus2"\s*$', text, re.MULTILINE):
    raise SystemExit(0)
raise SystemExit(1)
PY
		then
			modbus2_present=true
			break
		fi
	done
	shopt -u nullglob
fi

modbus_target="$modbus_dir/$(basename "$modbus_seed")"
if [[ "$modbus2_present" == false ]]; then
	[[ ! -e "$modbus_target" ]] || { echo "Refusing to overwrite existing bridge config: $modbus_target" >&2; exit 1; }
	install -d -m 0770 "$modbus_dir"
	cp "$modbus_seed" "$modbus_target"
fi

network_target="$config_root/io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config"
if [[ ! -f "$network_target" ]]; then
	install -d -m 0770 "$(dirname "$network_target")"
	cp "$network_seed" "$network_target"
else
	python3 - "$network_target" <<'PY'
import pathlib
import re
import sys
import tempfile

path = pathlib.Path(sys.argv[1])
original = path.read_text(encoding="utf-8")
lines = original.splitlines(keepends=True)
required = {
    "wan0Interface": 'wan0Interface="eth1"',
    "wan0Label": 'wan0Label="WAN 0"',
    "wan1Interface": 'wan1Interface="eth0"',
    "wan1Label": 'wan1Label="WAN 1"',
}
seen = set()
result = []
key_pattern = re.compile(r"^\s*([A-Za-z0-9_.-]+)\s*=")
for line in lines:
    match = key_pattern.match(line)
    key = match.group(1) if match else None
    if key not in required:
        result.append(line)
        continue
    if key not in seen:
        result.append(required[key] + "\n")
        seen.add(key)

for key, value in required.items():
    if key not in seen:
        result.append(value + "\n")

updated = "".join(result)
if updated != original:
    with tempfile.NamedTemporaryFile(
        mode="w", encoding="utf-8", dir=path.parent, prefix=f".{path.name}.", delete=False
    ) as temporary:
        temporary.write(updated)
        temporary_path = pathlib.Path(temporary.name)
    temporary_path.replace(path)
PY
fi

set_config_permissions() {
	local file=$1 directory
	directory=$(dirname "$file")
	while [[ "$directory" == "$config_root" || "$directory" == "$config_root/"* ]]; do
		chmod 0770 "$directory"
		if [[ "$test_mode" != true ]]; then
			chown root:openems "$directory"
		fi
		[[ "$directory" == "$config_root" ]] && break
		directory=$(dirname "$directory")
	done
	chmod 0660 "$file"
	if [[ "$test_mode" != true ]]; then
		chown root:openems "$file"
	fi
}

if [[ -f "$modbus_target" && "$modbus2_present" == false ]]; then
	set_config_permissions "$modbus_target"
fi
set_config_permissions "$network_target"

echo 'Applied ConfigAdmin migration 003: modbus2 and dual-WAN topology are ready.'
