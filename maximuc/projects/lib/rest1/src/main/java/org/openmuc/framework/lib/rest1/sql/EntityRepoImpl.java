package org.openmuc.framework.lib.rest1.sql;

import java.sql.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.openmuc.framework.lib.rest1.domain.model.LatestValue;

import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;

import java.util.ArrayList;
import java.util.List;

public class EntityRepoImpl {
    private static final Logger logger = LoggerFactory.getLogger(EntityRepoImpl.class);

    // private static final String GETTING_VALUES_SQL =
    // "SELECT v.\"VALUE\" AS value\n " +
    // "FROM ? v\n" +
    // "WHERE 1=1\n" +
    // "ORDER BY time DESC\n" +
    // "LIMIT 1";

    public Double getCurrentValue(String strId) {
        String table = strId + "_total_i";

        // very important: validate table to avoid SQL injection
        if (!table.matches("[a-zA-Z0-9_]+")) {
            throw new IllegalArgumentException("Invalid table name: " + table);
        }

        String sql = "SELECT v.\"VALUE\" AS value\n" +
                "FROM " + table + " v\n" +
                "ORDER BY v.time DESC\n" +
                "LIMIT 1";

        try (Connection conn = SqlLoggerConfig.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                return decodeCurrentAmps(rs.getDouble("value"));
            }
        } catch (SQLException e) {
            logger.error("Error fetching current value for entity ID: {}", strId, e);
        }
        return 0D;
    }

    public Double getSocValue(String strId) {
        String table = strId + "_string_soc";

        // very important: validate table to avoid SQL injection
        if (!table.matches("[a-zA-Z0-9_]+")) {
            throw new IllegalArgumentException("Invalid table name: " + table);
        }

        String sql = "SELECT v.\"VALUE\" AS value\n" +
                "FROM " + table + " v\n" +
                "ORDER BY v.time DESC\n" +
                "LIMIT 1";

        try (Connection conn = SqlLoggerConfig.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                return rs.getDouble("value") / 100.0;
            }
        } catch (SQLException e) {
            logger.error("Error fetching string SoC value for entity ID: {}", strId, e);
        }
        return 0D;
    }

    public Double getTemperatureValue(String strId) {
        String table = strId + "_ambient_t";

        // very important: validate table to avoid SQL injection
        if (!table.matches("[a-zA-Z0-9_]+")) {
            throw new IllegalArgumentException("Invalid table name: " + table);
        }

        String sql = "SELECT v.\"VALUE\" AS value\n" +
                "FROM " + table + " v\n" +
                "ORDER BY v.time DESC\n" +
                "LIMIT 1";

        try (Connection conn = SqlLoggerConfig.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                return rs.getDouble("value") / 10.0;
            }
        } catch (SQLException e) {
            logger.error("Error fetching ambient T value for entity ID: {}", strId, e);
        }
        return 0D;
    }

    public Double getAverageVoltageValue(String strId) {
        Double latest = getLatestDouble(strId + "_average_vol");
        if (latest != null) {
            return normalizeVoltage(latest);
        }
        Double logged = getLatestLoggedValue(strId + "_average_vol");
        return logged == null ? null : normalizeVoltage(logged);
    }

    public Double getMinVoltageValue(String strId) {
        Double latest = getLatestDouble(strId + "_min_voltage_value");
        if (latest != null) {
            return normalizeVoltage(latest);
        }
        Double logged = getLatestLoggedValue(strId + "_min_voltage_value");
        return logged == null ? null : normalizeVoltage(logged);
    }

    public Double getVcutoffValue(String strId) {
        return getLatestDouble(strId + "_Vcutoff");
    }

    public Double getCnominalValue(String strId) {
        return getLatestDouble(strId + "_Cnominal");
    }

    private Double getLatestDouble(String channelId) {
        LatestValue value = LatestValueRepoImpl.findLatestValueByChannelId(channelId);
        if (value == null || value.getValueDouble() == null) {
            return null;
        }
        return value.getValueDouble();
    }

    private Double getLatestLoggedValue(String table) {
        if (!table.matches("[a-zA-Z0-9_]+")) {
            throw new IllegalArgumentException("Invalid table name: " + table);
        }
        String sql = "SELECT v.\"VALUE\" AS value FROM " + table + " v ORDER BY v.time DESC LIMIT 1";
        try (Connection conn = SqlLoggerConfig.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getDouble("value");
            }
        } catch (SQLException e) {
            logger.error("Error fetching latest logged value for table: {}", table, e);
        }
        return null;
    }

    private double normalizeVoltage(double value) {
        return Math.abs(value) > 10.0 ? value / 1000.0 : value;
    }

    private double decodeCurrentAmps(double rawValue) {
        int rawWord = ((int) rawValue) & 0xFFFF;
        double magnitudeAmps = (rawWord & 0x7FFF) / 10.0;
        return (rawWord & 0x8000) != 0 ? -magnitudeAmps : magnitudeAmps;
    }
}
