package io.openems.edge.bms.platform.calibration;

import java.util.List;

/** Pure ordered process definitions; stage monitors never mutate these flows. */
public final class CalibrationProcessDefinition {

	private CalibrationProcessDefinition() {
	}

	public static List<CalibrationStageType> stages(CalibrationEventType eventType) {
		return switch (eventType) {
		case INITIAL_BASELINE -> List.of(CalibrationStageType.PREREQUISITES,
				CalibrationStageType.INITIAL_CHARGE, CalibrationStageType.PRE_DISCHARGE_FLOAT,
				CalibrationStageType.WAITING_FOR_LOAD, CalibrationStageType.DISCHARGE,
				CalibrationStageType.LOAD_DISCONNECT, CalibrationStageType.RECHARGE,
				CalibrationStageType.POST_RECHARGE_FLOAT, CalibrationStageType.BASELINE_CAPTURE,
				CalibrationStageType.COMPLETION);
		case MONTHLY_INSPECTION -> List.of(CalibrationStageType.PREREQUISITES,
				CalibrationStageType.MONTHLY_INSPECTION, CalibrationStageType.COMPLETION);
		case SIX_MONTH_INSPECTION -> List.of(CalibrationStageType.PREREQUISITES,
				CalibrationStageType.MONTHLY_INSPECTION, CalibrationStageType.SIX_MONTH_INSPECTION,
				CalibrationStageType.COMPLETION);
		case PERIODIC_DISCHARGE -> List.of(CalibrationStageType.PREREQUISITES,
				CalibrationStageType.PRE_DISCHARGE_FLOAT, CalibrationStageType.WAITING_FOR_LOAD,
				CalibrationStageType.DISCHARGE, CalibrationStageType.LOAD_DISCONNECT,
				CalibrationStageType.RECHARGE, CalibrationStageType.POST_RECHARGE_FLOAT,
				CalibrationStageType.COMPLETION);
		};
	}
}
