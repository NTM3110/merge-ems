package org.openmuc.framework.app.simpledemo;

import org.openmuc.framework.dataaccess.DataAccessService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.sql.Timestamp;


public class SoHSchedulePrepare {
    private static final Logger logger = LoggerFactory.getLogger(SoHSchedulePrepare.class);

    public static void implement(DataAccessService dataAccessService, List<String> channelIds){
        try{
            for (String channelId : channelIds) {
                double value = dataAccessService.getChannel(channelId).getLatestRecord().getValue().asDouble();
                pushDataToDb(channelId, value);
            }

        }catch(Exception error){
            logger.warn(error.getMessage());
        }

    }
    private static void pushDataToDb(String channelId, double value){

        String sql = "INSERT INTO " + channelId + " (\"time\", flag, \"VALUE\") VALUES (?, ?, ?)";

        try (Connection conn = SqlLoggerConfig.getConnection();
            PreparedStatement ps = conn.prepareStatement(sql)) {

            ZonedDateTime zdt = ZonedDateTime.now(ZoneId.of("Asia/Bangkok"));
            ps.setTimestamp(1, Timestamp.from(zdt.toInstant())); // time
            ps.setShort(2, (short) 1);                           // flag
            ps.setDouble(3, value);                              // VALUE
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warn("---------- Error:  Pushing MODBUS to DB -------------");
        }
    }
    public static int getInterval(){
        int interval = -1;
        Path path = Path.of("./conf/custom/sql.cfg");
        try {
            Map<String, String> cfg = ConfigExtract.parseConfigFile(path);
            interval = Integer.parseInt(cfg.get("interval"));
        } catch(Exception error) {
            logger.warn(error.getMessage());
        }
        return interval;
    }
}
