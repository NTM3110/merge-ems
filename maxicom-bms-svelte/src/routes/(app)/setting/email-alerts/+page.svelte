<script lang="ts">
    import { onMount } from "svelte";
    import { getEmailAlertSettings, getEmailDeliveryStatus, saveEmailAlertSettings, sendEmailAlertTest, type EmailAlertSettings, type EmailDeliveryStatus } from "$lib/services/email-alerts";
    import { showToast } from "$lib/services/toast.store";

    let settings = $state<EmailAlertSettings>({ enabled: false, host: "", port: 25, security: "plain", username: "", passwordConfigured: false, senderAddress: "", senderName: "", recipients: [], categories: [], sendRecovery: true, reminderMinutes: 60 });
    let recipientsText = $state("");
    let password = $state("");
    let loading = $state(true);
    let saving = $state(false);
    let testing = $state(false);
    let error = $state<string | null>(null);
    let deliveryStatus = $state<EmailDeliveryStatus[]>([]);
	let testSubject = $state("MaxiEMS email alert test");
	let testBody = $state("This is a MaxiEMS email-alert configuration test.");

    onMount(async () => {
        try {
            settings = await getEmailAlertSettings();
            recipientsText = settings.recipients.join(", ");
			deliveryStatus = await getEmailDeliveryStatus();
        } catch (err) {
            error = err instanceof Error ? err.message : "Unable to load email alert settings.";
        } finally { loading = false; }
    });

    function validate(): string | null {
        if (!settings.host.trim()) return "SMTP host is required.";
        if (!Number.isInteger(Number(settings.port)) || settings.port < 1 || settings.port > 65535) return "SMTP port must be between 1 and 65535.";
        if (!settings.senderAddress.trim() || !recipientsText.trim()) return "Sender address and at least one recipient are required.";
        if (!Number.isInteger(Number(settings.reminderMinutes)) || settings.reminderMinutes < 5) return "Reminder interval must be at least 5 minutes.";
        return null;
    }
    function payload(): EmailAlertSettings {
        return { ...settings, host: settings.host.trim(), senderAddress: settings.senderAddress.trim(), senderName: settings.senderName.trim(), username: settings.username.trim(), port: Number(settings.port), reminderMinutes: Number(settings.reminderMinutes), recipients: recipientsText.split(",").map(value => value.trim()).filter(Boolean) };
    }
    async function save() {
        const validation = validate(); if (validation) { error = validation; return; }
        saving = true; error = null;
        try { settings = await saveEmailAlertSettings(payload(), password === "" ? undefined : password); password = ""; recipientsText = settings.recipients.join(", "); showToast("Email alert settings saved.", "success"); }
        catch (err) { error = err instanceof Error ? err.message : "Unable to save email alert settings."; }
        finally { saving = false; }
    }
    async function test() {
        await save(); if (error) return;
        testing = true;
		try { showToast(await sendEmailAlertTest(testSubject, testBody), "success"); }
        catch (err) { error = err instanceof Error ? err.message : "Test email failed."; }
        finally { testing = false; }
    }
</script>

<div class="container-fluid">
    <h1 class="mb-2">Email Alerts</h1>
    <p class="text-muted">Global relay settings. Passwords are stored only on the appliance and are never returned to this page.</p>
    {#if loading}<div class="spinner-border" role="status"></div>
    {:else}
        {#if error}<div class="alert alert-danger" role="alert">{error}</div>{/if}
        <div class="card"><div class="card-body">
            <div class="form-check form-switch mb-3"><input id="email-enabled" class="form-check-input" type="checkbox" bind:checked={settings.enabled}/><label class="form-check-label" for="email-enabled">Enable email alerts</label></div>
            <div class="row g-3"><div class="col-md-6"><label class="form-label" for="smtp-host">SMTP host</label><input id="smtp-host" class="form-control" bind:value={settings.host} autocomplete="off"/></div><div class="col-md-2"><label class="form-label" for="smtp-port">Port</label><input id="smtp-port" class="form-control" type="number" min="1" max="65535" bind:value={settings.port}/></div><div class="col-md-4"><label class="form-label" for="smtp-security">TLS mode</label><select id="smtp-security" class="form-select" bind:value={settings.security}><option value="plain">Plain (Mailpit)</option><option value="starttls">STARTTLS</option><option value="tls">TLS</option></select></div>
                <div class="col-md-6"><label class="form-label" for="smtp-user">Username (optional)</label><input id="smtp-user" class="form-control" bind:value={settings.username}/></div><div class="col-md-6"><label class="form-label" for="smtp-password">Password {settings.passwordConfigured ? "(configured; leave blank to keep)" : "(optional)"}</label><input id="smtp-password" class="form-control" type="password" bind:value={password} autocomplete="new-password"/></div>
                <div class="col-md-6"><label class="form-label" for="sender-address">Sender address</label><input id="sender-address" class="form-control" type="email" bind:value={settings.senderAddress}/></div><div class="col-md-6"><label class="form-label" for="sender-name">Sender display name</label><input id="sender-name" class="form-control" bind:value={settings.senderName}/></div>
                <div class="col-12"><label class="form-label" for="recipients">Recipients</label><input id="recipients" class="form-control" type="text" bind:value={recipientsText} placeholder="operator@example.com, team@example.com"/><div class="form-text">Separate addresses with commas.</div></div>
            </div>
            <hr/><h2 class="h5">Delivered BMS events</h2><p class="small text-muted">These categories use server-side snapshots and each string's configured thresholds. String/TC, communication, and system-service events remain deferred.</p>
            <div class="form-check"><input id="missing-stale" class="form-check-input" type="checkbox" value="missing-stale-data" bind:group={settings.categories}/><label class="form-check-label" for="missing-stale">Missing or stale BMS data</label></div>
			<div class="form-check"><input id="high-resistance" class="form-check-input" type="checkbox" value="high-resistance" bind:group={settings.categories}/><label class="form-check-label" for="high-resistance">High internal resistance</label></div>
			<div class="form-check"><input id="high-temperature" class="form-check-input" type="checkbox" value="high-temperature" bind:group={settings.categories}/><label class="form-check-label" for="high-temperature">High temperature</label></div>
			<div class="form-check"><input id="low-voltage" class="form-check-input" type="checkbox" value="low-voltage" bind:group={settings.categories}/><label class="form-check-label" for="low-voltage">Low voltage</label></div>
			<div class="form-check"><input id="high-voltage" class="form-check-input" type="checkbox" value="high-voltage" bind:group={settings.categories}/><label class="form-check-label" for="high-voltage">High voltage</label></div>
            <div class="row mt-3"><div class="col-md-4"><label class="form-label" for="reminder">Persistent reminder (minutes)</label><input id="reminder" class="form-control" type="number" min="5" max="10080" bind:value={settings.reminderMinutes}/></div><div class="col-md-8 d-flex align-items-end"><div class="form-check mb-2"><input id="recovery" class="form-check-input" type="checkbox" bind:checked={settings.sendRecovery}/><label class="form-check-label" for="recovery">Send recovery notifications</label></div></div></div>
			<hr/><h2 class="h5">Test email</h2><p class="small text-muted">Testing saves the relay settings first, but does not require automatic alerts to be enabled.</p>
			<div class="row g-3"><div class="col-12"><label class="form-label" for="test-subject">Subject</label><input id="test-subject" class="form-control" maxlength="200" bind:value={testSubject}/></div><div class="col-12"><label class="form-label" for="test-body">Message</label><textarea id="test-body" class="form-control" rows="4" maxlength="10000" bind:value={testBody}></textarea></div></div>
			{#if deliveryStatus.length > 0}<hr/><h2 class="h5">Automatic delivery status</h2><ul class="small mb-0">{#each deliveryStatus as item}<li><strong>{item.eventKey}</strong>: {item.lastDeliveryStatus.toLowerCase()} {item.active ? "(active)" : "(recovered)"} — {new Date(item.updatedAt).toLocaleString()}</li>{/each}</ul>{/if}
		</div><div class="card-footer d-flex gap-2"><button class="btn btn-primary" disabled={saving} onclick={save}>{saving ? "Saving…" : "Save settings"}</button><button class="btn btn-outline-primary" disabled={saving || testing} onclick={test}>{testing ? "Sending…" : "Send test email"}</button></div></div>
    {/if}
</div>
