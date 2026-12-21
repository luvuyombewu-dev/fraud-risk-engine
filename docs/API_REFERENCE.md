# API reference

This reference lists the endpoints used by the application modules and operations console. Request/response DTOs in the backend source remain authoritative for exact JSON fields, validation rules, and status codes.

## Customer and transaction APIs

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/customers` | Create a customer |
| `GET` | `/api/v1/customers` | Retrieve customers / customer page |
| `POST` | `/api/v1/transactions` | Record a transaction; include an idempotency key as required by the request contract |
| `GET` | `/api/v1/transactions/{transactionId}` | Retrieve a transaction |
| `POST` | `/api/v1/transactions/{transactionId}/evaluate` | Request risk evaluation for a transaction |

## Risk rule-set administration

Base path: `/api/v1/admin/risk-rule-sets`

The console uses the base collection to list versions, `/active` to inspect the active policy, and nested rule operations to create, enable/disable, validate, publish, activate, roll back, and retire rule-set versions. Refer to `RuleSetVersionAdminController`, `RiskRuleAdminController`, and their DTOs for the exact method/path contract.

## Investigation administration

Base path: `/api/v1/admin/investigations`

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/investigations` | List and filter investigation cases |
| `GET` | `/api/v1/admin/investigations/{caseId}` | Retrieve case details and audit events |
| `PATCH` | `/api/v1/admin/investigations/{caseId}/assignment` | Assign case ownership |
| `POST` | `/api/v1/admin/investigations/{caseId}/notes` | Add an analyst note |
| `POST` | `/api/v1/admin/investigations/{caseId}/resolve` | Resolve with a resolution label and notes |

Resolution labels currently represented in the workflow are `CONFIRMED_FRAUD`, `CONFIRMED_LEGITIMATE`, and `INCONCLUSIVE`. The workflow's request DTO defines the required note/field names.

## Replay administration

Base path: `/api/v1/admin/replays`

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/admin/replays` | Submit a replay using a rule-set version and occurrence-time range |
| `GET` | `/api/v1/admin/replays` | List replay runs |
| `GET` | `/api/v1/admin/replays/{runId}` | Retrieve one replay run |
| `GET` | `/api/v1/admin/replays/{runId}/results` | Retrieve paginated replay results |

Replay requests use a `ruleSetVersionId`, `fromOccurredAt`, and `throughOccurredAt`. Replay results are separate from live risk-decision records.

## Dashboard and transaction monitoring

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/dashboard/summary` | Administrative dashboard aggregate summary |
| `GET` | `/api/v1/admin/transactions` | Paginated transaction history with supported filters |

The admin transaction endpoint accepts page/size/sort pagination parameters and the dashboard patch adds `status` and `customerId` filters. The actual controller/service code defines valid filter values and sort fields.

## Authorization

- Public intake: `POST /api/v1/customers` and `POST /api/v1/transactions`.
- Risk administrator required: customer listing and lookup, customer suspension/closure, transaction lookup, manual transaction evaluation, and every `/api/v1/admin/**` endpoint.
- Public intake POSTs are exempt from CSRF because they do not use the browser administrator session. All protected state-changing requests require a valid CSRF token.
- Customer and transaction read/management endpoints must not be treated as public merely because the intake POST endpoints are public.

## CSRF

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/csrf` | Obtain the CSRF token/header name used by the browser client |

The frontend obtains a CSRF token before mutating requests and includes the returned header name and token. Do not disable CSRF merely to make a console request work; first inspect the security configuration and endpoint response.

## Authorization

Administrative endpoints are protected by the backend's configured Spring Security rules and risk-admin authority. The UI's visibility is not an authorization boundary. Always enforce authorization on the server.
