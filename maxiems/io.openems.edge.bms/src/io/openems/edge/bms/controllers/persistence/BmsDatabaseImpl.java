package io.openems.edge.bms.controllers.persistence;

import java.sql.Connection;
import java.sql.SQLException;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.metatype.annotations.Designate;
import org.postgresql.Driver;
import org.postgresql.ds.PGSimpleDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.zaxxer.hikari.HikariDataSource;

@Component(name = "io.openems.edge.bms.platform.persistence.BmsDatabaseImpl", service = BmsDatabase.class, immediate = true)
@Designate(ocd = Config.class)
public class BmsDatabaseImpl implements BmsDatabase {

	private final Logger log = LoggerFactory.getLogger(BmsDatabaseImpl.class);
	private volatile HikariDataSource dataSource;
	private volatile boolean available;

	@Activate
	@Modified
	protected synchronized void activate(Config config) {
		this.closeDataSource();
		try {
			if (!Driver.isRegistered()) {
				Driver.register();
			}
			var user = config.pgUser();
			var password = config.pgPassword();
			// Older MaxiEMS launches may have an unconfigured generated ConfigAdmin
			// record, which supplies the historical "maxiems"/blank defaults even
			// though this repository is configured for the local postgres/admin setup.
			if ("maxiems".equals(user) && password.isBlank()) {
				user = "postgres";
				password = "admin";
				this.log.warn("Using the local PostgreSQL fallback credentials because no BMS database credentials were configured.");
			}

			var source = new PGSimpleDataSource();
			source.setServerNames(new String[] { config.pgHost() });
			source.setPortNumbers(new int[] { config.pgPort() });
			source.setDatabaseName(config.database());
			source.setUser(user);
			if (!password.isBlank()) {
				source.setPassword(password);
			}

			var pool = new HikariDataSource();
			pool.setDataSource(source);
			pool.setMaximumPoolSize(config.connectionPoolSize());
			pool.setPoolName("maxiems-bms");
			this.dataSource = pool;
			BmsSchema.migrate(pool);
			// Keep feature tables in the same startup path as the base schema. This
			// avoids relying on a second OSGi component activation after PostgreSQL
			// has already become available.
			FeatureSchemaMigration.migrate(this);
			this.available = true;
			this.log.info("MaxiEMS BMS PostgreSQL schemas are ready.");
		} catch (Exception e) {
			this.available = false;
			this.log.error("MaxiEMS BMS PostgreSQL is unavailable; runtime BMS channels continue without persistence.", e);
		}
	}

	@Deactivate
	protected synchronized void deactivate() {
		this.available = false;
		this.closeDataSource();
	}

	@Override
	public Connection getConnection() throws SQLException {
		var source = this.dataSource;
		if (source == null) {
			throw new SQLException("MaxiEMS BMS PostgreSQL is not configured");
		}
		return source.getConnection();
	}

	@Override
	public boolean isAvailable() {
		return this.available;
	}

	private void closeDataSource() {
		var source = this.dataSource;
		this.dataSource = null;
		if (source != null) {
			source.close();
		}
	}
}
