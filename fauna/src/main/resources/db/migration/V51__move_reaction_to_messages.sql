ALTER TABLE messages ADD COLUMN reaction_type VARCHAR(20);

ALTER TABLE messages
    ADD CONSTRAINT check_message_reaction_type
        CHECK (reaction_type IS NULL OR reaction_type IN ('LIKE', 'LOVE', 'HAHA', 'SAD', 'ANGRY'));

DROP TABLE message_reactions;
