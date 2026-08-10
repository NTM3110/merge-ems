import { browser } from '$app/environment';

type RpcResponse = {
	id: string;
	result?: Record<string, unknown>;
	error?: { message?: string };
};

export class OpenemsRpcBackendError extends Error {
	constructor(message: string) {
		super(message);
		this.name = 'OpenemsRpcBackendError';
	}
}

export class OpenemsRpcTransportError extends Error {
	constructor(message: string) {
		super(message);
		this.name = 'OpenemsRpcTransportError';
	}
}

export class OpenemsRpcTimeoutError extends OpenemsRpcTransportError {
	constructor(method: string) {
		super(`OpenEMS did not respond to ${method} in time.`);
		this.name = 'OpenemsRpcTimeoutError';
	}
}

export type OpenemsRpcOptions = {
	timeoutMs?: number;
};

const DEFAULT_TIMEOUT_MS = 10_000;

let connection: Promise<WebSocket> | null = null;
const pending = new Map<string, {
	resolve: (value: Record<string, unknown>) => void;
	reject: (reason: Error) => void;
	timeout: ReturnType<typeof setTimeout>;
}>();

/**
 * OpenEMS requires JSON-RPC request IDs to be UUIDs. `crypto.randomUUID()` is
 * unavailable in some browsers when the UI is served over plain HTTP from a
 * LAN address, so use a UUIDv4 fallback for that deployment mode.
 */
function requestId(): string {
	if (typeof globalThis.crypto?.randomUUID === 'function') {
		return globalThis.crypto.randomUUID();
	}

	const bytes = new Uint8Array(16);
	if (typeof globalThis.crypto?.getRandomValues === 'function') {
		globalThis.crypto.getRandomValues(bytes);
	} else {
		for (let index = 0; index < bytes.length; index++) {
			bytes[index] = Math.floor(Math.random() * 256);
		}
	}
	bytes[6] = (bytes[6] & 0x0f) | 0x40;
	bytes[8] = (bytes[8] & 0x3f) | 0x80;

	const hex = Array.from(bytes, value => value.toString(16).padStart(2, '0')).join('');
	return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function endpoint(): string {
	const configured = import.meta.env.VITE_OPENEMS_WS_URL as string | undefined;
	if (configured) return configured;
	const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws';
	return `${scheme}://${window.location.hostname}:8085`;
}

function socket(): Promise<WebSocket> {
	if (!browser) return Promise.reject(new OpenemsRpcTransportError('OpenEMS WebSocket is only available in the browser.'));
	if (connection) return connection;

	connection = new Promise<WebSocket>((resolve, reject) => {
		const ws = new WebSocket(endpoint());
		let opened = false;
		ws.onopen = () => {
			opened = true;
			resolve(ws);
		};
		ws.onerror = () => {
			if (!opened) reject(new OpenemsRpcTransportError('Unable to connect to OpenEMS.'));
		};
		ws.onclose = () => {
			connection = null;
			if (!opened) reject(new OpenemsRpcTransportError('OpenEMS WebSocket closed.'));
			for (const call of pending.values()) {
				clearTimeout(call.timeout);
				call.reject(new OpenemsRpcTransportError('OpenEMS WebSocket closed.'));
			}
			pending.clear();
		};
		ws.onmessage = event => {
			const response = JSON.parse(event.data) as RpcResponse;
			const call = pending.get(response.id);
			if (!call) return;
			pending.delete(response.id);
			clearTimeout(call.timeout);
			if (response.error) call.reject(new OpenemsRpcBackendError(response.error.message || 'OpenEMS API request failed.'));
			else call.resolve(response.result || {});
		};
	}).catch(error => {
		connection = null;
		throw error;
	});

	return connection;
}

export async function openemsRpc<T = Record<string, unknown>>(
	method: string,
	params: Record<string, unknown> = {},
	options: OpenemsRpcOptions = {}
): Promise<T> {
	const timeoutMs = options.timeoutMs ?? DEFAULT_TIMEOUT_MS;
	let connectionTimeout: ReturnType<typeof setTimeout> | undefined;
	const connectionTimeoutPromise = new Promise<never>((_, reject) => {
		connectionTimeout = setTimeout(() => reject(new OpenemsRpcTimeoutError(method)), timeoutMs);
	});
	let ws: WebSocket;
	try {
		ws = await Promise.race([socket(), connectionTimeoutPromise]);
	} finally {
		if (connectionTimeout) clearTimeout(connectionTimeout);
	}
	const id = requestId();
	return new Promise<T>((resolve, reject) => {
		const timeout = setTimeout(() => {
			if (pending.delete(id)) reject(new OpenemsRpcTimeoutError(method));
		}, timeoutMs);
		pending.set(id, { resolve: value => resolve(value as T), reject, timeout });
		try {
			ws.send(JSON.stringify({ jsonrpc: '2.0', id, method, params }));
		} catch (error) {
			clearTimeout(timeout);
			pending.delete(id);
			reject(error instanceof Error ? error : new OpenemsRpcTransportError('Unable to send OpenEMS request.'));
		}
	});
}
