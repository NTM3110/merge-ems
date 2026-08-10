package org.openmuc.framework.app.simpledemo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DischargeSohDao {
    private static final Logger logger = LoggerFactory.getLogger(DischargeSohDao.class);

    public Double latestSuccessfulSoh(String strId) {
        String sql = "SELECT computed_soh FROM discharge_event "
                + "WHERE str_id = ? AND status = 'SUCCESS' AND endpoint_reached = TRUE "
                + "AND computed_soh IS NOT NULL ORDER BY end_time DESC NULLS LAST, id DESC LIMIT 1";
        try (Connection conn = SqlLoggerConfig.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, strId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("computed_soh");
                }
            }
        } catch (SQLException e) {
            logger.debug("No calibrated discharge SoH available for {}: {}", strId, e.toString());
        }
        return null;
    }
}
