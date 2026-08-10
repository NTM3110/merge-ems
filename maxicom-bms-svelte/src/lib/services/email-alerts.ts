import { browser } from "$app/environment";
import { openemsRpc } from "$lib/services/openems-rpc";

export type EmailAlertSettings = {
    enabled: boolean;
    host: string;
    port: number;
    security: "plain" | "starttls" | "tls";
    username: string;
    passwordConfigured: boolean;
    senderAddress: string;
    senderName: string;
    recipients: string[];
    categories: string[];
    sendRecovery: boolean;
    reminderMinutes: number;
};
export type EmailDeliveryStatus = { eventKey: string; active: boolean; lastSentAt: number; lastDeliveryStatus: string; updatedAt: number };

function token(): string {
    const value = browser ? sessionStorage.getItem("maxiems-platform-token") : null;
    if (!value) throw new Error("Your session has expired. Please sign in again.");
    return value;
}

export async function getEmailAlertSettings(): Promise<EmailAlertSettings> {
    return openemsRpc<EmailAlertSettings>("bms.email.get", { token: token() });
}

export async function saveEmailAlertSettings(settings: EmailAlertSettings, password?: string): Promise<EmailAlertSettings> {
    const { passwordConfigured: _passwordConfigured, ...payload } = settings;
    return openemsRpc<EmailAlertSettings>("bms.email.save", {
        token: token(),
        ...payload,
        ...(password === undefined ? {} : { password })
    });
}

export async function sendEmailAlertTest(subject: string, body: string): Promise<string> {
    const response = await openemsRpc<{ message?: unknown }>("bms.email.test", { token: token(), subject, body });
    if (typeof response.message !== "string") throw new Error("OpenEMS returned an invalid test-email response.");
    return response.message;
}

export async function getEmailDeliveryStatus(): Promise<EmailDeliveryStatus[]> {
    const response = await openemsRpc<{ events?: unknown }>("bms.email.status", { token: token() });
    return Array.isArray(response.events) ? response.events as EmailDeliveryStatus[] : [];
}
