package io.openems.edge.bms.controllers.calibration.monitors;

import io.openems.edge.bms.model.calibration.CalibrationEventConfiguration;
import io.openems.edge.bms.model.calibration.CalibrationMeasurement;
import io.openems.edge.bms.model.calibration.CalibrationStageEvaluation;
import io.openems.edge.bms.model.calibration.CalibrationStageType;

/** Side-effect-free evaluator for one focused family of calibration stages. */
public interface CalibrationStageMonitor<C> {
	CalibrationStageEvaluation<C> evaluate(CalibrationEventConfiguration configuration,
			CalibrationStageType stageType, CalibrationMeasurement measurement, C checkpoint, long nowMillis);
}
