package io.openems.edge.controller.tools.bmsmodbus;

import static org.osgi.service.component.annotations.ReferenceCardinality.MULTIPLE;
import static org.osgi.service.component.annotations.ReferencePolicy.DYNAMIC;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.ConfigurationPolicy;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.ghgande.j2mod.modbus.slave.ModbusSlave;
import com.ghgande.j2mod.modbus.slave.ModbusSlaveFactory;

import io.openems.edge.bms.core.calculation.BmsStringCalculator;
import io.openems.edge.bms.core.calculation.BmsStringSnapshot;
import io.openems.edge.bms.core.monitoring.BmsMonitoringDataProvider;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame;
import io.openems.edge.common.component.AbstractOpenemsComponent;
import io.openems.edge.common.component.OpenemsComponent;
import io.openems.edge.controller.api.Controller;

/** Read-only Modbus/TCP projection of immutable BMS calculator snapshots. */
@Designate(ocd = Config.class, factory = true)
@Component(name = "Controller.Bms.ModbusTcp", immediate = true, configurationPolicy = ConfigurationPolicy.REQUIRE)
public class ControllerBmsModbusTcpImpl extends AbstractOpenemsComponent implements OpenemsComponent, Controller {
	private static final Logger LOG = LoggerFactory.getLogger(ControllerBmsModbusTcpImpl.class);
	private static final Pattern CALCULATOR_ID = Pattern.compile("ctrlBmsHuasuCalc-str(\\d+)");
	private final Map<Integer, BmsStringCalculator> calculators = new ConcurrentHashMap<>();
	private final Map<BmsMonitoringDataProvider, Integer> monitoringProviders = new ConcurrentHashMap<>();
	private final BmsModbusProcessImage processImage = new BmsModbusProcessImage(this::snapshots,
			this::monitoringFrames);
	private ModbusSlave slave;

	public ControllerBmsModbusTcpImpl() {
		super(OpenemsComponent.ChannelId.values(), Controller.ChannelId.values());
	}

	@Activate
	protected synchronized void activate(ComponentContext context, Config config) {
		super.activate(context, config.id(), config.alias(), config.enabled());
		this.start(config);
	}

	@Modified
	protected synchronized void modified(ComponentContext context, Config config) {
		this.stop();
		super.modified(context, config.id(), config.alias(), config.enabled());
		this.start(config);
	}

	@Deactivate
	protected synchronized void deactivate() {
		this.stop();
		super.deactivate();
	}

	@Reference(cardinality = MULTIPLE, policy = DYNAMIC)
	protected void addCalculator(BmsStringCalculator calculator) {
		var matcher = CALCULATOR_ID.matcher(calculator.id());
		if (matcher.matches()) this.calculators.put(Integer.parseInt(matcher.group(1)), calculator);
	}

	protected void removeCalculator(BmsStringCalculator calculator) {
		this.calculators.values().removeIf(value -> value == calculator);
	}

	@Reference(service = BmsMonitoringDataProvider.class, cardinality = MULTIPLE, policy = DYNAMIC)
	protected void addMonitoringProvider(BmsMonitoringDataProvider provider) {
		var matcher = Pattern.compile("str(\\d+)").matcher(provider.stringKey());
		if (matcher.matches()) this.monitoringProviders.put(provider, Integer.parseInt(matcher.group(1)));
	}

	protected void removeMonitoringProvider(BmsMonitoringDataProvider provider) {
		this.monitoringProviders.remove(provider);
	}

	/** The listener is event-driven; controller scheduling must not poll BMS data. */
	@Override
	public void run() {
		// Snapshots are read only when an FC4 request arrives.
	}

	private void start(Config config) {
		if (!config.enabled()) return;
		if (config.port() < 1 || config.port() > 65535 || config.unitId() < 1 || config.unitId() > 247) {
			LOG.error("BMS Modbus/TCP server has invalid port [{}] or unit-ID [{}]", config.port(), config.unitId());
			return;
		}
		try {
			this.slave = ModbusSlaveFactory.createTCPSlave(null, config.port(), 10, false, 60);
			this.slave.addProcessImage(config.unitId(), this.processImage);
			this.slave.open();
			LOG.info("BMS Modbus/TCP server listening on port {} with unit-ID {}", config.port(), config.unitId());
		} catch (Exception e) {
			LOG.error("Unable to bind BMS Modbus/TCP server on port " + config.port(), e);
			this.slave = null;
		}
	}

	private void stop() {
		if (this.slave == null) return;
		try {
			this.slave.close();
		} catch (Exception e) {
			LOG.warn("Unable to close BMS Modbus/TCP server", e);
		} finally {
			this.slave = null;
		}
	}

	private Map<Integer, BmsStringSnapshot> snapshots() {
		var result = new HashMap<Integer, BmsStringSnapshot>();
		this.calculators.forEach((index, calculator) -> {
			result.put(index, calculator.latestSnapshot());
		});
		return result;
	}

	Map<Integer, BmsMonitoringFrame> monitoringFrames() {
		var result = new HashMap<Integer, BmsMonitoringFrame>();
		var ambiguous = new java.util.HashSet<Integer>();
		this.monitoringProviders.forEach((provider, index) -> {
			if (result.containsKey(index)) {
				ambiguous.add(index);
				return;
			}
			var frame = provider.latestFrame();
			if (frame != null && !provider.stringKey().equals(frame.stringKey())) {
				ambiguous.add(index);
				return;
			}
			result.put(index, frame);
		});
		ambiguous.forEach(result::remove);
		return result;
	}
}
