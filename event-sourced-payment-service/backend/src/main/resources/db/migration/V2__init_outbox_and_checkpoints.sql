CREATE TABLE outbox_events (
    outbox_id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type TEXT NOT NULL,
    payload JSONB NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    retry_count INT NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_outbox_event_id UNIQUE (event_id)
);

CREATE INDEX ix_outbox_relay_poll
    ON outbox_events (status, next_attempt_at, created_at);

CREATE TABLE projection_checkpoint (
    projector_name TEXT PRIMARY KEY,
    last_global_position BIGINT NOT NULL DEFAULT 0 CHECK (last_global_position >= 0),
    updated_at TIMESTAMPTZ NOT NULL
);

INSERT INTO projection_checkpoint (projector_name, last_global_position, updated_at)
VALUES ('payment-projector', 0, NOW());
