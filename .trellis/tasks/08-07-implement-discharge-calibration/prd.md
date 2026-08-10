# Implement Discharge Calibration

## Goal

Resolve the remaining discharge-calibration contract gaps so the domain sign
convention, runtime behavior, and data provenance are consistent from UI through
service and persistence.

## Problem Statement

Current discharge-calibration behavior is partially implemented but has unresolved
alignment issues around current direction, automatic control, and evidence quality.
This task captures the first implementation pass to remove unsafe ambiguity and
make calibration state trustworthy.

## Requirements

1. **Unify domain current sign**
   - Use the established convention consistently: charge negative, discharge
     positive across service logic, stored samples, and API payloads.
2. **Honor configured direction**
   - The worker must apply the user-configured direction when deciding start/stop
     conditions.
3. **Expose provenance clearly**
    - Persist and expose raw vs domain current values, sample validity, and
      calibration lifecycle status transitions.
    - Preserve the direction mapping used by each event so later configuration
      changes cannot reinterpret historical Ah or current samples.
4. **Reduce operator confusion**
   - Keep UI and service behavior aligned so direction changes and automatic
     mode semantics are observable and deterministic.
5. **Improve safety and auditing**
   - Enforce role/authorization checks for calibration start/stop/config updates
     where they are currently missing or inconsistent.

## Acceptance Criteria

- A discharge-calibration cycle no longer inverts current direction implicitly.
- The configured direction in persistence is honored by runtime logic without
  requiring a manual restart.
- Calibration logs show explicit current-domain mapping for manual review.
- Existing and new event/sample reads label current semantics without silently
  reinterpreting persisted historical values.
- Attempted calibration mutations are rejected unless the actor is authorized.
- Existing legacy data continues to display without breaking runtime reads.

## Out Of Scope

- Full guided commissioning workflow (load bank control, post-test recharge
  orchestration).
- New hardware control interfaces outside existing TC/IR command channels.
- Full Section 8/14 baseline report, per-cell samples, temperature-corrected
  capacity SoH, midpoint/ripple/charger channels, post-discharge recharge, and
  physical load-bank switching. These remain explicitly reported gaps.
