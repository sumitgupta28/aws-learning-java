CREATE TABLE inventory (
    product_id UUID PRIMARY KEY REFERENCES products(id),
    stock_quantity INTEGER NOT NULL CHECK (stock_quantity >= 0),
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL
);

INSERT INTO inventory (product_id, stock_quantity, updated_at)
SELECT id, stock_quantity, created_at
FROM products;

ALTER TABLE products
    DROP COLUMN stock_quantity,
    DROP COLUMN version;

