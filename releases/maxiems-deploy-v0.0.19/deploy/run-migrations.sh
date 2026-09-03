#!/usr/bin/env bash
# Discover and run all packaged ConfigAdmin migrations in deterministic order.
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
migration_dir="$script_dir/migrations"
test_mode=${MAXIEMS_MIGRATION_RUNNER_TEST_MODE:-false}
validate_only=false

while (( $# > 0 )); do
	case "$1" in
	--validate-only)
		validate_only=true
		shift
		;;
	--migration-dir)
		[[ "$test_mode" == true ]] || { echo '--migration-dir is available only in guarded test mode.' >&2; exit 2; }
		(( $# >= 2 )) || { echo 'Missing value for --migration-dir.' >&2; exit 2; }
		migration_dir=$(realpath -m -- "$2")
		shift 2
		;;
	*)
		echo "Unknown migration runner argument: $1" >&2
		exit 2
		;;
	esac
done

if [[ "$test_mode" == true && "$migration_dir" != "$script_dir/migrations" ]]; then
	test_root=$(dirname "$migration_dir")
	[[ -f "$test_root/.maxiems-migration-runner-test-root" && ! -L "$test_root/.maxiems-migration-runner-test-root" ]] || {
		echo 'Guarded test migration directory requires a test-root marker.' >&2
		exit 2
	}
fi

[[ -d "$migration_dir" && ! -L "$migration_dir" ]] || {
	echo "Migration directory is missing or unsafe: $migration_dir" >&2
	exit 1
}

shopt -s nullglob
entries=("$migration_dir"/*.sh)
shopt -u nullglob
migrations=()
declare -A migration_orders=()
for entry in "${entries[@]}"; do
	name=$(basename "$entry")
	[[ "$name" =~ ^([0-9]{3})-[A-Za-z0-9][A-Za-z0-9._-]*\.sh$ ]] || {
		echo "Migration name must use NNN-description.sh format: $entry" >&2
		exit 1
	}
	[[ -f "$entry" && ! -L "$entry" ]] || {
		echo "Migration entry is not a regular non-symlink file: $entry" >&2
		exit 1
	}
	order=${BASH_REMATCH[1]}
	[[ -z ${migration_orders[$order]:-} ]] || {
		echo "Duplicate migration order $order: ${migration_orders[$order]} and $entry" >&2
		exit 1
	}
	migration_orders[$order]=$entry
	migrations+=("$entry")
done

if (( ${#migrations[@]} == 0 )); then
	echo 'No packaged ConfigAdmin migrations to run.'
	exit 0
fi

mapfile -t migrations < <(printf '%s\n' "${migrations[@]}" | LC_ALL=C sort)
for migration in "${migrations[@]}"; do
	bash -n "$migration"
done

if [[ "$validate_only" == true ]]; then
	echo "Validated ${#migrations[@]} packaged ConfigAdmin migration(s)."
	exit 0
fi

for migration in "${migrations[@]}"; do
	echo "Running ConfigAdmin migration: $(basename "$migration")"
	bash "$migration"
done
