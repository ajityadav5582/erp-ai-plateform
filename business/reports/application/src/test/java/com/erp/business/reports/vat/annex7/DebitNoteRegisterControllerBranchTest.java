package com.erp.business.reports.vat.annex7;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DebitNoteRegisterControllerBranchTest {

    @Mock private DebitNoteRegisterService service;
    @Mock private VatReportExportService exportService;
    @Mock private BusinessContextAccessor context;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;

    private DebitNoteRegisterController controller;

    @BeforeEach
    void setUp() {
        controller = new DebitNoteRegisterController(service, exportService, context);
        controller.setBranchScopeGuard(new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator));
        when(context.getTenantId()).thenReturn(1L);
        when(context.getCompanyId()).thenReturn(10L);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsMissingBranchContextEvenForOwner() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(), true));

        assertThatThrownBy(() -> controller.getDebitNotes(null, null, 1, null))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void rejectsMismatchedBranchQueryParamOverride() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L, 9L), false));

        assertThatThrownBy(() -> controller.getDebitNotes(null, null, 1, 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void usesValidatedHeaderBranchForReportGeneration() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        when(context.getFiscalYearId()).thenReturn(100L);
        Annex7DebitNoteResponse expected = mock(Annex7DebitNoteResponse.class);
        when(service.generateReport(1L, 10L, 100L, 3, 5L)).thenReturn(expected);

        var response = controller.getDebitNotes(null, null, 3, null);

        assertThat(response.getBody()).isSameAs(expected);
        verify(service).generateReport(1L, 10L, 100L, 3, 5L);
    }
}
