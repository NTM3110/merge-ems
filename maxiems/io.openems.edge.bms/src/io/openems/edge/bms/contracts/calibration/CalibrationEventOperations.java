package io.openems.edge.bms.contracts.calibration;

import io.openems.edge.bms.model.calibration.CalibrationEventConfiguration;
import io.openems.edge.bms.model.calibration.CalibrationEventModels;
import io.openems.edge.bms.model.calibration.CalibrationEventType;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import io.openems.edge.bms.model.auth.AuthenticatedPrincipal;
import io.openems.edge.bms.model.auth.PlatformRole;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.AllowedAction;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.CreateCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.CompleteProcessCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ConfirmDischargeStoppedCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ConfigureDemoTimeScaleCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ConfigureDischargeSafetyFloorCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ConfigureDischargeMonitorCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ConfigureFloatStablePolicyCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ConfigureActiveFloatCurrentRangeCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ConfigureActiveVocDeadbandCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.DeleteDraftCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.DeletedEvent;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.EventDetail;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.EventHistory;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.CurvePointPage;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.EventSummary;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ExecuteActionCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.ManualEvidenceCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.RedoStageCommand;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.Sample;
import io.openems.edge.bms.model.calibration.CalibrationEventModels.StartProcessCommand;
import io.openems.edge.bms.model.strings.PersistentStringModels.Definition;

/** Public feature boundary; implementations and JDBC remain in Platform. */
public interface CalibrationEventOperations {
	EventDetail create(CreateCommand command) throws SQLException;

	EventDetail create(int stringIndex, CalibrationEventType eventType,
			io.openems.edge.bms.model.discharge.DischargeCurrentDirection currentDirection,
			double floatCoefficient, double boostCoefficient,
			CalibrationEventConfiguration.DischargeMethod dischargeMethod,
			CalibrationEventConfiguration.DischargeEndpointMode endpointMode, Double targetDodPercent,
			Long referenceEventId, AuthenticatedPrincipal principal)
			throws SQLException;

	EventDetail create(int stringIndex, CalibrationEventType eventType,
			io.openems.edge.bms.model.discharge.DischargeCurrentDirection currentDirection,
			double floatCoefficient, double boostCoefficient,
			CalibrationEventConfiguration.DischargeMethod dischargeMethod,
			CalibrationEventConfiguration.DischargeEndpointMode endpointMode, Double targetDodPercent,
			Long referenceEventId, AuthenticatedPrincipal principal, int floatStableDurationMinutes,
			double floatVoltageToleranceV, double floatCurrentMinA, double floatCurrentMaxA, Double chargeCurrentLimitA)
			throws SQLException;

	EventDetail create(int stringIndex, CalibrationEventType eventType,
			io.openems.edge.bms.model.discharge.DischargeCurrentDirection currentDirection,
			double floatCoefficient, double boostCoefficient,
			CalibrationEventConfiguration.DischargeMethod dischargeMethod,
			CalibrationEventConfiguration.DischargeEndpointMode endpointMode, Double targetDodPercent,
			Long referenceEventId, AuthenticatedPrincipal principal, int floatStableDurationMinutes,
			double floatVoltageToleranceV, double floatCurrentMinA, double floatCurrentMaxA, Double chargeCurrentLimitA,
			Double safetyFloorVoltagePerCell)
			throws SQLException;

	List<EventSummary> list(UUID stringId, AuthenticatedPrincipal principal) throws SQLException;

	List<EventSummary> listByStringIndex(int stringIndex, AuthenticatedPrincipal principal) throws SQLException;

	EventDetail get(long eventId, AuthenticatedPrincipal principal) throws SQLException;

	EventHistory history(long eventId, AuthenticatedPrincipal principal) throws SQLException;

	List<Sample> samples(long eventId, AuthenticatedPrincipal principal) throws SQLException;

	CurvePointPage curvePoints(long eventId, Long curveVersionId, Integer cellIndex, int offset, int limit,
			AuthenticatedPrincipal principal) throws SQLException;

	EventDetail start(long eventId, long expectedEventVersion, AuthenticatedPrincipal principal)
			throws SQLException;

	DeletedEvent deleteDraft(DeleteDraftCommand command, AuthenticatedPrincipal principal) throws SQLException;

	EventDetail startProcess(StartProcessCommand command, AuthenticatedPrincipal principal) throws SQLException;

	EventDetail completeProcess(CompleteProcessCommand command, AuthenticatedPrincipal principal) throws SQLException;

	EventDetail confirmDischargeStopped(ConfirmDischargeStoppedCommand command,
			AuthenticatedPrincipal principal) throws SQLException;

	EventDetail configureDemoTimeScale(ConfigureDemoTimeScaleCommand command, AuthenticatedPrincipal principal)
			throws SQLException;

	EventDetail configureDischargeSafetyFloor(ConfigureDischargeSafetyFloorCommand command,
			AuthenticatedPrincipal principal) throws SQLException;

	EventDetail configureDischargeMonitor(ConfigureDischargeMonitorCommand command,
			AuthenticatedPrincipal principal) throws SQLException;

	EventDetail configureFloatStablePolicy(ConfigureFloatStablePolicyCommand command,
			AuthenticatedPrincipal principal) throws SQLException;

	EventDetail configureActiveFloatCurrentRange(ConfigureActiveFloatCurrentRangeCommand command,
			AuthenticatedPrincipal principal) throws SQLException;

	EventDetail configureActiveVocDeadband(ConfigureActiveVocDeadbandCommand command,
			AuthenticatedPrincipal principal) throws SQLException;

	EventDetail appendEvidence(ManualEvidenceCommand command, AuthenticatedPrincipal principal)
			throws SQLException;

	EventDetail executeAction(ExecuteActionCommand command, AuthenticatedPrincipal principal)
			throws SQLException;

	EventDetail redoStage(RedoStageCommand command, AuthenticatedPrincipal principal) throws SQLException;

	List<AllowedAction> allowedActions(EventDetail detail);
}
