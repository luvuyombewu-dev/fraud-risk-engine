# Testing and acceptance plan

## Backend test commands

Run from `backend/` after loading the local environment as shown in `OPERATIONS_RUNBOOK.md`.

Focused replay test:

```bash
./mvnw -Dtest=ReplayServiceTest test
```

Focused velocity Kafka end-to-end test (only when the dedicated test class is present and infrastructure is running):

```bash
./mvnw -Dtest=VelocityRiskKafkaEndToEndTest test
```

Outbox/Kafka end-to-end test:

```bash
./mvnw -Dtest=TransactionOutboxKafkaEndToEndTest test
```

Complete backend suite:

```bash
./mvnw test
```

Use `./mvnw clean test` only when a clean rebuild is needed. Do not hide output in a log file while diagnosing a failure. Record the final test totals, failures, errors, skips, and Maven `BUILD` result.

## Frontend build

Run from `frontend/`:

```bash
npm install
npm run build
```

A successful production build requires both the TypeScript project build and Vite bundling to complete successfully. Starting the development server is a separate runtime check:

```bash
npm run dev
```

## End-to-end acceptance scenarios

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

## Evidence to retain

For the final completion record, capture:

- Maven compile result and total source files compiled.
- Complete backend test totals and failed test names, if any.
- Focused live Kafka/Redis test results.
- Flyway latest schema version and startup result.
- `npm run build` exit status.
- Browser smoke-test results for each screen.
- The API response samples for dashboard summary and transaction pagination, with credentials and customer-sensitive data redacted.

A test is complete only after the output has been observed on the user's working copy.
