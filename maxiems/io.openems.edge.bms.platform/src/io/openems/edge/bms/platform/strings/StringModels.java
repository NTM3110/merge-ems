package io.openems.edge.bms.platform.strings;

import java.util.List;
import java.util.UUID;

public final class StringModels {

	private StringModels() {
	}

	public record Definition(UUID id, int stringIndex, String stringKey, String displayName, int cellCount,
			String brand, String model, double capacityAh, double cutoffVoltage, double floatVoltage,
			double boostVoltage, double ratedResistanceUohm, double highResistanceThreshold,
			double highTemperatureThreshold, double lowVoltageThreshold, double highVoltageThreshold,
			String bridgeId, int startTaUnitId) {
	}

	public record CreateRequest(Integer stringIndex, String stringName, int cellQty, String cellBrand, String cellModel,
			double ratedCapacity, double cutoffVoltage, double floatVoltage, double boostVoltage, double rNew,
			double highResistanceThreshold, double highTemperatureThreshold, double lowVoltageThreshold,
			double highVoltageThreshold, String serialPortId, int startTaUnitId) {
	}

	public record CellData(int cellId, Double voltage, Double temperature, Integer internalResistance,
			Double soc, Double soh, Double ir) {
	}

	public record StringData(Double ambientTemperature, Double stringCurrent, Double stringSoC, Double stringSoH,
			Double stringVoltage, Double avgVoltage, Double avgTemperature, Double avgResistance,
			Double maxVoltage, Integer maxVoltageCellIndex, Double minVoltage, Integer minVoltageCellIndex,
			Double maxTemperature, Integer maxTemperatureCellIndex, Double minTemperature, Integer minTemperatureCellIndex,
			Integer maxResistance, Integer maxResistanceCellIndex, Integer minResistance, Integer minResistanceCellIndex) {
	}

	public record Detail(Definition definition, StringData stringData, List<CellData> cells, boolean active,
			String statusMessage) {
	}
}
