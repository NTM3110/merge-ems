package io.openems.edge.bms.platform.email;

import java.sql.SQLException;
import java.util.List;

interface EmailAlertEventRepository {
	List<EmailAlertService.DeliveryStatus> list() throws SQLException;
	void save(EmailAlertService.DeliveryStatus status) throws SQLException;
}
