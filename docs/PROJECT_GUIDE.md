# Real-Time Fraud Detection and Transaction Risk Engine

## Purpose

The Fraud Risk Engine evaluates financial transactions against versioned, deterministic risk rules. It produces a risk score and decision outcome, records rule-level explanations, and routes decisions that require human attention into an investigation workflow.

The project is designed as a portfolio-grade engineering demonstration of transaction processing, risk evaluation, event-driven architecture, velocity monitoring, replay, and operational tooling. It is not a production banking authorization platform.

## Capabilities

- Customer and transaction APIs with transaction idempotency.
- Deterministic, configurable rule evaluation and capped risk scoring.
- `PASS`, `REVIEW`, and `BLOCK` decision outcomes.
- Versioned rule sets with draft, validation, publication, activation, rollback, and retirement lifecycle operations.
- Velocity measurements backed by Redis, with PostgreSQL retained as the durable system of record.
- Investigation cases, assignment, analyst notes, resolution labels, and case event history.
- Transactional outbox publishing to Kafka and asynchronous transaction evaluation.
- Historical replay against a selected rule-set version, with replay runs/results stored separately from live decisions.
- Administrative dashboard summary and paginated transaction history APIs.
- React/Vite operations console for monitoring, investigations, rule administration, and replay.

## Technology

| Layer | Technology |
|---|---|
| Backend | Java 21 language target, Spring Boot 4.1.x |
| Persistence | PostgreSQL, Spring Data JPA, Hibernate |
| Schema changes | Flyway SQL migrations |
| Velocity index | Redis sorted sets |
| Event streaming | Apache Kafka 4.2.x, KRaft mode |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS |
| Local infrastructure | Docker Compose |

Use the versions declared in `backend/pom.xml` and `frontend/package.json` as the authoritative dependencies for the checked-out project.

## Repository layout

```text
fraud-risk-engine/
├── backend/
│   ├── src/main/java/za/co/fraudrisk/
│   │   ├── customer/
│   │   ├── transaction/
│   │   ├── risk/
│   │   ├── rules/                 # domain package where present
│   │   ├── velocity/
│   │   ├── investigation/
│   │   ├── replay/
│   │   ├── dashboard/
│   │   ├── messaging/
│   │   └── shared/
│   └── src/main/resources/db/migration/
├── frontend/
│   ├── src/App.tsx
│   ├── src/api.ts
│   └── vite.config.ts
├── docs/
├── docker-compose.yml
├── .env.example
└── .gitignore
```

The actual repository may contain additional shared/configuration packages. Do not move or rename existing source directories to match this illustrative layout.

## Local prerequisites

- Git Bash and Git.
- JDK compatible with the project's Java 21 release target.
- Docker Desktop with Docker Compose.
- Node.js and npm compatible with the Vite version declared in `frontend/package.json`.
- Network access for the first Maven/npm dependency resolution, unless dependencies are already cached.

## Configuration safety

1. Keep `.env` local and untracked. The supplied `.env.example` is a template only.
2. Never paste `.env`, Redis passwords, database passwords, or authentication secrets into issue reports or chat.
3. Do not hard-code credentials into Java, TypeScript, YAML, or documentation.
4. Confirm environment variables locally without printing their values.
5. The frontend keeps Basic-auth credentials in React memory for the active browser session; it does not save them to `localStorage`.
6. The Vite proxy and HTTP configuration are for local development. A deployed environment requires HTTPS/TLS and a production-grade authentication/session design.

## Definition of done

The feature checklist and verification commands are in [COMPLETION_CHECKLIST.md](COMPLETION_CHECKLIST.md), [TESTING_AND_ACCEPTANCE.md](TESTING_AND_ACCEPTANCE.md), and [OPERATIONS_RUNBOOK.md](OPERATIONS_RUNBOOK.md). A source-code compilation is not the same as an end-to-end runtime verification. Record the actual output of each acceptance step before marking it complete.
