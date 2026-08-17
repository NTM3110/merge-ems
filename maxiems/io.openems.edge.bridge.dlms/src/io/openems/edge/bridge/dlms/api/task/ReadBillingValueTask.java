package io.openems.edge.bridge.dlms.api.task;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;

import io.openems.edge.bridge.dlms.api.AbstractDlmsBridge;
import io.openems.edge.common.taskmanager.Priority;

/**
 * A concrete Task for reading DLMS billing values.
 */
public class ReadBillingValueTask extends AbstractDlmsTask {

	private static final long BILLING_INTERVAL_MILLIS = 30 * 1000L;

	private final Logger log = LoggerFactory.getLogger(ReadBillingValueTask.class);

	private final String meterId;
	private long nextRunTime;

	public ReadBillingValueTask(String meterId, Priority priority) {
		super(priority);
		this.meterId = meterId;
		this.nextRunTime = this.calculateNextRunTime();
	}

	@Override
	public ExecuteState execute(AbstractDlmsBridge bridge) {
		if (System.currentTimeMillis() < this.nextRunTime) {
			return ExecuteState.OK;
		}

		try {
			this.log.warn("Reading DLMS billing values from meter [{}]", this.meterId);
			Object[] objects = bridge.readBillingValues();
			Point point = Point.measurement("dlms_billing_values") //
					.addTag("meter_id", this.meterId) //
					.time(System.currentTimeMillis(), WritePrecision.MS);

			for (Object object : objects) {
				this.addBillingValue(point, object);
			}

			bridge.writeToInflux(point);
			return ExecuteState.OK;
		} catch (Exception e) {
			this.log.error("[ReadBillingValueTask] Read failed for meter [{}]: {}", this.meterId, e.getMessage(), e);
			return new ExecuteState.Error(e);
		} finally {
			this.nextRunTime = this.calculateNextRunTime();
		}
	}

	private void addBillingValue(Point point, Object object) {
		if (object instanceof Map<?, ?> map) {
			Object obis = map.get("obis");
			Object value = map.get("value");
			if (obis == null || value == null) {
				return;
			}
			this.addField(point, this.toFieldName(obis.toString()), value);
			return;
		}
		if (object != null) {
			this.addField(point, "value", object);
		}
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

	private String toFieldName(String obis) {
		return "obis_" + obis.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
	}

	private long calculateNextRunTime() {
		long now = System.currentTimeMillis();
		return ((now / BILLING_INTERVAL_MILLIS) + 1) * BILLING_INTERVAL_MILLIS;
	}
}
