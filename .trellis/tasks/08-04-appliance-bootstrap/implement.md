# Appliance Bootstrap Implementation Plan

1. Add deployment environment defaults for PostgreSQL and the bootstrap UI
   account, with safe validation for generated Felix values.
2. Add phase logging and a failure handler to fresh/install-upgrade deployment
   paths without logging secrets.
3. Install/start PostgreSQL when absent; idempotently create the configured
   role/database without changing existing role credentials.
4. Generate only missing database, authentication, and WebSocket ConfigAdmin
   files; retain all existing configuration.
5. Require an Edge restart to succeed, emit bounded Edge diagnostics on failure,
   and verify schema availability after start where feasible.
6. Update deployment documentation and validation tests for package bootstrap,
   default credentials, generated records, logging, and retained upgrade state.
7. Build `v0.0.13` as a new immutable release and verify checksums.

## Validation

- `bash -n deploy/install.sh deploy/upgrade.sh deploy/lib/deploy-release.sh`
- Deployment unit tests and `deploy/verify.sh` against the packaged release.
- `./gradlew buildEdge --no-daemon` in `maxiems`.
- `npm run build` in `maxicom-bms-svelte`.
- Fresh Ubuntu/ARM64 verification when target access is available: PostgreSQL
  service, `maxiems` database connection, BMS schema, Edge active state,
   WebSocket on `8085`, and login as `admin` / `admin`.

## Risk Points

- Do not reset existing production credentials during upgrade.
- Do not write passwords to terminal, journal output, or deployment logs.
- APT remains network-dependent; offline package bundling is explicitly deferred.
