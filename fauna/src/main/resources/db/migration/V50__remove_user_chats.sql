-- A chat is shared by its two participants; per-user inbox state is no longer stored.
DROP TABLE IF EXISTS user_chats;

-- Soft-deleted conversations must not prevent the same users from starting a new chat.
DROP INDEX IF EXISTS uc_chats_user_pair;
CREATE UNIQUE INDEX uq_chats_user_pair_live
    ON chats (LEAST(user1_id, user2_id), GREATEST(user1_id, user2_id))
    WHERE deleted_at IS NULL;
