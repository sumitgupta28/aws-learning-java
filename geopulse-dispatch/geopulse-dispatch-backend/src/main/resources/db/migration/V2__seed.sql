WITH venue_seed AS (
    SELECT
        n,
        (CASE (n - 1) % 5
            WHEN 0 THEN 'RESTAURANT'
            WHEN 1 THEN 'GROCERY'
            WHEN 2 THEN 'PHARMACY'
            WHEN 3 THEN 'WAREHOUSE'
            ELSE 'RETAIL'
        END) AS category,
        (CASE (n - 1) % 5
            WHEN 0 THEN 'Austin TX restaurant'
            WHEN 1 THEN 'Austin TX grocery'
            WHEN 2 THEN 'Austin TX pharmacy'
            WHEN 3 THEN 'Austin TX warehouse'
            ELSE 'Austin TX retail store'
        END) AS description,
        (CASE (n - 1) % 5
            WHEN 0 THEN 'Austin'
            WHEN 1 THEN 'Dallas'
            WHEN 2 THEN 'Houston'
            WHEN 3 THEN 'Chicago'
            ELSE 'Los Angeles'
        END) AS city,
        ((n - 1) % 5) AS cluster_offset,
        ST_SetSRID(ST_MakePoint(-97.7431 + (((n - 1) % 1000) - 500) * 0.0008, 30.2672 + (((n * 7) % 1000) - 500) * 0.0008), 4326)::geography AS location
    FROM generate_series(1, 12000) AS n(n)
), embeddings AS (
    SELECT venue_seed.*,
           ('[' || string_agg((((component.n + venue_seed.cluster_offset * 17) % 384)::double precision / 384.0)::text, ',') || ']')::vector(384) AS embedding
    FROM venue_seed
    CROSS JOIN generate_series(1, 384) AS component(n)
    GROUP BY venue_seed.n, venue_seed.category, venue_seed.description, venue_seed.city,
             venue_seed.cluster_offset, venue_seed.location
)
INSERT INTO venues (name, category, city, location, description, description_embedding, created_at)
SELECT
    category || ' Venue ' || LPAD(n::text, 5, '0'),
    category,
    city,
    location,
    description || ' with fast local delivery and pickup service.',
    embedding,
    TIMESTAMPTZ '2024-01-01 00:00:00+00' + (n % 730) * INTERVAL '1 day'
FROM embeddings;

WITH order_seed AS (
    SELECT
        n,
        md5(n::text || ':order') AS tracking_code,
        ((n - 1) % 20) + 1 AS tenant_id,
        (CASE (n - 1) % 5 WHEN 0 THEN 'US-TX' WHEN 1 THEN 'US-CA' WHEN 2 THEN 'US-NY' WHEN 3 THEN 'US-IL' ELSE 'US-WA' END) AS region_code,
        (CASE WHEN (n % 100) < 92 THEN 'DELIVERED' WHEN (n % 100) < 95 THEN 'CANCELLED' WHEN (n % 100) < 98 THEN 'IN_TRANSIT' ELSE 'PENDING' END) AS status,
        (CASE WHEN n % 10 = 0 THEN 'SAME_DAY' WHEN n % 4 = 0 THEN 'EXPRESS' ELSE 'STANDARD' END) AS priority_tier,
        ((n - 1) % 12000) + 1 AS venue_id,
        ST_SetSRID(ST_MakePoint(-97.7431 + (((n - 1) % 1000) - 500) * 0.0008, 30.2672 + (((n * 7) % 1000) - 500) * 0.0008), 4326)::geography AS dropoff_location,
        (500 + (n * 137) % 500000) AS total_cents,
        (5 + (n * 11) % 120) AS eta_minutes,
        (CASE (n % 8)
            WHEN 0 THEN 'deliver to front desk; fragile package'
            WHEN 1 THEN 'call recipient before dispatch'
            WHEN 2 THEN 'leave at pharmacy pickup counter'
            WHEN 3 THEN 'priority express handling; gate code 1234'
            WHEN 4 THEN 'warehouse dock entrance'
            WHEN 5 THEN 'grocery substitute approval required'
            WHEN 6 THEN 'pending weather review'
            ELSE 'delivered with signature confirmation'
        END) AS courier_notes
    FROM generate_series(1, 150000) AS n(n)
)
INSERT INTO dispatch_orders (
    tracking_code, tenant_id, region_code, status, priority_tier, venue_id,
    dropoff_location, total_cents, eta_minutes, courier_notes, created_at
)
SELECT
    tracking_code, tenant_id, region_code, status, priority_tier, venue_id,
    dropoff_location, total_cents, eta_minutes, courier_notes,
    TIMESTAMPTZ '2025-01-01 00:00:00+00' + (n % 365) * INTERVAL '1 day' + (n % 1440) * INTERVAL '1 minute'
FROM order_seed;

INSERT INTO dispatch_events (order_id, event_type, recorded_at, payload_summary)
SELECT
    ((n - 1) % 150000) + 1,
    (CASE (n % 7)
        WHEN 0 THEN 'CREATED'
        WHEN 1 THEN 'ASSIGNED'
        WHEN 2 THEN 'PICKUP_STARTED'
        WHEN 3 THEN 'PICKUP_COMPLETE'
        WHEN 4 THEN 'IN_TRANSIT'
        WHEN 5 THEN 'DELIVERED'
        ELSE 'LOCATION_UPDATE'
    END),
    TIMESTAMPTZ '2025-01-01 00:00:00+00' + (n % 365) * INTERVAL '1 day' + (n % 1440) * INTERVAL '1 minute',
    'telemetry sample ' || n
FROM generate_series(1, 300000) AS n;

ANALYZE venues;
ANALYZE dispatch_orders;
ANALYZE dispatch_events;
