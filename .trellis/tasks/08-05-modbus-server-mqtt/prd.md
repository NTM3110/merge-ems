# Custom BMS Modbus/TCP Server

## Goal

Expose MaxiEMS BMS data as a read-only Modbus/TCP server with the fixed input
register layout in `/home/shou/Documents/ATEnergy/BMS/docs/Modbus Server Register Table.xlsx`.
The Modbus TCP port and unit ID must be configurable.

## Confirmed Contract

- The supplied spreadsheet defines 1-based `3xxxx` input-register references.
  The custom server uses zero-based Modbus protocol offsets, so every
  spreadsheet `Data Address(1-based)` value is reduced by one.
- Each string receives the same map at a stride of 10,000 protocol addresses:
  `offset = baseOffset + ((stringIndex - 1) * 10_000)`.
- Cell blocks cover 110 cells: cell resistance at addresses 1001-1110; cell
  voltage 1301-1410; cell temperature 1601-1710; cell SoC 1901-2010; and cell
  SoH 2201-2310.
- String aggregate addresses are 3001-5001, including current, ambient
  temperature, SoC/SoH, voltage/resistance/temperature extrema and averages,
  cell IDs, and string alarm status.
- Cell voltage is a one-register integer in millivolts (three decimal V
  places); cell temperature is a one-register integer in deci-degrees Celsius
  (one decimal C place); cell SoC/SoH are one-register integer percentages.
- Aggregate SoC and SoH use one decimal place; voltage uses three decimal
  places; resistance uses no decimal places; temperature uses one decimal
  place; and cell-ID fields are integers. String alarm status is `0` or `1`.
- Total current at address 3001 is signed and uses one decimal place: publish
  `round(currentAmps * 10)` and decode non-sentinel words by dividing by 10.
- Every unavailable register value is the raw word `0xFFFF`. Clients must test
  for this sentinel before applying signed conversion or decimal scaling.
- String alarm status at address 5001 is `1` when any cell snapshot has an
  availability warning or the string snapshot has a TC communication warning;
  otherwise it is `0`.
- The existing calculator's immutable `BmsStringSnapshot` is the data source;
  the Modbus server must not issue serial/Modbus reads or change BMS lifecycle.

## Requirements

- Provide a configurable, read-only Modbus/TCP service with port and unit-ID
  ConfigAdmin properties. The default port is `1502`.
- Implement FC4 Input Register reads for every spreadsheet register. Reject
  writes and addresses outside the supported map.
- Map each configured string calculator snapshot to its deterministic 10,000
  address block without changing existing TA/TC addressing or polling.
- Preserve the spreadsheet's integer scaling and document all aggregate field
  scaling, signedness, unavailable-data sentinel, and alarm word semantics.
- Bind only to an explicit configured TCP port and report startup/bind errors
  through component state/logging.

## Acceptance Criteria

- A Modbus/TCP client can read the spreadsheet's cell and aggregate addresses
  for each configured string using the configured unit ID and port.
- Cell values equal the latest published calculator snapshot after the specified
  integer conversion; a read never combines values from different snapshots.
- String 2 uses the same fields 10,000 offsets after String 1.
- Unsupported function codes, writes, and unmapped addresses return Modbus
  exceptions without changing Edge configuration or BMS data.
- Focused tests cover address translation, 110-cell boundaries, scaling,
  unavailable data, alarm status, configurable port/unit ID, and FC4 reads.

## Out Of Scope

- MQTT setup and publishing.
- Changing TA/TC Modbus unit IDs, serial settings, calculator behavior, or
  BMS string lifecycle.
- Implementing writable Modbus registers.
- Multiple, independently addressable alarm registers; this is a later
  extension.
