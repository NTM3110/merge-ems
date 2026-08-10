# Quality Guidelines

> Code quality standards for backend development.

---

## Overview

<!--
Document your project's quality standards here.

Questions to answer:
- What patterns are forbidden?
- What linting rules do you enforce?
- What are your testing requirements?
- What code review standards apply?
-->

## BMS Snapshot Contract

## Platform Readiness Contract

### Scope / Trigger

This contract applies while the BMS UI must wait for the platform authentication
database to become available.

### Contracts

- `platformReady` is registered on `edge.websocket.root`, requires no token,
  and returns exactly `{ "ready": boolean }` from
  `PlatformAuthenticationService.isAvailable()`.
- The method must not authenticate, accept credentials, or expose connection,
  configuration, or exception details.
- The existing authenticated methods remain responsible for their own security
  and must not treat readiness as authentication.

### Tests Required

- Assert the root route returns only the `ready` boolean for both availability
  states and remains callable without request parameters or a token.
- Compile the platform bundle after changing root JSON-RPC routes.

---

### 1. Scope / Trigger

This contract applies when a scheduled BMS calculator publishes `BmsStringSnapshot`
data consumed by the authenticated BMS API and UI.

### 2. Signatures

- `BmsStringCalculator.latestSnapshot()` returns one immutable snapshot generation.
- `BmsStringDataReader.read(Definition)` returns string and cell data plus calculation status.
- `BmsStringSnapshot.Cell.availabilityWarning` identifies missing, partial, or invalid cell data.

### 3. Contracts

- A valid TA channel replaces only its corresponding previous value.
- A null or failed TA channel retains its previous value and emits a cell warning.
- A cycle with at least one usable TA measurement is a successful interval; one missing TA does not increment whole-interval failures.
- A cycle with no usable TA measurement retains the previous successful `capturedAt`.
- Readers treat snapshots at least 60 seconds old as stale and return null live string/cell values while preserving warnings and status.

### 4. Validation & Error Matrix

| Condition | Required result |
| --- | --- |
| One TA missing, another TA valid | Publish atomic snapshot; warn only the missing cell; failure count stays unchanged |
| TA has partial channels | Retain missing channel values; publish `PARTIAL_DATA` warning |
| All TA channels unavailable | Increment whole-interval failures; do not refresh freshness |
| Snapshot age is `>= 60_000 ms` | Return N/A/null live values and stale status |

### 5. Good/Base/Bad Cases

- Good: one cell loses temperature while voltage remains valid; prior temperature is retained and the cell is marked partial.
- Base: all channels are valid; a fresh atomic snapshot is active.
- Bad: update `capturedAt` from a TC-only cycle when all TA modules failed; this prevents stale detection.

### 6. Tests Required

- Assert partial TA reads retain only the missing channel's previous value.
- Assert missing TA warnings do not increment whole-interval failures when another TA is valid.
- Assert wholly failed cycles preserve `capturedAt` and become stale at 60 seconds.
- Assert stale reads null string and cell live values but preserve diagnostics.

### 7. Wrong vs Correct

#### Wrong

```java
snapshot = new BmsStringSnapshot(sequence, System.currentTimeMillis(), ...);
```

for a cycle where every TA read failed.

#### Correct

```java
capturedAt = lastSuccessfulCaptureAt;
snapshot = new BmsStringSnapshot(sequence, capturedAt, ...);
```

while reporting the failed cycle through the calculator status and cell warnings.

---

## Forbidden Patterns

<!-- Patterns that should never be used and why -->

Do not replace failed channel values with null without preserving the previous
snapshot. Do not use scheduler-cycle counts as a substitute for the 60-second
freshness policy.

---

## Required Patterns

<!-- Patterns that must always be used -->

Publish snapshots only after the complete calculation object has been built.
Keep failure counting separate from per-cell availability warnings.

---

## Testing Requirements

<!-- What level of testing is expected -->

Run the affected Gradle compilation and module tests. Verify the reader's stale
boundary and partial/missing-cell behavior with focused tests when test seams are
available.

---

## Code Review Checklist

<!-- What reviewers should check -->

Reviewers must check atomic publication, per-channel retention, whole-interval
failure counting, captured timestamp preservation, and stale N/A behavior.

## BMS IR Maintenance Contract

### 1. Scope / Trigger

This contract applies to administrator-only IR scan and activation requests from
the Maintenance UI through BMS JSON-RPC to the exclusive serial bridge.

### 2. Signatures

- `bms.tools.maintenance.irScan({ token, stringIndex, startId, endId })`
- `bms.tools.maintenance.irActivate({ token, stringIndex, startId, endId })`
- `BmsMaintenanceService.scanIr(stringIndex, startId, endId)`
- `BmsMaintenanceService.activateIr(stringIndex, startId, endId)`

### 3. Contracts

- `stringIndex` selects the configured bridge and serial settings.
- `startId` and `endId` are inclusive Modbus unit IDs; the UI sends no serial-port override.
- The TA IR read is FC3 starting at register `0x0001`, count `3`; IR is response index `[2]`.
- The bridge is stopped before the exclusive connection opens and restored in `finally`.
- Status responses include the requested `startId` and `endId`.

### 4. Validation & Error Matrix

| Condition | Required result |
| --- | --- |
| ID outside `1..247` | Reject with a clear range error before starting |
| `startId > endId` | Reject with a clear ordering error |
| Valid range | Scan each inclusive unit ID |
| TA supports registers `1..3` only | Request exactly three registers; never request register 4 |

### 5. Good/Base/Bad Cases

- Good: select String 1, default to IDs `1..110`, and scan valid TA responses.
- Base: edit the range to scan only a subset while retaining the selected string bridge.
- Bad: request four registers to read a value located at response index `[2]`; this can cause `Slave Device Failure` for every TA.

### 6. Tests Required

- Assert JSON-RPC rejects missing, non-integral, out-of-range, and reversed IDs.
- Assert the worker scans exactly the requested inclusive range.
- Assert both initial IR reads and activation polls use count `3` and index `[2]`.
- Assert status snapshots can be read while the worker updates result lists.

### 7. Wrong vs Correct

#### Wrong

```java
read(id, 1, 4)[2];
```

#### Correct

```java
read(id, 1, 3)[2];
```

The normal TA component uses the same three-register FC3 request for voltage,
temperature, and internal resistance.

## BMS TC Maintenance Contract

### 1. Scope / Trigger

This contract applies to administrator-only TC range, current, and calibration
requests through BMS JSON-RPC. TC maintenance shares the selected string's
serial bridge with normal polling.

### 2. Signatures

- `bms.tools.maintenance.tc({ token, stringIndex, action, value? })`
- `BmsMaintenanceService.tcTask(stringIndex, action, value)`
- `BmsMaintenanceService.TaskStatus` includes `firstCurrentSignedRaw`,
  `latestCurrentRaw`, `latestCurrentSignedRaw`, and `latestCurrentAmps`.

### 3. Contracts

- Supported actions are `tc-read-range`, `tc-write-range`,
  `tc-read-current`, and `tc-calibrate`; `value` is required for write and
  calibration actions and must be a finite whole number.
- Maintenance stops the selected bridge, exclusively opens it, and restores its
  prior state before exposing the task as no longer running. A new task must not
  be admitted while the prior task is still cleaning up.
- TC unit ID is `206`: module check `0x0000`, current `0x0003`, range `0x000e`,
  calibration `0x000f`. Calibration checks the module, tolerates a failed
  preliminary range read, writes and reads back up to three times, then samples
  current once per second for 20 samples.
- Every current sample log identifies register `0x0003` and `sample N/20`.
  Successful samples include raw decimal/hex, signed raw, and amps; failed
  samples include the read error.
- Raw, signed raw, and amp values are serialized together so the UI can display
  the register value and decoded current consistently.

### 4. Validation & Error Matrix

| Condition | Required result |
| --- | --- |
| TC `value` is fractional, NaN, or infinite | Reject before starting the task |
| Range is outside `0..65535` | Reject with a range error |
| Calibration is outside `-32767..32767` | Reject with a range error |
| Write readback mismatches after three attempts | Mark task failed after bridge restoration |
| Bridge restoration fails | Mark task failed and retain exclusivity until the attempt completes |

### 5. Good/Base/Bad Cases

- Good: calibration verifies readback, then emits all current representations
  for each successful sample.
- Base: a range read returns one value and restores normal bridge polling.
- Bad: mark a task completed before closing its connection and restoring the
  bridge; another task can then start against an incompletely restored port.

### 6. Tests Required

- Assert a replacement task is rejected until the previous connection closes and
  bridge state is restored.
- Assert fractional TC values are rejected by JSON-RPC and the UI before a task
  starts.
- Assert all three current representations survive service-to-JSON serialization.
- Assert calibration retries failed writes/readbacks and performs 20 samples
  after a verified write.

### 7. Wrong vs Correct

#### Wrong

```java
finish("completed", null);
close();
bridge.setStartStop(StartStop.START);
```

#### Correct

```java
close();
bridge.setStartStop(StartStop.START);
finish("completed", null);
```

Completion is the admission boundary for the next exclusive maintenance task,
so it must follow resource cleanup and bridge restoration.

## Ubuntu Kiosk Deployment Contract

### 1. Scope / Trigger

This contract applies when creating or installing the Ubuntu 24.04 ARM64
MaxiEMS release bundle for a local Sway/Chromium kiosk.

### 2. Signatures

- `scripts/create-deploy-release.sh vX.Y.Z` (for example `v0.0.6`)
- `deploy/install.sh`, `deploy/upgrade.sh`, `deploy/uninstall.sh`, and
  `deploy/verify.sh`
- `/etc/maxiems/maxiems.env` controls `MAXIEMS_KIOSK_USER` and
  `MAXIEMS_ENABLE_SWAY_KIOSK`.

### 3. Contracts

- The release builder packages only the Edge JAR, static UI, deployment
  templates, helpers, metadata, and checksums; it excludes RRD data, secrets,
  node modules, and build caches.
- Release versions must use the `vX.Y.Z` semantic format. Versioned release
  directories are immutable, so rebuilding requires the next version.
- Kiosk mode installs Sway and Chromium, creates only the MaxiEMS-owned
  `getty@tty1.service` drop-in for auto-login, and starts Sway from a marked
  `~/.bash_profile` block only on tty1.
- Chromium is started exactly once through a managed Sway config include at
  `http://localhost:80` with `--password-store=basic`; do not enable a desktop
  autostart, Chromium systemd launcher, or unattended desktop-keyring prompt.
- The installer owns `/etc/nginx/sites-available/maxiems`, enables it instead of
  Ubuntu's default site, and serves the configured `MAXIEMS_WEB_ROOT`. Its
  `location /` uses `try_files $uri $uri/ /index.html` so direct SPA routes and
  browser reloads resolve to the Svelte entry point.
- Nginx configuration changes are validated before reload. Installation rolls
  back on validation failure, and uninstall restores the exact default-site
  symlink target recorded when MaxiEMS first disabled it.
- A MaxiEMS-owned logind drop-in ignores idle/lid actions. Sway output DPMS and
  tty console blanking are kept on/disabled without GNOME, X11, or D-Bus.
- Uninstall removes only the MaxiEMS getty override, logind drop-in, shell and
  Sway marker blocks, and Sway include. GNOME touch-wake is retired.

### 4. Validation & Error Matrix

| Condition | Required result |
| --- | --- |
| Kiosk feature enabled but user missing or non-Bash | Reject before modifying user or getty files |
| Kiosk feature disabled | Remove only MaxiEMS Sway/getty/logind assets |
| Existing shell/Sway config | Update only the MaxiEMS marker block |
| Chromium already installed | Do not install kiosk packages unnecessarily |
| Snap Chromium requests a desktop keyring | Use `--password-store=basic`; kiosk must render without interactive prompts |
| Direct request to `/login` or `/dashboard` | Return the SPA `index.html` with HTTP 200 |
| Generated MaxiEMS Nginx site fails `nginx -t` | Restore the previous MaxiEMS and default-site links; do not reload Nginx |
| Uninstall finds a changed default-site link | Refuse to overwrite the administrator's link |

### 5. Good/Base/Bad Cases

- Good: a rerun updates only the MaxiEMS marker blocks and files.
- Base: kiosk mode is false; no MaxiEMS Sway/getty/logind assets remain.
- Bad: replacing `.bash_profile` or the user's Sway config; this can break
  pre-existing user configuration.
- Good: `/dashboard` loads directly after a browser refresh and the kiosk starts
  unattended without a keyring dialog.
- Bad: edit Ubuntu's default Nginx file in place or leave `=404` as the final
  `try_files` target; routes then fail and uninstall cannot restore ownership.

### 6. Tests Required

- Run `bash -n` on all deployment scripts and `systemd-analyze verify` on the
  Edge and installed getty units; inspect the installed logind drop-in.
- Build a release and verify checksum generation plus exclusion of runtime data.
- On target hardware, test tty1 auto-login, Sway startup, Chromium kiosk, and
  the idle/DPMS policy.
- Assert `/`, `/login`, and `/dashboard` return HTTP 200 after installation;
  run `nginx -t` and verify the distro default site is disabled.
- Assert the sole Chromium launcher contains `--password-store=basic`, contains
  no remote-debugging flags, and produces a rendered Sway window after reboot.

### 7. Wrong vs Correct

#### Wrong

```bash
cp kiosk-config ~/.bash_profile
```

#### Correct

```bash
# >>> MaxiEMS Sway kiosk >>>
exec sway
# <<< MaxiEMS Sway kiosk <<<
```

Only add and remove the MaxiEMS marker block; preserve all unrelated user
startup and Sway configuration.

For the web server, the corresponding routing pattern is:

```nginx
# Wrong: direct Svelte routes return 404.
try_files $uri $uri/ =404;

# Correct: files remain static and client routes return the SPA entry point.
try_files $uri $uri/ /index.html;
```

## Kiosk Virtual Keyboard Contract

The virtual keyboard is controlled only through `bms.tools.keyboard` and the
root-owned `maxiems-keyboard` helper. The helper sends `normal`, `dialer`, or
`hide` to the Sway-launched controller; it must not launch `wvkbd-mobintl`
itself because only the Sway process owns the usable Wayland environment.

- An unauthenticated call may request only `normal` for the login page.
- `dialer` and `hide` require a valid BMS session.
- Numeric fields use `dialer`; other input fields use `normal`.
- The controller stops and waits for its tracked keyboard process before it
  starts a replacement, so at most one keyboard can exist.
- The release packages the prebuilt AArch64 `wvkbd-mobintl` binary and upgrade
  installs its helper/controller assets without replacing configuration or old
  releases.

## Email Alert Contract

### 1. Scope / Trigger

This contract applies when a `PLATFORM_ADMIN` configures SMTP relay delivery or
the Edge emits a supported BMS email event. Alert evaluation belongs in Edge so
it continues while no browser is connected.

### 2. Signatures

- `bms.email.get({ token })`
- `bms.email.save({ token, enabled, host, port, security, username, password?, senderAddress, senderName, recipients, categories, sendRecovery, reminderMinutes })`
- `bms.email.test({ token })`
- `bms.email.status({ token })`
- PostgreSQL table: `bms.email_alert_event(event_key, active, last_sent_at, last_delivery_status, updated_at)`

### 3. Contracts

- All email RPCs require a nonblank valid `PLATFORM_ADMIN` token.
- `get` and `save` return `passwordConfigured`; they never return the SMTP
  password. An omitted save password preserves the stored secret.
- `security` supports `plain`, `starttls`, and direct `tls`. SMTP authentication
  requires an encrypted transport and configured password.
- Supported categories are `high-resistance`, `high-temperature`,
  `low-voltage`, `high-voltage`, and `missing-stale-data`. Do not expose
  categories without an equivalent server-side signal.
- Event state is persisted. A newly active event sends once, an enabled recovery
  sends once, and reminders are eligible only after `reminderMinutes`.
- SMTP failures are isolated from polling, persisted as a redacted delivery
  status, and visible through `bms.email.status`.

### 4. Validation & Error Matrix

| Condition | Required result |
| --- | --- |
| Missing/invalid admin token | Reject without reading, saving, testing, or returning status |
| Password omitted on save | Preserve existing secret and return only its presence |
| Header/control character in SMTP field | Reject before connecting to SMTP |
| Authentication with plain SMTP or no password | Reject before connecting |
| Unsupported event category | Reject before saving policy |
| SMTP transport failure | Record redacted failure; BMS calculation continues |
| Edge restart during active event | Restore state and do not resend before the reminder interval |

### 5. Good/Base/Bad Cases

- Good: configure a Mailpit relay on a trusted development LAN, send the test
  message, and inspect it in Mailpit without creating a mailbox.
- Base: email alerts are disabled; no automatic delivery is attempted.
- Bad: expose the saved password in a JSON response, logs, or UI state.

### 6. Tests Required

- Assert administrator, non-administrator, and invalid-session behavior for all
  email RPCs.
- Assert save/get masking, invalid SMTP/header input rejection, and safe status
  output.
- Assert persisted active event state survives a service restart, recovery and
  reminder rules deduplicate delivery, and SMTP failure does not affect snapshot
  calculation.
- Run focused platform email tests plus the platform bundle compile/test suite.

### 7. Wrong vs Correct

#### Wrong

```java
response.addProperty("password", settings.password());
```

#### Correct

```java
response.addProperty("passwordConfigured", settings.passwordConfigured());
```

The browser can replace or retain a secret, but never receives it after save.

## Fresh Appliance, Network, Site, and Privilege Contract

### 1. Scope / Trigger

This contract applies to first installation or upgrade of the BMS appliance,
including serial bridge seeds, host networking, persisted site name, Wi-Fi, and
reboot operations.

### 2. Signatures

- Fresh seed: `deploy/config-seed/` copied only into an empty
  `/etc/maxiems/config`.
- Fresh entry point: `deploy/install.sh` provisions only a machine without an
  existing MaxiEMS installation. It refuses a target with `/opt/maxiems/current`
  or an existing MaxiEMS ConfigAdmin directory.
- Upgrade entry point: `deploy/upgrade.sh` requires an existing installation,
  invokes `deploy/run-migrations.sh`, then `deploy/lib/deploy-release.sh upgrade`
  and `verify.sh`. It must never invoke or source `install.sh`.
- Network RPC: `bms.tools.network.list` and `bms.tools.network.update`.
- Site RPC: `bms.site.get({ token })` and
  `bms.site.set({ token, siteName })`.
- Privileged commands are limited to the three `/usr/local/sbin/maxiems-*`
  helpers and `/usr/bin/systemctl reboot --no-block`.

### 3. Contracts

- A fresh seed contains exactly `modbus0=/dev/ttyS1`,
   `modbus1=/dev/ttyS7`, `modbus2=/dev/ttyS9`, `wan0=eth1`, and `wan1=eth0`.
   It contains no TA, TC, string calculator, or per-site BMS configuration.
- `install.sh` creates the environment file and performs first-install-only
  seeding; it refuses existing installations. `upgrade.sh` stops Edge and runs
  every packaged idempotent `NNN-description.sh` migration in fixed-width lexical
  order before calling the neutral shared deployment library. Both entry points
  may use that library for release assets, helpers, UI, Nginx, and Sway assets,
  but neither may invoke or source the other. Migrations may update only their
   declared legacy contract and must preserve unrelated runtime configuration. No
   completion marker is used, so restored backups are safely migrated again.
- Appliance bootstrap supports local PostgreSQL only. If `psql` or the
  `postgres` system account is unavailable, deployment installs `postgresql`,
  enables/starts its service, and creates missing role/database objects using
  `MAXIEMS_DATABASE_*`. Defaults are PostgreSQL role/database `maxiems` and
  password `admin`; an existing role password or database is never replaced.
- The deployer creates only absent ConfigAdmin records for BMS PostgreSQL,
  platform authentication, and WebSocket `ctrlApiWebsocket0` on port `8085`.
  Creation is atomic with `root:openems` ownership and `0660` mode; existing
  files and symlinks, including dangling symlinks, are retained unchanged.
  Defaults are UI bootstrap credentials `admin` / `admin`, distinct from the
  PostgreSQL role. `BmsDatabaseImpl` owns idempotent BMS schema/feature-table
  creation; deployment must wait for required tables before reporting success.
- Deployment phases and failures are mirrored to the terminal and
  root-owned `0600` `/var/log/maxiems/deploy.log`. A failed Edge start exits
  non-zero and appends only bounded, password-redacted service journal output.
- Network updates resolve logical IDs only through the configured interface
  allow-list. Physical presence (`available`) is independent of carrier/profile
  activation (`connected`): a present disconnected interface remains editable.
  An unavailable port reports its own error without hiding other ports. Updates
  require `PLATFORM_ADMIN`.
- NetworkManager profiles owned by MaxiEMS are named exactly `bms-<interface>`.
  Reads and updates resolve that profile by UUID, reject duplicate managed names,
  and reject a managed profile whose type or bound interface does not match.
  Saving a present port without a managed profile creates the deterministic
  Ethernet profile before applying DHCP or static settings.
- `bms.site_setting` key `siteName` is authoritative. Reads require a valid
  platform session and default to `My Monitoring Site`; writes require
  `PLATFORM_ADMIN`, trim input, reject blank values, and limit names to 120
  characters.
- Wi-Fi passwords travel only over helper stdin, terminated by EOF. They never
  appear in process arguments or logs. Sudoers is validated before installation
  and installed as `root:root` mode `0440`.

### 4. Validation & Error Matrix

| Condition | Required result |
| --- | --- |
| Config directory contains any existing entry | Preserve it and skip all seeds |
| Migration is a symlink, malformed, or duplicates an order prefix | Abort before any migration executes |
| A migration fails | Abort before shared release deployment and leave Edge stopped for recovery |
| Fresh seed contains BMS/Controller configuration | Reject release verification |
| PostgreSQL package/account unavailable | Install PostgreSQL, enable/start the service, then initialize missing objects |
| Existing database role/database | Retain it; do not reset its password or contents |
| Existing or symlinked required ConfigAdmin path | Retain it; do not replace the link target |
| Edge process active but required BMS tables missing | Fail bootstrap after the bounded schema-readiness wait |
| Package, PostgreSQL, configuration, or Edge-start phase fails | Exit non-zero and report the retained deployment log |
| Requested network ID is not `wan0` or `wan1` | Reject before invoking the helper |
| One configured interface is unavailable | Return that port with an error; keep the other port visible |
| Interface exists but has no carrier | Return `available=true`, `connected=false`, status `Disconnected`; allow save |
| No `bms-<interface>` profile exists | Report the port and create the managed profile on save |
| Multiple managed names or wrong profile binding/type | Reject without modifying or activating a profile |
| Site name is blank, non-string, or over 120 characters | Reject without updating PostgreSQL |
| Non-admin attempts site/network update | Reject with administrator permission error |
| Wi-Fi password has no trailing newline | Preserve the exact password received before EOF |
| Reboot is requested | Permit only `/usr/bin/systemctl reboot --no-block` |

### 5. Good/Base/Bad Cases

- Good: a fresh target installs PostgreSQL, starts Edge after BMS schema
   readiness, and permits first login as `admin` / `admin`.
- Good: both WAN cards are returned when `eth1` has carrier and `eth0` does not;
  `eth0` remains enabled for editing and saving creates or updates `bms-eth0`.
- Base: an upgrade refreshes JAR, UI, helpers, and sudoers while preserving all
  runtime strings; explicit versioned migrations safely transform known legacy
  serial/network contracts.
- Bad: overwrite an existing database password or ConfigAdmin symlink, report a
  running Edge process before its BMS schema is ready, accept arbitrary interface
  names, or grant generic `systemctl` sudo.

### 6. Tests Required

- Verify release seeds have exact bridge/interface mappings and no `BMS` or
   `Controller` tree; simulate empty and non-empty ConfigAdmin installation.
- Assert bootstrap package/role/database commands, credential split
  (`maxiems`/`admin` PostgreSQL and `admin`/`admin` UI), atomic missing-record
  creation, existing/symlink preservation, secret-redacted logs, and bounded
  BMS schema readiness failure.
- Test site default, normalized write, updater UUID, validation, authentication,
  and admin authorization; compile and resolve the platform bundle.
- Test both network ports, per-port unavailable state, unknown-ID rejection, and
  admin-only update. Mock `nmcli` to assert connected, disconnected, absent,
  no-profile, duplicate-profile, wrong-interface, and wrong-type behavior; assert
  profile mutation and activation use the resolved UUID.
- Run password boundary tests for empty, normal, EOF-only, newline, and unusual
  SSID values. Run `visudo -cf` and assert every emitted command is allowed while
  generic `systemctl` remains denied.
- Test the generic migration runner for fixed-width order, duplicate rejection,
  syntax validation, empty directories, first-failure abort, and guarded test
  path injection. Run every migration twice against fixtures to prove idempotence.

### 7. Wrong vs Correct

#### Wrong

```bash
openems ALL=(root) NOPASSWD: /usr/bin/systemctl *
nmcli device wifi connect "$ssid" password "$password"
```

#### Correct

```bash
openems ALL=(root) NOPASSWD: /usr/bin/systemctl reboot --no-block
printf '%s' "$password" | /usr/local/sbin/maxiems-wifi connect "$ssid" "$bssid"
```

Keep secrets on stdin and privilege only the exact operation the API emits.

For appliance bootstrap, do not treat a running JVM as a successful application
startup:

```bash
# Wrong: BmsDatabaseImpl can handle a migration failure without stopping Edge.
systemctl restart maxiems-edge.service

# Correct: require the schema/table readiness check before reporting success.
systemctl restart maxiems-edge.service
verify_edge_schema
```

For NetworkManager state, the corresponding availability pattern is:

```java
// Wrong: no carrier hides a physically present and configurable port.
available = isConnectedState(deviceState);

// Correct: sysfs presence controls availability; nmcli state controls carrier.
available = Files.isDirectory(Path.of("/sys/class/net", interfaceName));
connected = isConnectedState(deviceState);
```
