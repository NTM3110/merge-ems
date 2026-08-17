import { getToken } from './auth.store';
import { openemsRpc } from './openems-rpc';
import type { BatteryString, StringFormData } from '../interfaces/string.interface';

export interface OpenemsCellData {
    cellId: number;
    voltage: number | null;
    temperature: number | null;
    internalResistance: number | null;
    soc: number | null;
    soh: number | null;
    ir: number | null;
}

export interface OpenemsStringDetail extends BatteryString {
    active: boolean;
    statusMessage: string;
    stringData: Record<string, number | null>;
    cellsData: OpenemsCellData[];
}

function auth(): { token: string } {
    const token = getToken();
    if (!token) throw new Error('Your session has expired. Please log in again.');
    return { token };
}

export async function listStrings(): Promise<BatteryString[]> {
    const response = await openemsRpc<{ strings: BatteryString[] }>('bms.strings.list', auth());
    return response.strings;
}

export async function createString(form: StringFormData, startTaUnitId = 1): Promise<OpenemsStringDetail> {
    return openemsRpc<OpenemsStringDetail>('bms.strings.create', {
        ...auth(),
        stringName: form.stringName,
        cellQty: form.cellQty,
        cellBrand: form.cellBrand,
        cellModel: form.cellModel,
        ratedCapacity: form.ratedCapacity,
        cutoffVoltage: form.cutoffVoltage,
        floatVoltage: form.floatVoltage,
        boostVoltage: form.boostVoltage,
        rNew: form.rNew,
        highResistanceThreshold: form.highResistanceThreshold,
        highTemperatureThreshold: form.highTemperatureThreshold,
        lowVoltageThreshold: form.lowVoltageThreshold,
        highVoltageThreshold: form.highVoltageThreshold,
        serialPortId: form.serialPortId,
        startTaUnitId
    });
}

export function getStringData(stringIndex: number): Promise<OpenemsStringDetail> {
    return openemsRpc<OpenemsStringDetail>('bms.strings.getData', { ...auth(), stringIndex });
}

export async function deleteOpenemsString(stringIndex: number): Promise<void> {
    await openemsRpc('bms.strings.delete', { ...auth(), stringIndex });
}
