INSERT INTO order_transactions (
    public_id, customer_email, category, status, amount, description, created_at
)
SELECT
    md5('pagination-' || row_number)::uuid,
    'customer' || (row_number % 20000) || '@example.com',
    CASE row_number % 4
        WHEN 0 THEN 'ELECTRONICS'
        WHEN 1 THEN 'BOOKS'
        WHEN 2 THEN 'CLOUD'
        ELSE 'GROCERY'
    END,
    CASE row_number % 5
        WHEN 0 THEN 'FAILED'
        WHEN 1 THEN 'PENDING'
        ELSE 'COMPLETED'
    END,
    ROUND((20 + ((row_number * 7919) % 98000) / 100.0)::numeric, 2),
    'Seeded order transaction ' || row_number,
    date_trunc('second', CURRENT_TIMESTAMP) - (row_number * INTERVAL '1 second')
FROM generate_series(1, 100000) AS row_number;
