Hiện tại toàn bộ BMS nằm trong một bundle vật lý, nhưng vẫn gồm nhiều OSGi component độc lập. Có thể hiểu hệ thống thành ba lớp: thu thập/tính toán realtime, xử lý nghiệp vụ/persistence, và API.

```
Modbus RTU
   │
   ├── TA × N cell ──┐
   └── TC × 1 string ┤
                     ▼
              BMS Calculator
          BmsCalculationSnapshot
             │              │
             │              └── Calibration Worker
             ▼
          BMS Monitoring
          BmsMonitoringSnapshot
             │
             ├── Monitoring API → UI
             ├── Modbus/TCP server
             ├── History Writer → PostgreSQL
             └── Alarm Processor → PostgreSQL → Alarm API

Email hiện tại là nhánh legacy riêng:
BmsCalculationSnapshot → Email evaluator → SMTP
```

## 1. Khởi động database

Component chính là [BmsDatabaseImpl.java (line 26)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabaseImpl.java:26).

Khi Edge khởi động:

1. Đọc cấu hình PostgreSQL từ ConfigAdmin.
2. Tạo HikariCP connection pool.
3. Chạy `BmsSchema.migrate()`.
4. Chạy `FeatureSchemaMigration.migrate()`.
5. Đánh dấu database `available=true`.

Nếu PostgreSQL không hoạt động:

- TA/TC, calculator và monitoring realtime vẫn tiếp tục.
- Calibration, alarm history, monitoring history và authentication database sẽ không hoạt động đầy đủ.
- Scheduler không bị JDBC block.

## 2. Authentication

Có hai hệ authentication đang cùng tồn tại.

### Platform authentication — hệ chính

[PlatformAuthenticationServiceImpl.java (line 57)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/platform/PlatformAuthenticationServiceImpl.java:57) sử dụng PostgreSQL:

- `authenticate()`: kiểm tra username/password, tạo token và database session.
- `authenticateToken()`: đọc token, kiểm tra hết hạn và trả `AuthenticatedPrincipal`.
- `logout()`: huỷ session.
- `changePassword()`: đổi mật khẩu và audit.
- `updateName()`: cập nhật tên tài khoản.
- `bootstrapAdministrator()`: tạo administrator đầu tiên nếu cần.

Các API tương ứng:

- `platformAuthenticate`
- `platformAuthenticateWithToken`
- `platformLogout`
- `platformChangePassword`
- `platformUpdateAccountName`
- `platformReady`

### Simple authentication — compatibility

[BmsSimpleAuthenticationImpl.java (line 39)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/simple/BmsSimpleAuthenticationImpl.java:39) giữ session trong memory:

- `bms.login`
- `bms.logout`
- `bms.changePassword`

Đây là nhánh compatibility cũ; phần Platform authentication mới là hệ phù hợp với role `BMS_VIEWER`, `BMS_OPERATOR`, `PLATFORM_ADMIN`.

## 3. Tạo string và activate TA/TC

Entry point chính là [BmsStringLifecycle.java (line 47)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java:47).

Khi gọi tạo String 1 với 110 cell:

```
String API
   │
   ▼
StringManagementService
   │
   ▼
PersistentBmsStringManager
   │
   ▼
BmsStringLifecycle.create()
   │
   ├── tạo TA cell 1...110
   ├── tạo một TC, Modbus unit 206
   ├── tạo calculator cho String 1
   └── tạo monitoring controller cho String 1
```

Các component ID sinh ra:

```
bmsHuasuTa-str1-cell1
...
bmsHuasuTa-str1-cell110

bmsHuasuTc-str1
ctrlBmsHuasuCalc-str1
ctrlBmsMonitoring-str1
```

### Tạo mới

`create()`:

1. Validate tên string, số cell, bridge và Modbus unit range.
2. Tạo từng TA ConfigAdmin factory configuration.
3. Tạo TC.
4. Ghi metadata string vào TC configuration.
5. Tạo calculator.
6. Tạo monitoring controller.
7. Nếu một bước thất bại, xoá ngược các component vừa tạo.

### Update

`update()` không xoá và tạo lại toàn bộ ngay lập tức. Nó lập `ReconciliationPlan`:

- Component đúng và không đổi → giữ lại.
- Component thiếu → tạo mới.
- Config thay đổi → update.
- Component trùng hoặc dư → xoá.
- Nếu thất bại → rollback configuration.

### Delete

`delete()` tìm tất cả TA, TC, calculator và monitoring thuộc đúng string rồi xoá. Sau đó kiểm tra lại để chắc không còn component sót.

### PostgreSQL synchronization

[PersistentBmsStringManager.java (line 38)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java:38) giữ ConfigAdmin và `bms.bms_string` đồng bộ:

- Runtime tạo thành công nhưng database lỗi → xoá lại runtime.
- Runtime update thành công nhưng database lỗi → phục hồi config trước.
- Database delete lỗi → cố tạo lại runtime.

## 4. TA — đọc dữ liệu từng cell

[BmsHuasuTaImpl.java (line 56)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/ta/BmsHuasuTaImpl.java:56) là một DS component độc lập cho mỗi cell.

Khi activate:

1. Bind vào `BridgeModbus` được chỉ định bởi `modbusId`.
2. Dùng Modbus unit ID riêng cho cell.
3. Đăng ký FC3 read task.
4. Bridge thực hiện polling theo scheduler Modbus.

Các register:

|Register|Channel|
|---|---|
|`0x0001`|Cell voltage|
|`0x0002`|Cell temperature|
|`0x0003`|Cell internal resistance|

Driver giải mã signed-magnitude rồi publish vào OpenEMS channel.

TA không:

- Tính SoC/SoH.
- Ghi PostgreSQL.
- Tạo calculator.
- Gửi alarm.

## 5. TC — đọc dữ liệu string

[BmsHuasuTcImpl.java (line 54)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/tc/BmsHuasuTcImpl.java:54) dùng Modbus unit ID `206`.

Các register:

|Register|Channel|
|---|---|
|`0x0003`|String current|
|`0x0004`|Ambient temperature|

TC cũng chỉ làm nhiệm vụ protocol/channel. Các aggregate như min/max/average, SoC/SoH được calculator ghi trở lại channel TC.

## 6. Readiness sau khi activate TA/TC

[BmsStringReadinessDiagnostics.java (line 59)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java:59) theo dõi quá trình activate.

Nó không chủ động đọc Modbus mà chỉ quan sát:

1. ConfigAdmin update hoàn tất chưa.
2. Các object TA/TC/calculator mới đã xuất hiện chưa.
3. TA có measurement sau thời điểm create/update chưa.
4. TC có current và ambient mới chưa.
5. Calculator đã publish snapshot mới đúng số cell chưa.

Chỉ khi có snapshot sau activation boundary, readiness mới báo complete. Điều này tránh UI nhận nhầm dữ liệu cũ trước khi reload component.

## 7. Calculator

Component chính: [ControllerBmsHuasuTcBulkCreatorImpl.java (line 145)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java:145).

Mặc định calculator chạy tối đa một lần mỗi 2 giây.

```
TA channels + TC channels
          │
          ▼
calculateNow()
          │
          ├── đọc raw measurement
          ├── kiểm tra communication/availability
          ├── tính cell SoC
          ├── tính cell SoH
          ├── tính aggregate string
          ├── ghi calculated TC channels
          └── publish BmsCalculationSnapshot
```

### Cell SoC hiện tại

- Lần đầu hoặc thiếu current/temperature: ước lượng từ voltage.
- Khi đã initialize và đủ V/I/T: dùng legacy EKF.
- Chưa sử dụng capacity từ Initial Baseline làm nguồn chính.

### Cell SoH hiện tại

Đang dùng nội trở:

```
cell resistance + configured rated resistance → legacy SoHEngine → SoH
```

Đây vẫn là công thức cũ. Thiết kế `measured capacity / rated capacity` chưa được triển khai trong lần restructure.

### Snapshot

`BmsCalculationSnapshot` chứa:

- Generation và sequence.
- Measurement timestamp.
- Raw current và current quality.
- Voltage, temperature, resistance, SoC, SoH, IR từng cell.
- Aggregate min/max/average và cell index.
- Availability warning.

Snapshot được publish bằng một volatile reference sau khi hoàn tất cả cycle, nên consumer không đọc phải dữ liệu nửa cũ nửa mới.

## 8. Monitoring

[ControllerBmsMonitoringImpl.java (line 109)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java:109) lấy ba nguồn:

```
BmsCalculationSnapshot
InitialBaselineReferenceDataset
ActiveCalibrationContext
```

Sau đó tạo `BmsMonitoringSnapshot`.

Monitoring thực hiện:

1. Map raw current sang domain current.
2. Xác định snapshot fresh/stale.
3. Xác định operating mode:
    - `IDLE`
    - `FLOAT`
    - `CHARGING`
    - `DISCHARGING`
    - `UNKNOWN`
4. Gắn Initial Baseline reference nếu có.
5. Gắn calibration event/stage/process đang active.
6. Tính applied thresholds.
7. Đánh giá instantaneous alarm conditions.
8. Publish OpenEMS monitoring channels.

### Hai loại identity

- `sourceGeneration/sourceSequence`: measurement thật từ calculator.
- `publicationGeneration/publicationRevision`: một lần monitoring đánh giá lại.

Baseline hoặc calibration context thay đổi có thể tăng publication revision mà không tạo measurement vật lý mới.

Nếu calculator biến mất, monitoring giữ measurement cuối nhưng đánh dấu:

- `stale=true`
- mode `UNKNOWN`
- quality degraded

## 9. Monitoring API/UI

[BmsMonitoringJsonApi.java (line 55)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java:55) expose:

|API|Chức năng|
|---|---|
|`bms.monitoring.get`|Trả JSON projection của `BmsMonitoringSnapshot` hiện tại (`contractVersion=2`)|
|`bms.monitoring.alarms.list`|Đọc alarm occurrence/history từ PostgreSQL|
|`bms.monitoring.alarms.acknowledge`|Ghi acknowledgement|

`bms.monitoring.get` trả:

- Không gửi `calculationSnapshot` gốc; field này chỉ dành cho compatibility consumer nội bộ backend.
- String measurements.
- Cell measurements.
- Reference identity.
- Operating mode.
- Active calibration context.
- Alarm evaluation và active alarms.
- Source/publication identity.
- Quality và stale state.

## 10. Battery String API

Chỉ có một nhóm API canonical là `bms.strings.*`:

```text
Frontend
    -> StringJsonApi
    -> StringManagementOperations
    -> StringManagementService
        -> PersistentBmsStringManager
            -> BmsStringLifecycle (OSGi/ConfigAdmin)
            -> StringRepository (PostgreSQL)
        -> BmsStringDataReader (live BmsMonitoringSnapshot)
        -> BmsStringReadinessDiagnostics
```

`create`, `update`, `delete` yêu cầu `BMS_OPERATOR`. `list`, `getData`,
`readiness` yêu cầu `BMS_VIEWER`. `getData` giữ đầy đủ `stringData`,
`cellsData`, `calculationStatus`, midpoint và availability warning để UI không
mất dữ liệu khi chuyển khỏi API compatibility cũ.

## 11. Alarm workflow

[MonitoringAlarmProcessor.java (line 108)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java:108) poll monitoring provider mặc định mỗi 1 giây trên worker thread riêng.

```
BmsMonitoringSnapshot
          │
          ▼
AlarmConditionResolver
          │
          ▼
AlarmLifecycleStateMachine
          │
          ▼
MonitoringAlarmStore transaction
          ├── monitoring_alarm_state
          ├── monitoring_alarm_occurrence
          ├── monitoring_alarm_transition
          └── monitoring_alarm_processor_state
```

### Alarm evaluation

[AlarmConditionResolver.java (line 22)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java:22) trả một trong ba trạng thái:

- `ACTIVE`: điều kiện alarm đang tồn tại.
- `CLEAR`: đủ dữ liệu chứng minh alarm hết.
- `SUSPENDED`: thiếu/stale data hoặc thiếu baseline; không raise và cũng không clear giả.

Float overcurrent chỉ áp dụng khi operating mode là `FLOAT`. Charge overcurrent áp dụng khi `FLOAT` hoặc `CHARGING`.

### Debounce và hysteresis

[AlarmLifecyclePolicy.java (line 38)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmLifecyclePolicy.java:38):

- Alarm thông thường: 3 measurement để raise, 3 measurement để clear.
- Sensor/module failure: 1 measurement để raise, 3 để clear.
- Có hysteresis chống nhấp nháy.

Hiện tất cả rule đều `latching=false`. Vì vậy alarm sẽ tự clear khi điều kiện phục hồi; acknowledge không bắt buộc. API acknowledge vẫn còn nhưng không điều khiển việc clear với policy hiện tại.

## 12. Monitoring history

[MonitoringHistoryWriter.java (line 118)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java:118):

1. Poll provider mỗi 5 giây.
2. Dedupe bằng source generation/sequence.
3. Chỉ persist nếu đạt raw cadence.
4. Mặc định raw cadence là 30 giây.
5. Mỗi 5 phút chạy rollup/retention maintenance.

Mặc định:

|Dataset|Retention|
|---|---|
|`monitoring_raw`|30 ngày|
|`monitoring_5m`|365 ngày|
|`monitoring_hourly`|1825 ngày|

`MonitoringHistoryStore` không coi publication revision mới là sample mới, nên baseline/context change không tạo duplicate measurement.

## 13. Email alert

Email hiện tại là một hệ riêng tại [EmailAlertServiceImpl.java (line 70)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java:70).

Workflow:

1. Load SMTP setting/password từ ConfigAdmin.
2. Load delivery status từ PostgreSQL.
3. Mỗi 15 giây đọc trực tiếp `BmsCalculationSnapshot`.
4. Kiểm tra:
    - Missing/stale data.
    - High resistance.
    - High temperature.
    - Low voltage.
    - High voltage.
5. Dedupe bằng event identity.
6. Gửi email mới hoặc reminder.
7. Khi recovery, có thể gửi recovery email.
8. Persist trạng thái `PENDING`, `SENT`, `FAILED`, `RECOVERED`.

SMTP transport hỗ trợ:

- Plain connection.
- STARTTLS.
- Direct TLS.
- SMTP authentication.

API:

- `bms.email.get`
- `bms.email.save`
- `bms.email.test`
- `bms.email.status`

Điểm cần lưu ý: email chưa consume alarm occurrence của hệ Monitoring Alarm mới. Nó vẫn đọc calculator trực tiếp và tự đánh giá một nhóm threshold cũ. Vì vậy Alarm Monitor và email có khả năng không hoàn toàn đồng nhất. Đây là phần nên chuyển sang:

```
MonitoringAlarmStore transition RAISED/CLEARED
                    │
                    ▼
             Email delivery
```

## 14. Calibration Event

Entry API: [CalibrationJsonApi.java (line 66)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java:66).

Service: [CalibrationEventService.java (line 68)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java:68).

Persistence/orchestration: [CalibrationEventStore.java (line 309)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java:309).

Workflow:

```
UI command
   │
   ▼
CalibrationJsonApi
   │ authenticate + validate
   ▼
CalibrationEventService
   │ role/action policy
   ▼
CalibrationEventStore
   │ transaction + optimistic eventVersion
   ▼
event/stage/process/audit tables
```

Worker [CalibrationEventWorker.java (line 65)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java:65) chạy mỗi 1 giây:

1. Query active events/processes.
2. Publish `ActiveCalibrationContext` cho monitoring.
3. Lấy `BmsCalculationSnapshot` từ calculator.
4. Chuyển snapshot thành `CalibrationMeasurement`.
5. Chọn stage monitor.
6. Evaluate blocker/completion/checkpoint.
7. Persist runtime và sample.
8. Auto-transition khi process đủ điều kiện.

Stage monitor mapping:

|Stage/process|Monitor|
|---|---|
|Prerequisites/monthly inspection|`InspectionStageMonitor`|
|Initial charge/recharge|`ChargeStageMonitor`|
|Pre-discharge float/cooldown|`CooldownStageMonitor`|
|Float settlement/stabilization|`FloatChargeStageMonitor`|
|Discharge|`DischargeStageMonitor`|
|Voc baseline capture|`VocBaselineMonitor`|
|Waiting for load/load disconnect/completion|Manual evidence/action|

Calibration cố ý đọc `BmsCalculationSnapshot`, không đọc Monitoring Snapshot, vì calibration phải lưu measurement gốc và không phụ thuộc alarm enrichment.

## 15. Initial Baseline reference

[InitialBaselineReferenceDatasetService.java (line 40)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java:40) dựng một dataset từ event đã hoàn tất:

- Event configuration.
- Active curve version.
- Recovery Float sample.
- Voc sample.
- Manual baseline evidence.
- Cell cutoff capacity.
- Per-cell curve points.
- Content hash và integrity validation.

[InitialBaselineReferenceCache.java (line 34)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceCache.java:34) refresh PostgreSQL mỗi 30 giây và publish immutable cache cho Monitoring.

Nếu refresh lỗi, nó giữ dataset hợp lệ cuối cùng thay vì xoá reference đang dùng.

## 16. Legacy discharge tool

`bms.tools.discharge.*` là workflow discharge cũ, tách khỏi Calibration Event:

- Create/list event.
- Start/stop/delete.
- Save sampling config.
- Read samples.
- Build/promote voltage curve.
- Activate baseline.

Đối với Initial Baseline hiện tại, workflow chính nên là `bms.calibration.*`. Hai hệ vẫn cùng tồn tại nên cần tránh gọi nhầm API legacy từ UI Calibration Event.

## 17. Modbus/TCP expose

[ControllerBmsModbusTcpImpl.java (line 44)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/ControllerBmsModbusTcpImpl.java:44):

1. Bind tất cả `BmsMonitoringSnapshotProvider`.
2. Mở read-only Modbus/TCP slave.
3. Khi có FC4 request mới lấy một monitoring snapshot.
4. Project snapshot vào register map.
5. Không poll TA/TC trong `run()`.

Một request sử dụng một immutable snapshot nên không trộn generation.

## 18. Maintenance và configuration tools

|Chức năng|Workflow|
|---|---|
|Serial configuration|`bms.tools.serial.list/update` → ConfigAdmin Modbus Serial Bridge|
|Network|`bms.tools.network.list/update` → đọc/apply network configuration|
|Maintenance IR|Dừng shared bridge → mở exclusive serial connection → scan/activate TA → đóng connection → phục hồi bridge|
|TC maintenance|Đọc/ghi range, calibration register hoặc current samples|
|Wi-Fi|Gọi privileged `maxiems-wifi` helper|
|GPIO|Gọi privileged `maxiems-gpio` helper|
|Keyboard|Gửi action qua configured OS helper|
|System reboot|Gọi configured reboot command|
|4G modem|API delegate sang component `io.openems.edge.modem.4g`|
|Site setting|Đọc/ghi site name trong PostgreSQL|

Maintenance implementation nằm tại [BmsMaintenanceServiceImpl.java (line 59)](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/maintenance/BmsMaintenanceServiceImpl.java:59).

## Trạng thái tổng thể cần lưu ý

Có ba điểm kiến trúc chưa hoàn toàn thống nhất:

1. Email vẫn đọc calculator trực tiếp thay vì dùng Monitoring Alarm transition.
2. SoC/SoH calculator vẫn dùng công thức legacy; chưa dùng measured capacity của Initial Baseline.
3. Legacy discharge API vẫn tồn tại song song với Calibration Event discharge.

Còn luồng realtime chính hiện đã thống nhất đúng:

```
TA/TC
  → Calculator
  → BmsCalculationSnapshot
  → Monitoring
  → BmsMonitoringSnapshot
  → UI + Modbus + History + Alarm
```
