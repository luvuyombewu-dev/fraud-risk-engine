# Production readiness and deployment gate

## Current release posture

The repository is a tested engineering portfolio/demo system. It is **not approved for real payment authorization, settlement, or production banking traffic**. A green CI run proves only the scenarios exercised by the automated tests; it does not establish operational resilience, regulatory compliance, fraud-model performance, or security under real deployment conditions.

The local Docker Compose topology intentionally uses single-instance services and plaintext internal protocols for developer use. The administrator account is an environment-configured, in-memory HTTP Basic account. These are not production identity or high-availability designs.

## Hardening included in the source branch

- Spring Boot upgraded to 4.1.3 to include the published 4.1.x security fixes.
- PostgreSQL image updated to 18.7.
- Vite and its React plugin moved to the patched Vite 8 line; CI uses Node 24 LTS and audits frontend dependencies.
- API authorization denies unclassified routes by default. Only public customer/transaction intake, the CSRF token GET, health probes and explicitly role-protected administrative routes are allowed.
- CSRF bypass is limited to the exact public intake POST paths.
- Actuator exposes health only, with liveness and database-backed readiness probes; health details are not exposed.
- Unhandled controller exceptions are logged server-side and return a generic 500 Problem Detail without exception details.
- Dependabot checks Maven, npm, Docker image and GitHub Actions dependencies weekly.

## Mandatory gates before real production

### Identity and access control
- Replace the demo in-memory HTTP Basic administrator with an approved OIDC/OAuth2 identity provider.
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

- [ ] Production identity integration and authorization review approved.
- [ ] TLS, private networking, gateway rate limiting and secrets management deployed.
- [ ] Database/Kafka/Redis HA, backups and restore drills verified.
- [ ] All dependency and container advisories reviewed and resolved or risk-accepted.
- [ ] Load, failover, recovery, replay-scale and security tests pass.
- [ ] Fraud outcome metrics validated on representative labelled data.
- [ ] Privacy, payment-data and operational compliance reviews signed off.
- [ ] Production dashboards, alerting, incident runbooks and on-call ownership established.

A project should be labelled production-ready only after every mandatory gate above has current evidence and accountable approval.
