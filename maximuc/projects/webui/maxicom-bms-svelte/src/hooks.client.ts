import type { Reroute } from '@sveltejs/kit';

/** Static-host equivalent of hooks.server.ts for client-side Svelte navigation. */
export const reroute: Reroute = ({ url }) => {
    if (url.pathname === '/login' || url.pathname === '/setting/strings') return '/bms';
    if (url.pathname === '/dashboard') return '/bms/live';
    const string = url.pathname.match(/^\/setting\/string\/(str\d+)$/);
    return string ? `/bms/string/${string[1]}` : url.pathname;
};
