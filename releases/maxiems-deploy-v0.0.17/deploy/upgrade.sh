#!/usr/bin/env bash
# Upgrade using the release containing this script; state, logs, and config persist.
set -euo pipefail
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
if [[ ! -e /opt/maxiems/current && ! -d /etc/maxiems/config ]]; then
	printf '%s\n' 'No existing MaxiEMS installation detected; run deploy/install.sh instead.' >&2
	exit 2
fi

# Migrations deliberately run only on the upgrade path. The runner discovers
# every packaged numbered migration and aborts this chain on the first failure.
# Stop once before any current or future migration can mutate runtime config;
# individual migrations may repeat this defensively when used by test harnesses.
systemctl stop maxiems-edge.service
bash "$script_dir/run-migrations.sh"
# Do not call install.sh: upgrades deliberately use the shared low-level
# deploy library so the fresh-install safety gate cannot block v5 upgrades.
bash "$script_dir/lib/deploy-release.sh" upgrade
bash "$script_dir/verify.sh"

echo 'MaxiEMS upgrade and verification complete. No reboot was performed.'
