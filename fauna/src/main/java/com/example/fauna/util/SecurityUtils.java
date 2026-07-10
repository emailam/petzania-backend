package com.example.fauna.util;

import com.example.fauna.exception.user.AuthenticatedUserNotFound;
import com.example.fauna.model.entity.principal.AdminPrincipal;
import com.example.fauna.model.entity.principal.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public class SecurityUtils {

    public static UserPrincipal getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal)) {
            throw new AuthenticatedUserNotFound("No authenticated user found");
        }
        return (UserPrincipal) authentication.getPrincipal();
    }

    public static boolean isAdminActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof AdminPrincipal;
    }
}

