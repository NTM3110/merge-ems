package io.openems.edge.bms.controllers.strings.persistence;

import io.openems.edge.bms.contracts.strings.StringRepository;

import io.openems.edge.bms.model.strings.PersistentStringModels;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.lang.reflect.Field;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.Test;

import io.openems.edge.bms.controllers.strings.lifecycle.BmsStringLifecycle;
import io.openems.edge.bms.model.strings.BmsStringModels.Definition;

public class PersistentBmsStringManagerTest {

	@Test
	public void createDeletesRuntimeComponentsWhenPersistenceFails() throws Exception {
		var lifecycle = new RecordingLifecycle();
		var repository = new RecordingRepository();
		repository.failSynchronize = true;
		var manager = manager(lifecycle, repository);

		assertThrows(SQLException.class, () -> manager.create(definition("String 1", 1.85)));

		assertEquals(1, lifecycle.deleteCount);
		assertEquals(null, lifecycle.current);
	}

	@Test
	public void updateRestoresPreviousRuntimeDefinitionWhenPersistenceFails() throws Exception {
		var lifecycle = new RecordingLifecycle();
		lifecycle.current = definition("Before", 1.85);
		var repository = new RecordingRepository();
		repository.failSynchronize = true;
		var manager = manager(lifecycle, repository);

		assertThrows(SQLException.class, () -> manager.update(definition("After", 1.90)));

		assertEquals(2, lifecycle.updateCount);
		assertEquals("Before", lifecycle.current.stringName());
		assertEquals(1.85, lifecycle.current.cutoffVoltage(), 0.0001);
	}

	@Test
	public void ordinaryReadsDoNotWritePostgresql() throws Exception {
		var lifecycle = new RecordingLifecycle();
		lifecycle.current = definition("String 1", 1.85);
		var repository = new RecordingRepository();
		var manager = manager(lifecycle, repository);

		manager.list();
		manager.get(1);
		assertEquals(0, repository.synchronizeCount);

		manager.reconcile();
		assertEquals(1, repository.synchronizeCount);
	}

	@Test
	public void deleteRecreatesRuntimeComponentsWhenDatabaseDeleteFails() throws Exception {
		var lifecycle = new RecordingLifecycle();
		lifecycle.current = definition("String 1", 1.85);
		var repository = new RecordingRepository();
		repository.failDelete = true;
		var manager = manager(lifecycle, repository);

		assertThrows(SQLException.class, () -> manager.delete(1));

		assertEquals(1, lifecycle.deleteCount);
		assertEquals(1, lifecycle.createCount);
		assertEquals("String 1", lifecycle.current.stringName());
	}

	private static PersistentBmsStringManager manager(RecordingLifecycle lifecycle,
			RecordingRepository repository) throws Exception {
		var manager = new PersistentBmsStringManager();
		setField(manager, "lifecycle", lifecycle);
		setField(manager, "repository", repository);
		return manager;
	}

	private static Definition definition(String name, double cutoffVoltage) {
		return new Definition(1, name, 2, "Brand", "Model", 200, cutoffVoltage, 2.30, 2.45, 1450,
				1900, 50, 1.80, 2.50, "modbus0", 1);
	}

	private static void setField(Object target, String name, Object value) throws Exception {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static final class RecordingLifecycle extends BmsStringLifecycle {
		private Definition current;
		private int createCount;
		private int updateCount;
		private int deleteCount;

		@Override
		public synchronized Definition create(Definition request) {
			this.createCount++;
			this.current = request;
			return request;
		}

		@Override
		public synchronized Definition update(Definition request) {
			this.updateCount++;
			this.current = request;
			return request;
		}

		@Override
		public Definition get(int stringIndex) {
			return this.current;
		}

		@Override
		public List<Definition> list() {
			return this.current == null ? List.of() : List.of(this.current);
		}

		@Override
		public synchronized void delete(int stringIndex) {
			this.deleteCount++;
			this.current = null;
		}
	}

	private static final class RecordingRepository implements StringRepository {
		private boolean failSynchronize;
		private boolean failDelete;
		private int synchronizeCount;

		@Override
		public List<PersistentStringModels.Definition> list() {
			return List.of();
		}

		@Override
		public Optional<PersistentStringModels.Definition> findByIndex(int stringIndex) {
			return Optional.empty();
		}

		@Override
		public PersistentStringModels.Definition synchronize(Definition definition) throws SQLException {
			this.synchronizeCount++;
			if (this.failSynchronize) throw new SQLException("database unavailable");
			return new PersistentStringModels.Definition(UUID.randomUUID(), definition.stringIndex(), definition.id(),
					definition.stringName(), definition.cellQty(), definition.cellBrand(), definition.cellModel(),
					definition.ratedCapacity(), definition.cutoffVoltage(), definition.floatVoltage(),
					definition.boostVoltage(), definition.rNew(), definition.highResistanceThreshold(),
					definition.highTemperatureThreshold(), definition.lowVoltageThreshold(),
					definition.highVoltageThreshold(), definition.bridgeId(), definition.startTaUnitId());
		}

		@Override
		public void delete(PersistentStringModels.Definition definition) throws SQLException {
			if (this.failDelete) throw new SQLException("database delete unavailable");
		}
	}
}
