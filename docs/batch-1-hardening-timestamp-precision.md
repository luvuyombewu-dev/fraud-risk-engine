# Batch 1 Hardening: Redis Timestamp Precision

## Scope

This patch corrects timestamp precision in the Redis velocity index. It does not change risk-rule configuration, scoring thresholds, rule-set lifecycle, or transaction persistence.

## Changes

- Redis activity members now store the full ISO-8601 `Instant`, preserving the PostgreSQL timestamp precision instead of truncating to milliseconds.
- Redis sorted-set scores remain epoch milliseconds for efficient range queries. Returned members are filtered again using their exact `Instant` values, so the score is only a coarse retrieval boundary.
- Retention cleanup keeps entries in the cutoff millisecond and lets the exact timestamp filter decide whether they belong in the requested window.
- The Redis key namespace is advanced from `v1` to `v2`, so old millisecond-only members are not mixed with the new member format. The new namespace is warmed from PostgreSQL on first access.

## Remaining known limitations

- PostgreSQL warm-up queries still load at most 10,000 records per scope. A high-volume identity can therefore be under-counted when more than 10,000 attempts fall inside the configured maximum window.
- The dirty-index marker is process-local. A process restart after a failed Redis write can lose that marker. Durable cache invalidation/rebuild handling is not included in this patch.
- This patch does not add integration tests for Redis/PostgreSQL fallback or the after-commit listener. Run the full backend suite and the Redis-backed application checks after applying it.

## Apply

Extract the ZIP into the repository root, allowing the file under `backend/` to replace the existing file. Do not replace `.env` or any other project files.
