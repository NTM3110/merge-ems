# Implementation Plan

1. Audit current discharge-calibration flow end-to-end:
   - `DischargeCalibrationService`
   - `DischargeJsonApi`
   - `discharge-calibration/+page.svelte`
2. Add an idempotent schema migration for event-level direction and raw/domain
   sample provenance without rewriting historical values.
3. Implement the corrected current-domain mapping and remove hardcoded inversion.
4. Snapshot persisted configuration direction at event creation and use it for
   all pending/running decisions.
5. Ensure API events/samples expose raw current, domain-normalized current,
   direction mapping and legacy/unknown provenance where applicable.
6. Tighten authorization for every discharge mutation while preserving
   authenticated read-only list/config/sample/curve access.
7. Add or update unit tests and any integration tests available for this area.
8. Run targeted build/tests for affected modules and frontend check/build if the
   UI/API shape changes.

## Rollback

- Roll back only the discharge-calibration bundle or service registration.
- Keep readiness diagnostics and string data path untouched.
