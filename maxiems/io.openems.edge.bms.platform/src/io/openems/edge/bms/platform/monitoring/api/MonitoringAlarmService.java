package io.openems.edge.bms.platform.monitoring.api;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import io.openems.edge.bms.core.monitoring.ActiveCalibrationContext;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame;

/** Public read/acknowledgement boundary for durable monitoring alarms. */
public interface MonitoringAlarmService {

	enum AcknowledgeResult {
		ACKNOWLEDGED_ACTIVE, ACKNOWLEDGED_AND_CLEARED, ALREADY_ACKNOWLEDGED, NOT_ACTIVE, NOT_FOUND
	}

	record AlarmTransition(long id, String type, Instant transitionedAt, String actor, Double observedValue,
			Double thresholdValue, String reason, BmsMonitoringFrame.ReferenceIdentity reference,
			java.util.UUID sourceGeneration, long sourceSequence, Instant sourceCapturedAt, int policyVersion) {
	}

	record AlarmOccurrence(long id, String stringKey, BmsMonitoringFrame.Alarm alarm, String subjectKey,
			Integer cellIndex, String status, boolean conditionActive, Instant raisedAt, Instant conditionClearedAt,
			Instant clearedAt, Instant acknowledgedAt, String acknowledgedBy, Double triggerObservedValue,
			Double triggerThresholdValue, String triggerReason, java.util.UUID triggerGeneration,
			long triggerSequence, Instant triggerCapturedAt, BmsMonitoringFrame.ReferenceIdentity reference,
			ActiveCalibrationContext activeCalibration, int policyVersion, int raiseSamples, int clearSamples,
			double hysteresisValue, String hysteresisUnit, boolean latching, List<AlarmTransition> transitions) {
		public AlarmOccurrence {
			transitions = List.copyOf(transitions);
		}
	}

	List<AlarmOccurrence> list(String stringKey, boolean includeCleared, int offset, int limit) throws SQLException;

	AcknowledgeResult acknowledge(long occurrenceId, String actor, Instant acknowledgedAt) throws SQLException;
}
