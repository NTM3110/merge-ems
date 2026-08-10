<script lang="ts">
    import { onDestroy, onMount } from "svelte";
    import { page } from "$app/stores";
    import { showToast } from "$lib/services/toast.store";
    import { loadStringsFromApi, stringsState } from "$lib/services/battery-string";
    import type { BatteryString } from "$lib/interfaces/string.interface";
    import {
        activateBaselineEvent,
        createDischargeEvent,
        deleteDischargeEvent,
        loadDischargeCalibrationConfig,
        loadDischargeEvents,
        loadDischargeSamples,
        saveDischargeCalibrationConfig,
        stopDischargeEvent,
        type BaselineCapacitySource,
        type DischargeCalibrationConfig,
        type DischargeEvent,
        type DischargeEventStatus,
        type DischargeEventType,
        type DischargeSample,
    } from "$lib/services/discharge-calibration";

    let loading = $state(true);
    let saving = $state(false);
    let selectedStringKey = $state("");
    let selectedEventId = $state<number | null>(null);
    let events = $state<DischargeEvent[]>([]);
    let samples = $state<DischargeSample[]>([]);
    let activeTab = $state<"event" | "history">("event");
    let eventDisplayMode = $state<"latest" | "active">("latest");
    let historyEventType = $state<DischargeEventType>("BASELINE_CALIBRATION");
    let historyStatus = $state<Extract<DischargeEventStatus, "SUCCESS" | "FAILED">>("SUCCESS");
    let showConfigDialog = $state(false);
    let deleteConfirmEvent = $state<DischargeEvent | null>(null);
    let startTime = $state(toLocalInput(new Date()));
    let eventType = $state<DischargeEventType>("BASELINE_CALIBRATION");
    let baselineCapacitySource = $state<BaselineCapacitySource>("BASELINE_EVENT");
    let automaticMode = $state(true);
    let nominalCapacityInput = $state<number | null>(null);
    let voltageChartZoom = $state(1);
    let refreshTimer: ReturnType<typeof setInterval> | undefined;

    let config = $state<DischargeCalibrationConfig>({
        id: 1,
        dischargeCurrentDirection: "NEGATIVE",
        automaticMode: true,
        automaticStartCurrentA: 6,
        automaticStopCurrentA: 0,
        sampleIntervalSeconds: 1800,
        timeScaleFactor: 1,
        invalidSampleLimit: 5,
        risingVoltageSampleLimit: 5,
        updatedAt: null,
    });

    const selectedString = $derived(
        $stringsState.find((str) => stringKey(str) === selectedStringKey) ?? null,
    );
    const selectedStrId = $derived(selectedString ? `str${selectedString.stringIndex}` : "");
    const filteredEvents = $derived(
        events
            .filter((event) => event.strId === selectedStrId)
            .sort((a, b) => b.id - a.id),
    );
    const latestEvent = $derived(filteredEvents[0] ?? null);
    const activeBaseline = $derived(
        filteredEvents.find((event) => event.activeBaseline && event.status === "SUCCESS") ?? null,
    );
    const historyEvents = $derived(
        filteredEvents.filter((event) => event.eventType === historyEventType && event.status === historyStatus),
    );
    const historySelectedEvent = $derived(
        historyEvents.find((event) => event.id === selectedEventId) ?? historyEvents[0] ?? null,
    );
    const selectedEvent = $derived(
        activeTab === "event"
            ? eventDisplayMode === "active"
                ? activeBaseline ?? latestEvent
                : latestEvent
            : historySelectedEvent,
    );
    const hasLiveEvent = $derived(
        filteredEvents.some((event) => event.status === "PENDING" || event.status === "RUNNING"),
    );
    const baselineLocked = $derived(
        filteredEvents.some((event) => event.eventType === "SOH_CHECK" && event.status === "SUCCESS"),
    );

    onMount(async () => {
        loading = true;
        try {
            await loadStringsFromApi();
            const requested = $page.url.searchParams.get("stringId");
            const match = $stringsState.find((str) => stringKey(str) === requested || `str${str.stringIndex}` === requested);
            selectedStringKey = stringKey(match ?? $stringsState[0]);
            await loadAll();
        } catch (error) {
            notifyError(error);
        } finally {
            loading = false;
        }

        refreshTimer = setInterval(() => {
            if (activeTab === "event" && hasLiveEvent) {
                void refreshEvents(false);
            }
        }, 3000);
    });

    onDestroy(() => {
        if (refreshTimer) {
            clearInterval(refreshTimer);
        }
    });

    function stringKey(str?: BatteryString | null) {
        return str ? `str${str.stringIndex}` : "";
    }

    async function loadAll() {
        const [nextConfig] = await Promise.all([
            loadDischargeCalibrationConfig(),
            refreshEvents(false),
        ]);
        config = nextConfig;
        automaticMode = nextConfig.automaticMode;
    }

    async function refreshEvents(showMessage = true) {
        if (!selectedStrId) {
            events = [];
            samples = [];
            return;
        }

        events = await loadDischargeEvents();
        if (!selectedEventId && filteredEvents.length > 0) {
            selectedEventId = filteredEvents[0].id;
        }
        syncCapacitySource();
        await loadSelectedSamples();
        if (showMessage) {
            showToast("Discharge data refreshed", "success");
        }
    }

    async function onStringChange() {
        selectedEventId = null;
        eventDisplayMode = "latest";
        samples = [];
        nominalCapacityInput = selectedString?.ratedCapacity ?? null;
        await refreshEvents(false);
    }

    function onEventTypeChange() {
        syncCapacitySource(true);
    }

    function syncCapacitySource(preferBaseline = false) {
        if (eventType === "BASELINE_CALIBRATION") {
            baselineCapacitySource = "NOMINAL_CAPACITY";
            return;
        }
        if (!activeBaseline) {
            baselineCapacitySource = "NOMINAL_CAPACITY";
            return;
        }
        if (preferBaseline || baselineCapacitySource !== "NOMINAL_CAPACITY") {
            baselineCapacitySource = "BASELINE_EVENT";
        }
    }

    async function scheduleEvent() {
        if (!selectedString || !selectedStrId) {
            showToast("Please select a string first", "error");
            return;
        }

        saving = true;
        try {
            const capacitySource = eventType === "BASELINE_CALIBRATION" ? "NOMINAL_CAPACITY" : baselineCapacitySource;
            const ratedCapacity = selectedString.ratedCapacity ?? nominalCapacityInput;
            await createDischargeEvent(
                selectedStrId,
                new Date(startTime),
                ratedCapacity,
                automaticMode,
                config.automaticStartCurrentA,
                eventType,
                capacitySource,
            );
            showToast("Discharge event scheduled", "success");
            await refreshEvents(false);
        } catch (error) {
            notifyError(error);
        } finally {
            saving = false;
        }
    }

    async function saveConfig() {
        saving = true;
        try {
            config = await saveDischargeCalibrationConfig(
                config.dischargeCurrentDirection,
                config.automaticMode,
                Number(config.automaticStartCurrentA),
                Number(config.automaticStopCurrentA),
                Math.max(1, Number(config.sampleIntervalSeconds)),
                Math.max(0.000001, Number(config.timeScaleFactor)),
                Math.max(1, Number(config.invalidSampleLimit)),
                Math.max(1, Number(config.risingVoltageSampleLimit)),
            );
            automaticMode = config.automaticMode;
            showConfigDialog = false;
            showToast("Discharge config saved", "success");
        } catch (error) {
            notifyError(error);
        } finally {
            saving = false;
        }
    }

    async function stopEvent(event: DischargeEvent) {
        saving = true;
        try {
            await stopDischargeEvent(event.id);
            showToast("Discharge event stopped", "success");
            await refreshEvents(false);
        } catch (error) {
            notifyError(error);
        } finally {
            saving = false;
        }
    }

    async function setEventDisplayMode(mode: "latest" | "active") {
        eventDisplayMode = mode;
        await loadSelectedSamples();
    }

    async function setHistoryEventType(nextType: DischargeEventType) {
        historyEventType = nextType;
        selectedEventId = null;
        await loadSelectedSamples();
    }

    async function setHistoryStatus(nextStatus: Extract<DischargeEventStatus, "SUCCESS" | "FAILED">) {
        historyStatus = nextStatus;
        selectedEventId = null;
        await loadSelectedSamples();
    }

    function canDeleteEvent(event: DischargeEvent) {
        return event.status !== "PENDING" && event.status !== "RUNNING";
    }

    function requestDeleteEvent(event: DischargeEvent) {
        deleteConfirmEvent = event;
    }

    async function confirmDeleteEvent() {
        if (!deleteConfirmEvent) {
            return;
        }

        saving = true;
        try {
            const deletedId = deleteConfirmEvent.id;
            await deleteDischargeEvent(deletedId);
            if (selectedEventId === deletedId) {
                selectedEventId = null;
            }
            deleteConfirmEvent = null;
            showToast("Discharge event deleted", "success");
            await refreshEvents(false);
        } catch (error) {
            notifyError(error);
        } finally {
            saving = false;
        }
    }

    async function selectEvent(event: DischargeEvent) {
        selectedEventId = event.id;
        await loadSelectedSamples();
    }

    async function loadSelectedSamples() {
        if (!selectedEvent) {
            samples = [];
            return;
        }
        samples = await loadDischargeSamples(selectedEvent.id);
    }

    async function activateBaseline(event: DischargeEvent) {
        try {
            await activateBaselineEvent(selectedStrId, event.id);
            showToast("Baseline activated", "success");
            await refreshEvents(false);
        } catch (error) {
            notifyError(error);
        }
    }

    function chartPath(values: Array<number | null | undefined>, min: number, max: number) {
        const valid = values.map((value) => Number(value)).filter((value) => Number.isFinite(value));
        if (valid.length === 0) return "";
        const range = Math.max(max - min, 0.000001);
        const maxMinutes = maxScaledMinutes();
        return values
            .map((raw, index) => {
                const value = Number(raw);
                if (!Number.isFinite(value)) return "";
                const x = (scaledElapsedMinutes(index) / maxMinutes) * 100;
                const y = 100 - ((value - min) / range) * 100;
                return `${index === 0 ? "M" : "L"} ${x.toFixed(2)} ${Math.max(0, Math.min(100, y)).toFixed(2)}`;
            })
            .filter(Boolean)
            .join(" ");
    }

    function voltageRange() {
        const vFloat = selectedString?.floatVoltage || 2.3;
        const vCutoff = selectedString?.cutoffVoltage || 1.8;
        return {
            min: Math.min(vCutoff, vFloat) - 0.02,
            max: Math.max(vCutoff, vFloat) + 0.02,
        };
    }

    function chartVoltageRange() {
        const range = voltageRange();
        const center = (range.min + range.max) / 2;
        const span = Math.max((range.max - range.min) / voltageChartZoom, 0.000001);
        return {
            min: center - span / 2,
            max: center + span / 2,
        };
    }

    function voltageTicks() {
        const range = chartVoltageRange();
        const step = voltageChartZoom >= 4 ? 0.02 : voltageChartZoom >= 2 ? 0.05 : 0.1;
        const min = Math.floor(range.min / step) * step;
        const max = Math.floor(range.max / step) * step;
        const ticks: number[] = [];
        for (let tick = max; tick >= min - 0.000001; tick -= step) {
            ticks.push(Number(tick.toFixed(step < 0.1 ? 2 : 1)));
        }
        return ticks;
    }

    function timeTicks() {
        const maxMinutes = maxScaledMinutes();
        const ticks: number[] = [];
        for (let tick = 0; tick <= maxMinutes + 0.000001; tick += 30) {
            ticks.push(tick);
        }
        return ticks;
    }

    function scaledElapsedMinutes(index: number) {
        if (samples.length === 0) {
            return 0;
        }

        const first = Date.parse(samples[0]?.sampleTime ?? "");
        const current = Date.parse(samples[index]?.sampleTime ?? "");
        const scale = selectedEvent?.timeScaleFactor ?? config.timeScaleFactor ?? 1;
        if (Number.isFinite(first) && Number.isFinite(current) && current >= first) {
            return ((current - first) / 60000) * scale;
        }

        const interval = selectedEvent?.sampleIntervalSeconds ?? config.sampleIntervalSeconds ?? 1800;
        return (index * interval * scale) / 60;
    }

    function maxScaledMinutes() {
        if (samples.length < 2) {
            return 15;
        }
        const max = Math.max(...samples.map((_, index) => scaledElapsedMinutes(index)), 0);
        return Math.max(30, Math.ceil(max / 30) * 30);
    }

    function rawVoltagePath() {
        const range = chartVoltageRange();
        return chartPath(samples.map((sample) => sample.avgVoltageV), range.min, range.max);
    }

    function rawAhPath() {
        return chartPath(samples.map((sample) => sample.usedAh), 0, usedAhMax());
    }

    function chartPoints(values: Array<number | null | undefined>, min: number, max: number) {
        const range = Math.max(max - min, 0.000001);
        const maxMinutes = maxScaledMinutes();
        return values
            .map((raw, index) => {
                const value = Number(raw);
                if (!Number.isFinite(value)) {
                    return null;
                }
                const x = Math.max(0, Math.min(100, (scaledElapsedMinutes(index) / maxMinutes) * 100));
                const y = Math.max(0, Math.min(100, 100 - ((value - min) / range) * 100));
                return { x, y };
            })
            .filter((point): point is { x: number; y: number } => point !== null);
    }

    function rawVoltagePoints() {
        const range = chartVoltageRange();
        return chartPoints(samples.map((sample) => sample.avgVoltageV), range.min, range.max);
    }

    function rawAhPoints() {
        return chartPoints(samples.map((sample) => sample.usedAh), 0, usedAhMax());
    }

    function usedAhMax() {
        return Math.max(...samples.map((sample) => Number(sample.usedAh) || 0), 0.1);
    }

    function usedAhTicks() {
        const max = usedAhMax();
        return Array.from({ length: 5 }, (_, index) => (max * (4 - index)) / 4);
    }

    function tickAhY(value: number) {
        return Math.max(0, Math.min(100, 100 - (value / usedAhMax()) * 100));
    }

    function tickY(value: number) {
        const range = chartVoltageRange();
        const y = 100 - ((value - range.min) / Math.max(range.max - range.min, 0.000001)) * 100;
        return Math.max(0, Math.min(100, y));
    }

    function setVoltageChartZoom(next: number) {
        voltageChartZoom = Math.max(1, Math.min(8, Number(next.toFixed(2))));
    }

    function formatVoltageChartZoom() {
        return `${voltageChartZoom.toFixed(voltageChartZoom % 1 === 0 ? 0 : 1)}x`;
    }

    function formatVoltageTick(value: number) {
        return value.toFixed(voltageChartZoom >= 4 ? 2 : 1);
    }

    function chartInnerWidthPct() {
        return Math.max(100, Math.round(voltageChartZoom * 100));
    }

    function tickX(minutes: number) {
        return Math.max(0, Math.min(100, (minutes / maxScaledMinutes()) * 100));
    }

    function formatTimeTick(minutes: number) {
        if (minutes < 60) return `${minutes} min`;
        const hours = minutes / 60;
        return Number.isInteger(hours) ? `${hours} hour${hours === 1 ? "" : "s"}` : `${hours.toFixed(1)} hours`;
    }

    function formatDate(value?: string | null) {
        return value ? new Date(value).toLocaleString() : "-";
    }

    function formatNumber(value?: number | null, digits = 2) {
        return value === null || value === undefined || !Number.isFinite(Number(value))
            ? "-"
            : Number(value).toFixed(digits);
    }

    function formatDirection(direction?: "NEGATIVE" | "POSITIVE" | null) {
        if (direction === "NEGATIVE") return "Raw negative = discharge";
        if (direction === "POSITIVE") return "Raw positive = discharge";
        return "Unknown (legacy)";
    }

    function formatProvenance(provenance?: string | null) {
        return provenance === "EVENT_DIRECTION" ? "Event mapping" : "Legacy / unknown";
    }

    function toLocalInput(date: Date) {
        const pad = (n: number) => String(n).padStart(2, "0");
        return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
    }

    function notifyError(error: unknown) {
        console.error(error);
        showToast(error instanceof Error ? error.message : "Request failed", "error");
    }
</script>

<div class="calibration-page">
    <div class="page-header">
        <div>
            <h1><i class="bi bi-activity"></i> Discharge Calibration</h1>
            <p>Create discharge events, follow samples to Vcutoff, and review saved SoH plus curve history.</p>
        </div>
        <button class="btn-secondary" onclick={() => refreshEvents()}>
            <i class="bi bi-arrow-clockwise"></i>
            Refresh
        </button>
    </div>

    <div class="tabs">
        <button class:active={activeTab === "event"} onclick={() => (activeTab = "event")}>Discharge Event</button>
        <button class:active={activeTab === "history"} onclick={() => (activeTab = "history")}>Discharge Event History</button>
    </div>

    {#if loading}
        <div class="panel empty">Loading discharge calibration...</div>
    {:else if $stringsState.length === 0}
        <div class="panel empty">No string has been configured yet.</div>
    {:else if activeTab === "event"}
        <section class="panel controls">
            <label>
                String
                <select bind:value={selectedStringKey} onchange={onStringChange}>
                    {#each $stringsState as str}
                        <option value={stringKey(str)}>str{str.stringIndex} - {str.stringName}</option>
                    {/each}
                </select>
            </label>
            <label>
                Start time
                <input type="datetime-local" bind:value={startTime} />
            </label>
            <label>
                Event type
                <select bind:value={eventType} onchange={onEventTypeChange}>
                    <option value="BASELINE_CALIBRATION">Baseline calibration</option>
                    <option value="SOH_CHECK">SoH check</option>
                </select>
            </label>
            {#if eventType === "SOH_CHECK"}
                <label>
                    Reference capacity source
                    <select bind:value={baselineCapacitySource}>
                        <option value="BASELINE_EVENT" disabled={!activeBaseline}>Active baseline event{activeBaseline ? "" : " (not available)"}</option>
                        <option value="NOMINAL_CAPACITY">Rated capacity</option>
                    </select>
                </label>
            {/if}
            <label>
                Rated capacity (Ah)
                <input type="number" step="0.1" value={selectedString?.ratedCapacity ?? ""} disabled />
            </label>
            <button class="btn-secondary" onclick={() => (showConfigDialog = true)}>
                <i class="bi bi-sliders"></i>
                Config
            </button>
            <button class="btn-primary" onclick={scheduleEvent} disabled={saving || !selectedStrId}>
                <i class="bi bi-calendar-plus"></i>
                Schedule Event
            </button>
        </section>

        <section class="panel">
            <div class="panel-title">
                <div>
                    <h2>Selected Discharge Event</h2>
                    {#if activeBaseline}
                        <span class="muted">Active reference: Event {activeBaseline.id}</span>
                    {:else}
                        <span class="muted">No active reference baseline yet</span>
                    {/if}
                </div>
                <div class="view-toggle">
                    <button class:active={eventDisplayMode === "latest"} onclick={() => setEventDisplayMode("latest")}>
                        Latest event
                    </button>
                    <button class:active={eventDisplayMode === "active"} disabled={!activeBaseline} onclick={() => setEventDisplayMode("active")}>
                        Active reference
                    </button>
                </div>
            </div>
            <div class="table-wrap">
                <table>
                    <thead>
                        <tr>
                            <th>Status</th>
                            <th>Type</th>
                            <th>Start</th>
                            <th>End</th>
                            <th>Used Ah</th>
                            <th>Domain current (A)</th>
                            <th>Raw current (A)</th>
                            <th>Sign mapping</th>
                            <th>Mode</th>
                            <th>SoH (%)</th>
                            <th>Actions</th>
                        </tr>
                    </thead>
                    <tbody>
                        {#if selectedEvent}
                            <tr>
                                <td><span class="badge {selectedEvent.status.toLowerCase()}">{selectedEvent.status}</span></td>
                                <td>{selectedEvent.eventType}</td>
                                <td>{formatDate(selectedEvent.startTime)}</td>
                                <td>{formatDate(selectedEvent.endTime)}</td>
                                <td>{formatNumber(selectedEvent.usedAh)}</td>
                                <td>{formatNumber(selectedEvent.domainCurrentA)}</td>
                                <td>{formatNumber(selectedEvent.rawCurrentA)}</td>
                                <td>{formatDirection(selectedEvent.currentDirection)}</td>
                                <td>{selectedEvent.automaticMode ? "Automatic" : "Manual"}</td>
                                <td>{formatNumber(selectedEvent.computedSoh, 1)}</td>
                                <td class="actions">
                                    {#if selectedEvent.status === "PENDING" || selectedEvent.status === "RUNNING"}
                                        <button class="icon-button warn" title="Stop" onclick={() => stopEvent(selectedEvent)}>
                                            <i class="bi bi-stop-circle"></i>
                                        </button>
                                    {/if}
                                    {#if canDeleteEvent(selectedEvent)}
                                        <button class="icon-button danger" title="Delete" onclick={() => requestDeleteEvent(selectedEvent)}>
                                            <i class="bi bi-trash"></i>
                                        </button>
                                    {/if}
                                </td>
                            </tr>
                        {:else}
                            <tr><td colspan="11" class="empty">No discharge event for this string.</td></tr>
                        {/if}
                    </tbody>
                </table>
            </div>
            {#if selectedEvent?.failureReason}
                <div class="warning">{selectedEvent.failureReason}</div>
            {/if}
        </section>

        <section class="panel">
            <div class="chart-title-row">
                <h2>Voltage Curve</h2>
                <div class="zoom-controls" aria-label="Voltage curve zoom controls">
                    <button class="icon-button" title="Zoom out" onclick={() => setVoltageChartZoom(voltageChartZoom / 1.5)} disabled={voltageChartZoom <= 1}>
                        <i class="bi bi-zoom-out"></i>
                    </button>
                    <span class="zoom-level">{formatVoltageChartZoom()}</span>
                    <button class="icon-button" title="Zoom in" onclick={() => setVoltageChartZoom(voltageChartZoom * 1.5)} disabled={voltageChartZoom >= 8}>
                        <i class="bi bi-zoom-in"></i>
                    </button>
                    <button class="btn-secondary small" onclick={() => setVoltageChartZoom(1)} disabled={voltageChartZoom === 1}>Reset</button>
                </div>
            </div>
            <div class="chart-shell">
                <div class="y-axis-title">Average voltage (V)</div>
                <div class="ah-axis-title">Used Ah</div>
                <div class="chart-y-ticks">
                    {#each voltageTicks() as tick}
                        <span style={`top: ${tickY(tick)}%`}>{formatVoltageTick(tick)}</span>
                    {/each}
                </div>
                <div class="chart-ah-y-ticks">
                    {#each usedAhTicks() as tick}
                        <span style={`top: ${tickAhY(tick)}%`}>{formatNumber(tick, 2)}</span>
                    {/each}
                </div>
                <div class="chart-scroll-area">
                    <div class="chart-scroll-inner" style={`width: ${chartInnerWidthPct()}%`}>
                        <div class="chart-plot">
                    <svg viewBox="0 0 100 100" preserveAspectRatio="none" class="chart">
                        {#each voltageTicks() as tick}
                            <line x1="0" x2="100" y1={tickY(tick)} y2={tickY(tick)} class="grid-line"></line>
                        {/each}
                        {#each timeTicks() as tick}
                            <line x1={tickX(tick)} x2={tickX(tick)} y1="0" y2="100" class="grid-line"></line>
                        {/each}
                        <path d={rawVoltagePath()} class="line voltage"></path>
                        <path d={rawAhPath()} class="line ah"></path>
                    </svg>
                    <div class="point-layer">
                        {#each rawVoltagePoints() as point}
                            <span class="measurement-point voltage-point" style={`left: ${point.x}%; top: ${point.y}%`}></span>
                        {/each}
                        {#each rawAhPoints() as point}
                            <span class="measurement-point ah-point" style={`left: ${point.x}%; top: ${point.y}%`}></span>
                        {/each}
                    </div>
                </div>
                        <div class="chart-x-ticks">
                    {#each timeTicks() as tick}
                        <span style={`left: ${tickX(tick)}%`}>{formatTimeTick(tick)}</span>
                    {/each}
                </div>
                    </div>
                </div>
                <div class="x-axis-title">Scaled discharge duration (×{selectedEvent?.timeScaleFactor ?? config.timeScaleFactor})</div>
            </div>
            <div class="legend"><span class="voltage-dot"></span> Average voltage (V) <span class="ah-dot"></span> Used Ah</div>
        </section>
    {:else}
        <section class="panel">
            <div class="panel-title">
                <h2>Discharge Event History</h2>
                <label class="history-filter">
                    String
                    <select bind:value={selectedStringKey} onchange={onStringChange}>
                        {#each $stringsState as str}
                            <option value={stringKey(str)}>str{str.stringIndex} - {str.stringName}</option>
                        {/each}
                    </select>
                </label>
            </div>
            <div class="history-toolbar">
                <div class="filter-group">
                    <button class:active={historyEventType === "BASELINE_CALIBRATION"} onclick={() => setHistoryEventType("BASELINE_CALIBRATION")}>
                        Baseline calibration
                    </button>
                    <button class:active={historyEventType === "SOH_CHECK"} onclick={() => setHistoryEventType("SOH_CHECK")}>
                        SoH check
                    </button>
                </div>
                <div class="filter-group status">
                    <button class:active={historyStatus === "SUCCESS"} onclick={() => setHistoryStatus("SUCCESS")}>
                        Success
                    </button>
                    <button class:active={historyStatus === "FAILED"} onclick={() => setHistoryStatus("FAILED")}>
                        Failed
                    </button>
                </div>
            </div>
            <div class="table-wrap">
                <table>
                    <thead>
                        <tr>
                            <th>Event</th>
                            <th>String</th>
                            <th>Status</th>
                            <th>Reference</th>
                            <th>Start</th>
                            <th>End</th>
                            <th>Used Ah</th>
                            <th>SoH (%)</th>
                            <th>Actions</th>
                        </tr>
                    </thead>
                    <tbody>
                        {#each historyEvents as event}
                            <tr
                                class:selected={event.id === selectedEvent?.id}
                                class:active-baseline-row={event.status === "SUCCESS" && event.activeBaseline}
                            >
                                <td>{event.id}</td>
                                <td>{event.strId}</td>
                                <td><span class="badge {event.status.toLowerCase()}">{event.status}</span></td>
                                <td>
                                    <div class="reference-badges">
                                        {#if event.activeBaseline}
                                            <span class="reference-pill baseline">Active baseline</span>
                                        {:else}
                                            <span class="muted">-</span>
                                        {/if}
                                    </div>
                                </td>
                                <td>{formatDate(event.startTime)}</td>
                                <td>{formatDate(event.endTime)}</td>
                                <td>{formatNumber(event.usedAh)}</td>
                                <td>{formatNumber(event.computedSoh, 1)}</td>
                                <td class="actions">
                                    <button class="icon-button" title="View samples" onclick={() => selectEvent(event)}>
                                        <i class="bi bi-graph-up"></i>
                                    </button>
                                    {#if event.status === "SUCCESS" && event.eventType === "BASELINE_CALIBRATION" && !event.activeBaseline && !baselineLocked}
                                        <button class="btn-secondary small" onclick={() => activateBaseline(event)}>Promote baseline</button>
                                    {:else if event.status === "SUCCESS" && event.eventType === "BASELINE_CALIBRATION" && !event.activeBaseline && baselineLocked}
                                        <button class="btn-secondary small" disabled title="Baseline is locked after the first SoH check event">Locked</button>
                                    {/if}
                                    {#if canDeleteEvent(event)}
                                        <button class="icon-button danger" title="Delete" onclick={() => requestDeleteEvent(event)}>
                                            <i class="bi bi-trash"></i>
                                        </button>
                                    {/if}
                                </td>
                            </tr>
                        {:else}
                            <tr>
                                <td colspan="9" class="empty">
                                    No {historyStatus.toLowerCase()} {historyEventType === "BASELINE_CALIBRATION" ? "baseline calibration" : "SoH check"} events for this string.
                                </td>
                            </tr>
                        {/each}
                    </tbody>
                </table>
            </div>
        </section>

        <section class="panel">
            <div class="chart-title-row">
                <h2>Event {selectedEvent?.id ?? "-"} Voltage Curve</h2>
                <div class="zoom-controls" aria-label="Voltage curve zoom controls">
                    <button class="icon-button" title="Zoom out" onclick={() => setVoltageChartZoom(voltageChartZoom / 1.5)} disabled={voltageChartZoom <= 1}>
                        <i class="bi bi-zoom-out"></i>
                    </button>
                    <span class="zoom-level">{formatVoltageChartZoom()}</span>
                    <button class="icon-button" title="Zoom in" onclick={() => setVoltageChartZoom(voltageChartZoom * 1.5)} disabled={voltageChartZoom >= 8}>
                        <i class="bi bi-zoom-in"></i>
                    </button>
                    <button class="btn-secondary small" onclick={() => setVoltageChartZoom(1)} disabled={voltageChartZoom === 1}>Reset</button>
                </div>
            </div>
            <div class="chart-shell">
                <div class="y-axis-title">Average voltage (V)</div>
                <div class="ah-axis-title">Used Ah</div>
                <div class="chart-y-ticks">
                    {#each voltageTicks() as tick}
                        <span style={`top: ${tickY(tick)}%`}>{formatVoltageTick(tick)}</span>
                    {/each}
                </div>
                <div class="chart-ah-y-ticks">
                    {#each usedAhTicks() as tick}
                        <span style={`top: ${tickAhY(tick)}%`}>{formatNumber(tick, 2)}</span>
                    {/each}
                </div>
                <div class="chart-scroll-area">
                    <div class="chart-scroll-inner" style={`width: ${chartInnerWidthPct()}%`}>
                        <div class="chart-plot">
                    <svg viewBox="0 0 100 100" preserveAspectRatio="none" class="chart">
                        {#each voltageTicks() as tick}
                            <line x1="0" x2="100" y1={tickY(tick)} y2={tickY(tick)} class="grid-line"></line>
                        {/each}
                        {#each timeTicks() as tick}
                            <line x1={tickX(tick)} x2={tickX(tick)} y1="0" y2="100" class="grid-line"></line>
                        {/each}
                        <path d={rawVoltagePath()} class="line voltage"></path>
                        <path d={rawAhPath()} class="line ah"></path>
                    </svg>
                    <div class="point-layer">
                        {#each rawVoltagePoints() as point}
                            <span class="measurement-point voltage-point" style={`left: ${point.x}%; top: ${point.y}%`}></span>
                        {/each}
                        {#each rawAhPoints() as point}
                            <span class="measurement-point ah-point" style={`left: ${point.x}%; top: ${point.y}%`}></span>
                        {/each}
                    </div>
                </div>
                        <div class="chart-x-ticks">
                    {#each timeTicks() as tick}
                        <span style={`left: ${tickX(tick)}%`}>{formatTimeTick(tick)}</span>
                    {/each}
                </div>
                    </div>
                </div>
                <div class="x-axis-title">Scaled discharge duration (×{selectedEvent?.timeScaleFactor ?? config.timeScaleFactor})</div>
            </div>
            <div class="legend"><span class="voltage-dot"></span> Average voltage (V) <span class="ah-dot"></span> Used Ah</div>
        </section>
    {/if}

    <section class="panel">
        <div class="panel-title">
            <div>
                <h2>Current Evidence</h2>
                <span class="muted">Domain convention: discharge is positive; charge is negative.</span>
            </div>
            {#if selectedEvent}
                <span class="reference-pill">{formatProvenance(selectedEvent.currentProvenance)} · {formatDirection(selectedEvent.currentDirection)}</span>
            {/if}
        </div>
        <div class="table-wrap">
            <table>
                <thead>
                    <tr>
                        <th>Sample time</th>
                        <th>Raw current (A)</th>
                        <th>Domain current (A)</th>
                        <th>Mapping</th>
                        <th>Validity</th>
                        <th>Used Ah</th>
                    </tr>
                </thead>
                <tbody>
                    {#each samples as sample}
                        <tr>
                            <td>{formatDate(sample.sampleTime)}</td>
                            <td>{formatNumber(sample.rawCurrentA)}</td>
                            <td>{formatNumber(sample.domainCurrentA)}</td>
                            <td>{formatDirection(sample.currentDirection)} ({formatProvenance(sample.currentProvenance)})</td>
                            <td>{sample.sampleValid === true ? "Valid" : sample.sampleValid === false ? "Invalid" : "Unknown (legacy)"}</td>
                            <td>{formatNumber(sample.usedAh)}</td>
                        </tr>
                    {:else}
                        <tr><td colspan="6" class="empty">No persisted current samples for this event.</td></tr>
                    {/each}
                </tbody>
            </table>
        </div>
    </section>
</div>

{#if showConfigDialog}
    <div class="dialog-backdrop" role="button" tabindex="0" onclick={() => (showConfigDialog = false)} onkeydown={(e) => e.key === "Escape" && (showConfigDialog = false)}>
        <div class="dialog" role="dialog" tabindex="-1" onclick={(e) => e.stopPropagation()} onkeydown={(e) => e.stopPropagation()}>
            <h2>Discharge Config</h2>
            <div class="config-grid">
                <label>
                    Current direction
                    <select bind:value={config.dischargeCurrentDirection}>
                        <option value="NEGATIVE">Negative current discharges</option>
                        <option value="POSITIVE">Positive current discharges</option>
                    </select>
                    <span class="muted">Saved changes apply to new events. Active events keep their snapshotted mapping.</span>
                </label>
                <label>
                    Auto start current (A)
                    <input type="number" min="0" step="0.1" bind:value={config.automaticStartCurrentA} />
                </label>
                <label>
                    Auto stop current (A)
                    <input type="number" min="0" step="0.1" bind:value={config.automaticStopCurrentA} />
                </label>
                <label>
                    Sample interval (virtual seconds; 1800 = 30 minutes)
                    <input type="number" min="1" step="1" bind:value={config.sampleIntervalSeconds} />
                </label>
                <label>
                    Time scale factor
                    <input type="number" min="0.000001" step="1" bind:value={config.timeScaleFactor} />
                </label>
                <label>
                    Invalid sample limit
                    <input type="number" min="1" step="1" bind:value={config.invalidSampleLimit} />
                </label>
                <label>
                    Rising voltage sample limit
                    <input type="number" min="1" step="1" bind:value={config.risingVoltageSampleLimit} />
                </label>
                <label class="checkbox">
                    <input type="checkbox" bind:checked={config.automaticMode} />
                    Automatic mode default
                </label>
            </div>
            <div class="dialog-actions">
                <button class="btn-secondary" onclick={() => (showConfigDialog = false)}>Cancel</button>
                <button class="btn-primary" onclick={saveConfig} disabled={saving}>Save</button>
            </div>
        </div>
    </div>
{/if}

{#if deleteConfirmEvent}
    <div class="dialog-backdrop" role="button" tabindex="0" onclick={() => (deleteConfirmEvent = null)} onkeydown={(e) => e.key === "Escape" && (deleteConfirmEvent = null)}>
        <div class="dialog confirm-dialog" role="dialog" tabindex="-1" onclick={(e) => e.stopPropagation()} onkeydown={(e) => e.stopPropagation()}>
            <h2>Delete Discharge Event</h2>
            <p>
                Delete event {deleteConfirmEvent.id} for {deleteConfirmEvent.strId}? This also removes its saved samples
                and SoC-voltage curve points.
            </p>
            <div class="dialog-actions">
                <button class="btn-secondary" onclick={() => (deleteConfirmEvent = null)}>Cancel</button>
                <button class="btn-danger" onclick={confirmDeleteEvent} disabled={saving}>Delete</button>
            </div>
        </div>
    </div>
{/if}

<style>
    .calibration-page {
        display: flex;
        flex-direction: column;
        gap: 16px;
    }

    .page-header,
    .panel-title,
    .controls,
    .tabs,
    .view-toggle,
    .dialog-actions {
        display: flex;
        align-items: center;
        gap: 12px;
    }

    .page-header {
        justify-content: space-between;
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
        font-size: 1rem;
        font-weight: 600;
    }

    p,
    .muted,
    .legend {
        color: #6b7280;
        font-size: 0.9rem;
    }

    .tabs {
        border-bottom: 1px solid #e5e7eb;
    }

    .tabs button {
        border: 0;
        background: transparent;
        color: #374151;
        padding: 12px 16px;
        border-bottom: 3px solid transparent;
        font-weight: 600;
        cursor: pointer;
    }

    .tabs button.active {
        color: var(--primary-color);
        border-bottom-color: var(--primary-color);
    }

    .view-toggle {
        gap: 0;
        border: 1px solid #cbd5e1;
        border-radius: 6px;
        overflow: hidden;
    }

    .view-toggle button {
        height: 34px;
        border: 0;
        border-right: 1px solid #cbd5e1;
        background: #fff;
        color: #475569;
        padding: 0 12px;
        font-weight: 600;
        cursor: pointer;
    }

    .view-toggle button:last-child {
        border-right: 0;
    }

    .view-toggle button.active {
        background: #eaf1ff;
        color: var(--primary-color);
    }

    .panel {
        background: #fff;
        border: 1px solid #e5e7eb;
        border-radius: 8px;
        padding: 16px;
        box-shadow: 0 1px 4px rgba(15, 23, 42, 0.06);
    }

    .panel-title {
        justify-content: space-between;
        margin-bottom: 12px;
    }

    .controls {
        align-items: end;
        flex-wrap: wrap;
    }

    label {
        display: flex;
        flex-direction: column;
        gap: 6px;
        min-width: 180px;
        color: #4b5563;
        font-size: 0.82rem;
        font-weight: 600;
    }

    .checkbox {
        flex-direction: row;
        align-items: center;
        min-width: auto;
        padding-bottom: 10px;
    }

    input,
    select {
        height: 38px;
        border: 1px solid #cbd5e1;
        border-radius: 6px;
        padding: 0 10px;
        font: inherit;
        color: #111827;
        background: #fff;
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

    tr.selected {
        background: #eef4ff;
    }

    tr.active-baseline-row {
        background: #ecfdf3;
    }

    tr.active-baseline-row.selected {
        background: #dcfce7;
    }

    tr.active-baseline-row td:first-child {
        border-left: 4px solid #16a34a;
    }

    .reference-badges {
        display: flex;
        align-items: center;
        gap: 6px;
    }

    .reference-pill {
        display: inline-flex;
        align-items: center;
        border-radius: 999px;
        padding: 4px 9px;
        font-size: 0.74rem;
        font-weight: 700;
        white-space: nowrap;
    }

    .reference-pill.baseline {
        border: 1px solid #86efac;
        color: #15803d;
        background: #dcfce7;
    }

    .empty {
        text-align: center;
        color: #6b7280;
        padding: 24px;
    }

    .badge {
        display: inline-flex;
        justify-content: center;
        min-width: 76px;
        border-radius: 999px;
        padding: 5px 10px;
        font-size: 0.75rem;
        font-weight: 700;
        background: #e5e7eb;
        color: #374151;
    }

    .badge.running,
    .badge.pending {
        background: #dbeafe;
        color: #1d4ed8;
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

    .badge.stopped {
        background: #fef3c7;
        color: #b45309;
    }

    .actions {
        display: flex;
        gap: 8px;
        align-items: center;
    }

    .btn-primary,
    .btn-secondary,
    .btn-danger,
    .icon-button {
        display: inline-flex;
        align-items: center;
        justify-content: center;
        gap: 8px;
        border-radius: 6px;
        cursor: pointer;
        font-weight: 600;
        height: 38px;
    }

    .btn-primary {
        border: 1px solid var(--primary-color);
        color: #fff;
        background: var(--primary-color);
        padding: 0 16px;
    }

    .btn-secondary {
        border: 1px solid #cbd5e1;
        color: #1f3f99;
        background: #fff;
        padding: 0 14px;
    }

    .btn-danger {
        border: 1px solid #dc2626;
        color: #fff;
        background: #dc2626;
        padding: 0 16px;
    }

    .small {
        height: 30px;
        padding: 0 10px;
        font-size: 0.78rem;
    }

    .icon-button {
        width: 34px;
        height: 34px;
        border: 1px solid #dbe3ef;
        color: #1f3f99;
        background: #fff;
    }

    .icon-button.warn {
        color: #b91c1c;
    }

    .icon-button.danger {
        color: #dc2626;
    }

    button:disabled {
        cursor: not-allowed;
        opacity: 0.55;
    }

    .warning {
        margin-top: 12px;
        border: 1px solid #fbbf24;
        color: #92400e;
        background: #fffbeb;
        border-radius: 6px;
        padding: 10px 12px;
        font-size: 0.85rem;
    }

    .chart-grid {
        display: grid;
        grid-template-columns: repeat(2, minmax(0, 1fr));
        gap: 16px;
    }

    .chart-title-row {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 12px;
    }

    .zoom-controls {
        display: flex;
        align-items: center;
        gap: 8px;
    }

    .zoom-level {
        min-width: 34px;
        color: #475569;
        font-size: 0.82rem;
        font-weight: 600;
        text-align: center;
    }

    .chart-shell {
        position: relative;
        display: grid;
        grid-template-columns: 46px minmax(0, 1fr) 46px;
        grid-template-rows: 240px 28px 18px;
        gap: 0 8px;
        margin-top: 16px;
    }

    .chart-scroll-area {
        grid-column: 2;
        grid-row: 1 / 3;
        min-width: 0;
        overflow-x: auto;
        overflow-y: hidden;
        padding-bottom: 2px;
    }

    .chart-scroll-inner {
        display: grid;
        grid-template-rows: 240px 28px;
        height: 268px;
        min-width: 100%;
    }

    .chart-plot {
        position: relative;
        grid-column: 1;
        grid-row: 1;
        min-width: 0;
        border-left: 1px solid #cbd5e1;
        border-bottom: 1px solid #cbd5e1;
    }

    .chart {
        width: 100%;
        height: 100%;
        display: block;
        overflow: visible;
    }

    .chart-y-ticks {
        position: relative;
        grid-column: 1;
        grid-row: 1;
        color: #64748b;
        font-size: 0.74rem;
    }

    .chart-ah-y-ticks {
        position: relative;
        grid-column: 3;
        grid-row: 1;
        color: #64748b;
        font-size: 0.74rem;
    }

    .chart-ah-y-ticks span {
        position: absolute;
        left: 0;
        transform: translateY(-50%);
        white-space: nowrap;
    }

    .chart-y-ticks span {
        position: absolute;
        right: 0;
        transform: translateY(-50%);
        white-space: nowrap;
    }

    .chart-x-ticks {
        position: relative;
        grid-column: 1;
        grid-row: 2;
        color: #64748b;
        font-size: 0.7rem;
    }

    .chart-x-ticks span {
        position: absolute;
        top: 7px;
        transform: translateX(-50%);
        white-space: nowrap;
    }

    .chart-x-ticks span:first-child {
        transform: translateX(0);
    }

    .chart-x-ticks span:last-child {
        transform: translateX(-100%);
    }

    .x-axis-title {
        grid-column: 2;
        grid-row: 3;
        color: #64748b;
        font-size: 0.78rem;
        text-align: center;
    }

    .y-axis-title {
        position: absolute;
        left: -8px;
        top: 120px;
        color: #64748b;
        font-size: 0.78rem;
        transform: rotate(-90deg);
        transform-origin: left center;
        white-space: nowrap;
    }

    .ah-axis-title {
        position: absolute;
        right: -8px;
        top: 120px;
        color: #64748b;
        font-size: 0.78rem;
        transform: rotate(90deg);
        transform-origin: right center;
        white-space: nowrap;
    }

    .line {
        fill: none;
        stroke-width: 2.4;
        vector-effect: non-scaling-stroke;
    }

    .grid-line {
        stroke: #eef2f7;
        stroke-width: 1;
        vector-effect: non-scaling-stroke;
    }

    .point-layer {
        position: absolute;
        inset: 0;
        pointer-events: none;
    }

    .measurement-point {
        position: absolute;
        width: 4px;
        height: 4px;
        border-radius: 50%;
        transform: translate(-50%, -50%);
        box-shadow: 0 0 0 1px rgba(255, 255, 255, 0.85);
        opacity: 0.85;
    }

    .voltage-point {
        background: #2563eb;
    }

    .ah-point {
        background: #16a34a;
    }

    .voltage {
        stroke: #2563eb;
    }

    .ah {
        stroke: #16a34a;
    }

    .curve {
        stroke: #f97316;
    }

    .voltage-dot,
    .ah-dot {
        display: inline-block;
        width: 10px;
        height: 10px;
        border-radius: 50%;
        margin-left: 12px;
    }

    .voltage-dot {
        background: #2563eb;
    }

    .ah-dot {
        background: #16a34a;
    }

    .history-filter {
        min-width: 260px;
    }

    .history-toolbar {
        display: flex;
        justify-content: space-between;
        gap: 12px;
        margin-bottom: 12px;
        flex-wrap: wrap;
    }

    .filter-group {
        display: inline-flex;
        border: 1px solid #cbd5e1;
        border-radius: 6px;
        overflow: hidden;
        background: #fff;
    }

    .filter-group button {
        height: 34px;
        border: 0;
        border-right: 1px solid #cbd5e1;
        background: #fff;
        color: #475569;
        padding: 0 12px;
        font-weight: 600;
        cursor: pointer;
    }

    .filter-group button:last-child {
        border-right: 0;
    }

    .filter-group button.active {
        background: #eaf1ff;
        color: var(--primary-color);
    }

    .filter-group.status button.active:first-child {
        background: #dcfce7;
        color: #15803d;
    }

    .filter-group.status button.active:last-child {
        background: #fee2e2;
        color: #b91c1c;
    }

    .dialog-backdrop {
        position: fixed;
        inset: 0;
        z-index: 1000;
        display: flex;
        align-items: center;
        justify-content: center;
        background: rgba(15, 23, 42, 0.45);
    }

    .dialog {
        width: min(720px, calc(100vw - 32px));
        background: #fff;
        border-radius: 8px;
        padding: 20px;
        box-shadow: 0 20px 60px rgba(15, 23, 42, 0.28);
    }

    .confirm-dialog {
        width: min(460px, calc(100vw - 32px));
    }

    .config-grid {
        display: grid;
        grid-template-columns: repeat(2, minmax(0, 1fr));
        gap: 14px;
        margin: 16px 0;
    }

    .dialog-actions {
        justify-content: flex-end;
    }

    @media (max-width: 980px) {
        .chart-grid,
        .config-grid {
            grid-template-columns: 1fr;
        }
    }
</style>
