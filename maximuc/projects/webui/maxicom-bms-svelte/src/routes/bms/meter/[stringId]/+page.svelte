<script lang="ts">
    import { page } from '$app/stores';
    import { onMount, onDestroy } from 'svelte';
    import { readBmsString, type StringDetail } from '$lib/services/openems-bms';

    const stringId = $derived($page.params.stringId ?? '');
    const stringIndex = $derived(Number(stringId.replace(/^str/, '')));
    let detail: StringDetail | null = $state(null); let error = $state(''); let refreshTimer: ReturnType<typeof setInterval> | undefined;
    async function refresh() { try { detail = await readBmsString(stringIndex); error = ''; } catch (cause) { error = cause instanceof Error ? cause.message : 'Unable to read OpenEMS BMS channels.'; } }
    onMount(() => { refresh(); refreshTimer = setInterval(refresh, 15_000); }); onDestroy(() => { if (refreshTimer) clearInterval(refreshTimer); });
    const display = (value: number | null | undefined, digits = 3) => value == null ? '—' : value.toFixed(digits);
</script>

<main><header><div><h1>{detail?.definition.stringName ?? stringId}</h1><p>TA measurements and string values calculated in OpenEMS. Refreshes every 15 seconds.</p></div><nav><a href="/dashboard">Dashboard</a><a href="/setting/strings">Strings</a></nav></header>
{#if error}<p class="error">{error}</p>{:else if !detail}<p>Reading TA/TC channels…</p>{:else}<section class="summary"><div><span>Status</span><strong>{detail.active ? 'ACTIVE' : detail.statusMessage}</strong></div><div><span>String voltage</span><strong>{display(detail.summary.totalVoltage)} V</strong></div><div><span>Current</span><strong>{display(detail.summary.stringCurrent,1)} A</strong></div><div><span>Average temperature</span><strong>{display(detail.summary.avgTemp,1)} °C</strong></div><div><span>SoC</span><strong>{display(detail.summary.stringSoC,1)} %</strong></div><div><span>SoH</span><strong>{display(detail.summary.stringSoH,1)} %</strong></div></section>
<section class="card"><h2>Cells</h2><table><thead><tr><th>Cell</th><th>Voltage V</th><th>Temperature °C</th><th>Resistance µΩ</th><th>Calculated IR</th><th>SoC</th><th>SoH</th></tr></thead><tbody>{#each detail.cells as cell (cell.ID)}<tr><td>{cell.ID}</td><td>{display(cell.Vol)}</td><td>{display(cell.Temp,1)}</td><td>{display(cell.Rst,0)}</td><td>{display(cell.IR)}</td><td>{display(cell.SoC,1)}</td><td>{display(cell.SoH,1)}</td></tr>{/each}</tbody></table></section>{/if}</main>
<style>main{max-width:1180px;margin:2rem auto;padding:0 1rem;font-family:system-ui,sans-serif}header,nav{display:flex;justify-content:space-between;gap:1rem;align-items:start}nav{align-items:center}header p{margin:0;color:#64748b}a{color:#166534;font-weight:600}.summary{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:1rem;margin:1.25rem 0}.summary div,.card{border:1px solid #cbd5e1;border-radius:8px;padding:1rem;background:#fff}.summary span{display:block;color:#64748b;font-size:.9rem}.summary strong{font-size:1.1rem}.card{overflow-x:auto}table{width:100%;border-collapse:collapse}th,td{padding:.65rem;text-align:left;border-bottom:1px solid #e2e8f0}.error{color:#991b1b;background:#fee2e2;padding:.75rem;border-radius:6px}</style>
