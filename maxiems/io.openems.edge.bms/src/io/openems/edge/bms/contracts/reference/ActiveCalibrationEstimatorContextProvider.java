package io.openems.edge.bms.contracts.reference;

import java.util.Optional;

import io.openems.edge.bms.model.calibration.ActiveCalibrationEstimatorContext;

/** Supplies immutable active-calibration progress without blocking a controller cycle. */
public interface ActiveCalibrationEstimatorContextProvider {

	Optional<ActiveCalibrationEstimatorContext> activeByStringKey(String stringKey);
}
