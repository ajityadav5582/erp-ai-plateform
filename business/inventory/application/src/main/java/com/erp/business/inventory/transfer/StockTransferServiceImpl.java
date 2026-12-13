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
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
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

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    public StockTransferResponse createTransfer(Long tenantId, Long companyId, CreateStockTransferRequest request) {
        if (request.sourceWarehouseId().equals(request.destinationWarehouseId())) {
            throw new IllegalArgumentException("Source and destination warehouse cannot be the same");
        }

        Warehouse sourceWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.sourceWarehouseId())
                .orElseThrow(() -> new IllegalArgumentException("Source warehouse not found: " + request.sourceWarehouseId()));
        Warehouse destWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.destinationWarehouseId())
                .orElseThrow(() -> new IllegalArgumentException("Destination warehouse not found: " + request.destinationWarehouseId()));

        // A transfer moves stock between two branches, so the caller must be
        // authorized for both the source and the destination branch.
        if (branchScopeGuard != null) {
            branchScopeGuard.assertBranchAccess(sourceWh.getBranchId());
            branchScopeGuard.assertBranchAccess(destWh.getBranchId());
        }

        LocalDate date = request.transferDate() != null ? request.transferDate() : LocalDate.now();
        Long fiscalYearId = context != null ? context.findFiscalYearId() : null;
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, date);
        }
        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + date.getYear();
        String transferNumber = documentNumberService.nextNumber(
                tenantId, companyId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

        StockTransfer transfer = StockTransfer.createDraft(
                transferNumber, date, sourceWh.getId(), destWh.getId(),
                request.vehicleNumber(), request.driverName(), request.driverPhone(), request.notes());
        transfer.assignScope(tenantId, companyId);

        int lineNo = 1;
        for (StockTransferLineRequest lr : request.lines()) {
            Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, lr.itemId())
                    .orElseThrow(() -> new IllegalArgumentException("Item not found: " + lr.itemId()));

            String uomCode = lr.uomCode();
            Long uomId = lr.uomId();
            if (uomId != null && (uomCode == null || uomCode.isBlank())) {
                uomCode = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, uomId)
                        .map(Unit::getCode).orElse("PCS");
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

    @Override
    public StockTransferResponse dispatchTransfer(Long tenantId, Long companyId, Long id) {
        StockTransfer transfer = transferRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Transfer not found: " + id));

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
                null
        );
        stockMovementService.postIssueBatch(tenantId, companyId, issueReq);

        Warehouse srcWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getSourceWarehouseId()).orElse(null);
        Warehouse dstWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getDestinationWarehouseId()).orElse(null);
        Long srcBranchId = srcWh != null ? srcWh.getBranchId() : null;
        Long dstBranchId = dstWh != null ? dstWh.getBranchId() : null;

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new StockTransferDispatchedEvent(
                    tenantId,
                    companyId,
                    saved.getId(),
                    saved.getTransferNumber(),
                    saved.getTransferDate() != null ? saved.getTransferDate() : LocalDate.now(),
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
                null
        );
        stockMovementService.postReceiptBatch(tenantId, companyId, receiptReq);

        Warehouse srcWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getSourceWarehouseId()).orElse(null);
        Warehouse dstWh = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getDestinationWarehouseId()).orElse(null);
        Long srcBranchId = srcWh != null ? srcWh.getBranchId() : null;
        Long dstBranchId = dstWh != null ? dstWh.getBranchId() : null;

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new StockTransferReceivedEvent(
                    tenantId,
                    companyId,
                    saved.getId(),
                    saved.getTransferNumber(),
                    LocalDate.now(),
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
                    null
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
        return mapToResponse(transfer, tenantId, companyId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockTransferResponse> listTransfers(Long tenantId, Long companyId,
                                                     Long sourceWarehouseId, Long destinationWarehouseId,
                                                     StockTransferStatus status, String term, Pageable pageable) {
        List<Long> warehouseIds = resolveWarehouseIds(tenantId, companyId);
        return transferRepository.findWithFiltersAndWarehouseIdIn(
                        tenantId, companyId, sourceWarehouseId, destinationWarehouseId, status, term, warehouseIds, pageable)
                .map(t -> mapToResponse(t, tenantId, companyId));
    }

    private StockTransferResponse mapToResponse(StockTransfer transfer, Long tenantId, Long companyId) {
        String sourceWhName = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getSourceWarehouseId())
                .map(Warehouse::getName).orElse(null);
        String destWhName = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, transfer.getDestinationWarehouseId())
                .map(Warehouse::getName).orElse(null);

        Set<Long> itemIds = transfer.getLines().stream().map(StockTransferLine::getItemId).collect(Collectors.toSet());
        Map<Long, Item> itemMap = itemRepository.findAllById(itemIds).stream()
                .collect(Collectors.toMap(Item::getId, i -> i, (a, b) -> a));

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
                sourceWhName,
                transfer.getDestinationWarehouseId(),
                destWhName,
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
     * Resolves the set of warehouse ids visible to the selected branch (the branch's
     * own warehouses plus company-wide warehouses with no branch).
     */
    private List<Long> resolveWarehouseIds(Long tenantId, Long companyId) {
        Long branchId = requireReadBranch();
        return warehouseRepository
                .findWarehouseIdsByTenantIdAndCompanyIdAndBranchIdOrBranchIdIsNull(tenantId, companyId, branchId);
    }
}

