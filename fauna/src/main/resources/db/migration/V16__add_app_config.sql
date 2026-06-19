CREATE TABLE app_config (
    config_key   VARCHAR(100) PRIMARY KEY,
    config_value JSONB        NOT NULL,
    updated_at   TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_by   UUID           NULL
);

INSERT INTO app_config (config_key, config_value)
VALUES ('maintenance', '{"enabled": false, "message": "We''re currently under maintenance. Please try again soon."}'::jsonb);
