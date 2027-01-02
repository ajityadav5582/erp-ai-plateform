package com.erp.business.sales.delivery;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementBatchResponse;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.platform.data.tx.TransactionCallbacks;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.sales.delivery.domain.DeliveryStatus;
import com.erp.business.sales.delivery.domain.SalesDelivery;
import com.erp.business.sales.delivery.domain.SalesDeliveryLine;
import com.erp.business.sales.delivery.dto.CreateDeliveryRequest;
import com.erp.business.sales.delivery.dto.DeliveryDecisionRequest;
import com.erp.business.sales.delivery.dto.DeliveryLineRequest;
import com.erp.business.sales.delivery.dto.SalesDeliveryResponse;
import com.erp.business.sales.delivery.exception.SalesDeliveryNotFoundException;
import com.erp.business.sales.delivery.infrastructure.persistence.SalesDeliveryRepository;
import com.erp.business.sales.delivery.mapper.SalesDeliveryMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.salesorder.dto.SalesOrderResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.business.sales.shared.security.SalesDeliveryPermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.event.SalesDeliveryCompletedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Sales delivery use-case implementation.
 *
 * <p>Posting a delivery is the coordination point of the sell side: it issues the
 * outbound stock in Inventory and advances the sales order's delivery progress, all
 * inside one transaction, so a partial failure leaves neither a half-issued delivery
 * nor a stock movement without its order update. Cancelling reverses both. The
 * aggregate owns its own status; this service owns the cross-aggregate wiring.
 */
@Service
@Transactional
public class SalesDeliveryServiceImpl implements SalesDeliveryService {

    private static final String DOCUMENT_TYPE = "SALES_DELIVERY";
    private static final String NUMBER_PREFIX = "DEL-";
    private static final String STOCK_REFERENCE_TYPE = "SALES_DELIVERY";

    private final SalesDeliveryRepository deliveryRepository;
    private final SalesOrderService salesOrderService;
    private final ItemService itemService;
    private final StockMovementService stockMovementService;
    private final SalesDeliveryMapper deliveryMapper;
    private final SalesDocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;

    private WarehouseService warehouseService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseService(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBatchSerialTrackingService(
            com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService) {
        this.batchSerialTrackingService = batchSerialTrackingService;
    }
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public SalesDeliveryServiceImpl(SalesDeliveryRepository deliveryRepository,
                                    SalesOrderService salesOrderService,
                                    ItemService itemService,
                                    StockMovementService stockMovementService,
                                    SalesDeliveryMapper deliveryMapper,
                                    SalesDocumentNumberService documentNumberService,
                                    BusinessContextAccessor context,
                                    ApplicationEventPublisher eventPublisher) {
        this.deliveryRepository = deliveryRepository;
        this.salesOrderService = salesOrderService;
        this.itemService = itemService;
        this.stockMovementService = stockMovementService;
        this.deliveryMapper = deliveryMapper;
        this.documentNumberService = documentNumberService;
        this.context = context;
        this.eventPublisher = eventPublisher;
    }

    public SalesDeliveryServiceImpl(SalesDeliveryRepository deliveryRepository,
                                    SalesOrderService salesOrderService,
                                    ItemService itemService,
                                    StockMovementService stockMovementService,
                                    SalesDeliveryMapper deliveryMapper,
                                    SalesDocumentNumberService documentNumberService,
                                    BusinessContextAccessor context) {
        this(deliveryRepository, salesOrderService, itemService, stockMovementService,
                deliveryMapper, documentNumberService, context, null);
    }

    @Override
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_CREATE)
    public SalesDeliveryResponse createDelivery(Long tenantId, Long companyId, CreateDeliveryRequest request) {
        SalesOrderResponse order = salesOrderService.getOrderById(tenantId, companyId, request.salesOrderId());

        if (order.status() != com.erp.business.sales.salesorder.domain.SalesOrderStatus.CONFIRMED
                && order.status() != com.erp.business.sales.salesorder.domain.SalesOrderStatus.PARTIALLY_DELIVERED) {
            throw new IllegalStateException("Cannot deliver goods against Sales Order " + order.soNumber()
                    + ": Order is in " + order.status() + " status. Sales orders must be Confirmed before dispatching goods.");
        }

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Delivery must contain at least one line item.");
        }

        java.util.Map<Integer, com.erp.business.sales.salesorder.dto.SalesOrderLineResponse> orderLinesByNumber =
                order.lines().stream().collect(java.util.stream.Collectors.toMap(
                        com.erp.business.sales.salesorder.dto.SalesOrderLineResponse::lineNumber, l -> l));

        for (DeliveryLineRequest lineRequest : request.lines()) {
            com.erp.business.sales.salesorder.dto.SalesOrderLineResponse orderLine =
                    orderLinesByNumber.get(lineRequest.salesOrderLineNumber());
            if (orderLine == null) {
                throw new IllegalArgumentException("Line " + lineRequest.salesOrderLineNumber()
                        + " does not exist on Sales Order " + order.soNumber() + ".");
            }
            if (lineRequest.quantity() == null || lineRequest.quantity().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Delivery quantity must be greater than zero for item "
                        + orderLine.itemCode() + " (" + orderLine.itemName() + ").");
            }
            if (lineRequest.quantity().compareTo(orderLine.outstandingQuantity()) > 0) {
                throw new IllegalStateException("Delivery quantity (" + lineRequest.quantity()
                        + ") exceeds the remaining outstanding quantity (" + orderLine.outstandingQuantity()
                        + ") for item " + orderLine.itemCode() + " (" + orderLine.itemName()
                        + ") on Sales Order " + order.soNumber() + ".");
            }
        }

        Long activeFiscalYearId = context.findFiscalYearId();
        Long fiscalYearId = (activeFiscalYearId != null && activeFiscalYearId > 0)
                ? activeFiscalYearId
                : order.fiscalYearId();
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, request.deliveryDate());
        }

        Long branchId = (order.branchId() != null && order.branchId() > 0) ? order.branchId() : null;
        if (branchId == null && request.warehouseId() != null && warehouseService != null) {
            branchId = warehouseService.findById(request.warehouseId())
                    .map(WarehouseService.WarehouseResponse::getBranchId)
                    .filter(bId -> bId != null && bId > 0)
                    .orElse(null);
        }
        if (branchScopeGuard != null) {
            if (branchId != null) {
                branchScopeGuard.assertBranchAccess(branchId);
            } else {
                branchId = branchScopeGuard.resolveWritableBranch(null);
            }
        } else if (branchId == null) {
            branchId = BranchContext.getBranchId();
        }
        if ((branchId == null || branchId <= 0) && context != null) {
            branchId = context.resolveWritableBranchId(companyId, null);
        }

        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + request.deliveryDate().getYear();
        String deliveryNumber = documentNumberService.nextNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

        SalesDelivery delivery = SalesDelivery.draft(
                deliveryNumber, order.id(), order.soNumber(),
                order.customerId(), order.customerCode(), order.customerName(),
                request.warehouseId(), order.warehouseCode(), order.warehouseName(),
                request.deliveryDate(), fiscalYearId, branchId, request.notes());
        delivery.assignScope(tenantId, companyId);

        int lineNumber = 1;
        for (DeliveryLineRequest lineRequest : request.lines()) {
            delivery.addLine(buildLine(lineNumber++, lineRequest));
        }

        return deliveryMapper.toResponse(deliveryRepository.save(delivery));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_VIEW)
    public SalesDeliveryResponse getDeliveryById(Long tenantId, Long companyId, Long id) {
        return deliveryMapper.toResponse(loadDelivery(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_VIEW)
    public SalesDeliveryResponse getDeliveryByNumber(Long tenantId, Long companyId, String deliveryNumber) {
        SalesDelivery delivery = deliveryRepository
                .findByTenantIdAndCompanyIdAndDeliveryNumber(tenantId, companyId, deliveryNumber)
                .orElseThrow(() -> new SalesDeliveryNotFoundException(
                        "Sales delivery not found with number: " + deliveryNumber));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && delivery.getBranchId() != null
                && !selectedBranch.equals(delivery.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales delivery " + delivery.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && delivery.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(delivery.getBranchId());
        }

        return deliveryMapper.toResponse(delivery);
    }

    private Long resolveReadBranch() {
        return branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_VIEW)
    public Page<SalesDeliveryResponse> listDeliveries(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return deliveryRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                    .map(deliveryMapper::toResponse);
        }
        return deliveryRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(deliveryMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_VIEW)
    public Page<SalesDeliveryResponse> listDeliveriesByStatus(Long tenantId, Long companyId,
                                                              DeliveryStatus status, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return deliveryRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                    .map(deliveryMapper::toResponse);
        }
        return deliveryRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, status, pageable)
                .map(deliveryMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_VIEW)
    public Page<SalesDeliveryResponse> listDeliveriesByOrder(Long tenantId, Long companyId,
                                                             Long salesOrderId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return deliveryRepository.findByTenantIdAndCompanyIdAndSalesOrderIdAndBranchOrNull(tenantId, companyId, salesOrderId, selectedBranch, pageable)
                    .map(deliveryMapper::toResponse);
        }
        return deliveryRepository.findByTenantIdAndCompanyIdAndSalesOrderId(tenantId, companyId, salesOrderId, pageable)
                .map(deliveryMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_VIEW)
    public Page<SalesDeliveryResponse> searchDeliveries(Long tenantId, Long companyId, String term, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return deliveryRepository.searchByNumberAndBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                    .map(deliveryMapper::toResponse);
        }
        return deliveryRepository.searchByNumber(tenantId, companyId, term, pageable)
                .map(deliveryMapper::toResponse);
    }

    private void assertDeliveryFiscalYearWritable(SalesDelivery delivery) {
        if (context == null || delivery == null) {
            return;
        }
        if (delivery.getFiscalYearId() != null && delivery.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(delivery.getFiscalYearId(), delivery.getDeliveryDate());
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, delivery.getDeliveryDate());
        }
    }

    @Override
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_POST)
    public SalesDeliveryResponse postDelivery(Long tenantId, Long companyId, Long id) {
        SalesDelivery delivery = loadDelivery(tenantId, companyId, id);
        assertDeliveryFiscalYearWritable(delivery);

        if (delivery.getWarehouseId() != null && warehouseService != null) {
            com.erp.business.inventory.interfaces.warehouse.WarehouseService.WarehouseResponse warehouse =
                    warehouseService.findById(delivery.getWarehouseId()).orElse(null);
            if (warehouse == null) {
                throw new IllegalArgumentException("Warehouse not found with ID: " + delivery.getWarehouseId());
            }
            Long deliveryBranch = delivery.getBranchId();
            if (deliveryBranch != null && deliveryBranch > 0 && warehouse.getBranchId() != null
                    && !deliveryBranch.equals(warehouse.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Warehouse " + delivery.getWarehouseId() + " does not belong to branch " + deliveryBranch);
            }
            if ((deliveryBranch == null || deliveryBranch <= 0)
                    && warehouse.getBranchId() != null && warehouse.getBranchId() > 0) {
                delivery.assignBranchIfMissing(warehouse.getBranchId());
            }
            if (branchScopeGuard != null && warehouse.getBranchId() != null) {
                branchScopeGuard.assertBranchAccess(warehouse.getBranchId());
            }
        }
        if (delivery.getBranchId() == null || delivery.getBranchId() <= 0) {
            Long fallbackBranch = branchScopeGuard != null
                    ? branchScopeGuard.currentBranchOrNull()
                    : BranchContext.getBranchId();
            delivery.assignBranchIfMissing(fallbackBranch);
        }
        delivery.post(currentUser());
        if (batchSerialTrackingService != null) {
            for (SalesDeliveryLine line : delivery.getLines()) {
                com.erp.business.inventory.interfaces.batch.OutboundLotAllocation alloc =
                        batchSerialTrackingService.allocateOutbound(
                                new com.erp.business.inventory.interfaces.batch.OutboundLotRequest(
                                        tenantId, companyId, delivery.getBranchId(), line.getItemId(),
                                        line.totalPhysicalQuantity(), line.getBatchNumber(), null,
                                        delivery.getDeliveryDate(), null, delivery.getWarehouseId()));
                if (alloc != null && (alloc.batchNumber() != null || alloc.expiryDate() != null)) {
                    line.assignBatch(alloc.batchNumber(), alloc.expiryDate());
                }
            }
        }
        SalesDelivery saved = deliveryRepository.save(delivery);

        // Issue the outbound stock, then advance the order's delivery progress.
        StockMovementBatchResponse stockResponse = stockMovementService.postIssue(buildStockRequest(saved));
        // If the order-progress update below fails and the delivery rolls back, the
        // stock was already issued in Inventory - reverse it. Idempotent by
        // (SALES_DELIVERY, id, IN).
        TransactionCallbacks.onRollback(() -> stockMovementService.reverseIssue(buildStockRequest(saved)));
        // Consume the order's reservation for the delivered quantity. Idempotent
        // by (SALES_DELIVERY, id, RELEASE); same body as the issue, different
        // endpoint, so the two never collide.
        stockMovementService.release(buildStockRequest(saved));
        // ...and if we roll back after releasing, re-reserve. Idempotent by
        // (SALES_DELIVERY, id, RESERVE).
        TransactionCallbacks.onRollback(() -> stockMovementService.reserve(buildStockRequest(saved)));
        for (SalesDeliveryLine line : saved.getLines()) {
            salesOrderService.recordDelivery(tenantId, companyId, saved.getSalesOrderId(),
                    line.getSalesOrderLineNumber(), line.getQuantity());
        }

        if (eventPublisher != null && stockResponse != null && stockResponse.totalCost() != null && stockResponse.totalCost().signum() > 0) {
            Long eventBranchId = (saved.getBranchId() != null && saved.getBranchId() > 0)
                    ? saved.getBranchId()
                    : null;
            eventPublisher.publishEvent(new SalesDeliveryCompletedEvent(
                    tenantId, companyId, eventBranchId, saved.getId(), saved.getDeliveryNumber(),
                    saved.getDeliveryDate(), saved.getSalesOrderId(), saved.getSoNumber(),
                    saved.getCustomerId(), saved.getCustomerName(), stockResponse.totalCost()
            ));
        }

        return deliveryMapper.toResponse(saved);
    }

    @Override
    @RequiresPermission(SalesDeliveryPermissions.SALES_DELIVERY_CANCEL)
    public SalesDeliveryResponse cancelDelivery(Long tenantId, Long companyId, Long id,
                                                DeliveryDecisionRequest request) {
        SalesDelivery delivery = loadDelivery(tenantId, companyId, id);
        assertDeliveryFiscalYearWritable(delivery);
        boolean wasPosted = delivery.getStatus() == DeliveryStatus.POSTED;
        delivery.cancel(currentUser(), request.reason());
        SalesDelivery saved = deliveryRepository.save(delivery);

        // Reverse the outbound stock, then roll back the order's delivery progress only if it was posted.
        if (wasPosted) {
            stockMovementService.reverseIssue(buildStockRequest(saved));
            // The goods are back, so re-reserve the returned quantity against the
            // order. Idempotent by (SALES_DELIVERY, id, RESERVE).
            stockMovementService.reserve(buildStockRequest(saved));
            for (SalesDeliveryLine line : saved.getLines()) {
                salesOrderService.reverseDelivery(tenantId, companyId, saved.getSalesOrderId(),
                        line.getSalesOrderLineNumber(), line.getQuantity());
            }
        }
        return deliveryMapper.toResponse(saved);
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private SalesDelivery loadDelivery(Long tenantId, Long companyId, Long id) {
        SalesDelivery delivery = deliveryRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new SalesDeliveryNotFoundException(
                        "Sales delivery not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && delivery.getBranchId() != null
                && !selectedBranch.equals(delivery.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales delivery " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && delivery.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(delivery.getBranchId());
        }

        return delivery;
    }

    private SalesDeliveryLine buildLine(int lineNumber, DeliveryLineRequest request) {
        ItemService.ItemResponse item = itemService.findById(request.itemId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Item not found with ID: " + request.itemId()));
        return SalesDeliveryLine.create(
                lineNumber, request.salesOrderLineNumber(), item.getId(), item.getSku(),
                item.getName(), request.uomCode(), request.quantity(), request.freeQty(),
                request.description(), request.batchNumber(), request.expiryDate());
    }

    /**
     * Builds the idempotent outbound stock request for this delivery. The
     * {@code (referenceType, referenceId)} pair is the idempotency key, so a retry
     * after a timeout returns the movements already posted rather than duplicating.
     */
    private StockReceiptRequest buildStockRequest(SalesDelivery delivery) {
        List<StockMovementLineRequest> stockLines = delivery.getLines().stream()
                .map(line -> new StockMovementLineRequest(
                        delivery.getWarehouseId(), line.getItemId(), line.getUomCode(), line.totalPhysicalQuantity(),
                        null, line.getBatchNumber(), line.getExpiryDate(),
                        line.getFreeQty() != null ? line.getFreeQty() : java.math.BigDecimal.ZERO, null))
                .toList();
        return new StockReceiptRequest(
                STOCK_REFERENCE_TYPE, delivery.getId(), delivery.getDeliveryNumber(),
                Instant.now(), currentUser(), null, stockLines, delivery.getBranchId(), delivery.getFiscalYearId());
    }

    private String currentUser() {
        return context.getUserId();
    }
}
