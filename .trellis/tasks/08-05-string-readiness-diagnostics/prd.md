# Diagnose BMS String Readiness Bottleneck

## Goal

Measure why a BMS string takes a long time to provide complete data after
creation or supported reconfiguration, and identify the dominant bottleneck
before changing component lifecycle behavior.

## Scope

- Instrument `bms.tools.strings.create` and `bms.tools.strings.update` with an
  operation ID and timings from request through usable calculator snapshot.
- Cover new-string creation, metadata/threshold updates, serial-bridge changes,
  cell-count increase, and cell-count decrease.
- Preserve `startTaUnitId`; start-address changes are out of scope.
- Measure ConfigAdmin work, component availability, first TA/TC read, complete
  TA/TC read coverage, calculator snapshot publication, retry/failure counts,
  and UI-visible data timing where observable.
- Provide a safe authenticated diagnostics/status API and UI view for the last
  operation per string.
- Eliminate the measured ConfigAdmin activation storm by writing exact initial
  TA/TC `Modbus.target` filters and reconciling string configurations
  differentially instead of deleting and recreating the complete string.
- Prevent ConfigAdmin event bursts during bulk TA creation from making the OSGi
  validator restart components that are still within the normal activation
  window.

## Requirements

- The current `bms.tools.strings.*` lifecycle remains the hardware authority for
  creating TA, TC, and calculator components.
- Reconciliation retains unchanged TA/TC/calculator configurations, creates or
  deletes only the cell-count delta, and updates only changed intended
  properties. It must preserve practical rollback and verify complete deletes.
- Every new or retained TA/TC configuration has the exact PID/bridge-specific
  `Modbus.target` in its first update or is repaired only when mismatched.
- The optimization must not change Modbus request priority, serial settings, or
  TA start IDs.
- A trace includes operation type, string index, expected cell count, bridge ID,
  timestamps, successful/pending/failed TA IDs, TC state, and failure/restart
  counters. It must not expose secrets or raw serial payloads.
- A string is diagnostically complete after all expected newly created or
  explicitly retained TA/TC/calculator objects are available, followed by a
  later matching-shape snapshot from that ready component set. Fresh TA/TC read
  coverage remains diagnostic and does not prevent a partial warning-bearing
  snapshot from being exposed.
- The UI presents progress and elapsed time without claiming that a string is
  ready before the measured completion condition.

## Acceptance Criteria

- A create/update operation produces a uniquely identified trace with all
  measurable lifecycle milestones and elapsed durations.
- The diagnostics API/UI distinguishes ConfigAdmin delay, Modbus/read delay,
  calculator delay, and UI/display delay.
- A partial or failed operation identifies pending/failed TA unit IDs and keeps
  the existing hardware configuration unchanged; partial success can expose a
  later calculator snapshot without misrepresenting the TA progress counts.
- An operation with zero fresh TA successes can expose a later warning-only
  matching snapshot once every replacement component object is available;
  `completeReadAt` remains unset until every TA and TC has fresh read evidence.
- Focused tests cover clean creation, partial TA availability, all-TA failure,
  and lifecycle update tracing.
- Focused tests cover exact initial targets, differential resize, selective
  updates, rollback, full-delete verification, retained identities, and
  calculator sequence reset after modification.
- Focused validator tests cover rapid repeated observations, elapsed activation
  grace, monotonic-clock wraparound, and candidate reset after recovery.
- A target-hardware test report identifies the dominant readiness bottleneck for
  a production-size string.

## Out Of Scope

- Changing TA start IDs.
- Batch activation, Modbus timeout tuning, or readiness timeout behavior.
- Removing `bms.tools.strings.*` or migrating the frontend to `bms.strings.*`.
