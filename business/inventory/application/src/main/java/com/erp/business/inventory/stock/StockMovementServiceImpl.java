package com.erp.business.inventory.stock;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.StockBalance;
import com.erp.business.inventory.domain.StockMovement;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.business.inventory.domain.StockMovementType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Default {@link StockMovementService} implementation.
 *
 * <p>Posts an immutable ledger entry and updates the denormalized balance
 * in the same transaction. The balance is a cache of the ledger, not a
 * second source of truth: if they ever disagree, the ledger wins and the
 * balance can be rebuilt by replaying movements.
 *
 * <p>Reads run {@code readOnly = true} so Hibernate can skip dirty checking
 * and flushes on the query paths.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StockMovementServiceImpl implements StockMovementService {

    private final StockMovementRepository movementRepository;
    private final StockBalanceRepository balanceRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final UnitRepository unitRepository;

    private BranchScopeGuard branchScopeGuard;
    private BusinessContextAccessor businessContextAccessor;
    private CompanyFiscalYearRepository fiscalYearRepository;
    private com.erp.platform.identity.infrastructure.persistence.CompanyRepository companyRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBusinessContextAccessor(BusinessContextAccessor businessContextAccessor) {
        this.businessContextAccessor = businessContextAccessor;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setFiscalYearRepository(CompanyFiscalYearRepository fiscalYearRepository) {
        this.fiscalYearRepository = fiscalYearRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCompanyRepository(com.erp.platform.identity.infrastructure.persistence.CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @Override
    @Transactional
    public StockMovement postReceipt(Long tenantId, Long companyId,
                                     Long warehouseId, Long itemId, Long unitId,
                                     BigDecimal quantity,
                                     String referenceType, Long referenceId, String referenceNumber,
                                     Instant movementDate, String postedBy, String notes) {
        return post(tenantId, companyId, StockMovementType.IN,
                warehouseId, itemId, unitId, quantity,
                referenceType, referenceId, referenceNumber,
                movementDate, postedBy, notes);
    }

    @Override
    @Transactional
    public StockMovement reverseReceipt(Long tenantId, Long companyId,
                                        Long warehouseId, Long itemId, Long unitId,
                                        BigDecimal quantity,
                                        String referenceType, Long referenceId, String referenceNumber,
                                        Instant movementDate, String postedBy, String notes) {
        // A reversal is an outbound movement against the same reference, so
        // the ledger shows both the receipt and its undo. The original row
        // is never deleted - the ledger is append-only.
        return post(tenantId, companyId, StockMovementType.OUT,
                warehouseId, itemId, unitId, quantity,
                referenceType, referenceId, referenceNumber,
                movementDate, postedBy, notes);
    }

    @Override
    @Transactional
    public StockMovementBatchResult postReceiptBatch(Long tenantId, Long companyId, StockReceiptRequest request) {
        return postBatch(tenantId, companyId, StockMovementType.IN, request);
    }

    @Override
    @Transactional
    public StockMovementBatchResult reverseReceiptBatch(Long tenantId, Long companyId, StockReceiptRequest request) {
        return postBatch(tenantId, companyId, StockMovementType.OUT, request);
    }

    @Override
    @Transactional
    public StockMovementBatchResult postIssueBatch(Long tenantId, Long companyId, StockReceiptRequest request) {
        // Goods leaving for a customer. An outbound (OUT) batch keyed on the
        // delivery reference, so it is idempotent by (referenceType, referenceId)
        // exactly as a receipt is, and never collides with a receipt's rows.
        return postBatch(tenantId, companyId, StockMovementType.OUT, request);
    }

    @Override
    @Transactional
    public StockMovementBatchResult reverseIssueBatch(Long tenantId, Long companyId, StockReceiptRequest request) {
        // A voided delivery: an inbound batch (IN) that reverses a prior issue (OUT),
        // sharing the same reference so the ledger shows both the issue and its undo.
        // It must be IN, not OUT: an OUT here would collide with the original issue's
        // (reference, OUT) idempotency key and be skipped, so the void would never
        // restock. IN restocks and stays idempotent by (reference, IN).
        return postBatch(tenantId, companyId, StockMovementType.IN, request);
    }

    @Override
    @Transactional
    public StockMovementBatchResult postAdjustmentBatch(Long tenantId, Long companyId, StockReceiptRequest request) {
        // Signed adjustment batch (count variance, damage, write-off). Line
        // quantities are signed; idempotent by (reference, ADJUST).
        return postBatch(tenantId, companyId, StockMovementType.ADJUST, request);
    }

    @Override
    @Transactional
    public StockMovementBatchResult reserveBatch(Long tenantId, Long companyId, StockReceiptRequest request) {
        return postBatch(tenantId, companyId, StockMovementType.RESERVE, request);
    }

    @Override
    @Transactional
    public StockMovementBatchResult releaseBatch(Long tenantId, Long companyId, StockReceiptRequest request) {
        return postBatch(tenantId, companyId, StockMovementType.RELEASE, request);
    }

    /**
     * The single idempotent write path for a batch.
     *
     * <p>If rows of the given type already exist for the request's
     * {@code (referenceType, referenceId)} the batch is treated as already
     * applied and returned unchanged - this is what makes a caller's retry
     * after a timeout or crash safe. Otherwise every line is posted inside this
     * transaction, so a partial failure leaves nothing behind.
     */
    private StockMovementBatchResult postBatch(Long tenantId, Long companyId,
                                          StockMovementType type, StockReceiptRequest request) {
        for (var line : request.lines()) {
            validateWarehouseAccess(tenantId, companyId, line.warehouseId(), request.sourceBranchId());
        }
        List<StockMovement> existing = movementRepository
                .findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                        tenantId, companyId, request.referenceType(), request.referenceId(), type);
        if (!existing.isEmpty()) {
            log.debug("Batch {} for {} {} already applied ({} rows); returning existing",
                    type, request.referenceType(), request.referenceId(), existing.size());
            return new StockMovementBatchResult(existing, true);
        }

        Instant when = request.movementDate() != null ? request.movementDate() : Instant.now();
        List<StockMovement> posted = new ArrayList<>();

        // Sort lines deterministically by (warehouseId, itemId, uomCode) before acquiring row locks
        // to prevent multi-row deadlocks when concurrent transactions process overlapping items.
        List<StockMovementLineRequest> sortedLines = new ArrayList<>(request.lines());
        sortedLines.sort(java.util.Comparator
                .comparing(StockMovementLineRequest::warehouseId, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                .thenComparing(StockMovementLineRequest::itemId, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                .thenComparing(StockMovementLineRequest::uomCode, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())));

        for (StockMovementLineRequest line : sortedLines) {
            Long unitId = resolveUnitId(tenantId, companyId, line.uomCode());
            posted.add(post(tenantId, companyId, type,
                    line.warehouseId(), line.itemId(), unitId, line.quantity(),
                    line.effectiveFreeQty(),
                    line.unitCost(), line.batchNumber(), line.expiryDate(),
                    request.referenceType(), request.referenceId(), request.referenceNumber(),
                    when, request.postedBy(), request.notes(),
                    request.sourceBranchId(), request.fiscalYearId()));
        }
        return new StockMovementBatchResult(posted, false);
    }

    /**
     * Resolves a unit-of-measure code to the unit id within the caller's
     * tenant/company. The caller sends the code, not an id, because it does not
     * hold Inventory's unit master and an id from another scope would be
     * rejected here anyway.
     */
    private Long resolveUnitId(Long tenantId, Long companyId, String uomCode) {
        String normalized = uomCode != null ? uomCode.trim().toUpperCase() : "";
        return unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, normalized)
                .map(Unit::getId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unit '" + uomCode + "' not found in this company"));
    }

    @Override
    @Transactional
    public StockMovement postIssue(Long tenantId, Long companyId,
                                   Long warehouseId, Long itemId, Long unitId,
                                   BigDecimal quantity,
                                   String referenceType, Long referenceId, String referenceNumber,
                                   Instant movementDate, String postedBy, String notes) {
        return post(tenantId, companyId, StockMovementType.OUT,
                warehouseId, itemId, unitId, quantity,
                referenceType, referenceId, referenceNumber,
                movementDate, postedBy, notes);
    }

    @Override
    @Transactional
    public StockMovement postAdjustment(Long tenantId, Long companyId,
                                        Long warehouseId, Long itemId, Long unitId,
                                        BigDecimal quantity,
                                        String referenceType, Long referenceId, String referenceNumber,
                                        Instant movementDate, String postedBy, String notes) {
        return post(tenantId, companyId, StockMovementType.ADJUST,
                warehouseId, itemId, unitId, quantity,
                referenceType, referenceId, referenceNumber,
                movementDate, postedBy, notes);
    }

    @Override
    @Transactional
    public StockMovement reserve(Long tenantId, Long companyId,
                                 Long warehouseId, Long itemId, Long unitId,
                                 BigDecimal quantity,
                                 String referenceType, Long referenceId, String referenceNumber,
                                 Instant movementDate, String postedBy, String notes) {
        return post(tenantId, companyId, StockMovementType.RESERVE,
                warehouseId, itemId, unitId, quantity,
                referenceType, referenceId, referenceNumber,
                movementDate, postedBy, notes);
    }

    @Override
    @Transactional
    public StockMovement release(Long tenantId, Long companyId,
                                 Long warehouseId, Long itemId, Long unitId,
                                 BigDecimal quantity,
                                 String referenceType, Long referenceId, String referenceNumber,
                                 Instant movementDate, String postedBy, String notes) {
        return post(tenantId, companyId, StockMovementType.RELEASE,
                warehouseId, itemId, unitId, quantity,
                referenceType, referenceId, referenceNumber,
                movementDate, postedBy, notes);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovement> listByWarehouse(Long tenantId, Long companyId,
                                               Long warehouseId, Pageable pageable) {
        assertWarehouseInBranch(tenantId, companyId, warehouseId);
        return movementRepository.findByTenantIdAndCompanyIdAndWarehouseId(
                tenantId, companyId, warehouseId, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovement> listByItem(Long tenantId, Long companyId,
                                          Long itemId, Pageable pageable) {
        List<Long> warehouseIds = resolveWarehouseIds(tenantId, companyId);
        return movementRepository.findByTenantIdAndCompanyIdAndItemIdAndWarehouseIdIn(
                tenantId, companyId, itemId, warehouseIds, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovement> listByWarehouseAndItem(Long tenantId, Long companyId,
                                                      Long warehouseId, Long itemId, Pageable pageable) {
        assertWarehouseInBranch(tenantId, companyId, warehouseId);
        return movementRepository.findByTenantIdAndCompanyIdAndWarehouseIdAndItemId(
                tenantId, companyId, warehouseId, itemId, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockMovement> findByReference(Long tenantId, Long companyId, String referenceType, Long referenceId) {
        List<Long> warehouseIds = resolveWarehouseIds(tenantId, companyId);
        return movementRepository.findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndWarehouseIdIn(
                tenantId, companyId, referenceType, referenceId, warehouseIds);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal onHand(Long tenantId, Long companyId,
                             Long warehouseId, Long itemId, Long unitId) {
        return balanceRepository
                .findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(
                        tenantId, companyId, warehouseId, itemId, unitId)
                .map(StockBalance::getOnHandQty)
                .orElse(BigDecimal.ZERO);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal available(Long tenantId, Long companyId,
                                Long warehouseId, Long itemId, Long unitId) {
        return balanceRepository
                .findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(
                        tenantId, companyId, warehouseId, itemId, unitId)
                .map(StockBalance::getAvailableQty)
                .orElse(BigDecimal.ZERO);
    }

    /**
     * The single write path for every movement type.
     *
     * <p>Validates the warehouse, item and unit exist in scope, inserts the
     * ledger row, then applies it to the balance. Both writes happen in the
     * caller's transaction, so a failure rolls back the ledger and the
     * balance together.
     */
    private StockMovement post(Long tenantId, Long companyId, StockMovementType type,
                               Long warehouseId, Long itemId, Long unitId,
                               BigDecimal quantity,
                               String referenceType, Long referenceId, String referenceNumber,
                               Instant movementDate, String postedBy, String notes) {
        return post(tenantId, companyId, type, warehouseId, itemId, unitId, quantity,
                null, null, null, referenceType, referenceId, referenceNumber, movementDate, postedBy, notes);
    }

    private StockMovement post(Long tenantId, Long companyId, StockMovementType type,
                               Long warehouseId, Long itemId, Long unitId,
                               BigDecimal quantity,
                               BigDecimal unitCost, String batchNumber, java.time.LocalDate expiryDate,
                               String referenceType, Long referenceId, String referenceNumber,
                               Instant movementDate, String postedBy, String notes) {
        return post(tenantId, companyId, type, warehouseId, itemId, unitId, quantity,
                unitCost, batchNumber, expiryDate, referenceType, referenceId, referenceNumber,
                movementDate, postedBy, notes, null, null);
    }

    private StockMovement post(Long tenantId, Long companyId, StockMovementType type,
                               Long warehouseId, Long itemId, Long unitId,
                               BigDecimal quantity,
                               BigDecimal unitCost, String batchNumber, java.time.LocalDate expiryDate,
                               String referenceType, Long referenceId, String referenceNumber,
                               Instant movementDate, String postedBy, String notes,
                               Long sourceBranchId, Long fiscalYearId) {
        return post(tenantId, companyId, type, warehouseId, itemId, unitId, quantity,
                BigDecimal.ZERO, unitCost, batchNumber, expiryDate,
                referenceType, referenceId, referenceNumber, movementDate, postedBy, notes,
                sourceBranchId, fiscalYearId);
    }

    private StockMovement post(Long tenantId, Long companyId, StockMovementType type,
                               Long warehouseId, Long itemId, Long unitId,
                               BigDecimal quantity,
                               BigDecimal freeQty,
                               BigDecimal unitCost, String batchNumber, java.time.LocalDate expiryDate,
                               String referenceType, Long referenceId, String referenceNumber,
                               Instant movementDate, String postedBy, String notes,
                               Long sourceBranchId, Long fiscalYearId) {

        if (quantity == null || quantity.signum() == 0) {
            throw new IllegalArgumentException("Movement quantity must be non-zero");
        }
        if (type != StockMovementType.ADJUST && quantity.signum() < 0) {
            throw new IllegalArgumentException("Only ADJUST movements may carry a negative quantity");
        }

        validateWarehouseAccess(tenantId, companyId, warehouseId, null);

        Warehouse warehouse = warehouseRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Warehouse " + warehouseId + " not found in this company"));

        Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, itemId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Item " + itemId + " not found in this company"));

        Unit unit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, unitId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unit " + unitId + " not found in this company"));

        // Determine effective unit cost for WAC tracking
        BigDecimal effectiveCost = unitCost;
        if (effectiveCost == null) {
            if (type == StockMovementType.OUT || (type == StockMovementType.ADJUST && quantity.signum() < 0)) {
                effectiveCost = balanceRepository
                        .findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(
                                tenantId, companyId, warehouseId, itemId, unitId)
                        .map(StockBalance::getUnitCost)
                        .filter(c -> c.signum() > 0)
                        .orElse(item.getPurchasePrice() != null ? item.getPurchasePrice() : BigDecimal.ZERO);
            } else if (item.getPurchasePrice() != null) {
                effectiveCost = item.getPurchasePrice();
            } else {
                effectiveCost = BigDecimal.ZERO;
            }
        }

        Long effectiveBranchId = sourceBranchId != null ? sourceBranchId : warehouse.getBranchId();
        Long effectiveFiscalYearId;
        if (fiscalYearId != null) {
            if (fiscalYearId <= 0) {
                throw FiscalYearOperationException.invalidId(String.valueOf(fiscalYearId));
            }
            if (fiscalYearRepository != null
                    && fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId).isEmpty()) {
                throw FiscalYearOperationException.unauthorizedAccess(
                        "Fiscal year " + fiscalYearId + " does not belong to company " + companyId + ".");
            }
            effectiveFiscalYearId = fiscalYearId;
        } else {
            effectiveFiscalYearId = businessContextAccessor != null ? businessContextAccessor.findFiscalYearId() : null;
        }

        StockMovement movement = StockMovement.create(
                tenantId, companyId, type, warehouseId, itemId, unitId, quantity,
                freeQty, effectiveCost, batchNumber, expiryDate,
                referenceType, referenceId, referenceNumber,
                movementDate != null ? movementDate : Instant.now(),
                postedBy, notes, effectiveBranchId, effectiveFiscalYearId);

        StockMovement saved = movementRepository.save(movement);
        applyToBalance(tenantId, companyId, warehouseId, itemId, unitId, saved,
                Boolean.TRUE.equals(warehouse.getAllowNegativeStock()),
                item.getSku(), warehouse.getCode());

        if (type == StockMovementType.OUT && effectiveFiscalYearId != null && companyRepository != null) {
            companyRepository.findById(companyId).ifPresent(company -> {
                if (company.lockStockValuationForFiscalYear(effectiveFiscalYearId)) {
                    companyRepository.save(company);
                }
            });
        }

        log.debug("Posted {} movement {} for item {} in warehouse {}: {}",
                type, saved.getId(), itemId, warehouseId, saved.getSignedQuantity());
        return saved;
    }

    @Override
    @Transactional
    public void allocateLandedCostToBalance(Long tenantId, Long companyId,
                                            Long warehouseId, Long itemId, String uomCode,
                                            BigDecimal receivedQuantity, BigDecimal deltaExtraCost) {
        if (warehouseId == null || itemId == null || receivedQuantity == null || receivedQuantity.signum() <= 0
                || deltaExtraCost == null || deltaExtraCost.signum() == 0) {
            return;
        }
        Long unitId = resolveUnitId(tenantId, companyId, uomCode);
        balanceRepository.findForUpdate(tenantId, companyId, warehouseId, itemId, unitId)
                .ifPresent(balance -> {
                    balance.applyLandedCostDelta(receivedQuantity, deltaExtraCost);
                    balanceRepository.save(balance);
                });
    }

    /**
     * Applies a movement to the denormalized balance, creating the balance
     * row on first touch.
     *
     * <p>An outbound (OUT) movement is refused when it would take on-hand below
     * zero, unless the warehouse explicitly allows negative stock. The check runs
     * against the same balance row that is about to be updated, inside the
     * caller's transaction, so a rejected issue leaves neither a ledger row nor a
     * balance change behind.
     */
    private void applyToBalance(Long tenantId, Long companyId,
                                Long warehouseId, Long itemId, Long unitId,
                                StockMovement movement, boolean allowNegativeStock,
                                String itemSku, String warehouseCode) {
        StockBalance balance;
        try {
            balance = balanceRepository
                    .findForUpdate(tenantId, companyId, warehouseId, itemId, unitId)
                    .orElseGet(() -> balanceRepository.saveAndFlush(
                            StockBalance.create(tenantId, companyId, warehouseId, itemId, unitId)));
        } catch (DataIntegrityViolationException ex) {
            log.debug("Concurrent stock balance creation detected for item {} in warehouse {}, reloading with lock", itemId, warehouseId);
            balance = balanceRepository
                    .findForUpdate(tenantId, companyId, warehouseId, itemId, unitId)
                    .orElseThrow(() -> new IllegalStateException("Failed to load stock balance after concurrent creation", ex));
        }

        boolean reducesOnHand = movement.getMovementType() == StockMovementType.OUT
                || (movement.getMovementType() == StockMovementType.ADJUST
                    && movement.getSignedQuantity().signum() < 0);
        if (reducesOnHand && !allowNegativeStock) {
            BigDecimal resultingOnHand = balance.getOnHandQty().add(movement.getSignedQuantity());
            if (resultingOnHand.signum() < 0) {
                throw new InsufficientStockException(
                        itemSku, warehouseCode, movement.getQuantity().abs(), balance.getOnHandQty());
            }
        }

        if (movement.getMovementType() == StockMovementType.RESERVE && !allowNegativeStock) {
            BigDecimal resultingAvailable = balance.getAvailableQty().subtract(movement.getQuantity());
            if (resultingAvailable.signum() < 0) {
                throw new InsufficientStockException(
                        itemSku, warehouseCode, movement.getQuantity(), balance.getAvailableQty());
            }
        }

        // Apply Moving Weighted Average Cost (WAC) on inbound movements
        if (movement.isInbound() || (movement.getMovementType() == StockMovementType.ADJUST && movement.getSignedQuantity().signum() > 0)) {
            if (movement.getUnitCost() != null && movement.getUnitCost().signum() > 0) {
                balance.applyInboundCost(movement.getQuantity(), movement.getUnitCost());
            }
        }

        balance.applyMovement(movement);
        balanceRepository.save(balance);
    }


    private void validateWarehouseAccess(Long tenantId, Long companyId, Long warehouseId, Long sourceBranchId) {
        if (warehouseId == null || warehouseRepository == null) {
            return;
        }
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
                .orElseThrow(() -> new UnauthorizedBranchAccessException(
                        "Warehouse " + warehouseId + " does not belong to this company"));

        if (branchScopeGuard != null) {
            if (sourceBranchId != null) {
                branchScopeGuard.assertWarehouseWriteAccess(warehouse.getBranchId(), sourceBranchId);
            } else {
                branchScopeGuard.verifyBranchOwnership(tenantId, companyId, warehouse.getBranchId());
            }
        }
    }

    /**
     * Resolves the branch a read must be scoped to, failing closed when none is selected.
     */
    private Long requireReadBranch() {
        Long branchId = com.erp.platform.common.tenancy.BranchReadScope.resolveReadBranchId();
        if (branchId == null) {
            throw new MissingBranchContextException();
        }
        return branchId;
    }

    /**
     * Resolves the set of warehouse ids visible strictly to the selected branch.
     */
    private List<Long> resolveWarehouseIds(Long tenantId, Long companyId) {
        Long branchId = requireReadBranch();
        return warehouseRepository
                .findWarehouseIdsByTenantIdAndCompanyIdAndBranchId(tenantId, companyId, branchId);
    }

    /**
     * Ensures the given warehouse belongs strictly to the selected branch.
     */
    private void assertWarehouseInBranch(Long tenantId, Long companyId, Long warehouseId) {
        Long branchId = requireReadBranch();
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
                .orElseThrow(() -> new UnauthorizedBranchAccessException(
                        "Warehouse " + warehouseId + " does not belong to company " + companyId));
        if (warehouse.getBranchId() == null || !branchId.equals(warehouse.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Warehouse " + warehouseId + " does not belong to branch " + branchId);
        }
        if (branchScopeGuard != null) {
            branchScopeGuard.assertWarehouseBranchAccess(warehouse.getBranchId(), branchId);
        }
    }
}
