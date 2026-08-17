package io.openems.edge.bms.core.auth;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@ObjectClassDefinition(name = "MaxiEMS BMS simple login")
@interface BmsSimpleAuthConfig {
	@AttributeDefinition(name = "Username")
	String username() default "admin";

	@AttributeDefinition(name = "Password", type = AttributeType.PASSWORD)
	String password() default "admin";

	@AttributeDefinition(name = "Session lifetime (minutes)")
	int sessionLifetimeMinutes() default 480;
}
