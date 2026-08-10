package io.openems.edge.bms.platform.strings;

import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.edge.bms.platform.strings.StringModels.CreateRequest;
import io.openems.edge.bms.platform.strings.StringModels.Definition;
import io.openems.edge.bms.platform.strings.StringModels.Detail;

/** Coordinates PostgreSQL business records and native OpenEMS TA/TC configuration. */
@Component(service = StringManagementService.class)
public class StringManagementService {

	@Reference
	private StringRepository repository;
	@Reference
	private StringComponentLifecycleService lifecycle;
	@Reference
	private StringDataService data;

	public synchronized Detail create(CreateRequest request) throws Exception {
		validate(request);
		var index = request.stringIndex() == null ? this.nextIndex() : request.stringIndex();
		if (this.repository.findByIndex(index).isPresent()) throw new IllegalArgumentException("String index " + index + " already exists");
		var provisional = new Definition(null, index, "str" + index, request.stringName(), request.cellQty(), request.cellBrand(), request.cellModel(), request.ratedCapacity(), request.cutoffVoltage(), request.floatVoltage(), request.boostVoltage(), request.rNew(), request.highResistanceThreshold(), request.highTemperatureThreshold(), request.lowVoltageThreshold(), request.highVoltageThreshold(), request.serialPortId(), request.startTaUnitId());
		this.lifecycle.create(provisional);
		try {
			var definition = this.repository.create(request, index);
			return this.data.read(definition);
		} catch (Exception e) {
			try { this.lifecycle.delete(provisional.stringKey()); } catch (Exception rollback) { e.addSuppressed(rollback); }
			throw e;
		}
	}

	public List<Definition> list() throws SQLException {
		return this.repository.list();
	}

	public Detail getData(int stringIndex) throws SQLException {
		var definition = this.find(stringIndex).orElseThrow(() -> new IllegalArgumentException("Unknown string index " + stringIndex));
		return this.data.read(definition);
	}

	public synchronized void delete(int stringIndex) throws Exception {
		var definition = this.find(stringIndex).orElseThrow(() -> new IllegalArgumentException("Unknown string index " + stringIndex));
		this.lifecycle.delete(definition.stringKey());
		this.repository.delete(definition);
	}

	private Optional<Definition> find(int index) throws SQLException { return this.repository.findByIndex(index); }
	private int nextIndex() throws SQLException { return this.repository.list().stream().map(Definition::stringIndex).max(Comparator.naturalOrder()).orElse(0) + 1; }
	private static void validate(CreateRequest request) {
		if (request.stringName() == null || request.stringName().isBlank()) throw new IllegalArgumentException("String name is required");
		if (request.cellQty() < 1 || request.cellQty() > 200) throw new IllegalArgumentException("Cell quantity must be between 1 and 200");
		if (request.serialPortId() == null || request.serialPortId().isBlank()) throw new IllegalArgumentException("A dedicated Modbus bridge is required");
		if (request.startTaUnitId() < 1) throw new IllegalArgumentException("Starting TA Modbus unit must be positive");
	}
}
