package com.example.fauna.app.filter;

import com.example.fauna.app.service.contract.IAppConfigService;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class MaintenanceFilter extends OncePerRequestFilter {

    private final IAppConfigService appConfigService;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (!appConfigService.isMaintenanceEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        if (isAllowlisted(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AdminPrincipal) {
            filterChain.doFilter(request, response);
            return;
        }

        writeMaintenanceResponse(response);
    }

    private boolean isAllowlisted(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getRequestURI();

        return ("GET".equals(method) && path.startsWith("/api/config/"))
                || ("POST".equals(method) && "/api/admin/login".equals(path))
                || ("POST".equals(method) && "/api/admin/refresh-token".equals(path));
    }

    private void writeMaintenanceResponse(HttpServletResponse response) throws IOException {
        Map<String, Object> body = new HashMap<>();
        body.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        body.put("error", HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
        body.put("message", appConfigService.getMaintenanceMessage());

        response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
