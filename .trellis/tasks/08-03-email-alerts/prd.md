# Configure Email Alerts

## Goal

Allow a platform administrator to configure the organization's SMTP relay and a
global BMS email-alert policy, verify it with a UI test action, and deliver
deduplicated alert and recovery messages while the browser is closed.

## Confirmed Decisions

- The appliance relays mail through the organization's existing SMTP server; it
  does not create or host mailboxes.
- Operators configure one global set of enabled event categories, recipients,
  sender identity, and delivery behavior. Per-string policy overrides are out
  of scope for the first release.
- The UI must provide a test connection/email action.
- A Mailpit SMTP capture server on the operator's development computer is the
  supported test topology; it is not a production mail server.

## Requirements

- Provide administrator-only configuration for SMTP host, port, TLS mode,
  optional credentials, sender address/display name, recipients, enabled event
  categories, recovery notification, and persistent-alarm reminder interval.
- Store SMTP credentials only server-side in protected runtime configuration.
  APIs and UI state must expose only whether a password is configured.
- Evaluate BMS events in Edge from server-side measurements, not from browser
  state. An active event sends once; a recovery sends once when enabled; a
  persistent event sends only at the configured reminder interval.
- The first release exposes high internal resistance, high temperature, low
  voltage, high voltage, and `missing-stale-data`, backed by server-side string
  definitions and calculator snapshots. String/TC, communication, and
  system-service events remain deferred until equivalent server-side signals
  exist.
- Send a test message without waiting for an alarm and return a safe,
  actionable result to the administrator.
- Validate all input, restrict configuration and testing to `PLATFORM_ADMIN`,
  prevent SMTP injection, redact secrets in logs/errors, and handle delivery
  failures without stopping BMS calculation or polling.
- Document Mailpit development setup and the organization-relay production
  configuration.

## Acceptance Criteria

- [ ] An administrator can save, retrieve, and edit global mail settings; the
  password is never returned after saving.
- [ ] A non-administrator cannot read, update, or test mail configuration.
- [ ] Invalid host, port, recipient, sender, TLS/auth, and event-policy inputs
  are rejected before a mail connection is attempted.
- [ ] The UI test action reports connection/delivery success or a redacted
  actionable failure.
- [ ] Enabled server-side BMS event transitions send one alert and one optional
  recovery email, with no per-poll duplicates.
- [ ] SMTP failure is recorded/reported safely and does not interrupt BMS
  polling or calculation.
- [ ] Focused Java tests, frontend type/build checks, and deployment
  documentation validation pass.

## Out Of Scope

- Hosting a mail server or creating organization mailboxes.
- Per-string recipient/event-policy overrides.
- SMS, push notifications, external cloud notification services, or mailbox
  inbox management.
- Live deployment to the unreachable ARM64 target; that remains the separate
  deployment-verification child task.
