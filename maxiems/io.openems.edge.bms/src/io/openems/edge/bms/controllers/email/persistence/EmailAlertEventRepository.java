package io.openems.edge.bms.controllers.email.persistence;

import io.openems.edge.bms.contracts.email.EmailAlertService;

import java.sql.SQLException;
import java.util.List;

public interface EmailAlertEventRepository {
	List<EmailAlertService.DeliveryStatus> list() throws SQLException;
	void save(EmailAlertService.DeliveryStatus status) throws SQLException;
}
