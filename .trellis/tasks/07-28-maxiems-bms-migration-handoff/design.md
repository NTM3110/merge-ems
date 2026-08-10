# Design and Integration Decisions

## Data flow

Huasu TA cell and TC string components are created by `bms.core`. `ControllerBmsHuasuTcBulkCreatorImpl` in `controller.tools` reads channels on the scheduler cycle, performs cell/string calculations, and publishes one atomic `BmsStringSnapshot`. BMS API/platform bundles expose snapshots and persisted data to the authenticated Svelte client; they must not recalculate values.

Individual invalid reads retain their last value and produce module diagnostics. A complete failed/stale interval is tracked separately. Once the 60-second/long-stale policy is exceeded, UI string and cell fields become N/A. This distinction prevents one missing TA from being counted as a failed complete interval.

## Persistence and auth

Platform auth issues opaque session tokens and protects admin routes. PostgreSQL uses schema `bms`; authentication, strings, discharge events/samples, and schema-version records are migrated there. JDBC timestamps must be written explicitly rather than passing `java.time.Instant` to `setObject` without a SQL type.

## Maintenance and safety

Serial maintenance temporarily stops the configured `BridgeModbusSerial`, opens an exclusive maintenance connection, runs the operation, and restores the previous enabled/running state in `finally`. IR activation continues across unreadable TA modules and preserves the OpenMUC register/poll/retry sequence. Wi-Fi/GPIO/network/reboot use root-owned helpers with constrained sudoers entries. The browser detects kiosk/local access and warns or disables external-file System operations.

## Deployment boundaries

Fresh provision and upgrade are intentionally separate entry points:

- `deploy/install.sh` refuses an existing MaxiEMS installation and performs
  first-device environment creation and ConfigAdmin seeding.
- `deploy/upgrade.sh` refuses a fresh machine, stops Edge, executes cumulative
  migrations, then calls the neutral `deploy/lib/deploy-release.sh upgrade`
  library. It never invokes or sources `install.sh`.
- Versioned release directories under `/opt/maxiems/releases/` are immutable;
  `/opt/maxiems/current` switches to the newly staged release without deleting
  older releases.

## Kiosk keyboard

The AArch64 `wvkbd-mobintl` binary is packaged from `scripts/wvkbd-mobintl`.
OpenEMS runs as `openems`, while Sway and Chromium run as the configured kiosk
user, so Edge must not launch a Wayland client directly. Sway launches the
controller, which owns one child keyboard and accepts only `normal`, `dialer`,
or `hide` commands through the root-owned helper.

`normal` starts `wvkbd-mobintl`; `dialer` stops that child before starting
`wvkbd-mobintl -l dialer`. The helper is allow-listed in sudoers and cannot
accept arbitrary commands, PIDs, or signals.

## Platform readiness

The static SPA must remain able to load while OpenEMS starts, so browser startup
and backend readiness are separate concerns. `platformReady` is an anonymous
WebSocket JSON-RPC method that returns only `{ ready: boolean }` from
`PlatformAuthenticationService.isAvailable()`. The frontend retries it with a
bounded backoff and request deadline. It disables login and keyboard actions
until ready, avoiding credential errors or keyboard failures during Edge and
PostgreSQL startup.

The pending Chromium/Nginx child will supervise static Nginx readiness only.
It must not wait for OpenEMS readiness, because the unavailable-login warning
needs to render before the backend is ready.

## Risks

Target SSH remains unavailable, so kiosk, serial hardware, and fresh/upgrade
behavior require local-console verification. `testEdge` continues to fail on
unrelated EDMI/DLMS tests. The root commit and working tree contain generated
runtime artifacts; focused commits must exclude them.
