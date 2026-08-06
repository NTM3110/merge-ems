# v0.0.14 Resize Runtime Correlation

## Observed sequence

- During 10 -> 110, readiness reported 43/110 successful at 231.9 seconds and
  73/110 successful at 337.2 seconds. The latter response also had a successful
  TC read and a partial 154.973 V aggregate.
- During 110 -> 11, the page retained a 239.030 V aggregate and extrema from
  cells 100 and 99 while rendering only 11 cell rows.
- Later, after the calculator restart, the aggregate and all cells became N/A.
  The readiness banner remained complete while its current observation showed
  8/11 successful and pending TA IDs 3, 7, and 10.
- The target was still running v0.0.14. v0.0.15 had been built but not deployed.

## Readiness count

`BmsStringReadinessDiagnostics.observe()` iterates the expected cell range and
counts a TA when the component resolves, its debounced Modbus failure flag is
false, and voltage, temperature, and resistance are defined. The displayed
fraction is the size of that successful unit-ID set divided by the configured
cell count. In v0.0.14 it did not reject the pre-update component object or
require channel timestamps after the operation start. Commit `239d41d2` adds
both gates.

The set is recomputed on every readiness read; it is not monotonic. The
operation's `complete` flag is monotonic once a qualifying snapshot is seen.
Consequently a v0.0.14 trace can say complete while a later observation reports
only 8/11 currently successful and three currently pending IDs.

## Partial and stale values

The calculator intentionally publishes partial snapshots. It calculates
aggregates from available cell values and retains prior per-cell fields with an
availability warning when a current TA read is missing. This explains numeric
values beside `TA unavailable` badges and why approximately 73 available cells
produce an aggregate much lower than a complete 110-cell string.

In v0.0.14, `BmsStringDataReader` read the latest calculator snapshot without
checking `configuredCellCount` and copied its aggregate independently of the
new definition. It rendered only cell IDs 1 through 11 but copied the old
110-cell aggregate and extrema unchanged. Commit `239d41d2` rejects this shape
mismatch and suppresses all live values while readiness is pending.

## Delayed restart

`BmsStringLifecycle.update()` starts a trace, deletes every existing TA, TC, and
calculator ConfigAdmin record, and immediately creates new records under the
same component IDs. Declarative Services processes those delete/create events
asynchronously. Components can therefore remain inactive or pass through
activation/deactivation after the API operation has returned.

`OsgiValidateWorker` requires three failed validations before rewriting one
inactive component configuration, then returns after restarting only that one
component. Configuration events reset it to five-second validation cycles. For
a large string this serial repair mechanism accounts for the long, staggered
recovery and the late calculator restart.

The final N/A response is the reader correctly failing to resolve the
calculator while it is inactive. Calculator activation, modification, and
deactivation all clear `latestSnapshot`; therefore values disappear once the
delayed lifecycle transition reaches the calculator.

## Version conclusions

- v0.0.15 should prevent the old 110-cell aggregate from being exposed under an
  11-cell definition and should keep data N/A until replacement components,
  post-operation reads, and a matching snapshot are observed.
- v0.0.15 does not optimize destructive lifecycle reconciliation, so delayed
  component recovery may remain.
- A new v0.0.15 target run is required before attributing any remaining stale
  display or readiness-completion behavior to the corrected implementation.

## Relevant code

- `BmsStringLifecycle.java:80-115`
- `BmsStringReadinessDiagnostics.java:43-52,84-170,226-237`
- `BmsStringDataReader.java:29-97`
- `ControllerBmsHuasuTcBulkCreatorImpl.java:84-130,217-345,421-458`
- `OsgiValidateWorker.java:50-53,107-128,240-257,339-360`
