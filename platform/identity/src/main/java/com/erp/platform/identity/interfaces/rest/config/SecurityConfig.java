package com.erp.platform.identity.interfaces.rest.config;

import com.erp.platform.identity.interfaces.rest.filter.JwtAuthenticationFilter;
import com.erp.platform.identity.interfaces.rest.filter.RateLimitFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import static org.springframework.security.web.util.matcher.AntPathRequestMatcher.antMatcher;

/**
 * Security configuration for the Identity Service.
 *
 * <p>Configures JWT-based authentication with stateless sessions.
 * Public endpoints are accessible without authentication.
 *
 * @since 1.0.0
 */
@Configuration("identitySecurityConfig")
@EnableWebSecurity
@RequiredArgsConstructor
@org.springframework.core.annotation.Order(10)
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;

    @Bean("identitySecurityFilterChain")
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher(
                        "/api/v1/identity/**",
                        "/api/v1/auth/**",
                        "/api/v1/onboarding/**",
                        "/actuator/**",
                        "/swagger-ui/**",
                        "/v3/api-docs/**",
                        "/swagger-resources/**",
                        "/webjars/**"
                )
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(antMatcher(HttpMethod.OPTIONS, "/**")).permitAll()
                        // Public authentication endpoints (service-namespaced: /api/v1/identity/auth/*)
                        .requestMatchers(
                                antMatcher("/api/v1/identity/auth/login"),
                                antMatcher("/api/v1/identity/auth/register"),
                                antMatcher("/api/v1/identity/auth/refresh"),
                                antMatcher("/api/v1/identity/auth/logout"),
                                antMatcher("/api/v1/identity/auth/forgot-password"),
                                antMatcher("/api/v1/identity/auth/reset-password")
                        ).permitAll()
                        // Public onboarding endpoint (new tenant creation)
                        .requestMatchers(antMatcher("/api/v1/identity/onboarding")).permitAll()
                        // Actuator endpoints
                        .requestMatchers(antMatcher("/actuator/**")).permitAll()
                        // Swagger UI & OpenAPI documentation
                        .requestMatchers(
                                antMatcher("/swagger-ui/**"),
                                antMatcher("/swagger-ui.html"),
                                antMatcher("/v3/api-docs"),
                                antMatcher("/v3/api-docs/**"),
                                antMatcher("/swagger-resources/**"),
                                antMatcher("/webjars/**")
                        ).permitAll()
                        // All other endpoints require authentication
                        .anyRequest().authenticated()
                )
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}

