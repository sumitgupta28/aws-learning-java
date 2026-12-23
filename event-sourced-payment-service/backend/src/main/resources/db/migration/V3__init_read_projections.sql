CREATE TABLE payment_summary_view (
    payment_id UUID PRIMARY KEY,
    order_id TEXT NOT NULL,
    status TEXT NOT NULL,
    currency VARCHAR(3) NOT NULL,
    authorized_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    captured_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    refunded_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    current_version BIGINT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_payment_summary_status
    ON payment_summary_view (status);

CREATE TABLE payment_audit_timeline (
    event_id UUID PRIMARY KEY,
    payment_id UUID NOT NULL,
    sequence_no BIGINT NOT NULL,
    event_type TEXT NOT NULL,
    summary TEXT NOT NULL,
    actor_or_ref TEXT,
    occurred_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_payment_timeline_sequence UNIQUE (payment_id, sequence_no)
);

CREATE INDEX ix_payment_audit_timeline_history
    ON payment_audit_timeline (payment_id, sequence_no);

CREATE TABLE daily_settlement_ledger (
    settlement_date DATE NOT NULL,
    currency VARCHAR(3) NOT NULL,
    gross_captured NUMERIC(19, 2) NOT NULL DEFAULT 0,
    total_refunded NUMERIC(19, 2) NOT NULL DEFAULT 0,
    net_settled NUMERIC(19, 2) NOT NULL DEFAULT 0,
    PRIMARY KEY (settlement_date, currency)
);
