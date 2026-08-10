# Integration Handoff

## Completed

- BMS snapshot/calculation, platform auth/PostgreSQL, maintenance, serial,
  network, GPIO/reboot, and Svelte UI migration work is present from baseline
  commit `0b75c0cb` and subsequent uncommitted source work.
- `v0.0.6` was built and checksum-verified with fresh-only `install.sh`,
  existing-only `upgrade.sh`, shared deployment library, AArch64 wvkbd package,
  Sway keyboard controller, constrained helper/API, and all-input normal/dialer
  handling.
- `v0.0.7` was built and checksum-verified with `platformReady`, platform auth
  unit tests, frontend readiness monitor, login warning, retry/timeout behavior,
  and keyboard suppression while unavailable.
- Focused Java compilation, platform tests, deployment tests, `npm run check`,
  and `npm run build` passed during the delivered release builds. Existing Svelte
  warnings and unrelated EDMI/DLMS `testEdge` failures remain.

## Child Work

Future independently verifiable work belongs in child tasks:

1. Chromium/Nginx startup supervision: wait for a valid static SPA before
   launching Chromium and recover from static server failures without hiding the
   frontend readiness warning.
2. Target deployment verification: use local console or restored SSH to verify
   `v0.0.7` upgrade, keyboard switching, readiness transition, and fresh install.
3. Edge test-suite remediation: classify and resolve/skip the unrelated
   EDMI/DLMS failures needed for a green `testEdge` run.

## Final Parent Check

Before proposing commits, run one full-scope check over `maxiems`,
`maxicom-bms-svelte`, and `deploy`. Confirm all release checksums, platform
tests, deployment script tests, Svelte checks/build, and known blockers. Do not
stage generated RRD/runtime or UI `dist/` changes.
