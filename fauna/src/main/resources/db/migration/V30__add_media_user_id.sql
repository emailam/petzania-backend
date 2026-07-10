ALTER TABLE media ADD COLUMN user_id UUID NULL;

ALTER TABLE media
    ADD CONSTRAINT fk_media_user
        FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE SET NULL;

CREATE INDEX idx_media_user ON media(user_id);
