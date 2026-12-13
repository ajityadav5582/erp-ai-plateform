package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.dto.PosBreakdownDto.PosBreakdownsResponse;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosBreakdownServiceImplTest {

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

    private PosBreakdownServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PosBreakdownServiceImpl(jdbc, context, new PosCapabilityService(), companyRepository);
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
        lenient().when(context.hasPermission(anyString())).thenAnswer(inv -> {
            String perm = inv.getArgument(0, String.class);
            return PosTransactionPermissions.POS_TRANSACTION_VIEW.equals(perm)
                    || PosSessionPermissions.POS_SESSION_VIEW.equals(perm)
                    || PosRegisterPermissions.POS_REGISTER_VIEW.equals(perm);
        });
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsCompanyWideForNonAdminCaller() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));

        assertThatThrownBy(() -> service.getBreakdowns(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                null, true, null, 10))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void loadsHospitalityLensItemsRegistersCashiersAndBranchesForHotel() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L, 7L), true));
        Company hotel = mock(Company.class);
        when(hotel.getBusinessType()).thenReturn(BusinessType.HOTEL);
        when(companyRepository.findByTenantIdAndId(TENANT_ID, COMPANY_ID)).thenReturn(Optional.of(hotel));

        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("NPR"));

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("AS gross")) {
                return Map.of("gross", new BigDecimal("25000.00"), "ret", new BigDecimal("1000.00"));
            }
            if (sql.contains("tax_cnt")) {
                return Map.of(
                        "tax_cnt", 8L, "tax_amt", new BigDecimal("20000.00"),
                        "nontax_cnt", 2L, "nontax_amt", new BigDecimal("5000.00"),
                        "cred_cnt", 1L, "cred_amt", new BigDecimal("2500.00")
                );
            }
            if (sql.contains("avg_mins")) {
                return Map.of("closed_cnt", 6L, "avg_mins", 44.5);
            }
            if (sql.contains("ROOM_CHARGE")) {
                return Map.of("cnt", 3L, "amt", new BigDecimal("7200.00"), "rooms", 2L);
            }
            return Map.of();
        });

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("SUM(ptl.quantity)")) {
                return List.of(Map.of(
                        "item_id", 301L,
                        "item_code", "MOMO-1",
                        "item_name", "Chicken Momo",
                        "uom_code", "PLT",
                        "units_sold", new BigDecimal("40"),
                        "bill_count", 10L,
                        "gross_rev", new BigDecimal("12000.00"),
                        "avg_disc", 5.0,
                        "scanned_lines", 0L,
                        "total_lines", 10L
                ));
            }
            if (sql.contains("FROM pos_registers pr")) {
                return List.of(Map.of(
                        "id", 1L, "register_code", "REG-01", "register_name", "Main Bar POS",
                        "branch_id", 6L, "warehouse_name", "Kitchen WH", "status", "ACTIVE", "current_session_id", 10L
                ));
            }
            if (sql.contains("GROUP BY pt.register_id, pt.status")) {
                return List.of(Map.of("register_id", 1L, "status", "COMPLETED", "cnt", 10L, "amt", new BigDecimal("25000.00")));
            }
            if (sql.contains("GROUP BY pt.cashier_id, pt.status")) {
                return List.of(Map.of(
                        "cashier_id", "u1", "cashier_name", "Anil", "status", "COMPLETED",
                        "cnt", 10L, "amt", new BigDecimal("25000.00"), "disc", new BigDecimal("500.00")
                ));
            }
            if (sql.contains("GROUP BY ps.cashier_id")) {
                return List.of(Map.of(
                        "cashier_id", "u1", "cashier_name", "Anil", "sess_cnt", 2L, "var_sum", new BigDecimal("-20.00")
                ));
            }
            if (sql.contains("GROUP BY pt.branch_id, pt.status")) {
                return List.of(Map.of("branch_id", 6L, "status", "COMPLETED", "cnt", 10L, "amt", new BigDecimal("25000.00")));
            }
            if (sql.contains("pt.order_type")) {
                return List.of(
                        Map.of("channel", "DINE_IN", "cnt", 7L, "sales_amt", new BigDecimal("18000.00"),
                                "svc_amt", new BigDecimal("1800.00"), "del_amt", BigDecimal.ZERO),
                        Map.of("channel", "DELIVERY", "cnt", 3L, "sales_amt", new BigDecimal("7000.00"),
                                "svc_amt", BigDecimal.ZERO, "del_amt", new BigDecimal("300.00"))
                );
            }
            if (sql.contains("pt.delivery_partner")) {
                return List.of(Map.of("delivery_partner", "Foodmandu", "cnt", 3L, "amt", new BigDecimal("7000.00")));
            }
            if (sql.contains("FROM pos_tables ptb")) {
                return List.of(
                        Map.of("status", "FREE", "cnt", 4L, "seats", 16L),
                        Map.of("status", "OCCUPIED", "cnt", 2L, "seats", 8L)
                );
            }
            if (sql.contains("FROM pos_kitchen_order_lines pkol")) {
                return List.of(Map.of(
                        "station", "KITCHEN", "line_cnt", 14L, "qty_sum", new BigDecimal("32"),
                        "mod_rev", new BigDecimal("450.00"), "active_cnt", 2L
                ));
            }
            if (sql.contains("FROM pos_kitchen_orders pko")) {
                return List.of(Map.of("waiter", "Bikash", "kot_cnt", 9L, "served_cnt", 8L, "cancel_cnt", 0L));
            }
            return List.of();
        });

        PosBreakdownsResponse res = service.getBreakdowns(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                null, true, null, 10);

        assertThat(res.businessType()).isEqualTo("HOTEL");
        assertThat(res.authorizedSections().hospitality()).isTrue();
        assertThat(res.totalNetSales()).isEqualByComparingTo("24000.0000");
        assertThat(res.topItems()).hasSize(1);
        assertThat(res.registers()).hasSize(1);
        assertThat(res.cashiers()).hasSize(1);
        assertThat(res.branches()).hasSize(1);
        assertThat(res.taxAndCredit().taxInvoiceCount()).isEqualTo(8L);

        // Hospitality lens populated, counterRetail null
        assertThat(res.hospitality()).isNotNull();
        assertThat(res.counterRetail()).isNull();
        assertThat(res.hospitality().channels()).hasSize(2);
        assertThat(res.hospitality().tableFloor().avgDiningMinutes()).isEqualTo(44.5);
        assertThat(res.hospitality().kitchenStations().get(0).station()).isEqualTo("KITCHEN");
        assertThat(res.hospitality().hotelRoomCharges().roomChargeAmount()).isEqualByComparingTo("7200.0000");
    }

    @Test
    void loadsCounterRetailLensForPharmacyCompany() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));
        Company pharmacy = mock(Company.class);
        when(pharmacy.getBusinessType()).thenReturn(BusinessType.PHARMACY);
        when(companyRepository.findByTenantIdAndId(TENANT_ID, COMPANY_ID)).thenReturn(Optional.of(pharmacy));

        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("NPR"));

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("AS gross")) {
                return Map.of("gross", new BigDecimal("10000.00"), "ret", new BigDecimal("400.00"));
            }
            if (sql.contains("tax_cnt")) {
                return Map.of(
                        "tax_cnt", 5L, "tax_amt", new BigDecimal("6000.00"),
                        "nontax_cnt", 5L, "nontax_amt", new BigDecimal("4000.00"),
                        "cred_cnt", 0L, "cred_amt", BigDecimal.ZERO
                );
            }
            if (sql.contains("scanned_lines")) {
                return Map.of(
                        "bill_cnt", 10L, "single_cnt", 3L, "multi_cnt", 7L,
                        "total_lines", 25L, "total_units", new BigDecimal("40"),
                        "scanned_lines", 20L, "manual_lines", 5L
                );
            }
            if (sql.contains("parked_cnt")) {
                return Map.of("parked_cnt", 2L);
            }
            return Map.of();
        });
        when(jdbc.queryForMap(anyString(), anyLong(), anyLong())).thenReturn(Map.of("cnt", 18L));
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("pt.status IN ('CREDIT_NOTE', 'VOIDED')")) {
                return List.of(Map.of(
                        "item_id", 401L, "item_code", "MED-401", "item_name", "Amoxicillin 500mg",
                        "ret_qty", new BigDecimal("2"), "ret_amt", new BigDecimal("400.00"), "evt_cnt", 1L
                ));
            }
            return List.of();
        });

        PosBreakdownsResponse res = service.getBreakdowns(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                null, false, null, 10);

        assertThat(res.businessType()).isEqualTo("PHARMACY");
        assertThat(res.authorizedSections().hospitality()).isFalse();
        assertThat(res.hospitality()).isNull();
        assertThat(res.counterRetail()).isNotNull();
        assertThat(res.counterRetail().basketMetrics().avgLinesPerBill()).isEqualTo(2.5);
        assertThat(res.counterRetail().basketMetrics().barcodeScanAdoptionPercent()).isEqualTo(80.0);
        assertThat(res.counterRetail().basketMetrics().activeQuickItemTilesCount()).isEqualTo(18L);
        assertThat(res.counterRetail().highReturnItems()).hasSize(1);
    }
}
