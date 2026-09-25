# BMS — Kiến trúc code, database và workflow theo chức năng

Ngày khảo sát: **20/09/2026**. Phạm vi: **BMS**, không bao gồm thiết kế MON-08/MON-10 ESS controllers.

## 1. Kết luận để đọc trước

Hệ thống hiện không có một bảng hay một class duy nhất chứa “toàn bộ BMS”. Có bốn nhóm trách nhiệm:

1. **Thiết bị/cấu hình:** tạo string và các component TA/TC; cấu hình runtime ở ConfigAdmin, metadata đồng bộ sang PostgreSQL.
2. **Realtime:** đọc channel → Calculator → calculation snapshot → Monitoring → monitoring snapshot → UI/Modbus.
3. **Calibration:** thu measurement vào hồ sơ event có stage/process, checkpoint, samples, evidence; dựng baseline có nguồn gốc kiểm chứng.
4. **Lưu trữ/vận hành:** checkpoint SoC, lịch sử monitoring, alarm lifecycle và email chạy bằng các worker riêng.

**Realtime snapshot ở RAM. Nó không phải một hàng trong database.** PostgreSQL giữ những bản ghi được chọn từ snapshot hoặc kết quả workflow.

**Baseline reference không phải measurement mới nhất.** Nó là bộ tham chiếu từ một lần kiểm định đã hoàn thành/phê duyệt, gồm capacity/curve, measurement recovery float/Voc và evidence cần thiết.

Code đã có phần lớn các lớp này. Tuy nhiên vẫn có những đường cũ chạy song song: email tự evaluate threshold, Health Monitor tự gán nhãn alarm, discharge tool cũ, REST OpenMUC. Vì vậy chưa thể mô tả hệ thống hiện tại là “mọi thứ đã đi qua một Monitoring duy nhất”.

### Phạm vi kiểm chứng

- Đã đối chiếu source BMS, consumers frontend, một số entry points OpenEMS/OpenMUC liên quan.
- Đã đọc metadata database thật `localhost:5432/maxiems`, schema `bms`: **45 bảng**; kiểm tra cột, PK/FK/UNIQUE bằng session read-only.
- Đã inventory **167 file Java** dưới source BMS và các import nội bộ.
- Không chạy lại demo, không restart thiết bị, không gửi email, không migrate/xóa dữ liệu trong đợt khảo sát này.
- Những rủi ro suy ra từ đường code được ghi là **rủi ro thiết kế**, không được coi là lỗi đã tái hiện ở runtime.
- “Hiện tại” trong tài liệu là source checkout và metadata đọc được; không khẳng định JAR đang chạy đã được build từ checkout này.

Tài liệu kèm theo:

- [Từ điển đầy đủ 45 bảng, cột và quan hệ](../docs/BMS-DATABASE-DICTIONARY-2026-09-20.md).
- [Bản đồ 167 file Java, dependencies và các JSON-RPC](../docs/BMS-CODE-MAP-2026-09-20.md).

## 2. Workspace: phần nào thực sự phục vụ BMS?

| Khu vực | Vai trò hiện tại | Lưu ý |
|---|---|---|
| `maxiems/io.openems.edge.bms/` | Bundle BMS chính: drivers, calculation, calibration, monitoring, persistence, endpoints | Một bundle vật lý, nhiều DS component độc lập |
| `maxiems/io.openems.edge.bridge.modbus*/` | Transport đọc/ghi Modbus và cập nhật channel | Không chứa logic capacity/baseline |
| `maxiems/io.openems.edge.scheduler*/` | Chạy Controller theo chu kỳ/thứ tự | Calculator và Monitoring là các controller được scheduler gọi |
| `maxiems/io.openems.edge.controller.api.websocket/` | WebSocket/JSON-RPC transport | Socket mở không chứng minh BMS authentication/database sẵn sàng |
| `maxiems/io.openems.edge.modem4g/` | Component modem được BMS endpoint gọi | Không thuộc pipeline đo cell |
| `maxicom-frontend/` | FE BMS đang có Health Monitor, strings, calibration, alarm và tools | Repository riêng |
| `maximuc/projects/lib/rest1/` | REST legacy: CSV/export/schedule/reset… | FE vẫn có một số lời gọi tới đường này |
| `maxicom-bms-svelte/`, các bản tài liệu/copy khác | Có trong workspace, không tự động là FE đang chạy | Không lấy một file trùng tên ở bản cũ để kết luận behavior FE chính |
| ConfigAdmin/config folders | Cấu hình component thực tế | Khác cấu hình đóng băng trong từng calibration event |
| RRD/generated/bin/build | Runtime hoặc output build | Không phải source chuẩn để thiết kế/migrate database |

Nguồn bundle: [bnd.bnd](../bnd.bnd). Package `model.*`, `contracts.*` được export; `controllers.*`, `drivers.*`, `endpoints.*` là private.

Tên component/PID có thể còn chứa `.platform` hoặc tên cũ để tương thích. **Package đã đổi không có nghĩa factory PID phải đổi theo.**

## 3. Cấu trúc code: hiểu vai trò trước khi đọc từng class

```text
io/openems/edge/bms/
├── model/          Dữ liệu: record, enum, snapshot, command/result
├── contracts/      Interface giữa các feature/OSGi services
├── drivers/        Huasu TA, TC, demo; chuyển Modbus register thành channel
├── controllers/
│   ├── strings/       Quản lý cấu hình + lifecycle + repository + reader
│   ├── calculation/   SoC/SoH, aggregation, restart checkpoint
│   ├── calibration/   Event/stage/process, monitors, reference/cache
│   ├── monitoring/    Operating mode + thresholds + instantaneous alarms
│   ├── alarms/        Debounce, recovery, occurrence/history
│   ├── history/       Raw monitoring + rollups + retention
│   ├── modbus/        Xuất input registers
│   ├── auth/          PostgreSQL authentication
│   ├── discharge/     Tool discharge legacy, pipeline riêng
│   ├── email/         Threshold/email evaluator + SMTP + delivery state
│   ├── persistence/   Datasource và migrations dùng chung
│   └── serial/network/maintenance/keyboard/site/system/
└── endpoints/      Xác thực request, parse/validate, gọi service, serialize
```

Ví dụ vai trò:

- `BmsMonitoringSnapshot` là **dữ liệu**, không tự chạy và không ghi DB.
- `BmsMonitoringSnapshotProvider` là **contract**: consumer biết cách xin snapshot mà không biết implementation controller.
- `ControllerBmsMonitoringImpl` là **implementation**, được scheduler chạy.
- `MonitoringHistoryWriter` là **consumer/worker** đọc snapshot và chọn lúc ghi.
- `MonitoringHistoryStore` chứa **SQL/transaction**.
- `BmsMonitoringJsonApi` là **endpoint**, đưa kết quả ra JSON.

Nhiều interface hợp lý khi tách ranh giới độc lập: authentication, string management, reference, checkpoint, telemetry, alarms. Nhưng không cần tạo interface cho mọi helper pure math. Hiện các helper như `PerCellSocEstimator` là class trực tiếp; cách này phù hợp.

### Điều cần giữ rõ

Một OSGi bundle có thể có nhiều component độc lập. Sửa source bundle cần build artifact bundle để deploy, nhưng không có nghĩa mọi component được gộp thành một object hay một vòng lặp.

## 4. Luồng tổng thể hiện tại

```text
UI cấu hình string
  → StringJsonApi → StringManagementService → PersistentBmsStringManager
                                              ├→ BmsStringLifecycle → ConfigAdmin → TA/TC/Calc/Monitoring
                                              └→ PostgresStringRepository → bms_string + string_threshold

TA/TC hardware → Modbus bridge → TA/TC channel
                                      ↓ scheduler
                                  Calculator
                 baseline cache ──────┤
                 event context ───────┤
                 SoC checkpoint ──────┤
                                      ↓
                            BmsCalculationSnapshot (RAM)
                              ├→ CalibrationEventWorker → monitors → event DB
                              ├→ legacy discharge worker → discharge_* DB
                              ├→ Email evaluator hiện tại
                              └→ Monitoring controller
                                      ↓
                             BmsMonitoringSnapshot (RAM)
                              ├→ StringDataReader → bms.strings.getData → Health/Alarm Monitor live data
                              ├→ bms.monitoring.get → compatibility API
                              ├→ Modbus FC4
                              ├→ History writer → monitoring_raw/5m/hourly
                              └→ Alarm processor → alarm DB → alarms.list → Health/Alarm Monitor
```

Không có vòng gọi DB đồng bộ từ `PerCellSocEstimator` hay từ `BmsMonitoringEvaluator`. Reference được load trước bằng cache; checkpoint gửi qua async service.

## 5. Chức năng 1 — Kết nối backend, đăng nhập, account

**Code:** [PlatformAuthenticationJsonApi.java](../src/io/openems/edge/bms/endpoints/auth/PlatformAuthenticationJsonApi.java) → [PlatformAuthenticationServiceImpl.java](../src/io/openems/edge/bms/controllers/auth/platform/PlatformAuthenticationServiceImpl.java) → [BmsDatabaseImpl.java](../src/io/openems/edge/bms/controllers/persistence/BmsDatabaseImpl.java).

### Các hàm chính

| Hàm/API | Làm gì | DB |
|---|---|---|
| `platformReady` | Hỏi authentication service đã available chưa | Gián tiếp phụ thuộc database availability |
| `platformAuthenticate` → `authenticate()` | Kiểm tra enabled, PBKDF2 hash; tạo session | Đọc user/roles; ghi session + audit |
| `platformAuthenticateWithToken` → `authenticateToken()` | Kiểm tra hash token, hết hạn, revoked, user enabled | Đọc session/user/role; cập nhật last_used_at |
| `platformLogout` | Revoke session | Update auth_session |
| `platformChangePassword` | Kiểm tra mật khẩu cũ rồi cập nhật | User, session theo logic revoke, audit |
| `platformUpdateAccountName` | Đổi display name | User + audit |

PBKDF2WithHmacSHA256 hiện dùng 600.000 iterations; DB lưu hash/salt. Session DB lưu hash token. Không đưa credential vào report/source mới.

### Hiểu lỗi “không kết nối BMS”

Có ít nhất ba trạng thái riêng:

1. Không mở được WebSocket: transport/port/bind/network.
2. Mở socket nhưng không có endpoint hoặc endpoint chưa sẵn sàng: DS resolution, dependency, database.
3. Backend ready nhưng authentication thất bại: account/token/role.

FE hiện báo timeout `platformReady` có thể che nhiều nguyên nhân. Nên expose readiness theo từng subsystem và thông báo khác nhau; không kết luận “database lỗi” chỉ từ socket timeout.

## 6. Chức năng 2 — Tạo/update/delete string và bật TA/TC

**Đường gọi:** [StringJsonApi.java](../src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java) → [StringManagementService.java](../src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java) → [PersistentBmsStringManager.java](../src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java).

Manager sử dụng:

- [BmsStringLifecycle.java](../src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java) để sửa ConfigAdmin.
- [PostgresStringRepository.java](../src/io/openems/edge/bms/controllers/strings/persistence/repository/PostgresStringRepository.java) để đồng bộ PostgreSQL.

### Tạo string

1. Endpoint kiểm tra session và role trước khi parse command.
2. Service kiểm tra definition.
3. Lifecycle tạo TA cho từng cell, TC cho string, Calculator và Monitoring.
4. Repository lưu metadata và thresholds.
5. Nếu DB lỗi sau khi tạo components, manager cố gắng xóa components vừa tạo để bù trừ.

ID giữ dạng:

```text
string key                 str1
TA cell 1                  bmsHuasuTa-str1-cell1
TA cell n                  bmsHuasuTa-str1-celln
TC                         bmsHuasuTc-str1
Calculator                 ctrlBmsHuasuCalc-str1
Monitoring                 ctrlBmsMonitoring-str1
```

TA unit ID lấy `startTaUnitId + cellIndex - 1`; TC dùng unit 206 trong lifecycle hiện tại. Bridge ID quyết định đường serial/TCP mà các driver sử dụng.

### Hai nơi lưu cấu hình có nghĩa gì?

- **ConfigAdmin:** tạo component thật, chứa thông số mà runtime sử dụng; lifecycle list/get đọc cấu hình này.
- **PostgreSQL `bms_string`/`string_threshold`:** metadata để join event/history/alarm, UUID string và cấu hình phục vụ các chức năng persistent.

Đây là **hai hệ thống được đồng bộ**, không phải một transaction PostgreSQL có thể rollback cả ConfigAdmin.

Update/delete cũng có compensation; nếu compensation lỗi, hai bên có thể lệch. `string_operation` có thể dùng để vận hành reconciliation rõ hơn trong thiết kế cải thiện.

### Read path và startup reconciliation

[getData()](../src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java) hiện là read-only. API chỉ lấy definition rồi project telemetry từ `BmsStringDataReader`; nó không gọi ConfigAdmin reconciliation.

#### Vì sao đã bỏ reconciliation khỏi `getData()`?

Luồng cũ từng là:

```text
bms.strings.getData(stringIndex)
 → StringManagementService.getData()
 → BmsStringManager.get(stringIndex)
 → BmsStringManager.reconcileCalculator(definition) [contract cũ, đã xóa]
 → BmsStringLifecycle.reconcileCalculator(definition)
     ├─ tạo/sửa/xóa duplicate Calculator configuration
     └─ tạo/sửa/xóa duplicate Monitoring configuration
 → BmsStringDataReader.read(definition)
 → trả telemetry
```

Nếu `stringIndex` hoàn toàn không tồn tại, `stringManager.get()` ném `Unknown string` và luồng dừng. Với string đã tồn tại, lời gọi reconciliation cũ có thể tạo/sửa/xóa Calculator hoặc Monitoring ngay trong một request đọc.

Với `str1`, reconciliation kiểm tra hai component:

```text
ctrlBmsHuasuCalc-str1
ctrlBmsMonitoring-str1
```

Reconciliation có thể gọi ConfigAdmin `createFactoryConfiguration()`, `update()` hoặc `delete()`. ConfigAdmin update có thể gọi `@Modified`, hoặc làm component deactivate/activate tùy implementation. Vì Health Monitor gọi `getData()` định kỳ, giữ luồng cũ sẽ khiến một lần refresh UI có thể trở thành thao tác sửa/restart runtime mà người dùng không chủ ý.

Lifecycle giữ các policy manual hợp lệ khi startup repair: `estimatorMode` hợp lệ
trên Calculator được giữ nguyên; `dischargeCurrentDirection` hợp lệ trên
Monitoring được ưu tiên, sau đó fallback sang Calculator. Chỉ khi cả hai nguồn
direction đều thiếu/invalid mới dùng `NEGATIVE`; estimator thiếu/invalid mới
dùng `AUTO`. Các required identity/topology properties vẫn được repair. Những
rule này chỉ chạy ở create/update/startup reconciliation, không chạy lặp lại
theo nhịp đọc UI.

#### Vì sao vẫn cần `BmsStringLifecycle`?

Vấn đề nằm ở **thời điểm gọi reconciliation**, không phải ở việc có lớp lifecycle. Các lớp có trách nhiệm khác nhau:

```text
StringJsonApi
  API boundary: auth, parse command, serialize response
        ↓
StringManagementService
  application use case: validate, create/update/delete/get/readiness
        ↓
PersistentBmsStringManager
  phối hợp hai hệ thống và compensation khi một bên lỗi
        ├─────────────────────────┐
        ↓                         ↓
BmsStringLifecycle          StringRepository
ConfigAdmin/runtime         PostgreSQL metadata
```

- `StringManagementService` không nên biết cách tạo hàng trăm TA components hay factory PID nào được sử dụng.
- `PersistentBmsStringManager` phối hợp ConfigAdmin và PostgreSQL. Hai hệ thống không có một transaction chung, nên manager xử lý compensation, ví dụ xóa runtime vừa tạo khi synchronize DB thất bại.
- `BmsStringLifecycle` là nơi duy nhất sở hữu quy tắc runtime: ID component, factory PID, TA unit allocation, TC, Calculator, Monitoring, create/update/delete và duplicate cleanup.
- `StringRepository` chỉ sở hữu metadata persistent như `bms_string` và `string_threshold`; nó không tạo OpenEMS component.

Nếu bỏ lifecycle và dồn mọi thứ vào manager, manager sẽ cùng lúc xử lý business orchestration, ConfigAdmin, component naming, TA/TC allocation, Calculator/Monitoring configuration, PostgreSQL và rollback. Việc giữ lifecycle làm ranh giới runtime vẫn hợp lý và dễ test hơn.

#### Vị trí reconciliation đã triển khai

```text
create()
 → lifecycle tạo đầy đủ TA/TC/Calculator/Monitoring
 → repository synchronize

update()
 → lifecycle cập nhật toàn bộ components liên quan
 → repository synchronize

startup reconciliation
 → duyệt các string definition hiện có
 → pass 1: repair Calculator/Monitoring cho tất cả string
 → pass 2: synchronize PostgreSQL metadata cho tất cả string
 → gom lỗi theo string/target và chỉ throw sau khi đã thử toàn bộ

getData()
 → get definition
 → dataReader.read(definition)
 → không sửa ConfigAdmin
```

[`PersistentBmsStringManager.reconcile()`](../src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java) thực hiện hai pass riêng. Pass runtime luôn được thử cho mọi definition trước khi bắt đầu PostgreSQL; vì vậy database lỗi ở string đầu không thể ngăn Calculator/Monitoring của string sau được repair. Pass database cũng tiếp tục sau từng lỗi. Nếu bất kỳ bước nào lỗi, method ném aggregate exception có context và `activate()` log rằng reconciliation chưa hoàn tất; nó không báo thành công giả.

Lớp `BmsStringLifecycle` vẫn được giữ làm owner của ConfigAdmin/runtime component rules. Scope hiện tại không thêm repair endpoint mới và không thêm một lifecycle layer khác.

## 7. Chức năng 3 — Acquisition: đọc TA/TC

**Code driver:**

- [TA.defineModbusProtocol()](../src/io/openems/edge/bms/drivers/huasu/ta/BmsHuasuTaImpl.java).
- [TC.defineModbusProtocol()](../src/io/openems/edge/bms/drivers/huasu/tc/BmsHuasuTcImpl.java).

| Component/channel | Register driver đọc | Giá trị sau chuyển tại Calculator |
|---|---|---|
| TA.BATTERY_VOLTAGE | 0x0001 | V, scale mV/1000 |
| TA.BATTERY_TEMPERATURE | 0x0002 | °C, raw/10 |
| TA.BATTERY_INTERNAL_RESISTANCE | 0x0003 | µΩ |
| TC.STRING_CURRENT | 0x0003 | A, mA/1000 |
| TC.AMBIENT_TEMPERATURE | 0x0004 | °C, raw/10 |

Driver decode signed-magnitude trước; Calculator không được decode dấu lại lần hai.

Điện áp string hiện được Calculator **cộng điện áp các cell**, midpoint được suy ra từ một nửa giàn. Không nên mô tả chúng là hai channel voltage TC độc lập trong code này.

### Snapshot 2 giây không làm serial 9600 baud đọc nhanh hơn

Nếu một vòng đọc vật lý cần khoảng 15 giây, Calculator chạy mỗi 2 giây có thể nhìn thấy hỗn hợp các channel được cập nhật ở những thời điểm khác nhau. Snapshot immutable đảm bảo người đọc không bị object thay đổi giữa chừng; **không chứng minh toàn bộ cell được đo cùng thời điểm**.

Code đã có current timestamp/quality và retained-current handling. Tuy nhiên cấu trúc cell snapshot chưa có timestamp/scan ID riêng đủ để xác định một full scan đồng nhất. Cải thiện nên thêm `measuredAt`/quality/scan identity theo field hoặc cell và đặt giới hạn skew.

## 8. Chức năng 4 — Calculator tạo calculation snapshot

**File chính:** [ControllerBmsHuasuTcBulkCreatorImpl.java](../src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java).

| Hàm | Trách nhiệm |
|---|---|
| `run()` | Scheduler entry; kiểm soát snapshotIntervalSeconds |
| `calculateNow()` / `calculateExistingString()` | Đọc TC/TA, chuẩn hóa đơn vị, chọn estimator, tính per-cell và aggregate |
| `adaptCurrent()` | Raw A, timestamp, FRESH/RETAINED/MISSING/COMMUNICATION_FAILED/TIMESTAMP_MISSING |
| `estimatorInputs()` | Đọc baseline cache và active event context trong RAM, kiểm tra freshness |
| `prepareEstimatorState()` / `restoreCheckpoint()` | Kiểm tra identity và restore SoC nếu đủ điều kiện |
| `publishSnapshot()` | Tạo object immutable, đổi reference `latestSnapshot` |
| `publishCheckpoint()` | Gửi restart state cho async store khi policy cho phép |
| `latestSnapshot()` | Reader chỉ lấy reference RAM, không tự đo lại |

**Model:** [BmsCalculationSnapshot.java](../src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java) gồm cells, string aggregates, indices extrema, configured cell count, nguồn/current quality, estimator provenance.

### Publish hai tầng snapshot trong RAM

```text
TA/TC Channels
  → Calculator tính các cell và string
  → tạo BmsCalculationSnapshot hoàn chỉnh
  → latestSnapshot = complete
       ├── Calibration worker đọc để đánh giá/lưu event
       └── Monitoring đọc, bổ sung reference, mode, threshold và alarm
            → tạo BmsMonitoringSnapshot
            → publish OpenEMS monitoring channels
            → latestFrame = frame
                 ├── API/UI và Modbus đọc
                 ├── Alarm processor đọc
                 └── History writer đọc để chọn lúc ghi PostgreSQL
```

**Tầng Calculation.** Calculator dựng map cho toàn bộ cell và các số liệu tổng trong một object immutable. Sau khi dựng xong mới gán object vào `volatile latestSnapshot`; `latestSnapshot()` chỉ đọc reference đó. Vì vậy consumer thấy snapshot hoàn chỉnh trước hoặc sau lần gán, không thấy map đang xây dở. Mỗi snapshot có `generation` và `sequence` của nguồn tính toán. Khi cell thiếu dữ liệu, object vẫn có slot cho cell đó cùng availability warning hoặc giá trị giữ lại; tính nguyên tử của object không có nghĩa 110 TA đã được đo đồng thời. Xem [điểm publish calculation](../src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java).

**Tầng Monitoring.** Trong lần chạy của mình, Monitoring đọc một `latestSnapshot()`, lấy reference/context/policy, đánh giá quality, operating mode và alarm rồi dựng `BmsMonitoringSnapshot` immutable. `BmsMonitoringPublisher` trả lại object cũ nếu tất cả input liên quan không đổi; nếu measurement, reference, context, policy, current mapping hoặc trạng thái stale thay đổi thì tạo publication mới. Controller cập nhật monitoring channels rồi gán vào `volatile latestFrame` để các consumer đọc. Nếu Calculator tạm mất nhưng còn measurement cũ, publication mới đánh dấu stale và giữ timestamp đo gốc. Xem [publisher](../src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java) và [điểm publish monitoring](../src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java).

Monitoring giữ hai identity: `sourceGeneration/sourceSequence` chỉ measurement Calculation; `publicationGeneration/publicationRevision` chỉ phiên bản kết quả Monitoring. Cùng một measurement có thể có revision mới khi reference hoặc quality đổi. History writer dùng source identity và cadence để không ghi revision đó thành một measurement vật lý mới; alarm processor vẫn có thể đánh giá publication mới. Xem [kiểm tra source của history writer](../src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java).

`publish` ở cả hai tầng là công bố object mới **trong RAM**, không đồng nghĩa ghi PostgreSQL. Việc lưu monitoring history, calibration sample và SoC checkpoint do các writer riêng quyết định. Sau backend restart, hai `latest...` reference trong RAM mất và phải được tạo lại từ measurement mới; reference event và checkpoint có đường khôi phục riêng từ database.

Các số 0% hợp lệ, không được đồng nhất với unavailable. Không hợp lệ cần null/quality.

### Dấu dòng điện

`rawCurrentA` là dấu của module sau decode; `domainCurrentA` theo mapping:

- domain dương: discharge.
- domain âm: charge.

Mapping config được dùng để chuyển raw → domain. API legacy/Modbus legacy vẫn có raw-current semantics; không được lấy trị tuyệt đối để che lỗi dấu.

## 9. Chức năng 5 — SoC theo từng cell

**Code:** [PerCellSocEstimator.java](../src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSocEstimator.java).

`AUTO` là chế độ baseline-aware mặc định; `BASELINE_V1` là tên tương thích. `LEGACY` giữ engine cũ để tương thích/chẩn đoán. “AUTO” không có nghĩa lúc nào cũng có measured-capacity baseline; thiếu reference vẫn phải dùng fallback và ghi provenance.

### Khi baseline có đủ dữ liệu

```text
deltaAh = domainCurrentA × elapsedSeconds × estimatorTimeScale / 3600
SoC_cell = clamp(previousSoC - deltaAh / measuredCellCapacityAh × 100, 0, 100)
```

Ví dụ minh họa, không phải dữ liệu đọc từ event #42:

- Cell A có measured capacity 180 Ah.
- Discharge 20 A trong 60 giây thực, timeScale=1.
- deltaAh=0,3333 Ah → giảm khoảng 0,1852 điểm %.
- timeScale=60 → cùng 60 giây thực đại diện một giờ, giảm khoảng 11,1111 điểm %.

Vì mỗi cell có capacity khác nhau, cùng dòng điện sẽ làm cell capacity thấp giảm SoC nhanh hơn. Điều này **không đảm bảo** cell 1 luôn về 0 đầu tiên nếu initial SoC khác nhau hoặc cell 1 không có capacity thấp nhất.

### Những nhánh xử lý

| Điều kiện | Cách xử lý |
|---|---|
| Chưa có baseline | Voltage fallback; đánh dấu estimated |
| Có baseline nhưng chưa có state hoặc đổi reference | Bootstrap từ voltage rồi bắt đầu state mới |
| Timestamp dòng điện lặp lại nhưng current được truyền là usable | Nhánh pure estimator giữ SoC; không tích phân hai lần. Xem caveat wiring bên dưới |
| Current mất/không hợp lệ hoặc gap quá dài | Fallback theo policy estimator, không giả vờ có đầy đủ dữ liệu dòng điện |
| Stable float đủ cửa sổ và input hợp lệ | Re-anchor 100% theo điều kiện implementation |
| Có state và current mới hợp lệ | Coulomb counting |
| Kết quả ngoài miền | Clamp [0,100] |

**Chưa nên đồng nhất 2,3 V/cell ngay lập tức với 100%.** Nhánh stable float còn kiểm tra dòng điện, thời gian và reference. Trong quá trình discharge, voltage thấp không tự động ghi đè coulomb counting ở mỗi sample.

Current integration hiện dùng current của measurement mới cho interval vừa qua; discharge monitor dùng trung bình hai đầu mút. Hai cách này cần được ghi rõ, không gọi chung là cùng một thuật toán.

### Voltage fallback hiện chưa dùng per-cell curve đã đo

Tại [Calculator dòng 436](../src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), `voltageFallback` gọi [SoCEngine.initialSoCFromVoltage()](../src/io/openems/edge/bms/controllers/calculation/legacy/SoCEngine.java). Công thức là tuyến tính giữa Vcutoff và Vfloat cấu hình:

`fallbackPct = clamp((Vcell − Vcutoff) / (Vfloat − Vcutoff) × 100, 0, 100)`.

Nó **không lookup calibration_curve_point của từng cell**. Tên method result `BASELINE_VOLTAGE_BOOTSTRAP` chỉ nói bootstrap khi có reference mới, không chứng minh voltage fallback đã dùng Vcurve baseline. Đây là phần cần bổ sung nếu yêu cầu là re-estimate theo đường đặc tính đo của mỗi cell.

### Retained current: pure function và wiring hiện có khác biệt đáng chú ý

`adaptCurrent()` đánh dấu timestamp lặp là `RETAINED`; Calculator đặt `hasCurrent=true` chỉ khi quality là `FRESH`. Trong `PerCellSocEstimator.update()`, nhánh `!currentUsable` nằm **trước** kiểm tra timestamp trùng và sẽ dùng voltage fallback khi có fallback hợp lệ.

Vì vậy qua đường wiring thực tế, một cycle chưa có current mới có thể fallback voltage, thay vì chỉ giữ SoC như nhánh duplicate của pure estimator. Đây là **rủi ro suy ra từ code**, cần test tích hợp TA/TC chậm hơn calculator. Thiết kế nên phân biệt rõ “chưa có sample mới nhưng dữ liệu trước còn hợp lệ” với “current thật sự mất/stale”: trường hợp đầu giữ state, trường hợp sau mới dùng fallback theo policy.

## 10. Chức năng 6 — SoH theo từng cell và cả giàn

**Code:** [PerCellSohResolver.java](../src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSohResolver.java).

Thứ tự ưu tiên hiện tại:

1. Có baseline hợp lệ đã completed/approved:
   `SoH_cell = clamp(measuredCellCapacityAh / ratedCapacityAh × 100, 0, 100)`.
2. Chưa có baseline hợp lệ, Initial Baseline đang discharge:
   - Cell đã cutoff: dùng capacity endpoint/rated, quality **PROVISIONAL**.
   - Cell chưa cutoff: ước lượng từ R, quality **PROVISIONAL**, note đang calibration.
3. Chưa có reference/event: ước lượng R, quality **ESTIMATED**, nhắc làm Initial Baseline.
4. Có baseline object nhưng thiếu capacity hợp lệ: **UNAVAILABLE**, không trình bày như số đo authoritative.

Nhánh R gọi [SoHEngine.java](../src/io/openems/edge/bms/controllers/calculation/legacy/SoHEngine.java):

```text
Nếu R <= Rnew và input hợp lệ: 100%
Nếu R > Rnew: exp(-0.55 × (R/Rnew - 1)) × 100%
```

Đây là heuristic trong code, **không phải measured-capacity SoH** hay công thức được báo cáo này xác nhận cho mọi VRLA.

### Hai điều cần sửa/chốt về semantics

- `PerCellSohResolver` đang chia capacity baseline cho **ratedCapacityAh truyền từ config hiện tại**. Nếu đổi rated capacity sau phê duyệt, SoH thay đổi dù event không đổi. Đề xuất khóa denominator vào reference/event, giữ config mismatch warning.
- [StringEstimatorAggregation.java](../src/io/openems/edge/bms/controllers/calculation/estimator/StringEstimatorAggregation.java) hiện chọn **minimum valid cell** cho cả string SoC và SoH trong baseline-aware mode; legacy lấy average. Vì vậy “Battery SoH” và “Battery SoH min” có thể giống nhau. Nếu yêu cầu Battery SoH là trung bình, phải đặt riêng `averageCellSohPct` và `minimumCellSohPct`, không chỉ đổi label.

Dataset hiện vẫn có `cellCapacityReferences`; Calculator lấy capacity và tự tạo SoH. Nếu muốn reference trả sẵn SoH, nên **thêm** `measuredSohPct` cùng denominator/provenance, không bỏ measured capacity vì coulomb counting vẫn cần nó.

## 11. Chức năng 7 — Lưu và restore SoC sau restart

**Đường ghi:**

```text
Calculator.publishCheckpoint()
 → SocEstimatorCheckpointStore.publish()
 → AsyncSocEstimatorCheckpointStore (RAM pending, coalesce theo string)
 → executor riêng
 → SocEstimatorCheckpointRepository.save()
 → UPSERT bms.soc_estimator_checkpoint
```

**Code:**

- [SocEstimatorCheckpointStore.java](../src/io/openems/edge/bms/contracts/calculation/SocEstimatorCheckpointStore.java): interface, không tự ghi SQL.
- [AsyncSocEstimatorCheckpointStore.java](../src/io/openems/edge/bms/controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java): queue/cache/executor.
- [SocEstimatorCheckpointRepository.java](../src/io/openems/edge/bms/controllers/calculation/checkpoint/persistence/SocEstimatorCheckpointRepository.java): SQL.
- [SocEstimatorCheckpointValidator.java](../src/io/openems/edge/bms/controllers/calculation/checkpoint/SocEstimatorCheckpointValidator.java): kiểm tra restore.
- [SocEstimatorCheckpoint.java](../src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java): cấu trúc state.

### Dữ liệu được lưu

Một row cho mỗi string, không append lịch sử SoC. `cell_state` JSONB có key theo cell index; mỗi cell:

```json
{
  "socPct": 72.0,
  "currentMeasuredAt": 1789000000000,
  "referenceIdentity": "<identity do estimator tạo>"
}
```

Ví dụ trên chỉ minh họa shape. Nó **không** chứa đầy đủ V/T/R như calibration `latest_measurement`.

Policy `PERSIST_DATABASE` bật lưu; default `DISABLED` trong calculator config. Lifecycle có đường truyền policy từ string configuration. Store chỉ persist khi đủ reference/state theo guard, không phải chỉ bật policy là mọi fallback đều lưu.

### Restore thực tế hiện tại

1. Async store đọc checkpoint DB vào cache lúc activate.
2. Calculator có baseline/current hợp lệ thì thử restore.
3. Validator kiểm tra schema/string/cell count/reference identity và gap.
4. Khoảng cách thời gian phải dương và không vượt `estimatorMaximumGapSeconds`.
5. Restore giữ timestamp dòng điện cũ; update tiếp theo có thể tích phân khoảng ngắt bằng current mới nếu gap nằm trong giới hạn.
6. Gap quá dài hoặc identity không khớp → không restore state đó, bootstrap lại.

**Popup giữ nguyên / extrapolate / estimate voltage đã thảo luận trước chưa có trong đường code này.** Không được mô tả nó là đã implement.

### Cải thiện thiết kế restart

Nên tách rõ:

- Restore last SoC không đồng nghĩa đã biết điện lượng lúc tắt máy.
- Sau restore, tiếp tục tích phân từ measurement mới, không tự cộng downtime nếu chưa chấp nhận assumption.
- Nếu người dùng chọn hiệu chỉnh sau: ghi `decisionId`, downtime interval, before/after, method, reference; áp dụng một lần rồi checkpoint.
- Bổ sung retry load khi database hồi phục; hiện load chủ yếu ở activation, và restore có thể đánh dấu đã thử trước khi checkpoint cache sẵn sàng.
- Thêm metric last checkpoint persisted/lag/error để UI biết 72% trong RAM đã thực sự được lưu chưa.

## 12. Chức năng 8 — Monitoring tạo operational snapshot

**Code:** [ControllerBmsMonitoringImpl.java](../src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java) → [BmsMonitoringPublisher.java](../src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java) → [BmsMonitoringEvaluator.java](../src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringEvaluator.java).

### Các input

| Input | Đến từ đâu | Mục đích |
|---|---|---|
| Measurement + per-cell estimate | Calculator.latestSnapshot() | Live V/I/T/R/SoC/SoH |
| Initial baseline reference | Reference provider/cache | R baseline, Ifloat, capacity, recovery float/Voc |
| Active calibration context | Calibration worker/provider | Đang charge/discharge/float/Voc, current limit |
| Monitoring policy | Monitoring Config | Các threshold tĩnh, deadband, tolerance, stale timeout |
| Current mapping | Monitoring config | Chuẩn hóa chiều charge/discharge |

### Các bước

1. Giữ nguyên calculation snapshot trong monitoring snapshot.
2. Xác định freshness/source quality.
3. Resolve operating mode.
4. Tạo applied thresholds, tính instantaneous alarm conditions/details.
5. Tạo 17 số liệu monitoring, reference identity, context và provenance.
6. Publish một immutable reference cho consumer.

**Model:** [BmsMonitoringSnapshot.java](../src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java). API provider hiện còn tên method `latestFrame()`; đó là tên cũ của method, không có nghĩa là tồn tại một database table “frame”.

### Source identity khác publication identity

- `sourceGeneration/sourceSequence`: bản calculation measurement.
- `publicationGeneration/publicationRevision`: lần publication operational.

Reference/context/quality đổi dù measurement không đổi vẫn cần publication mới. History không được coi đó là sample vật lý mới. Alarm processor dùng publication để đánh giá lại context/quality; debounce nên có quy tắc riêng cho observation mới.

Khi stale, Publisher giữ timestamp đo cũ và đánh dấu stale, không đổi timestamp cũ thành “now” để làm nó trông như measurement mới.

### Thiếu baseline

Có measurement vẫn publish live snapshot. Alarm cần R/Ifloat baseline phải **UNAVAILABLE** khi thiếu input, không được clear giả. Operating mode thiếu bằng chứng có thể UNKNOWN.

## 13. Chức năng 9 — Operating mode và alarm tức thời

### Operating mode

[BmsOperatingModeResolver.java](../src/io/openems/edge/bms/controllers/monitoring/BmsOperatingModeResolver.java) dùng current đã chuẩn hóa, active process và baseline float target:

- Current đủ dương → DISCHARGING.
- Current đủ âm → CHARGING hoặc FLOAT nếu gần float target.
- Trong deadband → FLOAT/IDLE khi đủ evidence; thiếu reference float có thể UNKNOWN.
- Stale/mất current → UNKNOWN kèm quality.
- Active process cung cấp ngữ cảnh, nhưng không được bỏ qua mâu thuẫn chiều dòng điện.
- Có stabilization window; mode candidate không phải confirmed ngay lập tức.

Float target ở đây dựa measurement recovery float của reference. Điều kiện re-anchor 100% của Calculator dùng cấu hình/tolerance riêng. Hai cơ chế này chưa hoàn toàn chung policy.

### 12 alarm hiện có trong Monitoring evaluator

| Alarm | Input và điều kiện chính trong code |
|---|---|
| Low Cell Voltage | Vcell thấp hơn 85% average cell voltage |
| High Cell Voltage | Vcell cao hơn 115% average cell voltage |
| Battery Voltage Low | String V < configured low, default 200 V |
| Battery Voltage High | String V > configured high, default 242 V |
| Cell Resistance | Rcell > 1,25 × Rcell baseline recovery float |
| Cell Temperature | Tcell > Tavg +4°C hoặc > Tambient +6°C |
| Float Charge Overcurrent | Khi FLOAT, current magnitude > 3 × float baseline evidence |
| Charge Overcurrent | Khi CHARGING/FLOAT, vượt limit process; fallback rated baseline ×0,2 |
| Low SoC | String SoC < configured limit, default 70% |
| High Ambient Temperature | Tambient > configured limit, default 40°C |
| Midpoint Voltage | abs(Vmid − Vstring/2) > 2 V |
| Sensor/Module Failure | Communication/missing/stale/quality/cell completeness |

Đây là thresholds instantaneous; recovery của occurrence có hysteresis ở lớp sau. Không áp dụng công thức MON-08 ESS vào BMS.

Float OC và Charge OC **có thể cùng raise**, đúng với yêu cầu đã thảo luận. Hai alarm không loại trừ nhau.

Điểm cần cải thiện: evaluator hiện chặn các alarm không phải sensor nếu current không FRESH, kể cả alarm voltage/temperature. Nên đánh giá availability theo input của từng rule; retained current không tự động làm voltage vừa đo mất hiệu lực.

## 14. Chức năng 10 — Alarm lifecycle, history và UI

**Code:** [MonitoringAlarmProcessor.java](../src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java) → [AlarmConditionResolver.java](../src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java) → [AlarmLifecycleStateMachine.java](../src/io/openems/edge/bms/controllers/alarms/AlarmLifecycleStateMachine.java) → [MonitoringAlarmStore.java](../src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java).

### Từ condition thành occurrence

```text
Snapshot condition
 → resolve input + threshold + hysteresis
 → state machine theo (string, alarmType, subject)
 → PENDING_RAISE → ACTIVE → PENDING_CLEAR → INACTIVE
 → persist state + occurrence + transition cùng transaction
```

- `monitoring_alarm_processor_state`: lần publication/source đã xử lý.
- `monitoring_alarm_state`: counter và state hiện tại.
- `monitoring_alarm_occurrence`: một lần phát sinh, không phải một row mỗi giây.
- `monitoring_alarm_transition`: các thay đổi của occurrence.

[AlarmLifecyclePolicy.java](../src/io/openems/edge/bms/controllers/alarms/AlarmLifecyclePolicy.java) hiện version 2:

- Phần lớn rule cần 3 observation raise, 3 clear.
- Sensor failure raise 1, clear 3.
- Tất cả default `latching=false`: đủ điều kiện recovery thì tự clear.
- Code/DB/API acknowledge vẫn còn để compatibility; không có nghĩa operator luôn phải acknowledge.
- Thiếu input → SUSPENDED/giữ confirmed state, không chứng minh đã recovery.

### Ba trạng thái người dùng cần phân biệt

1. **Đang active với data mới:** mới xác nhận còn vi phạm.
2. **Last known active:** lần gần nhất vi phạm, hiện chưa đủ data để xác nhận recovery.
3. **Cleared:** có observation hợp lệ chứng minh hồi phục theo policy.

Mất module không được làm voltage alarm “clear”, nhưng UI cũng không nên trình bày last-known như vi phạm vừa đo.

### API/UI

[BmsMonitoringJsonApi.java](../src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java):

- `bms.monitoring.get`: compatibility API cho full operational snapshot trong RAM.
- `bms.monitoring.alarms.list`: occurrence và transition persistent.
- `bms.monitoring.alarms.acknowledge`: action persistent, vẫn có endpoint.

FE hiện lấy live string/cell cùng metadata mode/reference/quality từ
`bms.strings.getData`; Dashboard, String Detail và Alarm Monitor lấy alarm
authoritative từ `bms.monitoring.alarms.list`. `includeCleared=false` trả
occurrence còn mở; `conditionActive=true` mới là điều kiện đang kích hoạt.

[AlarmMonitorPage.svelte](../../../maxicom-frontend/src/lib/features/bms/AlarmMonitorPage.svelte) refresh 15 giây. Việc gộp nhiều sensor failures trong UI không làm chúng biến thành một measurement. Nếu muốn chỉ một occurrence “module failure/string”, cần thống nhất subject key ở backend và giữ affected cells trong details, không chỉ gộp giao diện.

Rủi ro cần test thêm: nếu bản thân Monitoring provider biến mất hoàn toàn, processor hiện không có frame để đánh giá. Cần supervisor/heartbeat riêng nếu muốn raise “monitoring service missing”.

## 15. Chức năng 11 — Monitoring history và retention

**Code:** [MonitoringHistoryWriter.java](../src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java), [MonitoringHistoryPolicy.java](../src/io/openems/edge/bms/controllers/history/MonitoringHistoryPolicy.java), [MonitoringHistoryStore.java](../src/io/openems/edge/bms/controllers/history/persistence/MonitoringHistoryStore.java).

### Chu kỳ mặc định trong source

| Hoạt động | Giá trị |
|---|---|
| Worker đọc provider | Mỗi 5 giây |
| Raw cadence | 30 giây, cấu hình được; policy có giới hạn tối thiểu 15 giây |
| Maintenance/rollup | Mỗi 300 giây |
| Raw retention | 30 ngày |
| 5-minute retention | 365 ngày |
| Hourly retention | 1825 ngày |

Đây là default code, không phải kết quả đọc effective Felix config.

### Một hàng raw tạo như thế nào?

1. Lấy snapshot provider.
2. Dedupe source generation/sequence.
3. Resolve string UUID, khóa history state.
4. Kiểm tra ordering và khoảng thời gian từ lần persist trước.
5. Đủ cadence → INSERT `monitoring_raw`, update watermark.
6. Chưa đủ → chỉ cập nhật trạng thái cần thiết, không tạo row raw.
7. Publication mới nhưng source cũ không nhân đôi measurement.

`monitoring_raw` hiện lưu **17 metric cấp string**, reference/context/quality/alarm mask. **Không lưu V/T/R/SoC/SoH từng cell xuyên suốt vận hành.**

### Tạo monitoring_5m và monitoring_hourly

Cả hai được dựng **trực tiếp từ raw** trong bucket đã đóng:

- min/max/avg/count cho từng metric; null không phải 0.
- `sample_count`: số raw rows; mỗi metric có thể có count khác nhau.
- `alarm_mask_or`: bit nào từng xuất hiện trong raw bucket.
- `mixed_reference`: bucket có nhiều reference identity.
- Last mode/reference chỉ là đại diện cuối bucket, không chứng minh cả bucket dùng cùng reference.

Hourly hiện **không** là average của các average 5 phút. Nếu sau này đổi sang hourly từ 5m, phải dùng weighted average theo count.

Retention nghĩa là xóa row cũ vượt cửa sổ tương ứng sau rollup. Nó **không áp dụng cho calibration_sample** trong worker history này.

### Cải thiện

- Raw sampling 30 giây có thể bỏ qua alarm ngắn giữa hai samples; alarm occurrence history mới là nguồn audit đầy đủ hơn, không dựa mỗi alarm_mask_or.
- SQL rollup duyệt raw và bỏ bucket đã tồn tại; nên benchmark khi dữ liệu nhiều, thêm watermark/range bound.
- Quy định late arrival: bucket đã insert không được update lại bởi `ON CONFLICT DO NOTHING`; cần policy nếu chấp nhận data đến muộn.
- Muốn 15 GB/5 năm phải đo actual row/index/TOAST sizes và workload; không hứa dung lượng chỉ từ số bảng.
- History read API cho monitoring_* chưa có trong các endpoints đã inventory; CSV FE hiện còn dùng REST legacy.

## 16. Chức năng 12 — Calibration: event, stage, process

**Các lớp chính:**

| File | Vai trò |
|---|---|
| [CalibrationJsonApi.java](../src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java) | JSON-RPC, auth, request/response |
| [CalibrationEventService.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java) | Orchestration dịch vụ và lifecycle |
| [CalibrationEventStore.java](../src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java) | Transaction, locking, SQL, audit, publication |
| [CalibrationEventWorker.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java) | Poll event đang chạy, đọc calculation snapshot, evaluate |
| [CalibrationProcessDefinition.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationProcessDefinition.java) | Định nghĩa stage/process/sampling policy |
| [CalibrationActionPolicy.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationActionPolicy.java) | Allowed actions/blockers |
| [CalibrationManualEvidencePolicy.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationManualEvidencePolicy.java) | Evidence hợp lệ theo stage |
| [CalibrationMeasurementValidator.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java) | Đủ field, freshness, current/quality |
| [CalibrationStageMonitor.java](../src/io/openems/edge/bms/controllers/calibration/monitors/CalibrationStageMonitor.java) | Contract monitor pure logic |

### Hiểu ba cấp bằng ví dụ

- Event: “Initial Baseline của giàn str1 ngày X”.
- Stage: “RECHARGE”.
- Process: “RECOVERY_BOOST_CHARGE”.
- Attempt: “lần chạy thứ 2 của process đó sau redo”.

Một UI step không nhất thiết tương ứng một stage database. Initial Baseline hiển thị 6 bước nhưng backend có 10 stages; đừng join bằng số “Step 4” trên UI.

### Create/start/action

- `create()`: row event DRAFT, cấu hình event snapshot.
- `start()`: expectedEventVersion + khóa event; tạo/activate workflow theo contract.
- `startProcess()`, `completeProcess()`: state authoritative của backend.
- `appendEvidence()`: lưu bằng chứng, validate stage và sample liên quan.
- `executeAction()`, `redoStage()`: kiểm tra allowed action/version, audit; attempt tránh lẫn sample cũ/mới.
- `persistWorkerEvaluation()`: khóa event, kiểm tra process/attempt, dedupe, cập nhật checkpoint và lựa chọn history.

`eventVersion` bảo vệ command concurrent; `measurementRevision` phục vụ refresh measurement. Không dùng snapshotSequence thay expectedEventVersion.

## 17. Initial Baseline — flow database theo từng process

Các stage backend:

```text
PREREQUISITES → INITIAL_CHARGE → PRE_DISCHARGE_FLOAT → WAITING_FOR_LOAD
 → DISCHARGE → LOAD_DISCONNECT → RECHARGE → POST_RECHARGE_FLOAT
 → BASELINE_CAPTURE → COMPLETION
```

| Stage/process | Monitor/logic | Bảng chính thay đổi |
|---|---|---|
| PREREQUISITES | Manual/action policy | event, stage, manual_evidence, transition |
| INITIAL_CHARGE / boost | ChargeStageMonitor | process + process_runtime + final sample/cell_sample khi policy thỏa |
| INITIAL_CHARGE / float settlement | FloatChargeStageMonitor | process_runtime, final measurement, process transition |
| PRE_DISCHARGE_FLOAT / cooldown | CooldownStageMonitor | process_runtime, final sample |
| WAITING_FOR_LOAD | Manual evidence và versioned action | manual_evidence, stage/transition; không tự tạo curve |
| DISCHARGE / controlled discharge | DischargeStageMonitor | common runtime + discharge runtime + samples/reasons/crossings/curve |
| LOAD_DISCONNECT | Xác nhận ngắt tải | manual_evidence, stage/transition |
| RECHARGE / recovery boost | ChargeStageMonitor | process_runtime, final sample |
| POST_RECHARGE_FLOAT / recovery float stabilization | FloatChargeStageMonitor + evidence | runtime, final sample/cells, IR/Ifloat/midpoint/ripple evidence |
| BASELINE_CAPTURE / VOC | VocBaselineMonitor | runtime, final sample/cells/current, xác nhận evidence |
| COMPLETION | Validate và hoàn tất/phê duyệt | event status/approval/final result, transition/report |

Các process charge/float/cooldown/Voc không dùng discharge runtime/cutoff/curve tables. Chúng có common runtime khi được định nghĩa là process.

Việc user tick checkbox chỉ tạo bằng chứng/hành động theo API; không được tự đổi process trên FE. Nếu backend không cho COMPLETE_STAGE phải trả blocker rõ, ví dụ cần revalidation.

## 18. Controlled discharge — từng lần measurement đi đâu?

**Monitor:** [DischargeStageMonitor.java](../src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java).
**Persistence:** [persistWorkerEvaluation()](../src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java).
**Cadence:** [CalibrationDischargeSampling.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationDischargeSampling.java).

```text
calculation snapshot mới
 → validate current/quality/order/attempt
 → tính deltaAh, rawUsedAh, rated DOD, per-cell crossing, safety
 → UPSERT calibration_process_runtime
      latest_measurement = full string + cells của measurement mới nhất
      checkpoint_data = state chung của monitor
 → UPSERT calibration_discharge_runtime
      per_cell_state + Ah + crossing count + safety
 → nếu interval/trigger:
      INSERT calibration_sample
      INSERT calibration_cell_sample × số cell
      INSERT calibration_sample_reason × các lý do
 → cell mới đạt cutoff:
      INSERT calibration_cell_cutoff_crossing
 → tất cả cell đạt cutoff an toàn:
      complete discharge process
      publish calibration_curve_version + calibration_curve_point
```

### Capacity và sampling

- Current tích phân trapezoid: trung bình hai current hợp lệ, nhân interval/time scale.
- Measurement generation đổi: re-anchor, không tự tích phân xuyên khoảng không biết.
- Rated DOD = raw discharged Ah / rated reference Ah ×100.
- Mốc 5% dựa rated capacity. 200 Ah tương ứng 10 Ah, nhưng không cấu hình thêm một trigger “10 Ah” độc lập.
- Periodic sample mặc định 30 giây thực; demo x60 mặc định 2 giây thực.
- Ngoài periodic còn quality change, milestone, cutoff, safety, final.
- “CONTINUOUS” là tên sampling policy của process; không có nghĩa INSERT sample ở mọi poll 1 giây.

### Hai checkpoint là hai bảng, không phải hai bản sample history

Schema vẫn còn `calibration_sample.soc_pct`, `calibration_cell_sample.soc_pct/soh_pct` và cột estimates trong curve points để compatibility. Writer Initial Baseline hiện bỏ các derived estimates này khi lưu samples/curve; cột tồn tại nhưng không phải nguồn SoH authoritative. Capacity endpoint và reference mới là nguồn để Calculator tính SoH. Không được đọc một cột nullable cũ rồi kết luận baseline không có kết quả.

`calibration_process_runtime` chứa full `latest_measurement`: V/I/T/R từng cell và string. Đây là measurement cuối để phục hồi/hiển thị.

`calibration_discharge_runtime` **có cột `per_cell_state`** trong DB hiện đọc. Nó giữ state nhỏ theo cell như last voltage, last raw Ah và crossing/capacity. Nó không thay thế latest_measurement.

Khóa cả hai là `(calibration_process_id, attempt_number)`; discharge runtime FK vào common runtime. Hai attempts có hai runtime rows là bình thường; chỉ attempt đủ điều kiện mới có curve version.

### Cutoff endpoint

Implementation hiện dùng **cellVoltage <= Vcutoff**, không nội suy endpoint. Giữ capacity của sample đầu đạt điều kiện; mẫu tiếp theo không ghi đè capacity đã chốt.

Curve vẫn giữ provenance sample. Các cột `before_sample_id`/`interpolation_fraction` nullable còn trong schema không chứng minh endpoint đang nội suy.

Safe usable capacity string là endpoint cell yếu nhất; all-cells endpoint là mức Ah khi cell cuối cùng đạt cutoff. Hai số này phục vụ mục đích khác nhau, không được dùng all-cells endpoint để giả rằng giàn luôn sử dụng an toàn đến đó.

### Safety

Safety floor là logic riêng cutoff. Khi trigger, monitor latch/freeze state theo policy và yêu cầu operator stop/confirm; không coi safety trigger là hoàn tất baseline hợp lệ. Chỉ dữ liệu demo/thiết bị phù hợp mới dùng luồng all-cells. Software warning không thay bảo vệ phần cứng.

### Vcurve và nhiệt độ

Curve version được dựng từ **sample đã lưu**, không lấy ngẫu nhiên snapshot calculator lúc publish. Rated milestone và normalized actual DOD là hai trục khác nhau:

`actualDOD_cell = dischargedAh_at_point / measuredCellCapacityAh ×100`.

Kc trong [CapacityTemperatureFactor.java](../src/io/openems/edge/bms/controllers/calculation/CapacityTemperatureFactor.java) là capacity correction, Kc(25°C)=1, hỗ trợ khoảng 5–45°C với nội suy. Không tự biến nó thành voltage correction hay dùng hệ số Vfloat để chuẩn hóa Vcurve. Thiết kế 6-month về trục Ah25/partial curve cần triển khai riêng; hiện chưa nên nói mọi curve point đã được chuẩn hóa về 25°C.

## 19. Monthly Inspection — không phải full discharge

Workflow: `PREREQUISITES → MONTHLY_INSPECTION → COMPLETION`.

[InspectionStageMonitor.java](../src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java) đánh giá point-in-time: field completeness, current float, midpoint, ambient, so sánh current với monthly trước khi có đủ reference.

Hiện có kiểm tra ambient <=33°C và relative float-current deviation <=30% trong monitor; đây là policy Monthly, khác threshold High Ambient 40°C của Monitoring alarm.

**Không dùng** các bảng cutoff/curve version/curve points để tạo baseline capacity mới.

Quan trọng: định nghĩa process hiện tập trung Initial/SIX_MONTH; Monthly không được tạo bộ process giống discharge. Với stage không có process ID, worker/store dùng runtime ở stage properties. Vì vậy mục tiêu “mọi process/stage đều có common process_runtime” **chưa đạt hoàn toàn**.

Nếu muốn thống nhất, nên định nghĩa một process inspection rõ ràng rồi migrate runtime contract có version; không tùy tiện chuyển JSON cũ sang table mới trong lúc chỉ sửa UI.

### Trạng thái 6-month trong source hiện tại

Đã có enum `SIX_MONTH_INSPECTION` và nhánh process definition tương tự Initial Baseline. Tuy nhiên [CalibrationEventConfiguration](../src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java) hiện nhóm Monthly/Six-month cùng validation không cho định nghĩa discharge plan; loader realtime reference cũng chỉ nhận `INITIAL_BASELINE`. Như vậy chưa có end-to-end 6-month partial-discharge → estimate full curve/capacity → approve → realtime reference. Không nên coi việc có enum/stages là chức năng đã hoàn tất.

## 20. Chức năng 13 — Tạo InitialBaselineReferenceDataset

**Đường đọc:**

```text
calibration_active_baseline (string → event/curve)
 → event phải INITIAL_BASELINE + COMPLETED + approved
 → curve_version + curve_point + cutoff_crossing + sample chứng cứ
 → recovery float FINAL_SNAPSHOT + per-cell IR
 → VOC FINAL_SNAPSHOT + cells/current
 → evidence Ifloat/midpoint/ripple no-load/loaded
 → validate identity, cell completeness, integrity/content hash
 → immutable InitialBaselineReferenceDataset
 → cache RAM → Calculator và Monitoring
```

**Code:** [InitialBaselineReferenceDatasetService.java](../src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java), [InitialBaselineCurveIntegrity.java](../src/io/openems/edge/bms/controllers/calibration/InitialBaselineCurveIntegrity.java), [InitialBaselineReferenceCache.java](../src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceCache.java).

`loadApprovedByEventId()` dùng để đọc một event xác định; `loadActiveByStringKey()`/`loadAllActive()` dùng active pointer. Cache refresh 30 giây ngoài scheduler.

Content hash là dấu nhận dạng nội dung curve canonical để phát hiện tham chiếu không còn khớp. **Không phải chữ ký số chống sửa DB bởi người có toàn quyền.** Dataset đọc curve_point; cũng đối chiếu samples nguồn nhằm bảo đảm provenance, không có nghĩa thay curve bằng tính toán live mới.

### Rủi ro promotion sớm trong code hiện tại

[publishReferenceCurve()](../src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java) vừa tạo curve vừa update active pointer **ngay cuối discharge**. Event còn recovery/Voc/completion mới được approved. Trong khi loader [InitialBaselineReferenceDatasetService.java](../src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java) chỉ nhận completed/approved.

Hệ quả suy ra:

- Pointer mới có thể trỏ tới candidate chưa usable.
- `loadAllActive()` load tất cả string trong một lần; một event không hợp lệ có thể làm fail cả refresh.
- Cache giữ dataset cũ; restart mất RAM thì không còn cách giữ reference cũ từ cache.
- Calculator có giới hạn tuổi cache, Monitoring hiện không kiểm tra cùng cách.

**Đề xuất ưu tiên cao:** publish candidate curve ở cuối discharge nhưng chỉ đổi active reference trong transaction completion/approval; pointer cũ phải tiếp tục dùng được. Cache refresh cô lập lỗi từng string.

## 21. Chức năng 14 — Telemetry API, Health Monitor và Modbus

### Health Monitor hiện gọi gì?

[BmsDashboardPage.svelte](../../../maxicom-frontend/src/lib/features/bms/BmsDashboardPage.svelte):
15 giây → `getBmsDashboardSnapshot()` → list strings + getData/readiness từng string.

[bms-api.ts](../../../maxicom-frontend/src/lib/services/bms-api.ts) → `bms.strings.getData`.
Backend [BmsStringDataReader.java](../src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java) đọc **monitoring.calculationSnapshot()** cho measurement, calculator chỉ để diagnostics.

Vì vậy measurement đã đi qua Monitoring provider. `bms.strings.getData` hiện trả thêm
`monitoring` metadata từ cùng snapshot, nhưng không lặp lại toàn bộ measurement/cell
trong object đó. Raw-current compatibility vẫn còn.

**Alarm trên Health Monitor:** [statusFor()](../../../maxicom-frontend/src/lib/features/bms/BmsDashboardPage.svelte)
dùng `bms.monitoring.alarms.list` làm nguồn persisted occurrence, không còn tự so
V/T/R với string config. Nếu API alarm lỗi, trạng thái là unavailable; khi telemetry
stale, alarm đang active được ghi rõ là last known. FE hiện không so
`processorCheckpoint` với revision của `getData.monitoring` và không hiển thị
trạng thái đồng bộ giữa hai API.

### Modbus

[ControllerBmsModbusTcpImpl.java](../src/io/openems/edge/bms/controllers/modbus/ControllerBmsModbusTcpImpl.java) phục vụ FC4 read-only. [BmsModbusProcessImage.java](../src/io/openems/edge/bms/controllers/modbus/BmsModbusProcessImage.java) giữ một monitoring snapshot reference cho mỗi request; không trộn giữa các lần publication trong một request.

Hai register contracts:

| Contract | Code | Semantics |
|---|---|---|
| Legacy per-cell/string | [BmsModbusRegisterMapper.java](../src/io/openems/edge/bms/controllers/modbus/BmsModbusRegisterMapper.java) | Cell IR/V/T/SoC/SoH và aggregate; raw current; sentinel cũ |
| Monitoring 6001–6134 | [BmsMonitoringModbusMap.java](../src/io/openems/edge/bms/model/monitoring/BmsMonitoringModbusMap.java) | Version/quality/source/reference/12 alarm flags/17 measurement |

Monitoring measurement là signed 32-bit hai word, MSW trước:

- Battery/midpoint V ×100.
- Current A ×100.
- Cell V ×1000.
- Resistance µΩ ×1.
- Temperature ×10.
- SoC/SoH % ×100.
- Remaining hours ×100.

Legacy string voltage tại 3401 scale ×1000 trong một word; range/scaling này cần compatibility review khi giàn >65,535 V. Không thay address/scale âm thầm; nên ưu tiên contract monitoring versioned cho consumer mới.

Alarm flags của Modbus/monitoring snapshot là **instantaneous evaluation**, không phải occurrence đã debounce trong DB. Cần ghi rõ khác biệt hoặc bổ sung block confirmed alarms nếu bên ngoài yêu cầu cùng trạng thái với Alarm Monitor.

## 22. Chức năng 15 — Email alerts

[EmailAlertServiceImpl.java](../src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java) hiện:

1. Bind các `BmsStringCalculator`.
2. Timer mỗi 15 giây đọc calculation snapshot.
3. Kiểm tra missing/stale và threshold tĩnh từ string repository.
4. Dedupe/reminder/recovery theo event identity.
5. SMTP gửi qua [SmtpEmailTransport.java](../src/io/openems/edge/bms/controllers/email/SmtpEmailTransport.java).
6. Lưu trạng thái gần nhất qua repository vào `email_alert_event`.

API `bms.email.get/save/test/status`; settings/credential ở ConfigAdmin, API che mật khẩu.

**Không đọc monitoring_alarm_occurrence.** Không có cùng debounce, reference thresholds và event identity với 12 alarm monitoring. Điều này có thể làm Email báo khác Alarm Monitor dù mỗi phần đang chạy đúng logic riêng.

Đề xuất: Email subscribe/outbox từ transitions alarm đã confirmed, cấu hình subscription theo alarm type; lưu delivery attempt riêng để retry. Không tạo một thread không giới hạn cho mỗi cell event khi nhiều alarm phát sinh đồng thời.

## 23. Chức năng 16 — Discharge tool cũ

[DischargeCalibrationService.java](../src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java) có worker riêng mỗi 1 giây, đọc Calculator và ghi `discharge_event/discharge_sample`. [VoltageSocCurveRepository.java](../src/io/openems/edge/bms/controllers/discharge/persistence/VoltageSocCurveRepository.java) và service dùng `soc_voltage_curve`.

API thuộc `bms.tools.discharge.*`, không phải `bms.calibration.*`.

Đây không chỉ là table legacy còn sót: **có source service/endpoint thực hiện**. Nhưng không được sử dụng record của tool này thay cho approved per-cell Initial Baseline dataset. Phải có banner/schema ownership rõ và kế hoạch deprecate nếu không dùng nữa.

Một số FE đọc config direction từ tool cũ khi tạo calibration mới; cần chốt nguồn config thay vì để hai subsystem quyết định cùng ý nghĩa.

## 24. Chức năng 17 — Serial, kích hoạt IR TA, TC maintenance

### Serial configuration

[BmsSerialBridgeJsonApi.java](../src/io/openems/edge/bms/endpoints/serial/BmsSerialBridgeJsonApi.java) → [BmsSerialBridgeRepository.java](../src/io/openems/edge/bms/controllers/serial/BmsSerialBridgeRepository.java): list/update bridge ConfigAdmin. Không lưu những settings này vào calibration_sample.

### TA activation khác tạo component

- Tạo component TA: lifecycle tạo driver để đọc.
- Activate IR trên TA vật lý: maintenance gửi lệnh tới module.

[run()](../src/io/openems/edge/bms/controllers/maintenance/BmsMaintenanceServiceImpl.java):

1. Chọn definition/bridge.
2. Dừng polling bridge và nhớ trạng thái trước.
3. Mở kết nối serial riêng.
4. Scan dải TA, đọc IR register thứ ba trong request 1..3.
5. Nếu activation được yêu cầu và IR chưa có: ghi lệnh activation, retry/poll IR.
6. `finally`: đóng serial, restore bridge; rồi mới cho task tiếp theo.

`scanIr()` chỉ scan, `activateIr()` có write. UI poll status mỗi 2 giây. TaskStatus hiện trong RAM, không phải durable job database.

TC tasks hỗ trợ read/write range, read current, calibrate, verify readback. Không được coi đây là pipeline calibration event đo capacity.

Cải thiện: maintenance audit bền vững, timeout/cancellation cho helper, và integration test chứng minh port đã được bridge nhả trước khi mở exclusive serial.

## 25. Chức năng 18 — Network, modem, Wi-Fi/GPIO, keyboard, reboot, site

| Chức năng | Endpoint → implementation | Lưu ở đâu / thao tác gì |
|---|---|---|
| Network list/update | [BmsNetworkJsonApi.java](../src/io/openems/edge/bms/endpoints/network/BmsNetworkJsonApi.java) → [BmsNetworkServiceImpl.java](../src/io/openems/edge/bms/controllers/network/BmsNetworkServiceImpl.java) | Đọc OS/network, helper áp dụng cấu hình |
| Modem status/config/update | [ModemJsonApi.java](../src/io/openems/edge/bms/endpoints/modem/ModemJsonApi.java) → component `modem4g0` ngoài bundle | Cấu hình/trạng thái modem, không có bms monitoring table riêng |
| Wi-Fi/GPIO | Maintenance API → MaintenanceService | Chạy helper OS; có thao tác thay trạng thái |
| Keyboard | [BmsKeyboardServiceImpl.java](../src/io/openems/edge/bms/controllers/keyboard/BmsKeyboardServiceImpl.java) | Helper bật/tắt keyboard |
| Reboot | [BmsSystemServiceImpl.java](../src/io/openems/edge/bms/controllers/system/BmsSystemServiceImpl.java) | Lệnh reboot được config; endpoint cần quyền |
| Site name | [SiteSettingServiceImpl.java](../src/io/openems/edge/bms/controllers/site/SiteSettingServiceImpl.java) → repository | `site_setting` JSONB |
| Asset profile FE | [bms-asset-profile.ts](../../../maxicom-frontend/src/lib/services/bms-asset-profile.ts) | `localStorage`, chưa tương đương asset table PostgreSQL |

Không nên nhét configuration/system command vào measurement snapshot. Hai plane cần tách: telemetry read-only và operational commands có authorization/audit.

Các endpoint helper nên dùng allowlist action/arguments, timeout, giới hạn output, ít quyền sudo; cần test trên máy demo riêng trước khi vận hành.

## 26. Chức năng 19 — CSV, lịch sử/export và legacy REST

[bms-api.ts](../../../maxicom-frontend/src/lib/services/bms-api.ts) còn có:

- `/rest/csv_export` import/export configuration.
- `/rest/export_csv_range`.
- `/rest/reset`.
- `/rest/soh-schedule/*`.

Các route legacy liên quan nằm trong OpenMUC, xem [Const.java](../../../maximuc/projects/lib/rest1/src/main/java/org/openmuc/framework/lib/rest1/Const.java).

Chưa có bằng chứng rằng các export này đọc `monitoring_raw/5m/hourly` mới. Không được suy ra “đã có button CSV” nghĩa là PostgreSQL monitoring history đã được expose hoàn chỉnh.

Thiết kế mới nên có một read service cho monitoring history/range export, auth cùng BMS, bounded time range/pagination, nguồn dữ liệu và độ phân giải explicit. Không thay reset/import legacy bằng thao tác xóa database tự động.

## 27. Database: mô hình quan hệ dễ nhớ

### 27.1 Cấu hình và tài khoản

```text
auth_user ──< auth_user_role
          └─< auth_session
          └─ actor trong calibration/event/evidence/report

bms_string ──1 string_threshold
           ├─< calibration_event
           ├─1 soc_estimator_checkpoint
           ├─< monitoring_raw/5m/hourly
           ├─< monitoring_alarm_occurrence
           └─< discharge_event (legacy)
```

`string_key=str1` là khóa logic/runtime; `bms_string.id` là UUID làm FK. `calibration_event.id` là bigint event ID. Không dùng nhầm ba loại ID trong API/SQL.

### 27.2 Calibration

```text
calibration_event
 ├─< calibration_stage
 │    └─< calibration_process
 │         ├─< calibration_process_runtime (process,attempt)
 │         │    └─0..1 calibration_discharge_runtime
 │         └─< calibration_process_transition
 ├─< calibration_sample
 │    ├─< calibration_cell_sample (sample,cell)
 │    └─< calibration_sample_reason
 ├─< calibration_manual_evidence ──> sample tùy loại
 ├─< calibration_transition
 ├─0..1 calibration_report
 └─< calibration_curve_version
      └─< calibration_curve_point ──> sample nguồn

calibration_cell_cutoff_crossing ──> process + endpoint sample
calibration_active_baseline ──> string + event + curve_version
```

Các FK composite ngăn sample/process/stage khác event bị liên kết nhầm. Nhiều FK calibration dùng RESTRICT để giữ chứng cứ; không được xóa calibration_sample bằng retention monitoring.

### 27.3 Phân biệt bốn loại “lưu dữ liệu”

| Loại | Ví dụ | INSERT hay UPDATE? | Restart làm gì? |
|---|---|---|---|
| Live RAM snapshot | BmsMonitoringSnapshot | Thay immutable reference RAM | Phải publish lại từ components |
| Runtime checkpoint | process_runtime, soc_estimator_checkpoint | UPSERT row state | Phục hồi trong guard/identity/policy |
| Measurement history | calibration_sample, monitoring_raw | Append/dedupe | Đọc lại được lịch sử; không mặc định dùng làm estimator state |
| Reference/report | curve_version/point, report | Publish bản kết quả | Loader kiểm tra approval/provenance trước khi dùng |

### 27.4 Tên giống nhau nhưng không cùng nghĩa

- `measurement_raw` ≠ `monitoring_raw`.
- `discharge_event` ≠ `calibration_event`.
- `soc_voltage_curve` ≠ `calibration_curve_point`.
- `soc_estimator_checkpoint.cell_state` ≠ `calibration_discharge_runtime.per_cell_state`.
- `calibration_process_runtime.latest_measurement` ≠ “SoC state đã lưu”.
- `schema_version` ≠ `event_version` ≠ `measurement_revision` ≠ `snapshot_sequence`.

## 28. Thiết kế đề xuất để thống nhất, chưa triển khai

Không cần restructure folder lần nữa ngay. Cấu trúc feature hiện đã hợp lý; ưu tiên sửa **ownership và semantics**.

### 28.1 Luồng đích

```text
TA/TC có timestamp/quality/scan identity
 → Calculator (pure estimation + reference snapshot)
 → BmsCalculationSnapshot
     ├→ Calibration acquisition/persistence
     └→ Monitoring (cùng reference identity và current mapping)
           → BmsMonitoringSnapshot
               ├→ Telemetry API/UI
               ├→ Modbus versioned
               ├→ History writer
               └→ Alarm processor → occurrence/transition DB
                                      ├→ Alarm API/UI
                                      └→ Email outbox/delivery
```

Config/diagnostics/maintenance vẫn tách khỏi telemetry.

### 28.2 Database đề xuất

| Thay đổi | Thiết kế cụ thể |
|---|---|
| Candidate vs active reference | Giữ curve version immutable; chỉ update active pointer khi event approved. Có thể thêm status candidate/published hoặc dùng event approval làm gate, không nhất thiết tạo bảng mới |
| Reference dataset thống nhất | Expose per-cell measured capacity + measured SoH + rated denominator + voltage curve + R/float/Voc; version theo method/reference. SoC vẫn cần Ah |
| Runtime uniform | Có process inspection rõ ràng nếu muốn Monthly dùng process_runtime; migration JSON có version |
| SoC restart decision | Nếu triển khai lựa chọn người dùng, thêm durable decision/audit và idempotency; không chỉ chỉnh số trên FE |
| Email | Outbox gắn alarm transition; delivery attempts có status/retry/error an toàn |
| Per-cell monitoring history | Chỉ thêm khi requirement cần; thiết kế cadence/retention riêng, benchmark dung lượng trước. Không dùng calibration tables để log 24/7 |
| Alarm reference provenance | Giữ IDs/hash/policy lúc raise/clear; không join “baseline đang active bây giờ” rồi thay threshold lịch sử |
| Schema migrations | Versioned incremental migrations, upgrade tests; không chỉ CREATE IF NOT EXISTS dài dần |
| Legacy tables | Danh mục active/legacy/reserved; deprecate có migration/backup. Không xóa vì chưa thấy writer |

Không thay thuật toán 6-month bằng nội suy tùy tiện trong đợt này. Cần một task BMS riêng khóa partial-curve estimator, temperature/capacity normalization, confidence và publication gate trước khi làm reference realtime.

## 29. Những điểm cần cải thiện — ưu tiên và nơi sửa

P1 = dễ gây hiểu sai dữ liệu/reference hoặc state; P2 = tính đồng nhất/khả năng vận hành; chưa phải kết luận tất cả đã gây incident.

| Ưu tiên | Bằng chứng/hiện trạng | Rủi ro | Nơi sửa/thiết kế |
|---|---|---|---|
| P1 | Active pointer đổi cuối discharge; loader đòi approved | Mất reference đang tốt; một candidate chặn refresh nhiều string | CalibrationEventStore.publishReferenceCurve/completion; ReferenceDatasetService/Cache |
| P1 | Calculator check tuổi reference, Monitoring không cùng gate | SoC/SoH và alarm dùng hai trạng thái reference khác nhau | Shared reference selection/freshness contract |
| P1 | Restore giữ old current timestamp rồi tích phân gap | SoC đổi do giả định current qua downtime | CheckpointValidator + PerCellSocEstimator + explicit restart policy |
| P1 | RETAINED current được truyền currentFresh=false trước nhánh duplicate | Cycle không có current mới có thể làm SoC quay về voltage fallback | Calculator.adaptCurrent/hasCurrent + PerCellSocEstimator.update; integration test slow acquisition |
| P1 | Voltage fallback là tuyến tính cutoff/float, chưa đọc curve per-cell | Không đúng kỳ vọng re-estimate theo Vcurve baseline | Calculator voltageFallback + helper lookup curve có provenance/quality |
| P1 | Cell values thiếu per-cell measurement timestamp/scan ID | Snapshot atomically published nhưng vật lý lệch thời gian | Driver/adapters + CalculationSnapshot.Cell + quality contracts |
| P1 | String voltage là tổng cell; aggregate có thể bỏ field thiếu | Partial measurement bị hiểu là full-string voltage | Availability/completeness policy, không publish aggregate như valid khi thiếu |
| P1 | AUTO string SoH=min, yêu cầu trước có mean + min | Hai label có thể chỉ cùng một đại lượng | StringEstimatorAggregation + Monitoring StringMeasurements + API labels |
| P1 | Measured SoH denominator là rated config hiện tại | Đổi config làm “authoritative” SoH thay đổi | Freeze rated denominator trong reference |
| P2 | Email, dashboard và Monitoring có evaluator khác nhau | Người dùng thấy alarm khác nhau giữa trang/email | FE lấy backend conditions/state; Email từ transitions/outbox |
| P2 | Current non-FRESH khóa nhiều alarm không dùng current | Voltage/temp alarm bị unavailable không cần thiết | Per-rule input quality trong MonitoringEvaluator/Resolver |
| P2 | getData reconcile ConfigAdmin | Poll đọc có side effect; khó debug component restart | StringManagementService; command/reconcile worker riêng |
| P2 | Common/discharge runtime còn JSON/scalar overlap, Monthly khác | Khó hiểu nguồn authoritative và migration | Versioned typed checkpoints, process Monthly nếu cần |
| P2 | SoC checkpoint load/save lỗi chưa có retry độc lập đầy đủ | Cache tới muộn/DB recovery không restore như mong đợi | Async store retry/backoff + restore retry state |
| P2 | Modbus instantaneous alarm khác DB confirmed | UI và SCADA alarm lệch theo debounce | Document hai contracts hoặc thêm confirmed-state block |
| P2 | Legacy voltage 16-bit ×1000 | Giàn điện áp cao không biểu diễn đầy đủ | Versioned Modbus projection, không phá address cũ |
| P2 | monitoring_* chưa có history read API mới | UI export legacy không trả history mong muốn | MonitoringHistoryQueryService + API bounded/paginated |
| P2 | Asset metadata FE localStorage | Đổi browser/máy mất profile | Asset service/repository + migration explicit từ client |
| P2 | DDL migration tập trung; fallback credential trong datasource source | Khó kiểm toán upgrade và quản lý secret | Versioned migration + config/secret injection, bỏ fallback |
| P2 | Email new thread per send, reminder theo state gần nhất | Bão alarm làm tăng thread; retry/audit thiếu | Bounded executor + durable outbox |
| P2 | Maintenance status chỉ RAM/helper OS | Restart mất job audit, khó truy nguồn thao tác thiết bị | Durable command audit, timeout, cancellation |
| P2 | Reference/rollup/checkpoint thiếu health endpoints | UI không biết RAM vs persisted lag | Health/status có lastSuccess/error/age/count |

Không tự ý triển khai các mục này trong đợt nghiên cứu.

## 30. Thứ tự thực hiện khuyến nghị

1. Khóa glossary/contract: current sign, string SoH mean/min, measurement time, reference publication gate.
2. Viết regression tests cho active reference candidate, stale/cache rollover, restart gap.
3. Sửa reference activation/freshness trước; không để curve chưa duyệt trở thành reference đang dùng.
4. Thống nhất timestamp/quality và source identity; test scan chậm, partial cells, mất TC, reconnect.
5. Đồng nhất UI/Email/Modbus alarm semantics; thêm outbox nếu email cần audit/retry.
6. Hoàn thiện monitoring history query/export và retention benchmark; tách per-cell storage requirement.
7. Làm uniform runtime Monthly và cleanup legacy có migration plan, không xóa dữ liệu cũ tùy tiện.
8. Sau khi nền trên ổn định mới triển khai reference 6-month và estimator nâng cao.

## 31. Kiểm thử cần có để xác nhận design

- Snapshot cùng source được consume bởi API/Modbus; một request không trộn revision.
- Scan vật lý 15 giây, calculator 2 giây: không count current lặp; partial cell có quality rõ.
- Không baseline: live data vẫn có, SoH R estimated; baseline-dependent alarm unavailable.
- Candidate discharge hoàn thành nhưng event chưa approved: reference cũ vẫn dùng được.
- Reference refresh lỗi một string không làm mất tất cả string khác.
- SoC checkpoint: disabled/enabled, DB unavailable rồi recovery, restart gap ngắn/dài, đổi reference, update đúng một lần.
- Initial Baseline: 30s/2s cadence; multiple reasons không duplicate sample; first <=cutoff endpoint; safety không publish valid curve giả.
- Monthly: riêng stages/checkpoint, không sinh cutoff/curve.
- Alarm: raise/debounce/hysteresis/clear, suspended không clear giả, remove provider/reconnect.
- History: interval, duplicate source, publication-only change, bucket boundary, mixed reference, retention, late arrival.
- Auth/command: authentication trước parsing, role, bounded helper, không lộ secret.
- PostgreSQL integration chỉ trên disposable database; không chạy fixture DROP SCHEMA trên maxiems.

**Trạng thái đợt này:** khảo sát/read-only + tài liệu. Không đánh dấu test runtime/manual UI/build lại đã pass nếu chưa chạy.
