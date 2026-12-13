package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementExceptionsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementTrendAnalyticsResponse;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Date;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcurementAnalyticsServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private CurrentBranchProvider currentBranchProvider;
    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;

    private ProcurementAnalyticsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProcurementAnalyticsServiceImpl(jdbc, context);
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsCompanyWideAnalyticsForNonAdminCaller() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        assertThatThrownBy(() -> service.getTrendAnalytics(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 7, 17), LocalDate.of(2026, 9, 16),
                AnalyticsGranularity.BS_MONTH, null, true, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void validatesDateRangeBounds() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        assertThatThrownBy(() -> service.getTrendAnalytics(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 1),
                AnalyticsGranularity.AD_MONTH, null, false, null))
                .isInstanceOf(ValidationException.class);

        assertThatThrownBy(() -> service.getTrendAnalytics(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2024, 1, 1), LocalDate.of(2026, 12, 31),
                AnalyticsGranularity.AD_MONTH, null, false, null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void computesBsMonthSeriesDeltasAndCycleEfficiencyForSelectedBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));

        lenient().when(context.hasPermission(anyString())).thenAnswer(inv -> {
            String perm = inv.getArgument(0, String.class);
            return PurchaseRequisitionPermissions.VIEW.equals(perm)
                    || PurchaseOrderPermissions.VIEW.equals(perm)
                    || ProcurementPermissions.GOODS_RECEIPT_VIEW.equals(perm)
                    || ProcurementPermissions.PURCHASE_INVOICE_VIEW.equals(perm)
                    || ProcurementPermissions.PURCHASE_RETURN_VIEW.equals(perm)
                    || ProcurementPermissions.SUPPLIER_PAYMENT_VIEW.equals(perm);
        });

        LocalDate from = LocalDate.of(2026, 7, 17);
        LocalDate to = LocalDate.of(2026, 9, 16);

        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class)))
                .thenAnswer(inv -> {
                    String sql = inv.getArgument(0, String.class);
                    RowMapper<?> mapper = inv.getArgument(1, RowMapper.class);

                    if (sql.contains("FROM purchase_orders o") && sql.contains("GROUP BY o.order_date")) {
                        ResultSet rsCurr = mockDailyRs(LocalDate.of(2026, 8, 5), "NPR", 2L, "120000.0000");
                        ResultSet rsPrev = mockDailyRs(LocalDate.of(2026, 6, 10), "NPR", 1L, "100000.0000");
                        return List.of(mapper.mapRow(rsPrev, 0), mapper.mapRow(rsCurr, 1));
                    }
                    if (sql.contains("FROM purchase_invoices pi") && sql.contains("GROUP BY pi.invoice_date")) {
                        ResultSet rsCurr = mockDailyRs(LocalDate.of(2026, 8, 20), "NPR", 2L, "110000.0000");
                        ResultSet rsPrev = mockDailyRs(LocalDate.of(2026, 6, 15), "NPR", 1L, "100000.0000");
                        return List.of(mapper.mapRow(rsPrev, 0), mapper.mapRow(rsCurr, 1));
                    }
                    return List.of();
                });

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM purchase_requisitions r") && sql.contains("GROUP BY r.status")) {
                return List.of(
                        Map.of("status", "CONVERTED_TO_PO", "currency", "NPR", "doc_count", 2L, "total_amount", 120000),
                        Map.of("status", "SUBMITTED", "currency", "NPR", "doc_count", 1L, "total_amount", 25000)
                );
            }
            if (sql.contains("r.submitted_at, r.approved_at")) {
                return List.of(Map.of(
                        "submitted_at", Instant.parse("2026-08-01T08:00:00Z"),
                        "approved_at", Instant.parse("2026-08-02T08:00:00Z")
                ));
            }
            if (sql.contains("r.request_date AS start_date, o.order_date AS end_date")) {
                return List.of(Map.of(
                        "start_date", Date.valueOf(LocalDate.of(2026, 8, 1)),
                        "end_date", Date.valueOf(LocalDate.of(2026, 8, 4))
                ));
            }
            if (sql.contains("o.expected_delivery_date AS expected_date")) {
                return List.of(
                        Map.of(
                                "order_date", Date.valueOf(LocalDate.of(2026, 8, 4)),
                                "expected_date", Date.valueOf(LocalDate.of(2026, 8, 10)),
                                "receipt_date", Date.valueOf(LocalDate.of(2026, 8, 8))
                        ),
                        Map.of(
                                "order_date", Date.valueOf(LocalDate.of(2026, 8, 4)),
                                "expected_date", Date.valueOf(LocalDate.of(2026, 8, 10)),
                                "receipt_date", Date.valueOf(LocalDate.of(2026, 8, 12))
                        )
                );
            }
            return List.of();
        });

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM purchase_orders o")) {
                return Map.of("open_count", 3L, "overdue_count", 1L);
            }
            if (sql.contains("FROM purchase_invoices pi")) {
                return Map.of("unpaid_count", 2L, "overdue_count", 1L);
            }
            return Map.of("pending_count", 1L);
        });

        ProcurementTrendAnalyticsResponse resp = service.getTrendAnalytics(
                TENANT_ID, COMPANY_ID, from, to, AnalyticsGranularity.BS_MONTH, null, false, null);

        assertThat(resp.branchId()).isEqualTo(6L);
        assertThat(resp.companyWide()).isFalse();
        assertThat(resp.granularity()).isEqualTo(AnalyticsGranularity.BS_MONTH);
        assertThat(resp.chartCurrency()).isEqualTo("NPR");

        assertThat(resp.kpis().committedPoValue().deltaPercent()).isEqualTo(20.0);
        assertThat(resp.kpis().invoicedSpend().deltaPercent()).isEqualTo(10.0);
        assertThat(resp.kpis().cycleEfficiency().avgApprovalHours()).isEqualTo(24.0);
        assertThat(resp.kpis().cycleEfficiency().avgPrToPoDays()).isEqualTo(3.0);
        assertThat(resp.kpis().cycleEfficiency().avgPoToGrnDays()).isEqualTo(6.0);
        assertThat(resp.kpis().cycleEfficiency().onTimeDeliveryRatePercent()).isEqualTo(50.0);

        // July 17 .. Sep 16 2026 spans BS Shrawan (2083-04) and Bhadra (2083-05)
        assertThat(resp.spendFlowSeries()).isNotEmpty();
        assertThat(resp.spendFlowSeries().get(0).label()).contains("Shrawan");
        assertThat(resp.lifecycleFunnel()).hasSize(6);
    }

    @Test
    void allowsCompanyWideAnalyticsAndExceptionsForAdminEvenWithBranchSelected() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L, 7L), true));
        lenient().when(context.hasPermission(anyString())).thenReturn(true);
        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class)))
                .thenReturn(List.of());

        ProcurementExceptionsResponse exceptions = service.getExceptions(
                TENANT_ID, COMPANY_ID, null, true, 10);

        assertThat(exceptions.companyWide()).isTrue();
        assertThat(exceptions.branchId()).isNull();

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, org.mockito.Mockito.atLeast(4))
                .query(sqlCaptor.capture(), ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class));
        assertThat(sqlCaptor.getAllValues())
                .allSatisfy(sql -> assertThat(sql).doesNotContain("branch_id = ?"));
    }

    private ResultSet mockDailyRs(LocalDate date, String currency, long count, String amount) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        lenient().when(rs.getObject("doc_date")).thenReturn(Date.valueOf(date));
        lenient().when(rs.getString("currency")).thenReturn(currency);
        lenient().when(rs.getLong("doc_count")).thenReturn(count);
        lenient().when(rs.getBigDecimal("total_amount")).thenReturn(new java.math.BigDecimal(amount));
        return rs;
    }
}
