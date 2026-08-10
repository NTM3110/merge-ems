export type DischargeEventStatus = "PENDING" | "RUNNING" | "STOPPED" | "SUCCESS" | "FAILED" | "CHARGE_DETECTED";
export type DischargeEventType = "BASELINE_CALIBRATION" | "SOH_CHECK";
export type DischargeCurrentDirection = "NEGATIVE" | "POSITIVE";
export type BaselineCapacitySource = "MEASURED_AH" | "BASELINE_EVENT" | "NOMINAL_CAPACITY";

export interface DischargeEvent {
  id: number;
  strId: string;
  eventType: DischargeEventType;
  baselineEventId: number | null;
  current: number | null;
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

interface ApiResponse<T> {
  success: boolean;
  description?: string;
  data?: T;
}

const EVENT_URL = "/rest/discharge-event";
const CONFIG_URL = "/rest/discharge-calibration-config";
const CURVE_URL = "/rest/soc-voltage-curve";

async function requestJson<T>(url: string, options?: RequestInit): Promise<T> {
  const res = await fetch(url, options);
  const json = (await res.json()) as ApiResponse<T>;

  if (!res.ok || !json.success) {
    throw new Error(json.description || `Request failed (${res.status})`);
  }

  return (json.data ?? ([] as T)) as T;
}

export function loadDischargeEvents(): Promise<DischargeEvent[]> {
  return requestJson<DischargeEvent[]>(EVENT_URL);
}

export function loadDischargeCalibrationConfig(): Promise<DischargeCalibrationConfig> {
  return requestJson<DischargeCalibrationConfig>(CONFIG_URL);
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
  const params = new URLSearchParams({
    dischargeCurrentDirection,
    automaticMode: String(automaticMode),
    automaticStartCurrentA: String(automaticStartCurrentA),
    automaticStopCurrentA: String(automaticStopCurrentA),
    sampleIntervalSeconds: String(sampleIntervalSeconds),
    timeScaleFactor: String(timeScaleFactor),
    invalidSampleLimit: String(invalidSampleLimit),
    risingVoltageSampleLimit: String(risingVoltageSampleLimit),
  });

  return requestJson<DischargeCalibrationConfig>(`${CONFIG_URL}?${params}`, { method: "POST" });
}

export function createDischargeEvent(
  strId: string,
  startTime: Date,
  current: number | null,
  automaticMode: boolean,
  automaticStartCurrentA: number,
  eventType: DischargeEventType,
  baselineCapacitySource: BaselineCapacitySource,
): Promise<DischargeEvent> {
  const params = new URLSearchParams({
    strId,
    startTime: startTime.toISOString(),
    automaticMode: String(automaticMode),
    automaticStartCurrentA: String(automaticStartCurrentA),
    eventType,
    baselineCapacitySource,
  });
  if (current !== null) {
    params.set("current", String(current));
  }

  return requestJson<DischargeEvent>(`${EVENT_URL}/create?${params}`, {
    method: "POST",
  });
}

export function stopDischargeEvent(id: number): Promise<void> {
  const params = new URLSearchParams({ id: String(id) });
  return requestJson<void>(`${EVENT_URL}/stop?${params}`, { method: "POST" });
}

export function deleteDischargeEvent(id: number): Promise<void> {
  const params = new URLSearchParams({ id: String(id) });
  return requestJson<void>(`${EVENT_URL}/delete?${params}`, { method: "POST" });
}

export function activateBaselineEvent(strId: string, id: number): Promise<void> {
  const params = new URLSearchParams({ strId, id: String(id) });
  return requestJson<void>(`${EVENT_URL}/activate-baseline?${params}`, { method: "POST" });
}

export function loadDischargeSamples(eventId: number): Promise<DischargeSample[]> {
  const params = new URLSearchParams({ id: String(eventId) });
  return requestJson<DischargeSample[]>(`${EVENT_URL}/samples?${params}`);
}

export function loadSocVoltageCurve(strId: string): Promise<SocVoltageCurvePoint[]> {
  const params = new URLSearchParams({ strId });
  return requestJson<SocVoltageCurvePoint[]>(`${CURVE_URL}?${params}`);
}

export function promoteSocVoltageCurve(strId: string, sourceEventId: number): Promise<void> {
  const params = new URLSearchParams({
    strId,
    sourceEventId: String(sourceEventId),
  });

  return requestJson<void>(`${CURVE_URL}/promote?${params}`, { method: "POST" });
}
