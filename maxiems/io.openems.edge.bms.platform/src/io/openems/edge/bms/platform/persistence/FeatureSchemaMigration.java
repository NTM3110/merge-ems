package io.openems.edge.bms.platform.persistence;

import java.sql.SQLException;

import org.slf4j.LoggerFactory;

/**
 * Versioned business-data schema. Feature modules own the rows in these tables;
 * this class owns only schema creation and never OpenEMS component properties.
 */
final class FeatureSchemaMigration {

	static void migrate(BmsDatabase database) throws SQLException {
		try (var connection = database.getConnection(); var statement = connection.createStatement()) {
			connection.setAutoCommit(false);
			execute(statement, "ALTER TABLE bms.bms_string ADD COLUMN IF NOT EXISTS string_index INTEGER");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.site_setting (
					setting_key VARCHAR(128) PRIMARY KEY,
					setting_value JSONB NOT NULL,
					updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
					updated_by UUID REFERENCES bms.auth_user(id)
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.string_threshold (
					string_id UUID PRIMARY KEY REFERENCES bms.bms_string(id) ON DELETE CASCADE,
					low_voltage NUMERIC, high_voltage NUMERIC, high_temperature NUMERIC,
					high_resistance NUMERIC, rated_resistance_uohm NUMERIC,
					updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.string_operation (
					id UUID PRIMARY KEY,
					string_id UUID REFERENCES bms.bms_string(id) ON DELETE SET NULL,
					operation_type VARCHAR(32) NOT NULL,
					status VARCHAR(32) NOT NULL,
					requested_by UUID REFERENCES bms.auth_user(id),
					error_message VARCHAR(1024),
					created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
					completed_at TIMESTAMPTZ
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.asset (
					id UUID PRIMARY KEY, string_id UUID REFERENCES bms.bms_string(id) ON DELETE SET NULL,
					asset_type VARCHAR(64) NOT NULL, serial_number VARCHAR(160), manufacturer VARCHAR(160),
					model VARCHAR(160), manufacture_date DATE, installation_date DATE,
					replacement_soh_threshold NUMERIC, metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
					created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.asset_soh_history (
					id BIGSERIAL PRIMARY KEY, asset_id UUID NOT NULL REFERENCES bms.asset(id) ON DELETE CASCADE,
					soh NUMERIC NOT NULL, measured_at TIMESTAMPTZ NOT NULL, source VARCHAR(64) NOT NULL
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.discharge_calibration_config (
					id SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id = 1), direction VARCHAR(16) NOT NULL,
					automatic_mode BOOLEAN NOT NULL, automatic_start_current_a NUMERIC NOT NULL,
					automatic_stop_current_a NUMERIC NOT NULL, sample_interval_seconds INTEGER NOT NULL,
					time_scale_factor NUMERIC NOT NULL, invalid_sample_limit INTEGER NOT NULL,
					rising_voltage_sample_limit INTEGER NOT NULL, updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.discharge_event (
					id BIGSERIAL PRIMARY KEY, string_id UUID NOT NULL REFERENCES bms.bms_string(id),
					event_type VARCHAR(32) NOT NULL, baseline_event_id BIGINT REFERENCES bms.discharge_event(id),
					current_a NUMERIC, used_ah NUMERIC, nominal_capacity_ah NUMERIC, baseline_reference_ah NUMERIC, computed_soh NUMERIC,
					endpoint_reached BOOLEAN NOT NULL DEFAULT FALSE, status VARCHAR(32) NOT NULL,
					automatic_mode BOOLEAN NOT NULL DEFAULT FALSE, active_baseline BOOLEAN NOT NULL DEFAULT FALSE,
					automatic_start_current_a NUMERIC, automatic_stop_current_a NUMERIC,
					sample_interval_seconds INTEGER NOT NULL DEFAULT 1800,
					time_scale_factor NUMERIC NOT NULL DEFAULT 1, invalid_sample_count INTEGER NOT NULL DEFAULT 0,
					last_sample_at TIMESTAMPTZ, failure_reason VARCHAR(512), start_time TIMESTAMPTZ NOT NULL, end_time TIMESTAMPTZ,
					current_direction VARCHAR(16), raw_current_a NUMERIC, domain_current_a NUMERIC,
					current_provenance VARCHAR(32), created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
					updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
				)
				""");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS baseline_reference_ah NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS nominal_capacity_ah NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS endpoint_reached BOOLEAN NOT NULL DEFAULT FALSE");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS automatic_start_current_a NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS automatic_stop_current_a NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS sample_interval_seconds INTEGER NOT NULL DEFAULT 1800");
			execute(statement, "ALTER TABLE bms.discharge_event ALTER COLUMN sample_interval_seconds SET DEFAULT 1800");
			execute(statement, "UPDATE bms.discharge_calibration_config SET sample_interval_seconds=1800,updated_at=now() WHERE id=1 AND sample_interval_seconds=60");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS time_scale_factor NUMERIC NOT NULL DEFAULT 1");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS invalid_sample_count INTEGER NOT NULL DEFAULT 0");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS last_sample_at TIMESTAMPTZ");
			// Deliberately nullable: rows created before this migration retain unknown
			// current semantics and must not be silently reinterpreted.
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS current_direction VARCHAR(16)");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS raw_current_a NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS domain_current_a NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_event ADD COLUMN IF NOT EXISTS current_provenance VARCHAR(32)");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.discharge_sample (
					id BIGSERIAL PRIMARY KEY, event_id BIGINT NOT NULL REFERENCES bms.discharge_event(id) ON DELETE CASCADE,
					sample_time TIMESTAMPTZ NOT NULL, avg_voltage_v NUMERIC, current_a NUMERIC,
					delta_seconds NUMERIC, used_ah NUMERIC, temperature_c NUMERIC,
					raw_current_a NUMERIC, domain_current_a NUMERIC, current_direction VARCHAR(16),
					current_provenance VARCHAR(32), sample_valid BOOLEAN
				)
				""");
			execute(statement, "ALTER TABLE bms.discharge_sample ADD COLUMN IF NOT EXISTS raw_current_a NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_sample ADD COLUMN IF NOT EXISTS domain_current_a NUMERIC");
			execute(statement, "ALTER TABLE bms.discharge_sample ADD COLUMN IF NOT EXISTS current_direction VARCHAR(16)");
			execute(statement, "ALTER TABLE bms.discharge_sample ADD COLUMN IF NOT EXISTS current_provenance VARCHAR(32)");
			execute(statement, "ALTER TABLE bms.discharge_sample ADD COLUMN IF NOT EXISTS sample_valid BOOLEAN");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.soc_voltage_curve (
					id BIGSERIAL PRIMARY KEY, string_id UUID NOT NULL REFERENCES bms.bms_string(id) ON DELETE CASCADE,
					source_event_id BIGINT NOT NULL REFERENCES bms.discharge_event(id), soc_pct NUMERIC NOT NULL,
					voltage_v NUMERIC NOT NULL, sample_count INTEGER NOT NULL, active BOOLEAN NOT NULL DEFAULT FALSE,
					created_at TIMESTAMPTZ NOT NULL DEFAULT now()
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.soh_schedule (
					id UUID PRIMARY KEY, string_id UUID NOT NULL REFERENCES bms.bms_string(id) ON DELETE CASCADE,
					schedule_type VARCHAR(32) NOT NULL, cron_expression VARCHAR(128), enabled BOOLEAN NOT NULL DEFAULT TRUE,
					created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.latest_value (
					string_id UUID NOT NULL REFERENCES bms.bms_string(id) ON DELETE CASCADE,
					cell_index INTEGER, metric VARCHAR(64) NOT NULL, value NUMERIC, quality VARCHAR(32),
					measured_at TIMESTAMPTZ NOT NULL, PRIMARY KEY (string_id, cell_index, metric)
				)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.measurement_raw (
					measured_at TIMESTAMPTZ NOT NULL, string_id UUID NOT NULL REFERENCES bms.bms_string(id) ON DELETE CASCADE,
					cell_index INTEGER, metric VARCHAR(64) NOT NULL, value NUMERIC, quality VARCHAR(32) NOT NULL,
					PRIMARY KEY (measured_at, string_id, cell_index, metric)
				) PARTITION BY RANGE (measured_at)
				""");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.measurement_hourly (
					hour_start TIMESTAMPTZ NOT NULL, string_id UUID NOT NULL REFERENCES bms.bms_string(id) ON DELETE CASCADE,
					cell_index INTEGER, metric VARCHAR(64) NOT NULL, min_value NUMERIC, max_value NUMERIC,
					avg_value NUMERIC, sample_count BIGINT NOT NULL,
					PRIMARY KEY (hour_start, string_id, cell_index, metric)
				)
				""");
			execute(statement, "CREATE INDEX IF NOT EXISTS measurement_hourly_string_metric_time ON bms.measurement_hourly(string_id, metric, hour_start DESC)");
			execute(statement, """
				CREATE TABLE IF NOT EXISTS bms.email_alert_event (
					event_key VARCHAR(256) PRIMARY KEY, active BOOLEAN NOT NULL,
					last_sent_at TIMESTAMPTZ, last_delivery_status VARCHAR(16) NOT NULL,
					updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
				)
				""");
			execute(statement, "INSERT INTO bms.schema_version(version) VALUES (2) ON CONFLICT DO NOTHING");
			connection.commit();
			LoggerFactory.getLogger(FeatureSchemaMigration.class).info("MaxiEMS BMS feature schema is ready.");
		} catch (SQLException e) {
			LoggerFactory.getLogger(FeatureSchemaMigration.class).error("Unable to initialize MaxiEMS BMS feature schema.", e);
			throw e;
		}
	}

	private static void execute(java.sql.Statement statement, String sql) throws SQLException {
		statement.execute(sql);
	}
}
