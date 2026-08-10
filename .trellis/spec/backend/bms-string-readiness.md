# BMS String Readiness Diagnostics

## Scenario: Observe post-lifecycle readiness

### 1. Scope / Trigger
- Trigger: `bms.tools.strings.readiness` is an authenticated cross-layer JSON-RPC contract from the string page to the Edge lifecycle observer.
- The observer measures existing TA, TC, and calculator components only. It must never create components, issue Modbus requests, change component state, or change lifecycle behavior.
- `BmsStringLifecycle` starts a trace before `CREATE` or `UPDATE` and marks ConfigAdmin completion only after all factory configurations were written.

### 2. Signatures
- JSON-RPC method: `bms.tools.strings.readiness`.
- Request: `{ "token": string, "stringIndex": number }`.
- Response: `{ "trace": StringReadinessTrace | null }`.
- Frontend client: `getStringReadiness(stringIndex: number): Promise<StringReadinessTrace | null>` in `src/lib/services/battery-string.ts`.

### 3. Contracts
- `trace` is `null` when no create/update trace exists for the requested string.
- A trace contains `operationId`, `stringIndex`, `generation`, `operation`, `expectedCellCount`, `bridgeId`, `startedAt`, nullable milestone timestamps, `complete`, TA ID lists, `tcState`, and failure counters.
- Timestamp values are Unix epoch milliseconds. `successfulTaIds`, `pendingTaIds`, and `failedTaIds` use Modbus unit IDs, not cell indices.
- On update, lifecycle explicitly identifies configurations retained by differential reconciliation. Their current TA/TC/calculator Java objects may satisfy component availability. For newly added or replaced IDs, capture and reject pre-operation identities; reused IDs alone are not replacement evidence.
- TA/TC success requires every required channel `Value` to be non-null and timestamped after the trace start. A non-null retained value is not post-operation read evidence. Successful, pending, and failed reads remain diagnostics and do not gate partial snapshot exposure.
- `componentsAvailableAt` is set only after every expected replacement TA object, the replacement TC, and the replacement calculator resolve together. Old objects under reused IDs are not available-generation evidence.
- The first all-components-available observation establishes a calculator sequence barrier. `complete` becomes true only for a later snapshot from that ready component set whose `capturedAt` is not before the trace and whose `configuredCellCount` equals `expectedCellCount`. If availability or component identity changes before acceptance, establish a new barrier.
- If a retained calculator's `@Modified` reset causes its matching snapshot sequence to regress, rebase the barrier on the first observed post-reset snapshot and require one additional matching publication. Do not wait for the old sequence and do not accept the rebasing snapshot immediately.
- `completeReadAt` remains independent: it is set only after every expected TA and TC produced successful post-operation reads. A trace may expose a warning-bearing partial snapshot and become `complete` while `completeReadAt` is still null.
- `OsgiValidateWorker` restart eligibility is based on both repeated observations and monotonic elapsed time. ConfigAdmin-triggered scans must not bypass the five-minute initial activation grace; this prevents bulk factory creation and validator-generated updates from forming a restart feedback loop.
- A restart candidate that becomes available is removed immediately. If it later disappears again, its observation count and activation grace start over.
- While a trace exists and is incomplete, `BmsStringDataReader` returns no live aggregate or cell values. A snapshot whose `configuredCellCount` differs from the current definition is also unavailable even when its age is fresh.
- Keep traces in memory only and bound retention to 32 string entries. Do not expose credentials or serial payloads.

### 4. Validation & Error Matrix
| Condition | Result |
| --- | --- |
| Missing or blank `token` | `IllegalArgumentException("Missing token")` before authentication |
| Invalid or expired token | `SecurityException("BMS session is invalid or expired")` |
| Missing `stringIndex` | `IllegalArgumentException("Missing stringIndex")` |
| No trace for valid index | successful response with `trace: null` |
| TA, TC, or calculator replacement object is unavailable | keep snapshot exposure pending; no lifecycle retry or mutation |
| Old component remains resolvable for a newly added/replaced ID | keep the component pending until a replacement object is observed |
| Explicitly retained configuration keeps the same Java object | count it as component-ready while preserving independent fresh-read diagnostics |
| Retained calculator sequence resets after modification | rebase on the reset snapshot and wait for the next matching publication |
| Channel is non-null but its timestamp predates the operation | keep the TA/TC pending |
| Snapshot cell count differs from current definition | return N/A live values and an explicit configuration-mismatch status |
| Matching snapshot already exists when all replacement objects first resolve | establish the sequence barrier and wait for a later generation |
| All replacement objects resolve but TA reads are partial or absent | accept only a subsequent matching post-operation snapshot; preserve TA pending/failed diagnostics and snapshot cell warnings |
| Component disappears or its object identity changes before snapshot acceptance | reset the sequence barrier and wait for the ready replacement set plus a later generation |
| ConfigAdmin events trigger repeated validator scans during bulk activation | do not restart before both the observation threshold and five-minute monotonic grace are satisfied |
| Restart candidate becomes available, then disappears again | discard the old candidate state and begin a new grace period |

### 5. Good/Base/Bad Cases
- Good: all replacement TA, TC, and calculator objects resolve, then a later matching calculator snapshot produces `complete: true`; healthy and unavailable cells retain their snapshot values and warnings.
- Base: immediately after creation, `configAdminCompletedAt` can be set while TA/TC milestones remain `null` and `complete` remains false.
- Partial: all replacement objects resolve with zero or some fresh TA reads; a later warning-bearing matching snapshot is exposed while `completeReadAt` remains null.
- Bad: after resizing 110 cells to 10, combine ten current-definition rows with a fresh 110-cell aggregate snapshot or accept retained values from old cells 1 through 10.

### 6. Tests Required
- Lifecycle create/update test: assert a unique trace starts before ConfigAdmin work and retains the operation and expected units.
- Observer test: assert partial TA data leaves missing units pending and communication failures appear in `failedTaIds` without preventing a later partial snapshot after component readiness.
- Completion test: assert all replacement objects alone remain incomplete until a strictly later calculator snapshot sequence is available; complete fresh reads remain a separate milestone.
- Zero-read test: assert a warning-only matching snapshot can complete after all replacement objects resolve while `completeReadAt` remains null.
- Transition test: assert missing components, changed component identities, and failed calculator snapshot inspection re-establish or defer the sequence barrier.
- Resize test: assert old component identities and pre-operation channel timestamps cannot satisfy a 110-to-10 update.
- Differential-update test: assert explicitly retained objects can satisfy component availability, while added/replaced objects still reject old identities.
- Sequence-reset test: assert a retained modified calculator can complete after sequence reset without exposing the rebasing snapshot.
- Validator test: assert rapid ConfigAdmin-triggered observations cannot make a missing component restart-eligible before the five-minute grace.
- Validator reset test: assert a candidate that disappears loses its prior observations and elapsed grace.
- Shape test: assert a 110-cell snapshot against a 10-cell definition exposes no aggregate or cell live values.
- Pending-operation test: assert even a matching 10-cell snapshot remains hidden until readiness completes.
- API test: assert authentication is required and missing traces serialize as JSON `null`.
- Frontend test: assert polling stops only when `complete` becomes true and pending phases display without claiming readiness.

### 7. Wrong vs Correct
#### Wrong
```java
if (channel.get() != null) {
    trace.complete = true;
}
```

#### Correct
```java
if (allReplacementObjectsAvailable && !trace.snapshotGateEstablished) {
    trace.minimumCalculatorSequence = matching(snapshot)
            ? snapshot.sequence() + 1 : 0;
    trace.snapshotGateEstablished = true;
}
if (snapshot != null && snapshot.configuredCellCount() == trace.definition.cellQty()
        && snapshot.sequence() >= trace.minimumCalculatorSequence
        && snapshot.capturedAt() >= trace.startedAt
        && allReplacementObjectsAvailable) {
    trace.complete = true;
}
if (successful.size() == trace.definition.cellQty()
        && "SUCCESS".equals(trace.tcState)) {
    trace.completeReadAt = now;
}
```

#### Wrong
```java
if (++missingObservations >= 3) {
    configuration.update(configuration.getProperties());
}
```

ConfigAdmin events can trigger three observations in the same second and make
the validator rewrite components that are still normally activating.

#### Correct
```java
if (missingObservations >= 3
        && nowNanos - firstObservedAtNanos >= INITIAL_ACTIVATION_GRACE_NANOS) {
    configuration.update(configuration.getProperties());
}
```
