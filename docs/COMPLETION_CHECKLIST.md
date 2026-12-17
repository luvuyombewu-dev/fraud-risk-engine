# Project completion and verification status

This document separates code present in the repository from checks that have actually been executed. A feature is not marked operationally accepted merely because its source file exists.

## Implemented source code

- [x] Customer API and persistence.
- [x] Transaction intake, retrieval and idempotency.
- [x] Deterministic risk evaluation and explainable PASS / REVIEW / BLOCK decisions.
- [x] Configurable scoring thresholds and versioned rule-set lifecycle.
- [x] Redis-backed velocity indexes and persistence fallback/rebuild logic.
- [x] Investigation workflow, assignment, notes, resolution and audit events.
- [x] Transactional outbox and Kafka event publishing/consumption.
- [x] Duplicate event handling.
- [x] Historical replay API, service, persistence and V6 migration.
- [x] Dashboard summary and administrative transaction-history APIs.
- [x] React/Vite operations console: Overview, Transactions, Investigations, Risk rules and Replay lab.
- [x] Local Docker Compose infrastructure and persistent PostgreSQL, Redis and Kafka volumes.
- [x] Architecture, API, operations, testing and analytics documentation.

## Checks observed on the developer working copy (15–16 December 2026)

- [x] Docker Desktop and Docker Engine started successfully after a Windows restart.
- [x] Existing PostgreSQL, Redis and Kafka containers were recovered without deleting volumes.
- [x] PostgreSQL reported healthy; Redis reported healthy; Kafka container was running.
- [x] Spring Boot started on port 8081.
- [x] PostgreSQL 18.6 connection succeeded.
- [x] Flyway validated six migrations; schema version 6 was current.
- [x] Kafka consumer joined group `fraud-risk-engine` and received partition `fraud-risk.transaction-created.v1-0`.
- [x] Direct CSRF endpoint returned HTTP 200.
- [x] Frontend production TypeScript/Vite build passed after the frontend patch.
- [x] Credential-based curl and Node.js requests through Vite returned HTTP 200 for the CSRF and admin rule-set endpoints.

## Remaining acceptance work

- [ ] Run the new GitHub Actions workflow and resolve any failures.
- [ ] Confirm the full Maven `verify` suite passes in CI with PostgreSQL, Redis and Kafka.
- [ ] Confirm the frontend `npm ci` and `npm run build` CI job passes.
- [ ] Verify the browser administrator login succeeds. A browser attempt previously returned HTTP 401 even though credential-based curl and Node.js requests succeeded. This discrepancy still needs a real browser request-header/credential comparison.
- [ ] Verify all five frontend screens against live APIs.
- [ ] Verify rule-set create/validate/publish/activate/rollback/retire actions through the UI.
- [ ] Verify investigation assignment, notes and resolution through the UI.
- [ ] Verify replay submission, completion, paginated results and the non-mutation of live decisions.
- [ ] Complete the end-to-end scenarios in `docs/TESTING_AND_ACCEPTANCE.md`.
- [ ] Review the final npm audit report and decide on dependency updates based on the actual advisory details.
- [ ] Perform a clean local restart and repeat the infrastructure/backend/frontend smoke checks.

## Verification rules

- A successful Java compile is not the same as a successful Maven test suite.
- A successful frontend build is not the same as successful browser authentication or API integration.
- A running Kafka container is not, by itself, proof that outbox events are being consumed.
- A replay source implementation is not, by itself, proof of historical velocity correctness or live-decision isolation.
- Browser login and full end-to-end acceptance must be observed in a real running environment before the project is declared complete.

## Repository delivery

- [x] Main source, database migrations, tests, frontend and project documentation committed to `fix/project-structure`.
- [x] `.env`, dependency directories, build output and TypeScript build cache excluded from Git.
- [x] Commit `ee25ebc` pushed to `origin/fix/project-structure`.
- [ ] Confirm the latest GitHub Actions run is green.
