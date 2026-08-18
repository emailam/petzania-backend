package com.example.fauna._common.aop;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.model.exception.RateLimitExceeded;
import com.example.fauna._common.service.impl.RateLimitService;
import com.example.fauna._common.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {
    private final RateLimitService rateLimitService;
    private final JwtUtil jwtUtil;
    @Around("@annotation(rateLimit)")
    public Object checkRateLimit(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {

        // Get current HTTP request
        HttpServletRequest request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();

        String rateLimitIdentity;
        if (rateLimit.useClientIp()) {
            rateLimitIdentity = "ip:" + request.getRemoteAddr();
        } else {
            rateLimitIdentity = jwtUtil.getUserIdentifierFromRequest(request);
        }
        String methodName = joinPoint.getSignature().toShortString();

        // Check rate limit
        boolean allowed = rateLimitService.isAllowed(rateLimitIdentity, methodName, rateLimit.requests(), rateLimit.duration());

        if (!allowed) {
            throw new RateLimitExceeded("Rate limit exceeded: " + rateLimit.requests() + " requests per " + rateLimit.duration() + " seconds");
        }

        return joinPoint.proceed();
    }
}
