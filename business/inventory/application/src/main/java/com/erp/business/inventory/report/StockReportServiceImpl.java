package com.erp.business.inventory.report;

import com.erp.business.inventory.domain.report.LowStockView;
import com.erp.business.inventory.domain.report.StockAgingView;
import com.erp.business.inventory.domain.report.NegativeStockView;
import com.erp.business.inventory.domain.report.StockValuationView;
import com.erp.business.inventory.domain.report.StockOnHandView;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.LowStockProjection;
import com.erp.business.inventory.infrastructure.persistence.NegativeStockProjection;
import com.erp.business.inventory.infrastructure.persistence.StockAgingProjection;
import com.erp.business.inventory.infrastructure.persistence.StockValuationProjection;
import com.erp.business.inventory.infrastructure.persistence.StockValuationTotalsProjection;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.warehouse.exception.WarehouseNotFoundException;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.business.inventory.infrastructure.persistence.StockLedgerProjection;
import com.erp.business.inventory.infrastructure.persistence.OpeningBalanceProjection;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.infrastructure.persistence.StockOnHandProjection;
import com.erp.business.inventory.infrastructure.persistence.StockPeriodSummaryProjection;
import com.erp.business.inventory.report.dto.StockAlertDto;
import com.erp.business.inventory.report.dto.StockCardResponse;
import com.erp.business.inventory.report.dto.StockCardRow;
import com.erp.business.inventory.report.dto.StockMovementSummaryResponse;
import com.erp.business.inventory.report.dto.StockMovementSummaryRow;
import com.erp.business.inventory.report.dto.StockValuationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class StockReportServiceImpl implements StockReportService {

    private final StockBalanceRepository balanceRepository;
    private final StockMovementRepository movementRepository;
    private final ItemRepository itemRepository;
    private WarehouseRepository warehouseRepository;
    private BranchScopeGuard branchScopeGuard;

    public StockReportServiceImpl(StockBalanceRepository balanceRepository,
                                  StockMovementRepository movementRepository,
                                  ItemRepository itemRepository) {
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
        this.itemRepository = itemRepository;
        this.warehouseRepository = null;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseRepository(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockOnHandView> onHand(Long tenantId, Long companyId,
                                        Long warehouseId, Long itemId, boolean inStockOnly,
                                        Pageable pageable) {
        Long branchId = resolveAuthorizedBranch();
        validateWarehouseAccess(tenantId, companyId, warehouseId, branchId);

        Page<StockOnHandProjection> page = balanceRepository.findOnHand(
                tenantId, companyId, warehouseId, itemId, inStockOnly, branchId, pageable);
        List<StockOnHandView> rows = page.getContent().stream()
                .map(p -> new StockOnHandView(
                        p.getItemId(), p.getSku(), p.getItemName(),
                        p.getWarehouseId(), p.getWarehouseCode(), p.getWarehouseName(),
                        p.getUnitId(), p.getUnitCode(),
                        p.getOnHand(), p.getReserved(), p.getAvailable(), p.getLastMovementAt()))
                .toList();
        return new PageImpl<>(rows, pageable, page.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public StockCardResponse stockCard(Long tenantId, Long companyId, Long itemId,
                                       Long warehouseId, String type, Instant from, Instant to) {
        Long branchId = resolveAuthorizedBranch();
        validateWarehouseAccess(tenantId, companyId, warehouseId, branchId);
        BigDecimal opening = movementRepository.sumOnHandBefore(
                tenantId, companyId, itemId, warehouseId, branchId, from);
        List<StockLedgerProjection> movements = movementRepository.findLedger(
                tenantId, companyId, itemId, warehouseId, branchId, type, from, to);

        String sku = null;
        String itemName = null;
        BigDecimal running = opening != null ? opening : BigDecimal.ZERO;
        List<StockCardRow> rows = new ArrayList<>();
        for (StockLedgerProjection m : movements) {
            sku = m.getSku();
            itemName = m.getItemName();
            BigDecimal delta = onHandDelta(m.getMovementType(), m.getQuantity());
            running = running.add(delta);
            rows.add(new StockCardRow(
                    m.getMovementDate(), m.getMovementType(), m.getReferenceType(), m.getReferenceNumber(),
                    m.getQuantity(), m.getFreeQty() != null ? m.getFreeQty() : BigDecimal.ZERO, delta, running,
                    m.getPostedBy(), m.getNotes(), m.getWarehouseCode(), m.getWarehouseName(), m.getUnitCode(),
                    m.getBatchNumber(), m.getExpiryDate()));
        }

        if (sku == null && itemId != null) {
            var itemOpt = itemRepository.findById(itemId);
            if (itemOpt.isPresent()) {
                sku = itemOpt.get().getSku();
                itemName = itemOpt.get().getNameEn();
            }
        }

        return new StockCardResponse(
                itemId, sku, itemName, from, to,
                opening != null ? opening : BigDecimal.ZERO, running, rows);
    }

    /** On-hand effect of a movement: IN/ADJUST add (ADJUST is signed), OUT removes, RESERVE/RELEASE none. */
    private static BigDecimal onHandDelta(String type, BigDecimal qty) {
        if (qty == null) {
            return BigDecimal.ZERO;
        }
        return switch (type) {
            case "IN", "ADJUST" -> qty;
            case "OUT" -> qty.negate();
            default -> BigDecimal.ZERO;
        };
    }

    @Override
    @Transactional(readOnly = true)
    public StockMovementSummaryResponse summarize(Long tenantId, Long companyId, Long warehouseId,
                                                  Instant from, Instant to) {
        Long branchId = resolveAuthorizedBranch();
        validateWarehouseAccess(tenantId, companyId, warehouseId, branchId);
        List<StockPeriodSummaryProjection> periodRows =
                movementRepository.summarizePeriod(tenantId, companyId, warehouseId, branchId, from, to);
        List<OpeningBalanceProjection> openingRows =
                movementRepository.sumOnHandBeforeGrouped(tenantId, companyId, warehouseId, branchId, from);

        Map<String, BigDecimal> openingByKey = new HashMap<>();
        for (OpeningBalanceProjection o : openingRows) {
            openingByKey.put(key(o.getItemId(), o.getWarehouseId(), o.getUnitId()), nz(o.getOnHand()));
        }

        List<StockMovementSummaryRow> rows = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        BigDecimal tOpen = BigDecimal.ZERO, tIn = BigDecimal.ZERO, tOut = BigDecimal.ZERO;
        BigDecimal tAdj = BigDecimal.ZERO, tClose = BigDecimal.ZERO;

        for (StockPeriodSummaryProjection p : periodRows) {
            String k = key(p.getItemId(), p.getWarehouseId(), p.getUnitId());
            seenKeys.add(k);
            BigDecimal opening = nz(p.getOpeningQuantity());
            if (opening.signum() == 0 && openingByKey.containsKey(k)) {
                opening = openingByKey.get(k);
            }
            BigDecimal in = nz(p.getTotalIn());
            BigDecimal out = nz(p.getTotalOut());
            BigDecimal adj = nz(p.getTotalAdjust());
            BigDecimal closing = opening.add(in).subtract(out).add(adj);

            if (opening.signum() == 0 && in.signum() == 0 && out.signum() == 0 && adj.signum() == 0 && closing.signum() == 0) {
                continue;
            }

            rows.add(new StockMovementSummaryRow(
                    p.getItemId(), p.getSku(), p.getItemName(),
                    p.getWarehouseId(), p.getWarehouseCode(), p.getWarehouseName(),
                    p.getUnitId(), p.getUnitCode(), opening, in, out, adj, closing));
            tOpen = tOpen.add(opening);
            tIn = tIn.add(in);
            tOut = tOut.add(out);
            tAdj = tAdj.add(adj);
            tClose = tClose.add(closing);
        }

        // Fallback for any items with on-hand balance not captured by movements query
        Page<StockOnHandProjection> balances = balanceRepository.findOnHand(
                tenantId, companyId, warehouseId, null, false, branchId, Pageable.unpaged());
        for (StockOnHandProjection b : balances.getContent()) {
            String k = key(b.getItemId(), b.getWarehouseId(), b.getUnitId());
            if (!seenKeys.contains(k) && nz(b.getOnHand()).signum() != 0) {
                seenKeys.add(k);
                BigDecimal qty = nz(b.getOnHand());
                rows.add(new StockMovementSummaryRow(
                        b.getItemId(), b.getSku(), b.getItemName(),
                        b.getWarehouseId(), b.getWarehouseCode(), b.getWarehouseName(),
                        b.getUnitId(), b.getUnitCode(), qty, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, qty));
                tOpen = tOpen.add(qty);
                tClose = tClose.add(qty);
            }
        }

        return new StockMovementSummaryResponse(from, to, tOpen, tIn, tOut, tAdj, tClose, rows);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<LowStockView> lowStock(Long tenantId, Long companyId, Long warehouseId,
                                       Pageable pageable) {
        Long branchId = resolveAuthorizedBranch();
        validateWarehouseAccess(tenantId, companyId, warehouseId, branchId);
        Page<LowStockProjection> page =
                balanceRepository.findLowStock(tenantId, companyId, warehouseId, branchId, pageable);
        List<LowStockView> rows = page.getContent().stream()
                .map(StockReportServiceImpl::toLowStockView)
                .toList();
        return new PageImpl<>(rows, pageable, page.getTotalElements());
    }

    /**
     * Maps a low-stock row and derives its urgency: the shortfall against the
     * reorder threshold, the status band, and the suggested order quantity.
     *
     * <p>The suggested quantity is the item's own reorder quantity when one is
     * configured, otherwise a top-up back to the threshold — the two policies a
     * buyer actually maintains on the item master.
     */
    private static LowStockView toLowStockView(LowStockProjection p) {
        BigDecimal onHand = nz(p.getOnHand());
        BigDecimal reserved = nz(p.getReserved());
        BigDecimal available = nz(p.getAvailable());
        BigDecimal min = nz(p.getMinStockLevel());
        BigDecimal reorder = nz(p.getReorderLevel());
        BigDecimal reorderQty = nz(p.getReorderQuantity());

        BigDecimal threshold = reorder.max(min);
        BigDecimal shortfall = threshold.subtract(available).max(BigDecimal.ZERO);

        String status = available.signum() <= 0
                ? LowStockView.STATUS_OUT_OF_STOCK
                : available.compareTo(min) <= 0
                        ? LowStockView.STATUS_BELOW_MIN
                        : LowStockView.STATUS_BELOW_REORDER;

        BigDecimal suggested = reorderQty.signum() > 0 ? reorderQty : shortfall;

        return new LowStockView(
                p.getItemId(), p.getSku(), p.getItemName(),
                p.getWarehouseId(), p.getWarehouseCode(), p.getWarehouseName(),
                p.getUnitId(), p.getUnitCode(),
                onHand, reserved, available, min, reorder, reorderQty,
                shortfall, suggested, status, p.getLastMovementAt());
    }

    @Override
    @Transactional(readOnly = true)
    public StockValuationResponse valuation(Long tenantId, Long companyId, Long warehouseId,
                                            Pageable pageable) {
        Long branchId = resolveAuthorizedBranch();
        validateWarehouseAccess(tenantId, companyId, warehouseId, branchId);
        Page<StockValuationProjection> page =
                balanceRepository.findValuation(tenantId, companyId, warehouseId, branchId, pageable);
        StockValuationTotalsProjection totals =
                balanceRepository.sumValuation(tenantId, companyId, warehouseId, branchId);

        List<StockValuationView> rows = page.getContent().stream()
                .map(p -> new StockValuationView(
                        p.getItemId(), p.getSku(), p.getItemName(),
                        p.getWarehouseId(), p.getWarehouseCode(), p.getWarehouseName(),
                        p.getUnitId(), p.getUnitCode(),
                        nz(p.getOnHand()), nz(p.getReserved()), nz(p.getAvailable()),
                        nz(p.getUnitCost()), nz(p.getOnHandValue()), nz(p.getReservedValue()),
                        nz(p.getAvailableValue()), p.isCostBasisMissing(), p.getLastMovementAt()))
                .toList();

        return new StockValuationResponse(
                nz(totals != null ? totals.getTotalOnHandValue() : null),
                nz(totals != null ? totals.getTotalReservedValue() : null),
                nz(totals != null ? totals.getTotalAvailableValue() : null),
                totals != null && totals.getItemsValued() != null ? totals.getItemsValued() : 0L,
                totals != null && totals.getItemsMissingCost() != null ? totals.getItemsMissingCost() : 0L,
                new PageImpl<>(rows, pageable, page.getTotalElements()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NegativeStockView> negativeStock(Long tenantId, Long companyId, Long warehouseId,
                                                 Pageable pageable) {
        Long branchId = resolveAuthorizedBranch();
        validateWarehouseAccess(tenantId, companyId, warehouseId, branchId);
        Page<NegativeStockProjection> page =
                balanceRepository.findNegativeStock(tenantId, companyId, warehouseId, branchId, pageable);
        List<NegativeStockView> rows = page.getContent().stream()
                .map(p -> new NegativeStockView(
                        p.getItemId(), p.getSku(), p.getItemName(),
                        p.getWarehouseId(), p.getWarehouseCode(), p.getWarehouseName(),
                        p.getUnitId(), p.getUnitCode(),
                        nz(p.getOnHand()), nz(p.getReserved()), nz(p.getAvailable()),
                        p.isNegativeStockAllowed(), p.getLastMovementAt()))
                .toList();
        return new PageImpl<>(rows, pageable, page.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockAgingView> aging(Long tenantId, Long companyId, Long warehouseId, long minDays,
                                      Pageable pageable) {
        Long branchId = resolveAuthorizedBranch();
        validateWarehouseAccess(tenantId, companyId, warehouseId, branchId);
        Page<StockAgingProjection> page =
                balanceRepository.findAging(tenantId, companyId, warehouseId, minDays, branchId, pageable);
        List<StockAgingView> rows = page.getContent().stream()
                .map(StockReportServiceImpl::toAgingView)
                .toList();
        return new PageImpl<>(rows, pageable, page.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockAlertDto> findAlerts(Long tenantId, Long companyId, Long branchId) {
        Long authorizedBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(branchId, true)
                : (branchId != null
                        ? branchId
                        : com.erp.platform.common.tenancy.BranchReadScope.resolveReadBranchId());
        return balanceRepository.findStockAlerts(tenantId, companyId, authorizedBranch);
    }

    /** Buckets a row by how long it has been idle; a balance that never moved is its own bucket. */
    private static StockAgingView toAgingView(StockAgingProjection p) {
        Long days = p.getDaysSinceMovement();
        String bucket = days == null
                ? StockAgingView.BUCKET_NEVER_MOVED
                : days <= StockAgingView.bucketLimitDays(StockAgingView.BUCKET_FRESH)
                        ? StockAgingView.BUCKET_FRESH
                        : days <= StockAgingView.bucketLimitDays(StockAgingView.BUCKET_AGING)
                                ? StockAgingView.BUCKET_AGING
                                : days <= StockAgingView.bucketLimitDays(StockAgingView.BUCKET_SLOW)
                                        ? StockAgingView.BUCKET_SLOW
                                        : days <= StockAgingView.bucketLimitDays(StockAgingView.BUCKET_STAGNANT)
                                                ? StockAgingView.BUCKET_STAGNANT
                                                : StockAgingView.BUCKET_DEAD;

        return new StockAgingView(
                p.getItemId(), p.getSku(), p.getItemName(),
                p.getWarehouseId(), p.getWarehouseCode(), p.getWarehouseName(),
                p.getUnitId(), p.getUnitCode(),
                nz(p.getOnHand()), nz(p.getReserved()), nz(p.getAvailable()),
                nz(p.getUnitCost()), nz(p.getOnHandValue()),
                p.getLastMovementAt(), days, bucket);
    }

    private static String key(Long itemId, Long warehouseId, Long unitId) {
        return itemId + ":" + warehouseId + ":" + unitId;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    private Long resolveAuthorizedBranch() {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        }
        return BranchReadScope.resolveReadBranchId();
    }

    private void validateWarehouseAccess(Long tenantId, Long companyId, Long warehouseId, Long resolvedBranchId) {
        if (warehouseId == null || warehouseRepository == null) {
            return;
        }
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
                .orElseThrow(() -> new WarehouseNotFoundException(
                        "Warehouse not found with ID: " + warehouseId));
        if (resolvedBranchId != null) {
            if (warehouse.getBranchId() == null || !resolvedBranchId.equals(warehouse.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Warehouse " + warehouseId + " does not belong to branch " + resolvedBranchId);
            }
        }
        if (branchScopeGuard != null) {
            if (warehouse.getBranchId() == null && !branchScopeGuard.hasAllBranchAccess()) {
                throw new UnauthorizedBranchAccessException(
                        "Warehouse " + warehouseId + " is not assigned to an authorized branch");
            }
            branchScopeGuard.assertWarehouseBranchAccess(warehouse.getBranchId(), resolvedBranchId);
        }
    }

}
