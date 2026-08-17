package io.openems.edge.bms.platform.calibration;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.openems.edge.bms.platform.calibration.CalibrationEventModels.ManualEvidenceCommand;

/** Server-side allow-list for append-only operator evidence. */
final class CalibrationManualEvidencePolicy {

	private static final Set<String> STATUSES = Set.of("RECORDED", "PASS", "FAIL", "MISSING_NOT_AVAILABLE",
			"NOT_APPLICABLE", "DATA_INVALID");
	private static final Map<CalibrationStageType, Set<String>> TYPES = types();

	private CalibrationManualEvidencePolicy() {
	}

	static void validate(CalibrationStageType stageType, ManualEvidenceCommand command) {
		var type = normalize(command.evidenceType(), "evidenceType");
		var status = normalize(command.status(), "status");
		if (!STATUSES.contains(status)) {
			throw new IllegalArgumentException("Unsupported manual evidence status: " + status);
		}
		if (!TYPES.getOrDefault(stageType, Set.of()).contains(type)) {
			throw new IllegalArgumentException("Evidence type " + type + " is not valid for stage " + stageType);
		}
	}

	private static Map<CalibrationStageType, Set<String>> types() {
		var result = new EnumMap<CalibrationStageType, Set<String>>(CalibrationStageType.class);
		result.put(CalibrationStageType.PREREQUISITES, Set.of("PREREQUISITES_CONFIRMATION"));
		result.put(CalibrationStageType.INITIAL_CHARGE, Set.of("CHARGER_BOOST_CONFIRMATION"));
		result.put(CalibrationStageType.RECHARGE, Set.of("CHARGER_BOOST_CONFIRMATION"));
		result.put(CalibrationStageType.PRE_DISCHARGE_FLOAT,
				Set.of("CHARGER_FLOAT_CONFIRMATION"));
		result.put(CalibrationStageType.POST_RECHARGE_FLOAT,
				Set.of("CHARGER_FLOAT_CONFIRMATION"));
		result.put(CalibrationStageType.WAITING_FOR_LOAD, Set.of("LOAD_CONNECTED_CONFIRMATION"));
		result.put(CalibrationStageType.LOAD_DISCONNECT, Set.of("LOAD_DISCONNECTED_CONFIRMATION"));
		result.put(CalibrationStageType.BASELINE_CAPTURE, Set.of("MIDPOINT_VOLTAGE", "RIPPLE_BEFORE_LOAD",
				"RIPPLE_AFTER_LOAD", "CHARGER_OUTPUT_VOLTAGE", "CHARGER_OUTPUT_CURRENT"));
		result.put(CalibrationStageType.MONTHLY_INSPECTION, Set.of(
				"HVAC_INSPECTION", "CONNECTOR_INSPECTION", "CORROSION_INSPECTION", "CASE_INSPECTION",
				"GROUND_IMBALANCE_INSPECTION"));
		result.put(CalibrationStageType.SIX_MONTH_INSPECTION,
				Set.of("RIPPLE_BEFORE_LOAD", "RIPPLE_AFTER_LOAD", "LINKED_PERIODIC_CAPACITY_RECORD"));
		result.put(CalibrationStageType.COMPLETION, Set.of("RETURN_TO_SERVICE_CONFIRMATION"));
		return Map.copyOf(result);
	}

	private static String normalize(String value, String name) {
		if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
		var trimmed = value.trim();
		var normalized = trimmed.toUpperCase(Locale.ROOT);
		if (!trimmed.equals(normalized)) throw new IllegalArgumentException(name + " must use its canonical code");
		return normalized;
	}
}
