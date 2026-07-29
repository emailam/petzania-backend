ALTER TABLE notifications ADD COLUMN payload JSONB;
ALTER TABLE notifications DROP COLUMN IF EXISTS entity_id;

ALTER TABLE pets_pictures_media_ids ADD COLUMN pictures_order INT;

WITH numbered AS (
    SELECT ctid,
           (ROW_NUMBER() OVER (PARTITION BY pet_id ORDER BY ctid) - 1)::INT AS ord
    FROM pets_pictures_media_ids
)
UPDATE pets_pictures_media_ids p
SET pictures_order = n.ord
FROM numbered n
WHERE p.ctid = n.ctid;

ALTER TABLE pets_pictures_media_ids
    ALTER COLUMN pictures_order SET NOT NULL;
