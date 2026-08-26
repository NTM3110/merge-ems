#!/usr/bin/env bash
# Stop every OpenEMS Edge process launched from this workspace's maxiems directory.
#
# This intentionally does not use `pkill java`: a matching process must both run
# openems-edge.jar and have this project's maxiems directory as its working directory.

set -euo pipefail

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
project_root="$(cd -- "$script_dir/.." && pwd -P)"
edge_dir="$project_root/maxiems"

if [[ ! -d "$edge_dir" ]]; then
	echo "Expected OpenEMS directory does not exist: $edge_dir" >&2
	exit 1
fi

declare -a targets=()

while IFS= read -r pid; do
	[[ -n "$pid" ]] || continue
	working_dir="$(readlink -f -- "/proc/$pid/cwd" 2>/dev/null || true)"
	[[ "$working_dir" == "$edge_dir" ]] || continue

	command_line="$(tr '\0' ' ' < "/proc/$pid/cmdline" 2>/dev/null || true)"
	[[ "$command_line" == *"java -jar ./build/openems-edge.jar"* ]] || continue
	targets+=("$pid")
done < <(pgrep -x java || true)

if ((${#targets[@]} == 0)); then
	echo "No OpenEMS Edge process is running from $edge_dir."
	exit 0
fi

echo "Stopping OpenEMS Edge process(es) from $edge_dir: ${targets[*]}"
kill -TERM "${targets[@]}"

for _ in {1..5}; do
	remaining=()
	for pid in "${targets[@]}"; do
		if kill -0 "$pid" 2>/dev/null; then
			remaining+=("$pid")
		fi
	done
	((${#remaining[@]} == 0)) && break
	sleep 1
done

if ((${#remaining[@]} > 0)); then
	echo "Force-stopping remaining OpenEMS Edge process(es): ${remaining[*]}" >&2
	kill -KILL "${remaining[@]}"
fi

echo "OpenEMS Edge stopped."
