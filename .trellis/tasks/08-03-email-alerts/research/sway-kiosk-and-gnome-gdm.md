# Research: MaxiEMS Sway kiosk on an existing GNOME/GDM system

- **Query**: Research the current MaxiEMS Sway kiosk deployment and Ubuntu GDM/GNOME display-manager behavior relevant to installation on an existing GNOME system: TTY1/GDM interaction, local display behavior, GNOME-compatible startup alternatives, virtual keyboard, dependencies, and rollback.
- **Scope**: mixed (repository implementation plus installed system documentation and Freedesktop specification)
- **Date**: 2026-08-04

## Findings

### Files Found

| File Path | Description |
|---|---|
| `deploy/lib/deploy-release.sh` | Installs/removes the Sway/getty/logind/Nginx assets and starts services. |
| `deploy/kiosk/maxiems-sway-kiosk.conf` | Managed Sway child configuration; starts the keyboard controller and Chromium. |
| `deploy/nginx/maxiems.conf.template` | Local HTTP SPA virtual host. |
| `deploy/uninstall.sh` | Removal and guarded Nginx-default restoration behavior. |
| `maxiems/scripts/maxiems-keyboard-controller` | Sway-session-owned FIFO controller for the packaged keyboard. |
| `wvkbd-bms-1/main.c` | Keyboard requires wlroots layer-shell and virtual-keyboard globals. |

### Current deployment behavior

- Sway is opt-in through `MAXIEMS_ENABLE_SWAY_KIOSK`; it is configured true in the sample environment (`deploy/config-template/maxiems.env.example:8-12`) but the deployer defaults it to false if unset (`deploy/lib/deploy-release.sh:31-36`).
- When enabled, the deployer requires an existing Bash-shell account (`deploy/lib/deploy-release.sh:39-46`), installs `sway` and `chromium` through APT if either command is absent (`:180-183`), adds that user to `openems` (`:172-175`), and writes a `getty@tty1` autologin override (`:200-207`).
- Its managed `.bash_profile` block executes Sway only when the login has no `WAYLAND_DISPLAY` and its terminal is `/dev/tty1` (`deploy/lib/deploy-release.sh:190-191`). It then restarts `getty@tty1.service` after install (`:302-309`). This is explicitly a console-login / Sway path, not a GDM session path.
- The documentation expressly describes this option as a kiosk “without GDM, GNOME, X11” and says no desktop entry or second Chromium systemd launcher is used (`deploy/README.md:117-143`). The environment template repeats “No GNOME/GDM setup is used” (`deploy/config-template/maxiems.env.example:10-12`).
- The managed Sway include enables output DPMS, starts exactly one keyboard controller, and launches Chromium once at `http://localhost:80` in kiosk mode (`deploy/kiosk/maxiems-sway-kiosk.conf:3-13`).

### GDM / getty@tty1 interaction

- Installed systemd documentation defines `getty.target` as the target that pulls in configured local TTY gettys, while `graphical.target` pulls in `multi-user.target` and graphical-login services. `display-manager.service` is normally an alias to `gdm.service` or another display manager (`man systemd.special`, local system output). Thus getty and the display-manager are not mutually exclusive targets/services by definition.
- The local `getty@.service` template has no `Conflicts=display-manager.service`; it creates a persistent agetty bound to `TTYPath=/dev/%I`, and its default instance is `tty1` (`systemctl cat getty@tty1.service`, local system output). MaxiEMS replaces its `ExecStart` with `agetty --autologin <user> ... %I` specifically for `tty1` (`deploy/lib/deploy-release.sh:200-207`). `agetty --autologin` logs in the named account without a username/password prompt (local `man agetty`).
- Consequently there is no declared unit-level GDM/getty conflict, but the MaxiEMS behavior reserves and repeatedly restarts the concrete first virtual terminal. A graphical display manager also needs a graphical VT, so concurrently enabling the current tty1 Sway launcher and relying on GDM's selected graphical VT is a display/console-ownership contention rather than a supported combined deployment. The repository only documents the mutually separate Sway-without-GDM mode; it does not contain a GDM integration.

### Local Nginx and Edge in a normal GNOME session

- Nginx is independent of the compositor/session. The installer installs/enables it, installs a default HTTP vhost on IPv4/IPv6 port 80, serves `MAXIEMS_WEB_ROOT`, and uses `try_files ... /index.html` SPA fallback (`deploy/lib/deploy-release.sh:104-170,290-314`; `deploy/nginx/maxiems.conf.template:1-13`). A Chromium/Firefox browser in an ordinary GNOME session can therefore open `http://localhost:80`; the same endpoint is the one passed to the kiosk Chromium process.
- Nginx installation disables the distro `sites-enabled/default` symlink after recording its exact target and validates `nginx -t` before use (`deploy/lib/deploy-release.sh:104-170`). This changes the machine's port-80 default site, regardless of whether a desktop session is GNOME or Sway.
- Edge itself is a system service, not a desktop-session process: it runs as `openems`, starts after `network-online.target` and PostgreSQL, binds its Felix HTTP host to `0.0.0.0`, and is enabled under `multi-user.target` (`deploy/systemd/maxiems-edge.service:1-21`). The UI derives the WebSocket hostname from the browser hostname; the deployment documentation specifies port 8085 for localhost kiosk and LAN clients (`deploy/README.md:185-188`). A normal GNOME browser therefore has the same local Nginx UI and Edge WebSocket path, provided the required Edge/PostgreSQL/authentication/WebSocket configuration exists; otherwise deployment intentionally leaves Edge stopped (`deploy/lib/deploy-release.sh:316-331`).

### GNOME-compatible startup options represented by evidence

1. **No MaxiEMS kiosk startup; normal GNOME browser launch.** Keep `MAXIEMS_ENABLE_SWAY_KIOSK=false`. Deployment removes MaxiEMS Sway assets in that branch (`deploy/lib/deploy-release.sh:283-288`), while Nginx and Edge remain session-independent as above. The repository has no GNOME autostart file or GDM configuration to launch Chromium.
2. **GNOME-session autostart mechanism.** The Freedesktop Desktop Application Autostart Specification states that `.desktop` files in `~/.config/autostart/` or `/etc/xdg/autostart/` launch after a user logs into the desktop; `OnlyShowIn=GNOME;` can restrict them to GNOME, and `Hidden=true` in the user copy disables a system autostart. This is a GNOME-compatible mechanism, but it is not implemented in the current MaxiEMS deployment. Local `systemd-xdg-autostart-generator(8)` additionally documents that desktop environments may start generated units through `xdg-desktop-autostart.target`.
3. **Keep the existing Sway kiosk.** This is the only implemented automatic kiosk path. It is tied to TTY1 agetty autologin and Sway, and the project documentation states it does not use GNOME/GDM (`deploy/README.md:117-157`).

### Virtual keyboard implications

- The keyboard controller is started by Sway so it inherits that session's Wayland environment (`deploy/kiosk/maxiems-sway-kiosk.conf:7-9`; `maxiems/scripts/maxiems-keyboard-controller:1-10`). It creates a group-writable FIFO, owns the child keyboard PID, and handles only `normal`, `dialer`, and `hide` by stopping the prior process before launching the requested layout (`maxiems/scripts/maxiems-keyboard-controller:12-35`).
- Edge reaches it only through the root-owned narrow helper, which checks the FIFO then writes with a two-second timeout (`maxiems/scripts/maxiems-keyboard:1-11`); the corresponding three commands are the only keyboard sudoers entries (`deploy/sudoers/maxiems:1-3`). If Sway/controller is absent, the helper reports the controller unavailable.
- The packaged source calls itself an on-screen keyboard for **wlroots** (`wvkbd-bms-1/README.md:1-8`). It binds `zwlr_layer_shell_v1` and `zwp_virtual_keyboard_manager_v1` from the active Wayland registry (`wvkbd-bms-1/main.c:413-441`) and exits when either layer-shell or virtual-keyboard manager is unavailable (`:988-1013`). This current controller is consequently coupled to a compositor exporting those wlroots protocols; it cannot be assumed to work inside GNOME/Mutter solely because both sessions are Wayland.

### Packages and network dependencies

- Deployment installs `openjdk-21-jre-headless` and `nginx` if Java or Nginx is missing (`deploy/lib/deploy-release.sh:233-239`); Sway mode additionally installs `sway` and `chromium` (`:180-183`). The packaged keyboard is tested as an ELF64 AArch64 binary (`deploy/tests/test-keyboard-deployment.sh:29-35`).
- PostgreSQL is not installed by this deployment; it must already be running if initialization is requested (`deploy/README.md:175-183`). Edge requires local PostgreSQL, authentication configuration, and a WebSocket controller before it is started (`deploy/README.md:93-111`; `deploy/lib/deploy-release.sh:316-331`).
- The browser UI requires local port 80 and Edge WebSocket port 8085; Felix Web Console uses port 8080 and the documentation calls for firewall restriction on untrusted networks (`deploy/README.md:185-188`). The Edge unit waits for `network-online.target` and PostgreSQL (`deploy/systemd/maxiems-edge.service:1-4`).

### Rollback / uninstall behavior

- Setting `MAXIEMS_ENABLE_SWAY_KIOSK=false` during deployment removes only the MaxiEMS getty override, logind drop-in, marked `.bash_profile`/Sway config blocks, managed Sway include, and `/var/lib/maxiems/kbd` (`deploy/lib/deploy-release.sh:217-230,283-288`). It then reloads logind and only *tries* to restart `getty@tty1` (`:302-309`). It does not remove installed `sway`, `chromium`, or the kiosk user/group membership.
- `deploy/uninstall.sh` performs the equivalent marker/drop-in/FIFO cleanup (`:12-47`), disables/stops Edge and removes MaxiEMS systemd/sudo/helper integration (`:44-48`), but deliberately retains configuration, data, logs, web root, and releases (`:1-3,105`).
- Nginx rollback is guarded: the installer saves the former default-site symlink target (`deploy/lib/deploy-release.sh:140-170`), and uninstall restores it only when the current state is compatible; otherwise it refuses to overwrite a changed site (`deploy/uninstall.sh:49-99`). It runs `nginx -t` and restores the MaxiEMS site if validation fails (`:87-98`).
- The deployer has a legacy GDM restoration hook only for installations that already carry `/etc/maxiems/kiosk-gdm-backup`; it copies the recorded backup to `/etc/gdm3/custom.conf` (`deploy/lib/deploy-release.sh:91-102,283`). No current install path writes new GDM configuration.

## External References

- [Desktop Application Autostart Specification](https://specifications.freedesktop.org/autostart-spec/latest/) — authoritative definition of desktop-session `.desktop` autostart directories, `OnlyShowIn`, and per-user `Hidden=true` disablement.
- Local `man systemd.special(7)`, `systemd-xdg-autostart-generator(8)`, and `agetty(8)` — authoritative installed system documentation cited above; local system does not have GDM installed (its current display manager is LightDM), so no local GDM-specific man page/unit was available.

## Related Specs

- `.trellis/spec/backend/quality-guidelines.md:292-356` — release/kiosk deployment validation guidance.

## Caveats / Not Found

- No GDM package/unit is installed in this research environment (`dpkg-query` returned no `gdm3`; `display-manager.service` resolved to LightDM), so GDM VT allocation was not directly inspectable locally.
- No source or deployment asset implementing GNOME/GDM Chromium autostart, GNOME kiosk/session configuration, or a GNOME-compatible replacement keyboard was found. The only automatic MaxiEMS browser path is the Sway TTY1 path.
