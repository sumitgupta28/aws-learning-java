CREATE TABLE orders (
    id                   UUID PRIMARY KEY,
    user_id              VARCHAR(64)    NOT NULL,
    status               VARCHAR(16)    NOT NULL,
    total_amount         NUMERIC(19, 2) NOT NULL,
    currency             VARCHAR(3)     NOT NULL,
    payment_method_token VARCHAR(128)   NOT NULL,
    simulation_mode      VARCHAR(32)    NOT NULL,
    transaction_id       VARCHAR(64),
    failure_reason       VARCHAR(512),
    payment_attempts     INTEGER,
    payment_latency_ms   BIGINT,
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING', 'CONFIRMED', 'FAILED')),
    CONSTRAINT ck_orders_total_non_negative CHECK (total_amount >= 0),
    CONSTRAINT ck_orders_confirmed_has_txn CHECK (status <> 'CONFIRMED' OR transaction_id IS NOT NULL)
);

CREATE INDEX idx_orders_user_created ON orders (user_id, created_at DESC);
CREATE INDEX idx_orders_created ON orders (created_at DESC);
CREATE INDEX idx_orders_status ON orders (status);

CREATE TABLE order_items (
    id          UUID PRIMARY KEY,
    order_id    UUID           NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    line_number INTEGER        NOT NULL,
    product_id  VARCHAR(64)    NOT NULL,
    quantity    INTEGER        NOT NULL,
    unit_price  NUMERIC(19, 2) NOT NULL,
    line_total  NUMERIC(19, 2) NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_order_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_order_items_unit_price_positive CHECK (unit_price > 0),
    CONSTRAINT uq_order_items_line UNIQUE (order_id, line_number)
);

CREATE INDEX idx_order_items_order ON order_items (order_id);
