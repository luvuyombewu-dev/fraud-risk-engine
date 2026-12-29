# Local operations runbook (Git Bash)

## 1. Prepare the local environment

Open Git Bash and move to the repository:

```bash
cd ~/Desktop/fraud-risk-engine
```

Confirm Docker Desktop is running:

```bash
docker version
docker compose version
```

Do not run `docker compose down -v`, remove named volumes, or reset the database during ordinary verification. The PostgreSQL and Kafka data volumes contain local project state.

## 2. Start infrastructure

From the project root:

```bash
docker compose up -d postgres redis kafka
docker compose ps
```

The expected Compose service names are `postgres`, `redis`, and `kafka`. If the local Compose file uses different service names, use the service names declared there rather than renaming the services.

## 3. Load environment configuration without displaying secrets

```bash
cd ~/Desktop/fraud-risk-engine/backend
set -a
source ../.env
set +a
export DB_USERNAME=fraud_app
export DB_HOST=127.0.0.1
export REDIS_HOST=127.0.0.1
export KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9093
```

Do not run `cat ../.env`, `env`, `printenv`, or commands that echo password values. The local `.env` must remain ignored by Git.

## 4. Start the backend

```bash
./mvnw spring-boot:run
```

Keep this terminal open while using the frontend. The Vite development proxy in `frontend/vite.config.ts` forwards `/api` requests to `http://127.0.0.1:8081`. Confirm the backend's configured port in `backend/src/main/resources/application.yaml` if the local configuration changes.

Flyway applies pending migrations during application startup. The replay module adds migration `V6__create_transaction_replay.sql`; verify startup logs show successful validation/migration before using the replay API. Do not manually insert a Flyway history row or edit a migration that has already been applied. In a separate Git Bash terminal, check `curl -fsS http://127.0.0.1:8081/actuator/health/liveness` and `curl -fsS http://127.0.0.1:8081/actuator/health/readiness`; readiness includes the PostgreSQL dependency.

## 5. Start the frontend

Use Node.js 24.24.0 LTS or newer, as required by the Vite 8 toolchain.

Open a second Git Bash terminal:

```bash
cd ~/Desktop/fraud-risk-engine/frontend
npm ci
npm run build
npm run dev
```

Open the local address printed by Vite (the current configuration uses `127.0.0.1:5173`). The frontend build is `tsc -b && vite build`; do not mark it as passed until both commands finish with exit code 0.

## 6. Sign in

Use the administrative username/password provisioned by the local backend configuration. Do not add default credentials to README files or commit test credentials. If login fails, inspect the HTTP status and backend security logs without printing secrets.

## 7. Shutdown

Stop Spring Boot and Vite with `Ctrl+C` in their respective terminals. Infrastructure can remain running between work sessions. If stopping containers is needed, use `docker compose stop`; preserve volumes.

## 8. Safe troubleshooting order

1. Confirm `docker compose ps` and health status.
2. Confirm PostgreSQL is accepting connections on the configured host port.
3. Confirm Redis `PING` succeeds using the project's local authentication method without printing the password.
4. Confirm Kafka broker API/metadata connectivity with the Kafka CLI inside the container.
5. Inspect the backend startup exception and the first relevant `Caused by` section.
6. Only change configuration when the failing component and cause are identified.

Do not rotate Kafka cluster IDs, delete volumes, recreate databases, or change multiple timeouts in response to a generic connection warning.


## Production backend profile (deployment configuration only)

The default local profile is a developer/demo profile and uses an in-memory HTTP Basic administrator. It must not be exposed as a production API.

For a backend deployment using the production security chain, configure all of the following through the deployment platform's secret/configuration manager:

- `SPRING_PROFILES_ACTIVE=production`
- `OIDC_ISSUER_URI`: exact issuer value expected in every access token's `iss` claim.
- `OIDC_JWK_SET_URI`: trusted HTTPS JWKS endpoint used to verify token signatures.
- `OIDC_AUDIENCE`: exact API audience required in the token's `aud` claim.

The issuer must issue short-lived signed access tokens with a `roles` claim containing `RISK_ADMIN` for authorized operators. The API validates issuer, audience, signature, expiration and not-before claims. Production uses stateless Bearer authentication; HTTP Basic, form login and CSRF session tokens are disabled. Do not set the production profile until the OIDC provider configuration and token claims have been independently verified.

The current React console remains a local Basic-auth demo client. Do not deploy it to production until it has a tested OIDC Authorization Code + PKCE integration and its API client uses access tokens instead of HTTP Basic credentials.


## Build the backend container image

From the repository root:

```bash
docker build --file backend/Dockerfile --tag fraud-risk-engine:local backend
```

The image contains the built executable JAR and a Java 21 JRE only. It runs as UID/GID 10001, listens on port 8081 and does not bundle PostgreSQL, Redis or Kafka. Supply the production profile and all database, cache, broker and OIDC settings through the deployment platform. Run the container behind a trusted HTTPS ingress and expose only the application port to the internal service network.
