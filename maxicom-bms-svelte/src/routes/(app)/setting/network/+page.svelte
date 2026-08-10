<script lang="ts">
    import { onMount } from "svelte";
    import { getNetworkConfigs, saveNetworkConfig } from "$lib/services/communication";
    import type { NetworkConfig } from "$lib/interfaces/communication.interface";
    import { showToast } from "$lib/services/toast.store";
    import { kbd } from "$lib/actions/kbd";

    let configs: NetworkConfig[] = [];
    let isLoading = true;
    let savingId: string | null = null;
    let loadError: string | null = null;

    onMount(async () => {
        try {
            configs = await getNetworkConfigs();
        } catch (err) {
            console.error("Failed to load network configs:", err);
            loadError = err instanceof Error ? err.message : "Failed to load network configuration.";
        } finally {
            isLoading = false;
        }
    });

    function isDhcp(config: NetworkConfig) {
        return config.mode?.toLowerCase() === "dhcp";
    }

    async function save(config: NetworkConfig) {
        savingId = config.id;
        try {
            await saveNetworkConfig(config);
            try {
                configs = await getNetworkConfigs();
                loadError = null;
            } catch (err) {
                console.error("Failed to load network configs:", err);
                loadError = err instanceof Error ? err.message : "Failed to reload network configuration.";
            } finally {
                isLoading = false;
            }
        } catch (err) {
            console.error(err);
            showToast("Failed to save network configuration", "error");
        } finally {
            savingId = null;
        }
    }
</script>

<div class="container-fluid">
    <h1 class="mb-4">Network Configuration</h1>

    {#if isLoading}
        <div class="text-center py-5">
            <div class="spinner-border text-primary" role="status"></div>
        </div>
    {:else if loadError}
        <div class="alert alert-danger" role="alert">{loadError}</div>
    {:else if configs.length === 0}
        <div class="alert alert-info">
            No network interfaces found.
        </div>
    {:else}
        <div class="row">
            {#each configs as config (config.id)}
                <div class="col-md-6 mb-4">
                    <div class="card h-100">
                        <div class="card-header bg-primary text-white">
                            <div class="d-flex justify-content-between align-items-center">
                                <h5 class="mb-0">{config.name}</h5>
                                <span class="badge bg-{config.connected ? 'success' : config.available === false ? 'danger' : 'secondary'}">
                                    {config.connected ? "Connected" : config.available === false ? "Unavailable" : "Disconnected"}
                                </span>
                            </div>
                            {#if config.interfaceName}
                                <small>{config.interfaceName}</small>
                            {/if}
                        </div>

                        <div class="card-body">
                            {#if config.available === false}
                                <div class="alert alert-warning" role="alert">
                                    {config.error ?? `Interface ${config.interfaceName ?? config.id} is unavailable.`}
                                </div>
                            {:else}
                                <p class="text-muted small mb-3">{config.status}</p>
                                {#if config.error}
                                    <div class="alert alert-warning" role="alert">{config.error}</div>
                                {/if}
                            {/if}
                            <!-- DHCP toggle -->
                            <div class="form-check form-switch mb-3">
                                <input
                                    id="dhcp-switch-{config.id}"
                                    class="form-check-input"
                                    type="checkbox"
                                    checked={isDhcp(config)}
                                    disabled={config.available === false}
                                    on:change={(e) =>
                                        config.mode = e.currentTarget.checked ? "dhcp" : "static"
                                    }
                                    use:kbd
                                />
                                <label class="form-check-label" for="dhcp-switch-{config.id}">
                                    Auto (DHCP)
                                </label>
                            </div>

                            <!-- IP & Subnet -->
                            <div class="row mb-3">
                                <div class="col-6">
                                    <label class="form-label text-truncate w-100" for="ip-address-{config.id}">IP Address</label>
                                    <input
                                        id="ip-address-{config.id}"
                                        class="form-control"
                                        bind:value={config.ipAddress}
                                        disabled={config.available === false || isDhcp(config)}
                                        placeholder="192.168.1.10"
                                        use:kbd
                                    />
                                </div>
                                <div class="col-6">
                                    <label class="form-label text-truncate w-100" for="subnet-mask-{config.id}">Subnet Mask</label>
                                    <input
                                        id="subnet-mask-{config.id}"
                                        class="form-control"
                                        bind:value={config.subnetMask}
                                        disabled={config.available === false || isDhcp(config)}
                                        placeholder="255.255.255.0"
                                        use:kbd
                                    />
                                </div>
                            </div>

                            <!-- Gateway -->
                            <div class="mb-3">
                                <label class="form-label" for="gateway-{config.id}">Gateway</label>
                                <input
                                    id="gateway-{config.id}"
                                    class="form-control"
                                    bind:value={config.gateway}
                                    disabled={config.available === false || isDhcp(config)}
                                    placeholder="192.168.1.1"
                                    use:kbd
                                />
                            </div>

                            <!-- DNS -->
                            <div class="mb-3">
                                <label class="form-label" for="dns-{config.id}">DNS</label>
                                <input
                                    id="dns-{config.id}"
                                    class="form-control"
                                    bind:value={config.dns}
                                    disabled={config.available === false || isDhcp(config)}
                                    placeholder="8.8.8.8,1.1.1.1"
                                    use:kbd
                                />
                                <div class="form-text">
                                    Separate multiple DNS servers with commas
                                </div>
                            </div>
                        </div>

                        <div class="card-footer text-end">
                            <button
                                class="btn btn-primary"
                                disabled={savingId === config.id || config.available === false}
                                on:click={() => save(config)}
                            >
                                {#if savingId === config.id}
                                    <span class="spinner-border spinner-border-sm me-2"></span>
                                    Saving…
                                {:else}
                                    Save
                                {/if}
                            </button>
                        </div>
                    </div>
                </div>
            {/each}
        </div>
    {/if}
</div>
