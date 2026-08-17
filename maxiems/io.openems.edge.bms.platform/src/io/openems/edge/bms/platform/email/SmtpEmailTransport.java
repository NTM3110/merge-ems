package io.openems.edge.bms.platform.email;

import java.io.IOException;

import org.osgi.service.component.annotations.Component;

@Component(service = EmailTransport.class)
public class SmtpEmailTransport implements EmailTransport {
	@Override
	public void send(EmailAlertService.Settings settings, String password, String subject, String body) throws IOException {
		EmailAlertServiceImpl.send(settings, password, subject, body);
	}
}
