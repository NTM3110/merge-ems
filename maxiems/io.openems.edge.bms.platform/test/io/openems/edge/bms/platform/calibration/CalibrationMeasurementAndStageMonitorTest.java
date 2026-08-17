package io.openems.edge.bms.platform.calibration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import io.openems.edge.bms.core.calculation.BmsStringSnapshot;
import io.openems.edge.bms.platform.calibration.CalibrationCalculations.FloatCurrentResult;
import io.openems.edge.bms.platform.calibration.CalibrationStageEvaluation.Recommendation;
import io.openems.edge.bms.platform.discharge.DischargeCurrentDirection;

public class CalibrationMeasurementAndStageMonitorTest {

	@Test
	public void adaptsBothDirectionsAndPreservesSnapshotProvenanceAndCells() {
		var positive = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var negative = CalibrationTestFixtures.initial(DischargeCurrentDirection.NEGATIVE);
		var positiveMeasurement = CalibrationTestFixtures.measurement(positive, 1, CalibrationTestFixtures.BASE_TIME,
				10.0, 25.0, 2.1, 2.1, 2.1);
		var negativeMeasurement = CalibrationTestFixtures.measurement(negative, 1, CalibrationTestFixtures.BASE_TIME,
				-10.0, 25.0, 2.1, 2.1, 2.1);
		assertEquals(10.0, positiveMeasurement.domainCurrentA(), 0.000001);
		assertEquals(10.0, negativeMeasurement.domainCurrentA(), 0.000001);
		assertEquals(CalibrationTestFixtures.GENERATION, negativeMeasurement.snapshotGeneration());
		assertEquals(CalibrationTestFixtures.BASE_TIME, negativeMeasurement.currentMeasuredAt().longValue());
		assertEquals(DischargeCurrentDirection.NEGATIVE, negativeMeasurement.currentDirection());
		assertEquals(7, negativeMeasurement.mappingVersion());
		assertEquals(3, negativeMeasurement.cells().size());
		assertEquals(Integer.valueOf(1_000), negativeMeasurement.cells().get(1).internalResistanceUohm());
	}

	@Test
	public void floatMonitorUsesCurrentBelowDeadbandAndInvalidatesBadWindow() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new FloatChargeStageMonitor();
		var valid = CalibrationTestFixtures.measurement(configuration, 1, CalibrationTestFixtures.BASE_TIME, -0.099,
				25.0, 2.30, 2.30, 2.30);
		var evaluation = monitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, valid, null,
				CalibrationTestFixtures.BASE_TIME);
		assertEquals(Recommendation.READY_TO_COMPLETE, evaluation.recommendation());
		assertEquals(FloatCurrentResult.PASS, evaluation.checkpoint().result());
		assertTrue(evaluation.blockers().isEmpty());

		var retained = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 2,
				CalibrationTestFixtures.BASE_TIME + 1_000, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.RETAINED,
				null, 2.30, 2.30, 2.30);
		var invalid = monitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, retained,
				evaluation.checkpoint(), CalibrationTestFixtures.BASE_TIME + 1_000);
		assertEquals(Recommendation.BLOCKED, invalid.recommendation());
		assertEquals(FloatCurrentResult.DATA_INVALID, invalid.checkpoint().result());
		assertTrue(invalid.checkpoint().invalidWindow());

		var restarted = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 3,
				CalibrationTestFixtures.BASE_TIME + 2_000, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.FRESH,
				null, 2.30, 2.30, 2.30);
		var restartedEvaluation = monitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT,
				restarted, invalid.checkpoint(), CalibrationTestFixtures.BASE_TIME + 2_000);
		assertEquals(1, restartedEvaluation.checkpoint().sampleCount());
		assertEquals(0.050, restartedEvaluation.checkpoint().maxFloatCurrentA(), 0.000001);
		assertFalse(restartedEvaluation.checkpoint().invalidWindow());
	}

	@Test
	public void retainedCurrentIsSkippedUntilStaleAndFreshCurrentResumesTheWindow() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new FloatChargeStageMonitor();
		long measuredAt = CalibrationTestFixtures.BASE_TIME;
		var fresh = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 1,
				measuredAt, measuredAt, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.FRESH, null,
				2.30, 2.30, 2.30);
		var accepted = monitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, fresh, null,
				measuredAt);
		assertEquals(1, accepted.checkpoint().sampleCount());

		var retained = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 2,
				measuredAt + 1_000, measuredAt, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.RETAINED, null,
				2.30, 2.30, 2.30);
		assertTrue(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, retained, measuredAt + 1_000,
				measuredAt, false));
		// The worker/store drops this evaluation, so its accepted checkpoint remains exact.
		assertEquals(1, accepted.checkpoint().sampleCount());

		long staleAt = measuredAt + configuration.snapshotFreshnessSeconds() * 1_000L;
		var staleRetained = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 3,
				staleAt, measuredAt, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.RETAINED, null,
				2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, staleRetained, staleAt,
				measuredAt, false));
		var stale = monitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, staleRetained,
				accepted.checkpoint(), staleAt);
		assertEquals(List.of(CalibrationBlocker.CURRENT_STALE), stale.blockers());
		assertEquals(1, stale.checkpoint().sampleCount());
		assertTrue(stale.checkpoint().invalidWindow());
		assertTrue(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, staleRetained, staleAt + 1,
				measuredAt, true));

		var resumed = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 4,
				staleAt + 1_000, staleAt + 1_000, -0.060, 25.0, BmsStringSnapshot.CurrentQuality.FRESH, null,
				2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, resumed, staleAt + 1_000,
				measuredAt, true));
		var recovered = monitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, resumed,
				stale.checkpoint(), staleAt + 1_000);
		assertTrue(recovered.blockers().isEmpty());
		assertEquals(1, recovered.checkpoint().sampleCount());
		assertFalse(recovered.checkpoint().invalidWindow());

		var communicationFailed = CalibrationTestFixtures.measurement(configuration,
				CalibrationTestFixtures.GENERATION, 5, staleAt + 2_000, staleAt + 1_000, -0.060, 25.0,
				BmsStringSnapshot.CurrentQuality.COMMUNICATION_FAILED, null, 2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, communicationFailed,
				staleAt + 2_000, staleAt + 1_000, false));
		assertTrue(monitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, communicationFailed,
				recovered.checkpoint(), staleAt + 2_000).blockers()
				.contains(CalibrationBlocker.CURRENT_QUALITY_INVALID));
	}

	@Test
	public void retainedDedupeRejectsNonmatchingAndInvalidCurrentProvenance() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		long measuredAt = CalibrationTestFixtures.BASE_TIME;
		long evaluatedAt = measuredAt + 1_000;
		var fresh = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 1,
				evaluatedAt, measuredAt, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.FRESH, null,
				2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, fresh, evaluatedAt,
				measuredAt, false));

		var nonmatching = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 2,
				evaluatedAt, measuredAt + 1, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.RETAINED, null,
				2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, nonmatching, evaluatedAt,
				measuredAt, false));

		for (var quality : List.of(BmsStringSnapshot.CurrentQuality.MISSING,
				BmsStringSnapshot.CurrentQuality.COMMUNICATION_FAILED)) {
			var invalid = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 3,
					evaluatedAt, measuredAt, -0.050, 25.0, quality, null, 2.30, 2.30, 2.30);
			assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, invalid, evaluatedAt,
					measuredAt, false));
			assertTrue(CalibrationMeasurementValidator.validate(configuration, invalid, evaluatedAt,
					CalibrationMeasurementValidator.Requirements.charge())
					.contains(CalibrationBlocker.CURRENT_QUALITY_INVALID));
		}

		var timestampMissing = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 4,
				evaluatedAt, null, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.TIMESTAMP_MISSING, null,
				2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, timestampMissing, evaluatedAt,
				null, false));
		var timestampBlockers = CalibrationMeasurementValidator.validate(configuration, timestampMissing, evaluatedAt,
				CalibrationMeasurementValidator.Requirements.charge());
		assertTrue(timestampBlockers.contains(CalibrationBlocker.CURRENT_STALE));
		assertTrue(timestampBlockers.contains(CalibrationBlocker.CURRENT_QUALITY_INVALID));

		var retainedWithoutTimestamp = CalibrationTestFixtures.measurement(configuration,
				CalibrationTestFixtures.GENERATION, 5, evaluatedAt, null, -0.050, 25.0,
				BmsStringSnapshot.CurrentQuality.RETAINED, null, 2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, retainedWithoutTimestamp, evaluatedAt,
				null, true));

		var futureRetained = CalibrationTestFixtures.measurement(configuration, CalibrationTestFixtures.GENERATION, 6,
				evaluatedAt, evaluatedAt + 1, -0.050, 25.0, BmsStringSnapshot.CurrentQuality.RETAINED, null,
				2.30, 2.30, 2.30);
		assertFalse(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, futureRetained, evaluatedAt,
				evaluatedAt + 1, false));
		assertTrue(CalibrationRetainedCurrentPolicy.shouldSkip(configuration, futureRetained, evaluatedAt,
				evaluatedAt + 1, true));
	}

	@Test
	public void inspectionRequiresCompleteConfiguredCellShape() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var missingCell = CalibrationTestFixtures.measurement(configuration, 1, CalibrationTestFixtures.BASE_TIME,
				-1.0, 25.0, 2.30, 2.30);
		var evaluation = new InspectionStageMonitor().evaluate(configuration, CalibrationStageType.BASELINE_CAPTURE,
				missingCell, null, CalibrationTestFixtures.BASE_TIME);
		assertTrue(evaluation.blockers().contains(CalibrationBlocker.CELL_DATA_INCOMPLETE));
		assertFalse(evaluation.blockers().contains(CalibrationBlocker.CONFIGURATION_MISMATCH));
	}

	@Test
	public void monthlyInspectionUsesPeriodicStrictFloatLimit() {
		var configuration = CalibrationTestFixtures.periodic(DischargeCurrentDirection.POSITIVE, 50.0);
		var measurement = CalibrationTestFixtures.measurement(configuration, 1, CalibrationTestFixtures.BASE_TIME,
				-0.200, 25.0, 2.30, 2.30, 2.30);
		var evaluation = new InspectionStageMonitor().evaluate(configuration,
				CalibrationStageType.MONTHLY_INSPECTION, measurement, null, CalibrationTestFixtures.BASE_TIME);
		assertEquals(FloatCurrentResult.FAIL, evaluation.checkpoint().floatCurrentResult());
		assertFalse(evaluation.checkpoint().floatCurrentPass());
		assertTrue(evaluation.blockers().contains(CalibrationBlocker.FLOAT_CURRENT_CHECK_FAILED));

		var lower = CalibrationTestFixtures.measurement(configuration, 2, CalibrationTestFixtures.BASE_TIME + 1_000,
				-0.100, 25.0, 2.30, 2.30, 2.30);
		var second = new InspectionStageMonitor().evaluate(configuration,
				CalibrationStageType.MONTHLY_INSPECTION, lower, evaluation.checkpoint(),
				CalibrationTestFixtures.BASE_TIME + 1_000);
		assertEquals(0.100, second.checkpoint().maxFloatCurrentA(), 0.000001);
		assertEquals(FloatCurrentResult.PASS, second.checkpoint().floatCurrentResult());
		assertTrue(second.checkpoint().floatCurrentPass());
		assertFalse(second.blockers().contains(CalibrationBlocker.FLOAT_CURRENT_CHECK_FAILED));
		assertEquals(InspectionStageMonitor.ComparisonResult.UNAVAILABLE,
				second.checkpoint().comparisonResult());
		assertFalse(second.blockers().contains(CalibrationBlocker.MONTHLY_DEVIATION_EXCEEDED));
	}

	@Test
	public void monthlyInspectionCalculatesAuthoritativeLiveMetricsAndPreviousDeviation() {
		var configuration = CalibrationTestFixtures.periodic(DischargeCurrentDirection.POSITIVE, 50.0);
		var monitor = new InspectionStageMonitor();
		var measurement = CalibrationTestFixtures.measurement(configuration, 1,
				CalibrationTestFixtures.BASE_TIME, -0.100, 25.0, 2.30, 2.31, 2.32);
		var passing = monitor.evaluate(configuration, CalibrationStageType.MONTHLY_INSPECTION, measurement, null,
				CalibrationTestFixtures.BASE_TIME, 77L, 0.080, CalibrationTestFixtures.BASE_TIME - 1_000);
		assertEquals(2.30, passing.checkpoint().midpointVoltageV(), 0.000001);
		assertEquals(6.93, passing.checkpoint().stringVoltageV(), 0.000001);
		assertEquals(0.100, passing.checkpoint().floatCurrentA(), 0.000001);
		assertTrue(passing.checkpoint().floatCurrentPass());
		assertEquals(77L, passing.checkpoint().previousMonthlyEventId().longValue());
		assertEquals(25.0, passing.checkpoint().relativeDeviationPercent(), 0.000001);
		assertEquals(InspectionStageMonitor.ComparisonResult.PASS, passing.checkpoint().comparisonResult());
		assertTrue(passing.checkpoint().ambientTemperaturePass());
		assertTrue(passing.blockers().isEmpty());

		var hot = CalibrationTestFixtures.withAmbient(measurement, 34.0);
		var failing = monitor.evaluate(configuration, CalibrationStageType.MONTHLY_INSPECTION, hot, null,
				CalibrationTestFixtures.BASE_TIME, 76L, 0.050, CalibrationTestFixtures.BASE_TIME - 2_000);
		assertEquals(100.0, failing.checkpoint().relativeDeviationPercent(), 0.000001);
		assertEquals(InspectionStageMonitor.ComparisonResult.FAIL, failing.checkpoint().comparisonResult());
		assertFalse(failing.checkpoint().ambientTemperaturePass());
		assertTrue(failing.blockers().contains(CalibrationBlocker.MONTHLY_DEVIATION_EXCEEDED));
		assertTrue(failing.blockers().contains(CalibrationBlocker.AMBIENT_TEMPERATURE_HIGH));

		var negativePrior = monitor.evaluate(configuration, CalibrationStageType.MONTHLY_INSPECTION, measurement, null,
				CalibrationTestFixtures.BASE_TIME, 75L, -0.080, CalibrationTestFixtures.BASE_TIME - 3_000);
		assertEquals(25.0, negativePrior.checkpoint().relativeDeviationPercent(), 0.000001);
		assertEquals(InspectionStageMonitor.ComparisonResult.PASS,
				negativePrior.checkpoint().comparisonResult());

		var zeroPrior = monitor.evaluate(configuration, CalibrationStageType.MONTHLY_INSPECTION, measurement, null,
				CalibrationTestFixtures.BASE_TIME, 74L, 0.0, CalibrationTestFixtures.BASE_TIME - 4_000);
		assertEquals(InspectionStageMonitor.ComparisonResult.NOT_COMPARABLE_ZERO,
				zeroPrior.checkpoint().comparisonResult());
		assertFalse(zeroPrior.blockers().contains(CalibrationBlocker.MONTHLY_DEVIATION_EXCEEDED));
	}

	@Test
	public void monthlyInspectionRejectsMissingOrNonFiniteDerivedScalarInputs() {
		var configuration = CalibrationTestFixtures.periodic(DischargeCurrentDirection.POSITIVE, 50.0);
		var measurement = CalibrationTestFixtures.measurement(configuration, 1,
				CalibrationTestFixtures.BASE_TIME, -0.100, 25.0, 2.30, 2.31, 2.32);
		var missingTotal = CalibrationTestFixtures.withStringVoltage(measurement, null);
		var missing = new InspectionStageMonitor().evaluate(configuration,
				CalibrationStageType.MONTHLY_INSPECTION, missingTotal, null, CalibrationTestFixtures.BASE_TIME);
		assertTrue(missing.blockers().contains(CalibrationBlocker.CELL_DATA_INCOMPLETE));
		assertEquals(Recommendation.BLOCKED, missing.recommendation());

		var infiniteTotal = CalibrationTestFixtures.withStringVoltage(measurement, Double.POSITIVE_INFINITY);
		var nonFinite = new InspectionStageMonitor().evaluate(configuration,
				CalibrationStageType.MONTHLY_INSPECTION, infiniteTotal, null, CalibrationTestFixtures.BASE_TIME);
		assertTrue(nonFinite.blockers().contains(CalibrationBlocker.CELL_DATA_INCOMPLETE));
	}

	@Test
	public void chargeRequiresDurationAndRechargeEnforcesFourToEightHours() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var monitor = new ChargeStageMonitor();
		var first = CalibrationTestFixtures.measurement(configuration, 1, CalibrationTestFixtures.BASE_TIME,
				-10.0, 25.0, 2.30, 2.30, 2.30);
		var initial = monitor.evaluate(configuration, CalibrationStageType.INITIAL_CHARGE, first, null,
				CalibrationTestFixtures.BASE_TIME);
		assertEquals(Recommendation.CONTINUE, initial.recommendation());

		var second = CalibrationTestFixtures.measurement(configuration, 2, CalibrationTestFixtures.BASE_TIME + 1_000,
				-10.0, 25.0, 2.30, 2.30, 2.30);
		assertEquals(Recommendation.READY_TO_COMPLETE, monitor.evaluate(configuration,
				CalibrationStageType.INITIAL_CHARGE, second, initial.checkpoint(),
				CalibrationTestFixtures.BASE_TIME + 1_000).recommendation());

		var beforeFourHours = CalibrationTestFixtures.measurement(configuration, 2,
				CalibrationTestFixtures.BASE_TIME + 4 * 60 * 60 * 1_000L - 1, -10.0, 25.0, 2.30, 2.30, 2.30);
		var tooShort = monitor.evaluate(configuration, CalibrationStageType.RECHARGE, beforeFourHours,
				initial.checkpoint(), beforeFourHours.capturedAt());
		assertTrue(tooShort.blockers().contains(CalibrationBlocker.CHARGE_DURATION_INCOMPLETE));

		var fourHours = CalibrationTestFixtures.measurement(configuration, 3,
				CalibrationTestFixtures.BASE_TIME + 4 * 60 * 60 * 1_000L, -10.0, 25.0, 2.30, 2.30, 2.30);
		var atFourHours = monitor.evaluate(configuration, CalibrationStageType.RECHARGE, fourHours,
				tooShort.checkpoint(), fourHours.capturedAt());
		assertEquals(Recommendation.READY_TO_COMPLETE, atFourHours.recommendation());
		assertEquals(4 * 60 * 60 * 1_000L, atFourHours.checkpoint().durationMillis());

		var eightHours = CalibrationTestFixtures.measurement(configuration, 4,
				CalibrationTestFixtures.BASE_TIME + 8 * 60 * 60 * 1_000L, -10.0, 25.0, 2.30, 2.30, 2.30);
		var atEightHours = monitor.evaluate(configuration, CalibrationStageType.RECHARGE, eightHours,
				atFourHours.checkpoint(), eightHours.capturedAt());
		assertEquals(Recommendation.READY_TO_COMPLETE, atEightHours.recommendation());
		assertEquals(8 * 60 * 60 * 1_000L, atEightHours.checkpoint().durationMillis());

		var overEightHours = CalibrationTestFixtures.measurement(configuration, 5,
				CalibrationTestFixtures.BASE_TIME + 8 * 60 * 60 * 1_000L + 1, -10.0, 25.0, 2.30, 2.30, 2.30);
		var tooLong = monitor.evaluate(configuration, CalibrationStageType.RECHARGE, overEightHours,
				atEightHours.checkpoint(), overEightHours.capturedAt());
		assertTrue(tooLong.blockers().contains(CalibrationBlocker.RECHARGE_DURATION_OUT_OF_RANGE));
		assertEquals(8 * 60 * 60 * 1_000L + 1, tooLong.checkpoint().durationMillis());
	}

	@Test
	public void nonDischargeMonitorsRejectRepeatedAndRegressedSequences() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var chargeMeasurement = CalibrationTestFixtures.measurement(configuration, 5, CalibrationTestFixtures.BASE_TIME,
				-1.0, 25.0, 2.30, 2.30, 2.30);
		var chargeMonitor = new ChargeStageMonitor();
		var charge = chargeMonitor.evaluate(configuration, CalibrationStageType.INITIAL_CHARGE, chargeMeasurement, null,
				CalibrationTestFixtures.BASE_TIME);
		assertTrue(chargeMonitor.evaluate(configuration, CalibrationStageType.INITIAL_CHARGE, chargeMeasurement,
				charge.checkpoint(), CalibrationTestFixtures.BASE_TIME).blockers()
				.contains(CalibrationBlocker.MEASUREMENT_SEQUENCE_REPEATED));

		var floatMonitor = new FloatChargeStageMonitor();
		var floating = floatMonitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT,
				chargeMeasurement, null, CalibrationTestFixtures.BASE_TIME);
		var regressed = CalibrationTestFixtures.measurement(configuration, 4, CalibrationTestFixtures.BASE_TIME + 1,
				-0.05, 25.0, 2.30, 2.30, 2.30);
		assertTrue(floatMonitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, regressed,
				floating.checkpoint(), regressed.capturedAt()).blockers()
				.contains(CalibrationBlocker.MEASUREMENT_SEQUENCE_REGRESSED));

		var inspectionMonitor = new InspectionStageMonitor();
		var inspection = inspectionMonitor.evaluate(configuration, CalibrationStageType.PREREQUISITES,
				chargeMeasurement, null, CalibrationTestFixtures.BASE_TIME);
		assertTrue(inspectionMonitor.evaluate(configuration, CalibrationStageType.PREREQUISITES, chargeMeasurement,
				inspection.checkpoint(), CalibrationTestFixtures.BASE_TIME).blockers()
				.contains(CalibrationBlocker.MEASUREMENT_SEQUENCE_REPEATED));
	}

	@Test
	public void nonDischargeMonitorsRejectTimeRegressionWithoutReplacingAcceptedCheckpoint() {
		var configuration = CalibrationTestFixtures.initial(DischargeCurrentDirection.POSITIVE);
		var accepted = CalibrationTestFixtures.measurement(configuration, 5, CalibrationTestFixtures.BASE_TIME + 1_000,
				-1.0, 25.0, 2.30, 2.30, 2.30);
		var timeRegressed = CalibrationTestFixtures.measurement(configuration, java.util.UUID.randomUUID(), 1,
				CalibrationTestFixtures.BASE_TIME, -1.0, 25.0, BmsStringSnapshot.CurrentQuality.FRESH, null,
				2.30, 2.30, 2.30);

		var chargeMonitor = new ChargeStageMonitor();
		var charge = chargeMonitor.evaluate(configuration, CalibrationStageType.INITIAL_CHARGE, accepted, null,
				accepted.capturedAt());
		var rejectedCharge = chargeMonitor.evaluate(configuration, CalibrationStageType.INITIAL_CHARGE, timeRegressed,
				charge.checkpoint(), accepted.capturedAt());
		assertTrue(rejectedCharge.blockers().contains(CalibrationBlocker.MEASUREMENT_TIME_REGRESSED));
		assertSame(charge.checkpoint(), rejectedCharge.checkpoint());

		var floatMonitor = new FloatChargeStageMonitor();
		var floating = floatMonitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, accepted, null,
				accepted.capturedAt());
		var rejectedFloat = floatMonitor.evaluate(configuration, CalibrationStageType.PRE_DISCHARGE_FLOAT, timeRegressed,
				floating.checkpoint(), accepted.capturedAt());
		assertTrue(rejectedFloat.blockers().contains(CalibrationBlocker.MEASUREMENT_TIME_REGRESSED));
		assertSame(floating.checkpoint(), rejectedFloat.checkpoint());

		var inspectionMonitor = new InspectionStageMonitor();
		var inspection = inspectionMonitor.evaluate(configuration, CalibrationStageType.PREREQUISITES, accepted, null,
				accepted.capturedAt());
		var rejectedInspection = inspectionMonitor.evaluate(configuration, CalibrationStageType.PREREQUISITES,
				timeRegressed, inspection.checkpoint(), accepted.capturedAt());
		assertTrue(rejectedInspection.blockers().contains(CalibrationBlocker.MEASUREMENT_TIME_REGRESSED));
		assertSame(inspection.checkpoint(), rejectedInspection.checkpoint());
	}
}
