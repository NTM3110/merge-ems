package org.openmuc.framework.app.simpledemo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SocVoltageCurveDao {
    private static final Logger logger = LoggerFactory.getLogger(SocVoltageCurveDao.class);

    public Double estimateSoc(String strId, double voltage) {
        List<Point> points = getActivePoints(strId);
        if (points.size() < 2) {
            return null;
        }
        points.sort(Comparator.comparingDouble(p -> p.voltage));

        Point low = null;
        Point high = null;
        for (Point point : points) {
            if (point.voltage <= voltage) {
                low = point;
            }
            if (point.voltage >= voltage) {
                high = point;
                break;
            }
        }
        if (low == null || high == null) {
            return null;
        }
        if (Math.abs(high.voltage - low.voltage) < 1e-9) {
            return clamp(low.socPct / 100.0, 0.0, 1.0);
        }
        double ratio = (voltage - low.voltage) / (high.voltage - low.voltage);
        double socPct = low.socPct + ratio * (high.socPct - low.socPct);
        return clamp(socPct / 100.0, 0.0, 1.0);
    }

    private List<Point> getActivePoints(String strId) {
        List<Point> points = new ArrayList<>();
        String sql = "SELECT soc_pct, voltage_v FROM soc_voltage_curve "
                + "WHERE str_id = ? AND active = TRUE ORDER BY soc_pct ASC";
        try (Connection conn = SqlLoggerConfig.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    points.add(new Point(rs.getDouble("soc_pct"), rs.getDouble("voltage_v")));
                }
            }
        } catch (SQLException e) {
            logger.debug("No active SoC-voltage curve available for {}: {}", strId, e.toString());
        }
        return points;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static class Point {
        final double socPct;
        final double voltage;

        Point(double socPct, double voltage) {
            this.socPct = socPct;
            this.voltage = voltage;
        }
    }
}
