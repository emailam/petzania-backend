DELETE FROM notifications
WHERE type IN ('FRIEND_REQUEST_RECEIVED', 'FRIEND_REQUEST_ACCEPTED', 'FRIEND_REQUEST_WITHDRAWN');

DROP TABLE IF EXISTS friend_requests;
DROP TABLE IF EXISTS friendships;

ALTER TABLE notifications DROP CONSTRAINT check_notifications_type_enum;
ALTER TABLE notifications ADD CONSTRAINT check_notifications_type_enum CHECK (type IN (
    'NEW_FOLLOWER',
    'PET_POST_LIKED',
    'PET_POST_DELETED'
));
