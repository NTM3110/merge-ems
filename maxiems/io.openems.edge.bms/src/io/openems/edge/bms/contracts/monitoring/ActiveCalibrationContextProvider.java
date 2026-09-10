package io.openems.edge.bms.contracts.monitoring;

import io.openems.edge.bms.model.monitoring.ActiveCalibrationContext;

/** Provides an in-memory calibration context; implementations must not block a cycle. */
public interface ActiveCalibrationContextProvider {

	ActiveCalibrationContext activeContext(String stringKey);
}
