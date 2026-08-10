package org.openmuc.framework.lib.rest1.sql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.openmuc.framework.lib.rest1.domain.model.DischargeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DischargeEventRepoImpl {
    private static final Logger logger = LoggerFactory.getLogger(DischargeEventRepoImpl.class);

    private static final String BASE_SELECT = "SELECT id, str_id, event_type, baseline_event_id, current, used_ah, "
            + "baseline_used_ah, baseline_reference_ah, nominal_capacity_ah, baseline_capacity_source, "
            + "computed_soh, vcutoff_soc_pct, endpoint_reached, started_full, active_baseline, "
            + "automatic_mode, automatic_start_current_a, sample_interval_seconds, time_scale_factor, status, "
            + "failure_reason, start_time, end_time, created_at, updated_at FROM discharge_event ";

    public DischargeEventRepoImpl() {
        ensureTable();
    }

    private Connection getConnection() throws SQLException {
        return SqlLoggerConfig.getConnection();
    }

    private void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS discharge_event ("
                + "id BIGSERIAL PRIMARY KEY, "
                + "str_id VARCHAR(64) NOT NULL, "
                + "event_type VARCHAR(32) NOT NULL, "
                + "baseline_event_id BIGINT NULL, "
                + "current DOUBLE PRECISION NULL, "
                + "used_ah DOUBLE PRECISION NULL, "
                + "baseline_used_ah DOUBLE PRECISION NULL, "
                + "baseline_reference_ah DOUBLE PRECISION NULL, "
                + "nominal_capacity_ah DOUBLE PRECISION NULL, "
                + "baseline_capacity_source VARCHAR(32) NOT NULL DEFAULT 'MEASURED_AH', "
                + "computed_soh DOUBLE PRECISION NULL, "
                + "vcutoff_soc_pct DOUBLE PRECISION NULL, "
                + "endpoint_reached BOOLEAN NOT NULL DEFAULT FALSE, "
                + "started_full BOOLEAN NOT NULL DEFAULT TRUE, "
                + "active_baseline BOOLEAN NOT NULL DEFAULT FALSE, "
                + "automatic_mode BOOLEAN NOT NULL DEFAULT FALSE, "
                + "automatic_start_current_a DOUBLE PRECISION NULL, "
                + "sample_interval_seconds INTEGER NOT NULL DEFAULT 60, "
                + "time_scale_factor DOUBLE PRECISION NOT NULL DEFAULT 1.0, "
                + "status VARCHAR(24) NOT NULL, "
                + "failure_reason TEXT NULL, "
                + "start_time TIMESTAMP NOT NULL, "
                + "end_time TIMESTAMP NULL, "
                + "created_at TIMESTAMP NOT NULL DEFAULT now(), "
                + "updated_at TIMESTAMP NOT NULL DEFAULT now())";
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.execute(sql);
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS automatic_mode BOOLEAN NOT NULL DEFAULT FALSE");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS automatic_start_current_a DOUBLE PRECISION NULL");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS sample_interval_seconds INTEGER NOT NULL DEFAULT 60");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS time_scale_factor DOUBLE PRECISION NOT NULL DEFAULT 1.0");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS failure_reason TEXT NULL");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS baseline_reference_ah DOUBLE PRECISION NULL");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS nominal_capacity_ah DOUBLE PRECISION NULL");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS baseline_capacity_source VARCHAR(32) NOT NULL DEFAULT 'MEASURED_AH'");
            st.execute("ALTER TABLE discharge_event ADD COLUMN IF NOT EXISTS active_baseline BOOLEAN NOT NULL DEFAULT FALSE");
            st.execute("CREATE INDEX IF NOT EXISTS idx_discharge_event_str_status ON discharge_event(str_id, status)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_discharge_event_str_active_baseline ON discharge_event(str_id, active_baseline)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_discharge_event_start ON discharge_event(start_time)");
        } catch (SQLException e) {
            logger.warn("Could not initialize discharge_event table: {}", e.toString());
        }
    }

    public void save(DischargeEvent e) {
        if (e == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        if (e.getCreatedAt() == null) {
            e.setCreatedAt(now);
        }
        e.setUpdatedAt(now);

        if (e.getId() == null || e.getId() == 0) {
            insert(e);
        }
        else {
            update(e);
        }
    }

    private void insert(DischargeEvent e) {
        String sql = "INSERT INTO discharge_event (str_id, event_type, baseline_event_id, current, used_ah, "
                + "baseline_used_ah, baseline_reference_ah, nominal_capacity_ah, baseline_capacity_source, "
                + "computed_soh, vcutoff_soc_pct, endpoint_reached, started_full, active_baseline, "
                + "automatic_mode, automatic_start_current_a, sample_interval_seconds, time_scale_factor, status, failure_reason, start_time, end_time, "
                + "created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection();
                PreparedStatement ps = con.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            setFields(ps, e, false);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    e.setId(keys.getLong(1));
                }
            }
        } catch (SQLException ex) {
            throw new RuntimeException(ex);
        }
    }

    private void update(DischargeEvent e) {
        String sql = "UPDATE discharge_event SET str_id = ?, event_type = ?, baseline_event_id = ?, current = ?, "
                + "used_ah = ?, baseline_used_ah = ?, baseline_reference_ah = ?, nominal_capacity_ah = ?, "
                + "baseline_capacity_source = ?, computed_soh = ?, vcutoff_soc_pct = ?, "
                + "endpoint_reached = ?, started_full = ?, active_baseline = ?, automatic_mode = ?, automatic_start_current_a = ?, "
                + "sample_interval_seconds = ?, time_scale_factor = ?, status = ?, failure_reason = ?, "
                + "start_time = ?, end_time = ?, created_at = ?, updated_at = ? WHERE id = ?";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            int idx = setFields(ps, e, true);
            ps.setLong(idx, e.getId());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new RuntimeException(ex);
        }
    }

    private int setFields(PreparedStatement ps, DischargeEvent e, boolean includeId) throws SQLException {
        int idx = 1;
        ps.setString(idx++, e.getStrId());
        ps.setString(idx++, e.getEventType());
        setLong(ps, idx++, e.getBaselineEventId());
        setDouble(ps, idx++, e.getCurrent());
        setDouble(ps, idx++, e.getUsedAh());
        setDouble(ps, idx++, e.getBaselineUsedAh());
        setDouble(ps, idx++, e.getBaselineReferenceAh());
        setDouble(ps, idx++, e.getNominalCapacityAh());
        ps.setString(idx++, e.getBaselineCapacitySource() == null ? "MEASURED_AH" : e.getBaselineCapacitySource());
        setDouble(ps, idx++, e.getComputedSoh());
        setDouble(ps, idx++, e.getVcutoffSocPct());
        ps.setBoolean(idx++, Boolean.TRUE.equals(e.getEndpointReached()));
        ps.setBoolean(idx++, e.getStartedFull() == null || Boolean.TRUE.equals(e.getStartedFull()));
        ps.setBoolean(idx++, Boolean.TRUE.equals(e.getActiveBaseline()));
        ps.setBoolean(idx++, Boolean.TRUE.equals(e.getAutomaticMode()));
        setDouble(ps, idx++, e.getAutomaticStartCurrentA());
        ps.setInt(idx++, e.getSampleIntervalSeconds() == null ? 60 : e.getSampleIntervalSeconds());
        ps.setDouble(idx++, e.getTimeScaleFactor() == null ? 1.0 : e.getTimeScaleFactor());
        ps.setString(idx++, e.getStatus());
        ps.setString(idx++, e.getFailureReason());
        ps.setTimestamp(idx++, Timestamp.valueOf(e.getStartTime()));
        ps.setTimestamp(idx++, e.getEndTime() == null ? null : Timestamp.valueOf(e.getEndTime()));
        ps.setTimestamp(idx++, Timestamp.valueOf(e.getCreatedAt()));
        ps.setTimestamp(idx++, Timestamp.valueOf(e.getUpdatedAt()));
        return idx;
    }

    public DischargeEvent findById(Long id) {
        if (id == null) {
            return null;
        }
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(BASE_SELECT + "WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<DischargeEvent> findAll() {
        normalizeStoppedEvents();
        List<DischargeEvent> list = new ArrayList<>();
        try (Connection con = getConnection();
                PreparedStatement ps = con.prepareStatement(BASE_SELECT + "ORDER BY start_time DESC, id DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return list;
    }

    private void normalizeStoppedEvents() {
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("UPDATE discharge_event SET status = 'PENDING', end_time = NULL, updated_at = now() "
                    + "WHERE status = 'STOPPED' AND automatic_mode = TRUE AND COALESCE(used_ah, 0) = 0 "
                    + "AND endpoint_reached = FALSE");
            st.executeUpdate("UPDATE discharge_event SET status = 'SUCCESS', updated_at = now() "
                    + "WHERE status = 'STOPPED' AND endpoint_reached = TRUE AND COALESCE(used_ah, 0) > 0");
            st.executeUpdate("UPDATE discharge_event SET status = 'FAILED', updated_at = now() "
                    + "WHERE status = 'STOPPED' AND COALESCE(used_ah, 0) > 0");
            st.executeUpdate("UPDATE discharge_event target SET active_baseline = TRUE, updated_at = now() "
                    + "FROM (SELECT DISTINCT ON (str_id) id, str_id FROM discharge_event candidate "
                    + "WHERE event_type = 'BASELINE_CALIBRATION' AND status = 'SUCCESS' AND endpoint_reached = TRUE "
                    + "AND NOT EXISTS (SELECT 1 FROM discharge_event soh "
                    + "WHERE soh.str_id = candidate.str_id AND soh.event_type = 'SOH_CHECK' "
                    + "AND soh.status = 'SUCCESS') "
                    + "AND NOT EXISTS (SELECT 1 FROM discharge_event active "
                    + "WHERE active.str_id = candidate.str_id AND active.event_type = 'BASELINE_CALIBRATION' "
                    + "AND active.status = 'SUCCESS' AND active.endpoint_reached = TRUE AND active.active_baseline = TRUE) "
                    + "ORDER BY str_id, end_time DESC NULLS LAST, id DESC) latest WHERE target.id = latest.id");
        } catch (SQLException e) {
            logger.warn("Could not normalize stopped discharge events: {}", e.toString());
        }
    }

    public List<DischargeEvent> findPendingBefore(LocalDateTime now) {
        List<DischargeEvent> list = new ArrayList<>();
        String sql = BASE_SELECT + "WHERE start_time <= ? AND status = 'PENDING' ORDER BY start_time ASC";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(now));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return list;
    }

    public DischargeEvent findRunningOrPendingByStrId(String strId) {
        String sql = BASE_SELECT + "WHERE str_id = ? AND status IN ('PENDING', 'RUNNING') ORDER BY start_time ASC LIMIT 1";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public DischargeEvent findLatestBaseline(String strId) {
        String sql = BASE_SELECT + "WHERE str_id = ? AND event_type = 'BASELINE_CALIBRATION' "
                + "AND status = 'SUCCESS' AND endpoint_reached = TRUE ORDER BY end_time DESC NULLS LAST, id DESC LIMIT 1";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public DischargeEvent findActiveBaseline(String strId) {
        String sql = BASE_SELECT + "WHERE str_id = ? AND event_type = 'BASELINE_CALIBRATION' "
                + "AND status = 'SUCCESS' AND endpoint_reached = TRUE AND active_baseline = TRUE "
                + "ORDER BY end_time DESC NULLS LAST, id DESC LIMIT 1";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean hasActiveBaseline(String strId) {
        String sql = "SELECT 1 FROM discharge_event WHERE str_id = ? AND event_type = 'BASELINE_CALIBRATION' "
                + "AND status = 'SUCCESS' AND endpoint_reached = TRUE AND active_baseline = TRUE LIMIT 1";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean hasDependentEvents(Long eventId) {
        if (eventId == null) {
            return false;
        }
        String sql = "SELECT 1 FROM discharge_event WHERE baseline_event_id = ? LIMIT 1";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, eventId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean hasSuccessfulSohCheckEvents(String strId) {
        String sql = "SELECT 1 FROM discharge_event WHERE str_id = ? "
                + "AND event_type = 'SOH_CHECK' AND status = 'SUCCESS' LIMIT 1";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void deleteById(Long eventId) {
        if (eventId == null) {
            return;
        }
        try (Connection con = getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement deleteCurve = con.prepareStatement(
                    "DELETE FROM soc_voltage_curve WHERE source_event_id = ?");
                    PreparedStatement deleteSamples = con.prepareStatement(
                            "DELETE FROM discharge_sample WHERE event_id = ?");
                    PreparedStatement deleteEvent = con.prepareStatement(
                            "DELETE FROM discharge_event WHERE id = ?")) {
                deleteCurve.setLong(1, eventId);
                deleteCurve.executeUpdate();
                deleteSamples.setLong(1, eventId);
                deleteSamples.executeUpdate();
                deleteEvent.setLong(1, eventId);
                int deleted = deleteEvent.executeUpdate();
                if (deleted == 0) {
                    throw new SQLException("Discharge event not found with id: " + eventId);
                }
                con.commit();
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void activateBaseline(String strId, Long eventId) {
        try (Connection con = getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement verify = con.prepareStatement(
                    "SELECT 1 FROM discharge_event WHERE id = ? AND str_id = ? AND event_type = 'BASELINE_CALIBRATION' "
                            + "AND status = 'SUCCESS' AND endpoint_reached = TRUE");
                    PreparedStatement lockCheck = con.prepareStatement(
                            "SELECT 1 FROM discharge_event WHERE str_id = ? "
                                    + "AND event_type = 'SOH_CHECK' AND status = 'SUCCESS' LIMIT 1");
                    PreparedStatement off = con.prepareStatement(
                            "UPDATE discharge_event SET active_baseline = FALSE, updated_at = now() WHERE str_id = ? AND event_type = 'BASELINE_CALIBRATION'");
                    PreparedStatement on = con.prepareStatement(
                            "UPDATE discharge_event SET active_baseline = TRUE, updated_at = now() WHERE id = ?")) {
                verify.setLong(1, eventId);
                verify.setString(2, strId);
                try (ResultSet rs = verify.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("Event " + eventId + " is not a successful baseline for " + strId);
                    }
                }
                lockCheck.setString(1, strId);
                try (ResultSet rs = lockCheck.executeQuery()) {
                    if (rs.next()) {
                        throw new SQLException("Baseline is locked because a successful SoH check event already exists for " + strId);
                    }
                }
                off.setString(1, strId);
                off.executeUpdate();
                on.setLong(1, eventId);
                on.executeUpdate();
                con.commit();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private DischargeEvent mapRow(ResultSet rs) throws SQLException {
        DischargeEvent e = new DischargeEvent();
        e.setId(rs.getLong("id"));
        e.setStrId(rs.getString("str_id"));
        e.setEventType(rs.getString("event_type"));
        long baselineId = rs.getLong("baseline_event_id");
        e.setBaselineEventId(rs.wasNull() ? null : baselineId);
        e.setCurrent(getNullableDouble(rs, "current"));
        e.setUsedAh(getNullableDouble(rs, "used_ah"));
        e.setBaselineUsedAh(getNullableDouble(rs, "baseline_used_ah"));
        e.setBaselineReferenceAh(getNullableDouble(rs, "baseline_reference_ah"));
        e.setNominalCapacityAh(getNullableDouble(rs, "nominal_capacity_ah"));
        e.setBaselineCapacitySource(rs.getString("baseline_capacity_source"));
        e.setComputedSoh(getNullableDouble(rs, "computed_soh"));
        e.setVcutoffSocPct(getNullableDouble(rs, "vcutoff_soc_pct"));
        e.setEndpointReached(rs.getBoolean("endpoint_reached"));
        e.setStartedFull(rs.getBoolean("started_full"));
        e.setActiveBaseline(rs.getBoolean("active_baseline"));
        e.setAutomaticMode(rs.getBoolean("automatic_mode"));
        e.setAutomaticStartCurrentA(getNullableDouble(rs, "automatic_start_current_a"));
        e.setSampleIntervalSeconds(rs.getInt("sample_interval_seconds"));
        e.setTimeScaleFactor(getNullableDouble(rs, "time_scale_factor"));
        e.setStatus(rs.getString("status"));
        e.setFailureReason(rs.getString("failure_reason"));
        e.setStartTime(toLocal(rs.getTimestamp("start_time")));
        e.setEndTime(toLocal(rs.getTimestamp("end_time")));
        e.setCreatedAt(toLocal(rs.getTimestamp("created_at")));
        e.setUpdatedAt(toLocal(rs.getTimestamp("updated_at")));
        return e;
    }

    private static LocalDateTime toLocal(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    private static Double getNullableDouble(ResultSet rs, String column) throws SQLException {
        double value = rs.getDouble(column);
        return rs.wasNull() ? null : value;
    }

    private static void setDouble(PreparedStatement ps, int idx, Double value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.DOUBLE);
        }
        else {
            ps.setDouble(idx, value);
        }
    }

    private static void setLong(PreparedStatement ps, int idx, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(idx, Types.BIGINT);
        }
        else {
            ps.setLong(idx, value);
        }
    }
}
