ALTER TABLE notifications ADD COLUMN payload JSONB;
ALTER TABLE notifications DROP COLUMN IF EXISTS entity_id;

ALTER TABLE pets_pictures_media_ids
    ADD COLUMN pictures_order INT NOT NULL DEFAULT 0;
