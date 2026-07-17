package com.example.fauna._common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    int requests() default RATE_LIMIT_DEFAULT_REQUESTS;

    int duration() default RATE_LIMIT_DEFAULT_DURATION;
}
