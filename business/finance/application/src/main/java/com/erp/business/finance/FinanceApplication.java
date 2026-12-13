package com.erp.business.finance;

import com.erp.platform.data.audit.AuditingConfig;
import com.erp.platform.security.aspect.PermissionAspect;
import com.erp.platform.security.context.DefaultSecurityContext;
import com.erp.platform.security.web.SecurityExceptionHandler;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main application class for the Finance Service.
 *
 * <p>Handles general ledger, chart of accounts, journal vouchers, bank reconciliation,
 * financial statements (P&L, Balance Sheet, Cash Flow, Trial Balance), and year-end closing
 * for the multi-tenant ERP platform under Nepalese Accounting Standards (NAS/NFRS).
 */
@SpringBootApplication
@EnableScheduling
@ComponentScan(basePackages = {
        "com.erp.business.finance",
        "com.erp.platform.shared",
        "com.erp.platform.business",
        "com.erp.platform.identity.infrastructure.security",
        "com.erp.platform.identity.application"
})
@EntityScan(basePackages = {
        "com.erp.business.finance.domain",
        "com.erp.platform.identity.domain"
})
@EnableJpaRepositories(basePackages = {
        "com.erp.business.finance",
        "com.erp.platform.identity.infrastructure.persistence"
})
@Import({
        AuditingConfig.class,
        PermissionAspect.class,
        DefaultSecurityContext.class,
        SecurityExceptionHandler.class,
        com.erp.platform.common.openapi.OpenApiConfig.class
})
public class FinanceApplication {

    public static void main(String[] args) {
        SpringApplication.run(FinanceApplication.class, args);
    }
}

