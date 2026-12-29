# Batch 1 hardening: velocity index consistency

This patch hardens the existing Batch 1 velocity implementation. It does not replace the customer, transaction, rule-administration, or risk-evaluation modules.

## Changes

- Removed the fixed 10,000-row limit from customer, instrument, and device history lookups. PostgreSQL now returns all attempts inside the configured maximum velocity window.
- Redis sorted-set members now store the complete ISO-8601 `Instant`, preserving microseconds. The sorted-set score remains epoch milliseconds for efficient range selection; every returned member is then filtered using its exact timestamp.
- Bumped the Redis key namespace from `v2` to `v3`, so old millisecond-only members are not decoded as the new format.
- Removed process-local dirty-index flags and `:ready` markers. Before an index is trusted, the service compares the exact number of valid Redis entries in the requested maximum-window range with a PostgreSQL count for that same range.
- When the counts differ, the Redis index is rebuilt from PostgreSQL. This repairs missing or partially written indexes after Redis failures and application restarts.
- Redis connection failures continue to fall back to PostgreSQL for the current evaluation.
- Added service-level tests for index rebuilding, cache parity, microsecond window boundaries, Redis failure fallback, customer amount ratios, instrument/device counts, and full-precision event writes.

## Consistency model

PostgreSQL is authoritative. Redis is a rebuildable acceleration index. A failed after-commit Redis update does not need an in-memory marker: the next lookup detects an incomplete index by comparing Redis and PostgreSQL counts, then rebuilds it.

The count check adds one indexed PostgreSQL count query for each velocity scope used by an evaluation. This is an intentional consistency/performance trade-off for this project. The existing transaction indexes support the customer, instrument, and device range queries. The history query is bounded by `max-window-seconds`; it no longer has an arbitrary row-count ceiling.

The implementation assumes transaction-attempt rows are append-only during the retention window. If transaction deletion or mutation is introduced later, index invalidation should be extended to cover those operations.

## Apply

Extract `fraud-risk-engine-batch-1-hardening.zip` into the project root and allow the matching files to be replaced. Do not extract into `backend/`; the ZIP already contains the correct root-relative paths.

After extraction, run the backend test suite with the project's `.env` loaded. Do not commit or push until the tests pass and the changed-file list has been reviewed.
