# Core BMS string API

This is the first MaxiEMS BMS vertical slice. It is served through the Edge WebSocket JSON-RPC endpoint and is intended for the existing Svelte BMS UI.

## Ownership

| Data | Owner |
|---|---|
| String name, cell count, battery metadata and thresholds | PostgreSQL `bms.bms_string` and `bms.string_threshold` |
| TA, TC and Modbus bridge references | OpenEMS ConfigurationAdmin |
| Current measurements and calculated values | Immutable `BmsMonitoringSnapshot` published by the monitoring controller |

PostgreSQL does not mirror TA/TC component properties. Each string supplies its dedicated bridge ID, while the TC component always uses Modbus unit `206`.

## Calls

Every call requires the PostgreSQL-authenticated opaque `token`. `create`, `update` and `delete` require `BMS_OPERATOR`; `list`, `getData` and `readiness` require `BMS_VIEWER` or a higher role.

### `bms.strings.create`

```json
{
  "method": "bms.strings.create",
  "params": {
    "token": "opaque-session-token",
    "stringName": "Battery string 1",
    "cellQty": 24,
    "cellBrand": "Huasu",
    "cellModel": "TA",
    "ratedCapacity": 200,
    "cutoffVoltage": 1.8,
    "floatVoltage": 2.25,
    "boostVoltage": 2.4,
    "rNew": 1450,
    "highResistanceThreshold": 1900,
    "highTemperatureThreshold": 50,
    "lowVoltageThreshold": 1.8,
    "highVoltageThreshold": 2.5,
    "serialPortId": "modbus-string-1",
    "startTaUnitId": 1
  }
}
```

The response includes the stored string definition, `active`, `statusMessage`, `stringData`, and one `cellsData` entry per configured TA. It can initially be inactive while Modbus components are activating or have not received values.

### `bms.strings.update`

Uses the same fields as `create` and additionally requires `stringIndex`. Runtime
OSGi configuration and PostgreSQL metadata are updated as one compensated
operation; persistence failure restores the previous runtime definition.

### `bms.strings.list`

Returns `{ "strings": [...] }` with Svelte-compatible `BatteryString` fields.

### `bms.strings.getData`

```json
{
  "method": "bms.strings.getData",
  "params": { "token": "opaque-session-token", "stringIndex": 1 }
}
```

The service reads one immutable monitoring snapshot per request and projects the
legacy response shape from its embedded calculation snapshot. Conversion and
fallback rules remain compatible with the original TA/TC response contract.
The response also includes `calculationStatus`, midpoint voltage, per-cell
availability warnings, and nullable `monitoring` metadata (source/publication
identity, reference, operating mode, quality, thresholds, alarm evaluations,
mask and details). This metadata comes from the same captured monitoring frame
as `stringData`/`cellsData`; measurements and cells are not duplicated inside
`monitoring`. Persisted alarm occurrences must be read separately via
`bms.monitoring.alarms.list`.
Response alarm list cũng có `processorCheckpoint` gồm
`publicationGeneration`, `publicationRevision`, `processedAt` để chẩn đoán lần
xử lý cuối của alarm processor. FE hiện chưa so sánh checkpoint này với
`getData.monitoring` hoặc hiển thị trạng thái “đang đồng bộ”; badge alarm lấy
theo occurrence list đã persist.

### `bms.strings.readiness`

Returns `{ "trace": null }` when no create/update operation is being observed,
otherwise returns the bounded TA/TC/component/calculator activation trace.

### `bms.strings.delete`

Deletes only the selected string's TA/TC configurations and its PostgreSQL metadata. It never recreates or deletes unrelated strings.

## Activation conditions

1. Configure the `MaxiEMS BMS PostgreSQL` OpenEMS component with the PostgreSQL host, database, user, and password.
2. Configure the platform authentication bootstrap account, then authenticate with `platformAuthenticate` to obtain the opaque token.
3. Ensure the bridge named by `serialPortId` is already configured and dedicated to that string.
4. Create the string, then poll `bms.strings.getData` from Svelte while its components activate.
