package com.erp.business.sales.salesorder;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.salesorder.domain.SalesOrder;
import com.erp.business.sales.salesorder.domain.SalesOrderLine;
import com.erp.business.sales.salesorder.domain.SalesOrderStatus;
import com.erp.business.sales.salesorder.dto.CreateSalesOrderRequest;
import com.erp.business.sales.salesorder.dto.SalesOrderDecisionRequest;
import com.erp.business.sales.salesorder.dto.SalesOrderLineRequest;
import com.erp.business.sales.salesorder.dto.SalesOrderResponse;
import com.erp.business.sales.salesorder.dto.UpdateSalesOrderRequest;
import com.erp.business.sales.salesorder.exception.SalesOrderNotFoundException;
import com.erp.business.sales.salesorder.infrastructure.persistence.SalesOrderRepository;
import com.erp.business.sales.salesorder.mapper.SalesOrderMapper;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.business.sales.shared.security.SalesOrderPermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Sales order use-case implementation.
 *
 * <p>Authorisation is declared per method with {@code @RequiresPermission} and
 * enforced by the shared aspect before the body runs. Customer and item references
 * are resolved and their display fields frozen onto the order, so a later rename
 * never rewrites a confirmed order. The document number is allocated inside the
 * same transaction as the insert, keeping the series gap-free.
 */
@Service
@Transactional
public class SalesOrderServiceImpl implements SalesOrderService {

    private static final String DOCUMENT_TYPE = "SALES_ORDER";
    private static final String NUMBER_PREFIX = "SO-";

    private final SalesOrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ItemService itemService;
    private final SalesOrderMapper orderMapper;
    private final SalesDocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }
    private final StockMovementService stockMovementService;
    private final WarehouseService warehouseService;
    private final CustomerCreditService customerCreditService;

    public SalesOrderServiceImpl(SalesOrderRepository orderRepository,
                                 CustomerRepository customerRepository,
                                 ItemService itemService,
                                 SalesOrderMapper orderMapper,
                                 SalesDocumentNumberService documentNumberService,
                                 BusinessContextAccessor context,
                                 StockMovementService stockMovementService,
                                 WarehouseService warehouseService,
                                 CustomerCreditService customerCreditService) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.itemService = itemService;
        this.orderMapper = orderMapper;
        this.documentNumberService = documentNumberService;
        this.context = context;
        this.stockMovementService = stockMovementService;
        this.warehouseService = warehouseService;
        this.customerCreditService = customerCreditService;
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_CREATE)
    public SalesOrderResponse createOrder(Long tenantId, Long companyId, CreateSalesOrderRequest request) {
        Customer customer = customerRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.customerId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Customer not found with ID: " + request.customerId()));

        if (Boolean.FALSE.equals(customer.getIsActive())) {
            throw new IllegalStateException("Customer '" + customer.getName() + " (" + customer.getCode()
                    + ")' is inactive. Cannot create sales orders for an inactive customer.");
        }

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Sales order must contain at least one line item.");
        }

        for (SalesOrderLineRequest lineReq : request.lines()) {
            if (lineReq.quantity() == null || lineReq.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Line quantity must be greater than zero.");
            }
            if (lineReq.unitPrice() != null && lineReq.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Unit price must not be negative.");
            }
        }

        boolean hasStockable = hasStockableItems(request.lines());
        Long branchId = resolveWritableOrderBranchId(companyId, request.branchId(), request.warehouseId());

        Long resolvedWarehouseId = resolveWarehouseId(branchId, request.warehouseId(), hasStockable);

        Long fiscalYearId = context.findFiscalYearId();
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, request.orderDate());
        }

        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + request.orderDate().getYear();
        String soNumber = documentNumberService.nextNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

        SalesOrder order = SalesOrder.draft(
                soNumber, request.orderDate(), customer.getId(), customer.getCode(),
                customer.getName(), customer.getPanNumber(), customer.getCurrency(),
                fiscalYearId, branchId, resolvedWarehouseId,
                null, null, request.paymentTermsDays(), request.reference(), request.notes());
        // The draft factory sets the business fields but not the tenant/company
        // scope; addLine propagates getTenantId()/getCompanyId() onto each line,
        // so the header must be scoped first or the first addLine throws
        // "Cannot assign a null tenant scope".
        order.assignScope(tenantId, companyId);

        int lineNumber = 1;
        for (SalesOrderLineRequest lineRequest : request.lines()) {
            order.addLine(buildLine(lineNumber++, lineRequest));
        }

        return orderMapper.toResponse(orderRepository.save(order));
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_EDIT)
    public SalesOrderResponse updateOrder(Long tenantId, Long companyId, Long id, UpdateSalesOrderRequest request) {
        SalesOrder order = loadOrder(tenantId, companyId, id);
        assertOrderFiscalYearWritable(order, request.orderDate() != null ? request.orderDate() : order.getOrderDate());

        if (order.getStatus() != SalesOrderStatus.DRAFT) {
            throw new IllegalStateException("Sales Order " + order.getSoNumber()
                    + " is in " + order.getStatus() + " status and cannot be modified. Only DRAFT orders can be edited.");
        }

        Customer customer = customerRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.customerId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Customer not found with ID: " + request.customerId()));

        if (Boolean.FALSE.equals(customer.getIsActive())) {
            throw new IllegalStateException("Customer '" + customer.getName() + " (" + customer.getCode()
                    + ")' is inactive. Cannot assign an inactive customer.");
        }

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Sales order must contain at least one line item.");
        }

        for (SalesOrderLineRequest lineReq : request.lines()) {
            if (lineReq.quantity() == null || lineReq.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Line quantity must be greater than zero.");
            }
            if (lineReq.unitPrice() != null && lineReq.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Unit price must not be negative.");
            }
        }

        boolean hasStockable = hasStockableItems(request.lines());
        Long effectiveBranchInput = request.branchId() != null ? request.branchId() : order.getBranchId();
        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(effectiveBranchInput)
                : effectiveBranchInput;
        Long resolvedWarehouseId = resolveWarehouseId(branchId, request.warehouseId(), hasStockable);

        order.updateDraft(
                request.orderDate(), request.expectedDeliveryDate(),
                branchId, resolvedWarehouseId, null, null,
                request.paymentTermsDays(), request.reference(), request.notes());

        order.updateCustomer(
                customer.getId(), customer.getCode(), customer.getName(),
                customer.getPanNumber(), customer.getCurrency());

        int lineNumber = 1;
        List<SalesOrderLine> newLines = new ArrayList<>();
        for (SalesOrderLineRequest lineRequest : request.lines()) {
            newLines.add(buildLine(lineNumber++, lineRequest));
        }
        order.replaceLines(newLines);

        return orderMapper.toResponse(orderRepository.save(order));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public SalesOrderResponse getOrderById(Long tenantId, Long companyId, Long id) {
        return orderMapper.toResponse(loadOrder(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public SalesOrderResponse getOrderByNumber(Long tenantId, Long companyId, String soNumber) {
        SalesOrder order = orderRepository.findByTenantIdAndCompanyIdAndSoNumber(tenantId, companyId, soNumber)
                .orElseThrow(() -> new SalesOrderNotFoundException(
                        "Sales order not found with number: " + soNumber));
        if (branchScopeGuard != null) {
            branchScopeGuard.assertEntityBranchAccess(order.getBranchId());
        }
        return orderMapper.toResponse(order);
    }

    private Long resolveReadBranch() {
        return branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public Page<SalesOrderResponse> listOrders(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return orderRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                    .map(orderMapper::toResponse);
        }
        return orderRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(orderMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public Page<SalesOrderResponse> listOrdersByStatus(Long tenantId, Long companyId,
                                                       SalesOrderStatus status, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return orderRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                    .map(orderMapper::toResponse);
        }
        return orderRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, status, pageable)
                .map(orderMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public Page<SalesOrderResponse> listOrdersByCustomer(Long tenantId, Long companyId,
                                                         Long customerId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return orderRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch, pageable)
                    .map(orderMapper::toResponse);
        }
        return orderRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId, pageable)
                .map(orderMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public Page<SalesOrderResponse> searchOrders(Long tenantId, Long companyId, String term, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return orderRepository.searchByNumberAndBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                    .map(orderMapper::toResponse);
        }
        return orderRepository.searchByNumber(tenantId, companyId, term, pageable)
                .map(orderMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public List<SalesOrderResponse> listOpenOrders(Long tenantId, Long companyId) {
        Long selectedBranch = resolveReadBranch();
        List<SalesOrder> orders;
        if (selectedBranch != null) {
            orders = orderRepository.findByTenantIdAndCompanyIdAndStatusInAndBranchOrNullOrderByIdDesc(
                    tenantId, companyId,
                    List.of(SalesOrderStatus.CONFIRMED, SalesOrderStatus.PARTIALLY_DELIVERED), selectedBranch);
        } else {
            orders = orderRepository.findByTenantIdAndCompanyIdAndStatusInOrderByIdDesc(
                    tenantId, companyId,
                    List.of(SalesOrderStatus.CONFIRMED, SalesOrderStatus.PARTIALLY_DELIVERED));
        }
        return orders.stream().map(orderMapper::toResponse).toList();
    }

    private void assertOrderFiscalYearWritable(SalesOrder order, java.time.LocalDate effectiveDate) {
        if (context == null || order == null) {
            return;
        }
        java.time.LocalDate txDate = effectiveDate != null ? effectiveDate : order.getOrderDate();
        if (order.getFiscalYearId() != null && order.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(order.getFiscalYearId(), txDate);
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, txDate);
        }
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_CONFIRM)
    public SalesOrderResponse confirmOrder(Long tenantId, Long companyId, Long id) {
        SalesOrder order = loadOrder(tenantId, companyId, id);
        assertOrderFiscalYearWritable(order, order.getOrderDate());

        if (order.getStatus() != SalesOrderStatus.DRAFT) {
            throw new IllegalStateException("Sales Order " + order.getSoNumber()
                    + " cannot be confirmed because it is already in " + order.getStatus() + " status.");
        }

        Customer customer = customerRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, order.getCustomerId())
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + order.getCustomerId()));

        if (Boolean.FALSE.equals(customer.getIsActive())) {
            throw new IllegalStateException("Cannot confirm Sales Order " + order.getSoNumber()
                    + ": Customer '" + customer.getName() + " (" + customer.getCode() + ")' is inactive.");
        }

        // Enforce customer credit limits
        customerCreditService.validateCreditLimit(tenantId, companyId, order.getCustomerId(),
                order.getTotalAmount(), "Sales Order " + order.getSoNumber());

        if (order.getLines() == null || order.getLines().isEmpty()) {
            throw new IllegalStateException("Cannot confirm Sales Order " + order.getSoNumber()
                    + ": The order contains no line items.");
        }
        boolean hasStockable = hasStockableItems(order);

        if (hasStockable) {
            if (order.getWarehouseId() == null) {
                Long resolved = resolveWarehouseId(order.getBranchId(), null, true);
                if (resolved == null) {
                    throw new IllegalStateException("Cannot confirm Sales Order " + order.getSoNumber()
                            + ": A warehouse is required to reserve stock. Please edit the order and select a warehouse.");
                }
                order.updateDraft(order.getOrderDate(), order.getExpectedDeliveryDate(),
                        order.getBranchId(), resolved, null, null,
                        order.getPaymentTermsDays(), order.getReference(), order.getNotes());
            }
            validateWarehouse(order.getWarehouseId(), order.getBranchId());
        }

        order.confirm(currentUser());
        SalesOrder saved = orderRepository.save(order);
        // Soft-allocate stock for the confirmed order so a second order cannot
        // confirm against the same units. Idempotent by (SALES_ORDER, id, RESERVE);
        // a 422 here (insufficient stock) rolls the confirmation back.
        // Service-only orders have no stockable lines, so no reservation is made.
        if (hasStockable) {
            stockMovementService.reserve(stockRequest(saved, "Reserve for SO " + saved.getSoNumber()));
        }
        return orderMapper.toResponse(saved);
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_CANCEL)
    public SalesOrderResponse cancelOrder(Long tenantId, Long companyId, Long id,
                                          SalesOrderDecisionRequest request) {
        SalesOrder order = loadOrder(tenantId, companyId, id);
        assertOrderFiscalYearWritable(order, order.getOrderDate());

        if (order.getStatus() == SalesOrderStatus.CANCELLED) {
            throw new IllegalStateException("Sales Order " + order.getSoNumber() + " is already cancelled.");
        }
        if (order.getStatus() == SalesOrderStatus.CLOSED) {
            throw new IllegalStateException("Sales Order " + order.getSoNumber() + " is closed and cannot be cancelled.");
        }
        if (order.getDeliveredAmount() != null && order.getDeliveredAmount().compareTo(BigDecimal.ZERO) > 0) {
            throw new IllegalStateException("Cannot cancel Sales Order " + order.getSoNumber()
                    + ": Goods have already been delivered (Delivered value: NPR " + order.getDeliveredAmount()
                    + "). You must cancel the associated delivery first.");
        }
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("A cancellation reason is required to cancel Sales Order " + order.getSoNumber() + ".");
        }

        order.cancel(currentUser(), request.reason());
        SalesOrder saved = orderRepository.save(order);
        // Free the reservation. Cancel is refused once goods are delivered, so the
        // full reservation is intact and releasing the full quantity is exact.
        // Idempotent by (SALES_ORDER, id, RELEASE). Skip when no warehouse was
        // recorded (e.g. a draft that never reserved stock) so we don't fail
        // the cancellation on a missing warehouse id.
        if (hasStockableItems(saved) && saved.getWarehouseId() != null) {
            stockMovementService.release(stockRequest(saved, "Release for cancelled SO " + saved.getSoNumber()));
        }
        return orderMapper.toResponse(saved);
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_CLOSE)
    public SalesOrderResponse closeOrder(Long tenantId, Long companyId, Long id) {
        SalesOrder order = loadOrder(tenantId, companyId, id);
        assertOrderFiscalYearWritable(order, order.getOrderDate());
        order.close(currentUser());
        return orderMapper.toResponse(orderRepository.save(order));
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_EDIT)
    public SalesOrderResponse recordDelivery(Long tenantId, Long companyId, Long orderId,
                                             int lineNumber, BigDecimal quantity) {
        SalesOrder order = loadOrder(tenantId, companyId, orderId);
        order.deliverAgainstLine(lineNumber, quantity);
        return orderMapper.toResponse(orderRepository.save(order));
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_EDIT)
    public SalesOrderResponse reverseDelivery(Long tenantId, Long companyId, Long orderId,
                                              int lineNumber, BigDecimal quantity) {
        SalesOrder order = loadOrder(tenantId, companyId, orderId);
        order.reverseDeliveryAgainstLine(lineNumber, quantity);
        return orderMapper.toResponse(orderRepository.save(order));
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    /**
     * Builds the reserve/release batch for an order: one line per order line, all
     * drawn from the order's warehouse. The movement direction is decided by the
     * endpoint (reserve vs release), not the body, so the same request serves both
     * and stays idempotent by (SALES_ORDER, id, direction).
     */
    private StockReceiptRequest stockRequest(SalesOrder order, String notes) {
        List<StockMovementLineRequest> lines = order.getLines().stream()
                .map(l -> new StockMovementLineRequest(
                        order.getWarehouseId(), l.getItemId(), l.getUomCode(), l.getQuantity()))
                .toList();
        return new StockReceiptRequest(
                "SALES_ORDER", order.getId(), order.getSoNumber(),
                null, context.getUserId(), notes, lines, order.getBranchId(), order.getFiscalYearId());
    }

    /**
     * Whether the order contains at least one stockable (inventory-tracked) line.
     * Service-only orders have none and therefore need no warehouse or stock
     * reservation.
     */
    private boolean hasStockableItems(SalesOrder order) {
        if (order.getLines() == null) return false;
        for (SalesOrderLine line : order.getLines()) {
            ItemService.ItemResponse item = itemService.findById(line.getItemId()).orElse(null);
            if (item != null && Boolean.TRUE.equals(item.getIsStockable())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasStockableItems(List<SalesOrderLineRequest> lines) {
        if (lines == null) return false;
        for (SalesOrderLineRequest line : lines) {
            ItemService.ItemResponse item = itemService.findById(line.itemId()).orElse(null);
            if (item != null && Boolean.TRUE.equals(item.getIsStockable())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resolves a warehouse id for an order: validates an explicitly provided one,
     * or auto-selects the branch's (or company's) default warehouse when none is
     * given and stockable lines exist.
     */
    private Long resolveWarehouseId(Long branchId, Long requestedWarehouseId, boolean hasStockable) {
        if (requestedWarehouseId != null) {
            validateWarehouse(requestedWarehouseId, branchId);
            return requestedWarehouseId;
        }
        if (!hasStockable) {
            return null;
        }
        return warehouseService.findAllActive().stream()
                .filter(w -> Boolean.TRUE.equals(w.getIsActive()))
                .filter(w -> Boolean.TRUE.equals(w.getIsDefault()))
                .map(WarehouseService.WarehouseResponse::getId)
                .findFirst()
                .orElse(null);
    }

    private void validateWarehouse(Long warehouseId, Long branchId) {
        WarehouseService.WarehouseResponse w = warehouseService.findById(warehouseId)
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found with ID: " + warehouseId));
        if (!Boolean.TRUE.equals(w.getIsActive())) {
            throw new IllegalStateException("Warehouse " + w.getCode() + " is inactive.");
        }
        if (branchId != null && w.getBranchId() != null && !branchId.equals(w.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Warehouse " + warehouseId + " does not belong to branch " + branchId);
        }
        if (branchScopeGuard != null && w.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(w.getBranchId());
        }
    }

    private SalesOrder loadOrder(Long tenantId, Long companyId, Long id) {
        SalesOrder order = orderRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new SalesOrderNotFoundException("Sales order not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && order.getBranchId() != null
                && !selectedBranch.equals(order.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales order " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && order.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(order.getBranchId());
        }

        return order;
    }

    /**
     * Resolves the item and freezes its display fields onto a new order line.
     * The item must exist and be active in the caller's scope.
     */
    private SalesOrderLine buildLine(int lineNumber, SalesOrderLineRequest request) {
        ItemService.ItemResponse item = itemService.findById(request.itemId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Item not found with ID: " + request.itemId()));
        if (Boolean.FALSE.equals(item.getIsActive())) {
            throw new IllegalArgumentException("Item " + item.getSku() + " is not active");
        }
        return SalesOrderLine.create(
                lineNumber, item.getId(), item.getSku(), item.getName(),
                request.uomCode() != null ? request.uomCode() : item.getUnitCode(),
                request.quantity(), request.unitPrice(),
                request.discountPercentage(), request.taxRate(), request.description());
    }

    /**
     * The numbering period. Uses the selected fiscal year when the caller has one,
     * otherwise the order's calendar year, so the series is always scoped and never
     * collides across years.
     */
    private String resolvePeriodKey(java.time.LocalDate orderDate) {
        Long fiscalYearId = context.findFiscalYearId();
        return fiscalYearId != null ? "FY" + fiscalYearId : "CY" + orderDate.getYear();
    }

    private Long resolveWritableOrderBranchId(Long companyId, Long requestedBranchId, Long requestedWarehouseId) {
        Long candidate = positiveOrNull(requestedBranchId);
        if (candidate == null && requestedWarehouseId != null && warehouseService != null) {
            candidate = warehouseService.findById(requestedWarehouseId)
                    .map(WarehouseService.WarehouseResponse::getBranchId)
                    .map(SalesOrderServiceImpl::positiveOrNull)
                    .orElse(null);
        }
        if (branchScopeGuard != null) {
            if (BranchContext.getBranchId() != null) {
                return branchScopeGuard.resolveWritableBranch(candidate);
            }
            if (candidate != null) {
                branchScopeGuard.assertBranchAccess(candidate);
                return candidate;
            }
            if (context != null) {
                Long resolved = positiveOrNull(context.resolveWritableBranchId(companyId, null));
                if (resolved != null) {
                    return resolved;
                }
            }
            return branchScopeGuard.resolveWritableBranch(null);
        }
        if (candidate != null) {
            return candidate;
        }
        Long resolved = context != null ? positiveOrNull(context.resolveWritableBranchId(companyId, null)) : null;
        if (resolved != null) {
            return resolved;
        }
        Long active = positiveOrNull(BranchContext.getBranchId());
        if (active != null) {
            return active;
        }
        throw new IllegalStateException("Branch context is missing; cannot create sales order without a valid branch");
    }

    private static Long positiveOrNull(Long value) {
        return (value != null && value > 0) ? value : null;
    }

    private String currentUser() {
        return context.getUserId();
    }
}
