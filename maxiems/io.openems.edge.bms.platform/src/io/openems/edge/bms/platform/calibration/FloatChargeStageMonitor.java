package io.openems.edge.bms.platform.calibration;

import java.util.ArrayList;
import java.util.List;

import io.openems.edge.bms.platform.calibration.CalibrationCalculations.FloatCurrentResult;
import io.openems.edge.bms.platform.calibration.CalibrationCalculations.TemperatureTargets;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.PersistenceReason;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.Recommendation;

/** Evaluates a confirmed Float observation window without suppressing sub-deadband current. */
public final class FloatChargeStageMonitor implements CalibrationStageMonitor<FloatChargeStageMonitor.Checkpoint> {

	@Override
	public CalibrationStageEvaluation<Checkpoint> evaluate(CalibrationEventConfiguration configuration,
			CalibrationStageType stageType, CalibrationMeasurement measurement, Checkpoint checkpoint, long nowMillis) {
		if (stageType != CalibrationStageType.PRE_DISCHARGE_FLOAT
				&& stageType != CalibrationStageType.POST_RECHARGE_FLOAT) {
			throw new IllegalArgumentException("FloatChargeStageMonitor does not support " + stageType);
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
			return new CalibrationStageEvaluation<>(invalidate(checkpoint, measurement), blockers, List.of(),
					List.of(PersistenceReason.QUALITY_CHANGE), Recommendation.BLOCKED);
		}
		if (measurement.domainCurrentA() > configuration.currentDeadbandA()) {
			return new CalibrationStageEvaluation<>(invalidate(checkpoint, measurement),
					List.of(CalibrationBlocker.PHASE_CURRENT_INCONSISTENT), List.of(),
					List.of(PersistenceReason.QUALITY_CHANGE), Recommendation.BLOCKED);
		}
		double magnitude = Math.abs(measurement.domainCurrentA());
		// A bad sample invalidates the old observation window. The next valid sample
		// starts a new window instead of silently retaining evidence from the invalid
		// one (or immediately reusing the old maximum as if no gap occurred).
		boolean restartingWindow = checkpoint != null && checkpoint.invalidWindow();
		double previousMaximum = checkpoint == null || restartingWindow ? 0.0 : checkpoint.maxFloatCurrentA();
		double maximum = Math.max(previousMaximum, magnitude);
		FloatCurrentResult result = CalibrationCalculations.evaluateFloatCurrent(maximum,
				configuration.floatCurrentLimitA(), configuration.floatOvercurrentReferenceA());
		TemperatureTargets targets = CalibrationCalculations.temperatureTargets(configuration,
				averageCellTemperature(measurement));
		var updated = new Checkpoint(targets, maximum, result,
				checkpoint == null || restartingWindow ? 1 : checkpoint.sampleCount() + 1,
				false, measurement.snapshotGeneration(), measurement.snapshotSequence(), measurement.capturedAt());
		var persistence = new ArrayList<PersistenceReason>();
		persistence.add(PersistenceReason.PERIODIC_SAMPLE);
		if (maximum > previousMaximum) {
			persistence.add(PersistenceReason.CURRENT_PEAK);
		}
		var resultBlockers = result == FloatCurrentResult.PASS ? List.<CalibrationBlocker>of()
				: List.of(CalibrationBlocker.FLOAT_CURRENT_CHECK_FAILED);
		return new CalibrationStageEvaluation<>(updated, resultBlockers, List.of(), persistence,
				resultBlockers.isEmpty() ? Recommendation.READY_TO_COMPLETE : Recommendation.BLOCKED);
	}

	private static Checkpoint invalidate(Checkpoint checkpoint, CalibrationMeasurement measurement) {
		if (checkpoint == null) {
			return null;
		}
		return new Checkpoint(checkpoint.targets(), checkpoint.maxFloatCurrentA(), FloatCurrentResult.DATA_INVALID,
				checkpoint.sampleCount(), true,
				measurement == null ? checkpoint.snapshotGeneration() : measurement.snapshotGeneration(),
				measurement == null ? checkpoint.snapshotSequence() : measurement.snapshotSequence(),
				measurement == null ? checkpoint.lastMeasurementTime() : measurement.capturedAt());
	}

	private static double averageCellTemperature(CalibrationMeasurement measurement) {
		return measurement.cells().values().stream().mapToDouble(CalibrationMeasurement.Cell::temperatureC).average()
				.orElseThrow();
	}

	public record Checkpoint(TemperatureTargets targets, double maxFloatCurrentA, FloatCurrentResult result,
			int sampleCount, boolean invalidWindow, java.util.UUID snapshotGeneration, long snapshotSequence,
			long lastMeasurementTime) {
	}
}
