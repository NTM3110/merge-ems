# Email Alerts Implementation Plan

1. Inspect existing platform persistence, authentication, snapshot access, and
   OSGi dependency conventions; select an OSGi-compatible SMTP transport.
2. Add protected mail settings and an administrator-only JSON-RPC API for read,
   save, and test delivery. Keep password write-only.
3. Add a server-side evaluator and persistent delivery state for supported BMS
   categories, alert/recovery transitions, and reminders.
4. Add a typed Svelte Email Alerts settings page with mail-server fields,
   recipient/event controls, masked password handling, and a test-email action.
5. Add Java unit tests and frontend validation, then document the Mailpit test
   topology and production relay requirements.
6. Reconcile the actual implemented event categories against the PRD before
   closing; do not expose unsupported categories as active controls.

## Validation

- Compile and test the affected BMS platform/core bundles.
- Run `npm run check` and `npm run build` in `maxicom-bms-svelte`.
- Exercise Mailpit-compatible SMTP delivery with redacted error handling.
- Run deployment/release validation if deployment assets or documentation are
  changed.
