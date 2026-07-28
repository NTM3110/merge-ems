import type { Observable } from 'rxjs';
import { timer, combineLatest, of, from } from 'rxjs';
import { switchMap, map, shareReplay, catchError } from 'rxjs/operators';
import type { DashboardItem } from '../interfaces/dashboard.interface';

// Interfaces
export interface StringSummaryData {
    stringName: string | null;
    cellQty: number | null;
    updateTime: number | null;
    rstUpdateTime: number | null;
    totalVoltage: number | null;
    stringCurrent: number | null;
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
}

export interface CellData {
    ID: number;
    Vol: number | null;
    Temp: number | null;
    Rst: number | null;
    IR: number | null;
    SoC: number | null;
    SoH: number | null;
}

export interface OpenMucRecord {
    id: string;
    valueType: string;
    record: {
        timestamp: number;
        flag: 'VALID' | 'INVALID';
        value: any;
    };
}

interface OpenMucDeviceResponse {
    records: OpenMucRecord[];
    state: string;
}

interface OpenMucDevicesResponse {
    devices: string[];
}

type RecordMap = Map<string, OpenMucRecord['record']>;
const POLLING_INTERVAL = 15000;

const DEVICES_API_URL = '/rest/devices';
const CHANNELS_API_URL = '/rest/channels';

const deviceCache = new Map<string, Observable<RecordMap>>();

function getDeviceRecords(deviceId: string): Observable<RecordMap> {
    if (!deviceCache.has(deviceId)) {
        let lastGoodRecords: RecordMap = new Map<string, OpenMucRecord['record']>();
        const observable = timer(0, POLLING_INTERVAL).pipe(
            switchMap(() =>
                from(fetch(`${DEVICES_API_URL}/${deviceId}`).then(r => {
                    if (!r.ok) {
                        throw new Error(`HTTP ${r.status} ${r.statusText}`);
                    }
                    return r.json() as Promise<OpenMucDeviceResponse>;
                })).pipe(
                    map(response => {
                        if (response && response.records) {
                            const nextRecords = new Map(lastGoodRecords);
                            for (const item of response.records) {
                                if (item.record.flag === 'VALID') {
                                    nextRecords.set(item.id, item.record);
                                }
                            }
                            lastGoodRecords = nextRecords;
                        }
                        return lastGoodRecords;
                    }),
                    catchError(err => {
                        console.error(`Error fetching device: ${deviceId}`, err);
                        return of(lastGoodRecords);
                    })
                )
            ),
            shareReplay(1),
        );
        deviceCache.set(deviceId, observable);
    }
    return deviceCache.get(deviceId)!;
}

function getValue(map: RecordMap, key: string): any {
    return map.get(key)?.value ?? null;
}

function getTimestamp(map: RecordMap, key: string): number | null {
    return map.get(key)?.timestamp ?? null;
}

function getAsVolts(map: RecordMap, key: string): number | null {
    const val = getValue(map, key);
    if (typeof val === 'number') {
        return isMillivoltChannel(key) ? val / 1000 : val;
    }
    return null;
}

function isMillivoltChannel(key: string): boolean {
    return key.includes('_cell') ||
        key.endsWith('_average_vol') ||
        key.endsWith('_max_voltage_value') ||
        key.endsWith('_min_voltage_value');
}

function getAsAmps(map: RecordMap, key: string): number | null {
    const val = getValue(map, key);
    return typeof val === 'number' ? decodeCurrentTenths(val) / 10 : null;
}

function decodeCurrentTenths(value: number): number {
    const rawWord = Math.trunc(value) & 0xffff;
    // The meter encodes direction in bit 15; the remaining bits carry 0.1 A units.
    const magnitude = rawWord & 0x7fff;
    return (rawWord & 0x8000) !== 0 ? -magnitude : magnitude;
}

function getAsCelsius(map: RecordMap, key: string): number | null {
    const val = getValue(map, key);
    if (typeof val === 'number') {
        return key.endsWith('_ambient_T') ? val : val / 10;
    }
    return null;
}

function getAsRaw(map: RecordMap, key: string): number | null {
    const val = getValue(map, key);
    return typeof val === 'number' ? val : null;
}

function getAsSocSoh(map: RecordMap, key: string): number | null {
    const val = getValue(map, key);
    return typeof val === 'number' ? val / 100 : null;
}

function getAsString(map: RecordMap, key: string): string | null {
    const val = getValue(map, key);
    return typeof val === 'string' ? val : null;
}

function isFiniteNumber(value: number | null | undefined): value is number {
    return typeof value === 'number' && Number.isFinite(value);
}

function isUsablePositive(value: number | null | undefined): value is number {
    return isFiniteNumber(value) && value > 0;
}

function isUsablePercent(value: number | null | undefined): value is number {
    return isFiniteNumber(value) && value >= 0;
}

function getCellRecords(
    baseStringName: string,
    cellQty: number,
    virtual: RecordMap,
    modbus: RecordMap
): CellData[] {
    const cells: CellData[] = [];
    const totalIRaw = getAsRaw(modbus, `${baseStringName}_total_I`);
    const totalITenths = totalIRaw !== null ? decodeCurrentTenths(totalIRaw) : null;

    for (let i = 1; i <= cellQty; i++) {
        const rstRaw = getAsRaw(modbus, `${baseStringName}_cell${i}_R`);
        const irCalculated = (rstRaw !== null && totalITenths !== null) ?
            (rstRaw * totalITenths) / 100000 : null;

        cells.push({
            ID: i,
            Vol: getAsVolts(modbus, `${baseStringName}_cell${i}_V`),
            Temp: getAsCelsius(modbus, `${baseStringName}_cell${i}_T`),
            Rst: rstRaw,
            SoC: getAsSocSoh(virtual, `${baseStringName}_cell${i}_SOC`),
            SoH: getAsSocSoh(virtual, `${baseStringName}_cell${i}_SOH`),
            IR: irCalculated,
        });
    }

    return cells;
}

function positiveValues(cells: CellData[], key: keyof CellData): number[] {
    return cells
        .map((cell) => cell[key])
        .filter((value): value is number => isUsablePositive(value as number | null));
}

function percentValues(cells: CellData[], key: keyof CellData): number[] {
    return cells
        .map((cell) => cell[key])
        .filter((value): value is number => isUsablePercent(value as number | null));
}

function average(values: number[]): number | null {
    if (values.length === 0) return null;
    return values.reduce((total, value) => total + value, 0) / values.length;
}

function sum(values: number[]): number | null {
    if (values.length === 0) return null;
    return values.reduce((total, value) => total + value, 0);
}

function findExtremeCell(
    cells: CellData[],
    key: keyof CellData,
    direction: 'max' | 'min'
): { id: number | null; value: number | null } {
    let selectedId: number | null = null;
    let selectedValue: number | null = null;

    for (const cell of cells) {
        const value = cell[key] as number | null;
        if (!isUsablePositive(value)) continue;

        if (
            selectedValue === null ||
            (direction === 'max' && value > selectedValue) ||
            (direction === 'min' && value < selectedValue)
        ) {
            selectedId = cell.ID;
            selectedValue = value;
        }
    }

    return { id: selectedId, value: selectedValue };
}

function latestCellVoltageTimestamp(baseStringName: string, cellQty: number, modbus: RecordMap): number | null {
    let latest: number | null = null;

    for (let i = 1; i <= cellQty; i++) {
        const timestamp = getTimestamp(modbus, `${baseStringName}_cell${i}_V`);
        if (timestamp !== null && (latest === null || timestamp > latest)) {
            latest = timestamp;
        }
    }

    return latest;
}

function buildSummaryFromCells(
    baseStringName: string,
    virtual: RecordMap,
    modbus: RecordMap
): StringSummaryData {
    const rawCellQty = getAsRaw(virtual, `${baseStringName}_cell_qty`);
    const cellQty = rawCellQty !== null && rawCellQty > 0 ? Math.trunc(rawCellQty) : 0;
    const cells = cellQty > 0 ? getCellRecords(baseStringName, cellQty, virtual, modbus) : [];

    const voltageValues = positiveValues(cells, 'Vol');
    const tempValues = positiveValues(cells, 'Temp');
    const rstValues = positiveValues(cells, 'Rst');
    const socValues = percentValues(cells, 'SoC');
    const sohValues = percentValues(cells, 'SoH');

    const maxVoltage = findExtremeCell(cells, 'Vol', 'max');
    const minVoltage = findExtremeCell(cells, 'Vol', 'min');
    const maxTemp = findExtremeCell(cells, 'Temp', 'max');
    const minTemp = findExtremeCell(cells, 'Temp', 'min');
    const maxRst = findExtremeCell(cells, 'Rst', 'max');
    const minRst = findExtremeCell(cells, 'Rst', 'min');
    const updateTime = latestCellVoltageTimestamp(baseStringName, cellQty, modbus);

    return {
        stringName: getAsString(virtual, `${baseStringName}_string_name`),
        cellQty: rawCellQty,
        updateTime: updateTime ?? getTimestamp(virtual, `${baseStringName}_string_vol`),
        rstUpdateTime: updateTime ?? getTimestamp(virtual, `${baseStringName}_average_rst`),
        totalVoltage: sum(voltageValues),
        stringCurrent: getAsAmps(modbus, `${baseStringName}_total_I`),
        avgVoltage: average(voltageValues),
        avgTemp: average(tempValues),
        avgRst: average(rstValues),
        maxVolId: maxVoltage.id,
        minVolId: minVoltage.id,
        maxRstId: maxRst.id,
        minRstId: minRst.id,
        maxTempId: maxTemp.id,
        minTempId: minTemp.id,
        maxVoltageValue: maxVoltage.value,
        minVoltageValue: minVoltage.value,
        maxRstValue: maxRst.value,
        minRstValue: minRst.value,
        maxTempValue: maxTemp.value,
        minTempValue: minTemp.value,
        stringSoC: average(socValues),
        stringSoH: average(sohValues),
    };
}

export function getSummaryData(baseStringName: string): Observable<StringSummaryData> {
    return combineLatest({
        virtual: getDeviceRecords(`${baseStringName}_virtual`),
        modbus: getDeviceRecords(`${baseStringName}_modbus`)
    }).pipe(
        map(({ virtual, modbus }) => buildSummaryFromCells(baseStringName, virtual, modbus)),
        shareReplay(1)
    );
}

export function getCellsData(baseStringName: string, cellQty: number): Observable<CellData[]> {
    return combineLatest({
        virtual: getDeviceRecords(`${baseStringName}_virtual`),
        modbus: getDeviceRecords(`${baseStringName}_modbus`)
    }).pipe(
        map(({ virtual, modbus }) => getCellRecords(baseStringName, cellQty, virtual, modbus)),
        shareReplay(1)
    );
}

export function getDashboardStatus(): Observable<DashboardItem[]> {
    return from(fetch(DEVICES_API_URL).then(r => r.json() as Promise<OpenMucDevicesResponse>)).pipe(
        switchMap(response => {
            const virtualDevices = response.devices.filter(d => d.endsWith('_virtual'));
            const deviceDataObservables = virtualDevices.map(virtualName => {
                const baseId = virtualName.replace('_virtual', '');
                return combineLatest({
                    virtualMap: getDeviceRecords(virtualName),
                    modbusMap: getDeviceRecords(`${baseId}_modbus`)
                }).pipe(
                    map(({ virtualMap, modbusMap }) => {
                        const summary = buildSummaryFromCells(baseId, virtualMap, modbusMap);
                        const current = getAsAmps(modbusMap, `${baseId}_total_I`);
                        const stringAlarmRaw = getAsRaw(virtualMap, `${baseId}_string_alarm`);

                        const cellVolStatus = summary.avgVoltage !== null ? 'On' : 'Off';
                        const cellRstStatus = summary.avgRst !== null ? 'On' : 'Off';
                        const stringVolStatus = summary.totalVoltage !== null ? 'On' : 'Off';
                        const currentStatus = (current !== null && current !== 0) ? 'On' : 'Off';
                        const ambientStatus = summary.avgTemp !== null ? 'On' : 'Off';

                        return {
                            id: baseId,
                            siteName: 'Lego Bình Thuận (Default)',
                            stringName: summary.stringName || baseId,
                            cellVol: cellVolStatus,
                            cellRst: cellRstStatus,
                            stringVol: stringVolStatus,
                            current: currentStatus,
                            ambient: ambientStatus,
                            totalCells: summary.cellQty,
                            maxVoltageValue: summary.maxVoltageValue,
                            minVoltageValue: summary.minVoltageValue,
                            maxRstValue: summary.maxRstValue,
                            maxTempValue: summary.maxTempValue,
                            alarm: false,
                            stringAlarm: stringAlarmRaw !== null ? stringAlarmRaw > 0 : null,
                            alarmReasons: [],
                            soC: summary.stringSoC,
                            soH: summary.stringSoH,
                            updateTime: summary.updateTime ? new Date(summary.updateTime) : null
                        } as DashboardItem;
                    })
                );
            });

            if (deviceDataObservables.length === 0) {
                return of<DashboardItem[]>([]);
            }

            return combineLatest(deviceDataObservables);
        }),
        shareReplay(1)
    );
}

export function getChannelHistory(channelId: string, fromTime: number, until: number): Observable<Array<{ timestamp: number, value: number }>> {
    const params = new URLSearchParams({
        from: fromTime.toString(),
        until: until.toString()
    });

    return from(fetch(`${CHANNELS_API_URL}/${channelId}/history?${params}`).then(r => r.json())).pipe(
        map(response => {
            if (Array.isArray(response)) {
                return response.map((item: any) => ({
                    timestamp: item.timestamp || item.time || 0,
                    value: typeof item.value === 'number' ? item.value : (item.record?.value ? parseFloat(item.record.value) : 0)
                }));
            }
            if (response.records && Array.isArray(response.records)) {
                return response.records
                    .filter((r: any) => r.record?.flag === 'VALID')
                    .map((r: any) => ({
                        timestamp: r.record.timestamp || 0,
                        value: typeof r.record.value === 'number' ? r.record.value : parseFloat(r.record.value || 0)
                    }));
            }
            if (response.data && Array.isArray(response.data)) {
                return response.data.map((item: any) => ({
                    timestamp: item.timestamp || item.time || 0,
                    value: typeof item.value === 'number' ? item.value : parseFloat(item.value || 0)
                }));
            }
            return [];
        }),
        catchError(err => {
            console.error(`Error loading history for ${channelId}:`, err);
            return of([]);
        })
    );
}
