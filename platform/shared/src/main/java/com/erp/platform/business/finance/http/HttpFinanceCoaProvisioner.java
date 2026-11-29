package com.erp.platform.business.finance.http;

import com.erp.platform.business.finance.FinanceCoaProvisioner;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

/**
 * Secondary adapter that triggers Finance Chart of Accounts initialization over HTTP.
 */
public class HttpFinanceCoaProvisioner implements FinanceCoaProvisioner {

    private static final Logger log = LoggerFactory.getLogger(HttpFinanceCoaProvisioner.class);
    private static final String SEED_COA_PATH = "/api/v1/finance/chart-of-accounts/seed-nepal-coa";

    private final RestClient restClient;

    public HttpFinanceCoaProvisioner(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public void seedChartOfAccounts(Long tenantId, Long companyId) {
        try {
            restClient.post()
                    .uri(SEED_COA_PATH)
                    .headers(headers -> {
                        forwardRequestContext(headers);
                        if (tenantId != null) {
                            headers.set("X-Tenant-Id", String.valueOf(tenantId));
                        }
                        if (companyId != null) {
                            headers.set("X-Company-Id", String.valueOf(companyId));
                        }
                    })
                    .retrieve()
                    .toBodilessEntity();
            log.info("Successfully triggered Chart of Accounts auto-seed for company {} over HTTP", companyId);
        } catch (Exception ex) {
            log.warn("Failed to trigger Chart of Accounts auto-seed over HTTP for company {}: {}", companyId, ex.getMessage());
        }
    }

    private void forwardRequestContext(HttpHeaders headers) {
        Map<String, String> captured = com.erp.platform.business.inventory.InventoryRequestContext.get();
        if (captured != null && !captured.isEmpty()) {
            captured.forEach(headers::set);
            return;
        }
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return;
        }
        HttpServletRequest request = attrs.getRequest();
        String auth = request.getHeader("Authorization");
        if (auth != null && !auth.isBlank()) {
            headers.set("Authorization", auth);
        }
    }
}

