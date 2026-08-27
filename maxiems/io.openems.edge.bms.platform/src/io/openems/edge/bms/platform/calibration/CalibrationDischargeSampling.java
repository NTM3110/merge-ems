package io.openems.edge.bms.platform.calibration;

/** Audited persistence cadence for Initial Baseline discharge samples. */
final class CalibrationDischargeSampling {

	static final String WALL_CLOCK_SECONDS_PROPERTY = "dischargeSamplingIntervalSeconds";
	static final int PERIODIC_WALL_CLOCK_SECONDS = 30;

	private CalibrationDischargeSampling() {
	}

	/** Fixed wall-clock cadence; the Modbus demo scale never changes persistence. */
	static int wallClockSeconds() {
		return PERIODIC_WALL_CLOCK_SECONDS;
	}
}
