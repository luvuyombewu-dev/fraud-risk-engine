-- Investigation cases are separate from risk predictions. A risk decision may
-- have at most one case; sampled PASS decisions can be opened manually.
CREATE TABLE investigation_cases (
    investigation_case_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    risk_decision_id UUID NOT NULL
        REFERENCES risk_decisions(risk_decision_id),

    source VARCHAR(16) NOT NULL
        CHECK (source IN ('AUTOMATIC', 'MANUAL')),

    status VARCHAR(20) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED')),

    assigned_to VARCHAR(128),

    resolution VARCHAR(32)
        CHECK (
            resolution IS NULL
            OR resolution IN (
                'CONFIRMED_FRAUD',
                'CONFIRMED_LEGITIMATE',
                'INCONCLUSIVE'
            )
        ),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMPTZ,
    entity_version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_investigation_case_risk_decision
        UNIQUE (risk_decision_id),

    CONSTRAINT ck_investigation_case_resolution_state
        CHECK (
            (status = 'RESOLVED'
                AND resolution IS NOT NULL
                AND resolved_at IS NOT NULL)
            OR
            (status <> 'RESOLVED'
                AND resolution IS NULL
                AND resolved_at IS NULL)
        )
);

CREATE TABLE investigation_case_events (
    investigation_case_event_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    investigation_case_id UUID NOT NULL
        REFERENCES investigation_cases(investigation_case_id),

    event_type VARCHAR(20) NOT NULL
        CHECK (
            event_type IN (
                'CASE_CREATED',
                'ASSIGNED',
                'NOTE_ADDED',
                'RESOLVED'
            )
        ),

    actor VARCHAR(128) NOT NULL,
    description TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_investigation_cases_queue
    ON investigation_cases(status, created_at DESC);

CREATE INDEX idx_investigation_cases_assignee
    ON investigation_cases(assigned_to, status, created_at DESC)
    WHERE assigned_to IS NOT NULL;

CREATE INDEX idx_investigation_case_events_case
    ON investigation_case_events(investigation_case_id, created_at ASC);

COMMENT ON TABLE investigation_cases IS
    'Investigation workflow for risk decisions. Investigation resolutions are ground truth and are distinct from risk predictions.';

COMMENT ON TABLE investigation_case_events IS
    'Append-only audit history for case creation, assignment, notes and resolution.';
