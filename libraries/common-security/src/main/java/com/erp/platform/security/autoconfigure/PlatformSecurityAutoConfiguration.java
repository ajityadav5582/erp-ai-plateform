package com.erp.platform.security.autoconfigure;

import com.erp.platform.security.context.DefaultSecurityContext;
import com.erp.platform.security.context.SecurityContext;
import com.erp.platform.security.filter.PlatformJwtAuthenticationFilter;
import com.erp.platform.security.token.PlatformJwtProperties;
import com.erp.platform.security.token.PlatformTokenValidator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Auto-configuration that gives every service depending on {@code common-security}
 * a working authenticated request context.
 *
 * <p>Importing this module is enough to get:
 * <ul>
 *   <li>access-token validation and Spring Security context population,</li>
 *   <li>tenant/user context on {@link com.erp.platform.common.context.RequestContext},</li>
 *   <li>company / fiscal-year selection from request headers.</li>
 * </ul>
 *
 * <p>Services still declare their own {@code SecurityFilterChain} to decide which
 * paths require authentication; this configuration only supplies the filter and the
 * context beans.
 *
 * <p>Set {@code erp.security.jwt.enabled=false} to opt out (for example in the
 * Identity Service, which issues tokens and installs its own filter).
 *
 * @since 1.0.0
 */
@AutoConfiguration
@EnableConfigurationProperties(PlatformJwtProperties.class)
@ConditionalOnProperty(prefix = "erp.security.jwt", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlatformSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public PlatformTokenValidator platformTokenValidator(PlatformJwtProperties properties) {
        return new PlatformTokenValidator(properties.getSecret(), properties.getIssuer());
    }

    @Bean
    @ConditionalOnMissingBean
    public PlatformJwtAuthenticationFilter platformJwtAuthenticationFilter(PlatformTokenValidator validator) {
        return new PlatformJwtAuthenticationFilter(validator);
    }

    /**
     * Registers the filter at highest precedence so it runs before authorization.
     */
    @Bean
    public FilterRegistrationBean<PlatformJwtAuthenticationFilter> platformJwtFilterRegistration(
            PlatformJwtAuthenticationFilter filter) {
        FilterRegistrationBean<PlatformJwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/*");
        registration.setOrder(1);
        return registration;
    }

    @Bean
    @ConditionalOnMissingBean(SecurityContext.class)
    public SecurityContext platformSecurityContext() {
        return new DefaultSecurityContext();
    }

    @Bean
    @ConditionalOnMissingBean(CorsConfigurationSource.class)
    @ConditionalOnClass(CorsConfigurationSource.class)
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of(
                "http://localhost:3000",
                "http://127.0.0.1:3000",
                "http://localhost:8080",
                "http://127.0.0.1:8080",
                "https://*.erpai.internal"
        ));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of(
                "Authorization",
                "Location",
                "X-Tenant-ID",
                "X-Correlation-Id",
                "X-Request-Id",
                "X-Company-Id",
                "X-Fiscal-Year-Id",
                "X-Branch-Id"
        ));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
