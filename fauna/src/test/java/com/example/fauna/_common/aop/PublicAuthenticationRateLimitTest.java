package com.example.fauna._common.aop;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.admin.controller.AdminController;
import com.example.fauna.user.controller.UserController;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS;
import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_REQUESTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PublicAuthenticationRateLimitTest {

    @Test
    void everyPublicUserAuthenticationEndpoint_usesSharedLimit() {
        assertSharedLimit(UserController.class, List.of(
                "signup",
                "sendResetOTP",
                "verifyResetOTP",
                "login",
                "refreshToken",
                "verifyCode",
                "resendOTP",
                "resetPassword"
        ));
    }

    @Test
    void everyPublicAdminAuthenticationEndpoint_usesSharedLimit() {
        assertSharedLimit(AdminController.class, List.of("login", "refreshToken"));
    }

    @Test
    void rateLimit_defaultsToJwtIdentityForExistingProtectedEndpoints() throws NoSuchMethodException {
        assertEquals(Boolean.FALSE, RateLimit.class.getDeclaredMethod("useClientIp").getDefaultValue());
    }

    private static void assertSharedLimit(Class<?> controller, List<String> methodNames) {
        for (String methodName : methodNames) {
            Method method = Arrays.stream(controller.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Missing controller method: " + methodName));

            RateLimit rateLimit = method.getAnnotation(RateLimit.class);
            assertNotNull(rateLimit, () -> methodName + " must be rate limited");
            assertEquals(PUBLIC_AUTH_RATE_LIMIT_REQUESTS, rateLimit.requests(), methodName);
            assertEquals(PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, rateLimit.duration(), methodName);
            assertEquals(true, rateLimit.useClientIp(), methodName);
        }
    }
}
