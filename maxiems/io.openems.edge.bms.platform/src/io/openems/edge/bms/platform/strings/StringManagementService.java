package io.openems.edge.bms.platform.strings;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.edge.bms.core.strings.BmsStringManager;
import io.openems.edge.bms.platform.strings.StringModels.CreateRequest;
import io.openems.edge.bms.platform.strings.StringModels.Definition;
import io.openems.edge.bms.platform.strings.StringModels.Detail;

/** Coordinates PostgreSQL business records and native OpenEMS TA/TC configuration. */
@Component(service = StringManagementService.class)
public class StringManagementService {

	@Reference
	private StringRepository repository;
	@Reference
	private BmsStringManager lifecycle;
	@Reference
	private StringDataService data;

	public synchronized Detail create(CreateRequest request) throws Exception {
		validate(request);
		var requestedIndex = request.stringIndex() == null ? 0 : request.stringIndex();
		var created = this.lifecycle.create(new io.openems.edge.bms.core.strings.BmsStringModels.Definition(
				requestedIndex, request.stringName(), request.cellQty(), request.cellBrand(), request.cellModel(),
				request.ratedCapacity(), request.cutoffVoltage(), request.floatVoltage(), request.boostVoltage(),
				request.rNew(), request.highResistanceThreshold(), request.highTemperatureThreshold(),
				request.lowVoltageThreshold(), request.highVoltageThreshold(), request.serialPortId(),
				request.startTaUnitId()));
		var definition = this.repository.findByIndex(created.stringIndex())
				.orElseThrow(() -> new SQLException("Synchronized string is missing from PostgreSQL"));
		return this.data.read(definition);
	}

	public List<Definition> list() throws SQLException {
		return this.repository.list();
	}

	public Detail getData(int stringIndex) throws SQLException {
		var definition = this.find(stringIndex).orElseThrow(() -> new IllegalArgumentException("Unknown string index " + stringIndex));
		return this.data.read(definition);
	}

	/** Explicitly repairs legacy/shadow PostgreSQL rows from core ConfigAdmin. */
	public void reconcile() throws SQLException {
		this.synchronizeRuntime();
	}

	public synchronized void delete(int stringIndex) throws Exception {
		this.lifecycle.delete(stringIndex);
	}

	private Optional<Definition> find(int index) throws SQLException { return this.repository.findByIndex(index); }
	private void synchronizeRuntime() throws SQLException {
		try {
			this.lifecycle.reconcile();
		} catch (SQLException e) {
			throw e;
		} catch (Exception e) {
			throw new SQLException("Failed to synchronize runtime BMS strings", e);
		}
	}
	private static void validate(CreateRequest request) {
		if (request.stringName() == null || request.stringName().isBlank()) throw new IllegalArgumentException("String name is required");
		if (request.cellQty() < 1 || request.cellQty() > 200) throw new IllegalArgumentException("Cell quantity must be between 1 and 200");
		if (request.serialPortId() == null || request.serialPortId().isBlank()) throw new IllegalArgumentException("A dedicated Modbus bridge is required");
		if (request.startTaUnitId() < 1) throw new IllegalArgumentException("Starting TA Modbus unit must be positive");
	}
}
