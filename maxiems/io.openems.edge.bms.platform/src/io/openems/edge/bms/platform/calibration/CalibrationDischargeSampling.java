package io.openems.edge.bms.platform.calibration;

/** Audited persistence cadence for Initial Baseline discharge samples. */
final class CalibrationDischargeSampling {

	static final String WALL_CLOCK_SECONDS_PROPERTY = "dischargeSamplingIntervalSeconds";
	static final int PERIODIC_WALL_CLOCK_SECONDS = 30;
	static final int DEMO_PERIODIC_WALL_CLOCK_SECONDS = 2;

	private CalibrationDischargeSampling() {
	}

	/** Returns the persistence cadence selected by the authoritative event scale. */
	static int wallClockSeconds(int demoTimeScaleFactor) {
		CalibrationDemoTimeScale.requireSupported(demoTimeScaleFactor);
		return demoTimeScaleFactor == CalibrationDemoTimeScale.DEMO_MINUTE_PER_SECOND
				? DEMO_PERIODIC_WALL_CLOCK_SECONDS : PERIODIC_WALL_CLOCK_SECONDS;
	}
}
