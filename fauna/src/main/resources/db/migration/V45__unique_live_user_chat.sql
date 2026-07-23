-- One live UserChat row per (chat, user). Soft-deleted rows may remain for history.
CREATE UNIQUE INDEX uq_user_chats_chat_user_live
    ON user_chats (chat_id, user_id)
    WHERE deleted_at IS NULL;
