package com.erp.business.sales.customer;

import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort.PosCheckoutTenderSnapshot;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort.PosUninvoicedCustomerTransactionSnapshot;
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
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.dto.BranchResponse;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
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
    @Mock
    private PosSalesIntegrationPort posSalesIntegrationPort;
    @Mock
    private BranchScopeGuard branchScopeGuard;
    @Mock
    private BranchService branchService;

    @InjectMocks
    private CustomerStatementServiceImpl statementService;

    private Customer testCustomer;

    @BeforeEach
    void setUp() {
        lenient().when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false))
                .thenReturn(null);
        statementService.setBranchScopeGuard(branchScopeGuard);
        statementService.setPosSalesIntegrationPort(posSalesIntegrationPort);
        testCustomer = Customer.builder()
                .code("CUST-001")
                .name("Himalayan Trade Hub")
                .panNumber("301234567")
                .currency("NPR")
                .type(CustomerType.WHOLESALE)
                .build();
        testCustomer.setId(CUSTOMER_ID);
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
    @DisplayName("Statement includes the settled POS tender and leaves its open credit balance")
    void getCustomerStatement_posInvoiceReflectsImmediateSettlement() {
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));
        SalesInvoice posInvoice = SalesInvoice.builder()
                .invoiceNumber("POS-INV-001")
                .posTransactionId(550L)
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .invoiceDate(LocalDate.of(2026, 2, 1))
                .totalAmount(new BigDecimal("100.00"))
                .paidAmount(new BigDecimal("35.00"))
                .balanceAmount(new BigDecimal("65.00"))
                .status(SalesInvoiceStatus.PARTIALLY_PAID)
                .build();
        when(invoiceRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(List.of(posInvoice));
        when(posSalesIntegrationPort.loadCheckoutTenders(TENANT_ID, COMPANY_ID, Set.of(550L)))
                .thenReturn(Map.of(550L, new PosCheckoutTenderSnapshot(
                        550L, "POS-550", "SPLIT", new BigDecimal("100.00"),
                        new BigDecimal("35.00"), BigDecimal.ZERO)));
        when(receiptRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Collections.emptyList());
        when(returnRepository.findByTenantIdAndCompanyIdAndCustomerId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Collections.emptyList());

        CustomerStatementResponse response = statementService.getCustomerStatement(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, null);

        assertThat(response.totalInvoiced()).isEqualByComparingTo("100.00");
        assertThat(response.totalReceived()).isEqualByComparingTo("35.00");
        assertThat(response.closingBalance()).isEqualByComparingTo("65.00");
        assertThat(response.lines()).hasSize(2);
        assertThat(response.lines().get(1).documentType()).isEqualTo("POS_PAYMENT");
        assertThat(response.lines().get(1).creditAmount()).isEqualByComparingTo("35.00");
    }

    @Test
    @DisplayName("Credit POS invoices settled later via CustomerReceipt do not double-count POS Settlement credits")
    void getCustomerStatement_creditPosInvoicesPaidByReceipts_noDoubleCounting() {
        Long hoBranchId = 10L;
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false))
                .thenReturn(hoBranchId);
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));

        // POS-2: NPR 200.00 CASH at checkout
        SalesInvoice pos2Inv = SalesInvoice.builder()
                .invoiceNumber("SL000002-HO-083/84")
                .posTransactionId(2L)
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .branchId(hoBranchId)
                .invoiceDate(LocalDate.of(2026, 7, 20))
                .totalAmount(new BigDecimal("200.00"))
                .paidAmount(new BigDecimal("200.00"))
                .balanceAmount(BigDecimal.ZERO)
                .status(SalesInvoiceStatus.PAID)
                .build();
        pos2Inv.setId(201L);

        // POS-3: NPR 400.00 CREDIT, later paid in full via CustomerReceipt
        SalesInvoice pos3Inv = SalesInvoice.builder()
                .invoiceNumber("SL000003-HO-083/84")
                .posTransactionId(3L)
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .branchId(hoBranchId)
                .invoiceDate(LocalDate.of(2026, 7, 21))
                .totalAmount(new BigDecimal("400.00"))
                .paidAmount(new BigDecimal("400.00"))
                .balanceAmount(BigDecimal.ZERO)
                .status(SalesInvoiceStatus.PAID)
                .build();
        pos3Inv.setId(202L);

        // POS-4: NPR 600.00 CREDIT, later paid in full via CustomerReceipt
        SalesInvoice pos4Inv = SalesInvoice.builder()
                .invoiceNumber("SL000004-HO-083/84")
                .posTransactionId(4L)
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .branchId(hoBranchId)
                .invoiceDate(LocalDate.of(2026, 7, 22))
                .totalAmount(new BigDecimal("600.00"))
                .paidAmount(new BigDecimal("600.00"))
                .balanceAmount(BigDecimal.ZERO)
                .status(SalesInvoiceStatus.PAID)
                .build();
        pos4Inv.setId(203L);

        CustomerReceipt rct1 = CustomerReceipt.builder()
                .receiptNumber("RCT-000001")
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .branchId(hoBranchId)
                .receiptDate(LocalDate.of(2026, 7, 25))
                .amount(new BigDecimal("500.00"))
                .paymentMethod(PaymentMethod.CASH)
                .status(ReceiptStatus.POSTED)
                .build();
        rct1.setId(301L);

        CustomerReceipt rct2 = CustomerReceipt.builder()
                .receiptNumber("RCT-000002")
                .customerId(CUSTOMER_ID)
                .customerName("Himalayan Trade Hub")
                .branchId(hoBranchId)
                .receiptDate(LocalDate.of(2026, 7, 26))
                .amount(new BigDecimal("500.00"))
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .status(ReceiptStatus.POSTED)
                .build();
        rct2.setId(302L);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(List.of(pos2Inv, pos3Inv, pos4Inv));
        when(receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(List.of(rct1, rct2));
        when(returnRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(Collections.emptyList());

        when(posSalesIntegrationPort.loadCheckoutTenders(TENANT_ID, COMPANY_ID, Set.of(2L, 3L, 4L)))
                .thenReturn(Map.of(
                        2L, new PosCheckoutTenderSnapshot(2L, "POS-2", "CASH", new BigDecimal("200.00"), BigDecimal.ZERO, BigDecimal.ZERO),
                        3L, new PosCheckoutTenderSnapshot(3L, "POS-3", "CREDIT", new BigDecimal("400.00"), BigDecimal.ZERO, BigDecimal.ZERO),
                        4L, new PosCheckoutTenderSnapshot(4L, "POS-4", "CREDIT", new BigDecimal("600.00"), BigDecimal.ZERO, BigDecimal.ZERO)
                ));

        CustomerStatementResponse response = statementService.getCustomerStatement(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, null, null, false);

        assertThat(response.totalInvoiced()).isEqualByComparingTo("1200.00");
        assertThat(response.totalReceived()).isEqualByComparingTo("1200.00");
        assertThat(response.closingBalance()).isEqualByComparingTo("0.00");

        // Only 1 POS_PAYMENT row (for POS-2 CASH 200.00); ZERO POS_PAYMENT rows for POS-3 / POS-4 CREDIT
        long posSettlementCount = response.lines().stream()
                .filter(l -> "POS_PAYMENT".equals(l.documentType()))
                .count();
        assertThat(posSettlementCount).isEqualTo(1);
        assertThat(response.lines()).hasSize(6); // 3 INVOICE + 1 POS_PAYMENT + 2 RECEIPT
        assertThat(response.lines())
                .filteredOn(l -> "POS_PAYMENT".equals(l.documentType()))
                .singleElement()
                .satisfies(line -> {
                    assertThat(line.documentNumber()).isEqualTo("POS-2");
                    assertThat(line.creditAmount()).isEqualByComparingTo("200.00");
                });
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

    @Test
    @DisplayName("Anti-join fallback includes un-invoiced CREDIT/SPLIT POS orders, excludes CASH, and never double-counts materialized invoices")
    void getCustomerOverviewAndStatement_uninvoicedCreditPosFallback_noDoubleCounting() {
        Long hoBranchId = 10L;
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false))
                .thenReturn(hoBranchId);
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));

        // Materialized SalesInvoice linked to POS tx #1 (already invoiced -> must not be double-counted)
        SalesInvoice inv1 = SalesInvoice.builder()
                .invoiceNumber("SL000001")
                .posTransactionId(1L)
                .customerId(CUSTOMER_ID)
                .customerName("Customer1")
                .branchId(hoBranchId)
                .invoiceDate(LocalDate.of(2026, 12, 10))
                .totalAmount(new BigDecimal("1000.00"))
                .paidAmount(BigDecimal.ZERO)
                .balanceAmount(new BigDecimal("1000.00"))
                .status(SalesInvoiceStatus.ISSUED)
                .build();
        inv1.setId(501L);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(List.of(inv1));
        when(receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(Collections.emptyList());
        when(returnRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(Collections.emptyList());
        when(posSalesIntegrationPort.loadCheckoutTenders(TENANT_ID, COMPANY_ID, Set.of(1L)))
                .thenReturn(Map.of(1L, new PosCheckoutTenderSnapshot(
                        1L, "POS000001-HO-083/84", "CREDIT", new BigDecimal("1000.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO)));

        // Un-invoiced COMPLETED POS transactions returned by anti-join:
        // - POS000003: CREDIT 12656.00 (included)
        // - POS000006: SPLIT 2734.60 with 734.60 cash + 2000.00 credit (included: debit 2734.60, credit 734.60)
        // - POS000007: CASH 500.00 (excluded from AR fallback because credit portion is 0)
        when(posSalesIntegrationPort.loadUninvoicedCustomerTransactions(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId, Set.of(1L)))
                .thenReturn(List.of(
                        new PosUninvoicedCustomerTransactionSnapshot(
                                3L, "POS000003-HO-083/84", hoBranchId,
                                LocalDate.of(2026, 12, 15), "CREDIT",
                                new BigDecimal("12656.00"), BigDecimal.ZERO, BigDecimal.ZERO, null),
                        new PosUninvoicedCustomerTransactionSnapshot(
                                6L, "POS000006-HO-083/84", hoBranchId,
                                LocalDate.of(2026, 12, 16), "SPLIT",
                                new BigDecimal("2734.60"), new BigDecimal("734.60"), BigDecimal.ZERO, null),
                        new PosUninvoicedCustomerTransactionSnapshot(
                                7L, "POS000007-HO-083/84", hoBranchId,
                                LocalDate.of(2026, 12, 17), "CASH",
                                new BigDecimal("500.00"), BigDecimal.ZERO, BigDecimal.ZERO, null)
                ));

        var overview = statementService.getCustomerOverview(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, false, null, null);
        // Total Invoiced = 1000.00 + 12656.00 + 2734.60 = 16390.60
        // Total Received = 734.60
        // Open Balance = 1000.00 + 12656.00 + 2000.00 = 15656.00
        assertThat(overview.totalInvoiced()).isEqualByComparingTo("16390.60");
        assertThat(overview.totalReceived()).isEqualByComparingTo("734.60");
        assertThat(overview.openBalance()).isEqualByComparingTo("15656.00");

        CustomerStatementResponse stmt = statementService.getCustomerStatement(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, null, null, false);
        assertThat(stmt.totalInvoiced()).isEqualByComparingTo("16390.60");
        assertThat(stmt.totalReceived()).isEqualByComparingTo("734.60");
        assertThat(stmt.closingBalance()).isEqualByComparingTo("15656.00");
        assertThat(stmt.lines()).extracting("documentType")
                .containsExactly("INVOICE", "POS_CREDIT", "POS_CREDIT", "POS_PAYMENT");
        assertThat(stmt.lines()).extracting("documentNumber")
                .containsExactly("SL000001", "POS000003-HO-083/84", "POS000006-HO-083/84", "POS000006-HO-083/84");
    }

    @Test
    @DisplayName("Head Office overview and statement include issued B2B invoice even when branchId is null")
    void getCustomerOverviewAndStatement_headOfficeIncludesNullBranchB2bInvoice() {
        Long hoBranchId = 10L;
        statementService.setBranchService(branchService);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false))
                .thenReturn(hoBranchId);
        when(branchService.getBranchById(TENANT_ID, COMPANY_ID, hoBranchId))
                .thenReturn(new BranchResponse(
                        hoBranchId, TENANT_ID, COMPANY_ID, "HO", "Head Office",
                        null, null, true, null, null, null, null, null,
                        null, null, null, null, null));
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, CUSTOMER_ID))
                .thenReturn(Optional.of(testCustomer));

        SalesInvoice b2bInv = SalesInvoice.builder()
                .invoiceNumber("SL000001-HO-083/84")
                .customerId(CUSTOMER_ID)
                .customerName("Sagarmatha Mart Pvt. Ltd.")
                .branchId(null)
                .invoiceDate(LocalDate.of(2027, 1, 1))
                .taxableAmount(new BigDecimal("750.00"))
                .exemptAmount(new BigDecimal("2400.00"))
                .vatAmount(new BigDecimal("97.50"))
                .totalAmount(new BigDecimal("3247.50"))
                .paidAmount(BigDecimal.ZERO)
                .balanceAmount(new BigDecimal("3247.50"))
                .status(SalesInvoiceStatus.ISSUED)
                .build();
        b2bInv.setId(901L);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(List.of(b2bInv));
        when(receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(Collections.emptyList());
        when(returnRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, hoBranchId))
                .thenReturn(Collections.emptyList());

        var overview = statementService.getCustomerOverview(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, false, null, null);
        assertThat(overview.totalInvoiced()).isEqualByComparingTo("3247.50");
        assertThat(overview.openBalance()).isEqualByComparingTo("3247.50");

        CustomerStatementResponse stmt = statementService.getCustomerStatement(
                TENANT_ID, COMPANY_ID, CUSTOMER_ID, null, null, null, false);
        assertThat(stmt.totalInvoiced()).isEqualByComparingTo("3247.50");
        assertThat(stmt.closingBalance()).isEqualByComparingTo("3247.50");
        assertThat(stmt.lines()).hasSize(1);
        assertThat(stmt.lines().get(0).documentNumber()).isEqualTo("SL000001-HO-083/84");
    }
}
