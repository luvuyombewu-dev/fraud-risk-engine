-- One configuration row selects the rule set used by new evaluations.
-- Preserve legacy behaviour for existing deployments by selecting the
-- highest published version during the migration.
CREATE TABLE risk_engine_configuration (
    configuration_id SMALLINT PRIMARY KEY
        CHECK (configuration_id = 1),

    active_rule_set_version_id UUID
        REFERENCES rule_set_versions(rule_set_version_id),

    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO risk_engine_configuration (
    configuration_id,
    active_rule_set_version_id
)
VALUES (
    1,
    (
        SELECT rule_set_version_id
        FROM rule_set_versions
        WHERE status = 'PUBLISHED'
        ORDER BY version_number DESC
        LIMIT 1
    )
);
