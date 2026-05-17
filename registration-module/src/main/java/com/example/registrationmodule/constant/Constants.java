package com.example.registrationmodule.constant;

public final class Constants {
    private Constants() {
    } ; // singleton pattern
    // Rate Limit
    public static final int RATE_LIMIT_DEFAULT_REQUESTS = 10;
    public static final int RATE_LIMIT_DEFAULT_DURATION = 60;
    // JWT
    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String STARTING_WITH_STRING = "Bearer ";
    public static final String ROLE_USER = "ROLE_USER";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String ANONYMOUS = "anonymous";
    public static final int START_INDEX = 7;
}