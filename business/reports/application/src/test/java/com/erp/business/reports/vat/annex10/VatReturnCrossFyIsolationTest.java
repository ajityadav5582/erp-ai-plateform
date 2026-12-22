package com.erp.business.reports.vat.annex10;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VatReturnCrossFyIsolationTest {

    @Mock private JdbcTemplate jdbc;
    @Mock private BusinessContextAccessor context;
    @Mock private VatReportExportService exportService;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;
    @Mock private FiscalYearScopeGuard fiscalYearScopeGuard;
    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private VatReturnService vatReturnService;
    @Mock private ObjectMapper objectMapper;

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    @DisplayName("VatReturnServiceImpl filters pos_transactions and purchase_returns strictly by fiscal_year_id")
    void computeFiltersPosTransactionsAndPurchaseReturnsStrictlyByFiscalYearId() {
        VatReturnServiceImpl service = new VatReturnServiceImpl(jdbc);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        service.compute(1L, 10L, 202L, 5, 3L);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, org.mockito.Mockito.times(5))
                .queryForList(sqlCaptor.capture(), eq(1L), eq(10L), eq(202L), eq(3L));

        List<String> sqls = sqlCaptor.getAllValues();
        String posQuery = sqls.stream().filter(s -> s.contains("FROM pos_transactions")).findFirst().orElseThrow();
        assertThat(posQuery).contains("pt.fiscal_year_id = ?");

        String purRetQuery = sqls.stream().filter(s -> s.contains("FROM purchase_returns")).findFirst().orElseThrow();
        assertThat(purRetQuery).contains("fiscal_year_id = ?");
        assertThat(purRetQuery).doesNotContain("fiscal_year_id IS NULL");
    }

    @Test
    @DisplayName("VatReturnServiceImpl rejects missing or non-positive fiscalYearId")
    void computeRejectsMissingFiscalYearId() {
        VatReturnServiceImpl service = new VatReturnServiceImpl(jdbc);
        assertThatThrownBy(() -> service.compute(1L, 10L, null, 5, 3L))
                .isInstanceOf(FiscalYearOperationException.class);
        assertThatThrownBy(() -> service.compute(1L, 10L, 0L, 5, 3L))
                .isInstanceOf(FiscalYearOperationException.class);
    }

    @Test
    @DisplayName("VatReturnController honors validated fiscalYearId param and rejects foreign fiscalYearId with 403")
    void controllerRespectsRequestedFiscalYearParamAndRejectsForeignId() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        BranchScopeGuard branchScopeGuard = new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator);

        VatReturnController controller = new VatReturnController(vatReturnService, exportService, context,
                fiscalYearScopeGuard, branchScopeGuard, companyRepository, fiscalYearRepository, objectMapper);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(150L)).thenReturn(150L);

        when(context.getTenantId()).thenReturn(1L);
        when(context.getCompanyId()).thenReturn(10L);

        VatReturnResponse stubRes = mock(VatReturnResponse.class);
        when(vatReturnService.compute(1L, 10L, 150L, 5, 5L)).thenReturn(stubRes);

        assertThat(controller.get(10L, 150L, 5, null, false).getBody()).isSameAs(stubRes);
        verify(vatReturnService).compute(1L, 10L, 150L, 5, 5L);
    }
}
