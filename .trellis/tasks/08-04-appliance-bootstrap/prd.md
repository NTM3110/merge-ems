# MaxiEMS Appliance Bootstrap

## Goal

Make a fresh MaxiEMS appliance installation operational without manual Felix or
PostgreSQL setup: install local PostgreSQL when absent, create the application
database, provision the required Edge configuration, start Edge, and permit the
first UI login.

## Confirmed Facts

- `deploy/install.sh` delegates to `deploy/lib/deploy-release.sh`.
- The current release installs Java/Nginx but not PostgreSQL.
- The current seed includes serial bridge, network, and keyboard records only.
- The Edge database component creates the `bms` schema and application tables
  after it can connect to PostgreSQL.
- Login requires a working BMS database component, platform-authentication
  component, and enabled WebSocket controller on port `8085`.
- `install.sh` refuses an existing MaxiEMS installation; `upgrade.sh` stops Edge
  for migrations and preserves existing ConfigAdmin records.
- `/var/log/maxiems/` is retained by uninstall and is available for deployment
  diagnostics after it has been created.

## Requirements

- Fresh installation installs and starts PostgreSQL if `psql` or the `postgres`
  system account is absent.
- Fresh installation creates a missing local PostgreSQL role/database with
  defaults `maxiems` / `admin` and database name `maxiems`.
- Fresh installation writes missing ConfigAdmin records for PostgreSQL,
  platform authentication, and `ctrlApiWebsocket0` only; it must not overwrite
  administrator-managed records.
- Upgrade creates only a missing required bootstrap record so an existing
  v0.0.7 appliance can be repaired through `upgrade.sh` without resetting its
  database, credentials, bridges, or BMS configuration.
- Fresh installation starts `maxiems-edge.service` and fails rather than
  reporting success when Edge cannot start.
- The installer logs each setup phase and failure reason to the terminal and a
  retained root-owned deployment log under `/var/log/maxiems/`; an Edge startup
  failure includes recent service-journal output without exposing passwords.
- First login defaults to MaxiEMS UI credentials `admin` / `admin`. This is
  distinct from PostgreSQL role credentials `maxiems` / `admin`.
- The packaged Edge must include `io.openems.edge.bms.core`, `.api`, `.platform`,
  and `io.openems.edge.controller.tools`; the successful database connection
  must create all idempotent BMS schema tables before login.
- The release documentation must state the default credentials and require an
  immediate password change.
- A new immutable versioned deployment release must be built and checksum
  verified.

## Acceptance Criteria

- On a fresh supported Ubuntu appliance with package-repository access,
  `install.sh` installs PostgreSQL, starts it, and `psql -h localhost -U
  maxiems -d maxiems` accepts password `admin`.
- The installation creates the database connection, authentication, and
  enabled WebSocket ConfigAdmin records with `root:openems` ownership and mode
  `0660`.
- Edge starts successfully, creates the BMS schema/tables, and the UI can sign
  in as `admin` / `admin`.
- Existing records are retained rather than overwritten.
- A failed package install, PostgreSQL initialization, configuration write,
  Nginx reload, or Edge startup returns non-zero with the failed phase and the
  deployment log location.
- Deployment scripts pass syntax and deployment validation; the new release
  passes checksum verification.

## Out Of Scope

- Offline APT package bundling or a local package repository.
- GNOME/GDM kiosk integration.
- Provisioning BMS strings, TA/TC devices, or calculator controllers.
- Replacing credentials for an already-existing PostgreSQL role or MaxiEMS UI
  administrator.
