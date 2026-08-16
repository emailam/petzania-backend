-- Preserve the username's original casing while preventing case-only duplicates.
CREATE UNIQUE INDEX uq_users_username_lower
    ON users (LOWER(username));
