ALTER TABLE media ADD COLUMN file_size_bytes BIGINT NOT NULL DEFAULT 0;

UPDATE media SET file_size_bytes = 0 WHERE file_size_bytes IS NULL;
