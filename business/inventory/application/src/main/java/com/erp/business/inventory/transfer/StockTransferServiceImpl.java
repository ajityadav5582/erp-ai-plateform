package com.erp.business.inventory.transfer;

import com.erp.business.inventory.domain.*;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockTransferRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.util.FiscalYearCodeFormatter;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.shared.event.StockTransferDispatchedEvent;
import com.erp.platform.shared.event.StockTransferReceivedEvent;
import com.erp.platform.shared.numbering.DocumentNumberService;
import com.erp.business.inventory.transfer.dto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class StockTransferServiceImpl implements StockTransferService {

    private static final String DOCUMENT_TYPE = "STOCK_TRANSFER";
    private static final String NUMBER_PREFIX = "TRF-";
    private static final String REF_DISPATCH = "STOCK_TRANSFER_DISPATCH";
    private static final String REF_RECEIVE = "STOCK_TRANSFER_RECEIPT";

    private final StockTransferRepository transferRepository;
    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final UnitRepository unitRepository;
    private final StockMovementService stockMovementService;
    private final DocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;
    private final ApplicationEventPublisher eventPublisher;

    private BranchScopeGuard branchScopeGuard;
    private BranchRepository branchRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private CompanyFiscalYearRepository fiscalYearRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchRepository(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setFiscalYearRepository(CompanyFiscalYearRepository fiscalYearRepository) {
        this.fiscalYearRepository = fiscalYearRepository;
    }

    @Override
    public StockTransferResponse createTransfer(Long tenantId, Long companyId, CreateStockTransferRequest request) {
        if (request.sourceWarehouseId().equals(request.destinationWarehouseId())) {
            throw new IllegalArgumentException("Source and destination warehouse cannot be the same");
        }

        Warehouse sourceWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.sourceWarehouseId())
                .orElseThrow(() -> new IllegalArgumentException("Source warehouse not found: " + request.sourceWarehouseId()));
        if (!Boolean.TRUE.equals(sourceWh.getIsActive())) {
            throw new IllegalArgumentException("Source warehouse is inactive: " + sourceWh.getId());
        }
        Warehouse destWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.destinationWarehouseId())
                .orElseThrow(() -> new IllegalArgumentException("Destination warehouse not found: " + request.destinationWarehouseId()));
        if (!Boolean.TRUE.equals(destWh.getIsActive())) {
            throw new IllegalArgumentException("Destination warehouse is inactive: " + destWh.getId());
        }

        // Source warehouse must belong to the caller's authorized active branch;
        // destination warehouse may live in another branch of the same company.
        if (branchScopeGuard != null) {
            branchScopeGuard.assertEntityBranchAccess(sourceWh.getBranchId());
            if (destWh.getBranchId() != null) {
                branchScopeGuard.verifyBranchOwnership(tenantId, companyId, destWh.getBranchId());
            }
        }

        LocalDate date = request.transferDate() != null ? request.transferDate() : LocalDate.now();
        Long fiscalYearId = context != null ? context.findFiscalYearId() : null;
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, date);
        }
        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + date.getYear();
        String branchCode = resolveTransferBranchCode(tenantId, companyId, sourceWh.getBranchId());
        String fyCode = resolveTransferFyCode(tenantId, companyId, fiscalYearId, date);
        String fyPrefix = NUMBER_PREFIX + branchCode + "-" + fyCode + "-";
        String transferNumber = documentNumberService.nextNumber(
                tenantId, companyId, sourceWh.getBranchId(), DOCUMENT_TYPE, periodKey, fyPrefix);

        StockTransfer transfer = StockTransfer.createDraft(
                transferNumber, date, sourceWh.getId(), destWh.getId(),
                request.vehicleNumber(), request.driverName(), request.driverPhone(), request.notes());
        transfer.setFiscalYearId(fiscalYearId);
        transfer.assignScope(tenantId, companyId);

        int lineNo = 1;
        for (StockTransferLineRequest lr : request.lines()) {
            Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, lr.itemId())
                    .orElseThrow(() -> new IllegalArgumentException("Item not found: " + lr.itemId()));

            String uomCode = lr.uomCode();
            Long uomId = lr.uomId();
            if (uomId != null && (uomCode == null || uomCode.isBlank())) {
                Optional<Unit> requestedUnit = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, uomId);
                if (requestedUnit.isPresent()) {
                    uomCode = requestedUnit.get().getCode();
                } else if (item.getUom() != null) {
                    uomId = item.getUom().getId();
                    uomCode = item.getUom().getCode();
                } else {
                    uomId = null;
                    uomCode = "PCS";
                }
            } else if (uomCode == null || uomCode.isBlank()) {
                uomCode = item.getUom() != null ? item.getUom().getCode() : "PCS";
                if (uomId == null && item.getUom() != null) {
                    uomId = item.getUom().getId();
                }
            }

            BigDecimal cost = lr.unitCost() != null ? lr.unitCost()
                    : (item.getPurchasePrice() != null ? item.getPurchasePrice() : BigDecimal.ZERO);

            transfer.addLine(StockTransferLine.create(lineNo++, item.getId(), uomId, uomCode, lr.requestedQuantity(), cost, lr.notes()));
        }

        StockTransfer saved = transferRepository.save(transfer);
        return mapToResponse(saved, tenantId, companyId);
    }

    private void assertTransferFiscalYearWritable(StockTransfer transfer) {
        if (context == null || transfer == null) {
            return;
        }
        if (transfer.getFiscalYearId() != null && transfer.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(transfer.getFiscalYearId(), transfer.getTransferDate());
        } else {
            Long fyId = BusinessContextAccessor.resolveWritableFiscalYear(context, transfer.getTransferDate());
            transfer.assignFiscalYear(fyId);
        }
    }

    @Override
    public StockTransferResponse dispatchTransfer(Long tenantId, Long companyId, Long id) {
        StockTransfer transfer = transferRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Transfer not found: " + id));

        Warehouse srcWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getSourceWarehouseId()).orElse(null);
        Warehouse dstWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getDestinationWarehouseId()).orElse(null);
        Long srcBranchId = srcWh != null ? srcWh.getBranchId() : null;
        Long dstBranchId = dstWh != null ? dstWh.getBranchId() : null;
        if (branchScopeGuard != null && srcWh != null) {
            branchScopeGuard.assertEntityBranchAccess(srcBranchId);
        }
        assertTransferFiscalYearWritable(transfer);

        transfer.dispatch(currentUser());
        StockTransfer saved = transferRepository.save(transfer);

        // Deduct goods from source warehouse via StockMovementService.postIssue
        List<StockMovementLineRequest> moveLines = new ArrayList<>();
        BigDecimal totalCost = BigDecimal.ZERO;
        List<StockTransferDispatchedEvent.StockTransferLineDetail> eventLines = new ArrayList<>();

        for (StockTransferLine line : saved.getLines()) {
            BigDecimal qty = line.getDispatchedQuantity() != null ? line.getDispatchedQuantity() : line.getRequestedQuantity();
            moveLines.add(new StockMovementLineRequest(
                    saved.getSourceWarehouseId(),
                    line.getItemId(),
                    line.getUomCode(),
                    qty
            ));
            BigDecimal unitCost = line.getUnitCost() != null ? line.getUnitCost() : BigDecimal.ZERO;
            BigDecimal lineTotal = unitCost.multiply(qty);
            totalCost = totalCost.add(lineTotal);
            eventLines.add(new StockTransferDispatchedEvent.StockTransferLineDetail(
                    line.getItemId(),
                    null,
                    qty,
                    unitCost,
                    lineTotal
            ));
        }

        StockReceiptRequest issueReq = new StockReceiptRequest(
                REF_DISPATCH,
                saved.getId(),
                saved.getTransferNumber(),
                Instant.now(),
                currentUser(),
                "Stock Transfer Dispatch to Warehouse #" + saved.getDestinationWarehouseId(),
                moveLines,
                srcBranchId,
                saved.getFiscalYearId()
        );
        stockMovementService.postIssueBatch(tenantId, companyId, issueReq);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new StockTransferDispatchedEvent(
                    tenantId,
                    companyId,
                    saved.getFiscalYearId(),
                    saved.getId(),
                    saved.getTransferNumber(),
                    saved.getTransferDate() != null ? saved.getTransferDate() : LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu")),
                    saved.getSourceWarehouseId(),
                    srcBranchId,
                    saved.getDestinationWarehouseId(),
                    dstBranchId,
                    totalCost,
                    eventLines
            ));
        }

        return mapToResponse(saved, tenantId, companyId);
    }

    @Override
    public StockTransferResponse receiveTransfer(Long tenantId, Long companyId, Long id) {
        StockTransfer transfer = transferRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Transfer not found: " + id));

        Warehouse srcWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getSourceWarehouseId()).orElse(null);
        Warehouse dstWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getDestinationWarehouseId()).orElse(null);
        Long srcBranchId = srcWh != null ? srcWh.getBranchId() : null;
        Long dstBranchId = dstWh != null ? dstWh.getBranchId() : null;
        if (branchScopeGuard != null && dstWh != null) {
            if (branchScopeGuard.hasAllBranchAccess()) {
                branchScopeGuard.assertBranchAccess(dstBranchId);
            } else {
                branchScopeGuard.assertEntityBranchAccess(dstBranchId);
            }
        }
        assertTransferFiscalYearWritable(transfer);

        transfer.receive(currentUser());
        StockTransfer saved = transferRepository.save(transfer);

        // Inbound receipt of goods at destination warehouse
        List<StockMovementLineRequest> moveLines = new ArrayList<>();
        BigDecimal totalCost = BigDecimal.ZERO;
        List<StockTransferReceivedEvent.StockTransferLineDetail> eventLines = new ArrayList<>();

        for (StockTransferLine line : saved.getLines()) {
            BigDecimal qty = line.getReceivedQuantity() != null ? line.getReceivedQuantity() : line.getRequestedQuantity();
            moveLines.add(new StockMovementLineRequest(
                    saved.getDestinationWarehouseId(),
                    line.getItemId(),
                    line.getUomCode(),
                    qty
            ));
            BigDecimal unitCost = line.getUnitCost() != null ? line.getUnitCost() : BigDecimal.ZERO;
            BigDecimal lineTotal = unitCost.multiply(qty);
            totalCost = totalCost.add(lineTotal);
            eventLines.add(new StockTransferReceivedEvent.StockTransferLineDetail(
                    line.getItemId(),
                    null,
                    qty,
                    unitCost,
                    lineTotal
            ));
        }

        StockReceiptRequest receiptReq = new StockReceiptRequest(
                REF_RECEIVE,
                saved.getId(),
                saved.getTransferNumber(),
                Instant.now(),
                currentUser(),
                "Stock Transfer Receipt from Warehouse #" + saved.getSourceWarehouseId(),
                moveLines,
                dstBranchId,
                saved.getFiscalYearId()
        );
        stockMovementService.postReceiptBatch(tenantId, companyId, receiptReq);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new StockTransferReceivedEvent(
                    tenantId,
                    companyId,
                    saved.getFiscalYearId(),
                    saved.getId(),
                    saved.getTransferNumber(),
                    LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu")),
                    saved.getSourceWarehouseId(),
                    srcBranchId,
                    saved.getDestinationWarehouseId(),
                    dstBranchId,
                    totalCost,
                    eventLines
            ));
        }

        return mapToResponse(saved, tenantId, companyId);
    }

    @Override
    public StockTransferResponse cancelTransfer(Long tenantId, Long companyId, Long id, String reason) {
        StockTransfer transfer = transferRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Transfer not found: " + id));

        Warehouse srcWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getSourceWarehouseId()).orElse(null);
        Long srcBranchId = srcWh != null ? srcWh.getBranchId() : null;
        if (branchScopeGuard != null && srcWh != null) {
            if (branchScopeGuard.hasAllBranchAccess()) {
                branchScopeGuard.assertBranchAccess(srcBranchId);
            } else {
                branchScopeGuard.assertEntityBranchAccess(srcBranchId);
            }
        }
        assertTransferFiscalYearWritable(transfer);

        boolean wasDispatched = transfer.getStatus() == StockTransferStatus.DISPATCHED;
        transfer.cancel(currentUser(), reason != null ? reason : "Cancelled by user");
        StockTransfer saved = transferRepository.save(transfer);

        if (wasDispatched) {
            // Restore inventory back into source warehouse
            List<StockMovementLineRequest> moveLines = new ArrayList<>();
            for (StockTransferLine line : saved.getLines()) {
                moveLines.add(new StockMovementLineRequest(
                        saved.getSourceWarehouseId(),
                        line.getItemId(),
                        line.getUomCode(),
                        line.getDispatchedQuantity() != null ? line.getDispatchedQuantity() : line.getRequestedQuantity()
                ));
            }
            StockReceiptRequest reverseReq = new StockReceiptRequest(
                    REF_DISPATCH,
                    saved.getId(),
                    saved.getTransferNumber(),
                    Instant.now(),
                    currentUser(),
                    "Reversal of Dispatched Transfer: " + reason,
                    moveLines,
                    srcBranchId,
                    saved.getFiscalYearId()
            );
            stockMovementService.reverseIssueBatch(tenantId, companyId, reverseReq);
        }

        return mapToResponse(saved, tenantId, companyId);
    }

    @Override
    @Transactional(readOnly = true)
    public StockTransferResponse getTransferById(Long tenantId, Long companyId, Long id) {
        StockTransfer transfer = transferRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Transfer not found: " + id));
        Warehouse srcWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getSourceWarehouseId()).orElse(null);
        Warehouse dstWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getDestinationWarehouseId()).orElse(null);
        assertReadableTransfer(srcWh != null ? srcWh.getBranchId() : null, dstWh != null ? dstWh.getBranchId() : null);
        return mapToResponse(transfer, tenantId, companyId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockTransferResponse> listTransfers(Long tenantId, Long companyId,
                                                     Long sourceWarehouseId, Long destinationWarehouseId,
                                                     StockTransferStatus status, String term, Pageable pageable) {
        return listTransfers(tenantId, companyId, sourceWarehouseId, destinationWarehouseId, status, term, false, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockTransferResponse> listTransfers(Long tenantId, Long companyId,
                                                     Long sourceWarehouseId, Long destinationWarehouseId,
                                                     StockTransferStatus status, String term,
                                                     boolean includeAllBranches, Pageable pageable) {
        Long branchId;
        if (branchScopeGuard != null) {
            branchId = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(null, includeAllBranches);
        } else {
            branchId = includeAllBranches ? null : requireReadBranch();
        }

        String pattern = (term != null && !term.isBlank())
                ? "%" + term.trim().toLowerCase(Locale.ROOT) + "%"
                : null;

        Page<StockTransfer> page;
        if (branchId == null) {
            page = (pattern == null)
                    ? transferRepository.findWithFiltersNoTerm(
                            tenantId, companyId, sourceWarehouseId, destinationWarehouseId, status, pageable)
                    : transferRepository.findWithFiltersWithPattern(
                            tenantId, companyId, sourceWarehouseId, destinationWarehouseId, status, pattern, pageable);
        } else {
            List<Long> warehouseIds = warehouseRepository
                    .findWarehouseIdsByTenantIdAndCompanyIdAndBranchId(tenantId, companyId, branchId);
            if (warehouseIds.isEmpty()) {
                return Page.empty(pageable);
            }
            page = (pattern == null)
                    ? transferRepository.findWithFiltersNoTermAndWarehouseIdIn(
                            tenantId, companyId, sourceWarehouseId, destinationWarehouseId, status, warehouseIds, pageable)
                    : transferRepository.findWithFiltersWithPatternAndWarehouseIdIn(
                            tenantId, companyId, sourceWarehouseId, destinationWarehouseId, status, pattern, warehouseIds, pageable);
        }

        if (page.isEmpty()) {
            return Page.empty(pageable);
        }

        Set<Long> whIds = new HashSet<>();
        Set<Long> itemIds = new HashSet<>();
        for (StockTransfer t : page.getContent()) {
            if (t.getSourceWarehouseId() != null) whIds.add(t.getSourceWarehouseId());
            if (t.getDestinationWarehouseId() != null) whIds.add(t.getDestinationWarehouseId());
            for (StockTransferLine l : t.getLines()) {
                if (l.getItemId() != null) itemIds.add(l.getItemId());
            }
        }
        Map<Long, Warehouse> warehouseMap = whIds.isEmpty()
                ? Map.of()
                : warehouseRepository.findAllById(whIds).stream()
                        .filter(w -> tenantId.equals(w.getTenantId()) && companyId.equals(w.getCompanyId()))
                        .collect(Collectors.toMap(Warehouse::getId, w -> w, (a, b) -> a));
        Map<Long, Branch> branchMap = loadBranchMap(tenantId, companyId, warehouseMap.values());
        Map<Long, Item> itemMap = itemIds.isEmpty()
                ? Map.of()
                : itemRepository.findAllById(itemIds).stream()
                        .collect(Collectors.toMap(Item::getId, i -> i, (a, b) -> a));

        return page.map(t -> toResponse(t, warehouseMap, branchMap, itemMap));
    }

    private StockTransferResponse mapToResponse(StockTransfer transfer, Long tenantId, Long companyId) {
        Map<Long, Warehouse> warehouseMap = new HashMap<>();
        warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getSourceWarehouseId())
                .ifPresent(w -> warehouseMap.put(w.getId(), w));
        warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getDestinationWarehouseId())
                .ifPresent(w -> warehouseMap.put(w.getId(), w));
        Map<Long, Branch> branchMap = loadBranchMap(tenantId, companyId, warehouseMap.values());

        Set<Long> itemIds = transfer.getLines().stream()
                .map(StockTransferLine::getItemId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Item> itemMap = itemIds.isEmpty()
                ? Map.of()
                : itemRepository.findAllById(itemIds).stream()
                        .collect(Collectors.toMap(Item::getId, i -> i, (a, b) -> a));

        return toResponse(transfer, warehouseMap, branchMap, itemMap);
    }

    private Map<Long, Branch> loadBranchMap(Long tenantId, Long companyId, Collection<Warehouse> warehouses) {
        if (branchRepository == null || warehouses.isEmpty()) {
            return Map.of();
        }
        Set<Long> branchIds = warehouses.stream()
                .map(Warehouse::getBranchId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (branchIds.isEmpty()) {
            return Map.of();
        }
        return branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                .filter(b -> branchIds.contains(b.getId()))
                .collect(Collectors.toMap(Branch::getId, b -> b, (a, b) -> a));
    }

    private StockTransferResponse toResponse(StockTransfer transfer,
                                             Map<Long, Warehouse> warehouseMap,
                                             Map<Long, Branch> branchMap,
                                             Map<Long, Item> itemMap) {
        Warehouse sourceWh = warehouseMap.get(transfer.getSourceWarehouseId());
        Warehouse destWh = warehouseMap.get(transfer.getDestinationWarehouseId());
        Branch sourceBranch = (sourceWh != null && sourceWh.getBranchId() != null)
                ? branchMap.get(sourceWh.getBranchId()) : null;
        Branch destBranch = (destWh != null && destWh.getBranchId() != null)
                ? branchMap.get(destWh.getBranchId()) : null;

        List<StockTransferLineResponse> lineResponses = transfer.getLines().stream().map(l -> {
            Item it = itemMap.get(l.getItemId());
            return new StockTransferLineResponse(
                    l.getId(),
                    l.getLineNumber(),
                    l.getItemId(),
                    it != null ? it.getSku() : null,
                    it != null ? it.getNameEn() : null,
                    l.getUomId(),
                    l.getUomCode(),
                    l.getRequestedQuantity(),
                    l.getDispatchedQuantity(),
                    l.getReceivedQuantity(),
                    l.getUnitCost(),
                    l.getNotes()
            );
        }).toList();

        return new StockTransferResponse(
                transfer.getId(),
                transfer.getTransferNumber(),
                transfer.getTransferDate(),
                transfer.getSourceWarehouseId(),
                sourceWh != null ? sourceWh.getName() : null,
                sourceWh != null ? sourceWh.getCode() : null,
                sourceWh != null ? sourceWh.getBranchId() : null,
                sourceBranch != null ? sourceBranch.getBranchName() : null,
                sourceBranch != null ? sourceBranch.getBranchCode() : null,
                transfer.getDestinationWarehouseId(),
                destWh != null ? destWh.getName() : null,
                destWh != null ? destWh.getCode() : null,
                destWh != null ? destWh.getBranchId() : null,
                destBranch != null ? destBranch.getBranchName() : null,
                destBranch != null ? destBranch.getBranchCode() : null,
                transfer.getStatus(),
                transfer.getDispatchedAt(),
                transfer.getDispatchedBy(),
                transfer.getReceivedAt(),
                transfer.getReceivedBy(),
                transfer.getCancelledAt(),
                transfer.getCancelledBy(),
                transfer.getCancellationReason(),
                transfer.getVehicleNumber(),
                transfer.getDriverName(),
                transfer.getDriverPhone(),
                transfer.getNotes(),
                lineResponses,
                transfer.getCreatedAt()
        );
    }

    private void assertReadableTransfer(Long srcBranchId, Long dstBranchId) {
        if (branchScopeGuard == null || branchScopeGuard.hasAllBranchAccess()) {
            return;
        }
        Long branchId = requireReadBranch();
        branchScopeGuard.assertBranchAccess(branchId);
        if (!Objects.equals(branchId, srcBranchId) && !Objects.equals(branchId, dstBranchId)) {
            throw new UnauthorizedBranchAccessException(
                    "Transfer is not accessible from branch " + branchId);
        }
    }

    private String currentUser() {
        return context.getUserId() != null ? context.getUserId() : "system";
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

    private String resolveTransferBranchCode(Long tenantId, Long companyId, Long branchId) {
        if (branchId != null && branchRepository != null) {
            return branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                    .map(Branch::getBranchCode)
                    .filter(c -> c != null && !c.isBlank())
                    .map(c -> c.trim().toUpperCase())
                    .orElse("HO");
        }
        return "HO";
    }

    private String resolveTransferFyCode(Long tenantId, Long companyId, Long fiscalYearId, LocalDate txDate) {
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
