CREATE TABLE event_store (
    global_position BIGSERIAL PRIMARY KEY,
    event_id UUID NOT NULL,
    aggregate_type TEXT NOT NULL,
    aggregate_id UUID NOT NULL,
    aggregate_version BIGINT NOT NULL CHECK (aggregate_version > 0),
    event_type TEXT NOT NULL,
    event_data JSONB NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::JSONB,
    occurred_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_event_store_event_id UNIQUE (event_id),
    CONSTRAINT uq_aggregate_version UNIQUE (aggregate_id, aggregate_version)
);

CREATE INDEX ix_event_store_aggregate_history
    ON event_store (aggregate_type, aggregate_id, aggregate_version);

CREATE TABLE payment_idempotency (
    idempotency_key TEXT PRIMARY KEY,
    payment_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL
);

COMMENT ON TABLE event_store IS 'Append-only source of truth for PaymentIntent domain events';

CREATE FUNCTION reject_event_store_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'event_store is append-only';
END;
$$;

CREATE TRIGGER prevent_event_store_mutation
BEFORE UPDATE OR DELETE ON event_store
FOR EACH ROW EXECUTE FUNCTION reject_event_store_mutation();
