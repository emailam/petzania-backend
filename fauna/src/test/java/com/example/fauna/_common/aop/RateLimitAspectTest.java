package com.example.fauna._common.aop;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.model.exception.RateLimitExceeded;
import com.example.fauna._common.service.impl.RateLimitService;
import com.example.fauna._common.util.JwtUtil;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitAspectTest {

    @Mock
    private RateLimitService rateLimitService;
    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private ProceedingJoinPoint joinPoint;
    @Mock
    private Signature signature;
    @Mock
    private RateLimit rateLimit;

    private RateLimitAspect aspect;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        aspect = new RateLimitAspect(rateLimitService, jwtUtil);
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.toShortString()).thenReturn("UserController.login(..)");
        when(rateLimit.requests()).thenReturn(120);
        when(rateLimit.duration()).thenReturn(300);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void publicRequest_usesDirectClientIp() throws Throwable {
        request.setRemoteAddr("203.0.113.10");
        when(rateLimit.useClientIp()).thenReturn(true);
        when(rateLimitService.isAllowed("ip:203.0.113.10", "UserController.login(..)", 120, 300))
                .thenReturn(true);
        when(joinPoint.proceed()).thenReturn("response");

        Object result = aspect.checkRateLimit(joinPoint, rateLimit);

        assertEquals("response", result);
        verify(rateLimitService).isAllowed("ip:203.0.113.10", "UserController.login(..)", 120, 300);
        verify(jwtUtil, never()).getUserIdentifierFromRequest(request);
    }

    @Test
    void publicRequest_doesNotTrustForwardedForHeader() throws Throwable {
        request.setRemoteAddr("203.0.113.10");
        request.addHeader("X-Forwarded-For", "198.51.100.99");
        when(rateLimit.useClientIp()).thenReturn(true);
        when(rateLimitService.isAllowed("ip:203.0.113.10", "UserController.login(..)", 120, 300))
                .thenReturn(true);

        aspect.checkRateLimit(joinPoint, rateLimit);

        verify(rateLimitService).isAllowed("ip:203.0.113.10", "UserController.login(..)", 120, 300);
    }

    @Test
    void authenticatedRequest_preservesJwtIdentity() throws Throwable {
        request.setRemoteAddr("203.0.113.10");
        when(jwtUtil.getUserIdentifierFromRequest(request)).thenReturn("user@example.com");
        when(rateLimitService.isAllowed("user@example.com", "UserController.login(..)", 120, 300))
                .thenReturn(true);

        aspect.checkRateLimit(joinPoint, rateLimit);

        verify(rateLimitService).isAllowed("user@example.com", "UserController.login(..)", 120, 300);
    }

    @Test
    void publicEndpoint_withAuthorizationHeader_stillUsesClientIpWithoutParsingJwt() throws Throwable {
        request.setRemoteAddr("203.0.113.10");
        request.addHeader("Authorization", "Bearer token-that-must-not-change-the-bucket");
        when(rateLimit.useClientIp()).thenReturn(true);
        when(rateLimitService.isAllowed("ip:203.0.113.10", "UserController.login(..)", 120, 300))
                .thenReturn(true);

        aspect.checkRateLimit(joinPoint, rateLimit);

        verify(rateLimitService).isAllowed("ip:203.0.113.10", "UserController.login(..)", 120, 300);
        verify(jwtUtil, never()).getUserIdentifierFromRequest(request);
    }

    @Test
    void exceededLimit_rejectsBeforeControllerMethod() throws Throwable {
        request.setRemoteAddr("203.0.113.10");
        when(rateLimit.useClientIp()).thenReturn(true);
        when(rateLimitService.isAllowed("ip:203.0.113.10", "UserController.login(..)", 120, 300))
                .thenReturn(false);

        assertThrows(RateLimitExceeded.class, () -> aspect.checkRateLimit(joinPoint, rateLimit));
        verify(joinPoint, never()).proceed();
    }
}
