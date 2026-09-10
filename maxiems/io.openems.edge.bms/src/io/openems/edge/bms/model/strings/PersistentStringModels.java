package io.openems.edge.bms.model.strings;

import java.util.UUID;

public final class PersistentStringModels {

	private PersistentStringModels() {
	}

	public record Definition(UUID id, int stringIndex, String stringKey, String displayName, int cellCount,
			String brand, String model, double capacityAh, double cutoffVoltage, double floatVoltage,
			double boostVoltage, double ratedResistanceUohm, double highResistanceThreshold,
			double highTemperatureThreshold, double lowVoltageThreshold, double highVoltageThreshold,
			String bridgeId, int startTaUnitId) {
	}

}
