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

        when(documentNumberService.nextFormattedNumber(tenantId, companyId, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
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
        verify(documentNumberService).nextFormattedNumber(tenantId, companyId, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6);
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

        when(documentNumberService.nextFormattedNumber(tenantId, companyId, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6))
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
        verify(documentNumberService, times(2)).nextFormattedNumber(tenantId, companyId, "POS_TRANSACTION", "FY3", "POS", "HO", expectedFyCode, 6);
        verify(posTableService).closeTakeawayOrderOnCheckout(tenantId, companyId, "TK-004", 101L);
    }
}
