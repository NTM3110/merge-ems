package io.openems.edge.bms.platform.strings;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.edge.bms.platform.persistence.BmsDatabase;
import io.openems.edge.bms.platform.strings.StringModels.Definition;

@Component(service = StringRepository.class)
public class PostgresStringRepository implements StringRepository {

	@Reference
	private BmsDatabase database;

	@Override
	public List<Definition> list() throws SQLException {
		try (var connection = this.database.getConnection();
				var statement = connection.prepareStatement("""
					SELECT s.*, t.low_voltage, t.high_voltage, t.high_temperature, t.high_resistance
					FROM bms.bms_string s LEFT JOIN bms.string_threshold t ON t.string_id = s.id
					ORDER BY s.string_index
					""" );
				var result = statement.executeQuery()) {
			var definitions = new ArrayList<Definition>();
			while (result.next()) definitions.add(map(result));
			return definitions;
		}
	}

	@Override
	public Optional<Definition> findByIndex(int stringIndex) throws SQLException {
		try (var connection = this.database.getConnection();
				var statement = connection.prepareStatement("""
					SELECT s.*, t.low_voltage, t.high_voltage, t.high_temperature, t.high_resistance
					FROM bms.bms_string s LEFT JOIN bms.string_threshold t ON t.string_id = s.id WHERE s.string_index = ?
					""")) {
			statement.setInt(1, stringIndex);
			try (var result = statement.executeQuery()) { return result.next() ? Optional.of(map(result)) : Optional.empty(); }
		}
	}

	@Override
	public Definition create(StringModels.CreateRequest request, int assignedIndex) throws SQLException {
		var id = UUID.randomUUID();
		var key = "str" + assignedIndex;
		try (var connection = this.database.getConnection()) {
			connection.setAutoCommit(false);
			try (var insert = connection.prepareStatement("""
					INSERT INTO bms.bms_string(id, string_index, string_key, display_name, cell_count, brand, model, capacity_ah,
					bridge_id, start_ta_unit_id, cutoff_voltage, float_voltage, boost_voltage, rated_resistance_uohm)
					VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
					""" );
					var thresholds = connection.prepareStatement("""
					INSERT INTO bms.string_threshold(string_id, low_voltage, high_voltage, high_temperature, high_resistance, rated_resistance_uohm)
					VALUES (?, ?, ?, ?, ?, ?)
					""")) {
				insert.setObject(1, id); insert.setInt(2, assignedIndex); insert.setString(3, key); insert.setString(4, request.stringName());
				insert.setInt(5, request.cellQty()); insert.setString(6, request.cellBrand()); insert.setString(7, request.cellModel());
				insert.setDouble(8, request.ratedCapacity()); insert.setString(9, request.serialPortId()); insert.setInt(10, request.startTaUnitId());
				insert.setDouble(11, request.cutoffVoltage()); insert.setDouble(12, request.floatVoltage()); insert.setDouble(13, request.boostVoltage()); insert.setDouble(14, request.rNew()); insert.executeUpdate();
				thresholds.setObject(1, id); thresholds.setDouble(2, request.lowVoltageThreshold()); thresholds.setDouble(3, request.highVoltageThreshold());
				thresholds.setDouble(4, request.highTemperatureThreshold()); thresholds.setDouble(5, request.highResistanceThreshold()); thresholds.setDouble(6, request.rNew()); thresholds.executeUpdate();
				connection.commit();
			} catch (SQLException e) { connection.rollback(); throw e; }
		}
		return new Definition(id, assignedIndex, key, request.stringName(), request.cellQty(), request.cellBrand(), request.cellModel(), request.ratedCapacity(), request.cutoffVoltage(), request.floatVoltage(), request.boostVoltage(), request.rNew(), request.highResistanceThreshold(), request.highTemperatureThreshold(), request.lowVoltageThreshold(), request.highVoltageThreshold(), request.serialPortId(), request.startTaUnitId());
	}

	@Override
	public void delete(Definition definition) throws SQLException {
		try (var connection = this.database.getConnection(); var statement = connection.prepareStatement("DELETE FROM bms.bms_string WHERE id = ?")) {
			statement.setObject(1, definition.id()); statement.executeUpdate();
		}
	}

	private static Definition map(ResultSet result) throws SQLException {
		return new Definition(result.getObject("id", UUID.class), result.getInt("string_index"), result.getString("string_key"),
				result.getString("display_name"), result.getInt("cell_count"), result.getString("brand"), result.getString("model"),
				result.getDouble("capacity_ah"), result.getDouble("cutoff_voltage"), result.getDouble("float_voltage"), result.getDouble("boost_voltage"),
				result.getDouble("rated_resistance_uohm"), result.getDouble("high_resistance"), result.getDouble("high_temperature"),
				result.getDouble("low_voltage"), result.getDouble("high_voltage"), result.getString("bridge_id"), result.getInt("start_ta_unit_id"));
	}
}
