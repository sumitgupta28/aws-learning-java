CREATE SCHEMA IF NOT EXISTS write_model;
CREATE SCHEMA IF NOT EXISTS read_model;

CREATE TABLE write_model.payments (
    id UUID PRIMARY KEY,
    merchant_id VARCHAR(255) NOT NULL,
    order_id VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(255) NOT NULL,
    amount_cents BIGINT NOT NULL CHECK (amount_cents > 0),
    captured_cents BIGINT NOT NULL DEFAULT 0 CHECK (captured_cents >= 0),
    refunded_cents BIGINT NOT NULL DEFAULT 0 CHECK (refunded_cents >= 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (
        status IN (
            'AUTHORIZED',
            'CAPTURED',
            'PARTIALLY_REFUNDED',
            'REFUNDED',
            'CANCELLED'
        )
    ),
    version BIGINT NOT NULL CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_payments_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_payments_captured_limit CHECK (captured_cents <= amount_cents),
    CONSTRAINT ck_payments_refunded_limit CHECK (refunded_cents <= captured_cents),
    CONSTRAINT ck_payments_amounts_nonnegative
        CHECK (amount_cents > 0 AND captured_cents >= 0 AND refunded_cents >= 0)
);

CREATE INDEX ix_payments_merchant_created
    ON write_model.payments (merchant_id, created_at DESC, id DESC);

CREATE TABLE write_model.outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    aggregate_version BIGINT NOT NULL CHECK (aggregate_version > 0),
    payload JSONB NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('PENDING', 'PUBLISHED', 'DEAD_LETTER')),
    retry_count INTEGER NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_outbox_aggregate_version UNIQUE (aggregate_id, aggregate_version),
    CONSTRAINT ck_outbox_published_at
        CHECK (
            (status = 'PUBLISHED' AND published_at IS NOT NULL)
            OR (status <> 'PUBLISHED' AND published_at IS NULL)
        )
);

CREATE INDEX ix_outbox_pending
    ON write_model.outbox_events (next_attempt_at, created_at, id)
    WHERE status = 'PENDING';

CREATE INDEX ix_outbox_aggregate
    ON write_model.outbox_events (aggregate_id, aggregate_version);

COMMENT ON SCHEMA write_model IS 'Mutable payment command state and transactional outbox';
COMMENT ON SCHEMA read_model IS 'Eventually consistent CQRS projections';
COMMENT ON TABLE write_model.payments IS 'Command-side current state with optimistic concurrency';
COMMENT ON TABLE write_model.outbox_events IS 'Transactional events awaiting idempotent projection and delivery';
