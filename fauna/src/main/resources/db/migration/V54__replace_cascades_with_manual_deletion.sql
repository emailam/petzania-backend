-- Related rows are deleted explicitly by the application before their parent row.
-- NO ACTION keeps referential integrity and rejects incomplete manual deletions.

ALTER TABLE pets
    DROP CONSTRAINT fk_pet_user,
    ADD CONSTRAINT fk_pet_user
        FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE NO ACTION;

ALTER TABLE blocks
    DROP CONSTRAINT fk_blocker,
    DROP CONSTRAINT fk_blocked,
    ADD CONSTRAINT fk_blocker
        FOREIGN KEY (blocker_id) REFERENCES users(user_id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_blocked
        FOREIGN KEY (blocked_id) REFERENCES users(user_id) ON DELETE NO ACTION;

ALTER TABLE follows
    DROP CONSTRAINT fk_follow_follower,
    DROP CONSTRAINT fk_follow_followed,
    ADD CONSTRAINT fk_follow_follower
        FOREIGN KEY (follower_id) REFERENCES users(user_id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_follow_followed
        FOREIGN KEY (followed_id) REFERENCES users(user_id) ON DELETE NO ACTION;

ALTER TABLE chats
    DROP CONSTRAINT fk_chat_user1,
    DROP CONSTRAINT fk_chat_user2,
    ADD CONSTRAINT fk_chat_user1
        FOREIGN KEY (user1_id) REFERENCES users(user_id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_chat_user2
        FOREIGN KEY (user2_id) REFERENCES users(user_id) ON DELETE NO ACTION;

ALTER TABLE messages
    DROP CONSTRAINT fk_message_chat,
    DROP CONSTRAINT fk_message_sender,
    ADD CONSTRAINT fk_message_chat
        FOREIGN KEY (chat_id) REFERENCES chats(chat_id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_message_sender
        FOREIGN KEY (sender_id) REFERENCES users(user_id) ON DELETE NO ACTION;

ALTER TABLE notifications
    DROP CONSTRAINT fk_notification_recipient,
    ADD CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id) REFERENCES users(user_id) ON DELETE NO ACTION;

ALTER TABLE pet_matches
    DROP CONSTRAINT fk_match_pet_a,
    DROP CONSTRAINT fk_match_pet_b,
    ADD CONSTRAINT fk_match_pet_a
        FOREIGN KEY (pet_a_id) REFERENCES pets(pet_id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_match_pet_b
        FOREIGN KEY (pet_b_id) REFERENCES pets(pet_id) ON DELETE NO ACTION;

ALTER TABLE pet_partner_requests
    DROP CONSTRAINT fk_partner_request_from_pet,
    DROP CONSTRAINT fk_partner_request_to_pet,
    ADD CONSTRAINT fk_partner_request_from_pet
        FOREIGN KEY (from_pet_id) REFERENCES pets(pet_id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_partner_request_to_pet
        FOREIGN KEY (to_pet_id) REFERENCES pets(pet_id) ON DELETE NO ACTION;

ALTER TABLE activities
    DROP CONSTRAINT fk_activity_author,
    ADD CONSTRAINT fk_activity_author
        FOREIGN KEY (author_id) REFERENCES users(user_id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_activity_partner_owner
        FOREIGN KEY (partner_owner_id) REFERENCES users(user_id) ON DELETE NO ACTION;

CREATE INDEX idx_activity_partner_owner
    ON activities(partner_owner_id);

ALTER TABLE activity_reactions
    DROP CONSTRAINT fk_activity_reaction_activity,
    DROP CONSTRAINT fk_activity_reaction_user,
    ADD CONSTRAINT fk_activity_reaction_activity
        FOREIGN KEY (activity_id) REFERENCES activities(id) ON DELETE NO ACTION,
    ADD CONSTRAINT fk_activity_reaction_user
        FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE NO ACTION;

ALTER TABLE pets_pictures_media_ids
    DROP CONSTRAINT pets_pictures_media_ids_pet_id_fkey,
    DROP CONSTRAINT pets_pictures_media_ids_picture_media_id_fkey,
    ADD CONSTRAINT pets_pictures_media_ids_pet_id_fkey
        FOREIGN KEY (pet_id) REFERENCES pets(pet_id) ON DELETE NO ACTION,
    ADD CONSTRAINT pets_pictures_media_ids_picture_media_id_fkey
        FOREIGN KEY (picture_media_id) REFERENCES media(media_id) ON DELETE NO ACTION;

ALTER TABLE pets_vaccines_media_ids
    DROP CONSTRAINT pets_vaccines_media_ids_pet_id_fkey,
    DROP CONSTRAINT pets_vaccines_media_ids_vaccine_media_id_fkey,
    ADD CONSTRAINT pets_vaccines_media_ids_pet_id_fkey
        FOREIGN KEY (pet_id) REFERENCES pets(pet_id) ON DELETE NO ACTION,
    ADD CONSTRAINT pets_vaccines_media_ids_vaccine_media_id_fkey
        FOREIGN KEY (vaccine_media_id) REFERENCES media(media_id) ON DELETE NO ACTION;
