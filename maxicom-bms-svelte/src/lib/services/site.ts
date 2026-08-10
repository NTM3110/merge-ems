import { browser } from "$app/environment";
import { openemsRpc } from "$lib/services/openems-rpc";

export const DEFAULT_SITE_NAME = "My Monitoring Site";
export const MAX_SITE_NAME_LENGTH = 120;

type SiteNameResponse = {
    siteName?: unknown;
};

function sessionToken(): string {
    const token = browser
        ? sessionStorage.getItem("maxiems-platform-token")
        : null;
    if (!token) {
        throw new Error("Your session has expired. Please sign in again.");
    }
    return token;
}

function responseSiteName(response: SiteNameResponse): string {
    if (
        typeof response.siteName !== "string" ||
        response.siteName.trim().length === 0
    ) {
        throw new Error("OpenEMS returned an invalid site name.");
    }
    return response.siteName;
}

export async function getSiteName(): Promise<string> {
    const response = await openemsRpc<SiteNameResponse>("bms.site.get", {
        token: sessionToken(),
    });
    return responseSiteName(response);
}

export async function setSiteName(name: string): Promise<string> {
    const response = await openemsRpc<SiteNameResponse>("bms.site.set", {
        token: sessionToken(),
        siteName: name,
    });
    return responseSiteName(response);
}
