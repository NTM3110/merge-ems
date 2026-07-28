<script lang="ts">
    import { onMount } from 'svelte';
    import { goto } from '$app/navigation';
    import type { BatteryString, StringFormData } from '$lib/interfaces/string.interface';
    import { createBmsString, getBmsToken, listBmsStrings, loginBms, logoutBms } from '$lib/services/openems-bms';

    let signedIn = false;
    let username = 'admin'; let password = 'admin'; let message = ''; let busy = false;
    let strings: BatteryString[] = [];
    let startTaUnitId = 1;
    let form: StringFormData = { stringName: '', cellBrand: 'Huasu', cellModel: 'TA', cellQty: 1, ratedCapacity: 0, cutoffVoltage: 0, floatVoltage: 0, boostVoltage: 0, rNew: 1450, highResistanceThreshold: 0, highTemperatureThreshold: 0, lowVoltageThreshold: 0, highVoltageThreshold: 0, serialPortId: '' };

    onMount(async () => { signedIn = Boolean(getBmsToken()); if (signedIn) await refresh(); });
    async function run(action: () => Promise<void>) { busy = true; message = ''; try { await action(); } catch (error) { message = error instanceof Error ? error.message : 'Request failed'; } finally { busy = false; } }
    async function signIn() { await run(async () => { await loginBms(username, password); signedIn = true; password = ''; await refresh(); }); }
    async function refresh() { strings = await listBmsStrings(); }
    async function create() { await run(async () => { const detail = await createBmsString(form, startTaUnitId); await refresh(); await goto(`/bms/string/${detail.definition.id}`); }); }
    async function signOut() { await run(async () => { await logoutBms(); signedIn = false; strings = []; }); }
</script>

<main>
    <header><div><h1>MaxiEMS BMS</h1><p>OpenEMS TA/TC string management</p></div>{#if signedIn}<nav><a href="/bms/dashboard">Dashboard</a><button onclick={signOut}>Sign out</button></nav>{/if}</header>
    {#if !signedIn}
        <form class="card login" onsubmit={(event) => { event.preventDefault(); signIn(); }}>
            <h2>Sign in</h2><p>Initial account: <code>admin / admin</code></p>
            <label>Username<input bind:value={username} autocomplete="username" required /></label>
            <label>Password<input type="password" bind:value={password} autocomplete="current-password" required /></label>
            <button disabled={busy}>Sign in</button>
        </form>
    {:else}
        <section class="grid">
            <form class="card" onsubmit={(event) => { event.preventDefault(); create(); }}>
                <h2>Create string</h2><p>One TC is created at fixed Modbus unit <strong>206</strong>.</p>
                <label>Name<input bind:value={form.stringName} required /></label><label>Dedicated OpenEMS bridge ID<input bind:value={form.serialPortId} placeholder="modbus0" required /></label>
                <label>TA first unit<input type="number" min="1" max="247" bind:value={startTaUnitId} required /></label><label>Cells<input type="number" min="1" max="200" bind:value={form.cellQty} required /></label>
                <label>Cell brand<input bind:value={form.cellBrand} /></label><label>Cell model<input bind:value={form.cellModel} /></label><label>Capacity (Ah)<input type="number" min="0" step="0.1" bind:value={form.ratedCapacity} /></label><label>New resistance (µΩ)<input type="number" min="0" bind:value={form.rNew} /></label>
                <button disabled={busy}>{busy ? 'Working…' : 'Create string'}</button>
            </form>
            <section class="card"><div class="row"><h2>Strings</h2><button onclick={() => run(refresh)} disabled={busy}>Refresh</button></div>
                {#if strings.length === 0}<p>No strings created.</p>{:else}<table><thead><tr><th>Name</th><th>Cells</th><th>Bridge</th><th></th></tr></thead><tbody>{#each strings as string (string.id)}<tr><td>{string.stringName}</td><td>{string.cellQty}</td><td>{string.serialPortId}</td><td><a href={`/bms/string/${string.id}`}>Read live data</a></td></tr>{/each}</tbody></table>{/if}
            </section>
        </section>
    {/if}
    {#if message}<p class="error" role="alert">{message}</p>{/if}
</main>

<style>
main{max-width:1180px;margin:2rem auto;padding:0 1rem;font-family:system-ui,sans-serif}header,.row,nav{display:flex;justify-content:space-between;align-items:center;gap:1rem}header p{color:#64748b;margin:0}.grid{display:grid;grid-template-columns:minmax(280px,.8fr) minmax(420px,1.2fr);gap:1rem}.card{border:1px solid #cbd5e1;border-radius:8px;padding:1.25rem;background:white}.login{max-width:400px}label{display:grid;gap:.25rem;margin:.65rem 0;font-weight:600}input{padding:.5rem;font:inherit}button{background:#166534;color:white;border:0;border-radius:5px;padding:.55rem .8rem;cursor:pointer}a{color:#166534;font-weight:600}.error{color:#991b1b;background:#fee2e2;padding:.75rem;border-radius:6px}table{border-collapse:collapse;width:100%}th,td{padding:.55rem;border-bottom:1px solid #e2e8f0;text-align:left}@media(max-width:780px){.grid{grid-template-columns:1fr}}
</style>
