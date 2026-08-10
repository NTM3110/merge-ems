# Resolve Edge test blockers

## Goal

Make `maxiems ./gradlew testEdge` reliable by resolving or correctly isolating
the existing EDMI and DLMS test blockers without weakening unrelated BMS tests.

## Requirements

- Reproduce and classify each current testEdge failure.
- Replace obsolete test API usage only when it is genuinely stale.
- Isolate manual/hardware communication tests from the automated test suite using
  the project’s established test mechanism; do not silently remove coverage.
- Preserve existing BMS and deployment test behavior.

## Acceptance Criteria

- [ ] `./gradlew testEdge --no-daemon` passes in the development environment.
- [ ] Automated tests contain no mandatory external-device/manual communication
  dependency.
- [ ] Any excluded/manual path is documented with its explicit invocation.
