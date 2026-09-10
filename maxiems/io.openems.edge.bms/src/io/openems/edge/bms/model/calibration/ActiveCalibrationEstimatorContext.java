package io.openems.edge.bms.model.calibration;

import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable, non-authoritative estimator progress for one active calibration. */
public record ActiveCalibrationEstimatorContext(String stringKey, long calibrationEventId, long calibrationStageId,
		long calibrationProcessId, int processAttemptNumber, String eventType, String stageType, String processType,
		long publishedAt, Map<Integer, CellProgress> cells) {

	public ActiveCalibrationEstimatorContext {
		cells = Map.copyOf(new LinkedHashMap<>(cells));
	}

	public boolean initialBaselineDischarge() {
		return "INITIAL_BASELINE".equals(this.eventType) && "DISCHARGE".equals(this.stageType)
				&& "CONTROLLED_DISCHARGE".equals(this.processType);
	}

	public record CellProgress(int cellIndex, boolean cutoffReached, Double cutoffCapacityAh) {
		public CellProgress {
			if (cellIndex < 1) throw new IllegalArgumentException("cellIndex must be positive");
			if (cutoffCapacityAh != null && (!Double.isFinite(cutoffCapacityAh) || cutoffCapacityAh <= 0)) {
				throw new IllegalArgumentException("cutoffCapacityAh must be finite and positive");
			}
			if (!cutoffReached && cutoffCapacityAh != null) {
				throw new IllegalArgumentException("A non-crossed cell cannot have cutoff capacity");
			}
		}
	}
}
