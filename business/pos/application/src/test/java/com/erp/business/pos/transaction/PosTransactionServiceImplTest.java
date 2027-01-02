package com.erp.business.pos.transaction;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.pos.domain.PosPaymentMethod;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosVatType;
import com.erp.business.pos.integration.PosSalesIntegrationJobRepository;
import com.erp.business.pos.poscompanyconfig.PosCompanyConfigService;
import com.erp.business.pos.pricing.PosPricingService;
import com.erp.business.pos.pricing.PricedLine;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.restaurant.PosTableService;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.business.pos.shared.numbering.PosDocumentNumberService;
import com.erp.business.pos.transaction.dto.CheckoutLineRequest;
import com.erp.business.pos.transaction.dto.CheckoutRequest;
import com.erp.business.pos.transaction.dto.PosTransactionResponse;
import com.erp.business.pos.transaction.infrastructure.persistence.PosCheckoutIdempotencyRepository;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.business.pos.transaction.mapper.PosTransactionMapper;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.TaxScheme;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PosTransactionServiceImplTest {

    @Mock private PosTransactionRepository transactionRepository;
    @Mock private PosCheckoutIdempotencyRepository idempotencyRepository;
    @Mock private PosSalesIntegrationJobRepository integrationJobRepository;
    @Mock private PosSessionRepository sessionRepository;
    @Mock private PosRegisterRepository registerRepository;
    @Mock private PosPricingService pricingService;
    @Mock private ItemService itemService;
    @Mock private PosCompanyConfigService posCompanyConfigService;
    @Mock private StockMovementService stockMovementService;
    @Mock private PosTransactionMapper transactionMapper;
    @Mock private PosDocumentNumberService documentNumberService;
    @Mock private CompanyRepository companyRepository;
    @Mock private PosTableService posTableService;
    @Mock private BusinessContextAccessor context;
    @Mock private ApplicationEventPublisher eventPublisher;

    private PosTransactionServiceImpl service;

    private final Long tenantId = 2L;
    private final Long companyId = 1L;
    private final Long sessionId = 4L;
    private final Long registerId = 1L;
    private final Long fiscalYearId = 3L;
    private String expectedFyCode;

    @BeforeEach
    void setUp() {
        NepaliDate bs = NepaliDateConverter.fromAd(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu")));
        int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
        expectedFyCode = "0" + String.valueOf(startYear).substring(2) + "/" + String.format("%02d", (startYear + 1) % 100);
        service = new PosTransactionServiceImpl(
                transactionRepository, idempotencyRepository, integrationJobRepository,
                sessionRepository, registerRepository, pricingService, itemService,
                posCompanyConfigService, stockMovementService, transactionMapper,
                documentNumberService, companyRepository, posTableService,
                context, eventPublisher
        );

        when(context.getUserId()).thenReturn("user-1");
        when(context.getCurrentUserFullName()).thenReturn("Test Cashier");

        PosSession session = PosSession.open("SES-FY3-000001", registerId, "REG-01", "Counter 1",
                "user-1", "Test Cashier", new BigDecimal("1000.00"), fiscalYearId, null);
        ReflectionTestUtils.setField(session, "id", sessionId);
        when(sessionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, sessionId))
                .thenReturn(Optional.of(session));

        PosRegister register = PosRegister.create("REG-01", "Counter 1", 10L, "WH-1", "Main Warehouse", 1L, "Main Branch", null);
        ReflectionTestUtils.setField(register, "id", registerId);
        when(registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, registerId))
                .thenReturn(Optional.of(register));

        Company company = mock(Company.class);
        when(company.getTaxScheme()).thenReturn(TaxScheme.VAT_REGISTERED);
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
        when(posCompanyConfigService.isPaymentMethodEnabled(anyLong(), anyLong(), anyString())).thenReturn(true);

        when(transactionRepository.save(any(PosTransaction.class))).thenAnswer(inv -> {
            PosTransaction tx = inv.getArgument(0);
            if (tx.getId() == null) {
                ReflectionTestUtils.setField(tx, "id", 101L);
            }
            return tx;
        });

        when(transactionMapper.toResponse(any(PosTransaction.class))).thenAnswer(inv -> {
            return mock(PosTransactionResponse.class);
        });
    }

    @Test
    @DisplayName("Takeaway checkout allocates unique number prefixed by periodKey and closes takeaway kitchen order")
    void checkoutTakeawaySuccess() {
        ItemService.ItemResponse samosa = mock(ItemService.ItemResponse.class);
        when(samosa.getId()).thenReturn(6L);
        when(samosa.getName()).thenReturn("Samosa");
        when(samosa.getIsSellable()).thenReturn(true);
        when(samosa.getIsStockable()).thenReturn(false);
        when(samosa.getItemType()).thenReturn("FINISHED_GOODS");
        when(itemService.findById(6L)).thenReturn(Optional.of(samosa));

        PricedLine priced = new PricedLine(6L, "ITM-5194", "Samosa", "PCS",
                new BigDecimal("1.000000"), new BigDecimal("120.0000"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13.00"), new BigDecimal("120.0000"), new BigDecimal("15.6000"));
        when(pricingService.priceLine(eq(samosa), any(), any(), eq(true))).thenReturn(priced);

        when(documentNumberService.nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
                .thenReturn("POS000001-HO-" + expectedFyCode);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000001-HO-" + expectedFyCode))
                .thenReturn(false);

        CheckoutRequest request = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(6L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("200.00"), null, null,
                null, null, null, null, null, null,
                null, null, "TAKEAWAY", "TK-004", null, null, null, null
        );

        PosTransactionResponse response = service.checkout(tenantId, companyId, null, request);

        assertNotNull(response);
        verify(documentNumberService).nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6);
        verify(posTableService).closeTakeawayOrderOnCheckout(tenantId, companyId, "TK-004", 101L);
        verify(stockMovementService, never()).postIssue(any());
    }

    @Test
    @DisplayName("allocateNumber advances if candidate transaction number already exists in DB")
    void allocateNumberAdvancesOnExistingCollision() {
        ItemService.ItemResponse pakoda = mock(ItemService.ItemResponse.class);
        when(pakoda.getId()).thenReturn(7L);
        when(pakoda.getName()).thenReturn("Pakoda");
        when(pakoda.getIsSellable()).thenReturn(true);
        when(pakoda.getIsStockable()).thenReturn(false);
        when(pakoda.getItemType()).thenReturn("GOODS");
        when(pakoda.getIsPurchasable()).thenReturn(false);
        when(itemService.findById(7L)).thenReturn(Optional.of(pakoda));

        PricedLine priced = new PricedLine(7L, "ITM-6316", "Pakoda", "PLT",
                new BigDecimal("1.000000"), new BigDecimal("150.0000"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13.00"), new BigDecimal("150.0000"), new BigDecimal("19.5000"));
        when(pricingService.priceLine(eq(pakoda), any(), any(), eq(true))).thenReturn(priced);

        when(documentNumberService.nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
                .thenReturn("POS000001-HO-" + expectedFyCode, "POS000002-HO-" + expectedFyCode);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000001-HO-" + expectedFyCode))
                .thenReturn(true);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000002-HO-" + expectedFyCode))
                .thenReturn(false);

        CheckoutRequest request = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(7L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("200.00"), null, null,
                null, null, null, null, null, null,
                null, null, "TAKEAWAY", "TK-004", null, null, null, null
        );

        PosTransactionResponse response = service.checkout(tenantId, companyId, null, request);

        assertNotNull(response);
        verify(documentNumberService, times(2)).nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6);
        verify(posTableService).closeTakeawayOrderOnCheckout(tenantId, companyId, "TK-004", 101L);
    }

    @Test
    @DisplayName("getReceipt records authenticated numeric userId on reprint")
    void getReceiptRecordsAuthenticatedUserId() {
        PosTransaction tx = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "42", "Test Cashier",
                java.time.LocalDate.now(), "2083-09-12",
                fiscalYearId, 1L,
                null, "WALK-IN", "Walk-in Customer", null,
                "NPR", null);
        tx.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(tx, "id", 201L);
        ReflectionTestUtils.setField(tx, "status", com.erp.business.pos.domain.PosTransactionStatus.COMPLETED);
        ReflectionTestUtils.setField(tx, "printCount", 1);

        when(context.getUserId()).thenReturn("42");
        when(transactionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 201L))
                .thenReturn(Optional.of(tx));

        service.getReceipt(tenantId, companyId, 201L);

        assertEquals(2, tx.getPrintCount());
        assertEquals(42L, tx.getLastPrintedBy());
        verify(transactionRepository).save(tx);
    }

    @Test
    @DisplayName("getReceipt leaves lastPrintedBy null when no numeric authenticated user is present")
    void getReceiptLeavesPrintedByNullWhenUnauthenticated() {
        PosTransaction tx = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "system", "System",
                java.time.LocalDate.now(), "2083-09-12",
                fiscalYearId, 1L,
                null, "WALK-IN", "Walk-in Customer", null,
                "NPR", null);
        tx.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(tx, "id", 202L);
        ReflectionTestUtils.setField(tx, "status", com.erp.business.pos.domain.PosTransactionStatus.COMPLETED);
        ReflectionTestUtils.setField(tx, "printCount", 1);

        when(context.getUserId()).thenReturn(null);
        when(transactionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 202L))
                .thenReturn(Optional.of(tx));

        service.getReceipt(tenantId, companyId, 202L, "A4");
        assertEquals("A4", tx.getPrintPaperSize());

        service.getReceipt(tenantId, companyId, 202L, "A5");
        assertEquals("A4", tx.getPrintPaperSize());
        assertEquals(3, tx.getPrintCount());
        assertNull(tx.getLastPrintedBy());
        verify(transactionRepository, times(2)).save(tx);
    }

    @Test
    @DisplayName("ABBREVIATED_TAX_INVOICE succeeds at exactly 10,000.00 NPR without excise duty")
    void abbreviatedTaxInvoiceAt10000WithoutExciseSucceeds() {
        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(8L);
        when(item.getName()).thenReturn("Standard Item");
        when(item.getIsSellable()).thenReturn(true);
        when(item.getIsStockable()).thenReturn(false);
        when(item.getItemType()).thenReturn("GOODS");
        when(item.getExciseType()).thenReturn("NONE");
        when(itemService.findById(8L)).thenReturn(Optional.of(item));

        PricedLine priced = new PricedLine(8L, "ITM-8", "Standard Item", "PCS",
                new BigDecimal("1.000000"), new BigDecimal("10000.0000"), BigDecimal.ZERO,
                PosVatType.EXEMPT, BigDecimal.ZERO, new BigDecimal("10000.0000"), BigDecimal.ZERO);
        when(pricingService.priceLine(eq(item), any(), any(), eq(true))).thenReturn(priced);

        when(documentNumberService.nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
                .thenReturn("POS000003-HO-" + expectedFyCode);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000003-HO-" + expectedFyCode))
                .thenReturn(false);

        CheckoutRequest request = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(8L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("10000.00"), null, null,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "TAKEAWAY", null, null, null, null, BigDecimal.ZERO,
                com.erp.business.pos.domain.PosInvoiceType.ABBREVIATED_TAX_INVOICE
        );

        service.checkout(tenantId, companyId, null, request);

        org.mockito.ArgumentCaptor<PosTransaction> savedCaptor = org.mockito.ArgumentCaptor.forClass(PosTransaction.class);
        verify(transactionRepository, atLeastOnce()).save(savedCaptor.capture());
        assertEquals(com.erp.business.pos.domain.PosInvoiceType.ABBREVIATED_TAX_INVOICE,
                savedCaptor.getValue().getInvoiceType());
    }

    @Test
    @DisplayName("ABBREVIATED_TAX_INVOICE is rejected when grand total exceeds 10,000.00 NPR")
    void abbreviatedTaxInvoiceExceeding10000IsRejected() {
        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(9L);
        when(item.getName()).thenReturn("Expensive Item");
        when(item.getIsSellable()).thenReturn(true);
        when(item.getIsStockable()).thenReturn(false);
        when(item.getItemType()).thenReturn("GOODS");
        when(item.getExciseType()).thenReturn("NONE");
        when(itemService.findById(9L)).thenReturn(Optional.of(item));

        PricedLine priced = new PricedLine(9L, "ITM-9", "Expensive Item", "PCS",
                new BigDecimal("1.000000"), new BigDecimal("10001.0000"), BigDecimal.ZERO,
                PosVatType.EXEMPT, BigDecimal.ZERO, new BigDecimal("10001.0000"), BigDecimal.ZERO);
        when(pricingService.priceLine(eq(item), any(), any(), eq(true))).thenReturn(priced);

        CheckoutRequest request = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(9L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("10001.00"), null, null,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "TAKEAWAY", null, null, null, null, BigDecimal.ZERO,
                com.erp.business.pos.domain.PosInvoiceType.ABBREVIATED_TAX_INVOICE
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.checkout(tenantId, companyId, null, request));
        assertTrue(ex.getMessage().contains("10,000 NPR"));
        assertTrue(ex.getMessage().contains("TAX_INVOICE"));
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("ABBREVIATED_TAX_INVOICE is rejected when any item has excise duty")
    void abbreviatedTaxInvoiceWithExciseItemIsRejected() {
        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(10L);
        when(item.getName()).thenReturn("Excise Beverage");
        when(item.getIsSellable()).thenReturn(true);
        when(item.getIsStockable()).thenReturn(false);
        when(item.getItemType()).thenReturn("GOODS");
        when(item.getExciseType()).thenReturn("PERCENTAGE");
        when(item.getExciseRate()).thenReturn(new BigDecimal("10.00"));
        when(itemService.findById(10L)).thenReturn(Optional.of(item));

        PricedLine priced = new PricedLine(10L, "ITM-10", "Excise Beverage", "BTL",
                new BigDecimal("1.000000"), new BigDecimal("500.0000"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13.00"), new BigDecimal("500.0000"), new BigDecimal("65.0000"));
        when(pricingService.priceLine(eq(item), any(), any(), eq(true))).thenReturn(priced);

        CheckoutRequest request = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(10L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("600.00"), null, null,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "TAKEAWAY", null, null, null, null, BigDecimal.ZERO,
                com.erp.business.pos.domain.PosInvoiceType.ABBREVIATED_TAX_INVOICE
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.checkout(tenantId, companyId, null, request));
        assertTrue(ex.getMessage().contains("excise duty"));
        assertTrue(ex.getMessage().contains("TAX_INVOICE"));
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("PosSalesIntegrationAdapter propagates invoiceType from PosTransaction")
    void posSalesIntegrationAdapterPropagatesInvoiceType() {
        com.erp.business.pos.domain.PosSalesIntegrationJob job = com.erp.business.pos.domain.PosSalesIntegrationJob.builder()
                .posTransactionId(301L)
                .status("PENDING")
                .build();
        job.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(job, "id", 55L);

        PosTransaction tx = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "42", "Cashier",
                java.time.LocalDate.now(), "2083-09-12",
                fiscalYearId, 1L,
                null, "WALK-IN", "Walk-in Customer", null,
                "NPR", null);
        tx.assignScope(tenantId, companyId);
        tx.assignInvoiceType(com.erp.business.pos.domain.PosInvoiceType.ABBREVIATED_TAX_INVOICE);
        ReflectionTestUtils.setField(tx, "id", 301L);

        when(integrationJobRepository.findById(55L)).thenReturn(Optional.of(job));
        when(transactionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 301L))
                .thenReturn(Optional.of(tx));

        com.erp.business.pos.interfaces.adapter.PosSalesIntegrationAdapter adapter =
                new com.erp.business.pos.interfaces.adapter.PosSalesIntegrationAdapter(
                        integrationJobRepository, transactionRepository);

        var loaded = adapter.loadJobForProcessing(55L).orElseThrow();
        assertEquals("ABBREVIATED_TAX_INVOICE", loaded.invoiceType());
    }

    @Test
    @DisplayName("Restaurant cash checkout (2100 + 210 SC + 300.30 VAT = 2610.30) settles cleanly at rounded 2610.00")
    void restaurantCashRounding_2610_30_settlesAtRounded_2610_00() {
        ItemService.ItemResponse thali = mock(ItemService.ItemResponse.class);
        when(thali.getId()).thenReturn(21L);
        when(thali.getName()).thenReturn("Thali Set");
        when(thali.getIsSellable()).thenReturn(true);
        when(thali.getIsStockable()).thenReturn(false);
        when(thali.getItemType()).thenReturn("FINISHED_GOODS");
        when(itemService.findById(21L)).thenReturn(Optional.of(thali));

        PricedLine priced = new PricedLine(21L, "ITM-21", "Thali Set", "PLT",
                new BigDecimal("3.000000"), new BigDecimal("700.0000"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13.00"), new BigDecimal("2100.0000"), new BigDecimal("273.0000"));
        when(pricingService.priceLine(eq(thali), any(), any(), eq(true))).thenReturn(priced);

        when(posCompanyConfigService.get(tenantId, companyId)).thenReturn(
                new com.erp.business.pos.poscompanyconfig.dto.PosCompanyConfigResponse(
                        1L, tenantId, companyId, "CASH,CARD,DIGITAL_WALLET", true,
                        new BigDecimal("10.00"), "NONE", registerId, 10L, null, null));
        when(documentNumberService.nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
                .thenReturn("POS000010-HO-" + expectedFyCode);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000010-HO-" + expectedFyCode))
                .thenReturn(false);

        CheckoutRequest request = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(21L, new BigDecimal("3.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("2610.00"), null, null,
                BigDecimal.ZERO, null, new BigDecimal("210.00"), null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, new BigDecimal("-0.30")
        );

        service.checkout(tenantId, companyId, null, request);

        org.mockito.ArgumentCaptor<PosTransaction> savedCaptor = org.mockito.ArgumentCaptor.forClass(PosTransaction.class);
        verify(transactionRepository, atLeastOnce()).save(savedCaptor.capture());
        PosTransaction completed = savedCaptor.getValue();
        assertEquals(com.erp.business.pos.domain.PosTransactionStatus.COMPLETED, completed.getStatus());
        assertEquals(new BigDecimal("2610.3000"), completed.getTotalAmount());
        assertEquals(new BigDecimal("-0.3000"), completed.getRoundingAmount());
        assertEquals(new BigDecimal("2610.0000"), completed.getPayableAmount());
        assertEquals(new BigDecimal("2610.0000"), completed.getAmountTendered());
        assertEquals(new BigDecimal("0.0000"), completed.getChangeAmount());

        org.mockito.ArgumentCaptor<com.erp.platform.shared.event.PosSaleCompletedEvent> eventCaptor =
                org.mockito.ArgumentCaptor.forClass(com.erp.platform.shared.event.PosSaleCompletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(new BigDecimal("2610.0000"), eventCaptor.getValue().totalAmount());
        assertEquals(new BigDecimal("-0.3000"), eventCaptor.getValue().roundingAmount());
    }

    @Test
    @DisplayName("Underpaid rounded cash bill (2600.00 tendered on 2610.00 rounded due) is blocked")
    void restaurantCashRounding_underpaid_throwsException() {
        ItemService.ItemResponse thali = mock(ItemService.ItemResponse.class);
        when(thali.getId()).thenReturn(22L);
        when(thali.getName()).thenReturn("Thali Set");
        when(thali.getIsSellable()).thenReturn(true);
        when(thali.getIsStockable()).thenReturn(false);
        when(thali.getItemType()).thenReturn("FINISHED_GOODS");
        when(itemService.findById(22L)).thenReturn(Optional.of(thali));

        PricedLine priced = new PricedLine(22L, "ITM-22", "Thali Set", "PLT",
                new BigDecimal("3.000000"), new BigDecimal("700.0000"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13.00"), new BigDecimal("2100.0000"), new BigDecimal("273.0000"));
        when(pricingService.priceLine(eq(thali), any(), any(), eq(true))).thenReturn(priced);

        when(posCompanyConfigService.get(tenantId, companyId)).thenReturn(
                new com.erp.business.pos.poscompanyconfig.dto.PosCompanyConfigResponse(
                        1L, tenantId, companyId, "CASH,CARD,DIGITAL_WALLET", true,
                        new BigDecimal("10.00"), "NONE", registerId, 10L, null, null));
        when(documentNumberService.nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
                .thenReturn("POS000011-HO-" + expectedFyCode);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000011-HO-" + expectedFyCode))
                .thenReturn(false);

        CheckoutRequest request = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(22L, new BigDecimal("3.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("2600.00"), null, null,
                BigDecimal.ZERO, null, new BigDecimal("210.00"), null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, new BigDecimal("-0.30")
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.checkout(tenantId, companyId, null, request));
        assertTrue(ex.getMessage().contains("2600.0000"));
        assertTrue(ex.getMessage().contains("2610.0000"));
    }

    @Test
    @DisplayName("Non-rounded bill (2000.00) succeeds at exact 2000.00 and blocks underpayment (1999.00)")
    void nonRoundedBill_exactSucceedsAndUnderpaymentBlocked() {
        ItemService.ItemResponse platter = mock(ItemService.ItemResponse.class);
        when(platter.getId()).thenReturn(23L);
        when(platter.getName()).thenReturn("Family Platter");
        when(platter.getIsSellable()).thenReturn(true);
        when(platter.getIsStockable()).thenReturn(false);
        when(platter.getItemType()).thenReturn("FINISHED_GOODS");
        when(itemService.findById(23L)).thenReturn(Optional.of(platter));

        PricedLine priced = new PricedLine(23L, "ITM-23", "Family Platter", "PLT",
                new BigDecimal("1.000000"), new BigDecimal("2000.0000"), BigDecimal.ZERO,
                PosVatType.EXEMPT, BigDecimal.ZERO, new BigDecimal("2000.0000"), BigDecimal.ZERO);
        when(pricingService.priceLine(eq(platter), any(), any(), eq(true))).thenReturn(priced);

        when(posCompanyConfigService.get(tenantId, companyId)).thenReturn(
                new com.erp.business.pos.poscompanyconfig.dto.PosCompanyConfigResponse(
                        1L, tenantId, companyId, "CASH,CARD,DIGITAL_WALLET", true,
                        BigDecimal.ZERO, "NONE", registerId, 10L, null, null));
        when(documentNumberService.nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
                .thenReturn("POS000012-HO-" + expectedFyCode);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000012-HO-" + expectedFyCode))
                .thenReturn(false);

        CheckoutRequest exactReq = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(23L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("2000.00"), null, null,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, null
        );
        service.checkout(tenantId, companyId, null, exactReq);

        CheckoutRequest shortReq = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(23L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("1999.00"), null, null,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, null
        );
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.checkout(tenantId, companyId, null, shortReq));
        assertTrue(ex.getMessage().contains("1999.0000"));
        assertTrue(ex.getMessage().contains("2000.0000"));
    }

    @Test
    @DisplayName("Non-cash (CARD) and tampered roundingAmount are rejected when underpaying or tampering")
    void nonCashAndTamperedRounding_areRejected() {
        ItemService.ItemResponse thali = mock(ItemService.ItemResponse.class);
        when(thali.getId()).thenReturn(24L);
        when(thali.getName()).thenReturn("Thali Set");
        when(thali.getIsSellable()).thenReturn(true);
        when(thali.getIsStockable()).thenReturn(false);
        when(thali.getItemType()).thenReturn("FINISHED_GOODS");
        when(itemService.findById(24L)).thenReturn(Optional.of(thali));

        PricedLine priced = new PricedLine(24L, "ITM-24", "Thali Set", "PLT",
                new BigDecimal("3.000000"), new BigDecimal("700.0000"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13.00"), new BigDecimal("2100.0000"), new BigDecimal("273.0000"));
        when(pricingService.priceLine(eq(thali), any(), any(), eq(true))).thenReturn(priced);

        when(posCompanyConfigService.get(tenantId, companyId)).thenReturn(
                new com.erp.business.pos.poscompanyconfig.dto.PosCompanyConfigResponse(
                        1L, tenantId, companyId, "CASH,CARD,DIGITAL_WALLET", true,
                        new BigDecimal("10.00"), "NONE", registerId, 10L, null, null));

        // Tampered arbitrary rounding discount (-5.00) must be blocked before number allocation
        CheckoutRequest tamperedRounding = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(24L, new BigDecimal("3.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CASH, new BigDecimal("2605.30"), null, null,
                BigDecimal.ZERO, null, new BigDecimal("210.00"), null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, new BigDecimal("-5.00")
        );
        assertThrows(IllegalArgumentException.class,
                () -> service.checkout(tenantId, companyId, null, tamperedRounding));
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());

        // Non-cash CARD with roundingAmount != 0 must be blocked
        CheckoutRequest cardWithRounding = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(24L, new BigDecimal("3.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CARD, new BigDecimal("2610.00"), null, null,
                BigDecimal.ZERO, null, new BigDecimal("210.00"), null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, new BigDecimal("-0.30")
        );
        assertThrows(IllegalArgumentException.class,
                () -> service.checkout(tenantId, companyId, null, cardWithRounding));
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());

        // Non-cash CARD without roundingAmount still requires exact 2610.30
        when(documentNumberService.nextFormattedNumber(tenantId, companyId, 1L, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
                .thenReturn("POS000013-HO-" + expectedFyCode);
        when(transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, "POS000013-HO-" + expectedFyCode))
                .thenReturn(false);

        CheckoutRequest cardShort = new CheckoutRequest(
                sessionId, null, null, "Walk-in Customer", null,
                List.of(new CheckoutLineRequest(24L, new BigDecimal("3.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CARD, new BigDecimal("2610.00"), null, null,
                BigDecimal.ZERO, null, new BigDecimal("210.00"), null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, null
        );
        IllegalArgumentException cardShortEx = assertThrows(IllegalArgumentException.class,
                () -> service.checkout(tenantId, companyId, null, cardShort));
        assertTrue(cardShortEx.getMessage().contains("2610.3000"));
    }

    @Test
    @DisplayName("POS checkout enforces customer credit limit synchronously for CREDIT and SPLIT credit remainder")
    void posCheckout_enforcesCreditLimitSynchronously() {
        var creditCheckPort = mock(com.erp.business.sales.interfaces.customer.CustomerCreditCheckPort.class);
        service.setCustomerCreditCheckPort(creditCheckPort);

        ItemService.ItemResponse thali = mock(ItemService.ItemResponse.class);
        when(thali.getId()).thenReturn(25L);
        when(thali.getName()).thenReturn("Thali Set");
        when(thali.getIsSellable()).thenReturn(true);
        when(thali.getIsStockable()).thenReturn(false);
        when(thali.getItemType()).thenReturn("FINISHED_GOODS");
        when(itemService.findById(25L)).thenReturn(Optional.of(thali));

        PricedLine priced = new PricedLine(25L, "ITM-25", "Thali Set", "PLT",
                new BigDecimal("1.000000"), new BigDecimal("1000.0000"), BigDecimal.ZERO,
                PosVatType.EXEMPT, BigDecimal.ZERO, new BigDecimal("1000.0000"), BigDecimal.ZERO);
        when(pricingService.priceLine(eq(thali), any(), any(), eq(true))).thenReturn(priced);

        doThrow(new IllegalStateException("Credit limit exceeded"))
                .when(creditCheckPort)
                .validateCreditLimit(eq(tenantId), eq(companyId), eq(77L), eq(new BigDecimal("1000.0000")), anyString());

        CheckoutRequest creditReq = new CheckoutRequest(
                sessionId, null, 77L, "Customer1", null,
                List.of(new CheckoutLineRequest(25L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.CREDIT, BigDecimal.ZERO, null, null,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, null
        );
        assertThrows(IllegalStateException.class,
                () -> service.checkout(tenantId, companyId, null, creditReq));
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());

        // SPLIT with 400 paid and 600 credit remainder validates only 600.0000
        doThrow(new IllegalStateException("Credit limit exceeded for split"))
                .when(creditCheckPort)
                .validateCreditLimit(eq(tenantId), eq(companyId), eq(77L), eq(new BigDecimal("600.0000")), anyString());

        CheckoutRequest splitReq = new CheckoutRequest(
                sessionId, null, 77L, "Customer1", null,
                List.of(new CheckoutLineRequest(25L, new BigDecimal("1.000000"), BigDecimal.ZERO)),
                PosPaymentMethod.SPLIT, new BigDecimal("1000.00"), null, null,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, null,
                new BigDecimal("400.00"), BigDecimal.ZERO, "DINE_IN", null, null, null, null, BigDecimal.ZERO,
                null, null
        );
        assertThrows(IllegalStateException.class,
                () -> service.checkout(tenantId, companyId, null, splitReq));
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("PosSalesIntegrationAdapter anti-join returns only un-invoiced COMPLETED transactions")
    void posSalesIntegrationAdapter_loadUninvoicedCustomerTransactions_filtersInvoiced() {
        PosTransaction t1 = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "42", "Cashier", java.time.LocalDate.of(2026, 12, 20), "2083-09-05",
                fiscalYearId, 1L, 77L, "C-1", "Customer1", null, "NPR", null);
        ReflectionTestUtils.setField(t1, "id", 101L);
        ReflectionTestUtils.setField(t1, "transactionNumber", "POS000003-HO-083/84");
        ReflectionTestUtils.setField(t1, "paymentMethod", PosPaymentMethod.CREDIT);

        PosTransaction t2 = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "42", "Cashier", java.time.LocalDate.of(2026, 12, 21), "2083-09-06",
                fiscalYearId, 1L, 77L, "C-1", "Customer1", null, "NPR", null);
        ReflectionTestUtils.setField(t2, "id", 102L);
        ReflectionTestUtils.setField(t2, "transactionNumber", "POS000006-HO-083/84");
        ReflectionTestUtils.setField(t2, "paymentMethod", PosPaymentMethod.CREDIT);

        when(transactionRepository.findCompletedByCustomer(tenantId, companyId, 77L, 1L))
                .thenReturn(List.of(t1, t2));

        var adapter = new com.erp.business.pos.interfaces.adapter.PosSalesIntegrationAdapter(
                integrationJobRepository, transactionRepository);

        var result = adapter.loadUninvoicedCustomerTransactions(tenantId, companyId, 77L, 1L, List.of(101L));
        assertEquals(1, result.size());
        assertEquals(102L, result.get(0).transactionId());
        assertEquals("POS000006-HO-083/84", result.get(0).transactionNumber());
    }

    @Test
    @DisplayName("voidTransaction throws ConflictException when an active fiscal SalesInvoice already exists")
    void voidTransaction_blockedWhenSalesInvoiceExists() {
        var lookupPort = mock(com.erp.business.sales.interfaces.invoice.PosSalesInvoiceLookupPort.class);
        service.setPosSalesInvoiceLookupPort(lookupPort);

        PosTransaction tx = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "user-1", "Test Cashier",
                java.time.LocalDate.of(2026, 12, 29), "2083-09-14",
                fiscalYearId, 1L, 77L, "C-1", "Customer1", null, "NPR", null);
        tx.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(tx, "id", 201L);
        tx.addLine(com.erp.business.pos.domain.PosTransactionLine.of(
                1, 25L, "ITM-25", "Thali Set", null, "PLT",
                new BigDecimal("1.000000"), new BigDecimal("1000.0000"), BigDecimal.ZERO,
                PosVatType.EXEMPT, BigDecimal.ZERO, null));
        tx.complete("POS000010-HO-083/84", PosPaymentMethod.CREDIT, new BigDecimal("1000.00"), null, "user-1");

        when(transactionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 201L))
                .thenReturn(Optional.of(tx));
        when(lookupPort.findActiveByPosTransactionId(tenantId, companyId, 201L))
                .thenReturn(Optional.of(new com.erp.business.sales.interfaces.invoice.PosSalesInvoiceLookupPort.LinkedInvoiceSummary(
                        901L, "SL000045-HO-083/84", "ISSUED")));

        assertThrows(com.erp.platform.common.exception.ConflictException.class,
                () -> service.voidTransaction(tenantId, companyId, 201L,
                        new com.erp.business.pos.transaction.dto.VoidTransactionRequest("Duplicate bill")));

        assertEquals(com.erp.business.pos.domain.PosTransactionStatus.COMPLETED, tx.getStatus());
        verify(integrationJobRepository, never()).save(any());
        verify(transactionRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(com.erp.platform.shared.event.PosSaleVoidedEvent.class));
    }

    @Test
    @DisplayName("voidTransaction cancels PENDING integration job and emits PosSaleVoidedEvent when no SalesInvoice exists")
    void voidTransaction_cancelsPendingIntegrationJobAndPublishesReversalEvent() {
        var lookupPort = mock(com.erp.business.sales.interfaces.invoice.PosSalesInvoiceLookupPort.class);
        service.setPosSalesInvoiceLookupPort(lookupPort);

        PosTransaction tx = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "user-1", "Test Cashier",
                java.time.LocalDate.of(2026, 12, 29), "2083-09-14",
                fiscalYearId, 1L, 77L, "C-1", "Customer1", null, "NPR", null);
        tx.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(tx, "id", 202L);
        tx.addLine(com.erp.business.pos.domain.PosTransactionLine.of(
                1, 25L, "ITM-25", "Thali Set", null, "PLT",
                new BigDecimal("1.000000"), new BigDecimal("1000.0000"), BigDecimal.ZERO,
                PosVatType.EXEMPT, BigDecimal.ZERO, null));
        tx.complete("POS000011-HO-083/84", PosPaymentMethod.CREDIT, new BigDecimal("1000.00"), null, "user-1");

        com.erp.business.pos.domain.PosSalesIntegrationJob pendingJob =
                com.erp.business.pos.domain.PosSalesIntegrationJob.builder()
                        .posTransactionId(202L)
                        .status("PENDING")
                        .attemptCount(0)
                        .nextRetryAt(java.time.Instant.now())
                        .leaseExpiresAt(java.time.Instant.now().plusSeconds(60))
                        .createdAt(java.time.Instant.now())
                        .build();
        pendingJob.assignScope(tenantId, companyId);

        when(transactionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 202L))
                .thenReturn(Optional.of(tx));
        when(lookupPort.findActiveByPosTransactionId(tenantId, companyId, 202L))
                .thenReturn(Optional.empty());
        when(integrationJobRepository.findByTenantIdAndCompanyIdAndPosTransactionId(tenantId, companyId, 202L))
                .thenReturn(Optional.of(pendingJob));
        when(transactionRepository.save(any(PosTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionMapper.toResponse(any(PosTransaction.class)))
                .thenReturn(mock(PosTransactionResponse.class));

        service.voidTransaction(tenantId, companyId, 202L,
                new com.erp.business.pos.transaction.dto.VoidTransactionRequest("Customer cancelled"));

        assertEquals(com.erp.business.pos.domain.PosTransactionStatus.VOIDED, tx.getStatus());
        assertEquals("CANCELLED", pendingJob.getStatus());
        assertEquals("POS transaction voided", pendingJob.getLastError());
        assertNull(pendingJob.getLeaseExpiresAt());
        verify(integrationJobRepository).save(pendingJob);
        verify(eventPublisher).publishEvent(any(com.erp.platform.shared.event.PosSaleVoidedEvent.class));
    }

    @Test
    @DisplayName("PosLockDatePreCheckAdapter delegates blocking job count to repository")
    void posLockDatePreCheckAdapter_countsBlockingJobs() {
        java.time.LocalDate target = java.time.LocalDate.of(2026, 12, 31);
        when(integrationJobRepository.countBlockingJobsUpToDate(tenantId, companyId, target)).thenReturn(3L);

        var adapter = new com.erp.business.pos.integration.PosLockDatePreCheckAdapter(integrationJobRepository);
        assertEquals(3L, adapter.countBlockingJobsUpToDate(tenantId, companyId, target));
        assertEquals(0L, adapter.countBlockingJobsUpToDate(tenantId, companyId, null));
    }

    @Test
    @DisplayName("PosSalesIntegrationAdapter.loadJobForProcessing returns empty when job is CANCELLED")
    void posSalesIntegrationAdapter_loadJobForProcessing_returnsEmptyWhenJobCancelled() {
        var cancelledJob = com.erp.business.pos.domain.PosSalesIntegrationJob.builder()
                .posTransactionId(301L)
                .status("CANCELLED")
                .attemptCount(1)
                .nextRetryAt(java.time.Instant.now())
                .createdAt(java.time.Instant.now())
                .build();
        cancelledJob.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(cancelledJob, "id", 501L);

        when(integrationJobRepository.findById(501L)).thenReturn(Optional.of(cancelledJob));

        var adapter = new com.erp.business.pos.interfaces.adapter.PosSalesIntegrationAdapter(
                integrationJobRepository, transactionRepository);

        assertTrue(adapter.loadJobForProcessing(501L).isEmpty());
        verify(transactionRepository, never()).findByTenantIdAndCompanyIdAndId(any(), any(), any());
    }

    @Test
    @DisplayName("PosSalesIntegrationAdapter.loadJobForProcessing returns empty when transaction is VOIDED")
    void posSalesIntegrationAdapter_loadJobForProcessing_returnsEmptyWhenTransactionVoided() {
        var inProgressJob = com.erp.business.pos.domain.PosSalesIntegrationJob.builder()
                .posTransactionId(302L)
                .status("IN_PROGRESS")
                .attemptCount(1)
                .nextRetryAt(java.time.Instant.now())
                .leaseExpiresAt(java.time.Instant.now().plusSeconds(60))
                .createdAt(java.time.Instant.now())
                .build();
        inProgressJob.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(inProgressJob, "id", 502L);

        PosTransaction voidedTx = PosTransaction.open(
                sessionId, registerId, 10L, "WH-1", "Main Warehouse",
                "user-1", "Test Cashier",
                java.time.LocalDate.of(2026, 12, 29), "2083-09-14",
                fiscalYearId, 1L, 77L, "C-1", "Customer1", null, "NPR", null);
        voidedTx.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(voidedTx, "id", 302L);
        voidedTx.addLine(com.erp.business.pos.domain.PosTransactionLine.of(
                1, 25L, "ITM-25", "Thali Set", null, "PLT",
                new BigDecimal("1.000000"), new BigDecimal("1000.0000"), BigDecimal.ZERO,
                PosVatType.EXEMPT, BigDecimal.ZERO, null));
        voidedTx.complete("POS000012-HO-083/84", PosPaymentMethod.CREDIT, new BigDecimal("1000.00"), null, "user-1");
        voidedTx.voidTransaction("user-1", "Concurrent void");

        when(integrationJobRepository.findById(502L)).thenReturn(Optional.of(inProgressJob));
        when(transactionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 302L))
                .thenReturn(Optional.of(voidedTx));

        var adapter = new com.erp.business.pos.interfaces.adapter.PosSalesIntegrationAdapter(
                integrationJobRepository, transactionRepository);

        assertTrue(adapter.loadJobForProcessing(502L).isEmpty());
    }

    @Test
    @DisplayName("PosSalesIntegrationAdapter.markJobCompleted leaves a CANCELLED job untouched")
    void posSalesIntegrationAdapter_markJobCompleted_skipsCancelledJob() {
        var cancelledJob = com.erp.business.pos.domain.PosSalesIntegrationJob.builder()
                .posTransactionId(303L)
                .status("CANCELLED")
                .attemptCount(1)
                .lastError("POS transaction voided")
                .nextRetryAt(java.time.Instant.now())
                .createdAt(java.time.Instant.now())
                .build();
        cancelledJob.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(cancelledJob, "id", 503L);

        when(integrationJobRepository.findById(503L)).thenReturn(Optional.of(cancelledJob));

        var adapter = new com.erp.business.pos.interfaces.adapter.PosSalesIntegrationAdapter(
                integrationJobRepository, transactionRepository);

        adapter.markJobCompleted(503L);

        assertEquals("CANCELLED", cancelledJob.getStatus());
        assertEquals("POS transaction voided", cancelledJob.getLastError());
        verify(integrationJobRepository, never()).save(any());
    }
}
