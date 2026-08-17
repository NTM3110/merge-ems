package io.openems.edge.bms.platform.calibration;

import java.util.List;

import io.openems.edge.bms.platform.calibration.CalibrationCalculations.TemperatureTargets;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.PersistenceReason;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.Recommendation;

/** Evaluates charge telemetry consistency and temperature-compensated targets. */
public final class ChargeStageMonitor implements CalibrationStageMonitor<ChargeStageMonitor.Checkpoint> {
	private static final long MINIMUM_RECHARGE_DURATION_MILLIS = 4L * 60 * 60 * 1000;
	private static final long MAXIMUM_RECHARGE_DURATION_MILLIS = 8L * 60 * 60 * 1000;

	@Override
	public CalibrationStageEvaluation<Checkpoint> evaluate(CalibrationEventConfiguration configuration,
			CalibrationStageType stageType, CalibrationMeasurement measurement, Checkpoint checkpoint, long nowMillis) {
		if (stageType != CalibrationStageType.INITIAL_CHARGE && stageType != CalibrationStageType.RECHARGE) {
			throw new IllegalArgumentException("ChargeStageMonitor does not support " + stageType);
		}
		var blockers = CalibrationMeasurementValidator.validate(configuration, measurement, nowMillis,
				CalibrationMeasurementValidator.Requirements.charge());
		if (measurement != null && checkpoint != null) {
			var ordering = CalibrationMeasurementSequence.validate(measurement, checkpoint.snapshotGeneration(),
					checkpoint.snapshotSequence(), checkpoint.lastMeasurementTime());
			if (!ordering.isEmpty()) {
				return new CalibrationStageEvaluation<>(checkpoint, ordering, List.of(),
						List.of(PersistenceReason.QUALITY_CHANGE), Recommendation.BLOCKED);
			}
		}
		if (!blockers.isEmpty()) {
			return new CalibrationStageEvaluation<>(observe(checkpoint, measurement), blockers, List.of(),
					List.of(PersistenceReason.QUALITY_CHANGE), Recommendation.BLOCKED);
		}
		if (measurement.domainCurrentA() >= -configuration.currentDeadbandA()) {
			return new CalibrationStageEvaluation<>(checkpoint, List.of(CalibrationBlocker.PHASE_CURRENT_INCONSISTENT),
					List.of(), List.of(PersistenceReason.QUALITY_CHANGE), Recommendation.BLOCKED);
		}
		TemperatureTargets targets = CalibrationCalculations.temperatureTargets(configuration,
				averageCellTemperature(measurement));
		double magnitude = Math.abs(measurement.domainCurrentA());
		long startedAt = checkpoint == null ? measurement.capturedAt() : checkpoint.startedAt();
		long durationMillis = measurement.capturedAt() - startedAt;
		var updated = new Checkpoint(targets, Math.max(checkpoint == null ? 0.0 : checkpoint.maxChargeCurrentA(),
				magnitude), startedAt, durationMillis, measurement.snapshotGeneration(), measurement.snapshotSequence(),
				measurement.capturedAt());
		if (durationMillis <= 0) {
			return new CalibrationStageEvaluation<>(updated, List.of(), List.of(),
					List.of(PersistenceReason.PERIODIC_SAMPLE), Recommendation.CONTINUE);
		}
		if (stageType == CalibrationStageType.RECHARGE && durationMillis < MINIMUM_RECHARGE_DURATION_MILLIS) {
			return new CalibrationStageEvaluation<>(updated, List.of(CalibrationBlocker.CHARGE_DURATION_INCOMPLETE),
					List.of(), List.of(PersistenceReason.PERIODIC_SAMPLE), Recommendation.BLOCKED);
		}
		if (stageType == CalibrationStageType.RECHARGE && durationMillis > MAXIMUM_RECHARGE_DURATION_MILLIS) {
			return new CalibrationStageEvaluation<>(updated, List.of(CalibrationBlocker.RECHARGE_DURATION_OUT_OF_RANGE),
					List.of(), List.of(PersistenceReason.QUALITY_CHANGE), Recommendation.BLOCKED);
		}
		return new CalibrationStageEvaluation<>(updated, List.of(), List.of(), List.of(PersistenceReason.PERIODIC_SAMPLE),
				Recommendation.READY_TO_COMPLETE);
	}

	private static double averageCellTemperature(CalibrationMeasurement measurement) {
		return measurement.cells().values().stream().mapToDouble(CalibrationMeasurement.Cell::temperatureC).average()
				.orElseThrow();
	}

	private static Checkpoint observe(Checkpoint checkpoint, CalibrationMeasurement measurement) {
		if (checkpoint == null || measurement == null) return checkpoint;
		return new Checkpoint(checkpoint.targets(), checkpoint.maxChargeCurrentA(), checkpoint.startedAt(),
				checkpoint.durationMillis(),
				measurement.snapshotGeneration(), measurement.snapshotSequence(), measurement.capturedAt());
	}

	public record Checkpoint(TemperatureTargets targets, double maxChargeCurrentA, long startedAt, long durationMillis,
			java.util.UUID snapshotGeneration, long snapshotSequence, long lastMeasurementTime) {
	}
}
