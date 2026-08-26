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
grep -Fqx 'MAXIEMS_ENABLE_SWAY_KIOSK=false' "$env_template" || fail 'fresh installs must default to server-only mode'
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
grep -Fq 'service.factoryPid="Modem.4G.Manager"' "$library" || fail 'modem4g0 bootstrap configuration is missing'
grep -Fq '/etc/maxiems/config/BMS/Huasu/TA' "$library" || fail 'TA ConfigAdmin destination bootstrap is missing'
grep -Fq '/etc/maxiems/config/BMS/Huasu/TC' "$library" || fail 'TC ConfigAdmin destination bootstrap is missing'
grep -Fq '/etc/maxiems/config/Controller/BmsHuasuTc/BulkCreator' "$library" || fail 'calculator ConfigAdmin destination bootstrap is missing'
grep -Fq '/usr/local/sbin/openems-update-modem-ppp' "$deploy_dir/sudoers/maxiems" || fail 'restricted optional PPP helper permission is missing'
grep -Fq '[[ -e "$path" || -L "$path" ]]' "$library" || fail 'ConfigAdmin writer does not retain regular or symlinked records'
grep -Fq 'os.link(temporary, path)' "$library" || fail 'ConfigAdmin writer must atomically avoid replacing a raced record'
grep -Fq 'systemctl is-active --quiet maxiems-edge.service' "$library" || fail 'Edge active-state check is missing'
grep -Fq 'verify_edge_schema' "$library" || fail 'Edge schema readiness verification is missing'
grep -Fq "'email_alert_event'" "$library" || fail 'Edge schema readiness must include feature tables'
grep -Fq 'journalctl --no-pager -u maxiems-edge.service -n 50' "$library" || fail 'bounded Edge diagnostics are missing'
grep -Fq 'deployment_log=/var/log/maxiems/deploy.log' "$library" || fail 'retained deployment log is missing'
grep -Fq "log_phase 'installing and validating Nginx site'" "$library" || fail 'Nginx failures need an accurate deployment phase'
grep -Fq 'complete_marker=/var/lib/maxiems/deployment-complete' "$library" || fail 'completion marker writer is missing'
grep -Fq 'frontend_mode=${2:-}' "$library" || fail 'frontend mode override is missing'
if grep -Eq '^[[:space:]]*listen.*default_server' "$deploy_dir/nginx/maxiems.conf.template"; then
    fail 'MaxiEMS Nginx site must coexist with an existing default server'
fi
grep -Eq '^[[:space:]]*server_name[[:space:]]+localhost[[:space:]]+' "$deploy_dir/nginx/maxiems.conf.template" || fail 'Nginx localhost/Host matching is missing'
grep -Fq '$hostname' "$deploy_dir/nginx/maxiems.conf.template" || fail 'Nginx appliance-hostname matching is missing'
grep -Fq 'location = /openems' "$deploy_dir/nginx/maxiems.conf.template" || fail 'same-origin OpenEMS WebSocket proxy is missing'
grep -Fq 'proxy_pass http://127.0.0.1:8085/;' "$deploy_dir/nginx/maxiems.conf.template" || fail 'OpenEMS WebSocket proxy must target the appliance-local Edge root path'
grep -Fq 'proxy_set_header Upgrade $http_upgrade;' "$deploy_dir/nginx/maxiems.conf.template" || fail 'OpenEMS WebSocket upgrade forwarding is missing'
grep -Fq 'location /rest/' "$deploy_dir/nginx/maxiems.conf.template" || fail 'same-origin BMS REST proxy is missing'
grep -Fq 'proxy_pass http://127.0.0.1:8888;' "$deploy_dir/nginx/maxiems.conf.template" || fail 'BMS REST proxy must target the appliance-local service'
if grep -Fq '~^.+$' "$deploy_dir/nginx/maxiems.conf.template"; then
    fail 'MaxiEMS Nginx site must not capture unrelated administrator-owned host names'
fi
grep -Fq -- '--resume-incomplete' "$deploy_dir/install.sh" || fail 'partial-install resume option is missing'
grep -Fq 'deployment-complete' "$deploy_dir/uninstall.sh" || fail 'uninstall must remove the completion marker'
if grep -R -E '(BmsDatabaseImpl|PlatformAuthenticationServiceImpl|ctrlApiWebsocket0)' "$deploy_dir/config-seed" >/dev/null; then
    fail 'bootstrap ConfigAdmin records must be generated, not included in the portable seed'
fi
echo 'Appliance bootstrap deployment checks passed.'
