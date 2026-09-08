package io.openems.edge.bms.core.monitoring;

/** Provides an in-memory calibration context; implementations must not block a cycle. */
public interface ActiveCalibrationContextProvider {

	ActiveCalibrationContext activeContext(String stringKey);
}
