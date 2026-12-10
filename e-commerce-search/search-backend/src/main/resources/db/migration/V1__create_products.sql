CREATE TABLE products (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category_id INT NOT NULL,
    price NUMERIC(10, 2) NOT NULL,
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    tags TEXT[] NOT NULL DEFAULT '{}',
    attributes JSONB NOT NULL DEFAULT '{}',
    search_vector TSVECTOR GENERATED ALWAYS AS (
        setweight(to_tsvector('english', coalesce(name, '')), 'A') ||
        setweight(to_tsvector('english', coalesce(description, '')), 'B')
    ) STORED
);

CREATE INDEX idx_products_category_price ON products USING btree (category_id, price);
CREATE INDEX idx_products_tags ON products USING gin (tags);
CREATE INDEX idx_products_attributes ON products USING gin (attributes jsonb_path_ops);
CREATE INDEX idx_products_search ON products USING gin (search_vector);
