package io.openems.edge.bms.controllers.persistence;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Shared PostgreSQL access point for MaxiEMS business modules.
 *
 * <p>Runtime OpenEMS component configuration deliberately does not use this
 * database. It remains in ConfigurationAdmin.</p>
 */
public interface BmsDatabase {

	Connection getConnection() throws SQLException;

	boolean isAvailable();
}
