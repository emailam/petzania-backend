ALTER TABLE pet_post_reactions ADD COLUMN pet_post_reaction_id UUID;

UPDATE pet_post_reactions SET pet_post_reaction_id = gen_random_uuid() WHERE pet_post_reaction_id IS NULL;

ALTER TABLE pet_post_reactions ALTER COLUMN pet_post_reaction_id SET NOT NULL;

ALTER TABLE pet_post_reactions ADD PRIMARY KEY (pet_post_reaction_id);

CREATE INDEX idx_pet_post_reaction_post ON pet_post_reactions(post_id);
CREATE INDEX idx_pet_post_reaction_user ON pet_post_reactions(user_id);
