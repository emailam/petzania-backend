-- Allow user deletion to remove dependent notification rows (recipient)
ALTER TABLE notifications
    DROP CONSTRAINT fk_notification_recipient;

ALTER TABLE notifications
    ADD CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id) REFERENCES users (user_id) ON DELETE CASCADE;
