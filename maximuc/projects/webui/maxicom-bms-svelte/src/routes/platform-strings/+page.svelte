<script lang="ts">
    import { onMount } from 'svelte';
    import type { BatteryString, StringFormData } from '$lib/interfaces/string.interface';
    import {
        createPlatformString,
        currentToken,
        deletePlatformString,
        listPlatformStrings,
        platformLogin,
        platformLogout,
        readPlatformString,
        type StringReading
    } from '$lib/services/platform-core';

    let username = '';
    let password = '';
    let sessionActive = false;
    let busy = false;
    let error = '';
    let strings: BatteryString[] = [];
    let selected: StringReading | null = null;
    let startTaUnitId = 1;
    let form: StringFormData = {
        stringName: '', cellBrand: 'Huasu', cellModel: 'TA', cellQty: 1, ratedCapacity: 0,
        cutoffVoltage: 0, floatVoltage: 0, boostVoltage: 0, rNew: 1450,
        highResistanceThreshold: 0, highTemperatureThreshold: 0, lowVoltageThreshold: 0,
        highVoltageThreshold: 0, serialPortId: ''
    };

    onMount(async () => {
        sessionActive = Boolean(currentToken());
        if (sessionActive) await refresh();
    });

    async function run(action: () => Promise<void>) {
        busy = true;
        error = '';
        try { await action(); }
        catch (cause) { error = cause instanceof Error ? cause.message : 'The request failed.'; }
        finally { busy = false; }
    }

    async function authenticate() {
        await run(async () => {
            await platformLogin(username, password);
            password = '';
            sessionActive = true;
            await refresh();
        });
    }

    async function refresh() {
        strings = await listPlatformStrings();
        if (selected && !strings.some(item => item.stringIndex === selected?.stringIndex)) selected = null;
    }

    async function create() {
        await run(async () => {
            selected = await createPlatformString(form, startTaUnitId);
            await refresh();
            form = { ...form, stringName: '' };
        });
    }

    async function read(index: number) {
        await run(async () => { selected = await readPlatformString(index); });
    }

    async function remove(index: number) {
        await run(async () => {
            await deletePlatformString(index);
            if (selected?.stringIndex === index) selected = null;
            await refresh();
        });
    }

    async function signOut() {
        await run(async () => {
            await platformLogout();
            sessionActive = false;
            strings = [];
            selected = null;
        });
    }

    const display = (value: number | null | undefined, digits = 3) => value == null ? '—' : value.toFixed(digits);
</script>

<svelte:head><title>MaxiEMS core BMS strings</title></svelte:head>

<main>
    <h1>MaxiEMS BMS — Core String Flow</h1>
    <p class="lead">Create an OpenEMS TA/TC string, then read its live and calculated values.</p>

    {#if !sessionActive}
        <form class="card login" onsubmit={(event) => { event.preventDefault(); authenticate(); }}>
            <h2>Platform login</h2>
            <label>Username <input bind:value={username} required autocomplete="username" /></label>
            <label>Password <input type="password" bind:value={password} required autocomplete="current-password" /></label>
            <button disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
        </form>
    {:else}
        <section class="toolbar">
            <button onclick={() => run(refresh)} disabled={busy}>Refresh strings</button>
            <button class="secondary" onclick={signOut} disabled={busy}>Sign out</button>
        </section>

        <section class="grid">
            <form class="card" onsubmit={(event) => { event.preventDefault(); create(); }}>
                <h2>Create string</h2>
                <p>Use a dedicated existing bridge. The TC uses fixed unit <strong>206</strong>.</p>
                <label>Name <input bind:value={form.stringName} required /></label>
                <label>Dedicated bridge ID <input bind:value={form.serialPortId} required placeholder="modbus-string-1" /></label>
                <label>TA start unit <input type="number" min="1" max="247" bind:value={startTaUnitId} required /></label>
                <label>Cell quantity <input type="number" min="1" max="200" bind:value={form.cellQty} required /></label>
                <label>Cell brand <input bind:value={form.cellBrand} /></label>
                <label>Cell model <input bind:value={form.cellModel} /></label>
                <label>Capacity Ah <input type="number" min="0" step="0.1" bind:value={form.ratedCapacity} /></label>
                <label>New resistance µΩ <input type="number" min="0" bind:value={form.rNew} /></label>
                <button disabled={busy}>{busy ? 'Creating…' : 'Create TA/TC string'}</button>
            </form>

            <section class="card">
                <h2>Configured strings</h2>
                {#if strings.length === 0}
                    <p>No PostgreSQL-backed strings yet.</p>
                {:else}
                    <table>
                        <thead><tr><th>String</th><th>Cells</th><th>Bridge</th><th></th></tr></thead>
                        <tbody>
                            {#each strings as item (item.id)}
                                <tr>
                                    <td>{item.stringIndex}: {item.stringName}</td>
                                    <td>{item.cellQty}</td>
                                    <td>{item.serialPortId}</td>
                                    <td><button onclick={() => read(item.stringIndex)} disabled={busy}>Read</button> <button class="danger" onclick={() => remove(item.stringIndex)} disabled={busy}>Delete</button></td>
                                </tr>
                            {/each}
                        </tbody>
                    </table>
                {/if}
            </section>
        </section>

        {#if selected}
            <section class="card reading">
                <h2>{selected.stringName} — {selected.active ? 'ACTIVE' : selected.statusMessage}</h2>
                <div class="summary">
                    <span>Voltage <strong>{display(selected.stringData.stringVoltage)} V</strong></span>
                    <span>Current <strong>{display(selected.stringData.stringCurrent, 1)} A</strong></span>
                    <span>SoC <strong>{display(selected.stringData.stringSoC, 1)} %</strong></span>
                    <span>SoH <strong>{display(selected.stringData.stringSoH, 1)} %</strong></span>
                    <span>Avg temperature <strong>{display(selected.stringData.avgTemperature, 1)} °C</strong></span>
                </div>
                <table>
                    <thead><tr><th>Cell</th><th>Voltage V</th><th>Temperature °C</th><th>Resistance µΩ</th><th>SoC</th><th>SoH</th><th>IR</th></tr></thead>
                    <tbody>
                        {#each selected.cellsData as cell (cell.cellId)}
                            <tr><td>{cell.cellId}</td><td>{display(cell.voltage)}</td><td>{display(cell.temperature, 1)}</td><td>{display(cell.internalResistance, 0)}</td><td>{display(cell.soc, 1)}</td><td>{display(cell.soh, 1)}</td><td>{display(cell.ir, 3)}</td></tr>
                        {/each}
                    </tbody>
                </table>
            </section>
        {/if}
    {/if}

    {#if error}<p class="error" role="alert">{error}</p>{/if}
</main>

<style>
    main { max-width: 1240px; margin: 2rem auto; padding: 0 1rem; font-family: system-ui, sans-serif; }
    .lead { color: #4b5563; } .grid { display: grid; grid-template-columns: minmax(280px, 0.8fr) minmax(460px, 1.2fr); gap: 1rem; }
    .card { border: 1px solid #d1d5db; border-radius: 8px; padding: 1.25rem; background: #fff; } .login { max-width: 420px; }
    label { display: grid; gap: .35rem; margin: .75rem 0; font-weight: 600; } input { padding: .5rem; font: inherit; }
    button { padding: .5rem .75rem; border: 0; border-radius: 5px; background: #166534; color: white; cursor: pointer; } button.secondary { background: #4b5563; } button.danger { background: #b91c1c; } button:disabled { opacity: .6; cursor: wait; }
    .toolbar { display: flex; gap: .75rem; margin: 1rem 0; } table { border-collapse: collapse; width: 100%; } th, td { padding: .55rem; border-bottom: 1px solid #e5e7eb; text-align: left; }
    .reading { margin-top: 1rem; overflow-x: auto; } .summary { display: flex; flex-wrap: wrap; gap: 1rem; margin-bottom: 1rem; } .summary span { display: grid; gap: .2rem; }
    .error { color: #991b1b; background: #fee2e2; padding: .75rem; border-radius: 5px; }
    @media (max-width: 800px) { .grid { grid-template-columns: 1fr; } }
</style>
