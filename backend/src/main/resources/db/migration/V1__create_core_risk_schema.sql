
-- ============================================================
-- V1: Initial Fraud Risk Engine database schema
-- PostgreSQL 18
-- ============================================================

-- 1. Synthetic customers
CREATE TABLE customers (
    customer_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    customer_reference VARCHAR(64) NOT NULL UNIQUE,

    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'SUSPENDED', 'CLOSED')),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);


-- 2. Incoming financial transactions
CREATE TABLE transactions (
    transaction_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    idempotency_key VARCHAR(128) NOT NULL UNIQUE,

    external_reference VARCHAR(100),

    customer_id UUID NOT NULL
        REFERENCES customers(customer_id),

    instrument_token VARCHAR(128) NOT NULL,

    device_fingerprint VARCHAR(128),

    merchant_reference VARCHAR(100),

    amount NUMERIC(19, 4) NOT NULL
        CHECK (amount > 0),

    currency VARCHAR(3) NOT NULL
        CHECK (currency ~ '^[A-Z]{3}$'),

    country_code VARCHAR(2)
        CHECK (
            country_code IS NULL
            OR country_code ~ '^[A-Z]{2}$'
        ),

    channel VARCHAR(24) NOT NULL
        CHECK (
            channel IN (
                'CARD',
                'ACCOUNT_TRANSFER',
                'ATM',
                'POS',
                'E_COMMERCE',
                'MOBILE'
            )
        ),

    status VARCHAR(20) NOT NULL DEFAULT 'RECEIVED'
        CHECK (
            status IN (
                'RECEIVED',
                'EVALUATED',
                'FAILED'
            )
        ),

    occurred_at TIMESTAMPTZ NOT NULL,

    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON COLUMN transactions.instrument_token IS
    'Opaque synthetic payment instrument identifier. Never store raw card details.';


-- 3. Versioned risk rule sets
CREATE TABLE rule_set_versions (
    rule_set_version_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    version_number INTEGER NOT NULL UNIQUE
        CHECK (version_number > 0),

    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT'
        CHECK (
            status IN (
                'DRAFT',
                'PUBLISHED',
                'RETIRED'
            )
        ),

    description TEXT,

    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    published_at TIMESTAMPTZ,

    CHECK (
        status <> 'PUBLISHED'
        OR published_at IS NOT NULL
    )
);


-- 4. Configurable risk rules
CREATE TABLE risk_rules (
    risk_rule_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    rule_set_version_id UUID NOT NULL
        REFERENCES rule_set_versions(rule_set_version_id),

    rule_code VARCHAR(64) NOT NULL
        CHECK (rule_code ~ '^[A-Z0-9_]+$'),

    name VARCHAR(120) NOT NULL,

    description TEXT,

    condition_config JSONB NOT NULL
        CHECK (jsonb_typeof(condition_config) = 'object'),

    score INTEGER NOT NULL
        CHECK (score BETWEEN 0 AND 100),

    enabled BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_risk_rule_version_code
        UNIQUE (rule_set_version_id, rule_code)
);


-- 5. Risk evaluation decisions
CREATE TABLE risk_decisions (
    risk_decision_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    transaction_id UUID NOT NULL
        REFERENCES transactions(transaction_id),

    decision_sequence INTEGER NOT NULL DEFAULT 1
        CHECK (decision_sequence > 0),

    rule_set_version_id UUID NOT NULL
        REFERENCES rule_set_versions(rule_set_version_id),

    risk_score INTEGER NOT NULL
        CHECK (risk_score BETWEEN 0 AND 100),

    outcome VARCHAR(10) NOT NULL
        CHECK (
            outcome IN (
                'PASS',
                'REVIEW',
                'BLOCK'
            )
        ),

    explanation JSONB NOT NULL DEFAULT '{}'::JSONB,

    evaluated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_transaction_decision_sequence
        UNIQUE (transaction_id, decision_sequence)
);


-- 6. Rules matched during evaluation
CREATE TABLE risk_rule_matches (
    risk_rule_match_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    risk_decision_id UUID NOT NULL
        REFERENCES risk_decisions(risk_decision_id),

    risk_rule_id UUID NOT NULL
        REFERENCES risk_rules(risk_rule_id),

    rule_code_snapshot VARCHAR(64) NOT NULL,

    points_awarded INTEGER NOT NULL
        CHECK (points_awarded BETWEEN 0 AND 100),

    explanation TEXT NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_decision_rule_match
        UNIQUE (risk_decision_id, risk_rule_id)
);


-- 7. Transactional outbox
CREATE TABLE outbox_events (
    event_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    aggregate_type VARCHAR(64) NOT NULL,

    aggregate_id UUID NOT NULL,

    event_type VARCHAR(120) NOT NULL,

    payload JSONB NOT NULL
        CHECK (jsonb_typeof(payload) = 'object'),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    published_at TIMESTAMPTZ,

    attempt_count INTEGER NOT NULL DEFAULT 0
        CHECK (attempt_count >= 0),

    last_error TEXT
);


-- ============================================================
-- Indexes
-- ============================================================

-- Transaction velocity queries
CREATE INDEX idx_transactions_customer_occurred
    ON transactions(customer_id, occurred_at DESC);

CREATE INDEX idx_transactions_instrument_occurred
    ON transactions(instrument_token, occurred_at DESC);

CREATE INDEX idx_transactions_device_occurred
    ON transactions(device_fingerprint, occurred_at DESC)
    WHERE device_fingerprint IS NOT NULL;

-- Risk decision lookup
CREATE INDEX idx_risk_decisions_transaction
    ON risk_decisions(transaction_id, evaluated_at DESC);

CREATE INDEX idx_risk_decisions_outcome
    ON risk_decisions(outcome, evaluated_at DESC);

-- Rule lookup
CREATE INDEX idx_risk_rules_version_enabled
    ON risk_rules(rule_set_version_id, enabled);

-- Matched rules
CREATE INDEX idx_risk_rule_matches_decision
    ON risk_rule_matches(risk_decision_id);

-- Pending Kafka outbox events
CREATE INDEX idx_outbox_events_pending
    ON outbox_events(created_at)
    WHERE published_at IS NULL;
