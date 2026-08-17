import { writable } from 'svelte/store';
import { browser } from '$app/environment';
import { showToast } from './toast.store';
import { openemsRpc } from './openems-rpc';

const TOKEN_KEY = 'maxiems-platform-token';
const SESSION_KEY = 'session-active';

const initialLoggedIn = browser && sessionStorage.getItem(SESSION_KEY) === 'true'
	&& !!sessionStorage.getItem(TOKEN_KEY);
export const isLoggedIn = writable<boolean>(initialLoggedIn);

export function sessionToken(): string | null {
	return browser ? sessionStorage.getItem(TOKEN_KEY) : null;
}

export interface SessionPrincipal {
	userId: string;
	username: string;
	roles: string[];
}

export async function loadSessionPrincipal(): Promise<SessionPrincipal> {
	const token = sessionToken();
	if (!token) throw new Error('Your session has expired. Please sign in again.');
	return openemsRpc<SessionPrincipal>('platformAuthenticateWithToken', { token });
}

function startSession(value: string): void {
	if (!browser) return;
	sessionStorage.setItem(TOKEN_KEY, value);
	sessionStorage.setItem(SESSION_KEY, 'true');
	isLoggedIn.set(true);
	// Serial configuration used to load during module import, before login had a
	// token. Load it only after this authenticated session has been established.
	void import('./communication').then(({ loadSerialPorts }) => loadSerialPorts());
}

function clearSession(): void {
	if (browser) {
		sessionStorage.removeItem(TOKEN_KEY);
		sessionStorage.removeItem(SESSION_KEY);
	}
	isLoggedIn.set(false);
	if (browser) {
		void import('./communication').then(({ clearSerialPorts }) => clearSerialPorts());
	}
}

/** Authenticates the BMS UI against the PostgreSQL-backed MaxiEMS platform API. */
export async function login(username: string, password: string): Promise<boolean> {
	try {
		const response = await openemsRpc<{ token?: unknown }>('platformAuthenticate', { username, password });
		if (typeof response.token !== 'string' || response.token.length === 0) {
			throw new Error('OpenEMS did not return a session token.');
		}
		startSession(response.token);
		return true;
	} catch (error) {
		console.error('OpenEMS BMS login failed:', error);
		const message = error instanceof Error ? error.message : 'Could not connect to OpenEMS.';
		showToast(message, 'error');
		throw new Error(message);
	}
}

export function logout(): void {
    const currentToken = sessionToken();
	if (currentToken) {
		void openemsRpc('platformLogout', { token: currentToken }).catch(error => {
			console.warn('OpenEMS logout could not be sent:', error);
		});
	}
	clearSession();
}

export async function changePassword(oldPass: string, newPass: string): Promise<boolean> {
    const currentToken = sessionToken();
	if (!currentToken) {
		showToast('Your session has expired. Please sign in again.', 'error');
		return false;
	}

	try {
		await openemsRpc('platformChangePassword', {
			token: currentToken,
			oldPassword: oldPass,
			newPassword: newPass
		});
		clearSession();
		showToast('Password changed. Please sign in again.', 'success');
		return true;
	} catch (error) {
		console.error('OpenEMS BMS password change failed:', error);
		showToast(error instanceof Error ? error.message : 'Unable to change password.', 'error');
		return false;
	}
}
