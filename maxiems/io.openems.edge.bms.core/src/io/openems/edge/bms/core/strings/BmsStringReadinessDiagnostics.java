package io.openems.edge.bms.core.strings;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.edge.bms.core.calculation.BmsStringCalculator;
import io.openems.edge.bms.huasu.ta.BmsHuasuTa;
import io.openems.edge.bms.huasu.tc.BmsHuasuTc;
import io.openems.edge.bridge.modbus.api.ModbusComponent;
import io.openems.edge.common.channel.value.Value;
import io.openems.edge.common.component.ComponentManager;

/**
 * Read-only, bounded readiness measurements for lifecycle operations. This
 * service observes existing components; it never schedules a Modbus request or
 * changes a component state.
 */
@Component(service = BmsStringReadinessDiagnostics.class)
public class BmsStringReadinessDiagnostics {

	private static final int MAX_TRACES = 32;

	public record Trace(String operationId, int stringIndex, long generation, String operation, int expectedCellCount,
			String bridgeId, long startedAt, Long configAdminCompletedAt, Long componentsAvailableAt,
			Long firstTaReadAt, Long firstTcReadAt, Long completeReadAt, Long calculatorSnapshotAt,
			boolean complete, List<Integer> successfulTaIds, List<Integer> pendingTaIds, List<Integer> failedTaIds,
			String tcState, int calculatorFailureCount, int observedFailureCount, int restartCount) {
	}

	@Reference
	private ComponentManager componentManager;
	private final Map<Integer, MutableTrace> traces = new LinkedHashMap<>();
	private long generation;

	public synchronized String start(String operation, BmsStringModels.Definition definition) {
		var startedAt = System.currentTimeMillis();
		var initialComponents = new LinkedHashMap<String, Object>();
		for (var cell = 1; cell <= definition.cellQty(); cell++) {
			this.captureComponent(initialComponents, "bmsHuasuTa-" + definition.id() + "-cell" + cell);
		}
		this.captureComponent(initialComponents, "bmsHuasuTc-" + definition.id());
		this.captureComponent(initialComponents, "ctrlBmsHuasuCalc-" + definition.id());
		var trace = new MutableTrace(UUID.randomUUID().toString(), definition, operation, ++this.generation, startedAt,
				initialComponents);
		this.traces.put(definition.stringIndex(), trace);
		while (this.traces.size() > MAX_TRACES) this.traces.remove(this.traces.keySet().iterator().next());
		return trace.operationId;
	}

	private void captureComponent(Map<String, Object> components, String componentId) {
		try {
			components.put(componentId, this.componentManager.getComponent(componentId));
		} catch (Exception e) {
			// A component that is already absent has no stale instance to reject.
		}
	}

	public synchronized void configAdminCompleted(int stringIndex) {
		var trace = this.traces.get(stringIndex);
		if (trace != null) trace.configAdminCompletedAt = System.currentTimeMillis();
	}

	public synchronized void failed(int stringIndex) {
		var trace = this.traces.get(stringIndex);
		if (trace != null) trace.observedFailureCount++;
	}

	/** Observes and returns the most recent trace. Calling this method is safe to poll. */
	public synchronized Trace read(int stringIndex) {
		var trace = this.traces.get(stringIndex);
		if (trace == null) return null;
		this.observe(trace);
		return trace.freeze();
	}

	private void observe(MutableTrace trace) {
		var now = System.currentTimeMillis();
		var successful = new LinkedHashSet<Integer>();
		var failed = new LinkedHashSet<Integer>();
		var componentsAvailable = true;
		for (var cell = 1; cell <= trace.definition.cellQty(); cell++) {
			var unitId = trace.definition.startTaUnitId() + cell - 1;
			var componentId = "bmsHuasuTa-" + trace.definition.id() + "-cell" + cell;
			try {
				BmsHuasuTa ta = this.componentManager.getComponent(componentId);
				if (trace.isInitialComponent(componentId, ta)) {
					componentsAvailable = false;
					continue;
				}
				if (ta instanceof ModbusComponent modbus && modbus.getModbusCommunicationFailed()) {
					failed.add(unitId);
				} else if (isPostOperationValue(ta.getBatteryVoltage(), trace.startedAt)
						&& isPostOperationValue(ta.getBatteryTemperature(), trace.startedAt)
						&& isPostOperationValue(ta.getBatteryInternalResistance(), trace.startedAt)) {
					successful.add(unitId);
				}
			} catch (Exception e) {
				componentsAvailable = false;
			}
		}
		if (componentsAvailable && trace.componentsAvailableAt == null) trace.componentsAvailableAt = now;
		if (trace.componentAvailabilityObserved && !trace.componentsPreviouslyAvailable && componentsAvailable) {
			trace.restartCount++;
		}
		trace.componentAvailabilityObserved = true;
		trace.componentsPreviouslyAvailable = componentsAvailable;
		if (!successful.isEmpty() && trace.firstTaReadAt == null) trace.firstTaReadAt = now;
		if (!failed.equals(trace.lastFailedTaIds) && !failed.isEmpty()) trace.observedFailureCount++;
		trace.lastFailedTaIds = failed;
		trace.successfulTaIds = successful;
		trace.failedTaIds = failed;

		try {
			var componentId = "bmsHuasuTc-" + trace.definition.id();
			BmsHuasuTc tc = this.componentManager.getComponent(componentId);
			if (trace.isInitialComponent(componentId, tc)) {
				trace.tcState = "PENDING";
				return;
			}
			if (tc instanceof ModbusComponent modbus && modbus.getModbusCommunicationFailed()) {
				trace.tcState = "FAILED";
				trace.observedFailureCount += trace.tcFailed ? 0 : 1;
				trace.tcFailed = true;
			} else if (isPostOperationValue(tc.getStringCurrent(), trace.startedAt)
					&& isPostOperationValue(tc.getAmbientTemperature(), trace.startedAt)) {
				trace.tcState = "SUCCESS";
				trace.tcFailed = false;
				if (trace.firstTcReadAt == null) trace.firstTcReadAt = now;
			} else {
				trace.tcState = "PENDING";
			}
		} catch (Exception e) {
			trace.tcState = "PENDING";
		}

		try {
			var componentId = "ctrlBmsHuasuCalc-" + trace.definition.id();
			BmsStringCalculator calculator = this.componentManager.getComponent(componentId);
			if (trace.isInitialComponent(componentId, calculator)) {
				return;
			}
			var snapshot = calculator.latestSnapshot();
			trace.calculatorFailureCount = calculator.consecutiveSnapshotFailures();
			if (successful.size() == trace.definition.cellQty() && "SUCCESS".equals(trace.tcState)
					&& trace.completeReadAt == null) {
				trace.completeReadAt = now;
				// A snapshot already present at this observation can predate the final
				// successful component read. Require the following generation instead.
				// A snapshot for another configuration is not part of this calculator
				// generation and must not raise its sequence gate.
				trace.minimumCalculatorSequence = snapshot == null
						|| snapshot.configuredCellCount() != trace.definition.cellQty()
								? 0 : snapshot.sequence() + 1;
			}
			if (snapshot != null && snapshot.configuredCellCount() == trace.definition.cellQty()
					&& trace.completeReadAt != null && snapshot.capturedAt() >= trace.startedAt
					&& snapshot.sequence() >= trace.minimumCalculatorSequence) {
				if (trace.calculatorSnapshotAt == null) trace.calculatorSnapshotAt = now;
				if (trace.completeReadAt != null) {
					trace.complete = true;
				}
			}
		} catch (Exception e) {
			// Activation is itself a measured pending phase, not an error to create.
		}
	}

	private static boolean isPostOperationValue(Value<?> value, long startedAt) {
		if (value == null || value.get() == null || value.getTimestamp() == null) {
			return false;
		}
		// The trace timestamp has millisecond precision. Requiring a strictly later
		// millisecond prevents a retained value created just before start in the same
		// clock millisecond from being accepted as post-operation evidence.
		return value.getTimestamp().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() > startedAt;
	}

	private static final class MutableTrace {
		private final String operationId;
		private final BmsStringModels.Definition definition;
		private final String operation;
		private final long generation;
		private final Map<String, Object> initialComponents;
		private final long startedAt;
		private Long configAdminCompletedAt;
		private Long componentsAvailableAt;
		private Long firstTaReadAt;
		private Long firstTcReadAt;
		private Long completeReadAt;
		private Long calculatorSnapshotAt;
		private boolean complete;
		private LinkedHashSet<Integer> successfulTaIds = new LinkedHashSet<>();
		private LinkedHashSet<Integer> failedTaIds = new LinkedHashSet<>();
		private LinkedHashSet<Integer> lastFailedTaIds = new LinkedHashSet<>();
		private String tcState = "PENDING";
		private boolean tcFailed;
		private int calculatorFailureCount;
		private int observedFailureCount;
		private boolean componentAvailabilityObserved;
		private boolean componentsPreviouslyAvailable;
		private long minimumCalculatorSequence;
		private int restartCount;

		private MutableTrace(String operationId, BmsStringModels.Definition definition, String operation, long generation,
				long startedAt, Map<String, Object> initialComponents) {
			this.operationId = operationId;
			this.definition = definition;
			this.operation = operation;
			this.generation = generation;
			this.startedAt = startedAt;
			this.initialComponents = Map.copyOf(initialComponents);
		}

		private boolean isInitialComponent(String componentId, Object component) {
			return this.initialComponents.get(componentId) == component;
		}

		private Trace freeze() {
			var pending = new ArrayList<Integer>();
			for (var cell = 0; cell < this.definition.cellQty(); cell++) {
				var unitId = this.definition.startTaUnitId() + cell;
				if (!this.successfulTaIds.contains(unitId) && !this.failedTaIds.contains(unitId)) pending.add(unitId);
			}
			return new Trace(this.operationId, this.definition.stringIndex(), this.generation, this.operation,
					this.definition.cellQty(), this.definition.bridgeId(), this.startedAt, this.configAdminCompletedAt,
					this.componentsAvailableAt, this.firstTaReadAt, this.firstTcReadAt, this.completeReadAt,
					this.calculatorSnapshotAt, this.complete, List.copyOf(this.successfulTaIds), List.copyOf(pending),
					List.copyOf(this.failedTaIds), this.tcState, this.calculatorFailureCount, this.observedFailureCount,
					this.restartCount);
		}
	}
}
