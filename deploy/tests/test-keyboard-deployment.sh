#!/usr/bin/env bash
set -euo pipefail

root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)
if [[ -d "$root/helpers" ]]; then
    controller="$root/helpers/maxiems-keyboard-controller"
    keyboard="$root/helpers/wvkbd-mobintl"
else
    controller="$root/maxiems/scripts/maxiems-keyboard-controller"
    keyboard="$root/scripts/wvkbd-mobintl"
fi
grep -Fqx 'exec /opt/maxiems/current/helpers/maxiems-keyboard-controller' "$root/deploy/kiosk/maxiems-sway-kiosk.conf"
grep -Fq 'Existing completed MaxiEMS installation detected' "$root/deploy/install.sh"
grep -Fq 'No existing MaxiEMS installation detected' "$root/deploy/upgrade.sh"
grep -Fq -- '--server-only' "$root/deploy/install.sh"
grep -Fq -- '--kiosk' "$root/deploy/upgrade.sh"
forbidden_entrypoint_call() {
    local caller=$1 forbidden=$2
    if grep -Eq "(^|[[:space:]])(bash|source|\\.)[[:space:]].*${forbidden//./\\.}" "$caller"; then
        echo "$(basename "$caller") must not invoke or source $(basename "$forbidden")" >&2
        exit 1
    fi
}
forbidden_entrypoint_call "$root/deploy/install.sh" upgrade.sh
forbidden_entrypoint_call "$root/deploy/upgrade.sh" install.sh
grep -Fq '/usr/local/sbin/maxiems-keyboard normal' "$root/deploy/sudoers/maxiems"
grep -Fq '/usr/local/sbin/maxiems-keyboard dialer' "$root/deploy/sudoers/maxiems"
grep -Fq '/usr/local/sbin/maxiems-keyboard hide' "$root/deploy/sudoers/maxiems"
grep -Fq '"$keyboard" -l dialer' "$controller"
grep -Fq 'stop_keyboard' "$controller"
[[ -x "$keyboard" ]]
command -v readelf >/dev/null 2>&1 || { echo 'readelf is required to validate wvkbd-mobintl' >&2; exit 1; }
keyboard_header=$(readelf -h "$keyboard")
[[ "$keyboard_header" =~ Class:[[:space:]]+ELF64 ]] \
    && [[ "$keyboard_header" =~ Machine:[[:space:]]+AArch64 ]] || {
        echo 'wvkbd-mobintl must be a 64-bit AArch64 ELF binary' >&2
        exit 1
    }
printf '%s\n' 'keyboard deployment checks passed'
