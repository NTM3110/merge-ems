# Repository Guidelines

## Project Structure & Module Organization

This workspace combines OpenEMS (`maxiems/`), OpenMUC (`maximuc/projects/`), and the SvelteKit BMS UI (`maxicom-bms-svelte/`). Java/OSGi bundle sources live under each OpenEMS module's `src/`; frontend routes and shared code are in `src/routes/` and `src/lib/`. Do not edit generated `build/` or `dist/` output.

## BMS Architecture in MaxiEMS

Treat these OpenEMS bundles as one feature flow:

- `io.openems.edge.bms.huasu.ta` and `.tc` are Modbus components for Huasu cell (TA) and string (TC) measurements; `.demo` provides a simulator.
- `io.openems.edge.bms.core` owns authentication, serial data, string models/lifecycle, and calculated-data readers. It creates TA/TC components; controllers must not.
- `io.openems.edge.controller.tools` contains `calculation/huasu/ControllerBmsHuasuTcBulkCreatorImpl`, the scheduled controller that reads TA/TC channels, calculates per-cell SoC/SoH, and publishes an atomic `BmsStringSnapshot`. Keep calculations here and JSON APIs read-only.
- `io.openems.edge.bms.api` is the authenticated BMS JSON/WebSocket API. `.platform` adds PostgreSQL persistence, roles, and string APIs.

BMS configuration is under `maxiems/config/BMS/`; the calculator instance is in `config/Controller/BmsHuasuTc/BulkCreator/`. Preserve IDs such as `bmsHuasuTa-str<id>-cell<n>`, `bmsHuasuTc-str<id>`, and `ctrlBmsHuasuCalc-<id>`: readers and controllers resolve components by name.

## Build, Test, and Development Commands

Run commands from the named project directory:

- `cd maxicom-bms-svelte && npm ci && npm run dev` starts the UI (normally port 5173).
- `cd maxicom-bms-svelte && npm run check && npm run build` type-checks and creates `dist/`.
- `cd maxiems && ./gradlew buildEdge` builds the OpenEMS Edge executable; `./gradlew testEdge` runs its JUnit suite.
- `cd maximuc && ./gradlew test` runs OpenMUC's JUnit 5 tests.
- On Windows, `./dev/start.ps1` starts the integrated Edge and Svelte environment.

## Coding Style & Naming Conventions

Follow the surrounding style. Java uses tabs and `maxiems/cnf/checkstyle.xml`; preserve package-oriented bundle names and PascalCase classes. Svelte/TypeScript uses four spaces, PascalCase components (e.g. `ScheduleDialog.svelte`), kebab-case route folders, and lowercase services such as `battery-string.ts`. Keep API and configuration changes aligned.

## Testing Guidelines

Add JUnit 5 tests under the affected module's `src/test/java` and name them `*Test`. For calculation changes, cover missing/invalid channel data and snapshot status. For UI changes, run `npm run check` and `npm run build`, then verify affected routes and API behavior.

## Commit & Pull Request Guidelines

The current Git repository has no commits, so no convention is available. Use concise imperative subjects, e.g. `bms: validate serial port input`. Pull requests should explain the change, list validation, link issues, and include UI screenshots. Never commit credentials, logs, or generated artifacts.

## Active Task Handoff: Monthly Inspection Event Lifecycle

### Resume Context

- Active task: `.trellis/tasks/08-14-monthly-inspection-event-lifecycle`.
- Task state: `in_progress`; no commit has been created for this task.
- Resume with the Trellis workflow and read task context in this order:
  `implement.jsonl`/`check.jsonl`, `prd.md`, `design.md`, then `implement.md`.
- The expected remaining flow is manual UI validation, then
  `trellis-check` if code changes, `trellis-update-spec` if new contracts are
  learned, commit only when requested, and `trellis-finish-work`.
- All task documentation and newly added project documentation should be in
  Vietnamese. Keep technical identifiers, enum values, API names, and commands
  unchanged.

### Objective And Contract

- Implement create/start/readback for Calibration Event type
  `MONTHLY_INSPECTION` and a stage-based form in the separate
  `maxicom-frontend/` Git repository.
- Create persists one independent event as `DRAFT`, with
  `currentStageId = null`, no stages, and an initial `eventVersion`.
- Start requires `expectedEventVersion`, locks the event row, and atomically
  creates `PREREQUISITES -> MONTHLY_INSPECTION -> COMPLETION`, activates only
  `PREREQUISITES`, updates the event to `ACTIVE`, appends `START_EVENT`, and
  increments `eventVersion` exactly once.
- Legacy Monthly drafts are accepted only when they already contain exactly the
  three expected stages in order and all are `NOT_STARTED`; malformed shapes
  are rejected and rolled back.
- The frontend treats backend detail as authoritative. It must not maintain a
  local stage lifecycle or optimistically advance a stage.
- Scope excludes checklist, evidence, reports, stage actions, HTTP session
  abstractions, and lifecycle changes for other event types.

### Implemented Areas

- Backend lifecycle and transaction logic:
  `maxiems/io.openems.edge.bms.platform/src/io/openems/edge/bms/platform/calibration/CalibrationEventStore.java`.
- Backend service and authenticated JSON-RPC:
  `CalibrationEventService.java` and `CalibrationJsonApi.java` in the same
  package. Authentication occurs before command-field parsing.
- Backend/API tests:
  `maxiems/io.openems.edge.bms.platform/test/io/openems/edge/bms/platform/calibration/CalibrationJsonApiTest.java`.
- PostgreSQL transaction/concurrency fixture:
  `maxiems/io.openems.edge.bms.platform/test/io/openems/edge/bms/platform/persistence/CalibrationSchemaPostgresTest.java`.
- Frontend typed RPC client:
  `maxicom-frontend/src/lib/services/bms-api.ts`.
- Frontend stage-based form:
  `maxicom-frontend/src/lib/features/bms/DischargeCalibrationPage.svelte`.
- Frontend navigation label:
  `maxicom-frontend/src/lib/navigation.ts`.
- Executable contracts:
  `.trellis/spec/backend/bms-calibration-events.md` and
  `.trellis/spec/frontend/calibration-event-workflow.md`.

### Validation Completed

- Focused backend API tests passed.
- Platform module check and Platform bundle JAR passed.
- `maxicom-frontend`: `npm run check` passed with zero errors; 70 existing CSS
  warnings are outside this task. `npm run build` passed.
- `git diff --check` passed for the task-related frontend and documentation
  changes.
- All 9 `CalibrationSchemaPostgresTest` cases passed against an isolated local
  PostgreSQL database, including create/readback, ordered stage creation,
  stale version, double-start, rollback, legacy validation, and two-connection
  concurrent start. The temporary database was deleted after the run.
- Final independent `trellis-check` found no task-related defect and changed no
  files.
- Full `testEdge` has unrelated existing failures in
  `DlmsTest.manualCommunicationTest` and `EdmiClientTest` due to an old
  `MeterClient.login()` signature. Do not attribute these failures to this task.

### PostgreSQL Safety

- `CalibrationSchemaPostgresTest` setup executes `DROP SCHEMA bms CASCADE`.
  Never point `BMS_TEST_POSTGRES_URL` at the operational `maxiems` database or
  its `bms` schema.
- If a rerun is necessary, create a disposable database, register cleanup before
  invoking Gradle, set `BMS_TEST_POSTGRES_URL`, `BMS_TEST_POSTGRES_USER`, and
  `BMS_TEST_POSTGRES_PASSWORD`, and delete the database even when the test fails.
- Do not write PostgreSQL credentials into source, task documents, logs, or this
  file. The latest isolated test run confirmed that no temporary database was
  left behind and did not modify `maxiems`.

### Remaining Gate

- Manually verify create, start, reload, stale-version handling, double-click
  suppression, no-session/no-string behavior, and responsive layout at 320,
  375, 768, and 1280 px.
- Do not mark the manual gate complete without actual browser evidence. It is
  the only known task gate still open in `implement.md`.
- After that gate passes, update
  `.trellis/tasks/08-14-monthly-inspection-event-lifecycle/implement.md`, run a
  final task-related diff check, and proceed to the commit/finish phase only with
  user approval.

### Worktree Boundaries

- The root repository is heavily dirty with unrelated runtime RRD/configuration,
  authentication, calculation, archive, and generated changes. Do not revert,
  stage, edit, or commit unrelated files.
- `maxicom-frontend/` is a separate Git repository even though it appears
  untracked from the parent repository. Inspect and commit its three task files
  from inside that repository if the user requests a commit.
- Do not edit generated `build/`, `dist/`, test reports, RRD data, or runtime
  ConfigAdmin files as part of this task.
