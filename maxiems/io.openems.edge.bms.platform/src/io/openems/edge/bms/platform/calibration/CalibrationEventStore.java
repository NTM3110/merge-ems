package io.openems.edge.bms.platform.calibration;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.postgresql.util.PGobject;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.openems.edge.bms.platform.auth.AuthenticatedPrincipal;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.ActionCode;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.AllowedAction;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.CreateCommand;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.EventDetail;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.EventStatus;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.EventSummary;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.ExecuteActionCommand;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.EventHistory;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.ManualEvidence;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.ManualEvidenceCommand;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.RedoStageCommand;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.Report;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.Sample;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.CellSample;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.Transition;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.SampleWrite;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.Stage;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.StageState;
import io.openems.edge.bms.platform.calibration.CalibrationEventModels.WorkerEvent;
import io.openems.edge.bms.platform.persistence.BmsDatabase;

/** One JDBC transaction owner for the complete calibration aggregate. */
@Component(service = CalibrationEventStore.class)
public class CalibrationEventStore {

	private static final Gson GSON = new GsonBuilder().serializeNulls().create();

	@Reference
	private BmsDatabase database;

	public EventDetail create(CreateCommand command) throws SQLException {
		try (var connection = this.database.getConnection()) {
			return transaction(connection, c -> {
				var referenceBaselineAh = validateReference(c, command.stringId(),
						command.referenceCalibrationEventId());
				var configuration = withReference(command.configuration(), referenceBaselineAh);
				long eventId;
				try (var insert = c.prepareStatement("""
					INSERT INTO bms.calibration_event
						(string_id,event_type,configuration_snapshot,reference_calibration_event_id,
						 created_by,created_by_name,missing_evidence)
					VALUES (?,?,?,?,?,?,?) RETURNING id
					""")) {
					insert.setObject(1, command.stringId());
					insert.setString(2, configuration.eventType().name());
					insert.setObject(3, jsonb(GSON.toJsonTree(configuration)));
					setNullableLong(insert, 4, command.referenceCalibrationEventId());
					insert.setObject(5, command.actor().id());
					insert.setString(6, command.actor().name());
					insert.setObject(7, jsonb(GSON.toJsonTree(initialMissingEvidence(configuration.eventType()))));
					try (var result = insert.executeQuery()) {
						result.next();
						eventId = result.getLong(1);
					}
				}
				if (configuration.eventType() != CalibrationEventType.MONTHLY_INSPECTION) {
					insertStages(c, eventId, CalibrationProcessDefinition.stages(configuration.eventType()));
				}
				return loadDetail(c, eventId, false);
			});
		}
	}

	public List<EventSummary> list(UUID stringId) throws SQLException {
		var events = new ArrayList<EventSummary>();
		var sql = """
			SELECT id,string_id,event_type,status,current_stage_id,event_version,measurement_revision,
				created_by,created_by_name,created_at,closed_at,baseline_approved_at,baseline_approved_by,
				baseline_approved_by_name
			FROM bms.calibration_event WHERE (? IS NULL OR string_id=?) ORDER BY created_at DESC
			""";
		try (var connection = this.database.getConnection(); var query = connection.prepareStatement(sql)) {
			query.setObject(1, stringId);
			query.setObject(2, stringId);
			try (var result = query.executeQuery()) {
				while (result.next()) {
					events.add(summary(result));
				}
			}
		}
		return List.copyOf(events);
	}

	public EventDetail get(long eventId) throws SQLException {
		try (var connection = this.database.getConnection()) {
			return loadDetail(connection, eventId, false);
		}
	}

	public EventHistory history(long eventId) throws SQLException {
		try (var connection = this.database.getConnection()) {
			// Also provides a consistent not-found contract for empty history.
			loadDetail(connection, eventId, false);
			var transitions = new ArrayList<Transition>();
			try (var query = connection.prepareStatement("""
				SELECT id,calibration_event_id,calibration_stage_id,from_state,to_state,action,reason,actor_id,
					actor_name,evidence,resulting_event_version,transition_order,occurred_at
				FROM bms.calibration_transition WHERE calibration_event_id=?
				ORDER BY resulting_event_version,transition_order,id
				""")) {
				query.setLong(1, eventId);
				try (var result = query.executeQuery()) {
					while (result.next()) transitions.add(new Transition(result.getLong(1), result.getLong(2),
							result.getLong(3), result.getString(4), result.getString(5), result.getString(6),
							result.getString(7), result.getObject(8, UUID.class), result.getString(9),
							parse(result.getString(10)), result.getLong(11), result.getInt(12),
							instant(result.getTimestamp(13))));
				}
			}
			var evidence = new ArrayList<ManualEvidence>();
			try (var query = connection.prepareStatement("""
				SELECT id,calibration_event_id,calibration_stage_id,evidence_type,status,numeric_value,text_value,unit,
					instrument_id,instrument_resolution,instrument_accuracy,calibration_reference,actor_id,actor_name,
					note,external_reference,recorded_at
				FROM bms.calibration_manual_evidence WHERE calibration_event_id=? ORDER BY recorded_at,id
				""")) {
				query.setLong(1, eventId);
				try (var result = query.executeQuery()) {
					while (result.next()) evidence.add(new ManualEvidence(result.getLong(1), result.getLong(2),
							result.getLong(3), result.getString(4), result.getString(5), number(result, 6),
							result.getString(7), result.getString(8), result.getString(9), number(result, 10),
							number(result, 11), result.getString(12), result.getObject(13, UUID.class),
							result.getString(14), result.getString(15), result.getString(16),
							instant(result.getTimestamp(17))));
				}
			}
			Report report = null;
			try (var query = connection.prepareStatement("""
				SELECT report_schema_version,report_data,generated_at,generated_by,content_hash
				FROM bms.calibration_report WHERE calibration_event_id=?
				""")) {
				query.setLong(1, eventId);
				try (var result = query.executeQuery()) {
					if (result.next()) report = new Report(result.getInt(1), parse(result.getString(2)),
							instant(result.getTimestamp(3)), result.getObject(4, UUID.class), result.getString(5));
				}
			}
			return new EventHistory(transitions, evidence, report);
		}
	}

	public List<Sample> samples(long eventId) throws SQLException {
		try (var connection = this.database.getConnection()) {
			loadDetail(connection, eventId, false);
			var samples = new ArrayList<Sample>();
			try (var query = connection.prepareStatement("""
				SELECT id,calibration_event_id,calibration_stage_id,snapshot_generation,snapshot_sequence,measurement_time,
					persistence_reason,quality,blocker_reason,raw_current_a,domain_current_a,current_direction,mapping_version,
					current_measured_at,current_quality,string_voltage_v,midpoint_voltage_v,average_voltage_v,ambient_temperature_c,
					average_cell_temperature_c,delta_seconds,delta_ah,raw_used_ah,representative_discharge_temperature_c,
					temperature_factor_kc,corrected_used_ah,
					soc_pct,soc_method,dod_pct,float_target_voltage_v,boost_target_voltage_v,created_at
				FROM bms.calibration_sample WHERE calibration_event_id=? ORDER BY measurement_time,id
				""")) {
				query.setLong(1, eventId);
				try (var result = query.executeQuery()) {
					while (result.next()) {
						long sampleId = result.getLong(1);
						samples.add(new Sample(sampleId, result.getLong(2), result.getLong(3),
								result.getObject(4, UUID.class), result.getLong(5), instant(result.getTimestamp(6)),
								result.getString(7), result.getString(8), result.getString(9), number(result, 10),
								number(result, 11), result.getString(12), result.getObject(13, Long.class),
								instant(result.getTimestamp(14)), result.getString(15), number(result, 16),
								number(result, 17), number(result, 18), number(result, 19), number(result, 20),
								number(result, 21), number(result, 22), number(result, 23), number(result, 24),
								number(result, 25), number(result, 26), number(result, 27), result.getString(28),
								number(result, 29), number(result, 30), number(result, 31), instant(result.getTimestamp(32)),
								cells(connection, sampleId)));
					}
				}
			}
			return List.copyOf(samples);
		}
	}

	private static List<CellSample> cells(Connection connection, long sampleId) throws SQLException {
		var cells = new ArrayList<CellSample>();
		try (var query = connection.prepareStatement("""
			SELECT cell_index,voltage_v,temperature_c,resistance_uohm,soc_pct,soc_method,soh_pct,soh_method,quality,
				availability_warning FROM bms.calibration_cell_sample WHERE calibration_sample_id=? ORDER BY cell_index
			""")) {
			query.setLong(1, sampleId);
			try (var result = query.executeQuery()) {
				while (result.next()) cells.add(new CellSample(result.getInt(1), number(result, 2), number(result, 3),
						result.getObject(4, Integer.class), number(result, 5), result.getString(6), number(result, 7),
						result.getString(8), result.getString(9), result.getString(10)));
			}
		}
		return List.copyOf(cells);
	}

	public EventDetail start(long eventId, long expectedVersion, AuthenticatedPrincipal actor) throws SQLException {
		try (var connection = this.database.getConnection()) {
			return transaction(connection, c -> {
				var detail = loadDetail(c, eventId, true);
				CalibrationCommandValidator.requireVersion(detail, expectedVersion);
				if (detail.event().status() != EventStatus.DRAFT) {
					throw new IllegalArgumentException("Only a draft calibration event can be started");
				}
				if (detail.event().currentStageId() != null) {
					throw new IllegalArgumentException("A draft calibration event must not have a current stage");
				}
				if (detail.event().eventType() == CalibrationEventType.MONTHLY_INSPECTION) {
					detail = prepareMonthlyStages(c, detail);
				}
				if (detail.stages().isEmpty()) {
					throw new IllegalArgumentException("Calibration event has no process stages");
				}
				var first = detail.stages().get(0);
				try (var stage = c.prepareStatement("""
					UPDATE bms.calibration_stage SET state='ACTIVE',started_at=now(),started_by=?,updated_at=now() WHERE id=?
					""")) {
					stage.setObject(1, actor.id());
					stage.setLong(2, first.id());
					stage.executeUpdate();
				}
				try (var event = c.prepareStatement("""
					UPDATE bms.calibration_event SET status='ACTIVE',current_stage_id=?,started_at=now(),
						event_version=event_version+1,updated_at=now() WHERE id=?
					""")) {
					event.setLong(1, first.id());
					event.setLong(2, eventId);
					event.executeUpdate();
				}
				appendTransition(c, eventId, first.id(), "NOT_STARTED", "ACTIVE", "START_EVENT", null, actor,
						expectedVersion + 1, 0, new JsonObject());
				return loadDetail(c, eventId, false);
			});
		}
	}

	private static EventDetail prepareMonthlyStages(Connection connection, EventDetail detail) throws SQLException {
		var expected = CalibrationProcessDefinition.stages(CalibrationEventType.MONTHLY_INSPECTION);
		if (detail.stages().isEmpty()) {
			insertStages(connection, detail.event().id(), expected);
			return loadDetail(connection, detail.event().id(), false);
		}
		if (detail.stages().size() != expected.size()) {
			throw new IllegalArgumentException("Monthly Inspection draft has an invalid stage definition");
		}
		for (int index = 0; index < expected.size(); index++) {
			var stage = detail.stages().get(index);
			if (stage.order() != index || stage.type() != expected.get(index)
					|| stage.state() != StageState.NOT_STARTED) {
				throw new IllegalArgumentException("Monthly Inspection draft has an invalid stage definition");
			}
		}
		return detail;
	}

	private static void insertStages(Connection connection, long eventId, List<CalibrationStageType> stages)
			throws SQLException {
		try (var insert = connection.prepareStatement("""
			INSERT INTO bms.calibration_stage(calibration_event_id,stage_order,stage_type)
			VALUES (?,?,?)
			""")) {
			for (int index = 0; index < stages.size(); index++) {
				insert.setLong(1, eventId);
				insert.setInt(2, index);
				insert.setString(3, stages.get(index).name());
				insert.addBatch();
			}
			insert.executeBatch();
		}
	}

	public EventDetail appendEvidence(ManualEvidenceCommand command, AuthenticatedPrincipal actor) throws SQLException {
		try (var connection = this.database.getConnection()) {
			return transaction(connection, c -> {
				var detail = loadDetail(c, command.calibrationEventId(), true);
				var current = requireCurrentStage(detail, command.calibrationStageId());
				CalibrationCommandValidator.requireVersion(detail, command.expectedEventVersion());
				if (detail.event().closedAt() != null) {
					throw new IllegalArgumentException("Closed calibration events cannot accept evidence");
				}
				CalibrationManualEvidencePolicy.validate(current.type(), command);
				var evidenceStatus = requireText(command.status(), "status");
				try (var insert = c.prepareStatement("""
					INSERT INTO bms.calibration_manual_evidence
						(calibration_event_id,calibration_stage_id,evidence_type,status,numeric_value,text_value,unit,
						 instrument_id,instrument_resolution,instrument_accuracy,calibration_reference,actor_id,
						 actor_name,note,external_reference)
					VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
					""")) {
					insert.setLong(1, command.calibrationEventId());
					insert.setLong(2, command.calibrationStageId());
					insert.setString(3, requireText(command.evidenceType(), "evidenceType"));
					insert.setString(4, evidenceStatus);
					setNullableDouble(insert, 5, command.numericValue());
					insert.setString(6, trimToNull(command.textValue()));
					insert.setString(7, trimToNull(command.unit()));
					insert.setString(8, trimToNull(command.instrumentId()));
					setNullableDouble(insert, 9, command.instrumentResolution());
					setNullableDouble(insert, 10, command.instrumentAccuracy());
					insert.setString(11, trimToNull(command.calibrationReference()));
					insert.setObject(12, actor.id());
					insert.setString(13, actor.name());
					insert.setString(14, trimToNull(command.note()));
					insert.setString(15, trimToNull(command.externalReference()));
					insert.executeUpdate();
				}
				try (var stage = c.prepareStatement("""
					UPDATE bms.calibration_stage SET properties=jsonb_set(
						jsonb_set(properties,'{manualEvidenceRecorded}','true'::jsonb,true),
						'{manualEvidenceTypes}',
						CASE WHEN ? IN ('PASS','RECORDED') THEN COALESCE((
							SELECT jsonb_agg(value ORDER BY value) FROM (
								SELECT DISTINCT value FROM jsonb_array_elements_text(
									COALESCE(properties->'manualEvidenceTypes','[]'::jsonb)) value
								UNION SELECT ?::text
							) bounded_types), '[]'::jsonb)
						ELSE COALESCE(properties->'manualEvidenceTypes','[]'::jsonb) END,true),
						updated_at=now() WHERE id=?
					""")) {
					stage.setString(1, evidenceStatus);
					stage.setString(2, command.evidenceType().trim());
					stage.setLong(3, command.calibrationStageId());
					stage.executeUpdate();
				}
				updateEventAfterEvidence(c, command.calibrationEventId(), command.evidenceType().trim(), evidenceStatus);
				var audit = new JsonObject();
				audit.addProperty("evidenceType", command.evidenceType().trim());
				audit.addProperty("status", evidenceStatus);
				appendTransition(c, command.calibrationEventId(), command.calibrationStageId(),
						requireCurrentStage(detail, command.calibrationStageId()).state().name(),
						requireCurrentStage(detail, command.calibrationStageId()).state().name(),
						"RECORD_MANUAL_EVIDENCE", command.note(), actor,
						command.expectedEventVersion() + 1, 0, audit);
				return loadDetail(c, command.calibrationEventId(), false);
			});
		}
	}

	public EventDetail executeAction(ExecuteActionCommand command, AuthenticatedPrincipal actor,
			Function<EventDetail, List<AllowedAction>> actionResolver) throws SQLException {
		try (var connection = this.database.getConnection()) {
			return transaction(connection, c -> {
				var detail = loadDetail(c, command.calibrationEventId(), true);
				CalibrationCommandValidator.requireVersion(detail, command.expectedEventVersion());
				var current = requireCurrentStage(detail, command.calibrationStageId());
				var option = actionResolver.apply(detail).stream().filter(a -> a.code() == command.actionCode()).findFirst()
						.orElseThrow(() -> new IllegalArgumentException("Action is not available for the current stage"));
				if (!option.enabled()) {
					throw new IllegalArgumentException(option.disabledReason());
				}
				CalibrationCommandValidator.validatePayload(option, command);
				long newVersion = detail.event().eventVersion() + 1;
				applyAction(c, detail, current, command, actor, newVersion);
				return loadDetail(c, command.calibrationEventId(), false);
			});
		}
	}

	public EventDetail redoStage(RedoStageCommand command, AuthenticatedPrincipal actor) throws SQLException {
		try (var connection = this.database.getConnection()) {
			return transaction(connection, c -> {
				var detail = loadDetail(c, command.calibrationEventId(), true);
				CalibrationCommandValidator.requireVersion(detail, command.expectedEventVersion());
				if (detail.event().closedAt() != null || !isOpenForRedo(detail.event().status())) {
					throw new CalibrationConflictException("Only open calibration events can redo a stage");
				}
				var reason = requireText(command.reason(), "reason");
				var current = detail.stages().stream()
						.filter(stage -> detail.event().currentStageId() != null
								&& stage.id() == detail.event().currentStageId()).findFirst()
						.orElseThrow(() -> new CalibrationConflictException("Current calibration stage is unavailable"));
				var target = detail.stages().stream().filter(stage -> stage.id() == command.calibrationStageId()).findFirst()
						.orElseThrow(() -> new IllegalArgumentException("Unknown calibration stage"));
				if (target.state() != StageState.COMPLETED || target.order() >= current.order()) {
					throw new IllegalArgumentException("Only an earlier completed stage can be redone");
				}
				int attempt = integer(target.properties(), "attemptNumber", 0) + 1;
				// The schema normally makes terminal stages immutable. Authorize only this
				// locked event and the target/later stage range for this transaction; the
				// trigger still rejects every mutation once the event is closed.
				try (var authorize = c.prepareStatement("""
					SELECT set_config('bms.calibration.redo_event_id',?,true),
						set_config('bms.calibration.redo_stage_order',?,true)
					""")) {
					authorize.setString(1, Long.toString(detail.event().id()));
					authorize.setString(2, Integer.toString(target.order()));
					authorize.execute();
				}
				// Clear the old current stage before activating the target. PostgreSQL checks
				// the partial one-ACTIVE-stage index row by row, so a single CASE update can
				// transiently create two ACTIVE rows depending on its physical row order.
				try (var reset = c.prepareStatement("""
					UPDATE bms.calibration_stage SET state='NOT_STARTED',properties='{}'::jsonb,
						result=NULL,blocker_code=NULL,blocker_detail=NULL,started_at=NULL,
						completed_at=NULL,completed_by=NULL,updated_at=now()
					WHERE calibration_event_id=? AND stage_order>=?
					""")) {
					reset.setLong(1, detail.event().id());
					reset.setInt(2, target.order());
					reset.executeUpdate();
				}
				try (var activate = c.prepareStatement("""
					UPDATE bms.calibration_stage SET state='ACTIVE',
						properties=jsonb_build_object('attemptNumber',?::integer),started_at=now(),updated_at=now()
					WHERE id=?
					""")) {
					activate.setInt(1, attempt);
					activate.setLong(2, target.id());
					activate.executeUpdate();
				}
				long newVersion = detail.event().eventVersion() + 1;
				try (var update = c.prepareStatement("""
					UPDATE bms.calibration_event SET status='ACTIVE',current_stage_id=?,event_version=?,
						blockers='[]'::jsonb,missing_evidence=?,updated_at=now() WHERE id=?
					""")) {
					update.setLong(1, target.id());
					update.setLong(2, newVersion);
					update.setObject(3, jsonb(GSON.toJsonTree(initialMissingEvidence(detail.event().eventType()))));
					update.setLong(4, detail.event().id());
					update.executeUpdate();
				}
				var evidence = new JsonObject();
				evidence.addProperty("attemptNumber", attempt);
				evidence.addProperty("previousCurrentStageId", current.id());
				appendTransition(c, detail.event().id(), target.id(), target.state().name(), "ACTIVE", "REDO_STAGE",
						reason, actor, newVersion, 0, evidence);
				return loadDetail(c, detail.event().id(), false);
			});
		}
	}

	public List<WorkerEvent> activeWorkerEvents() throws SQLException {
		var events = new ArrayList<WorkerEvent>();
		try (var connection = this.database.getConnection(); var query = connection.prepareStatement("""
			SELECT e.id,st.id,e.string_id,s.string_key,e.configuration_snapshot,st.stage_type,st.state,st.properties,
				pm.event_id,pm.float_current_a,pm.measurement_time
			FROM bms.calibration_event e JOIN bms.calibration_stage st ON st.id=e.current_stage_id
			JOIN bms.bms_string s ON s.id=e.string_id
			LEFT JOIN LATERAL (
				SELECT pe.id AS event_id,abs(cs.domain_current_a) AS float_current_a,cs.measurement_time
				FROM bms.calibration_event pe
				JOIN bms.calibration_stage ps ON ps.calibration_event_id=pe.id
				JOIN bms.calibration_sample cs ON cs.calibration_stage_id=ps.id
				WHERE pe.string_id=e.string_id AND pe.id<>e.id AND pe.event_type='MONTHLY_INSPECTION'
					AND pe.status='COMPLETED' AND ps.stage_type='MONTHLY_INSPECTION'
					AND cs.quality='VALID' AND cs.domain_current_a IS NOT NULL
				ORDER BY pe.closed_at DESC NULLS LAST,pe.id DESC,cs.measurement_time DESC,cs.id DESC LIMIT 1
			) pm ON true
			WHERE e.status IN ('ACTIVE','BLOCKED') AND st.state IN ('ACTIVE','BLOCKED')
			"""); var result = query.executeQuery()) {
			while (result.next()) {
				events.add(new WorkerEvent(result.getLong(1), result.getLong(2), result.getObject(3, UUID.class),
						result.getString(4), configuration(result.getString(5)), CalibrationStageType.valueOf(result.getString(6)),
						StageState.valueOf(result.getString(7)), parse(result.getString(8)), result.getObject(9, Long.class),
						number(result, 10), timestampMillis(result.getTimestamp(11))));
			}
		}
		return List.copyOf(events);
	}

	/** Atomically deduplicates and stores one worker evaluation without changing eventVersion. */
	public boolean persistWorkerEvaluation(WorkerEvent expected, SampleWrite write) throws SQLException {
		try (var connection = this.database.getConnection()) {
			return transaction(connection, c -> {
				try (var lock = c.prepareStatement("SELECT current_stage_id,status FROM bms.calibration_event WHERE id=? FOR UPDATE")) {
					lock.setLong(1, expected.eventId());
					try (var result = lock.executeQuery()) {
						if (!result.next() || result.getLong(1) != expected.stageId()
								|| !("ACTIVE".equals(result.getString(2)) || "BLOCKED".equals(result.getString(2)))) {
							return false;
						}
					}
				}
				Long lastCurrentMeasuredAt = null;
				boolean currentStaleAlreadyPersisted = false;
				try (var latest = c.prepareStatement("""
					SELECT latest.current_measured_at,
						COALESCE(jsonb_exists(stage.blocker_detail,'CURRENT_STALE'),false)
					FROM bms.calibration_stage stage LEFT JOIN LATERAL
						(SELECT current_measured_at FROM bms.calibration_sample
						 WHERE calibration_stage_id=stage.id ORDER BY id DESC LIMIT 1) latest ON true
					WHERE stage.id=?
					""")) {
					latest.setLong(1, expected.stageId());
					try (var result = latest.executeQuery()) {
						if (result.next()) {
							var measuredAt = result.getTimestamp(1);
							lastCurrentMeasuredAt = measuredAt == null ? null : measuredAt.toInstant().toEpochMilli();
							currentStaleAlreadyPersisted = result.getBoolean(2);
						}
					}
				}
				if (CalibrationRetainedCurrentPolicy.shouldSkip(expected.configuration(), write.measurement(),
						write.evaluatedAtMillis(), lastCurrentMeasuredAt, currentStaleAlreadyPersisted)) {
					return false;
				}
				long sampleId = insertSample(c, expected, write);
				if (sampleId < 0) {
					return false;
				}
				insertCells(c, sampleId, write.measurement());
				var blockers = GSON.toJsonTree(write.evaluation().blockers());
				var state = write.evaluation().blockers().isEmpty() ? StageState.ACTIVE : StageState.BLOCKED;
				try (var update = c.prepareStatement("""
					UPDATE bms.calibration_stage SET properties=properties || ?,state=?,blocker_code=?,blocker_detail=?,updated_at=now()
					WHERE id=? AND state IN ('ACTIVE','BLOCKED')
					""")) {
					update.setObject(1, jsonb(stageProperties(write.evaluation())));
					update.setString(2, state.name());
					update.setString(3, state == StageState.ACTIVE || write.evaluation().blockers().isEmpty() ? null
							: write.evaluation().blockers().get(0).name());
					update.setObject(4, jsonb(blockers));
					update.setLong(5, expected.stageId());
					if (update.executeUpdate() != 1) return false;
				}
				try (var update = c.prepareStatement("""
					UPDATE bms.calibration_event SET status=?,blockers=?,measurement_revision=measurement_revision+1,
						updated_at=now() WHERE id=?
					""")) {
					update.setString(1, state == StageState.ACTIVE ? "ACTIVE" : "BLOCKED");
					update.setObject(2, jsonb(blockers));
					update.setLong(3, expected.eventId());
					update.executeUpdate();
				}
				return true;
			});
		}
	}

	/** Marks restart-sensitive stages for explicit operator revalidation. */
	public int requirePhysicalStageRevalidation() throws SQLException {
		try (var connection = this.database.getConnection()) {
			return transaction(connection, c -> {
				var ids = new ArrayList<Long>();
				try (var query = c.prepareStatement("""
					SELECT e.id,s.id,e.event_version,s.state FROM bms.calibration_event e
					JOIN bms.calibration_stage s ON s.id=e.current_stage_id
					WHERE e.closed_at IS NULL AND e.status IN ('ACTIVE','BLOCKED') AND s.stage_type IN
						('INITIAL_CHARGE','PRE_DISCHARGE_FLOAT','WAITING_FOR_LOAD','DISCHARGE','LOAD_DISCONNECT','RECHARGE','POST_RECHARGE_FLOAT')
					FOR UPDATE OF e
					"""); var result = query.executeQuery()) {
					while (result.next()) {
						long eventId = result.getLong(1);
						long stageId = result.getLong(2);
						long version = result.getLong(3) + 1;
						ids.add(eventId);
						appendSystemTransition(c, eventId, stageId, result.getString(4),
								"REVALIDATION_REQUIRED", "EDGE_RESTART_REVALIDATION_REQUIRED", version);
					}
				}
				for (var id : ids) {
					try (var stage = c.prepareStatement("""
						UPDATE bms.calibration_stage SET state='REVALIDATION_REQUIRED',updated_at=now()
						WHERE id=(SELECT current_stage_id FROM bms.calibration_event WHERE id=?)
						""")) {
						stage.setLong(1, id);
						stage.executeUpdate();
					}
					try (var event = c.prepareStatement("""
						UPDATE bms.calibration_event SET status='REVALIDATION_REQUIRED',restart_revalidation_required=true,
							event_version=event_version+1,updated_at=now() WHERE id=?
						""")) {
						event.setLong(1, id);
						event.executeUpdate();
					}
				}
				return ids.size();
			});
		}
	}

	private static void applyAction(Connection connection, EventDetail detail, Stage current,
			ExecuteActionCommand command, AuthenticatedPrincipal actor, long newVersion) throws SQLException {
		var action = command.actionCode();
		var evidence = new JsonObject();
		evidence.add("acknowledgedEvidence", GSON.toJsonTree(command.acknowledgedEvidence()));
		if (action == ActionCode.REVALIDATE_STAGE) {
			updateStageState(connection, current.id(), "ACTIVE", null, null, null, null, null);
			try (var event = connection.prepareStatement("""
				UPDATE bms.calibration_event SET status='ACTIVE',restart_revalidation_required=false,
					event_version=?,updated_at=now() WHERE id=?
				""")) {
				event.setLong(1, newVersion);
				event.setLong(2, detail.event().id());
				event.executeUpdate();
			}
			appendTransition(connection, detail.event().id(), current.id(), current.state().name(), "ACTIVE",
					action.name(), command.reason(), actor, newVersion, 0, evidence);
			return;
		}
		if (action == ActionCode.FAIL_STAGE) {
			updateStageState(connection, current.id(), "FAILED", "FAIL", actor.id(), action.name(), command.reason(), evidence);
			updateEventAfterTerminal(connection, detail.event().id(), "BLOCKED", current.id(), null, newVersion);
			appendTransition(connection, detail.event().id(), current.id(), current.state().name(), "FAILED", action.name(),
					command.reason(), actor, newVersion, 0, evidence);
			return;
		}
		if (action == ActionCode.ABORT_EVENT) {
			updateStageState(connection, current.id(), "FAILED", "FAIL", actor.id(), action.name(), command.reason(), evidence);
			updateEventAfterTerminal(connection, detail.event().id(), "ABORTED", null, Instant.now(), newVersion);
			appendTransition(connection, detail.event().id(), current.id(), current.state().name(), "FAILED", action.name(),
					command.reason(), actor, newVersion, 0, evidence);
			return;
		}

		var terminalState = action == ActionCode.SKIP_STAGE ? "SKIPPED" : "COMPLETED";
		var result = switch (action) {
		case SKIP_STAGE -> "NOT_APPLICABLE";
		case COMPLETE_WITH_GAPS -> "COMPLETED_WITH_GAPS";
		default -> "PASS";
		};
		updateStageState(connection, current.id(), terminalState, result, actor.id(), action.name(), command.reason(), evidence);
		appendTransition(connection, detail.event().id(), current.id(), current.state().name(), terminalState, action.name(),
				command.reason(), actor, newVersion, 0, evidence);
		int index = detail.stages().indexOf(current);
		if (current.type() == CalibrationStageType.COMPLETION) {
			appendTransition(connection, detail.event().id(), current.id(), terminalState, terminalState,
					"CLOSE_EVENT", command.reason(), actor, newVersion, 1, evidence);
			var report = buildReport(connection, detail.event().id(), newVersion);
			insertReport(connection, detail.event().id(), actor.id(), report);
			try (var event = connection.prepareStatement("""
				UPDATE bms.calibration_event SET status='COMPLETED',current_stage_id=NULL,event_version=?,completed_at=now(),
					closed_at=now(),final_result=?,
					baseline_approved_at=CASE WHEN event_type='INITIAL_BASELINE' THEN now() ELSE baseline_approved_at END,
					baseline_approved_by=CASE WHEN event_type='INITIAL_BASELINE' THEN ? ELSE baseline_approved_by END,
					baseline_approved_by_name=CASE WHEN event_type='INITIAL_BASELINE' THEN ? ELSE baseline_approved_by_name END,
					updated_at=now() WHERE id=?
				""")) {
				event.setLong(1, newVersion);
				event.setObject(2, jsonb(report));
				event.setObject(3, actor.id());
				event.setString(4, actor.name());
				event.setLong(5, detail.event().id());
				event.executeUpdate();
			}
			return;
		}
		var next = detail.stages().get(index + 1);
		try (var stage = connection.prepareStatement("""
			UPDATE bms.calibration_stage SET state='ACTIVE',started_at=now(),started_by=?,updated_at=now() WHERE id=?
			""")) {
			stage.setObject(1, actor.id());
			stage.setLong(2, next.id());
			stage.executeUpdate();
		}
		updateEventAfterTerminal(connection, detail.event().id(), "ACTIVE", next.id(), null, newVersion);
		appendTransition(connection, detail.event().id(), next.id(), "NOT_STARTED", "ACTIVE", "ACTIVATE_STAGE", null,
				actor, newVersion, 1, new JsonObject());
	}

	private static void updateStageState(Connection connection, long stageId, String state, String result,
			UUID actorId, String acceptedAction, String reason, JsonElement evidence) throws SQLException {
		var properties = evidence == null ? new JsonObject() : evidence.deepCopy();
		if (properties.isJsonObject() && acceptedAction != null) {
			properties.getAsJsonObject().addProperty("acceptedAction", acceptedAction);
			properties.getAsJsonObject().addProperty("acceptedReason", reason);
		}
		try (var update = connection.prepareStatement("""
			UPDATE bms.calibration_stage SET state=?,result=?,completed_by=?,
				completed_at=CASE WHEN ? IN ('COMPLETED','SKIPPED','FAILED') THEN now() ELSE NULL END,
				properties=properties || ?,updated_at=now() WHERE id=?
			""")) {
			update.setString(1, state);
			update.setString(2, result);
			update.setObject(3, actorId);
			update.setString(4, state);
			update.setObject(5, jsonb(properties));
			update.setLong(6, stageId);
			update.executeUpdate();
		}
	}

	private static void updateEventAfterTerminal(Connection connection, long eventId, String status,
			Long currentStageId, Instant closedAt, long version) throws SQLException {
		try (var update = connection.prepareStatement("""
			UPDATE bms.calibration_event SET status=?,current_stage_id=?,closed_at=?,event_version=?,updated_at=now() WHERE id=?
			""")) {
			update.setString(1, status);
			setNullableLong(update, 2, currentStageId);
			update.setTimestamp(3, closedAt == null ? null : Timestamp.from(closedAt));
			update.setLong(4, version);
			update.setLong(5, eventId);
			update.executeUpdate();
		}
	}

	private static JsonObject buildReport(Connection connection, long eventId, long version) throws SQLException {
		var report = new JsonObject();
		report.addProperty("reportSchemaVersion", 2);
		report.addProperty("calibrationEventId", eventId);
		report.addProperty("resultingEventVersion", version);
		try (var query = connection.prepareStatement("""
			SELECT event_type,string_id,configuration_snapshot,reference_calibration_event_id,
				created_by,created_by_name,started_at,missing_evidence
			FROM bms.calibration_event WHERE id=?
			""")) {
			query.setLong(1, eventId);
			try (var result = query.executeQuery()) {
				result.next();
				report.addProperty("eventType", result.getString(1));
				report.addProperty("stringId", result.getObject(2, UUID.class).toString());
				report.addProperty("finalStatus", "COMPLETED");
				report.add("configuration", parse(result.getString(3)));
				addNullable(report, "referenceCalibrationEventId", result.getObject(4, Long.class));
				report.addProperty("createdBy", result.getObject(5, UUID.class).toString());
				report.addProperty("createdByName", result.getString(6));
				addNullable(report, "startedAt", instant(result.getTimestamp(7)));
				report.add("missingEvidence", parse(result.getString(8)));
			}
		}
		var stages = new JsonArray();
		try (var query = connection.prepareStatement("""
			SELECT stage_order,stage_type,state,result,properties FROM bms.calibration_stage
			WHERE calibration_event_id=? ORDER BY stage_order
			""")) {
			query.setLong(1, eventId);
			try (var result = query.executeQuery()) {
				while (result.next()) {
					var stage = new JsonObject();
					stage.addProperty("order", result.getInt(1));
					stage.addProperty("type", result.getString(2));
					stage.addProperty("state", result.getString(3));
					stage.addProperty("result", result.getString(4));
					stage.add("properties", parse(result.getString(5)));
					stages.add(stage);
				}
			}
		}
		report.add("stages", stages);
		var auditManifest = auditManifest(connection, eventId);
		report.add("auditManifest", auditManifest);
		report.addProperty("auditManifestSha256", sha256(GSON.toJson(auditManifest)));
		report.add("latestTelemetryEvidence", latestEventTelemetryEvidence(connection, eventId));
		return report;
	}

	private static JsonObject auditManifest(Connection connection, long eventId) throws SQLException {
		try (var query = connection.prepareStatement("""
			SELECT
				(SELECT count(*) FROM bms.calibration_transition WHERE calibration_event_id=?),
				(SELECT count(*) FROM bms.calibration_manual_evidence WHERE calibration_event_id=?),
				(SELECT count(*) FROM bms.calibration_sample WHERE calibration_event_id=?),
				(SELECT count(*) FROM bms.calibration_cell_sample c JOIN bms.calibration_sample s
					ON s.id=c.calibration_sample_id WHERE s.calibration_event_id=?),
				(SELECT min(id) FROM bms.calibration_sample WHERE calibration_event_id=?),
				(SELECT max(id) FROM bms.calibration_sample WHERE calibration_event_id=?),
				(SELECT min(measurement_time) FROM bms.calibration_sample WHERE calibration_event_id=?),
				(SELECT max(measurement_time) FROM bms.calibration_sample WHERE calibration_event_id=?)
			""")) {
			for (var parameter = 1; parameter <= 8; parameter++) {
				query.setLong(parameter, eventId);
			}
			try (var result = query.executeQuery()) {
				result.next();
				var manifest = new JsonObject();
				manifest.addProperty("transitionCount", result.getLong(1));
				manifest.addProperty("manualEvidenceCount", result.getLong(2));
				manifest.addProperty("sampleCount", result.getLong(3));
				manifest.addProperty("cellSampleCount", result.getLong(4));
				addNullable(manifest, "firstSampleId", result.getObject(5, Long.class));
				addNullable(manifest, "lastSampleId", result.getObject(6, Long.class));
				addNullable(manifest, "firstMeasurementAt", instant(result.getTimestamp(7)));
				addNullable(manifest, "lastMeasurementAt", instant(result.getTimestamp(8)));
				manifest.addProperty("historyMethod", "bms.calibration.history");
				manifest.addProperty("samplesMethod", "bms.calibration.samples");
				manifest.addProperty("auditStorage", "bms.calibration_transition,bms.calibration_manual_evidence,bms.calibration_sample,bms.calibration_cell_sample");
				return manifest;
			}
		}
	}

	private static JsonElement latestEventTelemetryEvidence(Connection connection, long eventId) throws SQLException {
		try (var query = connection.prepareStatement("""
			SELECT to_jsonb(sample_record) FROM (
				SELECT s.*,COALESCE((SELECT jsonb_agg(to_jsonb(c) ORDER BY c.cell_index)
					FROM bms.calibration_cell_sample c WHERE c.calibration_sample_id=s.id),'[]'::jsonb) AS cells
				FROM bms.calibration_sample s WHERE s.calibration_event_id=?
				ORDER BY s.measurement_time DESC,s.id DESC LIMIT 1
			) sample_record
			""")) {
			query.setLong(1, eventId);
			try (var result = query.executeQuery()) {
				return result.next() ? parse(result.getString(1)) : com.google.gson.JsonNull.INSTANCE;
			}
		}
	}

	private static void insertReport(Connection connection, long eventId, UUID actor, JsonObject report)
			throws SQLException {
		var canonical = GSON.toJson(report);
		var hash = sha256(canonical);
		try (var insert = connection.prepareStatement("""
			INSERT INTO bms.calibration_report(calibration_event_id,report_schema_version,report_data,generated_by,content_hash)
			VALUES (?,2,?,?,?)
			""")) {
			insert.setLong(1, eventId);
			insert.setObject(2, jsonb(report));
			insert.setObject(3, actor);
			insert.setString(4, hash);
			insert.executeUpdate();
		}
	}

	private static long insertSample(Connection connection, WorkerEvent expected, SampleWrite write)
			throws SQLException {
		var measurement = write.measurement();
		var reasons = write.evaluation().persistenceReasons();
		// Evaluators list the regular sample first and exceptional evidence later;
		// preserve the strongest reason (cutoff/target/milestone/peak) in the row.
		var reason = reasons.isEmpty() ? CalibrationStageEvaluation.PersistenceReason.PERIODIC_SAMPLE
				: reasons.get(reasons.size() - 1);
		try (var insert = connection.prepareStatement("""
			INSERT INTO bms.calibration_sample
				(calibration_event_id,calibration_stage_id,snapshot_generation,snapshot_sequence,measurement_time,
				 persistence_reason,quality,blocker_reason,raw_current_a,domain_current_a,current_direction,mapping_version,
				 current_measured_at,current_quality,string_voltage_v,midpoint_voltage_v,average_voltage_v,ambient_temperature_c,
				 average_cell_temperature_c,delta_seconds,delta_ah,raw_used_ah,representative_discharge_temperature_c,
				 temperature_factor_kc,corrected_used_ah,
				 soc_pct,dod_pct,float_target_voltage_v,boost_target_voltage_v)
			VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
			ON CONFLICT (calibration_event_id,snapshot_generation,snapshot_sequence) DO NOTHING RETURNING id
			""")) {
			insert.setLong(1, expected.eventId());
			insert.setLong(2, expected.stageId());
			insert.setObject(3, measurement.snapshotGeneration());
			insert.setLong(4, measurement.snapshotSequence());
			insert.setTimestamp(5, Timestamp.from(Instant.ofEpochMilli(measurement.capturedAt())));
			insert.setString(6, reason.name());
			insert.setString(7, write.quality());
			insert.setString(8, write.blockerReason());
			setNullableDouble(insert, 9, measurement.rawCurrentA());
			setNullableDouble(insert, 10, measurement.domainCurrentA());
			insert.setString(11, measurement.currentDirection().name());
			insert.setLong(12, measurement.mappingVersion());
			insert.setTimestamp(13, measurement.currentMeasuredAt() == null ? null
					: Timestamp.from(Instant.ofEpochMilli(measurement.currentMeasuredAt())));
			insert.setString(14, measurement.currentQuality() == null ? null : measurement.currentQuality().name());
			setNullableDouble(insert, 15, measurement.stringVoltageV());
			setNullableDouble(insert, 16, measurement.midpointVoltageV());
			setNullableDouble(insert, 17, measurement.averageVoltageV());
			setNullableDouble(insert, 18, measurement.ambientTemperatureC());
			setNullableDouble(insert, 19, measurement.averageTemperatureC());
			var discharge = write.evaluation().checkpoint() instanceof DischargeStageMonitor.Checkpoint value ? value : null;
			setNullableDouble(insert, 20, intervalSeconds(discharge, measurement.domainCurrentA()));
			setNullableDouble(insert, 21, discharge == null ? null : discharge.lastDeltaAh());
			setNullableDouble(insert, 22, discharge == null ? null : discharge.rawUsedAh());
			setNullableDouble(insert, 23, discharge == null || discharge.endpoint() == null ? null
					: discharge.endpoint().representativeTemperatureC());
			setNullableDouble(insert, 24, discharge == null || discharge.endpoint() == null ? null
					: discharge.endpoint().kcFactor());
			setNullableDouble(insert, 25, discharge == null || discharge.endpoint() == null ? null
					: discharge.endpoint().correctedAh());
			setNullableDouble(insert, 26, measurement.stringSocPct());
			setNullableDouble(insert, 27, dod(write.evaluation().checkpoint()));
			setNullableDouble(insert, 28, target(write.evaluation().checkpoint(), true));
			setNullableDouble(insert, 29, target(write.evaluation().checkpoint(), false));
			try (var result = insert.executeQuery()) {
				return result.next() ? result.getLong(1) : -1;
			}
		}
	}

	private static void insertCells(Connection connection, long sampleId, CalibrationMeasurement measurement)
			throws SQLException {
		try (var insert = connection.prepareStatement("""
			INSERT INTO bms.calibration_cell_sample
				(calibration_sample_id,cell_index,voltage_v,temperature_c,resistance_uohm,soc_pct,soc_method,soh_pct,soh_method,quality,availability_warning)
			VALUES (?,?,?,?,?,?,'VOLTAGE_ESTIMATE',?,'RESISTANCE_ESTIMATE',?,?)
			""")) {
			for (var cell : measurement.cells().values()) {
				insert.setLong(1, sampleId);
				insert.setInt(2, cell.cellId());
				setNullableDouble(insert, 3, cell.voltageV());
				setNullableDouble(insert, 4, cell.temperatureC());
				if (cell.internalResistanceUohm() == null) insert.setNull(5, Types.INTEGER);
				else insert.setInt(5, cell.internalResistanceUohm());
				setNullableDouble(insert, 6, cell.socPct());
				setNullableDouble(insert, 7, cell.sohPct());
				insert.setString(8, cell.availabilityWarning() == null ? "VALID" : "PARTIAL");
				insert.setString(9, cell.availabilityWarning());
				insert.addBatch();
			}
			insert.executeBatch();
		}
	}

	private static EventDetail loadDetail(Connection connection, long eventId, boolean lock) throws SQLException {
		EventSummary event;
		CalibrationEventConfiguration configuration;
		Long referenceId;
		List<String> blockers;
		List<String> missing;
		try (var query = connection.prepareStatement("""
			SELECT id,string_id,event_type,status,current_stage_id,event_version,measurement_revision,
				created_by,created_by_name,created_at,closed_at,baseline_approved_at,baseline_approved_by,
				baseline_approved_by_name,configuration_snapshot,reference_calibration_event_id,blockers,missing_evidence
			FROM bms.calibration_event WHERE id=?
			""" + (lock ? " FOR UPDATE" : ""))) {
			query.setLong(1, eventId);
			try (var result = query.executeQuery()) {
				if (!result.next()) throw new IllegalArgumentException("Calibration event was not found");
				event = summary(result);
				configuration = configuration(result.getString(15));
				referenceId = result.getObject(16, Long.class);
				blockers = strings(parse(result.getString(17)));
				missing = strings(parse(result.getString(18)));
			}
		}
		var stages = new ArrayList<Stage>();
		try (var query = connection.prepareStatement("""
			SELECT s.id,s.calibration_event_id,s.stage_order,s.stage_type,s.state,s.properties,s.result,s.blocker_code,
				s.blocker_detail,s.started_at,s.completed_at,s.completed_by,t.action,t.reason,t.actor_name,t.occurred_at,t.evidence
			FROM bms.calibration_stage s LEFT JOIN LATERAL
			(SELECT terminal.action,terminal.reason,terminal.actor_name,terminal.occurred_at,terminal.evidence
				 FROM bms.calibration_transition terminal
				 WHERE terminal.calibration_stage_id=s.id AND terminal.action IN
				 ('COMPLETE_STAGE','COMPLETE_WITH_GAPS','SKIP_STAGE','FAIL_STAGE','ABORT_EVENT')
				 AND terminal.id>COALESCE((SELECT max(redo.id) FROM bms.calibration_transition redo
				 	JOIN bms.calibration_stage redo_stage ON redo_stage.id=redo.calibration_stage_id
				 	WHERE redo.calibration_event_id=s.calibration_event_id AND redo.action='REDO_STAGE'
				 		AND redo_stage.stage_order<=s.stage_order),0)
				 ORDER BY terminal.occurred_at DESC,terminal.id DESC LIMIT 1) t ON true
			WHERE s.calibration_event_id=? ORDER BY s.stage_order
			""")) {
			query.setLong(1, eventId);
			try (var result = query.executeQuery()) {
				while (result.next()) {
					var evidence = parse(result.getString(17));
					stages.add(new Stage(result.getLong(1), result.getLong(2), result.getInt(3),
							CalibrationStageType.valueOf(result.getString(4)), StageState.valueOf(result.getString(5)),
							parse(result.getString(6)), result.getString(7), result.getString(8), parse(result.getString(9)),
							instant(result.getTimestamp(10)), instant(result.getTimestamp(11)), result.getObject(12, UUID.class),
							result.getString(13), result.getString(14), result.getString(15), instant(result.getTimestamp(16)),
							acknowledgements(evidence)));
				}
			}
		}
		return new EventDetail(event, configuration, referenceId, blockers, missing,
				stages, List.of());
	}

	private static boolean isOpenForRedo(EventStatus status) {
		return status == EventStatus.ACTIVE || status == EventStatus.BLOCKED
				|| status == EventStatus.REVALIDATION_REQUIRED;
	}

	private static void appendTransition(Connection connection, long eventId, long stageId, String fromState,
			String toState, String action, String reason, AuthenticatedPrincipal actor, long version, int order,
			JsonElement evidence) throws SQLException {
		var transitionEvidence = evidence != null && evidence.isJsonObject()
				? evidence.getAsJsonObject().deepCopy() : new JsonObject();
		transitionEvidence.add("telemetry", latestTelemetryEvidence(connection, eventId, stageId));
		try (var insert = connection.prepareStatement("""
			INSERT INTO bms.calibration_transition
				(calibration_event_id,calibration_stage_id,from_state,to_state,action,reason,actor_id,actor_name,
				 evidence,resulting_event_version,transition_order)
			VALUES (?,?,?,?,?,?,?,?,?,?,?)
			""")) {
			insert.setLong(1, eventId);
			insert.setLong(2, stageId);
			insert.setString(3, fromState);
			insert.setString(4, toState);
			insert.setString(5, action);
			insert.setString(6, trimToNull(reason));
			insert.setObject(7, actor.id());
			insert.setString(8, actor.name());
			insert.setObject(9, jsonb(transitionEvidence));
			insert.setLong(10, version);
			insert.setInt(11, order);
			insert.executeUpdate();
		}
	}

	/** Captures the accepted sample as it existed in the same operator transaction. */
	private static JsonElement latestTelemetryEvidence(Connection connection, long eventId, long stageId)
			throws SQLException {
		try (var query = connection.prepareStatement("""
			SELECT to_jsonb(sample_record) FROM (
				SELECT s.*,COALESCE((SELECT jsonb_agg(to_jsonb(c) ORDER BY c.cell_index)
					FROM bms.calibration_cell_sample c WHERE c.calibration_sample_id=s.id),'[]'::jsonb) AS cells
				FROM bms.calibration_sample s
				WHERE s.calibration_event_id=? AND s.calibration_stage_id=?
				ORDER BY s.measurement_time DESC,s.id DESC LIMIT 1
			) sample_record
			""")) {
			query.setLong(1, eventId);
			query.setLong(2, stageId);
			try (var result = query.executeQuery()) {
				return result.next() ? parse(result.getString(1)) : com.google.gson.JsonNull.INSTANCE;
			}
		}
	}

	private static void appendSystemTransition(Connection connection, long eventId, long stageId, String fromState,
			String toState, String action, long version) throws SQLException {
		try (var insert = connection.prepareStatement("""
			INSERT INTO bms.calibration_transition
				(calibration_event_id,calibration_stage_id,from_state,to_state,action,evidence,
				 resulting_event_version,transition_order)
			VALUES (?,?,?,?,?,'{}'::jsonb,?,0)
			""")) {
			insert.setLong(1, eventId);
			insert.setLong(2, stageId);
			insert.setString(3, fromState);
			insert.setString(4, toState);
			insert.setString(5, action);
			insert.setLong(6, version);
			insert.executeUpdate();
		}
	}

	private static Double validateReference(Connection connection, UUID stringId, Long referenceId) throws SQLException {
		if (referenceId == null) return null;
		try (var query = connection.prepareStatement("""
			SELECT s.properties FROM bms.calibration_event e
			JOIN bms.calibration_stage s ON s.calibration_event_id=e.id AND s.stage_type='DISCHARGE'
			WHERE e.id=? AND e.string_id=? AND e.event_type='INITIAL_BASELINE' AND e.status='COMPLETED'
				AND e.baseline_approved_at IS NOT NULL AND e.baseline_approved_by IS NOT NULL
			FOR SHARE OF e,s
			""")) {
			query.setLong(1, referenceId);
			query.setObject(2, stringId);
			try (var result = query.executeQuery()) {
				if (!result.next()) throw new IllegalArgumentException("Reference must be a completed Initial Baseline for this string");
				var endpoint = object(parse(result.getString(1)), "endpoint");
				var correctedAh = endpoint == null ? null : number(endpoint, "correctedAh");
				if (endpoint == null || !"CUTOFF".equals(string(endpoint, "type"))
						|| !"FULL_CUTOFF".equals(string(endpoint, "resultMethod"))
						|| correctedAh == null || correctedAh <= 0) {
					throw new IllegalArgumentException("Reference baseline has no approved full-cutoff capacity result");
				}
				return correctedAh;
			}
		}
	}

	private static EventSummary summary(ResultSet result) throws SQLException {
		return new EventSummary(result.getLong(1), result.getObject(2, UUID.class),
				CalibrationEventType.valueOf(result.getString(3)), EventStatus.valueOf(result.getString(4)),
				result.getObject(5, Long.class), result.getLong(6), result.getLong(7),
				result.getObject(8, UUID.class), result.getString(9), instant(result.getTimestamp(10)),
				instant(result.getTimestamp(11)), instant(result.getTimestamp(12)), result.getObject(13, UUID.class),
				result.getString(14));
	}

	private static Double number(ResultSet result, int column) throws SQLException {
		var value = result.getBigDecimal(column);
		return value == null ? null : value.doubleValue();
	}

	private static int integer(JsonElement parent, String property, int fallback) {
		if (parent == null || !parent.isJsonObject()) return fallback;
		var value = parent.getAsJsonObject().get(property);
		return value == null || value.isJsonNull() || !value.isJsonPrimitive() ? fallback : value.getAsInt();
	}

	private static Stage requireCurrentStage(EventDetail detail, long stageId) {
		if (detail.event().currentStageId() == null || detail.event().currentStageId() != stageId) {
			throw new CalibrationConflictException("Calibration stage changed; reload the event detail");
		}
		return detail.stages().stream().filter(stage -> stage.id() == stageId).findFirst()
				.orElseThrow(() -> new CalibrationConflictException("Current calibration stage is unavailable"));
	}

	private static void updateEventAfterEvidence(Connection connection, long eventId, String evidenceType,
			String evidenceStatus) throws SQLException {
		try (var update = connection.prepareStatement("""
			UPDATE bms.calibration_event SET
				missing_evidence=CASE WHEN ? IN ('PASS','RECORDED') THEN COALESCE(
					(SELECT jsonb_agg(value) FROM jsonb_array_elements_text(missing_evidence) value
					 WHERE value<>?), '[]'::jsonb) ELSE missing_evidence END,
				event_version=event_version+1,updated_at=now() WHERE id=?
			""")) {
			update.setString(1, evidenceStatus);
			update.setString(2, evidenceType);
			update.setLong(3, eventId);
			update.executeUpdate();
		}
	}

	private static List<String> initialMissingEvidence(CalibrationEventType eventType) {
		return switch (eventType) {
		case INITIAL_BASELINE -> List.of("MIDPOINT_VOLTAGE", "RIPPLE_BEFORE_LOAD", "RIPPLE_AFTER_LOAD",
				"CHARGER_OUTPUT_VOLTAGE", "CHARGER_OUTPUT_CURRENT");
		case MONTHLY_INSPECTION -> List.of();
		case SIX_MONTH_INSPECTION -> List.of("MIDPOINT_VOLTAGE", "RIPPLE_BEFORE_LOAD",
				"LINKED_PERIODIC_CAPACITY_RECORD");
		case PERIODIC_DISCHARGE -> List.of();
		};
	}

	private static CalibrationEventConfiguration configuration(String json) {
		return GSON.fromJson(json, CalibrationEventConfiguration.class);
	}

	private static CalibrationEventConfiguration withReference(CalibrationEventConfiguration value,
			Double referenceBaselineAh) {
		if (referenceBaselineAh == null) return value;
		return new CalibrationEventConfiguration(value.eventType(), value.stringKey(), value.cellCount(),
				value.ratedCapacityAh(), referenceBaselineAh, referenceBaselineAh, value.cutoffVoltagePerCell(),
				value.floatVoltagePerCell(), value.boostVoltagePerCell(), value.currentDirection(), value.mappingVersion(),
				value.floatTemperatureCoefficientMvPerCellC(), value.boostTemperatureCoefficientMvPerCellC(),
				value.currentDeadbandA(), value.sampleIntervalSeconds(),
				value.snapshotFreshnessSeconds(), value.dischargeMethod(), value.dischargeEndpointMode(),
				value.targetDodPercent(), value.initialFloatCurrentLimitA(), value.periodicFloatCurrentLimitA(),
				value.floatOvercurrentReferenceA(), value.dischargeVoltageFloorPolicy());
	}

	private static JsonElement stageProperties(CalibrationStageEvaluation<?> evaluation) {
		var value = GSON.toJsonTree(evaluation.checkpoint());
		var result = value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
		result.addProperty("recommendation", evaluation.recommendation().name());
		if (evaluation.checkpoint() instanceof DischargeStageMonitor.Checkpoint checkpoint) {
			result.addProperty("currentDodPercent", checkpoint.dodPercent());
			if (checkpoint.endpoint() != null) {
				var endpoint = checkpoint.endpoint();
				result.addProperty("endpointType", endpoint.type().name());
				addNullable(result, "endpointCellIndex", endpoint.cellId());
				addNullable(result, "endpointVoltageV", endpoint.cellVoltageV());
				result.addProperty("endpointMeasurementTime", Instant.ofEpochMilli(endpoint.measurementTime()).toString());
				addNullable(result, "representativeDischargeTemperatureC", endpoint.representativeTemperatureC());
				addNullable(result, "effectiveKc", endpoint.kcFactor());
				addNullable(result, "correctedUsedAh", endpoint.correctedAh());
				result.addProperty("capacityMethod", endpoint.resultMethod().name());
				addNullable(result, "capacitySohPercent", endpoint.capacitySohPercent());
			}
		} else if (evaluation.checkpoint() instanceof FloatChargeStageMonitor.Checkpoint checkpoint) {
			result.addProperty("testResult", checkpoint.result().name());
		}
		return result;
	}

	private static JsonObject object(JsonElement parent, String key) {
		if (parent == null || !parent.isJsonObject()) return null;
		var child = parent.getAsJsonObject().get(key);
		return child != null && child.isJsonObject() ? child.getAsJsonObject() : null;
	}

	private static String string(JsonObject object, String key) {
		var value = object.get(key);
		return value == null || value.isJsonNull() || !value.isJsonPrimitive() ? null : value.getAsString();
	}

	private static Double number(JsonObject object, String key) {
		var value = object.get(key);
		return value == null || value.isJsonNull() || !value.isJsonPrimitive() ? null : value.getAsDouble();
	}

	private static void addNullable(JsonObject object, String key, Number value) {
		if (value == null) object.add(key, com.google.gson.JsonNull.INSTANCE);
		else object.addProperty(key, value);
	}

	private static void addNullable(JsonObject object, String key, String value) {
		if (value == null) object.add(key, com.google.gson.JsonNull.INSTANCE);
		else object.addProperty(key, value);
	}

	private static void addNullable(JsonObject object, String key, Instant value) {
		addNullable(object, key, value == null ? null : value.toString());
	}

	private static JsonElement parse(String json) {
		return json == null ? new JsonObject() : JsonParser.parseString(json);
	}

	private static List<String> strings(JsonElement value) {
		if (value == null || !value.isJsonArray()) return List.of();
		var result = new ArrayList<String>();
		for (var item : value.getAsJsonArray()) result.add(item.isJsonPrimitive() ? item.getAsString() : item.toString());
		return List.copyOf(result);
	}

	private static List<String> acknowledgements(JsonElement evidence) {
		if (evidence == null || !evidence.isJsonObject()
				|| !evidence.getAsJsonObject().has("acknowledgedEvidence")) return List.of();
		return strings(evidence.getAsJsonObject().get("acknowledgedEvidence"));
	}

	private static PGobject jsonb(JsonElement value) throws SQLException {
		var object = new PGobject();
		object.setType("jsonb");
		object.setValue(GSON.toJson(value == null ? new JsonObject() : value));
		return object;
	}

	private static String sha256(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			throw new IllegalStateException("Unable to hash calibration report", e);
		}
	}

	private static Double dod(Object checkpoint) {
		return checkpoint instanceof DischargeStageMonitor.Checkpoint value ? value.dodPercent() : null;
	}

	private static Double intervalSeconds(DischargeStageMonitor.Checkpoint checkpoint, Double domainCurrentA) {
		if (checkpoint == null || domainCurrentA == null || domainCurrentA <= 0) return null;
		return checkpoint.lastDeltaAh() / domainCurrentA * 3600.0;
	}

	private static Double target(Object checkpoint, boolean floatTarget) {
		CalibrationCalculations.TemperatureTargets targets = null;
		if (checkpoint instanceof ChargeStageMonitor.Checkpoint value) targets = value.targets();
		if (checkpoint instanceof FloatChargeStageMonitor.Checkpoint value) targets = value.targets();
		if (checkpoint instanceof InspectionStageMonitor.Checkpoint value) targets = value.targets();
		if (targets == null) return null;
		return floatTarget ? targets.floatStringVoltageV() : targets.boostStringVoltageV();
	}

	private static Instant instant(Timestamp value) {
		return value == null ? null : value.toInstant();
	}

	private static Long timestampMillis(Timestamp value) {
		return value == null ? null : value.toInstant().toEpochMilli();
	}

	private static String requireText(String value, String name) {
		var normalized = trimToNull(value);
		if (normalized == null) throw new IllegalArgumentException(name + " is required");
		return normalized;
	}

	private static String trimToNull(String value) {
		if (value == null || value.isBlank()) return null;
		return value.trim();
	}

	private static void setNullableLong(java.sql.PreparedStatement statement, int index, Long value)
			throws SQLException {
		if (value == null) statement.setNull(index, Types.BIGINT);
		else statement.setLong(index, value);
	}

	private static void setNullableDouble(java.sql.PreparedStatement statement, int index, Double value)
			throws SQLException {
		if (value == null) statement.setNull(index, Types.NUMERIC);
		else statement.setDouble(index, value);
	}

	private static <T> T transaction(Connection connection, SqlWork<T> work) throws SQLException {
		connection.setAutoCommit(false);
		try {
			var result = work.run(connection);
			connection.commit();
			return result;
		} catch (SQLException | RuntimeException e) {
			try {
				connection.rollback();
			} catch (SQLException rollback) {
				e.addSuppressed(rollback);
			}
			throw e;
		}
	}

	@FunctionalInterface
	private interface SqlWork<T> {
		T run(Connection connection) throws SQLException;
	}
}
