package io.openems.edge.bms.platform.strings;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.openems.common.jsonrpc.base.GenericJsonrpcResponseSuccess;
import io.openems.edge.bms.platform.auth.PlatformAuthenticationService;
import io.openems.edge.bms.platform.auth.PlatformRole;
import io.openems.edge.bms.platform.strings.StringModels.CellData;
import io.openems.edge.bms.platform.strings.StringModels.CreateRequest;
import io.openems.edge.bms.platform.strings.StringModels.Definition;
import io.openems.edge.bms.platform.strings.StringModels.Detail;
import io.openems.edge.bms.platform.strings.StringModels.StringData;
import io.openems.edge.common.jsonapi.JsonApi;
import io.openems.edge.common.jsonapi.JsonApiBuilder;

/** Svelte-facing string create/list/read/delete API. */
@Component(property = "entry=edge.websocket.root")
public class StringJsonApi implements JsonApi {

	public static final String CREATE = "bms.strings.create";
	public static final String LIST = "bms.strings.list";
	public static final String GET_DATA = "bms.strings.getData";
	public static final String DELETE = "bms.strings.delete";

	@Reference
	private PlatformAuthenticationService authentication;
	@Reference
	private StringManagementService strings;

	@Override
	public void buildJsonApiRoutes(JsonApiBuilder builder) {
		builder.handleRequest(CREATE, call -> {
			authorize(call.getRequest().getParams(), PlatformRole.BMS_OPERATOR);
			return new GenericJsonrpcResponseSuccess(call.getRequest().getId(), detail(this.strings.create(createRequest(call.getRequest().getParams()))));
		});
		builder.handleRequest(LIST, call -> {
			authorize(call.getRequest().getParams(), PlatformRole.BMS_VIEWER);
			var array = new JsonArray(); this.strings.list().forEach(definition -> array.add(definition(definition)));
			var response = new JsonObject(); response.add("strings", array);
			return new GenericJsonrpcResponseSuccess(call.getRequest().getId(), response);
		});
		builder.handleRequest(GET_DATA, call -> {
			authorize(call.getRequest().getParams(), PlatformRole.BMS_VIEWER);
			return new GenericJsonrpcResponseSuccess(call.getRequest().getId(), detail(this.strings.getData(requiredInt(call.getRequest().getParams(), "stringIndex"))));
		});
		builder.handleRequest(DELETE, call -> {
			authorize(call.getRequest().getParams(), PlatformRole.BMS_OPERATOR);
			this.strings.delete(requiredInt(call.getRequest().getParams(), "stringIndex"));
			return new GenericJsonrpcResponseSuccess(call.getRequest().getId());
		});
	}

	private void authorize(JsonObject params, PlatformRole role) {
		var token = requiredString(params, "token");
		var principal = this.authentication.authenticateToken(token).orElseThrow(() -> new SecurityException("Session is invalid or expired"));
		if (!principal.hasRole(role)) throw new SecurityException("Insufficient role for BMS operation");
	}

	private static CreateRequest createRequest(JsonObject params) {
		return new CreateRequest(optionalInt(params, "stringIndex"), requiredString(params, "stringName"), requiredInt(params, "cellQty"),
				optionalString(params, "cellBrand"), optionalString(params, "cellModel"), number(params, "ratedCapacity", 0), number(params, "cutoffVoltage", 0),
				number(params, "floatVoltage", 0), number(params, "boostVoltage", 0), number(params, "rNew", 1450),
				number(params, "highResistanceThreshold", 0), number(params, "highTemperatureThreshold", 0), number(params, "lowVoltageThreshold", 0),
				number(params, "highVoltageThreshold", 0), requiredString(params, "serialPortId"), (int) number(params, "startTaUnitId", 1));
	}

	private static JsonObject detail(Detail detail) {
		var json = definition(detail.definition()); json.addProperty("active", detail.active()); json.addProperty("statusMessage", detail.statusMessage());
		json.add("stringData", stringData(detail.stringData()));
		var cells = new JsonArray(); detail.cells().forEach(cell -> cells.add(cell(cell))); json.add("cellsData", cells);
		return json;
	}

	private static JsonObject definition(Definition value) {
		var json = new JsonObject();
		json.addProperty("id", value.id() == null ? null : value.id().toString()); json.addProperty("stringIndex", value.stringIndex()); json.addProperty("stringKey", value.stringKey());
		json.addProperty("stringName", value.displayName()); json.addProperty("cellQty", value.cellCount()); json.addProperty("cellBrand", value.brand()); json.addProperty("cellModel", value.model());
		json.addProperty("ratedCapacity", value.capacityAh()); json.addProperty("cutoffVoltage", value.cutoffVoltage()); json.addProperty("floatVoltage", value.floatVoltage()); json.addProperty("boostVoltage", value.boostVoltage());
		json.addProperty("rNew", value.ratedResistanceUohm()); json.addProperty("highResistanceThreshold", value.highResistanceThreshold()); json.addProperty("highTemperatureThreshold", value.highTemperatureThreshold());
		json.addProperty("lowVoltageThreshold", value.lowVoltageThreshold()); json.addProperty("highVoltageThreshold", value.highVoltageThreshold()); json.addProperty("serialPortId", value.bridgeId()); json.addProperty("startTaUnitId", value.startTaUnitId());
		return json;
	}

	private static JsonObject stringData(StringData value) {
		var json = new JsonObject(); add(json, "ambientTemperature", value.ambientTemperature()); add(json, "stringCurrent", value.stringCurrent()); add(json, "stringSoC", value.stringSoC()); add(json, "stringSoH", value.stringSoH());
		add(json, "stringVoltage", value.stringVoltage()); add(json, "avgVoltage", value.avgVoltage()); add(json, "avgTemperature", value.avgTemperature()); add(json, "avgResistance", value.avgResistance());
		add(json, "maxVoltage", value.maxVoltage()); add(json, "maxVoltageCellIndex", value.maxVoltageCellIndex()); add(json, "minVoltage", value.minVoltage()); add(json, "minVoltageCellIndex", value.minVoltageCellIndex());
		add(json, "maxTemperature", value.maxTemperature()); add(json, "maxTemperatureCellIndex", value.maxTemperatureCellIndex()); add(json, "minTemperature", value.minTemperature()); add(json, "minTemperatureCellIndex", value.minTemperatureCellIndex());
		add(json, "maxResistance", value.maxResistance()); add(json, "maxResistanceCellIndex", value.maxResistanceCellIndex()); add(json, "minResistance", value.minResistance()); add(json, "minResistanceCellIndex", value.minResistanceCellIndex());
		return json;
	}

	private static JsonObject cell(CellData value) { var json = new JsonObject(); json.addProperty("cellId", value.cellId()); add(json, "voltage", value.voltage()); add(json, "temperature", value.temperature()); add(json, "internalResistance", value.internalResistance()); add(json, "soc", value.soc()); add(json, "soh", value.soh()); add(json, "ir", value.ir()); return json; }
	private static void add(JsonObject json, String key, Number value) { if (value == null) json.add(key, com.google.gson.JsonNull.INSTANCE); else json.addProperty(key, value); }
	private static String requiredString(JsonObject params, String key) { var value = optionalString(params, key); if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + key); return value; }
	private static String optionalString(JsonObject params, String key) { return !params.has(key) || params.get(key).isJsonNull() ? null : params.get(key).getAsString(); }
	private static int requiredInt(JsonObject params, String key) { if (!params.has(key)) throw new IllegalArgumentException("Missing " + key); return params.get(key).getAsInt(); }
	private static Integer optionalInt(JsonObject params, String key) { return !params.has(key) || params.get(key).isJsonNull() ? null : params.get(key).getAsInt(); }
	private static double number(JsonObject params, String key, double fallback) { return !params.has(key) || params.get(key).isJsonNull() ? fallback : params.get(key).getAsDouble(); }
}
