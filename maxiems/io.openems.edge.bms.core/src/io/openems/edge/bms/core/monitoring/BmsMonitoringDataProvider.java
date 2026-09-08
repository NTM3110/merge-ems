package io.openems.edge.bms.core.monitoring;

import io.openems.edge.common.component.OpenemsComponent;

/** Atomic runtime boundary consumed by API, Modbus, persistence and alarms. */
public interface BmsMonitoringDataProvider extends OpenemsComponent {

	String stringKey();

	BmsMonitoringFrame latestFrame();
}
