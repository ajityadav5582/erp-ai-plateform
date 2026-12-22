package com.erp.business.pos.service;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.pos.domain.PosPaymentMethod;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.domain.PosVatType;
import com.erp.business.pos.service.sequence.FiscalSequenceService;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosReturnServiceImplTest {

    @Mock
    private PosTransactionRepository transactionRepository;
    @Mock
    private IrdOutboxService irdOutboxService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private FiscalSequenceService fiscalSequenceService;
    @Mock
    private StockMovementService stockMovementService;
    @Mock
    private ItemService itemService;
    @Mock
    private BusinessContextAccessor businessContextAccessor;
    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;

    private PosReturnServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PosReturnServiceImpl(
                transactionRepository,
                irdOutboxService,
                eventPublisher,
                fiscalSequenceService,
                stockMovementService,
                itemService
        );
        service.setBusinessContextAccessor(businessContextAccessor);
        service.setFiscalYearRepository(fiscalYearRepository);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void processSalesReturnPopulatesRequiredCreditNoteHeaderAndLines() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));

        PosTransaction original = PosTransaction.builder()
                .transactionNumber("POS-00010")
                .sessionId(12L)
                .registerId(3L)
                .fiscalYearId(2L)
                .branchId(6L)
                .transactionDate(LocalDate.of(2026, 12, 1))
                .transactionDateNp("2083-08-15")
                .customerName("Walk-in Customer")
                .cashierId("1")
                .cashierName("Cashier One")
                .warehouseId(8L)
                .warehouseCode("WH-6")
                .warehouseName("Main WH")
                .currency("NPR")
                .paymentMethod(PosPaymentMethod.CASH)
                .status(PosTransactionStatus.COMPLETED)
                .subtotalAmount(new BigDecimal("100.0000"))
                .taxableAmount(new BigDecimal("100.0000"))
                .vatAmount(new BigDecimal("13.0000"))
                .totalAmount(new BigDecimal("113.0000"))
                .lines(List.of(
                        PosTransactionLine.of(
                                1, 50L, "SKU-50", "Item Fifty", "123456", "PCS",
                                new BigDecimal("2"), new BigDecimal("50"), BigDecimal.ZERO,
                                PosVatType.TAXABLE, new BigDecimal("13.00"), null)
                ))
                .build();
        original.assignScope(1L, 4L);

        LocalDate nepalToday = LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu"));
        CompanyFiscalYear activeFy = CompanyFiscalYear.create(
                1L, 4L, (short) 1, "FY 2083/84", "2083-84",
                "2083-04-01", "2084-03-31",
                nepalToday.minusDays(30), nepalToday.plusDays(30),
                FiscalYearType.NEPALI_BS);
        activeFy.activate();
        org.springframework.test.util.ReflectionTestUtils.setField(activeFy, "id", 2L);

        when(businessContextAccessor.findFiscalYearId()).thenReturn(2L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(1L, 4L, 2L))
                .thenReturn(Optional.of(activeFy));
        when(transactionRepository.findById(99L)).thenReturn(Optional.of(original));
        when(fiscalSequenceService.nextNumber(1L, 4L, 2L, "CREDIT_NOTE", "CN-083/84-"))
                .thenReturn("CN-083/84-0001");

        AtomicLong idSeq = new AtomicLong(500L);
        when(transactionRepository.save(any(PosTransaction.class))).thenAnswer(inv -> {
            PosTransaction tx = inv.getArgument(0);
            if (tx.getStatus() == PosTransactionStatus.CREDIT_NOTE && tx.getId() == null) {
                try {
                    var idField = tx.getClass().getSuperclass().getSuperclass().getDeclaredField("id");
                    idField.setAccessible(true);
                    idField.set(tx, idSeq.getAndIncrement());
                } catch (Exception ignored) {
                }
            }
            return tx;
        });

        PosReturnResponse res = service.processSalesReturn(99L, new ReturnRequestDto("Defective pack"));

        assertThat(res.creditNoteNumber()).isEqualTo("CN-083/84-0001");
        assertThat(original.getFiscalYearId()).isEqualTo(2L);
        assertThat(original.getStatus()).isEqualTo(PosTransactionStatus.VOIDED);

        ArgumentCaptor<PosTransaction> captor = ArgumentCaptor.forClass(PosTransaction.class);
        verify(transactionRepository, atLeastOnce()).save(captor.capture());

        PosTransaction savedCreditNote = captor.getAllValues().stream()
                .filter(tx -> tx.getStatus() == PosTransactionStatus.CREDIT_NOTE)
                .reduce((first, second) -> second)
                .orElseThrow();

        assertThat(savedCreditNote.getSessionId()).isEqualTo(12L);
        assertThat(savedCreditNote.getRegisterId()).isEqualTo(3L);
        assertThat(savedCreditNote.getWarehouseId()).isEqualTo(8L);
        assertThat(savedCreditNote.getTransactionDate()).isNotNull();
        assertThat(savedCreditNote.getTransactionDateNp()).isNotBlank();
        assertThat(savedCreditNote.getCashierId()).isEqualTo("1");
        assertThat(savedCreditNote.getLines()).hasSize(1);
        PosTransactionLine line = savedCreditNote.getLines().get(0);
        assertThat(line.getQuantity()).isPositive();
        assertThat(line.getPosTransactionId()).isEqualTo(savedCreditNote.getId());
        assertThat(line.getVatType()).isEqualTo(PosVatType.TAXABLE);
    }
}
