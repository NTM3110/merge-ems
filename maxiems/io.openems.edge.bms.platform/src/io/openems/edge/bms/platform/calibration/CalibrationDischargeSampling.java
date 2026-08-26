package io.openems.edge.bms.platform.calibration;

import com.google.gson.JsonElement;

/** Audited persistence cadence for Initial Baseline discharge samples. */
final class CalibrationDischargeSampling {

	static final String CALIBRATION_MINUTES_PROPERTY = "dischargeSamplingIntervalMinutes";
	static final int DEFAULT_CALIBRATION_MINUTES = 10;
	static final int MIN_CALIBRATION_MINUTES = 1;
	static final int MAX_CALIBRATION_MINUTES = 1_440;

	private CalibrationDischargeSampling() {
	}

	static int requireValidMinutes(int minutes) {
		if (minutes < MIN_CALIBRATION_MINUTES || minutes > MAX_CALIBRATION_MINUTES) {
			throw new IllegalArgumentException("dischargeSamplingIntervalMinutes must be between 1 and 1440");
		}
		return minutes;
	}

	static int calibrationMinutes(JsonElement processProperties) {
		if (processProperties == null || !processProperties.isJsonObject()) return DEFAULT_CALIBRATION_MINUTES;
		var value = processProperties.getAsJsonObject().get(CALIBRATION_MINUTES_PROPERTY);
		if (value == null || value.isJsonNull()) return DEFAULT_CALIBRATION_MINUTES;
		return requireValidMinutes(value.getAsInt());
	}

	/** Converts calibration minutes to an unscaled wall-clock persistence cadence. */
	static int wallClockSeconds(int calibrationMinutes, int demoTimeScaleFactor) {
		requireValidMinutes(calibrationMinutes);
		CalibrationDemoTimeScale.requireSupported(demoTimeScaleFactor);
		return Math.max(1, (int) Math.ceil(calibrationMinutes * 60d / demoTimeScaleFactor));
	}
}
