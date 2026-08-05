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
- On update, capture the currently resolved TA, TC, and calculator object identities before deleting configurations. Reused component IDs are not replacement evidence; the old objects must never satisfy the new trace.
- TA/TC success requires every required channel `Value` to be non-null and timestamped after the trace start. A non-null retained value is not post-operation read evidence.
- `complete` is true only after every expected replacement TA and TC produced a successful post-operation read and a calculator snapshot from the following qualifying generation is observed. The snapshot `configuredCellCount` must equal `expectedCellCount`.
- While a trace exists and is incomplete, `BmsStringDataReader` returns no live aggregate or cell values. A snapshot whose `configuredCellCount` differs from the current definition is also unavailable even when its age is fresh.
- Keep traces in memory only and bound retention to 32 string entries. Do not expose credentials or serial payloads.

### 4. Validation & Error Matrix
| Condition | Result |
| --- | --- |
| Missing or blank `token` | `IllegalArgumentException("Missing token")` before authentication |
| Invalid or expired token | `SecurityException("BMS session is invalid or expired")` |
| Missing `stringIndex` | `IllegalArgumentException("Missing stringIndex")` |
| No trace for valid index | successful response with `trace: null` |
| TA/TC/calculator not active or no reading | successful response with pending milestones; no lifecycle retry or mutation |
| Old component remains resolvable under reused ID | keep the component pending until a replacement object is observed |
| Channel is non-null but its timestamp predates the operation | keep the TA/TC pending |
| Snapshot cell count differs from current definition | return N/A live values and an explicit configuration-mismatch status |
| Trace is incomplete but a matching-count snapshot exists | return N/A live values with readiness-pending status |

### 5. Good/Base/Bad Cases
- Good: all expected TA units and TC read successfully, then a later calculator snapshot produces `complete: true`.
- Base: immediately after creation, `configAdminCompletedAt` can be set while TA/TC milestones remain `null` and `complete` remains false.
- Bad: after resizing 110 cells to 10, combine ten current-definition rows with a fresh 110-cell aggregate snapshot or accept retained values from old cells 1 through 10.

### 6. Tests Required
- Lifecycle create/update test: assert a unique trace starts before ConfigAdmin work and retains the operation and expected units.
- Observer test: assert partial TA data leaves missing units pending, communication failures appear in `failedTaIds`, and all failures do not mark completion.
- Completion test: assert complete TA/TC reads alone remain incomplete until a strictly later calculator snapshot sequence is available.
- Resize test: assert old component identities and pre-operation channel timestamps cannot satisfy a 110-to-10 update.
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
if (component != initialComponent && valueTimestamp > trace.startedAt
        && successful.size() == trace.definition.cellQty() && "SUCCESS".equals(trace.tcState)) {
    trace.completeReadAt = now;
    trace.minimumCalculatorSequence = snapshot == null ? 0 : snapshot.sequence() + 1;
}
if (snapshot != null && snapshot.configuredCellCount() == trace.definition.cellQty()
        && snapshot.sequence() >= trace.minimumCalculatorSequence
        && trace.completeReadAt != null) {
    trace.complete = true;
}
```
