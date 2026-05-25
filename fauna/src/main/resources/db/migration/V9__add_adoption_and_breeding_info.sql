CREATE TABLE pet_posts (
    post_id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    pet_id UUID NOT NULL,
    post_status VARCHAR(32) NOT NULL,
    reacts INTEGER NOT NULL DEFAULT 0,
    description VARCHAR(2000),
    location VARCHAR(255) NOT NULL,
    post_type VARCHAR(32) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    CONSTRAINT fk_post_owner FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_post_pet FOREIGN KEY (pet_id) REFERENCES pets(pet_id) ON DELETE CASCADE
);

CREATE INDEX idx_post_owner ON pet_posts(owner_id);
CREATE INDEX idx_post_pet ON pet_posts(pet_id);
CREATE INDEX idx_post_status ON pet_posts(post_status);
CREATE INDEX idx_post_type ON pet_posts(post_type);
CREATE INDEX idx_post_created ON pet_posts(created_at);

-- PET POST REACTIONS (Many-to-Many)
CREATE TABLE pet_post_reactions (
    post_id UUID NOT NULL,
    user_id UUID NOT NULL,
    CONSTRAINT fk_pet_post_reaction_post FOREIGN KEY (post_id) REFERENCES pet_posts(post_id) ON DELETE CASCADE,
    CONSTRAINT fk_pet_post_reaction_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE,
    UNIQUE (post_id, user_id)
);

-- Create pet_post_interests join table
CREATE TABLE pet_post_interests (
    user_id       UUID    NOT NULL,
    post_id       UUID    NOT NULL,
    interest_type VARCHAR(32) NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    CONSTRAINT pk_pet_post_interest
        PRIMARY KEY (user_id, post_id),
    CONSTRAINT fk_interest_user
        FOREIGN KEY (user_id)   REFERENCES users(user_id)     ON DELETE CASCADE,
    CONSTRAINT fk_interest_post
        FOREIGN KEY (post_id)   REFERENCES pet_posts(post_id) ON DELETE CASCADE
);

-- Add geo-coordinates to users
ALTER TABLE users ADD COLUMN latitude  DOUBLE PRECISION NOT NULL DEFAULT 0.0;
ALTER TABLE users ADD COLUMN longitude DOUBLE PRECISION NOT NULL DEFAULT 0.0;
ALTER TABLE pet_posts DROP COLUMN location;