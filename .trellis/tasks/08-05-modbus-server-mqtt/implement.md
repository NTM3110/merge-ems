# Custom BMS Modbus/TCP Server Implementation Plan

1. Add J2Mod and required OpenEMS dependencies to controller-tools and create a
   factory ConfigAdmin controller with `port`, `unitId`, and enabled settings.
2. Implement a fixed FC4 process image that resolves the requested string block
   and calculator snapshot, validates range/count, and encodes the documented
   register fields.
3. Implement listener startup, stop, configuration replacement, error state,
   and component logging without altering BMS polling.
4. Add a default ConfigAdmin template and deployment/release packaging support
   only after confirming the requested runtime port default.
5. Add focused JUnit tests for address translation, all scaling paths,
   unavailable values, 110-cell boundaries, string stride, alarm status, and
   invalid requests.
6. Compile the controller bundle and run affected tests. Verify with a Modbus
   TCP client against a demo or target snapshot.

## Validation

- `./gradlew :io.openems.edge.controller.tools:test --no-daemon`
- `./gradlew :io.openems.edge.controller.tools:compileJava --no-daemon`
- Modbus client FC4 reads at offsets 1000, 1300, 1600, 1900, 2200, and 3000
  using the configured unit ID.
- Assert a String 2 field is available at String 1's offset plus 10,000.
- Assert writes and unmapped offsets return Modbus exceptions.

## Rollback

Delete or disable the new controller ConfigAdmin record. This closes only the
custom TCP listener and leaves BMS acquisition and the existing generic Modbus
API unchanged.
