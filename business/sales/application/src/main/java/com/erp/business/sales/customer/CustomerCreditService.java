package com.erp.business.sales.customer;

import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.interfaces.customer.CustomerCreditCheckPort;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.platform.security.context.SecurityContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Validates and monitors customer credit limits against live receivables.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerCreditService implements CustomerCreditCheckPort {

    public static final String PERM_OVERRIDE = "SALES_OVERRIDE_CREDIT_LIMIT";
    public static final String PERM_ORDER_OVERRIDE = "SALES_ORDER_OVERRIDE_CREDIT_LIMIT";

    private final CustomerRepository customerRepository;
    private final SalesInvoiceRepository invoiceRepository;
    private final CustomerReceiptRepository receiptRepository;
    private final SecurityContext securityContext;

    /**
     * Validates that adding new exposure (from an order, invoice, or POS credit)
     * does not exceed the customer's credit limit unless an override is authorized.
     */
    @Transactional(readOnly = true)
    public void validateCreditLimit(Long tenantId, Long companyId, Long customerId,
                                    BigDecimal newAmount, String documentRef) {
        if (customerId == null || newAmount == null || newAmount.signum() <= 0) {
            return;
        }

        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, customerId)
                .orElse(null);
        if (customer == null || customer.getCreditLimit() == null || customer.getCreditLimit().signum() <= 0) {
            // No credit limit set, customer has unlimited credit
            return;
        }

        BigDecimal creditLimit = customer.getCreditLimit().setScale(2, RoundingMode.HALF_UP);
        BigDecimal openInvoices = invoiceRepository.sumOpenBalanceByCustomer(tenantId, companyId, customerId);
        if (openInvoices == null) openInvoices = BigDecimal.ZERO;
        BigDecimal unallocatedAdvances = receiptRepository.sumUnallocatedAdvancesByCustomer(tenantId, companyId, customerId);
        if (unallocatedAdvances == null) unallocatedAdvances = BigDecimal.ZERO;

        BigDecimal netOutstanding = openInvoices.subtract(unallocatedAdvances);
        if (netOutstanding.signum() < 0) {
            netOutstanding = BigDecimal.ZERO;
        }
        netOutstanding = netOutstanding.setScale(2, RoundingMode.HALF_UP);

        BigDecimal projectedExposure = netOutstanding.add(newAmount).setScale(2, RoundingMode.HALF_UP);

        if (projectedExposure.compareTo(creditLimit) > 0) {
            boolean hasOverride = securityContext != null &&
                    (securityContext.hasPermission(PERM_OVERRIDE) || securityContext.hasPermission(PERM_ORDER_OVERRIDE));

            if (!hasOverride) {
                throw new IllegalStateException(String.format(
                        "Credit limit exceeded for customer '%s (%s)'. "
                                + "Credit Limit: NPR %s, Current Net Outstanding: NPR %s, New Amount: NPR %s, "
                                + "Total Exposure: NPR %s (Exceeds by NPR %s). "
                                + "Requires manager approval with SALES_OVERRIDE_CREDIT_LIMIT permission for %s.",
                        customer.getName(), customer.getCode(),
                        creditLimit.toPlainString(), netOutstanding.toPlainString(),
                        newAmount.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                        projectedExposure.toPlainString(),
                        projectedExposure.subtract(creditLimit).toPlainString(),
                        documentRef
                ));
            }

            log.warn("Credit limit overridden for customer {} ({}) on {} by user {}. Limit: NPR {}, Exposure: NPR {}",
                    customer.getName(), customer.getCode(), documentRef,
                    securityContext.getCurrentUser() != null ? securityContext.getCurrentUser().getUserId() : "unknown",
                    creditLimit, projectedExposure);
        }
    }

    /**
     * Retrieves the current credit status for a customer.
     */
    @Transactional(readOnly = true)
    public CustomerCreditStatus getCustomerCreditStatus(Long tenantId, Long companyId, Long customerId) {
        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found: " + customerId));

        BigDecimal creditLimit = customer.getCreditLimit() != null ? customer.getCreditLimit().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal openInvoices = invoiceRepository.sumOpenBalanceByCustomer(tenantId, companyId, customerId);
        if (openInvoices == null) openInvoices = BigDecimal.ZERO;
        BigDecimal unallocatedAdvances = receiptRepository.sumUnallocatedAdvancesByCustomer(tenantId, companyId, customerId);
        if (unallocatedAdvances == null) unallocatedAdvances = BigDecimal.ZERO;
        BigDecimal netOutstanding = openInvoices.subtract(unallocatedAdvances);
        if (netOutstanding.signum() < 0) {
            netOutstanding = BigDecimal.ZERO;
        }
        netOutstanding = netOutstanding.setScale(2, RoundingMode.HALF_UP);

        BigDecimal availableCredit = creditLimit.signum() > 0 ? creditLimit.subtract(netOutstanding).max(BigDecimal.ZERO) : BigDecimal.ZERO;

        return new CustomerCreditStatus(
                customerId, customer.getCode(), customer.getName(),
                creditLimit, netOutstanding, availableCredit,
                creditLimit.signum() > 0 && netOutstanding.compareTo(creditLimit) >= 0
        );
    }

    public record CustomerCreditStatus(
            Long customerId,
            String customerCode,
            String customerName,
            BigDecimal creditLimit,
            BigDecimal currentOutstanding,
            BigDecimal availableCredit,
            boolean isLimitExceeded
    ) {}
}

