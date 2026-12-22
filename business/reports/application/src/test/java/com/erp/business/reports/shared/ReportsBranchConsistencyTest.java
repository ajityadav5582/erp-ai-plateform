package com.erp.business.reports.shared;

import com.erp.business.reports.aging.AgedPayablesResponse;
import com.erp.business.reports.aging.AgedReceivablesResponse;
import com.erp.business.reports.aging.AgedReportController;
import com.erp.business.reports.aging.AgedReportService;
import com.erp.business.reports.export.VatReportExportService;
import com.erp.business.reports.tax.tds.TdsRegisterController;
import com.erp.business.reports.tax.tds.TdsRegisterResponse;
import com.erp.business.reports.tax.tds.TdsRegisterService;
import com.erp.business.reports.vat.annex10.VatReturnController;
import com.erp.business.reports.vat.annex10.VatReturnResponse;
import com.erp.business.reports.vat.annex10.VatReturnService;
import com.erp.business.reports.vat.annex5.Annex5SalesBookResponse;
import com.erp.business.reports.vat.annex5.SalesBookController;
import com.erp.business.reports.vat.annex5.SalesBookService;
import com.erp.business.reports.vat.annex8.Annex8PurchaseBookResponse;
import com.erp.business.reports.vat.annex8.PurchaseBookController;
import com.erp.business.reports.vat.annex8.PurchaseBookService;
import com.erp.business.reports.vat.annex9.Annex9CreditNoteResponse;
import com.erp.business.reports.vat.annex9.CreditNoteRegisterController;
import com.erp.business.reports.vat.annex9.CreditNoteRegisterService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportsBranchConsistencyTest {

    @Mock private BusinessContextAccessor context;
    @Mock private VatReportExportService exportService;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;
    @Mock private FiscalYearScopeGuard fiscalYearScopeGuard;
    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private ObjectMapper objectMapper;

    @Mock private SalesBookService salesBookService;
    @Mock private PurchaseBookService purchaseBookService;
    @Mock private CreditNoteRegisterService creditNoteRegisterService;
    @Mock private VatReturnService vatReturnService;
    @Mock private TdsRegisterService tdsRegisterService;
    @Mock private AgedReportService agedReportService;

    private BranchScopeGuard branchScopeGuard;
    private SalesBookController salesBookController;
    private PurchaseBookController purchaseBookController;
    private CreditNoteRegisterController creditNoteRegisterController;
    private VatReturnController vatReturnController;
    private TdsRegisterController tdsRegisterController;
    private AgedReportController agedReportController;

    @BeforeEach
    void setUp() {
        branchScopeGuard = new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator);

        salesBookController = new SalesBookController(salesBookService, exportService, context);
        salesBookController.setBranchScopeGuard(branchScopeGuard);

        purchaseBookController = new PurchaseBookController(purchaseBookService, exportService, context);
        purchaseBookController.setBranchScopeGuard(branchScopeGuard);

        creditNoteRegisterController = new CreditNoteRegisterController(creditNoteRegisterService, exportService, context);
        creditNoteRegisterController.setBranchScopeGuard(branchScopeGuard);

        vatReturnController = new VatReturnController(vatReturnService, exportService, context,
                fiscalYearScopeGuard, branchScopeGuard, companyRepository, fiscalYearRepository, objectMapper);
        lenient().when(fiscalYearScopeGuard.resolveReadFiscalYearId(any())).thenReturn(100L);

        tdsRegisterController = new TdsRegisterController(tdsRegisterService, context);
        tdsRegisterController.setBranchScopeGuard(branchScopeGuard);

        agedReportController = new AgedReportController(agedReportService, context);
        agedReportController.setBranchScopeGuard(branchScopeGuard);

        lenient().when(context.getTenantId()).thenReturn(1L);
        lenient().when(context.getCompanyId()).thenReturn(10L);
        lenient().when(context.getFiscalYearId()).thenReturn(100L);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void allStatutoryControllersRejectMissingBranchContextEvenForOwner() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(), true));

        assertThatThrownBy(() -> salesBookController.getAnnex5(null, 100L, 1, null))
                .isInstanceOf(MissingBranchContextException.class);
        assertThatThrownBy(() -> purchaseBookController.getAnnex8(null, 100L, 1, null))
                .isInstanceOf(MissingBranchContextException.class);
        assertThatThrownBy(() -> creditNoteRegisterController.getAnnex9(null, 100L, 1, null))
                .isInstanceOf(MissingBranchContextException.class);
        assertThatThrownBy(() -> vatReturnController.get(null, 100L, 1, null))
                .isInstanceOf(MissingBranchContextException.class);
        assertThatThrownBy(() -> tdsRegisterController.getTdsRegister(null, 100L, 1, null, null, null, null))
                .isInstanceOf(MissingBranchContextException.class);
        assertThatThrownBy(() -> agedReportController.getAgedReceivables(null, LocalDate.of(2026, 4, 1), null))
                .isInstanceOf(MissingBranchContextException.class);
        assertThatThrownBy(() -> agedReportController.getAgedPayables(null, LocalDate.of(2026, 4, 1), null))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void allStatutoryControllersRejectMismatchedBranchQueryParamOverride() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L, 9L), false));

        assertThatThrownBy(() -> salesBookController.getAnnex5(null, 100L, 1, 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> purchaseBookController.getAnnex8(null, 100L, 1, 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> creditNoteRegisterController.getAnnex9(null, 100L, 1, 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> vatReturnController.get(null, 100L, 1, 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> tdsRegisterController.getTdsRegister(null, 100L, 1, null, null, null, 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> agedReportController.getAgedReceivables(null, LocalDate.of(2026, 4, 1), 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> agedReportController.getAgedPayables(null, LocalDate.of(2026, 4, 1), 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void allStatutoryControllersForwardValidatedBranchIdToServices() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        Annex5SalesBookResponse annex5 = mock(Annex5SalesBookResponse.class);
        when(salesBookService.generateReport(1L, 10L, 100L, 2, 5L)).thenReturn(annex5);
        assertThat(salesBookController.getAnnex5(null, 100L, 2, null).getBody()).isSameAs(annex5);
        verify(salesBookService).generateReport(1L, 10L, 100L, 2, 5L);

        Annex8PurchaseBookResponse annex8 = mock(Annex8PurchaseBookResponse.class);
        when(purchaseBookService.generateReport(1L, 10L, 100L, 2, 5L)).thenReturn(annex8);
        assertThat(purchaseBookController.getAnnex8(null, 100L, 2, null).getBody()).isSameAs(annex8);
        verify(purchaseBookService).generateReport(1L, 10L, 100L, 2, 5L);

        Annex9CreditNoteResponse annex9 = mock(Annex9CreditNoteResponse.class);
        when(creditNoteRegisterService.generateReport(1L, 10L, 100L, 2, 5L)).thenReturn(annex9);
        assertThat(creditNoteRegisterController.getAnnex9(null, 100L, 2, null).getBody()).isSameAs(annex9);
        verify(creditNoteRegisterService).generateReport(1L, 10L, 100L, 2, 5L);

        VatReturnResponse vatReturn = mock(VatReturnResponse.class);
        when(vatReturnService.compute(1L, 10L, 100L, 2, 5L)).thenReturn(vatReturn);
        assertThat(vatReturnController.get(null, 100L, 2, null).getBody()).isSameAs(vatReturn);
        verify(vatReturnService).compute(1L, 10L, 100L, 2, 5L);

        TdsRegisterResponse tds = mock(TdsRegisterResponse.class);
        when(tdsRegisterService.generateReport(1L, 10L, 100L, 2, null, null, null, 5L)).thenReturn(tds);
        assertThat(tdsRegisterController.getTdsRegister(null, 100L, 2, null, null, null, null).getBody()).isSameAs(tds);
        verify(tdsRegisterService).generateReport(1L, 10L, 100L, 2, null, null, null, 5L);

        LocalDate asOf = LocalDate.of(2026, 4, 1);
        AgedReceivablesResponse ar = mock(AgedReceivablesResponse.class);
        when(agedReportService.generateAgedReceivables(1L, 10L, asOf, 5L)).thenReturn(ar);
        assertThat(agedReportController.getAgedReceivables(null, asOf, null).getBody()).isSameAs(ar);
        verify(agedReportService).generateAgedReceivables(1L, 10L, asOf, 5L);

        AgedPayablesResponse ap = mock(AgedPayablesResponse.class);
        when(agedReportService.generateAgedPayables(1L, 10L, asOf, 5L)).thenReturn(ap);
        assertThat(agedReportController.getAgedPayables(null, asOf, null).getBody()).isSameAs(ap);
        verify(agedReportService).generateAgedPayables(1L, 10L, asOf, 5L);
    }

    @Test
    void standaloneFallbackRejectsMissingBranchWhenGuardIsNotInjected() {
        BranchContext.clear();
        assertThatThrownBy(() -> ReportBranchSupport.resolveStrictBranch(null, null))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void consolidatedViewRejectedForBranchRestrictedUserAndAllowedForAdmin() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        assertThatThrownBy(() -> salesBookController.getAnnex5(null, 100L, 1, null, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> purchaseBookController.getAnnex8(null, 100L, 1, null, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> tdsRegisterController.getTdsRegister(null, 100L, 1, null, null, null, null, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> agedReportController.getAgedReceivables(null, LocalDate.of(2026, 4, 1), null, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        assertThatThrownBy(() -> agedReportController.getAgedPayables(null, LocalDate.of(2026, 4, 1), null, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);

        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L, 9L), true));
        Annex5SalesBookResponse allAnnex5 = mock(Annex5SalesBookResponse.class);
        when(salesBookService.generateReport(1L, 10L, 100L, 2, null)).thenReturn(allAnnex5);
        assertThat(salesBookController.getAnnex5(null, 100L, 2, null, true).getBody()).isSameAs(allAnnex5);
        verify(salesBookService).generateReport(1L, 10L, 100L, 2, null);

        AgedReceivablesResponse allAr = mock(AgedReceivablesResponse.class);
        LocalDate asOf = LocalDate.of(2026, 4, 1);
        when(agedReportService.generateAgedReceivables(1L, 10L, asOf, null)).thenReturn(allAr);
        assertThat(agedReportController.getAgedReceivables(null, asOf, null, true).getBody()).isSameAs(allAr);
        verify(agedReportService).generateAgedReceivables(1L, 10L, asOf, null);
    }
}
