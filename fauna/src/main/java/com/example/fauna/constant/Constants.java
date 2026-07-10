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
    public static final int APP_CONFIG_CACHE_TTL_SECONDS = 30;
    public static final String REVOKED_TOKENS_CACHE_NAME = "revokedTokens";
    public static final int REVOKED_TOKENS_CACHE_TTL_DAYS = 1;
    // Entity caches
    public static final String PET_POSTS_CACHE_NAME = "petPosts";
    public static final String PETS_CACHE_NAME = "pets";
    public static final String USER_CORE_CACHE_NAME = "userCore";
    public static final int PET_POSTS_CACHE_TTL_SECONDS = 15;
    public static final int PETS_CACHE_TTL_SECONDS = 300;
    public static final int USER_CORE_CACHE_TTL_SECONDS = 180;
    // Notification unread counter
    public static final String NOTIF_UNREAD_KEY_PREFIX = "notif:unread:";
    // JWT
    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String STARTING_WITH_STRING = "Bearer ";
    public static final String ROLE_USER = "ROLE_USER";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String ANONYMOUS = "anonymous";
    public static final int START_INDEX = 7;
    // Media
    public static final int MAX_PET_GALLERY_IMAGES = 5;
    public static final int MAX_VACCINE_RECORDS = 3;
    public static final long DEFAULT_MAX_IMAGE_BYTES = 10_485_760L;
    public static final long DEFAULT_MAX_PDF_BYTES = 10_485_760L;
    public static final long DEFAULT_MAX_VIDEO_BYTES = 52_428_800L;
}