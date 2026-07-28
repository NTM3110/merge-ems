<script lang="ts">
    import { onMount, onDestroy } from 'svelte';
    import type { Subscription } from 'rxjs';
    import type { DashboardItem } from '$lib/interfaces/dashboard.interface';
    import { getBmsDashboardStatus } from '$lib/services/openems-bms';

    let items: DashboardItem[] = []; let error = ''; let subscription: Subscription | null = null;
    onMount(() => { subscription = getBmsDashboardStatus().subscribe({ next: value => { items = value; error = ''; }, error: cause => error = String(cause) }); });
    onDestroy(() => subscription?.unsubscribe());
    const status = (value: 'On' | 'Off') => value === 'On' ? 'on' : 'off';
    const display = (value: number | null, digits = 2) => value == null ? '—' : value.toFixed(digits);
</script>

<main><header><div><h1>MaxiEMS live dashboard</h1><p>Calculated directly from TA/TC OpenEMS channels. Refreshes every 15 seconds.</p></div><a href="/bms">String management</a></header>
{#if error}<p class="error">{error}</p>{/if}
{#if items.length === 0}<section class="card"><p>No active BMS strings. Create one from String management.</p></section>{:else}<section class="grid">{#each items as item (item.id)}<a class="card string" href={`/bms/string/${item.id}`}><header><h2>{item.stringName}</h2><span class:live={item.stringVol === 'On'}>{item.stringVol === 'On' ? 'LIVE' : 'WAITING'}</span></header><div class="metrics"><span>String voltage<strong>{display(item.maxVoltageValue)} V max</strong></span><span>Current<strong class={status(item.current)}>{item.current}</strong></span><span>SoC<strong>{display(item.soC,1)} %</strong></span><span>SoH<strong>{display(item.soH,1)} %</strong></span><span>Max temp<strong>{display(item.maxTempValue,1)} °C</strong></span><span>Max resistance<strong>{display(item.maxRstValue,0)} µΩ</strong></span></div></a>{/each}</section>{/if}</main>

<style>main{max-width:1180px;margin:2rem auto;padding:0 1rem;font-family:system-ui,sans-serif}header{display:flex;justify-content:space-between;gap:1rem;align-items:start}header p{color:#64748b;margin:0}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(310px,1fr));gap:1rem}.card{border:1px solid #cbd5e1;border-radius:8px;padding:1.1rem;background:#fff}.string{color:inherit;text-decoration:none}.string:hover{border-color:#166534}.string h2{margin:0}.string header span{background:#fef3c7;color:#92400e;padding:.25rem .5rem;border-radius:99px;font-weight:700;font-size:.75rem}.string header span.live{background:#dcfce7;color:#166534}.metrics{display:grid;grid-template-columns:1fr 1fr;gap:.8rem;margin-top:1rem}.metrics span{color:#64748b;display:grid;gap:.2rem}.metrics strong{color:#111827}.metrics strong.on{color:#166534}.metrics strong.off{color:#b45309}.error{color:#991b1b;background:#fee2e2;padding:.75rem;border-radius:6px}</style>
