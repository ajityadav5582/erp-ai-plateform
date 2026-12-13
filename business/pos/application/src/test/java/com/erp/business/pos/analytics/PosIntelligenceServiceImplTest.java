package com.erp.business.pos.analytics;

import com.erp.business.inventory.interfaces.stock.StockBalanceService;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.PosIntelligenceResponse;
import com.erp.business.pos.capability.PosCapabilityService;
import com.erp.business.pos.shared.security.PosSessionPermissions;
import com.erp.business.pos.shared.security.PosTransactionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosIntelligenceServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private CurrentBranchProvider currentBranchProvider;
    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;
    @Mock
    private StockBalanceService stockBalanceService;

    private PosIntelligenceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PosIntelligenceServiceImpl(jdbc, context, new PosCapabilityService(), companyRepository);
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
        service.setStockBalanceService(stockBalanceService);

        Company grocery = mock(Company.class);
        lenient().when(grocery.getBusinessType()).thenReturn(BusinessType.GROCERY);
        lenient().when(companyRepository.findByTenantIdAndId(TENANT_ID, COMPANY_ID))
                .thenReturn(Optional.of(grocery));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsCompanyWideForNonAdminCaller() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));

        assertThatThrownBy(() -> service.getIntelligence(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10),
                null, true, null, 10))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void computesForecastSeasonalityBranchVelocityShrinkageAndStockoutRisks() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));
        lenient().when(context.hasPermission(anyString())).thenAnswer(inv -> {
            String perm = inv.getArgument(0, String.class);
            return PosTransactionPermissions.POS_TRANSACTION_VIEW.equals(perm)
                    || PosSessionPermissions.POS_SESSION_VIEW.equals(perm);
        });

        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("NPR"));

        LocalDate prevDate = LocalDate.of(2026, 11, 25);
        LocalDate currDate = LocalDate.of(2026, 12, 5);
        Timestamp offHoursTs = Timestamp.from(
                LocalDateTime.of(2026, 12, 5, 2, 15).atZone(ZoneId.systemDefault()).toInstant());
        Timestamp normalTs = Timestamp.from(
                LocalDateTime.of(2026, 12, 5, 14, 0).atZone(ZoneId.systemDefault()).toInstant());

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("GROUP BY pt.transaction_date, pt.status")) {
                return List.of(
                        Map.of("transaction_date", Date.valueOf(prevDate), "status", "COMPLETED",
                                "tx_count", 2L, "amt", new BigDecimal("5000.00")),
                        Map.of("transaction_date", Date.valueOf(currDate), "status", "COMPLETED",
                                "tx_count", 4L, "amt", new BigDecimal("10000.00"))
                );
            }
            if (sql.contains("GROUP BY pt.branch_id, pt.status")) {
                return List.of(
                        Map.of("branch_id", 6L, "status", "COMPLETED", "cnt", 4L, "amt", new BigDecimal("10000.00")),
                        Map.of("branch_id", 6L, "status", "VOIDED", "cnt", 1L, "amt", new BigDecimal("500.00"))
                );
            }
            if (sql.contains("pt.cbms_synced = FALSE")) {
                return List.of(Map.of("branch_id", 6L, "cnt", 1L));
            }
            if (sql.contains("pt.split_digital_amount")) {
                return List.of(
                        Map.ofEntries(
                                Map.entry("id", 1L),
                                Map.entry("transaction_number", "POS-001"),
                                Map.entry("transaction_date", Date.valueOf(prevDate)),
                                Map.entry("completed_at", normalTs),
                                Map.entry("status", "COMPLETED"),
                                Map.entry("cashier_id", "u1"),
                                Map.entry("cashier_name", "Ramesh"),
                                Map.entry("payment_method", "DIGITAL_WALLET"),
                                Map.entry("subtotal_amount", new BigDecimal("5000.00")),
                                Map.entry("discount_amount", BigDecimal.ZERO),
                                Map.entry("total_amount", new BigDecimal("5000.00")),
                                Map.entry("split_cash_amount", BigDecimal.ZERO),
                                Map.entry("split_digital_amount", BigDecimal.ZERO)
                        ),
                        Map.ofEntries(
                                Map.entry("id", 2L),
                                Map.entry("transaction_number", "POS-010"),
                                Map.entry("transaction_date", Date.valueOf(currDate)),
                                Map.entry("completed_at", offHoursTs),
                                Map.entry("status", "COMPLETED"),
                                Map.entry("cashier_id", "u1"),
                                Map.entry("cashier_name", "Ramesh"),
                                Map.entry("payment_method", "CASH"),
                                Map.entry("subtotal_amount", new BigDecimal("6000.00")),
                                Map.entry("discount_amount", new BigDecimal("2400.00")),
                                Map.entry("total_amount", new BigDecimal("3600.00")),
                                Map.entry("split_cash_amount", BigDecimal.ZERO),
                                Map.entry("split_digital_amount", BigDecimal.ZERO)
                        ),
                        Map.ofEntries(
                                Map.entry("id", 3L),
                                Map.entry("transaction_number", "POS-011"),
                                Map.entry("transaction_date", Date.valueOf(currDate)),
                                Map.entry("completed_at", offHoursTs),
                                Map.entry("status", "COMPLETED"),
                                Map.entry("cashier_id", "u1"),
                                Map.entry("cashier_name", "Ramesh"),
                                Map.entry("payment_method", "CASH"),
                                Map.entry("subtotal_amount", new BigDecimal("6400.00")),
                                Map.entry("discount_amount", BigDecimal.ZERO),
                                Map.entry("total_amount", new BigDecimal("6400.00")),
                                Map.entry("split_cash_amount", BigDecimal.ZERO),
                                Map.entry("split_digital_amount", BigDecimal.ZERO)
                        ),
                        Map.ofEntries(
                                Map.entry("id", 4L),
                                Map.entry("transaction_number", "POS-012"),
                                Map.entry("transaction_date", Date.valueOf(currDate)),
                                Map.entry("completed_at", normalTs),
                                Map.entry("status", "VOIDED"),
                                Map.entry("cashier_id", "u1"),
                                Map.entry("cashier_name", "Ramesh"),
                                Map.entry("payment_method", "CASH"),
                                Map.entry("subtotal_amount", BigDecimal.ZERO),
                                Map.entry("discount_amount", BigDecimal.ZERO),
                                Map.entry("total_amount", new BigDecimal("500.00")),
                                Map.entry("split_cash_amount", BigDecimal.ZERO),
                                Map.entry("split_digital_amount", BigDecimal.ZERO)
                        ),
                        Map.ofEntries(
                                Map.entry("id", 5L),
                                Map.entry("transaction_number", "POS-013"),
                                Map.entry("transaction_date", Date.valueOf(currDate)),
                                Map.entry("completed_at", normalTs),
                                Map.entry("status", "CREDIT_NOTE"),
                                Map.entry("cashier_id", "u1"),
                                Map.entry("cashier_name", "Ramesh"),
                                Map.entry("payment_method", "CASH"),
                                Map.entry("subtotal_amount", BigDecimal.ZERO),
                                Map.entry("discount_amount", BigDecimal.ZERO),
                                Map.entry("total_amount", new BigDecimal("400.00")),
                                Map.entry("split_cash_amount", BigDecimal.ZERO),
                                Map.entry("split_digital_amount", BigDecimal.ZERO)
                        )
                );
            }
            if (sql.contains("ABS(ps.cash_variance) >=")) {
                return List.of(Map.of(
                        "id", 90L, "session_number", "SES-90", "register_name", "Counter 1",
                        "cashier_name", "Ramesh", "closed_at", normalTs, "cash_variance", new BigDecimal("-650.00")
                ));
            }
            if (sql.contains("GROUP BY pt.warehouse_id, ptl.item_id")) {
                return List.of(Map.of(
                        "warehouse_id", 10L,
                        "warehouse_name", "Main Retail WH",
                        "item_id", 701L,
                        "item_code", "RICE-5K",
                        "item_name", "Basmati Rice 5kg",
                        "uom_code", "BAG",
                        "qty_sold", new BigDecimal("50")
                ));
            }
            return List.of();
        });

        StockBalanceService.StockBalanceResponse riceStock = mock(StockBalanceService.StockBalanceResponse.class);
        when(riceStock.getItemId()).thenReturn(701L);
        when(riceStock.getAvailableQuantity()).thenReturn(new BigDecimal("10"));
        when(riceStock.getReorderLevel()).thenReturn(new BigDecimal("15"));
        when(stockBalanceService.findByWarehouse(10L)).thenReturn(List.of(riceStock));

        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 10);
        PosIntelligenceResponse res = service.getIntelligence(
                TENANT_ID, COMPANY_ID, from, to, null, false, null, 10);

        assertThat(res.branchId()).isEqualTo(6L);
        assertThat(res.forecast().authorized()).isTrue();
        assertThat(res.forecast().windowDays()).isEqualTo(10L);
        assertThat(res.forecast().currentDailyRunRate()).isEqualByComparingTo("1000.0000");
        assertThat(res.forecast().previousDailyRunRate()).isEqualByComparingTo("500.0000");
        assertThat(res.forecast().runRateDeltaPercent()).isEqualTo(100.0);
        assertThat(res.forecast().projectedNext7DaysSales()).isEqualByComparingTo("7000.0000");
        assertThat(res.forecast().projectedNext30DaysSales()).isEqualByComparingTo("30000.0000");
        assertThat(res.forecast().dayOfWeekPattern()).hasSize(7);

        assertThat(res.branchVelocities()).hasSize(1);
        assertThat(res.branchVelocities().get(0).cbmsPendingCount()).isEqualTo(1L);

        assertThat(res.shrinkageAlerts())
                .extracting(a -> a.alertType())
                .containsExactlyInAnyOrder(
                        "EXCESSIVE_DISCOUNT",
                        "CASHIER_HIGH_VOID",
                        "OFF_HOURS_ACTIVITY",
                        "DIGITAL_SHARE_DROP",
                        "CASH_DRAWER_VARIANCE"
                );

        assertThat(res.stockoutRisks()).hasSize(1);
        assertThat(res.stockoutRisks().get(0).itemCode()).isEqualTo("RICE-5K");
        assertThat(res.stockoutRisks().get(0).daysOfCover()).isEqualTo(2.0);
        assertThat(res.stockoutRisks().get(0).severity()).isEqualTo("CRITICAL");
    }
}
