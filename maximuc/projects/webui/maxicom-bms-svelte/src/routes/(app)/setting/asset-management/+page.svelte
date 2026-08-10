<script lang="ts">
    import { onMount } from "svelte";
    import { loadStringsFromApi, stringsState } from "$lib/services/battery-string";
    import type { BatteryString } from "$lib/interfaces/string.interface";
    import { loadDischargeEvents, loadSocVoltageCurve, type DischargeEvent } from "$lib/services/discharge-calibration";
    import { showToast } from "$lib/services/toast.store";

    interface AssetInfo {
        owner: string;
        managementUnit: string;
        location: string;
        dcSystem: string;
        batteryBankId: string;
        coordinates: string;
        maxicomSerial: string;
        manufacturer: string;
        technology: string;
        normalVoltage: string;
        batchLotNumber: string;
        manufacturingDate: string;
        warehouseDate: string;
        installationDate: string;
        installer: string;
        currentLimit: string;
        testOcv: string;
        testFloatVoltage: string;
        testIr: string;
        testNegativeTerminalTemp: string;
        sohWarningThreshold: string;
        sohReplaceThreshold: string;
        replacementDate: string;
    }

    const STORAGE_KEY = "maxicom-asset-management";

    let loading = $state(true);
    let selectedStringKey = $state("");
    let events = $state<DischargeEvent[]>([]);
    let activeCurvePointCount = $state(0);
    let assetInfo = $state<AssetInfo>({
        owner: "",
        managementUnit: "",
        location: "",
        dcSystem: "",
        batteryBankId: "",
        coordinates: "",
        maxicomSerial: "",
        manufacturer: "",
        technology: "",
        normalVoltage: "",
        batchLotNumber: "",
        manufacturingDate: "",
        warehouseDate: "",
        installationDate: "",
        installer: "",
        currentLimit: "",
        testOcv: "",
        testFloatVoltage: "",
        testIr: "",
        testNegativeTerminalTemp: "",
        sohWarningThreshold: "",
        sohReplaceThreshold: "",
        replacementDate: "",
    });

    const selectedString = $derived(
        $stringsState.find((str) => stringKey(str) === selectedStringKey) ?? $stringsState[0] ?? null,
    );
    const selectedStrId = $derived(selectedString ? `str${selectedString.stringIndex}` : "");
    const stringEvents = $derived(
        events.filter((event) => event.strId === selectedStrId).sort((a, b) => b.id - a.id),
    );
    const latestSuccessfulEvent = $derived(
        stringEvents.find((event) => event.status === "SUCCESS") ?? null,
    );
    const activeBaseline = $derived(
        stringEvents.find((event) => event.status === "SUCCESS" && event.activeBaseline) ?? null,
    );
    const sohHistory = $derived(
        stringEvents
            .filter((event) => event.status === "SUCCESS" && event.computedSoh !== null && event.computedSoh !== undefined)
            .slice(0, 5),
    );

    onMount(async () => {
        loading = true;
        loadAssetInfo();
        try {
            await loadStringsFromApi();
            selectedStringKey = stringKey($stringsState[0]);
            events = await loadDischargeEvents();
            await loadCurveCount();
        } catch (error) {
            console.error(error);
            showToast("Failed to load asset data", "error");
        } finally {
            loading = false;
        }
    });

    function stringKey(str?: BatteryString | null) {
        return str ? `str${str.stringIndex}` : "";
    }

    async function onStringChange() {
        await loadCurveCount();
    }

    async function loadCurveCount() {
        if (!selectedStrId) {
            activeCurvePointCount = 0;
            return;
        }
        try {
            const curve = await loadSocVoltageCurve(selectedStrId);
            activeCurvePointCount = curve.filter((point) => point.active).length;
        } catch {
            activeCurvePointCount = 0;
        }
    }

    function loadAssetInfo() {
        try {
            const raw = localStorage.getItem(STORAGE_KEY);
            if (raw) {
                assetInfo = { ...assetInfo, ...JSON.parse(raw) };
            }
        } catch {
            // keep defaults
        }
    }

    function saveAssetInfo() {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(assetInfo));
        showToast("Asset information saved", "success");
    }

    function formatDate(value?: string | null) {
        return value ? new Date(value).toLocaleString() : "N/A";
    }

    function formatNumber(value?: number | string | null, digits = 2) {
        const num = Number(value);
        return Number.isFinite(num) ? num.toFixed(digits) : "N/A";
    }

    function estimateReplacement() {
        const values = sohHistory
            .map((event) => event.computedSoh)
            .filter((value): value is number => value !== null && value !== undefined)
            .sort((a, b) => b - a);
        if (assetInfo.replacementDate) return assetInfo.replacementDate;
        if (values.length < 2) return "Need more SoH checks";
        const drop = values[0] - values[values.length - 1];
        if (drop <= 0) return "Stable";
        return "Trend available from SoH history";
    }
</script>

<div class="asset-page">
    <div class="page-header">
        <div>
            <h1><i class="bi bi-clipboard-data"></i> Asset Management</h1>
            <p>Track ownership, installation, technical configuration, and latest battery test results.</p>
        </div>
        <button class="btn-primary" onclick={saveAssetInfo}>
            <i class="bi bi-save"></i>
            Save
        </button>
    </div>

    {#if loading}
        <section class="panel empty">Loading asset data...</section>
    {:else}
        <section class="panel controls">
            <label>
                String
                <select bind:value={selectedStringKey} onchange={onStringChange}>
                    {#each $stringsState as str}
                        <option value={stringKey(str)}>str{str.stringIndex} - {str.stringName}</option>
                    {/each}
                </select>
            </label>
        </section>

        <div class="grid two">
            <section class="panel">
                <h2>Asset ID</h2>
                <div class="form-grid">
                    <label>
                        Asset owner
                        <input bind:value={assetInfo.owner} placeholder="Power company / business code" />
                    </label>
                    <label>
                        Management unit
                        <input bind:value={assetInfo.managementUnit} placeholder="Operating unit / branch" />
                    </label>
                    <label>
                        Location
                        <input bind:value={assetInfo.location} placeholder="Substation / room / rack" />
                    </label>
                    <label>
                        DC system
                        <input bind:value={assetInfo.dcSystem} placeholder="220 VDC system" />
                    </label>
                    <label>
                        Battery bank / string ID
                        <input bind:value={assetInfo.batteryBankId} placeholder="Material code / string ID" />
                    </label>
                    <label>
                        Geographic coordinates
                        <input bind:value={assetInfo.coordinates} placeholder="Latitude, longitude" />
                    </label>
                    <label>
                        MAXiCom serial number
                        <input bind:value={assetInfo.maxicomSerial} placeholder="Serial number" />
                    </label>
                </div>
            </section>

            <section class="panel">
                <h2>Specifications</h2>
                <div class="form-grid">
                    <label>
                        Manufacturer
                        <input bind:value={assetInfo.manufacturer} placeholder={selectedString?.cellBrand || "Manufacturer"} />
                    </label>
                    <label>
                        Technology
                        <select bind:value={assetInfo.technology}>
                            <option value="">Select technology</option>
                            <option value="AGM">AGM</option>
                            <option value="GEL">GEL</option>
                        </select>
                    </label>
                    <label>
                        Normal voltage
                        <input bind:value={assetInfo.normalVoltage} placeholder="Example: 2V / cell or 220VDC" />
                    </label>
                    <label>
                        Capacity
                        <input value={`${formatNumber(selectedString?.ratedCapacity)} Ah`} disabled />
                    </label>
                    <label>
                        Cell number / string
                        <input value={selectedString?.cellQty ?? "N/A"} disabled />
                    </label>
                    <label>
                        Cell model
                        <input value={selectedString?.cellModel || "N/A"} disabled />
                    </label>
                </div>
            </section>
        </div>

        <div class="grid two">
            <section class="panel">
                <h2>Manufacturing</h2>
                <div class="form-grid">
                    <label>
                        Batch / lot number
                        <input bind:value={assetInfo.batchLotNumber} placeholder="Batch / lot number" />
                    </label>
                    <label>
                        Date of manufacturing
                        <input type="date" bind:value={assetInfo.manufacturingDate} />
                    </label>
                    <label>
                        Date of storage
                        <input type="date" bind:value={assetInfo.warehouseDate} />
                    </label>
                </div>
            </section>

            <section class="panel">
                <h2>Installation</h2>
                <div class="form-grid">
                    <label>
                        Installation date
                        <input type="date" bind:value={assetInfo.installationDate} />
                    </label>
                    <label>
                        Installer
                        <input bind:value={assetInfo.installer} placeholder="Installer name" />
                    </label>
                </div>
            </section>
        </div>

        <div class="grid two">
            <section class="panel">
                <h2>Charging Parameters</h2>
                <div class="form-grid">
                    <label>
                        Float voltage
                        <input value={`${formatNumber(selectedString?.floatVoltage)} V`} disabled />
                    </label>
                    <label>
                        Boost / equalize voltage
                        <input value={`${formatNumber(selectedString?.boostVoltage)} V`} disabled />
                    </label>
                    <label>
                        Current limit (A)
                        <input type="number" step="0.1" bind:value={assetInfo.currentLimit} />
                    </label>
                </div>
            </section>

            <section class="panel">
                <h2>Testing</h2>
                <div class="form-grid">
                    <label>
                        OCV
                        <input bind:value={assetInfo.testOcv} placeholder="Open-circuit voltage" />
                    </label>
                    <label>
                        Float voltage
                        <input bind:value={assetInfo.testFloatVoltage} placeholder={`${formatNumber(selectedString?.floatVoltage)} V`} />
                    </label>
                    <label>
                        IR
                        <input bind:value={assetInfo.testIr} placeholder="Internal resistance" />
                    </label>
                    <label>
                        Temperature (negative terminal)
                        <input bind:value={assetInfo.testNegativeTerminalTemp} placeholder="Temperature" />
                    </label>
                    <label>
                        SoC
                        <input value={activeCurvePointCount > 0 ? `${activeCurvePointCount} active curve points` : "N/A"} disabled />
                    </label>
                    <label>
                        SoH
                        <input value={`${formatNumber(latestSuccessfulEvent?.computedSoh, 1)} %`} disabled />
                    </label>
                    <label>
                        Latest successful event
                        <input value={latestSuccessfulEvent?.id ?? "N/A"} disabled />
                    </label>
                    <label>
                        Active baseline
                        <input value={activeBaseline?.id ?? "N/A"} disabled />
                    </label>
                </div>
            </section>
        </div>

        <section class="panel">
            <h2>SoH Evaluation</h2>
            <div class="form-grid evaluation-grid">
                <label>
                    Warning threshold (%)
                    <input type="number" step="0.1" bind:value={assetInfo.sohWarningThreshold} placeholder="Example: 80" />
                </label>
                <label>
                    Replacement threshold (%)
                    <input type="number" step="0.1" bind:value={assetInfo.sohReplaceThreshold} placeholder="Example: 70" />
                </label>
                <label>
                    Expected replacement date
                    <input type="date" bind:value={assetInfo.replacementDate} />
                </label>
                <div class="info-grid single">
                    <div><span>Replacement estimate</span><strong>{estimateReplacement()}</strong></div>
                </div>
            </div>
        </section>

        <section class="panel">
            <h2>SoH Test History</h2>
            <div class="table-wrap">
                <table>
                    <thead>
                        <tr>
                            <th>Event</th>
                            <th>Type</th>
                            <th>Status</th>
                            <th>Start</th>
                            <th>Used Ah</th>
                            <th>SoH (%)</th>
                            <th>Active baseline</th>
                        </tr>
                    </thead>
                    <tbody>
                        {#each stringEvents as event}
                            <tr>
                                <td>{event.id}</td>
                                <td>{event.eventType}</td>
                                <td><span class="badge {event.status.toLowerCase()}">{event.status}</span></td>
                                <td>{formatDate(event.startTime)}</td>
                                <td>{formatNumber(event.usedAh)}</td>
                                <td>{formatNumber(event.computedSoh, 1)}</td>
                                <td>{event.activeBaseline ? "Yes" : "No"}</td>
                            </tr>
                        {:else}
                            <tr><td colspan="7" class="empty">No discharge calibration history for this string.</td></tr>
                        {/each}
                    </tbody>
                </table>
            </div>
        </section>
    {/if}
</div>

<style>
    .asset-page {
        display: flex;
        flex-direction: column;
        gap: 16px;
    }

    .page-header,
    .controls {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 12px;
    }

    h1,
    h2,
    p {
        margin: 0;
    }

    h1 {
        color: var(--primary-color);
        font-size: 1.7rem;
        font-weight: 600;
    }

    h2 {
        margin-bottom: 14px;
        font-size: 1rem;
        font-weight: 700;
    }

    p {
        color: #6b7280;
        font-size: 0.9rem;
    }

    .grid {
        display: grid;
        gap: 16px;
    }

    .two {
        grid-template-columns: repeat(2, minmax(0, 1fr));
    }

    .panel {
        background: #fff;
        border: 1px solid #e5e7eb;
        border-radius: 8px;
        padding: 16px;
        box-shadow: 0 1px 4px rgba(15, 23, 42, 0.06);
    }

    .form-grid,
    .info-grid {
        display: grid;
        grid-template-columns: repeat(2, minmax(0, 1fr));
        gap: 12px;
    }

    label {
        display: flex;
        flex-direction: column;
        gap: 6px;
        color: #4b5563;
        font-size: 0.82rem;
        font-weight: 600;
    }

    input,
    select {
        height: 38px;
        border: 1px solid #cbd5e1;
        border-radius: 6px;
        padding: 0 10px;
        color: #111827;
        background: #fff;
        font: inherit;
    }

    .info-grid div {
        min-height: 62px;
        border: 1px solid #e5e7eb;
        border-radius: 8px;
        padding: 10px 12px;
        background: #f8fafc;
    }

    .info-grid span {
        display: block;
        margin-bottom: 6px;
        color: #64748b;
        font-size: 0.76rem;
        font-weight: 700;
        text-transform: uppercase;
    }

    .info-grid strong {
        color: #0f172a;
        font-size: 0.98rem;
    }

    .btn-primary {
        display: inline-flex;
        align-items: center;
        gap: 8px;
        height: 38px;
        border: 1px solid var(--primary-color);
        border-radius: 6px;
        padding: 0 16px;
        color: #fff;
        background: var(--primary-color);
        font-weight: 600;
        cursor: pointer;
    }

    .table-wrap {
        overflow-x: auto;
    }

    table {
        width: 100%;
        border-collapse: collapse;
        white-space: nowrap;
    }

    th,
    td {
        padding: 11px 12px;
        border-bottom: 1px solid #e5e7eb;
        text-align: left;
        font-size: 0.85rem;
    }

    th {
        color: #64748b;
        font-weight: 700;
        background: #f8fafc;
    }

    .badge {
        display: inline-flex;
        min-width: 76px;
        justify-content: center;
        border-radius: 999px;
        padding: 5px 10px;
        font-size: 0.75rem;
        font-weight: 700;
        background: #e5e7eb;
        color: #374151;
    }

    .badge.success {
        background: #dcfce7;
        color: #15803d;
    }

    .badge.failed,
    .badge.charge_detected {
        background: #fee2e2;
        color: #b91c1c;
    }

    .badge.running,
    .badge.pending {
        background: #dbeafe;
        color: #1d4ed8;
    }

    .empty {
        text-align: center;
        color: #6b7280;
        padding: 24px;
    }

    @media (max-width: 980px) {
        .two,
        .form-grid,
        .info-grid {
            grid-template-columns: 1fr;
        }
    }
</style>
