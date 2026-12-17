CREATE TABLE replay_runs (
    replay_run_id UUID PRIMARY KEY,
    rule_set_version_id UUID NOT NULL,
    from_occurred_at TIMESTAMPTZ NOT NULL,
    through_occurred_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(16) NOT NULL,
    transactions_scanned INTEGER NOT NULL DEFAULT 0,
    pass_count INTEGER NOT NULL DEFAULT 0,
    review_count INTEGER NOT NULL DEFAULT 0,
    block_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CONSTRAINT ck_replay_run_range CHECK (from_occurred_at <= through_occurred_at),
    CONSTRAINT ck_replay_run_status CHECK (status IN ('RUNNING', 'COMPLETED')),
    CONSTRAINT ck_replay_run_counts CHECK (
        transactions_scanned >= 0
        AND pass_count >= 0
        AND review_count >= 0
        AND block_count >= 0
        AND pass_count + review_count + block_count = transactions_scanned
    )
);

CREATE INDEX ix_replay_runs_created_at
    ON replay_runs (created_at DESC);

CREATE INDEX ix_replay_runs_rule_set_version
    ON replay_runs (rule_set_version_id, created_at DESC);

CREATE TABLE replay_results (
    replay_result_id UUID PRIMARY KEY,
    replay_run_id UUID NOT NULL REFERENCES replay_runs (replay_run_id) ON DELETE CASCADE,
    transaction_id UUID NOT NULL,
    original_risk_decision_id UUID,
    original_risk_score INTEGER,
    original_outcome VARCHAR(10),
    replay_risk_score INTEGER NOT NULL,
    replay_outcome VARCHAR(10) NOT NULL,
    matched_rules JSONB NOT NULL,
    evaluated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_replay_run_transaction UNIQUE (replay_run_id, transaction_id),
    CONSTRAINT ck_replay_original_score CHECK (
        original_risk_score IS NULL OR original_risk_score BETWEEN 0 AND 100
    ),
    CONSTRAINT ck_replay_result_score CHECK (replay_risk_score BETWEEN 0 AND 100),
    CONSTRAINT ck_replay_original_outcome CHECK (
        original_outcome IS NULL OR original_outcome IN ('PASS', 'REVIEW', 'BLOCK')
    ),
    CONSTRAINT ck_replay_result_outcome CHECK (
        replay_outcome IN ('PASS', 'REVIEW', 'BLOCK')
    ),
    CONSTRAINT ck_replay_matched_rules_array CHECK (jsonb_typeof(matched_rules) = 'array')
);

CREATE INDEX ix_replay_results_run_evaluated_at
    ON replay_results (replay_run_id, evaluated_at ASC);

CREATE INDEX ix_replay_results_transaction
    ON replay_results (transaction_id);
