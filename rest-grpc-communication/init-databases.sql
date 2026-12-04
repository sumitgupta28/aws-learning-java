-- Runs once on first Postgres start (docker-entrypoint-initdb.d): one database per service,
-- so neither service can reach the other's tables.
CREATE DATABASE order_db;
CREATE DATABASE payment_db;
