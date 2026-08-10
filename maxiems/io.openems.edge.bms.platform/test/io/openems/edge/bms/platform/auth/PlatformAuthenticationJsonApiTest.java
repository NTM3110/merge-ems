package io.openems.edge.bms.platform.auth;

import static org.junit.Assert.assertEquals;

import java.lang.reflect.Field;
import java.util.Optional;

import org.junit.Test;

import com.google.gson.JsonObject;

import io.openems.common.jsonrpc.base.GenericJsonrpcRequest;
import io.openems.common.jsonrpc.base.JsonrpcRequest;
import io.openems.common.jsonrpc.base.JsonrpcResponse;
import io.openems.edge.common.jsonapi.Call;
import io.openems.edge.common.jsonapi.JsonApiBuilder;

public class PlatformAuthenticationJsonApiTest {

	@Test
	public void readyRouteReturnsOnlyAvailabilityWithoutParameters() throws Exception {
		assertReadyResponse(true);
		assertReadyResponse(false);
	}

	private static void assertReadyResponse(boolean available) throws Exception {
		var api = new PlatformAuthenticationJsonApi();
		setAuthentication(api, new AvailableAuthenticationService(available));
		var builder = new JsonApiBuilder();
		api.buildJsonApiRoutes(builder);

		var call = new Call<JsonrpcRequest, JsonrpcResponse>(
				new GenericJsonrpcRequest(PlatformAuthenticationJsonApi.READY, new JsonObject()));
		builder.handle(call);

		var result = call.getResponse().toJsonObject().getAsJsonObject("result");
		assertEquals(1, result.size());
		assertEquals(available, result.get("ready").getAsBoolean());
	}

	private static void setAuthentication(PlatformAuthenticationJsonApi api, PlatformAuthenticationService authentication)
			throws ReflectiveOperationException {
		Field field = PlatformAuthenticationJsonApi.class.getDeclaredField("authentication");
		field.setAccessible(true);
		field.set(api, authentication);
	}

	private static final class AvailableAuthenticationService implements PlatformAuthenticationService {
		private final boolean available;

		private AvailableAuthenticationService(boolean available) {
			this.available = available;
		}

		@Override
		public Optional<Login> authenticate(String username, char[] password) {
			return Optional.empty();
		}

		@Override
		public boolean isAvailable() {
			return this.available;
		}

		@Override
		public Optional<AuthenticatedPrincipal> authenticateToken(String token) {
			return Optional.empty();
		}

		@Override
		public boolean logout(String token) {
			return false;
		}

		@Override
		public boolean changePassword(AuthenticatedPrincipal principal, char[] oldPassword, char[] newPassword) {
			return false;
		}
	}
}
