package io.openems.edge.bms.platform.calibration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.Test;

import com.google.gson.JsonObject;

import io.openems.edge.bms.platform.auth.AuthenticatedPrincipal;
import io.openems.edge.bms.platform.auth.PlatformRole;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.ActionCode;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.EventDetail;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.EventStatus;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.EventSummary;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.ExecuteActionCommand;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.Stage;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.StageState;

public class CalibrationActionPolicyTest {

	@Test
	public void derivesCompletionAndDestructiveActionsWithoutMakingStagesSkippable() {
		var actions = CalibrationActionPolicy.derive(detail(EventStatus.ACTIVE, StageState.ACTIVE, null, List.of(),
				List.of()));
		assertTrue(find(actions, ActionCode.COMPLETE_STAGE).enabled());
		assertFalse(actions.stream().anyMatch(action -> action.code() == ActionCode.SKIP_STAGE));
		assertTrue(find(actions, ActionCode.FAIL_STAGE).requiresReason());
		assertTrue(find(actions, ActionCode.ABORT_EVENT).requiresAcknowledgement());
	}

	@Test
	public void blocksNormalCompletionAndRequiresExactGapAcknowledgement() {
		var gap = CalibrationActionPolicy.derive(detail(CalibrationStageType.BASELINE_CAPTURE, EventStatus.ACTIVE,
				StageState.ACTIVE, null, List.of(), List.of("MIDPOINT_VOLTAGE")));
		assertFalse(find(gap, ActionCode.COMPLETE_STAGE).enabled());
		assertTrue(find(gap, ActionCode.COMPLETE_WITH_GAPS).enabled());
		assertEquals(List.of("MIDPOINT_VOLTAGE"),
				find(gap, ActionCode.COMPLETE_WITH_GAPS).acknowledgementItems());

		var blocked = CalibrationActionPolicy.derive(detail(CalibrationStageType.BASELINE_CAPTURE, EventStatus.BLOCKED,
				StageState.BLOCKED, "CURRENT_STALE", List.of("CURRENT_STALE"), List.of("MIDPOINT_VOLTAGE")));
		assertFalse(find(blocked, ActionCode.COMPLETE_WITH_GAPS).enabled());
		assertTrue(find(blocked, ActionCode.COMPLETE_WITH_GAPS).disabledReason().contains("CURRENT_STALE"));
	}

	@Test
	public void unrelatedEventGapsDoNotBlockTheCurrentStage() {
		var actions = CalibrationActionPolicy.derive(detail(EventStatus.ACTIVE, StageState.ACTIVE, null, List.of(),
				List.of("RIPPLE_BEFORE_LOAD")));
		assertTrue(find(actions, ActionCode.COMPLETE_STAGE).enabled());
		assertFalse(actions.stream().anyMatch(action -> action.code() == ActionCode.COMPLETE_WITH_GAPS));
	}

	@Test
	public void monthlyComputedMidpointIsNotAManualEvidenceGap() {
		var actions = CalibrationActionPolicy.derive(detail(EventStatus.ACTIVE, StageState.ACTIVE, null, List.of(),
				List.of("MIDPOINT_VOLTAGE")));
		assertTrue(find(actions, ActionCode.COMPLETE_STAGE).enabled());
		assertFalse(actions.stream().anyMatch(action -> action.code() == ActionCode.COMPLETE_WITH_GAPS));
	}

	@Test
	public void manualEvidencePolicyRejectsUnknownAndWrongStageTypes() {
		var valid = new CalibrationEventModels.ManualEvidenceCommand(42, 7, 3, "HVAC_INSPECTION", "PASS",
				null, null, null, null, null, null, null, null, null);
		CalibrationManualEvidencePolicy.validate(CalibrationStageType.MONTHLY_INSPECTION, valid);
		assertThrows(IllegalArgumentException.class,
				() -> CalibrationManualEvidencePolicy.validate(CalibrationStageType.DISCHARGE, valid));
		var midpoint = new CalibrationEventModels.ManualEvidenceCommand(42, 7, 3, "MIDPOINT_VOLTAGE", "RECORDED",
				120.0, null, "V", null, null, null, null, null, null);
		CalibrationManualEvidencePolicy.validate(CalibrationStageType.BASELINE_CAPTURE, midpoint);
		assertThrows(IllegalArgumentException.class,
				() -> CalibrationManualEvidencePolicy.validate(CalibrationStageType.MONTHLY_INSPECTION, midpoint));
		var unknown = new CalibrationEventModels.ManualEvidenceCommand(42, 7, 3, "ARBITRARY", "PASS", null,
				null, null, null, null, null, null, null, null);
		assertThrows(IllegalArgumentException.class,
				() -> CalibrationManualEvidencePolicy.validate(CalibrationStageType.MONTHLY_INSPECTION, unknown));
	}

	@Test
	public void revalidationOffersOnlyRestoreOrAbort() {
		var actions = CalibrationActionPolicy.derive(detail(EventStatus.REVALIDATION_REQUIRED,
				StageState.REVALIDATION_REQUIRED, null, List.of(), List.of()));
		assertEquals(List.of(ActionCode.REVALIDATE_STAGE, ActionCode.ABORT_EVENT),
				actions.stream().map(CalibrationEventModels.AllowedAction::code).toList());
		assertTrue(find(actions, ActionCode.REVALIDATE_STAGE).requiresAcknowledgement());
	}

	@Test
	public void failedCurrentStageCannotReturnToSuccessfulCompletion() {
		var actions = CalibrationActionPolicy.derive(detail(EventStatus.BLOCKED, StageState.FAILED, null, List.of(),
				List.of()));
		assertEquals(List.of(ActionCode.ABORT_EVENT),
				actions.stream().map(CalibrationEventModels.AllowedAction::code).toList());
	}

	@Test
	public void validatesVersionReasonAndGapAcknowledgement() {
		var detail = detail(CalibrationStageType.BASELINE_CAPTURE, EventStatus.ACTIVE, StageState.ACTIVE, null,
				List.of(), List.of("MIDPOINT_VOLTAGE"));
		assertThrows(CalibrationConflictException.class,
				() -> CalibrationCommandValidator.requireVersion(detail, 2));
		CalibrationCommandValidator.requireVersion(detail, 3);

		var actions = CalibrationActionPolicy.derive(detail);
		var gaps = find(actions, ActionCode.COMPLETE_WITH_GAPS);
		assertThrows(IllegalArgumentException.class,
				() -> CalibrationCommandValidator.validatePayload(gaps,
						new ExecuteActionCommand(42, 7, ActionCode.COMPLETE_WITH_GAPS, 3, null, List.of())));
		CalibrationCommandValidator.validatePayload(gaps,
				new ExecuteActionCommand(42, 7, ActionCode.COMPLETE_WITH_GAPS, 3, null,
						List.of("MIDPOINT_VOLTAGE")));

		var fail = find(actions, ActionCode.FAIL_STAGE);
		assertThrows(IllegalArgumentException.class,
				() -> CalibrationCommandValidator.validatePayload(fail,
						new ExecuteActionCommand(42, 7, ActionCode.FAIL_STAGE, 3, " ",
								List.of("FAIL_BLOCKS_EVENT"))));
		CalibrationCommandValidator.validatePayload(fail,
				new ExecuteActionCommand(42, 7, ActionCode.FAIL_STAGE, 3, "sensor conflict",
						List.of("FAIL_BLOCKS_EVENT")));
	}

	@Test
	public void serviceAuthorizationExplicitlyAllowsOperatorReads() throws Exception {
		var viewer = new AuthenticatedPrincipal(UUID.randomUUID(), "viewer", "Viewer",
				java.util.Set.of(PlatformRole.BMS_VIEWER));
		var operator = new AuthenticatedPrincipal(UUID.randomUUID(), "operator", "Operator",
				java.util.Set.of(PlatformRole.BMS_OPERATOR));
		var none = new AuthenticatedPrincipal(UUID.randomUUID(), "none", "No Role", java.util.Set.of());
		assertTrue(viewer.hasRole(PlatformRole.BMS_VIEWER));
		assertFalse(operator.hasRole(PlatformRole.BMS_VIEWER)); // service adds this hierarchy explicitly
		assertThrows(SecurityException.class, () -> invokeViewerGuard(none));
		invokeViewerGuard(operator);
	}

	private static void invokeViewerGuard(AuthenticatedPrincipal principal) throws Exception {
		var method = CalibrationEventService.class.getDeclaredMethod("requireViewer", AuthenticatedPrincipal.class);
		method.setAccessible(true);
		try {
			method.invoke(null, principal);
		} catch (java.lang.reflect.InvocationTargetException e) {
			if (e.getCause() instanceof Exception exception) throw exception;
			throw e;
		}
	}

	private static EventDetail detail(EventStatus eventStatus, StageState stageState, String blocker,
			List<String> blockers, List<String> missing) {
		return detail(CalibrationStageType.MONTHLY_INSPECTION, eventStatus, stageState, blocker, blockers, missing);
	}

	private static EventDetail detail(CalibrationStageType stageType, EventStatus eventStatus, StageState stageState,
			String blocker, List<String> blockers, List<String> missing) {
		var eventId = 42L;
		var stageId = 7L;
		var actorId = UUID.randomUUID();
		var eventType = stageType == CalibrationStageType.MONTHLY_INSPECTION
				? CalibrationEventType.MONTHLY_INSPECTION : CalibrationEventType.INITIAL_BASELINE;
		var event = new EventSummary(eventId, UUID.randomUUID(), eventType,
				eventStatus, stageId, 3, 9, actorId, "Operator Name", Instant.now(), null, null, null, null);
		var properties = new JsonObject();
		properties.addProperty("measurementAccepted", true);
		properties.addProperty("recommendation", "READY_TO_COMPLETE");
		var evidence = new com.google.gson.JsonArray();
		if (stageType == CalibrationStageType.MONTHLY_INSPECTION) {
			for (var type : List.of("HVAC_INSPECTION", "CONNECTOR_INSPECTION",
					"CORROSION_INSPECTION", "CASE_INSPECTION", "GROUND_IMBALANCE_INSPECTION")) evidence.add(type);
		}
		properties.add("manualEvidenceTypes", evidence);
		var stage = new Stage(stageId, eventId, 1, stageType, stageState,
				properties, null, blocker, new JsonObject(), Instant.now(), null, null, null, null, null, null,
				List.of());
		return new EventDetail(event, CalibrationTestFixtures.periodic(
				io.openems.edge.bms.platform.discharge.DischargeCurrentDirection.POSITIVE, 50.0), null,
				blockers, missing, List.of(stage), List.of());
	}

	private static CalibrationEventModels.AllowedAction find(List<CalibrationEventModels.AllowedAction> actions,
			ActionCode code) {
		return actions.stream().filter(action -> action.code() == code).findFirst().orElseThrow();
	}
}
