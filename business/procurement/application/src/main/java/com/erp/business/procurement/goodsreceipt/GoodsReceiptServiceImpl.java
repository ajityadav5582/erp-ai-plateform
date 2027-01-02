package com.erp.business.procurement.goodsreceipt;

import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.unit.UnitService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceipt;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptLine;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptStatus;
import com.erp.business.procurement.goodsreceipt.domain.StockPostStatus;
import com.erp.business.procurement.goodsreceipt.dto.CreateGoodsReceiptRequest;
import com.erp.business.procurement.goodsreceipt.dto.GoodsReceiptResponse;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrder;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrderLine;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrderLineStatus;
import com.erp.business.procurement.purchaseorder.infrastructure.persistence.PurchaseOrderRepository;
import com.erp.business.procurement.shared.domain.DocumentSequence;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.business.inventory.InventoryRequestContext;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptLandedCost;
import com.erp.business.procurement.goodsreceipt.domain.LandedCostAllocationMethod;
import com.erp.platform.shared.event.GoodsReceiptLandedCostAllocatedEvent;
import com.erp.business.procurement.goodsreceipt.dto.AllocateLandedCostRequest;
import com.erp.business.procurement.goodsreceipt.dto.LandedCostItemRequest;
import com.erp.business.procurement.goodsreceipt.dto.LandedCostResponse;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptLandedCostRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Records goods receipts and applies them to their purchase orders.
 *
 * <p><strong>The order is loaded under a write lock.</strong> Two storekeepers receiving
 * against the same order would both read the same outstanding quantities, and whichever
 * wrote last would silently discard the other's delivery. The lock makes the second
 * request wait and re-read, so it sees the quantity the first one already consumed.
 *
 * <p><strong>The order, not the request, decides what is receivable.</strong> The
 * caller may say how much of a line arrived, but every quantity is checked against
 * that line's outstanding quantity inside the aggregate, which is the only writer of
 * {@code receivedQuantity}. A caller cannot post a quantity the order does not owe.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GoodsReceiptServiceImpl implements GoodsReceiptService {

    private static final String DOCUMENT_TYPE = "GOODS_RECEIPT";
    private static final String PREFIX = "GRN-";
    private static final int NUMBER_WIDTH = 6;

    private final GoodsReceiptRepository receiptRepository;
    private final PurchaseInvoiceRepository invoiceRepository;
    private final PurchaseOrderRepository orderRepository;
    private final ProcurementDocumentSequenceRepository sequenceRepository;
    private final UnitService unitService;
    private final WarehouseService warehouseService;
    private final StockMovementService stockMovementService;
    private final GoodsReceiptLandedCostRepository landedCostRepository;
    private final ApplicationEventPublisher events;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private BranchRepository branchRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchRepository(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    private com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBatchSerialTrackingService(
            com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService) {
        this.batchSerialTrackingService = batchSerialTrackingService;
    }

    @Override
    @Transactional
    @RequiresPermission(ProcurementPermissions.GOODS_RECEIPT_CREATE)
    public GoodsReceiptResponse record(Long tenantId, Long companyId,
                                       CreateGoodsReceiptRequest request, String actor) {

        if (tenantId == null || companyId == null) {
            throw new ValidationException("A tenant and company scope are required");
        }

        PurchaseOrder order = orderRepository
                .findByIdForUpdate(tenantId, companyId, request.purchaseOrderId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Purchase order " + request.purchaseOrderId() + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && order.getBranchId() != null
                && !selectedBranch.equals(order.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Purchase order " + request.purchaseOrderId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && order.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(order.getBranchId());
        }

        List<Arrival> arriving = resolveArrivals(order, request);

        // Validate UOM codes on all arriving lines before creating the receipt
        validateUomCodes(arriving, tenantId, companyId);

        // Resolved once so the document date and the numbering period cannot disagree.
        LocalDate receiptDate = request.receiptDate() != null ? request.receiptDate() : LocalDate.now();

        WarehouseTarget warehouse = resolveWarehouse(order, request);

        // Refuse a warehouse the company does not have, before the
        // document is numbered: a receipt that names a phantom site
        // would post stock nobody can count.
        validateWarehouse(tenantId, companyId, warehouse.id());

        Long activeFiscalYearId = BusinessContextAccessor.resolveWritableFiscalYear(context, receiptDate);

        GoodsReceipt receipt = GoodsReceipt.post(
                allocateNumber(tenantId, companyId, order.getBranchId(), receiptDate),
                receiptDate,
                order,
                warehouse.id(),
                warehouse.code(),
                warehouse.name(),
                request.deliveryChallanNo(),
                request.notes(),
                actor);
        receipt.assignScope(tenantId, companyId);
        receipt.assignFiscalYear(activeFiscalYearId);
        receipt.configureImport(
                request.isImport(),
                request.customsDeclarationNo(),
                request.customsDeclarationDate(),
                request.customsDeclarationDateNp());

        // The receipt line is built from the order line's outstanding quantity, and that
        // exact figure is what the order is then asked to record, so the note and the
        // order cannot state different quantities. The order refuses an over-receipt, at
        // which point the whole transaction rolls back and nothing is written.
        int lineNumber = 1;
        for (Arrival arrival : arriving) {
            PurchaseOrderLine orderLine = arrival.orderLine();
            GoodsReceiptLine receiptLine = GoodsReceiptLine.fromOrderLine(
                    lineNumber, orderLine, arrival.quantity(), arrival.warehouseId(), arrival.remarks(),
                    arrival.batchNumber(), arrival.manufacturedDate(), arrival.expiryDate(), arrival.freeQty());
            receiptLine.configureImportAndDimensions(
                    arrival.customsValue(), arrival.customsDuty(), arrival.volumeCbm(), arrival.weightKg());
            receipt.addLine(receiptLine);
            order.receiveAgainstLine(orderLine.getLineNumber(), receiptLine.getReceivedQuantity());
            lineNumber++;
        }

        orderRepository.saveAndFlush(order);
        GoodsReceipt saved = receiptRepository.saveAndFlush(receipt);

        if (batchSerialTrackingService != null) {
            List<GoodsReceiptLine> savedLines = saved.getLines();
            for (int i = 0; i < savedLines.size(); i++) {
                GoodsReceiptLine savedLine = savedLines.get(i);
                List<String> serials = i < arriving.size() ? arriving.get(i).serialNumbers() : null;
                BigDecimal unitCostToRecord = savedLine.getEffectiveUnitCost() != null && savedLine.getEffectiveUnitCost().signum() > 0
                        ? savedLine.getEffectiveUnitCost()
                        : savedLine.getUnitPrice();
                batchSerialTrackingService.recordInbound(
                        new com.erp.business.inventory.interfaces.batch.InboundBatchSerialRequest(
                                tenantId,
                                companyId,
                                saved.getBranchId(),
                                savedLine.getItemId(),
                                savedLine.totalPhysicalQuantity(),
                                unitCostToRecord,
                                savedLine.getBatchNumber(),
                                savedLine.getManufacturedDate(),
                                savedLine.getExpiryDate(),
                                serials,
                                null,
                                saved.getWarehouseId()));
            }
        }

        // Land the stock movement after this transaction commits. The batch is
        // built here, while the lines are still managed, so the network call to
        // Inventory runs outside any DB transaction: the receipt is durable even
        // if Inventory is briefly unreachable, and a failure is recorded on the
        // receipt (stockPostStatus = FAILED) for retry rather than lost.
        StockReceiptRequest batch = stockBatch(saved, saved.getPostedAt(),
                "Receipt " + saved.getGrnNumber() + " against PO " + saved.getPoNumber());
        events.publishEvent(new GoodsReceiptRecordedEvent(tenantId, companyId, saved.getId(), batch,
                captureInventoryHeaders()));

        return toResponse(saved);
    }

    /**
     * Posts the receipt's stock movement to Inventory once the receipt is
     * committed. Runs after commit so no DB transaction is held across the
     * network call, and in a fresh context so the status update persists
     * reliably (a raw TransactionSynchronization callback does not).
     */
    @Async("stockPostExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onGoodsReceiptRecorded(GoodsReceiptRecordedEvent event) {
        // The async worker has no request context, so install the headers captured
        // on the request thread for the duration of the call, then clear them.
        log.info("Posting stock for goods receipt {} ({} captured headers)",
                event.receiptId(), event.authHeaders() == null ? 0 : event.authHeaders().size());
        InventoryRequestContext.set(event.authHeaders());
        if (event.tenantId() != null) {
            TenantContext.setTenantId(String.valueOf(event.tenantId()));
            RequestContext.setTenantId(String.valueOf(event.tenantId()));
        }
        if (event.companyId() != null) {
            RequestContext.setCompanyId(String.valueOf(event.companyId()));
        }
        if (BranchContext.getBranchId() == null && event.batch() != null && event.batch().sourceBranchId() != null) {
            BranchContext.setBranchId(event.batch().sourceBranchId());
        }
        try {
            postStockAndUpdateStatus(event.tenantId(), event.companyId(), event.receiptId(), event.batch());
        } finally {
            InventoryRequestContext.clear();
            TenantContext.clear();
            RequestContext.clear();
            BranchContext.clear();
        }
    }

    /**
     * Captures the caller's Inventory-bound headers on the request thread so the
     * async stock post can forward them. Empty when there is no live request, in
     * which case the client falls back to the request context - which is also what
     * the synchronous cancel and retry paths use.
     */
    private Map<String, String> captureInventoryHeaders() {
        Map<String, String> headers = new HashMap<>();
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            copyIfPresent(request, headers, "Authorization");
            copyIfPresent(request, headers, "X-Company-Id");
            copyIfPresent(request, headers, "X-Fiscal-Year-Id");
            copyIfPresent(request, headers, "X-Branch-Id");
        }
        return headers;
    }

    private void assertReceiptFiscalYearWritable(GoodsReceipt receipt) {
        if (context == null || receipt == null) {
            return;
        }
        if (receipt.getFiscalYearId() != null && receipt.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(receipt.getFiscalYearId(), receipt.getReceiptDate());
        } else {
            Long fyId = BusinessContextAccessor.resolveWritableFiscalYear(context, receipt.getReceiptDate());
            receipt.assignFiscalYear(fyId);
        }
    }

    private static void copyIfPresent(HttpServletRequest request, Map<String, String> headers, String name) {
        String value = request.getHeader(name);
        if (value != null && !value.isBlank()) {
            headers.put(name, value);
        }
    }

    @Override
    @Transactional
    @RequiresPermission(ProcurementPermissions.GOODS_RECEIPT_CANCEL)
    public GoodsReceiptResponse cancel(Long tenantId, Long companyId, Long id,
                                        String reason, String actor) {

        if (tenantId == null || companyId == null) {
            throw new ValidationException("A tenant and company scope are required");
        }

        GoodsReceipt receipt = receiptRepository
                .findByIdForUpdate(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Goods receipt " + id + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Goods receipt " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }
        assertReceiptFiscalYearWritable(receipt);

        // Refused before anything is written: an invoice has already been raised
        // against these goods, so unwinding the receipt would orphan a payable
        // document. The invoice must be cancelled first.
        if (receiptRepository.invoiceExistsForReceipt(tenantId, companyId, id)) {
            throw new ValidationException(
                    "Goods receipt " + receipt.getGrnNumber()
                            + " has already been invoiced and cannot be cancelled");
        }

        PurchaseOrder order = orderRepository
                .findByIdForUpdate(tenantId, companyId, receipt.getPurchaseOrderId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Purchase order " + receipt.getPurchaseOrderId() + " was not found"));

        try {
            receipt.cancel(actor, reason);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new ValidationException(ex.getMessage());
        }

        // Give the quantity back, line by line, exactly as it was taken. This is what
        // makes a mis-posted receipt recoverable: without it the order stays RECEIVED
        // with quantities it never really received, and no delivery can ever be
        // booked against it again.
        for (GoodsReceiptLine line : receipt.getLines()) {
            order.reverseReceiptAgainstLineId(
                    line.getPurchaseOrderLineId(), line.getReceivedQuantity());
        }

        orderRepository.saveAndFlush(order);
        GoodsReceipt cancelled = receiptRepository.saveAndFlush(receipt);

        if (batchSerialTrackingService != null) {
            for (GoodsReceiptLine line : cancelled.getLines()) {
                if (line.getBatchNumber() != null && !line.getBatchNumber().isBlank()) {
                    batchSerialTrackingService.reverseInbound(
                            tenantId, companyId, cancelled.getBranchId(),
                            line.getItemId(), line.totalPhysicalQuantity(), line.getBatchNumber(), null);
                }
            }
        }

        // Reverse the stock movements posted when the receipt was created, as
        // one idempotent batch keyed on the same reference. If Inventory is
        // unreachable the whole cancel rolls back, so the receipt stays POSTED
        // and the operator simply retries; the reversal is safe to repeat.
        stockMovementService.reverseReceipt(tenantId, companyId, stockBatch(cancelled, Instant.now(),
                "Cancellation of receipt " + cancelled.getGrnNumber() + ": " + reason));

        return toResponse(cancelled);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.GOODS_RECEIPT_VIEW)
    public GoodsReceiptResponse getById(Long tenantId, Long companyId, Long id) {
        GoodsReceipt receipt = receiptRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Goods receipt " + id + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Goods receipt " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }

        return toResponse(receipt);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.GOODS_RECEIPT_VIEW)
    public Page<GoodsReceiptResponse> findByOrder(Long tenantId, Long companyId, Long orderId,
                                                 Pageable pageable) {
        PurchaseOrder order = orderRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, orderId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Purchase order " + orderId + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && order.getBranchId() != null
                && !selectedBranch.equals(order.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Purchase order " + orderId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && order.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(order.getBranchId());
        }

        return receiptRepository.findByOrder(tenantId, companyId, orderId, pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.GOODS_RECEIPT_VIEW)
    public Page<GoodsReceiptResponse> findAll(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch == null) {
            return receiptRepository.findInScope(tenantId, companyId, pageable)
                    .map(this::toResponse);
        }
        return receiptRepository.findInScopeByBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                .map(this::toResponse);
    }

    /**
     * Works out which order lines are arriving and in what quantity.
     *
     * <p>Accepts both request shapes. {@code lines} is the expressive form and wins
     * when present; {@code lineNumbers} is the compact complete-delivery form;
     * neither means every outstanding line in full.
     *
     * <p>Each named line must exist on this order and still have something
     * outstanding. A line already received in full cannot be received again, and
     * saying so here - naming the line and its state - beats a confusing failure
     * further down the chain.
     *
     * @param order   the order being received against, already write-locked
     * @param request the caller's request
     * @return one arrival per order line, in ascending line number order
     * @throws ValidationException if nothing is outstanding, or a named line is
     *                             unknown, already complete, or named twice
     */
    private List<Arrival> resolveArrivals(PurchaseOrder order, CreateGoodsReceiptRequest request) {
        List<PurchaseOrderLine> outstanding = order.outstandingLines();
        if (outstanding.isEmpty()) {
            throw new ValidationException(
                    "Purchase order " + order.getPoNumber() + " has nothing left to receive");
        }

        if (request.lines() != null && !request.lines().isEmpty()) {
            return fromLineRequests(order, request.lines());
        }

        if (request.lineNumbers() != null && !request.lineNumbers().isEmpty()) {
            List<CreateGoodsReceiptRequest.LineRequest> converted =
                    request.lineNumbers().stream()
                            .map(number -> new CreateGoodsReceiptRequest.LineRequest(number, null, null, null))
                            .toList();
            return fromLineRequests(order, converted);
        }

        // Nothing named: the supplier delivered the whole outstanding order.
        return outstanding.stream().map(line -> new Arrival(line, null, null, null)).toList();
    }

    /**
     * Validates the explicitly requested lines and pairs each with its quantity.
     *
     * <p>Duplicate detection happens here so the caller is told the line was named
     * twice, rather than hearing about a quantity that would exceed the order
     * further down.
     */
    private List<Arrival> fromLineRequests(PurchaseOrder order,
                                           List<CreateGoodsReceiptRequest.LineRequest> requested) {

        List<Arrival> arrivals = new ArrayList<>();
        List<Integer> seen = new ArrayList<>();

        for (CreateGoodsReceiptRequest.LineRequest entry : requested) {
            Integer lineNumber = entry.lineNumber();
            if (lineNumber == null) {
                throw new ValidationException("Every received line must name an order line number");
            }
            if (seen.contains(lineNumber)) {
                throw new ValidationException(
                        "Line " + lineNumber + " of purchase order " + order.getPoNumber()
                                + " was named more than once");
            }
            seen.add(lineNumber);

            PurchaseOrderLine line;
            try {
                line = order.findLine(lineNumber);
            } catch (IllegalArgumentException ex) {
                throw new ValidationException(
                        "Purchase order " + order.getPoNumber() + " has no line " + lineNumber);
            }
            if (line.getStatus() != PurchaseOrderLineStatus.OPEN
                    && line.getStatus() != PurchaseOrderLineStatus.PARTIALLY_RECEIVED) {
                throw new ValidationException(
                        "Line " + lineNumber + " of purchase order " + order.getPoNumber()
                                + " is " + line.getStatus() + " and cannot be received against");
            }
            if (entry.receivedQuantity() != null
                    && entry.receivedQuantity().compareTo(line.outstandingQuantity()) > 0) {
                throw new ValidationException(
                        "Receiving " + entry.receivedQuantity().toPlainString() + " on line "
                                + lineNumber + " exceeds the " + line.outstandingQuantity().toPlainString()
                                + " " + line.getUomCode() + " still outstanding on order "
                                + order.getPoNumber());
            }

            arrivals.add(new Arrival(
                    line,
                    entry.receivedQuantity(),
                    entry.warehouseId(),
                    entry.remarks(),
                    entry.batchNumber(),
                    entry.manufacturedDate(),
                    entry.expiryDate(),
                    entry.serialNumbers(),
                    entry.customsValue(),
                    entry.customsDuty(),
                    entry.volumeCbm(),
                    entry.weightKg(),
                    entry.effectiveFreeQty()));
        }
        return arrivals;
    }

    /**
     * Works out where the goods actually landed.
     *
     * <p><strong>The order's nomination is a plan; this is a fact.</strong> The buyer
     * wrote down where they intended the goods to be stored, and the gate clerk is
     * standing in front of the lorry. When those disagree - the nominated site is full,
     * the driver was rerouted, the company has no nominated site at all - only the
     * clerk can say what happened, so their answer wins and the order is not rewritten
     * to match. Overwriting the order would also falsify the commitment the buyer
     * signed for.
     *
     * <p>There is deliberately no third fallback to the company's default warehouse.
     * Procurement holds no copy of the warehouse master and has no client to
     * Inventory, so it cannot mint a default the way the requisition and order
     * documents cannot invent one either. A receipt that arrives without a warehouse
     * and without a nomination is refused, because a received quantity that names no
     * site cannot be posted as stock, and posting it against an assumed site is how
     * stock ends up on a floor nobody is counting.
     *
     * @param order   the order being received against
     * @param request the receipt request
     * @return the warehouse the note is filed under
     * @throws ValidationException when neither the request nor the order names one
     */
    private WarehouseTarget resolveWarehouse(PurchaseOrder order, CreateGoodsReceiptRequest request) {
        if (request.warehouseId() != null) {
            return new WarehouseTarget(request.warehouseId(), request.warehouseCode(), request.warehouseName());
        }
        if (order.getWarehouseId() != null) {
            return new WarehouseTarget(order.getWarehouseId(), order.getWarehouseCode(), order.getWarehouseName());
        }
        throw new ValidationException(
                "Receiving against " + order.getPoNumber() + " needs a warehouse; the order does not "
                        + "nominate one, so state which warehouse received the goods");
    }

    /**
     * Validates that the warehouse exists and is active in the company scope.
     *
     * <p>Procurement holds no copy of the warehouse master, so the id is
     * resolved against Inventory. A receipt that names a warehouse the
     * company does not have would post stock to a location nobody can
     * count, so it is refused here rather than at persist time.
     */
    private void validateWarehouse(Long tenantId, Long companyId, Long warehouseId) {
        if (warehouseId == null) {
            return;
        }
        if (!warehouseService.validateWarehouse(warehouseId)) {
            throw new ValidationException(
                    "Warehouse " + warehouseId + " not found in this company");
        }
    }

    /**
     * Allocates the next GRN number for the receipt's own fiscal period.
     *
     * <p>Uses the receipt date rather than the order date, matching how requisitions are
     * numbered by their request date and orders by their order date: a document's series
     * belongs to the fiscal year the document is dated in. Takes the pessimistic write lock
     * on the counter for the same reason requisition and order numbering do.
     */
    private String allocateNumber(Long tenantId, Long companyId, Long branchId, LocalDate receiptDate) {
        String periodKey = fiscalPeriodKey(receiptDate);
        long effectiveBranch = resolveSequenceBranchId(companyId, branchId);
        DocumentSequence sequence = sequenceRepository
                .findForUpdate(tenantId, companyId, effectiveBranch, DOCUMENT_TYPE, periodKey)
                .orElseGet(() -> sequenceRepository.save(
                        DocumentSequence.startAt(tenantId, companyId, effectiveBranch, DOCUMENT_TYPE, periodKey,
                                highestIssuedNumber(tenantId, companyId))));

        long allocated = sequence.allocate();
        String fyCode = com.erp.platform.shared.util.FiscalYearCodeFormatter.format(periodKey);
        String branchCode = resolveBranchCodeForSequence(tenantId, companyId, effectiveBranch);
        return String.format("%s%0" + NUMBER_WIDTH + "d-%s-%s", PREFIX.replace("-", ""), allocated, branchCode, fyCode);
    }

    private long resolveSequenceBranchId(Long companyId, Long branchId) {
        Long resolved = context != null ? context.resolveSequenceBranchId(companyId, branchId, false) : branchId;
        if (resolved == null || resolved <= 0) {
            throw new IllegalStateException("Branch context is missing; cannot allocate goods receipt sequence");
        }
        return resolved;
    }

    private String resolveBranchCodeForSequence(Long tenantId, Long companyId, Long branchId) {
        if (branchId != null && branchRepository != null) {
            return branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                    .map(Branch::getBranchCode)
                    .filter(c -> c != null && !c.isBlank())
                    .map(c -> c.trim().toUpperCase())
                    .orElse("HO");
        }
        return "HO";
    }

    /**
     * Fiscal-year period key, matching the requisition and order numbering so all three
     * document series reset at the same boundary.
     */
    private String fiscalPeriodKey(LocalDate date) {
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(date);
            int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
            return startYear + "/" + String.format("%02d", (startYear + 1) % 100);
        } catch (RuntimeException ex) {
            log.debug("Date {} is outside the published Bikram Sambat calendar; "
                    + "numbering against its Gregorian year instead", date);
            return "AD" + date.getYear();
        }
    }

    private long highestIssuedNumber(Long tenantId, Long companyId) {
        Long highest = receiptRepository.findHighestIssuedNumber(
                tenantId, companyId, PREFIX, PREFIX.length());
        return highest == null ? 0L : highest;
    }

    /**
     * One order line as it arrives on this receipt.
     *
     * <p>{@code quantity} is null for a complete delivery of the line, which the
     * aggregate resolves to the whole outstanding quantity. Carrying "null means
     * all of it" through to the receipt line keeps the complete and short delivery
     * paths on one code path instead of two that can disagree.
     *
     * @param orderLine   the order line
     * @param quantity    the quantity arriving, or null for everything outstanding
     * @param warehouseId overrides the note's warehouse for this line only, may be null
     * @param remarks     per line remarks, may be null
     */
    private record Arrival(PurchaseOrderLine orderLine, BigDecimal quantity,
                           Long warehouseId, String remarks,
                           String batchNumber, LocalDate manufacturedDate,
                           LocalDate expiryDate, List<String> serialNumbers,
                           BigDecimal customsValue, BigDecimal customsDuty,
                           BigDecimal volumeCbm, BigDecimal weightKg,
                           BigDecimal freeQty) {
        private Arrival(PurchaseOrderLine orderLine, BigDecimal quantity, Long warehouseId, String remarks) {
            this(orderLine, quantity, warehouseId, remarks, null, null, null, null,
                    null, null, null, null, BigDecimal.ZERO);
        }
    }

    /**
     * A warehouse as resolved onto the note: the id, plus the code and name frozen at
     * that moment.
     *
     * @param id   the warehouse identifier
     * @param code the code as printed on the note
     * @param name the name as printed on the note
     */
    private record WarehouseTarget(Long id, String code, String name) {
    }

    private GoodsReceiptResponse toResponse(GoodsReceipt receipt) {
        List<GoodsReceiptResponse.Line> lines = new ArrayList<>();
        for (GoodsReceiptLine line : receipt.getLines()) {
            lines.add(new GoodsReceiptResponse.Line(
                    line.getId(),
                    line.getLineNumber(),
                    line.getPurchaseOrderLineId(),
                    line.getItemId(),
                    line.getItemCode(),
                    line.getItemName(),
                    line.getUomCode(),
                    line.getUnitId(),
                    line.getReceivedQuantity(),
                    line.getUnitPrice(),
                    line.getLineAmount(),
                    line.getWarehouseId(),
                    line.getRemarks(),
                    line.getCustomsValue(),
                    line.getCustomsDuty() != null ? line.getCustomsDuty() : BigDecimal.ZERO,
                    line.getVolumeCbm() != null ? line.getVolumeCbm() : BigDecimal.ZERO,
                    line.getWeightKg() != null ? line.getWeightKg() : BigDecimal.ZERO,
                    line.getLandedCostAllocated() != null ? line.getLandedCostAllocated() : BigDecimal.ZERO,
                    line.getEffectiveUnitCost() != null ? line.getEffectiveUnitCost() : line.getUnitPrice(),
                    line.getFreeQty() != null ? line.getFreeQty() : BigDecimal.ZERO,
                    line.getBatchNumber(),
                    line.getManufacturedDate(),
                    line.getExpiryDate()));
        }

        String invoiceNumber = invoiceRepository
                .findByTenantIdAndCompanyIdAndGoodsReceiptId(
                        receipt.getTenantId(), receipt.getCompanyId(), receipt.getId())
                .map(com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice::getInvoiceNumber)
                .orElse(null);

        return new GoodsReceiptResponse(
                receipt.getId(),
                receipt.getGrnNumber(),
                receipt.getTenantId(),
                receipt.getCompanyId(),
                receipt.getBranchId(),
                receipt.getFiscalYearId(),
                receipt.getPurchaseOrderId(),
                receipt.getPoNumber(),
                receipt.getReceiptDate(),
                receipt.getSupplierId(),
                receipt.getSupplierCode(),
                receipt.getSupplierName(),
                receipt.getCurrency(),
                receipt.getStatus(),
                receipt.getStockPostStatus(),
                receipt.getStockPostError(),
                receipt.getReceivedAmount(),
                receipt.getWarehouseId(),
                receipt.getWarehouseCode(),
                receipt.getWarehouseName(),
                receipt.getDeliveryChallanNo(),
                receipt.getNotes(),
                receipt.getPostedAt(),
                receipt.getPostedBy(),
                receipt.getCancellationReason(),
                invoiceNumber,
                receipt.getCreatedAt(),
                lines,
                Boolean.TRUE.equals(receipt.getIsImport()),
                receipt.getCustomsDeclarationNo(),
                receipt.getCustomsDeclarationDate(),
                receipt.getCustomsDeclarationDateNp());
    }

    /**
     * Validates that all UOM codes on the arriving lines exist, are active,
     * and belong to the same tenant/company scope.
     */
    private void validateUomCodes(List<Arrival> arrivals, Long tenantId, Long companyId) {
        for (Arrival arrival : arrivals) {
            String normalizedUomCode = arrival.orderLine().getUomCode().trim().toUpperCase();
            UnitService.UnitResponse unit = unitService.findByCode(normalizedUomCode)
                    .orElseThrow(() -> new ValidationException(
                            "Unit of measure '" + normalizedUomCode + "' not found for this company"));
            if (Boolean.FALSE.equals(unit.getIsActive())) {
                throw new ValidationException(
                        "Unit of measure '" + normalizedUomCode + "' is inactive and cannot be used");
            }
        }
    }

    /**
     * Builds the stock-movement batch for a receipt: one line per received line,
     * all sharing the receipt as the source document so Inventory can dedupe on
     * the reference. Built from the managed entity while its lines are loaded.
     */
    private StockReceiptRequest stockBatch(GoodsReceipt receipt, Instant movementDate, String notes) {
        List<StockMovementLineRequest> lines = new ArrayList<>();
        for (GoodsReceiptLine line : receipt.getLines()) {
            // Inventory resolves the unit by code and normalises it internally, so
            // send the code in the same canonical form Procurement validated it in.
            // A mixed-case code here would otherwise fail the exact repository lookup
            // in Inventory and fail the whole receipt's stock post.
            String uomCode = line.getUomCode() == null ? null : line.getUomCode().trim().toUpperCase();
            BigDecimal unitCostToSend = line.getEffectiveUnitCost() != null && line.getEffectiveUnitCost().signum() > 0
                    ? line.getEffectiveUnitCost()
                    : line.getUnitPrice();
            lines.add(new StockMovementLineRequest(
                    line.getWarehouseId(),
                    line.getItemId(),
                    uomCode,
                    line.totalPhysicalQuantity(),
                    unitCostToSend,
                    line.getBatchNumber(),
                    line.getExpiryDate(),
                    line.getFreeQty() != null ? line.getFreeQty() : BigDecimal.ZERO,
                    line.getManufacturedDate()));
        }
        return new StockReceiptRequest(
                "GOODS_RECEIPT",
                receipt.getId(),
                receipt.getGrnNumber(),
                movementDate,
                receipt.getPostedBy(),
                notes,
                lines,
                receipt.getBranchId(),
                receipt.getFiscalYearId());
    }

    /**
     * Posts a receipt's stock movement to Inventory and records the outcome on
     * the receipt. Runs after the receipt transaction has committed, so no DB
     * transaction is held across the network call. A failure is captured as
     * stockPostStatus = FAILED with the reason and never rethrown - the receipt
     * is already durable, and the operator retries via {@link #retryStockPost}.
     */
    private void postStockAndUpdateStatus(Long tenantId, Long companyId, Long receiptId,
                                          StockReceiptRequest batch) {
        try {
            stockMovementService.postReceipt(tenantId, companyId, batch);
            applyStockStatus(tenantId, companyId, receiptId, StockPostStatus.POSTED, null);
        } catch (RuntimeException ex) {
            log.warn("Failed to post stock movement for goods receipt {}: {}",
                    receiptId, ex.getMessage(), ex);
            applyStockStatus(tenantId, companyId, receiptId, StockPostStatus.FAILED,
                    abbreviate(ex.getMessage()));
        }
    }

    /**
     * Persists the stock-post outcome. Uses the repository directly - each call
     * is its own transaction - rather than a @Transactional self-call, which
     * Spring's proxy would not intercept.
     */
    private void applyStockStatus(Long tenantId, Long companyId, Long receiptId,
                                  StockPostStatus status, String error) {
        receiptRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, receiptId)
                .ifPresent(receipt -> {
                    if (status == StockPostStatus.POSTED) {
                        receipt.markStockPosted();
                    } else {
                        receipt.markStockFailed(error);
                    }
                    receiptRepository.saveAndFlush(receipt);
                });
    }

    @Override
    @RequiresPermission(ProcurementPermissions.GOODS_RECEIPT_CREATE)
    public GoodsReceiptResponse retryStockPost(Long tenantId, Long companyId, Long id) {
        // Lines are join-fetched so the batch can be built without a transaction,
        // keeping the retry's network call outside any DB transaction too.
        GoodsReceipt receipt = receiptRepository
                .findWithLinesByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Goods receipt " + id + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Goods receipt " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }

        if (receipt.getStockPostStatus() == StockPostStatus.POSTED) {
            return toResponse(receipt);
        }

        postStockAndUpdateStatus(tenantId, companyId, id,
                stockBatch(receipt, receipt.getPostedAt(),
                        "Retry of goods receipt " + receipt.getGrnNumber()
                                + " against PO " + receipt.getPoNumber()));

        return toResponse(receiptRepository
                .findWithLinesByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElse(receipt));
    }

    @Override
    @Transactional
    public LandedCostResponse allocateLandedCosts(Long tenantId, Long companyId, Long goodsReceiptId,
                                                  AllocateLandedCostRequest request, String actor) {
        GoodsReceipt receipt = receiptRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, goodsReceiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Goods receipt " + goodsReceiptId + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Goods receipt " + goodsReceiptId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }
        assertReceiptFiscalYearWritable(receipt);

        if (receipt.getStatus() == GoodsReceiptStatus.CANCELLED) {
            throw new IllegalStateException("Cannot allocate landed costs to a CANCELLED goods receipt");
        }

        BigDecimal totalExtraCost = request.expenses().stream()
                .map(LandedCostItemRequest::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Remove existing landed cost records for this receipt
        List<GoodsReceiptLandedCost> existing = landedCostRepository
                .findByTenantIdAndCompanyIdAndGoodsReceiptId(tenantId, companyId, goodsReceiptId);
        if (!existing.isEmpty()) {
            landedCostRepository.deleteAll(existing);
        }

        // Save new landed cost records
        List<GoodsReceiptLandedCost> savedCosts = new ArrayList<>();
        for (LandedCostItemRequest exp : request.expenses()) {
            GoodsReceiptLandedCost cost = GoodsReceiptLandedCost.create(
                    tenantId, companyId, goodsReceiptId,
                    exp.chargeType(), exp.amount(), exp.vendorId(),
                    exp.vendorName(), exp.referenceNumber(), exp.description()
            );
            savedCosts.add(landedCostRepository.save(cost));
        }

        // Allocate across lines
        List<GoodsReceiptLine> lines = receipt.getLines();
        if (lines.isEmpty()) {
            throw new IllegalStateException("Receipt has no lines to allocate costs to");
        }

        if (request.lineDimensions() != null && !request.lineDimensions().isEmpty()) {
            for (AllocateLandedCostRequest.LineDimensionOverride dim : request.lineDimensions()) {
                lines.stream()
                        .filter(l -> (dim.goodsReceiptLineId() != null && dim.goodsReceiptLineId().equals(l.getId()))
                                || (dim.lineNumber() != null && dim.lineNumber().equals(l.getLineNumber())))
                        .findFirst()
                        .ifPresent(l -> l.updateDimensions(dim.volumeCbm(), dim.weightKg()));
            }
        }

        Map<Integer, BigDecimal> previousAllocations = new HashMap<>();
        for (GoodsReceiptLine line : lines) {
            previousAllocations.put(
                    line.getLineNumber(),
                    line.getLandedCostAllocated() != null ? line.getLandedCostAllocated() : BigDecimal.ZERO);
        }

        if (request.allocationMethod() == LandedCostAllocationMethod.BY_AMOUNT) {
            BigDecimal totalLineAmount = lines.stream()
                    .map(GoodsReceiptLine::getLineAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (totalLineAmount.signum() > 0) {
                for (GoodsReceiptLine line : lines) {
                    BigDecimal lineRatio = line.getLineAmount().divide(totalLineAmount, 6, java.math.RoundingMode.HALF_UP);
                    BigDecimal allocatedAmount = totalExtraCost.multiply(lineRatio).setScale(4, java.math.RoundingMode.HALF_UP);
                    line.allocateLandedCost(allocatedAmount);
                }
            }
        } else if (request.allocationMethod() == LandedCostAllocationMethod.BY_VOLUME) {
            BigDecimal totalVolume = lines.stream()
                    .map(l -> l.getVolumeCbm() != null ? l.getVolumeCbm() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (totalVolume.signum() <= 0) {
                throw new ValidationException(
                        "Total volume (CBM) must be greater than zero when allocating landed costs BY_VOLUME.");
            }
            for (GoodsReceiptLine line : lines) {
                BigDecimal vol = line.getVolumeCbm() != null ? line.getVolumeCbm() : BigDecimal.ZERO;
                BigDecimal lineRatio = vol.divide(totalVolume, 10, java.math.RoundingMode.HALF_UP);
                BigDecimal allocatedAmount = totalExtraCost.multiply(lineRatio).setScale(4, java.math.RoundingMode.HALF_UP);
                line.allocateLandedCost(allocatedAmount);
            }
        } else if (request.allocationMethod() == LandedCostAllocationMethod.BY_WEIGHT) {
            BigDecimal totalWeight = lines.stream()
                    .map(l -> l.getWeightKg() != null ? l.getWeightKg() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (totalWeight.signum() <= 0) {
                throw new ValidationException(
                        "Total weight (kg) must be greater than zero when allocating landed costs BY_WEIGHT.");
            }
            for (GoodsReceiptLine line : lines) {
                BigDecimal wt = line.getWeightKg() != null ? line.getWeightKg() : BigDecimal.ZERO;
                BigDecimal lineRatio = wt.divide(totalWeight, 10, java.math.RoundingMode.HALF_UP);
                BigDecimal allocatedAmount = totalExtraCost.multiply(lineRatio).setScale(4, java.math.RoundingMode.HALF_UP);
                line.allocateLandedCost(allocatedAmount);
            }
        } else {
            // BY_QUANTITY
            BigDecimal totalQuantity = lines.stream()
                    .map(GoodsReceiptLine::totalPhysicalQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (totalQuantity.signum() > 0) {
                for (GoodsReceiptLine line : lines) {
                    BigDecimal lineRatio = line.totalPhysicalQuantity().divide(totalQuantity, 6, java.math.RoundingMode.HALF_UP);
                    BigDecimal allocatedAmount = totalExtraCost.multiply(lineRatio).setScale(4, java.math.RoundingMode.HALF_UP);
                    line.allocateLandedCost(allocatedAmount);
                }
            }
        }

        receiptRepository.save(receipt);

        // Update stock_balances.unit_cost proportionally for units still on hand
        if (stockMovementService != null) {
            for (GoodsReceiptLine line : lines) {
                BigDecimal prevExtra = previousAllocations.getOrDefault(line.getLineNumber(), BigDecimal.ZERO);
                BigDecimal nextExtra = line.getLandedCostAllocated() != null ? line.getLandedCostAllocated() : BigDecimal.ZERO;
                BigDecimal deltaExtra = nextExtra.subtract(prevExtra);
                Long lineWarehouseId = line.getWarehouseId() != null ? line.getWarehouseId() : receipt.getWarehouseId();
                if (deltaExtra.signum() != 0 && lineWarehouseId != null && line.getItemId() != null) {
                    stockMovementService.allocateLandedCostToBalance(
                            tenantId, companyId,
                            lineWarehouseId, line.getItemId(), line.getUomCode(),
                            line.totalPhysicalQuantity(), deltaExtra);
                }
            }
        }

        if (totalExtraCost.signum() > 0) {
            List<GoodsReceiptLandedCostAllocatedEvent.LandedCostCharge> eventCharges = savedCosts.stream()
                    .map(c -> new GoodsReceiptLandedCostAllocatedEvent.LandedCostCharge(
                            c.getChargeType() != null ? c.getChargeType() : "OTHER",
                            c.getAmount(),
                            c.getVendorId(),
                            c.getVendorName(),
                            c.getReferenceNumber(),
                            c.getDescription()
                    ))
                    .toList();

            events.publishEvent(new GoodsReceiptLandedCostAllocatedEvent(
                    tenantId,
                    companyId,
                    receipt.getId(),
                    receipt.getGrnNumber(),
                    receipt.getReceiptDate() != null ? receipt.getReceiptDate() : LocalDate.now(),
                    totalExtraCost,
                    request.allocationMethod() != null ? request.allocationMethod().name() : "BY_AMOUNT",
                    eventCharges
            ));
        }

        return toLandedCostResponse(receipt, savedCosts, totalExtraCost);
    }

    @Override
    @Transactional(readOnly = true)
    public LandedCostResponse getLandedCosts(Long tenantId, Long companyId, Long goodsReceiptId) {
        GoodsReceipt receipt = receiptRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, goodsReceiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Goods receipt " + goodsReceiptId + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Goods receipt " + goodsReceiptId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }

        List<GoodsReceiptLandedCost> costs = landedCostRepository
                .findByTenantIdAndCompanyIdAndGoodsReceiptId(tenantId, companyId, goodsReceiptId);
        BigDecimal totalExtra = costs.stream()
                .map(GoodsReceiptLandedCost::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return toLandedCostResponse(receipt, costs, totalExtra);
    }

    private LandedCostResponse toLandedCostResponse(GoodsReceipt receipt,
                                                    List<GoodsReceiptLandedCost> costs,
                                                    BigDecimal totalExtra) {
        List<LandedCostResponse.LandedCostDetailResponse> costDtos = costs.stream()
                .map(c -> new LandedCostResponse.LandedCostDetailResponse(
                        c.getId(), c.getChargeType(), c.getAmount(),
                        c.getVendorName(), c.getReferenceNumber(), c.getDescription()))
                .toList();

        List<LandedCostResponse.GoodsReceiptLineCostSummary> lineSummaries = receipt.getLines().stream()
                .map(l -> new LandedCostResponse.GoodsReceiptLineCostSummary(
                        l.getId(), l.getLineNumber(), l.getItemCode(), l.getItemName(),
                        l.getReceivedQuantity(), l.getUnitPrice(),
                        l.getLandedCostAllocated(), l.getEffectiveUnitCost(),
                        l.getVolumeCbm() != null ? l.getVolumeCbm() : BigDecimal.ZERO,
                        l.getWeightKg() != null ? l.getWeightKg() : BigDecimal.ZERO,
                        l.getCustomsDuty() != null ? l.getCustomsDuty() : BigDecimal.ZERO))
                .toList();

        return new LandedCostResponse(
                receipt.getId(), receipt.getGrnNumber(),
                totalExtra, costDtos, lineSummaries
        );
    }

    /** Trims a failure message to the column width so it persists cleanly. */
    private String abbreviate(String message) {
        if (message == null || message.isBlank()) {
            return "Unknown error";
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    private Long resolveReadBranch() {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        }
        return requireReadBranch();
    }

    /**
     * Resolves the branch a read must be scoped to, failing closed when none is
     * selected so an unscoped request can never list other branches' receipts.
     */
    private Long requireReadBranch() {
        Long branchId = BranchReadScope.resolveReadBranchId();
        if (branchId == null) {
            throw new MissingBranchContextException();
        }
        return branchId;
    }
}
