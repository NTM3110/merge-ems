package io.openems.edge.bms.core.maintenance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;

import com.ghgande.j2mod.modbus.Modbus;
import com.ghgande.j2mod.modbus.io.ModbusSerialTransaction;
import com.ghgande.j2mod.modbus.msg.ReadMultipleRegistersRequest;
import com.ghgande.j2mod.modbus.msg.ReadMultipleRegistersResponse;
import com.ghgande.j2mod.modbus.msg.WriteSingleRegisterRequest;
import com.ghgande.j2mod.modbus.net.SerialConnection;
import com.ghgande.j2mod.modbus.procimg.SimpleRegister;
import com.ghgande.j2mod.modbus.util.SerialParameters;

import io.openems.common.exceptions.OpenemsException;
import io.openems.edge.bms.core.strings.BmsStringLifecycle;
import io.openems.edge.bridge.modbus.api.BridgeModbusSerial;
import io.openems.edge.common.component.ComponentManager;
import io.openems.edge.common.startstop.StartStop;

/**
 * Runs the legacy diagnostic register operations only while the shared bridge
 * is stopped.  It never modifies TA, TC or calculator configurations.
 */
@Component(service = BmsMaintenanceService.class)
public class BmsMaintenanceServiceImpl implements BmsMaintenanceService {
	private static final int TC_ID = 206;
	private final ExecutorService executor = Executors.newSingleThreadExecutor();
	private final Object lock = new Object();
	private volatile Mutable status = new Mutable();
	private volatile boolean stopRequested;
	private volatile SerialConnection connection;

	@Reference private BmsStringLifecycle strings;
	@Reference private ComponentManager componentManager;

	@Deactivate
	private void deactivate() {
		this.stopRequested = true;
		this.close();
		this.executor.shutdownNow();
	}

	@Override public TaskStatus status() { synchronized (this.lock) { return this.status.snapshot(); } }
	@Override public TaskStatus scanIr(int stringIndex) throws OpenemsException { return this.start("ir-scan", stringIndex, null); }
	@Override public TaskStatus activateIr(int stringIndex) throws OpenemsException { return this.start("ir-activate", stringIndex, null); }
	@Override public TaskStatus tcTask(int stringIndex, String action, Integer value) throws OpenemsException {
		if (!List.of("tc-read-range", "tc-write-range", "tc-read-current", "tc-calibrate").contains(action)) throw new OpenemsException("Unsupported TC action");
		if ((action.equals("tc-write-range") || action.equals("tc-calibrate")) && value == null) throw new OpenemsException("A value is required");
		return this.start(action, stringIndex, value);
	}
	@Override public TaskStatus stop() throws OpenemsException { this.stopRequested = true; this.close(); synchronized (this.lock) { this.status.log("Stop requested"); return this.status.snapshot(); } }
	@Override public String wifi(String action, String ssid, String bssid, String password) throws OpenemsException {
		if (!List.of("status", "scan", "connect").contains(action)) throw new OpenemsException("Unsupported Wi-Fi action");
		var args = new ArrayList<String>(); args.add("sudo"); args.add("-n"); args.add("/usr/local/sbin/maxiems-wifi"); args.add(action);
		if ("connect".equals(action)) { if (ssid == null || ssid.isBlank() || bssid == null || bssid.isBlank()) throw new OpenemsException("SSID and BSSID are required"); args.add(ssid); args.add(bssid); }
		try { var p = new ProcessBuilder(args).redirectErrorStream(true).start(); if (password != null) { p.getOutputStream().write(password.getBytes(java.nio.charset.StandardCharsets.UTF_8)); p.getOutputStream().close(); } var out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); if (p.waitFor() != 0) throw new OpenemsException(out.isBlank() ? "Wi-Fi helper failed" : out.trim()); return out; } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new OpenemsException("Wi-Fi request interrupted"); } catch (java.io.IOException e) { throw new OpenemsException("Wi-Fi helper failed: " + e.getMessage()); }
	}
	@Override public String gpio(String action, String settingsJson) throws OpenemsException {
		if (!List.of("status", "save").contains(action)) throw new OpenemsException("Unsupported GPIO action");
		try { var p = new ProcessBuilder("sudo", "-n", "/usr/local/sbin/maxiems-gpio", action).redirectErrorStream(true).start(); if (settingsJson != null) { p.getOutputStream().write(settingsJson.getBytes(java.nio.charset.StandardCharsets.UTF_8)); p.getOutputStream().close(); } var out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); if (p.waitFor() != 0) throw new OpenemsException(out.isBlank() ? "GPIO helper failed" : out.trim()); return out; } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new OpenemsException("GPIO request interrupted"); } catch (java.io.IOException e) { throw new OpenemsException("GPIO helper failed: " + e.getMessage()); }
	}

	private TaskStatus start(String type, int stringIndex, Integer value) throws OpenemsException {
		synchronized (this.lock) {
			if (this.status.running) throw new OpenemsException("Maintenance task already running");
			io.openems.edge.bms.core.strings.BmsStringModels.Definition definition;
			try {
				definition = this.strings.get(stringIndex);
			} catch (Exception e) {
				throw new OpenemsException("Unable to resolve BMS string " + stringIndex + ": " + e.getMessage());
			}
			this.status = new Mutable(type, stringIndex, definition.bridgeId()); this.stopRequested = false;
			this.executor.submit(() -> this.run(type, definition, value));
			return this.status.snapshot();
		}
	}

	private void run(String type, io.openems.edge.bms.core.strings.BmsStringModels.Definition definition, Integer value) {
		BridgeModbusSerial bridge = null; StartStop previous = StartStop.START;
		try {
			bridge = this.componentManager.getComponent(definition.bridgeId());
			previous = bridge.getStartStop();
			bridge.setStartStop(StartStop.STOP);
			this.status.serialPort = bridge.getPortName(); this.status.log("Polling paused on bridge " + definition.bridgeId());
			this.connection = open(bridge); this.status.log("Opened exclusive serial connection");
			if (type.equals("ir-scan")) scan(definition, false);
			else if (type.equals("ir-activate")) scan(definition, true);
			else tc(type, value);
			finish(this.stopRequested ? "stopped" : "completed", null);
		} catch (Exception e) { finish(this.stopRequested ? "stopped" : "failed", e.getMessage());
		} finally { close(); if (bridge != null) try { bridge.setStartStop(previous == StartStop.STOP ? StartStop.STOP : StartStop.START); this.status.log("Bridge runtime state restored"); } catch (Exception e) { this.status.log("Bridge restore failed: " + e.getMessage()); } }
	}

	private static SerialConnection open(BridgeModbusSerial b) throws Exception {
		var p = new SerialParameters(); p.setPortName(b.getPortName()); p.setEncoding(Modbus.SERIAL_ENCODING_RTU); p.setBaudRate(b.getBaudrate()); p.setDatabits(b.getDatabits()); p.setStopbits(b.getStopbits().getValue()); p.setParity(b.getParity().getValue()); p.setEcho(false);
		var c = new SerialConnection(p); c.open(); c.setTimeout(1000); return c;
	}
	private void scan(io.openems.edge.bms.core.strings.BmsStringModels.Definition d, boolean activate) {
		for (int id=d.startTaUnitId(), end=id+d.cellQty()-1; id<=end && !this.stopRequested; id++) {
			this.status.currentId=id; this.status.nextId=id;
			Integer ir;
			try {
				ir = read(id,1,4)[2];
			} catch (Exception e) {
				this.status.missing.add(id);
				this.status.log("TA " + id + " did not respond: " + e.getMessage());
				continue;
			}
			this.status.active.add(id);
			if (ir > 0) { this.status.activated.add(id); this.status.log("TA " + id + " already activated; skipped"); continue; }
			this.status.notActivated.add(id); if (!activate) continue;
			boolean ok=false; for (int attempt=1; attempt<=3 && !this.stopRequested; attempt++) try { write(id,0x000c,0xf0f0); ok=true; break; } catch (Exception e) { this.status.log("TA " + id + " activation write " + attempt + " failed: " + e.getMessage()); sleep(500); }
			if (!ok) { this.status.log("TA " + id + " write unconfirmed; polling"); }
			long deadline=System.currentTimeMillis()+30_000; boolean activated=false; while (!this.stopRequested && System.currentTimeMillis()<deadline) { try { if (read(id,1,4)[2] > 0) { this.status.activated.add(id); this.status.log("TA " + id + " activated"); activated=true; break; } } catch (Exception ignored) {} sleep(1000); }
			if (!activated && !this.stopRequested) this.status.log("TA " + id + " activation timeout after 30 seconds");
			this.status.nextId=id+1; if (id<end) sleep(20_000);
		}
		for (int id=d.startTaUnitId(), end=id+d.cellQty()-1; id<=end; id++) if (!this.status.active.contains(id) && !this.status.missing.contains(id)) this.status.missing.add(id);
	}
	private void tc(String type, Integer value) throws Exception {
		if (type.equals("tc-read-range")) this.status.range=read(TC_ID,0x000e,1)[0];
		else if (type.equals("tc-write-range")) { write(TC_ID,0x000e,value); if (read(TC_ID,0x000e,1)[0] != value) throw new Exception("TC range verification failed"); this.status.range=value; }
		else { if (type.equals("tc-calibrate")) { int raw=value<0 ? 0x8000|Math.abs(value) : value; write(TC_ID,0x000f,raw); if (read(TC_ID,0x000f,1)[0] != raw) throw new Exception("TC calibration verification failed"); this.status.calibration=value; this.status.calibrationRaw=raw; } for (int i=1;i<=20&&!this.stopRequested;i++) { int raw=read(TC_ID,0x0003,1)[0]; int signed=(raw&0x8000)!=0?-(raw&0x7fff):raw; if (this.status.firstCurrent==null) this.status.firstCurrent=signed; else if (!this.status.firstCurrent.equals(signed)) this.status.changed=true; this.status.latestCurrent=signed/10.0; this.status.samples=i; this.status.successful++; sleep(1000); } }
	}
	private int[] read(int id,int start,int count) throws Exception { var r=new ReadMultipleRegistersRequest(start,count); r.setUnitID(id); r.setHeadless(); var t=new ModbusSerialTransaction(this.connection); t.setRequest(r); t.execute(); var x=(ReadMultipleRegistersResponse)t.getResponse(); int[] out=new int[count]; for(int i=0;i<count;i++) out[i]=x.getRegisterValue(i)&0xffff; return out; }
	private void write(int id,int register,int value) throws Exception { var r=new WriteSingleRegisterRequest(register,new SimpleRegister(value)); r.setUnitID(id); r.setHeadless(); var t=new ModbusSerialTransaction(this.connection); t.setRequest(r); t.execute(); }
	private void close() { var c=this.connection; if(c!=null) try {c.close();} catch(Exception ignored) {} finally {this.connection=null;} }
	private void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); this.stopRequested=true; } }
	private void finish(String state,String error) { synchronized(this.lock) { this.status.running=false; this.status.state=state; this.status.error=error; } }
	private static class Mutable { String type="idle",state="idle",bridgeId,serialPort,error; Integer stringIndex,currentId,nextId,range,calibration,calibrationRaw,firstCurrent,samples=0,successful=0; Double latestCurrent; boolean running,changed; List<Integer> active=new ArrayList<>(),missing=new ArrayList<>(),activated=new ArrayList<>(),notActivated=new ArrayList<>(); List<String> output=new ArrayList<>(); Mutable(){} Mutable(String t,int i,String b){type=t;stringIndex=i;bridgeId=b;running=true;state="running";} void log(String s){output.add(Instant.now()+" "+s);if(output.size()>200)output.remove(0);} TaskStatus snapshot(){return new TaskStatus(type,state,stringIndex,bridgeId,serialPort,running,currentId,nextId,List.copyOf(active),List.copyOf(missing),List.copyOf(activated),List.copyOf(notActivated),range,calibration,calibrationRaw,latestCurrent,samples,successful,changed,error,List.copyOf(output));} }
}
