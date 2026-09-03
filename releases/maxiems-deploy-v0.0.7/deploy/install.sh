#!/usr/bin/env bash
# Fresh-device installer. Existing MaxiEMS appliances must use upgrade.sh so
# migrations and retained releases/configuration are never bypassed.
set -euo pipefail

[[ ${EUID:-$(id -u)} -eq 0 ]] || { echo 'Run as root.' >&2; exit 1; }
if [[ -e /opt/maxiems/current || -e /etc/systemd/system/maxiems-edge.service || -d /etc/maxiems/config ]]; then
	printf '%s\n' 'Existing MaxiEMS installation detected; run deploy/upgrade.sh instead.' >&2
	exit 2
fi
script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
exec bash "$script_dir/lib/deploy-release.sh" fresh
