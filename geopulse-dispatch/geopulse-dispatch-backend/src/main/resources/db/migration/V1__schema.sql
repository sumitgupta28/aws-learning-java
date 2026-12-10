CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE venues (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    category VARCHAR(50) NOT NULL,
    city VARCHAR(80) NOT NULL,
    location GEOGRAPHY(POINT,4326) NOT NULL,
    description TEXT NOT NULL,
    description_embedding vector(384) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE dispatch_orders (
    id BIGSERIAL PRIMARY KEY,
    tracking_code VARCHAR(36) UNIQUE NOT NULL,
    tenant_id INT NOT NULL,
    region_code VARCHAR(16) NOT NULL,
    status VARCHAR(24) NOT NULL,
    priority_tier VARCHAR(16) NOT NULL,
    venue_id BIGINT REFERENCES venues(id),
    dropoff_location GEOGRAPHY(POINT,4326) NOT NULL,
    total_cents INT NOT NULL,
    eta_minutes INT NOT NULL,
    courier_notes TEXT NOT NULL,
    notes_tsv tsvector GENERATED ALWAYS AS (to_tsvector('english', coalesce(courier_notes, ''))) STORED,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE dispatch_events (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES dispatch_orders(id),
    event_type VARCHAR(32) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    payload_summary VARCHAR(255)
);

CREATE INDEX IF NOT EXISTS idx_dispatch_events_order_id ON dispatch_events(order_id);
