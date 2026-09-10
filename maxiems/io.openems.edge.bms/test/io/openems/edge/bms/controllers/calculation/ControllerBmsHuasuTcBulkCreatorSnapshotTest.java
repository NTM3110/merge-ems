package io.openems.edge.bms.controllers.calculation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import org.junit.Test;

import io.openems.edge.bms.model.snapshot.BmsCalculationSnapshot;
import io.openems.edge.common.channel.value.Value;

public class ControllerBmsHuasuTcBulkCreatorSnapshotTest {

	@Test
	public void scheduledCalculationUsesConfiguredTwoSecondSnapshotInterval() {
		assertTrue(ControllerBmsHuasuTcBulkCreatorImpl.shouldRunScheduledCalculation(0, 1_000, 2));
		assertFalse(ControllerBmsHuasuTcBulkCreatorImpl.shouldRunScheduledCalculation(1_000, 2_999, 2));
		assertTrue(ControllerBmsHuasuTcBulkCreatorImpl.shouldRunScheduledCalculation(1_000, 3_000, 2));
	}

	@Test
	public void resetStartsNewGenerationAndSequence() throws Exception {
		var controller = new ControllerBmsHuasuTcBulkCreatorImpl();
		controller.resetCalculationState();
		var firstGeneration = field(controller, "snapshotGeneration", UUID.class);
		setField(controller, "snapshotSequence", 9L);

		controller.resetCalculationState();

		assertNotEquals(firstGeneration, field(controller, "snapshotGeneration", UUID.class));
		assertEquals(0L, field(controller, "snapshotSequence", Long.class).longValue());
	}

	@Test
	public void currentProvenanceDistinguishesFreshRetainedMissingAndFailed() {
		var freshValue = new Value<Integer>(null, 1234);
		var measuredAt = measuredAt(freshValue);
		var fresh = ControllerBmsHuasuTcBulkCreatorImpl.adaptCurrent(freshValue, false, null, measuredAt - 1);

		assertEquals(Double.valueOf(1.234), fresh.current());
		assertEquals(Long.valueOf(measuredAt), fresh.measuredAt());
		assertEquals(BmsCalculationSnapshot.CurrentQuality.FRESH, fresh.quality());
		assertNull(fresh.warning());

		var retained = ControllerBmsHuasuTcBulkCreatorImpl.adaptCurrent(freshValue, false,
				snapshot(1.234, measuredAt), measuredAt - 1);
		assertEquals(BmsCalculationSnapshot.CurrentQuality.RETAINED, retained.quality());
		assertEquals("CURRENT_VALUE_RETAINED", retained.warning());

		var missing = ControllerBmsHuasuTcBulkCreatorImpl.adaptCurrent(new Value<Integer>(null, null), false, null,
				measuredAt - 1);
		assertNull(missing.current());
		assertNull(missing.measuredAt());
		assertEquals(BmsCalculationSnapshot.CurrentQuality.MISSING, missing.quality());
		assertEquals("CURRENT_DATA_UNAVAILABLE", missing.warning());
		var missingWithRetainedValue = ControllerBmsHuasuTcBulkCreatorImpl.adaptCurrent(
				new Value<Integer>(null, null), false, snapshot(1.234, measuredAt), measuredAt - 1);
		assertEquals(Double.valueOf(1.234), missingWithRetainedValue.current());
		assertEquals(Long.valueOf(measuredAt), missingWithRetainedValue.measuredAt());
		assertEquals(BmsCalculationSnapshot.CurrentQuality.MISSING, missingWithRetainedValue.quality());

		var failed = ControllerBmsHuasuTcBulkCreatorImpl.adaptCurrent(new Value<Integer>(null, null), true,
				snapshot(1.234, measuredAt), measuredAt - 1);
		assertEquals(Double.valueOf(1.234), failed.current());
		assertEquals(Long.valueOf(measuredAt), failed.measuredAt());
		assertEquals(BmsCalculationSnapshot.CurrentQuality.COMMUNICATION_FAILED, failed.quality());
		assertEquals("MODBUS_COMMUNICATION_FAILED", failed.warning());
	}

	@Test
	public void preGenerationCurrentIsRetainedEvenWithoutPreviousSnapshot() {
		var value = new Value<Integer>(null, -500);
		var measuredAt = measuredAt(value);
		var provenance = ControllerBmsHuasuTcBulkCreatorImpl.adaptCurrent(value, false, null, measuredAt);

		assertEquals(Double.valueOf(-0.5), provenance.current());
		assertEquals(Long.valueOf(measuredAt), provenance.measuredAt());
		assertEquals(BmsCalculationSnapshot.CurrentQuality.RETAINED, provenance.quality());
	}

	@Test
	public void midpointUsesFloorHalfAndRejectsIncompleteOrNonFiniteCells() {
		assertEquals(Double.valueOf(4.5), ControllerBmsHuasuTcBulkCreatorImpl.midpointVoltage(5,
				new Double[] { 2.2, 2.3, 2.4, 2.5, 2.6 }));
		assertNull(ControllerBmsHuasuTcBulkCreatorImpl.midpointVoltage(5, new Double[] { 2.2 }));
		assertNull(ControllerBmsHuasuTcBulkCreatorImpl.midpointVoltage(4,
				new Double[] { 2.2, Double.NaN, 2.4, 2.5 }));
		assertNull(ControllerBmsHuasuTcBulkCreatorImpl.midpointVoltage(1, new Double[] { 2.2 }));
	}

	private static long measuredAt(Value<?> value) {
		return value.getTimestamp().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
	}

	private static BmsCalculationSnapshot snapshot(Double current, long currentMeasuredAt) {
		return new BmsCalculationSnapshot(UUID.randomUUID(), 1, currentMeasuredAt, 0, null, current, currentMeasuredAt,
				BmsCalculationSnapshot.CurrentQuality.FRESH, null, null, null, null, null, null, null, null, null, null, null,
				null, null, null, null, null, null, null, null, Map.of(), null);
	}

	private static void setField(Object target, String name, Object value) throws ReflectiveOperationException {
		var field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static <T> T field(Object target, String name, Class<T> type) throws ReflectiveOperationException {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return type.cast(field.get(target));
	}
}
