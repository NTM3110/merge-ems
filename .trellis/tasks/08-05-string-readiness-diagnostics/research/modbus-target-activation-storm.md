# Research: Modbus Target Activation Storm

- **Query**: Verify the root cause of 20+ minute readiness while creating 110 Huasu TA plus TC components, including lifecycle creation, `Modbus.target`, static DS references, self-updates, validator cadence, reverse-chronological logs, pre-population feasibility, and minimal test/code seams.
- **Scope**: mixed
- **Date**: 2026-08-06

## Findings

### Root Cause and Confidence

**Root cause confidence: 97% for the activation storm mechanism; 90% that it is the dominant explanation of the observed 20+ minute readiness.** The remaining uncertainty is operational: the supplied target log covers only a one-minute 110-to-10 resize, not the complete 110-cell creation interval at the separately observed roughly ten-second repair cadence.

The creation path writes 110 TA factory configurations, one TC configuration, and one calculator configuration in a tight loop (`BmsStringLifecycle.java:47-67`). TA/TC properties include `modbusId` but omit `Modbus.target` (`BmsStringLifecycle.java:192-197`). Their Config annotation therefore supplies the broad default `(enabled=true)` (`bms.huasu.ta/Config.java:20-24`; `bms.huasu.tc/Config.java:20-24`).

Both implementations declare `BridgeModbus` as `STATIC`, `GREEDY`, and `MANDATORY` (`BmsHuasuTaImpl.java:51-54`; `BmsHuasuTcImpl.java:49-52`). The broad initial filter allows SCR to satisfy the component against an arbitrary enabled Modbus bridge and activate it. Each activation calls the shared Modbus superclass with reference member `Modbus` and the configured bridge ID (`BmsHuasuTaImpl.java:56-61`; `BmsHuasuTcImpl.java:54-59`).

`AbstractOpenemsModbusComponent.activateOrModified()` immediately calls `OpenemsComponent.updateReferenceFilter(...)`; if it changes the filter, it returns before setting the unit ID or adding the Modbus protocol (`AbstractOpenemsModbusComponent.java:168-179`). `updateReferenceFilter()` generates the exact filter and `updateReferenceFilterRaw()` reads the same factory configuration by service PID, writes `<member>.target`, calls `Configuration.update(...)`, and returns true when the text differs (`OpenemsComponent.java:337-340,375-401`). Thus each newly created TA/TC activates once under the broad default, rewrites its own configuration to the exact target, and aborts the useful remainder of that activation.

The exact generated filter is:

```text
(&(enabled=true)(!(service.pid=<new-factory-configuration-pid>))(|(id=<bridge-id>)))
```

This follows directly from `ConfigUtils.generateReferenceTargetFilter()` (`ConfigUtils.java:39-40,70-93`) and is asserted in the established utility tests (`ConfigUtilsTest.java:13-35`). `OpenemsComponent.servicePid()` reads OSGi `service.pid` from the component context (`OpenemsComponent.java:88-98`), while `ConfigurationAdmin.createFactoryConfiguration(...)` returns the newly allocated configuration object with a new PID before its first update. Consequently `configuration.getPid()` is available early enough to generate byte-for-byte the same filter used during activation.

Changing the configuration's reference target makes SCR reconsider the static mandatory reference. OSGi DS specifies that a static reference is bound before activation and that a component configuration is deactivated before a static bound service is replaced or the reference becomes unsatisfied; it is then reactivated with the replacement. The repository's target log exhibits that lifecycle pair for TA and TC. The self-update also emits another Configuration Admin event, feeding the validator while 111 Modbus components are concurrently transitioning.

`OsgiValidateWorker` scans enabled configurations against enabled component services (`OsgiValidateWorker.java:94-105,204-238`). A missing service ID is added to `restartComponents` at count zero; subsequent defective observations increment it (`OsgiValidateWorker.java:240-257`). At count three, the worker rewrites that component's unchanged configuration, removes the entry, and **returns after one component** (`OsgiValidateWorker.java:107-128`). Its nominal short-cycle interval is five seconds for 60 cycles, later 60 seconds (`OsgiValidateWorker.java:50-53,339-348`), and every Configuration Admin event both wakes the worker and resets the short-cycle counter (`OsgiValidateWorker.java:350-360`; `ComponentManagerImpl.java:775-778`). `AbstractWorker` confirms that a trigger releases the current timed wait (`AbstractWorker.java:119-155`). The precise wall-clock spacing is therefore event/scheduler dependent; the source does not itself guarantee ten seconds. Given the observed ten-second cadence, however, one-repair-per-pass makes total time linear in component count.

### Duration Calculation

For 110 cells:

| Population | Count | At 10 s per serial repair | First-to-last timestamp span if the first repair is time zero |
|---|---:|---:|---:|
| TA + TC | 111 | 1,110 s = **18 min 30 s** | 1,100 s = **18 min 20 s** |
| TA + TC + calculator | 112 | 1,120 s = **18 min 40 s** | 1,110 s = **18 min 30 s** |

The end-to-end readiness time can exceed 20 minutes once initial eligibility/validation, ConfigAdmin/DS work, the final calculator activation, and a later matching calculator snapshot are added. The five-second constants alone should not be substituted for the measured ten-second cadence: configuration events can wake runs, and the one-entry return determines serialization, not an invariant ten-second timer.

### Reverse-Chronological Log Interpretation

`/home/shou/Documents/ATEnergy/BMS/docs/configuring-log` is newest-first: line 1 is 14:13:13 and line 99 is 14:12:15. Within equal-second TA/TC pairs, `Activate` is displayed above `Deactivate` (for example lines 27-30, 32-37, and 63-75). Because the display is reverse chronological, the actual lifecycle order is the lower displayed `Deactivate` first, followed by the higher displayed `Activate`. These pairs are therefore evidence of deactivate-then-reactivate, not activate-then-deactivate. The log granularity is one second, so it cannot provide sub-second ordering beyond the export's reverse ordering.

### Would Exact Pre-Population Avoid the Self-Update?

**Yes, with high confidence.** After `createFactoryConfiguration(...)` returns, using that configuration's `getPid()` and the chosen bridge ID to store:

```text
Modbus.target = ConfigUtils.generateReferenceTargetFilter(configuration.getPid(), bridgeId)
```

in the **first** `configuration.update(properties)` gives SCR the exact mandatory-reference target before it creates/activates the component. On activation, `this.servicePid()` resolves to the same factory configuration PID, so `updateReferenceFilterRaw()` compares equal at `OpenemsComponent.java:389-397`, performs no second `Configuration.update`, and returns false. `activateOrModified()` then continues to set the unit ID and add/retry the Modbus protocol on that first activation (`AbstractOpenemsModbusComponent.java:173-178`). It removes the deterministic per-TA/TC activation self-update and its associated ConfigAdmin event/static-reference rebind. It does not bypass genuine DS failures or guarantee Modbus read latency.

### Minimal Code Shape and Test Seams

The smallest production location is `BmsStringLifecycle.createComponents()` plus its property helper:

- TA creation: `BmsStringLifecycle.java:50-54` has the newly allocated `Configuration` and bridge ID.
- TC creation: `BmsStringLifecycle.java:56-60` has the same inputs.
- Shared property construction: `BmsStringLifecycle.java:192-197` is the narrow place to add `Modbus.target` if it receives the new configuration PID.
- The calculator at `BmsStringLifecycle.java:64-66` has no `BridgeModbus` reference and needs no `Modbus.target`.
- The older platform lifecycle duplicates the omission at `StringComponentLifecycleService.java:30-40,78-82`; it is a related legacy path, while the task/architecture identifies BMS Core as the current lifecycle authority.

Focused seams already present in the repository:

1. `ConfigUtilsTest.java:13-35` is the exact-filter contract seam, including service-PID exclusion and ID selection.
2. A BMS Core lifecycle test can inject a recording `ConfigurationAdmin`, return configurations with distinct non-empty `getPid()` values, call one-cell creation, and assert the first TA/TC update already contains exactly generated `Modbus.target`; no `BmsStringLifecycle` test currently exists.
3. `DummyConfigurationAdmin.java:28-117,119-139` exposes update counts but currently returns empty PIDs and coalesces factory configurations by factory PID (`DummyConfigurationAdmin.java:34-36,122-139,198-200`), so it cannot directly distinguish 110 factory instances without a lifecycle-specific recording fake or an extension to that test utility.
4. Existing component tests establish the pattern of building `MyConfig.Modbus_target()` with `ConfigUtils.generateReferenceTargetFilter(...)`; for example `meter.siemens.pac2200/MyConfig.java:67-69` and `MeterSiemensPac2200ImplTest.java:13-24`. This is evidence that exact target filters are expected at component-test activation.
5. `OpenemsComponent.updateReferenceFilterRaw()` can be tested with a configuration preloaded with the exact filter and its `changeCount` observed to remain unchanged; a mismatched/default filter should increment it once (`OpenemsComponent.java:381-401`; `DummyConfigurationAdmin.java:30-64,86-88`).
6. `OsgiValidateWorker`'s restart threshold and one-component return are private; a focused core test seam would require a recording parent/configuration and controlled calls/clock or extraction. No existing `OsgiValidateWorker` test was found.

### Files Found

| File Path | Description |
|---|---|
| `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringLifecycle.java` | Creates all TA/TC/calculator factory configurations; omits initial `Modbus.target`. |
| `maxiems/io.openems.edge.bms.huasu.ta/src/io/openems/edge/bms/huasu/ta/Config.java` | TA broad default `Modbus.target`. |
| `maxiems/io.openems.edge.bms.huasu.tc/src/io/openems/edge/bms/huasu/tc/Config.java` | TC broad default `Modbus.target`. |
| `maxiems/io.openems.edge.bms.huasu.ta/src/io/openems/edge/bms/huasu/ta/BmsHuasuTaImpl.java` | Static greedy mandatory bridge and superclass activation call. |
| `maxiems/io.openems.edge.bms.huasu.tc/src/io/openems/edge/bms/huasu/tc/BmsHuasuTcImpl.java` | Static greedy mandatory bridge and superclass activation call. |
| `maxiems/io.openems.edge.bridge.modbus/src/io/openems/edge/bridge/modbus/api/AbstractOpenemsModbusComponent.java` | Self-updates target and aborts first useful activation when changed. |
| `maxiems/io.openems.edge.common/src/io/openems/edge/common/component/OpenemsComponent.java` | Reads service PID and updates the configuration target property. |
| `maxiems/io.openems.common/src/io/openems/common/utils/ConfigUtils.java` | Generates the exact DS target filter. |
| `maxiems/io.openems.edge.core/src/io/openems/edge/core/componentmanager/OsgiValidateWorker.java` | Three-observation threshold, one restart per pass, 5 s/60 s cadence. |
| `maxiems/io.openems.common/src/io/openems/common/worker/AbstractWorker.java` | Timed worker and event-trigger wake behavior. |
| `/home/shou/Documents/ATEnergy/BMS/docs/configuring-log` | Reverse-chronological target evidence of deactivate/reactivate pairs. |

### External References

- [OSGi Declarative Services Specification 1.5](https://docs.osgi.org/specification/osgi.cmpn/8.0.0/service.component.html) — component configuration updates and static reference policy: static bindings are established before activation and replacement/unsatisfied static references deactivate then reactivate the component.
- [OSGi ConfigurationAdmin Release 8 Javadoc](https://docs.osgi.org/javadoc/osgi.cmpn/8.0.0/org/osgi/service/cm/ConfigurationAdmin.html#createFactoryConfiguration-java.lang.String-java.lang.String-) — `createFactoryConfiguration` returns a new configuration with a new PID and null properties before the first update.

### Related Specs

- `.trellis/spec/backend/bms-string-readiness.md:20-25` — replacement identity, component availability, and later matching-snapshot readiness contract.
- `.trellis/spec/backend/quality-guidelines.md:46-63` — BMS snapshot and freshness contract.

## Caveats / Not Found

- The available target log proves deactivate/reactivate pairs and validator restarts for a 10-cell resize, but it is not the full 110-cell create log used to measure the stated ten-second cadence.
- No production code path that pre-populates a dynamically generated factory configuration's `Modbus.target` from `configuration.getPid()` was found. Established repository patterns instead generate exact targets in test `MyConfig` objects and self-correct them at activation in production components.
- DS/ConfigAdmin work is asynchronous; an exact initial target prevents this specific self-update but does not prove that all 111 services will activate successfully or that hardware reads/snapshots will be immediate.
