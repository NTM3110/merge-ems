import { browser } from '$app/environment';
import { openemsRpc } from './openems-rpc';
import type { BatteryString, StringFormData } from '../interfaces/string.interface';

const TOKEN_KEY = 'maxiems-platform-token';

export interface PlatformSession {
    token: string;
    username: string;
    roles: string[];
    expiresAt: string;
}

export interface CellReading {
    cellId: number;
    voltage: number | null;
    temperature: number | null;
    internalResistance: number | null;
    soc: number | null;
    soh: number | null;
    ir: number | null;
}

export interface StringReading extends BatteryString {
    active: boolean;
    statusMessage: string;
    stringData: Record<string, number | null>;
    cellsData: CellReading[];
}

function asRecord(value: unknown): Record<string, unknown> {
    if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error('Invalid OpenEMS API response');
    return value as Record<string, unknown>;
}

function text(value: unknown): string {
    return typeof value === 'string' ? value : '';
}

function numeric(value: unknown): number {
    return typeof value === 'number' && Number.isFinite(value) ? value : 0;
}

function nullableNumber(value: unknown): number | null {
    return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

function stringModel(value: unknown): BatteryString {
    const source = asRecord(value);
    return {
        id: text(source.id),
        stringIndex: numeric(source.stringIndex),
        stringName: text(source.stringName),
        cellQty: numeric(source.cellQty),
        cellBrand: text(source.cellBrand),
        cellModel: text(source.cellModel),
        ratedCapacity: numeric(source.ratedCapacity),
        cutoffVoltage: numeric(source.cutoffVoltage),
        floatVoltage: numeric(source.floatVoltage),
        boostVoltage: numeric(source.boostVoltage),
        rNew: numeric(source.rNew),
        highResistanceThreshold: numeric(source.highResistanceThreshold),
        highTemperatureThreshold: numeric(source.highTemperatureThreshold),
        lowVoltageThreshold: numeric(source.lowVoltageThreshold),
        highVoltageThreshold: numeric(source.highVoltageThreshold),
        serialPortId: text(source.serialPortId)
    };
}

function reading(value: unknown): StringReading {
    const source = asRecord(value);
    const model = stringModel(source);
    const values = asRecord(source.stringData ?? {});
    const cells = Array.isArray(source.cellsData) ? source.cellsData.map(item => {
        const cell = asRecord(item);
        return {
            cellId: numeric(cell.cellId), voltage: nullableNumber(cell.voltage), temperature: nullableNumber(cell.temperature),
            internalResistance: nullableNumber(cell.internalResistance), soc: nullableNumber(cell.soc), soh: nullableNumber(cell.soh), ir: nullableNumber(cell.ir)
        };
    }) : [];
    return {
        ...model,
        active: source.active === true,
        statusMessage: text(source.statusMessage),
        stringData: Object.fromEntries(Object.entries(values).map(([key, item]) => [key, nullableNumber(item)])),
        cellsData: cells
    };
}

export function currentToken(): string | null {
    return browser ? sessionStorage.getItem(TOKEN_KEY) : null;
}

function authenticated(): { token: string } {
    const token = currentToken();
    if (!token) throw new Error('Please authenticate first.');
    return { token };
}

export async function platformLogin(username: string, password: string): Promise<PlatformSession> {
    const response = asRecord(await openemsRpc<Record<string, unknown>>('platformAuthenticate', { username, password }));
    const session = { token: text(response.token), username: text(response.username), roles: Array.isArray(response.roles) ? response.roles.filter((role): role is string => typeof role === 'string') : [], expiresAt: text(response.expiresAt) };
    if (!session.token) throw new Error('Platform authentication did not return a session token.');
    sessionStorage.setItem(TOKEN_KEY, session.token);
    return session;
}

export async function platformLogout(): Promise<void> {
    const token = currentToken();
    try { if (token) await openemsRpc<Record<string, unknown>>('platformLogout', { token }); }
    finally { if (browser) sessionStorage.removeItem(TOKEN_KEY); }
}

export async function listPlatformStrings(): Promise<BatteryString[]> {
    const response = asRecord(await openemsRpc<Record<string, unknown>>('bms.strings.list', authenticated()));
    return Array.isArray(response.strings) ? response.strings.map(stringModel) : [];
}

export async function createPlatformString(form: StringFormData, startTaUnitId: number): Promise<StringReading> {
    const response = await openemsRpc<Record<string, unknown>>('bms.strings.create', { ...authenticated(), ...form, startTaUnitId });
    return reading(response);
}

export async function readPlatformString(stringIndex: number): Promise<StringReading> {
    const response = await openemsRpc<Record<string, unknown>>('bms.strings.getData', { ...authenticated(), stringIndex });
    return reading(response);
}

export async function deletePlatformString(stringIndex: number): Promise<void> {
    await openemsRpc<Record<string, unknown>>('bms.strings.delete', { ...authenticated(), stringIndex });
}
