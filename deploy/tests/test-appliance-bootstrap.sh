#!/usr/bin/env bash
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
deploy_dir=$(cd -- "$script_dir/.." && pwd)
library="$deploy_dir/lib/deploy-release.sh"
env_template="$deploy_dir/config-template/maxiems.env.example"

fail() { echo "FAIL: $*" >&2; exit 1; }

bash -n "$library"
grep -Fqx 'MAXIEMS_DATABASE_NAME=maxiems' "$env_template" || fail 'database default is missing'
grep -Fqx 'MAXIEMS_DATABASE_ROLE=maxiems' "$env_template" || fail 'role default is missing'
grep -Fqx 'MAXIEMS_DATABASE_PASSWORD=admin' "$env_template" || fail 'database password default is missing'
grep -Fqx 'MAXIEMS_BOOTSTRAP_ADMIN_USERNAME=admin' "$env_template" || fail 'bootstrap UI username default must be admin'
grep -Fqx 'MAXIEMS_BOOTSTRAP_ADMIN_PASSWORD=admin' "$env_template" || fail 'bootstrap password default is missing'
grep -Fq ': "${MAXIEMS_BOOTSTRAP_ADMIN_USERNAME:=admin}"' "$library" || fail 'bootstrap UI username fallback must be admin'
grep -Fq 'bootstrapAdminUsername="{quote(username)}"' "$library" || fail 'authentication ConfigAdmin must use the bootstrap UI username'
grep -Fq "echo 'First login: admin / admin. Change the MaxiEMS UI and PostgreSQL passwords immediately.'" "$library" || fail 'first-login message must identify admin/admin'
grep -Fq 'apt-get install -y postgresql' "$library" || fail 'PostgreSQL package bootstrap is missing'
grep -Fq 'systemctl enable --now postgresql.service' "$library" || fail 'PostgreSQL service bootstrap is missing'
grep -Fq 'CREATE ROLE "$MAXIEMS_DATABASE_ROLE" LOGIN PASSWORD' "$library" || fail 'missing-role initialization is missing'
grep -Fq 'write_bootstrap_config_if_missing' "$library" || fail 'missing ConfigAdmin writer is absent'
grep -Fq 'Controller.Bms.ModbusTcp' "$library" || fail 'BMS Modbus/TCP bootstrap configuration is missing'
grep -Fq 'port=I"1502"' "$library" || fail 'BMS Modbus/TCP default port is missing'
grep -Fq 'unitId=I"1"' "$library" || fail 'BMS Modbus/TCP default unit ID is missing'
grep -Fq '[[ -e "$path" || -L "$path" ]]' "$library" || fail 'ConfigAdmin writer does not retain regular or symlinked records'
grep -Fq 'os.link(temporary, path)' "$library" || fail 'ConfigAdmin writer must atomically avoid replacing a raced record'
grep -Fq 'systemctl is-active --quiet maxiems-edge.service' "$library" || fail 'Edge active-state check is missing'
grep -Fq 'verify_edge_schema' "$library" || fail 'Edge schema readiness verification is missing'
grep -Fq "'email_alert_event'" "$library" || fail 'Edge schema readiness must include feature tables'
grep -Fq 'journalctl --no-pager -u maxiems-edge.service -n 50' "$library" || fail 'bounded Edge diagnostics are missing'
grep -Fq 'deployment_log=/var/log/maxiems/deploy.log' "$library" || fail 'retained deployment log is missing'
if grep -R -E '(BmsDatabaseImpl|PlatformAuthenticationServiceImpl|ctrlApiWebsocket0)' "$deploy_dir/config-seed" >/dev/null; then
    fail 'bootstrap ConfigAdmin records must be generated, not included in the portable seed'
fi
echo 'Appliance bootstrap deployment checks passed.'
