UPDATE app_config
SET config_value = config_value || '{"message": "We''re currently under maintenance. Please try again soon."}'::jsonb
WHERE config_key = 'maintenance';
