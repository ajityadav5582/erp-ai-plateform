package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.ProcurementIntelligenceResponse;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcurementIntelligenceServiceImplTest {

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

    private ProcurementIntelligenceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProcurementIntelligenceServiceImpl(jdbc, context);
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsCompanyWideIntelligenceForNonAdmin() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        assertThatThrownBy(() -> service.getIntelligence(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                null, true, null, 10))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void computesForecastBurnRatesPriceCreepLeadDriftAndInsightAlerts() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));
        lenient().when(context.hasPermission(anyString())).thenAnswer(inv -> {
            String perm = inv.getArgument(0, String.class);
            return PurchaseRequisitionPermissions.VIEW.equals(perm)
                    || PurchaseOrderPermissions.VIEW.equals(perm)
                    || ProcurementPermissions.GOODS_RECEIPT_VIEW.equals(perm)
                    || ProcurementPermissions.PURCHASE_INVOICE_VIEW.equals(perm);
        });

        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("NPR"));

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("current_spend")) {
                return Map.of(
                        "current_spend", new BigDecimal("30000.00"),
                        "prev_spend", new BigDecimal("15000.00"));
            }
            if (sql.contains("unpaid_ap")) {
                return Map.of("unpaid_ap", new BigDecimal("12000.00"));
            }
            if (sql.contains("open_po")) {
                return Map.of("open_po", new BigDecimal("8000.00"));
            }
            return Map.of();
        });

        LocalDate prevDate = LocalDate.of(2026, 10, 15);
        LocalDate currDate = LocalDate.of(2026, 11, 10);

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("approved_amt")) {
                return List.of(Map.of("branch_id", 6L, "approved_amt", new BigDecimal("60000.00")));
            }
            if (sql.contains("ordered_amt")) {
                return List.of(Map.of("branch_id", 6L, "ordered_amt", new BigDecimal("45000.00")));
            }
            if (sql.contains("billed_amt")) {
                return List.of(Map.of("branch_id", 6L, "billed_amt", new BigDecimal("30000.00")));
            }
            if (sql.contains("FROM purchase_invoice_lines pil")) {
                return List.of(
                        Map.of(
                                "item_id", 101L,
                                "item_code", "RM-101",
                                "item_name", "Steel Rod",
                                "uom_code", "KG",
                                "invoice_date", Date.valueOf(prevDate),
                                "supplier_name", "Everest Steel",
                                "quantity", new BigDecimal("10.0000"),
                                "line_amount", new BigDecimal("1000.00")
                        ),
                        Map.of(
                                "item_id", 101L,
                                "item_code", "RM-101",
                                "item_name", "Steel Rod",
                                "uom_code", "KG",
                                "invoice_date", Date.valueOf(currDate),
                                "supplier_name", "Everest Steel",
                                "quantity", new BigDecimal("20.0000"),
                                "line_amount", new BigDecimal("2400.00")
                        )
                );
            }
            if (sql.contains("FROM goods_receipts gr")) {
                return List.of(
                        Map.of(
                                "supplier_id", 55L,
                                "supplier_name", "Everest Steel",
                                "order_date", Date.valueOf(LocalDate.of(2026, 10, 10)),
                                "expected_delivery_date", Date.valueOf(LocalDate.of(2026, 10, 15)),
                                "receipt_date", Date.valueOf(LocalDate.of(2026, 10, 12))
                        ),
                        Map.of(
                                "supplier_id", 55L,
                                "supplier_name", "Everest Steel",
                                "order_date", Date.valueOf(LocalDate.of(2026, 11, 1)),
                                "expected_delivery_date", Date.valueOf(LocalDate.of(2026, 11, 4)),
                                "receipt_date", Date.valueOf(LocalDate.of(2026, 11, 9))
                        )
                );
            }
            if (sql.contains("pi.invoice_type")) {
                return List.of(
                        Map.of(
                                "id", 1L,
                                "invoice_number", "PI-001",
                                "invoice_date", Date.valueOf(currDate),
                                "invoice_type", "DIRECT",
                                "supplier_id", 55L,
                                "supplier_name", "Everest Steel",
                                "total_amount", new BigDecimal("16000.00")
                        ),
                        Map.of(
                                "id", 2L,
                                "invoice_number", "PI-002",
                                "invoice_date", Date.valueOf(currDate),
                                "invoice_type", "DIRECT",
                                "supplier_id", 55L,
                                "supplier_name", "Everest Steel",
                                "total_amount", new BigDecimal("1000.00")
                        ),
                        Map.of(
                                "id", 3L,
                                "invoice_number", "PI-003",
                                "invoice_date", Date.valueOf(currDate),
                                "invoice_type", "PO_MATCHED",
                                "supplier_id", 56L,
                                "supplier_name", "Local Traders",
                                "total_amount", new BigDecimal("1000.00")
                        ),
                        Map.of(
                                "id", 4L,
                                "invoice_number", "PI-004",
                                "invoice_date", Date.valueOf(currDate),
                                "invoice_type", "PO_MATCHED",
                                "supplier_id", 56L,
                                "supplier_name", "Local Traders",
                                "total_amount", new BigDecimal("1000.00")
                        ),
                        Map.of(
                                "id", 5L,
                                "invoice_number", "PI-005",
                                "invoice_date", Date.valueOf(currDate),
                                "invoice_type", "PO_MATCHED",
                                "supplier_id", 56L,
                                "supplier_name", "Local Traders",
                                "total_amount", new BigDecimal("1000.00")
                        )
                );
            }
            return List.of();
        });

        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        ProcurementIntelligenceResponse res = service.getIntelligence(
                TENANT_ID, COMPANY_ID, from, to, null, false, null, 10);

        assertThat(res.branchId()).isEqualTo(6L);
        assertThat(res.companyWide()).isFalse();
        assertThat(res.chartCurrency()).isEqualTo("NPR");

        // Forecast: 30,000 / 30 days = 1,000/day (+100% vs 500/day prev), 30d=30,000, 90d=90,000, cash=20,000
        assertThat(res.forecast().authorized()).isTrue();
        assertThat(res.forecast().windowDays()).isEqualTo(30L);
        assertThat(res.forecast().currentDailyRunRate()).isEqualByComparingTo("1000.0000");
        assertThat(res.forecast().previousDailyRunRate()).isEqualByComparingTo("500.0000");
        assertThat(res.forecast().runRateDeltaPercent()).isEqualTo(100.0);
        assertThat(res.forecast().projectedNext30DaysSpend()).isEqualByComparingTo("30000.0000");
        assertThat(res.forecast().projectedNext90DaysSpend()).isEqualByComparingTo("90000.0000");
        assertThat(res.forecast().nearTermCashCommitment()).isEqualByComparingTo("20000.0000");

        // Branch burn rate: 30,000 billed / 60,000 approved = 50%
        assertThat(res.branchBurnRates()).hasSize(1);
        assertThat(res.branchBurnRates().get(0).branchId()).isEqualTo(6L);
        assertThat(res.branchBurnRates().get(0).demandUtilizationPercent()).isEqualTo(50.0);

        // Price creep: 100 -> 120 (+20%, HIGH), impact = 20 * 20 = 400
        assertThat(res.priceCreepAlerts()).hasSize(1);
        assertThat(res.priceCreepAlerts().get(0).itemCode()).isEqualTo("RM-101");
        assertThat(res.priceCreepAlerts().get(0).changePercent()).isEqualTo(20.0);
        assertThat(res.priceCreepAlerts().get(0).estimatedCostImpact()).isEqualByComparingTo("400.0000");
        assertThat(res.priceCreepAlerts().get(0).severity()).isEqualTo("HIGH");

        // Lead time drift: prev 2d -> curr 8d (+6d drift, 0% OTD, HIGH)
        assertThat(res.leadTimeDriftAlerts()).hasSize(1);
        assertThat(res.leadTimeDriftAlerts().get(0).supplierName()).isEqualTo("Everest Steel");
        assertThat(res.leadTimeDriftAlerts().get(0).driftDays()).isEqualTo(6.0);
        assertThat(res.leadTimeDriftAlerts().get(0).currentOtdPercent()).isEqualTo(0.0);
        assertThat(res.leadTimeDriftAlerts().get(0).severity()).isEqualTo("HIGH");

        // Insights: DIRECT_SPEND_HIGH (85%), SUPPLIER_CONCENTRATION (85%), SPEND_SPIKE (PI-001 4.0x)
        assertThat(res.insightAlerts())
                .extracting(ProcurementIntelligenceResponse -> ProcurementIntelligenceResponse.alertType())
                .containsExactlyInAnyOrder("DIRECT_SPEND_HIGH", "SUPPLIER_CONCENTRATION", "SPEND_SPIKE");
    }
}
