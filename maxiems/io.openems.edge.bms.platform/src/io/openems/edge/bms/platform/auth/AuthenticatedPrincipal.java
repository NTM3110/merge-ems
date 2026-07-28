package io.openems.edge.bms.platform.auth;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedPrincipal(UUID id, String username, Set<PlatformRole> roles) {

	public boolean hasRole(PlatformRole role) {
		return this.roles.contains(PlatformRole.PLATFORM_ADMIN) || this.roles.contains(role);
	}
}
