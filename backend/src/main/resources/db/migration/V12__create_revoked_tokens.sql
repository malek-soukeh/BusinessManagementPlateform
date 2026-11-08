-- Tokens ended by POST /api/auth/logout before their expiration.
-- Only a SHA-256 hash of the token is stored, never the token itself.
-- A row is useless once the token has expired: expired rows are purged regularly.
CREATE TABLE revoked_tokens (
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_revoked_tokens PRIMARY KEY (token_hash)
);

CREATE INDEX idx_revoked_tokens_expires_at ON revoked_tokens (expires_at);
