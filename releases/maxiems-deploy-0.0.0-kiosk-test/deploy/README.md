# MaxiEMS Ubuntu 24.04 ARM64 deployment

Build on the release workstation:

```bash
./scripts/create-deploy-release.sh 1.2.3
```

The resulting `releases/maxiems-deploy-1.2.3` is a portable bundle containing
only the Edge JAR, static UI, deployment files, root-owned helpers, metadata,
and checksums. It deliberately does **not** contain RRD/runtime data,
`node_modules`, source build directories, or Felix/PostgreSQL secrets.

Copy that directory to the RK3566 Ubuntu 24.04 ARM64 host and, as root, run:

```bash
./deploy/install.sh
./deploy/verify.sh
```

`upgrade.sh` is idempotent and uses the same install path. `uninstall.sh`
removes only service integration; it retains `/etc/maxiems`, `/var/lib/maxiems`,
`/var/log/maxiems`, the web root, and releases for safe recovery.

## Configuration and PostgreSQL

Before starting production polling, provision the existing OpenEMS/Felix BMS
configuration in `/etc/maxiems/config` (mode `0640`, owner `root:openems`). Do
not copy a development config containing database credentials into a release.
The supported topology is local PostgreSQL. Set the matching local connection
values and credentials in the Felix database configuration. The optional
`MAXIEMS_INITIALIZE_POSTGRES=true` setting creates the role and database named
in `/etc/maxiems/maxiems.env`; it does not create or store a password.

`/etc/maxiems/maxiems.env` defaults `MAXIEMS_WEB_ROOT` to `/var/www/html`.
Change it before install if the existing localhost:80/kiosk deployment serves a
different directory. Set `MAXIEMS_OPTIONAL_SERVICES` to existing external unit
names (space-separated) only when they should be restarted after a UI deploy.
## Optional GNOME Chromium kiosk

The installer can provision a Chromium kiosk at graphical login without a
second Chromium systemd launcher. Edit `/etc/maxiems/maxiems.env` before
installing or upgrading:

```bash
MAXIEMS_KIOSK_USER=admin
MAXIEMS_ENABLE_GDM_AUTOLOGIN=true
MAXIEMS_ENABLE_CHROMIUM_KIOSK=true
MAXIEMS_ENABLE_GNOME_POWER_SETTINGS=true
MAXIEMS_ENABLE_TOUCH_WAKE=false
```

All flags default to `false`; `MAXIEMS_KIOSK_USER` must already exist. When
automatic login is enabled, the installer makes a timestamped copy of
`/etc/gdm3/custom.conf` and updates only the `[daemon]` automatic-login keys,
rather than replacing the GDM configuration. Chromium is installed only when
its kiosk flag is enabled and is launched once through the selected user's
`~/.config/autostart/maxiems-chromium.desktop`, targeting `http://localhost:80`
with kiosk/no-first-run flags. It is deliberately not also managed by systemd.

The GNOME power flag disables AC idle suspend, screen locking, and the idle
screen timeout using `gsettings` in the selected user's context. This needs a
GNOME-capable account and may be applied again after its first graphical login
on installations with site-specific dconf policy.

Set `MAXIEMS_ENABLE_TOUCH_WAKE=true` only for a supported touchscreen. It
installs `python3-evdev`, adds the kiosk user to the `input` group, and deploys
a double-tap wake helper plus a user `graphical-session.target` service. A
logout/login or reboot is required for the new group membership. The helper
logs under the actual systemd user's home directory; it does not rely on shell
`~` expansion. `uninstall.sh` removes MaxiEMS kiosk autostart and touch-wake
assets and disables MaxiEMS-managed GDM automatic-login lines, while retaining
timestamped GDM backups and the `input` group membership for manual review.

The Edge service runs as dedicated `openems`, uses `/usr/bin/java`, persists
state under `/var/lib/maxiems`, and exposes BMS network changes through the
root-owned `/usr/local/sbin/maxiems-netcfg` helper. Sudo grants only the three
audited maintenance helpers; it grants no shell or general NetworkManager
access. GPIO helper support is packaged for API compatibility only—GPIO alarms
are **not functional** in this deployment.
