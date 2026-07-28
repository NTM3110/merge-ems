<script lang="ts">
    import { page } from '$app/stores';
    import { onMount, onDestroy } from 'svelte';
    import type { Subscription } from 'rxjs';
    import { getBmsCellsData, getBmsSummaryData, listBmsStrings, type CellData, type StringSummaryData } from '$lib/services/openems-bms';

    let summary: StringSummaryData | null = null; let cells: CellData[] = []; let error = ''; let subscriptions: Subscription[] = [];
    const stringId = $derived($page.params.stringId); const stringIndex = $derived(Number(stringId.replace(/^str/, '')));
    onMount(async () => {
        try {
            const strings = await listBmsStrings(); const current = strings.find(item => item.stringIndex === stringIndex);
            if (!current) { error = 'String not found.'; return; }
            subscriptions = [getBmsSummaryData(stringIndex).subscribe(value => summary = value), getBmsCellsData(stringIndex).subscribe(value => cells = value)];
        } catch (cause) { error = cause instanceof Error ? cause.message : 'Unable to load OpenEMS string data.'; }
    });
    onDestroy(() => subscriptions.forEach(subscription => subscription.unsubscribe()));
    const display = (value: number | null | undefined, digits = 3) => value == null ? '—' : value.toFixed(digits);
</script>

<main><header><div><h1>String {stringId}</h1><p>Live TA cells and calculated TC/string values</p></div><nav><a href="/bms/dashboard">Dashboard</a><a href="/bms">Strings</a></nav></header>
{#if error}<p class="error">{error}</p>{:else if !summary}<p>Loading live OpenEMS channels…</p>{:else}<section class="summary"><div><span>String voltage</span><strong>{display(summary.totalVoltage)} V</strong></div><div><span>Current</span><strong>{display(summary.stringCurrent,1)} A</strong></div><div><span>Average voltage</span><strong>{display(summary.avgVoltage)} V</strong></div><div><span>Average temperature</span><strong>{display(summary.avgTemp,1)} °C</strong></div><div><span>SoC</span><strong>{display(summary.stringSoC,1)} %</strong></div><div><span>SoH</span><strong>{display(summary.stringSoH,1)} %</strong></div></section>
<section class="card"><h2>TA cell measurements</h2><table><thead><tr><th>Cell</th><th>Voltage (V)</th><th>Temperature (°C)</th><th>Resistance (µΩ)</th><th>Calculated IR</th><th>SoC</th><th>SoH</th></tr></thead><tbody>{#each cells as cell (cell.ID)}<tr><td>{cell.ID}</td><td>{display(cell.Vol)}</td><td>{display(cell.Temp,1)}</td><td>{display(cell.Rst,0)}</td><td>{display(cell.IR)}</td><td>{display(cell.SoC,1)}</td><td>{display(cell.SoH,1)}</td></tr>{/each}</tbody></table></section>{/if}</main>

<style>main{max-width:1180px;margin:2rem auto;padding:0 1rem;font-family:system-ui,sans-serif}header,nav{display:flex;justify-content:space-between;gap:1rem;align-items:start}nav{align-items:center}header p{color:#64748b;margin:0}a{color:#166534;font-weight:600}.summary{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:1rem;margin:1.25rem 0}.summary div,.card{border:1px solid #cbd5e1;border-radius:8px;padding:1rem;background:#fff}.summary span{display:block;color:#64748b;font-size:.9rem}.summary strong{font-size:1.2rem}.card{overflow-x:auto}table{width:100%;border-collapse:collapse}th,td{text-align:left;padding:.65rem;border-bottom:1px solid #e2e8f0}.error{color:#991b1b;background:#fee2e2;padding:.75rem;border-radius:6px}</style>
