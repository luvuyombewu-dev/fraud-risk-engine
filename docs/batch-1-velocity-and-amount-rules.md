# Batch 1 — Velocity and unusual-amount detection

This batch extends the existing deterministic risk-rule evaluator. It does not replace customer, transaction, rule administration, scoring, or rule-set lifecycle code.

## Supported derived rule fields

Velocity conditions require four properties: `field`, `operator`, `value`, and `windowSeconds`.

| Field | Meaning | Example |
|---|---|---|
| `customerTransactionCount` | Current transaction plus previous persisted attempts for the same customer in the window | `GTE 5` in 300 seconds |
| `instrumentTransactionCount` | Current transaction plus previous persisted attempts using the same opaque instrument token | `GTE 3` in 600 seconds |
| `deviceTransactionCount` | Current transaction plus previous persisted attempts with the same device fingerprint | `GTE 4` in 900 seconds |
| `customerAmountRatio` | Current amount divided by the customer's average previous amount in the same currency and window | `GT 3` in 86,400 seconds |

A `customerAmountRatio` rule does not match until at least one previous persisted transaction attempt exists for that customer in the current transaction's currency. This avoids inventing a baseline for a new customer or mixing currencies.

## Example conditions

Customer transaction burst:

```json
{
  "field": "customerTransactionCount",
  "operator": "GTE",
  "value": 5,
  "windowSeconds": 300
}
```

Repeated use of an instrument:

```json
{
  "field": "instrumentTransactionCount",
  "operator": "GTE",
  "value": 3,
  "windowSeconds": 600
}
```

Unusually large amount relative to the customer's previous average:

```json
{
  "field": "customerAmountRatio",
  "operator": "GT",
  "value": 3,
  "windowSeconds": 86400
}
```

## How the activity index works

- Persisted transaction attempts are counted, including attempts that are later blocked or fail risk evaluation. The index is updated only after the transaction insert commits.
- The transaction currently being evaluated is included in count metrics, but excluded from the historical average used by `customerAmountRatio`.
- Redis sorted sets hold rolling activity indexes. Identifier values are SHA-256 hashed before being used in Redis keys; raw instrument tokens and device fingerprints are not used as Redis key names.
- A missing Redis index is rebuilt from PostgreSQL. If Redis is unavailable, velocity evaluation falls back to PostgreSQL history.
- The rolling index retains a maximum 30-day window. The PostgreSQL warm-up query is capped at the latest 10,000 matching events per identifier.
- Redis indexing occurs after the transaction-creation database transaction commits, so rolled-back transaction inserts are not recorded in the activity index.

## Existing amount rules

The existing `amount` field and its `GT`, `GTE`, `LT`, and `LTE` comparisons remain supported. This is the absolute amount-threshold mechanism. `customerAmountRatio` adds a historical, customer-relative signal; it does not replace the existing amount field.

## Verification

From `backend/` run:

```bash
./mvnw clean test
```

Redis and PostgreSQL should be running using the repository's existing Docker Compose configuration. Redis is an optimization for recent activity; database history remains the fallback source.
