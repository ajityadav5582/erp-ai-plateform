package com.erp.business.sales.customer;

import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.platform.security.authentication.AuthenticatedUser;
import com.erp.platform.security.context.SecurityContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerCreditServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 1L;
    private static final Long CUSTOMER_ID = 42L;

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private SalesInvoiceRepository invoiceRepository;
    @Mock
    private CustomerReceiptRepository receiptRepository;
    @Mock
    private SecurityContext securityContext;

    @InjectMocks
    private CustomerCreditService creditService;

    private Customer testCustomer;

    @BeforeEach
    void setUp() {
        testCustomer = Customer.builder()
                .code("CUST-001")
                .name("Kathmandu Traders")
                .creditLimit(new BigDecimal("100000.00"))
                .build();
    }

    @Test
    @DisplayName("Allows order when projected exposure is within credit limit")
    void testCreditLimit_WithinLimit_Success() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));
        when(invoiceRepository.sumOpenBalanceByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(new BigDecimal("40000.00"));
        when(receiptRepository.sumUnallocatedAdvancesByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(new BigDecimal("10000.00")); // Net outstanding = 30,000

        // New amount = 50,000 -> Total = 80,000 <= 100,000 limit
        creditService.validateCreditLimit(TENANT_ID, COMPANY_ID, CUSTOMER_ID, new BigDecimal("50000.00"), "SO-001");

        verify(securityContext, never()).hasPermission(anyString());
    }

    @Test
    @DisplayName("Blocks order when projected exposure exceeds credit limit and user has no override permission")
    void testCreditLimit_Exceeded_ThrowsException() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));
        when(invoiceRepository.sumOpenBalanceByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(new BigDecimal("80000.00"));
        when(receiptRepository.sumUnallocatedAdvancesByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(BigDecimal.ZERO); // Net outstanding = 80,000

        when(securityContext.hasPermission(CustomerCreditService.PERM_OVERRIDE)).thenReturn(false);
        when(securityContext.hasPermission(CustomerCreditService.PERM_ORDER_OVERRIDE)).thenReturn(false);

        // New amount = 30,000 -> Total = 110,000 > 100,000 limit
        assertThatThrownBy(() -> creditService.validateCreditLimit(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, new BigDecimal("30000.00"), "SO-002"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Credit limit exceeded for customer 'Kathmandu Traders (CUST-001)'")
                .hasMessageContaining("Requires manager approval with SALES_OVERRIDE_CREDIT_LIMIT");
    }

    @Test
    @DisplayName("Allows order when projected exposure exceeds credit limit but user has override permission")
    void testCreditLimit_Exceeded_WithOverride_Success() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));
        when(invoiceRepository.sumOpenBalanceByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(new BigDecimal("80000.00"));
        when(receiptRepository.sumUnallocatedAdvancesByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(BigDecimal.ZERO);

        when(securityContext.hasPermission(CustomerCreditService.PERM_OVERRIDE)).thenReturn(true);
        AuthenticatedUser mockUser = mock(AuthenticatedUser.class);
        when(mockUser.getUserId()).thenReturn("manager-ajit");
        when(securityContext.getCurrentUser()).thenReturn(mockUser);

        // Should not throw
        creditService.validateCreditLimit(TENANT_ID, COMPANY_ID, CUSTOMER_ID, new BigDecimal("50000.00"), "SO-003");
    }

    @Test
    @DisplayName("Reports customer credit status accurately")
    void testGetCustomerCreditStatus() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));
        when(invoiceRepository.sumOpenBalanceByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(new BigDecimal("60000.00"));
        when(receiptRepository.sumUnallocatedAdvancesByCustomer(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(new BigDecimal("10000.00"));

        var status = creditService.getCustomerCreditStatus(TENANT_ID, COMPANY_ID, CUSTOMER_ID);

        assertThat(status.customerId()).isEqualTo(CUSTOMER_ID);
        assertThat(status.customerName()).isEqualTo("Kathmandu Traders");
        assertThat(status.creditLimit()).isEqualByComparingTo("100000.00");
        assertThat(status.currentOutstanding()).isEqualByComparingTo("50000.00");
        assertThat(status.availableCredit()).isEqualByComparingTo("50000.00");
        assertThat(status.isLimitExceeded()).isFalse();
    }
}

