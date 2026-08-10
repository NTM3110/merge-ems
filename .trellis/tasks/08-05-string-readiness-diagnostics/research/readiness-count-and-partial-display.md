# Research: Readiness Count and Partial Display

- **Query**: Trace exactly how readiness reports `TA: 43/110 successful` and `73/110 successful`, including channel criteria, component identity, timestamps, valid/invalid semantics, and polling/update cadence; explain why the UI can show partial values and `TA unavailable` while readiness remains pending; correlate the 231.9 s and 337.2 s screenshots.
- **Scope**: internal
- **Date**: 2026-08-05

## Findings

### Files Found

| File Path | Description |
|---|---|
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringReadinessDiagnostics.java` | Computes TA/TC readiness when a caller reads the trace. |
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringLifecycle.java` | Starts traces and defines component IDs and TA Modbus unit IDs. |
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringDataReader.java` | Reads readiness and the latest calculator snapshot for the live-data response. |
| `maxiems/io.openems.edge.controller.tools/src/io/openems/edge/controller/tools/calculation/huasu/ControllerBmsHuasuTcBulkCreatorImpl.java` | Builds partial atomic snapshots, retains prior cell fields, and attaches availability warnings. |
| `maxiems/io.openems.edge.controller.tools/src/io/openems/edge/controller/tools/calculation/huasu/Helper.java` | Calculates aggregates from the non-null cell subset. |
| `maxiems/io.openems.edge.bms.huasu.ta/src/io/openems/edge/bms/huasu/ta/BmsHuasuTaImpl.java` | Maps one high-priority three-register Modbus read to TA voltage, temperature, and resistance. |
| `maxiems/io.openems.edge.bms.huasu.tc/src/io/openems/edge/bms/huasu/tc/BmsHuasuTcImpl.java` | Maps one high-priority two-register Modbus read to TC current and ambient temperature. |
| `maxiems/io.openems.edge.bms.api/src/io/openems/edge/bms/api/strings/BmsStringJsonApi.java` | Serializes readiness and live-data responses. |
| `maxicom-bms-svelte/src/lib/services/openmuc.ts` | Polls one shared live-data response every 15 seconds and maps snapshot values/warnings. |
| `maxicom-bms-svelte/src/routes/(app)/setting/string/[stringId]/+page.svelte` | Polls readiness every two seconds and renders counts, elapsed time, values, and warning labels. |

### Code Patterns

#### 1. Exact meaning of `43/110` and `73/110`

The lifecycle creates 110 TA component configurations named `bmsHuasuTa-str<index>-cell1` through `...cell110`; cell `n` has Modbus unit ID `startTaUnitId + n - 1` (`BmsStringLifecycle.java:47-55,192-196`). TC is `bmsHuasuTc-str<index>` at fixed unit 206, and the calculator is `ctrlBmsHuasuCalc-str<index>` (`BmsStringLifecycle.java:56-66,199-212`).

Every readiness RPC recomputes a new `successful` set by iterating all configured cell indices 1 through 110 (`BmsStringReadinessDiagnostics.java:84-91`). A TA contributes exactly one entry when all of these are true:

1. `ComponentManager` resolves the expected component ID (`BmsStringReadinessDiagnostics.java:91-93`).
2. On update, the resolved Java object is not the exact pre-operation object captured before deletion; object identity is compared with `==` (`BmsStringReadinessDiagnostics.java:43-52,58-63,94-97,222-224`).
3. `ModbusCommunicationFailed` is false; if true, its unit ID is put in `failed`, not `successful` (`BmsStringReadinessDiagnostics.java:98-103`).
4. Voltage, temperature, and internal-resistance channel `Value` objects are all defined and each has a timestamp strictly greater than `trace.startedAt` (`BmsStringReadinessDiagnostics.java:100-103,176-184`).

The successful set stores **Modbus unit IDs**, not cell indices: `unitId = startTaUnitId + cell - 1` (`BmsStringReadinessDiagnostics.java:89-103`). Pending is reconstructed as every expected unit ID absent from both successful and failed sets (`BmsStringReadinessDiagnostics.java:226-231`). The API serializes these sets unchanged (`BmsStringJsonApi.java:107-110`), and the UI prints `successfulTaIds.length / expectedCellCount` (`+page.svelte:528-534`). Consequently, `43/110` means exactly 43 expected TA unit IDs met all four predicates at the most recent observation; `73/110` means 30 additional unit IDs qualified by the later observation (unless some earlier successes also changed state, because the set is recomputed rather than monotonic).

A successful Modbus element update calls `channel.setNextValue(convertedValue)` (`AbstractOpenemsModbusComponent.java:327-345`). A `Value` receives `LocalDateTime.now()` when constructed (`Value.java:44-52`), exposes it via `getTimestamp()` (`Value.java:224-230`), and process-image transfer preserves that `Value` object (`AbstractReadChannel.java:116-133`). Readiness is therefore testing channel-update time, not the numeric range or physical plausibility of the measurement. Values such as zero or out-of-range numbers are readiness-valid when non-null and post-start; calculator-level `INVALID_DATA` is separate.

The three TA fields are populated by one `FC3ReadRegistersTask` over addresses `0x0001..0x0003`, at `Priority.HIGH` (`BmsHuasuTaImpl.java:102-115`). The two TC fields come from one high-priority task over `0x0003..0x0004` (`BmsHuasuTcImpl.java:100-112`). The source establishes no fixed wall-clock completion order for 110 queued unit IDs, so the screenshots do not identify which 43 or 73 units succeeded without their displayed `successfulTaIds`/`pendingTaIds` arrays or a trace payload.

#### 2. TC pending at 231.9 s and successful at 337.2 s

TC uses the same replacement-identity rule as TA. It remains `PENDING` when the old TC object is still resolved, the component is absent, or either current or ambient-temperature is null/pre-start (`BmsStringReadinessDiagnostics.java:121-142`). It is `FAILED` only when the component's debounced Modbus communication-failed state is true (`BmsStringReadinessDiagnostics.java:128-131`). It becomes `SUCCESS` only when both channel values are defined and strictly post-start (`BmsStringReadinessDiagnostics.java:132-136`).

Thus the 231.9 s screenshot (`43/110`, TC pending) records a poll where 43 TA modules had complete post-start channel updates but TC did not yet satisfy both TC predicates. The 337.2 s screenshot (`73/110`, TC success) records a later poll where 73 TA modules qualified and both TC fields qualified. TC success does not make the trace complete: `completeReadAt` requires all 110 TA successes and TC success (`BmsStringReadinessDiagnostics.java:150-161`), and final completion additionally waits for a matching-110-cell calculator snapshot at or above the following sequence gate (`BmsStringReadinessDiagnostics.java:163-170`).

`firstTaReadAt` and `firstTcReadAt` are observer wall-clock times, not the channel timestamps themselves (`BmsStringReadinessDiagnostics.java:84-85,115-119,132-136`). The trace API does not expose per-channel timestamps. The screenshot timings therefore measure when a frontend/API observation noticed each state, with polling granularity, rather than exact Modbus response times.

#### 3. Polling and visible elapsed cadence

The string page calls readiness immediately and then every 2,000 ms; it stops that interval only after `complete` is observed (`+page.svelte:73-87,114-122`). `readinessElapsed()` uses `Date.now() - startedAt` while incomplete, so the displayed 231.9 s and 337.2 s continue advancing on browser renders between backend observations (`+page.svelte:418-425`).

Live summary and cells come from a separate shared RxJS timer that fires immediately and every 15,000 ms (`openmuc.ts:12-13,174-205`). Its `getData` backend call also invokes `BmsStringDataReader.read()`, which itself calls `readinessDiagnostics.read()` (`BmsStringJsonApi.java:61-66`; `BmsStringDataReader.java:29-43`). Readiness can therefore be observed by the two-second readiness RPC and also by the 15-second live-data RPC. Summary and cells share one `shareReplay` response, so those two views are from the same live snapshot (`openmuc.ts:174-191`). There is no push update; count changes become visible on a readiness response, while value changes become visible on a live-data response.

#### 4. Why partial aggregate/cell values and `TA unavailable` can coexist

The calculator intentionally accepts a partial TA interval. For each configured cell it:

- marks `MISSING_COMPONENT`, `MODBUS_COMMUNICATION_FAILED`, or `DATA_UNAVAILABLE` and copies fields from the previous snapshot (`ControllerBmsHuasuTcBulkCreatorImpl.java:228-251`);
- marks `PARTIAL_DATA` if only some of voltage/temperature/resistance are present, retaining previous values for missing fields (`ControllerBmsHuasuTcBulkCreatorImpl.java:253-283`);
- marks `INVALID_DATA` when voltage exists but is unusable for SoC (`ControllerBmsHuasuTcBulkCreatorImpl.java:285-311`).

One usable TA is enough to publish a new snapshot, including all 110 cell slots and warning strings (`ControllerBmsHuasuTcBulkCreatorImpl.java:217-224,325-345,421-458`). Aggregate voltage sums every non-null cell value and skips nulls (`Helper.java:17-25`); averages and extrema similarly use available values (`Helper.java:61-110,113-210`). Therefore a partial snapshot can contain aggregate values, fresh values for successful cells, retained older values for warned cells, and nulls for cells with no prior value. A warning and a numeric value can coexist on one cell because the value may have been copied from the previous snapshot.

The API collects every non-null `availabilityWarning` into `unavailableTaCellIds` (`BmsStringDataReader.java:44-55`) and serializes both the warning and ID list (`BmsStringJsonApi.java:103-106`). The frontend preserves cell values and warning text unless the whole snapshot is stale (`openmuc.ts:108-120,123-171`), then labels every non-null warning as `TA unavailable` (`+page.svelte:564-568,760-784`). This explains partial values beside unavailable badges in a build that exposes the calculator snapshot.

#### 5. Correlation with the currently checked-in readiness gate

The current `BmsStringDataReader` explicitly nulls the usable snapshot whenever a readiness trace exists and is incomplete (`BmsStringDataReader.java:40-50`). It then returns null aggregate data, sets every cell value to null, and reports `READINESS PENDING (live values unavailable)` (`BmsStringDataReader.java:67-79,90-97`). The backend spec states the same contract (`.trellis/spec/backend/bms-string-readiness.md:20-23,33-38`).

Accordingly, a page showing `measuring`, only 43/110 or 73/110 successful, **and** partial aggregate/cell numbers cannot be produced by the currently checked-in backend classes when both RPCs reach the same running service generation. The screenshots confirm that the target runtime which produced them exposed calculator snapshots without the present readiness-pending gate (for example, a runtime predating that source change). The repository evidence cannot distinguish the exact deployed artifact version. A transient cached value cannot explain values still present at 231.9 s or 337.2 s because the live stream polls every 15 seconds and replaces each successful response (`openmuc.ts:174-205`).

### Confirmed Defects / Contract Mismatches

1. **Observed runtime/source contract mismatch:** the screenshot combination of incomplete readiness plus live values contradicts the checked-in suppression at `BmsStringDataReader.java:40-50,67-79`. The observed runtime was not enforcing the current `.trellis/spec/backend/bms-string-readiness.md:23` behavior.
2. **Warning labels collapse distinct semantics:** the calculator emits five distinct warnings (`MISSING_COMPONENT`, `MODBUS_COMMUNICATION_FAILED`, `DATA_UNAVAILABLE`, `PARTIAL_DATA`, `INVALID_DATA`; `ControllerBmsHuasuTcBulkCreatorImpl.java:228-255,307-309`), but the UI renders all as `TA unavailable` and describes all IDs as communication unavailable (`+page.svelte:564-568,764-768`). `PARTIAL_DATA` and `INVALID_DATA` are not equivalent to module communication unavailability.
3. **Current pending/mismatch statuses are also classified as TA unavailability:** `BmsStringDataReader` assigns `READINESS_PENDING` or `CONFIGURATION_MISMATCH` as every cell's `availabilityWarning` and then adds every cell to `unavailableTaCellIds` (`BmsStringDataReader.java:44-55`). The UI consequently labels lifecycle/snapshot gating as TA communication unavailability (`+page.svelte:564-568,764-768`).
4. **`componentsAvailableAt` covers TA replacement resolution only:** `componentsAvailable` is computed solely inside the TA loop and timestamped before TC/calculator lookup (`BmsStringReadinessDiagnostics.java:84-120`). Despite its plural/general name, it does not establish TC or calculator availability.

### Related Specs

- `.trellis/spec/backend/bms-string-readiness.md:16-24` — identity, timestamp, complete-read, snapshot-shape, and pending-data contracts.
- `.trellis/spec/backend/quality-guidelines.md:53-63` — partial snapshot retention, warning, and freshness semantics.

## Caveats / Not Found

- No raw JSON trace or screenshot image was present in the task directory, so the exact successful/pending unit IDs at 231.9 s and 337.2 s cannot be recovered from the two counts alone.
- The repository does not establish the serial bridge's effective request duration, retries, queue depth, or exact per-unit polling order for this hardware run. The 30-unit gain over 105.3 seconds cannot be attributed to a specific Modbus scheduling interval from these screenshots alone.
- The deployed Edge bundle version/hash that produced the screenshots was not available, so the point at which its behavior diverged from current `BmsStringDataReader` is not identifiable from repository evidence.
- No external research was needed.
