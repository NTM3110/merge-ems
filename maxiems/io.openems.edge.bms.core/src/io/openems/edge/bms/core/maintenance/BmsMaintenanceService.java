package io.openems.edge.bms.core.maintenance;

import java.util.List;

import io.openems.common.exceptions.OpenemsException;

/** Exclusive, temporary diagnostic access to a configured BMS Modbus bridge. */
public interface BmsMaintenanceService {
	public record TaskStatus(String type, String state, Integer stringIndex, String bridgeId, String serialPort,
			boolean running, Integer currentId, Integer nextId, List<Integer> activeIds, List<Integer> missingIds,
			List<Integer> activatedIds, List<Integer> notActivatedIds, Integer transformerRange,
			Integer calibrationSigned, Integer calibrationRaw, Double latestCurrentAmps, Integer currentSampleIndex,
			Integer successfulCurrentSamples, Boolean currentChanged, String error, List<String> output) {}

	TaskStatus status();
	TaskStatus scanIr(int stringIndex) throws OpenemsException;
	TaskStatus activateIr(int stringIndex) throws OpenemsException;
	TaskStatus tcTask(int stringIndex, String action, Integer value) throws OpenemsException;
	TaskStatus stop() throws OpenemsException;
	String wifi(String action, String ssid, String bssid, String password) throws OpenemsException;
	String gpio(String action, String settingsJson) throws OpenemsException;
}
