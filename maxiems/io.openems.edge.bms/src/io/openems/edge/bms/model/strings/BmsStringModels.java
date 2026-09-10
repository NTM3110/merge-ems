package io.openems.edge.bms.model.strings;

import java.util.List;

/** Value models used only by the controller-tools BMS string feature. */
public final class BmsStringModels {

	private BmsStringModels() {
	}

	public record Definition(int stringIndex, String stringName, int cellQty, String cellBrand, String cellModel,
			double ratedCapacity, double cutoffVoltage, double floatVoltage, double boostVoltage, double rNew,
			double highResistanceThreshold, double highTemperatureThreshold, double lowVoltageThreshold,
			double highVoltageThreshold, String bridgeId, int startTaUnitId) {
		public String id() { return "str" + this.stringIndex; }
	}

	public record CellData(int cellId, Double voltage, Double temperature, Integer internalResistance, Double soc,
			Double soh, Double ir, String availabilityWarning) {
	}

	public record StringData(Double ambientTemperature, Double stringCurrent, Double stringSoC, Double stringSoH,
			Double stringVoltage, Double midpointVoltage, Double avgVoltage, Double avgTemperature, Double avgResistance,
			Double maxVoltage, Integer maxVoltageCellIndex, Double minVoltage, Integer minVoltageCellIndex,
			Double maxTemperature, Integer maxTemperatureCellIndex, Double minTemperature, Integer minTemperatureCellIndex,
			Integer maxResistance, Integer maxResistanceCellIndex, Integer minResistance, Integer minResistanceCellIndex) {
	}

	/** Calculator state included in getData to make N/A values diagnosable. */
	public record CalculationStatus(boolean calculatorAvailable, int calculatedSocCellCount, int calculatedSohCellCount,
			Double cutoffVoltage, Double floatVoltage, Integer ratedResistanceUohm, String error,
			Long snapshotSequence, Long snapshotTimestamp, int consecutiveSnapshotFailures, boolean snapshotStale,
			Long snapshotAgeMs, List<Integer> unavailableTaCellIds, String stringWarning) {
	}

	public record Detail(Definition definition, boolean active, String statusMessage, StringData stringData,
			List<CellData> cellsData, CalculationStatus calculationStatus) {
	}
}
