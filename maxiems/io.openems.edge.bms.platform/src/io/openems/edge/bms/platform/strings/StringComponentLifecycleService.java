package io.openems.edge.bms.platform.strings;

import java.util.ArrayList;
import java.util.Dictionary;
import java.util.Hashtable;
import java.util.List;

import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import io.openems.edge.bms.platform.strings.StringModels.Definition;

/** Creates/removes only the TA/TC components for one new string. */
@Component(service = StringComponentLifecycleService.class)
public class StringComponentLifecycleService {

	private static final String TA_FACTORY = "BMS.Huasu.TA";
	private static final String TC_FACTORY = "BMS.Huasu.TC";
	private static final int TC_UNIT_ID = 206;

	@Reference
	private ConfigurationAdmin configurationAdmin;

	public void create(Definition definition) throws Exception {
		validate(definition);
		var created = new ArrayList<Configuration>();
		try {
			for (var cell = 1; cell <= definition.cellCount(); cell++) {
				var properties = properties("bmsHuasuTa-str" + definition.stringKey() + "-cell" + cell,
						"BMS Huasu TA -str" + definition.stringKey() + "-cell" + cell, definition.bridgeId(), definition.startTaUnitId() + cell - 1);
				var config = this.configurationAdmin.createFactoryConfiguration(TA_FACTORY, "?");
				config.update(properties);
				created.add(config);
			}
			var tcProperties = properties("bmsHuasuTc-str" + definition.stringKey(), "BMS Huasu TC of String " + definition.stringKey(), definition.bridgeId(), TC_UNIT_ID);
			var tc = this.configurationAdmin.createFactoryConfiguration(TC_FACTORY, "?");
			tc.update(tcProperties);
			created.add(tc);
		} catch (Exception e) {
			for (var config : created) try { config.delete(); } catch (Exception ignored) { }
			throw e;
		}
	}

	public void delete(String stringKey) throws Exception {
		var filter = String.format("(&(|(%s=%s)(%s=%s))(|(id=bmsHuasuTa-str%s-*)(id=bmsHuasuTc-str%s)))",
				ConfigurationAdmin.SERVICE_FACTORYPID, TA_FACTORY, ConfigurationAdmin.SERVICE_FACTORYPID, TC_FACTORY, stringKey, stringKey);
		var configs = this.configurationAdmin.listConfigurations(filter);
		if (configs != null) for (var config : configs) config.delete();
	}

	private void validate(Definition definition) throws Exception {
		if (definition.stringKey().isBlank() || definition.displayName().isBlank()) throw new IllegalArgumentException("String name is required");
		if (definition.cellCount() < 1 || definition.cellCount() > 200) throw new IllegalArgumentException("Cell count must be between 1 and 200");
		if (definition.bridgeId() == null || definition.bridgeId().isBlank()) throw new IllegalArgumentException("A dedicated Modbus bridge is required for each string");
		if (definition.startTaUnitId() < 1 || definition.startTaUnitId() + definition.cellCount() - 1 > 247) throw new IllegalArgumentException("TA Modbus unit range is invalid");
		if (this.configurationAdmin.listConfigurations("(id=bmsHuasuTc-str" + definition.stringKey() + ")") != null) throw new IllegalStateException("String already has a TC component");

		var tcConfigs = this.configurationAdmin.listConfigurations("(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + TC_FACTORY + ")");
		if (tcConfigs != null) for (var config : tcConfigs) {
			var properties = config.getProperties();
			if (properties != null && definition.bridgeId().equals(String.valueOf(properties.get("modbusId"))) && TC_UNIT_ID == number(properties.get("modbusUnitId"))) {
				throw new IllegalArgumentException("Bridge [" + definition.bridgeId() + "] already uses fixed TC unit 206");
			}
		}

		var taConfigs = this.configurationAdmin.listConfigurations("(" + ConfigurationAdmin.SERVICE_FACTORYPID + "=" + TA_FACTORY + ")");
		if (taConfigs != null) for (var config : taConfigs) {
			var properties = config.getProperties();
			if (properties == null || !definition.bridgeId().equals(String.valueOf(properties.get("modbusId")))) continue;
			var unit = number(properties.get("modbusUnitId"));
			if (unit >= definition.startTaUnitId() && unit < definition.startTaUnitId() + definition.cellCount()) throw new IllegalArgumentException("TA Modbus unit " + unit + " is already allocated on bridge [" + definition.bridgeId() + "]");
		}
	}

	private static Dictionary<String, Object> properties(String id, String alias, String bridgeId, int unitId) {
		Dictionary<String, Object> properties = new Hashtable<>();
		properties.put("id", id); properties.put("alias", alias); properties.put("enabled", true);
		properties.put("modbusId", bridgeId); properties.put("modbusUnitId", unitId);
		return properties;
	}

	private static int number(Object value) { return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value)); }
}
