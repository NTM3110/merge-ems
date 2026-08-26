# MaxiEMS local development environment

This starts the two applications needed for the current BMS work:

- OpenEMS Edge from `maxiems`, configured from `maxiems/config`, on WebSocket port `8085`.
- The existing Svelte BMS application from `maxicom-bms-svelte`, on port `5173`.

From the workspace root (`E:\ATEnergy\MaxiEMS\MergeOpenems`), run:

```powershell
.\dev\start.ps1
```

Open <http://127.0.0.1:5173/login>.

The Svelte WebSocket client defaults to `ws://<browser-host>:8085`, so no frontend environment variable is needed for this local setup.

The launcher rebuilds OpenEMS Edge before starting it, so Java/controller-tools changes are included in the running process. This is required for normal backend development.

## Skip the OpenEMS build

If no Java source or dependency changed and you intentionally want to reuse the already-built executable:

```powershell
.\dev\start.ps1 -SkipBackendBuild
```

The first run, or a missing `node_modules` folder, can install the frontend packages:

```powershell
.\dev\start.ps1 -InstallFrontendDependencies
```

## Stop and diagnose

```powershell
.\dev\status.ps1
.\dev\stop.ps1
```

On Linux, if an OpenEMS Edge instance was started from another terminal and is
not tracked in `dev/.runtime/`, stop every Edge process belonging to this
workspace with:

```bash
./dev/kill-openems.sh
```

The script only targets `java -jar ./build/openems-edge.jar` processes whose
working directory is this repository's `maxiems/` folder. It sends `TERM`, waits
five seconds, then force-stops only any remaining matching processes.

Runtime PID files and stdout/stderr logs are stored in `dev/.runtime/`. They are local-only and can be deleted after both services stop.
