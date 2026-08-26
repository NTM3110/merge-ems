package io.openems.edge.bms.platform.calibration;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.openems.edge.bms.core.calculation.CapacityTemperatureFactor;
import io.openems.edge.bms.platform.calibration.CalibrationEventConfiguration.DischargeEndpointMode;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.Milestone;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.MilestoneType;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.PersistenceReason;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.Recommendation;

/** Integrates one fresh discharge snapshot at most once and freezes its first endpoint. */
public final class DischargeStageMonitor implements CalibrationStageMonitor<DischargeStageMonitor.Checkpoint> {

	@Override
	public CalibrationStageEvaluation<Checkpoint> evaluate(CalibrationEventConfiguration configuration,
			CalibrationStageType stageType, CalibrationMeasurement measurement, Checkpoint checkpoint, long nowMillis) {
		return evaluate(configuration, stageType, measurement, checkpoint, nowMillis,
				CalibrationDemoTimeScale.REAL_TIME);
	}

	/**
	 * Evaluates a discharge sample using the event-owned demo factor only for Ah
	 * elapsed-time integration. Validation and timestamp/order safeguards always
	 * remain wall-clock based.
	 */
	public CalibrationStageEvaluation<Checkpoint> evaluate(CalibrationEventConfiguration configuration,
			CalibrationStageType stageType, CalibrationMeasurement measurement, Checkpoint checkpoint, long nowMillis,
			int demoTimeScaleFactor) {
		CalibrationDemoTimeScale.requireSupported(demoTimeScaleFactor);
		if (stageType != CalibrationStageType.DISCHARGE) {
			throw new IllegalArgumentException("DischargeStageMonitor does not support " + stageType);
		}
		if (checkpoint != null && checkpoint.endpoint() != null) {
			if (checkpoint.endpoint().resultMethod() == CapacityResultMethod.FULL_CUTOFF
					&& checkpoint.endpoint().kcFactor() == null) {
				return new CalibrationStageEvaluation<>(checkpoint,
						List.of(CalibrationBlocker.KC_TEMPERATURE_OUT_OF_RANGE), List.of(), List.of(),
						Recommendation.BLOCKED);
			}
			return new CalibrationStageEvaluation<>(checkpoint, List.of(), List.of(), List.of(),
					Recommendation.READY_TO_COMPLETE);
		}
		var blockers = new ArrayList<>(CalibrationMeasurementValidator.validate(configuration, measurement, nowMillis,
				CalibrationMeasurementValidator.Requirements.discharge()));
		if (blockers.isEmpty()) {
			addOrderingBlockers(configuration, measurement, checkpoint, blockers);
		}
		if (!blockers.isEmpty()) {
			return new CalibrationStageEvaluation<>(checkpoint, blockers, List.of(),
					List.of(PersistenceReason.QUALITY_CHANGE), Recommendation.BLOCKED);
		}

		double rawUsedAh = checkpoint == null ? 0.0 : checkpoint.rawUsedAh();
		double deltaAh = 0.0;
		// A calculator activate/modified publishes a new opaque generation. The
		// first accepted sample in that generation is an anchor only: integrating
		// from the previous generation would count the restart/revalidation gap.
		if (isContinuousMeasurement(configuration, measurement, checkpoint)) {
			long wallClockElapsedMillis = measurement.currentMeasuredAt() - checkpoint.lastCurrentMeasuredAt();
			long elapsedMillis = CalibrationDemoTimeScale.scaledElapsedMillis(wallClockElapsedMillis,
					demoTimeScaleFactor);
			double elapsedHours = elapsedMillis / 3_600_000.0;
			// Trapezoidal integration uses both fresh endpoint samples rather than
			// assuming the latest current held for the complete preceding interval.
			deltaAh = (Math.max(0.0, checkpoint.lastDomainCurrentA())
					+ Math.max(0.0, measurement.domainCurrentA())) / 2.0 * elapsedHours;
			rawUsedAh += deltaAh;
		}
		double dodPercent = rawUsedAh / configuration.capacityReferenceAh() * 100.0;
		double temperatureSum = (checkpoint == null ? 0.0 : checkpoint.temperatureSum())
				+ averageCellTemperature(measurement);
		int temperatureSampleCount = (checkpoint == null ? 0 : checkpoint.temperatureSampleCount()) + 1;
		int previousMilestone = checkpoint == null ? 0 : checkpoint.lastDodMilestonePercent();
		int currentMilestone = Math.min(100, ((int) Math.floor(dodPercent / 5.0)) * 5);
		var milestones = new ArrayList<Milestone>();
		var persistence = new ArrayList<PersistenceReason>();
		persistence.add(PersistenceReason.PERIODIC_SAMPLE);
		if (currentMilestone > previousMilestone) {
			for (int milestone = previousMilestone + 5; milestone <= currentMilestone; milestone += 5) {
				milestones.add(new Milestone(MilestoneType.DOD_PERCENT, milestone));
			}
			persistence.add(PersistenceReason.DOD_MILESTONE_5_PERCENT);
		}

		Endpoint endpoint = cutoff(configuration, measurement, rawUsedAh, temperatureSum, temperatureSampleCount);
		if (endpoint != null) {
			milestones.add(new Milestone(MilestoneType.CUTOFF, endpoint.cellVoltageV()));
			persistence.add(PersistenceReason.CUTOFF);
		} else if (configuration.dischargeEndpointMode() == DischargeEndpointMode.PARTIAL_DOD
				&& dodPercent >= configuration.targetDodPercent()) {
			endpoint = endpoint(configuration, EndpointType.TARGET_DOD, null, null, measurement, rawUsedAh,
					temperatureSum, temperatureSampleCount);
			milestones.add(new Milestone(MilestoneType.TARGET_DOD, dodPercent));
			persistence.add(PersistenceReason.TARGET_DOD);
		}
		var updated = new Checkpoint(measurement.snapshotGeneration(), measurement.snapshotSequence(),
				measurement.capturedAt(), measurement.currentMeasuredAt(), measurement.domainCurrentA(), deltaAh, rawUsedAh, dodPercent,
				Math.max(previousMilestone, currentMilestone), temperatureSum, temperatureSampleCount, endpoint);
		if (endpoint != null && endpoint.kcFactor() == null
				&& endpoint.resultMethod() == CapacityResultMethod.FULL_CUTOFF) {
			return new CalibrationStageEvaluation<>(updated,
					List.of(CalibrationBlocker.KC_TEMPERATURE_OUT_OF_RANGE), milestones, persistence,
					Recommendation.BLOCKED);
		}
		return new CalibrationStageEvaluation<>(updated, List.of(), milestones, persistence,
				endpoint == null ? Recommendation.CONTINUE : Recommendation.READY_TO_COMPLETE);
	}

	private static void addOrderingBlockers(CalibrationEventConfiguration configuration,
			CalibrationMeasurement measurement, Checkpoint checkpoint, List<CalibrationBlocker> blockers) {
		if (measurement.domainCurrentA() <= configuration.currentDeadbandA()) {
			blockers.add(CalibrationBlocker.PHASE_CURRENT_INCONSISTENT);
		}
		if (checkpoint == null) {
			return;
		}
		if (measurement.snapshotGeneration().equals(checkpoint.snapshotGeneration())) {
			if (measurement.snapshotSequence() == checkpoint.snapshotSequence()) {
				blockers.add(CalibrationBlocker.MEASUREMENT_SEQUENCE_REPEATED);
			} else if (measurement.snapshotSequence() < checkpoint.snapshotSequence()) {
				blockers.add(CalibrationBlocker.MEASUREMENT_SEQUENCE_REGRESSED);
			}
		}
		if (measurement.capturedAt() <= checkpoint.lastCapturedAt()
				|| measurement.currentMeasuredAt() <= checkpoint.lastCurrentMeasuredAt()) {
			blockers.add(CalibrationBlocker.MEASUREMENT_TIME_REGRESSED);
		}
	}

	/**
	 * A valid but discontinuous measurement is an anchor, not an integration
	 * interval. This prevents an Edge/worker outage from being counted as supplied
	 * discharge energy even when the calculator generation happened to survive.
	 */
	private static boolean isContinuousMeasurement(CalibrationEventConfiguration configuration,
			CalibrationMeasurement measurement, Checkpoint checkpoint) {
		if (checkpoint == null || !measurement.snapshotGeneration().equals(checkpoint.snapshotGeneration())) {
			return false;
		}
		long elapsedMillis = measurement.currentMeasuredAt() - checkpoint.lastCurrentMeasuredAt();
		return elapsedMillis > 0 && elapsedMillis <= configuration.sampleIntervalSeconds() * 1_000L;
	}

	private static Endpoint cutoff(CalibrationEventConfiguration configuration, CalibrationMeasurement measurement,
			double rawUsedAh, double temperatureSum, int temperatureSampleCount) {
		CalibrationMeasurement.Cell selected = null;
		for (var cell : measurement.cells().values()) {
			if (cell.voltageV() > configuration.cutoffVoltagePerCell()) {
				continue;
			}
			if (selected == null || cell.voltageV() < selected.voltageV()
					|| cell.voltageV().equals(selected.voltageV()) && cell.cellId() < selected.cellId()) {
				selected = cell;
			}
		}
		return selected == null ? null
				: endpoint(configuration, EndpointType.CUTOFF, selected.cellId(), selected.voltageV(), measurement,
						rawUsedAh, temperatureSum, temperatureSampleCount);
	}

	private static Endpoint endpoint(CalibrationEventConfiguration configuration, EndpointType endpointType,
			Integer cellId, Double cellVoltageV, CalibrationMeasurement measurement, double rawUsedAh,
			double temperatureSum, int temperatureSampleCount) {
		double representativeTemperatureC = temperatureSum / temperatureSampleCount;
		if (endpointType == EndpointType.TARGET_DOD) {
			return new Endpoint(endpointType, cellId, cellVoltageV, measurement.snapshotGeneration(),
					measurement.snapshotSequence(), measurement.currentMeasuredAt(), rawUsedAh, representativeTemperatureC,
					null, null, CapacityResultMethod.PARTIAL_DOD_COMPARISON, null);
		}
		Double factor = CapacityTemperatureFactor.factor(representativeTemperatureC);
		Double correctedAh = factor == null ? null : rawUsedAh * factor;
		Double capacitySoh = correctedAh == null || configuration.referenceBaselineAh() == null ? null
				: correctedAh / configuration.referenceBaselineAh() * 100.0;
		return new Endpoint(endpointType, cellId, cellVoltageV, measurement.snapshotGeneration(),
				measurement.snapshotSequence(), measurement.currentMeasuredAt(), rawUsedAh, representativeTemperatureC,
				factor, correctedAh, CapacityResultMethod.FULL_CUTOFF, capacitySoh);
	}

	private static double averageCellTemperature(CalibrationMeasurement measurement) {
		return measurement.cells().values().stream().mapToDouble(CalibrationMeasurement.Cell::temperatureC).average()
				.orElseThrow();
	}

	public record Checkpoint(UUID snapshotGeneration, long snapshotSequence, long lastCapturedAt,
			long lastCurrentMeasuredAt, double lastDomainCurrentA, double lastDeltaAh, double rawUsedAh, double dodPercent,
			int lastDodMilestonePercent, double temperatureSum, int temperatureSampleCount, Endpoint endpoint) {
	}

	public record Endpoint(EndpointType type, Integer cellId, Double cellVoltageV, UUID snapshotGeneration,
			long snapshotSequence, long measurementTime, double rawUsedAh, double representativeTemperatureC,
			Double kcFactor, Double correctedAh, CapacityResultMethod resultMethod, Double capacitySohPercent) {
	}

	public enum EndpointType {
		CUTOFF,
		TARGET_DOD
	}

	public enum CapacityResultMethod {
		FULL_CUTOFF,
		PARTIAL_DOD_COMPARISON
	}
}
