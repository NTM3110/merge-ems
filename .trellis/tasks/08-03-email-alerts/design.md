# Email Alerts Design

## Architecture

The BMS platform bundle owns an administrator-only email-alert service and
JSON-RPC API. It evaluates configured BMS conditions from server-side data and
uses an SMTP transport service to deliver messages asynchronously. The Svelte
settings page is a configuration and test client only; it never evaluates
alarms, connects to SMTP, or retains credentials.

```text
BMS snapshot/status -> email alert evaluator -> delivery state -> SMTP transport
                                                        ^
Administrator UI -> authenticated JSON-RPC -> protected configuration
```

## Configuration And Secrets

The API returns a typed configuration view with password presence only. On a
save request, an omitted password preserves the existing secret; a supplied
password replaces it. Runtime configuration uses protected server-side storage
already readable by the Edge process, rather than a browser store or release
bundle. Logs and API errors contain no credentials or raw SMTP transcript.

Settings include SMTP host/port, security mode, optional authentication,
sender, recipients, enabled categories, recovery notices, and reminder
interval. A test-delivery request uses the saved settings and sends a fixed
message to configured recipients.

## Alert Semantics

Each event identity combines category with the affected BMS string/cell where
available. The evaluator persists active/last-sent state so state transitions
produce one alert and optional one recovery. Persistent events are eligible for
a reminder only after the configured interval. Delivery runs outside the BMS
calculation path; transport failure is isolated and recorded as a failed
attempt.

Existing frontend-only thresholds must not become the delivery source. The
backend evaluator uses the same configured thresholds against trusted snapshot
data so alerting remains active without a browser.

## Initial Event Scope

Implement categories only where the server exposes trustworthy data in this
task. The UI must not falsely claim delivery for a category that has no backend
signal. Communication, stale-data, and system service categories may be
represented as deferred/unavailable until their data source is integrated; the
implementation record must identify their final scope.

## SMTP Transport

Prefer an established Java SMTP dependency compatible with the OSGi runtime.
It must support the organization's relay configurations without adding a local
MTA. Transport errors are converted to safe administrator-facing statuses; raw
server responses and authentication data are never exposed.

Mailpit is a documented development-only capture target at the developer
computer's LAN IP, typically SMTP `1025` and web UI `8025`, with no TLS or
authentication. Production uses the organization-approved relay and sender.

## Validation And Rollback

Use focused unit tests with a fake transport for authorization, validation,
secret masking, alert/recovery/reminder transitions, and failure isolation.
Use a local Mailpit-compatible test server where practical for SMTP integration.
The UI must pass Svelte checking/build. Disabling email alerts stops all new
delivery attempts; removing the service/configuration reverts the feature
without changing BMS polling state.
