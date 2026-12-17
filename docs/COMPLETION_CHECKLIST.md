# Completion checklist and project checkpoint

Last recorded checkpoint: 14 December 2026 (SAST).

## Implemented in the project before this completion batch

- [x] Customer API and persistence.
- [x] Transaction API and idempotency.
- [x] Deterministic rule evaluation and risk scoring.
- [x] PASS / REVIEW / BLOCK outcomes.
- [x] Versioned rule-set lifecycle and administrative rule APIs.
- [x] Redis velocity metrics and persistence fallback/rebuild logic.
- [x] Investigation workflow, assignment, notes, resolution and audit events.
- [x] Transactional outbox and Kafka event consumer.
- [x] Replay module source and V6 migration supplied.
- [x] Dashboard summary API and paginated transaction API supplied.
- [x] Dashboard API patch extracted by the user.
- [x] Backend main-source compilation after the dashboard patch: 120 source files, `BUILD SUCCESS`.
- [x] Existing outbox-to-Kafka end-to-end test previously passed.

## Included in the completion batch

- [x] React/Vite operations console source.
- [x] Overview wired to dashboard summary API.
- [x] Transaction monitoring history with pagination and status/customer filters.
- [x] Existing investigation, rule administration, and replay screens retained.
- [x] Loaded-page investigation outcome counts clearly labelled.
- [x] Responsive styling for transaction filters and pagination.
- [x] TypeScript library target updated to ES2021 for built-in `String.replaceAll` support.
- [x] Project guide and local setup instructions.
- [x] Architecture documentation.
- [x] API endpoint reference.
- [x] Operations runbook.
- [x] Testing and acceptance plan.
- [x] Analytics definitions and false-positive measurement caveat.

## Still requires execution on the user's machine

- [ ] Apply the completion batch ZIP to the project root.
- [ ] `npm install` in `frontend/`.
- [ ] `npm run build` in `frontend/` and fix any compiler errors that appear with the installed dependency types.
- [ ] Start backend and confirm Flyway V6 migration.
- [ ] Run `ReplayServiceTest`.
- [ ] Run `VelocityRiskKafkaEndToEndTest` if the test class is present.
- [ ] Run `TransactionOutboxKafkaEndToEndTest` again after the latest source changes.
- [ ] Run the complete backend Maven test suite.
- [ ] Verify dashboard summary and transaction-history API responses against actual data.
- [ ] Verify admin authorization and CSRF behavior.
- [ ] Verify replay velocity is historically correct and replay does not alter live decisions.
- [ ] Verify frontend login and all five screens in a browser.
- [ ] Complete end-to-end acceptance scenarios in `TESTING_AND_ACCEPTANCE.md`.
- [ ] Review final docs against the observed local project configuration.

## Important status distinctions

- `BUILD SUCCESS` for `./mvnw -DskipTests compile` proves Java main-source compilation only; it does not prove migrations, tests, or runtime workflows.
- The earlier 117-test full-suite result predates the replay/dashboard source additions and must not be treated as the final test result.
- The frontend could not be type-checked in the offline packaging environment because React/lucide dependencies were not installed. Its dependency declarations are included; the local `npm install` and production build remain pending.
- No GitHub action, commit, push, reset, or branch operation is part of this completion batch.
