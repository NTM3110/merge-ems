# Discharge Calibration Implementation Design

## Scope

This task keeps implementation contained to existing discharge-calibration service,
maintenance API, and calibration UI surfaces. It does not introduce new hardware
channels.

## Approach

- Treat signed current and domain current as first-class values in the calibration
  domain and document the conversion at one boundary.
- Centralize startup and state transitions in `DischargeCalibrationService` so
  `AUTO` mode and manual mode follow one deterministic branch.
- Keep API shapes stable where possible; where shape changes are unavoidable,
  preserve backward compatibility with optional fields.
- Add focused tests before expanding behavior to avoid regressions in readiness and
  reporting paths.

## Data and Contracts

- `discharge_calibration_config.direction` maps the raw device sign at event
  creation. `POSITIVE` means raw positive is discharge; `NEGATIVE` means raw
  negative is discharge. Domain current remains positive for discharge and
  negative for charge regardless of this mapping.
- Snapshot the selected mapping onto each event. Runtime decisions use the event
  mapping, so saving global config affects new events without reinterpreting an
  event already pending/running or its historical samples.
- Calibration samples retain the raw measurement and the derived domain current
  used for decisions. Existing `current_a` values remain readable with explicit
  legacy/unknown provenance instead of being silently converted.
- Reuse existing task/event tables and reuse current naming conventions.

## Security

- Apply/confirm admin-only checks for operations that mutate calibration runtime
  state.
- Keep read-only diagnostics and history paths read accessible to authorized
  sessions.

## Validation Plan

- Add negative/positive-direction test cases at service level.
- Test that changing global direction does not alter an existing event.
- Add an API-level contract test for start/stop permission and sign handling.
- Add a minimal UI smoke check for direction configuration roundtrip.
