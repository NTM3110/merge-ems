# Research: OSGi validator behavior during the 11-to-110 BMS resize

- **Query**: Investigate whether ConfigAdmin events during the v0.0.16 resize from 11 to 110 TA cells can accelerate `OsgiValidateWorker` to `RESTART_COMPONENTS_AFTER=3`, explain repeated restart/deactivation timing, and identify configuration age/revision evidence and test surfaces.
- **Scope**: mixed
- **Date**: 2026-08-06

## Findings

### Files Found

| File Path | Description |
|---|---|
| `maxiems/io.openems.edge.core/src/io/openems/edge/core/componentmanager/ComponentManagerImpl.java` | Registers workers and forwards every ConfigAdmin event to every worker. |
| `maxiems/io.openems.edge.core/src/io/openems/edge/core/componentmanager/OsgiValidateWorker.java` | Detects missing components, counts consecutive observations, and rewrites one configuration per run after the threshold. |
| `maxiems/io.openems.edge.core/src/io/openems/edge/core/componentmanager/ComponentManagerWorker.java` | Worker base class and no-op configuration listener. |
| `maxiems/io.openems.common/src/io/openems/common/worker/AbstractWorker.java` | Thread loop, timed wait, and explicit-trigger behavior. |
| `maxiems/io.openems.common/src/io/openems/common/utils/Mutex.java` | Semaphore-backed wakeup primitive; outstanding permits are drained/coalesced at each wait. |
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringLifecycle.java` | Reconciles the resize; an 11-to-110 update creates 99 TA configurations and updates changed retained configurations. |
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringReadinessDiagnostics.java` | Records operation/readiness timestamps and component-object replacement observations. |
| `maxiems/io.openems.edge.bms.huasu.ta/src/io/openems/edge/bms/huasu/ta/BmsHuasuTaImpl.java` | TA DS component lifecycle, static greedy Modbus reference, and `@Modified` method. |
| `maxiems/io.openems.edge.bridge.modbus/src/io/openems/edge/bridge/modbus/api/AbstractOpenemsModbusComponent.java` | Common TA activate/modify/deactivate behavior. |
| `maxiems/io.openems.edge.core/src/io/openems/edge/core/componentmanager/EdgeConfigWorker.java` | Contrasting event consumer: explicitly queues ConfigAdmin events before triggering its worker. |
| `maxiems/cnf/build.bnd` | Declares Configuration Admin API 1.6.1. |
| `maxiems/io.openems.edge.bms.core/test/io/openems/edge/bms/core/strings/BmsStringLifecycleTest.java` | Existing resize/configuration-write tests and recording ConfigAdmin proxy. |

### Event and worker execution path

1. `ComponentManagerImpl` constructs one `OsgiValidateWorker` at `ComponentManagerImpl.java:116-125`, starts all workers at `:127-134`, and forwards every `ConfigurationEvent` without type or PID filtering at `:774-779`.
2. `OsgiValidateWorker.configurationEvent()` calls `triggerNextRun()` for every event at `OsgiValidateWorker.java:350-354`. Its override also resets `cycleCountDown` to 60 at `:356-361`.
3. `AbstractWorker.triggerNextRun()` releases the semaphore-backed mutex at `AbstractWorker.java:118-123`. The loop computes the cycle time and waits at `:125-155`; a positive cycle time normally waits only the remainder from the previous run start, but a permit makes that wait return immediately.
4. `Mutex.release()` adds one semaphore permit at `Mutex.java:44-49`. Both wait methods first call `drainPermits()` at `:23-27` and `:37-41`. Therefore, permits outstanding at one wait boundary are **coalesced into one wakeup**, not consumed as one validator run per event.
5. Events arriving while `forever()` is scanning leave at least one permit for the next wait boundary. A sustained event stream can consequently cause a sequence of back-to-back validator runs: each boundary drains all permits accumulated during the preceding scan, while a later event wakes the following boundary.

This means ConfigAdmin events do not build a durable one-event/one-run backlog. They can nevertheless accelerate the counter because the counter advances per validator run, not by elapsed time, and a continuing asynchronous event stream can keep providing a wakeup between scans.

The initial cadence is 5 seconds for 60 calls to `getCycleTime()`, then 60 seconds (`OsgiValidateWorker.java:41-53,339-348`). Every explicit trigger resets the 60-cycle startup window (`:356-360`). Triggered runs bypass the remaining delay; there is no minimum wall-clock spacing between validator observations.

### Counter population, increment, restart, and removal

Each validator run executes duplicate detection, defective detection, then restart handling in that order (`OsgiValidateWorker.java:76-81`).

- SCR-visible configurations in `ACTIVE` or `SATISFIED` state are accepted (`:141-163`). Unsatisfied/failed SCR configurations are put in `defectiveComponents` with details (`:164-194`).
- ConfigAdmin configurations are then compared with the current enabled OpenEMS services (`:204-238`). If an ID is already represented in the SCR defect map, the ConfigAdmin restart path skips it (`:220-225`).
- A configuration becomes a restart candidate only when its enabled service is absent, its factory PID is non-null, and an SCR component description with that factory name exists (`:226-235`). Thus the startup race of “configuration persisted, factory bundle known, service not registered yet” is indistinguishable here from a genuinely missing service.
- A newly observed candidate is inserted with count `0` (`:254-257`). On each later run in which it remains a candidate, its count increments by one (`:243-249`). If it ceases to be a candidate, its map entry is removed (`:249-252`).
- `restartDefectiveComponents()` rewrites a configuration once its value is `>= 3` (`:107-125`). Consequently, a continuously absent component is rewritten on its **fourth observation**: insertion at 0, then counts 1, 2, and 3.
- The rewrite is `config.update(config.getProperties())` (`:113-119`), so it deliberately emits an update even though the application properties are unchanged.
- The restarted entry is removed immediately, regardless of whether activation later succeeds (`:124-126`). If still absent on the next scan, it is inserted again at 0.
- Only one threshold-ready entry is rewritten per validator run because the method returns after removal (`:124-127`). The rewrite itself emits another `CM_UPDATED`, which triggers another run. When many entries are already at count 3, that feedback path explains multiple “Trying to restart Component” messages in one second: one component per short run, with each rewrite helping wake the next run.

### Resize-specific event volume

`BmsStringLifecycle.update()` computes and applies a reconciliation plan at `BmsStringLifecycle.java:87-107`. For an 11-to-110 resize:

- Desired TA IDs are generated through cell 110 (`:120-126`).
- Existing matching configurations are retained and only changed properties are scheduled for update (`:137-169`).
- Missing desired configurations are created and updated sequentially (`:181-195`). This creates 99 new TA configurations.
- The retained TC metadata includes `maxiems.cellQty` (`:402-409`), and the retained calculator includes `numberOfCells` (`:366-379`), so those changed retained configurations are also updates when growing from 11 to 110.

The code path therefore normally produces 101 ConfigAdmin updates for this resize (99 new TAs, changed TC, changed calculator), subject to the actual pre-operation configuration contents. ConfigAdmin completion only means these synchronous create/update calls returned; `configAdminCompleted()` is recorded immediately afterward at `:99-103`. ConfigAdmin target delivery, SCR activation, and ordinary listener processing are asynchronous per the OSGi Configuration Admin contract, so a 0.7-second write phase does not bound activation time.

The observed combination—many new configurations visible immediately, nearby cells gradually activating, repeated validator messages, and readiness at 461 seconds—is consistent with the validator race described above. Source inspection establishes the mechanism but cannot quantify how many validator scans occurred in that deployment because the supplied workspace has no corresponding v0.0.16 runtime log.

### Readiness evidence and configuration age/revision data

`BmsStringReadinessDiagnostics.Trace` exposes `startedAt`, `configAdminCompletedAt`, `componentsAvailableAt`, first/complete read times, calculator snapshot time, and a replacement-object `restartCount` at `BmsStringReadinessDiagnostics.java:31-38`. The operation starts with current component object identities at `:49-63`; polling observes availability and increments `restartCount` when a newly available complete component set differs by object identity at `:178-190`. This is runtime readiness evidence, not ConfigAdmin revision history.

Configuration Admin API 1.6.1 is on the build path (`maxiems/cnf/build.bnd:29-35`). `Configuration.getChangeCount()` is therefore available and gives a monotonically increasing per-configuration revision. The repository already calls it in test support at `AbstractComponentTest.java:878-887`, but `OsgiValidateWorker` does not read it. `ConfigurationEvent` handling here uses no revision or timestamp.

OpenEMS also defines `_lastChangeAt` and `_lastChangeBy`. They are added only by the Component Manager JSON/API apply path (`ComponentManagerImpl.java:689-710`). The BMS lifecycle calls `Configuration.update()` directly (`BmsStringLifecycle.java:181-195`) and does not add those fields. Validator rewrites preserve whatever dictionary already exists (`OsgiValidateWorker.java:116-119`) and do not advance `_lastChangeAt`. Thus `_lastChangeAt` is absent for these lifecycle-created records unless supplied by another writer, and cannot reliably identify their age. `getChangeCount()` identifies revision, not wall-clock age.

### Ten-second deactivation observation

No 10-second scheduler or timeout was found in the TA lifecycle or the validator. The validator's nominal startup interval is 5 seconds, and its restart threshold requires four observations. With no explicit triggers that corresponds to roughly 15 seconds from first insertion-at-zero to rewrite; one or more intervening ConfigAdmin triggers can make it approximately 10 seconds or much shorter.

The validator rewrite invokes configuration delivery. TA has an explicit `@Modified` method (`BmsHuasuTaImpl.java:56-75`), and common Modbus modification re-registers its protocol (`AbstractOpenemsModbusComponent.java:143-179`). Therefore, the source does not establish that every same-property validator rewrite must produce a DS `Deactivate`; a successful normal update can take the `@Modified` path. A `Deactivate` can still be temporally associated with configuration handling if SCR cannot apply modification in place, activation/modification fails, or a static mandatory reference lifecycle changes. The TA Modbus reference is static, greedy, and mandatory (`BmsHuasuTaImpl.java:51-54`). Without the actual lines surrounding the reported `Deactivate`, its precise SCR cause is not distinguishable from source alone.

The same validator mechanism can contribute to repeated lifecycle activity when a component remains absent: four accelerated observations cause a rewrite, the entry is removed, and the cycle can begin again. A direct causal marker in logs is a matching `Trying to restart Component [id]` immediately before that component's configuration/lifecycle messages.

### Existing test coverage and seams

- No `OsgiValidateWorker` test exists under `maxiems/io.openems.edge.core/test/`.
- No `Mutex` test was found. `AbstractCycleWorkerTest` exists for a different worker abstraction at `maxiems/io.openems.common/test/io/openems/common/worker/AbstractCycleWorkerTest.java`.
- `BmsStringLifecycleTest.increaseCreatesOnlyAddedTaWithInitialTargets()` verifies 99 creates for 11-to-110 and one update per added TA at `BmsStringLifecycleTest.java:89-104`.
- Its recording ConfigAdmin proxy is at `:258-348` and already tracks update/delete counts, while its generic proxy supports `getChangeCount` as a default at `:360-365`.
- Current lifecycle tests prove write counts and reconciliation, but do not execute ConfigAdmin listener delivery, SCR activation delay, `AbstractWorker` wakeups, or the validator restart map.

### External References

- [OSGi Configuration API, Compendium Release 8](https://docs.osgi.org/javadoc/osgi.cmpn/8.0.0/org/osgi/service/cm/Configuration.html) — `update(Dictionary)` persists first and asynchronously updates the target; it emits `CM_UPDATED`. `update()` explicitly initiates a callback with current properties. `getChangeCount()` is monotonic and available since CM 1.5.
- [OSGi Configuration Admin Service 1.6](https://docs.osgi.org/specification/osgi.cmpn/8.0.0/service.cm.html) — configuration target updates and factory delivery are asynchronous; factory configuration dictionaries are delivered sequentially to a registered factory.

### Related Specs

- `.trellis/spec/backend/bms-string-readiness.md` defines the differential
  lifecycle, readiness barrier, and elapsed-time validator restart contract.

## Caveats / Not Found

- The workspace contains no supplied v0.0.16 log with the 0.7-second/461-second trace. Timing and exact component order could not be reconstructed.
- The report was initially generated while another task pointer was active and
  was moved to the string-readiness task after the user corrected the scope.
- The research-agent boundary permits describing existing code only, so the
  implementation and tests are recorded in the task plan and code spec instead.
