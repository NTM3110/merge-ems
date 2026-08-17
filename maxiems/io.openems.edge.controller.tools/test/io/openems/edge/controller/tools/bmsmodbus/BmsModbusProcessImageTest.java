package io.openems.edge.controller.tools.bmsmodbus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.net.InetAddress;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.Test;

import com.ghgande.j2mod.modbus.procimg.IllegalAddressException;
import com.ghgande.j2mod.modbus.msg.ReadInputRegistersRequest;
import com.ghgande.j2mod.modbus.msg.ReadInputRegistersResponse;
import com.ghgande.j2mod.modbus.io.ModbusTCPTransaction;
import com.ghgande.j2mod.modbus.net.TCPMasterConnection;
import com.ghgande.j2mod.modbus.slave.ModbusSlave;
import com.ghgande.j2mod.modbus.slave.ModbusSlaveFactory;

import io.openems.common.test.TestUtils;
import io.openems.edge.bms.core.calculation.BmsStringSnapshot;

public class BmsModbusProcessImageTest {

	@Test
	public void shouldTranslateWorkbookAddressesAndScaleValues() throws Exception {
		var image = new BmsModbusProcessImage(() -> Map.of(1, snapshot()));
		assertEquals(1450, image.getInputRegister(1000).getValue());
		assertEquals(2801, image.getInputRegister(1300).getValue());
		assertEquals(253, image.getInputRegister(1600).getValue());
		assertEquals(55, image.getInputRegister(1900).getValue());
		assertEquals(91, image.getInputRegister(2200).getValue());
		assertEquals(0xffe2, image.getInputRegister(3000).getValue()); // -3.0 A
		assertEquals(731, image.getInputRegister(3200).getValue());
		assertEquals(11234, image.getInputRegister(3400).getValue());
	}

	@Test
	public void shouldCoverCell110AndStringStride() throws Exception {
		var image = new BmsModbusProcessImage(() -> Map.of(1, snapshot(), 2, snapshot()));
		assertEquals(BmsModbusRegisterMapper.UNAVAILABLE, image.getInputRegister(1109).getValue());
		assertEquals(1450, image.getInputRegister(11_000).getValue());
	}

	@Test
	public void shouldUseSentinelAndBinaryAlarm() throws Exception {
		var base = snapshot();
		var cells = new LinkedHashMap<>(base.cells());
		cells.put(1, new BmsStringSnapshot.Cell(1, null, null, null, null, null, null, "missing"));
		var warning = copy(base, cells, "tc communication failed");
		var image = new BmsModbusProcessImage(() -> Map.of(1, warning));
		assertEquals(BmsModbusRegisterMapper.UNAVAILABLE, image.getInputRegister(1300).getValue());
		assertEquals(1, image.getInputRegister(5000).getValue());
	}

	@Test
	public void shouldReserveSentinelForUnavailableValues() throws Exception {
		var base = snapshot();
		var negativeTenthAmp = new BmsStringSnapshot(base.generation(), base.sequence(), base.capturedAt(),
				base.configuredCellCount(), base.ambientTemperature(), -0.1, base.currentMeasuredAt(),
				base.currentQuality(), base.currentWarning(), base.stringSoc(), base.stringSoh(), base.stringVoltage(),
				base.averageVoltage(), base.averageTemperature(), base.averageResistance(), base.maxVoltage(),
				base.maxVoltageCellIndex(), base.minVoltage(), base.minVoltageCellIndex(), base.maxTemperature(),
				base.maxTemperatureCellIndex(), base.minTemperature(), base.minTemperatureCellIndex(), base.maxResistance(),
				base.maxResistanceCellIndex(), base.minResistance(), base.minResistanceCellIndex(), base.cells(),
				base.stringWarning());
		var image = new BmsModbusProcessImage(() -> Map.of(1, negativeTenthAmp));

		assertEquals(BmsModbusRegisterMapper.UNAVAILABLE, image.getInputRegister(3000).getValue());
	}

	@Test
	public void shouldServeFc4UsingTheConfiguredUnitId() throws Exception {
		var port = TestUtils.findRandomOpenPortOnAllLocalInterfaces();
		ModbusSlave slave = null;
		TCPMasterConnection connection = null;
		try {
			slave = ModbusSlaveFactory.createTCPSlave(port, 1);
			slave.addProcessImage(7, new BmsModbusProcessImage(() -> Map.of(1, snapshot())));
			slave.open();

			connection = new TCPMasterConnection(InetAddress.getLoopbackAddress());
			connection.setPort(port);
			connection.connect();
			var request = new ReadInputRegistersRequest(1300, 1);
			request.setUnitID(7);
			var transaction = new ModbusTCPTransaction(connection);
			transaction.setRequest(request);
			transaction.execute();
			var response = (ReadInputRegistersResponse) transaction.getResponse();

			assertEquals(2801, response.getRegisters()[0].getValue());
		} finally {
			if (connection != null) {
				connection.close();
			}
			if (slave != null) {
				slave.close();
			}
		}
	}

	@Test
	public void shouldRejectUnmappedAndWritableRegisters() {
		var image = new BmsModbusProcessImage(() -> Map.of(1, snapshot()));
		assertThrows(IllegalAddressException.class, () -> image.getInputRegister(0));
		assertThrows(IllegalAddressException.class, () -> image.getInputRegisterRange(1000, 126));
		assertThrows(IllegalAddressException.class, () -> image.getRegister(1000));
	}

	private static BmsStringSnapshot snapshot() {
		var cells = new LinkedHashMap<Integer, BmsStringSnapshot.Cell>();
		cells.put(1, new BmsStringSnapshot.Cell(1, 2.801, 25.3, 1450, 55.0, 91.0, null, null));
		return new BmsStringSnapshot(UUID.randomUUID(), 1, 1, 110, 22.1, -3.0, 1L,
				BmsStringSnapshot.CurrentQuality.FRESH, null, 73.1, 92.5, 11.234, 2.801, 25.3, 1450.0,
				2.801, 1, 2.7, 2, 25.3, 1, 20.0, 2, 1450, 1, 1200, 2, cells, null);
	}

	private static BmsStringSnapshot copy(BmsStringSnapshot value, Map<Integer, BmsStringSnapshot.Cell> cells,
			String warning) {
		return new BmsStringSnapshot(value.generation(), value.sequence(), value.capturedAt(),
				value.configuredCellCount(), value.ambientTemperature(), value.stringCurrent(), value.currentMeasuredAt(),
				value.currentQuality(), value.currentWarning(), value.stringSoc(), value.stringSoh(), value.stringVoltage(),
				value.averageVoltage(), value.averageTemperature(), value.averageResistance(), value.maxVoltage(),
				value.maxVoltageCellIndex(), value.minVoltage(), value.minVoltageCellIndex(), value.maxTemperature(),
				value.maxTemperatureCellIndex(), value.minTemperature(), value.minTemperatureCellIndex(), value.maxResistance(),
				value.maxResistanceCellIndex(), value.minResistance(), value.minResistanceCellIndex(), cells, warning);
	}
}
