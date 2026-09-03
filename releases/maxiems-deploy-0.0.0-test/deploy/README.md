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
This bundle intentionally does not install, replace, or redesign a kiosk unit.

The Edge service runs as dedicated `openems`, uses `/usr/bin/java`, persists
state under `/var/lib/maxiems`, and exposes BMS network changes through the
root-owned `/usr/local/sbin/maxiems-netcfg` helper. Sudo grants only the three
audited maintenance helpers; it grants no shell or general NetworkManager
access. GPIO helper support is packaged for API compatibility only—GPIO alarms
are **not functional** in this deployment.
