#!/usr/bin/env bash
set -euo pipefail
release_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
(cd "$release_root" && sha256sum -c SHA256SUMS)
[[ -L /opt/maxiems/current ]] || { echo 'Missing /opt/maxiems/current.' >&2; exit 1; }
[[ -x /usr/local/sbin/maxiems-netcfg ]] || { echo 'Missing maxiems-netcfg helper.' >&2; exit 1; }
systemctl is-enabled --quiet maxiems-edge.service
systemctl is-active --quiet maxiems-edge.service
echo 'MaxiEMS release integrity and Edge service checks passed.'
