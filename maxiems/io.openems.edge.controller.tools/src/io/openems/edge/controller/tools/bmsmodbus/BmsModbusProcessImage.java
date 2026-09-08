package io.openems.edge.controller.tools.bmsmodbus;

import java.util.Map;
import java.util.function.Supplier;

import com.ghgande.j2mod.modbus.procimg.DigitalIn;
import com.ghgande.j2mod.modbus.procimg.DigitalOut;
import com.ghgande.j2mod.modbus.procimg.FIFO;
import com.ghgande.j2mod.modbus.procimg.File;
import com.ghgande.j2mod.modbus.procimg.IllegalAddressException;
import com.ghgande.j2mod.modbus.procimg.InputRegister;
import com.ghgande.j2mod.modbus.procimg.ProcessImage;
import com.ghgande.j2mod.modbus.procimg.Register;
import com.ghgande.j2mod.modbus.procimg.SimpleInputRegister;

import io.openems.edge.bms.core.calculation.BmsStringSnapshot;
import io.openems.edge.bms.core.monitoring.BmsMonitoringFrame;
import io.openems.edge.bms.core.monitoring.BmsMonitoringModbusMap;

/** Process image which deliberately implements input registers only (FC4). */
public class BmsModbusProcessImage implements ProcessImage {
	private static final int MAX_READ_COUNT = 125;
	private final Supplier<Map<Integer, BmsStringSnapshot>> snapshots;
	private final Supplier<Map<Integer, BmsMonitoringFrame>> monitoringFrames;

	public BmsModbusProcessImage(Supplier<Map<Integer, BmsStringSnapshot>> snapshots) {
		this(snapshots, Map::of);
	}

	public BmsModbusProcessImage(Supplier<Map<Integer, BmsStringSnapshot>> snapshots,
			Supplier<Map<Integer, BmsMonitoringFrame>> monitoringFrames) {
		this.snapshots = snapshots;
		this.monitoringFrames = monitoringFrames;
	}

	@Override
	public InputRegister[] getInputRegisterRange(int offset, int count) throws IllegalAddressException {
		if (count < 1 || count > MAX_READ_COUNT || offset < 0 || offset > Integer.MAX_VALUE - count) {
			throw new IllegalAddressException("Invalid input register range");
		}
		var stringIndex = BmsModbusRegisterMapper.stringIndexForOffset(offset);
		var endStringIndex = BmsModbusRegisterMapper.stringIndexForOffset(offset + count - 1);
		if (stringIndex < 1 || stringIndex != endStringIndex) {
			throw new IllegalAddressException("Input register range crosses string blocks");
		}
		var blockOffset = offset % BmsModbusRegisterMapper.STRING_STRIDE;
		var firstAddress = blockOffset + 1;
		var lastAddress = firstAddress + count - 1;
		var monitoring = BmsMonitoringModbusMap.isMonitoringAddress(firstAddress)
				&& BmsMonitoringModbusMap.isMonitoringAddress(lastAddress);
		if (BmsMonitoringModbusMap.isMonitoringAddress(firstAddress) != monitoring
				|| BmsMonitoringModbusMap.isMonitoringAddress(lastAddress) != monitoring) {
			throw new IllegalAddressException("Input register range crosses register contracts");
		}

		var result = new InputRegister[count];
		try {
			if (monitoring) {
				var frames = this.monitoringFrames.get();
				if (!frames.containsKey(stringIndex)) {
					throw new IllegalAddressException("Monitoring provider for string " + stringIndex + " is not configured");
				}
				// Capture one immutable frame reference for the complete FC4 request.
				var registers = BmsMonitoringModbusMap.registers(frames.get(stringIndex));
				for (var i = 0; i < count; i++) {
					var value = registers.get(firstAddress + i);
					if (value == null) throw new IllegalArgumentException("Unsupported BMS monitoring address "
							+ (firstAddress + i));
					result[i] = new SimpleInputRegister(value);
				}
			} else {
				var snapshots = this.snapshots.get();
				if (!snapshots.containsKey(stringIndex)) {
					throw new IllegalAddressException("String " + stringIndex + " is not configured");
				}
				var snapshot = BmsModbusRegisterMapper.snapshot(snapshots, stringIndex);
				for (var i = 0; i < count; i++) {
					var value = snapshot == null ? BmsModbusRegisterMapper.UNAVAILABLE
							: BmsModbusRegisterMapper.registerFor(snapshot, blockOffset + i);
					result[i] = new SimpleInputRegister(value);
				}
			}
		} catch (IllegalArgumentException e) {
			throw new IllegalAddressException(e.getMessage());
		}
		return result;
	}

	@Override
	public InputRegister getInputRegister(int ref) throws IllegalAddressException {
		return this.getInputRegisterRange(ref, 1)[0];
	}

	/* FC3 and all writable/bit/file functions are intentionally unsupported. */
	@Override
	public Register[] getRegisterRange(int offset, int count) throws IllegalAddressException {
		throw new IllegalAddressException("Holding registers are not supported");
	}

	@Override
	public Register getRegister(int ref) throws IllegalAddressException {
		throw new IllegalAddressException("Holding registers are not supported");
	}

	@Override
	public int getInputRegisterCount() { return 0; }
	@Override
	public DigitalOut[] getDigitalOutRange(int offset, int count) throws IllegalAddressException { throw unsupported(); }
	@Override
	public DigitalOut getDigitalOut(int ref) throws IllegalAddressException { throw unsupported(); }
	@Override
	public int getDigitalOutCount() { return 0; }
	@Override
	public DigitalIn[] getDigitalInRange(int offset, int count) throws IllegalAddressException { throw unsupported(); }
	@Override
	public DigitalIn getDigitalIn(int ref) throws IllegalAddressException { throw unsupported(); }
	@Override
	public int getDigitalInCount() { return 0; }
	@Override
	public int getRegisterCount() { return 0; }
	@Override
	public File getFile(int ref) throws IllegalAddressException { throw unsupported(); }
	@Override
	public File getFileByNumber(int ref) throws IllegalAddressException { throw unsupported(); }
	@Override
	public int getFileCount() { return 0; }
	@Override
	public FIFO getFIFO(int ref) throws IllegalAddressException { throw unsupported(); }
	@Override
	public FIFO getFIFOByAddress(int ref) throws IllegalAddressException { throw unsupported(); }
	@Override
	public int getFIFOCount() { return 0; }

	private static IllegalAddressException unsupported() {
		return new IllegalAddressException("Read-only BMS input registers only");
	}
}
