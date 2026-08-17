<script lang="ts">
    import { isLoggedIn } from "$lib/services/auth.store";
    import { goto } from "$app/navigation";
    import { onMount } from "svelte";
    import Header from "$lib/components/Header.svelte";
    import Sidebar from "$lib/components/Sidebar.svelte";
    import { openemsRpc } from "$lib/services/openems-rpc";
    import { sessionToken } from "$lib/services/auth.store";
    import { get } from "svelte/store";
    import { platformReadiness } from "$lib/services/readiness";

    let { children } = $props();

    const SIDEBAR_COLLAPSED_STORAGE_KEY = "maxiems.sidebar.collapsed";

    let mobileSidenavOpen = $state(false);
    let desktopSidenavCollapsed = $state(false);
    let isMobile = $state(false);

    type KeyboardAction = "normal" | "dialer";

    function hasDialerInputMode(element: HTMLElement): boolean {
        return ["numeric", "decimal", "tel"].includes(
            (element.getAttribute("inputmode") ?? "").toLowerCase()
        );
    }

    function keyboardActionFor(target: EventTarget | null): KeyboardAction | null {
        if (target instanceof HTMLInputElement) {
            if (target.disabled || target.readOnly) return null;

            if (hasDialerInputMode(target)
                || ["number", "tel"].includes(target.type.toLowerCase())) {
                return "dialer";
            }

            return ["text", "password", "search", "email", "url"].includes(target.type.toLowerCase())
                ? "normal"
                : null;
        }

        if (target instanceof HTMLTextAreaElement) {
            if (target.disabled || target.readOnly) return null;
            return hasDialerInputMode(target) ? "dialer" : "normal";
        }

        if (target instanceof HTMLElement && target.isContentEditable) {
            return hasDialerInputMode(target) ? "dialer" : "normal";
        }

        return null;
    }

    function controlKeyboard(action: KeyboardAction | "hide") {
        if (get(platformReadiness) !== "ready") return;
        const currentToken = sessionToken();
        if (!currentToken) return;

        void openemsRpc("bms.tools.keyboard", { token: currentToken, action }).catch(() => {});
    }

    function loadDesktopSidebarPreference(): boolean {
        try {
            return window.localStorage.getItem(SIDEBAR_COLLAPSED_STORAGE_KEY) === "true";
        } catch {
            return false;
        }
    }

    function saveDesktopSidebarPreference(collapsed: boolean): void {
        try {
            window.localStorage.setItem(SIDEBAR_COLLAPSED_STORAGE_KEY, String(collapsed));
        } catch {
            // Keep the in-memory preference when browser storage is unavailable.
        }
    }

    onMount(() => {
        if (!$isLoggedIn) {
            goto("/login");
        }

        desktopSidenavCollapsed = loadDesktopSidebarPreference();

        const checkMobile = () => {
            const nextIsMobile = window.innerWidth <= 768;
            if (nextIsMobile && !isMobile) {
                mobileSidenavOpen = false;
            }
            isMobile = nextIsMobile;
        };
        checkMobile();
        window.addEventListener('resize', checkMobile);

        const handleFocusIn = (event: FocusEvent) => {
            const action = keyboardActionFor(event.target);
            if (action) controlKeyboard(action);
        };
        const handleFocusOut = (event: FocusEvent) => {
            const nextTarget = event.relatedTarget;

            // A keyboard click can blur the document without supplying a related
            // target. Keep the current keyboard alive in that case. When focus
            // moves to another editable control, its focusin selects the next mode
            // without an intermediate hide.
            if (!nextTarget || nextTarget === document || keyboardActionFor(nextTarget)) return;

            controlKeyboard("hide");
        };
        document.addEventListener("focusin", handleFocusIn);
        document.addEventListener("focusout", handleFocusOut);

        return () => {
            window.removeEventListener('resize', checkMobile);
            document.removeEventListener("focusin", handleFocusIn);
            document.removeEventListener("focusout", handleFocusOut);
        };
    });

    function toggleSidenav() {
        if (isMobile) {
            mobileSidenavOpen = !mobileSidenavOpen;
            return;
        }

        desktopSidenavCollapsed = !desktopSidenavCollapsed;
        saveDesktopSidebarPreference(desktopSidenavCollapsed);
    }

</script>

{#if $isLoggedIn}
    <div class="app-container">
        <!-- Sidebar -->
        {#if mobileSidenavOpen || !isMobile}
            <aside
                id="app-sidebar"
                class="app-sidenav"
                class:mobile={isMobile}
                class:collapsed={desktopSidenavCollapsed && !isMobile}
            >
                <Sidebar collapsed={desktopSidenavCollapsed && !isMobile} />
            </aside>
        {/if}
        <!-- Overlay for mobile -->
        {#if isMobile && mobileSidenavOpen}
            <button
                class="sidenav-overlay"
                type="button"
                onclick={toggleSidenav}
                aria-label="Close navigation menu"
            ></button>
        {/if}

        <!-- Main content -->
        <div class="app-sidenav-content">
            <Header
                onMenuToggle={toggleSidenav}
                {isMobile}
                navigationExpanded={isMobile ? mobileSidenavOpen : !desktopSidenavCollapsed}
            />
            <main class="main-content">
                {@render children()}
            </main>
        </div>
    </div>
{/if}

<style>
    .app-container {
        display: flex;
        height: 100vh;
        overflow: hidden;
        background-color: var(--background-color);
    }

    .app-sidenav {
        width: var(--sidebar-min-width);
        min-width: var(--sidebar-min-width);
        flex: 0 0 auto;
        height: 100%;
        background-color: #f5f5f5;
        box-shadow: 2px 0 5px rgba(0, 0, 0, 0.1);
        z-index: 100;
        transition: width 0.3s ease-in-out, min-width 0.3s ease-in-out, transform 0.3s ease-in-out;
    }

    .app-sidenav.collapsed {
        width: 72px;
        min-width: 72px;
    }

    .app-sidenav.mobile {
        width: var(--sidebar-width);
        min-width: var(--sidebar-width);
        position: fixed;
        top: 0;
        left: 0;
        height: 100vh;
    }

    .sidenav-overlay {
        position: fixed;
        top: 0;
        left: 0;
        right: 0;
        bottom: 0;
        background-color: rgba(0, 0, 0, 0.5);
        border: 0;
        padding: 0;
        z-index: 99;
    }

    .app-sidenav-content {
        flex: 1 1 auto;
        min-width: 0;
        display: flex;
        flex-direction: column;
        overflow: hidden;
    }

    .main-content {
        flex: 1;
        overflow-y: auto;
        padding: 24px;
        background-color: var(--background-color);
    }

    @media (max-width: 768px) {
        .main-content {
            padding: 16px;
        }
    }
</style>
