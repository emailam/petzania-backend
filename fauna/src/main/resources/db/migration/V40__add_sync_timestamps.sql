ALTER TABLE user_chats ADD COLUMN updated_at TIMESTAMP;
ALTER TABLE messages ADD COLUMN updated_at TIMESTAMP;

UPDATE user_chats SET updated_at = created_at;
UPDATE messages SET updated_at = sent_at;

CREATE INDEX idx_user_chats_user_updated ON user_chats(user_id, updated_at);
CREATE INDEX idx_messages_chat_updated ON messages(chat_id, updated_at);
