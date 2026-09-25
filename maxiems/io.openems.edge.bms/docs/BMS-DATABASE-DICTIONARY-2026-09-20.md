# BMS — Từ điển database hiện tại

Ngày khảo sát: 20/09/2026. Đối chiếu trực tiếp metadata PostgreSQL `localhost:5432/maxiems`, schema `bms`, bằng session read-only. Không sửa dữ liệu và không chạy migration/test fixture trên database vận hành.

Đây là cấu trúc thực tế tại thời điểm khảo sát, không phải schema đề xuất. Có **45 bảng**. Cột tồn tại không có nghĩa là mọi writer đều điền nó; đặc biệt các cột SoC/SoH compatibility và các bảng dự trù.

Đọc luồng sử dụng và đề xuất tại [thiết kế tổng thể](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/docs/BMS-ARCHITECTURE-AND-DATABASE-2026-09-20.md).

## Cách đọc

- PK: khóa chính; FK: khóa ngoại; UNIQUE: ràng buộc duy nhất.
- `NOT NULL`: bắt buộc có giá trị; không đồng nghĩa measurement hợp lệ.
- JSONB là dữ liệu có cấu trúc trong một cột, không phải bảng con.
- `RESTRICT`: không được xóa cha khi còn hàng con; `CASCADE`: xóa cha kéo theo hàng con; `SET NULL`: giữ hàng con, bỏ liên kết.
- Danh sách dưới gồm toàn bộ cột, PK/FK/UNIQUE khai báo bằng constraint. Không liệt kê toàn bộ index, partial unique index, CHECK, default và trigger; không dùng tài liệu này thay migration SQL.
- Nguồn DDL: [BmsSchema.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/BmsSchema.java), [FeatureSchemaMigration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/persistence/FeatureSchemaMigration.java), [StringSchemaMigration.java](/home/shou/Documents/ATEnergy/MergeOpenems/maxiems/io.openems.edge.bms/src/io/openems/edge/bms/controllers/strings/persistence/StringSchemaMigration.java).

## Danh mục bảng

| Bảng | Ý nghĩa |
|---|---|
| [asset](#asset) | Schema quản lý tài sản dự trù. Chưa thấy writer trong bundle BMS hiện tại; profile FE vẫn có dữ liệu localStorage. |
| [asset_soh_history](#asset_soh_history) | Schema lịch sử SoH tài sản dự trù; không phải nơi Calculator ghi SoH hiện tại. |
| [auth_audit](#auth_audit) | Nhật ký hành động authentication/account. |
| [auth_session](#auth_session) | Session đăng nhập; khóa là hash token, không phải token gửi cho browser. |
| [auth_user](#auth_user) | Tài khoản, hash mật khẩu và salt. Không chứa mật khẩu rõ. |
| [auth_user_role](#auth_user_role) | Các role của tài khoản; một user có thể có nhiều role. |
| [bms_string](#bms_string) | Định danh PostgreSQL và bản đồng bộ cấu hình của một giàn. string_key liên hệ với ID runtime strN. |
| [calibration_active_baseline](#calibration_active_baseline) | Con trỏ một baseline/curve hiện chọn cho mỗi giàn. Hiện writer chuyển con trỏ ở cuối discharge, loader còn kiểm tra event completed/approved. |
| [calibration_cell_cutoff_crossing](#calibration_cell_cutoff_crossing) | Endpoint lần đầu mỗi cell đạt <= cutoff trong một process attempt; capacity của cell và sample chứng cứ. |
| [calibration_cell_sample](#calibration_cell_sample) | Các measurement cell thuộc một calibration_sample; không phải bảng checkpoint. |
| [calibration_curve_point](#calibration_curve_point) | Các điểm Vcurve theo từng cell và phiên bản; giữ sample nguồn, Ah, rated milestone và actual DOD. |
| [calibration_curve_version](#calibration_curve_version) | Một phiên bản curve immutable được dựng từ sample đã persist của một attempt discharge. |
| [calibration_discharge_runtime](#calibration_discharge_runtime) | Phần checkpoint đặc thù discharge; khóa đồng thời FK tới process_runtime; CÓ per_cell_state JSONB. |
| [calibration_event](#calibration_event) | Hồ sơ gốc một lần calibration: loại, trạng thái, cấu hình đóng băng, version, kết quả, thông tin phê duyệt. |
| [calibration_manual_evidence](#calibration_manual_evidence) | Xác nhận thao tác/giá trị đo thủ công kèm actor và thiết bị; có thể liên kết đúng sample nguồn. |
| [calibration_process](#calibration_process) | Tiến trình đo tự động bên trong stage; attempt_number phân biệt lần chạy lại. |
| [calibration_process_runtime](#calibration_process_runtime) | Checkpoint chung của một process attempt, gồm latest_measurement đầy đủ và trạng thái phục hồi. |
| [calibration_process_transition](#calibration_process_transition) | Audit riêng của process: start/complete/stop, actor và policy evidence. |
| [calibration_report](#calibration_report) | Bản report JSONB theo event; khác live snapshot và khác checkpoint. |
| [calibration_sample](#calibration_sample) | Lịch sử measurement được giữ theo interval/trigger hoặc final snapshot, có string measurement và provenance dòng điện. |
| [calibration_sample_reason](#calibration_sample_reason) | Một sample có thể thỏa nhiều lý do giữ; reason_key phân biệt milestone/cell/trigger. |
| [calibration_stage](#calibration_stage) | Các bước workflow thuộc event. UI có thể gộp nhiều stage backend thành một bước hiển thị. |
| [calibration_transition](#calibration_transition) | Audit chuyển stage/event, actor, action và resulting_event_version. |
| [discharge_calibration_config](#discharge_calibration_config) | Cấu hình discharge tool cũ, độc lập configuration_snapshot của calibration_event. |
| [discharge_event](#discharge_event) | Event discharge tool cũ; không phải calibration_event mới. |
| [discharge_sample](#discharge_sample) | Sample mức string của discharge tool cũ. |
| [email_alert_event](#email_alert_event) | Trạng thái dedupe/delivery gần nhất theo email event_key; không phải toàn bộ lịch sử gửi SMTP. |
| [latest_value](#latest_value) | Schema giá trị mới nhất dạng metric dự trù; không phải nơi giữ BmsMonitoringSnapshot hiện tại. |
| [measurement_hourly](#measurement_hourly) | Schema hourly dạng metric dự trù; khác monitoring_hourly đang có writer. |
| [measurement_raw](#measurement_raw) | Schema history dạng metric dự trù; chưa thấy writer trong MaxiEMS Java hiện tại. |
| [monitoring_5m](#monitoring_5m) | Aggregate 5 phút từ monitoring_raw: min/max/avg/count, chất lượng, alarm mask OR và mixed_reference. |
| [monitoring_alarm_occurrence](#monitoring_alarm_occurrence) | Một lần alarm xảy ra: raise/clear, measurement/threshold, reference và policy lúc phát sinh. |
| [monitoring_alarm_processor_state](#monitoring_alarm_processor_state) | Watermark source/publication của alarm processor. |
| [monitoring_alarm_state](#monitoring_alarm_state) | Trạng thái machine hiện tại cho (string, alarm type, subject), gồm counter debounce và occurrence đang mở. |
| [monitoring_alarm_transition](#monitoring_alarm_transition) | Các mốc thay đổi của occurrence; không phải mọi measurement đi qua evaluator. |
| [monitoring_history_state](#monitoring_history_state) | Watermark chống ghi trùng và kiểm soát cadence của history writer. |
| [monitoring_hourly](#monitoring_hourly) | Aggregate 1 giờ trực tiếp từ monitoring_raw; không lấy trung bình các average trong monitoring_5m. |
| [monitoring_raw](#monitoring_raw) | History operational mức string (17 đại lượng cùng quality/reference/context); không chứa measurement từng cell. |
| [schema_version](#schema_version) | Theo dõi phiên bản schema nền; không phải phiên bản từng calibration event. |
| [site_setting](#site_setting) | Thiết lập site theo key/value JSONB; API site hiện phục vụ tên site. |
| [soc_estimator_checkpoint](#soc_estimator_checkpoint) | Một hàng SoC restart state/giàn: cell_state JSONB, source identity và reference identity. |
| [soc_voltage_curve](#soc_voltage_curve) | Curve voltage/SoC mức string do discharge tool cũ publish; không phải curve per-cell mới. |
| [soh_schedule](#soh_schedule) | Schema lịch chạy SoH dự trù; không đồng nghĩa với lịch OpenMUC legacy. |
| [string_operation](#string_operation) | Bản ghi thao tác quản lý string. Không phải checkpoint đo lường. |
| [string_threshold](#string_threshold) | Threshold cấu hình tĩnh của giàn; hiện Email/FE legacy dùng, khác threshold theo baseline của Monitoring. |

## asset

Schema quản lý tài sản dự trù. Chưa thấy writer trong bundle BMS hiện tại; profile FE vẫn có dữ liệu localStorage.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `uuid` | Có |
| `string_id` | `uuid` | Không |
| `asset_type` | `character varying` | Có |
| `serial_number` | `character varying` | Không |
| `manufacturer` | `character varying` | Không |
| `model` | `character varying` | Không |
| `manufacture_date` | `date` | Không |
| `installation_date` | `date` | Không |
| `replacement_soh_threshold` | `numeric` | Không |
| `metadata` | `jsonb` | Có |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE SET NULL`
- `PRIMARY KEY (id)`

## asset_soh_history

Schema lịch sử SoH tài sản dự trù; không phải nơi Calculator ghi SoH hiện tại.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `asset_id` | `uuid` | Có |
| `soh` | `numeric` | Có |
| `measured_at` | `timestamp with time zone` | Có |
| `source` | `character varying` | Có |

Ràng buộc:

- `FOREIGN KEY (asset_id) REFERENCES bms.asset(id) ON DELETE CASCADE`
- `PRIMARY KEY (id)`

## auth_audit

Nhật ký hành động authentication/account.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `user_id` | `uuid` | Không |
| `event_type` | `character varying` | Có |
| `detail` | `character varying` | Không |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `PRIMARY KEY (id)`

## auth_session

Session đăng nhập; khóa là hash token, không phải token gửi cho browser.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `token_hash` | `bytea` | Có |
| `user_id` | `uuid` | Có |
| `created_at` | `timestamp with time zone` | Có |
| `expires_at` | `timestamp with time zone` | Có |
| `last_used_at` | `timestamp with time zone` | Có |
| `revoked_at` | `timestamp with time zone` | Không |

Ràng buộc:

- `FOREIGN KEY (user_id) REFERENCES bms.auth_user(id) ON DELETE CASCADE`
- `PRIMARY KEY (token_hash)`

## auth_user

Tài khoản, hash mật khẩu và salt. Không chứa mật khẩu rõ.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `uuid` | Có |
| `username` | `character varying` | Có |
| `password_hash` | `bytea` | Có |
| `salt` | `bytea` | Có |
| `enabled` | `boolean` | Có |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |
| `password_changed_at` | `timestamp with time zone` | Có |
| `display_name` | `character varying` | Có |

Ràng buộc:

- `PRIMARY KEY (id)`
- `UNIQUE (username)`

## auth_user_role

Các role của tài khoản; một user có thể có nhiều role.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `user_id` | `uuid` | Có |
| `role` | `character varying` | Có |

Ràng buộc:

- `FOREIGN KEY (user_id) REFERENCES bms.auth_user(id) ON DELETE CASCADE`
- `PRIMARY KEY (user_id, role)`

## bms_string

Định danh PostgreSQL và bản đồng bộ cấu hình của một giàn. string_key liên hệ với ID runtime strN.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `uuid` | Có |
| `string_key` | `character varying` | Có |
| `display_name` | `character varying` | Có |
| `cell_count` | `integer` | Có |
| `brand` | `character varying` | Không |
| `model` | `character varying` | Không |
| `capacity_ah` | `numeric` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |
| `string_index` | `integer` | Không |
| `bridge_id` | `character varying` | Không |
| `start_ta_unit_id` | `integer` | Không |
| `cutoff_voltage` | `numeric` | Không |
| `float_voltage` | `numeric` | Không |
| `boost_voltage` | `numeric` | Không |
| `rated_resistance_uohm` | `numeric` | Không |
| `soc_checkpoint_policy` | `character varying` | Có |

Ràng buộc:

- `PRIMARY KEY (id)`
- `UNIQUE (string_key)`

## calibration_active_baseline

Con trỏ một baseline/curve hiện chọn cho mỗi giàn. Hiện writer chuyển con trỏ ở cuối discharge, loader còn kiểm tra event completed/approved.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `curve_version_id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `activated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (curve_version_id) REFERENCES bms.calibration_curve_version(id) ON DELETE RESTRICT`
- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE RESTRICT`
- `FOREIGN KEY (curve_version_id, string_id, calibration_event_id) REFERENCES bms.calibration_curve_version(id, string_id, calibration_event_id) ON DELETE RESTRICT`
- `PRIMARY KEY (string_id)`
- `UNIQUE (curve_version_id)`

## calibration_cell_cutoff_crossing

Endpoint lần đầu mỗi cell đạt <= cutoff trong một process attempt; capacity của cell và sample chứng cứ.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `calibration_stage_id` | `bigint` | Có |
| `calibration_process_id` | `bigint` | Có |
| `process_attempt_number` | `integer` | Có |
| `cell_index` | `integer` | Có |
| `before_sample_id` | `bigint` | Không |
| `after_sample_id` | `bigint` | Có |
| `cutoff_voltage_v` | `numeric` | Có |
| `crossing_measurement_time` | `timestamp with time zone` | Có |
| `cell_usable_capacity_ah` | `numeric` | Có |
| `interpolation_fraction` | `numeric` | Không |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (before_sample_id, calibration_event_id, calibration_stage_id) REFERENCES bms.calibration_sample(id, calibration_event_id, calibration_stage_id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_process_id, calibration_event_id, calibration_stage_id) REFERENCES bms.calibration_process(id, calibration_event_id, calibration_stage_id) ON DELETE RESTRICT`
- `FOREIGN KEY (after_sample_id, calibration_event_id, calibration_stage_id) REFERENCES bms.calibration_sample(id, calibration_event_id, calibration_stage_id) ON DELETE RESTRICT`
- `FOREIGN KEY (after_sample_id) REFERENCES bms.calibration_sample(id) ON DELETE RESTRICT`
- `FOREIGN KEY (before_sample_id) REFERENCES bms.calibration_sample(id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`
- `UNIQUE (calibration_process_id, process_attempt_number, cell_index)`

## calibration_cell_sample

Các measurement cell thuộc một calibration_sample; không phải bảng checkpoint.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `calibration_sample_id` | `bigint` | Có |
| `cell_index` | `integer` | Có |
| `voltage_v` | `numeric` | Không |
| `temperature_c` | `numeric` | Không |
| `resistance_uohm` | `integer` | Không |
| `soc_pct` | `numeric` | Không |
| `soc_method` | `character varying` | Không |
| `soh_pct` | `numeric` | Không |
| `soh_method` | `character varying` | Không |
| `quality` | `character varying` | Có |
| `availability_warning` | `character varying` | Không |

Ràng buộc:

- `FOREIGN KEY (calibration_sample_id) REFERENCES bms.calibration_sample(id) ON DELETE RESTRICT`
- `PRIMARY KEY (calibration_sample_id, cell_index)`

## calibration_curve_point

Các điểm Vcurve theo từng cell và phiên bản; giữ sample nguồn, Ah, rated milestone và actual DOD.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `curve_version_id` | `bigint` | Có |
| `cell_index` | `integer` | Có |
| `point_order` | `integer` | Có |
| `calibration_sample_id` | `bigint` | Có |
| `milestone_percent` | `numeric` | Có |
| `normalized_actual_dod_percent` | `numeric` | Có |
| `discharged_ah` | `numeric` | Có |
| `cell_voltage_v` | `numeric` | Có |
| `cell_temperature_c` | `numeric` | Không |
| `cell_resistance_uohm` | `integer` | Không |
| `cell_soc_pct` | `numeric` | Không |
| `cell_soh_pct` | `numeric` | Không |
| `string_voltage_v` | `numeric` | Không |
| `average_voltage_v` | `numeric` | Không |
| `quality` | `character varying` | Có |
| `usable` | `boolean` | Có |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (curve_version_id) REFERENCES bms.calibration_curve_version(id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_sample_id) REFERENCES bms.calibration_sample(id) ON DELETE RESTRICT`
- `PRIMARY KEY (curve_version_id, cell_index, point_order)`
- `UNIQUE (curve_version_id, cell_index, milestone_percent)`

## calibration_curve_version

Một phiên bản curve immutable được dựng từ sample đã persist của một attempt discharge.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `string_id` | `uuid` | Có |
| `calibration_stage_id` | `bigint` | Có |
| `calibration_process_id` | `bigint` | Có |
| `process_attempt_number` | `integer` | Có |
| `curve_schema_version` | `smallint` | Có |
| `capacity_reference_ah` | `numeric` | Có |
| `string_safe_usable_capacity_ah` | `numeric` | Có |
| `all_cells_endpoint_ah` | `numeric` | Có |
| `cell_count` | `integer` | Có |
| `point_count` | `integer` | Có |
| `content_hash` | `character varying` | Có |
| `published_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_process_id, calibration_event_id, calibration_stage_id) REFERENCES bms.calibration_process(id, calibration_event_id, calibration_stage_id) ON DELETE RESTRICT`
- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`
- `UNIQUE (calibration_process_id, process_attempt_number)`
- `UNIQUE (id, string_id, calibration_event_id)`

## calibration_discharge_runtime

Phần checkpoint đặc thù discharge; khóa đồng thời FK tới process_runtime; CÓ per_cell_state JSONB.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `calibration_process_id` | `bigint` | Có |
| `attempt_number` | `integer` | Có |
| `last_delta_ah` | `numeric` | Không |
| `raw_used_ah` | `numeric` | Có |
| `official_used_ah` | `numeric` | Có |
| `next_dod_milestone_percent` | `integer` | Có |
| `per_cell_state` | `jsonb` | Có |
| `crossed_cell_count` | `integer` | Có |
| `configured_cell_count` | `integer` | Không |
| `string_safe_usable_capacity_ah` | `numeric` | Không |
| `all_cells_endpoint_ah` | `numeric` | Không |
| `safety_state` | `character varying` | Có |
| `safety_triggered_at` | `timestamp with time zone` | Không |
| `frozen_used_ah` | `numeric` | Không |
| `safety_trigger_cells` | `jsonb` | Có |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_process_id, attempt_number) REFERENCES bms.calibration_process_runtime(calibration_process_id, attempt_number) ON DELETE RESTRICT`
- `PRIMARY KEY (calibration_process_id, attempt_number)`

## calibration_event

Hồ sơ gốc một lần calibration: loại, trạng thái, cấu hình đóng băng, version, kết quả, thông tin phê duyệt.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `string_id` | `uuid` | Có |
| `event_type` | `character varying` | Có |
| `status` | `character varying` | Có |
| `current_stage_id` | `bigint` | Không |
| `event_version` | `bigint` | Có |
| `measurement_revision` | `bigint` | Có |
| `record_schema_version` | `smallint` | Có |
| `configuration_snapshot` | `jsonb` | Có |
| `reference_calibration_event_id` | `bigint` | Không |
| `created_by` | `uuid` | Có |
| `created_by_name` | `character varying` | Có |
| `started_at` | `timestamp with time zone` | Không |
| `completed_at` | `timestamp with time zone` | Không |
| `closed_at` | `timestamp with time zone` | Không |
| `restart_revalidation_required` | `boolean` | Có |
| `blockers` | `jsonb` | Có |
| `missing_evidence` | `jsonb` | Có |
| `final_result` | `jsonb` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |
| `baseline_approved_at` | `timestamp with time zone` | Không |
| `baseline_approved_by` | `uuid` | Không |
| `baseline_approved_by_name` | `character varying` | Không |

Ràng buộc:

- `FOREIGN KEY (created_by) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE RESTRICT`
- `FOREIGN KEY (reference_calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (current_stage_id, id) REFERENCES bms.calibration_stage(id, calibration_event_id) ON DELETE RESTRICT`
- `FOREIGN KEY (baseline_approved_by) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`

## calibration_manual_evidence

Xác nhận thao tác/giá trị đo thủ công kèm actor và thiết bị; có thể liên kết đúng sample nguồn.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `calibration_stage_id` | `bigint` | Có |
| `evidence_type` | `character varying` | Có |
| `status` | `character varying` | Có |
| `numeric_value` | `numeric` | Không |
| `text_value` | `text` | Không |
| `unit` | `character varying` | Không |
| `instrument_id` | `character varying` | Không |
| `instrument_resolution` | `numeric` | Không |
| `instrument_accuracy` | `numeric` | Không |
| `calibration_reference` | `character varying` | Không |
| `actor_id` | `uuid` | Có |
| `actor_name` | `character varying` | Có |
| `note` | `text` | Không |
| `external_reference` | `character varying` | Không |
| `recorded_at` | `timestamp with time zone` | Có |
| `calibration_sample_id` | `bigint` | Không |

Ràng buộc:

- `FOREIGN KEY (calibration_sample_id, calibration_event_id, calibration_stage_id) REFERENCES bms.calibration_sample(id, calibration_event_id, calibration_stage_id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_stage_id, calibration_event_id) REFERENCES bms.calibration_stage(id, calibration_event_id) ON DELETE RESTRICT`
- `FOREIGN KEY (actor_id) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`

## calibration_process

Tiến trình đo tự động bên trong stage; attempt_number phân biệt lần chạy lại.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `calibration_stage_id` | `bigint` | Có |
| `process_order` | `integer` | Có |
| `process_type` | `character varying` | Có |
| `state` | `character varying` | Có |
| `sampling_policy` | `character varying` | Có |
| `properties` | `jsonb` | Có |
| `started_at` | `timestamp with time zone` | Không |
| `completed_at` | `timestamp with time zone` | Không |
| `started_by` | `uuid` | Không |
| `completed_by` | `uuid` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |
| `attempt_number` | `integer` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_stage_id, calibration_event_id) REFERENCES bms.calibration_stage(id, calibration_event_id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (started_by) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `FOREIGN KEY (completed_by) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`
- `UNIQUE (calibration_stage_id, process_order)`
- `UNIQUE (id, calibration_event_id, calibration_stage_id)`

## calibration_process_runtime

Checkpoint chung của một process attempt, gồm latest_measurement đầy đủ và trạng thái phục hồi.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `calibration_process_id` | `bigint` | Có |
| `attempt_number` | `integer` | Có |
| `snapshot_generation` | `uuid` | Không |
| `snapshot_sequence` | `bigint` | Không |
| `last_captured_at` | `timestamp with time zone` | Không |
| `last_current_measured_at` | `timestamp with time zone` | Không |
| `last_domain_current_a` | `numeric` | Không |
| `last_periodic_persisted_at` | `timestamp with time zone` | Không |
| `quality_signature` | `character varying` | Không |
| `checkpoint_data` | `jsonb` | Có |
| `latest_measurement` | `jsonb` | Có |
| `blockers` | `jsonb` | Có |
| `recommendation` | `character varying` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_process_id) REFERENCES bms.calibration_process(id) ON DELETE RESTRICT`
- `PRIMARY KEY (calibration_process_id, attempt_number)`

## calibration_process_transition

Audit riêng của process: start/complete/stop, actor và policy evidence.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `calibration_stage_id` | `bigint` | Có |
| `calibration_process_id` | `bigint` | Có |
| `from_state` | `character varying` | Không |
| `to_state` | `character varying` | Có |
| `action` | `character varying` | Có |
| `reason` | `character varying` | Không |
| `actor_id` | `uuid` | Không |
| `actor_name` | `character varying` | Không |
| `resulting_event_version` | `bigint` | Có |
| `occurred_at` | `timestamp with time zone` | Có |
| `evidence` | `jsonb` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_process_id, calibration_event_id, calibration_stage_id) REFERENCES bms.calibration_process(id, calibration_event_id, calibration_stage_id) ON DELETE RESTRICT`
- `FOREIGN KEY (actor_id) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`

## calibration_report

Bản report JSONB theo event; khác live snapshot và khác checkpoint.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `calibration_event_id` | `bigint` | Có |
| `report_schema_version` | `smallint` | Có |
| `report_data` | `jsonb` | Có |
| `generated_at` | `timestamp with time zone` | Có |
| `generated_by` | `uuid` | Có |
| `content_hash` | `character varying` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (generated_by) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `PRIMARY KEY (calibration_event_id)`

## calibration_sample

Lịch sử measurement được giữ theo interval/trigger hoặc final snapshot, có string measurement và provenance dòng điện.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `calibration_stage_id` | `bigint` | Có |
| `snapshot_generation` | `uuid` | Có |
| `snapshot_sequence` | `bigint` | Có |
| `measurement_time` | `timestamp with time zone` | Có |
| `persistence_reason` | `character varying` | Có |
| `quality` | `character varying` | Có |
| `blocker_reason` | `character varying` | Không |
| `raw_current_a` | `numeric` | Không |
| `domain_current_a` | `numeric` | Không |
| `current_direction` | `character varying` | Không |
| `mapping_version` | `bigint` | Không |
| `current_measured_at` | `timestamp with time zone` | Không |
| `current_quality` | `character varying` | Không |
| `string_voltage_v` | `numeric` | Không |
| `average_voltage_v` | `numeric` | Không |
| `ambient_temperature_c` | `numeric` | Không |
| `average_cell_temperature_c` | `numeric` | Không |
| `delta_seconds` | `numeric` | Không |
| `delta_ah` | `numeric` | Không |
| `raw_used_ah` | `numeric` | Không |
| `temperature_factor_kc` | `numeric` | Không |
| `corrected_used_ah` | `numeric` | Không |
| `soc_pct` | `numeric` | Không |
| `soc_method` | `character varying` | Không |
| `dod_pct` | `numeric` | Không |
| `float_target_voltage_v` | `numeric` | Không |
| `boost_target_voltage_v` | `numeric` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `representative_discharge_temperature_c` | `numeric` | Không |
| `midpoint_voltage_v` | `numeric` | Không |
| `calibration_process_id` | `bigint` | Không |
| `process_attempt_number` | `integer` | Không |

Ràng buộc:

- `FOREIGN KEY (calibration_process_id, calibration_event_id, calibration_stage_id) REFERENCES bms.calibration_process(id, calibration_event_id, calibration_stage_id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_stage_id, calibration_event_id) REFERENCES bms.calibration_stage(id, calibration_event_id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`
- `UNIQUE (calibration_event_id, snapshot_generation, snapshot_sequence)`
- `UNIQUE (id, calibration_event_id, calibration_stage_id)`

## calibration_sample_reason

Một sample có thể thỏa nhiều lý do giữ; reason_key phân biệt milestone/cell/trigger.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `calibration_sample_id` | `bigint` | Có |
| `persistence_reason` | `character varying` | Có |
| `reason_key` | `character varying` | Có |
| `milestone_value` | `numeric` | Không |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_sample_id) REFERENCES bms.calibration_sample(id) ON DELETE RESTRICT`
- `PRIMARY KEY (calibration_sample_id, persistence_reason, reason_key)`

## calibration_stage

Các bước workflow thuộc event. UI có thể gộp nhiều stage backend thành một bước hiển thị.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `stage_order` | `integer` | Có |
| `stage_type` | `character varying` | Có |
| `state` | `character varying` | Có |
| `property_schema_version` | `smallint` | Có |
| `properties` | `jsonb` | Có |
| `result` | `character varying` | Không |
| `blocker_code` | `character varying` | Không |
| `blocker_detail` | `jsonb` | Không |
| `started_at` | `timestamp with time zone` | Không |
| `completed_at` | `timestamp with time zone` | Không |
| `started_by` | `uuid` | Không |
| `completed_by` | `uuid` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (started_by) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `FOREIGN KEY (completed_by) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`
- `UNIQUE (id, calibration_event_id)`
- `UNIQUE (calibration_event_id, stage_order)`

## calibration_transition

Audit chuyển stage/event, actor, action và resulting_event_version.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `calibration_event_id` | `bigint` | Có |
| `calibration_stage_id` | `bigint` | Có |
| `from_state` | `character varying` | Không |
| `to_state` | `character varying` | Có |
| `action` | `character varying` | Có |
| `reason` | `character varying` | Không |
| `actor_id` | `uuid` | Không |
| `actor_name` | `character varying` | Không |
| `evidence` | `jsonb` | Có |
| `resulting_event_version` | `bigint` | Có |
| `transition_order` | `smallint` | Có |
| `occurred_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (actor_id) REFERENCES bms.auth_user(id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_event_id) REFERENCES bms.calibration_event(id) ON DELETE RESTRICT`
- `FOREIGN KEY (calibration_stage_id, calibration_event_id) REFERENCES bms.calibration_stage(id, calibration_event_id) ON DELETE RESTRICT`
- `PRIMARY KEY (id)`
- `UNIQUE (calibration_event_id, resulting_event_version, transition_order)`

## discharge_calibration_config

Cấu hình discharge tool cũ, độc lập configuration_snapshot của calibration_event.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `smallint` | Có |
| `direction` | `character varying` | Có |
| `automatic_mode` | `boolean` | Có |
| `automatic_start_current_a` | `numeric` | Có |
| `automatic_stop_current_a` | `numeric` | Có |
| `sample_interval_seconds` | `integer` | Có |
| `time_scale_factor` | `numeric` | Có |
| `invalid_sample_limit` | `integer` | Có |
| `rising_voltage_sample_limit` | `integer` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `PRIMARY KEY (id)`

## discharge_event

Event discharge tool cũ; không phải calibration_event mới.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `string_id` | `uuid` | Có |
| `event_type` | `character varying` | Có |
| `baseline_event_id` | `bigint` | Không |
| `current_a` | `numeric` | Không |
| `used_ah` | `numeric` | Không |
| `nominal_capacity_ah` | `numeric` | Không |
| `baseline_reference_ah` | `numeric` | Không |
| `computed_soh` | `numeric` | Không |
| `endpoint_reached` | `boolean` | Có |
| `status` | `character varying` | Có |
| `automatic_mode` | `boolean` | Có |
| `active_baseline` | `boolean` | Có |
| `automatic_start_current_a` | `numeric` | Không |
| `sample_interval_seconds` | `integer` | Có |
| `time_scale_factor` | `numeric` | Có |
| `invalid_sample_count` | `integer` | Có |
| `last_sample_at` | `timestamp with time zone` | Không |
| `failure_reason` | `character varying` | Không |
| `start_time` | `timestamp with time zone` | Có |
| `end_time` | `timestamp with time zone` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |
| `automatic_stop_current_a` | `numeric` | Không |
| `current_direction` | `character varying` | Không |
| `raw_current_a` | `numeric` | Không |
| `domain_current_a` | `numeric` | Không |
| `current_provenance` | `character varying` | Không |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id)`
- `FOREIGN KEY (baseline_event_id) REFERENCES bms.discharge_event(id)`
- `PRIMARY KEY (id)`

## discharge_sample

Sample mức string của discharge tool cũ.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `event_id` | `bigint` | Có |
| `sample_time` | `timestamp with time zone` | Có |
| `avg_voltage_v` | `numeric` | Không |
| `current_a` | `numeric` | Không |
| `delta_seconds` | `numeric` | Không |
| `used_ah` | `numeric` | Không |
| `temperature_c` | `numeric` | Không |
| `raw_current_a` | `numeric` | Không |
| `domain_current_a` | `numeric` | Không |
| `current_direction` | `character varying` | Không |
| `current_provenance` | `character varying` | Không |
| `sample_valid` | `boolean` | Không |

Ràng buộc:

- `FOREIGN KEY (event_id) REFERENCES bms.discharge_event(id) ON DELETE CASCADE`
- `PRIMARY KEY (id)`

## email_alert_event

Trạng thái dedupe/delivery gần nhất theo email event_key; không phải toàn bộ lịch sử gửi SMTP.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `event_key` | `character varying` | Có |
| `active` | `boolean` | Có |
| `last_sent_at` | `timestamp with time zone` | Không |
| `last_delivery_status` | `character varying` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `PRIMARY KEY (event_key)`

## latest_value

Schema giá trị mới nhất dạng metric dự trù; không phải nơi giữ BmsMonitoringSnapshot hiện tại.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `cell_index` | `integer` | Có |
| `metric` | `character varying` | Có |
| `value` | `numeric` | Không |
| `quality` | `character varying` | Không |
| `measured_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id, cell_index, metric)`

## measurement_hourly

Schema hourly dạng metric dự trù; khác monitoring_hourly đang có writer.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `hour_start` | `timestamp with time zone` | Có |
| `string_id` | `uuid` | Có |
| `cell_index` | `integer` | Có |
| `metric` | `character varying` | Có |
| `min_value` | `numeric` | Không |
| `max_value` | `numeric` | Không |
| `avg_value` | `numeric` | Không |
| `sample_count` | `bigint` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (hour_start, string_id, cell_index, metric)`

## measurement_raw

Schema history dạng metric dự trù; chưa thấy writer trong MaxiEMS Java hiện tại.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `measured_at` | `timestamp with time zone` | Có |
| `string_id` | `uuid` | Có |
| `cell_index` | `integer` | Có |
| `metric` | `character varying` | Có |
| `value` | `numeric` | Không |
| `quality` | `character varying` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (measured_at, string_id, cell_index, metric)`

## monitoring_5m

Aggregate 5 phút từ monitoring_raw: min/max/avg/count, chất lượng, alarm mask OR và mixed_reference.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `bucket_start` | `timestamp with time zone` | Có |
| `bucket_end` | `timestamp with time zone` | Có |
| `sample_count` | `bigint` | Có |
| `first_captured_at` | `timestamp with time zone` | Có |
| `last_captured_at` | `timestamp with time zone` | Có |
| `reference_event_id` | `bigint` | Không |
| `reference_curve_version_id` | `bigint` | Không |
| `reference_process_id` | `bigint` | Không |
| `reference_process_attempt` | `integer` | Không |
| `reference_float_sample_id` | `bigint` | Không |
| `reference_voc_sample_id` | `bigint` | Không |
| `reference_content_hash` | `character varying` | Không |
| `mixed_reference` | `boolean` | Có |
| `last_operating_mode` | `character varying` | Có |
| `last_operating_mode_quality` | `character varying` | Có |
| `alarm_mask_or` | `integer` | Có |
| `stale_sample_count` | `bigint` | Có |
| `metrics_min` | `jsonb` | Có |
| `metrics_max` | `jsonb` | Có |
| `metrics_avg` | `jsonb` | Có |
| `metrics_count` | `jsonb` | Có |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id, bucket_start)`

## monitoring_alarm_occurrence

Một lần alarm xảy ra: raise/clear, measurement/threshold, reference và policy lúc phát sinh.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `string_id` | `uuid` | Có |
| `alarm_type` | `character varying` | Có |
| `subject_key` | `character varying` | Có |
| `cell_index` | `integer` | Không |
| `status` | `character varying` | Có |
| `condition_active` | `boolean` | Có |
| `acknowledged_at` | `timestamp with time zone` | Không |
| `acknowledged_by` | `character varying` | Không |
| `raised_at` | `timestamp with time zone` | Có |
| `condition_cleared_at` | `timestamp with time zone` | Không |
| `cleared_at` | `timestamp with time zone` | Không |
| `trigger_observed_value` | `double precision` | Không |
| `trigger_threshold_value` | `double precision` | Không |
| `trigger_reason` | `character varying` | Không |
| `trigger_generation` | `uuid` | Có |
| `trigger_sequence` | `bigint` | Có |
| `trigger_captured_at` | `timestamp with time zone` | Có |
| `reference_event_id` | `bigint` | Không |
| `reference_curve_version_id` | `bigint` | Không |
| `reference_process_id` | `bigint` | Không |
| `reference_process_attempt` | `integer` | Không |
| `reference_float_sample_id` | `bigint` | Không |
| `reference_voc_sample_id` | `bigint` | Không |
| `reference_content_hash` | `character varying` | Không |
| `active_calibration_event_id` | `bigint` | Không |
| `active_calibration_stage_id` | `bigint` | Không |
| `active_calibration_process_id` | `bigint` | Không |
| `active_event_type` | `character varying` | Không |
| `active_stage_type` | `character varying` | Không |
| `active_process_type` | `character varying` | Không |
| `active_charge_current_limit_a` | `double precision` | Không |
| `policy_version` | `integer` | Có |
| `raise_samples` | `integer` | Có |
| `clear_samples` | `integer` | Có |
| `hysteresis_value` | `double precision` | Có |
| `hysteresis_unit` | `character varying` | Có |
| `latching` | `boolean` | Có |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (id)`

## monitoring_alarm_processor_state

Watermark source/publication của alarm processor.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `last_generation` | `uuid` | Không |
| `last_sequence` | `bigint` | Không |
| `last_captured_at` | `timestamp with time zone` | Không |
| `updated_at` | `timestamp with time zone` | Có |
| `last_publication_generation` | `uuid` | Không |
| `last_publication_revision` | `bigint` | Không |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id)`

## monitoring_alarm_state

Trạng thái machine hiện tại cho (string, alarm type, subject), gồm counter debounce và occurrence đang mở.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `alarm_type` | `character varying` | Có |
| `subject_key` | `character varying` | Có |
| `cell_index` | `integer` | Không |
| `lifecycle_status` | `character varying` | Có |
| `raise_count` | `integer` | Có |
| `clear_count` | `integer` | Có |
| `condition_active` | `boolean` | Có |
| `occurrence_id` | `bigint` | Không |
| `last_observed_value` | `double precision` | Không |
| `last_threshold_value` | `double precision` | Không |
| `last_reason` | `character varying` | Không |
| `last_generation` | `uuid` | Không |
| `last_sequence` | `bigint` | Không |
| `last_captured_at` | `timestamp with time zone` | Không |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (occurrence_id) REFERENCES bms.monitoring_alarm_occurrence(id) ON DELETE SET NULL`
- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id, alarm_type, subject_key)`

## monitoring_alarm_transition

Các mốc thay đổi của occurrence; không phải mọi measurement đi qua evaluator.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `occurrence_id` | `bigint` | Có |
| `transition_type` | `character varying` | Có |
| `transitioned_at` | `timestamp with time zone` | Có |
| `actor` | `character varying` | Không |
| `observed_value` | `double precision` | Không |
| `threshold_value` | `double precision` | Không |
| `reason` | `character varying` | Không |
| `source_generation` | `uuid` | Có |
| `source_sequence` | `bigint` | Có |
| `source_captured_at` | `timestamp with time zone` | Có |
| `reference_event_id` | `bigint` | Không |
| `reference_curve_version_id` | `bigint` | Không |
| `reference_process_id` | `bigint` | Không |
| `reference_process_attempt` | `integer` | Không |
| `reference_float_sample_id` | `bigint` | Không |
| `reference_voc_sample_id` | `bigint` | Không |
| `reference_content_hash` | `character varying` | Không |
| `policy_version` | `integer` | Có |
| `raise_samples` | `integer` | Có |
| `clear_samples` | `integer` | Có |
| `hysteresis_value` | `double precision` | Có |
| `hysteresis_unit` | `character varying` | Có |
| `latching` | `boolean` | Có |

Ràng buộc:

- `FOREIGN KEY (occurrence_id) REFERENCES bms.monitoring_alarm_occurrence(id) ON DELETE CASCADE`
- `PRIMARY KEY (id)`

## monitoring_history_state

Watermark chống ghi trùng và kiểm soát cadence của history writer.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `last_seen_generation` | `uuid` | Không |
| `last_seen_sequence` | `bigint` | Không |
| `last_seen_captured_at` | `timestamp with time zone` | Không |
| `last_persisted_captured_at` | `timestamp with time zone` | Không |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id)`

## monitoring_hourly

Aggregate 1 giờ trực tiếp từ monitoring_raw; không lấy trung bình các average trong monitoring_5m.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `bucket_start` | `timestamp with time zone` | Có |
| `bucket_end` | `timestamp with time zone` | Có |
| `sample_count` | `bigint` | Có |
| `first_captured_at` | `timestamp with time zone` | Có |
| `last_captured_at` | `timestamp with time zone` | Có |
| `reference_event_id` | `bigint` | Không |
| `reference_curve_version_id` | `bigint` | Không |
| `reference_process_id` | `bigint` | Không |
| `reference_process_attempt` | `integer` | Không |
| `reference_float_sample_id` | `bigint` | Không |
| `reference_voc_sample_id` | `bigint` | Không |
| `reference_content_hash` | `character varying` | Không |
| `mixed_reference` | `boolean` | Có |
| `last_operating_mode` | `character varying` | Có |
| `last_operating_mode_quality` | `character varying` | Có |
| `alarm_mask_or` | `integer` | Có |
| `stale_sample_count` | `bigint` | Có |
| `metrics_min` | `jsonb` | Có |
| `metrics_max` | `jsonb` | Có |
| `metrics_avg` | `jsonb` | Có |
| `metrics_count` | `jsonb` | Có |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id, bucket_start)`

## monitoring_raw

History operational mức string (17 đại lượng cùng quality/reference/context); không chứa measurement từng cell.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `source_generation` | `uuid` | Có |
| `source_sequence` | `bigint` | Có |
| `captured_at` | `timestamp with time zone` | Có |
| `current_measured_at` | `timestamp with time zone` | Không |
| `current_quality` | `character varying` | Có |
| `stale` | `boolean` | Có |
| `reference_event_id` | `bigint` | Không |
| `reference_curve_version_id` | `bigint` | Không |
| `reference_process_id` | `bigint` | Không |
| `reference_process_attempt` | `integer` | Không |
| `reference_float_sample_id` | `bigint` | Không |
| `reference_voc_sample_id` | `bigint` | Không |
| `reference_content_hash` | `character varying` | Không |
| `operating_mode` | `character varying` | Có |
| `operating_mode_source` | `character varying` | Có |
| `operating_mode_quality` | `character varying` | Có |
| `current_direction_mapping` | `character varying` | Có |
| `alarm_mask` | `integer` | Có |
| `quality_warning` | `character varying` | Không |
| `battery_voltage_v` | `double precision` | Không |
| `midpoint_voltage_v` | `double precision` | Không |
| `battery_current_a` | `double precision` | Không |
| `battery_power_w` | `double precision` | Không |
| `float_current_a` | `double precision` | Không |
| `min_cell_voltage_v` | `double precision` | Không |
| `max_cell_voltage_v` | `double precision` | Không |
| `average_cell_voltage_v` | `double precision` | Không |
| `max_cell_resistance_uohm` | `integer` | Không |
| `average_cell_resistance_uohm` | `double precision` | Không |
| `ambient_temperature_c` | `double precision` | Không |
| `max_cell_temperature_c` | `double precision` | Không |
| `average_cell_temperature_c` | `double precision` | Không |
| `battery_soc_pct` | `double precision` | Không |
| `remaining_discharge_hours` | `double precision` | Không |
| `battery_soh_pct` | `double precision` | Không |
| `minimum_cell_soh_pct` | `double precision` | Không |
| `persisted_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id, source_generation, source_sequence)`

## schema_version

Theo dõi phiên bản schema nền; không phải phiên bản từng calibration event.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `version` | `integer` | Có |
| `applied_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `PRIMARY KEY (version)`

## site_setting

Thiết lập site theo key/value JSONB; API site hiện phục vụ tên site.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `setting_key` | `character varying` | Có |
| `setting_value` | `jsonb` | Có |
| `updated_at` | `timestamp with time zone` | Có |
| `updated_by` | `uuid` | Không |

Ràng buộc:

- `FOREIGN KEY (updated_by) REFERENCES bms.auth_user(id)`
- `PRIMARY KEY (setting_key)`

## soc_estimator_checkpoint

Một hàng SoC restart state/giàn: cell_state JSONB, source identity và reference identity.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `string_key` | `character varying` | Có |
| `schema_version` | `smallint` | Có |
| `cell_count` | `integer` | Có |
| `source_generation` | `uuid` | Có |
| `source_sequence` | `bigint` | Có |
| `measurement_time` | `timestamp with time zone` | Có |
| `reference_event_id` | `bigint` | Có |
| `reference_curve_version_id` | `bigint` | Có |
| `reference_process_id` | `bigint` | Có |
| `reference_process_attempt` | `integer` | Có |
| `reference_content_hash` | `character varying` | Có |
| `cell_state` | `jsonb` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id)`
- `UNIQUE (string_key)`

## soc_voltage_curve

Curve voltage/SoC mức string do discharge tool cũ publish; không phải curve per-cell mới.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `bigint` | Có |
| `string_id` | `uuid` | Có |
| `source_event_id` | `bigint` | Có |
| `soc_pct` | `numeric` | Có |
| `voltage_v` | `numeric` | Có |
| `sample_count` | `integer` | Có |
| `active` | `boolean` | Có |
| `created_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (source_event_id) REFERENCES bms.discharge_event(id)`
- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (id)`

## soh_schedule

Schema lịch chạy SoH dự trù; không đồng nghĩa với lịch OpenMUC legacy.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `uuid` | Có |
| `string_id` | `uuid` | Có |
| `schedule_type` | `character varying` | Có |
| `cron_expression` | `character varying` | Không |
| `enabled` | `boolean` | Có |
| `created_at` | `timestamp with time zone` | Có |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (id)`

## string_operation

Bản ghi thao tác quản lý string. Không phải checkpoint đo lường.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `id` | `uuid` | Có |
| `string_id` | `uuid` | Không |
| `operation_type` | `character varying` | Có |
| `status` | `character varying` | Có |
| `requested_by` | `uuid` | Không |
| `error_message` | `character varying` | Không |
| `created_at` | `timestamp with time zone` | Có |
| `completed_at` | `timestamp with time zone` | Không |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE SET NULL`
- `FOREIGN KEY (requested_by) REFERENCES bms.auth_user(id)`
- `PRIMARY KEY (id)`

## string_threshold

Threshold cấu hình tĩnh của giàn; hiện Email/FE legacy dùng, khác threshold theo baseline của Monitoring.

| Cột | Kiểu PostgreSQL | Bắt buộc |
|---|---|---|
| `string_id` | `uuid` | Có |
| `low_voltage` | `numeric` | Không |
| `high_voltage` | `numeric` | Không |
| `high_temperature` | `numeric` | Không |
| `high_resistance` | `numeric` | Không |
| `rated_resistance_uohm` | `numeric` | Không |
| `updated_at` | `timestamp with time zone` | Có |

Ràng buộc:

- `FOREIGN KEY (string_id) REFERENCES bms.bms_string(id) ON DELETE CASCADE`
- `PRIMARY KEY (string_id)`
