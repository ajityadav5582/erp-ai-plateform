package com.erp.platform.monolith;

import com.erp.platform.data.audit.AuditingConfig;
import com.erp.platform.security.aspect.PermissionAspect;
import com.erp.platform.security.context.DefaultSecurityContext;
import com.erp.platform.security.web.SecurityExceptionHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

/**
 * Unified Modular Monolith Entry Point for ERP AI Platform.
 *
 * <p>Consolidates all business and platform modules (Identity, Inventory, Procurement,
 * Sales, POS, Finance, Reports) into a single high-performance Spring Boot runtime.
 * Preserves strict hexagonal subproject boundaries while enabling native in-memory
 * event delivery, transaction isolation, and dramatic reduction in memory footprint.
 */
@SpringBootApplication(
        exclude = {
                org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration.class
        },
        scanBasePackages = {
                "com.erp.platform",
                "com.erp.business",
                "com.erpai.integration"
        }
)
@EntityScan(basePackages = {
        "com.erp.platform",
        "com.erp.business",
        "com.erpai.integration"
})
@EnableJpaRepositories(basePackages = {
        "com.erp.platform",
        "com.erp.business",
        "com.erpai.integration"
})
@EnableAsync
@EnableScheduling
@Import({
        AuditingConfig.class,
        PermissionAspect.class,
        DefaultSecurityContext.class,
        SecurityExceptionHandler.class,
        com.erp.platform.security.autoconfigure.PlatformSecurityAutoConfiguration.class,
        com.erp.platform.common.openapi.OpenApiConfig.class
})
public class ErpMonolithApplication {

    public static void main(String[] args) {
        SpringApplication.run(ErpMonolithApplication.class, args);
    }

    @Configuration
    public static class MonolithCorsConfig implements WebMvcConfigurer {
        @Value("${CORS_ALLOWED_ORIGINS:http://localhost:3000,http://127.0.0.1:3000,http://localhost:8080,http://127.0.0.1:8080,https://*.erpai.internal}")
        private String allowedOrigins;

        private List<String> resolvedAllowedOrigins() {
            return Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isEmpty())
                    .toList();
        }

        @Override
        public void addCorsMappings(CorsRegistry registry) {
            registry.addMapping("/**")
                    .allowedOriginPatterns(resolvedAllowedOrigins().toArray(String[]::new))
                    .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD")
                    .allowedHeaders("*")
                    .exposedHeaders(
                            "Authorization",
                            "Location",
                            "X-Tenant-ID",
                            "X-Correlation-Id",
                            "X-Request-Id",
                            "X-Company-Id",
                            "X-Branch-Id",
                            "X-Fiscal-Year-Id"
                    )
                    .allowCredentials(true)
                    .maxAge(3600);
        }

        @Bean
        public CorsConfigurationSource corsConfigurationSource() {
            CorsConfiguration configuration = new CorsConfiguration();
            configuration.setAllowedOriginPatterns(resolvedAllowedOrigins());
            configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"));
            configuration.setAllowedHeaders(List.of("*"));
            configuration.setExposedHeaders(List.of(
                    "Authorization",
                    "Location",
                    "X-Tenant-ID",
                    "X-Correlation-Id",
                    "X-Request-Id",
                    "X-Company-Id",
                    "X-Branch-Id",
                    "X-Fiscal-Year-Id"
            ));
            configuration.setAllowCredentials(true);
            configuration.setMaxAge(3600L);

            UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
            source.registerCorsConfiguration("/**", configuration);
            return source;
        }
    }
}

