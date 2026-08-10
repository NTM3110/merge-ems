# Research: VRLA Lifecycle Guide Gap Analysis

- **Query**: Read the complete Vietnamese VRLA lifecycle-management guide and compare every actionable requirement with the current MaxiEMS/OpenEMS implementation, configuration, UI, APIs, calculation, maintenance, persistence, reporting, alarms, schedules, readiness, Modbus, and deployment behavior.
- **Scope**: mixed (authorized external DOCX plus repository-wide internal comparison)
- **Date**: 2026-08-07

## Executive Finding

MaxiEMS already implements the live Huasu measurement path, per-cell voltage/temperature/internal-resistance acquisition, string aggregates, SoC/SoH estimates, stale/missing-data handling, string configuration, readiness diagnostics, four configurable cell alarms, email delivery, read-only BMS Modbus/TCP, TC/IR maintenance, and a PostgreSQL-backed discharge-event prototype. It does **not yet implement the guide as a complete lifecycle-management system**. The largest gaps are: (1) a current-direction conflict in discharge calibration, (2) no safety/commissioning interlocks or guided procedure, (3) asset data saved only in one browser despite server tables, (4) no periodic inspection/maintenance scheduler, (5) incomplete baseline/discharge evidence and temperature-corrected capacity formula, (6) no live measurement historian despite empty schema tables, and (7) most guide alarms/metrics are absent or use different threshold semantics.

The guide is not a command-and-control specification. Physical isolation, MCB operation, charging, load-bank connection, torqueing, hot replacement, and environmental work should remain qualified-personnel commissioning/runbook procedures unless purpose-built, fail-safe control hardware and an approved safety design are added.

## Document Inventory and Coverage Proof

### Source and extraction

- Source: `/home/shou/Documents/ATEnergy/BMS/docs/QT quan ly vong doi accu VRLA-ver_2.docx` (Microsoft Word 2007+, 3,382,759 bytes).
- The complete ZIP package was inventoried and all 45 package entries extracted. Reviewed sources included `word/document.xml` (1,305,132 bytes), `word/styles.xml`, `word/numbering.xml`, all three footer XML files, both footer relationship files, `word/footnotes.xml`, `word/endnotes.xml`, document relationships, and all media objects.
- LibreOffice 24.2 rendered the document to a 25-page A4 PDF; `pdftotext -layout` and direct WordprocessingML/Office Math parsing were cross-checked. Direct XML traversal found **318 body paragraphs and 8 tables**. This caught equations that PDF text extraction omitted.
- There are no header parts. `footer1.xml` and `footer2.xml` contain no text. `footer3.xml` contains the dynamic page label `Trang PAGE / NUMPAGES`, rendered as `Trang n/25`. Footer 2 and footer 3 reference the same contact banner. Footnotes and endnotes contain only Word separator infrastructure; **no authored notes** were found.

### Heading/section inventory (complete)

1. **Mục đích, phạm vi và đối tượng áp dụng** — purpose, scope, applicability.
2. **Tài liệu viện dẫn** — IEEE 485-2020, IEEE 1187-2013, IEEE 1188-2025, IEEE 1491-2012, IEEE 1657-2018, IEC 62485-3:2014, and manufacturer documents.
3. **Thuật ngữ, ký hiệu và viết tắt** — VRLA, voltage variants, current sign, midpoint, capacity, SOC, SOH, DOD, internal resistance, ripple.
4. **Quy định an toàn** — hazards, qualification, PPE, fire/first aid, grounding, ventilation, valve prohibition.
5. **Yêu cầu thiết kế và lựa chọn dung lượng**
   - 5.1 **Phụ tải thường xuyên**
   - 5.2 **Phụ tải khẩn cấp**
   - 5.3 **Lựa chọn dung lượng ắc quy**
   - 5.4 **Lựa chọn thông số vận hành**
6. **Hồ sơ tài sản** — asset identity, specifications, manufacture, installation, charging parameters, testing, SOH evaluation.
7. **Lắp đặt** — receiving, rack placement, series connection, sensor leads, torque, post-install checks.
8. **Nạp lần đầu và xác định các baseline** — initial charge/discharge/recharge and baseline measurements.
9. **Vận hành** — float operation and abnormal float-current/temperature/leakage checks.
10. **Kiểm tra định kỳ** — monthly, six-month, annual, and 12–18-month work.
11. **Thử nghiệm xả và xác định dung lượng** — DOD, cutoff, sampling, temperature-corrected SOH, recharge.
12. **Xử lý bất thường** — overhaul and symptom/cause/action table.
13. **Thay thế ắc quy** — immediate-removal criteria, hot replacement/bypass-resistor sequence, records.
14. **BMS và quản lý vòng đời ắc quy** — required BMS capabilities, lifecycle workflows, monitored values, alarms, outputs.

The title page and table of contents were also reviewed. The contents page lists the same 14 numbered sections and four §5 subsections; no body section is absent from the inventory above.

### Table inventory (8/8)

| Table | Source | Rows | Content summary |
|---|---|---:|---|
| 1 | §5.1 | 5 | Five HV-bay loads: BCU 18 W, relay 18 W, functional circuits 10 W; total 230 W. |
| 2 | §5.1 | 4 | Up to 20 MV bays: relay+BCU 18 W, functional circuits 5 W; total 460 W. |
| 3 | §5.1 | 7 | Computers/network/camera loads; total 2,000 W. |
| 4 | §5.4 | 11 | Vision CL-200 versus K&V MSB-200: 2 V, 200 Ah, resistance, float/boost ranges, temperature coefficients, maximum charge currents. |
| 5 | §5.4 | 7 | Temperature versus per-cell and 106-cell Vfloat/Vboost at 10, 25, 30, 35, 40 °C. |
| 6 | §11 | 10 | Capacity temperature factor `K_C`: 5–45 °C (e.g. 1.289 at 5 °C, 1.000 at 25 °C, 0.956 at 30 °C, 0.874 at 45 °C). |
| 7 | §12 | 7 | Abnormal symptom, cause, action: no discharge, overheating, poor retention, charge voltage not rising. |
| 8 | §14 | 31 | 16 required monitored signals and 12 alarm signals/thresholds. Every row is represented in the requirement matrix below. |

### Embedded images/diagrams (complete)

- The DOCX contains **22 media objects**, representing **17 unique binary images** after hashing. There are **20 body image placements representing 16 unique body visuals**, one repeated footer/contact banner (`image8.png`), and one unused duplicate cover image (`image19.jpg`, identical to two used cover images).
- Decorative/identity visuals: AT-Energy logo, cover shapes, two illustrative battery product photos, an installed battery-rack photo, and a substation/renewables cover photo. These add context but no operating parameters.
- Operational visuals (**10 unique diagrams/charts**):
  1. Charging-voltage versus ambient-temperature chart: cycle and standby voltage bands decrease with temperature.
  2. Float-life versus temperature chart: life falls strongly as temperature rises at 2.30 V/cell.
  3. Multi-row vertical battery rack arrangement.
  4–7. Four terminal/sense-lead drawings showing washer/bolt order, single/double sense tabs, inter-cell strap placement, quick-connect lead, and manufacturer-specified torque.
  8. Dual 220 VDC system one-line diagram with two chargers, two 200 Ah battery banks, BMS blocks, fuse boxes, bus coupler, and distribution loads.
  9. 25 °C discharge characteristic (voltage versus time for 20 A through 380 A).
  10. Cycle life versus DOD (100%, 50%, and 30% depth-of-discharge curves).
- The repeated footer contact banner gives Hanoi/Da Nang addresses, website, email, telephone, and fax; it has no lifecycle requirement.

### Unreadable or ambiguous source content

- The Office Math SOH equation is invisible in the LibreOffice-rendered PDF, but intact in XML. It is: **`SOH = (Σᵢⁿ I·t / C₀) · K_C · 100%`**, where `t` is actual discharge time (h), `I` actual discharge current (A), `C₀` initial capacity, and `K_C` the temperature capacity factor.
- §8 says “Xác định lượng ắc quy ban đầu”; context strongly indicates initial **capacity** (`dung lượng`) but the word `dung` is omitted.
- §10 says float current must be below 200 mA and “không quá 30% dòng điện nạp bù của lần đo trước.” Literally this can mean no more than 30% *of* the previous reading; operationally it may intend “not increase by more than 30%.” Clarification is required before encoding an alarm.
- §11 says DOD may be 35–65% depending on condition, then says a new healthy battery “có thể xả đến 35%.” This appears counterintuitive and may mean a conservative 35% routine test, but the text should be confirmed.
- §11 says `Vcut-off > 1.75 V`/`> 1.8 V`; it appears to specify a stop floor above the manufacturer cutoff, not a redefinition of the named `Vcut-off` parameter.
- §13’s bypass-resistor hot-replacement sequence is faithfully summarized below, but it is a high-energy physical procedure whose applicability and safety controls cannot be inferred from the document alone.

## Faithful English Summary of the Guide

The guide defines management of sealed lead-acid batteries (**ắc quy axit chì kín khí / VRLA**) in substations from design and storage through installation, commissioning, operation, testing, maintenance, degradation assessment, replacement, and end of life. It uses a representative 220 VDC system with 2 V, 200 Ah cells and usually 106 cells, but also lists 52/53/54 and 104/106/108 as asset-record options.

Design begins with continuous and emergency loads. The worked case totals 2,690 W continuous (`I_tx = 12.7 A` at 212 V), 360 W emergency lighting (`1.7 A`), and 4,000 W simultaneous motor charging (`18.9 A`), producing `I_tt = 14.4 A` and worst-case `I_tt.sc = 33.3 A`. Eight-hour capacity is `C = 8 × 14.4 = 115.2 Ah`; 200 Ah is selected, subject to manufacturer discharge-current capability `I_cp > I_tt.sc`.

Operating voltage must follow manufacturer ranges and temperature. For the worked 106-cell, 30 °C case, `Vfloat = 236 VDC` and detached-load `Vboost = 251 VDC`. Temperature compensation is `V_t = V_25°C + K(t−25)`, approximately −3 mV/°C in Float and −5 mV/°C in Boost. Recommended charge current is `0.1C10` (20 A for 200 Ah), with `0.2C` (40 A) as an upper limit. Boost is for maintenance and OFF in normal operation. Sustained heat shortens life; the room should preferably remain below 25 °C.

The asset dossier (**Hồ sơ tài sản**) records owner, managing unit, site/coordinates/DC voltage/string ID, manufacturer, AGM/GEL technology, nominal voltage/capacity/cell count, lot and manufacture/storage dates, installation date/person, float/boost/current limit, Voc/float voltage/internal resistance/negative-terminal temperature/SOC/SOH tests, alarm thresholds, and expected replacement date.

Installation requires qualified workers, PPE, safe tools, ventilation, no ignition sources, grounding checks, careful lifting, vertical low rack placement, ordered labels, clean terminals, correct series polarity, correct sense/temperature sensor placement, calibrated torque tools, recorded torque and paint marks, covers, and a final polarity/sensor/cover inspection.

New batteries or batteries stored over one year receive a 12–14 h first charge. For the example, isolate load, verify Voc, set 251 V boost and 40 A limit, transition to 236 V float, cool and inspect valves, then discharge at 20 A for 10 h or 40 A for 5 h. Determine SOC every 30 minutes and never go below manufacturer cutoff (typically 1.8 V at 0.1C10 or 1.75 V at 0.2C5). Recharge 4–8 h plus float, and establish baseline internal resistance, float current (<100 mA new/full), midpoint voltage, and AC ripple with and without load before returning to service.

During float operation, expected maintenance current is about 50 mA/100 Ah. Above 300 mA, inspect BMS alarms and cross-check battery/bus voltage; investigate temperature rise >6 °C above ambient, reduce charging voltage/current above 8 °C, investigate a cell >4 °C above string average, and verify leakage ≤0.2 mA (about 1 MΩ at 220 VDC).

Monthly checks record cell/midpoint/string voltage, float current, ambient temperature, ventilation/cooling, connectors/bus cleanliness/corrosion, enclosure condition, and positive/negative-to-ground imbalance. Six-month checks add SOC, ripple, and each cell’s SOH. Annual checks add inter-cell connection resistance and minor maintenance; capacity evaluation is six-monthly and maintenance is stated as 12–18 monthly, with shorter intervals when degradation accelerates.

Discharge testing uses 35–65% DOD according to condition, calculates SOC every 30 minutes, emits notice at each 5% SOC reduction, and records per-cell voltage and current. Stop above the applicable voltage floor. Capacity SOH is temperature-corrected using `SOH = (Σ I·t / C₀) × K_C × 100%`. After testing, disconnect load, boost/float recharge, verify deviation from Vfloat <1% (2.5 V for the example string), then resume float.

Abnormal cells may require charge, current reduction, repeated charge/discharge, or replacement. Immediately isolate/replace cells with cracked/deformed/swollen/leaking cases, bent/corroded terminals, case temperature >20 °C above ambient, Voc <2 V, or SOH <80%. Replacement uses equivalent specifications or the whole string; all measurements and work must be recorded.

The BMS must manage direct and calculated data, measurement intervals and timestamps, configurable high/low/repeat alarms, operator recommendations, storage, trend analysis, and IEC-104/Modbus/MQTT outputs, with local screen or audible/visual alerting. It should support asset data, sensor calibration, first and periodic charge/discharge workflows, baseline reports, charge/discharge cycle and DOD recording, float-state monitoring, degraded/unbalanced-cell detection, safety alarms, and the 16 measurement/12 alarm items in Table 8.

## Current Implementation Map

| Area | Current owner/evidence |
|---|---|
| Runtime string metadata and TA/TC/calculator lifecycle | `maxiems/io.openems.edge.bms.core/.../BmsStringLifecycle.java:25-29,44-83,87-224,357-417` |
| Direct Huasu measurements | TA FC3 V/T/R at registers 1–3: `...bms.huasu.ta/.../BmsHuasuTaImpl.java:102-115`; TC FC3 current/ambient at 3–4: `...bms.huasu.tc/.../BmsHuasuTcImpl.java:100-112` |
| Atomic calculation | `...controller.tools/.../ControllerBmsHuasuTcBulkCreatorImpl.java:186-347,421-459`; SoC voltage/EKF: `SoCEngine.java:32-54,70-104`; resistance SoH: `SoHEngine.java:31-38` |
| Live API and freshness | `...bms.core/.../BmsStringDataReader.java:21-22,29-102`; authenticated JSON-RPC: `...bms.api/.../BmsStringJsonApi.java:27-83,85-110` |
| Readiness | `BmsStringLifecycle.java:51-52,76,99-106`; `.trellis/spec/backend/bms-string-readiness.md:16-29`; UI: `maxicom-bms-svelte/src/routes/(app)/setting/string/[stringId]/+page.svelte:528-542` |
| Alerts | UI threshold evaluation: `maxicom-bms-svelte/src/lib/services/alarm.ts:4-22,41-71`; email: `...bms.platform/.../EmailAlertServiceImpl.java:46-50,65-73,142-180,192-205` |
| Discharge | Schema: `FeatureSchemaMigration.java:60-105`; worker: `DischargeCalibrationService.java:33-57,120-180,188-225,258-265`; UI: `.../discharge-calibration/+page.svelte:24-55,174-223,491-684,844-889` |
| Assets | Server schema only: `FeatureSchemaMigration.java:45-58`; UI browser storage: `.../asset-management/+page.svelte:8-34,122-136` |
| Persistence/history | Empty generic measurement schemas: `FeatureSchemaMigration.java:114-135`; frontend explicitly returns no history: `maxicom-bms-svelte/src/lib/services/openmuc.ts:267-270` |
| Protocol output | Dedicated read-only FC4 BMS Modbus/TCP: `BmsModbusRegisterMapper.java:24-68`; deployed by default: `deploy/lib/deploy-release.sh:322-330,435-439` |
| Appliance deployment | Edge JAR, static UI, PostgreSQL/schema, WebSocket and BMS Modbus; no OpenMUC service in normal appliance path: `deploy/lib/deploy-release.sh:352-369,393-438,457-480` |

## Exhaustive Requirement Matrix

Status meanings: **implemented** = current production path materially satisfies it; **partial** = some data/workflow exists but not the full guide contract; **missing** = no current production implementation found; **conflict** = behavior contradicts the guide or another active contract; **unclear** = source or runtime relationship is not definitive.

For compact matrix citations, the following aliases always mean these exact repository paths:

- `BmsStringModels.java` → `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringModels.java`
- `BmsStringLifecycle.java` → `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringLifecycle.java`
- `BmsStringDataReader.java` → `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/strings/BmsStringDataReader.java`
- `BmsStringSnapshot.java` → `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/calculation/BmsStringSnapshot.java`
- `BmsHuasuTaImpl.java` → `maxiems/io.openems.edge.bms.huasu.ta/src/io/openems/edge/bms/huasu/ta/BmsHuasuTaImpl.java`
- `BmsHuasuTcImpl.java` → `maxiems/io.openems.edge.bms.huasu.tc/src/io/openems/edge/bms/huasu/tc/BmsHuasuTcImpl.java`
- `Controller...java` → `maxiems/io.openems.edge.controller.tools/src/io/openems/edge/controller/tools/calculation/huasu/ControllerBmsHuasuTcBulkCreatorImpl.java`
- `SoCEngine.java`, `SoHEngine.java`, `Helper.java` → files of those names beside `Controller...java`
- `BmsStringJsonApi.java` → `maxiems/io.openems.edge.bms.api/src/io/openems/edge/bms/api/strings/BmsStringJsonApi.java`
- `BmsMaintenanceJsonApi.java` → `maxiems/io.openems.edge.bms.api/src/io/openems/edge/bms/api/maintenance/BmsMaintenanceJsonApi.java`
- `BmsMaintenanceServiceImpl.java` → `maxiems/io.openems.edge.bms.core/src/io/openems/edge/bms/core/maintenance/BmsMaintenanceServiceImpl.java`
- `FeatureSchemaMigration.java` → `maxiems/io.openems.edge.bms.platform/src/io/openems/edge/bms/platform/persistence/FeatureSchemaMigration.java`
- `DischargeCalibrationService.java`, `DischargeJsonApi.java` → files of those names under `maxiems/io.openems.edge.bms.platform/src/io/openems/edge/bms/platform/discharge/`
- `EmailAlertServiceImpl.java` → `maxiems/io.openems.edge.bms.platform/src/io/openems/edge/bms/platform/email/EmailAlertServiceImpl.java`
- `BmsModbusRegisterMapper.java` → `maxiems/io.openems.edge.controller.tools/src/io/openems/edge/controller/tools/bmsmodbus/BmsModbusRegisterMapper.java`
- `StringForm.svelte`, `alarm.ts`, `openmuc.ts`, `schedule.ts` → respectively `maxicom-bms-svelte/src/lib/components/StringForm.svelte` and files under `maxicom-bms-svelte/src/lib/services/`
- `string page` → `maxicom-bms-svelte/src/routes/(app)/setting/string/[stringId]/+page.svelte`
- `dashboard/+page.svelte`, `asset-management/+page.svelte`, `discharge-calibration/+page.svelte` → the corresponding files below `maxicom-bms-svelte/src/routes/(app)/`
- `TC config` → `maxiems/config/BMS/Huasu/TC/43e2601a-9451-46b1-9bfe-9134a9ac45b9.config`
- `deploy-release.sh` → `deploy/lib/deploy-release.sh`

### A. Design, safety, assets, installation, and commissioning

| # | Guide requirement/procedure | Source | Current evidence | Status | Recommended add/change and type |
|---:|---|---|---|---|---|
| 1 | Size batteries from continuous, emergency, and worst simultaneous loads; verify `Icp > Itt.sc`. | §5.1–5.3, Tables 1–3 | Runtime model stores only cell quantity/capacity and voltages (`BmsStringModels.java:11-14`); no load/sizing model was found. | missing | **Commissioning/runbook:** retain IEEE 485 engineering calculation and approval outside runtime. **Software (P3):** optionally attach the approved sizing worksheet/result to asset records; do not auto-select capacity from this example. |
| 2 | Select manufacturer-specific float/boost/current limits and temperature compensation (`Vt=V25+K(t−25)`). | §5.4, Tables 4–5 | String form stores rated capacity, cutoff, float, boost (`StringForm.svelte:140-158`); calculator consumes cutoff/float only (`BmsStringLifecycle.java:366-379`). No charge-current limit, coefficient, reference temperature, or charger control exists. | partial | **Software (P1):** persist charge-current limit and temperature-compensation metadata; show calculated recommended values, not automatic control. **Commissioning:** configure the physical charger per manufacturer/site. |
| 3 | Keep boost OFF in normal operation and use it only for maintenance; worked setting is 236/251 V for 106 cells at 30 °C. | §5.4 | Boost is metadata only (`BmsStringLifecycle.java:402-409`); current site config is 110 cells and 2.30/2.45 V per cell (`maxiems/config/BMS/Huasu/TC/43e...config:6,9-11`). | partial | **Runbook:** verify charger mode during commissioning. Do not impose 106-cell worked values on the current 110-cell site; derive/display site-specific string totals. |
| 4 | Qualified personnel only; PPE, eyewash/water, ABC extinguisher, no smoking/flame, ventilation, clear exits, grounding, do not alter relief valves. | §4 | Maintenance writes raw TC/TA registers after admin authorization (`BmsMaintenanceJsonApi.java:16-18,46`) but has no job permit/PPE/physical isolation acknowledgement. | missing | **P0 commissioning/runbook:** formal battery safety procedure, competency, permit/LOTO, PPE and room checklist. **Software:** only a non-bypassable pre-task acknowledgement/audit aid; it cannot prove physical safety. |
| 5 | Store complete asset identity, specifications, manufacture/storage, installation, charging, tests, SOH thresholds and expected replacement date. | §6 | UI exposes almost all named fields (`asset-management/+page.svelte:8-32,186-367`) but saves one global object in browser `localStorage` (`:34,122-136`). PostgreSQL asset/history tables exist (`FeatureSchemaMigration.java:45-58`) with no repository/API writer found. | partial | **P1 software:** authenticated per-string/per-cell server asset API, PostgreSQL persistence, validation, timestamps and actor; migrate browser data explicitly. |
| 6 | Receiving inspection: packaging, accessory count, external condition; safe lifting; grounding. | §7 opening bullets | No checklist/evidence model found. | missing | **P1 commissioning/runbook:** receiving/inspection form linked to asset and attachments. Physical procedure remains outside control software. |
| 7 | Correct rack orientation/low placement, ordered labels, clean terminals without abrasive/chemical damage, correct series polarity. | §7(1)–(3), rack image | Cell IDs and deterministic TA IDs preserve electronic order (`BmsStringLifecycle.java:58-63,120-126`), but there is no physical inspection record. | partial | **Commissioning/runbook:** installation checklist with cell-to-TA mapping and sign-off. **Software P2:** store mapping/photo evidence. |
| 8 | Correct sensor/sense-lead placement, calibrated torque to manufacturer value, record torque/paint mark/covers, final polarity/sensor/cover inspection. | §7(4)–(6), four terminal diagrams | TA count/Modbus allocation is validated (`BmsStringLifecycle.java:315-343`); no torque, calibration certificate, sensor-position, or final inspection records. | partial | **P0 runbook:** torque/polarity/sensor checks before energization. **P1 software:** per-cell commissioning checklist and evidence fields. |
| 9 | New or >1-year-stored battery: 12–14 h first charge; isolate load; Voc check; example boost 251 V/current 40 A; transition to float; cool/inspect valves. | §8(1)–(3) | No charger/MCB/Voc workflow. Discharge events can be scheduled but do not perform charging (`DischargeCalibrationService.java:39-57`). | missing | **P0 runbook:** qualified manual commissioning with charger/load bank. **Software P1:** guided, auditable states and manual confirmations; do not command MCB/charger without approved control hardware. |
| 10 | Initial 20 A/10 h or 40 A/5 h discharge, SOC every 30 min, stop above manufacturer cutoff, determine initial Ah, then disconnect load. | §8(4) | Discharge events default to 1,800 s samples and integrate Ah (`DischargeCalibrationService.java:148-164,258-265`), but sample average voltage/current/temperature only (`:162-163`), not every cell/SOC; worker does not disconnect load. | partial | **P0 software:** correct sign/direction first; validate fresh complete cells; capture per-cell evidence; alert before cutoff. **Runbook:** operator controls load bank and isolation. |
| 11 | Recharge 4–8 h then float; baseline each cell IR, float current <100 mA, midpoint, and ripple with/without load; return load/float service. | §8(5)–(6) | Baseline discharge/SoC curve exists (`DischargeCalibrationService.java:166-225`); direct TA IR exists (`BmsHuasuTaImpl.java:105-114`). No stored baseline IR set, midpoint, ripple, charger-output, float-current baseline, or recharge workflow. | partial | **P1 software:** baseline report entity with per-cell snapshot, TC current, midpoint/ripple/manual readings and recharge completion. **Runbook:** electrical switching and external instruments. |

### B. Operation, periodic maintenance, discharge, replacement, and audit

| # | Guide requirement/procedure | Source | Current evidence | Status | Recommended add/change and type |
|---:|---|---|---|---|---|
| 12 | Treat charging current as negative and discharge current as positive. | §3 current definitions | TA/TC decoder preserves signed magnitude (`BmsHuasuTcImpl.java:75-98,103-109`). Discharge service hardcodes `magnitude=-current` and treats `current>0` as charging (`DischargeCalibrationService.java:134-146`); UI direction can be changed (`discharge-calibration/+page.svelte:849-854`) but the worker never reads it. | **conflict** | **P0 software/data integrity:** define one device-to-domain sign contract, honor configured direction end-to-end, migrate/test existing event interpretation, and label raw versus domain current. Current guide-positive discharge would never auto-start under the hardcoded worker. |
| 13 | Monitor float current (~50 mA/100 Ah); at >300 mA cross-check BMS/bus voltage and investigate. | §9 | TC current is live (`BmsHuasuTcImpl.java:103-109`) and displayed (`string page:641-667`), but no float-state identification, 50 mA/100 Ah expectation, >300 mA alarm, or bus-voltage independent input exists. | partial | **P1 software:** configurable float-mode/current alarm with independent charger/bus cross-check field. **Runbook:** meter verification and charger inspection. |
| 14 | Alarm >6 °C above ambient; reduce charge at >8 °C; alarm a cell >4 °C above string average. | §9 | Ambient and cell/average/max temperatures exist (`BmsStringSnapshot.java:14-20`; calculator `:439-453`), but alarms are one absolute high-temperature threshold (`alarm.ts:12-14,52-54`). | partial | **P0/P1 software:** add differential temperature alarms (cell-average and cell-ambient) and operator recommendation; physical charge reduction remains runbook/manual. |
| 15 | Verify leakage ≤0.2 mA / insulation about 1 MΩ. | §9 | No leakage/insulation input or checklist found. | missing | **P0 runbook:** periodic insulation measurement with approved instrument. **Software P2:** record result/unit/instrument/time and out-of-limit flag. |
| 16 | Monthly record: cell/midpoint/string voltage, float current, ambient, HVAC, connector/corrosion, case condition, ground imbalance; float current <200 mA and comparison to prior reading. | §10 monthly | Live cell/string voltage/current/ambient exists; no midpoint, prior-reading delta, inspection checklist, HVAC/case/corrosion/ground inputs, or monthly schedule. Generic history is explicitly empty (`openmuc.ts:267-270`). | partial | **P1 software:** recurring inspection work order with measured/manual fields and immutable completion. Clarify the 30% wording before coding. |
| 17 | Six-monthly add string SOC, AC ripple/current, and each-cell SOH; capacity evaluation every six months. | §10 | Live SOC/SOH exists (`Controller...java:291-324`); no recurring scheduler/ripple input. `bms.soh_schedule` is schema-only (`FeatureSchemaMigration.java:107-111`). | partial | **P1 software:** server scheduler/reminders and completed-inspection records; capture ripple/manual instrument results and link discharge test. |
| 18 | Annual inter-cell connection resistance and minor maintenance; maintenance every 12–18 months; shorten interval if degradation accelerates. | §10 | No maintenance plan/work-order implementation found. Legacy frontend schedule calls `/rest/soh-schedule` (`schedule.ts:43,117-182`), but normal appliance deploy starts only Edge/UI and has no matching Edge route (`deploy-release.sh:457-480`). | missing | **P1 software:** Edge/PostgreSQL maintenance scheduler with due/overdue state, adaptive manual rescheduling, and audit. **Runbook:** cleaning, corrosion removal, paint and petroleum jelly work. |
| 19 | DOD test 35–65% by condition; new healthy battery 35%; SOC every 30 min; alert each 5% SOC drop; record per-cell voltage/current. | §11 | 30-minute default and Ah integration exist (`DischargeCalibrationService.java:148-164,258-265`); no DOD target/limit, 5% notices, per-cell samples, or per-event SOC series. | partial | **P0/P1 software:** approved DOD target, per-cell snapshots and 5%-SOC milestones; stop/abort recommendation before voltage floor. Confirm the guide’s 35% sentence. |
| 20 | Stop above 1.75 V for 5–8 h and above 1.8 V for >8 h/manufacturer limit. | §11 | Event completes when minimum cell voltage is `<=` configured cutoff (`DischargeCalibrationService.java:164`); there is no duration-dependent floor or pre-alarm and no physical trip. | partial | **P0 software:** separate test stop floor from nominal cutoff and alarm before crossing. **Runbook/control:** operator/load-bank stop unless certified trip output exists. |
| 21 | Compute capacity SOH as `(ΣI·t/C0)·Kc·100%` using Table 6 temperature factor. | §11 equation and Table 6 | Worker computes `used/reference*100` (`DischargeCalibrationService.java:166-175`) and samples average temperature, but never applies `Kc`. Routine live SOH instead uses exponential resistance decay (`SoHEngine.java:31-38`). | **conflict** | **P0 data integrity:** distinguish resistance-estimated SOH from discharge-capacity SOH; implement documented Kc interpolation/table provenance for discharge results; preserve raw Ah and temperature evidence. |
| 22 | After discharge, boost then float to full; verify string deviation from Vfloat <1% (2.5 V example); resume float. | §11 ending | Event ends at cutoff and stores success (`DischargeCalibrationService.java:164-180`); no recharge/recovery state or Vfloat verification. | missing | **P1 software:** post-test `RECHARGE_PENDING/VERIFIED/RETURNED_TO_SERVICE` workflow and evidence. **Runbook:** actual switching/charging. |
| 23 | Abnormal-condition actions: recharge exhausted cells; replace failed cells; reduce excessive charge current; initial-charge process or replace at SOH<80; repeated cycling for sulfation. | §12 Table 7 | UI provides values/alarms, not diagnosis/action guidance. Dashboard flags SOH<80 (`dashboard/+page.svelte:209-220`), but no case/action record exists. | partial | **P1 software:** display guide/manufacturer action text as advisory and create maintenance case. Repeated cycling must require engineering approval; do not auto-command it. |
| 24 | Immediately isolate/replace for damaged/leaking case, bad terminals, case >ambient by 20 °C, Voc<2 V, or SOH<80%. | §13 | SOH<80 visual flag exists (`dashboard/+page.svelte:209-220`); no Voc mode, case/terminal inspection, >20 °C differential replacement alarm, isolation state, or replacement workflow. | partial | **P0 software/runbook:** safety-critical replacement case with manual inspection fields, differential alarm, acknowledgement and out-of-service state. Physical isolation/replacement remains qualified work. |
| 25 | Equivalent cell or whole-string replacement; hot replacement/bypass resistor sequence (`R<0.112 Ω`, `P≥44.8 W` in example); retest multi-cell replacement before service. | §13 | String update changes metadata/cell count and reconciles Modbus components (`BmsStringLifecycle.java:87-224`) but is not a physical replacement workflow. | missing | **P0 runbook:** approved site-specific replacement procedure and calculations; never present example resistor values as universally safe. **Software P1:** replacement record, old/new serials, approvals, retest/baseline reset. |
| 26 | Record every repair/replacement’s operating parameters and procedure. | §13 final note | Auth audit records login/security events (`BmsSchema.java:49-56`); discharge events persist history. No maintenance/replacement audit entity or actor on discharge actions. | partial | **P1 software:** append-only maintenance/replacement/audit records with actor, timestamps, before/after values, attachments and reason. |

### C. BMS capabilities, calculations, persistence, protocols, and deployment

| # | Guide requirement/procedure | Source | Current evidence | Status | Recommended add/change and type |
|---:|---|---|---|---|---|
| 27 | Direct analog/digital measurement and calculated relationships, with measurement interval and timestamp. | §14 opening list | TA/TC direct channels and atomic derived snapshots are implemented (`BmsHuasuTaImpl.java:102-115`; `Controller...java:421-459`); snapshot timestamp is exposed (`BmsStringJsonApi.java:103-104`). Per-value interval/timestamp is not reported; UI polls at 15 s (`openmuc.ts:11-13,174-205`). | partial | **P2 software:** expose source quality/timestamp/interval per metric or documented snapshot-wide semantics. |
| 28 | Configurable high/low/repeat alarms and recommendations. | §14 opening list | Four absolute thresholds are configurable (`StringForm.svelte:169-195`); email reminders/recovery are configurable (`EmailAlertServiceImpl.java:127-139,219-230`). Recommendations and most alarms are absent. | partial | **P1 software:** central server alarm model with hysteresis/delay/repeat, recommendation text, acknowledgement and consistent UI/email/Modbus projection. |
| 29 | Store collected data, trend, and analyze it. | §14 opening list | PostgreSQL declares latest/raw/hourly tables (`FeatureSchemaMigration.java:114-135`) but no writers/readers were found; frontend history deliberately returns `[]` (`openmuc.ts:267-270`). Discharge samples are persisted separately. | partial | **P1 software/data integrity:** implement one production historian ingestion/query/retention path from immutable snapshots; verify export/trends against it. |
| 30 | Output IEC-104, Modbus, and MQTT. | §14 opening list | BMS Modbus/TCP FC4 is implemented and deployed (`BmsModbusRegisterMapper.java:24-68`; `deploy-release.sh:322-330,435-439`). Generic MQTT/IEC components exist elsewhere in OpenEMS/OpenMUC, but no BMS snapshot mapping/config is present in `maxiems/config`. | partial | **P2 software/configuration:** define tested BMS-specific MQTT and IEC-104 contracts if customers require them; do not equate generic component availability with a supported lifecycle export. |
| 31 | Local screen and/or audible/visual alarm output. | §14 | Dashboard shows blinking alarm/status (`dashboard/+page.svelte:141-153,219-220`) and email exists. No audible beacon/siren/GPIO alarm mapping is tied to BMS alarm state. | partial | **P1/P2:** preserve local visible alarm; add an approved output mapping only with fail-safe hardware semantics and alarm acknowledgement policy. |
| 32 | Support asset declaration, DC-system declaration, sensor/meter calibration, first and periodic charge/discharge workflows. | §14 task list | String metadata exists; asset UI is local-only; TC current calibration and IR activation are administrator-only (`BmsMaintenanceServiceImpl.java:58-71,183-268`); discharge events exist. DC system, first-charge workflow and periodic inspection are absent. | partial | **P1 software:** unify asset/DC-system, commissioning, calibration certificates, discharge and maintenance records under one string lifecycle. |
| 33 | Baseline report: string/midpoint/cell voltage, float current, charger output, cell-negative/ambient temperature, initial SOH, full-charge cell IR, cutoff Ah. | §14 baseline bullets | Discharge events store average voltage/current/Ah/temp and 100% baseline SOH (`DischargeCalibrationService.java:162-180`); live cells provide V/T/IR. No immutable report assembly, midpoint/charger output, negative-terminal assertion, or captured per-cell baseline. | partial | **P1 software:** immutable baseline report generated from one bounded test, with manual instrument fields and complete per-cell snapshot. |
| 34 | Periodic charge/discharge report: string/midpoint/cell voltage/current, cell/ambient temperature, IR and capacity SOH at 35–65% DOD. | §14 periodic bullets | Discharge history/graphs exist (`discharge-calibration/+page.svelte:685-839`) but samples are average only and SOH lacks Kc. | partial | **P1 software:** extend event/sample model as stated; distinguish estimated partial-discharge capacity from full baseline capacity and document method. |
| 35 | Record float/string/discharge/recharge current every 5 minutes or upon discharge/recharge current. | §14 page 24 | Live current snapshots exist; discharge samples default 30 minutes; no general historian/event-triggered sample. | missing | **P1 software:** 5-minute maximum interval plus current-state transition capture in historian; define sign and quality. |
| 36 | Record charge/discharge cycles and DOD of each cycle. | §14 page 24 | Discharge test events exist, but normal operating cycles/DOD are not detected or stored. | partial | **P1 software:** server-side cycle state machine from fresh current/SOC with persisted start/end/DOD; avoid counting stale/partial data. |
| 37 | Monitor float mode and battery string/bank operating state; detect degradation/imbalance. | §14 page 24 | Availability/readiness/stale status and min/max/average values exist (`BmsStringDataReader.java:47-102`; snapshot fields `BmsStringSnapshot.java:14-20`). No explicit float/boost/discharge state or imbalance event. | partial | **P1 software:** derive state only from validated charger/current inputs; add imbalance alarm/history using guide thresholds. |
| 38 | Prevent safety risks: overtemperature, abnormal voltage, deep discharge, charge failure. | §14 page 24 | Absolute cell T/V alarms and missing/stale alarms exist; no deep-discharge, charge-failure, float-overcurrent, or differential T alarms. | partial | **P0/P1 software:** implement guide-defined safety event set with stateful evaluation and fresh-data gating. |
| 39 | Authentication/authorization appropriate to qualified operations. | §4 plus lifecycle procedures | IR/TC raw maintenance requires `PLATFORM_ADMIN` (`BmsMaintenanceJsonApi.java:46`). String create/update/delete and discharge create/config/delete require only any valid session (`BmsStringJsonApi.java:45-83`; `DischargeJsonApi.java:24-36`). | partial | **P0/P1 software:** role-gate lifecycle mutation, discharge configuration/control, baseline activation and deletion; retain viewer access for live/readiness/history. Add actor to audit. |
| 40 | Reliable deployment with persistent configuration and database. | Lifecycle applicability | Installer preserves runtime config, initializes PostgreSQL, verifies all schema tables, and deploys BMS Modbus (`deploy-release.sh:352-369,393-438,476-480`). Runtime measurements are not backed up/exported because no historian writer exists. | partial | **P1 commissioning/deployment:** define database backup/restore, asset/history retention and migration validation; test on appliance. |
| 41 | Report/export operating data. | §14 reporting/storage/trend | Print is local (`string page:491-495,617-623`). CSV range calls legacy OpenMUC endpoint (`:439-477`); OpenMUC has servlet registration (`maximuc/.../RestServer.java:227,232-233`), but the appliance deployment starts only Edge/UI. | partial | **P2 software:** authenticated Edge/PostgreSQL report/export endpoint; include units, quality, timestamps, configuration version and alarm/event context. |
| 42 | Measurement/calculation values must remain trustworthy during startup/reconfiguration/failure. | §14 timestamp/storage/reliability intent | Atomic snapshots, 60 s stale nulling, partial warnings and shape/readiness gates are implemented (`BmsStringDataReader.java:29-102`; `.trellis/spec/backend/bms-string-readiness.md:16-29`). | implemented | Preserve this architecture. Lifecycle workflows should consume immutable snapshots and readiness; they must not issue extra serial reads or bypass quality warnings. |

### D. Table 8 monitored-signal coverage (16/16)

| Table 8 signal | Current evidence | Status | Required delta |
|---|---|---|---|
| 1. BATTERY Voltage | Snapshot string voltage (`Controller...java:443-453`), UI (`string page:641-665`) | implemented | Historian/reporting only. |
| 2. Midpoint Voltage | No channel/model/API field found. | missing | Add sensor/manual input, baseline/history and >2 V imbalance alarm. |
| 3. BATTERY Current | TC register 3 (`BmsHuasuTcImpl.java:103-109`) | implemented | Resolve sign conflict and historian. |
| 4. BATTERY Power | Not in snapshot/model/UI/Modbus map. | missing | Derive `V×I` with sign/unit/quality from same snapshot. |
| 5. Min Cell Voltage | Snapshot/UI (`BmsStringSnapshot.java:17`; string page `:672-673`) | implemented | Historian/alarm semantics. |
| 6. Max Cell Voltage | Snapshot/UI (`BmsStringSnapshot.java:17`; string page `:670-671`) | implemented | Historian/alarm semantics. |
| 7. Average Cell Voltage | Snapshot/UI (`BmsStringSnapshot.java:16`; string page `:682`) | implemented | Historian. |
| 8. Max Cell Resistance | Snapshot/UI (`BmsStringSnapshot.java:19`; string page `:678-679`) | implemented | Baseline-relative alarm/history. |
| 9. Average Cell Resistance | Snapshot/UI (`BmsStringSnapshot.java:16`; string page `:684`) | implemented | Historian. |
| 10. Ambient Temperature | TC register 4 and snapshot (`BmsHuasuTcImpl.java:107-109`; `BmsStringSnapshot.java:15`) | implemented | Dashboard’s availability uses average cell temperature, not ambient (`openmuc.ts:226`); correct state indicator and persist history. |
| 11. Max Cell Temperature | Snapshot/UI (`BmsStringSnapshot.java:18`; string page `:674-675`) | implemented | Differential alarms/history. |
| 12. Average Cell Temperature | Snapshot/UI (`BmsStringSnapshot.java:16`; string page `:683`) | implemented | Historian. |
| 13. BATTERY SOC | Snapshot/UI (`BmsStringSnapshot.java:15`; string page `:668`) | implemented | Method provenance/history and low-SOC alarm. |
| 14. Remaining Discharge Time | No model/API/UI/Modbus field found. | missing | Compute only with a documented load/capacity method and quality bounds. |
| 15. BATTERY SOH average | Average of valid cell resistance-SOH values (`Helper.java:44-58`; UI `:669`) | partial | Label as resistance estimate; add capacity SOH and provenance. |
| 16. BATTERY SOH min | Per-cell SOH exists, but no string minimum SOH field; dashboard displays average only. | partial | Add minimum value and cell ID, alarm/history. |

### E. Table 8 alarm coverage (12/12)

| Table 8 alarm | Guide threshold | Current evidence/status | Required delta |
|---|---|---|---|
| 1. Low Cell Voltage | `<15%` relative to cell average | Current absolute low-voltage threshold (`alarm.ts:15-17`) — **conflict/partial** | Decide whether the Vietnamese text means 15% below average; implement baseline/average-relative rule separately from absolute safety floor. |
| 2. High Cell Voltage | `>15%` relative to cell average | Current absolute high-voltage threshold (`alarm.ts:18-20`) — **conflict/partial** | Add relative imbalance rule; retain manufacturer absolute threshold as a distinct alarm. |
| 3. BATTERY Voltage low | `<200 VDC` | No string-total threshold — **missing** | Make site/DC-system configurable; 200 V is specific to the documented system. |
| 4. BATTERY Voltage high | `>242 VDC` | No string-total threshold — **missing** | Make site/DC-system configurable; current site has 110 cells, so do not hardcode 242 V. |
| 5. Cell Resistance | `>25%` above baseline | Current config defaults to `2.3×Rnew` (`StringForm.svelte:11-16`) and site threshold is 3335 µΩ versus 1450 µΩ (`TC config:12,16`) — **conflict** | Store measured per-cell baseline and alarm at configured baseline-relative percentage (guide default 25%) with engineering override/versioning. |
| 6. Cell Temperature | `>4 °C` above cell average or `>6 °C` above ambient | One absolute threshold, currently disabled in site config (`TC config:13`) — **partial** | Add both differential conditions and stale-data gating. |
| 7. Float charge overcurrent | `>300 mA` | No float-state/current alarm — **missing** | Add state-aware threshold and independent measurement cross-check recommendation. |
| 8. Charge overcurrent | `0.2C` | No charge-state/capacity-relative alarm — **missing** | Resolve sign first; evaluate magnitude against configured Ah and state. |
| 9. Low SOC | `<70%` | Dashboard only highlights SOH<80; no SOC alarm — **missing** | Add configurable low-SOC event and delivery. |
| 10. High ambient temperature | `>40 °C` | No ambient threshold; cell threshold only — **missing** | Add distinct ambient alarm. Note §10 also has a 33 °C monthly criterion. |
| 11. Midpoint Voltage | imbalance `>2 V` | No midpoint measurement — **missing** | Add midpoint channel/manual input, threshold and history. |
| 12. Sensor/Module Failure | lost sensor/module connection | TA/TC Modbus warnings, stale status, readiness and missing-data email (`Controller...java:228-255,330-345`; `EmailAlertServiceImpl.java:142-163`) — **implemented** | Extend to an acknowledged persistent alarm/event, not only current warning/email state. |

## Prioritized Recommendations

### P0 — Safety and data integrity

**Software changes**

1. Resolve the current-sign conflict before using automatic discharge: the guide and §3 define positive discharge, while the worker hardcodes negative discharge and ignores its stored/UI direction setting.
2. Separate and label **resistance-estimated SOH** from **discharge-capacity SOH**. Implement the guide’s `K_C`-corrected formula for discharge results and retain raw Ah/temperature/provenance.
3. Add pre-cutoff safety alarms, complete/fresh-cell qualification, explicit abort/failure states, and role authorization to discharge operations. Do not claim software has stopped a load when it only stopped recording.
4. Add differential temperature safety alarms (>4 °C from cell average, >6 °C from ambient) and replacement condition >20 °C from ambient, using only fresh qualified values.
5. Role-gate string mutation, discharge config/start/stop/delete, baseline promotion, and maintenance-record mutation; persist actor/time/reason.

**Commissioning/configuration/runbook changes**

1. Establish approved LOTO, qualified-person, PPE, ventilation/fire/first-aid, grounding, torque, polarity, load-bank and charger procedures before treating the UI as a lifecycle tool.
2. Keep MCB operation, boost/float switching, load-bank connection, leakage testing, torqueing and hot replacement manual unless certified fail-safe I/O/control architecture is separately designed.
3. Verify the physical TC sign on target hardware and record the domain convention; verify manufacturer cutoff, float/boost, current limit and temperature coefficients per installed model.

### P1 — Required lifecycle operations

**Software changes**

1. Replace browser-only asset storage with authenticated per-string/per-cell PostgreSQL asset APIs and audit/history.
2. Add a stateful commissioning/baseline report covering required per-cell values, midpoint, float current, charger output, ripple/manual readings, initial Ah/SOH and recharge verification.
3. Extend discharge samples to per-cell V/T/IR/SOC/quality, DOD target, 5%-SOC milestones, post-test recharge states, and immutable reports.
4. Implement a real Edge/PostgreSQL monthly/six-month/annual/12–18-month maintenance scheduler and completed work orders; the current schema-only `soh_schedule` and legacy `/rest/soh-schedule` client are not an appliance workflow.
5. Implement server-side alarm state/history/acknowledgement for the full Table 8 set, with separate absolute safety thresholds and guide-relative imbalance thresholds.
6. Implement the snapshot historian (`latest_value`, `measurement_raw`, `measurement_hourly`) with retention and queries; currently those tables have no producer.
7. Add missing core signals: midpoint voltage, battery power, remaining discharge time, and minimum string SOH, where hardware/methods support them.

**Commissioning/configuration/runbook changes**

1. Create receiving, installation, first-charge, periodic inspection, discharge, abnormal-condition, and replacement checklists with named approvers.
2. Set site-specific thresholds. Do not use 106-cell/200–242 V example totals for the current 110-cell string without engineering derivation.
3. Establish backup/restore and retention policy for asset, alarms, discharge samples, maintenance and reports.

### P2 — Usability and reporting

**Software changes**

1. Build authenticated Edge/PostgreSQL CSV/PDF baseline, discharge, alarm and trend reports; the current range export depends on a legacy OpenMUC endpoint not deployed in the normal appliance path.
2. Show measurement method, source timestamp, quality, units, threshold version, configuration generation and whether SOH is resistance- or capacity-derived.
3. Add actionable advisory text and maintenance-case creation for guide abnormal conditions; keep recommendations distinct from automated control.
4. Define supported BMS-specific MQTT and IEC-104 data contracts if required; generic bundles alone are not an implementation.
5. Correct the dashboard Ambient availability indicator to use ambient temperature rather than average cell temperature.

### P3 — Optional enhancements

1. Attach approved sizing worksheets, drawings, photos, torque certificates, instrument calibration and manufacturer manuals to assets.
2. Add degradation trend projections only after durable, quality-tagged history exists; avoid presenting a replacement-date estimate from two heterogeneous SOH methods.
3. Add audible/beacon output only under an approved alarm philosophy and fail-safe hardware mapping.

## Behaviors That Conflict With Architecture or Should Not Be Implemented Literally

1. **Do not hardcode the worked 106-cell values.** The guide’s 236/251 V and 200/242 V alarms are examples for a particular 106-cell 220 VDC system. Current repository configuration is 110 cells (`TC config:9`), and the guide itself lists several valid string sizes.
2. **Do not make APIs poll TA/TC or run calculations.** Current architecture correctly makes the scheduled calculator the single calculation owner and APIs read immutable snapshots (`AGENTS.md:11-16`; `Controller...java:152-156,421-459`). Lifecycle workflows should subscribe/read, not issue extra serial traffic.
3. **Do not automate physical MCB/charger/load-bank/hot-replacement steps from ordinary software.** The guide describes human electrical work with lethal DC and short-circuit risk. Literal remote automation would require safety-rated design, interlocks, feedback, authority and hazard analysis absent from the guide and repository.
4. **Do not expose the example bypass resistor as a generic instruction.** `0.112 Ω/44.8 W` follows the example’s 2.24 V and 20 A; actual fault energy, resistor duty, conductor protection and cell/string topology require site engineering.
5. **Do not merge the two SOH meanings.** Live resistance SOH and discharge capacity SOH are different estimators. One unlabeled percentage would make the guide’s `<80%` replacement criterion unsafe and unauditable.
6. **Do not implement the guide’s relative voltage text by replacing absolute manufacturer limits.** Relative ±15% cell imbalance and absolute cutoff/overvoltage are distinct alarm classes.
7. **Do not treat an event recorder as a discharge controller.** Current service detects cutoff and marks success but has no output to remove load (`DischargeCalibrationService.java:161-180`). UI wording and runbooks must preserve that distinction.
8. **Do not revive dual authorities.** The normal Svelte live path explicitly no longer depends on OpenMUC (`openmuc.ts:8-10,267-270`). New history/export/schedule functions should be implemented behind the current Edge/PostgreSQL authority rather than splitting state with legacy REST/SQL services.

## High-Value Clarification Questions

1. In §10, does “dòng điện nạp bù ... không quá 30% dòng điện nạp bù của lần đo trước” mean **not more than 30% above the previous reading**, or literally **not more than 30% of the previous reading**?
2. In §11, is 35% DOD for a new healthy battery the intended conservative routine-test target, and when should operators use values up to 65%?
3. For Table 8 low/high cell voltage, does “<15% / >15% điện áp trung bình” mean 15% below/above the string cell average, and should manufacturer absolute limits operate simultaneously?
4. Is `C₀` in the §11 SOH formula the commissioned initial measured capacity, the active baseline-event capacity, or rated manufacturer capacity when no initial test exists?
5. Should Table 6 `K_C` use average cell temperature, ambient temperature, or a specified reference sensor during discharge?
6. The domain contract is resolved as charge negative and discharge positive at
   every API, persistence, alarm, report, and protocol boundary. Target testing
   still needs to determine whether the Huasu adapter uses `AS_IS` or `INVERTED`
   mapping from the raw firmware value.
7. Which physical signals are available for midpoint voltage, charger output, float/boost mode, bus voltage, ripple, insulation/leakage, and load-bank disconnect feedback?
8. Is the guide’s `<80% SOH` replacement criterion intended for discharge-capacity SOH only, resistance-estimated SOH, or either after engineering confirmation?

## Related Specs

- `.trellis/spec/backend/bms-string-readiness.md` — authenticated, read-only post-lifecycle readiness and snapshot gating.
- `.trellis/spec/backend/quality-guidelines.md:19-142` — atomic snapshot, partial data, 60-second stale contract.
- `.trellis/spec/backend/quality-guidelines.md:144-285` — administrator-only IR and TC maintenance contracts.
- `.trellis/spec/backend/quality-guidelines.md:408-483` — server-side persisted email alarm contract.
- `.trellis/spec/backend/bms-modbus-tcp.md` — fixed read-only BMS Modbus/TCP snapshot register contract.
- `AGENTS.md:7-16` — BMS bundle ownership and component-ID architecture.

## Caveats / Not Found

- This is a source/configuration assessment, not a target-hardware validation. Runtime database contents, actual Huasu current polarity, physical wiring, charger settings, sensor calibration, and external PLC/SCADA configuration were not observable.
- Repository source contains legacy OpenMUC REST/history/schedule code, but the current appliance deployment path packages/starts Edge and static Svelte UI, not an OpenMUC service. Legacy endpoints should not be counted as available without a separately documented deployment.
- PostgreSQL schemas for assets, schedules and generic measurements exist, but comprehensive searches found no production writers/read APIs for those tables beyond discharge-specific tables.
- No focused tests for `DischargeCalibrationService`/`DischargeJsonApi` were found under the OpenEMS test trees. Existing focused tests cover readiness, string lifecycle/data reader, email, and BMS Modbus, not the full guide lifecycle.
- Manufacturer manuals referenced by the guide were not supplied, so all manufacturer-dependent setpoints remain commissioning inputs rather than universal requirements.
