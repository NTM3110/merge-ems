#!/usr/bin/env bash
# Fresh-device installer. Existing MaxiEMS appliances must use upgrade.sh so
# migrations and retained releases/configuration are never bypassed.
set -euo pipefail

[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
resume_incomplete=false
frontend_mode=''
for argument in "$@"; do
	case "$argument" in
	--resume-incomplete) resume_incomplete=true ;;
	--server-only)
		[[ -z "$frontend_mode" ]] || { echo 'Use only one of --server-only or --kiosk.' >&2; exit 2; }
		frontend_mode=server-only
		;;
	--kiosk)
		[[ -z "$frontend_mode" ]] || { echo 'Use only one of --server-only or --kiosk.' >&2; exit 2; }
		frontend_mode=kiosk
		;;
	*) echo 'Usage: install.sh [--resume-incomplete] [--server-only|--kiosk]' >&2; exit 2 ;;
	esac
done

complete_marker=/var/lib/maxiems/deployment-complete
legacy_complete=false
if [[ ! -f "$complete_marker" ]] && command -v systemctl >/dev/null 2>&1 \
		&& [[ $(systemctl show -p LoadState --value maxiems-edge.service 2>/dev/null || true) == loaded ]]; then
	legacy_complete=true
fi
if [[ -f "$complete_marker" || "$legacy_complete" == true ]]; then
	printf '%s\n' 'Existing completed MaxiEMS installation detected; run deploy/upgrade.sh instead.' >&2
	exit 2
fi
partial_install=false
if [[ -e /opt/maxiems/current || -e /etc/systemd/system/maxiems-edge.service || -d /etc/maxiems/config ]]; then
	partial_install=true
fi
if [[ "$partial_install" == true && "$resume_incomplete" != true ]]; then
	printf '%s\n' 'Incomplete MaxiEMS installation detected; rerun deploy/install.sh --resume-incomplete [--server-only|--kiosk].' >&2
	exit 2
fi
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
exec bash "$script_dir/lib/deploy-release.sh" fresh "$frontend_mode"
