#!/usr/bin/env bash
# Upgrade using the release containing this script; state, logs, and config persist.
set -euo pipefail
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }

# Migrations deliberately run only on the upgrade path. The runner discovers
# every packaged numbered migration and aborts this chain on the first failure.
# Stop once before any current or future migration can mutate runtime config;
# individual migrations may repeat this defensively when used by test harnesses.
systemctl stop maxiems-edge.service
bash "$script_dir/run-migrations.sh"
bash "$script_dir/install.sh"
bash "$script_dir/verify.sh"

echo 'MaxiEMS upgrade and verification complete. No reboot was performed.'
