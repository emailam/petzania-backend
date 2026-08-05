ALTER TABLE messages DROP COLUMN reply_to_id;

ALTER TABLE messages
    ADD CONSTRAINT check_message_status
        CHECK (status IN ('SENT', 'READ'));
