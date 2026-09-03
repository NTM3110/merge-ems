#!/usr/bin/env bash
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
runner="$script_dir/../run-migrations.sh"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
touch "$work/.maxiems-migration-runner-test-root"

fail() {
	echo "FAIL: $*" >&2
	exit 1
}

run_runner() {
	MAXIEMS_MIGRATION_RUNNER_TEST_MODE=true bash "$runner" --migration-dir "$1"
}

if bash "$runner" --migration-dir "$work" >/dev/null 2>&1; then
	fail 'test migration path was accepted without guarded test mode'
fi

mkdir "$work/ordered"
cat > "$work/ordered/010-last.sh" <<EOF
printf '%s\n' 010 >> "$work/order.log"
EOF
cat > "$work/ordered/002-first.sh" <<EOF
printf '%s\n' 002 >> "$work/order.log"
EOF
run_runner "$work/ordered"
[[ $(<"$work/order.log") == $'002\n010' ]] || fail 'migrations did not execute in LC_ALL=C lexical order'

mkdir "$work/validate-only"
cat > "$work/validate-only/001-must-not-run.sh" <<EOF
printf '%s\n' ran > "$work/validate-only.log"
EOF
MAXIEMS_MIGRATION_RUNNER_TEST_MODE=true bash "$runner" \
	--migration-dir "$work/validate-only" --validate-only >/dev/null
[[ ! -e "$work/validate-only.log" ]] || fail 'validate-only executed a migration'

mkdir "$work/syntax-first"
cat > "$work/syntax-first/001-would-run.sh" <<EOF
printf '%s\n' ran > "$work/syntax-first.log"
EOF
printf 'if\n' > "$work/syntax-first/002-invalid.sh"
if run_runner "$work/syntax-first" >/dev/null 2>&1; then
	fail 'invalid migration syntax was accepted'
fi
[[ ! -e "$work/syntax-first.log" ]] || fail 'migration ran before every script passed syntax validation'

mkdir "$work/duplicate"
printf 'exit 0\n' > "$work/duplicate/001-one.sh"
printf 'exit 0\n' > "$work/duplicate/001-two.sh"
if run_runner "$work/duplicate" >/dev/null 2>&1; then
	fail 'duplicate migration order was accepted'
fi

mkdir "$work/failure"
cat > "$work/failure/001-before.sh" <<EOF
printf '%s\n' before >> "$work/failure.log"
EOF
cat > "$work/failure/002-fail.sh" <<'EOF'
exit 17
EOF
cat > "$work/failure/003-after.sh" <<EOF
printf '%s\n' after >> "$work/failure.log"
EOF
set +e
(run_runner "$work/failure" && printf '%s\n' install > "$work/install.log")
status=$?
set -e
[[ $status -eq 17 ]] || fail "runner did not return the failing migration status: $status"
[[ $(<"$work/failure.log") == before ]] || fail 'migration after failure was executed'
[[ ! -e "$work/install.log" ]] || fail 'install behavior continued after migration failure'

mkdir "$work/empty"
empty_output=$(run_runner "$work/empty")
[[ "$empty_output" == 'No packaged ConfigAdmin migrations to run.' ]] || fail 'empty migration directory was not handled intentionally'

mkdir "$work/unsafe"
ln -s "$work/ordered/002-first.sh" "$work/unsafe/001-linked.sh"
if run_runner "$work/unsafe" >/dev/null 2>&1; then
	fail 'symlink migration was accepted'
fi

mkdir "$work/malformed"
cat > "$work/malformed/not-numbered.sh" <<'EOF'
exit 0
EOF
if run_runner "$work/malformed" >/dev/null 2>&1; then
	fail 'non-numbered migration was accepted'
fi

mkdir "$work/bad-width"
printf 'exit 0\n' > "$work/bad-width/01-short.sh"
if run_runner "$work/bad-width" >/dev/null 2>&1; then
	fail 'non-fixed-width migration order was accepted'
fi

mkdir "$work/no-marker"
mkdir "$work/no-marker/migrations"
if MAXIEMS_MIGRATION_RUNNER_TEST_MODE=true bash "$runner" --migration-dir "$work/no-marker/migrations" >/dev/null 2>&1; then
	fail 'test migration path without a guard marker was accepted'
fi

echo 'Generic migration runner tests passed.'
