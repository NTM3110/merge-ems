import { writable, get } from 'svelte/store';
import { browser } from '$app/environment';
import { openemsRpc } from './openems-rpc';
import type { BatteryString, StringFormData } from '../interfaces/string.interface';
import type { SerialPortConfig } from '../interfaces/communication.interface';

// This service uses the PostgreSQL-backed Platform Authentication session.
const TOKEN_KEY = 'maxiems-platform-token';

type OpenemsString = {
    stringIndex?: unknown;
    stringName?: unknown;
    cellQty?: unknown;
    cellBrand?: unknown;
    cellModel?: unknown;
    ratedCapacity?: unknown;
    cutoffVoltage?: unknown;
    floatVoltage?: unknown;
    boostVoltage?: unknown;
    rNew?: unknown;
    highResistanceThreshold?: unknown;
    highTemperatureThreshold?: unknown;
    lowVoltageThreshold?: unknown;
    highVoltageThreshold?: unknown;
    serialPortId?: unknown;
};

type OpenemsStringList = { strings?: OpenemsString[] };
type OpenemsStringDetail = OpenemsString & {
    active?: boolean;
    statusMessage?: string;
    stringData?: Record<string, unknown>;
    cellsData?: Array<Record<string, unknown>>;
};

export type StringReadinessTrace = {
    operationId: string;
    operation: string;
    expectedCellCount: number;
    startedAt: number;
    configAdminCompletedAt: number | null;
    componentsAvailableAt: number | null;
    firstTaReadAt: number | null;
    firstTcReadAt: number | null;
    completeReadAt: number | null;
    calculatorSnapshotAt: number | null;
    complete: boolean;
    successfulTaIds: number[];
    pendingTaIds: number[];
    failedTaIds: number[];
    tcState: 'PENDING' | 'SUCCESS' | 'FAILED';
    calculatorFailureCount: number;
    observedFailureCount: number;
    restartCount: number;
};

export const stringsState = writable<BatteryString[]>([]);
export const stringsLoaded = writable<boolean>(false);
export const isLoadingFromApi = writable<boolean>(false);

function sessionToken(): string | null {
    return browser ? sessionStorage.getItem(TOKEN_KEY) : null;
}

async function bmsStringRpc<T extends Record<string, unknown>>(
    method: string,
    params: Record<string, unknown> = {}
): Promise<T> {
    const token = sessionToken();
    if (!token) throw new Error('Your session has expired. Please sign in again.');
    return openemsRpc<T>(method, { ...params, token });
}

function number(value: unknown, fallback = 0): number {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : fallback;
}

function text(value: unknown, fallback = ''): string {
    return typeof value === 'string' ? value : fallback;
}

function mapOpenemsString(value: OpenemsString, existing?: BatteryString): BatteryString | null {
    const stringIndex = number(value.stringIndex);
    if (!Number.isInteger(stringIndex) || stringIndex < 1) return null;

    return {
        id: `str${stringIndex}`,
        stringIndex,
        stringName: text(value.stringName, existing?.stringName || `String ${stringIndex}`),
        cellQty: number(value.cellQty, existing?.cellQty || 0),
        cellBrand: text(value.cellBrand, existing?.cellBrand || ''),
        cellModel: text(value.cellModel, existing?.cellModel || ''),
        ratedCapacity: number(value.ratedCapacity, existing?.ratedCapacity || 0),
        cutoffVoltage: number(value.cutoffVoltage, existing?.cutoffVoltage || 0),
        floatVoltage: number(value.floatVoltage, existing?.floatVoltage || 0),
        boostVoltage: number(value.boostVoltage, existing?.boostVoltage || 0),
        rNew: number(value.rNew, existing?.rNew || 1450),
        highResistanceThreshold: number(value.highResistanceThreshold, existing?.highResistanceThreshold || 0),
        highTemperatureThreshold: number(value.highTemperatureThreshold, existing?.highTemperatureThreshold || 0),
        lowVoltageThreshold: number(value.lowVoltageThreshold, existing?.lowVoltageThreshold || 0),
        highVoltageThreshold: number(value.highVoltageThreshold, existing?.highVoltageThreshold || 0),
        serialPortId: text(value.serialPortId, existing?.serialPortId || '')
    };
}

function formRequest(formData: StringFormData, stringIndex?: number): Record<string, unknown> {
    return {
        ...(stringIndex ? { stringIndex } : {}),
        stringName: formData.stringName,
        cellQty: formData.cellQty,
        cellBrand: formData.cellBrand,
        cellModel: formData.cellModel,
        ratedCapacity: formData.ratedCapacity,
        cutoffVoltage: formData.cutoffVoltage,
        floatVoltage: formData.floatVoltage,
        boostVoltage: formData.boostVoltage,
        rNew: formData.rNew,
        highResistanceThreshold: formData.highResistanceThreshold,
        highTemperatureThreshold: formData.highTemperatureThreshold,
        lowVoltageThreshold: formData.lowVoltageThreshold,
        highVoltageThreshold: formData.highVoltageThreshold,
        serialPortId: formData.serialPortId,
        // One BMS string owns one dedicated bridge. Its TA range starts at one;
        // the TC unit is fixed as 206 in the OpenEMS lifecycle service.
        startTaUnitId: 1
    };
}

/** Loads the authoritative string definitions stored in OpenEMS configuration. */
export async function loadStringsFromApi(_forceScanAll = false): Promise<void> {
    if (!sessionToken()) {
        stringsState.set([]);
        stringsLoaded.set(true);
        return;
    }
    if (get(isLoadingFromApi)) return;

    isLoadingFromApi.set(true);
    try {
        const response = await bmsStringRpc<OpenemsStringList>('bms.tools.strings.list');
        const currentByIndex = new Map(get(stringsState).map(value => [value.stringIndex, value]));
        const strings = (response.strings || [])
            .map(value => mapOpenemsString(value, currentByIndex.get(number(value.stringIndex))))
            .filter((value): value is BatteryString => value !== null)
            .sort((left, right) => left.stringIndex - right.stringIndex);
        stringsState.set(strings);
    } finally {
        isLoadingFromApi.set(false);
        stringsLoaded.set(true);
    }
}

/** Loads one string definition and its current OpenEMS TA/TC calculation result. */
export async function loadStringConfig(stringIndex: number): Promise<BatteryString | null> {
    try {
        const detail = await bmsStringRpc<OpenemsStringDetail>('bms.tools.strings.getData', { stringIndex });
        const existing = get(stringsState).find(value => value.stringIndex === stringIndex);
        const mapped = mapOpenemsString(detail, existing);
        if (!mapped) return null;

        stringsState.update(strings => {
            const withoutCurrent = strings.filter(value => value.stringIndex !== stringIndex);
            return [...withoutCurrent, mapped].sort((left, right) => left.stringIndex - right.stringIndex);
        });
        return mapped;
    } catch (error) {
        console.error(`Failed to load OpenEMS string ${stringIndex}`, error);
        return null;
    }
}

/** Reads the latest diagnostic-only readiness trace for a configured string. */
export async function getStringReadiness(stringIndex: number): Promise<StringReadinessTrace | null> {
    const response = await bmsStringRpc<{ trace?: StringReadinessTrace | null }>(
        'bms.tools.strings.readiness',
        { stringIndex }
    );
    return response.trace ?? null;
}

/** Creates TA components, one fixed-unit TC, and its calculator through OpenEMS. */
export async function addString(formData: StringFormData, _portConfig: SerialPortConfig): Promise<BatteryString> {
    const detail = await bmsStringRpc<OpenemsStringDetail>(
        'bms.tools.strings.create',
        formRequest(formData)
    );
    const created = mapOpenemsString(detail);
    if (!created) throw new Error('OpenEMS created the string but returned invalid data.');

    stringsState.update(strings => [...strings, created]
        .filter((value, index, all) => all.findIndex(other => other.stringIndex === value.stringIndex) === index)
        .sort((left, right) => left.stringIndex - right.stringIndex));
    stringsLoaded.set(true);
    return created;
}

/** Deletes only this string's TA, TC and calculator configurations in OpenEMS. */
export async function deleteString(id: string): Promise<void> {
    const stringConfig = get(stringsState).find(value => value.id === id);
    if (!stringConfig) throw new Error('String configuration not found.');

    await bmsStringRpc('bms.tools.strings.delete', { stringIndex: stringConfig.stringIndex });
    stringsState.update(strings => strings.filter(value => value.stringIndex !== stringConfig.stringIndex));
    stringsLoaded.set(true);
}

/** Updates one string through OpenEMS; the backend restores the old configuration if replacement fails. */
export async function updateString(
    stringId: string,
    formData: StringFormData,
    _portConfig: SerialPortConfig
): Promise<BatteryString> {
    const existing = get(stringsState).find(value => value.id === stringId);
    if (!existing) throw new Error('String configuration not found.');

    const detail = await bmsStringRpc<OpenemsStringDetail>(
        'bms.tools.strings.update',
        formRequest(formData, existing.stringIndex)
    );
    const updated = mapOpenemsString(detail, existing);
    if (!updated) throw new Error('OpenEMS updated the string but returned invalid data.');

    stringsState.update(strings => strings
        .map(value => value.stringIndex === updated.stringIndex ? updated : value)
        .sort((left, right) => left.stringIndex - right.stringIndex));
    return updated;
}
