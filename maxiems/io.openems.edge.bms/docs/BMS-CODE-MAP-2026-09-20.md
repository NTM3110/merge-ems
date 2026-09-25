# BMS — Bản đồ file và dependency

Ngày khảo sát: 20/09/2026. Inventory **167 file Java production** dưới `io.openems.edge.bms/src/io/openems/edge/bms`. Không gồm test/generated, không phải cam kết đã chạy mọi function.

Đọc [workflow/thiết kế tổng thể](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/docs/BMS-ARCHITECTURE-AND-DATABASE-2026-09-20.md) trước để hiểu đường gọi. [Từ điển database](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/docs/BMS-DATABASE-DICTIONARY-2026-09-20.md) giải thích các bảng.

## Cách đọc

- Mỗi file có ý nghĩa và danh sách dependency nội bộ khai báo qua `import`.
- “Được import bởi” là **type dependency**, không khẳng định file đó gọi tất cả methods. Java cùng package không cần import; OSGi `@Reference`, reflection, string component IDs và dynamic callbacks cũng không được thể hiện đầy đủ bằng import. Đọc workflow để biết caller thực tế.
- Interfaces không tự chạy; OSGi bind implementation. Models không tự query database.
- Bản đồ dưới chỉ liệt kê dependency BMS; các external types như ComponentManager, ConfigAdmin, Modbus bridge, JDBC và modem được giải thích trong tài liệu tổng thể.

## Entry points nên đọc trước

| Function | File chính |
|---|---|
| Tạo string/driver | [BmsStringLifecycle.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java) |
| Application string API | [StringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java) |
| Calculator | [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java) |
| SoC | [PerCellSocEstimator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSocEstimator.java) |
| SoH | [PerCellSohResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSohResolver.java) |
| Checkpoint | [AsyncSocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java) |
| Monitoring | [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java) |
| Calibration | [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java) |
| Calibration database | [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java) |
| Reference | [InitialBaselineReferenceDatasetService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java) |
| Alarm | [MonitoringAlarmProcessor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java) |
| History | [MonitoringHistoryWriter.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java) |
| Email | [EmailAlertServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java) |
| Modbus | [BmsModbusProcessImage.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/BmsModbusProcessImage.java) |
| TA activation/TC maintenance | [BmsMaintenanceServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/maintenance/BmsMaintenanceServiceImpl.java) |

## JSON-RPC được khai báo trong endpoints BMS

Các endpoint kiểm tra authentication/role theo implementation. Bảng này liệt kê tên chính xác, không khẳng định frontend đang dùng tất cả methods.

| Endpoint | Methods |
|---|---|
| [PlatformAuthenticationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/auth/PlatformAuthenticationJsonApi.java) | `platformAuthenticate`, `platformAuthenticateWithToken`, `platformLogout`, `platformChangePassword`, `platformUpdateAccountName`, `platformReady` |
| [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java) | `bms.calibration.list`, `bms.calibration.get`, `bms.calibration.create`, `bms.calibration.start`, `bms.calibration.deleteDraft`, `bms.calibration.startProcess`, `bms.calibration.completeProcess`, `bms.calibration.confirmDischargeStopped`, `bms.calibration.configureDemoTimeScale`, `bms.calibration.configureDischargeSafetyFloor`, `bms.calibration.configureDischargeMonitor`, `bms.calibration.configureFloatStablePolicy`, `bms.calibration.configureActiveFloatCurrentRange`, `bms.calibration.configureActiveVocDeadband`, `bms.calibration.appendEvidence`, `bms.calibration.executeStageAction`, `bms.calibration.redoStage`, `bms.calibration.samples`, `bms.calibration.curvePoints`, `bms.calibration.history` |
| [DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java) | `bms.tools.discharge.create`, `bms.tools.discharge.list`, `bms.tools.discharge.samples`, `bms.tools.discharge.getConfig`, `bms.tools.discharge.saveConfig`, `bms.tools.discharge.stop`, `bms.tools.discharge.delete`, `bms.tools.discharge.activateBaseline`, `bms.tools.discharge.curve`, `bms.tools.discharge.promoteCurve` |
| [EmailAlertJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/email/EmailAlertJsonApi.java) | `bms.email.get`, `bms.email.save`, `bms.email.test`, `bms.email.status` |
| [BmsKeyboardJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/keyboard/BmsKeyboardJsonApi.java) | `bms.tools.keyboard` |
| [BmsMaintenanceJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/maintenance/BmsMaintenanceJsonApi.java) | `bms.tools.maintenance.status`, `bms.tools.maintenance.irScan`, `bms.tools.maintenance.irActivate`, `bms.tools.maintenance.tc`, `bms.tools.maintenance.stop`, `bms.tools.maintenance.wifi`, `bms.tools.maintenance.gpio` |
| [ModemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/modem/ModemJsonApi.java) | `bms.tools.modem.status`, `bms.tools.modem.config`, `bms.tools.modem.update` |
| [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java) | `bms.monitoring.get`, `bms.monitoring.alarms.list`, `bms.monitoring.alarms.acknowledge` |
| [BmsNetworkJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/network/BmsNetworkJsonApi.java) | `bms.tools.network.list`, `bms.tools.network.update` |
| [BmsSerialBridgeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/serial/BmsSerialBridgeJsonApi.java) | `bms.tools.serial.list`, `bms.tools.serial.update` |
| [SiteJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/site/SiteJsonApi.java) | `bms.site.get`, `bms.site.set` |
| [StringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java) | `bms.strings.create`, `bms.strings.update`, `bms.strings.list`, `bms.strings.getData`, `bms.strings.delete`, `bms.strings.readiness` |
| [BmsSystemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/system/BmsSystemJsonApi.java) | `bms.tools.system.reboot` |

## Inventory theo feature

### contracts/auth

#### PlatformAuthenticationService

[contracts/auth/PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java) — Contract xác thực tài khoản/token và thao tác account; endpoint không cần biết SQL/hash implementation.

- Import BMS: [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java)
- Được import bởi: [PlatformAuthenticationServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/platform/PlatformAuthenticationServiceImpl.java), [PlatformAuthenticationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/auth/PlatformAuthenticationJsonApi.java), [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java), [DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java), [EmailAlertJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/email/EmailAlertJsonApi.java), [BmsKeyboardJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/keyboard/BmsKeyboardJsonApi.java), [BmsMaintenanceJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/maintenance/BmsMaintenanceJsonApi.java), [ModemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/modem/ModemJsonApi.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java), [BmsNetworkJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/network/BmsNetworkJsonApi.java), [BmsSerialBridgeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/serial/BmsSerialBridgeJsonApi.java), [SiteJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/site/SiteJsonApi.java), [StringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java), [BmsSystemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/system/BmsSystemJsonApi.java)

### contracts/calculation

#### BmsStringCalculator

[contracts/calculation/BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java) — Contract đọc calculation snapshot và diagnostics/parameters của calculator.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: [DischargeCalibrationOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeCalibrationOperations.java), [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [DischargeCalibrationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java), [EmailAlertServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java), [BmsStringDataReader.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java), [BmsStringReadinessDiagnostics.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java)

#### SocEstimatorCheckpointStore

[contracts/calculation/SocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/SocEstimatorCheckpointStore.java) — Contract publish/load state SoC qua cache/async persistence; không tự là implementation SQL.

- Import BMS: [SocEstimatorCheckpoint.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java)
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [AsyncSocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java)

### contracts/calibration

#### CalibrationEventOperations

[contracts/calibration/CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java) — Contract commands/queries calibration event, stage, process, evidence và history.

- Import BMS: [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java), [CalibrationEventType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventType.java), [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java), [PersistentStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/PersistentStringModels.java)
- Được import bởi: [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java)

### contracts/discharge

#### DischargeCalibrationOperations

[contracts/discharge/DischargeCalibrationOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeCalibrationOperations.java) — Contract điều khiển discharge tool legacy.

- Import BMS: [DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java), [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [BmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/BmsStringManager.java)
- Được import bởi: [DischargeCalibrationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java), [DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java)

#### DischargeQueryService

[contracts/discharge/DischargeQueryService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeQueryService.java) — Contract query discharge tool legacy.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [PostgresDischargeQueryService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/PostgresDischargeQueryService.java), [DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java)

### contracts/email

#### EmailAlertService

[contracts/email/EmailAlertService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailAlertService.java) — Contract settings, test email và delivery status.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [EmailTransport.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailTransport.java), [EmailAlertServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java), [SmtpEmailTransport.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/SmtpEmailTransport.java), [EmailAlertEventRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/persistence/EmailAlertEventRepository.java), [PostgresEmailAlertEventRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/persistence/PostgresEmailAlertEventRepository.java), [EmailAlertJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/email/EmailAlertJsonApi.java)

#### EmailTransport

[contracts/email/EmailTransport.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailTransport.java) — Contract giao email cho SMTP transport; không quyết định alarm.

- Import BMS: [EmailAlertService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailAlertService.java)
- Được import bởi: [EmailAlertServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java), [SmtpEmailTransport.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/SmtpEmailTransport.java)

### contracts/keyboard

#### BmsKeyboardService

[contracts/keyboard/BmsKeyboardService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/keyboard/BmsKeyboardService.java) — Contract lệnh keyboard OS.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [BmsKeyboardServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/keyboard/BmsKeyboardServiceImpl.java), [BmsKeyboardJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/keyboard/BmsKeyboardJsonApi.java)

### contracts/maintenance

#### BmsMaintenanceService

[contracts/maintenance/BmsMaintenanceService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/maintenance/BmsMaintenanceService.java) — Contract scan/activate IR, TC tasks, status/stop và helper maintenance.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [BmsMaintenanceServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/maintenance/BmsMaintenanceServiceImpl.java), [BmsMaintenanceJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/maintenance/BmsMaintenanceJsonApi.java)

### contracts/monitoring

#### ActiveCalibrationContextProvider

[contracts/monitoring/ActiveCalibrationContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/ActiveCalibrationContextProvider.java) — Contract context process đang active cho Monitoring.

- Import BMS: [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java)

#### BmsMonitoringSnapshotProvider

[contracts/monitoring/BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java) — Contract đọc operational snapshot RAM bằng latestFrame().

- Import BMS: [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)
- Được import bởi: [MonitoringAlarmProcessor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java), [MonitoringHistoryWriter.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java), [ControllerBmsModbusTcpImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/ControllerBmsModbusTcpImpl.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java), [BmsStringDataReader.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java)

#### MonitoringAlarmService

[contracts/monitoring/MonitoringAlarmService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/MonitoringAlarmService.java) — Contract query/acknowledge occurrence history, tách khỏi instantaneous snapshot.

- Import BMS: [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)
- Được import bởi: [MonitoringAlarmProcessor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java), [MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java)

### contracts/network

#### BmsNetworkService

[contracts/network/BmsNetworkService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/network/BmsNetworkService.java) — Contract đọc/sửa network OS.

- Import BMS: [BmsNetworkModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/network/BmsNetworkModels.java)
- Được import bởi: [BmsNetworkServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/network/BmsNetworkServiceImpl.java), [BmsNetworkJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/network/BmsNetworkJsonApi.java)

### contracts/reference

#### ActiveCalibrationEstimatorContextProvider

[contracts/reference/ActiveCalibrationEstimatorContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/ActiveCalibrationEstimatorContextProvider.java) — Contract context Initial Baseline discharge tạm thời cho estimator.

- Import BMS: [ActiveCalibrationEstimatorContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/ActiveCalibrationEstimatorContext.java)
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [ActiveCalibrationEstimatorContextCache.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/ActiveCalibrationEstimatorContextCache.java)

#### InitialBaselineReferenceDatasetProvider

[contracts/reference/InitialBaselineReferenceDatasetProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/InitialBaselineReferenceDatasetProvider.java) — Contract cache reference approved theo string, kèm trạng thái refresh.

- Import BMS: [InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java)
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [InitialBaselineReferenceCache.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceCache.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java)

### contracts/site

#### SiteSettingService

[contracts/site/SiteSettingService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/site/SiteSettingService.java) — Contract tên site/setting.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [SiteSettingServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/site/SiteSettingServiceImpl.java), [SiteJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/site/SiteJsonApi.java)

### contracts/strings

#### BmsStringManager

[contracts/strings/BmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/BmsStringManager.java) — Contract quản lý definition/lifecycle string; implementation persistent phối hợp ConfigAdmin + PostgreSQL.

- Import BMS: [BmsStringLifecycle.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java), [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java)
- Được import bởi: [DischargeCalibrationOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeCalibrationOperations.java), [DischargeCalibrationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java), [PersistentBmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java), [StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java)

#### StringManagementOperations

[contracts/strings/StringManagementOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringManagementOperations.java) — Application contract cho StringJsonApi: CRUD, getData và readiness.

- Import BMS: [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java)
- Được import bởi: [StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java), [StringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java)

#### StringRepository

[contracts/strings/StringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringRepository.java) — Contract lưu metadata/threshold string xuống database.

- Import BMS: [PersistentStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/PersistentStringModels.java)
- Được import bởi: [EmailAlertServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java), [PersistentBmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java), [StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java), [PostgresStringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/repository/PostgresStringRepository.java)

### contracts/system

#### BmsSystemService

[contracts/system/BmsSystemService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/system/BmsSystemService.java) — Contract reboot.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [BmsSystemServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/system/BmsSystemServiceImpl.java), [BmsSystemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/system/BmsSystemJsonApi.java)

### controllers/alarms

#### AlarmConditionResolver

[controllers/alarms/AlarmConditionResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java) — Chuyển snapshot rule/input/hysteresis thành observation active/clear/suspended.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [AlarmLifecycleStateMachine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmLifecycleStateMachine.java)
- Được import bởi: [MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java)

#### AlarmConfig

[controllers/alarms/AlarmConfig.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmConfig.java) — Type nội bộ của feature; xem source và dependencies để hiểu trách nhiệm.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### AlarmLifecyclePolicy

[controllers/alarms/AlarmLifecyclePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmLifecyclePolicy.java) — Default debounce/hysteresis/latching version 2 theo loại alarm.

- Import BMS: [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)
- Được import bởi: [MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java)

#### AlarmLifecycleStateMachine

[controllers/alarms/AlarmLifecycleStateMachine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmLifecycleStateMachine.java) — Pure state machine pending/active/clear/latched; không tự gọi DB.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [AlarmConditionResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java), [MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java)

#### MonitoringAlarmProcessor

[controllers/alarms/MonitoringAlarmProcessor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java) — Worker đọc monitoring publication và giao store xử lý alarm.

- Import BMS: [MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java), [BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java), [MonitoringAlarmService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/MonitoringAlarmService.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/alarms/persistence

#### MonitoringAlarmStore

[controllers/alarms/persistence/MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java) — Transaction alarm state, occurrence, transition và watermark; queries/ack.

- Import BMS: [AlarmConditionResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java), [AlarmLifecyclePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmLifecyclePolicy.java), [AlarmLifecycleStateMachine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmLifecycleStateMachine.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [MonitoringAlarmService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/MonitoringAlarmService.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: [MonitoringAlarmProcessor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java)

### controllers/auth/platform

#### Config

[controllers/auth/platform/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/platform/Config.java) — OSGi metatype/default settings của feature `controllers/auth/platform`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### PlatformAuthenticationServiceImpl

[controllers/auth/platform/PlatformAuthenticationServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/platform/PlatformAuthenticationServiceImpl.java) — Implementation PostgreSQL auth, PBKDF2, session hash, roles, audit và bootstrap.

- Import BMS: [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/calculation

#### CapacityTemperatureFactor

[controllers/calculation/CapacityTemperatureFactor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/CapacityTemperatureFactor.java) — Bảng hệ số Kc theo nhiệt độ, nội suy có giới hạn; hệ số capacity, không phải voltage.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [SoHEngine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/SoHEngine.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java)

#### Config

[controllers/calculation/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/Config.java) — OSGi metatype/default settings của feature `controllers/calculation`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### ControllerBmsHuasuTcBulkCreatorImpl

[controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java) — Controller chính: TA/TC → estimation/aggregation → BmsCalculationSnapshot; publish checkpoint.

- Import BMS: [Helper.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/Helper.java), [SoCEngine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/SoCEngine.java), [SoHEngine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/SoHEngine.java), [EstimatorMode.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/EstimatorMode.java), [PerCellEstimatorState.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellEstimatorState.java), [PerCellSocEstimator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSocEstimator.java), [PerCellSohResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSohResolver.java), [SocResult.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/SocResult.java), [SohResult.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/SohResult.java), [StringEstimatorAggregation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/StringEstimatorAggregation.java), [BmsHuasuTa.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/ta/BmsHuasuTa.java), [BmsHuasuTc.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/tc/BmsHuasuTc.java), [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [SocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/SocEstimatorCheckpointStore.java), [SocEstimatorCheckpointValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/SocEstimatorCheckpointValidator.java), [ActiveCalibrationEstimatorContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/ActiveCalibrationEstimatorContextProvider.java), [InitialBaselineReferenceDatasetProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/InitialBaselineReferenceDatasetProvider.java), [ActiveCalibrationEstimatorContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/ActiveCalibrationEstimatorContext.java), [InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java), [BmsCurrentDirectionMapping.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsCurrentDirectionMapping.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [SocEstimatorCheckpoint.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java), [SocCheckpointPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/SocCheckpointPolicy.java)
- Được import bởi: [EKFSoC.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/EKFSoC.java), [SoCEngine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/SoCEngine.java)

#### VoltageSocCurve

[controllers/calculation/VoltageSocCurve.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/VoltageSocCurve.java) — Curve/fallback voltage–SoC dùng bởi calculation và logic discharge liên quan.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [VoltageSocCurveRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/VoltageSocCurveRepository.java)

### controllers/calculation/checkpoint

#### AsyncSocEstimatorCheckpointStore

[controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java) — Coalesce pending theo string, async JDBC, cache checkpoint đã lưu.

- Import BMS: [SocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/SocEstimatorCheckpointStore.java), [SocEstimatorCheckpointRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/persistence/SocEstimatorCheckpointRepository.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java), [SocEstimatorCheckpoint.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### SocEstimatorCheckpointValidator

[controllers/calculation/checkpoint/SocEstimatorCheckpointValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/SocEstimatorCheckpointValidator.java) — Validate schema/string/reference/cell state và thời gian trước khi restore.

- Import BMS: [PerCellEstimatorState.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellEstimatorState.java), [SocEstimatorCheckpoint.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java)
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

### controllers/calculation/checkpoint/persistence

#### SocEstimatorCheckpointRepository

[controllers/calculation/checkpoint/persistence/SocEstimatorCheckpointRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/persistence/SocEstimatorCheckpointRepository.java) — JDBC loadAll/save UPSERT/delete soc_estimator_checkpoint.

- Import BMS: [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [SocEstimatorCheckpoint.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java)
- Được import bởi: [AsyncSocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java)

### controllers/calculation/estimator

#### EstimatorMode

[controllers/calculation/estimator/EstimatorMode.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/EstimatorMode.java) — Parse chế độ AUTO/BASELINE_V1/LEGACY.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [BmsStringLifecycle.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java)

#### PerCellEstimatorState

[controllers/calculation/estimator/PerCellEstimatorState.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellEstimatorState.java) — State RAM của một cell qua các lần cập nhật SoC.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [SocEstimatorCheckpointValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/SocEstimatorCheckpointValidator.java)

#### PerCellSocEstimator

[controllers/calculation/estimator/PerCellSocEstimator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSocEstimator.java) — Pure logic bootstrap/fallback voltage, coulomb counting và clamp SoC.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

#### PerCellSohResolver

[controllers/calculation/estimator/PerCellSohResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSohResolver.java) — Ưu tiên authoritative capacity / provisional event / resistance estimate cho SoH.

- Import BMS: [SoHEngine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/SoHEngine.java), [ActiveCalibrationEstimatorContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/ActiveCalibrationEstimatorContext.java), [InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java)
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

#### SocResult

[controllers/calculation/estimator/SocResult.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/SocResult.java) — Kết quả SoC kèm method/quality/note dùng dựng provenance.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

#### SohResult

[controllers/calculation/estimator/SohResult.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/SohResult.java) — Kết quả SoH kèm method/quality/note và event/process identity.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

#### StringEstimatorAggregation

[controllers/calculation/estimator/StringEstimatorAggregation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/StringEstimatorAggregation.java) — Minimum valid cell cho string estimate ở baseline-aware mode.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

### controllers/calculation/legacy

#### Dimension

[controllers/calculation/legacy/Dimension.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/Dimension.java) — Helper dimension phục vụ math legacy.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### EKFSoC

[controllers/calculation/legacy/EKFSoC.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/EKFSoC.java) — Kalman estimator legacy; không phải algorithm AUTO hiện tại.

- Import BMS: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Helper

[controllers/calculation/legacy/Helper.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/Helper.java) — Aggregation/min/max/index/mean/sum và helpers legacy.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

#### Matrix

[controllers/calculation/legacy/Matrix.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/Matrix.java) — Toán ma trận của engine legacy.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Polynomial

[controllers/calculation/legacy/Polynomial.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/Polynomial.java) — Toán đa thức của engine legacy.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### R0Estimator

[controllers/calculation/legacy/R0Estimator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/R0Estimator.java) — Ước lượng resistance model phục vụ estimator legacy.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### SoCEngine

[controllers/calculation/legacy/SoCEngine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/SoCEngine.java) — Engine SoC legacy; đường khác PerCellSocEstimator.

- Import BMS: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

#### SoHEngine

[controllers/calculation/legacy/SoHEngine.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/legacy/SoHEngine.java) — Heuristic SoH theo resistance và helper nominal legacy.

- Import BMS: [CapacityTemperatureFactor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/CapacityTemperatureFactor.java)
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [PerCellSohResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSohResolver.java)

### controllers/calibration

#### ActiveCalibrationEstimatorContextCache

[controllers/calibration/ActiveCalibrationEstimatorContextCache.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/ActiveCalibrationEstimatorContextCache.java) — Cache context discharge đang chạy cho Calculator, tránh JDBC trong scheduler.

- Import BMS: [ActiveCalibrationEstimatorContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/ActiveCalibrationEstimatorContextProvider.java), [ActiveCalibrationEstimatorContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/ActiveCalibrationEstimatorContext.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### CalibrationActionPolicy

[controllers/calibration/CalibrationActionPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationActionPolicy.java) — Allowed actions và gates stage/event.

- Import BMS: [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### CalibrationCalculations

[controllers/calibration/CalibrationCalculations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCalculations.java) — Công thức/targets nhiệt độ, current và đánh giá phục vụ calibration.

- Import BMS: [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java)
- Được import bởi: [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationCommandValidator

[controllers/calibration/CalibrationCommandValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCommandValidator.java) — Validate field/config của commands calibration.

- Import BMS: [CalibrationConflictException.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationConflictException.java), [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java)
- Được import bởi: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationConflictException

[controllers/calibration/CalibrationConflictException.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationConflictException.java) — Lỗi conflict version/state có kiểu riêng.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationCommandValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCommandValidator.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationDemoTimeScale

[controllers/calibration/CalibrationDemoTimeScale.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationDemoTimeScale.java) — Policy hệ số thời gian demo calibration; tách estimatorTimeScale.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationDischargeSampling

[controllers/calibration/CalibrationDischargeSampling.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationDischargeSampling.java) — Cadence discharge: real 30s, x60 demo 2s theo policy.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationEventService

[controllers/calibration/CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java) — Application service calibration, phối hợp store/lifecycle.

- Import BMS: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java), [CalibrationEventType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventType.java), [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java), [PersistentStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/PersistentStringModels.java), [StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### CalibrationEventWorker

[controllers/calibration/CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java) — Executor đọc event active và calculation snapshot, gọi monitor và persist evaluation.

- Import BMS: [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java), [CalibrationEventType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventType.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [ActiveCalibrationEstimatorContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/ActiveCalibrationEstimatorContext.java), [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [ActiveCalibrationContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/ActiveCalibrationContextProvider.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### CalibrationManualEvidencePolicy

[controllers/calibration/CalibrationManualEvidencePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationManualEvidencePolicy.java) — Loại evidence và tính hợp lệ theo stage/action.

- Import BMS: [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java)
- Được import bởi: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationMeasurementSequence

[controllers/calibration/CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java) — Chống measurement trùng/lùi/khác generation sai quy tắc.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java)
- Được import bởi: [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java)

#### CalibrationMeasurementValidator

[controllers/calibration/CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java) — Validate completeness/freshness/current quality theo requirements monitor.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java)

#### CalibrationProcessDefinition

[controllers/calibration/CalibrationProcessDefinition.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationProcessDefinition.java) — Danh mục stages/processes, ordering và sampling policy theo event type.

- Import BMS: [CalibrationEventType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventType.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java)
- Được import bởi: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationRetainedCurrentPolicy

[controllers/calibration/CalibrationRetainedCurrentPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationRetainedCurrentPolicy.java) — Guard current retained, tránh dùng lại dòng điện như sample mới.

- Import BMS: [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationSamplePersistencePolicy

[controllers/calibration/CalibrationSamplePersistencePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationSamplePersistencePolicy.java) — Chọn periodic/final/quality/milestone/endpoint cần lưu history.

- Import BMS: [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java)
- Được import bởi: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### InitialBaselineCurveIntegrity

[controllers/calibration/InitialBaselineCurveIntegrity.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineCurveIntegrity.java) — Canonical content/hash của curve, kiểm tra provenance consistency.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### InitialBaselineReferenceCache

[controllers/calibration/InitialBaselineReferenceCache.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceCache.java) — Refresh approved datasets ngoài scheduler, publish immutable cache.

- Import BMS: [InitialBaselineReferenceDatasetService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java), [InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java), [InitialBaselineReferenceDatasetProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/InitialBaselineReferenceDatasetProvider.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### InitialBaselineReferenceDatasetService

[controllers/calibration/InitialBaselineReferenceDatasetService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java) — Load approved event + curve + endpoints + recovery/Voc/evidence từ DB và validate.

- Import BMS: [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: [InitialBaselineReferenceCache.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceCache.java)

### controllers/calibration/monitors

#### CalibrationStageMonitor

[controllers/calibration/monitors/CalibrationStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CalibrationStageMonitor.java) — Contract monitor: measurement/checkpoint → evaluation, không tự ghi DB.

- Import BMS: [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### ChargeStageMonitor

[controllers/calibration/monitors/ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java) — Evaluate boost/recovery charge target và checkpoint.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [CalibrationCalculations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCalculations.java), [CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CooldownStageMonitor

[controllers/calibration/monitors/CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java) — Evaluate khoảng cooldown/rest theo policy.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java)

#### DischargeStageMonitor

[controllers/calibration/monitors/DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java) — Integrate Ah, rated DOD milestones, per-cell cutoff, safety và endpoint.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [CapacityTemperatureFactor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/CapacityTemperatureFactor.java), [CalibrationDemoTimeScale.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationDemoTimeScale.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### FloatChargeStageMonitor

[controllers/calibration/monitors/FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java) — Evaluate float settlement/stable window và ranges.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [CalibrationCalculations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCalculations.java), [CalibrationDemoTimeScale.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationDemoTimeScale.java), [CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### InspectionStageMonitor

[controllers/calibration/monitors/InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java) — Evaluate Monthly point-in-time inspection; compatibility baseline checks.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [CalibrationCalculations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCalculations.java), [CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### VocBaselineMonitor

[controllers/calibration/monitors/VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java) — Validate current deadband và completeness trước capture Voc.

- Import BMS: [CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java)

### controllers/calibration/persistence

#### CalibrationEventStore

[controllers/calibration/persistence/CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java) — Store lớn chứa SQL/transaction workflow, runtime, samples, evidence, report và curve publication.

- Import BMS: [CalibrationCalculations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCalculations.java), [CalibrationCommandValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCommandValidator.java), [CalibrationDemoTimeScale.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationDemoTimeScale.java), [CalibrationDischargeSampling.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationDischargeSampling.java), [CalibrationManualEvidencePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationManualEvidencePolicy.java), [CalibrationProcessDefinition.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationProcessDefinition.java), [CalibrationRetainedCurrentPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationRetainedCurrentPolicy.java), [CalibrationSamplePersistencePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationSamplePersistencePolicy.java), [InitialBaselineCurveIntegrity.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineCurveIntegrity.java), [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [CalibrationConflictException.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationConflictException.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java), [CalibrationEventType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventType.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java), [CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java), [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [InitialBaselineReferenceDatasetService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java)

### controllers/discharge

#### DischargeCalibrationService

[controllers/discharge/DischargeCalibrationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java) — Legacy discharge worker/controller operations, SQL event/sample và curve promotion.

- Import BMS: [VoltageSocCurveRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/VoltageSocCurveRepository.java), [DischargeCalibrationOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeCalibrationOperations.java), [DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java), [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [BmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/BmsStringManager.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/discharge/persistence

#### PostgresDischargeQueryService

[controllers/discharge/persistence/PostgresDischargeQueryService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/PostgresDischargeQueryService.java) — Query/list/config của discharge legacy.

- Import BMS: [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java), [DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java), [DischargeQueryService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeQueryService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### VoltageSocCurveRepository

[controllers/discharge/persistence/VoltageSocCurveRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/VoltageSocCurveRepository.java) — Repository curve SoC/voltage legacy; không phải calibration_curve_point mới.

- Import BMS: [VoltageSocCurve.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/VoltageSocCurve.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: [DischargeCalibrationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java)

### controllers/email

#### EmailAlertServiceImpl

[controllers/email/EmailAlertServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java) — Timer evaluate riêng từ calculator/static thresholds, dedupe/reminder/recovery và gửi email.

- Import BMS: [EmailAlertEventRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/persistence/EmailAlertEventRepository.java), [EmailAlertService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailAlertService.java), [EmailTransport.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailTransport.java), [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [StringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringRepository.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### SmtpEmailTransport

[controllers/email/SmtpEmailTransport.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/SmtpEmailTransport.java) — Implementation SMTP, TLS/auth theo settings; tách khỏi quyết định alarm.

- Import BMS: [EmailTransport.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailTransport.java), [EmailAlertService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailAlertService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/email/persistence

#### EmailAlertEventRepository

[controllers/email/persistence/EmailAlertEventRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/persistence/EmailAlertEventRepository.java) — Repository contract delivery state email.

- Import BMS: [EmailAlertService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailAlertService.java)
- Được import bởi: [EmailAlertServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/EmailAlertServiceImpl.java)

#### PostgresEmailAlertEventRepository

[controllers/email/persistence/PostgresEmailAlertEventRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/persistence/PostgresEmailAlertEventRepository.java) — JDBC email_alert_event.

- Import BMS: [EmailAlertService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailAlertService.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/history

#### Config

[controllers/history/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/Config.java) — OSGi metatype/default settings của feature `controllers/history`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### MonitoringHistoryPolicy

[controllers/history/MonitoringHistoryPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryPolicy.java) — Validate cadence và retention operational history.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [MonitoringHistoryStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/persistence/MonitoringHistoryStore.java)

#### MonitoringHistoryWriter

[controllers/history/MonitoringHistoryWriter.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java) — Worker poll providers 5s, raw cadence configurable, maintenance 300s.

- Import BMS: [MonitoringHistoryStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/persistence/MonitoringHistoryStore.java), [BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/history/persistence

#### MonitoringHistoryStore

[controllers/history/persistence/MonitoringHistoryStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/persistence/MonitoringHistoryStore.java) — JDBC raw dedupe/watermark, aggregate 5m/hourly và retention.

- Import BMS: [MonitoringHistoryPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryPolicy.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: [MonitoringHistoryWriter.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java)

### controllers/keyboard

#### BmsKeyboardServiceImpl

[controllers/keyboard/BmsKeyboardServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/keyboard/BmsKeyboardServiceImpl.java) — Thực thi helper keyboard với action đã định nghĩa.

- Import BMS: [BmsKeyboardService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/keyboard/BmsKeyboardService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[controllers/keyboard/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/keyboard/Config.java) — OSGi metatype/default settings của feature `controllers/keyboard`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/maintenance

#### BmsMaintenanceServiceImpl

[controllers/maintenance/BmsMaintenanceServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/maintenance/BmsMaintenanceServiceImpl.java) — Quản lý một maintenance serial task, pause/resume polling, IR activation/TC, helpers OS.

- Import BMS: [BmsMaintenanceService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/maintenance/BmsMaintenanceService.java), [BmsStringLifecycle.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/modbus

#### BmsModbusProcessImage

[controllers/modbus/BmsModbusProcessImage.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/BmsModbusProcessImage.java) — FC4 range reader; capture một monitoring snapshot/reference/request.

- Import BMS: [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [BmsMonitoringModbusMap.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsMonitoringModbusMap.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### BmsModbusRegisterMapper

[controllers/modbus/BmsModbusRegisterMapper.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/BmsModbusRegisterMapper.java) — Legacy input-register mapping, scaling, raw-current và sentinels.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[controllers/modbus/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/Config.java) — OSGi metatype/default settings của feature `controllers/modbus`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### ControllerBmsModbusTcpImpl

[controllers/modbus/ControllerBmsModbusTcpImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/ControllerBmsModbusTcpImpl.java) — DS controller mở/đóng Modbus TCP server, bind monitoring providers.

- Import BMS: [BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/monitoring

#### BmsMonitoringEvaluator

[controllers/monitoring/BmsMonitoringEvaluator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringEvaluator.java) — Tạo measurements/thresholds/conditions/alarm details từ calculation + reference + context.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [BmsCurrentDirectionMapping.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsCurrentDirectionMapping.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### BmsMonitoringPolicy

[controllers/monitoring/BmsMonitoringPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPolicy.java) — Policy threshold/deadband/freshness của Monitoring.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### BmsMonitoringPublisher

[controllers/monitoring/BmsMonitoringPublisher.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java) — Dedupe source/context/reference/quality; publication revision; stale retained source.

- Import BMS: [InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java), [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [BmsCurrentDirectionMapping.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsCurrentDirectionMapping.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### BmsOperatingModeResolver

[controllers/monitoring/BmsOperatingModeResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsOperatingModeResolver.java) — Resolve UNKNOWN/IDLE/CHARGING/FLOAT/DISCHARGING với quality/stability.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[controllers/monitoring/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/Config.java) — OSGi metatype/default settings của feature `controllers/monitoring`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### ControllerBmsMonitoringImpl

[controllers/monitoring/ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java) — Scheduler controller đọc Calculator/cache và publish operational snapshot.

- Import BMS: [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [ActiveCalibrationContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/ActiveCalibrationContextProvider.java), [BmsCurrentDirectionMapping.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsCurrentDirectionMapping.java), [BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [InitialBaselineReferenceDatasetProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/InitialBaselineReferenceDatasetProvider.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/network

#### BmsNetworkServiceImpl

[controllers/network/BmsNetworkServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/network/BmsNetworkServiceImpl.java) — Liệt kê network interface, validate update và gọi helper cấu hình.

- Import BMS: [BmsNetworkService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/network/BmsNetworkService.java), [BmsNetworkModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/network/BmsNetworkModels.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[controllers/network/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/network/Config.java) — OSGi metatype/default settings của feature `controllers/network`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/persistence

#### BmsDatabase

[controllers/persistence/BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java) — Contract datasource nội bộ persistence; không phải model row.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [MonitoringAlarmProcessor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/MonitoringAlarmProcessor.java), [MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java), [PlatformAuthenticationServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/platform/PlatformAuthenticationServiceImpl.java), [AsyncSocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java), [SocEstimatorCheckpointRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/persistence/SocEstimatorCheckpointRepository.java), [InitialBaselineReferenceDatasetService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [DischargeCalibrationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java), [PostgresDischargeQueryService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/PostgresDischargeQueryService.java), [VoltageSocCurveRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/VoltageSocCurveRepository.java), [PostgresEmailAlertEventRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/email/persistence/PostgresEmailAlertEventRepository.java), [MonitoringHistoryWriter.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/MonitoringHistoryWriter.java), [MonitoringHistoryStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/persistence/MonitoringHistoryStore.java), [PostgresSiteSettingRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/site/persistence/PostgresSiteSettingRepository.java), [StringSchemaBootstrap.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringSchemaBootstrap.java), [StringSchemaMigration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringSchemaMigration.java), [PostgresStringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/repository/PostgresStringRepository.java)

#### BmsDatabaseImpl

[controllers/persistence/BmsDatabaseImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabaseImpl.java) — Hikari datasource và startup migrations/availability.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### BmsSchema

[controllers/persistence/BmsSchema.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsSchema.java) — DDL nền auth/string/schema_version.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[controllers/persistence/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/Config.java) — OSGi metatype/default settings của feature `controllers/persistence`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### FeatureSchemaMigration

[controllers/persistence/FeatureSchemaMigration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/FeatureSchemaMigration.java) — DDL/migration calibration, checkpoint, monitoring/alarm/history và legacy/reserved tables.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/serial

#### BmsSerialBridgeRepository

[controllers/serial/BmsSerialBridgeRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/serial/BmsSerialBridgeRepository.java) — Đọc/sửa bridge ConfigAdmin; không phải PostgreSQL repository.

- Import BMS: [BmsSerialBridgeModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/serial/BmsSerialBridgeModels.java)
- Được import bởi: [BmsSerialBridgeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/serial/BmsSerialBridgeJsonApi.java)

### controllers/site

#### SiteSettingServiceImpl

[controllers/site/SiteSettingServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/site/SiteSettingServiceImpl.java) — Service tên site qua repository.

- Import BMS: [SiteSettingRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/site/persistence/SiteSettingRepository.java), [SiteSettingService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/site/SiteSettingService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/site/persistence

#### PostgresSiteSettingRepository

[controllers/site/persistence/PostgresSiteSettingRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/site/persistence/PostgresSiteSettingRepository.java) — JDBC site_setting.

- Import BMS: [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### SiteSettingRepository

[controllers/site/persistence/SiteSettingRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/site/persistence/SiteSettingRepository.java) — Contract persistent setting.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [SiteSettingServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/site/SiteSettingServiceImpl.java)

### controllers/strings/lifecycle

#### BmsStringDataReader

[controllers/strings/lifecycle/BmsStringDataReader.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java) — Map monitoring.calculationSnapshot thành response string legacy; stale/readiness guards.

- Import BMS: [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java)
- Được import bởi: [StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java)

#### BmsStringLifecycle

[controllers/strings/lifecycle/BmsStringLifecycle.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java) — Tạo/update/remove TA, TC, Calculator, Monitoring qua ConfigAdmin.

- Import BMS: [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java), [EstimatorMode.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/EstimatorMode.java)
- Được import bởi: [BmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/BmsStringManager.java), [BmsMaintenanceServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/maintenance/BmsMaintenanceServiceImpl.java), [PersistentBmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java)

#### BmsStringReadinessDiagnostics

[controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java) — Theo dõi component/readiness và barrier snapshot sau thay cấu hình.

- Import BMS: [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java), [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [BmsHuasuTa.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/ta/BmsHuasuTa.java), [BmsHuasuTc.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/tc/BmsHuasuTc.java)
- Được import bởi: [StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java)

### controllers/strings/persistence

#### PersistentBmsStringManager

[controllers/strings/persistence/PersistentBmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java) — Phối hợp lifecycle và repository bằng compensation khi lỗi.

- Import BMS: [StringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringRepository.java), [BmsStringLifecycle.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java), [BmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/BmsStringManager.java), [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### StringManagementService

[controllers/strings/persistence/StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java) — Validate/orchestrate CRUD/getData/readiness; getData hiện có reconciliation side effect.

- Import BMS: [StringManagementOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringManagementOperations.java), [StringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringRepository.java), [BmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/BmsStringManager.java), [BmsStringDataReader.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java), [BmsStringReadinessDiagnostics.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java), [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java)
- Được import bởi: [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java)

#### StringSchemaBootstrap

[controllers/strings/persistence/StringSchemaBootstrap.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringSchemaBootstrap.java) — Khởi tạo phần migration string khi service được activate.

- Import BMS: [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### StringSchemaMigration

[controllers/strings/persistence/StringSchemaMigration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringSchemaMigration.java) — Migration metadata/policy string.

- Import BMS: [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/strings/persistence/repository

#### PostgresStringRepository

[controllers/strings/persistence/repository/PostgresStringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/repository/PostgresStringRepository.java) — JDBC bms_string/string_threshold và operation metadata.

- Import BMS: [StringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringRepository.java), [PersistentStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/PersistentStringModels.java), [BmsDatabase.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsDatabase.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### controllers/system

#### BmsSystemServiceImpl

[controllers/system/BmsSystemServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/system/BmsSystemServiceImpl.java) — Thực thi reboot qua command cấu hình.

- Import BMS: [BmsSystemService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/system/BmsSystemService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[controllers/system/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/system/Config.java) — OSGi metatype/default settings của feature `controllers/system`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### drivers/demo

#### BmsDemo

[drivers/demo/BmsDemo.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/demo/BmsDemo.java) — Channel/component contract demo.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### BmsDemoImpl

[drivers/demo/BmsDemoImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/demo/BmsDemoImpl.java) — Driver demo Modbus; không nhầm với generator CSV ở công cụ test bên ngoài.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[drivers/demo/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/demo/Config.java) — OSGi metatype/default settings của feature `drivers/demo`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### drivers/huasu/ta

#### BmsHuasuTa

[drivers/huasu/ta/BmsHuasuTa.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/ta/BmsHuasuTa.java) — Channel contract TA: voltage/temperature/internal resistance.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [BmsStringReadinessDiagnostics.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java)

#### BmsHuasuTaImpl

[drivers/huasu/ta/BmsHuasuTaImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/ta/BmsHuasuTaImpl.java) — Modbus TA register mapping và signed-magnitude decode.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[drivers/huasu/ta/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/ta/Config.java) — OSGi metatype/default settings của feature `drivers/huasu/ta`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### drivers/huasu/tc

#### BmsHuasuTc

[drivers/huasu/tc/BmsHuasuTc.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/tc/BmsHuasuTc.java) — Channel contract TC: string current/ambient temperature.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [BmsStringReadinessDiagnostics.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java)

#### BmsHuasuTcImpl

[drivers/huasu/tc/BmsHuasuTcImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/tc/BmsHuasuTcImpl.java) — Modbus TC register mapping và signed-magnitude decode.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

#### Config

[drivers/huasu/tc/Config.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/drivers/huasu/tc/Config.java) — OSGi metatype/default settings của feature `drivers/huasu/tc`; actual values có thể bị ConfigAdmin override.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/auth

#### PlatformAuthenticationJsonApi

[endpoints/auth/PlatformAuthenticationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/auth/PlatformAuthenticationJsonApi.java) — JSON-RPC facade của feature `auth`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/calibration

#### CalibrationJsonApi

[endpoints/calibration/CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java) — JSON-RPC facade của feature `calibration`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java), [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [CalibrationEventType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventType.java), [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/discharge

#### DischargeJsonApi

[endpoints/discharge/DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java) — JSON-RPC facade của feature `discharge`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [DischargeCalibrationOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeCalibrationOperations.java), [DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java), [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java), [DischargeQueryService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeQueryService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/email

#### EmailAlertJsonApi

[endpoints/email/EmailAlertJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/email/EmailAlertJsonApi.java) — JSON-RPC facade của feature `email`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [EmailAlertService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/email/EmailAlertService.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/keyboard

#### BmsKeyboardJsonApi

[endpoints/keyboard/BmsKeyboardJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/keyboard/BmsKeyboardJsonApi.java) — JSON-RPC facade của feature `keyboard`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [BmsKeyboardService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/keyboard/BmsKeyboardService.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/maintenance

#### BmsMaintenanceJsonApi

[endpoints/maintenance/BmsMaintenanceJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/maintenance/BmsMaintenanceJsonApi.java) — JSON-RPC facade của feature `maintenance`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [BmsMaintenanceService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/maintenance/BmsMaintenanceService.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/modem

#### ModemJsonApi

[endpoints/modem/ModemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/modem/ModemJsonApi.java) — JSON-RPC facade của feature `modem`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/monitoring

#### BmsMonitoringJsonApi

[endpoints/monitoring/BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java) — JSON-RPC facade của feature `monitoring`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java), [MonitoringAlarmService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/MonitoringAlarmService.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/network

#### BmsNetworkJsonApi

[endpoints/network/BmsNetworkJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/network/BmsNetworkJsonApi.java) — JSON-RPC facade của feature `network`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [BmsNetworkModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/network/BmsNetworkModels.java), [BmsNetworkService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/network/BmsNetworkService.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/serial

#### BmsSerialBridgeJsonApi

[endpoints/serial/BmsSerialBridgeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/serial/BmsSerialBridgeJsonApi.java) — JSON-RPC facade của feature `serial`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [BmsSerialBridgeModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/serial/BmsSerialBridgeModels.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [BmsSerialBridgeRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/serial/BmsSerialBridgeRepository.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/site

#### SiteJsonApi

[endpoints/site/SiteJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/site/SiteJsonApi.java) — JSON-RPC facade của feature `site`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [SiteSettingService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/site/SiteSettingService.java), [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/strings

#### StringJsonApi

[endpoints/strings/StringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java) — JSON-RPC facade của feature `strings`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [StringManagementOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringManagementOperations.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java), [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### endpoints/system

#### BmsSystemJsonApi

[endpoints/system/BmsSystemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/system/BmsSystemJsonApi.java) — JSON-RPC facade của feature `system`: authorize/parse, gọi services được bind, serialize response/error; không phải measurement calculator.

- Import BMS: [BmsSystemService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/system/BmsSystemService.java), [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java)
- Được import bởi: Không tìm thấy import ngược trong 167 file; có thể dùng cùng package hoặc được OSGi/external module khởi tạo.

### model/auth

#### AuthenticatedPrincipal

[model/auth/AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java) — Identity/roles của user đã xác thực.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [PlatformAuthenticationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/auth/PlatformAuthenticationService.java), [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [PlatformAuthenticationServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/platform/PlatformAuthenticationServiceImpl.java), [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [PlatformAuthenticationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/auth/PlatformAuthenticationJsonApi.java), [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java), [DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java), [ModemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/modem/ModemJsonApi.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java), [SiteJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/site/SiteJsonApi.java), [CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java)

#### PlatformRole

[model/auth/PlatformRole.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/PlatformRole.java) — Role enum dùng authorization.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [PlatformAuthenticationServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/auth/platform/PlatformAuthenticationServiceImpl.java), [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java), [EmailAlertJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/email/EmailAlertJsonApi.java), [BmsMaintenanceJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/maintenance/BmsMaintenanceJsonApi.java), [ModemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/modem/ModemJsonApi.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java), [BmsNetworkJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/network/BmsNetworkJsonApi.java), [SiteJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/site/SiteJsonApi.java), [StringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java), [BmsSystemJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/system/BmsSystemJsonApi.java)

### model/calibration

#### ActiveCalibrationEstimatorContext

[model/calibration/ActiveCalibrationEstimatorContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/ActiveCalibrationEstimatorContext.java) — Provisional capacity/cutoff context khi Initial Baseline đang discharge.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ActiveCalibrationEstimatorContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/ActiveCalibrationEstimatorContextProvider.java), [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [PerCellSohResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSohResolver.java), [ActiveCalibrationEstimatorContextCache.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/ActiveCalibrationEstimatorContextCache.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java)

#### CalibrationBlocker

[model/calibration/CalibrationBlocker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationBlocker.java) — Enum lý do chặn/thiếu điều kiện.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java), [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java)

#### CalibrationEventConfiguration

[model/calibration/CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java) — Configuration snapshot của event, targets/current mapping/policies/validation.

- Import BMS: [DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java)
- Được import bởi: [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [CalibrationCalculations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCalculations.java), [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java), [CalibrationRetainedCurrentPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationRetainedCurrentPolicy.java), [CalibrationStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CalibrationStageMonitor.java), [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java)

#### CalibrationEventModels

[model/calibration/CalibrationEventModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventModels.java) — DTO commands, event/stage/process, samples/evidence/report/curve và enums.

- Import BMS: [AuthenticatedPrincipal.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/auth/AuthenticatedPrincipal.java)
- Được import bởi: [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [CalibrationActionPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationActionPolicy.java), [CalibrationCommandValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationCommandValidator.java), [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationManualEvidencePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationManualEvidencePolicy.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java)

#### CalibrationEventType

[model/calibration/CalibrationEventType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventType.java) — Enum loại event.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationProcessDefinition.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationProcessDefinition.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java), [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java)

#### CalibrationMeasurement

[model/calibration/CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java) — Measurement acquisition của event được map từ calculation snapshot.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java), [DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java)
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationMeasurementSequence.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementSequence.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java), [CalibrationRetainedCurrentPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationRetainedCurrentPolicy.java), [CalibrationStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CalibrationStageMonitor.java), [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationStageEvaluation

[model/calibration/CalibrationStageEvaluation.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageEvaluation.java) — Kết quả monitor: checkpoint, blockers, reasons, recommendation.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationSamplePersistencePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationSamplePersistencePolicy.java), [CalibrationStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CalibrationStageMonitor.java), [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### CalibrationStageType

[model/calibration/CalibrationStageType.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationStageType.java) — Enum stage backend.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationActionPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationActionPolicy.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [CalibrationManualEvidencePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationManualEvidencePolicy.java), [CalibrationProcessDefinition.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationProcessDefinition.java), [CalibrationStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CalibrationStageMonitor.java), [ChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/ChargeStageMonitor.java), [CooldownStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/CooldownStageMonitor.java), [DischargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/DischargeStageMonitor.java), [FloatChargeStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/FloatChargeStageMonitor.java), [InspectionStageMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/InspectionStageMonitor.java), [VocBaselineMonitor.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/monitors/VocBaselineMonitor.java), [CalibrationEventStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/persistence/CalibrationEventStore.java)

#### InitialBaselineReferenceDataset

[model/calibration/InitialBaselineReferenceDataset.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/InitialBaselineReferenceDataset.java) — Immutable approved reference: curve/capacity/recovery/Voc/evidence/provenance.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [InitialBaselineReferenceDatasetProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/reference/InitialBaselineReferenceDatasetProvider.java), [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [PerCellSohResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/estimator/PerCellSohResolver.java), [InitialBaselineReferenceCache.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceCache.java), [InitialBaselineReferenceDatasetService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/InitialBaselineReferenceDatasetService.java), [BmsMonitoringEvaluator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringEvaluator.java), [BmsMonitoringPublisher.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java)

### model/discharge

#### DischargeCurrentDirection

[model/discharge/DischargeCurrentDirection.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/discharge/DischargeCurrentDirection.java) — Mapping chiều dòng điện ở discharge/event.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [DischargeCalibrationOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/discharge/DischargeCalibrationOperations.java), [DischargeCalibrationService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/DischargeCalibrationService.java), [PostgresDischargeQueryService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/discharge/persistence/PostgresDischargeQueryService.java), [CalibrationJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/calibration/CalibrationJsonApi.java), [DischargeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/discharge/DischargeJsonApi.java), [CalibrationEventConfiguration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationEventConfiguration.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java)

### model/monitoring

#### ActiveCalibrationContext

[model/monitoring/ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java) — Ngữ cảnh active process cho operating mode và charge threshold.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ActiveCalibrationContextProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/ActiveCalibrationContextProvider.java), [MonitoringAlarmService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/MonitoringAlarmService.java), [CalibrationEventWorker.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventWorker.java), [BmsMonitoringEvaluator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringEvaluator.java), [BmsMonitoringPublisher.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java), [BmsOperatingModeResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsOperatingModeResolver.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)

#### BmsCurrentDirectionMapping

[model/monitoring/BmsCurrentDirectionMapping.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsCurrentDirectionMapping.java) — Raw → domain current, dương discharge/âm charge.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [BmsMonitoringEvaluator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringEvaluator.java), [BmsMonitoringPublisher.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java)

#### BmsMonitoringModbusMap

[model/monitoring/BmsMonitoringModbusMap.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsMonitoringModbusMap.java) — Contract monitoring Modbus versioned: identity/quality/alarms/17 metrics.

- Import BMS: [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: [BmsModbusProcessImage.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/BmsModbusProcessImage.java)

### model/network

#### BmsNetworkModels

[model/network/BmsNetworkModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/network/BmsNetworkModels.java) — DTO network ports và update configuration.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [BmsNetworkService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/network/BmsNetworkService.java), [BmsNetworkServiceImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/network/BmsNetworkServiceImpl.java), [BmsNetworkJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/network/BmsNetworkJsonApi.java)

### model/serial

#### BmsSerialBridgeModels

[model/serial/BmsSerialBridgeModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/serial/BmsSerialBridgeModels.java) — DTO serial bridge/configuration.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [BmsSerialBridgeRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/serial/BmsSerialBridgeRepository.java), [BmsSerialBridgeJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/serial/BmsSerialBridgeJsonApi.java)

### model/snapshot

#### BmsCalculationSnapshot

[model/snapshot/BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java) — Atomic measurement/calculation record đầy đủ string/cells/current/estimate provenance.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [BmsStringCalculator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/BmsStringCalculator.java), [AlarmConditionResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java), [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [SocEstimatorCheckpointRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/persistence/SocEstimatorCheckpointRepository.java), [CalibrationMeasurementValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationMeasurementValidator.java), [CalibrationRetainedCurrentPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationRetainedCurrentPolicy.java), [BmsModbusRegisterMapper.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/BmsModbusRegisterMapper.java), [BmsMonitoringEvaluator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringEvaluator.java), [BmsMonitoringPublisher.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java), [BmsOperatingModeResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsOperatingModeResolver.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java), [BmsStringDataReader.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java), [BmsStringReadinessDiagnostics.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java), [CalibrationMeasurement.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/calibration/CalibrationMeasurement.java), [BmsMonitoringModbusMap.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsMonitoringModbusMap.java), [BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java), [SocEstimatorCheckpoint.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java), [BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java)

#### BmsMonitoringSnapshot

[model/snapshot/BmsMonitoringSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsMonitoringSnapshot.java) — Operational record, giữ nguyên calculationSnapshot và thêm reference/mode/thresholds/alarms/quality/publication.

- Import BMS: [ActiveCalibrationContext.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/ActiveCalibrationContext.java), [BmsCurrentDirectionMapping.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsCurrentDirectionMapping.java), [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: [BmsMonitoringSnapshotProvider.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/BmsMonitoringSnapshotProvider.java), [MonitoringAlarmService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/monitoring/MonitoringAlarmService.java), [AlarmConditionResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmConditionResolver.java), [AlarmLifecyclePolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/AlarmLifecyclePolicy.java), [MonitoringAlarmStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/alarms/persistence/MonitoringAlarmStore.java), [MonitoringHistoryStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/history/persistence/MonitoringHistoryStore.java), [BmsModbusProcessImage.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/BmsModbusProcessImage.java), [ControllerBmsModbusTcpImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/modbus/ControllerBmsModbusTcpImpl.java), [BmsMonitoringEvaluator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringEvaluator.java), [BmsMonitoringPublisher.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsMonitoringPublisher.java), [BmsOperatingModeResolver.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/BmsOperatingModeResolver.java), [ControllerBmsMonitoringImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/monitoring/ControllerBmsMonitoringImpl.java), [BmsMonitoringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/monitoring/BmsMonitoringJsonApi.java), [BmsMonitoringModbusMap.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/monitoring/BmsMonitoringModbusMap.java)

#### SocEstimatorCheckpoint

[model/snapshot/SocEstimatorCheckpoint.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/SocEstimatorCheckpoint.java) — Restart state model per-cell SoC + current time/reference; không chứa full V/T/R.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: [SocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calculation/SocEstimatorCheckpointStore.java), [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java), [AsyncSocEstimatorCheckpointStore.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/AsyncSocEstimatorCheckpointStore.java), [SocEstimatorCheckpointValidator.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/SocEstimatorCheckpointValidator.java), [SocEstimatorCheckpointRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/checkpoint/persistence/SocEstimatorCheckpointRepository.java)

### model/strings

#### BmsStringModels

[model/strings/BmsStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/BmsStringModels.java) — Runtime definition và compatibility string/cell/diagnostic DTO.

- Import BMS: [BmsCalculationSnapshot.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/snapshot/BmsCalculationSnapshot.java)
- Được import bởi: [BmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/BmsStringManager.java), [StringManagementOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringManagementOperations.java), [BmsStringDataReader.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringDataReader.java), [BmsStringLifecycle.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringLifecycle.java), [BmsStringReadinessDiagnostics.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/lifecycle/BmsStringReadinessDiagnostics.java), [PersistentBmsStringManager.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/PersistentBmsStringManager.java), [StringManagementService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringManagementService.java), [StringJsonApi.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/endpoints/strings/StringJsonApi.java)

#### PersistentStringModels

[model/strings/PersistentStringModels.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/PersistentStringModels.java) — DTO metadata/config string phục vụ persistence.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [CalibrationEventOperations.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/calibration/CalibrationEventOperations.java), [StringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/contracts/strings/StringRepository.java), [CalibrationEventService.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calibration/CalibrationEventService.java), [PostgresStringRepository.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/repository/PostgresStringRepository.java)

#### SocCheckpointPolicy

[model/strings/SocCheckpointPolicy.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/model/strings/SocCheckpointPolicy.java) — Enum parse policy DISABLED/PERSIST_DATABASE.

- Import BMS: Không có import BMS tường minh trong file.
- Được import bởi: [ControllerBmsHuasuTcBulkCreatorImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/calculation/ControllerBmsHuasuTcBulkCreatorImpl.java)

## Frontend và integrations cần đọc cùng

| File | Vai trò |
|---|---|
| [bms-api.ts](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/services/bms-api.ts) | WebSocket RPC client, DTO mapping, legacy REST helpers. Hàm rất dài/minified; nên tách theo feature. |
| [BmsDashboardPage.svelte](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/features/bms/BmsDashboardPage.svelte) | Health Monitor polling 15s, string summaries; hiện tự so threshold để gán nhãn alarm. |
| [BmsStringDetailPage.svelte](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/features/bms/BmsStringDetailPage.svelte) | Live per-cell data, readiness polling, legacy CSV export. |
| [AlarmMonitorPage.svelte](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/features/bms/AlarmMonitorPage.svelte) | Operational frame + persisted occurrences, polling 15s. |
| [DischargeCalibrationPage.svelte](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/features/bms/DischargeCalibrationPage.svelte) | Event workflow authoritative, polling backend 2s. |
| [InitialBaselinePreview.svelte](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/features/bms/InitialBaselinePreview.svelte) | UI Initial Baseline stages/processes/manual evidence và preview. |
| [MaintenancePage.svelte](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/features/bms/MaintenancePage.svelte) | Thao tác maintenance và poll status. |
| [bms-asset-profile.ts](/home/shou/Documents/ATEnergy/MergeOpenems/maxicom-frontend/src/lib/services/bms-asset-profile.ts) | Asset/site profile localStorage, khác PostgreSQL asset schema. |
| [Const.java](/home/shou/Documents/ATEnergy/MergeOpenems/maximuc/projects/lib/rest1/src/main/java/org/openmuc/framework/lib/rest1/Const.java) | Route legacy REST còn được FE sử dụng. |
| [SchedulerAllAlphabeticallyImpl.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.scheduler.allalphabetically/src/io/openems/edge/scheduler/allalphabetically/SchedulerAllAlphabeticallyImpl.java) | Explicit controller list trước, các controller còn lại sort theo ID; cần Calculator trước Monitoring. |
