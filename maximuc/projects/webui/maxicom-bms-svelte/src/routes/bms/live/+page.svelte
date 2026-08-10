<script lang="ts">
    import { onMount, onDestroy } from 'svelte';
    import { listBmsStrings, readBmsString, type StringDetail } from '$lib/services/openems-bms';

    let details: StringDetail[] = $state([]); let error = $state(''); let loading = $state(true); let timer: ReturnType<typeof setInterval> | undefined;
    async function refresh() {
        try { const strings = await listBmsStrings(); details = await Promise.all(strings.map(item => readBmsString(item.stringIndex))); error = ''; }
        catch (cause) { error = cause instanceof Error ? cause.message : 'Unable to read OpenEMS BMS data.'; }
        finally { loading = false; }
    }
    onMount(() => { refresh(); timer = setInterval(refresh, 15_000); }); onDestroy(() => { if (timer) clearInterval(timer); });
    const display = (value: number | null | undefined, digits = 2) => value == null ? '—' : value.toFixed(digits);
</script>

<main><header><div><h1>MaxiEMS BMS dashboard</h1><p>Live values calculated from Huasu TA and TC channels.</p></div><nav><a href="/bms">String management</a><button onclick={refresh}>Refresh</button></nav></header>
{#if error}<p class="error">{error}</p>{/if}{#if loading}<p>Reading OpenEMS channels…</p>{:else if details.length === 0}<p>No BMS strings have been created.</p>{:else}<section class="grid">{#each details as detail (detail.definition.id)}<a class="card" href={`/bms/string/${detail.definition.id}`}><header><h2>{detail.definition.stringName}</h2><span class:active={detail.active}>{detail.active ? 'ACTIVE' : 'WAITING'}</span></header><div class="metrics"><span>Cells<strong>{detail.definition.cellQty}</strong></span><span>String voltage<strong>{display(detail.summary.totalVoltage)} V</strong></span><span>Current<strong>{display(detail.summary.stringCurrent,1)} A</strong></span><span>SoC<strong>{display(detail.summary.stringSoC,1)} %</strong></span><span>SoH<strong>{display(detail.summary.stringSoH,1)} %</strong></span><span>Avg temperature<strong>{display(detail.summary.avgTemp,1)} °C</strong></span></div></a>{/each}</section>{/if}</main>
<style>main{max-width:1180px;margin:2rem auto;padding:0 1rem;font-family:system-ui,sans-serif}header,nav{display:flex;justify-content:space-between;align-items:start;gap:1rem}header p{color:#64748b;margin:0}nav{align-items:center}button{background:#166534;color:#fff;border:0;border-radius:5px;padding:.55rem .8rem}a{color:#166534;font-weight:600}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(300px,1fr));gap:1rem}.card{border:1px solid #cbd5e1;border-radius:8px;padding:1rem;background:#fff;text-decoration:none;color:inherit}.card:hover{border-color:#166534}.card h2{margin:0}.card header span{background:#fef3c7;color:#92400e;padding:.25rem .5rem;border-radius:99px;font-size:.75rem;font-weight:700}.card header span.active{background:#dcfce7;color:#166534}.metrics{display:grid;grid-template-columns:1fr 1fr;gap:.8rem;margin-top:1rem}.metrics span{display:grid;color:#64748b}.metrics strong{color:#111827}.error{color:#991b1b;background:#fee2e2;padding:.75rem;border-radius:6px}</style>
