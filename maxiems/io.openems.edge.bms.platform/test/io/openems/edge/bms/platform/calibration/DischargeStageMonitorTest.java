package io.openems.edge.bms.platform.calibration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.UUID;

import org.junit.Test;

import io.openems.edge.bms.core.calculation.BmsStringSnapshot;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.Recommendation;
import io.openems.edge.bms.platform.calibration.DischargeStageMonitor.CapacityResultMethod;
import io.openems.edge.bms.platform.calibration.DischargeStageMonitor.EndpointType;
import io.openems.edge.bms.platform.discharge.DischargeCurrentDirection;

public class DischargeStageMonitorTest {

	@Test
	public void demoTimeScaleMakesTenWallClockMinutesIntegrateAsTenDischargeHours() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new DischargeStageMonitor();
		CalibrationStageEvaluation<DischargeStageMonitor.Checkpoint> evaluation = null;
		for (int sample = 0; sample <= 60; sample++) {
			long measurementTime = CalibrationTestFixtures.BASE_TIME + sample * 10_000L;
			evaluation = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
					CalibrationTestFixtures.measurement(configuration, sample + 1, measurementTime, 10.0, 25.0,
							2.0, 2.0, 2.0),
					evaluation == null ? null : evaluation.checkpoint(), measurementTime,
					CalibrationDemoTimeScale.DEMO_MINUTE_PER_SECOND);
		}
		assertEquals(10.0 / 6.0, evaluation.checkpoint().lastDeltaAh(), 0.000001);
		assertEquals(100.0, evaluation.checkpoint().rawUsedAh(), 0.000001);
	}

	@Test
	public void integratesOnceAndRejectsDuplicateRegressedStaleAndMissingCells() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new DischargeStageMonitor();
		long firstTime = CalibrationTestFixtures.BASE_TIME;
		var first = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 10, firstTime, 10.0, 25.0, 2.0, 2.0, 2.0), null,
				firstTime);
		var second = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 11, firstTime + 10_000, 10.0, 25.0, 2.0, 2.0,
						2.0),
				first.checkpoint(), firstTime + 10_000);
		assertEquals(10.0 / 360.0, second.checkpoint().rawUsedAh(), 0.000001);

		var duplicate = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 11, firstTime + 40_000, 10.0, 25.0, 2.0, 2.0,
						2.0),
				second.checkpoint(), firstTime + 40_000);
		assertTrue(duplicate.blockers().contains(CalibrationBlocker.MEASUREMENT_SEQUENCE_REPEATED));
		assertEquals(second.checkpoint().rawUsedAh(), duplicate.checkpoint().rawUsedAh(), 0.0);

		var regressed = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 9, firstTime + 40_000, 10.0, 25.0, 2.0, 2.0,
						2.0),
				second.checkpoint(), firstTime + 40_000);
		assertTrue(regressed.blockers().contains(CalibrationBlocker.MEASUREMENT_SEQUENCE_REGRESSED));

		var stale = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 12, firstTime, 10.0, 25.0, 2.0, 2.0, 2.0),
				second.checkpoint(), firstTime + 60_001);
		assertTrue(stale.blockers().contains(CalibrationBlocker.SNAPSHOT_STALE));

		var missingCell = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 12, firstTime + 40_000, 10.0, 25.0, 2.0, 2.0),
				second.checkpoint(), firstTime + 40_000);
		assertTrue(missingCell.blockers().contains(CalibrationBlocker.CELL_DATA_INCOMPLETE));
	}


	@Test
	public void acceptsNewGenerationWithMonotonicSourceTime() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new DischargeStageMonitor();
		var first = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 100, CalibrationTestFixtures.BASE_TIME, 12.0, 25.0,
						2.0, 2.0, 2.0),
				null, CalibrationTestFixtures.BASE_TIME);
		var restarted = CalibrationTestFixtures.measurement(configuration, UUID.randomUUID(), 1,
				CalibrationTestFixtures.BASE_TIME + 10_000, 12.0, 25.0, BmsStringSnapshot.CurrentQuality.FRESH, null,
				2.0, 2.0, 2.0);
		var evaluation = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE, restarted,
				first.checkpoint(), CalibrationTestFixtures.BASE_TIME + 10_000);
		assertTrue(evaluation.blockers().isEmpty());
		assertEquals(0.0, evaluation.checkpoint().rawUsedAh(), 0.0);
	}

	@Test
	public void sameGenerationAfterWorkerDowntimeBecomesAnchorWithoutIntegratingGap() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new DischargeStageMonitor();
		var first = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 100, CalibrationTestFixtures.BASE_TIME, 12.0, 25.0,
						2.0, 2.0, 2.0),
				null, CalibrationTestFixtures.BASE_TIME);
		long afterDowntime = CalibrationTestFixtures.BASE_TIME
				+ (configuration.sampleIntervalSeconds() + 30L) * 1_000L;
		var anchored = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 101, afterDowntime, 12.0, 25.0, 2.0, 2.0, 2.0),
				first.checkpoint(), afterDowntime);

		assertTrue(anchored.blockers().isEmpty());
		assertEquals(first.checkpoint().rawUsedAh(), anchored.checkpoint().rawUsedAh(), 0.0);
		assertEquals(0.0, anchored.checkpoint().lastDeltaAh(), 0.0);
	}

	@Test
	public void cutoffUsesLowestVoltageThenCellIdAndFreezesEndpoint() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new DischargeStageMonitor();
		var first = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 1, CalibrationTestFixtures.BASE_TIME, 10.0, 20.0, 2.0,
						2.0, 2.0),
				null, CalibrationTestFixtures.BASE_TIME);
		var cutoff = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 2, CalibrationTestFixtures.BASE_TIME + 10_000, 10.0,
						30.0, 1.84, 1.83, 1.83),
				first.checkpoint(), CalibrationTestFixtures.BASE_TIME + 10_000);
		assertEquals(Recommendation.READY_TO_COMPLETE, cutoff.recommendation());
		assertEquals(EndpointType.CUTOFF, cutoff.checkpoint().endpoint().type());
		assertEquals(Integer.valueOf(2), cutoff.checkpoint().endpoint().cellId());
		assertEquals(CapacityResultMethod.FULL_CUTOFF, cutoff.checkpoint().endpoint().resultMethod());
		assertEquals(25.0, cutoff.checkpoint().endpoint().representativeTemperatureC(), 0.000001);
		assertEquals(1.0, cutoff.checkpoint().endpoint().kcFactor(), 0.000001);

		var postEndpoint = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 3, CalibrationTestFixtures.BASE_TIME + 40_000, 100.0,
						25.0, 1.70, 1.70, 1.70),
				cutoff.checkpoint(), CalibrationTestFixtures.BASE_TIME + 40_000);
		assertEquals(cutoff.checkpoint(), postEndpoint.checkpoint());
	}

	@Test
	public void partialDodGetsMilestoneAndNeverClaimsFullCapacitySoh() {
		var configuration = CalibrationTestFixtures.periodic(DischargeCurrentDirection.POSITIVE, 35.0);
		var monitor = new DischargeStageMonitor();
		var first = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 1, CalibrationTestFixtures.BASE_TIME, 12_600.0, 25.0,
						2.0, 2.0, 2.0),
				null, CalibrationTestFixtures.BASE_TIME);
		var endpoint = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 2, CalibrationTestFixtures.BASE_TIME + 10_000,
						12_600.0, 25.0, 2.0, 2.0, 2.0),
				first.checkpoint(), CalibrationTestFixtures.BASE_TIME + 10_000);
		assertEquals(EndpointType.TARGET_DOD, endpoint.checkpoint().endpoint().type());
		assertEquals(CapacityResultMethod.PARTIAL_DOD_COMPARISON,
				endpoint.checkpoint().endpoint().resultMethod());
		assertNull(endpoint.checkpoint().endpoint().capacitySohPercent());
		assertNull(endpoint.checkpoint().endpoint().kcFactor());
		assertTrue(endpoint.milestones().stream().anyMatch(milestone -> milestone.value() == 35.0));
	}

	@Test
	public void outOfRangeKcTemperatureBlocksOfficialCutoffResult() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new DischargeStageMonitor();
		var endpoint = monitor.evaluate(configuration, CalibrationStageType.DISCHARGE,
				CalibrationTestFixtures.measurement(configuration, 1, CalibrationTestFixtures.BASE_TIME, 10.0, 46.0,
						1.80, 2.0, 2.0),
				null, CalibrationTestFixtures.BASE_TIME);
		assertEquals(Recommendation.BLOCKED, endpoint.recommendation());
		assertTrue(endpoint.blockers().contains(CalibrationBlocker.KC_TEMPERATURE_OUT_OF_RANGE));
		assertNull(endpoint.checkpoint().endpoint().correctedAh());
		assertFalse(endpoint.checkpoint().endpoint().resultMethod() == CapacityResultMethod.PARTIAL_DOD_COMPARISON);
	}
}
