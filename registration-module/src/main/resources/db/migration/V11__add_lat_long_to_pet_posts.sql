-- Add latitude column if it doesn't exist
ALTER TABLE pet_posts ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION NOT NULL DEFAULT 0.0;

-- Add longitude column if it doesn't exist
ALTER TABLE pet_posts ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION NOT NULL DEFAULT 0.0;