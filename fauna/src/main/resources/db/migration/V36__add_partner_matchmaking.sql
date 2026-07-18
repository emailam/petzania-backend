-- Pet partner matchmaking (Tinder-for-pets).

-- Opt-in dating profile per pet. A pet only enters matchmaking when an active profile exists.
CREATE TABLE pet_partner_profiles (
    id UUID PRIMARY KEY,
    pet_id UUID NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    bio VARCHAR(255),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    deleted_at TIMESTAMP,
    CONSTRAINT uc_partner_profile_pet UNIQUE (pet_id),
    CONSTRAINT fk_partner_profile_pet FOREIGN KEY (pet_id) REFERENCES pets(pet_id) ON DELETE CASCADE
);

CREATE INDEX idx_partner_profile_active ON pet_partner_profiles(active);

-- One like/pass decision per (from_pet -> to_pet).
CREATE TABLE pet_swipes (
    id UUID PRIMARY KEY,
    from_pet_id UUID NOT NULL,
    to_pet_id UUID NOT NULL,
    liked BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uc_pet_swipe_pair UNIQUE (from_pet_id, to_pet_id),
    CONSTRAINT check_pet_swipe_no_self CHECK (from_pet_id <> to_pet_id),
    CONSTRAINT fk_swipe_from_pet FOREIGN KEY (from_pet_id) REFERENCES pets(pet_id) ON DELETE CASCADE,
    CONSTRAINT fk_swipe_to_pet FOREIGN KEY (to_pet_id) REFERENCES pets(pet_id) ON DELETE CASCADE
);

CREATE INDEX idx_pet_swipe_from ON pet_swipes(from_pet_id);
CREATE INDEX idx_pet_swipe_reciprocal ON pet_swipes(to_pet_id, from_pet_id, liked);

-- A mutual like. Pet ids stored in canonical (min, max) order to enforce uniqueness.
CREATE TABLE pet_matches (
    id UUID PRIMARY KEY,
    pet_a_id UUID NOT NULL,
    pet_b_id UUID NOT NULL,
    chat_id UUID,
    created_at TIMESTAMP NOT NULL,
    deleted_at TIMESTAMP,
    CONSTRAINT uc_pet_match_pair UNIQUE (pet_a_id, pet_b_id),
    CONSTRAINT check_pet_match_no_self CHECK (pet_a_id <> pet_b_id),
    CONSTRAINT fk_match_pet_a FOREIGN KEY (pet_a_id) REFERENCES pets(pet_id) ON DELETE CASCADE,
    CONSTRAINT fk_match_pet_b FOREIGN KEY (pet_b_id) REFERENCES pets(pet_id) ON DELETE CASCADE
);

CREATE INDEX idx_pet_match_a ON pet_matches(pet_a_id);
CREATE INDEX idx_pet_match_b ON pet_matches(pet_b_id);

-- Bounding-box pre-filter support for proximity ranking.
CREATE INDEX idx_users_latitude ON users(latitude);
CREATE INDEX idx_users_longitude ON users(longitude);
