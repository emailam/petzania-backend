CREATE UNIQUE INDEX uc_chats_user_pair
    ON chats (LEAST(user1_id, user2_id), GREATEST(user1_id, user2_id));
