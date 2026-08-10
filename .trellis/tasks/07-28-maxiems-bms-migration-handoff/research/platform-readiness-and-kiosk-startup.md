# Platform Readiness And Kiosk Startup Research

## Backend Readiness

`platformReady` is an anonymous root WebSocket JSON-RPC method. It returns only:

```json
{ "ready": true }
```

The value comes from `PlatformAuthenticationService.isAvailable()`. It becomes
true only when the authentication persistence dependency is ready; it does not
authenticate a user or expose database configuration or errors.

The Svelte readiness monitor starts in the root layout, gives each RPC a bounded
Login controls and keyboard API calls remain disabled while readiness is
`checking` or `unavailable`. Invalid credentials are reported only after a ready
platform authentication request.

## Static Browser Startup Is Separate

Nginx serves static UI on port 80 independently of Edge's WebSocket API on port
8085. Chromium must not wait for `platformReady`, or users cannot see the login
page's backend-starting warning.

The pending kiosk child should replace the one-shot Chromium Sway launcher with
a Sway-owned supervisor that waits only for a valid static SPA response from
`http://127.0.0.1:80/` before launching Chromium at `http://localhost:80`.
It should retry an early static/Nginx failure so Chromium does not remain on a
404 or connection-error document.

## Required Future Tests

- Nginx delayed: Chromium starts only after the SPA returns HTTP 200.
- Edge/PostgreSQL delayed: Chromium shows the readiness warning and disabled
  login fields, then enables them after `platformReady` returns true.
- Edge restart: keyboard requests are suppressed while unavailable and resume
  when ready.
- Upgrade while kiosk is active: the browser does not retain a stale 404/error
  document.
