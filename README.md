# Real-Time Fraud Detection and Transaction Risk Engine

A rule-based transaction risk engine built with Java, Spring Boot, PostgreSQL, Redis and Apache Kafka. The application accepts transaction requests, evaluates configurable and versioned risk rules, records explainable decisions, and provides operational workflows for investigations and historical replay.

This is an engineering portfolio project and demonstration system. Its deterministic rules are not a claim of production fraud-detection accuracy and the local HTTP Basic setup is not a production banking identity architecture.

## Capabilities

### Customer and transaction processing
- Create, retrieve and paginate customers.
- Suspend or close customers and reject duplicate customer references.
- Accept transactions with validation and idempotency protection.
- Persist transaction intake and evaluation state.
- Prevent a retry with a reused idempotency key but a different payload.

### Risk rules and decisions
- Create versioned rule-set drafts and manage rules within a draft.
- Validate rule conditions before publication.
- Publish, activate, roll back and retire rule-set versions.
- Evaluate enabled rules deterministically and cap the aggregate score at 100.
- Produce explainable PASS, REVIEW or BLOCK decisions using configurable thresholds.
- Persist decision outcomes, rule-set versions and matched-rule explanations.

### Velocity monitoring and event processing
- Maintain transaction-activity indexes in Redis for velocity evaluation.
- Use PostgreSQL as the durable system of record and support index reconstruction paths.
- Write transaction-created events to a transactional outbox.
- Publish outbox events to Kafka and consume them asynchronously for risk evaluation.
- Protect processing against duplicate event delivery.

### Investigations
- Create investigation cases for configured risk outcomes and allow manual case opening.
- View case details, transaction snapshots, decision explanations and audit events.
- Assign cases, add analyst notes and record fraud/legitimate/inconclusive resolutions.

### Historical replay
- Submit bounded occurrence-time replay runs against a published rule-set version.
- Persist replay runs and individual result comparisons.
- Keep replay results separate from live risk decisions.

### Operations console
- React and TypeScript console with Overview, Transactions, Investigations, Risk rules and Replay lab screens.
- Dashboard summary and paginated transaction monitoring APIs.
- Development profile: environment-configured HTTP Basic administrator with CSRF protection for browser mutations. Production profile: stateless OAuth 2.0 resource-server authentication using signed JWT bearer tokens, issuer/audience validation and explicit `RISK_ADMIN` role mapping.
- Responsive layouts, loading states, empty states and API error feedback.

## Technology

| Area | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.1.4, Spring Security |
| Persistence | PostgreSQL 18.7, Spring Data JPA, Hibernate |
| Migrations | Flyway |
| Velocity cache/index | Redis 8.10.3 |
| Event streaming | Apache Kafka 4.2.2 (KRaft) |
| Frontend | React 18, TypeScript, Vite 8, Tailwind CSS |
| Infrastructure | Docker Compose |
| Backend tests | JUnit 5, Spring Boot Test, Mockito |

## Architecture overview

1. A client submits a transaction with an idempotency key.
2. The transaction and its outbox event are committed in PostgreSQL.
3. The outbox relay publishes the event to Kafka.
4. The Kafka consumer evaluates the transaction using the active published rule set and velocity context.
5. The risk decision and matched-rule explanations are persisted.
6. Review/block workflows can create an investigation case for analyst handling.
7. The operations console reads administrative summary, transaction, investigation, rule-set and replay APIs.
8. Historical replay evaluates stored transactions separately and does not replace original live decisions.

PostgreSQL is the durable source of truth. Redis is used for velocity activity indexes, and Kafka carries asynchronous transaction-created events.

## Prerequisites

- Java 21 or newer compatible JDK.
- Docker Desktop with the Linux container engine.
- Node.js 24 LTS and npm.
- Git and Git Bash.

## Container image build

The backend runtime image is multi-stage and runs as UID/GID `10001`. Build it from the repository root:

```bash
docker build --file backend/Dockerfile --tag fraud-risk-engine:local backend
```

The image requires deployment-time configuration for PostgreSQL, Redis, Kafka and the production OIDC issuer/JWKS/audience values. Activate `SPRING_PROFILES_ACTIVE=production` and run behind an HTTPS ingress that routes `/api` to the backend. The container does not package or start stateful dependencies; use managed database, Redis and Kafka services in a production deployment.

## Local setup

Clone the repository and create a local environment file:

```bash
git clone https://github.com/luvuyombewu-dev/fraud-risk-engine.git
cd fraud-risk-engine
cp .env.example .env
```

Edit `.env` locally. Set strong, unique values for database, Redis and risk administrator passwords. The administrator password must meet the backend's minimum length requirement. Never commit `.env`.

Start PostgreSQL, Redis and Kafka:

```bash
docker compose up -d postgres redis kafka
docker compose ps
```

Start the backend in a Git Bash terminal:

```bash
cd backend
set -a
source ../.env
set +a
export DB_USERNAME=fraud_app
export DB_HOST=127.0.0.1
export REDIS_HOST=127.0.0.1
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9093
./mvnw spring-boot:run
```

The backend listens on `http://127.0.0.1:8081`. Flyway validates and applies pending migrations at startup.

In a second Git Bash terminal, install and start the frontend:

```bash
cd frontend
npm ci
npm run build
npm run dev
```

Open `http://127.0.0.1:5173`. Vite proxies `/api` requests to the backend at `http://127.0.0.1:8081`.

## Configuration

Copy `.env.example` to `.env` and configure the following values locally:

| Variable | Purpose | Default / example |
|---|---|---|
| `SERVER_PORT` | Backend HTTP port | `8081` |
| `DB_HOST`, `DB_PORT` | PostgreSQL host and port | `localhost:5433` |
| `DB_NAME` | Database name | `fraud_risk_engine` |
| `DB_USERNAME`, `DB_PASSWORD` | Database credentials | Set locally |
| `REDIS_HOST`, `REDIS_PORT` | Redis host and port | `localhost:6380` |
| `REDIS_PASSWORD` | Redis authentication | Set locally |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka bootstrap address | `127.0.0.1:9093` |
| `RISK_ADMIN_USERNAME`, `RISK_ADMIN_PASSWORD` | Risk administrator | Set locally; use a strong password |
| `FRAUD_RISK_REVIEW_THRESHOLD` | Review threshold | `30` |
| `FRAUD_RISK_BLOCK_THRESHOLD` | Block threshold | `70` |
| `FRAUD_RISK_VELOCITY_MAX_WINDOW_SECONDS` | Maximum velocity-rule window | `2592000` |
| `FRAUD_RISK_OUTBOX_POLL_DELAY_MS` | Outbox relay polling delay | `1000` |
| `FRAUD_RISK_OUTBOX_INITIAL_DELAY_MS` | Outbox relay initial delay | `5000` |

The administrator password must contain at least 24 characters and no more than 72 UTF-8 bytes. Do not put real credentials in source files, documentation, screenshots or GitHub Actions workflow YAML. The in-memory HTTP Basic administrator is available only outside the `production` profile. The `production` profile disables Basic/form login and requires an OIDC issuer, JWKS endpoint and expected token audience. Set `VITE_OIDC_ENABLED=true` plus the client settings documented in `frontend/.env.example` to use the Authorization Code + PKCE console login. Access tokens are held in browser memory and sent as Bearer tokens; the console does not fall back to Basic authentication when OIDC mode is enabled.

## API and security

The API is versioned under `/api/v1`. The principal areas are:
- Customer and transaction intake: `/api/v1/customers`, `/api/v1/transactions`.
- Rule-set administration: `/api/v1/admin/risk-rule-sets`.
- Investigations: `/api/v1/admin/investigations`.
- Replay: `/api/v1/admin/replays`.
- Dashboard summary: `/api/v1/admin/dashboard/summary`.
- Administrative transaction history: `/api/v1/admin/transactions`.
- CSRF token: `/api/v1/csrf`.

Customer and transaction creation are public intake endpoints. Customer listing, lookup, suspension and closure; transaction lookup and manual evaluation; and all `/api/v1/admin/**` endpoints require the `RISK_ADMIN` role. The local demo console sends HTTP Basic credentials and obtains a CSRF token before protected mutations. In production OIDC mode, the console uses Authorization Code + PKCE and explicit Bearer tokens; the stateless API does not use session cookies or CSRF tokens. Public intake POSTs remain unauthenticated at the application layer and must be protected by the production ingress/API gateway. The server remains the authorization boundary; hiding UI controls is not a substitute for backend authorization.

See [docs/API_REFERENCE.md](docs/API_REFERENCE.md) for the endpoint inventory, [frontend/README.md](frontend/README.md) for console details, and [docs/PRODUCTION_READINESS.md](docs/PRODUCTION_READINESS.md) for the production deployment gate.

The configured in-memory HTTP Basic administrator and Vite proxy are intended for development/demo use only. For backend production mode, set `SPRING_PROFILES_ACTIVE=production` and configure `OIDC_ISSUER_URI`, `OIDC_JWK_SET_URI` and `OIDC_AUDIENCE`. The resource server validates issuer, audience and standard JWT time claims; only a signed token containing the `RISK_ADMIN` role can access administrative routes. The frontend must be built with `VITE_OIDC_ENABLED=true`, an authority, a registered public client ID, and exact registered callback/logout URLs. The OIDC provider must issue API access tokens whose issuer, audience and `roles` claim match the backend production configuration. Actuator exposes health probes only; liveness and readiness are available at `/actuator/health/liveness` and `/actuator/health/readiness`. Unclassified API routes are denied by default. Any deployed environment must use HTTPS/TLS and a production identity/session design. Do not expose the Vite development server to untrusted networks.

## Verification

Backend tests require PostgreSQL, Redis and Kafka to be running and environment variables to be loaded:

```bash
cd backend
set -a
source ../.env
set +a
export DB_USERNAME=fraud_app
export DB_HOST=127.0.0.1
export REDIS_HOST=127.0.0.1
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9093
./mvnw --batch-mode verify
```

Frontend production build:

```bash
cd frontend
npm ci
npm run build
```

GitHub Actions runs backend verification with PostgreSQL, Redis and Kafka services and builds the frontend on pushes and pull requests.

See [docs/TESTING_AND_ACCEPTANCE.md](docs/TESTING_AND_ACCEPTANCE.md) for the end-to-end acceptance scenarios and [docs/OPERATIONS_RUNBOOK.md](docs/OPERATIONS_RUNBOOK.md) for operational guidance.

## Project limitations

- The risk engine is deterministic and rule-based; the repository does not contain a trained fraud model or measured production false-positive/false-negative performance.
- Synthetic or locally created data is for engineering demonstration and testing.
- The local demo Basic authentication flow is retained only for development; production mode uses the OIDC Authorization Code + PKCE client.
- Load, resilience, replay-at-scale and production deployment characteristics still require environment-specific validation.

## License

No open-source license is declared in this repository. Unless a license is added, the repository should be treated as all rights reserved.
