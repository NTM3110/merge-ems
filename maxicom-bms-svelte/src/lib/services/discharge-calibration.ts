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

export type CalibrationEventType =
  | "INITIAL_BASELINE"
  | "MONTHLY_INSPECTION"
  | "SIX_MONTH_INSPECTION"
  | "PERIODIC_DISCHARGE";
export type CalibrationEventStatus =
  | "DRAFT"
  | "ACTIVE"
  | "BLOCKED"
  | "REVALIDATION_REQUIRED"
  | "COMPLETED"
  | "ABORTED"
  | "CANCELLED";
export type CalibrationStageState =
  | "NOT_STARTED"
  | "READY"
  | "ACTIVE"
  | "BLOCKED"
  | "REVALIDATION_REQUIRED"
  | "COMPLETED"
  | "SKIPPED"
  | "FAILED";
export type CalibrationActionCode =
  | "COMPLETE_STAGE"
  | "COMPLETE_WITH_GAPS"
  | "REVALIDATE_STAGE"
  | "SKIP_STAGE"
  | "FAIL_STAGE"
  | "ABORT_EVENT";
export type CalibrationActionIntent = "PRIMARY" | "WARNING" | "DANGER";
export type CalibrationDischargeMethod = "C10" | "C5" | "PERIODIC";
export type CalibrationEndpointMode = "PARTIAL_DOD" | "FULL_CUTOFF";
export type ManualEvidenceStatus =
  | "RECORDED"
  | "PASS"
  | "FAIL"
  | "MISSING_NOT_AVAILABLE"
  | "NOT_APPLICABLE"
  | "DATA_INVALID";

export type JsonValue = string | number | boolean | null | JsonValue[] | { [key: string]: JsonValue };

export interface CalibrationEventSummary {
  calibrationEventId: number;
  stringId: string;
  eventType: CalibrationEventType;
  status: CalibrationEventStatus;
  currentStageId: number | null;
  eventVersion: number;
  measurementRevision: number;
  createdBy: string | null;
  createdByName: string | null;
  createdAt: string | null;
  closedAt: string | null;
  baselineApproved: boolean;
  baselineApprovedAt: string | null;
  baselineApprovedBy: string | null;
  baselineApprovedByName: string | null;
}

export interface CalibrationEventConfiguration {
  eventType: CalibrationEventType;
  stringKey: string;
  cellCount: number;
  ratedCapacityAh: number;
  capacityReferenceAh: number;
  referenceBaselineAh: number | null;
  cutoffVoltagePerCell: number;
  floatVoltagePerCell: number;
  boostVoltagePerCell: number;
  currentDirection: DischargeCurrentDirection;
  mappingVersion: number;
  floatTemperatureCoefficientMvPerCellC: number;
  boostTemperatureCoefficientMvPerCellC: number;
  currentDeadbandA: number;
  sampleIntervalSeconds: number;
  snapshotFreshnessSeconds: number;
  dischargeMethod: CalibrationDischargeMethod | null;
  dischargeEndpointMode: CalibrationEndpointMode | null;
  targetDodPercent: number | null;
  initialFloatCurrentLimitA: number;
  periodicFloatCurrentLimitA: number;
  floatOvercurrentReferenceA: number;
  dischargeVoltageFloorPolicy: string;
}

/** Known fields are typed; the backend may add stage-family-specific evidence fields. */
export interface CalibrationStageProperties {
  [key: string]: JsonValue | undefined;
  rawUsedAh?: number;
  correctedUsedAh?: number;
  currentDodPercent?: number;
  effectiveKc?: number;
  representativeDischargeTemperatureC?: number;
  endpointType?: string;
  endpointCellIndex?: number;
  endpointVoltageV?: number;
  endpointMeasurementTime?: string;
  maxFloatCurrentA?: number;
  testResult?: string;
  missingEvidenceCount?: number;
  returnToServiceConfirmed?: boolean;
}

export interface CalibrationStage {
  calibrationStageId: number;
  calibrationEventId: number;
  order: number;
  type: string;
  state: CalibrationStageState;
  properties: CalibrationStageProperties | null;
  result: string | null;
  blockerCode: string | null;
  blockerDetail: JsonValue;
  startedAt: string | null;
  completedAt: string | null;
  completedBy: string | null;
  acceptedAction: string | null;
  acceptedReason: string | null;
  acceptedActor: string | null;
  acceptedAt: string | null;
  acknowledgedGaps: string[];
}

export interface CalibrationAllowedAction {
  actionCode: CalibrationActionCode;
  label: string;
  intent: CalibrationActionIntent;
  enabled: boolean;
  disabledReason: string | null;
  requiresReason: boolean;
  requiresAcknowledgement: boolean;
  acknowledgementItems: string[];
}

export interface CalibrationEventDetail extends CalibrationEventSummary {
  configuration: CalibrationEventConfiguration;
  referenceCalibrationEventId: number | null;
  blockers: string[];
  missingEvidence: string[];
  stages: CalibrationStage[];
  allowedActions: CalibrationAllowedAction[];
}

export interface CalibrationCellSample {
  cellIndex: number;
  voltageV: number | null;
  temperatureC: number | null;
  resistanceUohm: number | null;
  socPct: number | null;
  socMethod: string | null;
  sohPct: number | null;
  sohMethod: string | null;
  quality: string;
  availabilityWarning: string | null;
}

export interface CalibrationSample {
  sampleId: number;
  calibrationEventId: number;
  calibrationStageId: number;
  snapshotGeneration: string;
  snapshotSequence: number;
  measurementTime: string | null;
  persistenceReason: string;
  quality: string;
  blockerReason: string | null;
  rawCurrentA: number | null;
  domainCurrentA: number | null;
  currentDirection: string | null;
  mappingVersion: number | null;
  currentMeasuredAt: string | null;
  currentQuality: string | null;
  stringVoltageV: number | null;
  averageVoltageV: number | null;
  ambientTemperatureC: number | null;
  averageCellTemperatureC: number | null;
  deltaSeconds: number | null;
  deltaAh: number | null;
  rawUsedAh: number | null;
  representativeDischargeTemperatureC: number | null;
  temperatureFactorKc: number | null;
  correctedUsedAh: number | null;
  socPct: number | null;
  socMethod: string | null;
  dodPct: number | null;
  floatTargetVoltageV: number | null;
  boostTargetVoltageV: number | null;
  createdAt: string | null;
  cells: CalibrationCellSample[];
}

export interface CalibrationTransition {
  transitionId: number;
  calibrationEventId: number;
  calibrationStageId: number;
  fromState: string | null;
  toState: string;
  action: string;
  reason: string | null;
  actorId: string | null;
  actorName: string | null;
  evidence: JsonValue;
  resultingEventVersion: number;
  transitionOrder: number;
  occurredAt: string | null;
}

export interface CalibrationManualEvidence {
  evidenceId: number;
  calibrationEventId: number;
  calibrationStageId: number;
  evidenceType: string;
  status: string;
  numericValue: number | null;
  textValue: string | null;
  unit: string | null;
  instrumentId: string | null;
  instrumentResolution: number | null;
  instrumentAccuracy: number | null;
  calibrationReference: string | null;
  actorId: string | null;
  actorName: string | null;
  note: string | null;
  externalReference: string | null;
  recordedAt: string | null;
}

export interface CalibrationReport {
  reportSchemaVersion: number;
  data: JsonValue;
  generatedAt: string | null;
  generatedBy: string | null;
  contentHash: string;
}

export interface CalibrationEventHistory {
  transitions: CalibrationTransition[];
  evidence: CalibrationManualEvidence[];
  report: CalibrationReport | null;
}

interface CalibrationCreationBase {
  stringIndex: number;
  eventType: CalibrationEventType;
  currentDirection: DischargeCurrentDirection;
  referenceCalibrationEventId?: number;
}

export type CreateCalibrationEventInput = CalibrationCreationBase & (
  | { eventType: "INITIAL_BASELINE"; dischargeMethod: "C10" | "C5"; dischargeEndpointMode: "FULL_CUTOFF" }
  | { eventType: "PERIODIC_DISCHARGE"; dischargeMethod: "PERIODIC"; dischargeEndpointMode: CalibrationEndpointMode; targetDodPercent?: number }
  | { eventType: "MONTHLY_INSPECTION" | "SIX_MONTH_INSPECTION" }
);

export interface AppendCalibrationEvidenceInput {
  calibrationEventId: number;
  calibrationStageId: number;
  expectedEventVersion: number;
  evidenceType: string;
  status: ManualEvidenceStatus;
  numericValue?: number;
  textValue?: string;
  unit?: string;
  instrumentId?: string;
  instrumentResolution?: number;
  instrumentAccuracy?: number;
  calibrationReference?: string;
  note?: string;
  externalReference?: string;
}

export interface ExecuteCalibrationStageActionInput {
  calibrationEventId: number;
  calibrationStageId: number;
  actionCode: CalibrationActionCode;
  expectedEventVersion: number;
  reason?: string;
  acknowledgedEvidence?: string[];
}

const TOKEN_KEY = "maxiems-platform-token";

async function rpc<T>(method: string, params: Record<string, unknown> = {}): Promise<T> {
	const token = browser ? sessionStorage.getItem(TOKEN_KEY) : null;
	if (!token) throw new Error("Your session has expired. Please sign in again.");
	return openemsRpc<T>(method, { ...params, token });
}

function stringIndex(strId: string): number {
  const match = /^str(\d+)$/.exec(strId);
  if (!match) throw new Error(`Invalid BMS string ID: ${strId}`);
  return Number(match[1]);
}

export function loadDischargeEvents(): Promise<DischargeEvent[]> {
  return rpc<{ events?: DischargeEvent[] }>("bms.tools.discharge.list").then(response => response.events ?? []);
}

export function loadSocVoltageCurve(strId: string): Promise<SocVoltageCurvePoint[]> {
  return rpc<{ points?: SocVoltageCurvePoint[] }>("bms.tools.discharge.curve", { stringIndex: stringIndex(strId) }).then(response => response.points ?? []);
}

export function listCalibrationEvents(stringIndex?: number): Promise<CalibrationEventSummary[]> {
  return rpc<{ events?: CalibrationEventSummary[] }>("bms.calibration.list", stringIndex === undefined ? {} : { stringIndex })
    .then(response => response.events ?? []);
}

export function getCalibrationEvent(calibrationEventId: number): Promise<CalibrationEventDetail> {
  return rpc<CalibrationEventDetail>("bms.calibration.get", { calibrationEventId });
}

export function createCalibrationEvent(input: CreateCalibrationEventInput): Promise<CalibrationEventDetail> {
  return rpc<CalibrationEventDetail>("bms.calibration.create", { ...input });
}

export function startCalibrationEvent(calibrationEventId: number, expectedEventVersion: number): Promise<CalibrationEventDetail> {
  return rpc<CalibrationEventDetail>("bms.calibration.start", { calibrationEventId, expectedEventVersion });
}

export function appendCalibrationEvidence(input: AppendCalibrationEvidenceInput): Promise<CalibrationEventDetail> {
  return rpc<CalibrationEventDetail>("bms.calibration.appendEvidence", { ...input });
}

export function executeCalibrationStageAction(input: ExecuteCalibrationStageActionInput): Promise<CalibrationEventDetail> {
  return rpc<CalibrationEventDetail>("bms.calibration.executeStageAction", { ...input });
}

export function loadCalibrationSamples(calibrationEventId: number): Promise<CalibrationSample[]> {
  return rpc<{ samples?: CalibrationSample[] }>("bms.calibration.samples", { calibrationEventId })
    .then(response => response.samples ?? []);
}

export function loadCalibrationHistory(calibrationEventId: number): Promise<CalibrationEventHistory> {
  return rpc<CalibrationEventHistory>("bms.calibration.history", { calibrationEventId });
}
