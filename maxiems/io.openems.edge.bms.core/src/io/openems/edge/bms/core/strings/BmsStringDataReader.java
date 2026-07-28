package io.openems.edge.bms.core.strings;

import java.util.ArrayList;
import java.util.List;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.edge.bms.core.calculation.BmsStringCalculator;
import io.openems.edge.bms.core.calculation.BmsStringSnapshot;
import io.openems.edge.bms.core.strings.BmsStringModels.CalculationStatus;
import io.openems.edge.bms.core.strings.BmsStringModels.CellData;
import io.openems.edge.bms.core.strings.BmsStringModels.Definition;
import io.openems.edge.bms.core.strings.BmsStringModels.Detail;
import io.openems.edge.bms.core.strings.BmsStringModels.StringData;
import io.openems.edge.common.component.ComponentManager;

/** Reads one atomically published BMS calculation snapshot. */
@Component(service = BmsStringDataReader.class)
public class BmsStringDataReader {
	/** A stopped scheduler must not leave frozen live values visible indefinitely. */
	private static final long SNAPSHOT_FRESHNESS_TIMEOUT_MS = 60_000;

	@Reference
	private ComponentManager componentManager;

	public Detail read(Definition definition) {
		BmsStringCalculator calculator = null;
		BmsStringSnapshot snapshot = null;
		try {
			calculator = this.componentManager.getComponent("ctrlBmsHuasuCalc-" + definition.id());
			// One volatile read captures the generation used for this entire response.
			snapshot = calculator.latestSnapshot();
		} catch (Exception ignored) {
			// The API remains available while the per-string calculator activates.
		}

		var cells = new ArrayList<CellData>(definition.cellQty());
		for (var cellId = 1; cellId <= definition.cellQty(); cellId++) {
			var cell = snapshot == null ? null : snapshot.cells().get(cellId);
			cells.add(cell == null
					? new CellData(cellId, null, null, null, null, null, null, null)
					: new CellData(cell.cellId(), cell.voltage(), cell.temperature(), cell.internalResistance(),
							cell.soc(), cell.soh(), cell.ir(), cell.availabilityWarning()));
		}
		var unavailableTaCellIds = cells.stream().filter(cell -> cell.availabilityWarning() != null)
				.map(CellData::cellId).toList();

		var snapshotAgeMs = snapshot == null ? null : Math.max(0, System.currentTimeMillis() - snapshot.capturedAt());
		var snapshotStale = calculator != null && (calculator.consecutiveSnapshotFailures() > 10
				|| snapshotAgeMs != null && snapshotAgeMs > SNAPSHOT_FRESHNESS_TIMEOUT_MS);
		var data = snapshot == null ? emptyStringData() : stringData(snapshot);
		var active = snapshot != null && cells.stream().anyMatch(cell -> cell.voltage() != null);
		var error = calculator == null
				? "Calculator component is not active"
				: snapshot == null
						? firstNonBlank(calculator.lastCalculationError(), "Waiting for the first complete calculation snapshot")
						: calculator.lastCalculationError();
		var status = calculator == null
				? new CalculationStatus(false, 0, 0, null, null, null, error, null, null, 0, false,
						null, unavailableTaCellIds, null)
				: new CalculationStatus(true,
						snapshot == null ? 0 : snapshot.calculatedSocCellCount(),
						snapshot == null ? 0 : snapshot.calculatedSohCellCount(),
						calculator.cellCutoffVoltage(), calculator.cellFloatVoltage(), calculator.ratedResistanceUohm(),
						error, snapshot == null ? null : snapshot.sequence(), snapshot == null ? null : snapshot.capturedAt(),
						calculator.consecutiveSnapshotFailures(), snapshotStale, snapshotAgeMs, unavailableTaCellIds,
						snapshot == null ? null : snapshot.stringWarning());
		var message = snapshot == null ? "Waiting for a complete calculation snapshot"
				: "ACTIVE snapshot " + snapshot.sequence() + " (" + snapshot.configuredCellCount() + " cells processed)";
		return new Detail(definition, active, message, data, List.copyOf(cells), status);
	}

	private static StringData stringData(BmsStringSnapshot value) {
		return new StringData(value.ambientTemperature(), value.stringCurrent(), value.stringSoc(), value.stringSoh(),
				value.stringVoltage(), value.averageVoltage(), value.averageTemperature(), value.averageResistance(),
				value.maxVoltage(), value.maxVoltageCellIndex(), value.minVoltage(), value.minVoltageCellIndex(),
				value.maxTemperature(), value.maxTemperatureCellIndex(), value.minTemperature(), value.minTemperatureCellIndex(),
				value.maxResistance(), value.maxResistanceCellIndex(), value.minResistance(), value.minResistanceCellIndex());
	}

	private static StringData emptyStringData() {
		return new StringData(null, null, null, null, null, null, null, null,
				null, null, null, null, null, null, null, null, null, null, null, null);
	}

	private static String firstNonBlank(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value;
	}
}
