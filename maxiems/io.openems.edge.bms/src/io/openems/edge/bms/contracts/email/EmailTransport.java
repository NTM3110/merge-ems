package io.openems.edge.bms.contracts.email;

import io.openems.edge.bms.contracts.email.EmailAlertService;

import java.io.IOException;

public interface EmailTransport {
	void send(EmailAlertService.Settings settings, String password, String subject, String body) throws IOException;
}
