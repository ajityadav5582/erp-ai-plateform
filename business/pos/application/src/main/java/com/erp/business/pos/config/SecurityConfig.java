package com.erp.business.pos.config;

import com.erp.business.pos.audit.FiscalAuditLogRepository;
import com.erp.business.pos.audit.inspector.AuditorSecurityConfig;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import static org.springframework.security.web.util.matcher.AntPathRequestMatcher.antMatcher;

/**
 * Security configuration for the POS Service.
 *
 * <p>Validates the access token minted by the Identity Service with the shared
 * {@link PlatformJwtAuthenticationFilter}; it never issues tokens. CORS is left
 * to the API Gateway, the single CORS authority.
 *
 * <p>IRD Tax Auditors ({@code ROLE_TAX_AUDITOR}) are granted strictly read-only
 * access: every non-GET request is rejected. Each auditor GET is logged to
 * {@code fiscal_audit_logs}.
 */
@Configuration("posSecurityConfig")
@EnableWebSecurity
@RequiredArgsConstructor
@Order(30)
public class SecurityConfig {

    private final PlatformJwtAuthenticationFilter platformJwtAuthenticationFilter;
    private final FiscalAuditLogRepository auditLogRepository;

    @Bean("posSecurityFilterChain")
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/api/v1/pos/**", "/ws/pos/**", "/ws/pos")
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(antMatcher(HttpMethod.OPTIONS, "/**")).permitAll()
                .requestMatchers(antMatcher("/actuator/health"), antMatcher("/actuator/health/**"), antMatcher("/actuator/info")).permitAll()
                .requestMatchers(antMatcher("/swagger-ui/**"), antMatcher("/swagger-ui.html"), antMatcher("/v3/api-docs"), antMatcher("/v3/api-docs/**"), antMatcher("/swagger-resources/**"), antMatcher("/webjars/**")).permitAll()
                .requestMatchers(antMatcher("/ws/pos/**"), antMatcher("/ws/pos")).permitAll()
                // IRD Tax Auditor read-only gate: auditors may only issue GET.
                .requestMatchers(req -> isAuditor() && !HttpMethod.GET.matches(req.getMethod()))
                    .denyAll()
                .requestMatchers(antMatcher("/api/v1/pos/**")).authenticated()
                .anyRequest().authenticated()
            )
            .addFilterBefore(platformJwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(new AuditorSecurityConfig.AuditorSessionAuditFilter(auditLogRepository),
                    PlatformJwtAuthenticationFilter.class);

        return http.build();
    }

    private boolean isAuditor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> AuditorSecurityConfig.ROLE_TAX_AUDITOR.equals(a.getAuthority()));
    }
}
