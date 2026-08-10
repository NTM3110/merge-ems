package io.openems.edge.bridge.edmi.api;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.atdigital.imr.EdmiDateTime;
import com.atdigital.imr.objects.ReportProfileData;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;

import io.openems.edge.bridge.edmi.EdmiBridge;
import io.openems.edge.common.taskmanager.Priority;

/**
 * A concrete Task for reading profile load records from an EDMI meter.
 */
public class ReadProfileTask extends AbstractEdmiTask {
	private static final long PROFILE_INTERVAL_MILLIS = 30 * 60 * 1000L;
	private static final int PROFILE_FIELD_COUNT = 4;
	private static final ZoneId DEVICE_ZONE = ZoneId.systemDefault();
	private static final DateTimeFormatter PROFILE_TIMESTAMP_FORMATTER = DateTimeFormatter
			.ofPattern("yy-MM-dd'T'HH:mm:ss");

	private final String meterId;
	private final Logger log = LoggerFactory.getLogger(ReadProfileTask.class);

	private final EdmiBridge bridge;

	private final String username;
	private final String password;
	private final int serialNumber;

	public ReadProfileTask(String meterId, Priority priority, EdmiBridge bridge, String username, String password, int serialNumber) {
		super(priority);
		this.meterId = meterId;
		this.bridge = bridge;
		this.setNextRunTime(this.calculateNextRunTime());
		this.username = username;
		this.password = password;
		this.serialNumber = serialNumber;
	}

	@Override
	public void execute() throws Exception {
		try {
			this.log.warn("Reading Profile from meter {}", this.meterId);
			ReportProfileData recordProfile = this.readProfileFromHardware();

			for (List<Object> row : recordProfile.getData()) {
				if (row == null || row.size() < PROFILE_FIELD_COUNT) {
					throw new IllegalStateException("Expected at least " + PROFILE_FIELD_COUNT
							+ " profile values but got " + (row == null ? 0 : row.size()));
				}

				LocalDateTime timestamp = this.parseProfileTimestamp(row.get(1));
				Point point = Point.measurement("edmi_profile") //
						.addTag("meter_id", this.meterId) //
						.time(timestamp.atZone(DEVICE_ZONE).toInstant(), WritePrecision.MS) //
						.addField("record_status", row.get(0).toString()) //
						.addField("total_energy_tot_imp_wh",
								this.toNumber(row.get(2), "total_energy_tot_imp_wh")) //
						.addField("total_energy_tot_exp_wh",
								this.toNumber(row.get(3), "total_energy_tot_exp_wh"));

				this.bridge.writeToInflux(point);
			}
		} finally {
			this.setNextRunTime(this.calculateNextRunTime());
		}
	}

	private ReportProfileData readProfileFromHardware() throws Exception {
		long currentSlotEndMillis = (System.currentTimeMillis() / PROFILE_INTERVAL_MILLIS) * PROFILE_INTERVAL_MILLIS;
		long currentSlotStartMillis = currentSlotEndMillis - PROFILE_INTERVAL_MILLIS;
		EdmiDateTime.ByValue from = this.toEdmiDateTime(currentSlotStartMillis);
		EdmiDateTime.ByValue to = this.toEdmiDateTime(currentSlotEndMillis);
		return (ReportProfileData) this.bridge.readProfile(from, to, this.serialNumber, this.username, this.password);
	}

	private LocalDateTime parseProfileTimestamp(Object rawValue) {
		String raw = rawValue == null ? "" : rawValue.toString();
		String normalized = raw.replaceFirst("(\\d{2}-\\d{2}-\\d{2}T\\d{2})-(\\d{2})-(\\d{2})", "$1:$2:$3");
		return LocalDateTime.parse(normalized, PROFILE_TIMESTAMP_FORMATTER);
	}

	private Number toNumber(Object value, String fieldName) {
		if (value instanceof Number number) {
			return number;
		}
		if (value instanceof String stringValue) {
			try {
				return Double.parseDouble(stringValue);
			} catch (NumberFormatException e) {
				throw new IllegalArgumentException(
						"Profile field [" + fieldName + "] is not numeric: [" + stringValue + "]", e);
			}
		}
		throw new IllegalArgumentException("Profile field [" + fieldName + "] has unsupported type ["
				+ (value == null ? "null" : value.getClass().getName()) + "]");
	}

	private EdmiDateTime.ByValue toEdmiDateTime(long epochMillis) {
		LocalDateTime timestamp = Instant.ofEpochMilli(epochMillis).atZone(DEVICE_ZONE).toLocalDateTime();
		return new EdmiDateTime.ByValue( //
				timestamp.getYear() % 100, //
				timestamp.getMonthValue(), //
				timestamp.getDayOfMonth(), //
				timestamp.getHour(), //
				timestamp.getMinute(), //
				timestamp.getSecond());
	}

	private long calculateNextRunTime() {
		long now = System.currentTimeMillis();
		return ((now / PROFILE_INTERVAL_MILLIS) + 1) * PROFILE_INTERVAL_MILLIS;
	}
}
