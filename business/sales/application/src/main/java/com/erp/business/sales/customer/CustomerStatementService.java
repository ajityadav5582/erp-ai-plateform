package com.erp.business.sales.customer;

import com.erp.business.sales.customer.dto.CustomerOverviewResponse;
import com.erp.business.sales.customer.dto.CustomerStatementResponse;

import java.time.LocalDate;

public interface CustomerStatementService {

    /**
     * Generates a complete chronological running Statement of Account for a customer.
     *
     * @param tenantId   Tenant scope
     * @param companyId  Company scope
     * @param customerId Customer ID
     * @param fromDate   Optional start date (transactions before this form opening balance)
     * @param toDate     Optional end date
     * @return CustomerStatementResponse
     */
    default CustomerStatementResponse getCustomerStatement(
            Long tenantId, Long companyId, Long customerId, LocalDate fromDate, LocalDate toDate) {
        return getCustomerStatement(tenantId, companyId, customerId, fromDate, toDate, null, false);
    }

    /**
     * Generates a branch-scoped (or company-wide consolidated when permitted)
     * chronological running Statement of Account for a customer.
     */
    CustomerStatementResponse getCustomerStatement(
            Long tenantId,
            Long companyId,
            Long customerId,
            LocalDate fromDate,
            LocalDate toDate,
            Long branchId,
            boolean includeAllBranches);

    /**
     * Returns Customer 360° profile metadata and live branch-scoped KPIs.
     */
    CustomerOverviewResponse getCustomerOverview(
            Long tenantId,
            Long companyId,
            Long customerId,
            Long branchId,
            boolean includeAllBranches,
            LocalDate fromDate,
            LocalDate toDate);
}

