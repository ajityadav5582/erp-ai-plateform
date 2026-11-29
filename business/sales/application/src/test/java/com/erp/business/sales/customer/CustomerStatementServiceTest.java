package com.erp.business.sales.customer;

import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.domain.CustomerType;
import com.erp.business.sales.customer.dto.CustomerStatementResponse;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.PaymentMethod;
import com.erp.business.sales.receipt.domain.ReceiptStatus;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.domain.SalesReturn;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.platform.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerStatementServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 1L;
    private static final Long CUSTOMER_ID = 101L;

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private SalesInvoiceRepository invoiceRepository;
    @Mock
    private CustomerReceiptRepository receiptRepository;
    @Mock
    private SalesReturnRepository returnRepository;

    @InjectMocks
    private CustomerStatementServiceImpl statementService;

    private Customer testCustomer;

    @BeforeEach
    void setUp() {
        testCustomer = Customer.builder()
                .code("CUST-001")
                .name("Himalayan Trade Hub")
                .panNumber("301234567")
                .currency("NPR")
                .type(CustomerType.WHOLESALE)
                .build();
    }

    @Test
    @DisplayName("Statement should accurately calculate running balance with invoices, receipts, and returns")
    void getCustomerStatement_calculatesRunningBalance() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));

        SalesInvoice inv1 = SalesInvoice.builder()
                .invoiceNumber("TI-2026-001")
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .invoiceDate(LocalDate.of(2026, 1, 10))
                .subtotalAmount(new BigDecimal("10000.00"))
                .taxableAmount(new BigDecimal("10000.00"))
                .vatAmount(new BigDecimal("1300.00"))
                .totalAmount(new BigDecimal("11300.00"))
                .paidAmount(BigDecimal.ZERO)
                .status(SalesInvoiceStatus.ISSUED)
                .build();

        CustomerReceipt rec1 = CustomerReceipt.builder()
                .receiptNumber("CR-2026-001")
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .receiptDate(LocalDate.of(2026, 1, 15))
                .amount(new BigDecimal("5000.00"))
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .status(ReceiptStatus.POSTED)
                .build();

        SalesReturn ret1 = SalesReturn.builder()
                .creditNoteNumber("CN-2026-001")
                .customerId(CUSTOMER_ID)
                .customerCode("CUST-001")
                .customerName("Himalayan Trade Hub")
                .invoiceId(1L)
                .invoiceNumber("TI-2026-001")
                .warehouseId(1L)
                .returnDate(LocalDate.of(2026, 1, 20))
                .returnDateNp("2082-10-06")
                .subtotalAmount(new BigDecimal("1000.00"))
                .vatAmount(new BigDecimal("130.00"))
                .totalAmount(new BigDecimal("1130.00"))
                .status(ReturnStatus.POSTED)
                .build();

        when(invoiceRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(List.of(inv1));
        when(receiptRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(List.of(rec1));
        when(returnRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(List.of(ret1));

        CustomerStatementResponse response = statementService.getCustomerStatement(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, null);

        assertThat(response).isNotNull();
        assertThat(response.customerId()).isEqualTo(CUSTOMER_ID);
        assertThat(response.customerName()).isEqualTo("Himalayan Trade Hub");
        assertThat(response.totalInvoiced()).isEqualByComparingTo("11300.00");
        assertThat(response.totalReceived()).isEqualByComparingTo("5000.00");
        assertThat(response.totalReturns()).isEqualByComparingTo("1130.00");
        // Closing balance: 11300 - 5000 - 1130 = 5170
        assertThat(response.closingBalance()).isEqualByComparingTo("5170.00");
        assertThat(response.lines()).hasSize(3);

        // Line 1: Invoice
        assertThat(response.lines().get(0).documentType()).isEqualTo("INVOICE");
        assertThat(response.lines().get(0).debitAmount()).isEqualByComparingTo("11300.00");
        assertThat(response.lines().get(0).runningBalance()).isEqualByComparingTo("11300.00");

        // Line 2: Receipt
        assertThat(response.lines().get(1).documentType()).isEqualTo("RECEIPT");
        assertThat(response.lines().get(1).creditAmount()).isEqualByComparingTo("5000.00");
        assertThat(response.lines().get(1).runningBalance()).isEqualByComparingTo("6300.00");

        // Line 3: Credit Note
        assertThat(response.lines().get(2).documentType()).isEqualTo("CREDIT_NOTE");
        assertThat(response.lines().get(2).creditAmount()).isEqualByComparingTo("1130.00");
        assertThat(response.lines().get(2).runningBalance()).isEqualByComparingTo("5170.00");
    }

    @Test
    @DisplayName("Statement should accumulate prior transactions into opening balance when fromDate is given")
    void getCustomerStatement_withDateRange_calculatesOpeningBalance() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));

        SalesInvoice priorInvoice = SalesInvoice.builder()
                .invoiceNumber("TI-2025-099")
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .invoiceDate(LocalDate.of(2025, 12, 20))
                .totalAmount(new BigDecimal("4000.00"))
                .status(SalesInvoiceStatus.ISSUED)
                .build();

        SalesInvoice periodInvoice = SalesInvoice.builder()
                .invoiceNumber("TI-2026-001")
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .invoiceDate(LocalDate.of(2026, 1, 10))
                .totalAmount(new BigDecimal("2000.00"))
                .status(SalesInvoiceStatus.ISSUED)
                .build();

        when(invoiceRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(List.of(priorInvoice, periodInvoice));
        when(receiptRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Collections.emptyList());
        when(returnRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Collections.emptyList());

        CustomerStatementResponse response = statementService.getCustomerStatement(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

        assertThat(response.openingBalance()).isEqualByComparingTo("4000.00");
        assertThat(response.totalInvoiced()).isEqualByComparingTo("2000.00");
        assertThat(response.closingBalance()).isEqualByComparingTo("6000.00");
        assertThat(response.lines()).hasSize(1);
        assertThat(response.lines().get(0).runningBalance()).isEqualByComparingTo("6000.00");
    }

    @Test
    @DisplayName("Should throw ResourceNotFoundException when customer does not exist")
    void getCustomerStatement_customerNotFound() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> statementService.getCustomerStatement(TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Customer not found");
    }
}
