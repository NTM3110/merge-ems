package io.openems.edge.bms.core.calculation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One immutable, completely published BMS calculation generation.
 *
 * The calculator builds this object privately and replaces the published
 * reference only after every configured cell has been processed. API readers
 * therefore never observe a half-cleared or partially rebuilt result map.
 */
public record BmsStringSnapshot(long sequence, long capturedAt, int configuredCellCount,
		Double ambientTemperature, Double stringCurrent, Double stringSoc, Double stringSoh,
		Double stringVoltage, Double averageVoltage, Double averageTemperature, Double averageResistance,
		Double maxVoltage, Integer maxVoltageCellIndex, Double minVoltage, Integer minVoltageCellIndex,
		Double maxTemperature, Integer maxTemperatureCellIndex, Double minTemperature, Integer minTemperatureCellIndex,
		Integer maxResistance, Integer maxResistanceCellIndex, Integer minResistance, Integer minResistanceCellIndex,
		Map<Integer, Cell> cells, String stringWarning) {

	public BmsStringSnapshot {
		cells = Collections.unmodifiableMap(new LinkedHashMap<>(cells));
	}

	public int calculatedSocCellCount() {
		return (int) this.cells.values().stream().filter(cell -> cell.soc() != null).count();
	}

	public int calculatedSohCellCount() {
		return (int) this.cells.values().stream().filter(cell -> cell.soh() != null).count();
	}

	public record Cell(int cellId, Double voltage, Double temperature, Integer internalResistance,
			Double soc, Double soh, Double ir, String availabilityWarning) {
	}
}
