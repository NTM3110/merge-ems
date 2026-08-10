# Supervise kiosk static startup

## Goal

Prevent the Sway Chromium kiosk from retaining a localhost Nginx 404 or
connection-error document during boot, while preserving the static login page so
its OpenEMS readiness warning can be displayed.

## Confirmed Facts

- Nginx serves the static SPA on `http://127.0.0.1:80/`, independently of the
  Edge WebSocket service on port 8085.
- The current Sway include launches Chromium directly at
  `http://localhost:80`; it is the sole MaxiEMS Chromium launcher.
- Deployment already requires Python 3 and packages helpers from
  `maxiems/scripts/` into `/opt/maxiems/current/helpers/`.
- The deployed Svelte entry document contains `data-sveltekit-preload-data`,
  allowing the supervisor to distinguish the expected SPA from a generic HTTP
  200 response.

## Scope

- Replace the direct Chromium command in the managed Sway include with one
  Sway-owned supervisor helper.
- Wait for the local static SPA only, using HTTP 200 plus the Svelte document
  marker before each Chromium launch.
- While Chromium is running, detect static readiness loss, stop and reap that
  Chromium process, wait for recovery, and then relaunch it.
- Apply bounded retry backoff to static-server failures and Chromium exits.
- Package the helper, validate its deployment shape, document the behavior, and
  preserve existing fresh install, upgrade, disable, and uninstall ownership.

## Out Of Scope

- Waiting for or supervising OpenEMS, PostgreSQL, or `platformReady`.
- Adding a desktop autostart entry, a Chromium systemd service, or another
  Chromium launcher.
- Changing the existing backend-readiness UI behavior.
- Solving target-hardware verification, which remains in the separate ARM64
  deployment-verification child task.

## Requirements

- Replace the one-shot Chromium Sway launcher with exactly one MaxiEMS-owned
  kiosk supervisor.
- Start Chromium only after local Nginx serves the expected static SPA with HTTP
  200; do not wait for OpenEMS `platformReady`.
- Retry static-server failures and Chromium exits with bounded backoff.
- Preserve the sole Chromium launcher, `--password-store=basic`, and existing
  kiosk ownership/uninstall behavior.
- Package, install, verify, and uninstall the supervisor through both fresh and
  upgrade deployment paths.

## Acceptance Criteria

- [ ] Delayed or unavailable Nginx does not leave Chromium on a stale error page.
- [ ] A running static SPA appears before delayed OpenEMS readiness; the frontend
  shows its existing backend-starting warning.
- [ ] Static readiness loss/recovery relaunches Chromium without a second
  concurrent browser launcher.
- [ ] Deployment syntax and focused static-launcher tests pass; live Sway
  verification is handed to the ARM64 deployment-verification child task.
