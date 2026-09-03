#!/usr/bin/env bash
# Upgrade using the release containing this script; state, logs, and config persist.
set -euo pipefail
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
"$script_dir/install.sh"
systemctl restart maxiems-edge.service
echo 'MaxiEMS upgrade complete. Existing /etc/maxiems/config was preserved; Nginx and enabled Sway kiosk assets were refreshed.'
