#!/usr/bin/env bash
# Build a self-contained deployment bundle. Run from any directory.
set -euo pipefail

repo_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
version=${1:-}
[[ "$version" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || {
	printf 'Invalid release version: %s\n' "$version" >&2
	printf 'Use semantic version format vX.Y.Z, for example v0.0.6.\n' >&2
	exit 2
}

release_root="$repo_root/releases/maxiems-deploy-$version"
edge_jar="$repo_root/maxiems/build/openems-edge.jar"
ui_dist="$repo_root/maxicom-bms-svelte/dist"
deployment_assets=(
    "$repo_root/release.txt"
    "$repo_root/deploy/config-seed/Bridge/Modbus/Serial/10f3b19d-e5d4-48d1-86b8-94f102874c61.config"
    "$repo_root/deploy/config-seed/Bridge/Modbus/Serial/9215b552-d840-48de-aeb9-cc142680c35a.config"
    "$repo_root/deploy/config-seed/Bridge/Modbus/Serial/4b32d79b-2d24-43ea-89a1-68e16b322ab8.config"
    "$repo_root/deploy/config-seed/io/openems/edge/bms/core/network/BmsNetworkServiceImpl.config"
    "$repo_root/deploy/config-seed/io/openems/edge/bms/core/keyboard/BmsKeyboardServiceImpl.config"
    "$repo_root/deploy/run-migrations.sh"
    "$repo_root/deploy/tests/test-003-add-modbus2-dual-wan.sh"
    "$repo_root/deploy/tests/test-migration-runner.sh"
    "$repo_root/deploy/tests/test-keyboard-deployment.sh"
    "$repo_root/deploy/tests/test-appliance-bootstrap.sh"
    "$repo_root/deploy/kiosk/maxiems-sway-kiosk.conf"
    "$repo_root/deploy/nginx/maxiems.conf.template"
    "$repo_root/maxiems/scripts/maxiems-keyboard"
    "$repo_root/maxiems/scripts/maxiems-keyboard-controller"
    "$repo_root/scripts/wvkbd-mobintl"
)

[[ ! -e "$release_root" ]] || {
    printf 'Release directory already exists: %s\n' "$release_root" >&2
    exit 2
}
for asset in "${deployment_assets[@]}"; do
    [[ -f "$asset" ]] || { printf 'Required deployment asset is missing: %s\n' "$asset" >&2; exit 1; }
done
[[ -x "$repo_root/scripts/wvkbd-mobintl" ]] || {
    printf 'AArch64 keyboard binary is not executable: %s\n' "$repo_root/scripts/wvkbd-mobintl" >&2
    exit 1
}
command -v readelf >/dev/null 2>&1 || {
    printf 'readelf is required to validate the packaged AArch64 keyboard binary.\n' >&2
    exit 1
}
readelf_header=$(readelf -h "$repo_root/scripts/wvkbd-mobintl")
[[ "$readelf_header" =~ Class:[[:space:]]+ELF64 ]] \
    && [[ "$readelf_header" =~ Machine:[[:space:]]+AArch64 ]] || {
        printf 'Keyboard binary must be a 64-bit AArch64 ELF: %s\n' "$repo_root/scripts/wvkbd-mobintl" >&2
        exit 1
    }

if [[ -d "$repo_root/deploy/config-seed/BMS" || -d "$repo_root/deploy/config-seed/Controller" ]]; then
    printf 'Deployment seed must not contain BMS string, TA/TC, or calculator configuration.\n' >&2
    exit 1
fi

printf 'Testing deployment migration assets...\n'
bash -n "$repo_root/deploy/run-migrations.sh"
bash -n "$repo_root/deploy/upgrade.sh"
bash "$repo_root/deploy/tests/test-appliance-bootstrap.sh"
bash "$repo_root/deploy/run-migrations.sh" --validate-only
bash "$repo_root/deploy/tests/test-003-add-modbus2-dual-wan.sh"
bash "$repo_root/deploy/tests/test-migration-runner.sh"
bash "$repo_root/deploy/tests/test-keyboard-deployment.sh"

printf 'Building OpenEMS Edge...\n'
(cd "$repo_root/maxiems" && ./gradlew buildEdge --no-daemon)
[[ -f "$edge_jar" ]] || { printf 'Edge JAR was not produced: %s\n' "$edge_jar" >&2; exit 1; }

printf 'Building static BMS UI...\n'
(cd "$repo_root/maxicom-bms-svelte" && env -u VITE_OPENEMS_WS_URL npm run build)
[[ -d "$ui_dist" ]] || { printf 'UI build directory was not produced: %s\n' "$ui_dist" >&2; exit 1; }

mkdir -p "$release_root"/{edge,ui,helpers}
install -m 0644 "$repo_root/release.txt" "$release_root/release.txt"
install -m 0644 "$edge_jar" "$release_root/edge/openems-edge.jar"
cp -a "$ui_dist/." "$release_root/ui/"
install -m 0750 "$repo_root/maxiems/scripts/netcfg.sh" "$release_root/helpers/maxiems-netcfg"
install -m 0750 "$repo_root/maxiems/scripts/maxiems-wifi" "$release_root/helpers/maxiems-wifi"
install -m 0750 "$repo_root/maxiems/scripts/maxiems-gpio" "$release_root/helpers/maxiems-gpio"
install -m 0750 "$repo_root/maxiems/scripts/maxiems-keyboard" "$release_root/helpers/maxiems-keyboard"
install -m 0755 "$repo_root/maxiems/scripts/maxiems-keyboard-controller" "$release_root/helpers/maxiems-keyboard-controller"
install -m 0755 "$repo_root/scripts/wvkbd-mobintl" "$release_root/helpers/wvkbd-mobintl"
cp -a "$repo_root/deploy" "$release_root/deploy"

git_revision=$(git -C "$repo_root" rev-parse HEAD 2>/dev/null || printf 'unknown')
build_time=$(date -u +%Y-%m-%dT%H:%M:%SZ)
cat > "$release_root/BUILD-METADATA" <<EOF
version=$version
git_revision=$git_revision
built_at_utc=$build_time
edge_build_command=./gradlew buildEdge --no-daemon
ui_build_command=npm run build
ui_websocket_url=ws(s)://browser-host:8085
EOF

(cd "$release_root" && LC_ALL=C find . -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS)
printf 'Created deployment bundle: %s\n' "$release_root"
