ALTER TABLE messages ADD COLUMN client_message_id UUID NULL;

-- Dedup double-tap / retry: same sender+chat+client id cannot insert twice while live.
CREATE UNIQUE INDEX uq_messages_chat_sender_client_message_id
    ON messages (chat_id, sender_id, client_message_id)
    WHERE client_message_id IS NOT NULL AND deleted_at IS NULL;
