package com.example.fauna.constant;

public final class Constants {
    private Constants() {
    } ; // singleton pattern
    // Rate Limit
    public static final int RATE_LIMIT_DEFAULT_REQUESTS = 50;
    public static final int RATE_LIMIT_DEFAULT_DURATION = 60;
    // Presence
    public static final int PRESENCE_TTL_SECONDS = 300;
    public static final int PRESENCE_TOUCH_THROTTLE_SECONDS = 60;
    public static final String PRESENCE_USER_KEY_PREFIX = "presence:user:";
    public static final String PRESENCE_TOUCH_KEY_PREFIX = "presence:touch:";
    // App config
    public static final String MAINTENANCE_CONFIG_KEY = "maintenance";
    public static final String MAINTENANCE_BYPASS_ATTR = "maintenanceBypass";
    public static final String APP_CONFIG_CACHE_NAME = "appConfig";
    // JWT
    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String STARTING_WITH_STRING = "Bearer ";
    public static final String ROLE_USER = "ROLE_USER";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String ANONYMOUS = "anonymous";
    public static final int START_INDEX = 7;
}