UPDATE dispatch_orders
SET courier_notes = 'rare-signal urgent warehouse reroute for frozen medical supplies'
WHERE id IN (
    SELECT id FROM dispatch_orders ORDER BY id LIMIT 500
);

ANALYZE dispatch_orders;
