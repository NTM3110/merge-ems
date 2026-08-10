import { redirect, type Handle } from '@sveltejs/kit';

/**
 * Route the existing BMS navigation to the first OpenEMS-backed UI slice.
 * The old pages remain in source until their OpenMUC implementation can be
 * removed, but users no longer enter those data paths.
 */
export const handle: Handle = async ({ event, resolve }) => {
    const { pathname, search } = event.url;
    if (pathname === '/login' || pathname === '/setting/strings') {
        throw redirect(303, `/bms${search}`);
    }
    if (pathname === '/dashboard') {
        throw redirect(303, `/bms/live${search}`);
    }
    const string = pathname.match(/^\/setting\/string\/(str\d+)$/);
    if (string) {
        throw redirect(303, `/bms/string/${string[1]}${search}`);
    }
    return resolve(event);
};
