package io.openems.edge.bms.core.strings;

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
		var trace = new MutableTrace(UUID.randomUUID().toString(), definition, operation, ++this.generation);
		this.traces.put(definition.stringIndex(), trace);
		while (this.traces.size() > MAX_TRACES) this.traces.remove(this.traces.keySet().iterator().next());
		return trace.operationId;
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
			try {
				BmsHuasuTa ta = this.componentManager.getComponent("bmsHuasuTa-" + trace.definition.id() + "-cell" + cell);
				if (ta instanceof ModbusComponent modbus && modbus.getModbusCommunicationFailed()) {
					failed.add(unitId);
				} else if (ta.getBatteryVoltage().get() != null && ta.getBatteryTemperature().get() != null
						&& ta.getBatteryInternalResistance().get() != null) {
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
			BmsHuasuTc tc = this.componentManager.getComponent("bmsHuasuTc-" + trace.definition.id());
			if (tc instanceof ModbusComponent modbus && modbus.getModbusCommunicationFailed()) {
				trace.tcState = "FAILED";
				trace.observedFailureCount += trace.tcFailed ? 0 : 1;
				trace.tcFailed = true;
			} else if (tc.getStringCurrent().get() != null && tc.getAmbientTemperature().get() != null) {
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
			BmsStringCalculator calculator = this.componentManager.getComponent("ctrlBmsHuasuCalc-" + trace.definition.id());
			var snapshot = calculator.latestSnapshot();
			trace.calculatorFailureCount = calculator.consecutiveSnapshotFailures();
			if (successful.size() == trace.definition.cellQty() && "SUCCESS".equals(trace.tcState)
					&& trace.completeReadAt == null) {
				trace.completeReadAt = now;
				// A snapshot already present at this observation can predate the final
				// successful component read. Require the following generation instead.
				trace.minimumCalculatorSequence = snapshot == null ? 0 : snapshot.sequence() + 1;
			}
			if (snapshot != null && trace.completeReadAt != null && snapshot.capturedAt() >= trace.startedAt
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

	private static final class MutableTrace {
		private final String operationId;
		private final BmsStringModels.Definition definition;
		private final String operation;
		private final long generation;
		private final long startedAt = System.currentTimeMillis();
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

		private MutableTrace(String operationId, BmsStringModels.Definition definition, String operation, long generation) {
			this.operationId = operationId;
			this.definition = definition;
			this.operation = operation;
			this.generation = generation;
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
