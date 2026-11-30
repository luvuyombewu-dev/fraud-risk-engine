# Real-Time Fraud Detection and Transaction Risk Engine

A deterministic, rule-based transaction risk engine built with Java and Spring Boot. It accepts synthetic transaction requests, evaluates configurable risk rules, calculates an explainable risk score, and records the resulting decision and matched rules.

This is an engineering portfolio project and demonstration system. Its deterministic rules are not a claim of production fraud-detection accuracy.

## Technology

- Java 21
- Spring Boot 4.1.2
- Maven
- PostgreSQL 18.6
- Flyway database migrations
- Redis 8.10.3
- Apache Kafka 4.2.2
- Docker Compose

## Implemented capabilities

### Customer management
- Create and retrieve customers.
- Paginate customer records.
- Suspend and close customers.
- Reject duplicate customer references.

### Transaction intake and evaluation
- Create and retrieve transactions.
- Associate transactions with customers and require an active customer.
- Enforce idempotency keys and reject conflicting retries.
- Validate transaction amount, currency and channel.
- Evaluate received transactions against the explicitly active published rule-set version.
- Persist risk decisions and matched-rule explanations.
- Prevent a transaction from being evaluated more than once.

### Risk rules and scoring
- Create versioned rule-set drafts.
- Create, retrieve, update and enable or disable rules within a draft.
- Keep rule codes immutable and unique within each version.
- Validate rule conditions using the same condition parser used during evaluation.
- Sum matched rule scores with a cap of 100.
- Determine PASS, REVIEW or BLOCK from configurable thresholds.
- Persist the rule-set version and matched-rule details with each decision.

### Rule-set lifecycle
- Validate drafts before publication.
- Publish valid drafts and freeze their rules.
- Activate a published version explicitly.
- Roll back to an older published version.
- Retire a published version only when it is not active.
- Keep one active version pointer for new evaluations.

### Infrastructure foundation
- PostgreSQL schema managed by Flyway.
- Redis and Kafka connection configuration with connectivity tests.
- Transactional outbox schema foundation.

Redis-backed velocity processing, Kafka event consumption, replay tooling, investigation workflows and a dashboard are not represented as completed features in this backend implementation.

## Architecture

The backend uses modular packages and separates API, application, domain and infrastructure concerns across customer, transaction and risk capabilities.

Risk evaluation is deterministic:
1. A transaction is stored in the RECEIVED state.
2. The engine loads the active published rule-set version.
3. Enabled rules are evaluated in rule-code order.
4. Matched rule scores are summed and capped at 100.
5. The configured thresholds determine PASS, REVIEW or BLOCK.
6. The decision and matched-rule explanations are persisted, and the transaction is marked EVALUATED.

Only rule sets that pass validation can be published or activated through the administrator lifecycle API.

## Prerequisites

- Java 21
- Docker Desktop
- Git
- Git Bash

## Local setup

1. Create your local environment file from the example:

       cp .env.example .env

2. Set the required database and risk-administrator values in `.env`. Do not commit this file.

3. Start the infrastructure from the repository root:

       docker compose up -d

4. Run the backend:

       cd backend
       set -a
       source ../.env
       set +a
       ./mvnw spring-boot:run

Backend base URL: http://localhost:8081

## API reference

### Customer API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/v1/customers` | Create a customer |
| GET | `/api/v1/customers/{id}` | Retrieve a customer |
| GET | `/api/v1/customers` | Paginated customer list |
| PATCH | `/api/v1/customers/{id}/suspend` | Suspend a customer |
| PATCH | `/api/v1/customers/{id}/close` | Close a customer |

### Transaction API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/v1/transactions` | Create a transaction |
| GET | `/api/v1/transactions/{id}` | Retrieve a transaction |
| POST | `/api/v1/transactions/{transactionId}/evaluate` | Evaluate a received transaction |

### Administrator API

Administrator routes require an authenticated user with the `RISK_ADMIN` role. HTTP Basic credentials are configured using environment variables. Mutating administrator requests also require a CSRF token. Obtain one from `GET /api/v1/csrf`; the endpoint returns the token and sets the `XSRF-TOKEN` cookie. Send that cookie with the `X-XSRF-TOKEN` request header on each mutating request.

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/v1/csrf` | Obtain a CSRF token and cookie for API clients |
| POST | `/api/v1/admin/risk-rule-sets` | Create a draft version |
| GET | `/api/v1/admin/risk-rule-sets` | List versions |
| GET | `/api/v1/admin/risk-rule-sets/{id}` | Retrieve a version |
| POST | `/api/v1/admin/risk-rule-sets/{id}/rules` | Add a rule to a draft |
| GET | `/api/v1/admin/risk-rule-sets/{id}/rules` | List rules in a version |
| GET | `/api/v1/admin/risk-rule-sets/{id}/rules/{ruleId}` | Retrieve a rule |
| PUT | `/api/v1/admin/risk-rule-sets/{id}/rules/{ruleId}` | Update a draft rule |
| PATCH | `/api/v1/admin/risk-rule-sets/{id}/rules/{ruleId}/enabled` | Enable or disable a draft rule |
| GET | `/api/v1/admin/risk-rule-sets/{id}/validate` | Validate a rule set |
| POST | `/api/v1/admin/risk-rule-sets/{id}/publish` | Publish a valid draft |
| POST | `/api/v1/admin/risk-rule-sets/{id}/activate` | Set the active version |
| POST | `/api/v1/admin/risk-rule-sets/{id}/rollback` | Roll back to an older published version |
| POST | `/api/v1/admin/risk-rule-sets/{id}/retire` | Retire an inactive published version |
| GET | `/api/v1/admin/risk-rule-sets/active` | Retrieve the active version |

A rule-set validation failure returns HTTP 422 with structured validation issues. Invalid lifecycle transitions return HTTP 409.

## Testing

Run the backend test suite from the backend directory:

    set -a
    source ../.env
    set +a
    ./mvnw clean test

The integration tests use the configured PostgreSQL, Redis and Kafka infrastructure. Keep local credentials in `.env`; use `.env.example` as the shareable template.

## Project status

The repository contains the backend foundation, customer and transaction APIs, deterministic risk evaluation, administrator rule management, and versioned rule-set lifecycle controls. The infrastructure groundwork for Redis and Kafka is present; stream processing, velocity features, investigation workflows, replay scenarios and a dashboard remain follow-on work.
