package io.openems.edge.bms.platform.calibration;

/** Side-effect-free evaluator for one focused family of calibration stages. */
public interface CalibrationStageMonitor<C> {
	CalibrationStageEvaluation<C> evaluate(CalibrationEventConfiguration configuration,
			CalibrationStageType stageType, CalibrationMeasurement measurement, C checkpoint, long nowMillis);
}
