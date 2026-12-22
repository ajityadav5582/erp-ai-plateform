package com.erp.business.pos.audit.inspector;

import com.erp.business.pos.audit.FiscalAuditLog;
import com.erp.business.pos.audit.FiscalAuditLogRepository;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erpai.integration.ird.outbox.repository.IrdSyncOutboxRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditorBranchIsolationTest {

    private static final Long COMPANY_ID = 10L;
    private static final Long HO_BRANCH_ID = 1L;
    private static final Long JNK_BRANCH_ID = 2L;

    @Mock private PosTransactionRepository transactionRepository;
    @Mock private FiscalAuditLogRepository auditLogRepository;
    @Mock private IrdSyncOutboxRepository cbmsRepository;
    @Mock private BusinessContextAccessor context;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;

    private AuditorController auditorController;

    @BeforeEach
    void setUp() {
        AuditorService auditorService = new AuditorService(transactionRepository, auditLogRepository, cbmsRepository);
        auditorController = new AuditorController(auditorService, context);
        auditorController.setBranchScopeGuard(new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator));
        lenient().when(context.getCompanyId()).thenReturn(COMPANY_ID);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void janakpurUserSeesZeroRecordsAcrossAllFiveAuditorTabsWhenDataExistsOnlyUnderHo() throws Exception {
        BranchContext.setScope(new BranchContext.BranchScope(JNK_BRANCH_ID, Set.of(JNK_BRANCH_ID), false));

        when(transactionRepository.findAuditorSalesBook(COMPANY_ID, JNK_BRANCH_ID)).thenReturn(List.of());
        when(transactionRepository.findCreditNotes(COMPANY_ID, JNK_BRANCH_ID)).thenReturn(List.of());
        when(auditLogRepository.findByCompanyAndBranchAndRange(
                eq(COMPANY_ID), eq(JNK_BRANCH_ID), any(), any(), any())).thenReturn(List.of());
        when(transactionRepository.findAuditorCbmsLogs(COMPANY_ID, JNK_BRANCH_ID)).thenReturn(List.of());

        Map<String, Object> billsRes = auditorController.bills(COMPANY_ID, JNK_BRANCH_ID, false, null, null);
        assertThat((List<?>) billsRes.get("bills")).isEmpty();
        assertThat((List<?>) billsRes.get("gaps")).isEmpty();

        assertThat(auditorController.voids(COMPANY_ID, JNK_BRANCH_ID, false, null, null)).isEmpty();
        assertThat(auditorController.auditTrail(COMPANY_ID, JNK_BRANCH_ID, false, null, null)).isEmpty();
        assertThat(auditorController.cbmsLogs(COMPANY_ID, JNK_BRANCH_ID, false, null, null)).isEmpty();

        byte[] zip = auditorController.dossier(COMPANY_ID, JNK_BRANCH_ID, false, null, null).getBody();
        assertThat(zip).isNotNull();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip))) {
            var salesBookEntry = zis.getNextEntry();
            assertThat(salesBookEntry).isNotNull();
            String salesBookCsv = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(salesBookCsv.trim()).isEqualTo("Bill No,Buyer,PAN,Total,Taxable,VAT,Status");
        }

        verify(transactionRepository, org.mockito.Mockito.times(2)).findAuditorSalesBook(COMPANY_ID, JNK_BRANCH_ID);
        verify(transactionRepository, org.mockito.Mockito.times(2)).findCreditNotes(COMPANY_ID, JNK_BRANCH_ID);
        verify(auditLogRepository, org.mockito.Mockito.times(2)).findByCompanyAndBranchAndRange(
                eq(COMPANY_ID), eq(JNK_BRANCH_ID), any(), any(), any());
        verify(transactionRepository).findAuditorCbmsLogs(COMPANY_ID, JNK_BRANCH_ID);
    }

    @Test
    void janakpurUserCannotRequestIncludeAllBranchesOnAnyAuditorTab() {
        BranchContext.setScope(new BranchContext.BranchScope(JNK_BRANCH_ID, Set.of(JNK_BRANCH_ID), false));

        assertThatThrownBy(() -> auditorController.bills(COMPANY_ID, null, true, null, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> auditorController.voids(COMPANY_ID, null, true, null, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> auditorController.auditTrail(COMPANY_ID, null, true, null, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> auditorController.cbmsLogs(COMPANY_ID, null, true, null, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> auditorController.dossier(COMPANY_ID, null, true, null, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void salesBookLedgerPreservesExactInvoiceStatusesIncludingVoidedAndConsolidatedAdminView() {
        BranchContext.setScope(new BranchContext.BranchScope(HO_BRANCH_ID, Set.of(HO_BRANCH_ID, JNK_BRANCH_ID), true));

        List<Object[]> hoRows = List.of(
                new Object[]{"INV-001", LocalDate.of(2026, 4, 1), "Buyer A", "300000001", new BigDecimal("1130.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"), new BigDecimal("130.00"), "ISSUED"},
                new Object[]{"INV-002", LocalDate.of(2026, 4, 2), "Buyer B", "300000002", new BigDecimal("1130.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"), new BigDecimal("130.00"), "PARTIALLY_PAID"},
                new Object[]{"INV-003", LocalDate.of(2026, 4, 3), "Buyer C", "300000003", new BigDecimal("1130.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"), new BigDecimal("130.00"), "PAID"},
                new Object[]{"INV-004", LocalDate.of(2026, 4, 4), "Buyer D", "300000004", new BigDecimal("1130.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"), new BigDecimal("130.00"), "CANCELLED"}
        );
        when(transactionRepository.findAuditorSalesBook(COMPANY_ID, null)).thenReturn(hoRows);

        FiscalAuditLog auditLog = new FiscalAuditLog();
        auditLog.setId(9L);
        auditLog.setCompanyId(COMPANY_ID);
        auditLog.setBranchId(HO_BRANCH_ID);
        auditLog.setActionType("INVOICE_REPRINTED");
        auditLog.setEntityName("PosTransaction");
        auditLog.setEntityId("44");
        auditLog.setUserName("owner");
        auditLog.setCreatedAt(OffsetDateTime.now());
        when(auditLogRepository.findByCompanyAndBranchAndRange(
                eq(COMPANY_ID), eq(null), any(), any(), any())).thenReturn(List.of(auditLog));
        when(transactionRepository.findAuditorCbmsLogs(COMPANY_ID, null)).thenReturn(
                List.<Object[]>of(new Object[]{"INV-001", 200, null, Instant.now(), Instant.now(), "SYNCED"}));

        Map<String, Object> consolidated = auditorController.bills(COMPANY_ID, null, true, null, null);
        List<Map<String, Object>> bills = (List<Map<String, Object>>) consolidated.get("bills");
        assertThat(bills).extracting(b -> b.get("status"))
                .containsExactly("ISSUED", "PARTIALLY_PAID", "PAID", "VOIDED");

        assertThat(auditorController.auditTrail(COMPANY_ID, null, true, null, null)).hasSize(1);
        assertThat(auditorController.cbmsLogs(COMPANY_ID, null, true, null, null)).hasSize(1);
    }
}
