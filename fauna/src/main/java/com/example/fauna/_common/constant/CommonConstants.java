package com.example.fauna._common.constant;

public final class CommonConstants {
    private CommonConstants() {
    }
    // Rate Limit
    public static final int RATE_LIMIT_DEFAULT_REQUESTS = 50;
    public static final int RATE_LIMIT_DEFAULT_DURATION = 60;
    public static final int PUBLIC_AUTH_RATE_LIMIT_REQUESTS = 120;
    public static final int PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS = 300;
    // Presence
    public static final int PRESENCE_TTL_SECONDS = 300;
    public static final int PRESENCE_TOUCH_THROTTLE_SECONDS = 60;
    public static final String PRESENCE_USER_KEY_PREFIX = "presence:user:";
    public static final String PRESENCE_TOUCH_KEY_PREFIX = "presence:touch:";
    // Redis Config
    public static final String REVOKED_TOKENS_CACHE_NAME = "revokedTokens";
    public static final int REVOKED_TOKENS_CACHE_TTL_DAYS = 1;
    public static final int APP_CONFIG_CACHE_TTL_SECONDS = 3600;
    public static final String APP_CONFIG_CACHE_NAME = "appConfig";
    // Entity caches
    public static final String PETS_CACHE_NAME = "pets";
    public static final String USER_CORE_CACHE_NAME = "userCore";
    public static final String PARTNER_FEED_CACHE_NAME = "partnerFeed";
    public static final int PETS_CACHE_TTL_SECONDS = 300;
    public static final int USER_CORE_CACHE_TTL_SECONDS = 180;
    public static final int PARTNER_FEED_CACHE_TTL_SECONDS = 60;
    // Matchmaking
    public static final int MAX_MATCH_DISTANCE_KM = 100;
    // JWT
    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String STARTING_WITH_STRING = "Bearer ";
    public static final String ROLE_USER = "ROLE_USER";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String ANONYMOUS = "anonymous";
    public static final int START_INDEX = 7;
    public static final String JWT_TYP_CLAIM = "typ";
    public static final String JWT_TYP_ACCESS = "access";
    public static final String JWT_TYP_REFRESH = "refresh";
    // Request correlation
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String REQUEST_ID_MDC_KEY = "requestId";
}
