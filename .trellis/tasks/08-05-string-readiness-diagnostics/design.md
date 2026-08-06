# String Readiness Diagnostics Design

## Boundary

`BmsStringLifecycle` remains the operation owner. A diagnostics service records
one in-memory trace per string/generation and observes the TA/TC components and
calculator snapshot without issuing Modbus reads or changing component state.

## Trace Model

Each trace has `operationId`, `stringIndex`, generation, operation type,
expected cell count, bridge ID, started time, ConfigAdmin completion time, first
TC/TA success times, complete-read time, calculator snapshot time, and current
successful/pending/failed TA IDs. It also records bounded failure/restart
counters. The service retains only recent traces in memory.

## Completion Semantics

With differential reconciliation, lifecycle supplies the IDs whose existing
configuration and Java object are intentionally retained. A trace is complete
when every expected retained or newly created TA object, the TC, and calculator
are resolved together, followed by a later matching-shape snapshot from that
ready component set. Newly added/replaced IDs still reject pre-operation object
identities. The first all-components-ready observation sets
a snapshot-sequence barrier, so a matching snapshot already present at that
observation cannot qualify. If availability is lost before acceptance, the
barrier is re-established on the next ready transition. Non-retained old
component identities, pre-operation snapshots, and shape mismatches remain
blocked.

When a retained calculator is modified, its snapshot and local sequence reset.
If the observer sees the sequence regress, it rebases the barrier on that first
post-reset matching snapshot and requires one further publication. This avoids
waiting forever behind the old sequence while never exposing the reset snapshot
on the same observation.

## Differential Lifecycle

TA and TC factory records receive the exact PID/bridge-specific `Modbus.target`
in their first update. Updates build a deterministic plan: retain common cells,
create only additions, delete only excess cells, and update TA/TC/calculator
records only when intended properties differ. Failure rollback removes created
records, restores updated properties, and recreates successfully deleted excess
records with a target generated for the replacement PID. Full delete attempts
all matching records and verifies none remain.

Fresh TA/TC channel evidence remains an independent diagnostic: successful,
pending, and failed TA IDs and TC state continue to update, and
`completeReadAt` is set only after every TA and TC has a fresh successful read.
It is not a snapshot exposure barrier, so even zero fresh TA successes may yield
a warning-only partial snapshot after replacement component readiness.

## API And UI

Add an authenticated read-only `bms.tools.strings.readiness` route. The String
page polls it while a trace is active and renders elapsed time, component
progress, and the latest completed phase. It remains diagnostic-only: no
timeout, rollback, or lifecycle change is introduced in this task.

## Measurement Gates

Target validation runs a small-string and production-size creation plus the
supported update cases. The report attributes the largest time interval to one
of ConfigAdmin/activation, Modbus/read, calculator, or UI delivery before any
optimization is designed.
