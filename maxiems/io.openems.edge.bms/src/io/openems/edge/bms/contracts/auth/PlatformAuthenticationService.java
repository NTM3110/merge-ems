package io.openems.edge.bms.contracts.auth;

import java.time.Instant;
import java.util.Optional;

import io.openems.edge.bms.model.auth.AuthenticatedPrincipal;

public interface PlatformAuthenticationService {

	record Login(String token, AuthenticatedPrincipal principal, Instant expiresAt) {
	}

	Optional<Login> authenticate(String username, char[] password);

	boolean isAvailable();

	Optional<AuthenticatedPrincipal> authenticateToken(String token);

	boolean logout(String token);

	boolean changePassword(AuthenticatedPrincipal principal, char[] oldPassword, char[] newPassword);

	Optional<AuthenticatedPrincipal> updateName(AuthenticatedPrincipal principal, String name);
}
