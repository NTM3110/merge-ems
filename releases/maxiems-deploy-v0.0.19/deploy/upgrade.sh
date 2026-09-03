#!/usr/bin/env bash
# Upgrade using the release containing this script; state, logs, and config persist.
set -euo pipefail
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
frontend_mode=''
for argument in "$@"; do
	case "$argument" in
	--server-only)
		[[ -z "$frontend_mode" ]] || { echo 'Use only one of --server-only or --kiosk.' >&2; exit 2; }
		frontend_mode=server-only
		;;
	--kiosk)
		[[ -z "$frontend_mode" ]] || { echo 'Use only one of --server-only or --kiosk.' >&2; exit 2; }
		frontend_mode=kiosk
		;;
	*) echo 'Usage: upgrade.sh [--server-only|--kiosk]' >&2; exit 2 ;;
	esac
done

if [[ ! -e /opt/maxiems/current && ! -d /etc/maxiems/config && ! -e /etc/systemd/system/maxiems-edge.service ]]; then
	printf '%s\n' 'No existing MaxiEMS installation detected; run deploy/install.sh instead.' >&2
	exit 2
fi
complete_marker=/var/lib/maxiems/deployment-complete
edge_load_state=$(systemctl show -p LoadState --value maxiems-edge.service 2>/dev/null || true)
legacy_complete=false
if [[ "$edge_load_state" == loaded ]]; then
	legacy_complete=true
fi
if [[ ! -f "$complete_marker" && "$legacy_complete" != true ]]; then
	printf '%s\n' 'Incomplete MaxiEMS installation detected; run deploy/install.sh --resume-incomplete [--server-only|--kiosk] instead.' >&2
	exit 2
fi
[[ "$edge_load_state" == loaded ]] || { echo 'Completed installation has no loaded maxiems-edge.service unit.' >&2; exit 1; }

# Migrations deliberately run only on the upgrade path. The runner discovers
# every packaged numbered migration and aborts this chain on the first failure.
# Stop once before any current or future migration can mutate runtime config;
# individual migrations may repeat this defensively when used by test harnesses.
if systemctl is-active --quiet maxiems-edge.service; then
	systemctl stop maxiems-edge.service
fi
bash "$script_dir/run-migrations.sh"
# Do not call install.sh: upgrades deliberately use the shared low-level
# deploy library so the fresh-install safety gate cannot block v5 upgrades.
bash "$script_dir/lib/deploy-release.sh" upgrade "$frontend_mode"
bash "$script_dir/verify.sh"

echo 'MaxiEMS upgrade and verification complete. No reboot was performed.'
