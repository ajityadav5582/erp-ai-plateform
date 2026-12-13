package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosAnalyticsGranularity;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosExceptionsResponse;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosTrendAnalyticsResponse;
import com.erp.business.pos.capability.PosCapabilityService;
import com.erp.business.pos.shared.security.PosRegisterPermissions;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
class PosAnalyticsServiceImplTest {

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

    private PosAnalyticsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PosAnalyticsServiceImpl(jdbc, context, new PosCapabilityService(), companyRepository);
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));

        Company restaurant = mock(Company.class);
        lenient().when(restaurant.getBusinessType()).thenReturn(BusinessType.RESTAURANT);
        lenient().when(companyRepository.findByTenantIdAndId(TENANT_ID, COMPANY_ID))
                .thenReturn(Optional.of(restaurant));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsCompanyWideForNonAdminCaller() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));

        assertThatThrownBy(() -> service.getTrendAnalytics(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                PosAnalyticsGranularity.DAY, null, true, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void computesSalesTrendsHourlyPeaksSplitPaymentMixAndLiveSessionKpis() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L, 7L), true));
        lenient().when(context.hasPermission(anyString())).thenAnswer(inv -> {
            String perm = inv.getArgument(0, String.class);
            return PosTransactionPermissions.POS_TRANSACTION_VIEW.equals(perm)
                    || PosSessionPermissions.POS_SESSION_VIEW.equals(perm)
                    || PosRegisterPermissions.POS_REGISTER_VIEW.equals(perm);
        });

        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("NPR"));

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("pt.cbms_synced = FALSE")) {
                return Map.of("cnt", 2L);
            }
            if (sql.contains("FROM pos_sessions ps")) {
                return Map.of("cnt", 3L, "live_sales", new BigDecimal("18500.00"));
            }
            return Map.of();
        });

        LocalDate prevDay = LocalDate.of(2026, 11, 25);
        LocalDate currDay = LocalDate.of(2026, 12, 2);
        Instant noon = Instant.parse("2026-12-02T06:30:00Z");

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("COALESCE(SUM(pt.subtotal_amount), 0)")) {
                return List.of(
                        Map.of(
                                "transaction_date", Date.valueOf(prevDay),
                                "status", "COMPLETED",
                                "tx_count", 2L,
                                "subtotal_sum", new BigDecimal("2000.00"),
                                "discount_sum", new BigDecimal("0.00"),
                                "vat_sum", new BigDecimal("260.00"),
                                "total_sum", new BigDecimal("2000.00")
                        ),
                        Map.of(
                                "transaction_date", Date.valueOf(currDay),
                                "status", "COMPLETED",
                                "tx_count", 4L,
                                "subtotal_sum", new BigDecimal("5000.00"),
                                "discount_sum", new BigDecimal("500.00"),
                                "vat_sum", new BigDecimal("585.00"),
                                "total_sum", new BigDecimal("4500.00")
                        ),
                        Map.of(
                                "transaction_date", Date.valueOf(currDay),
                                "status", "CREDIT_NOTE",
                                "tx_count", 1L,
                                "subtotal_sum", new BigDecimal("500.00"),
                                "discount_sum", new BigDecimal("0.00"),
                                "vat_sum", new BigDecimal("65.00"),
                                "total_sum", new BigDecimal("500.00")
                        ),
                        Map.of(
                                "transaction_date", Date.valueOf(currDay),
                                "status", "VOIDED",
                                "tx_count", 1L,
                                "subtotal_sum", new BigDecimal("300.00"),
                                "discount_sum", new BigDecimal("0.00"),
                                "vat_sum", new BigDecimal("0.00"),
                                "total_sum", new BigDecimal("300.00")
                        )
                );
            }
            if (sql.contains("GROUP BY pt.transaction_date, pt.status")) {
                return List.of(
                        Map.of(
                                "transaction_date", Date.valueOf(currDay),
                                "status", "COMPLETED",
                                "tx_count", 4L,
                                "discount_sum", new BigDecimal("500.00"),
                                "vat_sum", new BigDecimal("585.00"),
                                "total_sum", new BigDecimal("4500.00")
                        ),
                        Map.of(
                                "transaction_date", Date.valueOf(currDay),
                                "status", "CREDIT_NOTE",
                                "tx_count", 1L,
                                "discount_sum", new BigDecimal("0.00"),
                                "vat_sum", new BigDecimal("65.00"),
                                "total_sum", new BigDecimal("500.00")
                        )
                );
            }
            if (sql.contains("pt.completed_at IS NOT NULL")) {
                return List.of(
                        Map.of("completed_at", Timestamp.from(noon), "status", "COMPLETED", "total_amount", new BigDecimal("4500.00")),
                        Map.of("completed_at", Timestamp.from(noon), "status", "CREDIT_NOTE", "total_amount", new BigDecimal("500.00"))
                );
            }
            if (sql.contains("pt.split_cash_amount")) {
                return List.of(
                        Map.of(
                                "method", "CARD",
                                "total_amount", new BigDecimal("2500.00"),
                                "split_cash_amount", BigDecimal.ZERO,
                                "split_digital_amount", BigDecimal.ZERO
                        ),
                        Map.of(
                                "method", "SPLIT",
                                "total_amount", new BigDecimal("2000.00"),
                                "split_cash_amount", new BigDecimal("1200.00"),
                                "split_digital_amount", new BigDecimal("800.00")
                        )
                );
            }
            return List.of();
        });

        PosTrendAnalyticsResponse res = service.getTrendAnalytics(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                PosAnalyticsGranularity.DAY, null, true, null);

        assertThat(res.companyWide()).isTrue();
        assertThat(res.branchId()).isNull();
        assertThat(res.businessType()).isEqualTo("RESTAURANT");
        assertThat(res.authorizedSections().hospitality()).isTrue();

        // Net sales = 4500 - 500 = 4000 vs prev 2000 (+100%)
        assertThat(res.kpis().netSales().currentValue()).isEqualByComparingTo("4000.0000");
        assertThat(res.kpis().netSales().deltaPercent()).isEqualTo(100.0);
        assertThat(res.kpis().grossSales().currentValue()).isEqualByComparingTo("4500.0000");
        assertThat(res.kpis().completedBills().currentValue()).isEqualByComparingTo("4.0000");
        assertThat(res.kpis().averageTicketValue().currentValue()).isEqualByComparingTo("1125.0000");
        assertThat(res.kpis().discountRatePercent()).isEqualTo(10.0); // 500 / 5000
        assertThat(res.kpis().voidRatePercent()).isEqualTo(20.0); // 1 / (4 + 1)
        assertThat(res.kpis().returnRatePercent()).isEqualTo(20.0); // 1 / (4 + 1)
        assertThat(res.kpis().activeOpenSessionsCount()).isEqualTo(3L);
        assertThat(res.kpis().liveOpenSessionsGrossSales()).isEqualByComparingTo("18500.0000");
        assertThat(res.kpis().cbmsPendingCount()).isEqualTo(2L);

        assertThat(res.salesTrendSeries()).hasSize(7);
        assertThat(res.hourlyPeakSeries()).hasSize(24);
        assertThat(res.paymentMix())
                .extracting(PosAnalyticsDtoRow -> PosAnalyticsDtoRow.paymentMethod())
                .containsExactly("CARD", "CASH", "DIGITAL_WALLET");
    }

    @Test
    void loadsOperationalExceptionsWithinSelectedBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));
        lenient().when(context.hasPermission(anyString())).thenReturn(true);

        Instant now = Instant.now();
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("pt.cbms_synced = FALSE")) {
                return List.of(Map.of(
                        "id", 11L,
                        "transaction_number", "POS-100",
                        "transaction_date", Date.valueOf(LocalDate.of(2026, 12, 6)),
                        "completed_at", Timestamp.from(now),
                        "total_amount", new BigDecimal("1200.00"),
                        "cbms_retry_count", 2,
                        "cbms_response", "Timeout"
                ));
            }
            if (sql.contains("ABS(ps.cash_variance) > 0")) {
                return List.of(Map.of(
                        "id", 21L,
                        "session_number", "SES-21",
                        "register_name", "Counter 1",
                        "cashier_name", "Sita",
                        "closed_at", Timestamp.from(now),
                        "expected_cash", new BigDecimal("5000.00"),
                        "closing_cash_amount", new BigDecimal("4850.00"),
                        "cash_variance", new BigDecimal("-150.00")
                ));
            }
            if (sql.contains("ps.status = 'OPEN'")) {
                return List.of(Map.of(
                        "id", 22L,
                        "session_number", "SES-22",
                        "register_name", "Counter 2",
                        "cashier_name", "Hari",
                        "opened_at", Timestamp.from(now.minus(20, ChronoUnit.HOURS)),
                        "gross_sales", new BigDecimal("3500.00")
                ));
            }
            if (sql.contains("pt.status IN ('VOIDED', 'CREDIT_NOTE')")) {
                return List.of(Map.of(
                        "id", 12L,
                        "transaction_number", "CN-01",
                        "status", "CREDIT_NOTE",
                        "transaction_date", Date.valueOf(LocalDate.of(2026, 12, 6)),
                        "cashier_name", "Ram",
                        "void_reason", "Customer return",
                        "total_amount", new BigDecimal("600.00")
                ));
            }
            return List.of();
        });

        PosExceptionsResponse ex = service.getExceptions(TENANT_ID, COMPANY_ID, null, false, 10);

        assertThat(ex.branchId()).isEqualTo(6L);
        assertThat(ex.cbmsPending()).hasSize(1);
        assertThat(ex.cashVariances()).hasSize(1);
        assertThat(ex.staleSessions()).hasSize(1);
        assertThat(ex.staleSessions().get(0).openHours()).isGreaterThanOrEqualTo(19L);
        assertThat(ex.recentVoidsAndReturns()).hasSize(1);
    }
}
