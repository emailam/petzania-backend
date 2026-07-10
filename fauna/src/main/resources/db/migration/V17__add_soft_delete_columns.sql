-- Soft deletion: every domain table gets a nullable deleted_at marker.
-- A NULL value means the row is active; a non-NULL value means it was soft deleted.
-- Partial indexes on (deleted_at) speed up the "active rows only" filtering that
-- @SQLRestriction("deleted_at IS NULL") adds to every query.

-- USER MANAGEMENT
ALTER TABLE users ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE admins ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE pets ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE media ADD COLUMN deleted_at TIMESTAMP NULL;

CREATE INDEX idx_users_deleted_at ON users(deleted_at);
CREATE INDEX idx_pets_deleted_at ON pets(deleted_at);

-- ADOPTION & BREEDING
ALTER TABLE pet_posts ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE pet_post_interests ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE pet_post_reactions ADD COLUMN deleted_at TIMESTAMP NULL;

CREATE INDEX idx_pet_posts_deleted_at ON pet_posts(deleted_at);

-- FRIENDS & CHATS
ALTER TABLE chats ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE user_chats ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE messages ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE message_reactions ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE follows ADD COLUMN deleted_at TIMESTAMP NULL;
ALTER TABLE blocks ADD COLUMN deleted_at TIMESTAMP NULL;

CREATE INDEX idx_chats_deleted_at ON chats(deleted_at);
CREATE INDEX idx_messages_deleted_at ON messages(deleted_at);

-- NOTIFICATIONS
ALTER TABLE notifications ADD COLUMN deleted_at TIMESTAMP NULL;
