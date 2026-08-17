package io.openems.edge.bms.platform.calibration;

import java.util.Objects;

import io.openems.edge.bms.platform.discharge.DischargeCurrentDirection;

/** Immutable process-policy snapshot used for every decision in one event. */
public record CalibrationEventConfiguration(CalibrationEventType eventType, String stringKey, int cellCount,
		double ratedCapacityAh, double capacityReferenceAh, Double referenceBaselineAh, double cutoffVoltagePerCell,
		double floatVoltagePerCell, double boostVoltagePerCell, DischargeCurrentDirection currentDirection,
		long mappingVersion, double floatTemperatureCoefficientMvPerCellC,
		double boostTemperatureCoefficientMvPerCellC, double currentDeadbandA,
		int sampleIntervalSeconds, int snapshotFreshnessSeconds, DischargeMethod dischargeMethod,
		DischargeEndpointMode dischargeEndpointMode, Double targetDodPercent, double initialFloatCurrentLimitA,
		double periodicFloatCurrentLimitA, double floatOvercurrentReferenceA,
		String dischargeVoltageFloorPolicy) {

	public static final long CURRENT_MAPPING_VERSION = 1L;
	public static final double DEFAULT_FLOAT_TEMPERATURE_COEFFICIENT_MV_PER_CELL_C = -3.3;
	public static final double DEFAULT_BOOST_TEMPERATURE_COEFFICIENT_MV_PER_CELL_C = -5.0;
	public static final double REFERENCE_TEMPERATURE_C = 25.0;
	public static final double CURRENT_DEADBAND_A = 0.20;
	public static final int SAMPLE_INTERVAL_SECONDS = 300;
	public static final int SNAPSHOT_FRESHNESS_SECONDS = 60;
	public static final double INITIAL_FLOAT_CURRENT_LIMIT_A = 0.100;
	public static final double PERIODIC_FLOAT_CURRENT_LIMIT_A = 0.200;
	public static final double FLOAT_OVERCURRENT_REFERENCE_A = 0.300;
	public static final String DISCHARGE_VOLTAGE_FLOOR_POLICY = "MANUFACTURER_APPROVED_FLOOR_V1";

	public CalibrationEventConfiguration {
		Objects.requireNonNull(eventType, "eventType");
		requireText(stringKey, "stringKey");
		if (cellCount <= 0) {
			throw new IllegalArgumentException("cellCount must be positive");
		}
		requirePositive(ratedCapacityAh, "ratedCapacityAh");
		requirePositive(capacityReferenceAh, "capacityReferenceAh");
		if (referenceBaselineAh != null) {
			requirePositive(referenceBaselineAh, "referenceBaselineAh");
		}
		requirePositive(cutoffVoltagePerCell, "cutoffVoltagePerCell");
		requirePositive(floatVoltagePerCell, "floatVoltagePerCell");
		requirePositive(boostVoltagePerCell, "boostVoltagePerCell");
		Objects.requireNonNull(currentDirection, "currentDirection");
		if (mappingVersion < 0) {
			throw new IllegalArgumentException("mappingVersion must not be negative");
		}
		requireFinite(floatTemperatureCoefficientMvPerCellC, "floatTemperatureCoefficientMvPerCellC");
		requireFinite(boostTemperatureCoefficientMvPerCellC, "boostTemperatureCoefficientMvPerCellC");
		requireNonNegative(currentDeadbandA, "currentDeadbandA");
		if (sampleIntervalSeconds <= 0 || sampleIntervalSeconds > 300) {
			throw new IllegalArgumentException("sampleIntervalSeconds must be between 1 and 300");
		}
		if (snapshotFreshnessSeconds <= 0) {
			throw new IllegalArgumentException("snapshotFreshnessSeconds must be positive");
		}
		requirePositive(initialFloatCurrentLimitA, "initialFloatCurrentLimitA");
		requirePositive(periodicFloatCurrentLimitA, "periodicFloatCurrentLimitA");
		requirePositive(floatOvercurrentReferenceA, "floatOvercurrentReferenceA");
		if (floatOvercurrentReferenceA <= periodicFloatCurrentLimitA) {
			throw new IllegalArgumentException("floatOvercurrentReferenceA must exceed the periodic limit");
		}
		requireText(dischargeVoltageFloorPolicy, "dischargeVoltageFloorPolicy");

		switch (eventType) {
		case INITIAL_BASELINE -> {
			if (dischargeMethod != DischargeMethod.C10 && dischargeMethod != DischargeMethod.C5) {
				throw new IllegalArgumentException("Initial Baseline dischargeMethod must be C10 or C5");
			}
			if (dischargeEndpointMode != DischargeEndpointMode.FULL_CUTOFF || targetDodPercent != null) {
				throw new IllegalArgumentException("Initial Baseline must use FULL_CUTOFF without target DOD");
			}
		}
		case PERIODIC_DISCHARGE -> {
			Objects.requireNonNull(dischargeMethod, "dischargeMethod");
			Objects.requireNonNull(dischargeEndpointMode, "dischargeEndpointMode");
			if (dischargeMethod != DischargeMethod.PERIODIC) {
				throw new IllegalArgumentException("Periodic Discharge dischargeMethod must be PERIODIC");
			}
			if (dischargeEndpointMode == DischargeEndpointMode.PARTIAL_DOD) {
				if (targetDodPercent == null || !Double.isFinite(targetDodPercent) || targetDodPercent < 35.0
						|| targetDodPercent > 65.0) {
					throw new IllegalArgumentException("Partial target DOD must be between 35 and 65 percent");
				}
			} else if (targetDodPercent != null) {
				throw new IllegalArgumentException("FULL_CUTOFF must not define target DOD");
			}
		}
		case MONTHLY_INSPECTION, SIX_MONTH_INSPECTION -> {
			if (dischargeMethod != null || dischargeEndpointMode != null || targetDodPercent != null) {
				throw new IllegalArgumentException("Inspection events must not define a discharge plan");
			}
		}
		}
	}

	public double floatCurrentLimitA() {
		return this.eventType == CalibrationEventType.INITIAL_BASELINE ? this.initialFloatCurrentLimitA
				: this.periodicFloatCurrentLimitA;
	}

	private static void requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " is required");
		}
	}

	private static void requirePositive(double value, String name) {
		if (!Double.isFinite(value) || value <= 0) {
			throw new IllegalArgumentException(name + " must be finite and positive");
		}
	}

	private static void requireNonNegative(double value, String name) {
		if (!Double.isFinite(value) || value < 0) {
			throw new IllegalArgumentException(name + " must be finite and non-negative");
		}
	}

	private static void requireFinite(double value, String name) {
		if (!Double.isFinite(value)) {
			throw new IllegalArgumentException(name + " must be finite");
		}
	}

	public enum DischargeMethod {
		C10,
		C5,
		PERIODIC
	}

	public enum DischargeEndpointMode {
		PARTIAL_DOD,
		FULL_CUTOFF
	}

}
