# Real-Time Fraud Detection and Transaction Risk Engine

A deterministic, rule-based transaction risk engine designed to evaluate financial transactions, assign risk scores, and support explainable fraud investigation workflows.

## Technology Stack

- Java 21
- Spring Boot 4.1.2
- Maven
- PostgreSQL 18.6
- Flyway
- Redis 8.10.3
- Apache Kafka 4.2.2
- Docker Compose

## Architecture

The backend follows a modular architecture:

- Customer
- Transaction
- Risk
- Rules
- Velocity
- Investigation
- Messaging
- Replay
- Shared infrastructure

PostgreSQL provides persistent storage. Redis and Kafka are configured for velocity evaluation and event-driven processing.

## Current Implementation

- Spring Boot application and modular package structure.
- PostgreSQL database and initial Flyway migration.
- Customer persistence and repository.
- Customer REST API.
- Customer creation, retrieval and pagination.
- Customer suspension and closure.
- Request validation and duplicate-reference handling.
- Redis and Kafka connectivity tests.
- Customer persistence integration test.

## Prerequisites

- Java 21
- Docker Desktop
- Git
- Git Bash

## Local Setup

Start infrastructure from the repository root using:

    docker compose up -d

Start the backend:

    cd backend
    set -a
    source ../.env
    set +a
    ./mvnw spring-boot:run

Backend URL: http://localhost:8081

## Customer API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | /api/v1/customers | Create a customer |
| GET | /api/v1/customers/{id} | Retrieve a customer |
| GET | /api/v1/customers | Paginated customer list |
| PATCH | /api/v1/customers/{id}/suspend | Suspend a customer |
| PATCH | /api/v1/customers/{id}/close | Close a customer |

## Run Tests

From the backend directory:

    set -a
    source ../.env
    set +a
    ./mvnw clean test

## Project Status

The initial infrastructure, database foundation, customer domain, and Customer REST API are implemented and verified.

Risk evaluation, configurable rules, velocity checks, investigation workflows, and event-driven processing are planned development milestones.

## Transaction API

| Method | Endpoint | Purpose |
|---|---|---|
| POST | /api/v1/transactions | Create a transaction |
| GET | /api/v1/transactions/{id} | Retrieve a transaction |

### Transaction Controls

- Customer association and active-customer validation.
- Unique idempotency keys.
- Identical retry detection.
- Conflicting idempotency request rejection.
- Amount and currency validation.
- Transaction status management.
- Sensitive instrument tokens excluded from API responses.
