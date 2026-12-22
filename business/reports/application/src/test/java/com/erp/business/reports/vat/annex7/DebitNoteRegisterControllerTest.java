package com.erp.business.reports.vat.annex7;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import com.erp.platform.common.exception.FiscalYearOperationException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DebitNoteRegisterControllerTest {

    @Mock
    private DebitNoteRegisterService service;
    @Mock
    private VatReportExportService exportService;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private BranchScopeGuard branchScopeGuard;

    @InjectMocks
    private DebitNoteRegisterController controller;

    @Test
    @DisplayName("getDebitNotes rejects <= 0 fiscalYearId with 400 and forwards valid fiscalYearId")
    void getDebitNotes_respectsRequestedFiscalYearId() {
        controller.setBranchScopeGuard(branchScopeGuard);
        when(context.getTenantId()).thenReturn(1L);
        when(context.getCompanyId()).thenReturn(10L);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, false)).thenReturn(5L);

        assertThatThrownBy(() -> controller.getDebitNotes(10L, 0L, null, null))
                .isInstanceOf(FiscalYearOperationException.class);

        Annex7DebitNoteResponse stubResponse = new Annex7DebitNoteResponse(
                "Co", "123", "All", 0, "All Months", null, null,
                List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0);
        when(context.resolveReadFiscalYearId(42L)).thenReturn(42L);
        when(service.generateReport(1L, 10L, 42L, 5, 5L)).thenReturn(stubResponse);
        controller.getDebitNotes(10L, 42L, 5, null);
        verify(service).generateReport(1L, 10L, 42L, 5, 5L);
    }
}
