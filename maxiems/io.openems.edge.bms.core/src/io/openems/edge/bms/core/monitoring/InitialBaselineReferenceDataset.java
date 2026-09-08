package io.openems.edge.bms.core.monitoring;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable, approved Initial Baseline data used by monitoring calculations.
 *
 * <p>This is a historical reference. Runtime process checkpoints are deliberately
 * not part of this contract.</p>
 */
public record InitialBaselineReferenceDataset(long calibrationEventId, UUID stringId, String stringKey,
		int cellCount, double ratedCapacityAh, Instant completedAt, Instant approvedAt, UUID approvedBy,
		CurveVersion curve, PersistedSnapshot recoveryFloatSnapshot, PersistedSnapshot vocSnapshot,
		Map<String, Evidence> evidence, List<CellCutoff> cellCutoffs, List<CurvePoint> curvePoints) {

	public InitialBaselineReferenceDataset {
		evidence = Map.copyOf(evidence);
		cellCutoffs = List.copyOf(cellCutoffs);
		curvePoints = List.copyOf(curvePoints);
	}

	public record CurveVersion(long id, long calibrationProcessId, int processAttemptNumber,
			int schemaVersion, double capacityReferenceAh,
			double stringSafeUsableCapacityAh, double allCellsEndpointAh, int cellCount, int pointCount,
			String contentHash, Instant publishedAt) {
	}

	public record PersistedSnapshot(long sampleId, long processId, int processAttemptNumber,
			UUID snapshotGeneration, long snapshotSequence, Instant measurementTime, Double rawCurrentA,
			Double domainCurrentA, Double stringVoltageV, Double midpointVoltageV, Double averageVoltageV,
			Double ambientTemperatureC, Double averageCellTemperatureC, List<CellMeasurement> cells) {
		public PersistedSnapshot {
			cells = List.copyOf(cells);
		}
	}

	public record CellMeasurement(int cellIndex, Double voltageV, Double temperatureC,
			Integer resistanceUohm, Double socPct, Double sohPct, String quality,
			String availabilityWarning) {
	}

	public record Evidence(long id, String type, String status, double numericValue, String unit,
			Long calibrationSampleId, Instant recordedAt) {
	}

	public record CellCutoff(int cellIndex, long sampleId, double cutoffVoltageV,
			Instant measurementTime, double usableCapacityAh) {
	}

	public record CurvePoint(int cellIndex, int pointOrder, long calibrationSampleId,
			double milestonePercent, double normalizedActualDodPercent, double dischargedAh,
			double cellVoltageV, Double cellTemperatureC, Integer cellResistanceUohm,
			Double cellSocPct, Double cellSohPct, Double stringVoltageV, Double averageVoltageV,
			String quality, boolean usable) {
	}
}
