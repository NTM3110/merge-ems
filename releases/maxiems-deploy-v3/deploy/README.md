# MaxiEMS Ubuntu 24.04 ARM64 deployment

Build on the release workstation:

```bash
./scripts/create-deploy-release.sh 1.2.3
```

The resulting `releases/maxiems-deploy-1.2.3` is a portable bundle containing
only the Edge JAR, static UI, non-secret first-install seeds, deployment files, root-owned helpers, metadata,
and checksums. It deliberately does **not** contain RRD/runtime data,
`node_modules`, source build directories, or Felix/PostgreSQL secrets.

Copy that directory to the RK3566 Ubuntu 24.04 ARM64 host and, as root, run:

```bash
./deploy/install.sh
./deploy/verify.sh
```

`upgrade.sh` is idempotent and uses the same install path. `uninstall.sh`
removes only service integration and MaxiEMS-owned Nginx/Sway assets; it retains
`/etc/maxiems`, `/var/lib/maxiems`, `/var/log/maxiems`, the web root, and
releases for safe recovery.

## Configuration and PostgreSQL

On a first install where `/etc/maxiems/config` is genuinely empty, the installer
seeds exactly three enabled 9600/8N1 serial bridges: `modbus0` on `/dev/ttyS1`,
`modbus1` on `/dev/ttyS7`, and `modbus2` on `/dev/ttyS9`. It also seeds the
network allow-list as `wan0`/`WAN 0` on `eth1` and `wan1`/`WAN 1` on `eth0`.
These serial and interface paths are hardware-specific and may be edited before
the first Edge start.

The seed contains no BMS String, TA, TC, or calculator component. The Strings
page is therefore empty until an administrator creates strings through the UI.
If `/etc/maxiems/config` contains any entry, install and upgrade skip all seeds
and preserve the directory exactly, including runtime bridge and string changes.
The directory uses mode `0770`, files use `0660`, and ownership is
`root:openems` so Felix ConfigAdmin can persist runtime updates. Do not copy a
development config containing database credentials into a release.

The serial/WAN seed is intentionally not a complete site configuration. On a
fresh install the installer seeds those files but leaves Edge stopped. The
operator must then provision the site-specific Felix
records for the PostgreSQL connection and authentication bootstrap, plus the
WebSocket controller that serves the UI (normally `ctrlApiWebsocket0` on port
8085). Use a unique bootstrap password of at least 12 characters, start once to
create the administrator, then clear the bootstrap password. The development
defaults (`postgres`/`admin` and `admin`/`admin`) are not production credentials
and must not be copied into the bundle. Until PostgreSQL, authentication, and the
WebSocket listener are configured, a fresh appliance cannot sign in or create
BMS strings through the UI. After writing those root-owned `0660 root:openems`
records, start `maxiems-edge.service`; upgrades detect the retained records and
restart Edge normally. Do not pre-populate an otherwise empty config directory
before the first install, because any existing entry intentionally suppresses
all first-install seeds.
The supported topology is local PostgreSQL. Set the matching local connection
values and credentials in the Felix database configuration. The optional
`MAXIEMS_INITIALIZE_POSTGRES=true` setting creates the role and database named
in `/etc/maxiems/maxiems.env`; it does not create or store a password.

`/etc/maxiems/maxiems.env` defaults `MAXIEMS_WEB_ROOT` to `/var/www/html`.
Change it before install if the existing localhost:80/kiosk deployment serves a
different directory. Set `MAXIEMS_OPTIONAL_SERVICES` to existing external unit
names (space-separated) only when they should be restarted after a UI deploy.
## Optional Sway Chromium kiosk

The installer can provision a local Sway/Chromium kiosk without GDM, GNOME,
X11, or a second Chromium systemd launcher. Edit `/etc/maxiems/maxiems.env`
before installing or upgrading:

```bash
MAXIEMS_KIOSK_USER=admin
MAXIEMS_ENABLE_SWAY_KIOSK=true
```

The selected account must already exist and use Bash. When enabled, the
installer installs `sway` and `chromium`, creates only its own
`getty@tty1.service` drop-in to auto-login that account, and appends a marked
block to `~/.bash_profile`. The block starts Sway only for the tty1 login. If
the account has no `.bash_profile`, the generated file continues to source its
existing `.profile` before the MaxiEMS block.

Chromium is launched exactly once through the managed include
`~/.config/sway/config.d/maxiems-kiosk.conf`, at `http://localhost:80` with
kiosk/no-first-run flags and `--password-store=basic` so unattended Snap
Chromium startup does not block on a desktop keyring prompt. It is deliberately
not also launched by a desktop entry or systemd service. The Sway configuration
keeps DPMS enabled; the
MaxiEMS-owned `/etc/systemd/logind.conf.d/90-maxiems-kiosk.conf` disables idle
and lid actions. The tty1 startup also disables console blanking before Sway
starts.

Rerunning the installer updates only MaxiEMS marker blocks and managed files.
Disabling `MAXIEMS_ENABLE_SWAY_KIOSK` or running `uninstall.sh` removes only
the MaxiEMS getty override, logind drop-in, shell/Sway marker blocks, and Sway
include; unrelated account and system configuration is retained. The old GNOME
touch-wake feature is retired and is not part of Sway deployment.

The Edge service runs as dedicated `openems`, uses `/usr/bin/java`, persists
state under `/var/lib/maxiems`, and exposes BMS network changes through the
root-owned `/usr/local/sbin/maxiems-netcfg` helper. Sudo grants only the three
audited maintenance helpers; it grants no shell or general NetworkManager
access. It also grants only the exact reboot command emitted by Edge,
`/usr/bin/systemctl reboot --no-block`, rather than unrestricted `systemctl`
access. `verify.sh` validates each emitted helper command and this reboot command
against the installed sudoers policy. GPIO helper support is packaged for API
compatibility only—GPIO alarms are **not functional** in this deployment.

The installer installs Java 21 and Nginx when missing and owns the dedicated
`sites-available/maxiems` configuration for the configured web root. Its SPA
fallback serves `index.html` for direct routes such as `/login` and `/dashboard`.
The distro default site's exact symlink target is recorded before it is disabled
and is restored by uninstall when that target still exists. Nginx configuration
is validated before reload/start; a failed install validation restores the
previous enabled sites. The installer also adds `openems` to
`dialout` when that serial-device group exists. PostgreSQL must already be
installed and running before database initialization is requested.

The UI resolves its WebSocket endpoint from the browser hostname. Both the
local kiosk (`localhost`) and LAN clients therefore connect to Edge on port
`8085`. Felix Web Console is available to the LAN on port `8080`; restrict
these ports with the device firewall when the network is not trusted.
