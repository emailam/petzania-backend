-- Revoked store holds access + refresh tokens; type is for stats only.
ALTER TABLE revoked_refresh_token RENAME TO revoked_tokens;

ALTER TABLE revoked_tokens
    ADD COLUMN IF NOT EXISTS token_type VARCHAR(16);

UPDATE revoked_tokens
SET token_type = 'REFRESH'
WHERE token_type IS NULL;

ALTER TABLE revoked_tokens
    ALTER COLUMN token_type SET NOT NULL;

ALTER TABLE revoked_tokens
    ADD CONSTRAINT check_revoked_tokens_type
        CHECK (token_type IN ('ACCESS', 'REFRESH'));

CREATE INDEX IF NOT EXISTS idx_revoked_tokens_type ON revoked_tokens (token_type);

-- Chat unread counters removed from product.
DROP INDEX IF EXISTS idx_unread;
ALTER TABLE user_chats DROP COLUMN IF EXISTS unread;
