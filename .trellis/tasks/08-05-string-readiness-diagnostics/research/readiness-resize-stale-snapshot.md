# Research: Readiness Completion and Stale Snapshot After String Resize

- **Query**: Analyze why readiness can complete immediately after resizing a string from 110 to 10 cells while the UI still shows a stale 110-cell, approximately 238 V snapshot; inspect lifecycle, diagnostics, data-reader/snapshot contracts, calculator, TA/TC restart behavior, logs, and test coverage.
- **Scope**: internal
- **Date**: 2026-08-05

## Findings

### Files Found

| File Path | Description |
|---|---|
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringLifecycle.java` | Deletes and recreates all TA, TC, and calculator ConfigAdmin records during update. |
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringReadinessDiagnostics.java` | Poll-driven readiness observer; currently classifies non-null channel values as successful reads. |
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringDataReader.java` | Converts the latest calculator snapshot to the API response and applies only a 60-second age check. |
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/calculation/BmsStringSnapshot.java` | Immutable snapshot containing `configuredCellCount`, `capturedAt`, `sequence`, aggregate values, and cells. |
| `maxiems/io.openems.edge.controller.tools/src/io/openems/edge/controller/tools/calculation/huasu/ControllerBmsHuasuTcBulkCreatorImpl.java` | Scheduled calculator; clears its snapshot on activate/modified/deactivate and publishes atomic snapshots. |
| `maxiems/io.openems.edge.bms.huasu.ta/src/io/openems/edge/bms/huasu/ta/BmsHuasuTaImpl.java` | TA Modbus component and three-channel register read task. |
| `maxiems/io.openems.edge.bms.huasu.tc/src/io/openems/edge/bms/huasu/tc/BmsHuasuTcImpl.java` | TC Modbus component and two-channel register read task. |
| `maxiems/io.openems.edge.bridge.modbus/src/io/openems/edge/bridge/modbus/api/AbstractOpenemsModbusComponent.java` | Adds/removes protocols on activation/deactivation; maps successful element updates to channel next values. |
| `maxiems/io.openems.edge.common/src/io/openems/edge/common/channel/value/Value.java` | Every channel value carries its own creation timestamp. |
| `maxiems/io.openems.edge.common/src/io/openems/edge/common/channel/internal/AbstractReadChannel.java` | New channel instances begin undefined; active values retain the timestamp of the last `setNextValue`. |
| `maxiems/io.openems.edge.bms.api/src/io/openems/edge/bms/api/strings/BmsStringJsonApi.java` | Authenticated lifecycle, data, and readiness JSON-RPC routes. |
| `maxicom-bms-svelte/src/lib/services/openmuc.ts` | Shared 15-second polling stream for summary and cells. |
| `maxicom-bms-svelte/src/routes/(app)/setting/string/[stringId]/+page.svelte` | Polls readiness every two seconds and stops when `complete` is true. |
| `.trellis/spec/backend/bms-string-readiness.md` | Contract requiring successful post-operation reads before completion. |
| `.trellis/spec/backend/quality-guidelines.md` | Snapshot retention and 60-second freshness contract. |
| `/home/shou/Documents/ATEnergy/BMS/docs/configuring-log` | Target log showing repeated restarts and calculator failures during the resize interval. |

### Code Patterns

#### 1. Update creates an asynchronous identity-reuse window

`BmsStringLifecycle.update()` starts the new trace, then deletes all configurations, then recreates configurations with the same component IDs (`BmsStringLifecycle.java:80-98`). The expected 10-cell definition is therefore installed while OSGi teardown/recreation of services with IDs such as `bmsHuasuTa-str1-cell1` and `ctrlBmsHuasuCalc-str1` is still asynchronous.

ConfigAdmin completion means only that configuration writes returned (`BmsStringLifecycle.java:47-68`); it does not mean old services are gone, new service instances are active, or any new Modbus request succeeded.

The target log confirms a non-atomic transition. Restart attempts begin at 14:12:15 (`configuring-log:81-99`), the calculator and TC activate at 14:12:17 (`configuring-log:79-80`), individual TA components activate/deactivate over the following 31 seconds (`configuring-log:27-78`), and the calculator fails every cycle with a null-message exception from 14:12:18 through at least 14:13:13 (`configuring-log:1-76`). Activation is therefore not read completion.

#### 2. Readiness checks value presence, not post-operation read evidence

For each expected TA, readiness marks success when voltage, temperature, and resistance are non-null (`BmsStringReadinessDiagnostics.java:71-80`). TC success similarly requires only non-null current and ambient temperature (`BmsStringReadinessDiagnostics.java:97-109`). Neither check compares channel-value timestamps with `trace.startedAt`, records a component-instance generation, nor observes a Modbus task success event.

This is the direct contract mismatch with `.trellis/spec/backend/bms-string-readiness.md:20`, which requires a successful post-operation read. During a 110-to-10 decrease, the expected set is exactly cells 1 through 10. Those IDs also existed in the former 110-cell configuration, so a readiness poll during asynchronous replacement can classify the first 10 old components' retained values as all 10 expected successes. The old TC has the same reused ID and can be classified the same way.

The code then sets `completeReadAt` solely from the resulting set size and TC state (`BmsStringReadinessDiagnostics.java:118-124`). Thus `completeReadAt` can represent observation of retained values rather than complete post-reconfiguration read coverage.

#### 3. Snapshot sequence/captured time do not identify configuration generation

After the false `completeReadAt`, diagnostics requires a later calculator sequence and `capturedAt >= startedAt` (`BmsStringReadinessDiagnostics.java:123-131`). This protects only against the exact snapshot observed when `completeReadAt` was first set. It does not verify that the calculator snapshot belongs to the new 10-cell configuration.

The old calculator can continue scheduled cycles during the asynchronous ConfigAdmin transition. A cycle using retained old TA values sets `capturedAt` to the current cycle time when any TA measurement is regarded as usable (`ControllerBmsHuasuTcBulkCreatorImpl.java:316-336`) and increments the sequence at publication (`ControllerBmsHuasuTcBulkCreatorImpl.java:412-449`). Such a 110-cell snapshot can therefore satisfy both the time and sequence predicates after the new trace starts.

The snapshot contract contains `configuredCellCount` (`BmsStringSnapshot.java:14-20`), but readiness does not compare it with `trace.definition.cellQty()` (`BmsStringReadinessDiagnostics.java:114-131`). Snapshot sequence also resets to zero on calculator activate/modified (`ControllerBmsHuasuTcBulkCreatorImpl.java:84-116`), so sequence is local to one calculator instance, not a lifecycle generation identifier.

#### 4. Data API accepts a fresh-but-configuration-mismatched snapshot

`BmsStringDataReader` reads the current definition and whichever calculator service currently resolves under the reused ID (`BmsStringDataReader.java:27-36`). It creates exactly `definition.cellQty()` cell rows, looking up those IDs in the snapshot (`BmsStringDataReader.java:38-45`), but copies all aggregate string data directly from the snapshot (`BmsStringDataReader.java:59,82-87`).

There is no comparison between `snapshot.configuredCellCount()` and `definition.cellQty()`. Therefore a 110-cell snapshot paired with a 10-cell definition yields ten displayed cell rows but retains the old 110-cell aggregate voltage, explaining the approximately 238 V total. The status message itself exposes the mismatch by reporting `snapshot.configuredCellCount()` (`BmsStringDataReader.java:76-79`), but that count is not serialized as a dedicated calculation-status field by `BmsStringJsonApi.java:103-104` and is not used as an availability condition.

The only suppression condition is age of at least 60 seconds (`BmsStringDataReader.java:21-22,49-60`). A just-published old-generation snapshot is temporally fresh, so `snapshotStale` remains false and the API/UI show its values. This is a configuration-generation mismatch, not the age-based staleness covered by `.trellis/spec/backend/quality-guidelines.md:59-63`.

#### 5. Existing precise freshness evidence is available but unused by diagnostics

The Modbus mapper creates a new channel `Value` only when an element update calls `channel.setNextValue(convertedValue)` (`AbstractOpenemsModbusComponent.java:327-345`). Each `Value` records `LocalDateTime.now()` at construction and exposes `getTimestamp()` (`Value.java:44-52,224-230`). `nextProcessImage()` copies that same value object to active state (`AbstractReadChannel.java:116-133`), so ordinary process-image cycles do not manufacture newer timestamps without another `setNextValue`.

New channel instances start with undefined active/next values (`AbstractReadChannel.java:42-51`), while deactivation clears callbacks but does not overwrite the old object's active value (`AbstractReadChannel.java:88-98`; `AbstractOpenemsComponent.java:175-185`). Consequently, value timestamp plus component lifecycle identity are the existing narrow signals that distinguish an actual post-trace channel update from a retained value observed on an old service instance. Current diagnostics discards both by calling only `.get()`.

For TA, all three register-derived channel timestamps matter because success currently requires all three values; for TC, both register-derived channel timestamps matter. `MODBUS_COMMUNICATION_FAILED` is debounced over ten equal samples (`ModbusComponent.java:29-31`) and is therefore failure state, not affirmative proof that the latest values were read after reconfiguration.

#### 6. Frontend preserves the visible contradiction

The page polls readiness every two seconds and permanently stops that interval as soon as `complete` is observed (`+page.svelte:73-87,114-122`). Live data is independently polled every 15 seconds through one `shareReplay` stream (`openmuc.ts:174-205`). The frontend suppresses values only when backend `snapshotStale` is true (`openmuc.ts:108-120,123-171`). It has neither snapshot configured-cell-count information nor a lifecycle generation to evaluate, so it displays the backend-accepted 238 V aggregate while a falsely completed readiness trace is shown as successful (`+page.svelte:528-543`).

#### 7. Why the component restart burst eventually stops

Every ConfigAdmin delete/update event immediately triggers `OsgiValidateWorker` and resets its short-cycle counter (`ComponentManagerImpl.java:775-778`; `OsgiValidateWorker.java:350-360`). During asynchronous replacement, enabled configurations can already exist while their corresponding OSGi services are not yet in `getEnabledComponents()`. The validator then records those IDs as restart candidates (`OsgiValidateWorker.java:204-257`). After three observed defective checks it rewrites one component's unchanged configuration and returns, producing the logged `Trying to restart Component` event (`OsgiValidateWorker.java:107-127`; `configuring-log:81-99`).

The restart state is activation-based, not Modbus-read-based. As soon as an enabled service with the ID is visible, that ID is absent from the newly calculated restart set and its retained counter is removed (`OsgiValidateWorker.java:243-252`; `ComponentManagerImpl.java:186-208,291-302`). Deleted configurations also disappear from the scan. This is why repeated restarts cease after OSGi services settle even if no post-update TA/TC read has yet succeeded and the calculator continues failing. The log exhibits exactly that split: restart messages are concentrated at 14:12:15-17, later TA/TC activate/deactivate events continue through 14:12:48, and calculator failures continue through at least 14:13:13 (`configuring-log:1-99`).

TA/TC activation itself is two-stage when the generated `Modbus.target` filter is initially absent: `AbstractOpenemsModbusComponent.activateOrModified()` updates the component's own ConfigAdmin record and returns before adding its protocol (`AbstractOpenemsModbusComponent.java:168-179`); `OpenemsComponent.updateReferenceFilterRaw()` performs that update at `OpenemsComponent.java:375-401`. That extra event/rebind contributes to the transient inactive window. Protocol removal invalidates its elements (`AbstractOpenemsModbusComponent.java:182-189`; `TasksSupplierImpl.java:69-87`), but the old service object's channel deactivation only removes callbacks and retains its active value object (`AbstractReadChannel.java:88-98`), which is why stale values can coexist with lifecycle churn.

The supplied one-minute log does not establish the cause of the reported approximately 15-minute delay to usable data. It contains no Modbus request timing, bridge queue depth, retry timing, successful-read timestamps, or readiness trace. It establishes only that activation/restart churn and calculator failure occupy at least the shown interval; attributing the remaining delay to Modbus scheduling or a specific restart would be unsupported.

### Smallest Safe Correction Surface Identified

The narrow correction surface that closes this incident without changing lifecycle creation, Modbus priorities, serial settings, or restart behavior has three existing-contract checks:

1. Readiness TA/TC success must use the timestamps already carried by each required channel `Value`, and count a channel only when its value timestamp is after the trace start. Merely calling `.get()` at `BmsStringReadinessDiagnostics.java:71-80,97-109` loses this evidence. `Value` creates and exposes the timestamp at `Value.java:44-52,224-230`; process-image copying preserves the same `Value` object (`AbstractReadChannel.java:116-133`). All three TA channels and both TC channels must qualify because those are the fields currently defining success.
2. The qualifying calculator snapshot must also have `snapshot.configuredCellCount() == trace.definition.cellQty()` in addition to the existing post-read sequence/time gates at `BmsStringReadinessDiagnostics.java:114-131`. This rejects an old 110-cell calculator generation even when it publishes again after the operation starts.
3. Independently, `BmsStringDataReader` must treat a snapshot whose `configuredCellCount` differs from the current definition as unavailable rather than combining new-definition rows with old-generation aggregates (`BmsStringDataReader.java:27-60,82-87`). This prevents the approximately 238 V display even before or independently of readiness polling.

These checks use metadata already present in channels and snapshots. They do not require a new Modbus request, component restart, configuration generation field, lifecycle wait, or polling-priority change. A component-instance identity check alone would not prove a read occurred; a snapshot-count check alone would not stop a newly activated 10-cell calculator from consuming retained pre-operation TA/TC values.

### Root Cause Summary

1. Lifecycle reuses component IDs while delete/recreate activation is asynchronous.
2. Readiness equates non-null channel values with successful post-operation reads.
3. A 110-to-10 decrease makes every expected new TA ID overlap with an old TA ID, allowing immediate false complete-read coverage.
4. Snapshot sequence and capture time establish ordering only, not configuration ownership; `configuredCellCount` is present but unchecked.
5. DataReader applies only age freshness, not definition/snapshot shape consistency, and combines ten new-definition cell rows with old 110-cell aggregates.
6. The UI trusts those two independent backend results and stops readiness polling on the false completion.

### Existing Contract Test Requirements and Coverage Found

`.trellis/spec/backend/bms-string-readiness.md:37-42` requires lifecycle create/update tracing, partial/failure observer behavior, strictly later snapshot completion, API authentication/null serialization, and frontend polling behavior. No `BmsStringReadinessDiagnostics` or `BmsStringDataReader` test files were found in the current repository searches.

The existing required test set does not explicitly mention the observed identity-reuse/configuration-mismatch case. The specific untested boundaries exposed by this incident are:

- 110-to-10 update while old cells 1-10 and old TC remain resolvable with defined values;
- defined channel values whose `Value.getTimestamp()` predates trace start;
- a post-start snapshot with increasing sequence/capture time but `configuredCellCount == 110` against a 10-cell definition;
- API behavior when snapshot count and definition count differ;
- UI behavior while readiness and live-data polling return contradictory generations;
- calculator activation/restart with channels not yet populated, matching the repeated null-message failures in the target log.

The smallest focused regression matrix is therefore:

- observer remains pending when all expected TA/TC values are non-null but every required `Value` timestamp predates `startedAt`;
- observer advances individual TA/TC milestones only after all required channels for that component receive post-start values;
- complete post-start TA/TC coverage remains incomplete for a later-sequence, later-capture 110-cell snapshot when the expected definition has 10 cells;
- the same trace completes only after a following qualifying 10-cell snapshot;
- DataReader given a 10-cell definition and fresh 110-cell snapshot returns no active aggregate/cell live data (especially no 238 V string voltage);
- lifecycle 110-to-10 update test keeps the reused cells 1-10/TC resolvable during replacement and verifies they cannot cause immediate completion;
- OSGi validator test confirms an ID leaves the restart map when its enabled service becomes active, regardless of channel-read state; this documents why restart logs cease before readiness.

### Related Specs

- `.trellis/spec/backend/bms-string-readiness.md` — explicitly requires successful post-operation TA/TC reads and rejects older snapshots as completion evidence.
- `.trellis/spec/backend/quality-guidelines.md` — defines atomic snapshots, retained per-cell values on partial failures, and age-based stale suppression.

## Caveats / Not Found

- The supplied log has no operation ID, readiness trace JSON, snapshot sequence/count, channel timestamps, stack trace, or explicit 110/10 values. It proves prolonged restart/calculator failure behavior but cannot alone identify the exact instant of false completion or the source line of the null-message exception.
- OSGi service overlap timing is inferred from the lifecycle's asynchronous ConfigAdmin operations, reused IDs, diagnostics behavior, and restart log. A service-event trace was not available.
- No external research was needed; this is a repository and target-log behavior analysis.
- Per Research Agent scope, this report records existing mechanisms, contract mismatches, and existing/spec-required test boundaries; it does not prescribe source edits.
