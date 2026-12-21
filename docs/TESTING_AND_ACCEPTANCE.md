# Testing and acceptance plan

## Backend test commands

Run from `backend/` after loading the local environment as shown in `OPERATIONS_RUNBOOK.md`.

Focused replay test:

```bash
./mvnw -Dtest=ReplayServiceTest test
```

Focused velocity Kafka end-to-end test (requires PostgreSQL, Redis and Kafka):

```bash
./mvnw -Dtest=VelocityRiskKafkaEndToEndTest test
```

Outbox/Kafka end-to-end test:

```bash
./mvnw -Dtest=TransactionOutboxKafkaEndToEndTest test
```

Administrator authentication and CSRF integration tests:

```bash
./mvnw -Dtest=RiskAdminSecurityConfigurationTest,RiskAdminSecurityIntegrationTest test
```

Complete backend suite:

```bash
./mvnw --batch-mode verify
```

Use `./mvnw clean verify` only when a clean rebuild is needed. Do not hide output in a log file while diagnosing a failure. Record the final test totals, failures, errors, skips, and Maven `BUILD` result.

## GitHub Actions verification

The workflow at `.github/workflows/ci.yml` runs on pushes and pull requests targeting `main` or `fix/project-structure`.

It:
1. Starts PostgreSQL, Redis and Kafka using Docker Compose.
2. Waits for PostgreSQL, Redis and Kafka readiness.
3. Runs the backend Maven `verify` lifecycle with Java 21.
4. Installs the locked frontend dependencies with Node 22 and runs `npm run build`.
5. Checks that local secret files, dependencies and generated build/cache/log files are not tracked.

**Latest observed result on 21 December 2026:** CI passed for source commit `14da574b859aa5c654e31987a4b1ab34802f145c` on both the push and pull-request events. The [push run](https://github.com/luvuyombewu-dev/fraud-risk-engine/actions/runs/50887174932) and [pull-request run](https://github.com/luvuyombewu-dev/fraud-risk-engine/actions/runs/50887189876) both completed successfully. Maven reported **132 tests, 0 failures, 0 errors and 0 skipped**. PostgreSQL, Redis and Kafka readiness checks passed; frontend TypeScript/Vite production build passed; and repository hygiene passed. The suite includes the customer/transaction authorization regression tests and a concurrent idempotency-key test, in addition to outbox/Kafka and velocity/Kafka end-to-end tests, replay tests, investigation controller tests and administrator security integration tests.

The workflow now uses Node.js 24-compatible releases of `actions/checkout`, `actions/setup-java` and `actions/setup-node`. The previous Node.js 20 action-runtime deprecation warning is no longer present.

CI uses synthetic test-only credentials. It does not read or upload a developer's local `.env` file.

## Frontend build

Run from `frontend/`:

```bash
npm ci
npm run build
```

A successful production build requires both the TypeScript project build and Vite bundling to complete successfully. Starting the development server is a separate runtime check:

```bash
npm run dev
```

## End-to-end acceptance scenarios

### Security access control

1. Confirm unauthenticated customer and transaction creation is accepted by the security layer and proceeds to request validation.
2. Confirm customer listing, lookup, suspension and closure require the risk-admin role.
3. Confirm transaction lookup and manual evaluation require the risk-admin role.
4. Confirm protected state-changing requests reject missing CSRF tokens and accept valid tokens.
5. Confirm all administrative endpoints reject unauthenticated and non-admin principals.

### A. Customer and transaction intake

1. Create or select an active customer.
2. Submit a valid transaction with a unique idempotency key.
3. Confirm the API returns the persisted transaction identity and expected initial status.
4. Submit the same request with the same idempotency key and confirm duplicate handling follows the service contract.
5. Confirm exactly one transaction and one transaction-created outbox event exist for the logical request.

### B. Asynchronous risk evaluation

1. Confirm the outbox relay publishes a committed transaction event.
2. Confirm Kafka consumer processing evaluates the transaction.
3. Confirm the transaction becomes evaluated according to the lifecycle contract.
4. Confirm one risk decision is persisted with score, outcome, active rule-set version, and explanation/matched-rule records.
5. Deliver the same event again and confirm no duplicate live decision or investigation is created.

### C. Rule evaluation and lifecycle

1. Create a draft rule-set version.
2. Add and validate an enabled rule.
3. Confirm an invalid rule is rejected with useful validation feedback.
4. Publish and activate the valid version.
5. Evaluate controlled transactions that exercise PASS, REVIEW, and BLOCK boundaries.
6. Roll back to a previous published version and confirm only subsequent evaluations use the restored active policy.
7. Confirm historical decisions retain their original rule-set version and result.

### D. Velocity correctness

1. Create multiple transactions for the same customer inside a known time window.
2. Confirm Redis index entries reflect the committed activity and counts.
3. Test customer, instrument, and device scopes independently.
4. Test events outside the configured time window.
5. Test Redis unavailability and verify the documented PostgreSQL fallback/rebuild behavior.
6. Test stale/incomplete Redis identities and verify index repair.
7. Test out-of-order event timestamps and ensure future activity does not enter a historical time-window result.

### E. Investigation workflow

1. Generate a REVIEW or BLOCK decision.
2. Confirm an investigation case is created once.
3. Retrieve the case and transaction/decision snapshot.
4. Assign an analyst, add a note, and verify audit events.
5. Resolve the case independently as confirmed fraud, confirmed legitimate, and inconclusive in controlled test data.
6. Confirm resolution state and audit history are persisted.

### F. Historical replay

1. Select a published rule-set version and bounded occurrence-time range.
2. Submit replay and confirm a replay-run record is created.
3. Confirm the run status eventually becomes `COMPLETED` and totals reconcile with persisted result rows.
4. Compare original vs replay outcomes for each sample result.
5. Exercise a velocity rule with several transactions at different occurrence times. Confirm replay sees only activity that occurred at or before the transaction being replayed and inside the configured window.
6. Confirm replay does not alter transaction status, live decisions, live rule matches, or investigation cases.
7. Confirm pagination and authorization for run results.

### G. Dashboard and transaction monitoring

1. Retrieve the dashboard summary with a risk-admin principal.
2. Compare displayed transaction and decision totals with database-backed values returned by the API.
3. Confirm missing API fields display as unavailable, not zero.
4. List transactions without filters and verify page totals.
5. Filter by transaction status and customer ID; compare the filtered records and totals with the API/database.
6. Confirm non-admin access is denied by the backend.

### H. Frontend workflow

1. Sign in through the browser and verify `/api/v1/csrf` is requested.
2. Confirm invalid credentials show an error and do not establish an authenticated UI session.
3. Navigate all screens: Overview, Transactions, Investigations, Risk rules, Replay lab.
4. Verify each action sends the expected API request and refreshes the affected data.
5. Verify mobile/small-screen layouts, loading states, empty states, and error handling.
6. Sign out and verify the active API client/session state is cleared.

**Browser acceptance remains outstanding:** The earlier Chrome attempt returned HTTP 401 even though credential-based curl and Node.js requests through the same Vite proxy returned HTTP 200. The login form has since been changed to read the submitted username and password directly from the form using `FormData`, including explicit `name` attributes for both controls. This change passed the production build, but it has not yet been verified in the developer's actual Chrome session. Do not change the authentication or CSRF configuration unless a real browser test provides evidence that it is needed.

## Evidence to retain

For the final completion record, capture:

- GitHub Actions workflow link and commit SHA.
- Maven test totals and failed test names, if any.
- Flyway latest schema version and startup result.
- Frontend CI build status and local `npm run build` exit status.
- Browser smoke-test results for each screen.
- API response samples for dashboard summary and transaction pagination, with credentials and customer-sensitive data redacted.

A test is complete only after its output has been observed in the CI workflow or on the user's working copy.
