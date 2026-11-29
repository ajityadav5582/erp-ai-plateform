package com.erp.platform.business.finance;

/**
 * Interface for triggering Chart of Accounts provisioning for a newly created company.
 * Can be fulfilled in-process or via HTTP across microservices.
 */
public interface FinanceCoaProvisioner {
    void seedChartOfAccounts(Long tenantId, Long companyId);
}

