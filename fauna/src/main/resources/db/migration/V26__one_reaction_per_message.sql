-- One reaction per message in 1-on-1 chats; only the recipient may react.
DELETE FROM message_reactions mr
USING messages m
WHERE mr.message_id = m.message_id
  AND mr.user_id = m.sender_id;

DELETE FROM message_reactions a
USING message_reactions b
WHERE a.message_id = b.message_id
  AND a.message_reaction_id > b.message_reaction_id;

ALTER TABLE message_reactions DROP CONSTRAINT IF EXISTS message_reactions_user_id_message_id_key;
ALTER TABLE message_reactions ADD CONSTRAINT uk_message_reaction_message UNIQUE (message_id);
