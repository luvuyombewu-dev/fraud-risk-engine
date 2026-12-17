# Architecture

## High-level components

```mermaid
flowchart LR
    Client[Transaction API client] --> TxAPI[Transaction API]
    TxAPI --> TxDB[(PostgreSQL)]
    TxAPI --> Outbox[(Transactional outbox)]
    Outbox --> Relay[Outbox relay scheduler]
    Relay --> Kafka[(Kafka)]
    Kafka --> Consumer[Transaction-created consumer]
    Consumer --> Evaluation[Risk evaluation service]
    Evaluation --> Rules[Active rule-set version]
    Evaluation --> Velocity[Velocity risk service]
    Velocity <--> Redis[(Redis velocity index)]
    Evaluation --> Decision[(Risk decisions and rule matches)]
    Evaluation --> Cases[Investigation workflow]
    Cases --> CaseDB[(Investigation tables)]
    Admin[React operations console] --> AdminAPI[Administrative APIs]
    AdminAPI --> TxDB
    AdminAPI --> Decision
    AdminAPI --> CaseDB
    AdminAPI --> RuleDB[(Rule-set tables)]
    ReplayAPI[Replay API/service] --> TxDB
    ReplayAPI --> RuleDB
    ReplayAPI --> ReplayDB[(Replay runs and results)]
```

## Live transaction path

1. A client submits a transaction using the transaction API and an idempotency key.
2. The service validates the customer and transaction request, then stores the transaction and its outbox event in the same database transaction.
3. The outbox relay publishes committed events to Kafka. The event consumer handles the transaction-created message.
4. The risk evaluation service loads the active rule-set version, evaluates enabled rules, calculates the deterministic score, and maps the score to an outcome using configured thresholds.
5. Velocity conditions obtain counts/amount measurements from the velocity service. Redis accelerates time-window lookups; it is not the source of truth for durable transaction records.
6. The decision and matched-rule explanations are persisted. Decisions requiring analyst attention create investigation cases.
7. Duplicate delivery must not create duplicate risk decisions or duplicate investigation cases for an already evaluated transaction.

## Rule lifecycle

Rule sets are versioned. A draft can be edited and validated before publication. Only a published version is eligible for activation. Activation changes the policy used for new live evaluations. Rollback selects a previously published version. Retirement is a lifecycle operation and must not rewrite historical decisions.

Historical decisions retain the outcome and rule-set version that were used at the time of evaluation. A later ruleset change is not a retroactive mutation of live decisions.

## Velocity index

Velocity checks include customer, instrument, and device transaction counts and customer amount-ratio measurements. Redis sorted sets are used for time-window indexing. PostgreSQL remains the durable record and the fallback/rebuild source where applicable. The event timing and occurrence-time semantics must be preserved when testing out-of-order or historical activity.

## Replay isolation

Replay is an analytical operation. It reads a selected time range of historical transactions and applies the chosen published rule-set version. Replay records belong to replay-specific tables and must not update the live transaction status, live risk decisions, live rule matches, or live investigation cases. Replay results must clearly distinguish original decision values from replay-computed values.

A replay that uses velocity rules must build or query the historical velocity context as of each transaction's occurrence time. A live Redis index that contains transactions later than the replay timestamp must not leak future activity into a historical replay. This is an explicit acceptance test, not an assumption.

## Operational console

The React console communicates with Spring Boot through the Vite `/api` proxy in local development. The UI presents the backend's data; it must not fabricate transaction, risk, investigation, or replay metrics. Missing fields are shown as unavailable (`—`) and can be inspected through the dashboard summary payload.

## Trust boundaries and security

- External transaction callers and administrative users are separate trust domains.
- Administrative APIs must enforce the `RISK_ADMIN` authority where configured.
- Mutating browser requests use the CSRF token endpoint and the configured CSRF header.
- Secrets belong in environment configuration, not source control.
- The local HTTP Basic authentication flow is suitable only for local development or a tightly controlled demonstration. Production deployment requires TLS, secure identity management, secret rotation, audit, and rate limiting.
