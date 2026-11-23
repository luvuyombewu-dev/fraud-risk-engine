-- Generate unique, monotonically increasing rule-set version numbers.
-- Initialise from existing data so upgrades do not reuse a version.

CREATE SEQUENCE rule_set_version_number_seq
    AS BIGINT
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

SELECT setval(
    'rule_set_version_number_seq',
    COALESCE(
        (SELECT MAX(version_number)::BIGINT FROM rule_set_versions),
        0
    ) + 1,
    false
);