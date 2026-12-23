CREATE TABLE projection_applied_events (
    event_id UUID PRIMARY KEY,
    global_position BIGINT NOT NULL UNIQUE
);

COMMENT ON TABLE projection_applied_events IS
    'Idempotency ledger used to apply payment projection side effects exactly once per rebuild generation';
