package org.openmuc.framework.lib.rest1.sql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.openmuc.framework.lib.rest1.domain.model.DischargeSample;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DischargeSampleRepoImpl {
    private static final Logger logger = LoggerFactory.getLogger(DischargeSampleRepoImpl.class);

    public DischargeSampleRepoImpl() {
        ensureTable();
    }

    private Connection getConnection() throws SQLException {
        return SqlLoggerConfig.getConnection();
    }

    private void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS discharge_sample ("
                + "id BIGSERIAL PRIMARY KEY, "
                + "event_id BIGINT NOT NULL, "
                + "str_id VARCHAR(64) NOT NULL, "
                + "sample_time TIMESTAMP NOT NULL, "
                + "avg_voltage_v DOUBLE PRECISION NULL, "
                + "current_a DOUBLE PRECISION NULL, "
                + "delta_seconds DOUBLE PRECISION NULL, "
                + "used_ah DOUBLE PRECISION NULL, "
                + "temperature_c DOUBLE PRECISION NULL)";
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.execute(sql);
            st.execute("CREATE INDEX IF NOT EXISTS idx_discharge_sample_event_time ON discharge_sample(event_id, sample_time)");
        } catch (SQLException e) {
            logger.warn("Could not initialize discharge_sample table: {}", e.toString());
        }
    }

    public void save(DischargeSample sample) {
        String sql = "INSERT INTO discharge_sample (event_id, str_id, sample_time, avg_voltage_v, current_a, "
                + "delta_seconds, used_ah, temperature_c) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, sample.getEventId());
            ps.setString(2, sample.getStrId());
            ps.setTimestamp(3, Timestamp.valueOf(sample.getSampleTime()));
            setDouble(ps, 4, sample.getAvgVoltageV());
            setDouble(ps, 5, sample.getCurrentA());
            setDouble(ps, 6, sample.getDeltaSeconds());
            setDouble(ps, 7, sample.getUsedAh());
            setDouble(ps, 8, sample.getTemperatureC());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<DischargeSample> findByEventId(Long eventId) {
        List<DischargeSample> list = new ArrayList<>();
        if (eventId == null) {
            return list;
        }
        String sql = "SELECT id, event_id, str_id, sample_time, avg_voltage_v, current_a, delta_seconds, used_ah, "
                + "temperature_c FROM discharge_sample WHERE event_id = ? ORDER BY sample_time ASC";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, eventId);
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

    private DischargeSample mapRow(ResultSet rs) throws SQLException {
        DischargeSample s = new DischargeSample();
        s.setId(rs.getLong("id"));
        s.setEventId(rs.getLong("event_id"));
        s.setStrId(rs.getString("str_id"));
        s.setSampleTime(rs.getTimestamp("sample_time").toLocalDateTime());
        s.setAvgVoltageV(getNullableDouble(rs, "avg_voltage_v"));
        s.setCurrentA(getNullableDouble(rs, "current_a"));
        s.setDeltaSeconds(getNullableDouble(rs, "delta_seconds"));
        s.setUsedAh(getNullableDouble(rs, "used_ah"));
        s.setTemperatureC(getNullableDouble(rs, "temperature_c"));
        return s;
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
}
