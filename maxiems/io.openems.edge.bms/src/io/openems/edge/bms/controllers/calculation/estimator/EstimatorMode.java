package io.openems.edge.bms.controllers.calculation.estimator;

import java.util.Locale;

/** Rollout mode for the BMS calculator estimator. */
public enum EstimatorMode {
	LEGACY,
	BASELINE_V1;

	public static EstimatorMode parse(String value) {
		if (value == null) return LEGACY;
		try {
			return valueOf(value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("estimatorMode must be LEGACY or BASELINE_V1", e);
		}
	}
}
