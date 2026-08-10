# Custom BMS Modbus/TCP Server Design

## Architecture

Add a read-only factory controller in `io.openems.edge.controller.tools`. It
opens a J2Mod Modbus/TCP slave with configured `port` and `unitId`, and reads
only the immutable `BmsStringSnapshot` exposed by each configured string
calculator. It neither creates components nor performs serial requests.

The controller owns a fixed `ProcessImage` implementation for FC4. It translates
zero-based requests into the spreadsheet's 1-based field addresses and returns
only `SimpleInputRegister` words. Unsupported functions, writes, and unmapped
addresses use Modbus exceptions.

## Addressing

- Register request offset: spreadsheet `Data Address(1-based) - 1`.
- String block offset: `(stringIndex - 1) * 10_000`.
- Supported fixed field ranges per block: resistance 1001-1110, voltage
  1301-1410, temperature 1601-1710, SoC 1901-2010, SoH 2201-2310, and aggregate
  values 3001-5001.
- Only configured calculator snapshots are exported. Unconfigured string blocks
  return illegal address rather than fabricated values.

## Value Contract

- Cell/aggregate voltage: `round(volts * 1000)`.
- Cell/aggregate temperature: `round(degreesC * 10)`.
- Cell/aggregate SoC and SoH: `round(percent * 10)`.
- Resistance: whole micro-ohms.
- Total current: signed `round(amps * 10)`.
- Cell-ID fields: integer cell index.
- Missing/null/non-finite values: raw `0xFFFF`.
- Alarm 5001: `1` when any cell has `availabilityWarning` or the snapshot has
  `stringWarning`; otherwise `0`.

## Operational Behavior

- ConfigAdmin changes restart the TCP listener safely.
- The default port is the unprivileged `1502`; deployment users can configure
  port 502 only when the service account has the required bind capability.
- Existing OpenEMS generic Modbus API remains unchanged and may coexist only on
  a distinct port.
- Disabling or deleting the controller closes the listening socket.

## Deferred

- MQTT publishing.
- Individual alarm-register bitmaps.
- Writable registers and commands.
