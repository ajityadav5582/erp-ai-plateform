package com.erp.business.pos.transaction;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.recipe.ExplodedIngredientDto;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.unit.UnitService;
import com.erp.business.pos.domain.PosPaymentMethod;
import com.erp.business.pos.domain.PosRecipeConsumption;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.domain.PosVatType;
import com.erp.business.pos.transaction.infrastructure.persistence.PosRecipeConsumptionRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosStockDeductionServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long BRANCH_ID = 5L;
    private static final Long FISCAL_YEAR_ID = 6L;
    private static final Long WAREHOUSE_ID = 20L;

    @Mock private ItemService itemService;
    @Mock private RecipePort recipePort;
    @Mock private StockMovementService stockMovementService;
    @Mock private PosRecipeConsumptionRepository consumptionRepository;
    @Mock private UnitService unitService;
    @Mock private BusinessContextAccessor context;

    private PosStockDeductionService service;

    @BeforeEach
    void setUp() {
        service = new PosStockDeductionService(
                itemService, recipePort, stockMovementService, consumptionRepository, unitService, context);
        lenient().when(context.getUserId()).thenReturn("cashier-1");
        lenient().when(context.findFiscalYearId()).thenReturn(FISCAL_YEAR_ID);
    }

    @Test
    @DisplayName("deductForCheckout separates standard tracked goods from aggregated recipe BOM ingredients")
    void deductForCheckout_handlesStandardManufacturedNonRecipeAndServiceItems() {
        ItemService.ItemResponse coke = item(1L, "GOODS", true, true, false, "PCS");
        ItemService.ItemResponse momo = item(2L, "FINISHED_GOODS", false, false, true, "PLATE");
        ItemService.ItemResponse chowmein = item(3L, "FINISHED_GOODS", false, false, true, "PLATE");
        ItemService.ItemResponse plainTea = item(4L, "FINISHED_GOODS", false, false, false, "PCS");
        ItemService.ItemResponse serviceCharge = item(5L, "SERVICE", false, false, false, "PCS");

        when(itemService.findById(1L)).thenReturn(Optional.of(coke));
        when(itemService.findById(2L)).thenReturn(Optional.of(momo));
        when(itemService.findById(3L)).thenReturn(Optional.of(chowmein));
        when(itemService.findById(4L)).thenReturn(Optional.of(plainTea));
        when(itemService.findById(5L)).thenReturn(Optional.of(serviceCharge));

        // Both Momo and Chowmein consume Cooking Oil (item 500, LTR unit 30)
        when(recipePort.explodeForSale(TENANT_ID, COMPANY_ID, 2L, new BigDecimal("2.000000")))
                .thenReturn(List.of(
                        new ExplodedIngredientDto(10L, 2L, 500L, "RAW-OIL", "Cooking Oil", new BigDecimal("0.040000"), 30L, "LTR", new BigDecimal("40"), 31L, BigDecimal.ZERO),
                        new ExplodedIngredientDto(10L, 2L, 501L, "RAW-CHKN", "Chicken", new BigDecimal("0.300000"), 20L, "KG", new BigDecimal("300"), 21L, BigDecimal.ZERO)
                ));
        when(recipePort.explodeForSale(TENANT_ID, COMPANY_ID, 3L, new BigDecimal("1.000000")))
                .thenReturn(List.of(
                        new ExplodedIngredientDto(11L, 3L, 500L, "RAW-OIL", "Cooking Oil", new BigDecimal("0.025000"), 30L, "LTR", new BigDecimal("25"), 31L, BigDecimal.ZERO)
                ));

        when(consumptionRepository.findByTenantIdAndCompanyIdAndPosTransactionLineIdAndIngredientItemId(any(), any(), any(), any()))
                .thenReturn(Optional.empty());

        PosTransactionLine l1 = line(1001L, 1, 1L, "PCS", new BigDecimal("2"));
        PosTransactionLine l2 = line(1002L, 2, 2L, "PLATE", new BigDecimal("2"));
        PosTransactionLine l3 = line(1003L, 3, 3L, "PLATE", new BigDecimal("1"));
        PosTransactionLine l4 = line(1004L, 4, 4L, "PCS", new BigDecimal("1"));
        PosTransactionLine l5 = line(1005L, 5, 5L, "PCS", new BigDecimal("1"));

        PosTransaction tx = completedTx(900L, "POS-000900", List.of(l1, l2, l3, l4, l5));

        service.deductForCheckout(tx, "POS-000900", tx.getLines(), Map.of());

        ArgumentCaptor<StockReceiptRequest> stockCaptor = ArgumentCaptor.forClass(StockReceiptRequest.class);
        verify(stockMovementService, times(2)).postIssue(stockCaptor.capture());

        List<StockReceiptRequest> requests = stockCaptor.getAllValues();
        StockReceiptRequest stdReq = requests.stream()
                .filter(r -> "POS_TRANSACTION".equals(r.referenceType())).findFirst().orElseThrow();
        StockReceiptRequest recipeReq = requests.stream()
                .filter(r -> "POS_RECIPE".equals(r.referenceType())).findFirst().orElseThrow();

        assertThat(stdReq.fiscalYearId()).isEqualTo(FISCAL_YEAR_ID);
        assertThat(stdReq.sourceBranchId()).isEqualTo(BRANCH_ID);
        assertThat(stdReq.lines()).hasSize(1);
        assertThat(stdReq.lines().get(0).itemId()).isEqualTo(1L);

        assertThat(recipeReq.fiscalYearId()).isEqualTo(FISCAL_YEAR_ID);
        assertThat(recipeReq.sourceBranchId()).isEqualTo(BRANCH_ID);
        assertThat(recipeReq.referenceNumber()).isEqualTo("POS-000900");
        // Aggregated: Oil 0.04 + 0.025 = 0.065000, Chicken 0.300000
        assertThat(recipeReq.lines()).hasSize(2);
        StockMovementLineRequest oilLine = recipeReq.lines().stream()
                .filter(l -> l.itemId().equals(500L)).findFirst().orElseThrow();
        assertThat(oilLine.quantity()).isEqualByComparingTo("0.065000");

        verify(consumptionRepository).saveAll(any());
        verify(context).assertFiscalYearWritable(eq(FISCAL_YEAR_ID), any(LocalDate.class));
    }

    @Test
    @DisplayName("reverseForVoid reverses unreversed POS_RECIPE consumptions and marks reversed_qty=deducted_qty")
    void reverseForVoid_reversesConsumptionsAndUpdatesSnapshot() {
        PosTransactionLine l2 = line(1002L, 1, 2L, "PLATE", new BigDecimal("2"));
        ItemService.ItemResponse momo = item(2L, "FINISHED_GOODS", false, false, true, "PLATE");
        when(itemService.findById(2L)).thenReturn(Optional.of(momo));

        UnitService.UnitResponse ltr = mock(UnitService.UnitResponse.class);
        when(ltr.getCode()).thenReturn("LTR");
        when(unitService.findById(30L)).thenReturn(Optional.of(ltr));

        PosRecipeConsumption oilCons = PosRecipeConsumption.record(
                TENANT_ID, COMPANY_ID, BRANCH_ID, FISCAL_YEAR_ID, WAREHOUSE_ID,
                900L, 1002L, 2L, 10L, 500L, new BigDecimal("0.065000"), 30L);
        when(consumptionRepository.findUnreversedByTransaction(TENANT_ID, COMPANY_ID, 900L))
                .thenReturn(List.of(oilCons));

        PosTransaction tx = completedTx(900L, "POS-000900", List.of(l2));
        service.reverseForVoid(tx);

        ArgumentCaptor<StockReceiptRequest> revCaptor = ArgumentCaptor.forClass(StockReceiptRequest.class);
        verify(stockMovementService).reverseIssue(revCaptor.capture());

        StockReceiptRequest req = revCaptor.getValue();
        assertThat(req.referenceType()).isEqualTo("POS_RECIPE");
        assertThat(req.referenceId()).isEqualTo(900L);
        assertThat(req.fiscalYearId()).isEqualTo(FISCAL_YEAR_ID);
        assertThat(req.lines()).hasSize(1);
        assertThat(req.lines().get(0).quantity()).isEqualByComparingTo("0.065000");
        assertThat(oilCons.getRemainingReversibleQty()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("reverseForReturn posts proportional POS_RECIPE_RETURN receipt and increments reversed_qty")
    void reverseForReturn_restoresProportionalIngredients() {
        PosTransactionLine origLine = line(1002L, 1, 2L, "PLATE", new BigDecimal("4"));
        PosTransactionLine retLine = line(null, 1, 2L, "PLATE", new BigDecimal("1"));

        ItemService.ItemResponse momo = item(2L, "FINISHED_GOODS", false, false, true, "PLATE");
        when(itemService.findById(2L)).thenReturn(Optional.of(momo));

        UnitService.UnitResponse kg = mock(UnitService.UnitResponse.class);
        when(kg.getCode()).thenReturn("KG");
        when(unitService.findById(20L)).thenReturn(Optional.of(kg));

        PosRecipeConsumption chickenCons = PosRecipeConsumption.record(
                TENANT_ID, COMPANY_ID, BRANCH_ID, FISCAL_YEAR_ID, WAREHOUSE_ID,
                900L, 1002L, 2L, 10L, 501L, new BigDecimal("0.400000"), 20L);
        when(consumptionRepository.findUnreversedByTransactionLine(TENANT_ID, COMPANY_ID, 1002L))
                .thenReturn(List.of(chickenCons));

        PosTransaction origTx = completedTx(900L, "POS-000900", List.of(origLine));
        PosTransaction creditNote = completedTx(950L, "CN-83/84-0001", List.of(retLine));

        service.reverseForReturn(creditNote, origTx, creditNote.getLines());

        ArgumentCaptor<StockReceiptRequest> retCaptor = ArgumentCaptor.forClass(StockReceiptRequest.class);
        verify(stockMovementService).postReceipt(retCaptor.capture());

        StockReceiptRequest req = retCaptor.getValue();
        assertThat(req.referenceType()).isEqualTo("POS_RECIPE_RETURN");
        assertThat(req.referenceId()).isEqualTo(950L);
        assertThat(req.lines().get(0).quantity()).isEqualByComparingTo("0.100000");
        assertThat(chickenCons.getReversedQty()).isEqualByComparingTo("0.100000");
        assertThat(chickenCons.getRemainingReversibleQty()).isEqualByComparingTo("0.300000");
    }

    @Test
    @DisplayName("deductForCheckout deducts qty+freeQty and triggers FEFO allocateOutbound only for batch/expiry-tracked items")
    void deductForCheckout_handlesFreeQtyAndConditionalFefoAllocation() {
        com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchService =
                mock(com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService.class);
        service.setBatchSerialTrackingService(batchService);

        ItemService.ItemResponse untracked = item(11L, "GOODS", true, true, false, "PCS");
        ItemService.ItemResponse tracked = item(12L, "GOODS", true, true, false, "PCS");
        when(tracked.getIsBatchTracked()).thenReturn(true);

        when(batchService.allocateOutbound(any())).thenReturn(
                new com.erp.business.inventory.interfaces.batch.OutboundLotAllocation(
                        "LOT-FEFO-1", LocalDate.of(2027, 5, 1), null, null));

        PosTransactionLine l1 = line(2001L, 1, 11L, "PCS", new BigDecimal("10"));
        l1.assignFreeAndBatch(new BigDecimal("2"), null, null);
        PosTransactionLine l2 = line(2002L, 2, 12L, "PCS", new BigDecimal("5"));
        l2.assignFreeAndBatch(new BigDecimal("1"), null, null);

        PosTransaction tx = completedTx(800L, "POS-000800", List.of(l1, l2));
        service.deductForCheckout(tx, "POS-000800", tx.getLines(), Map.of(11L, untracked, 12L, tracked));

        ArgumentCaptor<com.erp.business.inventory.interfaces.batch.OutboundLotRequest> lotCaptor =
                ArgumentCaptor.forClass(com.erp.business.inventory.interfaces.batch.OutboundLotRequest.class);
        verify(batchService, times(1)).allocateOutbound(lotCaptor.capture());
        assertThat(lotCaptor.getValue().itemId()).isEqualTo(12L);
        assertThat(lotCaptor.getValue().quantity()).isEqualByComparingTo("6.000000");
        // The outbound request carries the register's warehouse so FEFO resolves the
        // batch row's branch from the warehouse when the transaction branch is missing.
        assertThat(lotCaptor.getValue().warehouseId()).isEqualTo(WAREHOUSE_ID);

        assertThat(l2.getBatchNumber()).isEqualTo("LOT-FEFO-1");
        assertThat(l2.getExpiryDate()).isEqualTo(LocalDate.of(2027, 5, 1));
        assertThat(l1.getBatchNumber()).isNull();

        ArgumentCaptor<StockReceiptRequest> stockCaptor = ArgumentCaptor.forClass(StockReceiptRequest.class);
        verify(stockMovementService).postIssue(stockCaptor.capture());
        List<StockMovementLineRequest> lines = stockCaptor.getValue().lines();
        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).quantity()).isEqualByComparingTo("12.000000");
        assertThat(lines.get(0).effectiveFreeQty()).isEqualByComparingTo("2.000000");
        assertThat(lines.get(1).quantity()).isEqualByComparingTo("6.000000");
        assertThat(lines.get(1).effectiveFreeQty()).isEqualByComparingTo("1.000000");
        assertThat(lines.get(1).batchNumber()).isEqualTo("LOT-FEFO-1");
    }

    private PosTransaction completedTx(Long id, String number, List<PosTransactionLine> lines) {
        PosTransaction tx = PosTransaction.builder()
                .transactionNumber(number)
                .sessionId(10L)
                .registerId(1L)
                .fiscalYearId(FISCAL_YEAR_ID)
                .branchId(BRANCH_ID)
                .transactionDate(LocalDate.of(2026, 12, 8))
                .transactionDateNp("2083-08-22")
                .customerName("Walk-in")
                .cashierId("cashier-1")
                .cashierName("Cashier")
                .warehouseId(WAREHOUSE_ID)
                .warehouseCode("WH-MAIN")
                .warehouseName("Main Store")
                .currency("NPR")
                .paymentMethod(PosPaymentMethod.CASH)
                .status(PosTransactionStatus.COMPLETED)
                .lines(lines)
                .build();
        tx.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(tx, "id", id);
        return tx;
    }

    private PosTransactionLine line(Long id, int lineNo, Long itemId, String uomCode, BigDecimal qty) {
        PosTransactionLine line = PosTransactionLine.of(
                lineNo, itemId, "ITM-" + itemId, "Item " + itemId, null, uomCode,
                qty, new BigDecimal("100"), BigDecimal.ZERO, PosVatType.TAXABLE, new BigDecimal("13"), null);
        if (id != null) {
            ReflectionTestUtils.setField(line, "id", id);
        }
        return line;
    }

    private ItemService.ItemResponse item(Long id, String type, boolean stockable, boolean purchasable,
                                        boolean manufactured, String unitCode) {
        ItemService.ItemResponse resp = mock(ItemService.ItemResponse.class);
        lenient().when(resp.getId()).thenReturn(id);
        lenient().when(resp.getItemType()).thenReturn(type);
        lenient().when(resp.getIsStockable()).thenReturn(stockable);
        lenient().when(resp.getIsPurchasable()).thenReturn(purchasable);
        lenient().when(resp.getIsManufactured()).thenReturn(manufactured);
        lenient().when(resp.getUnitCode()).thenReturn(unitCode);
        return resp;
    }
}
