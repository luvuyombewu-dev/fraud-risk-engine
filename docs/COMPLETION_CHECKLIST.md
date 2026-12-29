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

## GitHub Actions verification (29 December 2026)

Latest full verification passed for both push and pull-request events on commit
`6fbbe82bb841c1bb486cb45d552f33ae24758463`.

- [x] Backend `./mvnw verify`: **148 tests, 0 failures, 0 errors, 0 skipped**; Maven reported `BUILD SUCCESS`.
- [x] PostgreSQL 18.7, Redis 8.10.3 and Kafka 4.2.2 started and passed readiness checks.
- [x] Outbox/Kafka and velocity/Kafka end-to-end tests passed.
- [x] Replay regression coverage verifies historical velocity reads PostgreSQL without reading or modifying the live Redis index.
- [x] Local and production security tests passed, including role enforcement, Basic-auth rejection in production, HTTPS OIDC endpoint validation, same-origin SPA redirect validation, default-deny routing and CSRF behavior.
- [x] Frontend `npm ci`, `npm audit --audit-level=high`, TypeScript checking and Vite 8 production build passed on Node 24.24.0.
- [x] Multi-stage Java 21 backend container image built successfully; runtime image uses a dedicated non-root UID/GID.
- [x] Repository hygiene passed; local secrets and generated files are not tracked.

Run evidence: [push workflow](https://github.com/luvuyombewu-dev/fraud-risk-engine/actions/runs/52604533513) · [pull-request workflow](https://github.com/luvuyombewu-dev/fraud-risk-engine/actions/runs/52604542821).


## Remaining acceptance work

- [ ] Verify the local demo login and production OIDC Authorization Code + PKCE sign-in in a real browser using a registered identity provider, including redirect/callback, sign-out and token-expiry behavior.
- [ ] Verify all five frontend screens against live APIs in Chrome, including responsive layout, empty/loading/error states and role restrictions.
- [ ] Verify rule-set create/validate/publish/activate/rollback/retire actions through the UI; controls now follow the selected version's lifecycle state.
- [ ] Verify investigation assignment, notes and resolution through the UI.
- [ ] Verify replay submission, completion, paginated results and the non-mutation of live decisions through the UI; backend replay/velocity isolation is covered by automated regression tests.
- [ ] Verify dashboard summary and transaction-history screens display live database-backed values.
- [x] Upgrade the identified Spring Boot, PostgreSQL and Vite dependency versions; the current frontend dependency audit passes with no high-severity finding.
- [ ] Run a bounded replay performance test near the 5,000-transaction limit; replay currently runs synchronously in one database transaction.
- [ ] Perform a clean local restart and repeat the infrastructure/backend/frontend smoke checks on the developer's Windows working copy.

## Verification rules

- A successful Java compile is not the same as a successful Maven test suite.
- A successful frontend build is not the same as successful browser authentication or API integration.
- A running Kafka container is not, by itself, proof that outbox events are being consumed; the CI end-to-end tests provide automated evidence for the tested scenarios.
- Historical replay now reads velocity history directly from PostgreSQL and has a regression test proving it does not access or repair the live Redis index. Browser and production-scale acceptance still require separate evidence.
- Browser login and full UI acceptance must be observed in a real running environment before the project is declared fully complete.

## Repository delivery

- [x] Main source, database migrations, tests, frontend and project documentation committed to `fix/project-structure`.
- [x] `.env`, dependency directories, build output and TypeScript build cache excluded from Git.
- [x] GitHub Actions backend (148 tests), frontend security audit/build, backend container build and repository-hygiene jobs passed on commit `6fbbe82bb841c1bb486cb45d552f33ae24758463`.
- [x] Draft pull request #2 opened from `fix/project-structure` to `main`; it is mergeable and not merged.
- [ ] Complete the remaining real-browser and UI acceptance checks before marking the project fully complete.
