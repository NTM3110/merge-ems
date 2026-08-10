# String Readiness Diagnostics Implementation Plan

1. Inspect existing component/channel hooks for reliable post-operation TA/TC
   success evidence and calculator snapshot timestamps.
2. Add a bounded in-memory readiness trace service in the BMS Core lifecycle
   path; record phase timestamps and per-component outcomes without modifying
   polling behavior.
3. Start/advance traces from create/update lifecycle operations and expose an
   authenticated read-only status RPC.
4. Add String-page progress display while a trace is active.
5. Add focused tests for trace state and incomplete/partial conditions.
6. Run controlled target measurements and write a bottleneck report before any
   reconciliation, batching, or timeout implementation.
7. Apply the controlled partial-snapshot gate: require all expected replacement
   TA objects, the replacement TC, and the replacement calculator, then accept
   only a subsequent post-operation snapshot with the expected configured cell
   count. Keep complete fresh TA/TC read coverage as an independent milestone.
8. Prepopulate every TA/TC factory configuration with its exact PID/bridge
   `Modbus.target`, and reconcile wrong retained targets only when needed.
9. Replace destructive string update with deterministic differential
   reconciliation, rollback, and verified full-delete behavior.
10. Pass retained component IDs into readiness and rebase the snapshot barrier
    safely when a retained calculator's modified callback resets its sequence.
11. Require both repeated missing-component observations and a monotonic
    five-minute activation grace before `OsgiValidateWorker` rewrites a
    configuration; reset candidate state when the component appears.
12. For every current-polarity, operating-mode, `Float/Boost`, or float-current
    baseline edit, update
    `research/phat-hien-che-do-nap-va-baseline.md` in the same change and verify
    implementation, tests, and the decision log remain synchronized.

## Validation

- Focused BMS Core/API tests for trace construction and authorization.
- `./gradlew buildEdge --no-daemon` from `maxiems`.
- `npm run check` and `npm run build` from `maxicom-bms-svelte`.
- Target test matrix: small creation, production-size creation, metadata edit,
  bridge edit, cell-count increase, and cell-count decrease.
