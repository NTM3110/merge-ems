package io.openems.edge.bms.core.auth;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;

/**
 * First-release local BMS account: admin/admin by default, session tokens only
 * in memory, and a configuration-backed password change. Replaceable later by
 * a platform authentication provider.
 */
@Component(service = BmsSimpleAuthentication.class, immediate = true, name = BmsSimpleAuthentication.COMPONENT_NAME)
@Designate(ocd = BmsSimpleAuthConfig.class)
public class BmsSimpleAuthentication {

	static final String COMPONENT_NAME = "Controller.Bms.SimpleAuthentication";
	private static final SecureRandom RANDOM = new SecureRandom();

	private final Map<String, Instant> sessions = new ConcurrentHashMap<>();
	private volatile BmsSimpleAuthConfig config;

	@Reference
	private ConfigurationAdmin configurationAdmin;

	@Activate
	@Modified
	protected void activate(BmsSimpleAuthConfig config) {
		this.config = config;
		this.sessions.clear();
	}

	public String login(String username, char[] password) {
		var current = this.config;
		if (current == null || !constantTimeEquals(current.username(), username) || !constantTimeEquals(current.password(), new String(password))) {
			return null;
		}
		var bytes = new byte[32]; RANDOM.nextBytes(bytes);
		var token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		this.sessions.put(token, Instant.now().plusSeconds(Math.max(1, current.sessionLifetimeMinutes()) * 60L));
		return token;
	}

	public boolean isAuthenticated(String token) {
		if (token == null || token.isBlank()) return false;
		var expiry = this.sessions.get(token);
		if (expiry == null) return false;
		if (expiry.isAfter(Instant.now())) return true;
		this.sessions.remove(token);
		return false;
	}

	public void logout(String token) {
		if (token != null) this.sessions.remove(token);
	}

	public synchronized boolean changePassword(String token, char[] oldPassword, char[] newPassword) throws Exception {
		if (!this.isAuthenticated(token) || newPassword.length < 4 || !constantTimeEquals(this.config.password(), new String(oldPassword))) return false;
		var configuration = this.configurationAdmin.getConfiguration(COMPONENT_NAME, "?");
		var properties = configuration.getProperties();
		var updated = new java.util.Hashtable<String, Object>();
		if (properties != null) for (var key = properties.keys(); key.hasMoreElements();) {
			var name = key.nextElement(); updated.put(name, properties.get(name));
		}
		updated.put("username", this.config.username());
		updated.put("password", new String(newPassword));
		updated.put("sessionLifetimeMinutes", this.config.sessionLifetimeMinutes());
		configuration.update(updated);
		this.sessions.clear();
		return true;
	}

	private static boolean constantTimeEquals(String expected, String actual) {
		if (expected == null || actual == null) return false;
		return MessageDigest.isEqual(expected.getBytes(java.nio.charset.StandardCharsets.UTF_8), actual.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}
}
