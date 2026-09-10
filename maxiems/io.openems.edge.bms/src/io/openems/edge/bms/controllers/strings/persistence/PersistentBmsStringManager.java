package io.openems.edge.bms.controllers.strings.persistence;

import io.openems.edge.bms.contracts.strings.StringRepository;

import java.util.List;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.openems.edge.bms.controllers.strings.lifecycle.BmsStringLifecycle;
import io.openems.edge.bms.contracts.strings.BmsStringManager;
import io.openems.edge.bms.model.strings.BmsStringModels.Definition;

/** Keeps PostgreSQL metadata synchronized with the core-owned OSGi lifecycle. */
@Component(name = "io.openems.edge.bms.platform.strings.PersistentBmsStringManager", service = BmsStringManager.class)
public class PersistentBmsStringManager implements BmsStringManager {
	private final Logger log = LoggerFactory.getLogger(PersistentBmsStringManager.class);

	@Reference
	private BmsStringLifecycle lifecycle;
	@Reference
	private StringRepository repository;

	@Activate
	protected void activate() {
		try {
			this.reconcile();
		} catch (Exception e) {
			// Runtime components must remain available when optional PostgreSQL is down.
			// The next string mutation or calibration create retries synchronization.
			this.log.warn("Unable to reconcile BMS string metadata with PostgreSQL during activation", e);
		}
	}

	@Override
	public synchronized Definition create(Definition request) throws Exception {
		var created = this.lifecycle.create(request);
		try {
			this.repository.synchronize(created);
			return created;
		} catch (Exception persistenceError) {
			try {
				this.lifecycle.delete(created.stringIndex());
			} catch (Exception rollbackError) {
				persistenceError.addSuppressed(rollbackError);
			}
			throw persistenceError;
		}
	}

	@Override
	public synchronized Definition update(Definition request) throws Exception {
		var previous = this.lifecycle.get(request.stringIndex());
		var updated = this.lifecycle.update(request);
		try {
			this.repository.synchronize(updated);
			return updated;
		} catch (Exception persistenceError) {
			try {
				this.lifecycle.update(previous);
			} catch (Exception rollbackError) {
				persistenceError.addSuppressed(rollbackError);
			}
			throw persistenceError;
		}
	}

	@Override
	public synchronized List<Definition> list() throws Exception {
		return this.lifecycle.list();
	}

	@Override
	public synchronized Definition get(int stringIndex) throws Exception {
		return this.lifecycle.get(stringIndex);
	}

	@Override
	public synchronized void reconcile() throws Exception {
		for (var definition : this.lifecycle.list()) {
			this.repository.synchronize(definition);
		}
	}

	@Override
	public synchronized void delete(int stringIndex) throws Exception {
		var previous = this.lifecycle.get(stringIndex);
		// Reconcile first so legacy rows with NULL required fields can still be
		// deleted without map() silently manufacturing zero values.
		var persisted = this.repository.synchronize(previous);
		this.lifecycle.delete(stringIndex);
		try {
			this.repository.delete(persisted);
		} catch (Exception persistenceError) {
			try {
				this.lifecycle.create(previous);
			} catch (Exception rollbackError) {
				persistenceError.addSuppressed(rollbackError);
			}
			throw persistenceError;
		}
	}

	@Override
	public void reconcileCalculator(Definition definition) throws Exception {
		this.lifecycle.reconcileCalculator(definition);
	}
}
