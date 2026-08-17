package org.openmuc.framework.lib.rest1.sql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.openmuc.framework.lib.rest1.domain.model.SocVoltageCurvePoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SocVoltageCurveRepoImpl {
    private static final Logger logger = LoggerFactory.getLogger(SocVoltageCurveRepoImpl.class);

    public SocVoltageCurveRepoImpl() {
        ensureTable();
    }

    private Connection getConnection() throws SQLException {
        return SqlLoggerConfig.getConnection();
    }

    private void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS soc_voltage_curve ("
                + "id BIGSERIAL PRIMARY KEY, "
                + "str_id VARCHAR(64) NOT NULL, "
                + "source_event_id BIGINT NOT NULL, "
                + "soc_pct DOUBLE PRECISION NOT NULL, "
                + "voltage_v DOUBLE PRECISION NOT NULL, "
                + "sample_count INTEGER NOT NULL, "
                + "active BOOLEAN NOT NULL DEFAULT FALSE, "
                + "created_at TIMESTAMP NOT NULL DEFAULT now())";
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.execute(sql);
            st.execute("CREATE INDEX IF NOT EXISTS idx_soc_voltage_curve_str_active ON soc_voltage_curve(str_id, active)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_soc_voltage_curve_event ON soc_voltage_curve(source_event_id)");
        } catch (SQLException e) {
            logger.warn("Could not initialize soc_voltage_curve table: {}", e.toString());
        }
    }

    public void insertCurve(String strId, Long sourceEventId, List<SocVoltageCurvePoint> points, boolean active) {
        if (points == null || points.isEmpty()) {
            return;
        }
        String sql = "INSERT INTO soc_voltage_curve (str_id, source_event_id, soc_pct, voltage_v, sample_count, active, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            con.setAutoCommit(false);
            for (SocVoltageCurvePoint point : points) {
                ps.setString(1, strId);
                ps.setLong(2, sourceEventId);
                ps.setDouble(3, point.getSocPct());
                ps.setDouble(4, point.getVoltageV());
                ps.setInt(5, point.getSampleCount());
                ps.setBoolean(6, active);
                ps.setTimestamp(7, Timestamp.valueOf(now));
                ps.addBatch();
            }
            ps.executeBatch();
            con.commit();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<SocVoltageCurvePoint> findByStrId(String strId) {
        return find(strId, null);
    }

    public List<SocVoltageCurvePoint> findActiveByStrId(String strId) {
        return find(strId, Boolean.TRUE);
    }

    private List<SocVoltageCurvePoint> find(String strId, Boolean active) {
        List<SocVoltageCurvePoint> list = new ArrayList<>();
        String sql = "SELECT id, str_id, source_event_id, soc_pct, voltage_v, sample_count, active, created_at "
                + "FROM soc_voltage_curve WHERE str_id = ?"
                + (active == null ? "" : " AND active = ?")
                + " ORDER BY source_event_id DESC, soc_pct DESC";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            if (active != null) {
                ps.setBoolean(2, active);
            }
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

    public boolean hasAnyCurve(String strId) {
        String sql = "SELECT 1 FROM soc_voltage_curve WHERE str_id = ? LIMIT 1";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void promote(String strId, Long sourceEventId) {
        try (Connection con = getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement off = con.prepareStatement("UPDATE soc_voltage_curve SET active = FALSE WHERE str_id = ?");
                    PreparedStatement on = con.prepareStatement(
                            "UPDATE soc_voltage_curve SET active = TRUE WHERE str_id = ? AND source_event_id = ?")) {
                off.setString(1, strId);
                off.executeUpdate();
                on.setString(1, strId);
                on.setLong(2, sourceEventId);
                int updated = on.executeUpdate();
                if (updated == 0) {
                    throw new SQLException("No curve found for event " + sourceEventId + " on " + strId);
                }
                con.commit();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void enforceRetention(String strId, int maxCurves) {
        String sql = "SELECT source_event_id, MIN(created_at) AS created_at, BOOL_OR(active) AS active "
                + "FROM soc_voltage_curve WHERE str_id = ? GROUP BY source_event_id ORDER BY created_at ASC";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, strId);
            List<Long> inactiveOldest = new ArrayList<>();
            int total = 0;
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    total++;
                    if (!rs.getBoolean("active")) {
                        inactiveOldest.add(rs.getLong("source_event_id"));
                    }
                }
            }
            int deleteCount = total - maxCurves;
            for (int i = 0; i < deleteCount && i < inactiveOldest.size(); i++) {
                deleteCurve(strId, inactiveOldest.get(i));
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private void deleteCurve(String strId, Long sourceEventId) throws SQLException {
        try (Connection con = getConnection();
                PreparedStatement ps = con.prepareStatement(
                        "DELETE FROM soc_voltage_curve WHERE str_id = ? AND source_event_id = ? AND active = FALSE")) {
            ps.setString(1, strId);
            ps.setLong(2, sourceEventId);
            ps.executeUpdate();
        }
    }

    private SocVoltageCurvePoint mapRow(ResultSet rs) throws SQLException {
        SocVoltageCurvePoint p = new SocVoltageCurvePoint();
        p.setId(rs.getLong("id"));
        p.setStrId(rs.getString("str_id"));
        p.setSourceEventId(rs.getLong("source_event_id"));
        p.setSocPct(rs.getDouble("soc_pct"));
        p.setVoltageV(rs.getDouble("voltage_v"));
        p.setSampleCount(rs.getInt("sample_count"));
        p.setActive(rs.getBoolean("active"));
        Timestamp created = rs.getTimestamp("created_at");
        p.setCreatedAt(created == null ? null : created.toLocalDateTime());
        return p;
    }
}
