package com.erp.business.inventory.report;

import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.infrastructure.persistence.StockValuationProjection;
import com.erp.business.inventory.infrastructure.persistence.StockValuationTotalsProjection;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.report.dto.StockValuationResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies strict branch-level isolation across stock valuation, on-hand, ledger,
 * summary, low-stock, negative-stock, and aging endpoints.
 */
@ExtendWith(MockitoExtension.class)
class StockReportBranchIsolationTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long HO_BRANCH_ID = 100L;
    private static final Long JNK_BRANCH_ID = 200L;
    private static final Long WH_MAIN_ID = 500L;

    @Mock private StockBalanceRepository balanceRepository;
    @Mock private StockMovementRepository movementRepository;
    @Mock private ItemRepository itemRepository;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;
    @Mock private BusinessContextAccessor businessContextAccessor;

    private StockReportServiceImpl stockReportService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        stockReportService = new StockReportServiceImpl(balanceRepository, movementRepository, itemRepository);
        stockReportService.setWarehouseRepository(warehouseRepository);
        stockReportService.setBranchScopeGuard(new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator));

        StockReportController controller = new StockReportController(stockReportService, businessContextAccessor);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new TestBranchExceptionAdvice())
                .build();
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    @DisplayName("User scoped to Janakpur Branch (JNK) receives 0 rows and 0.00 valuation when stock only exists in HO WH-MAIN")
    void janakpurUserReceivesZeroRowsAndZeroValuationOnStockValuationEndpoint() throws Exception {
        when(businessContextAccessor.getTenantId()).thenReturn(TENANT_ID);
        when(businessContextAccessor.getCompanyId()).thenReturn(COMPANY_ID);

        // User is strictly scoped to Janakpur Branch (JNK) via X-Branch-Id / BranchContext
        BranchContext.setScope(new BranchContext.BranchScope(JNK_BRANCH_ID, Set.of(JNK_BRANCH_ID), false));

        // Only Head Office (HO) WH-MAIN holds stock; Janakpur (JNK) holds none.
        when(balanceRepository.findValuation(eq(TENANT_ID), eq(COMPANY_ID), eq(null), eq(JNK_BRANCH_ID), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        StockValuationTotalsProjection emptyTotals = mock(StockValuationTotalsProjection.class);
        when(emptyTotals.getTotalOnHandValue()).thenReturn(null);
        when(emptyTotals.getTotalReservedValue()).thenReturn(null);
        when(emptyTotals.getTotalAvailableValue()).thenReturn(null);
        when(emptyTotals.getItemsValued()).thenReturn(0L);
        when(emptyTotals.getItemsMissingCost()).thenReturn(0L);
        when(balanceRepository.sumValuation(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID))
                .thenReturn(emptyTotals);

        mockMvc.perform(get("/api/v1/inventory/stock/valuation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOnHandValue").value(0))
                .andExpect(jsonPath("$.totalReservedValue").value(0))
                .andExpect(jsonPath("$.totalAvailableValue").value(0))
                .andExpect(jsonPath("$.itemsValued").value(0))
                .andExpect(jsonPath("$.rows.content").isEmpty())
                .andExpect(jsonPath("$.rows.totalElements").value(0));

        verify(balanceRepository).findValuation(eq(TENANT_ID), eq(COMPANY_ID), eq(null), eq(JNK_BRANCH_ID), any());
        verify(balanceRepository).sumValuation(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID);
    }

    @Test
    @DisplayName("User scoped to Janakpur Branch (JNK) gets 403 Forbidden when requesting Head Office WH-MAIN warehouseId")
    void janakpurUserCannotQueryHeadOfficeWarehouseDirectly() throws Exception {
        when(businessContextAccessor.getTenantId()).thenReturn(TENANT_ID);
        when(businessContextAccessor.getCompanyId()).thenReturn(COMPANY_ID);
        BranchContext.setScope(new BranchContext.BranchScope(JNK_BRANCH_ID, Set.of(JNK_BRANCH_ID), false));

        Warehouse whMain = Warehouse.create(TENANT_ID, COMPANY_ID, "WH-MAIN", "Main Store",
                WarehouseType.GENERAL, HO_BRANCH_ID, null, null);
        ReflectionTestUtils.setField(whMain, "id", WH_MAIN_ID);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, WH_MAIN_ID))
                .thenReturn(Optional.of(whMain));

        mockMvc.perform(get("/api/v1/inventory/stock/valuation")
                        .param("warehouseId", String.valueOf(WH_MAIN_ID)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("All inventory stock report queries filter by active JNK branchId when warehouseId is omitted")
    void allStockReportQueriesScopeByActiveBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(JNK_BRANCH_ID, Set.of(JNK_BRANCH_ID), false));
        PageRequest pageable = PageRequest.of(0, 20);
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-31T23:59:59Z");

        when(balanceRepository.findOnHand(TENANT_ID, COMPANY_ID, null, null, false, JNK_BRANCH_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));
        when(movementRepository.sumOnHandBefore(TENANT_ID, COMPANY_ID, 1L, null, JNK_BRANCH_ID, from))
                .thenReturn(BigDecimal.ZERO);
        when(movementRepository.findLedger(TENANT_ID, COMPANY_ID, 1L, null, JNK_BRANCH_ID, null, from, to))
                .thenReturn(List.of());
        when(movementRepository.summarizePeriod(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID, from, to))
                .thenReturn(List.of());
        when(movementRepository.sumOnHandBeforeGrouped(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID, from))
                .thenReturn(List.of());
        when(balanceRepository.findOnHand(TENANT_ID, COMPANY_ID, null, null, false, JNK_BRANCH_ID, org.springframework.data.domain.Pageable.unpaged()))
                .thenReturn(new PageImpl<>(List.of()));
        when(balanceRepository.findLowStock(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));
        when(balanceRepository.findNegativeStock(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));
        when(balanceRepository.findAging(TENANT_ID, COMPANY_ID, null, 0L, JNK_BRANCH_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        assertThat(stockReportService.onHand(TENANT_ID, COMPANY_ID, null, null, false, pageable).getContent()).isEmpty();
        assertThat(stockReportService.stockCard(TENANT_ID, COMPANY_ID, 1L, null, null, from, to).rows()).isEmpty();
        assertThat(stockReportService.summarize(TENANT_ID, COMPANY_ID, null, from, to).rows()).isEmpty();
        assertThat(stockReportService.lowStock(TENANT_ID, COMPANY_ID, null, pageable).getContent()).isEmpty();
        assertThat(stockReportService.negativeStock(TENANT_ID, COMPANY_ID, null, pageable).getContent()).isEmpty();
        assertThat(stockReportService.aging(TENANT_ID, COMPANY_ID, null, 0L, pageable).getContent()).isEmpty();

        verify(balanceRepository).findLowStock(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID, pageable);
        verify(balanceRepository).findNegativeStock(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID, pageable);
        verify(balanceRepository).findAging(TENANT_ID, COMPANY_ID, null, 0L, JNK_BRANCH_ID, pageable);
        verify(movementRepository).findLedger(TENANT_ID, COMPANY_ID, 1L, null, JNK_BRANCH_ID, null, from, to);
        verify(movementRepository).summarizePeriod(TENANT_ID, COMPANY_ID, null, JNK_BRANCH_ID, from, to);
    }

    @Test
    @DisplayName("Head Office (HO) user sees WH-MAIN valuation while Janakpur (JNK) user sees zero")
    void headOfficeUserSeesWhMainValuation() {
        BranchContext.setScope(new BranchContext.BranchScope(HO_BRANCH_ID, Set.of(HO_BRANCH_ID), false));
        PageRequest pageable = PageRequest.of(0, 20);

        StockValuationProjection row = mock(StockValuationProjection.class);
        when(row.getItemId()).thenReturn(1L);
        when(row.getSku()).thenReturn("SKU-HO");
        when(row.getItemName()).thenReturn("HO Item");
        when(row.getWarehouseId()).thenReturn(WH_MAIN_ID);
        when(row.getWarehouseCode()).thenReturn("WH-MAIN");
        when(row.getWarehouseName()).thenReturn("Main Store");
        when(row.getUnitId()).thenReturn(1L);
        when(row.getUnitCode()).thenReturn("PCS");
        when(row.getOnHand()).thenReturn(new BigDecimal("10"));
        when(row.getReserved()).thenReturn(BigDecimal.ZERO);
        when(row.getAvailable()).thenReturn(new BigDecimal("10"));
        when(row.getUnitCost()).thenReturn(new BigDecimal("100.00"));
        when(row.getOnHandValue()).thenReturn(new BigDecimal("1000.00"));
        when(row.getReservedValue()).thenReturn(BigDecimal.ZERO);
        when(row.getAvailableValue()).thenReturn(new BigDecimal("1000.00"));

        StockValuationTotalsProjection hoTotals = mock(StockValuationTotalsProjection.class);
        when(hoTotals.getTotalOnHandValue()).thenReturn(new BigDecimal("1000.00"));
        when(hoTotals.getTotalReservedValue()).thenReturn(BigDecimal.ZERO);
        when(hoTotals.getTotalAvailableValue()).thenReturn(new BigDecimal("1000.00"));
        when(hoTotals.getItemsValued()).thenReturn(1L);
        when(hoTotals.getItemsMissingCost()).thenReturn(0L);

        when(balanceRepository.findValuation(TENANT_ID, COMPANY_ID, null, HO_BRANCH_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(row), pageable, 1));
        when(balanceRepository.sumValuation(TENANT_ID, COMPANY_ID, null, HO_BRANCH_ID))
                .thenReturn(hoTotals);

        StockValuationResponse response = stockReportService.valuation(TENANT_ID, COMPANY_ID, null, pageable);
        assertThat(response.rows().getContent()).hasSize(1);
        assertThat(response.totalOnHandValue()).isEqualByComparingTo("1000.00");

        // Now verify cross-branch access throws UnauthorizedBranchAccessException for unassigned warehouse
        Warehouse unbranched = Warehouse.create(TENANT_ID, COMPANY_ID, "WH-LEGACY", "Legacy",
                WarehouseType.GENERAL, null, null, null);
        ReflectionTestUtils.setField(unbranched, "id", 999L);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 999L))
                .thenReturn(Optional.of(unbranched));
        assertThatThrownBy(() -> stockReportService.valuation(TENANT_ID, COMPANY_ID, 999L, pageable))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @RestControllerAdvice
    static class TestBranchExceptionAdvice {
        @ExceptionHandler(UnauthorizedBranchAccessException.class)
        ResponseEntity<String> handleUnauthorized(UnauthorizedBranchAccessException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ex.getMessage());
        }
    }
}
