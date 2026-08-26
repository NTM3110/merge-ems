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
shift
reuse_runtime_from=''
while (( $# > 0 )); do
    case "$1" in
    --reuse-runtime-from)
        (( $# >= 2 )) || { echo '--reuse-runtime-from requires a release directory.' >&2; exit 2; }
        reuse_runtime_from=$2
        shift 2
        ;;
    *) printf 'Unknown option: %s\n' "$1" >&2; exit 2 ;;
    esac
done
if [[ -n "$reuse_runtime_from" ]]; then
    reuse_runtime_from=$(cd -- "$reuse_runtime_from" && pwd)
fi

release_root="$repo_root/releases/maxiems-deploy-$version"
edge_jar="$repo_root/maxiems/build/openems-edge.jar"
ui_dist="$repo_root/maxicom-frontend/build"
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
    "$repo_root/maxiems/io.openems.edge.modem.4g/scripts/openems-update-modem-ppp"
    "$repo_root/maxicom-frontend/static/config/device-config.bms.example.json"
)

[[ ! -e "$release_root" ]] || {
    printf 'Release directory already exists: %s\n' "$release_root" >&2
    exit 2
}
for asset in "${deployment_assets[@]}"; do
    [[ -f "$asset" ]] || { printf 'Required deployment asset is missing: %s\n' "$asset" >&2; exit 1; }
done
ppp_helper="$repo_root/maxiems/io.openems.edge.modem.4g/scripts/openems-update-modem-ppp"
IFS= read -r ppp_helper_shebang < "$ppp_helper"
[[ "$ppp_helper_shebang" == '#!/usr/bin/python3' ]] || {
    printf 'PPP helper must use a Linux-compatible Python shebang: %s\n' "$ppp_helper" >&2
    exit 1
}
python3 - "$ppp_helper" <<'PY'
import ast
import pathlib
import sys

ast.parse(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"), filename=sys.argv[1])
PY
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
bash -n "$repo_root/deploy/install.sh"
bash -n "$repo_root/deploy/upgrade.sh"
bash -n "$repo_root/deploy/uninstall.sh"
bash -n "$repo_root/deploy/lib/deploy-release.sh"
bash "$repo_root/deploy/tests/test-appliance-bootstrap.sh"
bash "$repo_root/deploy/run-migrations.sh" --validate-only
bash "$repo_root/deploy/tests/test-003-add-modbus2-dual-wan.sh"
bash "$repo_root/deploy/tests/test-migration-runner.sh"
bash "$repo_root/deploy/tests/test-keyboard-deployment.sh"

runtime_source_version=''
if [[ -n "$reuse_runtime_from" ]]; then
    [[ -f "$reuse_runtime_from/BUILD-METADATA" && -f "$reuse_runtime_from/SHA256SUMS" \
        && -d "$reuse_runtime_from/edge" && -d "$reuse_runtime_from/helpers" ]] || {
        printf 'Runtime source is not a complete release: %s\n' "$reuse_runtime_from" >&2
        exit 1
    }
    runtime_source_version=$(awk -F= '$1 == "version" { print $2; exit }' "$reuse_runtime_from/BUILD-METADATA")
    [[ "$runtime_source_version" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || {
        printf 'Runtime source has invalid version metadata: %s\n' "$reuse_runtime_from" >&2
        exit 1
    }
    printf 'Verifying runtime source %s...\n' "$runtime_source_version"
    (cd "$reuse_runtime_from" && sha256sum -c SHA256SUMS)
    if find "$reuse_runtime_from/edge" "$reuse_runtime_from/helpers" -mindepth 1 ! -type d ! -type f -print -quit | grep -q .; then
        printf 'Runtime source contains an unchecked non-regular entry in edge/ or helpers/: %s\n' "$reuse_runtime_from" >&2
        exit 1
    fi
    while IFS= read -r -d '' runtime_file; do
        runtime_relative=.${runtime_file#"$reuse_runtime_from"}
        awk -v expected="$runtime_relative" 'substr($0, 67) == expected { found = 1 } END { exit !found }' \
            "$reuse_runtime_from/SHA256SUMS" || {
            printf 'Runtime file is not covered by the source checksum manifest: %s\n' "$runtime_relative" >&2
            exit 1
        }
    done < <(find "$reuse_runtime_from/edge" "$reuse_runtime_from/helpers" -type f -print0)
else
    printf 'Building OpenEMS Edge...\n'
    (cd "$repo_root/maxiems" && ./gradlew buildEdge --no-daemon)
    [[ -f "$edge_jar" ]] || { printf 'Edge JAR was not produced: %s\n' "$edge_jar" >&2; exit 1; }
fi

printf 'Checking and building MaxiCom frontend with the BMS profile...\n'
(cd "$repo_root/maxicom-frontend" && npm run check)
(cd "$repo_root/maxicom-frontend" && env -u VITE_OPENEMS_WS_URL npm run build)
[[ -d "$ui_dist" ]] || { printf 'UI build directory was not produced: %s\n' "$ui_dist" >&2; exit 1; }

mkdir -p "$release_root"/{edge,ui,helpers}
install -m 0644 "$repo_root/release.txt" "$release_root/release.txt"
if [[ -n "$reuse_runtime_from" ]]; then
    cp -a "$reuse_runtime_from/edge/." "$release_root/edge/"
    cp -a "$reuse_runtime_from/helpers/." "$release_root/helpers/"
else
    install -m 0644 "$edge_jar" "$release_root/edge/openems-edge.jar"
fi
cp -a "$ui_dist/." "$release_root/ui/"
install -D -m 0644 "$repo_root/maxicom-frontend/static/config/device-config.bms.example.json" \
	"$release_root/ui/config/device-config.json"
python3 - "$release_root/ui/config/device-config.json" <<'PY'
import json
import pathlib
import sys

profile = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
expected = ["dashboard", "battery-strings", "assets", "serial-tcp", "network", "calibration", "alerts", "maintenance"]
if profile.get("device", {}).get("product") != "bms":
    raise SystemExit("Deployed UI profile is not BMS")
if profile.get("navigation", {}).get("enabledItems") != expected:
    raise SystemExit("Deployed BMS navigation does not match device-config.bms.example.json")
PY
if [[ -z "$reuse_runtime_from" ]]; then
    install -m 0750 "$repo_root/maxiems/scripts/netcfg.sh" "$release_root/helpers/maxiems-netcfg"
    install -m 0750 "$repo_root/maxiems/scripts/maxiems-wifi" "$release_root/helpers/maxiems-wifi"
    install -m 0750 "$repo_root/maxiems/scripts/maxiems-gpio" "$release_root/helpers/maxiems-gpio"
    install -m 0750 "$repo_root/maxiems/scripts/maxiems-keyboard" "$release_root/helpers/maxiems-keyboard"
    install -m 0755 "$repo_root/maxiems/scripts/maxiems-keyboard-controller" "$release_root/helpers/maxiems-keyboard-controller"
    install -m 0755 "$repo_root/scripts/wvkbd-mobintl" "$release_root/helpers/wvkbd-mobintl"
    install -m 0750 "$repo_root/maxiems/io.openems.edge.modem.4g/scripts/openems-update-modem-ppp" \
		"$release_root/helpers/openems-update-modem-ppp"
fi
cp -a "$repo_root/deploy" "$release_root/deploy"

git_revision=$(git -C "$repo_root" rev-parse HEAD 2>/dev/null || printf 'unknown')
build_time=$(date -u +%Y-%m-%dT%H:%M:%SZ)
edge_build_metadata='./gradlew buildEdge --no-daemon'
if [[ -n "$reuse_runtime_from" ]]; then
    edge_build_metadata="reused verified runtime from $runtime_source_version"
fi
cat > "$release_root/BUILD-METADATA" <<EOF
version=$version
git_revision=$git_revision
built_at_utc=$build_time
edge_build_command=$edge_build_metadata
ui_source=maxicom-frontend
ui_check_command=npm run check
ui_build_command=npm run build
ui_websocket_url=ws(s)://browser-host/openems -> 127.0.0.1:8085
EOF
if [[ -n "$reuse_runtime_from" ]]; then
    printf 'runtime_source_version=%s\n' "$runtime_source_version" >> "$release_root/BUILD-METADATA"
fi

(cd "$release_root" && LC_ALL=C find . -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS)
printf 'Created deployment bundle: %s\n' "$release_root"
