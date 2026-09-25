# BMS Monitoring Snapshot: từng hàm sử dụng dữ liệu và response cho FE

Tài liệu này mô tả code hiện tại: sau khi Monitoring controller publish `BmsMonitoringSnapshot`, từng consumer lấy field nào, dùng để làm gì, có ghi PostgreSQL hay không, và frontend nhận response nào. Các con số trong ví dụ JSON chỉ minh họa cấu trúc, **không phải phép đo thực tế**.

## 1. Điểm xuất phát: `latestFrame()`

Code: [ControllerBmsMonitoringImpl.java](../src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java), model [BmsMonitoringSnapshot.java](../src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java).

1. `run()` lấy `calculator.latestSnapshot()`, Initial Baseline reference, active calibration context và monitoring policy.
2. `publisher.evaluate(...)` tạo `BmsMonitoringSnapshot`.
3. `publishChannels(frame)` đẩy 17 số đo string cùng mode, alarm mask và reference ID lên OpenEMS channels.
4. `this.latestFrame = frame` công bố nguyên object trong RAM.
5. `latestFrame()` trả về object đó cho các consumer. Bản thân hàm này **không đọc/ghi PostgreSQL**.

`snapshotGeneration + snapshotSequence` định danh lần đo; `publicationGeneration + publicationRevision` định danh lần công bố monitoring, kể cả khi chỉ quality/reference thay đổi.

## 2. API trực tiếp: `bms.monitoring.get`

Code: [BmsMonitoringJsonApi.java](../src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java).

| Hàm | Dữ liệu đọc và xử lý |
|---|---|
| `buildJsonApiRoutes()` | Đăng ký `bms.monitoring.get`; xác thực token, lấy `stringKey`, gọi `provider(stringKey)`, rồi `provider.latestFrame()`. |
| `provider()` | Chọn đúng một monitoring controller có `stringKey` tương ứng; từ chối provider thiếu/trùng. |
| `frame()` | Chuyển object Java thành JSON gồm source/publication identity, quality, reference, measurements, cells, thresholds, context, mode và alarm. Không serialize calculation snapshot gốc. |
| `measurements()` | Chuyển 17 số đo string. |
| `cell()` | Chuyển từng cell; `frame()` sắp xếp cell theo `cellIndex`. |
| `reference()`, `thresholds()`, `activeCalibration()`, `operatingMode()`, `alarmDetail()` | Chuyển từng nhóm metadata tương ứng. |
| `estimator()` | Chuyển provenance của SoC/SoH: method, state, quality, note và reference identity. |

### Datalist của `measurements()`

| Nhóm | Field JSON | Đơn vị |
|---|---|---|
| Điện | `batteryVoltageV`, `midpointVoltageV` | V |
| Dòng/công suất | `batteryCurrentA`, `batteryPowerW`, `floatCurrentA` | A, W, A |
| Cell voltage | `minCellVoltageV`, `maxCellVoltageV`, `averageCellVoltageV` | V |
| Nội trở | `maxCellResistanceUohm`, `averageCellResistanceUohm` | µΩ |
| Nhiệt độ | `ambientTemperatureC`, `maxCellTemperatureC`, `averageCellTemperatureC` | °C |
| Dung lượng/sức khỏe | `batterySocPct`, `remainingDischargeHours`, `batterySohPct`, `minimumCellSohPct` | %, giờ, %, % |

Mỗi phần tử `cells[]` có `cellIndex`, `voltageV`, `resistanceUohm`, `resistanceAlarmThresholdUohm`, `temperatureC`, `socPct`, `sohPct`, `availabilityWarning`, `socEstimator`, `sohEstimator`. Đây là dữ liệu **từng cell trong RAM**; history writer không lưu từng cell vào `monitoring_raw`.

### Request và form response backend gửi

```json
{
  "jsonrpc": "2.0",
  "id": 1,
  "method": "bms.monitoring.get",
  "params": { "token": "<BMS session token>", "stringKey": "str1" }
}
```

Response JSON-RPC có `result.contractVersion = 2` và `result.frame`. Ví dụ dưới đây trình bày phần `result`; nếu controller chưa publish, `frame` là `null`. Các giá trị chỉ minh họa kiểu dữ liệu:

```json
{
  "contractVersion": 2,
  "frame": {
    "stringKey": "str1",
    "snapshotGeneration": "<UUID>",
    "snapshotSequence": 147,
    "sourceGeneration": "<cùng UUID với snapshotGeneration>",
    "sourceSequence": 147,
    "publicationGeneration": "<UUID>",
    "publicationRevision": 150,
    "capturedAt": "<ISO-8601 timestamp>",
    "capturedAtEpochMs": 1780000000000,
    "currentMeasuredAtEpochMs": 1780000000000,
    "currentQuality": "FRESH",
    "stale": false,
    "qualityWarning": null,
    "referenceAvailable": true,
    "reference": {
      "calibrationEventId": 42,
      "curveVersionId": 2,
      "calibrationProcessId": 123,
      "processAttemptNumber": 1,
      "recoveryFloatSampleId": 700,
      "vocSampleId": 717,
      "contentHash": "<hash>"
    },
    "measurements": {
      "batteryVoltageV": 253.0,
      "midpointVoltageV": 126.5,
      "batteryCurrentA": -0.15,
      "batteryPowerW": -37.95,
      "floatCurrentA": 0.15,
      "minCellVoltageV": 2.29,
      "maxCellVoltageV": 2.31,
      "averageCellVoltageV": 2.30,
      "maxCellResistanceUohm": 1800,
      "averageCellResistanceUohm": 1750.0,
      "ambientTemperatureC": 25.0,
      "maxCellTemperatureC": 27.0,
      "averageCellTemperatureC": 26.0,
      "batterySocPct": 99.0,
      "remainingDischargeHours": null,
      "batterySohPct": 90.0,
      "minimumCellSohPct": 85.0
    },
    "cells": [
      {
        "cellIndex": 1,
        "voltageV": 2.30,
        "resistanceUohm": 1800.0,
        "resistanceAlarmThresholdUohm": 2250.0,
        "temperatureC": 26.0,
        "socPct": 99.0,
        "sohPct": 85.0,
        "availabilityWarning": null,
        "socEstimator": {
          "method": "<method>", "state": "<state>", "quality": "AUTHORITATIVE", "note": null,
          "reference": {
            "calibrationEventId": 42, "curveVersionId": 2,
            "calibrationProcessId": 123, "processAttemptNumber": 1, "contentHash": "<hash>"
          }
        },
        "sohEstimator": {
          "method": "<method>", "state": "<state>", "quality": "AUTHORITATIVE", "note": null,
          "reference": {
            "calibrationEventId": 42, "curveVersionId": 2,
            "calibrationProcessId": 123, "processAttemptNumber": 1, "contentHash": "<hash>"
          }
        }
      }
    ],
    "thresholds": {
      "lowCellDeviationFraction": 0.15,
      "highCellDeviationFraction": 0.15,
      "batteryVoltageLowV": 200.0,
      "batteryVoltageHighV": 242.0,
      "resistanceBaselineMultiplier": 1.25,
      "cellTemperatureAboveAverageC": 4.0,
      "cellTemperatureAboveAmbientC": 6.0,
      "floatCurrentBaselineMultiplier": 3.0,
      "floatChargeOvercurrentA": 0.45,
      "chargeOvercurrentA": 40.0,
      "lowSocPct": 70.0,
      "highAmbientTemperatureC": 40.0,
      "midpointImbalanceV": 2.0
    },
    "activeCalibration": {
      "active": false,
      "calibrationEventId": null,
      "calibrationStageId": null,
      "calibrationProcessId": null,
      "eventType": null,
      "stageType": null,
      "processType": null,
      "chargeCurrentLimitA": null
    },
    "operatingMode": {
      "mode": "FLOAT",
      "source": "TELEMETRY_INFERENCE",
      "quality": "VALID",
      "resolvedAt": "<ISO-8601 timestamp>",
      "snapshotGeneration": "<UUID>",
      "snapshotSequence": 147,
      "reason": "<explanation>"
    },
    "currentDirectionMapping": "NEGATIVE",
    "alarmMask": 0,
    "activeAlarms": [],
    "alarmDetails": [],
    "alarmEvaluations": {
      "LOW_CELL_VOLTAGE": "AVAILABLE",
      "HIGH_CELL_VOLTAGE": "AVAILABLE",
      "BATTERY_VOLTAGE_LOW": "AVAILABLE",
      "BATTERY_VOLTAGE_HIGH": "AVAILABLE",
      "CELL_RESISTANCE": "AVAILABLE",
      "CELL_TEMPERATURE": "AVAILABLE",
      "FLOAT_CHARGE_OVERCURRENT": "AVAILABLE",
      "CHARGE_OVERCURRENT": "AVAILABLE",
      "LOW_SOC": "AVAILABLE",
      "HIGH_AMBIENT_TEMPERATURE": "AVAILABLE",
      "MIDPOINT_VOLTAGE": "AVAILABLE",
      "SENSOR_MODULE_FAILURE": "AVAILABLE"
    },
    "socEstimator": { "method": "<method>", "state": "<state>", "quality": "AUTHORITATIVE", "note": null, "reference": {} },
    "sohEstimator": { "method": "<method>", "state": "<state>", "quality": "AUTHORITATIVE", "note": null, "reference": {} }
  }
}
```

`calculationSnapshot` vẫn là thành phần nội bộ của [BmsMonitoringSnapshot.java](../src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java) để các compatibility consumer dùng cùng source measurement. Từ `contractVersion = 2`, API `bms.monitoring.get` **không gửi** object này cho FE vì `measurements` và `cells` đã là projection dành cho FE. Model source nằm tại [BmsCalculationSnapshot.java](../src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java).

## 3. FE parse và hiển thị response

Code: [bms-api.ts](../../../maxicom-frontend/src/lib/services/bms-api.ts) và [AlarmMonitorPage.svelte](../../../maxicom-frontend/src/lib/features/bms/AlarmMonitorPage.svelte).

> Lưu ý đường dẫn: frontend là repository kế bên `maxiems`, nên liên kết từ `docs/` đi lên ba cấp. Nếu VS Code mở riêng module BMS thay vì workspace gốc, hãy mở file frontend từ workspace gốc.

- `getBmsStringTelemetry(stringIndex)` gọi `bms.strings.getData`. Response giữ `stringData`/`cellsData` và thêm `monitoring` cho mode, quality, reference, applied thresholds, alarm evaluation/details/mask và source/publication identity. `monitoring` là metadata của **chính frame** đã dùng để project string/cell data, không phải một lần đọc provider thứ hai.
- `getBmsMonitoring(stringKey)` vẫn là client compatibility cho JSON-RPC `bms.monitoring.get`, nhận `{contractVersion, frame}` và kiểm tra version 1/2. Các trang BMS hiện không gọi API này để hiển thị live data.
- `monitoringFrame()` parse và giữ các nhóm `measurements`, `cells`, `thresholds`, `reference`, `operatingMode`, `activeCalibration`, alarm và quality. API không còn gửi `calculationSnapshot`; FE cũng không giữ `sourceGeneration/sourceSequence` và `referenceAvailable` trong type của nó. Thông tin tương đương một phần vẫn có qua `snapshotGeneration/Sequence` và `reference`.
- `listBmsMonitoringAlarms()` gọi API khác, lấy alarm occurrence **đã persisted** từ PostgreSQL.
- `AlarmMonitorPage.runRefresh()` gọi song song `getBmsStringTelemetry()` và `listBmsMonitoringAlarms()` mỗi 15 giây. `telemetry.monitoring` phục vụ mode/quality/reference; `alarms[]` phục vụ occurrence/history authoritative. Hai thứ này không phải cùng một transaction: alarm processor có thể commit sau publication.

## 4. `bms.strings.getData`: dữ liệu cho trang String/Health Monitor

Đường gọi: [StringJsonApi.java](../src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java) `GET_DATA` → [StringManagementService.java](../src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java) `getData()` → [BmsStringDataReader.java](../src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java) `read()` → `provider.latestFrame()`.

- `StringManagementService.getData()` lấy string definition rồi gọi reader; nó **không còn reconcile runtime trên read path**.
- `BmsStringDataReader.read()` lấy `monitoring.calculationSnapshot()`, kiểm tra readiness, đúng `cellQty` và stale.
- Vòng lặp `cellId = 1..cellQty` lấy từ `calculationSnapshot.cells()`: `voltage`, `temperature`, `internalResistance`, `soc`, `soh`, `ir`, availability warning và estimator provenance.
- `stringData()` lấy `ambientTemperature`, `stringCurrent`, `stringSoC`, `stringSoH`, `stringVoltage`, `midpointVoltage`, average, min/max, index cell tương ứng và provenance.
- Nếu stale, reader làm rỗng live measurement thay vì trình bày số cũ là số mới.
- `StringJsonApi.detail()` biến kết quả thành `{...definition, active, statusMessage, stringData, cellsData, calculationStatus, monitoring}`. `monitoring` là null nếu chưa có frame hợp lệ theo readiness/cell count. Khi có frame, nhánh này **không lặp** `measurements`, `cells` hoặc `calculationSnapshot`: số đo đã nằm ở `stringData`/`cellsData`.

Vì vậy các trang string/Health Monitor dùng **projection tương thích từ calculation snapshot nằm trong monitoring frame** cùng metadata operational của frame đó. FE `getBmsStringTelemetry()` map `stringData`/`cellsData` sang số đo UI và parse thêm `monitoring`.

## 5. Alarm processor: từng hàm và dữ liệu sử dụng

Code: [MonitoringAlarmProcessor.java](../src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java), [MonitoringAlarmStore.java](../src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java), [AlarmConditionResolver.java](../src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java).

1. `MonitoringAlarmProcessor.pollSafely()` đọc `latestFrame()` cho từng string.
2. Nó so sánh `publicationGeneration/publicationRevision`; revision chưa đổi thì bỏ qua.
3. `MonitoringAlarmStore.process()` khóa processor state trong DB, lấy state alarm trước đó, rồi gọi `AlarmConditionResolver.resolve()` cho từng loại alarm/cell.
4. `resolve()` đọc measurement/threshold/mode/quality trong frame và trả `ACTIVE`, `CLEAR` hoặc `SUSPENDED` kèm giá trị quan sát, threshold, reason.
5. `AlarmLifecycleStateMachine` áp dụng debounce/hysteresis; store ghi occurrence, transition, state và processor checkpoint. Publication revision mới nhưng cùng source measurement không được tính thêm như một sample debounce mới.

| Alarm | Giá trị đo từ frame | Threshold/điều kiện từ frame |
|---|---|---|
| Low/high cell voltage | `cells[cellIndex].voltageV` | `averageCellVoltageV × (1 ± deviationFraction)` |
| Battery voltage low/high | `batteryVoltageV` | `batteryVoltageLowV` / `batteryVoltageHighV` |
| Cell resistance | `cells[cellIndex].resistanceUohm` | `cells[cellIndex].resistanceAlarmThresholdUohm` |
| Cell temperature | `cells[cellIndex].temperatureC` | Average + delta hoặc ambient + delta |
| Float charge OC | Độ lớn dòng nạp từ `batteryCurrentA` | `floatChargeOvercurrentA`; chỉ khi mode `FLOAT` hợp lệ |
| Charge OC | Độ lớn dòng nạp từ `batteryCurrentA` | `chargeOvercurrentA`; chỉ khi `FLOAT`/`CHARGING` hợp lệ |
| Low SoC | `batterySocPct` | `lowSocPct` |
| High ambient temperature | `ambientTemperatureC` | `highAmbientTemperatureC` |
| Midpoint imbalance | `abs(midpointVoltageV − batteryVoltageV / 2)` | `midpointImbalanceV` |
| Sensor/module failure | `alarmDetails`, `stale`, `currentQuality` | Quality/availability, không dùng ngưỡng số |

Trước khi clear/raise, `resolve()` còn xem `alarmEvaluations`. `UNAVAILABLE` hoặc quality suy giảm làm alarm liên quan thành `SUSPENDED`, **không tự coi là `CLEAR`**. Riêng sensor/module failure có đường raise khi frame/current quality suy giảm.

`bms.monitoring.alarms.list` trong `BmsMonitoringJsonApi` gọi `MonitoringAlarmService`, đọc **occurrences đã lưu trong DB**, không trả trực tiếp `frame.activeAlarms`. Response có form `{ "alarms": [{ "id", "stringKey", "alarm", "subjectKey", "cellIndex", "status", "conditionActive", "raisedAt", "conditionClearedAt", "clearedAt", "acknowledgedAt", "acknowledgedBy", "triggerObservedValue", "triggerThresholdValue", "triggerReason", "triggerGeneration", "triggerSequence", "triggerCapturedAt", "reference", "activeCalibration", "policyVersion", "raiseSamples", "clearSamples", "hysteresisValue", "hysteresisUnit", "latching", "transitions" }], "processorCheckpoint": { "publicationGeneration": "...", "publicationRevision": 123, "processedAt": "..." } }`. Checkpoint null-valued khi chưa có publication được xử lý cho string này.

`getData.monitoring` và `alarms.list` là hai lần đọc độc lập. Cùng nguồn frame không có nghĩa response luôn đồng thời. `processorCheckpoint` vẫn có trong API để chẩn đoán lần đánh giá cuối, nhưng FE hiện **không** so sánh revision hoặc hiển thị trạng thái alarm đang đồng bộ; nó hiển thị occurrence list đã persist. Vì thế sau một publication mới, UI có thể chậm một chu kỳ poll trước khi phản ánh alarm tương ứng. `triggerSequence` của occurrence là snapshot gây raise, không phải lần đánh giá mới nhất.

Với `includeCleared=false`, SQL trả các occurrence chưa đóng (`clearedAt=null`), tức **open list**. Current asserted alarm là tập con có `conditionActive=true`. Một occurrence `LATCHED` có thể vẫn open nhưng `conditionActive=false`; không đếm nó là current asserted. `includeCleared=true` trả cả open và closed để xem lịch sử.

## 6. History writer: từng hàm và dữ liệu lưu

Code: [MonitoringHistoryWriter.java](../src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java), [MonitoringHistoryStore.java](../src/io/openems/edge/bms/controllers/history/persistence/MonitoringHistoryStore.java), [history/Config.java](../src/io/openems/edge/bms/controllers/history/Config.java).

- `pollSafely()` chạy worker riêng, poll provider mỗi 5 giây. Nó đọc `latestFrame()` rồi so `snapshotGeneration/snapshotSequence` để tránh xử lý lại **cùng phép đo vật lý**.
- `MonitoringHistoryStore.persist()` kiểm tra duplicate/late và khoảng cách `capturedAt` với sample đã lưu; mặc định raw cadence 30 giây.
- `insertRaw()` ghi `bms.monitoring_raw`: source identity/timestamps/quality, reference identity, mode, current mapping, alarm mask, quality warning **và đúng 17 số đo string-level ở mục 2**. Không ghi `cells[]` hay toàn bộ `calculationSnapshot`.
- `rollupAndRetain()` tổng hợp raw vào `monitoring_5m`, `monitoring_hourly` và áp dụng retention.

Config hiện tại: poll 5 giây trong code; raw cadence mặc định 30 giây có thể cấu hình, raw giữ 30 ngày, 5 phút giữ 365 ngày, hourly giữ 1.825 ngày.

## 7. Modbus: từng hàm và datalist

Code: [ControllerBmsModbusTcpImpl.java](../src/io/openems/edge/bms/controllers/modbus/ControllerBmsModbusTcpImpl.java), [BmsModbusProcessImage.java](../src/io/openems/edge/bms/controllers/modbus/BmsModbusProcessImage.java), [BmsMonitoringModbusMap.java](../src/io/openems/edge/bms/model/monitoring/BmsMonitoringModbusMap.java).

1. `ControllerBmsModbusTcpImpl.monitoringFrames()` lấy `latestFrame()` của các provider và map theo string index; không chấp nhận provider trùng/mismatch.
2. `BmsModbusProcessImage.getInputRegisterRange()` chụp map frame **một lần/request** rồi rẽ hai nhánh.
3. Address mới `6001–6134`: `BmsMonitoringModbusMap.registers(frame)` lấy quality, mode, alarm mask, source identity/time, reference identity, từng alarm bit (`6061+`) và 17 số đo string (`6101+`), mã hóa theo scaling của Modbus.
4. Address legacy: lấy `frame.calculationSnapshot()` rồi `BmsModbusRegisterMapper.registerFor()` để giữ contract cũ, gồm cell values và raw-current semantics.

Modbus chỉ trả input registers cho client; không ghi DB. Một request không trộn nhiều frame.

## 8. Ranh giới cần nhớ

- `bms.monitoring.get` vẫn là API compatibility đọc **frame monitoring phong phú trong RAM**; trang FE hiện không cần gọi riêng.
- `bms.strings.getData` là nguồn **live telemetry thống nhất trên FE**: string/cell projection và monitoring metadata của cùng frame.
- `bms.monitoring.alarms.list` là **alarm occurrences trong PostgreSQL**, không phải `activeAlarms[]` tức thời của frame.
- Dashboard, String Detail và Alarm Monitor chỉ lấy badge/danh sách alarm từ `alarms.list`. Lỗi đọc alarm là **unavailable**, không phải normal/no alarms. Active list được phân trang 200 hàng/lần.
- Calibration worker tại [CalibrationEventWorker.java](../src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java) hiện vẫn đọc `BmsCalculationSnapshot` trực tiếp để lưu event evidence. [EmailAlertServiceImpl.java](../src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java) cũng vẫn đọc calculation snapshot; chưa đi qua monitoring snapshot.
