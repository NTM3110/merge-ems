package io.openems.edge.bms.core.strings;

import io.openems.edge.bms.core.strings.BmsStringModels.Definition;
import java.util.ArrayList;
import java.util.Dictionary;
import java.util.Hashtable;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;


/**
 * Creates and deletes exactly one Huasu TA/TC string at a time.
 * Component configurations remain the runtime source of truth; metadata is
 * saved as extra properties on that string's TC configuration.
 */
@Component(service = BmsStringLifecycle.class)
public class BmsStringLifecycle {

	private static final String TA_FACTORY = "BMS.Huasu.TA";
	private static final String TC_FACTORY = "BMS.Huasu.TC";
	private static final String CALCULATOR_FACTORY = "Controller.BmsHuasuTc.BulkCreator";
	private static final int TC_UNIT_ID = 206;
	private static final Pattern TC_ID = Pattern.compile("bmsHuasuTc-str(\\d+)");

	@Reference
	private ConfigurationAdmin configurationAdmin;
	@Reference
	private BmsStringReadinessDiagnostics readinessDiagnostics;

	public synchronized Definition create(Definition request) throws Exception {
		var index = request.stringIndex() > 0 ? request.stringIndex() : this.nextIndex();
		var definition = new Definition(index, request.stringName(), request.cellQty(), request.cellBrand(), request.cellModel(),
				request.ratedCapacity(), request.cutoffVoltage(), request.floatVoltage(), request.boostVoltage(), request.rNew(),
				request.highResistanceThreshold(), request.highTemperatureThreshold(), request.lowVoltageThreshold(),
				request.highVoltageThreshold(), request.bridgeId(), request.startTaUnitId());
		this.validate(definition);
		this.readinessDiagnostics.start("CREATE", definition);
		return this.createComponents(definition);
	}

	private Definition createComponents(Definition definition) throws Exception {
		var created = new ArrayList<Configuration>();
		try {
			for (var cell = 1; cell <= definition.cellQty(); cell++) {
				var configuration = this.configurationAdmin.createFactoryConfiguration(TA_FACTORY, "?");
				configuration.update(componentProperties("bmsHuasuTa-" + definition.id() + "-cell" + cell,
						"BMS Huasu TA " + definition.id() + " cell " + cell, definition.bridgeId(), definition.startTaUnitId() + cell - 1));
				created.add(configuration);
			}
			var tc = this.configurationAdmin.createFactoryConfiguration(TC_FACTORY, "?");
			var tcProperties = componentProperties("bmsHuasuTc-" + definition.id(), "BMS Huasu TC " + definition.id(), definition.bridgeId(), TC_UNIT_ID);
			putMetadata(tcProperties, definition);
			tc.update(tcProperties);
			created.add(tc);

			// The existing controller-tools calculator is now one instance per string.
			// It reads these TA/TC components but never creates or deletes them.
			var calculator = this.configurationAdmin.createFactoryConfiguration(CALCULATOR_FACTORY, "?");
			calculator.update(calculatorProperties(definition));
			created.add(calculator);
			this.readinessDiagnostics.configAdminCompleted(definition.stringIndex());
			return definition;
		} catch (Exception e) {
			for (var configuration : created) try { configuration.delete(); } catch (Exception ignored) { }
			this.readinessDiagnostics.failed(definition.stringIndex());
			throw e;
		}
	}

	/**
	 * Replaces configurations for one string only. If the replacement fails, the
	 * former definition is restored before the error is returned to the API.
	 */
	public synchronized Definition update(Definition request) throws Exception {
		if (request.stringIndex() < 1) {
			throw new IllegalArgumentException("String index is required for an update");
		}
		var previous = this.get(request.stringIndex());
		this.validateUpdate(request);
		this.readinessDiagnostics.start("UPDATE", request);
		this.delete(request.stringIndex());
		try {
			return this.createComponents(request);
		} catch (Exception updateError) {
			try {
				this.createComponents(previous);
			} catch (Exception restoreError) {
				updateError.addSuppressed(restoreError);
			}
			throw updateError;
		}
	}

	private void validateUpdate(Definition definition) throws Exception {
		if (definition.stringName() == null || definition.stringName().isBlank()) throw new IllegalArgumentException("String name is required");
		if (definition.cellQty() < 1 || definition.cellQty() > 200) throw new IllegalArgumentException("Cell quantity must be between 1 and 200");
		if (definition.bridgeId() == null || definition.bridgeId().isBlank()) throw new IllegalArgumentException("A dedicated Modbus bridge is required");
		if (definition.startTaUnitId() < 1 || definition.startTaUnitId() + definition.cellQty() - 1 > 247) throw new IllegalArgumentException("TA Modbus unit range is invalid");
	}

	public synchronized void delete(int stringIndex) throws Exception {
		var id = "str" + stringIndex;
		var filter = "(&(|(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + TA_FACTORY + ")("
				+ ConfigurationAdmin.SERVICE_FACTORYPID + "=" + TC_FACTORY + ")("
				+ ConfigurationAdmin.SERVICE_FACTORYPID + "=" + CALCULATOR_FACTORY + "))(|(id=bmsHuasuTa-" + id
				+ "-cell*)(id=bmsHuasuTc-" + id + ")(id=ctrlBmsHuasuCalc-" + id + ")))";
		var configurations = this.configurationAdmin.listConfigurations(filter);
		if (configurations == null || configurations.length == 0) throw new IllegalArgumentException("Unknown string " + stringIndex);
		for (var configuration : configurations) configuration.delete();
	}

	public List<Definition> list() throws Exception {
		var configurations = this.configurationAdmin.listConfigurations("(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + TC_FACTORY + ")");
		var result = new ArrayList<Definition>();
		if (configurations != null) for (var configuration : configurations) {
			var properties = configuration.getProperties();
			if (properties == null) continue;
			var matcher = TC_ID.matcher(string(properties.get("id")));
			if (matcher.matches()) result.add(fromProperties(Integer.parseInt(matcher.group(1)), properties));
		}
		result.sort(java.util.Comparator.comparing(Definition::stringIndex));
		return result;
	}

	public Definition get(int stringIndex) throws Exception {
		return this.list().stream().filter(definition -> definition.stringIndex() == stringIndex).findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown string " + stringIndex));
	}

	/**
	 * Ensures strings created by an older controller-tools version also own the
	 * dedicated calculator expected by the current data API. This is idempotent:
	 * an existing correct configuration is not written again.
	 */
	public synchronized void reconcileCalculator(Definition definition) throws Exception {
		var calculatorId = "ctrlBmsHuasuCalc-" + definition.id();
		var filter = "(&(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + CALCULATOR_FACTORY + ")(id="
				+ calculatorId + "))";
		var configurations = this.configurationAdmin.listConfigurations(filter);
		if (configurations == null || configurations.length == 0) {
			var calculator = this.configurationAdmin.createFactoryConfiguration(CALCULATOR_FACTORY, "?");
			calculator.update(calculatorProperties(definition));
			return;
		}

		var expected = calculatorProperties(definition);
		var primary = configurations[0];
		if (!calculatorMatches(primary.getProperties(), expected)) {
			primary.update(expected);
		}
		// Duplicate configurations with the same component ID cannot be activated
		// reliably. Keep one authoritative instance for this string.
		for (var i = 1; i < configurations.length; i++) {
			configurations[i].delete();
		}
	}

	private void validate(Definition definition) throws Exception {
		if (definition.stringName() == null || definition.stringName().isBlank()) throw new IllegalArgumentException("String name is required");
		if (definition.cellQty() < 1 || definition.cellQty() > 200) throw new IllegalArgumentException("Cell quantity must be between 1 and 200");
		if (definition.bridgeId() == null || definition.bridgeId().isBlank()) throw new IllegalArgumentException("A dedicated Modbus bridge is required");
		if (definition.startTaUnitId() < 1 || definition.startTaUnitId() + definition.cellQty() - 1 > 247) throw new IllegalArgumentException("TA Modbus unit range is invalid");
		if (this.list().stream().anyMatch(value -> value.stringIndex() == definition.stringIndex())) throw new IllegalArgumentException("String " + definition.stringIndex() + " already exists");

		var tcConfigurations = this.configurationAdmin.listConfigurations("(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + TC_FACTORY + ")");
		if (tcConfigurations != null) for (var configuration : tcConfigurations) {
			var properties = configuration.getProperties();
			if (properties != null && definition.bridgeId().equals(string(properties.get("modbusId"))) && integer(properties.get("modbusUnitId")) == TC_UNIT_ID) {
				throw new IllegalArgumentException("Bridge [" + definition.bridgeId() + "] already uses fixed TC unit 206");
			}
		}

		var taConfigurations = this.configurationAdmin.listConfigurations("(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + TA_FACTORY + ")");
		if (taConfigurations != null) for (var configuration : taConfigurations) {
			var properties = configuration.getProperties();
			if (properties == null || !definition.bridgeId().equals(string(properties.get("modbusId")))) continue;
			var unit = integer(properties.get("modbusUnitId"));
			if (unit >= definition.startTaUnitId() && unit < definition.startTaUnitId() + definition.cellQty()) throw new IllegalArgumentException("TA Modbus unit " + unit + " is already allocated on bridge [" + definition.bridgeId() + "]");
		}
	}

	private int nextIndex() throws Exception {
		return this.list().stream().mapToInt(Definition::stringIndex).max().orElse(0) + 1;
	}

	private static Dictionary<String, Object> componentProperties(String id, String alias, String bridgeId, int unitId) {
		Dictionary<String, Object> properties = new Hashtable<>();
		properties.put("id", id); properties.put("alias", alias); properties.put("enabled", true);
		properties.put("modbusId", bridgeId); properties.put("modbusUnitId", unitId);
		return properties;
	}

	private static Dictionary<String, Object> calculatorProperties(Definition definition) {
		Dictionary<String, Object> properties = new Hashtable<>();
		properties.put("id", "ctrlBmsHuasuCalc-" + definition.id());
		properties.put("alias", "BMS Huasu calculator " + definition.id());
		properties.put("enabled", true);
		properties.put("numberOfCells", definition.cellQty());
		properties.put("modbusId", definition.bridgeId());
		properties.put("startUnitId", definition.startTaUnitId());
		properties.put("stringId", String.valueOf(definition.stringIndex()));
		properties.put("cellCapacityAh", Math.max(1, (int) Math.round(definition.ratedCapacity())));
		properties.put("cellCutoffVoltage", definition.cutoffVoltage());
		properties.put("cellFloatVoltage", definition.floatVoltage());
		properties.put("ratedResistanceUohm", Math.max(1, (int) Math.round(definition.rNew())));
		return properties;
	}

	private static boolean calculatorMatches(Dictionary<String, Object> actual, Dictionary<String, Object> expected) {
		if (actual == null) return false;
		var keys = expected.keys();
		while (keys.hasMoreElements()) {
			var key = keys.nextElement();
			var actualValue = actual.get(key);
			var expectedValue = expected.get(key);
			if (actualValue instanceof Number actualNumber && expectedValue instanceof Number expectedNumber) {
				if (Double.compare(actualNumber.doubleValue(), expectedNumber.doubleValue()) != 0) return false;
			} else if (!java.util.Objects.equals(String.valueOf(actualValue), String.valueOf(expectedValue))) {
				return false;
			}
		}
		return true;
	}

	private static void putMetadata(Dictionary<String, Object> properties, Definition definition) {
		properties.put("maxiems.stringName", definition.stringName()); properties.put("maxiems.cellQty", definition.cellQty());
		properties.put("maxiems.cellBrand", definition.cellBrand()); properties.put("maxiems.cellModel", definition.cellModel());
		properties.put("maxiems.ratedCapacity", definition.ratedCapacity()); properties.put("maxiems.cutoffVoltage", definition.cutoffVoltage());
		properties.put("maxiems.floatVoltage", definition.floatVoltage()); properties.put("maxiems.boostVoltage", definition.boostVoltage()); properties.put("maxiems.rNew", definition.rNew());
		properties.put("maxiems.highResistanceThreshold", definition.highResistanceThreshold()); properties.put("maxiems.highTemperatureThreshold", definition.highTemperatureThreshold());
		properties.put("maxiems.lowVoltageThreshold", definition.lowVoltageThreshold()); properties.put("maxiems.highVoltageThreshold", definition.highVoltageThreshold());
		properties.put("maxiems.startTaUnitId", definition.startTaUnitId());
	}

	private static Definition fromProperties(int index, Dictionary<String, Object> properties) {
		return new Definition(index, string(properties.get("maxiems.stringName"), "String " + index), integer(properties.get("maxiems.cellQty")),
				string(properties.get("maxiems.cellBrand")), string(properties.get("maxiems.cellModel")), decimal(properties.get("maxiems.ratedCapacity")),
				decimal(properties.get("maxiems.cutoffVoltage")), decimal(properties.get("maxiems.floatVoltage")), decimal(properties.get("maxiems.boostVoltage")),
				decimal(properties.get("maxiems.rNew")), decimal(properties.get("maxiems.highResistanceThreshold")), decimal(properties.get("maxiems.highTemperatureThreshold")),
				decimal(properties.get("maxiems.lowVoltageThreshold")), decimal(properties.get("maxiems.highVoltageThreshold")), string(properties.get("modbusId")), integer(properties.get("maxiems.startTaUnitId")));
	}

	private static String string(Object value) { return string(value, ""); }
	private static String string(Object value, String fallback) { return value == null ? fallback : String.valueOf(value); }
	private static int integer(Object value) { return value instanceof Number number ? number.intValue() : value == null ? 0 : Integer.parseInt(String.valueOf(value)); }
	private static double decimal(Object value) { return value instanceof Number number ? number.doubleValue() : value == null ? 0 : Double.parseDouble(String.valueOf(value)); }
}
