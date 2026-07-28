package io.openems.edge.bridge.dlms.api.task;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.Date;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;

import io.openems.edge.bridge.dlms.api.AbstractDlmsBridge;
import io.openems.edge.common.taskmanager.Priority;

/**
 * A concrete Task for reading DLMS profile records.
 */
public class ReadProfileTask extends AbstractDlmsTask {

	private static final long PROFILE_INTERVAL_MILLIS = 30 * 60 * 1000L;
	private static final ZoneId DEVICE_ZONE = ZoneId.systemDefault();

	private final Logger log = LoggerFactory.getLogger(ReadProfileTask.class);

	private final String meterId;
	private final String obis;
	private long nextRunTime;

	public ReadProfileTask(String meterId, Priority priority, String obis) {
		super(priority);
		this.meterId = meterId;
		this.obis = obis;
		this.nextRunTime = this.calculateNextRunTime();
	}

	@Override
	public ExecuteState execute(AbstractDlmsBridge bridge) {
		if (System.currentTimeMillis() < this.nextRunTime) {
			return ExecuteState.OK;
		}

		try {
			this.log.warn("Reading DLMS profile from meter [{}] OBIS [{}]", this.meterId, this.obis);
			Object[] rows = this.readProfileFromHardware(bridge);
			for (Object rowObject : rows) {
				if (!(rowObject instanceof Object[] row)) {
					throw new IllegalStateException("Expected DLMS profile row as Object[] but got ["
							+ (rowObject == null ? "null" : rowObject.getClass().getName()) + "]");
				}
				this.writeProfileRow(bridge, row);
			}
			return ExecuteState.OK;
		} catch (Exception e) {
			this.log.error("[ReadProfileTask] Read failed for meter [{}]: {}", this.meterId, e.getMessage(), e);
			return new ExecuteState.Error(e);
		} finally {
			this.nextRunTime = this.calculateNextRunTime();
		}
	}

	private Object[] readProfileFromHardware(AbstractDlmsBridge bridge) throws Exception {
		long currentSlotEndMillis = (System.currentTimeMillis() / PROFILE_INTERVAL_MILLIS) * PROFILE_INTERVAL_MILLIS;
		long currentSlotStartMillis = currentSlotEndMillis - PROFILE_INTERVAL_MILLIS;
		return bridge.readProfile(this.obis, new Date(currentSlotStartMillis), new Date(currentSlotEndMillis));
	}

	private void writeProfileRow(AbstractDlmsBridge bridge, Object[] row) {
		var timestamp = this.extractTimestamp(row);
		var point = Point.measurement("dlms_profile") //
				.addTag("meter_id", this.meterId) //
				.addTag("obis", this.obis) //
				.time(timestamp, WritePrecision.MS);

		for (int i = 0; i < row.length; i++) {
			Object value = row[i];
			if (this.toInstant(value) != null) {
				continue;
			}
			this.addField(point, "value_" + i, value);
		}
		bridge.writeToInflux(point);
	}

	private Instant extractTimestamp(Object[] row) {
		for (Object value : row) {
			Instant timestamp = this.toInstant(value);
			if (timestamp != null) {
				return timestamp;
			}
		}
		return Instant.now();
	}

	private Instant toInstant(Object value) {
		if (value instanceof Date date) {
			return date.toInstant();
		}
		if (value instanceof Calendar calendar) {
			return calendar.toInstant();
		}
		if (value instanceof LocalDateTime localDateTime) {
			return localDateTime.atZone(DEVICE_ZONE).toInstant();
		}
		return null;
	}

	private void addField(Point point, String fieldName, Object value) {
		if (value instanceof Number number) {
			point.addField(fieldName, number);
		} else if (value instanceof Boolean bool) {
			point.addField(fieldName, bool);
		} else if (value != null) {
			point.addField(fieldName, value.toString());
		}
	}

	private long calculateNextRunTime() {
		long now = System.currentTimeMillis();
		return ((now / PROFILE_INTERVAL_MILLIS) + 1) * PROFILE_INTERVAL_MILLIS;
	}
}
