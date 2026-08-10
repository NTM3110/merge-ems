# Investigation findings

## Repository and diff

- Single workspace: `maxiems/` (OpenEMS Edge), `maximuc/projects/` (legacy reference), and `maxicom-bms-svelte/` (SvelteKit UI).
- Branch `master`; only recent commit is `0b75c0cb bms: implement current MaxiEMS codebase`, already pushed to `origin` (`https://github.com/NTM3110/merge-ems.git`). `maxiems` is a normal tree, not a submodule.
- At handoff, `git status --short` reports 1106 uncommitted files, all generated `maxiems/data/rrd4j/rrd4j0/...` binary/runtime changes. `git diff --stat` reports 1101 binary files, 0 textual insertions/deletions. These must not be reset or folded into source work.

## Relevant source paths

- `maxiems/io.openems.edge.controller.tools/.../ControllerBmsHuasuTcBulkCreatorImpl.java`: scheduled TA/TC calculation and snapshots.
- `maxiems/io.openems.edge.bms.core/...`: auth, serial, string lifecycle, maintenance service, readers.
- `maxiems/io.openems.edge.bms.api/...`: authenticated BMS WebSocket/JSON-RPC endpoints, including maintenance.
- `maxiems/io.openems.edge.bms.platform/...`: PostgreSQL schema, auth sessions/roles, strings, discharge persistence.
- `maxiems/io.openems.edge.bms.huasu.ta`, `.tc`, `.demo`: Modbus components and simulator.
- `maxicom-bms-svelte/src/routes/(app)/setting/...`: strings, discharge calibration, maintenance, network, serial, and system UI; `src/lib/services/openems-rpc.ts` is the RPC client.
- `maxiems/scripts/netcfg.sh`, `maxiems/scripts/maxiems-wifi`, `maxiems/scripts/maxiems-gpio`: privileged host helpers.

## Tests and observed results

- `cd maxicom-bms-svelte && npm run build`: PASS (production build; warnings only).
- `npm run check`: FAIL (22 errors/48 warnings in the latest recorded run, mainly pre-existing layout/serial typing; maintenance paths had no blocking type error).
- Earlier `cd maxiems && ./gradlew buildEdge`: PASS, producing `maxiems/build/openems-edge.jar`.
- `./gradlew compileJava --no-daemon`: blocked by read-only Gradle lock; a writable `GRADLE_USER_HOME` retry then failed because the environment could not determine a usable wildcard IP. `testEdge` was not run.

## Legacy reference findings

MaxiMUC uses direct REST maintenance operations, `nmcli` for network/Wi-Fi, fixed GPIO mappings, and a fixed TC unit/register sequence. TA IR activation writes `0xF0F0` to register `0x000C` after checking TA register `0x0004`, polls for completion, waits between modules, and retries. The OpenEMS implementation should preserve this behavior while serializing access with the running bridge.

## Known bugs and risks

- Normal String 1 polling is healthy through `/dev/ttyS1`; `string-detail.png` shows all 110 cells populated. The IR maintenance failure was caused by requesting four FC3 registers from `0x0001`, while the TA component supports the three-register request `0x0001..0x0003`. The maintenance request now uses `read(id, 1, 3)[2]`.

- Java compile/OSGi exports after maintenance edits are unverified.
- `maxiems-gpio` is currently a placeholder for live status and save behavior.
- System UI still has legacy `/rest/csv_export` and `/rest/reset` paths; migrate them.
- Session invalidation and PostgreSQL timestamp handling have previously caused UI loading/auth failures; re-test after rebuild.
- Generated RRD files and an 84 MB legacy log were included in the initial root commit; avoid adding more generated output.
