import { redirect } from '@sveltejs/kit';

export function load({ params }: { params: { stringId: string } }) {
    throw redirect(307, `/bms/meter/${params.stringId}`);
}
