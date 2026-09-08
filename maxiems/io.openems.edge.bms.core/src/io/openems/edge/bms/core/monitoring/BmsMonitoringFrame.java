package io.openems.edge.bms.core.monitoring;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.openems.edge.bms.core.calculation.BmsStringSnapshot.CurrentQuality;

/** One atomic monitoring result derived from one calculator snapshot. */
public record BmsMonitoringFrame(String stringKey, UUID snapshotGeneration, long snapshotSequence,
		Instant capturedAt, Long currentMeasuredAt, CurrentQuality currentQuality, boolean stale,
		ReferenceIdentity reference, StringMeasurements string, Map<Integer, CellMeasurements> cells,
		AppliedThresholds thresholds, ActiveCalibrationContext activeCalibration, ModeEvidence operatingMode,
		BmsCurrentDirectionMapping currentDirectionMapping,
		Set<Alarm> activeAlarms, int alarmMask, List<AlarmDetail> alarmDetails, String qualityWarning) {

	public BmsMonitoringFrame {
		cells = Map.copyOf(cells);
		activeAlarms = Set.copyOf(activeAlarms);
		alarmDetails = List.copyOf(alarmDetails);
	}

	public record ReferenceIdentity(long calibrationEventId, long curveVersionId, long calibrationProcessId,
			int processAttemptNumber, long recoveryFloatSampleId, long vocSampleId, String contentHash) {
	}

	public enum OperatingMode {
		UNKNOWN, IDLE, CHARGING, FLOAT, DISCHARGING
	}

	public enum ModeSource {
		EXPLICIT_CHANNEL, ACTIVE_CALIBRATION, TELEMETRY_INFERENCE, NONE
	}

	public enum ModeQuality {
		VALID, CANDIDATE, STALE, UNAVAILABLE
	}

	/** Traceable evidence for the operating mode applied to this exact frame. */
	public record ModeEvidence(OperatingMode mode, ModeSource source, Instant resolvedAt,
			UUID snapshotGeneration, long snapshotSequence, ModeQuality quality, String reason) {
		public static ModeEvidence unknown(UUID generation, long sequence, Instant resolvedAt, String reason) {
			return new ModeEvidence(OperatingMode.UNKNOWN, ModeSource.NONE, resolvedAt, generation, sequence,
					ModeQuality.UNAVAILABLE, reason);
		}
	}

	public record StringMeasurements(Double batteryVoltageV, Double midpointVoltageV, Double batteryCurrentA,
			Double batteryPowerW, Double floatCurrentA, Double minCellVoltageV, Double maxCellVoltageV,
			Double averageCellVoltageV, Integer maxCellResistanceUohm, Double averageCellResistanceUohm,
			Double ambientTemperatureC, Double maxCellTemperatureC, Double averageCellTemperatureC,
			Double batterySocPct, Double remainingDischargeHours, Double batterySohPct,
			Double minimumCellSohPct) {
	}

	public record CellMeasurements(int cellIndex, Double voltageV, Double resistanceUohm,
			Double temperatureC, Double socPct, Double sohPct, String availabilityWarning) {
	}

	public record AppliedThresholds(double lowCellDeviationFraction, double highCellDeviationFraction,
			double batteryVoltageLowV, double batteryVoltageHighV, double resistanceBaselineMultiplier,
			double cellTemperatureAboveAverageC, double cellTemperatureAboveAmbientC,
			double floatCurrentBaselineMultiplier, double floatChargeOvercurrentA, double chargeOvercurrentA, double lowSocPct,
			double highAmbientTemperatureC, double midpointImbalanceV) {
	}

	/** Stable bit positions exported to Modbus and persisted alarm history. */
	public enum Alarm {
		LOW_CELL_VOLTAGE(0), HIGH_CELL_VOLTAGE(1), BATTERY_VOLTAGE_LOW(2), BATTERY_VOLTAGE_HIGH(3),
		CELL_RESISTANCE(4), CELL_TEMPERATURE(5), FLOAT_CHARGE_OVERCURRENT(6), CHARGE_OVERCURRENT(7),
		LOW_SOC(8), HIGH_AMBIENT_TEMPERATURE(9), MIDPOINT_VOLTAGE(10), SENSOR_MODULE_FAILURE(11);

		private final int bit;

		Alarm(int bit) {
			this.bit = bit;
		}

		public int bit() {
			return this.bit;
		}

		public int mask() {
			return 1 << this.bit;
		}
	}

	public record AlarmDetail(Alarm alarm, Integer cellIndex, Double observedValue,
			Double thresholdValue, String reason) {
	}
}
