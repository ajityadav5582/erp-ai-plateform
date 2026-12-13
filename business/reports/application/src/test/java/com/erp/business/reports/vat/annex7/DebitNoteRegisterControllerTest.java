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
    @DisplayName("getDebitNotes forwards requested fiscalYearId (including null for All Fiscal Years) without requiring header")
    void getDebitNotes_respectsRequestedFiscalYearId() {
        controller.setBranchScopeGuard(branchScopeGuard);
        when(context.getTenantId()).thenReturn(1L);
        when(context.getCompanyId()).thenReturn(10L);
        when(branchScopeGuard.resolveAuthorizedReadBranch(null, false)).thenReturn(5L);

        Annex7DebitNoteResponse stubResponse = new Annex7DebitNoteResponse(
                "Co", "123", "All", 0, "All Months", null, null,
                List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0);
        when(service.generateReport(1L, 10L, null, null, 5L)).thenReturn(stubResponse);

        controller.getDebitNotes(10L, 0L, null, null);
        verify(service).generateReport(1L, 10L, null, null, 5L);

        when(service.generateReport(1L, 10L, 42L, 5, 5L)).thenReturn(stubResponse);
        controller.getDebitNotes(10L, 42L, 5, null);
        verify(service).generateReport(1L, 10L, 42L, 5, 5L);
    }
}
