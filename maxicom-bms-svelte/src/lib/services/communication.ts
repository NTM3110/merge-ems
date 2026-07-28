import { writable, get } from 'svelte/store';
import { browser } from '$app/environment';
import { showToast } from './toast.store';
import { openemsRpc } from './openems-rpc';
import type {
    SerialPortConfig,
    SerialPortDefinition,
    SerialFormData,
    NetworkConfig,
    BaudRate,
    DataBits,
    Parity,
    StopBits
} from '../interfaces/communication.interface';
import { BAUD_RATES, DATA_BITS, STOP_BITS, PARITIES } from '../interfaces/communication.interface';

// Re-export constants
export { BAUD_RATES, DATA_BITS, STOP_BITS, PARITIES };


// Stores
export const configuredPorts = writable<SerialPortConfig[]>([]);
export const isLoadingPorts = writable<boolean>(true);

// Observable-like functions for compatibility with Angular patterns
export function getPortsLoadingStatus() {
    return {
        subscribe: (callback: (value: boolean) => void) => {
            const unsubscribe = isLoadingPorts.subscribe(callback);
            return { unsubscribe };
        }
    };
}

export function getSerialPortsStream() {
    return {
        subscribe: (onNext: (value: SerialPortConfig[]) => void, onError?: (error: any) => void) => {
            const unsubscribe = configuredPorts.subscribe(onNext);
            return { unsubscribe };
        }
    };
}

let allPortDefinitions: SerialPortDefinition[] = [];

interface OpenemsSerialBridge {
    id: string;
    alias: string;
    enabled: boolean;
    portName: string;
    baudRate: number;
    databits: number;
    parity: string;
    stopbits: string;
}

function token(): string {
    const value = browser ? sessionStorage.getItem('maxiems-platform-token') : null;
    if (!value) throw new Error('Please sign in again.');
    return value;
}

/**
 * Loads configured OpenEMS serial bridges after a platform session is available.
 * Do not invoke this at module evaluation time: route modules are loaded before
 * a user signs in on the first visit.
 */
export async function loadSerialPorts(): Promise<void> {
    if (!browser || !sessionStorage.getItem('maxiems-platform-token')) {
        isLoadingPorts.set(false);
        return;
    }

    isLoadingPorts.set(true);
    try {
        const response = await openemsRpc<{ bridges?: unknown }>('bms.tools.serial.list', { token: token() });
        const bridges = Array.isArray(response.bridges) ? response.bridges as OpenemsSerialBridge[] : [];
        const ports = bridges.map(portFromOpenems);
        allPortDefinitions = ports.map(port => ({ id: port.id, alias: port.alias, devicePath: port.port, channel: port.id }));
        configuredPorts.set(ports);
    } catch (err) {
        console.error('[Serial] Unable to load OpenEMS serial bridges:', err);
        configuredPorts.set([]);
        showToast(err instanceof Error ? err.message : 'Could not load serial configuration.', 'error');
    } finally {
        isLoadingPorts.set(false);
    }
}

/** Clears serial configuration that belongs to the signed-out user session. */
export function clearSerialPorts(): void {
    allPortDefinitions = [];
    configuredPorts.set([]);
    isLoadingPorts.set(false);
}

function portFromOpenems(bridge: OpenemsSerialBridge): SerialPortConfig {
    return {
        id: bridge.id,
        alias: bridge.alias.trim() || bridge.id,
        port: bridge.portName,
        channel: bridge.id,
        baudRate: Number(bridge.baudRate) as BaudRate,
        dataBits: Number(bridge.databits) as DataBits,
        parity: (`PARITY_${bridge.parity}` as Parity),
        stopBits: stopBitsFromOpenems(bridge.stopbits)
    };
}

function stopBitsFromOpenems(value: string): StopBits {
    if (value === 'TWO') return 2;
    if (value === 'ONE_POINT_FIVE') return 1.5;
    return 1;
}

export function getAllPortDefinitions() {
    return [...allPortDefinitions];
}

export async function addSerialPort(formData: SerialFormData & { portId?: string }) {
    throw new Error('Creating new serial bridges is not enabled yet. Configure the bridge in OpenEMS first.');
}

export async function updateSerialPort(portId: string, formData: SerialFormData) {
    const ports = get(configuredPorts);
    const index = ports.findIndex(p => p.id === portId);
    if (index === -1) throw new Error('Port not found');

    const updatedPort: SerialPortConfig = {
        ...ports[index],
        ...formData,
        port: ports[index].port,
        id: ports[index].id,
        alias: ports[index].alias,
        channel: ports[index].channel
    };

    const response = await openemsRpc<OpenemsSerialBridge>('bms.tools.serial.update', {
        token: token(),
        id: updatedPort.id,
        alias: updatedPort.alias,
        baudRate: Number(updatedPort.baudRate),
        databits: Number(updatedPort.dataBits),
        parity: updatedPort.parity,
        stopbits: `STOPBITS_${updatedPort.stopBits === 1.5 ? 'ONE_POINT_FIVE' : updatedPort.stopBits === 2 ? 'TWO' : 'ONE'}`
    });
    const savedPort = portFromOpenems(response);

    configuredPorts.update(p => {
        const newPorts = [...p];
        newPorts[index] = savedPort;
        return newPorts;
    });

    showToast(`Successfully updated ${updatedPort.alias}`, 'success');
    return updatedPort;
}

export async function deleteSerialPort(portId: string) {
    throw new Error('Deleting serial bridges is not enabled yet. Remove the bridge in OpenEMS configuration.');
}

export async function getNetworkConfigs(): Promise<NetworkConfig[]> {
    try {
        const response = await openemsRpc<{ networks?: unknown }>('bms.tools.network.list', { token: token() });
        return Array.isArray(response.networks) ? response.networks as NetworkConfig[] : [];
    } catch (err) {
        console.error('Error getting network configs:', err);
        return [];
    }
}

export async function saveNetworkConfig(config: NetworkConfig): Promise<NetworkConfig> {
    const response = await openemsRpc<NetworkConfig>('bms.tools.network.update', {
        token: token(),
        id: config.id,
        ipAddress: config.ipAddress ?? '',
        subnetMask: config.subnetMask ?? '',
        gateway: config.gateway ?? '',
        dns: config.dns ?? '',
        mode: config.mode ?? ''
    });
    showToast('Network saved successfully', 'success');
    return response;
}
