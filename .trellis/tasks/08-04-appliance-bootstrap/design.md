# Appliance Bootstrap Design

## Boundary

The packaged deployment scripts own operating-system packages, local PostgreSQL
bootstrap, Felix ConfigAdmin records, and service lifecycle. The Edge database
component remains the sole owner of application schema/table migration.

## Fresh Installation Flow

1. The installer creates an append-only deployment log under
   `/var/log/maxiems/` as soon as that directory exists and mirrors phase
   messages to the terminal.
2. The shared deployer installs `openjdk-21-jre-headless`, `nginx`, and
   `postgresql` whenever their required commands/accounts are unavailable.
3. It enables and starts `postgresql.service`.
4. When PostgreSQL initialization is enabled, it creates only absent role and
   database objects. Defaults are role/database `maxiems` and password `admin`.
5. It writes three required ConfigAdmin records only if each target file is
   absent: BMS database, platform authentication, and WebSocket
   `ctrlApiWebsocket0` on port `8085`.
6. It enables and restarts Edge. The database component connects using the
   generated record and runs its idempotent `BmsSchema`/feature migrations;
   platform authentication then creates the bootstrap `admin` account if no
   application user exists.

## Upgrade Compatibility

`upgrade.sh` retains its migration-first order. The shared deployer may add a
required configuration file only if it is absent. It never overwrites an
existing ConfigAdmin record, PostgreSQL role password, database, or UI account.
This repairs incomplete v0.0.7 installations while preserving provisioned
appliances.

## Configuration

`/etc/maxiems/maxiems.env` contains deployment defaults and is mode `0640`
`root:openems`. It exposes database host/port/name/role/password and bootstrap
administrator username/password. Generated Felix records are mode `0660`
`root:openems`. Values are validated/escaped before being written to Felix
configuration syntax; logging must never print passwords.

## Diagnostics And Failure

Each destructive or external phase has a stable human-readable label. A failure
prints the phase, exits non-zero, and points to the retained deployment log.
When Edge fails to start, the installer appends bounded `journalctl` output for
`maxiems-edge.service`; it does not print ConfigAdmin files, database passwords,
or shell-expanded commands. Successful completion reports the default first
login and password-change requirement.

## Rollback

The installer does not remove packages, a newly created database, or generated
ConfigAdmin records on a later failure because these are required recovery
artifacts. Operators correct the reported failure and rerun the supported entry
point. Uninstall retains configuration, data, logs, and releases.
