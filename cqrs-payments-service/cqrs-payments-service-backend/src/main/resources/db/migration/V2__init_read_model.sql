CREATE TABLE read_model.payment_summary_view (
    payment_id UUID PRIMARY KEY,
    merchant_id VARCHAR(255) NOT NULL,
    order_id VARCHAR(255) NOT NULL,
    amount_cents BIGINT NOT NULL CHECK (amount_cents > 0),
    captured_cents BIGINT NOT NULL DEFAULT 0 CHECK (captured_cents >= 0),
    refunded_cents BIGINT NOT NULL DEFAULT 0 CHECK (refunded_cents >= 0),
    net_settled_cents BIGINT NOT NULL DEFAULT 0 CHECK (net_settled_cents >= 0),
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
    last_event_type VARCHAR(100) NOT NULL,
    last_version BIGINT NOT NULL CHECK (last_version > 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    projected_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_payment_summary_captured_limit CHECK (captured_cents <= amount_cents),
    CONSTRAINT ck_payment_summary_refunded_limit CHECK (refunded_cents <= captured_cents),
    CONSTRAINT ck_payment_summary_net_settled
        CHECK (net_settled_cents = captured_cents - refunded_cents)
);

CREATE INDEX ix_payment_summary_merchant_cursor
    ON read_model.payment_summary_view (merchant_id, created_at DESC, payment_id DESC);

CREATE INDEX ix_payment_summary_status
    ON read_model.payment_summary_view (merchant_id, status, updated_at DESC);

COMMENT ON TABLE read_model.payment_summary_view IS
    'Idempotently projected payment state for query APIs';
