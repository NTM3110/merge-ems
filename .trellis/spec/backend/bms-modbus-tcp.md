# BMS Modbus/TCP Server

## Scenario: Fixed BMS input-register export

### 1. Scope / Trigger
- Trigger: `Controller.Bms.ModbusTcp` exposes BMS calculator data to a PLC that requires the fixed workbook register layout.
- It is separate from `Controller.Api.ModbusTcp.ReadOnly`; never use the generic component-model map where a stable PLC map is required.

### 2. Signatures
- ConfigAdmin factory PID: `Controller.Bms.ModbusTcp`.
- Properties: `id`, `enabled`, `port` (default `1502`), and `unitId` (1-247).
- Protocol: Modbus/TCP unit ID from `unitId`, FC4 Input Registers only.

### 3. Contracts
- Source every request from one immutable `BmsStringSnapshot` reference per string. The server must never poll TA/TC components or issue serial requests.
- Workbook addresses are 1-based; the Modbus request offset is `workbookAddress - 1`. String N adds `(N - 1) * 10_000`.
- Cell ranges are resistance 1001-1110, voltage 1301-1410, temperature 1601-1710, SoC 1901-2010, and SoH 2201-2310. Aggregate fields are 3001-5001.
- Scale voltage by 1000, temperature by 10, aggregate SoC/SoH by 10, current by signed 10, and cell SoC/SoH/resistance/IDs by 1.
- `0xFFFF` means unavailable. Check it before signed conversion or scaling. A value that would encode to `0xFFFF`, including `-0.1 A`, is unavailable because the sentinel is reserved.
- Register 5001 is `1` when any cell has an availability warning or the snapshot has a string warning; otherwise it is `0`.

### 4. Validation & Error Matrix
| Condition | Result |
| --- | --- |
| Port outside 1-65535 or unit ID outside 1-247 | Log configuration error; do not bind |
| FC4 request crosses a string block, exceeds 125 registers, or is unmapped | Modbus illegal-address exception |
| Requested string has no configured calculator | Modbus illegal-address exception |
| Snapshot/value is null, non-finite, or sentinel-colliding | Return raw `0xFFFF` |
| FC3 or a write request | Reject; no BMS value/configuration changes |

### 5. Good/Base/Bad Cases
- Good: FC4 offset 1300 returns cell 1 voltage from the latest String 1 snapshot scaled in mV.
- Base: FC4 offset 11300 addresses the same voltage field for String 2.
- Bad: expose the generic OpenEMS component map or read TA channels directly; neither preserves the PLC contract nor atomic snapshot semantics.

### 6. Tests Required
- Assert first/last cell fields, 10,000-string stride, every scale, binary alarm, null/non-finite data, and `0xFFFF` collision behavior.
- Assert invalid ranges, unknown strings, and FC3 rejection return Modbus exceptions.
- Start a J2Mod TCP slave and assert FC4 succeeds with a non-default unit ID.

### 7. Wrong vs Correct
#### Wrong
```java
var current = calculator.latestSnapshot().stringCurrent();
return (int) Math.round(current * 10);
```

#### Correct
```java
var scaled = value == null ? null : Math.round(value * 10);
return scaled == null || ((int) scaled & 0xffff) == UNAVAILABLE
        ? UNAVAILABLE
        : (int) scaled & 0xffff;
```

`0xFFFF` is a protocol sentinel, not a valid exported measurement.
