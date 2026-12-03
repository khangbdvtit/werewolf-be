CREATE TABLE users (
    id           UUID PRIMARY KEY,
    kind         VARCHAR(16)  NOT NULL CHECK (kind IN ('GOOGLE', 'GUEST')),
    google_sub   VARCHAR(255) UNIQUE,
    email        VARCHAR(320),
    display_name VARCHAR(24)  NOT NULL,
    avatar_url   VARCHAR(1024),
    created_at   TIMESTAMPTZ  NOT NULL
);

CREATE TABLE refresh_tokens (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE, -- SHA-256 hex, token gốc không lưu
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
