package com.erp.business.procurement.overview;

import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.CurrencyAmount;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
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
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.Date;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcurementOverviewServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 2L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private CurrentBranchProvider currentBranchProvider;
    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;

    private ProcurementOverviewServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProcurementOverviewServiceImpl(jdbc, context);
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsMissingBranchContextForNonAdminCaller() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(5L), false));

        assertThatThrownBy(() -> service.getOverviewSummary(TENANT_ID, COMPANY_ID, null))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void rejectsMismatchedBranchQueryParameter() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L, 6L), false));

        assertThatThrownBy(() -> service.getOverviewSummary(TENANT_ID, COMPANY_ID, 6L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void masksUnauthorizedSectionsForWarehouseOperatorInSelectedBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        lenient().when(context.hasPermission(anyString())).thenAnswer(inv -> {
            String perm = inv.getArgument(0, String.class);
            return PurchaseOrderPermissions.VIEW.equals(perm)
                    || ProcurementPermissions.GOODS_RECEIPT_VIEW.equals(perm);
        });

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            Object[] allArgs = inv.getArguments();
            Object[] params = Arrays.copyOfRange(allArgs, 1, allArgs.length);
            if (sql.contains("FROM purchase_orders")) {
                assertThat(params).hasSize(4);
                assertThat(params[0]).isInstanceOf(Date.class);
                assertThat(params[1]).isEqualTo(TENANT_ID);
                assertThat(params[2]).isEqualTo(COMPANY_ID);
                assertThat(params[3]).isEqualTo(5L);
                return Map.of(
                        "total_count", 12L,
                        "active_count", 4L,
                        "awaiting_count", 3L,
                        "overdue_count", 1L
                );
            }
            if (sql.contains("FROM goods_receipts")) {
                assertThat(params).containsExactly(TENANT_ID, COMPANY_ID, 5L);
                return Map.of(
                        "total_count", 9L,
                        "failed_stock_count", 2L
                );
            }
            throw new AssertionError("Unexpected queryForMap SQL: " + sql);
        });

        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<CurrencyAmount>>any(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM purchase_orders")) {
                return List.of(
                        new CurrencyAmount("NPR", new BigDecimal("150000.0000")),
                        new CurrencyAmount("USD", new BigDecimal("900.0000"))
                );
            }
            if (sql.contains("FROM goods_receipts")) {
                return List.of(new CurrencyAmount("NPR", new BigDecimal("85000.0000")));
            }
            throw new AssertionError("Unexpected query SQL: " + sql);
        });

        ProcurementOverviewResponse response = service.getOverviewSummary(TENANT_ID, COMPANY_ID, null);

        assertThat(response.branchId()).isEqualTo(5L);
        assertThat(response.companyWide()).isFalse();

        assertThat(response.requisitions().authorized()).isFalse();
        assertThat(response.purchaseInvoices().authorized()).isFalse();
        assertThat(response.purchaseReturns().authorized()).isFalse();
        assertThat(response.supplierPayments().authorized()).isFalse();

        assertThat(response.purchaseOrders().authorized()).isTrue();
        assertThat(response.purchaseOrders().totalCount()).isEqualTo(12L);
        assertThat(response.purchaseOrders().overdueDeliveryCount()).isEqualTo(1L);
        assertThat(response.purchaseOrders().committedValueByCurrency()).hasSize(2);

        assertThat(response.goodsReceipts().authorized()).isTrue();
        assertThat(response.goodsReceipts().totalCount()).isEqualTo(9L);
        assertThat(response.goodsReceipts().failedOrPendingStockPostCount()).isEqualTo(2L);
    }

    @Test
    void allowsCompanyWideAggregationForAdminWithAllBranchesAccessWhenBranchOmitted() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(), true));

        lenient().when(context.hasPermission(anyString())).thenReturn(true);

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM purchase_requisitions")) {
                return Map.of("total_count", 25L, "pending_count", 6L, "approved_count", 4L);
            }
            if (sql.contains("FROM purchase_orders")) {
                return Map.of("total_count", 18L, "active_count", 7L, "awaiting_count", 5L, "overdue_count", 2L);
            }
            if (sql.contains("FROM goods_receipts")) {
                return Map.of("total_count", 14L, "failed_stock_count", 1L);
            }
            if (sql.contains("FROM purchase_invoices")) {
                return Map.of("total_count", 11L, "unpaid_count", 4L, "overdue_count", 2L);
            }
            if (sql.contains("FROM purchase_returns")) {
                return Map.of("total_count", 3L, "pending_count", 1L, "failed_stock_count", 1L);
            }
            if (sql.contains("FROM supplier_payments")) {
                return Map.of("posted_count", 8L);
            }
            throw new AssertionError("Unexpected SQL: " + sql);
        });

        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<CurrencyAmount>>any(), any(Object[].class)))
                .thenReturn(List.of(new CurrencyAmount("NPR", new BigDecimal("10000.0000"))));

        ProcurementOverviewResponse response = service.getOverviewSummary(TENANT_ID, COMPANY_ID, null);

        assertThat(response.branchId()).isNull();
        assertThat(response.companyWide()).isTrue();
        assertThat(response.requisitions().pendingApprovalCount()).isEqualTo(6L);
        assertThat(response.purchaseInvoices().overdueCount()).isEqualTo(2L);
        assertThat(response.purchaseReturns().pendingActionCount()).isEqualTo(1L);
        assertThat(response.supplierPayments().postedCount()).isEqualTo(8L);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, org.mockito.Mockito.atLeast(6)).queryForMap(sqlCaptor.capture(), any(Object[].class));
        assertThat(sqlCaptor.getAllValues())
                .allSatisfy(sql -> assertThat(sql).doesNotContain("branch_id = ?"));
    }
}
