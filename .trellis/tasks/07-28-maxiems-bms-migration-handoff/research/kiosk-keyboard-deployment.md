# Kiosk Keyboard Deployment Research

## Decision

Package the tested ARM64 `scripts/wvkbd-mobintl` binary. Do not compile wvkbd on
the appliance during installation or upgrade.

## Why Sway Owns It

Edge runs as `openems`; Sway and Chromium run as `MAXIEMS_KIOSK_USER` (normally
`admin`). A Wayland client needs the Sway session's `WAYLAND_DISPLAY` and
`XDG_RUNTIME_DIR`, so Edge must not launch `wvkbd-mobintl` directly.

Sway launches `maxiems-keyboard-controller`. The controller owns one child:

- `normal`: `wvkbd-mobintl`
- `dialer`: stop the normal child, then run `wvkbd-mobintl -l dialer`
- `hide`: stop the current child

The controller waits for the tracked child before starting a replacement, so it
does not create multiple keyboard processes.

## API And Privilege Boundary

The BMS JSON-RPC method is `bms.tools.keyboard` with an `action` of `normal`,
`dialer`, or `hide`. The core service invokes only:

```text
sudo -n /usr/local/sbin/maxiems-keyboard <allowed-action>
```

Sudoers permits the three literal actions only. The helper writes a constrained
action to the Sway controller's FIFO; it does not accept a shell command, PID,

## Input Mapping

Authenticated app-level focus handling maps text/password/search/email/url,
textarea, and contenteditable controls to `normal`; `number`, `tel`, and numeric
input modes map to `dialer`. Non-editable controls do not invoke the keyboard.
The pre-auth login action permits only `normal`.

## Deployment Contract

The release builder validates `scripts/wvkbd-mobintl` as ELF64 AArch64 and
packages it with checksums. Fresh install and upgrade both install the keyboard
assets through `deploy/lib/deploy-release.sh`; `upgrade.sh` must not invoke
`install.sh`.

## Target Verification Needed

- Normal and dialer switching on the active Sway display.
- Only one `wvkbd-mobintl` child exists after rapid focus changes.
- Helper/FIFO ownership and sudoers behavior on the target.
- Keyboard survives reboot and upgrade.
