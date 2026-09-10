package io.openems.edge.bms.model.snapshot;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One immutable, completely published BMS calculation generation.
 *
 * The calculator builds this object privately and replaces the published
 * reference only after every configured cell has been processed. API readers
 * therefore never observe a half-cleared or partially rebuilt result map.
 */
public record BmsCalculationSnapshot(UUID generation, long sequence, long capturedAt, int configuredCellCount,
		Double ambientTemperature, Double stringCurrent, Long currentMeasuredAt, CurrentQuality currentQuality,
		String currentWarning, Double stringSoc, Double stringSoh,
		Double stringVoltage, Double midpointVoltage, Double averageVoltage, Double averageTemperature, Double averageResistance,
		Double maxVoltage, Integer maxVoltageCellIndex, Double minVoltage, Integer minVoltageCellIndex,
		Double maxTemperature, Integer maxTemperatureCellIndex, Double minTemperature, Integer minTemperatureCellIndex,
		Integer maxResistance, Integer maxResistanceCellIndex, Integer minResistance, Integer minResistanceCellIndex,
		Map<Integer, Cell> cells, String stringWarning) {

	public BmsCalculationSnapshot {
		generation = Objects.requireNonNull(generation, "generation");
		currentQuality = Objects.requireNonNull(currentQuality, "currentQuality");
		cells = Collections.unmodifiableMap(new LinkedHashMap<>(cells));
	}

	/** Compatibility constructor for snapshot producers that do not yet expose midpoint voltage. */
	public BmsCalculationSnapshot(UUID generation, long sequence, long capturedAt, int configuredCellCount,
			Double ambientTemperature, Double stringCurrent, Long currentMeasuredAt, CurrentQuality currentQuality,
			String currentWarning, Double stringSoc, Double stringSoh, Double stringVoltage, Double averageVoltage,
			Double averageTemperature, Double averageResistance, Double maxVoltage, Integer maxVoltageCellIndex,
			Double minVoltage, Integer minVoltageCellIndex, Double maxTemperature, Integer maxTemperatureCellIndex,
			Double minTemperature, Integer minTemperatureCellIndex, Integer maxResistance,
			Integer maxResistanceCellIndex, Integer minResistance, Integer minResistanceCellIndex,
			Map<Integer, Cell> cells, String stringWarning) {
		this(generation, sequence, capturedAt, configuredCellCount, ambientTemperature, stringCurrent, currentMeasuredAt,
				currentQuality, currentWarning, stringSoc, stringSoh, stringVoltage, null, averageVoltage,
				averageTemperature, averageResistance, maxVoltage, maxVoltageCellIndex, minVoltage, minVoltageCellIndex,
				maxTemperature, maxTemperatureCellIndex, minTemperature, minTemperatureCellIndex, maxResistance,
				maxResistanceCellIndex, minResistance, minResistanceCellIndex, cells, stringWarning);
	}

	/** Quality and freshness provenance of the TC string-current value. */
	public enum CurrentQuality {
		FRESH,
		RETAINED,
		MISSING,
		COMMUNICATION_FAILED,
		TIMESTAMP_MISSING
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
