package org.openmuc.framework.lib.rest1.sql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.openmuc.framework.lib.rest1.domain.model.DischargeCalibrationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DischargeCalibrationConfigRepoImpl {
    private static final Logger logger = LoggerFactory.getLogger(DischargeCalibrationConfigRepoImpl.class);
    private static final long DEFAULT_ID = 1L;

    public DischargeCalibrationConfigRepoImpl() {
        ensureTable();
    }

    private Connection getConnection() throws SQLException {
        return SqlLoggerConfig.getConnection();
    }

    private void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS discharge_calibration_config ("
                + "id BIGINT PRIMARY KEY, "
                + "discharge_current_direction VARCHAR(16) NOT NULL DEFAULT 'NEGATIVE', "
                + "automatic_mode BOOLEAN NOT NULL DEFAULT TRUE, "
                + "automatic_start_current_a DOUBLE PRECISION NOT NULL DEFAULT 6.0, "
                + "automatic_stop_current_a DOUBLE PRECISION NOT NULL DEFAULT 0.0, "
                + "sample_interval_seconds INTEGER NOT NULL DEFAULT 60, "
                + "time_scale_factor DOUBLE PRECISION NOT NULL DEFAULT 1.0, "
                + "invalid_sample_limit INTEGER NOT NULL DEFAULT 5, "
                + "rising_voltage_sample_limit INTEGER NOT NULL DEFAULT 5, "
                + "updated_at TIMESTAMP NOT NULL DEFAULT now())";
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.execute(sql);
            st.execute("ALTER TABLE discharge_calibration_config ADD COLUMN IF NOT EXISTS automatic_mode BOOLEAN NOT NULL DEFAULT TRUE");
            st.execute("ALTER TABLE discharge_calibration_config ADD COLUMN IF NOT EXISTS sample_interval_seconds INTEGER NOT NULL DEFAULT 60");
            st.execute("ALTER TABLE discharge_calibration_config ADD COLUMN IF NOT EXISTS time_scale_factor DOUBLE PRECISION NOT NULL DEFAULT 1.0");
            st.execute("ALTER TABLE discharge_calibration_config ADD COLUMN IF NOT EXISTS invalid_sample_limit INTEGER NOT NULL DEFAULT 5");
            st.execute("ALTER TABLE discharge_calibration_config ADD COLUMN IF NOT EXISTS rising_voltage_sample_limit INTEGER NOT NULL DEFAULT 5");
            st.execute("INSERT INTO discharge_calibration_config "
                    + "(id, discharge_current_direction, automatic_mode, automatic_start_current_a, automatic_stop_current_a, "
                    + "sample_interval_seconds, time_scale_factor, invalid_sample_limit, rising_voltage_sample_limit) "
                    + "VALUES (1, 'NEGATIVE', TRUE, 6.0, 0.0, 60, 1.0, 5, 5) ON CONFLICT (id) DO NOTHING");
        } catch (SQLException e) {
            logger.warn("Could not initialize discharge_calibration_config table: {}", e.toString());
        }
    }

    public DischargeCalibrationConfig find() {
        String sql = "SELECT id, discharge_current_direction, automatic_mode, automatic_start_current_a, automatic_stop_current_a, "
                + "sample_interval_seconds, time_scale_factor, invalid_sample_limit, rising_voltage_sample_limit, "
                + "updated_at FROM discharge_calibration_config WHERE id = ?";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, DEFAULT_ID);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : DischargeCalibrationConfig.defaults();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void save(DischargeCalibrationConfig config) {
        DischargeCalibrationConfig normalized = normalize(config);
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        normalized.setUpdatedAt(now);

        String sql = "INSERT INTO discharge_calibration_config "
                + "(id, discharge_current_direction, automatic_mode, automatic_start_current_a, automatic_stop_current_a, "
                + "sample_interval_seconds, time_scale_factor, invalid_sample_limit, rising_voltage_sample_limit, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO UPDATE SET "
                + "discharge_current_direction = EXCLUDED.discharge_current_direction, "
                + "automatic_mode = EXCLUDED.automatic_mode, "
                + "automatic_start_current_a = EXCLUDED.automatic_start_current_a, "
                + "automatic_stop_current_a = EXCLUDED.automatic_stop_current_a, "
                + "sample_interval_seconds = EXCLUDED.sample_interval_seconds, "
                + "time_scale_factor = EXCLUDED.time_scale_factor, "
                + "invalid_sample_limit = EXCLUDED.invalid_sample_limit, "
                + "rising_voltage_sample_limit = EXCLUDED.rising_voltage_sample_limit, "
                + "updated_at = EXCLUDED.updated_at";
        try (Connection con = getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, DEFAULT_ID);
            ps.setString(2, normalized.getDischargeCurrentDirection());
            ps.setBoolean(3, Boolean.TRUE.equals(normalized.getAutomaticMode()));
            ps.setDouble(4, normalized.getAutomaticStartCurrentA());
            ps.setDouble(5, normalized.getAutomaticStopCurrentA());
            ps.setInt(6, normalized.getSampleIntervalSeconds());
            ps.setDouble(7, normalized.getTimeScaleFactor());
            ps.setInt(8, normalized.getInvalidSampleLimit());
            ps.setInt(9, normalized.getRisingVoltageSampleLimit());
            ps.setTimestamp(10, Timestamp.valueOf(normalized.getUpdatedAt()));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    private DischargeCalibrationConfig mapRow(ResultSet rs) throws SQLException {
        DischargeCalibrationConfig config = new DischargeCalibrationConfig();
        config.setId(rs.getLong("id"));
        config.setDischargeCurrentDirection(rs.getString("discharge_current_direction"));
        config.setAutomaticMode(rs.getBoolean("automatic_mode"));
        config.setAutomaticStartCurrentA(rs.getDouble("automatic_start_current_a"));
        config.setAutomaticStopCurrentA(rs.getDouble("automatic_stop_current_a"));
        config.setSampleIntervalSeconds(rs.getInt("sample_interval_seconds"));
        config.setTimeScaleFactor(rs.getDouble("time_scale_factor"));
        config.setInvalidSampleLimit(rs.getInt("invalid_sample_limit"));
        config.setRisingVoltageSampleLimit(rs.getInt("rising_voltage_sample_limit"));
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        config.setUpdatedAt(updatedAt == null ? null : updatedAt.toLocalDateTime());
        return normalize(config);
    }

    private DischargeCalibrationConfig normalize(DischargeCalibrationConfig config) {
        DischargeCalibrationConfig defaults = DischargeCalibrationConfig.defaults();
        if (config == null) {
            return defaults;
        }
        config.setId(DEFAULT_ID);
        String direction = config.getDischargeCurrentDirection();
        if (!DischargeCalibrationConfig.DIRECTION_POSITIVE.equals(direction)) {
            config.setDischargeCurrentDirection(DischargeCalibrationConfig.DIRECTION_NEGATIVE);
        }
        if (config.getAutomaticMode() == null) {
            config.setAutomaticMode(defaults.getAutomaticMode());
        }
        if (config.getAutomaticStartCurrentA() == null || config.getAutomaticStartCurrentA() < 0) {
            config.setAutomaticStartCurrentA(defaults.getAutomaticStartCurrentA());
        }
        if (config.getAutomaticStopCurrentA() == null || config.getAutomaticStopCurrentA() < 0) {
            config.setAutomaticStopCurrentA(defaults.getAutomaticStopCurrentA());
        }
        if (config.getSampleIntervalSeconds() == null || config.getSampleIntervalSeconds() < 1) {
            config.setSampleIntervalSeconds(defaults.getSampleIntervalSeconds());
        }
        if (config.getTimeScaleFactor() == null || config.getTimeScaleFactor() <= 0) {
            config.setTimeScaleFactor(defaults.getTimeScaleFactor());
        }
        if (config.getInvalidSampleLimit() == null || config.getInvalidSampleLimit() < 0) {
            config.setInvalidSampleLimit(defaults.getInvalidSampleLimit());
        }
        if (config.getRisingVoltageSampleLimit() == null || config.getRisingVoltageSampleLimit() < 1) {
            config.setRisingVoltageSampleLimit(defaults.getRisingVoltageSampleLimit());
        }
        return config;
    }
}
