# MaxiEMS BMS Migration Integration

## Objective

Complete and hand off the OpenMUC/MaxiMUC-to-OpenEMS BMS migration while
maintaining a reproducible Ubuntu 24.04 ARM64 kiosk deployment. This parent task
records cross-layer contracts and release readiness; remaining independently
verifiable work is tracked in child tasks.

## Confirmed requirements

- Preserve TA/TC component IDs and keep calculation in `controller.tools`; JSON
  APIs read published data and must not recalculate it.
- Publish atomic BMS snapshots with per-channel last-known-value retention and a
  60-second stale/N/A policy.
- Use PostgreSQL schema `bms`, token-based JSON-RPC, and narrowly scoped
  root-owned helpers for maintenance and host operations.
- Maintain three serial BMS bridges: `modbus0=/dev/ttyS1`,
  `modbus1=/dev/ttyS7`, and `modbus2=/dev/ttyS9`; preserve dual WAN configuration
  and all runtime strings on upgrade.
- Release versions use immutable `vX.Y.Z` directories. `install.sh` is
  fresh-device only; `upgrade.sh` is existing-device only and must not invoke or
  source `install.sh`.
- Package the tested AArch64 `wvkbd-mobintl` binary. A Sway-owned controller
  starts at most one normal or `-l dialer` keyboard process; Edge reaches it only
  through the constrained `bms.tools.keyboard` API and helper.
- Login and authenticated input controls must wait for `platformReady` before
  sending credentials or keyboard requests. While unavailable, the UI shows an
  accessible retrying warning and disables these controls.
- The remaining kiosk startup child must prevent Chromium from retaining a
  localhost 404/error page while still allowing the static login warning to show
  before OpenEMS becomes ready.

## Delivered releases

- `v0.0.6`: independent fresh-install/upgrade paths, keyboard deployment and
  API, deterministic NetworkManager profiles, and desktop sidebar behavior.
- `v0.0.7`: anonymous `platformReady` RPC, bounded frontend readiness retry,
  disabled login/keyboard controls until platform authentication persistence is
  ready, and associated platform tests.

## Acceptance criteria

- [x] Edge bundles compile and resolve for the delivered keyboard/readiness
  scope; focused platform authentication tests pass.
- [x] UI `npm run check` and `npm run build` pass for delivered releases.
- [x] Release builders create and checksum-verify `v0.0.6` and `v0.0.7`.
- [x] Keyboard API/helper/controller ownership prevents more than one wvkbd
  process and keeps Wayland process creation inside Sway.
- [x] Fresh and upgrade deployment entry points are separated and tested.
- [ ] On target hardware, verify keyboard normal/dialer switching, readiness
  transition, and install/upgrade behavior.
- [ ] Implement and verify Chromium/Nginx static-startup supervision.
- [ ] Resolve or explicitly isolate unrelated EDMI/DLMS failures so `testEdge`
  can pass.

## Constraints and assumptions

OpenEMS is the runtime of record; OpenMUC is only a compatibility reference. Do
not rewrite unrelated BMS behavior during handoff. Generated RRD/runtime churn
and generated UI `dist/` output are not source changes and must not be reverted
or included in a focused source commit.
