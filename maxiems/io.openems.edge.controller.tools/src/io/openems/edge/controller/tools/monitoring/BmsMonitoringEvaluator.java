package io.openems.edge.controller.tools.monitoring;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.ArrayList;

import io.openems.edge.bms.core.calculation.BmsStringSnapshot;
import io.openems.edge.bms.core.monitoring.ActiveCalibrationContext;
import io.openems.edge.bms.core.monitoring.BmsCurrentDirectionMapping;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.Alarm;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.AlarmDetail;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.ModeEvidence;
import io.openems.edge.bms.core.monitoring.InitialBaselineReferenceDataset;

/** Pure function that derives the complete monitoring frame from one snapshot. */
public final class BmsMonitoringEvaluator {

	private BmsMonitoringEvaluator() {
	}

	public static BmsMonitoringFrame evaluate(String stringKey, BmsStringSnapshot snapshot,
			InitialBaselineReferenceDataset baseline, ActiveCalibrationContext context,
			BmsMonitoringPolicy policy, BmsCurrentDirectionMapping currentDirectionMapping,
			ModeEvidence mode, long nowMillis) {
		if (snapshot == null) throw new IllegalArgumentException("snapshot is required");
		if (baseline == null) throw new IllegalArgumentException("approved Initial Baseline is required");
		if (context == null) context = ActiveCalibrationContext.none();
		if (policy == null) policy = BmsMonitoringPolicy.defaults();
		if (currentDirectionMapping == null) throw new IllegalArgumentException("current direction mapping is required");
		if (mode == null) throw new IllegalArgumentException("operating mode evidence is required");

		var alarms = EnumSet.noneOf(Alarm.class);
		var details = new ArrayList<AlarmDetail>();
		var cells = new LinkedHashMap<Integer, BmsMonitoringFrame.CellMeasurements>();
		double sohTotal = 0;
		int sohCount = 0;
		Double minimumSoh = null;
		for (var entry : snapshot.cells().entrySet()) {
			var value = entry.getValue();
			cells.put(entry.getKey(), new BmsMonitoringFrame.CellMeasurements(entry.getKey(), value.voltage(),
					value.internalResistance() == null ? null : value.internalResistance().doubleValue(),
					value.temperature(), value.soc(), value.soh(), value.availabilityWarning()));
			if (finite(value.soh())) {
				sohTotal += value.soh();
				sohCount++;
				minimumSoh = minimumSoh == null ? value.soh() : Math.min(minimumSoh, value.soh());
			}
			if (value.availabilityWarning() != null) {
				add(alarms, details, Alarm.SENSOR_MODULE_FAILURE, entry.getKey(), null, null,
						value.availabilityWarning());
			}
		}

		var averageVoltage = snapshot.averageVoltage();
		var averageTemperature = snapshot.averageTemperature();
		var ambient = snapshot.ambientTemperature();
		for (var entry : snapshot.cells().entrySet()) {
			var cell = entry.getValue();
			if (finite(cell.voltage()) && finite(averageVoltage)) {
				double low = averageVoltage * (1.0 - policy.cellVoltageDeviationFraction());
				double high = averageVoltage * (1.0 + policy.cellVoltageDeviationFraction());
				if (cell.voltage() < low) add(alarms, details, Alarm.LOW_CELL_VOLTAGE, entry.getKey(), cell.voltage(), low,
						"Cell voltage is below the live-average deviation limit");
				if (cell.voltage() > high) add(alarms, details, Alarm.HIGH_CELL_VOLTAGE, entry.getKey(), cell.voltage(), high,
						"Cell voltage is above the live-average deviation limit");
			}
			if (finite(cell.internalResistance())) {
				var reference = baseline.recoveryFloatSnapshot().cells().get(entry.getKey() - 1).resistanceUohm();
				if (reference != null) {
					double threshold = reference * policy.resistanceBaselineMultiplier();
					if (cell.internalResistance() > threshold) add(alarms, details, Alarm.CELL_RESISTANCE,
							entry.getKey(), cell.internalResistance().doubleValue(), threshold,
							"Cell resistance exceeds its Initial Baseline");
				}
			}
			if (finite(cell.temperature())) {
				if (finite(averageTemperature)
						&& cell.temperature() > averageTemperature + policy.cellTemperatureAboveAverageC()) {
					add(alarms, details, Alarm.CELL_TEMPERATURE, entry.getKey(), cell.temperature(),
							averageTemperature + policy.cellTemperatureAboveAverageC(),
							"Cell temperature exceeds live average");
				}
				if (finite(ambient) && cell.temperature() > ambient + policy.cellTemperatureAboveAmbientC()) {
					add(alarms, details, Alarm.CELL_TEMPERATURE, entry.getKey(), cell.temperature(),
							ambient + policy.cellTemperatureAboveAmbientC(),
							"Cell temperature exceeds ambient");
				}
			}
		}

		var voltage = snapshot.stringVoltage();
		if (finite(voltage) && voltage < policy.batteryVoltageLowV()) add(alarms, details,
				Alarm.BATTERY_VOLTAGE_LOW, null, voltage, policy.batteryVoltageLowV(), "Battery voltage is low");
		if (finite(voltage) && voltage > policy.batteryVoltageHighV()) add(alarms, details,
				Alarm.BATTERY_VOLTAGE_HIGH, null, voltage, policy.batteryVoltageHighV(), "Battery voltage is high");
		if (finite(snapshot.stringSoc()) && snapshot.stringSoc() < policy.lowSocPct()) add(alarms, details,
				Alarm.LOW_SOC, null, snapshot.stringSoc(), policy.lowSocPct(), "Battery SoC is low");
		if (finite(ambient) && ambient > policy.highAmbientTemperatureC()) add(alarms, details,
				Alarm.HIGH_AMBIENT_TEMPERATURE, null, ambient, policy.highAmbientTemperatureC(),
				"Ambient temperature is high");
		if (finite(voltage) && finite(snapshot.midpointVoltage())) {
			double imbalance = Math.abs(snapshot.midpointVoltage() - voltage / 2.0);
			if (imbalance > policy.midpointImbalanceV()) add(alarms, details, Alarm.MIDPOINT_VOLTAGE, null,
					imbalance, policy.midpointImbalanceV(), "Midpoint half-string imbalance is high");
		}

		double floatReference = baseline.evidence().get("CHARGER_OUTPUT_CURRENT").numericValue();
		double floatThreshold = floatReference * policy.floatCurrentBaselineMultiplier();
		double chargeThreshold = context.chargeCurrentLimitA() == null
				? baseline.ratedCapacityAh() * policy.chargeOvercurrentCapacityFraction()
				: context.chargeCurrentLimitA();
		Double domainCurrent = finite(snapshot.stringCurrent())
				? currentDirectionMapping.toDomainCurrent(snapshot.stringCurrent()) : null;
		Double chargeCurrent = domainCurrent != null && domainCurrent < 0 ? -domainCurrent : null;
		boolean validMode = mode.quality() == BmsMonitoringFrame.ModeQuality.VALID;
		boolean floatMode = validMode && mode.mode() == BmsMonitoringFrame.OperatingMode.FLOAT;
		boolean chargeMode = validMode && (mode.mode() == BmsMonitoringFrame.OperatingMode.CHARGING || floatMode);
		if (floatMode && chargeCurrent != null && chargeCurrent > floatThreshold) add(alarms, details,
				Alarm.FLOAT_CHARGE_OVERCURRENT, null, chargeCurrent, floatThreshold,
				"Float current exceeds Initial Baseline multiplier");
		if (chargeMode && chargeCurrent != null && chargeCurrent > chargeThreshold) add(alarms, details,
				Alarm.CHARGE_OVERCURRENT, null, chargeCurrent, chargeThreshold, "Charge current exceeds applied limit");

		long freshnessMillis = policy.snapshotFreshnessSeconds() * 1_000L;
		boolean snapshotStale = nowMillis - snapshot.capturedAt() > freshnessMillis;
		boolean currentStale = snapshot.currentMeasuredAt() == null
				|| nowMillis - snapshot.currentMeasuredAt() > freshnessMillis;
		boolean stale = snapshotStale || currentStale;
		if (stale || snapshot.stringWarning() != null || snapshot.currentWarning() != null
				|| snapshot.currentQuality() == BmsStringSnapshot.CurrentQuality.MISSING
				|| snapshot.currentQuality() == BmsStringSnapshot.CurrentQuality.COMMUNICATION_FAILED
				|| snapshot.currentQuality() == BmsStringSnapshot.CurrentQuality.TIMESTAMP_MISSING) {
			add(alarms, details, Alarm.SENSOR_MODULE_FAILURE, null, null, null,
					stale ? "Monitoring snapshot is stale" : "Snapshot quality warning");
		}
		int alarmMask = alarms.stream().mapToInt(Alarm::mask).reduce(0, (left, right) -> left | right);
		Double current = domainCurrent;
		Double power = finite(voltage) && finite(current) ? voltage * current : null;
		Double averageSoh = sohCount == 0 ? null : sohTotal / sohCount;
		Double remainingDischargeHours = validMode
				&& mode.mode() == BmsMonitoringFrame.OperatingMode.DISCHARGING
				&& current != null && current > 0 && finite(snapshot.stringSoc())
				? baseline.curve().stringSafeUsableCapacityAh() * snapshot.stringSoc() / 100.0 / current
				: null;
		var thresholds = new BmsMonitoringFrame.AppliedThresholds(policy.cellVoltageDeviationFraction(),
				policy.cellVoltageDeviationFraction(), policy.batteryVoltageLowV(), policy.batteryVoltageHighV(),
				policy.resistanceBaselineMultiplier(), policy.cellTemperatureAboveAverageC(),
				policy.cellTemperatureAboveAmbientC(), policy.floatCurrentBaselineMultiplier(), floatThreshold, chargeThreshold,
				policy.lowSocPct(), policy.highAmbientTemperatureC(), policy.midpointImbalanceV());
		var string = new BmsMonitoringFrame.StringMeasurements(voltage, snapshot.midpointVoltage(), current, power,
				floatMode ? chargeCurrent : null, snapshot.minVoltage(), snapshot.maxVoltage(), snapshot.averageVoltage(),
				snapshot.maxResistance(), snapshot.averageResistance(), ambient, snapshot.maxTemperature(),
				averageTemperature, snapshot.stringSoc(), remainingDischargeHours, averageSoh, minimumSoh);
		var reference = new BmsMonitoringFrame.ReferenceIdentity(baseline.calibrationEventId(), baseline.curve().id(),
				baseline.curve().calibrationProcessId(), baseline.curve().processAttemptNumber(),
				baseline.recoveryFloatSnapshot().sampleId(), baseline.vocSnapshot().sampleId(),
				baseline.curve().contentHash());
		return new BmsMonitoringFrame(stringKey, snapshot.generation(), snapshot.sequence(),
				Instant.ofEpochMilli(snapshot.capturedAt()), snapshot.currentMeasuredAt(), snapshot.currentQuality(), stale,
				reference, string, cells, thresholds, context, mode, currentDirectionMapping, alarms, alarmMask, details,
				snapshot.stringWarning());
	}

	private static boolean finite(Number value) {
		return value != null && Double.isFinite(value.doubleValue());
	}

	private static void add(EnumSet<Alarm> alarms, ArrayList<AlarmDetail> details, Alarm alarm,
			Integer cellIndex, Double observed, Double threshold, String reason) {
		alarms.add(alarm);
		details.add(new AlarmDetail(alarm, cellIndex, observed, threshold, reason));
	}
}
