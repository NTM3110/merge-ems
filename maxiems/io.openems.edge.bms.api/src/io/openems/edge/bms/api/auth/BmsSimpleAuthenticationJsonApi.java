package io.openems.edge.bms.api.auth;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import com.google.gson.JsonObject;

import io.openems.common.jsonrpc.base.GenericJsonrpcResponseSuccess;
import io.openems.edge.common.jsonapi.JsonApi;
import io.openems.edge.common.jsonapi.JsonApiBuilder;
import io.openems.edge.bms.core.auth.BmsSimpleAuthentication;

/** WebSocket login API for the temporary local BMS admin account. */
@Component(property = "entry=edge.websocket.root")
public class BmsSimpleAuthenticationJsonApi implements JsonApi {

	public static final String LOGIN = "bms.login";
	public static final String LOGOUT = "bms.logout";
	public static final String CHANGE_PASSWORD = "bms.changePassword";

	@Reference
	private BmsSimpleAuthentication authentication;

	@Override
	public void buildJsonApiRoutes(JsonApiBuilder builder) {
		builder.handleRequest(LOGIN, call -> {
			var params = call.getRequest().getParams();
			var token = this.authentication.login(required(params, "username"), required(params, "password").toCharArray());
			if (token == null) throw new SecurityException("Invalid username or password");
			var result = new JsonObject(); result.addProperty("token", token); result.addProperty("username", "admin");
			return new GenericJsonrpcResponseSuccess(call.getRequest().getId(), result);
		});
		builder.handleRequest(LOGOUT, call -> {
			this.authentication.logout(required(call.getRequest().getParams(), "token"));
			return new GenericJsonrpcResponseSuccess(call.getRequest().getId());
		});
		builder.handleRequest(CHANGE_PASSWORD, call -> {
			var params = call.getRequest().getParams();
			if (!this.authentication.changePassword(required(params, "token"), required(params, "oldPassword").toCharArray(), required(params, "newPassword").toCharArray())) {
				throw new SecurityException("Password change was rejected");
			}
			return new GenericJsonrpcResponseSuccess(call.getRequest().getId());
		});
	}

	private static String required(JsonObject params, String key) {
		if (!params.has(key) || params.get(key).isJsonNull() || params.get(key).getAsString().isBlank()) throw new IllegalArgumentException("Missing " + key);
		return params.get(key).getAsString();
	}
}
