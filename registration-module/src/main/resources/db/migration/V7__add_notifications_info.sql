-- NOTIFICATIONS TABLE
CREATE TABLE notifications
(
    notification_id UUID PRIMARY KEY,
    recipient_id    UUID         NOT NULL,
    entity_id       UUID,
    message         VARCHAR(255) NOT NULL,
    type            VARCHAR(32)  NOT NULL,
    status          VARCHAR(32)  NOT NULL,
    created_at      TIMESTAMP    NOT NULL,
    initiator_id    UUID         NOT NULL,
    CONSTRAINT fk_notification_recipient FOREIGN KEY (recipient_id) REFERENCES users (user_id)
);

CREATE INDEX idx_recipient ON notifications (recipient_id);

ALTER TABLE notifications
    ADD CONSTRAINT check_notifications_status_enum CHECK ( status in ('READ', 'UNREAD'));

ALTER TABLE notifications
ADD CONSTRAINT check_notifications_type_enum CHECK ( type IN (
    'FRIEND_REQUEST_RECEIVED',
    'FRIEND_REQUEST_ACCEPTED',
    'FRIEND_REQUEST_WITHDRAWN',
    'NEW_FOLLOWER',
    'PET_POST_LIKED',
    'PET_POST_DELETED'
))