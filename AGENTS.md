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
