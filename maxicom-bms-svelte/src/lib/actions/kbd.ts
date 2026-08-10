import { openemsRpc } from '$lib/services/openems-rpc';
import { sessionToken } from '$lib/services/auth.store';
import { get } from 'svelte/store';
import { platformReadiness } from '$lib/services/readiness';

// Global throttle to prevent rapid multiple executions across all inputs.
let lastTriggerTime = 0;

export function kbd(node: HTMLInputElement) {
    const handler = (event: Event) => {
        // Authenticated screens are handled centrally by the app layout's
        // focus listeners. Retain this action solely for the pre-auth login
        // page, where the API permits normal mode without a token.
		if (sessionToken()) return;
		if (get(platformReadiness) !== 'ready') return;

        const now = Date.now();
        // Prevent triggering the keyboard more than once every 1000ms globally
        if (now - lastTriggerTime < 1000) {
            return;
        }
        lastTriggerTime = now;
        
		void openemsRpc('bms.tools.keyboard', { action: 'normal' }).catch(() => {});
    };

    // Only listen to click (and touchstart) to avoid programmatic focus loops
    // that occur when the virtual keyboard steals and returns focus.
    node.addEventListener('click', handler);
    node.addEventListener('touchstart', handler, { passive: true });

    return {
        destroy() {
            node.removeEventListener('click', handler);
            node.removeEventListener('touchstart', handler);
        }
    };
}
