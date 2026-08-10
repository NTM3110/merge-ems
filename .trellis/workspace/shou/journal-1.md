# Journal - shou (Part 1)

> AI development session journal
> Started: 2026-07-28

---

## 2026-08-04 Local Development Runtime

- PostgreSQL is reachable at `localhost:5432`; the configured `postgres` user
  connects to the `maxiems` database successfully.
- Svelte development server is running on `http://localhost:5173/` and the LAN
  address `http://192.168.4.66:5173/`. Its log is
  `/tmp/opencode/maxicom-bms-vite.log`.
- OpenEMS Edge is running from `maxiems/build/openems-edge.jar` with
  `-Dfelix.cm.dir=/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/config`.
  Its WebSocket service listens on `ws://localhost:8085`; its log is
  `/tmp/opencode/maxiems-edge.log`.
- Edge connected to PostgreSQL and initialized the BMS feature schema, including
  `bms.email_alert_event`.
- The local calculator `ctrlBmsHuasuCalc-str1` is faulting with
  `Cannot invoke "java.lang.Double.doubleValue()"` because local TA/TC live
  measurement data is unavailable or invalid. WebSocket authentication and the
  Email Alerts configuration/test-email API remain available.
