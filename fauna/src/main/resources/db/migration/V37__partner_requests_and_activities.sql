-- Partner requests replace swipes; soft-end matches via ended_at; activity feed.

ALTER TABLE notifications DROP CONSTRAINT IF EXISTS check_notifications_type_enum;
ALTER TABLE notifications ADD CONSTRAINT check_notifications_type_enum CHECK (type IN (
    'NEW_FOLLOWER',
    'PET_PARTNER_REQUEST',
    'PET_PARTNER_MATCH',
    'PET_PARTNER_ENDED'
));

DROP TABLE IF EXISTS pet_swipes;

ALTER TABLE pet_matches DROP COLUMN IF EXISTS chat_id;
ALTER TABLE pet_matches ADD COLUMN IF NOT EXISTS ended_at TIMESTAMP;

ALTER TABLE pet_matches DROP CONSTRAINT IF EXISTS uc_pet_match_pair;

CREATE UNIQUE INDEX IF NOT EXISTS uq_pet_match_active_a
    ON pet_matches (pet_a_id) WHERE ended_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_pet_match_active_b
    ON pet_matches (pet_b_id) WHERE ended_at IS NULL;

CREATE TABLE pet_partner_requests (
    id UUID PRIMARY KEY,
    from_pet_id UUID NOT NULL,
    to_pet_id UUID NOT NULL,
    from_owner_id UUID NOT NULL,
    to_owner_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT check_partner_request_no_self CHECK (from_pet_id <> to_pet_id),
    CONSTRAINT check_partner_request_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT fk_partner_request_from_pet FOREIGN KEY (from_pet_id) REFERENCES pets(pet_id) ON DELETE CASCADE,
    CONSTRAINT fk_partner_request_to_pet FOREIGN KEY (to_pet_id) REFERENCES pets(pet_id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uq_partner_request_pending_pair
    ON pet_partner_requests (from_pet_id, to_pet_id) WHERE status = 'PENDING';

CREATE INDEX idx_partner_request_to_pending ON pet_partner_requests (to_owner_id, status);
CREATE INDEX idx_partner_request_from_pending ON pet_partner_requests (from_owner_id, status);
CREATE INDEX idx_partner_request_pets ON pet_partner_requests (from_pet_id, to_pet_id);

CREATE TABLE activities (
    id UUID PRIMARY KEY,
    author_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    match_id UUID,
    subject_pet_id UUID,
    partner_pet_id UUID,
    partner_owner_id UUID,
    created_at TIMESTAMP NOT NULL,
    deleted_at TIMESTAMP,
    CONSTRAINT check_activity_type CHECK (type IN ('MATCHED', 'RELATIONSHIP_ENDED', 'NEW_PET')),
    CONSTRAINT fk_activity_author FOREIGN KEY (author_id) REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uq_activity_match_share
    ON activities (author_id, type, match_id)
    WHERE match_id IS NOT NULL AND deleted_at IS NULL;

CREATE UNIQUE INDEX uq_activity_new_pet_share
    ON activities (author_id, type, subject_pet_id)
    WHERE type = 'NEW_PET' AND deleted_at IS NULL;

CREATE INDEX idx_activity_author_created ON activities (author_id, created_at DESC);

CREATE TABLE activity_reactions (
    id UUID PRIMARY KEY,
    activity_id UUID NOT NULL,
    user_id UUID NOT NULL,
    reaction_type VARCHAR(16) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    deleted_at TIMESTAMP,
    CONSTRAINT check_activity_reaction_type CHECK (reaction_type IN ('LIKE', 'LOVE', 'HAHA', 'SAD', 'ANGRY')),
    CONSTRAINT fk_activity_reaction_activity FOREIGN KEY (activity_id) REFERENCES activities(id) ON DELETE CASCADE,
    CONSTRAINT fk_activity_reaction_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uq_activity_reaction_user
    ON activity_reactions (activity_id, user_id) WHERE deleted_at IS NULL;

CREATE INDEX idx_activity_reaction_activity ON activity_reactions (activity_id);
