package com.example.fauna._common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static com.example.fauna._common.constant.CommonConstants.RATE_LIMIT_DEFAULT_DURATION;
import static com.example.fauna._common.constant.CommonConstants.RATE_LIMIT_DEFAULT_REQUESTS;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    int requests() default RATE_LIMIT_DEFAULT_REQUESTS;

    int duration() default RATE_LIMIT_DEFAULT_DURATION;

    boolean useClientIp() default false;
}
