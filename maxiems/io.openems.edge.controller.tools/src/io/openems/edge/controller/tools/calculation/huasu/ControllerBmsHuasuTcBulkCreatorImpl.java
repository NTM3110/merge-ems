package io.openems.edge.controller.tools.calculation.huasu;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;

import io.openems.common.exceptions.OpenemsError;
import io.openems.common.exceptions.OpenemsError.OpenemsNamedException;
import io.openems.edge.bms.huasu.ta.BmsHuasuTa;
import io.openems.edge.bms.huasu.tc.BmsHuasuTc;
import io.openems.edge.common.channel.Doc;
import io.openems.edge.bridge.modbus.api.ModbusComponent;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.controller.api.Controller;
import io.openems.edge.bms.core.calculation.BmsStringCalculator;
import io.openems.edge.bms.core.calculation.BmsStringSnapshot;

/**
 * Calculates one existing Huasu string. TA and TC component configurations are
 * deliberately owned by the BMS core lifecycle service; this controller never
 * creates, replaces, or deletes them.
 */
@Designate(ocd = Config.class, factory = true)
@Component(name = "Controller.BmsHuasuTc.BulkCreator", immediate = true,
		configurationPolicy = ConfigurationPolicy.REQUIRE)
public class ControllerBmsHuasuTcBulkCreatorImpl extends AbstractOpenemsComponent
		implements OpenemsComponent, Controller, BmsStringCalculator {

	public enum ChannelId implements io.openems.edge.common.channel.ChannelId {
		;
		@Override
		public Doc doc() {
			return null;
		}
	}

	@Reference
	private ComponentManager componentManager;

	private final Map<Integer, SoCEngine> socEngines = new HashMap<>();
	/*
	 * Do not use the TA SoC channel itself as the initialization flag. OpenEMS
	 * channels may start at 0.0, which would skip the voltage based initial SoC
	 * and immediately run the EKF from its default state. MaxiMUC tracks this
	 * independently for every cell, so do the same here.
	 */
	private final Set<Integer> initializedSocCells = ConcurrentHashMap.newKeySet();
	private final Set<Integer> calculatedSocCells = ConcurrentHashMap.newKeySet();
	private final Set<Integer> calculatedSohCells = ConcurrentHashMap.newKeySet();
	private final Map<Integer, Double> calculatedSocValues = new ConcurrentHashMap<>();
	private final Map<Integer, Double> calculatedSohValues = new ConcurrentHashMap<>();
	/* Read by BmsStringDataReader to distinguish channel default 0.0 from data
	 * that this controller actually calculated. */
	private volatile boolean hasCalculatedSoc;
	private volatile boolean hasCalculatedSoh;
	private volatile Double calculatedStringSoc;
	private volatile Double calculatedStringSoh;
	private volatile String lastCalculationError;
	private volatile BmsStringSnapshot latestSnapshot;
	private volatile int consecutiveSnapshotFailures;
	private long snapshotSequence;
	private Config config;

	public ControllerBmsHuasuTcBulkCreatorImpl() {
		super(OpenemsComponent.ChannelId.values(), Controller.ChannelId.values(), ChannelId.values());
	}

	@Activate
	protected void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.config = config;
		this.socEngines.clear();
		this.initializedSocCells.clear();
		this.calculatedSocCells.clear();
		this.calculatedSohCells.clear();
		this.hasCalculatedSoc = false;
		this.hasCalculatedSoh = false;
		this.latestSnapshot = null;
		this.consecutiveSnapshotFailures = 0;
		this.snapshotSequence = 0;
	}

	@Modified
	protected void modified(ComponentContext context, Config config) {
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.config = config;
		this.socEngines.clear();
		this.initializedSocCells.clear();
		this.calculatedSocCells.clear();
		this.calculatedSohCells.clear();
		this.hasCalculatedSoc = false;
		this.hasCalculatedSoh = false;
		this.latestSnapshot = null;
		this.consecutiveSnapshotFailures = 0;
		this.snapshotSequence = 0;
	}

	@Deactivate
	protected void deactivate() {
		this.socEngines.clear();
		this.initializedSocCells.clear();
		this.calculatedSocCells.clear();
		this.calculatedSohCells.clear();
		this.hasCalculatedSoc = false;
		this.hasCalculatedSoh = false;
		this.latestSnapshot = null;
		this.consecutiveSnapshotFailures = 0;
		super.deactivate();
	}

	@Override
	public void run() throws OpenemsNamedException {
		/*
		 * Older installations used the default stringId="string" instance only to
		 * force controller.tools activation. The API is now a separate immediate
		 * bundle service, so keep that legacy instance idle and avoid cycle-log spam.
		 * Real per-string calculators always use the numeric string index.
		 */
		if (!this.config.stringId().matches("\\d+")) {
			return;
		}
		try {
			this.calculateNow();
		} catch (Exception e) {
			throw new OpenemsNamedException(OpenemsError.GENERIC,
					"Unable to calculate BMS string [" + this.config.stringId() + "]: " + exceptionSummary(e));
		}
	}

	/**
	 * Runs one scheduled calculation. The JSON API never invokes this method; it
	 * reads only the last immutable snapshot published at the end of this method.
	 */
	public synchronized void calculateNow() throws Exception {
		try {
			this.calculateExistingString();
			this.lastCalculationError = null;
			this.consecutiveSnapshotFailures = 0;
		} catch (Exception e) {
			this.lastCalculationError = e.getClass().getSimpleName() + ": " + e.getMessage();
			this.consecutiveSnapshotFailures++;
			throw e;
		}
	}

	private static String exceptionSummary(Exception exception) {
		var className = exception.getClass().getSimpleName();
		if (className.isBlank()) {
			className = exception.getClass().getName();
		}
		var message = exception.getMessage();
		return message == null || message.isBlank() ? className : className + ": " + message;
	}

	private void calculateExistingString() throws Exception {
		this.hasCalculatedSoc = false;
		this.hasCalculatedSoh = false;
		/* These describe the current calculation cycle, not historic channel data. */
		this.calculatedSocCells.clear();
		this.calculatedSohCells.clear();
		this.calculatedSocValues.clear();
		this.calculatedSohValues.clear();
		this.calculatedStringSoc = null;
		this.calculatedStringSoh = null;
		var tc = this.tc();
		var rawCurrent = tc.getStringCurrent().get();
		/*
		 * BmsHuasuTcImpl already converts the Modbus signed-magnitude word to a
		 * signed value in deci-amperes. Decode it exactly once in the driver; here
		 * only scale deci-amperes to amperes. This is the MaxiMUC convention.
		 */
		var hasCurrent = rawCurrent != null;
		var current = hasCurrent ? rawCurrent / 10d : 0d;
		var count = this.config.numberOfCells();
		var voltages = new Double[count];
		var temperatures = new Double[count];
		var resistances = new Double[count];
		var socs = new Double[count];
		var sohs = new Double[count];
		var availabilityWarnings = new String[count];
		var hasMeasurements = false;
		var calculatedSocCount = 0;
		var calculatedSohCount = 0;

		for (var offset = 0; offset < count; offset++) {
			var cell = offset + 1;
			BmsHuasuTa ta;
			try {
				ta = this.ta(cell);
			} catch (OpenemsNamedException missingCell) {
				// One missing TA must not prevent the remaining cells from being
				// calculated and included in the string aggregate.
				availabilityWarnings[offset] = "MISSING_COMPONENT";
				continue;
			}
			if (ta instanceof ModbusComponent modbusComponent && modbusComponent.getModbusCommunicationFailed()) {
				availabilityWarnings[offset] = "MODBUS_COMMUNICATION_FAILED";
				continue;
			}
			var voltageRaw = ta.getBatteryVoltage().get();
			var temperatureRaw = ta.getBatteryTemperature().get();
			var resistanceRaw = ta.getBatteryInternalResistance().get();
			if (voltageRaw == null && temperatureRaw == null && resistanceRaw == null) {
				continue;
			}
			hasMeasurements = true;

			if (voltageRaw != null) {
				voltages[offset] = voltageRaw / 1000d;
			}
			if (temperatureRaw != null) {
				temperatures[offset] = temperatureRaw / 10d;
			}
			if (resistanceRaw != null) {
				/* SoH is resistance-only; it must not wait for V, T or I. */
				resistances[offset] = resistanceRaw.doubleValue();
				var sohPercent = SoHEngine.updatedSoHRegular(resistances[offset], this.config.ratedResistanceUohm()) * 100d;
				ta._setBatterySoH(sohPercent);
				sohs[offset] = sohPercent;
				this.calculatedSohCells.add(cell);
				this.calculatedSohValues.put(cell, sohPercent);
				calculatedSohCount++;
			}

			/*
			 * A valid voltage alone gives a useful voltage-based SoC. Current and
			 * temperature improve it through the EKF, but neither may prevent a cell
			 * with valid voltage from being reported. This also keeps a missing TC
			 * current from invalidating an otherwise healthy string.
			 */
			if (voltages[offset] != null) {
				var estimator = this.socEngines.computeIfAbsent(cell, ignored -> new SoCEngine(
						this.config.cellCapacityAh(), this.config.cellCutoffVoltage(), this.config.cellFloatVoltage()));
				if (estimator.isUsableVoltage(voltages[offset])) {
					var useEkf = this.initializedSocCells.contains(cell) && hasCurrent
							&& temperatures[offset] != null
							&& estimator.isUsableMeasurement(voltages[offset], current, temperatures[offset]);
					var socPercent = useEkf
							? estimator.updatedSoCEKF(voltages[offset], current, temperatures[offset], 1d) * 100d
							: estimator.initialSoCFromVoltage(voltages[offset]) * 100d;
					ta._setBatterySoC(socPercent);
					socs[offset] = socPercent;
					this.initializedSocCells.add(cell);
					this.calculatedSocCells.add(cell);
					this.calculatedSocValues.put(cell, socPercent);
					calculatedSocCount++;
				}
			}
		}
		this.hasCalculatedSoc = calculatedSocCount > 0;
		this.hasCalculatedSoh = calculatedSohCount > 0;
		this.calculatedStringSoc = this.hasCalculatedSoc ? Helper.calculateStringSOC(count, socs) : null;
		this.calculatedStringSoh = this.hasCalculatedSoh ? Helper.calculateStringSOH(count, sohs) : null;
		if (hasMeasurements) {
			this.writeCalculatedTcChannels(tc, count, voltages, temperatures, resistances, socs, sohs);
		}
		// Publish all configured cell slots even if one or every device failed to
		// provide values. Missing device data is represented only on that cell.
		var stringWarning = tc instanceof ModbusComponent modbusComponent && modbusComponent.getModbusCommunicationFailed()
				? "MODBUS_COMMUNICATION_FAILED" : null;
		this.publishSnapshot(tc, rawCurrent, count, voltages, temperatures, resistances, socs, sohs,
				availabilityWarnings, stringWarning);
	}

	/** Returns the last fully completed generation through one volatile read. */
	@Override
	public BmsStringSnapshot latestSnapshot() {
		return this.latestSnapshot;
	}

	/** True only after at least one valid cell SoC calculation in the latest cycle. */
	public boolean hasCalculatedSoc() {
		return this.hasCalculatedSoc;
	}

	/** True only when this cell had a valid SoC calculation in the latest cycle. */
	public boolean hasCalculatedSoc(int cell) {
		return this.calculatedSocCells.contains(cell);
	}

	/** True only after at least one valid cell resistance-based SoH calculation in the latest cycle. */
	public boolean hasCalculatedSoh() {
		return this.hasCalculatedSoh;
	}

	/** True only when this cell had a valid resistance-based SoH calculation in the latest cycle. */
	public boolean hasCalculatedSoh(int cell) {
		return this.calculatedSohCells.contains(cell);
	}

	public int calculatedSocCellCount() {
		return this.calculatedSocCells.size();
	}

	public int calculatedSohCellCount() {
		return this.calculatedSohCells.size();
	}

	public Double calculatedSoc(int cell) {
		return this.calculatedSocValues.get(cell);
	}

	public Double calculatedSoh(int cell) {
		return this.calculatedSohValues.get(cell);
	}

	public Double calculatedStringSoc() {
		return this.calculatedStringSoc;
	}

	public Double calculatedStringSoh() {
		return this.calculatedStringSoh;
	}

	public String lastCalculationError() {
		return this.lastCalculationError;
	}

	public double cellCutoffVoltage() {
		return this.config.cellCutoffVoltage();
	}

	public double cellFloatVoltage() {
		return this.config.cellFloatVoltage();
	}

	public int ratedResistanceUohm() {
		return this.config.ratedResistanceUohm();
	}

	@Override
	public int consecutiveSnapshotFailures() {
		return this.consecutiveSnapshotFailures;
	}

	private void publishSnapshot(BmsHuasuTc tc, Integer rawCurrent, int count, Double[] voltages,
			Double[] temperatures, Double[] resistances, Double[] socs, Double[] sohs, String[] availabilityWarnings,
			String stringWarning) {
		var cells = new LinkedHashMap<Integer, BmsStringSnapshot.Cell>(count);
		for (var offset = 0; offset < count; offset++) {
			var resistance = resistances[offset] == null ? null : resistances[offset].intValue();
			var ir = resistance == null || rawCurrent == null ? null : resistance.doubleValue() * rawCurrent / 100_000d;
			var cellId = offset + 1;
			cells.put(cellId, new BmsStringSnapshot.Cell(cellId, voltages[offset], temperatures[offset], resistance,
					socs[offset], sohs[offset], ir, availabilityWarnings[offset]));
		}

		var maxVoltage = Helper.getMaxVoltageBattery(count, voltages);
		var minVoltage = Helper.getMinVoltageBattery(count, voltages);
		var maxTemperature = Helper.getMaxTemperatureBattery(count, temperatures);
		var minTemperature = Helper.getMinTemperatureBattery(count, temperatures);
		var maxResistance = Helper.getMaxResistanceBattery(count, resistances);
		var minResistance = Helper.getMinResistanceBattery(count, resistances);
		var ambientRaw = tc.getAmbientTemperature().get();

		var complete = new BmsStringSnapshot(++this.snapshotSequence, System.currentTimeMillis(), count,
				ambientRaw == null ? null : ambientRaw / 10d,
				rawCurrent == null ? null : rawCurrent / 10d,
				this.calculatedStringSoc, this.calculatedStringSoh,
				hasValue(voltages) ? Helper.calculateStringVoltage(count, voltages) : null,
				hasPositiveValue(voltages) ? finite(Helper.getAverageVoltageBattery(count, voltages)) : null,
				hasPositiveValue(temperatures) ? finite(Helper.getAverageTemperatureBattery(count, temperatures)) : null,
				hasPositiveValue(resistances) ? finite(Helper.getAverageResistanceBattery(count, resistances)) : null,
				value(maxVoltage), index(maxVoltage), value(minVoltage), index(minVoltage),
				value(maxTemperature), index(maxTemperature), value(minTemperature), index(minTemperature),
				integerValue(maxResistance), index(maxResistance), integerValue(minResistance), index(minResistance), cells,
				stringWarning);

		// This is the only publication point. Readers see the previous complete
		// generation or this complete generation, never the local work in progress.
		this.latestSnapshot = complete;
	}

	private static Double finite(double value) {
		return Double.isFinite(value) ? value : null;
	}

	private static boolean hasValue(Double[] values) {
		for (var value : values) {
			if (value != null && Double.isFinite(value)) return true;
		}
		return false;
	}

	private static boolean hasPositiveValue(Double[] values) {
		for (var value : values) {
			if (value != null && Double.isFinite(value) && value > 0) return true;
		}
		return false;
	}

	private static Double value(Helper.Result result) {
		return result.index > 0 && Double.isFinite(result.value) ? result.value : null;
	}

	private static Integer integerValue(Helper.Result result) {
		return result.index > 0 && Double.isFinite(result.value) ? (int) result.value : null;
	}

	private static Integer index(Helper.Result result) {
		return result.index > 0 ? result.index : null;
	}

	private void writeCalculatedTcChannels(BmsHuasuTc tc, int count, Double[] voltages, Double[] temperatures,
			Double[] resistances, Double[] socs, Double[] sohs) {
		var maxVoltage = Helper.getMaxVoltageBattery(count, voltages);
		var minVoltage = Helper.getMinVoltageBattery(count, voltages);
		var maxTemperature = Helper.getMaxTemperatureBattery(count, temperatures);
		var minTemperature = Helper.getMinTemperatureBattery(count, temperatures);
		var maxResistance = Helper.getMaxResistanceBattery(count, resistances);
		var minResistance = Helper.getMinResistanceBattery(count, resistances);
		if (this.calculatedStringSoc != null) tc._setStringSoC(this.calculatedStringSoc);
		if (this.calculatedStringSoh != null) tc._setStringSoH(this.calculatedStringSoh);
		tc._setStringVoltage(Helper.calculateStringVoltage(count, voltages));
		tc._setAvgVoltage(Helper.getAverageVoltageBattery(count, voltages));
		tc._setAvgTemperature(Helper.getAverageTemperatureBattery(count, temperatures));
		tc._setAvgResistance(Helper.getAverageResistanceBattery(count, resistances));
		tc._setMaxVoltage(maxVoltage.value);
		tc._setMaxVoltageCellIndex(maxVoltage.index);
		tc._setMinVoltage(minVoltage.value);
		tc._setMinVoltageCellIndex(minVoltage.index);
		tc._setMaxTemperature(maxTemperature.value);
		tc._setMaxTemperatureCellIndex(maxTemperature.index);
		tc._setMinTemperature(minTemperature.value);
		tc._setMinTemperatureCellIndex(minTemperature.index);
		tc._setMaxResistance((int) maxResistance.value);
		tc._setMaxResistanceCellIndex(maxResistance.index);
		tc._setMinResistance((int) minResistance.value);
		tc._setMinResistanceCellIndex(minResistance.index);
	}

	private BmsHuasuTc tc() throws OpenemsNamedException {
		return this.componentManager.getComponent("bmsHuasuTc-str" + this.config.stringId());
	}

	private BmsHuasuTa ta(int cell) throws OpenemsNamedException {
		return this.componentManager.getComponent("bmsHuasuTa-str" + this.config.stringId() + "-cell" + cell);
	}

}
