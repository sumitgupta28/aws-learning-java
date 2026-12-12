CREATE INDEX idx_order_transactions_email ON order_transactions (customer_email);
CREATE INDEX idx_order_transactions_category_status ON order_transactions (category, status);
CREATE INDEX idx_order_transactions_keyset_id ON order_transactions (id ASC);
CREATE INDEX idx_order_transactions_created_id_desc ON order_transactions (created_at DESC, id DESC);
