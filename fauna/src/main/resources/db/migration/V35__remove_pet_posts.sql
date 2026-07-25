-- Matchmaking supersedes pet posts. Remove the posts feature entirely.
DELETE FROM notifications WHERE type IN ('PET_POST_LIKED', 'PET_POST_DELETED');

DROP TABLE IF EXISTS pet_post_reactions;
DROP TABLE IF EXISTS pet_posts;

-- Rebuild the notification type constraint to the final set (drops the post types,
-- adds the new partner-match type).
ALTER TABLE notifications DROP CONSTRAINT check_notifications_type_enum;
ALTER TABLE notifications ADD CONSTRAINT check_notifications_type_enum CHECK (type IN (
    'NEW_FOLLOWER',
    'PET_PARTNER_MATCH'
));
