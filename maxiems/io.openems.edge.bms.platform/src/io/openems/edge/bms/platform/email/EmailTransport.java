package io.openems.edge.bms.platform.email;

import java.io.IOException;

interface EmailTransport {
	void send(EmailAlertService.Settings settings, String password, String subject, String body) throws IOException;
}
