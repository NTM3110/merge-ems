import { browser } from "$app/environment";
import { openemsRpc } from "$lib/services/openems-rpc";

export type DischargeEventStatus = "PENDING" | "RUNNING" | "STOPPED" | "SUCCESS" | "FAILED" | "CHARGE_DETECTED";
export type DischargeEventType = "BASELINE_CALIBRATION" | "SOH_CHECK";
export type DischargeCurrentDirection = "NEGATIVE" | "POSITIVE";
export type DischargeCurrentProvenance = "EVENT_DIRECTION" | "LEGACY_UNKNOWN";
export type BaselineCapacitySource = "MEASURED_AH" | "BASELINE_EVENT" | "NOMINAL_CAPACITY";

export interface DischargeEvent {
  id: number;
  strId: string;
  eventType: DischargeEventType;
  baselineEventId: number | null;
  current: number | null;
  rawCurrentA?: number | null;
  domainCurrentA?: number | null;
  currentDirection?: DischargeCurrentDirection | null;
  currentProvenance?: DischargeCurrentProvenance;
  usedAh: number | null;
  baselineUsedAh: number | null;
  baselineReferenceAh: number | null;
  nominalCapacityAh: number | null;
  baselineCapacitySource: BaselineCapacitySource | null;
  computedSoh: number | null;
  vcutoffSocPct: number | null;
  endpointReached: boolean;
  startedFull: boolean;
  activeBaseline: boolean;
  automaticMode: boolean;
  automaticStartCurrentA: number | null;
  automaticStopCurrentA?: number | null;
  sampleIntervalSeconds: number;
  timeScaleFactor: number;
  status: DischargeEventStatus;
  failureReason: string | null;
  startTime: string;
  endTime: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface DischargeCalibrationConfig {
  id: number;
  dischargeCurrentDirection: DischargeCurrentDirection;
  automaticMode: boolean;
  automaticStartCurrentA: number;
  automaticStopCurrentA: number;
  sampleIntervalSeconds: number;
  timeScaleFactor: number;
  invalidSampleLimit: number;
  risingVoltageSampleLimit: number;
  updatedAt: string | null;
}

export interface DischargeSample {
  id: number;
  eventId: number;
  strId: string;
  sampleTime: string;
  avgVoltageV: number | null;
  currentA: number | null;
  rawCurrentA?: number | null;
  domainCurrentA?: number | null;
  currentDirection?: DischargeCurrentDirection | null;
  currentProvenance?: DischargeCurrentProvenance;
  sampleValid?: boolean | null;
  deltaSeconds: number | null;
  usedAh: number | null;
  temperatureC: number | null;
}

export interface SocVoltageCurvePoint {
  id: number;
  strId: string;
  sourceEventId: number;
  socPct: number;
  voltageV: number;
  sampleCount: number;
  active: boolean;
  createdAt: string;
}

const TOKEN_KEY = "maxiems-platform-token";

async function rpc<T>(method: string, params: Record<string, unknown> = {}): Promise<T> {
	const token = browser ? sessionStorage.getItem(TOKEN_KEY) : null;
	if (!token) throw new Error("Your session has expired. Please sign in again.");
	return openemsRpc<Record<string, unknown>>(method, { ...params, token }) as Promise<T>;
}

function stringIndex(strId: string): number {
  const match = /^str(\d+)$/.exec(strId);
  if (!match) throw new Error(`Invalid BMS string ID: ${strId}`);
  return Number(match[1]);
}

export function loadDischargeEvents(): Promise<DischargeEvent[]> {
  return rpc<{ events?: DischargeEvent[] }>("bms.tools.discharge.list").then(response => response.events ?? []);
}

export function loadDischargeCalibrationConfig(): Promise<DischargeCalibrationConfig> {
  return rpc<DischargeCalibrationConfig>("bms.tools.discharge.getConfig");
}

export function saveDischargeCalibrationConfig(
  dischargeCurrentDirection: DischargeCurrentDirection,
  automaticMode: boolean,
  automaticStartCurrentA: number,
  automaticStopCurrentA: number,
  sampleIntervalSeconds: number,
  timeScaleFactor: number,
  invalidSampleLimit: number,
  risingVoltageSampleLimit: number,
): Promise<DischargeCalibrationConfig> {
  return rpc<DischargeCalibrationConfig>("bms.tools.discharge.saveConfig", {
    dischargeCurrentDirection,
    automaticMode,
    automaticStartCurrentA,
    automaticStopCurrentA,
    sampleIntervalSeconds,
    timeScaleFactor,
    invalidSampleLimit,
    risingVoltageSampleLimit,
  });
}

export function createDischargeEvent(
  strId: string,
  startTime: Date,
  ratedCapacityAh: number | null,
  automaticMode: boolean,
  automaticStartCurrentA: number,
  eventType: DischargeEventType,
  baselineCapacitySource: BaselineCapacitySource,
): Promise<void> {
  return rpc<Record<string, unknown>>("bms.tools.discharge.create", {
    stringIndex: stringIndex(strId),
    startTime: startTime.toISOString(),
    automaticMode,
    automaticStartCurrentA,
    eventType,
    ratedCapacityAh,
  }).then(() => undefined);
}

export function stopDischargeEvent(id: number): Promise<void> {
  return rpc<Record<string, unknown>>("bms.tools.discharge.stop", { id }).then(() => undefined);
}

export function deleteDischargeEvent(id: number): Promise<void> {
  return rpc<Record<string, unknown>>("bms.tools.discharge.delete", { id }).then(() => undefined);
}

export function activateBaselineEvent(strId: string, id: number): Promise<void> {
  return rpc<Record<string, unknown>>("bms.tools.discharge.activateBaseline", { stringIndex: stringIndex(strId), id }).then(() => undefined);
}

export function loadDischargeSamples(eventId: number): Promise<DischargeSample[]> {
  return rpc<{ samples?: DischargeSample[] }>("bms.tools.discharge.samples", { eventId }).then(response => response.samples ?? []);
}

export function loadSocVoltageCurve(strId: string): Promise<SocVoltageCurvePoint[]> {
  return rpc<{ points?: SocVoltageCurvePoint[] }>("bms.tools.discharge.curve", { stringIndex: stringIndex(strId) }).then(response => response.points ?? []);
}

export function promoteSocVoltageCurve(strId: string, sourceEventId: number): Promise<void> {
  return rpc<Record<string, unknown>>("bms.tools.discharge.promoteCurve", { stringIndex: stringIndex(strId), sourceEventId }).then(() => undefined);
}
