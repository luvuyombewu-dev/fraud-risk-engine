# Production readiness and deployment gate

## Current release posture

The repository is a tested engineering portfolio/demo system. It is **not approved for real payment authorization, settlement, or production banking traffic**. A green CI run proves only the scenarios exercised by the automated tests; it does not establish operational resilience, regulatory compliance, fraud-model performance, or security under real deployment conditions.

The local Docker Compose topology intentionally uses single-instance services and plaintext internal protocols for developer use. The default local profile uses an environment-configured, in-memory HTTP Basic account. The `production` backend profile validates JWT bearer tokens, and the React console supports OIDC Authorization Code + PKCE when configured. Real use still requires a production IdP, exact issuer/JWKS/audience alignment, registered redirect URIs and deployment verification. The local Compose topology remains development-only.

## Hardening included in the source branch

- Spring Boot upgraded to 4.1.4, the latest 4.1.x maintenance release.
- PostgreSQL image updated to 18.7.
- Added a multi-stage backend runtime image based on Java 21, with a dedicated non-root user; CI builds the image after backend verification.
- Vite and its React plugin moved to the patched Vite 8 line; CI uses Node 24 LTS and audits frontend dependencies.
- API authorization denies unclassified routes by default. Only public customer/transaction intake, health probes and explicitly role-protected administrative routes are allowed.
- A separate `production` Spring Security profile uses stateless OAuth 2.0 bearer JWT authentication, validates issuer, audience and token time claims, maps explicit `roles` claims, rejects Basic/form authentication, and keeps the development HTTP Basic flow outside the production profile.
- CSRF bypass is limited to the exact public intake POST paths.
- Actuator exposes health only, with liveness and database-backed readiness probes; health details are not exposed.
- Unhandled controller exceptions are logged server-side and return a generic 500 Problem Detail without exception details.
- Dependabot checks Maven, npm, Docker image and GitHub Actions dependencies weekly.

## Mandatory gates before real production

### Identity and access control
- Configure the production resource server with the organization's issuer URL, JWKS endpoint and API audience; ensure the issuer emits short-lived signed access tokens containing the approved `roles` claim.
- Configure and verify the OIDC provider's public SPA client: Authorization Code + PKCE, exact redirect/logout URIs, required API audience and a `roles` claim in the access token.
- Require MFA, individual named accounts, role/permission mapping, access reviews, credential revocation, and immutable authentication/audit logs.
- Protect administrative access behind a trusted network boundary and an API gateway. Never expose the development Vite server.

### Network and secret management
- Terminate TLS at a controlled ingress/reverse proxy and enforce HTTPS/HSTS.
- Enable authenticated TLS for PostgreSQL, Redis and Kafka; use private subnets and firewall allowlists.
- Store database, Redis, Kafka and identity-provider credentials in a secrets manager. Define rotation and emergency revocation procedures.
- Add API gateway rate limits, request-size limits, abuse controls and per-client quotas to public intake endpoints.

### Availability, data protection and recovery
- Replace the single-node Compose database, Redis and Kafka topology with supported managed/high-availability deployments.
- Configure PostgreSQL point-in-time recovery, encrypted backups, tested restore procedures and retention policies.
- Configure Redis persistence/HA to match the accepted velocity-index recovery objectives.
- Use a multi-broker Kafka cluster with appropriate replication, minimum in-sync replicas, authentication, authorization, retention and monitored dead-letter handling.
- Define recovery time and recovery point objectives; conduct failover and disaster-recovery exercises.

### Fraud decision quality and data governance
- Do not treat the deterministic rules as a validated production fraud model. Measure precision, recall, false-positive/false-negative rates and decision latency on representative, independently labelled data.
- Confirm that `instrumentToken` is a non-reversible payment token. Do not store primary account numbers, CVV values, credentials or other prohibited payment data.
- Define data classification, POPIA obligations, purpose limitation, retention/deletion, subject-access handling and audit retention with the relevant compliance owners.
- Require independent review and controlled rollout/rollback for rule-set changes.

### Performance and operability
- Move large historical replays to a durable background-job architecture with checkpoints, bounded work units, cancellation, retries and observable progress. The current replay implementation is synchronous and bounded to 5,000 transactions per run.
- Load-test intake, idempotency contention, Redis degradation, Kafka lag, outbox backlog, investigation queries and replay workloads against agreed service-level objectives.
- Add centralized metrics, traces, structured log correlation, alerting for failed evaluations, outbox age, DLQ growth, dependency health and authentication anomalies.
- Perform independent threat modelling, SAST, DAST, dependency/container scanning, penetration testing and remediation sign-off.

## Release acceptance checklist

- [ ] Production OIDC provider configured and signed JWT issuer/audience/role claims verified.
- [ ] Verify the production IdP integration, redirect URIs, sign-out endpoint, token renewal/expiry behavior and access-token role claims in the deployed environment.
- [ ] Backend container image scanned, signed, stored in a trusted registry and deployed with a read-only root filesystem and resource limits.
- [ ] TLS, private networking, gateway rate limiting and secrets management deployed.
- [ ] Database/Kafka/Redis HA, backups and restore drills verified.
- [ ] All dependency and container advisories reviewed and resolved or risk-accepted.
- [ ] Load, failover, recovery, replay-scale and security tests pass.
- [ ] Fraud outcome metrics validated on representative labelled data.
- [ ] Privacy, payment-data and operational compliance reviews signed off.
- [ ] Production dashboards, alerting, incident runbooks and on-call ownership established.

A project should be labelled production-ready only after every mandatory gate above has current evidence and accountable approval.
