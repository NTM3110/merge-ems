# Kiosk Static Startup Design

## Boundary

The managed Sway include continues to own exactly one kiosk process. Instead of
executing Chromium directly, it executes a MaxiEMS helper in the active release:

```text
Sway exec -> /opt/maxiems/current/helpers/maxiems-kiosk-supervisor
          -> Python HTTP static probe -> Chromium
```

The supervisor has no Edge, PostgreSQL, authentication, or WebSocket dependency.
This lets the static login page render and communicate existing backend-starting
state while platform initialization is delayed.

## Static Readiness Contract

The helper probes `http://127.0.0.1:80/` through Python's standard library,
which is already a deployment dependency. A probe is ready only when it receives
HTTP 200 and the response contains both `<!doctype html>` and
`data-sveltekit-preload-data`. The browser target remains `http://localhost:80`
so its existing launch behavior is preserved.

## Supervision Lifecycle

1. Wait for a successful static probe, sleeping with capped exponential backoff
   between failed probes.
2. Launch one Chromium process with the unchanged kiosk/no-first-run and
   `--password-store=basic` flags.
3. Poll both the Chromium child and static readiness at a fixed short interval.
4. If Chromium exits, reap it, delay using capped exponential backoff, and
   restart from static readiness.
5. If static readiness is lost, terminate and reap the tracked Chromium child,
   then restart from static readiness. A new Chromium process is not started
   until the previous one is reaped.
6. On supervisor termination, terminate and reap its child before exiting.

Successful static recovery resets retry delay. This makes repeated failure
bounded while retaining prompt recovery.

## Packaging And Ownership

- The helper is sourced from `maxiems/scripts/` and copied into the release
  `helpers/` directory by `scripts/create-deploy-release.sh`.
- The Sway include invokes it through `/opt/maxiems/current`, matching keyboard
  controller ownership and allowing upgrades to select the current immutable
  release.
- Existing deploy code continues to install/remove only the managed Sway include
  and marker blocks. No new persistent service or user configuration is added.

## Verification

- Extend the focused deployment shell test to assert the sole Sway launcher is
  the supervisor, the helper is packaged, its Chromium flags are preserved, and
  static-probe/reap logic is present.
- Add deterministic helper tests using a temporary Python HTTP server or a
  stubbed probe/Chromium command to cover delayed readiness, browser exit, and
  recovery without launching a real browser.
- Run shell syntax checks, focused deployment tests, release build validation,
  and hand live Sway behavior to `07-31-arm64-deployment-verification`.

## Rollback

Reverting the managed Sway include to its direct Chromium command and omitting
the packaged helper restores the previous one-shot behavior. No migration or
runtime state rollback is required.
