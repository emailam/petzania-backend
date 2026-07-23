-- Allow activity reaction notifications; keep prior partner/follow types.
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS check_notifications_type_enum;
ALTER TABLE notifications ADD CONSTRAINT check_notifications_type_enum
    CHECK (type IN (
        'NEW_FOLLOWER',
        'PET_PARTNER_REQUEST',
        'PET_PARTNER_MATCH',
        'PET_PARTNER_ENDED',
        'ACTIVITY_REACTION'
    ));
