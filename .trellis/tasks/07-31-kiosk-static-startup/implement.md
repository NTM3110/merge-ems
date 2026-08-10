# Kiosk Static Startup Implementation Plan

1. Add a small Bash kiosk supervisor under `maxiems/scripts/`.
   - Probe static SPA readiness with Python standard-library HTTP.
   - Keep one tracked Chromium child and reap it before any relaunch.
   - Preserve Chromium arguments, including `--password-store=basic`.
   - Use capped backoff for failed probes and browser exits.
2. Change `deploy/kiosk/maxiems-sway-kiosk.conf` so its sole Chromium launch
   path is the supervisor, retaining the existing keyboard controller entry.
3. Add the supervisor to `scripts/create-deploy-release.sh` deployment assets
   and release helper installation.
4. Extend focused deployment tests and `deploy/verify.sh` assertions for the
   supervisor packaging, sole launcher, and preserved browser security flags.
5. Update `deploy/README.md` with static-first behavior and the explicit fact
   that it does not wait for OpenEMS readiness.
6. Validate with `bash -n` on changed shell files, the focused deployment test,
   and `scripts/create-deploy-release.sh` using a new semantic version only if a
   release build is requested after source verification.

## Risk Checks

- Do not install `curl` or create a second daemon merely to make an HTTP probe.
- Do not launch a replacement browser before the prior child has exited.
- Do not make the static probe depend on `platformReady` or port 8085.
- Do not modify generated `dist/` or immutable existing release directories.
