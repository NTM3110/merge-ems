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
- `complete` is true only after every expected TA and the TC produced a successful post-operation read and a calculator snapshot from the following qualifying generation is observed. Component availability and an older snapshot are not completion evidence.
- Keep traces in memory only and bound retention to 32 string entries. Do not expose credentials or serial payloads.

### 4. Validation & Error Matrix
| Condition | Result |
| --- | --- |
| Missing or blank `token` | `IllegalArgumentException("Missing token")` before authentication |
| Invalid or expired token | `SecurityException("BMS session is invalid or expired")` |
| Missing `stringIndex` | `IllegalArgumentException("Missing stringIndex")` |
| No trace for valid index | successful response with `trace: null` |
| TA/TC/calculator not active or no reading | successful response with pending milestones; no lifecycle retry or mutation |

### 5. Good/Base/Bad Cases
- Good: all expected TA units and TC read successfully, then a later calculator snapshot produces `complete: true`.
- Base: immediately after creation, `configAdminCompletedAt` can be set while TA/TC milestones remain `null` and `complete` remains false.
- Bad: treating component activation, a partially successful TA set, or a snapshot that predates complete reads as ready.

### 6. Tests Required
- Lifecycle create/update test: assert a unique trace starts before ConfigAdmin work and retains the operation and expected units.
- Observer test: assert partial TA data leaves missing units pending, communication failures appear in `failedTaIds`, and all failures do not mark completion.
- Completion test: assert complete TA/TC reads alone remain incomplete until a strictly later calculator snapshot sequence is available.
- API test: assert authentication is required and missing traces serialize as JSON `null`.
- Frontend test: assert polling stops only when `complete` becomes true and pending phases display without claiming readiness.

### 7. Wrong vs Correct
#### Wrong
```java
if (componentsAvailable) {
    trace.complete = true;
}
```

#### Correct
```java
if (successful.size() == trace.definition.cellQty() && "SUCCESS".equals(trace.tcState)) {
    trace.completeReadAt = now;
    trace.minimumCalculatorSequence = snapshot == null ? 0 : snapshot.sequence() + 1;
}
if (snapshot != null && snapshot.sequence() >= trace.minimumCalculatorSequence
        && trace.completeReadAt != null) {
    trace.complete = true;
}
```
