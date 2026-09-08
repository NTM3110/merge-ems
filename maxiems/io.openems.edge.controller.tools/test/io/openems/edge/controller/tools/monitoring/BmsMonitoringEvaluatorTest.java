package io.openems.edge.controller.tools.monitoring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.Test;

import io.openems.edge.bms.core.calculation.BmsStringSnapshot;
import io.openems.edge.bms.core.calculation.BmsStringSnapshot.CurrentQuality;
import io.openems.edge.bms.core.monitoring.ActiveCalibrationContext;
import io.openems.edge.bms.core.monitoring.BmsCurrentDirectionMapping;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.Alarm;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.ModeEvidence;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.ModeQuality;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.ModeSource;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame.OperatingMode;
import io.openems.edge.bms.core.monitoring.InitialBaselineReferenceDataset;

public class BmsMonitoringEvaluatorTest {

	@Test
	public void derivesMetricsAndBaselineAlarmsFromOneSnapshot() {
		long now = 1_000_000L;
		var snapshot = snapshot(now, 210.0, 50.0, 2_300, 80.0);
		var frame = BmsMonitoringEvaluator.evaluate("str1", snapshot, baseline(), ActiveCalibrationContext.none(),
				BmsMonitoringPolicy.defaults(), BmsCurrentDirectionMapping.NEGATIVE,
				mode(snapshot, OperatingMode.FLOAT), now);

		assertEquals(-10_500.0, frame.string().batteryPowerW(), 0.0);
		assertEquals(87.5, frame.string().batterySohPct(), 0.0);
		assertEquals(80.0, frame.string().minimumCellSohPct(), 0.0);
		assertTrue(frame.activeAlarms().contains(Alarm.CELL_RESISTANCE));
		assertTrue(frame.activeAlarms().contains(Alarm.FLOAT_CHARGE_OVERCURRENT));
		assertTrue(frame.activeAlarms().contains(Alarm.CHARGE_OVERCURRENT));
		assertEquals(50.0, frame.string().floatCurrentA(), 0.0);
		assertEquals(0.3, frame.thresholds().floatChargeOvercurrentA(), 0.000_001);
		assertEquals(BmsCurrentDirectionMapping.NEGATIVE, frame.currentDirectionMapping());
		assertTrue((frame.alarmMask() & Alarm.CELL_RESISTANCE.mask()) != 0);
		assertFalse(frame.stale());
	}

	@Test
	public void staleAndQualityWarningsUseSensorFailureBit() {
		long capturedAt = 1_000_000L;
		var frame = BmsMonitoringEvaluator.evaluate("str1", snapshot(capturedAt, 210.0, 0.1, 1_800, 95.0),
				baseline(), ActiveCalibrationContext.none(), BmsMonitoringPolicy.defaults(),
				BmsCurrentDirectionMapping.NEGATIVE,
				ModeEvidence.unknown(UUID.randomUUID(), 7, Instant.ofEpochMilli(capturedAt), "test"),
				capturedAt + 61_000L);
		assertTrue(frame.stale());
		assertTrue(frame.activeAlarms().contains(Alarm.SENSOR_MODULE_FAILURE));
	}

	@Test
	public void freshRetainedCurrentDoesNotCreateSensorFailure() {
		long now = 1_000_000L;
		var source = snapshot(now, 210.0, 0.1, 1_800, 95.0);
		var retained = new BmsStringSnapshot(source.generation(), source.sequence(), source.capturedAt(),
				source.configuredCellCount(), source.ambientTemperature(), source.stringCurrent(),
				source.currentMeasuredAt(), CurrentQuality.RETAINED, null, source.stringSoc(), source.stringSoh(),
				source.stringVoltage(), source.midpointVoltage(), source.averageVoltage(), source.averageTemperature(),
				source.averageResistance(), source.maxVoltage(), source.maxVoltageCellIndex(), source.minVoltage(),
				source.minVoltageCellIndex(), source.maxTemperature(), source.maxTemperatureCellIndex(),
				source.minTemperature(), source.minTemperatureCellIndex(), source.maxResistance(),
				source.maxResistanceCellIndex(), source.minResistance(), source.minResistanceCellIndex(),
				source.cells(), null);
		var frame = BmsMonitoringEvaluator.evaluate("str1", retained, baseline(), ActiveCalibrationContext.none(),
				BmsMonitoringPolicy.defaults(), BmsCurrentDirectionMapping.NEGATIVE,
				mode(retained, OperatingMode.IDLE), now);
		assertFalse(frame.activeAlarms().contains(Alarm.SENSOR_MODULE_FAILURE));
	}

	@Test
	public void dischargeMagnitudeNeverRaisesChargeAlarms() {
		long now = 1_000_000L;
		var snapshot = snapshot(now, 210.0, -50.0, 1_800, 95.0);
		var frame = BmsMonitoringEvaluator.evaluate("str1", snapshot, baseline(), ActiveCalibrationContext.none(),
				BmsMonitoringPolicy.defaults(), BmsCurrentDirectionMapping.NEGATIVE,
				mode(snapshot, OperatingMode.DISCHARGING), now);
		assertEquals(50.0, frame.string().batteryCurrentA(), 0.0);
		assertFalse(frame.activeAlarms().contains(Alarm.FLOAT_CHARGE_OVERCURRENT));
		assertFalse(frame.activeAlarms().contains(Alarm.CHARGE_OVERCURRENT));
	}

	@Test
	public void unknownModeSuppressesBothChargeAlarms() {
		long now = 1_000_000L;
		var snapshot = snapshot(now, 210.0, 50.0, 1_800, 95.0);
		var frame = BmsMonitoringEvaluator.evaluate("str1", snapshot, baseline(), ActiveCalibrationContext.none(),
				BmsMonitoringPolicy.defaults(), BmsCurrentDirectionMapping.NEGATIVE,
				ModeEvidence.unknown(snapshot.generation(), snapshot.sequence(), Instant.ofEpochMilli(now), "restart"), now);
		assertFalse(frame.activeAlarms().contains(Alarm.FLOAT_CHARGE_OVERCURRENT));
		assertFalse(frame.activeAlarms().contains(Alarm.CHARGE_OVERCURRENT));
	}

	@Test
	public void chargingModeRaisesOnlyGenericChargeAlarm() {
		long now = 1_000_000L;
		var snapshot = snapshot(now, 250.0, 50.0, 1_800, 95.0);
		var frame = BmsMonitoringEvaluator.evaluate("str1", snapshot, baseline(), ActiveCalibrationContext.none(),
				BmsMonitoringPolicy.defaults(), BmsCurrentDirectionMapping.NEGATIVE,
				mode(snapshot, OperatingMode.CHARGING), now);
		assertFalse(frame.activeAlarms().contains(Alarm.FLOAT_CHARGE_OVERCURRENT));
		assertTrue(frame.activeAlarms().contains(Alarm.CHARGE_OVERCURRENT));
	}

	@Test
	public void floatModeKeepsTwoIndependentAlarmDetails() {
		long now = 1_000_000L;
		var snapshot = snapshot(now, 253.0, 50.0, 1_800, 95.0);
		var frame = BmsMonitoringEvaluator.evaluate("str1", snapshot, baseline(), ActiveCalibrationContext.none(),
				BmsMonitoringPolicy.defaults(), BmsCurrentDirectionMapping.NEGATIVE,
				mode(snapshot, OperatingMode.FLOAT), now);
		assertEquals(1, frame.alarmDetails().stream()
				.filter(value -> value.alarm() == Alarm.FLOAT_CHARGE_OVERCURRENT).count());
		assertEquals(1, frame.alarmDetails().stream()
				.filter(value -> value.alarm() == Alarm.CHARGE_OVERCURRENT).count());
	}

	@Test
	public void positiveDischargeMappingAlsoPreservesChargeSemantics() {
		long now = 1_000_000L;
		var snapshot = snapshot(now, 250.0, -50.0, 1_800, 95.0);
		var frame = BmsMonitoringEvaluator.evaluate("str1", snapshot, baseline(), ActiveCalibrationContext.none(),
				BmsMonitoringPolicy.defaults(), BmsCurrentDirectionMapping.POSITIVE,
				mode(snapshot, OperatingMode.CHARGING), now);
		assertEquals(-50.0, frame.string().batteryCurrentA(), 0.0);
		assertTrue(frame.activeAlarms().contains(Alarm.CHARGE_OVERCURRENT));
	}

	private static ModeEvidence mode(BmsStringSnapshot snapshot, OperatingMode mode) {
		return new ModeEvidence(mode, ModeSource.TELEMETRY_INFERENCE, Instant.ofEpochMilli(snapshot.capturedAt()),
				snapshot.generation(), snapshot.sequence(), ModeQuality.VALID, "test");
	}

	private static BmsStringSnapshot snapshot(long capturedAt, double voltage, double current,
			int firstResistance, double firstSoh) {
		var cells = Map.of(
				1, new BmsStringSnapshot.Cell(1, 1.8, 25.0, firstResistance, 60.0, firstSoh, 1_800.0, null),
				2, new BmsStringSnapshot.Cell(2, 1.9, 25.0, 1_800, 61.0, 95.0, 1_800.0, null));
		return new BmsStringSnapshot(UUID.randomUUID(), 7, capturedAt, 2, 25.0, current, capturedAt,
				CurrentQuality.FRESH, null, 60.5, 90.0, voltage, voltage / 2.0, 1.85, 25.0, 2_050.0,
				1.9, 2, 1.8, 1, 25.0, 1, 25.0, 1, firstResistance, 1, 1_800, 2, cells, null);
	}

	private static InitialBaselineReferenceDataset baseline() {
		var cells = List.of(
				new InitialBaselineReferenceDataset.CellMeasurement(1, 2.3, 25.0, 1_800, 100.0, 100.0, "VALID", null),
				new InitialBaselineReferenceDataset.CellMeasurement(2, 2.3, 25.0, 1_800, 100.0, 100.0, "VALID", null));
		var snapshot = new InitialBaselineReferenceDataset.PersistedSnapshot(1, 2, 0, UUID.randomUUID(), 1,
				Instant.EPOCH, 0.1, 0.1, 253.0, 126.5, 2.3, 25.0, 25.0, cells);
		var evidence = Map.of("CHARGER_OUTPUT_CURRENT",
				new InitialBaselineReferenceDataset.Evidence(1, "CHARGER_OUTPUT_CURRENT", "PASS", 0.1, "A", 1L,
						Instant.EPOCH));
		return new InitialBaselineReferenceDataset(42, UUID.randomUUID(), "str1", 2, 200.0, Instant.EPOCH,
				Instant.EPOCH, UUID.randomUUID(), new InitialBaselineReferenceDataset.CurveVersion(3, 2, 0, 1, 200.0,
						180.0, 190.0, 2, 0, "hash", Instant.EPOCH), snapshot, snapshot, evidence, List.of(), List.of());
	}
}
