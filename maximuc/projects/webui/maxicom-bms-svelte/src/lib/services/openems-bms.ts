import { from, timer, type Observable } from 'rxjs';
import { catchError, switchMap, shareReplay } from 'rxjs/operators';
import type { BatteryString, StringFormData } from '../interfaces/string.interface';
import type { DashboardItem } from '../interfaces/dashboard.interface';
import { openemsRpc } from './openems-rpc';

const TOKEN_KEY = 'maxiems-bms-token';
const POLLING_INTERVAL = 15_000;

export interface StringSummaryData {
    stringName: string | null; cellQty: number | null; updateTime: number | null; rstUpdateTime: number | null;
    totalVoltage: number | null; stringCurrent: number | null; avgVoltage: number | null; avgTemp: number | null; avgRst: number | null;
    maxVolId: number | null; minVolId: number | null; maxRstId: number | null; minRstId: number | null; maxTempId: number | null; minTempId: number | null;
    maxVoltageValue: number | null; minVoltageValue: number | null; maxRstValue: number | null; minRstValue: number | null; maxTempValue: number | null; minTempValue: number | null;
    stringSoC: number | null; stringSoH: number | null;
}

export interface CellData { ID: number; Vol: number | null; Temp: number | null; Rst: number | null; IR: number | null; SoC: number | null; SoH: number | null; }
export interface StringDetail { definition: BatteryString; active: boolean; statusMessage: string; summary: StringSummaryData; cells: CellData[]; }

const asRecord = (value: unknown): Record<string, unknown> => {
    if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error('Invalid OpenEMS BMS response');
    return value as Record<string, unknown>;
};
const text = (value: unknown) => typeof value === 'string' ? value : '';
const number = (value: unknown): number => typeof value === 'number' && Number.isFinite(value) ? value : 0;
const nullable = (value: unknown): number | null => typeof value === 'number' && Number.isFinite(value) ? value : null;

export function getBmsToken(): string | null { return sessionStorage.getItem(TOKEN_KEY); }
export async function loginBms(username: string, password: string): Promise<void> {
    const response = asRecord(await openemsRpc<Record<string, unknown>>('bms.login', { username, password }));
    const token = text(response.token);
    if (!token) throw new Error('Login did not return a BMS session token');
    sessionStorage.setItem(TOKEN_KEY, token);
}
export async function logoutBms(): Promise<void> {
    const token = getBmsToken();
    try { if (token) await openemsRpc<Record<string, unknown>>('bms.logout', { token }); }
    finally { sessionStorage.removeItem(TOKEN_KEY); }
}
export async function changeBmsPassword(oldPassword: string, newPassword: string): Promise<void> {
    await rpc('bms.changePassword', { oldPassword, newPassword });
    sessionStorage.removeItem(TOKEN_KEY);
}

function rpc(method: string, params: Record<string, unknown> = {}): Promise<Record<string, unknown>> {
    const token = getBmsToken();
    if (!token) return Promise.reject(new Error('Please sign in as the BMS administrator.'));
    return openemsRpc<Record<string, unknown>>(method, { ...params, token });
}

function definition(value: unknown): BatteryString {
    const raw = asRecord(value);
    return { id: text(raw.id), stringIndex: number(raw.stringIndex), stringName: text(raw.stringName), cellQty: number(raw.cellQty), cellBrand: text(raw.cellBrand), cellModel: text(raw.cellModel), ratedCapacity: number(raw.ratedCapacity), cutoffVoltage: number(raw.cutoffVoltage), floatVoltage: number(raw.floatVoltage), boostVoltage: number(raw.boostVoltage), rNew: number(raw.rNew), highResistanceThreshold: number(raw.highResistanceThreshold), highTemperatureThreshold: number(raw.highTemperatureThreshold), lowVoltageThreshold: number(raw.lowVoltageThreshold), highVoltageThreshold: number(raw.highVoltageThreshold), serialPortId: text(raw.serialPortId) };
}

function detail(value: unknown): StringDetail {
    const raw = asRecord(value); const metrics = asRecord(raw.stringData ?? {});
    const cells = Array.isArray(raw.cellsData) ? raw.cellsData.map(item => {
        const cell = asRecord(item); return { ID: number(cell.cellId), Vol: nullable(cell.voltage), Temp: nullable(cell.temperature), Rst: nullable(cell.internalResistance), IR: nullable(cell.ir), SoC: nullable(cell.soc), SoH: nullable(cell.soh) };
    }) : [];
    const summary: StringSummaryData = {
        stringName: text(raw.stringName) || null, cellQty: nullable(raw.cellQty), updateTime: Date.now(), rstUpdateTime: Date.now(),
        totalVoltage: nullable(metrics.stringVoltage), stringCurrent: nullable(metrics.stringCurrent), avgVoltage: nullable(metrics.avgVoltage), avgTemp: nullable(metrics.avgTemperature), avgRst: nullable(metrics.avgResistance),
        maxVolId: nullable(metrics.maxVoltageCellIndex), minVolId: nullable(metrics.minVoltageCellIndex), maxRstId: nullable(metrics.maxResistanceCellIndex), minRstId: nullable(metrics.minResistanceCellIndex), maxTempId: nullable(metrics.maxTemperatureCellIndex), minTempId: nullable(metrics.minTemperatureCellIndex),
        maxVoltageValue: nullable(metrics.maxVoltage), minVoltageValue: nullable(metrics.minVoltage), maxRstValue: nullable(metrics.maxResistance), minRstValue: nullable(metrics.minResistance), maxTempValue: nullable(metrics.maxTemperature), minTempValue: nullable(metrics.minTemperature), stringSoC: nullable(metrics.stringSoC), stringSoH: nullable(metrics.stringSoH)
    };
    return { definition: definition(raw), active: raw.active === true, statusMessage: text(raw.statusMessage), summary, cells };
}

export async function listBmsStrings(): Promise<BatteryString[]> {
    const response = asRecord(await rpc('bms.tools.strings.list'));
    return Array.isArray(response.strings) ? response.strings.map(definition) : [];
}
export async function createBmsString(form: StringFormData, startTaUnitId = 1): Promise<StringDetail> { return detail(await rpc('bms.tools.strings.create', { ...form, startTaUnitId })); }
export async function readBmsString(stringIndex: number): Promise<StringDetail> { return detail(await rpc('bms.tools.strings.getData', { stringIndex })); }
export async function deleteBmsString(stringIndex: number): Promise<void> { await rpc('bms.tools.strings.delete', { stringIndex }); }

export function getBmsSummaryData(stringIndex: number): Observable<StringSummaryData> {
    return timer(0, POLLING_INTERVAL).pipe(switchMap(() => from(readBmsString(stringIndex))), switchMap(value => [value.summary]), catchError(() => []), shareReplay(1));
}
export function getBmsCellsData(stringIndex: number): Observable<CellData[]> {
    return timer(0, POLLING_INTERVAL).pipe(switchMap(() => from(readBmsString(stringIndex))), switchMap(value => [value.cells]), catchError(() => []), shareReplay(1));
}
export function getBmsDashboardStatus(): Observable<DashboardItem[]> {
    return timer(0, POLLING_INTERVAL).pipe(switchMap(() => from(listBmsStrings())), switchMap(strings => from(Promise.all(strings.map(readBmsString)))), switchMap(details => [details.map(value => ({
        id: value.definition.id, siteName: 'MaxiEMS', stringName: value.definition.stringName,
        cellVol: value.summary.avgVoltage === null ? 'Off' : 'On', cellRst: value.summary.avgRst === null ? 'Off' : 'On', stringVol: value.summary.totalVoltage === null ? 'Off' : 'On', current: value.summary.stringCurrent === null ? 'Off' : 'On', ambient: value.summary.avgTemp === null ? 'Off' : 'On',
        totalCells: value.definition.cellQty, maxVoltageValue: value.summary.maxVoltageValue, minVoltageValue: value.summary.minVoltageValue, maxRstValue: value.summary.maxRstValue, maxTempValue: value.summary.maxTempValue,
        alarm: false, stringAlarm: null, alarmReasons: [], soC: value.summary.stringSoC, soH: value.summary.stringSoH, updateTime: new Date()
    } satisfies DashboardItem))]), catchError(() => []), shareReplay(1));
}
