package io.openems.edge.meter.edmi;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

import io.openems.common.types.MeterType;

@ObjectClassDefinition(//
		name = "Meter EDMI", //
		description = "An EDMI meter.")
@interface Config {

	@AttributeDefinition(name = "Component-ID", description = "Unique ID of this Component")
	String id() default "edmi-meter0";

	@AttributeDefinition(name = "Alias", description = "Human-readable name of this Component; defaults to Component-ID if empty")
	String alias() default "";

	@AttributeDefinition(name = "Is enabled", description = "Is this Component enabled?")
	boolean enabled() default true;

	@AttributeDefinition(name= "Meter's serial number", description = "Serial number of this meter")
	int serial_number() default 251308613;

	@AttributeDefinition(name = "Meter's username", description = "Login username of this meter")
	String username() default "EDMI";

	@AttributeDefinition(name = "Meter's password", description = "Login password of this meter")
	String password() default "IMDEIMDE";

	@AttributeDefinition(name = "EDMI Bridge-ID", description = "ID of the EDMI Bridge")
	String bridge_id() default "edmi0";

	String webconsole_configurationFactory_nameHint() default "Meter EDMI [{id}]";
}
