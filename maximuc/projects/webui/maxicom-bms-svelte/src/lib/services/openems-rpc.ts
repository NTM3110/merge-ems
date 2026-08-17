import { browser } from '$app/environment';

type RpcResponse = { id: string; result?: Record<string, unknown>; error?: { message?: string } };

let connection: Promise<WebSocket> | null = null;
const pending = new Map<string, { resolve: (value: Record<string, unknown>) => void; reject: (reason: Error) => void }>();

function endpoint(): string {
    const configured = import.meta.env.VITE_OPENEMS_WS_URL as string | undefined;
    if (configured) return configured;
    const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws';
    return `${scheme}://${window.location.hostname}:8085`;
}

function socket(): Promise<WebSocket> {
    if (!browser) return Promise.reject(new Error('OpenEMS WebSocket is only available in the browser'));
    if (connection) return connection;
    connection = new Promise<WebSocket>((resolve, reject) => {
        const ws = new WebSocket(endpoint());
        ws.onopen = () => resolve(ws);
        ws.onerror = () => reject(new Error('Unable to connect to OpenEMS'));
        ws.onclose = () => {
            connection = null;
            for (const call of pending.values()) call.reject(new Error('OpenEMS WebSocket closed'));
            pending.clear();
        };
        ws.onmessage = event => {
            const response = JSON.parse(event.data) as RpcResponse;
            const call = pending.get(response.id);
            if (!call) return;
            pending.delete(response.id);
            if (response.error) call.reject(new Error(response.error.message || 'OpenEMS API request failed'));
            else call.resolve(response.result || {});
        };
    }).catch(error => { connection = null; throw error; });
    return connection;
}

export async function openemsRpc<T extends Record<string, unknown>>(method: string, params: Record<string, unknown>): Promise<T> {
    const ws = await socket();
    const id = crypto.randomUUID();
    return new Promise<T>((resolve, reject) => {
        pending.set(id, { resolve: value => resolve(value as T), reject });
        ws.send(JSON.stringify({ jsonrpc: '2.0', id, method, params }));
    });
}
