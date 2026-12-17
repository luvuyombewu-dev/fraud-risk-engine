-- Create the transactional outbox on a fresh database, or reconcile the
-- compatible empty legacy table left by an earlier integration attempt.
CREATE TABLE IF NOT EXISTS public.outbox_events (
    event_id UUID PRIMARY KEY,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    published_at TIMESTAMPTZ,
    last_error VARCHAR(2000)
);

-- Bring the pre-existing table into alignment with the entity and relay query.
-- payload may previously have been JSONB; its JSON representation is retained.
ALTER TABLE public.outbox_events
    ADD COLUMN IF NOT EXISTS next_attempt_at TIMESTAMPTZ NOT NULL
        DEFAULT CURRENT_TIMESTAMP;

-- The legacy table validates payload as JSONB. Drop that expression
-- before changing the column type, then restore equivalent validation
-- against TEXT using an explicit JSONB cast.
ALTER TABLE public.outbox_events
    DROP CONSTRAINT IF EXISTS outbox_events_payload_check;

ALTER TABLE public.outbox_events
    ALTER COLUMN event_type TYPE VARCHAR(128),
    ALTER COLUMN payload TYPE TEXT USING payload::text,
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN next_attempt_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN attempt_count SET DEFAULT 0,
    ALTER COLUMN last_error TYPE VARCHAR(2000);

ALTER TABLE public.outbox_events
    ADD CONSTRAINT outbox_events_payload_check
    CHECK (jsonb_typeof(payload::jsonb) = 'object');

DO $migration$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'public.outbox_events'::regclass
          AND conname = 'uq_outbox_aggregate_event'
    ) THEN
        ALTER TABLE public.outbox_events
            ADD CONSTRAINT uq_outbox_aggregate_event
            UNIQUE (aggregate_type, aggregate_id, event_type);
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'public.outbox_events'::regclass
          AND conname = 'ck_outbox_attempt_count_nonnegative'
    ) THEN
        ALTER TABLE public.outbox_events
            ADD CONSTRAINT ck_outbox_attempt_count_nonnegative
            CHECK (attempt_count >= 0);
    END IF;
END
$migration$;

-- Replace the earlier pending index, which did not include next_attempt_at.
DROP INDEX IF EXISTS public.idx_outbox_events_pending;

CREATE INDEX idx_outbox_events_pending
    ON public.outbox_events(next_attempt_at, created_at)
    WHERE published_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_outbox_events_aggregate
    ON public.outbox_events(aggregate_type, aggregate_id, created_at DESC);

COMMENT ON TABLE public.outbox_events IS
    'Transactional outbox for reliable publication of domain events to Kafka.';
