import { writable } from 'svelte/store';
import { openemsRpc } from './openems-rpc';

export type PlatformReadiness = 'checking' | 'ready' | 'unavailable';

const INITIAL_RETRY_MS = 1_000;
const MAX_RETRY_MS = 10_000;

export const platformReadiness = writable<PlatformReadiness>('checking');

let retryTimer: ReturnType<typeof setTimeout> | null = null;
let monitoring = false;

function scheduleProbe(delayMs: number): void {
	retryTimer = setTimeout(() => void probe(delayMs), delayMs);
}

async function probe(previousDelayMs: number): Promise<void> {
	if (!monitoring) return;

	try {
		const response = await openemsRpc<{ ready?: unknown }>('platformReady', {}, { timeoutMs: 5_000 });
		if (!monitoring) return;
		if (response.ready === true) {
			platformReadiness.set('ready');
			return;
		}
	} catch {
		// Expected while Edge or PostgreSQL is starting; the login page owns the status message.
	}

	if (!monitoring) return;
	platformReadiness.set('unavailable');
	scheduleProbe(Math.min(previousDelayMs * 2, MAX_RETRY_MS));
}

/** Starts one bounded-backoff readiness monitor and returns its cleanup function. */
export function startReadinessMonitor(): () => void {
	if (!monitoring) {
		monitoring = true;
		platformReadiness.set('checking');
		void probe(INITIAL_RETRY_MS);
	}

	return () => {
		monitoring = false;
		if (retryTimer) clearTimeout(retryTimer);
		retryTimer = null;
	};
}
