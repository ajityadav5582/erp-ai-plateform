package com.erp.business.inventory.adjustment;

import com.erp.business.inventory.adjustment.dto.CreateStockAdjustmentRequest;
import com.erp.business.inventory.adjustment.dto.StockAdjustmentLineRequest;
import com.erp.business.inventory.adjustment.dto.StockAdjustmentLineResponse;
import com.erp.business.inventory.adjustment.dto.StockAdjustmentResponse;
import com.erp.business.inventory.domain.AdjustmentType;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.StockAdjustment;
import com.erp.business.inventory.domain.StockAdjustmentLine;
import com.erp.business.inventory.domain.StockAdjustmentStatus;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.util.FiscalYearCodeFormatter;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.shared.numbering.DocumentNumberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.erp.platform.shared.event.StockAdjustmentPostedEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
@Slf4j
public class StockAdjustmentServiceImpl implements StockAdjustmentService {

    private static final String DOCUMENT_TYPE = "STOCK_ADJUSTMENT";
    private static final String NUMBER_PREFIX = "ADJ-";

    private final StockAdjustmentRepository adjustmentRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final UnitRepository unitRepository;
    private final StockMovementService stockMovementService;
    private final DocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;
    private final ApplicationEventPublisher eventPublisher;

    private BranchScopeGuard branchScopeGuard;
    private BranchRepository branchRepository;
    private CompanyFiscalYearRepository fiscalYearRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchRepository(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setFiscalYearRepository(CompanyFiscalYearRepository fiscalYearRepository) {
        this.fiscalYearRepository = fiscalYearRepository;
    }

    public StockAdjustmentServiceImpl(
            StockAdjustmentRepository adjustmentRepository,
            WarehouseRepository warehouseRepository,
            ItemRepository itemRepository,
            UnitRepository unitRepository,
            StockMovementService stockMovementService,
            DocumentNumberService documentNumberService,
            BusinessContextAccessor context) {
        this(adjustmentRepository, warehouseRepository, itemRepository, unitRepository,
                stockMovementService, documentNumberService, context, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public StockAdjustmentServiceImpl(
            StockAdjustmentRepository adjustmentRepository,
            WarehouseRepository warehouseRepository,
            ItemRepository itemRepository,
            UnitRepository unitRepository,
            StockMovementService stockMovementService,
            DocumentNumberService documentNumberService,
            BusinessContextAccessor context,
            ApplicationEventPublisher eventPublisher) {
        this.adjustmentRepository = adjustmentRepository;
        this.warehouseRepository = warehouseRepository;
        this.itemRepository = itemRepository;
        this.unitRepository = unitRepository;
        this.stockMovementService = stockMovementService;
        this.documentNumberService = documentNumberService;
        this.context = context;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public StockAdjustmentResponse createAdjustment(Long tenantId, Long companyId, CreateStockAdjustmentRequest request) {
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.warehouseId())
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found with ID: " + request.warehouseId()));

        // An adjustment is a branch-scoped write: the caller must be authorized
        // for the warehouse's owning branch.
        if (branchScopeGuard != null) {
            branchScopeGuard.assertBranchAccess(warehouse.getBranchId());
        }

        Long fiscalYearId = (request.fiscalYearId() != null && request.fiscalYearId() > 0)
                ? request.fiscalYearId()
                : (context != null ? context.findFiscalYearId() : null);
        if (fiscalYearId != null && fiscalYearId > 0 && context != null) {
            context.assertFiscalYearWritable(fiscalYearId, request.adjustmentDate());
        }

        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + request.adjustmentDate().getYear();
        String branchCode = resolveBranchCode(tenantId, companyId, warehouse.getBranchId());
        String fyCode = resolveFyCode(tenantId, companyId, fiscalYearId, request.adjustmentDate());
        String fyPrefix = NUMBER_PREFIX + branchCode + "-" + fyCode + "-";
        String adjustmentNumber = documentNumberService.nextNumber(
                tenantId, companyId, warehouse.getBranchId(), DOCUMENT_TYPE, periodKey, fyPrefix);

        StockAdjustment adjustment = StockAdjustment.builder()
                .adjustmentNumber(adjustmentNumber)
                .fiscalYearId(fiscalYearId)
                .warehouseId(warehouse.getId())
                .adjustmentDate(request.adjustmentDate())
                .reason(request.reason())
                .notes(request.notes())
                .status(StockAdjustmentStatus.DRAFT)
                .build();
        adjustment.assignScope(tenantId, companyId);

        for (StockAdjustmentLineRequest lineReq : request.lines()) {
            Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, lineReq.itemId())
                    .orElseThrow(() -> new IllegalArgumentException("Item not found with ID: " + lineReq.itemId()));
            Unit unit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, lineReq.unitId())
                    .orElseThrow(() -> new IllegalArgumentException("Unit not found with ID: " + lineReq.unitId()));

            BigDecimal cost = lineReq.unitCost() != null ? lineReq.unitCost()
                    : (item.getPurchasePrice() != null ? item.getPurchasePrice() : BigDecimal.ZERO);

            StockAdjustmentLine line = StockAdjustmentLine.of(
                    item.getId(), unit.getId(), lineReq.adjustmentType(),
                    lineReq.quantity(), cost, lineReq.notes());
            line.assignScope(tenantId, companyId);
            adjustment.addLine(line);
        }

        StockAdjustment saved = adjustmentRepository.save(adjustment);
        return toResponse(saved, warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public StockAdjustmentResponse getAdjustmentById(Long tenantId, Long companyId, Long id) {
        StockAdjustment adj = loadAdjustment(tenantId, companyId, id);
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, adj.getWarehouseId()).orElse(null);
        return toResponse(adj, warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public StockAdjustmentResponse getAdjustmentByNumber(Long tenantId, Long companyId, String adjustmentNumber) {
        StockAdjustment adj = adjustmentRepository.findByTenantIdAndCompanyIdAndAdjustmentNumber(tenantId, companyId, adjustmentNumber)
                .orElseThrow(() -> new IllegalArgumentException("Stock adjustment not found with number: " + adjustmentNumber));
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, adj.getWarehouseId()).orElse(null);
        return toResponse(adj, warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockAdjustmentResponse> listAdjustments(Long tenantId, Long companyId, Pageable pageable) {
        List<Long> warehouseIds = resolveWarehouseIds(tenantId, companyId);
        return adjustmentRepository.findByTenantIdAndCompanyIdAndWarehouseIdIn(tenantId, companyId, warehouseIds, pageable)
                .map(this::toResponseSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockAdjustmentResponse> listAdjustmentsByWarehouse(Long tenantId, Long companyId, Long warehouseId, Pageable pageable) {
        assertWarehouseInBranch(tenantId, companyId, warehouseId);
        return adjustmentRepository.findByTenantIdAndCompanyIdAndWarehouseId(tenantId, companyId, warehouseId, pageable)
                .map(this::toResponseSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockAdjustmentResponse> listAdjustmentsByStatus(Long tenantId, Long companyId, StockAdjustmentStatus status, Pageable pageable) {
        List<Long> warehouseIds = resolveWarehouseIds(tenantId, companyId);
        return adjustmentRepository.findByTenantIdAndCompanyIdAndStatusAndWarehouseIdIn(tenantId, companyId, status, warehouseIds, pageable)
                .map(this::toResponseSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockAdjustmentResponse> searchAdjustments(Long tenantId, Long companyId, String term, Pageable pageable) {
        List<Long> warehouseIds = resolveWarehouseIds(tenantId, companyId);
        return adjustmentRepository.searchByNumberAndWarehouseIdIn(tenantId, companyId, term, warehouseIds, pageable)
                .map(this::toResponseSummary);
    }

    private void assertAdjustmentFiscalYearWritable(StockAdjustment adjustment) {
        if (context == null || adjustment == null) {
            return;
        }
        if (adjustment.getFiscalYearId() != null && adjustment.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(adjustment.getFiscalYearId(), adjustment.getAdjustmentDate());
        } else {
            Long fyId = BusinessContextAccessor.resolveWritableFiscalYear(context, adjustment.getAdjustmentDate());
            adjustment.assignFiscalYear(fyId);
        }
    }

    @Override
    public StockAdjustmentResponse postAdjustment(Long tenantId, Long companyId, Long id) {
        StockAdjustment adj = loadAdjustment(tenantId, companyId, id);
        assertAdjustmentFiscalYearWritable(adj);
        adj.post(currentUser());
        StockAdjustment saved = adjustmentRepository.save(adj);

        // Apply physical stock movements
        for (StockAdjustmentLine line : saved.getLines()) {
            if (line.getAdjustmentType() == AdjustmentType.INCREASE) {
                stockMovementService.postReceipt(
                        tenantId, companyId, saved.getWarehouseId(),
                        line.getItemId(), line.getUnitId(), line.getQuantity(),
                        DOCUMENT_TYPE, saved.getId(), saved.getAdjustmentNumber(),
                        Instant.now(), currentUser(), line.getNotes());
            } else {
                stockMovementService.reverseReceipt(
                        tenantId, companyId, saved.getWarehouseId(),
                        line.getItemId(), line.getUnitId(), line.getQuantity(),
                        DOCUMENT_TYPE, saved.getId(), saved.getAdjustmentNumber(),
                        Instant.now(), currentUser(), line.getNotes());
            }
        }

        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getWarehouseId()).orElse(null);
        publishAdjustmentEvent(saved, warehouse);
        return toResponse(saved, warehouse);
    }

    @Override
    public StockAdjustmentResponse cancelAdjustment(Long tenantId, Long companyId, Long id) {
        StockAdjustment adj = loadAdjustment(tenantId, companyId, id);
        assertAdjustmentFiscalYearWritable(adj);
        if (adj.getStatus() == StockAdjustmentStatus.POSTED) {
            throw new IllegalStateException("Cannot cancel a POSTED adjustment. Create a counter-adjustment instead.");
        }
        adj.cancel(currentUser());
        StockAdjustment saved = adjustmentRepository.save(adj);
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getWarehouseId()).orElse(null);
        publishAdjustmentEvent(saved, warehouse);
        return toResponse(saved, warehouse);
    }

    private StockAdjustment loadAdjustment(Long tenantId, Long companyId, Long id) {
        return adjustmentRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Stock adjustment not found with ID: " + id));
    }

    private StockAdjustmentResponse toResponse(StockAdjustment adj, Warehouse warehouse) {
        List<Long> itemIds = adj.getLines().stream().map(StockAdjustmentLine::getItemId).toList();
        List<Long> unitIds = adj.getLines().stream().map(StockAdjustmentLine::getUnitId).toList();

        Map<Long, Item> itemMap = itemRepository.findAllById(itemIds).stream()
                .collect(Collectors.toMap(Item::getId, i -> i));
        Map<Long, Unit> unitMap = unitRepository.findAllById(unitIds).stream()
                .collect(Collectors.toMap(Unit::getId, u -> u));

        List<StockAdjustmentLineResponse> lineResponses = adj.getLines().stream()
                .map(line -> {
                    Item item = itemMap.get(line.getItemId());
                    Unit unit = unitMap.get(line.getUnitId());
                    return new StockAdjustmentLineResponse(
                            line.getId(),
                            line.getItemId(),
                            item != null ? item.getSku() : null,
                            item != null ? item.getNameEn() : null,
                            line.getUnitId(),
                            unit != null ? unit.getCode() : null,
                            line.getAdjustmentType(),
                            line.getQuantity(),
                            line.getUnitCost(),
                            line.getLineTotal(),
                            line.getNotes()
                    );
                })
                .toList();

        return new StockAdjustmentResponse(
                adj.getId(),
                adj.getTenantId(),
                adj.getCompanyId(),
                adj.getAdjustmentNumber(),
                adj.getWarehouseId(),
                warehouse != null ? warehouse.getCode() : null,
                warehouse != null ? warehouse.getName() : null,
                adj.getAdjustmentDate(),
                adj.getReason(),
                adj.getStatus(),
                adj.getTotalCost(),
                adj.getNotes(),
                adj.getPostedAt(),
                adj.getPostedBy(),
                adj.getCancelledAt(),
                adj.getCancelledBy(),
                lineResponses,
                adj.getVersion()
        );
    }

    private StockAdjustmentResponse toResponseSummary(StockAdjustment adj) {
        return new StockAdjustmentResponse(
                adj.getId(),
                adj.getTenantId(),
                adj.getCompanyId(),
                adj.getAdjustmentNumber(),
                adj.getWarehouseId(),
                null,
                null,
                adj.getAdjustmentDate(),
                adj.getReason(),
                adj.getStatus(),
                adj.getTotalCost(),
                adj.getNotes(),
                adj.getPostedAt(),
                adj.getPostedBy(),
                adj.getCancelledAt(),
                adj.getCancelledBy(),
                new ArrayList<>(),
                adj.getVersion()
        );
    }

    private String currentUser() {
        return context.getUserId();
    }

    private void publishAdjustmentEvent(StockAdjustment adj, Warehouse warehouse) {
        if (eventPublisher == null || adj == null) return;
        try {
            BigDecimal totalIncrease = BigDecimal.ZERO;
            BigDecimal totalDecrease = BigDecimal.ZERO;
            List<StockAdjustmentPostedEvent.StockAdjustmentLineDetail> lineDetails = new ArrayList<>();

            for (StockAdjustmentLine line : adj.getLines()) {
                BigDecimal lineTotal = line.getLineTotal() != null ? line.getLineTotal() : BigDecimal.ZERO;
                if (line.getAdjustmentType() == AdjustmentType.INCREASE) {
                    totalIncrease = totalIncrease.add(lineTotal);
                } else {
                    totalDecrease = totalDecrease.add(lineTotal);
                }
                lineDetails.add(new StockAdjustmentPostedEvent.StockAdjustmentLineDetail(
                        line.getItemId(),
                        null,
                        null,
                        line.getAdjustmentType() != null ? line.getAdjustmentType().name() : "DECREASE",
                        line.getQuantity(),
                        line.getUnitCost(),
                        line.getLineTotal()
                ));
            }

            String overallType = totalIncrease.compareTo(totalDecrease) >= 0 ? "INCREASE" : "DECREASE";
            BigDecimal netAmount = totalIncrease.subtract(totalDecrease).abs();
            if (netAmount.compareTo(BigDecimal.ZERO) == 0) {
                netAmount = totalIncrease.signum() > 0 ? totalIncrease : totalDecrease;
            }

            eventPublisher.publishEvent(new StockAdjustmentPostedEvent(
                    adj.getTenantId(),
                    adj.getCompanyId(),
                    warehouse != null ? warehouse.getBranchId() : null,
                    adj.getFiscalYearId(),
                    adj.getId(),
                    adj.getAdjustmentNumber(),
                    adj.getAdjustmentDate(),
                    adj.getWarehouseId(),
                    warehouse != null ? warehouse.getName() : null,
                    overallType,
                    netAmount,
                    adj.getReason() != null ? adj.getReason().name() : null,
                    Instant.now(),
                    currentUser(),
                    lineDetails
            ));
        } catch (Exception ex) {
            log.error("Failed to publish StockAdjustmentPostedEvent for adjustment {}", adj.getAdjustmentNumber(), ex);
        }
    }

    /**
     * Resolves the branch a read must be scoped to, failing closed when none is selected.
     */
    private Long requireReadBranch() {
        Long branchId = BranchReadScope.resolveReadBranchId();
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
        com.erp.business.inventory.domain.Warehouse warehouse =
                warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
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

    private String resolveBranchCode(Long tenantId, Long companyId, Long branchId) {
        if (branchId != null && branchRepository != null) {
            return branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                    .map(Branch::getBranchCode)
                    .filter(c -> c != null && !c.isBlank())
                    .map(c -> c.trim().toUpperCase())
                    .orElse("HO");
        }
        return "HO";
    }

    private String resolveFyCode(Long tenantId, Long companyId, Long fiscalYearId, LocalDate txDate) {
        if (fiscalYearId != null && fiscalYearId > 0 && fiscalYearRepository != null) {
            CompanyFiscalYear fy = fiscalYearRepository
                    .findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                    .orElse(null);
            if (fy != null && fy.getCode() != null && !fy.getCode().isBlank()) {
                return FiscalYearCodeFormatter.format(fy.getCode().replace("-", "/"));
            }
        }
        LocalDate d = txDate != null ? txDate : LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu"));
        NepaliDate bs = NepaliDateConverter.fromAd(d);
        int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
        return FiscalYearCodeFormatter.format(startYear + "/" + String.format("%02d", (startYear + 1) % 100));
    }
}
