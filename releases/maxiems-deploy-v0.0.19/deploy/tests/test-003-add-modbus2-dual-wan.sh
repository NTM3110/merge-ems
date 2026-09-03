#!/usr/bin/env bash
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
deploy_dir=$(cd -- "$script_dir/.." && pwd)
migration="$deploy_dir/migrations/003-add-modbus2-dual-wan.sh"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

fail() {
	echo "FAIL: $*" >&2
	exit 1
}

run_migration() {
	local case_root=$1
	touch "$case_root/.maxiems-migration-test-root"
	MAXIEMS_MIGRATION_TEST_MODE=true bash "$migration" \
		--config-root "$case_root/config" --backup-root "$case_root/backups"
}

mkdir -p "$work/unguarded/config" "$work/unguarded/backups"
if MAXIEMS_MIGRATION_TEST_MODE=true bash "$migration" \
	--config-root "$work/unguarded/config" --backup-root "$work/unguarded/backups" >/dev/null 2>&1; then
	fail 'test paths without a guard marker were accepted'
fi

cp -a "$script_dir/fixtures/v2" "$work/v2"
modbus0_before=$(sha256sum "$work/v2/config/Bridge/Modbus/Serial/modbus0.config")
run_migration "$work/v2"
network="$work/v2/config/io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config"
[[ $(grep -c '^wan0Interface=' "$network") -eq 1 ]] || fail 'wan0Interface was duplicated'
[[ $(grep -c '^wan1Interface=' "$network") -eq 1 ]] || fail 'wan1Interface was duplicated'
grep -Fqx 'wan0Interface="eth1"' "$network" || fail 'wan0 mapping is incorrect'
grep -Fqx 'wan0Label="WAN 0"' "$network" || fail 'wan0 label is incorrect'
grep -Fqx 'wan1Interface="eth0"' "$network" || fail 'wan1 mapping is incorrect'
grep -Fqx 'wan1Label="WAN 1"' "$network" || fail 'wan1 label is incorrect'
grep -Fqx 'service.pid="io.openems.edge.bms.core.network.BmsNetworkServiceImpl.custom-site"' "$network" || fail 'service PID changed'
grep -Fqx '# Existing v2 site comment must survive migration.' "$network" || fail 'network comment was lost'
grep -Fqx 'customProperty="preserve-me"' "$network" || fail 'unrelated network property was lost'
[[ -f "$work/v2/config/BMS/String/keep.config" ]] || fail 'BMS string config was deleted'
grep -Fqx 'marker="must-not-be-deleted"' "$work/v2/config/BMS/String/keep.config" || fail 'BMS string config changed'
[[ $(sha256sum "$work/v2/config/Bridge/Modbus/Serial/modbus0.config") == "$modbus0_before" ]] || fail 'modbus0 changed'
grep -Rqx 'id="modbus2"' "$work/v2/config/Bridge/Modbus/Serial" || fail 'modbus2 was not added'
grep -Fqx 'wan0Interface="enp0s31f6"' "$work/v2/backups/config-before-v3-migration/io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config" || fail 'backup does not contain original config'
printf 'do-not-overwrite\n' > "$work/v2/backups/config-before-v3-migration/backup-marker"
content_before=$(find "$work/v2/config" -type f -print0 | sort -z | xargs -0 sha256sum)
run_migration "$work/v2"
content_after=$(find "$work/v2/config" -type f -print0 | sort -z | xargs -0 sha256sum)
[[ "$content_before" == "$content_after" ]] || fail 'repeated migration changed ConfigAdmin content'
grep -Fqx 'do-not-overwrite' "$work/v2/backups/config-before-v3-migration/backup-marker" || fail 'existing backup was overwritten'
[[ $(stat -c '%a' "$network") == 660 ]] || fail 'network mode is not 0660'
[[ $(stat -c '%a' "$(dirname "$network")") == 770 ]] || fail 'network directory mode is not 0770'

cp -a "$script_dir/fixtures/absent-network" "$work/absent-network"
run_migration "$work/absent-network"
absent_network="$work/absent-network/config/io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config"
cmp -s "$absent_network" "$deploy_dir/config-seed/io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config" || fail 'absent network config did not use release seed'

cp -a "$script_dir/fixtures/custom-modbus2" "$work/custom-modbus2"
run_migration "$work/custom-modbus2"
[[ $(grep -Rl '^id="modbus2"$' "$work/custom-modbus2/config/Bridge/Modbus/Serial" | wc -l) -eq 1 ]] || fail 'custom modbus2 was duplicated'
grep -Fqx 'portName="/dev/custom-port"' "$work/custom-modbus2/config/Bridge/Modbus/Serial/custom-modbus2.config" || fail 'custom modbus2 was overwritten'

echo 'Migration 003 fixture tests passed.'
