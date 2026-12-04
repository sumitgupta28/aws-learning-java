-- Payments are keyed by order: idempotency_key (= order id) is unique, so a gRPC retry or a
-- duplicate InitiatePayment can never create a second charge for the same order.
CREATE TABLE payments (
    id              UUID PRIMARY KEY,
    transaction_id  VARCHAR(64)    NOT NULL,
    order_id        VARCHAR(64)    NOT NULL,
    idempotency_key VARCHAR(64)    NOT NULL,
    user_id         VARCHAR(64)    NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL,
    currency        VARCHAR(3)     NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    failure_reason  VARCHAR(512),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_payments_transaction_id UNIQUE (transaction_id),
    CONSTRAINT uq_payments_order_id UNIQUE (order_id),
    CONSTRAINT uq_payments_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_payments_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_payments_status CHECK (status IN ('APPROVED', 'DECLINED', 'FAILED'))
);

CREATE INDEX idx_payments_user_created ON payments (user_id, created_at DESC);
