package com.erp.business.sales.customer;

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
    CustomerStatementResponse getCustomerStatement(
            Long tenantId, Long companyId, Long customerId, LocalDate fromDate, LocalDate toDate);
}

