CREATE TABLE users
(
    id            UUID PRIMARY KEY,
    full_name     VARCHAR(255)             NOT NULL,
    email         VARCHAR(255) UNIQUE      NOT NULL,
    password_hash VARCHAR(255)             NOT NULL,
    status        VARCHAR(50)              NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
