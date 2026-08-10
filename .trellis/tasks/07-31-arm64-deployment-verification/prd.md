# Verify ARM64 deployment

## Goal

Verify the packaged MaxiEMS release on the RK3566 Ubuntu 24.04 ARM64 target using
local console access or restored SSH.

## Requirements

- Upgrade the current target with the latest checksum-verified release without
  overwriting BMS strings, serial mappings, network profiles, credentials, or
  older releases.
- Verify the Sway kiosk, Chromium, keyboard controller, normal/dialer switching,
  login readiness warning, and post-ready login behavior.
- Verify the fresh-install path separately on a genuinely fresh target or an
  isolated fixture; never run fresh `install.sh` on the existing target.
- Record exact commands, target observations, release version, and any recovery
  actions in this task.

## Acceptance Criteria

- [ ] Existing target upgrade completes through `deploy/upgrade.sh`.
- [ ] `platformReady` transitions from unavailable to ready without a browser
  reload and enables login/keyboard controls.
- [ ] At most one wvkbd process exists while switching normal and dialer inputs.
- [ ] Fresh install is verified on a separate clean environment.
