import { browser } from '$app/environment';
import type { Observable } from 'rxjs';
import { from, of, timer } from 'rxjs';
import { catchError, shareReplay, switchMap } from 'rxjs/operators';
import type { DashboardItem } from '../interfaces/dashboard.interface';
import { openemsRpc } from './openems-rpc';

// Kept as the public module name while its live data source is now OpenEMS.
// Callers can be migrated to a better-named service in a later cleanup without
// changing the string-management behaviour again.
const TOKEN_KEY = 'maxiems-platform-token';
const POLLING_INTERVAL = 15_000;
const stringPolls = new Map<string, Observable<OpenemsDetail | null>>();

export interface StringSummaryData {
    stringName: string | null;
    cellQty: number | null;
    updateTime: number | null;
    rstUpdateTime: number | null;
    totalVoltage: number | null;
    stringCurrent: number | null;
    ambientTemperature: number | null;
    avgVoltage: number | null;
    avgTemp: number | null;
    avgRst: number | null;
    maxVolId: number | null;
    minVolId: number | null;
    maxRstId: number | null;
    minRstId: number | null;
    maxTempId: number | null;
    minTempId: number | null;
    maxVoltageValue: number | null;
    minVoltageValue: number | null;
    maxRstValue: number | null;
    minRstValue: number | null;
    maxTempValue: number | null;
    minTempValue: number | null;
    stringSoC: number | null;
    stringSoH: number | null;
    calculatorAvailable: boolean;
    calculatedSocCellCount: number;
    calculatedSohCellCount: number;
    calculationError: string | null;
    consecutiveSnapshotFailures: number;
    snapshotStale: boolean;
    snapshotAgeMs: number | null;
    unavailableTaCellIds: number[];
    stringWarning: string | null;
}

export interface CellData {
    ID: number;
    Vol: number | null;
    Temp: number | null;
    Rst: number | null;
    IR: number | null;
    SoC: number | null;
    SoH: number | null;
    availabilityWarning: string | null;
}

type OpenemsCell = {
    cellId?: unknown;
    voltage?: unknown;
    temperature?: unknown;
    internalResistance?: unknown;
    ir?: unknown;
    soc?: unknown;
    soh?: unknown;
    availabilityWarning?: unknown;
};

type OpenemsDetail = {
    stringIndex?: unknown;
    stringName?: unknown;
    cellQty?: unknown;
    active?: unknown;
    stringData?: Record<string, unknown>;
    cellsData?: OpenemsCell[];
    calculationStatus?: Record<string, unknown>;
};

type OpenemsStringList = { strings?: Array<{ stringIndex?: unknown }> };

function nullableNumber(value: unknown): number | null {
    // Number(null) and Number('') are both 0. For live telemetry those inputs
    // mean "not available", not a measured/calculated zero.
    if (value === null || value === undefined || value === '') return null;
    const result = Number(value);
    return Number.isFinite(result) ? result : null;
}

function stringIndex(baseStringName: string): number | null {
    const match = /^str(\d+)$/.exec(baseStringName);
    return match ? Number(match[1]) : null;
}

async function rpc<T extends Record<string, unknown>>(method: string, params: Record<string, unknown> = {}): Promise<T> {
    const token = browser ? sessionStorage.getItem(TOKEN_KEY) : null;
    if (!token) throw new Error('Your session has expired. Please sign in again.');
    return openemsRpc<T>(method, { ...params, token });
}

async function readDetail(index: number): Promise<OpenemsDetail> {
    return rpc<OpenemsDetail>('bms.tools.strings.getData', { stringIndex: index });
}

function cells(detail: OpenemsDetail): CellData[] {
    const calculation = detail.calculationStatus || {};
    const snapshotStale = calculation.snapshotStale === true;
    return (detail.cellsData || []).map((cell, offset) => ({
        ID: nullableNumber(cell.cellId) ?? offset + 1,
        Vol: snapshotStale ? null : nullableNumber(cell.voltage),
        Temp: snapshotStale ? null : nullableNumber(cell.temperature),
        Rst: snapshotStale ? null : nullableNumber(cell.internalResistance),
        IR: snapshotStale ? null : nullableNumber(cell.ir),
        SoC: snapshotStale ? null : nullableNumber(cell.soc),
        SoH: snapshotStale ? null : nullableNumber(cell.soh),
        availabilityWarning: typeof cell.availabilityWarning === 'string' ? cell.availabilityWarning : null
    }));
}

function summary(detail: OpenemsDetail): StringSummaryData {
    const data = detail.stringData || {};
    const calculation = detail.calculationStatus || {};
    const snapshotTimestamp = nullableNumber(calculation.snapshotTimestamp);
    const result: StringSummaryData = {
        stringName: typeof detail.stringName === 'string' ? detail.stringName : null,
        cellQty: nullableNumber(detail.cellQty),
        updateTime: snapshotTimestamp ?? Date.now(),
        rstUpdateTime: snapshotTimestamp ?? Date.now(),
        totalVoltage: nullableNumber(data.stringVoltage),
        stringCurrent: nullableNumber(data.stringCurrent),
        ambientTemperature: nullableNumber(data.ambientTemperature),
        avgVoltage: nullableNumber(data.avgVoltage),
        avgTemp: nullableNumber(data.avgTemperature),
        avgRst: nullableNumber(data.avgResistance),
        maxVolId: nullableNumber(data.maxVoltageCellIndex),
        minVolId: nullableNumber(data.minVoltageCellIndex),
        maxRstId: nullableNumber(data.maxResistanceCellIndex),
        minRstId: nullableNumber(data.minResistanceCellIndex),
        maxTempId: nullableNumber(data.maxTemperatureCellIndex),
        minTempId: nullableNumber(data.minTemperatureCellIndex),
        maxVoltageValue: nullableNumber(data.maxVoltage),
        minVoltageValue: nullableNumber(data.minVoltage),
        maxRstValue: nullableNumber(data.maxResistance),
        minRstValue: nullableNumber(data.minResistance),
        maxTempValue: nullableNumber(data.maxTemperature),
        minTempValue: nullableNumber(data.minTemperature),
        stringSoC: nullableNumber(data.stringSoC),
        stringSoH: nullableNumber(data.stringSoH),
        calculatorAvailable: calculation.calculatorAvailable === true,
        calculatedSocCellCount: nullableNumber(calculation.calculatedSocCellCount) ?? 0,
        calculatedSohCellCount: nullableNumber(calculation.calculatedSohCellCount) ?? 0,
        calculationError: typeof calculation.error === 'string' ? calculation.error : null,
        consecutiveSnapshotFailures: nullableNumber(calculation.consecutiveSnapshotFailures) ?? 0,
        snapshotStale: calculation.snapshotStale === true,
        snapshotAgeMs: nullableNumber(calculation.snapshotAgeMs),
        unavailableTaCellIds: Array.isArray(calculation.unavailableTaCellIds)
            ? calculation.unavailableTaCellIds.map(nullableNumber).filter((value): value is number => value !== null)
            : [],
        stringWarning: typeof calculation.stringWarning === 'string' ? calculation.stringWarning : null
    };
    if (!result.snapshotStale) return result;
    return {
        ...result,
        totalVoltage: null, stringCurrent: null, ambientTemperature: null, avgVoltage: null, avgTemp: null, avgRst: null,
        maxVolId: null, minVolId: null, maxRstId: null, minRstId: null, maxTempId: null, minTempId: null,
        maxVoltageValue: null, minVoltageValue: null, maxRstValue: null, minRstValue: null,
        maxTempValue: null, minTempValue: null, stringSoC: null, stringSoH: null
    };
}

function pollString(baseStringName: string): Observable<OpenemsDetail | null> {
    const existing = stringPolls.get(baseStringName);
    if (existing) return existing;
    const index = stringIndex(baseStringName);
    if (!index) return of(null);
    const shared = timer(0, POLLING_INTERVAL).pipe(
        switchMap(() => from(readDetail(index)).pipe(
            catchError(error => {
                console.error(`Error reading OpenEMS string ${index}:`, error);
                return of(null);
            })
        )),
        // Summary and cell views must derive from this same API response. A
        // separate poll for each view can display two calculation generations.
        shareReplay({ bufferSize: 1, refCount: true })
    );
    stringPolls.set(baseStringName, shared);
    return shared;
}

/** Reads calculated live values from OpenEMS TA/TC components every 15 seconds. */
export function getSummaryData(baseStringName: string): Observable<StringSummaryData> {
    return pollString(baseStringName).pipe(
        switchMap(detail => detail ? of(summary(detail)) : of(emptySummary()))
    );
}

/** Reads per-cell TA values from OpenEMS every 15 seconds. */
export function getCellsData(baseStringName: string, _cellQty: number): Observable<CellData[]> {
    return pollString(baseStringName).pipe(
        switchMap(detail => of(detail ? cells(detail) : []))
    );
}

async function dashboard(): Promise<DashboardItem[]> {
    const list = await rpc<OpenemsStringList>('bms.tools.strings.list');
    const details = await Promise.all((list.strings || []).map(async value => {
        const index = nullableNumber(value.stringIndex);
        return index && Number.isInteger(index) ? readDetail(index) : null;
    }));

    return details.filter((detail): detail is OpenemsDetail => detail !== null).map(detail => {
        const values = summary(detail);
        const active = detail.active === true;
        return {
            id: `str${nullableNumber(detail.stringIndex)}`,
            siteName: 'MaxiEMS',
            stringName: values.stringName || `String ${detail.stringIndex}`,
            cellVol: active && values.avgVoltage !== null ? 'On' : 'Off',
            cellRst: active && values.avgRst !== null ? 'On' : 'Off',
            stringVol: active && values.totalVoltage !== null ? 'On' : 'Off',
            current: active && values.stringCurrent !== null ? 'On' : 'Off',
            ambient: active && values.avgTemp !== null ? 'On' : 'Off',
            totalCells: values.cellQty,
            maxVoltageValue: values.maxVoltageValue,
            minVoltageValue: values.minVoltageValue,
            maxRstValue: values.maxRstValue,
            maxTempValue: values.maxTempValue,
            alarm: false,
            stringAlarm: null,
            alarmReasons: [],
            soC: values.stringSoC,
            soH: values.stringSoH,
            updateTime: values.updateTime ? new Date(values.updateTime) : null
        } as DashboardItem;
    });
}

export function getDashboardStatus(): Observable<DashboardItem[]> {
    return timer(0, POLLING_INTERVAL).pipe(
        switchMap(() => from(dashboard()).pipe(
            catchError(error => {
                console.error('Error reading OpenEMS BMS dashboard:', error);
                return of<DashboardItem[]>([]);
            })
        )),
        shareReplay(1)
    );
}

function emptySummary(): StringSummaryData {
    return {
        stringName: null, cellQty: null, updateTime: null, rstUpdateTime: null,
        totalVoltage: null, stringCurrent: null, ambientTemperature: null, avgVoltage: null, avgTemp: null, avgRst: null,
        maxVolId: null, minVolId: null, maxRstId: null, minRstId: null, maxTempId: null, minTempId: null,
        maxVoltageValue: null, minVoltageValue: null, maxRstValue: null, minRstValue: null,
        maxTempValue: null, minTempValue: null, stringSoC: null, stringSoH: null,
        calculatorAvailable: false, calculatedSocCellCount: 0, calculatedSohCellCount: 0,
        calculationError: null, consecutiveSnapshotFailures: 0, snapshotStale: false, snapshotAgeMs: null,
        unavailableTaCellIds: [], stringWarning: null
    };
}

// OpenEMS history has not been introduced yet. The legacy OpenMUC endpoint is
// deliberately not called, so the application no longer depends on OpenMUC.
export function getChannelHistory(_channelId: string, _fromTime: number, _until: number): Observable<Array<{ timestamp: number, value: number }>> {
    return of([]);
}
