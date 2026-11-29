package com.erp.business.procurement.config;

import com.erp.platform.security.filter.PlatformJwtAuthenticationFilter;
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
 * Security configuration for the Procurement Service.
 *
 * <p>The service never issues tokens; it only validates the access token minted
 * by the Identity Service using the shared
 * {@link com.erp.platform.security.filter.PlatformJwtAuthenticationFilter} from
 * {@code libraries:common-security}. That filter also publishes the authenticated
 * tenant/user and the selected company/fiscal year on
 * {@link com.erp.platform.common.context.RequestContext}, which is what
 * {@code BusinessContextAccessor} reads to scope every requisition query.
 *
 * <p>CORS is disabled here on purpose: the API Gateway on port 8080 is the single
 * CORS authority, and allowing downstream services to emit CORS headers produced
 * duplicate {@code Access-Control-Allow-Origin} values during preflight.
 *
 * @since 1.0.0
 */
@Configuration("procurementSecurityConfig")
@EnableWebSecurity
@RequiredArgsConstructor
@org.springframework.core.annotation.Order(40)
public class SecurityConfig {

    private final PlatformJwtAuthenticationFilter platformJwtAuthenticationFilter;

    @Bean("procurementSecurityFilterChain")
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/v1/procurement/**")
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(antMatcher(HttpMethod.OPTIONS, "/**")).permitAll()
                        .requestMatchers(antMatcher("/actuator/health"), antMatcher("/actuator/health/**"), antMatcher("/actuator/info")).permitAll()
                        .requestMatchers(antMatcher("/swagger-ui/**"), antMatcher("/swagger-ui.html"), antMatcher("/v3/api-docs"), antMatcher("/v3/api-docs/**"), antMatcher("/swagger-resources/**"), antMatcher("/webjars/**")).permitAll()
                        .requestMatchers(antMatcher("/api/v1/procurement/**")).authenticated()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(platformJwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
