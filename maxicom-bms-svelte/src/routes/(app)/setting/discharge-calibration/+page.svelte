<script lang="ts">
    import { onDestroy, onMount } from "svelte";
    import { page } from "$app/stores";
    import type { BatteryString } from "$lib/interfaces/string.interface";
    import { loadStringsFromApi, stringsState } from "$lib/services/battery-string";
    import {
        appendCalibrationEvidence,
        createCalibrationEvent,
        executeCalibrationStageAction,
        getCalibrationEvent,
        listCalibrationEvents,
        loadCalibrationHistory,
        loadCalibrationSamples,
        startCalibrationEvent,
        type CalibrationActionCode,
        type CalibrationAllowedAction,
        type CalibrationDischargeMethod,
        type CalibrationEndpointMode,
        type CalibrationEventDetail,
        type CalibrationEventHistory,
        type CalibrationEventSummary,
        type CalibrationEventType,
        type CalibrationSample,
        type CalibrationStage,
        type DischargeCurrentDirection,
        type ManualEvidenceStatus,
    } from "$lib/services/discharge-calibration";
    import { showToast } from "$lib/services/toast.store";
    import { loadSessionPrincipal } from "$lib/services/auth.store";

    const OPEN_STATUSES = new Set(["ACTIVE", "BLOCKED", "REVALIDATION_REQUIRED"]);
    const EVIDENCE_STATUSES: ManualEvidenceStatus[] = [
        "RECORDED", "PASS", "FAIL", "MISSING_NOT_AVAILABLE", "NOT_APPLICABLE",
        "DATA_INVALID",
    ];
    const EVIDENCE_TYPES = [
        "PREREQUISITES_CONFIRMATION", "CHARGER_BOOST_CONFIRMATION", "CHARGER_FLOAT_CONFIRMATION",
        "LOAD_CONNECTED_CONFIRMATION", "LOAD_DISCONNECTED_CONFIRMATION", "RETURN_TO_SERVICE_CONFIRMATION",
        "MIDPOINT_VOLTAGE", "RIPPLE_BEFORE_LOAD", "RIPPLE_AFTER_LOAD",
        "CHARGER_OUTPUT_VOLTAGE", "CHARGER_OUTPUT_CURRENT", "HVAC_INSPECTION", "CONNECTOR_INSPECTION",
        "CORROSION_INSPECTION", "CASE_INSPECTION", "GROUND_IMBALANCE_INSPECTION", "LINKED_PERIODIC_CAPACITY_RECORD",
    ];

    let loading = $state(true);
    let pending = $state(false);
    let selectedStringKey = $state("");
    let summaries = $state<CalibrationEventSummary[]>([]);
    let selectedEventId = $state<number | null>(null);
    let detail = $state<CalibrationEventDetail | null>(null);
    let samples = $state<CalibrationSample[]>([]);
    let history = $state<CalibrationEventHistory | null>(null);
    let requestError = $state("");
    let canMutate = $state(false);
    let refreshTimer: ReturnType<typeof setInterval> | undefined;

    let eventType = $state<CalibrationEventType>("INITIAL_BASELINE");
    let currentDirection = $state<DischargeCurrentDirection>("NEGATIVE");
    let dischargeMethod = $state<CalibrationDischargeMethod>("C10");
    let endpointMode = $state<CalibrationEndpointMode>("FULL_CUTOFF");
    let targetDodPercent = $state(50);
    let referenceCalibrationEventId = $state<number | null>(null);

    let selectedActionCode = $state<CalibrationActionCode | "">("");
    let actionReason = $state("");
    let acknowledgedItems = $state<string[]>([]);
    let dangerConfirmed = $state(false);

    let evidenceType = $state("");
    let evidenceStatus = $state<ManualEvidenceStatus>("RECORDED");
    let evidenceNumericValue = $state<number | null>(null);
    let evidenceTextValue = $state("");
    let evidenceUnit = $state("");
    let evidenceInstrumentId = $state("");
    let evidenceResolution = $state<number | null>(null);
    let evidenceAccuracy = $state<number | null>(null);
    let evidenceCalibrationReference = $state("");
    let evidenceNote = $state("");
    let evidenceExternalReference = $state("");

    const selectedString = $derived($stringsState.find((value) => stringKey(value) === selectedStringKey) ?? null);
    const currentStage = $derived(detail?.stages.find((stage) => stage.calibrationStageId === detail?.currentStageId) ?? null);
    const dischargeStage = $derived(detail?.stages.find((stage) => stage.type === "DISCHARGE") ?? null);
    const finalFloatStage = $derived(detail?.stages.find((stage) => stage.type === "POST_RECHARGE_FLOAT") ?? detail?.stages.find((stage) => stage.type === "PRE_DISCHARGE_FLOAT") ?? null);
    const completionStage = $derived(detail?.stages.find((stage) => stage.type === "COMPLETION") ?? null);
    const selectedAction = $derived(detail?.allowedActions.find((action) => action.actionCode === selectedActionCode) ?? null);
    const latestSample = $derived(samples[0] ?? null);
    const inspectionEvent = $derived(eventType === "MONTHLY_INSPECTION" || eventType === "SIX_MONTH_INSPECTION");
    const completedBaselines = $derived(summaries.filter((event) => event.eventType === "INITIAL_BASELINE"
        && event.status === "COMPLETED" && event.baselineApproved));

    onMount(async () => {
        try {
            const principal = await loadSessionPrincipal();
            canMutate = principal.roles.includes("BMS_OPERATOR") || principal.roles.includes("PLATFORM_ADMIN");
            await loadStringsFromApi();
            const requested = $page.url.searchParams.get("stringId");
            const match = $stringsState.find((value) => stringKey(value) === requested || `str${value.stringIndex}` === requested);
            selectedStringKey = stringKey(match ?? $stringsState[0]);
            await reloadListAndSelection();
        } catch (error) {
            handleError(error);
        } finally {
            loading = false;
        }
        refreshTimer = setInterval(() => void pollEvent(), 3000);
    });

    onDestroy(() => refreshTimer && clearInterval(refreshTimer));

    function stringKey(value?: BatteryString | null) {
        return value ? `str${value.stringIndex}` : "";
    }

    async function reloadListAndSelection(preferredId?: number) {
        if (!selectedString) {
            summaries = [];
            detail = null;
            samples = [];
            history = null;
            return;
        }
        summaries = await listCalibrationEvents(selectedString.stringIndex);
        const approvedBaselines = summaries.filter((event) => event.eventType === "INITIAL_BASELINE"
            && event.status === "COMPLETED" && event.baselineApproved);
        if (referenceCalibrationEventId !== null && !approvedBaselines.some((event) =>
            event.calibrationEventId === referenceCalibrationEventId)) referenceCalibrationEventId = null;
        if (eventType === "PERIODIC_DISCHARGE" && referenceCalibrationEventId === null
            && approvedBaselines.length === 1) referenceCalibrationEventId = approvedBaselines[0].calibrationEventId;
        const nextId = preferredId ?? selectedEventId ?? summaries[0]?.calibrationEventId ?? null;
        selectedEventId = summaries.some((event) => event.calibrationEventId === nextId) ? nextId : summaries[0]?.calibrationEventId ?? null;
        await reloadSelected();
    }

    async function reloadSelected() {
        if (selectedEventId === null) {
            detail = null;
            samples = [];
            history = null;
            return;
        }
        const [nextDetail, nextSamples, nextHistory] = await Promise.all([
            getCalibrationEvent(selectedEventId),
            loadCalibrationSamples(selectedEventId),
            loadCalibrationHistory(selectedEventId),
        ]);
        detail = nextDetail;
        samples = [...nextSamples].sort((a, b) => b.sampleId - a.sampleId);
        history = nextHistory;
    }

    async function pollEvent() {
        if (pending || !selectedString || !detail || !OPEN_STATUSES.has(detail.status)) return;
        try {
            const nextSummaries = await listCalibrationEvents(selectedString.stringIndex);
            const next = nextSummaries.find((event) => event.calibrationEventId === detail?.calibrationEventId);
            summaries = nextSummaries;
            if (next && (next.measurementRevision !== detail.measurementRevision
                || next.eventVersion !== detail.eventVersion
                || next.status !== detail.status
                || next.currentStageId !== detail.currentStageId)) await reloadSelected();
        } catch {
            // Keep the visible server state; an explicit action will surface transport errors.
        }
    }

    async function changeString() {
        selectedEventId = null;
        detail = null;
        samples = [];
        history = null;
        requestError = "";
        await runRequest(() => reloadListAndSelection(), false);
    }

    async function selectEvent(id: number) {
        selectedEventId = id;
        requestError = "";
        resetActionForm();
        await runRequest(reloadSelected, false);
    }

    function updateEventType() {
        if (eventType === "INITIAL_BASELINE") {
            dischargeMethod = "C10";
            endpointMode = "FULL_CUTOFF";
        } else if (eventType === "PERIODIC_DISCHARGE") {
            dischargeMethod = "PERIODIC";
            if (referenceCalibrationEventId === null && completedBaselines.length === 1) {
                referenceCalibrationEventId = completedBaselines[0].calibrationEventId;
            }
        }
    }

    async function createEvent() {
        if (!selectedString) return;
        await runRequest(async () => {
            const base = {
                stringIndex: selectedString.stringIndex,
                currentDirection,
            };
            const created = eventType === "MONTHLY_INSPECTION"
                ? await createCalibrationEvent({ ...base, eventType: "MONTHLY_INSPECTION" })
                : eventType === "SIX_MONTH_INSPECTION"
                    ? await createCalibrationEvent({ ...base, eventType: "SIX_MONTH_INSPECTION" })
                    : eventType === "INITIAL_BASELINE"
                        ? await createCalibrationEvent({ ...base, eventType, dischargeMethod: dischargeMethod === "C5" ? "C5" : "C10", dischargeEndpointMode: "FULL_CUTOFF" })
                        : await createCalibrationEvent({
                        ...base,
                        eventType: "PERIODIC_DISCHARGE",
                        dischargeMethod: "PERIODIC",
                        dischargeEndpointMode: endpointMode,
                        ...(endpointMode === "PARTIAL_DOD" ? { targetDodPercent } : {}),
                        ...(referenceCalibrationEventId === null ? {} : { referenceCalibrationEventId }),
                    });
            selectedEventId = created.calibrationEventId;
            showToast("Calibration Event draft created", "success");
            await reloadListAndSelection(created.calibrationEventId);
        });
    }

    async function startEvent() {
        if (!detail) return;
        await runRequest(async () => {
            const updated = await startCalibrationEvent(detail!.calibrationEventId, detail!.eventVersion);
            detail = updated;
            resetActionForm();
            showToast("Calibration Event started", "success");
            await reloadListAndSelection(updated.calibrationEventId);
        });
    }

    function chooseAction(code: CalibrationActionCode) {
        selectedActionCode = code;
        actionReason = "";
        acknowledgedItems = [];
        dangerConfirmed = false;
    }

    function toggleAcknowledgement(item: string) {
        acknowledgedItems = acknowledgedItems.includes(item)
            ? acknowledgedItems.filter((value) => value !== item)
            : [...acknowledgedItems, item];
    }

    function actionReady(action: CalibrationAllowedAction | null) {
        if (!action?.enabled) return false;
        if (action.requiresReason && !actionReason.trim()) return false;
        if (action.requiresAcknowledgement && action.acknowledgementItems.some((item) => !acknowledgedItems.includes(item))) return false;
        return action.intent !== "DANGER" || dangerConfirmed;
    }

    async function executeAction() {
        if (!detail || !currentStage || !selectedAction || !actionReady(selectedAction)) return;
        const eventId = detail.calibrationEventId;
        await runRequest(async () => {
            await executeCalibrationStageAction({
                calibrationEventId: eventId,
                calibrationStageId: currentStage.calibrationStageId,
                actionCode: selectedAction.actionCode,
                expectedEventVersion: detail!.eventVersion,
                ...(actionReason.trim() ? { reason: actionReason.trim() } : {}),
                ...(selectedAction.requiresAcknowledgement ? { acknowledgedEvidence: acknowledgedItems } : {}),
            });
            resetActionForm();
            showToast("Stage action accepted", "success");
            await reloadListAndSelection(eventId);
        }, true);
    }

    async function appendEvidence() {
        if (!detail || !currentStage || !evidenceType.trim()) return;
        const eventId = detail.calibrationEventId;
        await runRequest(async () => {
            await appendCalibrationEvidence({
                calibrationEventId: eventId,
                calibrationStageId: currentStage.calibrationStageId,
                expectedEventVersion: detail!.eventVersion,
                evidenceType: evidenceType.trim(),
                status: evidenceStatus,
                ...(evidenceNumericValue === null ? {} : { numericValue: evidenceNumericValue }),
                ...(evidenceTextValue.trim() ? { textValue: evidenceTextValue.trim() } : {}),
                ...(evidenceUnit.trim() ? { unit: evidenceUnit.trim() } : {}),
                ...(evidenceInstrumentId.trim() ? { instrumentId: evidenceInstrumentId.trim() } : {}),
                ...(evidenceResolution === null ? {} : { instrumentResolution: evidenceResolution }),
                ...(evidenceAccuracy === null ? {} : { instrumentAccuracy: evidenceAccuracy }),
                ...(evidenceCalibrationReference.trim() ? { calibrationReference: evidenceCalibrationReference.trim() } : {}),
                ...(evidenceNote.trim() ? { note: evidenceNote.trim() } : {}),
                ...(evidenceExternalReference.trim() ? { externalReference: evidenceExternalReference.trim() } : {}),
            });
            clearEvidenceForm();
            showToast("Evidence recorded", "success");
            await reloadListAndSelection(eventId);
        }, true);
    }

    async function runRequest(operation: () => Promise<void>, reloadAfterFailure = false) {
        pending = true;
        requestError = "";
        try {
            await operation();
        } catch (error) {
            resetActionForm();
            requestError = errorMessage(error);
            if (reloadAfterFailure) {
                try { await reloadSelected(); } catch { /* Preserve the original server error. */ }
            }
            showToast(requestError, "error");
        } finally {
            pending = false;
        }
    }

    function handleError(error: unknown) {
        requestError = errorMessage(error);
        showToast(requestError, "error");
    }

    function errorMessage(error: unknown) {
        return error instanceof Error ? error.message : "Request failed";
    }

    function resetActionForm() {
        selectedActionCode = "";
        actionReason = "";
        acknowledgedItems = [];
        dangerConfirmed = false;
    }

    function clearEvidenceForm() {
        evidenceType = "";
        evidenceStatus = "RECORDED";
        evidenceNumericValue = null;
        evidenceTextValue = "";
        evidenceUnit = "";
        evidenceInstrumentId = "";
        evidenceResolution = null;
        evidenceAccuracy = null;
        evidenceCalibrationReference = "";
        evidenceNote = "";
        evidenceExternalReference = "";
    }

    function formatDate(value?: string | null) {
        return value ? new Date(value).toLocaleString() : "—";
    }

    function formatNumber(value?: number | null, digits = 2) {
        return value === null || value === undefined || !Number.isFinite(value) ? "—" : value.toFixed(digits);
    }

    function label(value?: string | null) {
        return value ? value.replaceAll("_", " ").toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase()) : "—";
    }

    function stageTerminal(stage: CalibrationStage) {
        return ["COMPLETED", "SKIPPED", "FAILED"].includes(stage.state);
    }

    function prettyJson(value: unknown) {
        return JSON.stringify(value, null, 2);
    }
</script>

<svelte:head><title>Calibration Event</title></svelte:head>

<div class="calibration-page">
    <header class="page-header">
        <div>
            <h1><i class="bi bi-activity"></i> Calibration Event</h1>
            <p>Operator-guided battery baseline, inspection, discharge, recharge, and immutable evidence records.</p>
        </div>
        <button class="btn-secondary" disabled={pending || !selectedString} onclick={() => runRequest(() => reloadListAndSelection(), false)}>
            <i class="bi bi-arrow-clockwise"></i> Refresh
        </button>
    </header>

    {#if requestError}<div class="error-banner" role="alert">{requestError}</div>{/if}

    {#if loading}
        <section class="panel empty">Loading Calibration Events…</section>
    {:else if $stringsState.length === 0}
        <section class="panel empty">No BMS string has been configured.</section>
    {:else}
        <section class="panel selector-row">
            <label>String
                <select bind:value={selectedStringKey} disabled={pending} onchange={changeString}>
                    {#each $stringsState as value}<option value={stringKey(value)}>str{value.stringIndex} — {value.stringName}</option>{/each}
                </select>
            </label>
            <div class="string-facts">
                <span>{selectedString?.cellQty ?? "—"} cells</span>
                <span>{formatNumber(selectedString?.ratedCapacity, 1)} Ah</span>
                <span>Cutoff {formatNumber(selectedString?.cutoffVoltage, 3)} V/cell</span>
            </div>
        </section>

        {#if canMutate}<section class="panel">
            <div class="panel-title">
                <div><h2>Create Calibration Event</h2><p>Creates a server-side DRAFT with an immutable policy snapshot.</p></div>
            </div>
            <form class="form-grid" onsubmit={(event) => { event.preventDefault(); void createEvent(); }}>
                <label>Event type
                    <select bind:value={eventType} onchange={updateEventType} disabled={pending}>
                        <option value="INITIAL_BASELINE">Initial Baseline</option>
                        <option value="MONTHLY_INSPECTION">Monthly Inspection</option>
                        <option value="SIX_MONTH_INSPECTION">Six-Month Inspection</option>
                        <option value="PERIODIC_DISCHARGE">Periodic Discharge</option>
                    </select>
                </label>
                <label>Current polarity mapping
                    <select bind:value={currentDirection} disabled={pending}>
                        <option value="NEGATIVE">Raw negative means discharge</option>
                        <option value="POSITIVE">Raw positive means discharge</option>
                    </select>
                </label>
                {#if !inspectionEvent}
                    {#if eventType === "INITIAL_BASELINE"}
                        <label>Discharge profile
                            <select bind:value={dischargeMethod} disabled={pending}><option value="C10">C10 / 10 h</option><option value="C5">C5 / 5 h</option></select>
                        </label>
                    {:else}
                        <label>Endpoint plan
                            <select bind:value={endpointMode} disabled={pending}><option value="PARTIAL_DOD">Partial DOD</option><option value="FULL_CUTOFF">Full cutoff</option></select>
                        </label>
                        {#if endpointMode === "PARTIAL_DOD"}
                            <label>Target DOD (%)<input type="number" min="35" max="65" step="1" bind:value={targetDodPercent} required disabled={pending} /></label>
                        {/if}
                        <label>Reference Initial Baseline
                            <select bind:value={referenceCalibrationEventId} required disabled={pending}>
                                <option value={null} disabled>Select an approved baseline</option>
                                {#each completedBaselines as baseline}<option value={baseline.calibrationEventId}>Event #{baseline.calibrationEventId}</option>{/each}
                            </select>
                        </label>
                    {/if}
                {/if}
                <div class="form-action"><button class="btn-primary" type="submit" disabled={pending || !selectedString || (eventType === "PERIODIC_DISCHARGE" && referenceCalibrationEventId === null)}>Create Draft</button></div>
            </form>
        </section>{/if}

        <div class="workspace-grid">
            <aside class="panel event-list" aria-label="Calibration Event history list">
                <div class="panel-title"><div><h2>Records</h2><p>{summaries.length} event{summaries.length === 1 ? "" : "s"}</p></div></div>
                {#each summaries as event}
                    <button class:selected={event.calibrationEventId === selectedEventId} onclick={() => selectEvent(event.calibrationEventId)} disabled={pending}>
                        <span><strong>#{event.calibrationEventId} · {label(event.eventType)}</strong><small>{formatDate(event.createdAt)}</small></span>
                        <span class="badge {event.status.toLowerCase()}">{label(event.status)}</span>
                    </button>
                {:else}<div class="empty">No Calibration Events for this string.</div>{/each}
            </aside>

            <main class="detail-column">
                {#if detail}
                    <section class="panel event-summary">
                        <div class="panel-title">
                            <div><h2>Event #{detail.calibrationEventId} · {label(detail.eventType)}</h2><p>Version {detail.eventVersion} · measurement revision {detail.measurementRevision}</p></div>
                            <span class="badge {detail.status.toLowerCase()}">{label(detail.status)}</span>
                        </div>
                        <dl class="facts">
                            <div><dt>String</dt><dd>{detail.configuration.stringKey}</dd></div>
                            <div><dt>Created</dt><dd>{formatDate(detail.createdAt)}</dd></div>
                            <div><dt>Created by</dt><dd>{detail.createdByName || "—"}</dd></div>
                            <div><dt>Mapping</dt><dd>{label(detail.configuration.currentDirection)} v{detail.configuration.mappingVersion}</dd></div>
                        </dl>
                        {#if detail.status === "DRAFT" && canMutate}
                            <div class="start-box"><div><strong>Draft is not active.</strong><p>Starting activates the first server-defined stage. No hardware is controlled.</p></div><button class="btn-primary" onclick={startEvent} disabled={pending}>Start Event</button></div>
                        {/if}
                    </section>

                    <section class="panel">
                        <div class="panel-title"><div><h2>Server-Defined Stages</h2><p>The stage changes only after an accepted versioned operator action.</p></div></div>
                        <div class="stage-list">
                            {#each detail.stages as stage}
                                <article class:current={stage.calibrationStageId === detail.currentStageId} class:terminal={stageTerminal(stage)} class="stage-card">
                                    <div class="stage-index">{stage.order + 1}</div>
                                    <div class="stage-body">
                                        <div class="stage-heading"><strong>{label(stage.type)}</strong><span class="badge {stage.state.toLowerCase()}">{label(stage.state)}</span></div>
                                        {#if stage.blockerCode}<div class="blocker"><strong>{stage.blockerCode}</strong>{#if stage.blockerDetail}<pre>{prettyJson(stage.blockerDetail)}</pre>{/if}</div>{/if}
                                        {#if stage.properties && Object.keys(stage.properties).length}<details><summary>Stage evidence and calculated properties</summary><pre>{prettyJson(stage.properties)}</pre></details>{/if}
                                        {#if stageTerminal(stage)}
                                            <dl class="terminal-audit">
                                                <div><dt>Accepted action</dt><dd>{label(stage.acceptedAction)}</dd></div>
                                                <div><dt>Actor / time</dt><dd>{stage.acceptedActor || stage.completedBy || "System"} · {formatDate(stage.acceptedAt ?? stage.completedAt)}</dd></div>
                                                <div><dt>Reason</dt><dd>{stage.acceptedReason || "—"}</dd></div>
                                                <div><dt>Acknowledged gaps</dt><dd>{stage.acknowledgedGaps.length ? stage.acknowledgedGaps.join("; ") : "None"}</dd></div>
                                            </dl>
                                        {/if}
                                    </div>
                                </article>
                            {/each}
                        </div>
                    </section>

                    {#if detail.blockers.length || detail.missingEvidence.length}
                        <section class="status-grid">
                            <div class="panel blocker-panel"><h2>Blocking Conditions</h2>{#each detail.blockers as item}<p>• {item}</p>{:else}<p>None</p>{/each}</div>
                            <div class="panel gaps-panel"><h2>Missing Evidence</h2>{#each detail.missingEvidence as item}<p>• {item}</p>{:else}<p>None</p>{/each}</div>
                        </section>
                    {/if}

                    {#if canMutate && currentStage && detail.allowedActions.length}
                        <section class="panel action-panel">
                            <div class="panel-title"><div><h2>Operator Actions · {label(currentStage.type)}</h2><p>Select only from the actions authorized by the server.</p></div></div>
                            <fieldset disabled={pending}>
                                <legend class="sr-only">Allowed stage actions</legend>
                                <div class="action-options">
                                    {#each detail.allowedActions as action}
                                        <label class:danger={action.intent === "DANGER"} class:disabled={!action.enabled} class:selected={selectedActionCode === action.actionCode} class="action-option">
                                            <input type="radio" name="stageAction" value={action.actionCode} checked={selectedActionCode === action.actionCode} disabled={!action.enabled} onchange={() => chooseAction(action.actionCode)} />
                                            <span><strong>{action.label}</strong><small>{label(action.intent)}</small>{#if action.disabledReason}<em>{action.disabledReason}</em>{/if}</span>
                                        </label>
                                    {/each}
                                </div>
                            </fieldset>
                            {#if selectedAction}
                                <div class="action-confirmation">
                                    {#if selectedAction.requiresReason}<label>Required reason<textarea bind:value={actionReason} rows="3" disabled={pending} required></textarea></label>{/if}
                                    {#if selectedAction.requiresAcknowledgement}
                                        <fieldset disabled={pending}><legend>Acknowledge each evidence gap</legend>
                                            {#each selectedAction.acknowledgementItems as item}<label class="check"><input type="checkbox" checked={acknowledgedItems.includes(item)} onchange={() => toggleAcknowledgement(item)} /> {item}</label>{/each}
                                        </fieldset>
                                    {/if}
                                    {#if selectedAction.intent === "DANGER"}<label class="check danger-check"><input type="checkbox" bind:checked={dangerConfirmed} disabled={pending} /> I understand this is a destructive terminal action.</label>{/if}
                                    <button class:btn-danger={selectedAction.intent === "DANGER"} class:btn-primary={selectedAction.intent !== "DANGER"} onclick={executeAction} disabled={pending || !actionReady(selectedAction)}>Confirm {selectedAction.label}</button>
                                </div>
                            {/if}
                        </section>
                    {/if}

                    {#if canMutate && currentStage}
                        <section class="panel">
                            <div class="panel-title"><div><h2>Manual Evidence</h2><p>Actor identity is taken from the authenticated session.</p></div></div>
                            <form class="form-grid evidence-form" onsubmit={(event) => { event.preventDefault(); void appendEvidence(); }}>
                                <label>Evidence type<select bind:value={evidenceType} required disabled={pending}><option value="">Select evidence…</option>{#each EVIDENCE_TYPES as type}<option value={type}>{label(type)}</option>{/each}</select></label>
                                <label>Status<select bind:value={evidenceStatus} disabled={pending}>{#each EVIDENCE_STATUSES as status}<option value={status}>{label(status)}</option>{/each}</select></label>
                                <label>Numeric value<input type="number" step="any" bind:value={evidenceNumericValue} disabled={pending} /></label>
                                <label>Text / result<input bind:value={evidenceTextValue} disabled={pending} /></label>
                                <label>Unit<input bind:value={evidenceUnit} disabled={pending} /></label>
                                <label>Instrument identity<input bind:value={evidenceInstrumentId} disabled={pending} /></label>
                                <label>Resolution<input type="number" min="0" step="any" bind:value={evidenceResolution} disabled={pending} /></label>
                                <label>Accuracy<input type="number" min="0" step="any" bind:value={evidenceAccuracy} disabled={pending} /></label>
                                <label>Calibration reference<input bind:value={evidenceCalibrationReference} disabled={pending} /></label>
                                <label>External reference<input bind:value={evidenceExternalReference} disabled={pending} /></label>
                                <label class="wide">Note<textarea rows="3" bind:value={evidenceNote} disabled={pending}></textarea></label>
                                <div class="form-action"><button class="btn-primary" type="submit" disabled={pending || !evidenceType.trim()}>Record Evidence</button></div>
                            </form>
                        </section>
                    {/if}

                    {#if dischargeStage?.properties || finalFloatStage?.properties || completionStage?.properties}
                        <section class="panel">
                            <div class="panel-title"><div><h2>Process Result Summary</h2><p>Calculated and confirmed values read directly from server stage properties.</p></div></div>
                            <dl class="facts measurement-facts">
                                <div><dt>Endpoint</dt><dd>{label(dischargeStage?.properties?.endpointType)}</dd></div>
                                <div><dt>Endpoint cell / voltage</dt><dd>{dischargeStage?.properties?.endpointCellIndex ?? "—"} / {formatNumber(dischargeStage?.properties?.endpointVoltageV, 3)} V</dd></div>
                                <div><dt>Endpoint source time</dt><dd>{formatDate(dischargeStage?.properties?.endpointMeasurementTime)}</dd></div>
                                <div><dt>Raw / corrected Ah</dt><dd>{formatNumber(dischargeStage?.properties?.rawUsedAh, 3)} / {formatNumber(dischargeStage?.properties?.correctedUsedAh, 3)} Ah</dd></div>
                                <div><dt>DOD / Kc</dt><dd>{formatNumber(dischargeStage?.properties?.currentDodPercent, 1)}% / {formatNumber(dischargeStage?.properties?.effectiveKc, 4)}</dd></div>
                                <div><dt>Representative discharge temperature</dt><dd>{formatNumber(dischargeStage?.properties?.representativeDischargeTemperatureC, 1)} °C</dd></div>
                                <div><dt>Float current / result</dt><dd>{formatNumber(finalFloatStage?.properties?.maxFloatCurrentA, 3)} A · {label(finalFloatStage?.properties?.testResult)}</dd></div>
                                <div><dt>Return to service</dt><dd>{completionStage?.properties?.returnToServiceConfirmed === true ? "Confirmed" : "Not confirmed"}</dd></div>
                            </dl>
                        </section>
                    {/if}

                    <section class="panel">
                        <div class="panel-title"><div><h2>Latest Measurement</h2><p>Immutable generation/sequence evidence; discharge is positive and charge is negative.</p></div></div>
                        {#if latestSample}
                            <dl class="facts measurement-facts">
                                <div><dt>Raw / domain current</dt><dd>{formatNumber(latestSample.rawCurrentA, 3)} / {formatNumber(latestSample.domainCurrentA, 3)} A</dd></div>
                                <div><dt>Direction / mapping</dt><dd>{label(latestSample.currentDirection)} · v{latestSample.mappingVersion ?? "—"}</dd></div>
                                <div><dt>Current quality / time</dt><dd>{label(latestSample.currentQuality)} · {formatDate(latestSample.currentMeasuredAt)}</dd></div>
                                <div><dt>Generation / sequence</dt><dd class="monospace">{latestSample.snapshotGeneration} / {latestSample.snapshotSequence}</dd></div>
                                <div><dt>String / average voltage</dt><dd>{formatNumber(latestSample.stringVoltageV, 2)} / {formatNumber(latestSample.averageVoltageV, 3)} V</dd></div>
                                <div><dt>Ambient / average cell temp</dt><dd>{formatNumber(latestSample.ambientTemperatureC, 1)} / {formatNumber(latestSample.averageCellTemperatureC, 1)} °C</dd></div>
                                <div><dt>Raw Ah / delta Ah</dt><dd>{formatNumber(latestSample.rawUsedAh, 3)} / {formatNumber(latestSample.deltaAh, 4)} Ah</dd></div>
                                <div><dt>SoC / DOD</dt><dd>{formatNumber(latestSample.socPct, 1)} / {formatNumber(latestSample.dodPct, 1)} %</dd></div>
                                <div><dt>Representative discharge temperature</dt><dd>{formatNumber(latestSample.representativeDischargeTemperatureC, 1)} °C</dd></div>
                                <div><dt>Kc / corrected Ah</dt><dd>{formatNumber(latestSample.temperatureFactorKc, 4)} / {formatNumber(latestSample.correctedUsedAh, 3)} Ah</dd></div>
                                <div><dt>Float / Boost target</dt><dd>{formatNumber(latestSample.floatTargetVoltageV, 2)} / {formatNumber(latestSample.boostTargetVoltageV, 2)} V</dd></div>
                                <div><dt>Sample quality</dt><dd>{label(latestSample.quality)}{latestSample.blockerReason ? ` · ${latestSample.blockerReason}` : ""}</dd></div>
                                <div><dt>Measurement time</dt><dd>{formatDate(latestSample.measurementTime)}</dd></div>
                            </dl>
                            <div class="table-wrap"><table><thead><tr><th>Cell</th><th>Voltage (V)</th><th>Temp (°C)</th><th>IR (µΩ)</th><th>SoC (%)</th><th>SoH (%)</th><th>Quality</th><th>Availability</th></tr></thead>
                                <tbody>{#each latestSample.cells as cell}<tr><td>{cell.cellIndex}</td><td>{formatNumber(cell.voltageV, 3)}</td><td>{formatNumber(cell.temperatureC, 1)}</td><td>{cell.resistanceUohm ?? "—"}</td><td>{formatNumber(cell.socPct, 1)}</td><td>{formatNumber(cell.sohPct, 1)}</td><td>{label(cell.quality)}</td><td>{cell.availabilityWarning || "Available"}</td></tr>{/each}</tbody>
                            </table></div>
                        {:else}<div class="empty">No persisted measurement samples for this event.</div>{/if}
                    </section>

                    <section class="panel">
                        <div class="panel-title"><div><h2>Evidence & Transition History</h2><p>Append-only event record reconstructed from the server.</p></div></div>
                        <div class="history-grid">
                            <div><h3>Manual evidence</h3>{#each history?.evidence ?? [] as item}<article class="audit-item"><strong>{label(item.evidenceType)} · {label(item.status)}</strong><span>{item.numericValue ?? item.textValue ?? "No value"} {item.unit ?? ""}</span><small>{item.actorName || "System"} · {formatDate(item.recordedAt)}</small>{#if item.note}<p>{item.note}</p>{/if}</article>{:else}<p class="muted">No manual evidence recorded.</p>{/each}</div>
                            <div><h3>Transitions</h3>{#each history?.transitions ?? [] as item}<article class="audit-item"><strong>{label(item.action)}</strong><span>{label(item.fromState)} → {label(item.toState)}</span><small>{item.actorName || "System"} · {formatDate(item.occurredAt)} · version {item.resultingEventVersion}</small>{#if item.reason}<p>{item.reason}</p>{/if}</article>{:else}<p class="muted">No transitions recorded.</p>{/each}</div>
                        </div>
                    </section>

                    {#if history?.report}
                        <section class="panel report"><div class="panel-title"><div><h2>Immutable Final Report</h2><p>Schema {history.report.reportSchemaVersion} · {formatDate(history.report.generatedAt)}</p></div><code>{history.report.contentHash}</code></div><pre>{prettyJson(history.report.data)}</pre></section>
                    {/if}
                {:else}<section class="panel empty">Create or select a Calibration Event to view its server state.</section>{/if}
            </main>
        </div>
    {/if}
</div>

<style>
    .calibration-page { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
    .page-header, .panel-title, .selector-row, .start-box, .stage-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
    h1, h2, h3, p { margin: 0; }
    h1 { color: var(--primary-color); font-size: 1.7rem; font-weight: 650; }
    h2 { font-size: 1.05rem; } h3 { font-size: .9rem; margin-bottom: 10px; }
    p, .muted, small { color: #64748b; font-size: .84rem; }
    .panel { min-width: 0; padding: 16px; border: 1px solid #e2e8f0; border-radius: 10px; background: #fff; box-shadow: 0 1px 4px rgb(15 23 42 / 6%); }
    .panel-title { margin-bottom: 14px; }
    .selector-row { flex-wrap: wrap; }
    .string-facts { display: flex; flex-wrap: wrap; gap: 8px; }
    .string-facts span { padding: 6px 10px; border-radius: 999px; color: #334155; background: #f1f5f9; font-size: .78rem; font-weight: 650; }
    label { display: flex; flex-direction: column; gap: 6px; color: #475569; font-size: .8rem; font-weight: 650; }
    input, select, textarea { width: 100%; min-width: 0; box-sizing: border-box; border: 1px solid #cbd5e1; border-radius: 6px; padding: 9px 10px; color: #0f172a; background: #fff; font: inherit; }
    input, select { height: 39px; } textarea { resize: vertical; }
    input:focus, select:focus, textarea:focus { outline: 2px solid color-mix(in srgb, var(--primary-color) 30%, transparent); border-color: var(--primary-color); }
    .form-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; align-items: end; }
    .form-action { display: flex; align-items: end; }
    .wide { grid-column: span 3; }
    button { font: inherit; }
    .btn-primary, .btn-secondary, .btn-danger { display: inline-flex; align-items: center; justify-content: center; gap: 7px; min-height: 38px; border-radius: 6px; padding: 0 14px; cursor: pointer; font-weight: 650; }
    .btn-primary { border: 1px solid var(--primary-color); color: #fff; background: var(--primary-color); }
    .btn-secondary { border: 1px solid #cbd5e1; color: #1e40af; background: #fff; }
    .btn-danger { border: 1px solid #b91c1c; color: #fff; background: #b91c1c; }
    button:disabled, fieldset:disabled { cursor: not-allowed; opacity: .58; }
    .workspace-grid { display: grid; grid-template-columns: minmax(250px, 310px) minmax(0, 1fr); gap: 16px; align-items: start; }
    .detail-column { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
    .event-list { position: sticky; top: 12px; display: flex; flex-direction: column; gap: 8px; max-height: calc(100vh - 24px); overflow: auto; }
    .event-list > button { display: flex; align-items: center; justify-content: space-between; gap: 8px; width: 100%; border: 1px solid #e2e8f0; border-radius: 7px; padding: 10px; text-align: left; background: #fff; cursor: pointer; }
    .event-list > button.selected { border-color: var(--primary-color); background: #eff6ff; }
    .event-list button span:first-child { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
    .badge { display: inline-flex; width: fit-content; border-radius: 999px; padding: 4px 8px; color: #334155; background: #e2e8f0; font-size: .7rem; font-weight: 750; white-space: nowrap; }
    .badge.active, .badge.ready, .badge.draft { color: #1d4ed8; background: #dbeafe; }
    .badge.completed { color: #15803d; background: #dcfce7; }
    .badge.blocked, .badge.revalidation_required, .badge.skipped { color: #a16207; background: #fef3c7; }
    .badge.aborted, .badge.cancelled, .badge.failed { color: #b91c1c; background: #fee2e2; }
    .facts { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; margin: 0; }
    .facts div, .terminal-audit div { min-width: 0; padding: 10px; border-radius: 7px; background: #f8fafc; }
    dt { color: #64748b; font-size: .72rem; font-weight: 650; text-transform: uppercase; } dd { margin: 4px 0 0; overflow-wrap: anywhere; color: #0f172a; font-size: .84rem; }
    .start-box { margin-top: 14px; padding: 12px; border: 1px solid #bfdbfe; border-radius: 8px; background: #eff6ff; }
    .stage-list { display: flex; flex-direction: column; }
    .stage-card { display: grid; grid-template-columns: 34px minmax(0, 1fr); gap: 10px; padding: 11px 0; border-bottom: 1px solid #e2e8f0; }
    .stage-card:last-child { border-bottom: 0; } .stage-card.current { margin: 3px -8px; padding: 12px 8px; border: 1px solid #93c5fd; border-radius: 8px; background: #f8fbff; }
    .stage-index { display: grid; place-items: center; width: 28px; height: 28px; border-radius: 50%; color: #475569; background: #e2e8f0; font-size: .75rem; font-weight: 750; }
    .current .stage-index { color: #fff; background: var(--primary-color); } .terminal .stage-index { color: #fff; background: #16a34a; }
    .stage-heading { justify-content: flex-start; }
    details { margin-top: 8px; } summary { color: #1e40af; cursor: pointer; font-size: .8rem; }
    pre { max-width: 100%; overflow: auto; margin: 8px 0 0; padding: 10px; border-radius: 6px; color: #334155; background: #f1f5f9; font-size: .74rem; white-space: pre-wrap; overflow-wrap: anywhere; }
    .blocker { margin-top: 8px; padding: 9px; border-radius: 6px; color: #92400e; background: #fffbeb; font-size: .8rem; }
    .terminal-audit { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 7px; margin: 9px 0 0; }
    .status-grid, .history-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
    .blocker-panel { border-color: #fbbf24; } .gaps-panel { border-color: #cbd5e1; }
    .blocker-panel p, .gaps-panel p { margin-top: 6px; }
    fieldset { margin: 0; padding: 0; border: 0; }
    .action-options { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
    .action-option { display: grid; grid-template-columns: auto minmax(0, 1fr); align-items: start; gap: 9px; padding: 11px; border: 1px solid #cbd5e1; border-radius: 8px; cursor: pointer; }
    .action-option input { width: auto; height: auto; margin-top: 2px; } .action-option span { display: flex; flex-direction: column; gap: 3px; }
    .action-option em { color: #b45309; font-size: .76rem; font-style: normal; } .action-option.selected { border-color: var(--primary-color); background: #eff6ff; }
    .action-option.danger { border-color: #fecaca; } .action-option.disabled { cursor: not-allowed; background: #f8fafc; }
    .action-confirmation { display: flex; flex-direction: column; align-items: stretch; gap: 12px; margin-top: 14px; padding-top: 14px; border-top: 1px solid #e2e8f0; }
    .action-confirmation button { align-self: flex-end; }
    .check { flex-direction: row; align-items: flex-start; font-weight: 500; } .check input { width: auto; height: auto; margin-top: 2px; } .danger-check { color: #b91c1c; font-weight: 700; }
    .measurement-facts { grid-template-columns: repeat(4, minmax(0, 1fr)); margin-bottom: 14px; }
    .monospace, code { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: .72rem; }
    .table-wrap { max-width: 100%; overflow-x: auto; } table { width: 100%; border-collapse: collapse; white-space: nowrap; } th, td { padding: 9px 10px; border-bottom: 1px solid #e2e8f0; text-align: left; font-size: .78rem; } th { color: #64748b; background: #f8fafc; }
    .audit-item { display: flex; flex-direction: column; gap: 3px; margin-bottom: 8px; padding: 10px; border-left: 3px solid #bfdbfe; background: #f8fafc; font-size: .8rem; }
    .audit-item p { color: #334155; }
    .report code { max-width: 48%; overflow-wrap: anywhere; color: #64748b; }
    .error-banner { padding: 11px 13px; border: 1px solid #fecaca; border-radius: 7px; color: #b91c1c; background: #fef2f2; }
    .empty { padding: 24px; color: #64748b; text-align: center; }
    .sr-only { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0, 0, 0, 0); white-space: nowrap; border: 0; }
    @media (max-width: 1100px) { .form-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } .measurement-facts { grid-template-columns: repeat(2, minmax(0, 1fr)); } .wide { grid-column: span 2; } }
    @media (max-width: 768px) {
        .page-header, .panel-title, .start-box { align-items: stretch; flex-direction: column; }
        .workspace-grid { grid-template-columns: 1fr; } .event-list { position: static; max-height: 300px; }
        .form-grid, .facts, .measurement-facts, .status-grid, .history-grid, .action-options, .terminal-audit { grid-template-columns: 1fr; }
        .wide { grid-column: auto; } .selector-row { align-items: stretch; } .selector-row label { width: 100%; }
        .action-confirmation button, .page-header button, .start-box button { width: 100%; }
    }
</style>
