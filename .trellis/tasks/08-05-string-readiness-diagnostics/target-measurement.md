# Target Measurement: 110-to-10 Cell Update

## Observation

- Date: 2026-08-05
- Operation: reconfigure String 1 from 110 cells to 10 cells on target hardware.
- User-observed usable-data delay: approximately 15 minutes.
- Incorrect initial result: readiness completed immediately and the 10-cell page displayed an approximately 238.5 V aggregate from the former 110-cell snapshot.

## Evidence

- The target log shows repeated `Trying to restart Component` entries for the calculator, TC, and TA components.
- Calculator activation occurs during staggered TA activation/deactivation, followed by repeated `Unable to calculate BMS string [1]: null` cycle errors.
- `OsgiValidateWorker` requires three failed validation observations before rewriting a configuration, processes one restart per pass, and uses five-second checks after configuration events.

## Attribution

- False diagnostic completion: old component objects remained resolvable under reused IDs, and readiness accepted their non-null retained channel values without checking object identity or channel timestamps.
- Confused display: `BmsStringDataReader` paired the new 10-cell definition with a temporally fresh 110-cell calculator snapshot and copied its aggregate values.
- Long recovery: destructive delete/recreate creates many asynchronously inactive components; validator recovery is staggered by its three-check, one-restart-per-pass policy. The supplied log does not contain enough successful-read timing to calculate every minute of the reported delay exactly.

## Correctness Response

- Require replacement TA, TC, and calculator object identities before exposing
  a subsequent matching-shape snapshot; keep post-operation channel timestamps
  as read-coverage diagnostics rather than the exposure barrier.
- Require calculator snapshot cell count to match the active definition.
- Hide live values until the replacement component set is available and a
  subsequent matching-shape snapshot is accepted.
- Preserve lifecycle and Modbus behavior until a separate optimization is designed and tested.
