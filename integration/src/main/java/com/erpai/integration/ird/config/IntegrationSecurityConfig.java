package com.erpai.integration.ird.config;

import com.erp.platform.security.filter.PlatformJwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import static org.springframework.security.web.util.matcher.AntPathRequestMatcher.antMatcher;

/**
 * Security configuration for the IRD / CBMS integration endpoints.
 *
 * <p>Validates the Identity-issued access token with the shared
 * {@link PlatformJwtAuthenticationFilter} so integration monitor and company
 * configuration routes require authentication just like every business module.
 */
@Configuration("integrationSecurityConfig")
@EnableWebSecurity
@RequiredArgsConstructor
@Order(55)
public class IntegrationSecurityConfig {

    private final PlatformJwtAuthenticationFilter platformJwtAuthenticationFilter;

    @Bean("integrationSecurityFilterChain")
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/v1/integration/**", "/api/v1/ird/**")
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(antMatcher(HttpMethod.OPTIONS, "/**")).permitAll()
                        .requestMatchers(antMatcher("/actuator/health"), antMatcher("/actuator/health/**"), antMatcher("/actuator/info")).permitAll()
                        .requestMatchers(antMatcher("/swagger-ui/**"), antMatcher("/swagger-ui.html"), antMatcher("/v3/api-docs"), antMatcher("/v3/api-docs/**"), antMatcher("/swagger-resources/**"), antMatcher("/webjars/**")).permitAll()
                        .requestMatchers(antMatcher("/api/v1/integration/payments/webhooks/**")).permitAll()
                        .requestMatchers(antMatcher("/api/v1/integration/payments/**")).authenticated()
                        .requestMatchers(antMatcher("/api/v1/integration/**"), antMatcher("/api/v1/ird/**")).authenticated()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(platformJwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
