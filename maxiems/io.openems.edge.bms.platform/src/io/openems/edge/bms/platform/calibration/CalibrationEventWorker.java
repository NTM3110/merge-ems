package io.openems.edge.bms.platform.calibration;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;

import io.openems.edge.bms.core.calculation.BmsStringCalculator;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.SampleWrite;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.WorkerEvent;
import io.openems.edge.common.component.ComponentManager;

/** Evaluates the latest immutable calculator snapshot for each active event. */
@Component(service = CalibrationEventWorker.class, immediate = true)
public class CalibrationEventWorker {

	private static final Gson GSON = new Gson();

	private final Logger log = LoggerFactory.getLogger(CalibrationEventWorker.class);

	@Reference
	private CalibrationEventStore store;
	/**
	 * Establishes activation order: the service first marks restart-sensitive
	 * physical stages as REVALIDATION_REQUIRED, then this worker may inspect active
	 * rows. Without this dependency the two immediate components can race during
	 * Edge startup and accept one measurement before revalidation is applied.
	 */
	@Reference
	private CalibrationEventService lifecycle;
	@Reference
	private ComponentManager componentManager;

	private ScheduledExecutorService executor;

	@Activate
	protected void activate() {
		this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
			var thread = new Thread(runnable, "bms-calibration-event-worker");
			thread.setDaemon(true);
			return thread;
		});
		this.executor.scheduleWithFixedDelay(this::tickSafely, 1, 1, TimeUnit.SECONDS);
	}

	@Deactivate
	protected void deactivate() {
		if (this.executor != null) this.executor.shutdownNow();
	}

	private void tickSafely() {
		try {
			for (var event : this.store.activeWorkerEvents()) {
				try {
					this.process(event);
				} catch (Exception e) {
					this.log.error("Calibration worker failed for event {} and string {}", event.eventId(),
							event.stringKey(), e);
				}
			}
		} catch (Exception e) {
			this.log.error("Unable to query active calibration events", e);
		}
	}

	private void process(WorkerEvent event) throws Exception {
		if (!hasAutomaticMonitor(event.stageType())) return;
		BmsStringCalculator calculator = this.componentManager.getComponent("ctrlBmsHuasuCalc-" + event.stringKey());
		var snapshot = calculator.latestSnapshot();
		if (snapshot == null) return;
		var measurement = CalibrationMeasurement.fromSnapshot(snapshot, event.configuration());
		long evaluatedAtMillis = System.currentTimeMillis();
		var evaluation = evaluate(event, measurement, evaluatedAtMillis);
		var blocker = evaluation.blockers().isEmpty() ? null : evaluation.blockers().get(0).name();
		var quality = evaluation.blockers().isEmpty() ? "VALID" : quality(evaluation.blockers().get(0));
		this.store.persistWorkerEvaluation(event,
				new SampleWrite(measurement, evaluation, quality, blocker, evaluatedAtMillis));
	}

	private static CalibrationStageEvaluation<?> evaluate(WorkerEvent event, CalibrationMeasurement measurement,
			long nowMillis) {
		return switch (event.stageType()) {
		case INITIAL_CHARGE, RECHARGE -> new ChargeStageMonitor().evaluate(event.configuration(), event.stageType(),
				measurement, checkpoint(event, ChargeStageMonitor.Checkpoint.class), nowMillis);
		case PRE_DISCHARGE_FLOAT, POST_RECHARGE_FLOAT -> new FloatChargeStageMonitor().evaluate(event.configuration(),
				event.stageType(), measurement, checkpoint(event, FloatChargeStageMonitor.Checkpoint.class), nowMillis);
		case DISCHARGE -> new DischargeStageMonitor().evaluate(event.configuration(), event.stageType(), measurement,
				checkpoint(event, DischargeStageMonitor.Checkpoint.class), nowMillis);
		case PREREQUISITES, MONTHLY_INSPECTION, SIX_MONTH_INSPECTION, BASELINE_CAPTURE -> new InspectionStageMonitor()
				.evaluate(event.configuration(), event.stageType(), measurement,
						checkpoint(event, InspectionStageMonitor.Checkpoint.class), nowMillis,
						event.previousMonthlyEventId(), event.previousMonthlyFloatCurrentA(),
						event.previousMonthlyMeasuredAt());
		default -> throw new IllegalArgumentException("Stage has no automatic monitor: " + event.stageType());
		};
	}

	private static <T> T checkpoint(WorkerEvent event, Class<T> type) {
		if (event.checkpoint() == null || event.checkpoint().isJsonNull()
				|| event.checkpoint().isJsonObject() && event.checkpoint().getAsJsonObject().isEmpty()) return null;
		return GSON.fromJson(event.checkpoint(), type);
	}

	private static boolean hasAutomaticMonitor(CalibrationStageType stageType) {
		return switch (stageType) {
		case WAITING_FOR_LOAD, LOAD_DISCONNECT, COMPLETION -> false;
		default -> true;
		};
	}

	private static String quality(CalibrationBlocker blocker) {
		return switch (blocker) {
		case SNAPSHOT_STALE -> "STALE";
		case CONFIGURATION_MISMATCH -> "CONFIGURATION_MISMATCH";
		case CURRENT_MISSING, CURRENT_STALE -> "CURRENT_UNAVAILABLE";
		case CELL_DATA_INCOMPLETE -> "CELL_DATA_INCOMPLETE";
		default -> "INVALID";
		};
	}
}
