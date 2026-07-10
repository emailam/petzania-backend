ALTER TABLE users DROP CONSTRAINT IF EXISTS check_users_login_times_non_negative;
ALTER TABLE users DROP COLUMN IF EXISTS login_times;
