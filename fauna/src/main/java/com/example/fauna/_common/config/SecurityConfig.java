package com.example.fauna._common.config;

import com.example.fauna._common.filter.JWTFilter;
import com.example.fauna._common.filter.RequestIdFilter;
import com.example.fauna.app.filter.MaintenanceFilter;
import lombok.AllArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@AllArgsConstructor
public class SecurityConfig {

    private final UserDetailsService userDetailsService;
    private final RequestIdFilter requestIdFilter;
    private final JWTFilter jwtFilter;
    private final MaintenanceFilter maintenanceFilter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable);
        http.cors(Customizer.withDefaults());

        http.authorizeHttpRequests(request ->
                request.requestMatchers(HttpMethod.GET, "/api/config/**").permitAll()
                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**")
                        .permitAll()
                        .requestMatchers("/api/user/auth/signup",
                                "/api/user/auth/username-exists",
                                "/api/user/auth/send-reset-password-otp",
                                "/api/user/auth/verify-reset-otp",
                                "/api/user/auth/login",
                                "/api/user/auth/refresh-token",
                                "/api/user/auth/verify",
                                "/api/user/auth/resend-otp",
                                "/api/user/auth/reset-password",
                                "/api/admin/login",
                                "/api/admin/refresh-token",
                                "/api/admin")
                        .permitAll()
                        .requestMatchers("/api/admin/create", "/api/admin/delete/**").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/config/**").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/demo/seed").hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/payment/create").hasRole("USER")
                        .requestMatchers("/api/payment/refund").hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/user/auth/block",
                                "/api/user/auth/unblock").hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/user/auth/delete").hasAnyRole("ADMIN", "USER", "SUPER_ADMIN")
                        .requestMatchers("/api/partner/**", "/api/activities/**").hasRole("USER")
                        .requestMatchers("/api/payment/**").authenticated()
                        .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                        .requestMatchers("/api/user/auth/**").hasAnyRole("USER", "ADMIN", "SUPER_ADMIN")
                        .anyRequest().authenticated());

        // JWT only — no httpBasic (avoids an extra password auth surface alongside Bearer tokens).
        // Without httpBasic, Spring defaults anonymous denials to 403; keep 401 for missing/invalid JWT.
        http.exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));

        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        http.addFilterBefore(requestIdFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterAfter(jwtFilter, RequestIdFilter.class);
        http.addFilterAfter(maintenanceFilter, JWTFilter.class);
        return http.build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(new BCryptPasswordEncoder(12));
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of("https://localhost:5173"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
