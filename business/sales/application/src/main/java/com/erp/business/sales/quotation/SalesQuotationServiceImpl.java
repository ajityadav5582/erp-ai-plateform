package com.erp.business.sales.quotation;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.quotation.domain.SalesQuotation;
import com.erp.business.sales.quotation.domain.SalesQuotationLine;
import com.erp.business.sales.quotation.domain.SalesQuotationStatus;
import com.erp.business.sales.quotation.dto.CreateSalesQuotationRequest;
import com.erp.business.sales.quotation.dto.SalesQuotationLineRequest;
import com.erp.business.sales.quotation.dto.SalesQuotationResponse;
import com.erp.business.sales.quotation.infrastructure.persistence.SalesQuotationRepository;
import com.erp.business.sales.quotation.mapper.SalesQuotationMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.salesorder.dto.CreateSalesOrderRequest;
import com.erp.business.sales.salesorder.dto.SalesOrderLineRequest;
import com.erp.business.sales.salesorder.dto.SalesOrderResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.business.sales.shared.security.SalesOrderPermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class SalesQuotationServiceImpl implements SalesQuotationService {

    private static final String DOCUMENT_TYPE = "SALES_QUOTATION";
    private static final String NUMBER_PREFIX = "QT-";

    private final SalesQuotationRepository quotationRepository;
    private final CustomerRepository customerRepository;
    private final ItemService itemService;
    private final SalesOrderService salesOrderService;
    private final SalesQuotationMapper quotationMapper;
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

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_CREATE)
    public SalesQuotationResponse createQuotation(Long tenantId, Long companyId, CreateSalesQuotationRequest request) {
        Customer customer = customerRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.customerId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Customer not found with ID: " + request.customerId()));

        if (Boolean.FALSE.equals(customer.getIsActive())) {
            throw new IllegalStateException("Customer '" + customer.getName() + " (" + customer.getCode()
                    + ")' is inactive. Cannot create quotations for an inactive customer.");
        }

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Sales quotation must contain at least one line item.");
        }

        for (SalesQuotationLineRequest lineReq : request.lines()) {
            if (lineReq.quantity() == null || lineReq.quantity().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Line quantity must be greater than zero.");
            }
            if (lineReq.unitPrice() != null && lineReq.unitPrice().compareTo(java.math.BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Unit price must not be negative.");
            }
        }

        Long branchId = resolveWritableQuotationBranchId(companyId, request.branchId(), request.warehouseId());

        if (request.warehouseId() != null && warehouseService != null) {
            com.erp.business.inventory.interfaces.warehouse.WarehouseService.WarehouseResponse warehouse =
                    warehouseService.findById(request.warehouseId()).orElse(null);
            if (warehouse == null) {
                throw new IllegalArgumentException("Warehouse not found with ID: " + request.warehouseId());
            }
            if (branchId != null && warehouse.getBranchId() != null
                    && !branchId.equals(warehouse.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Warehouse " + request.warehouseId() + " does not belong to branch " + branchId);
            }
            if (branchScopeGuard != null && warehouse.getBranchId() != null) {
                branchScopeGuard.assertBranchAccess(warehouse.getBranchId());
            }
        }

        Long fiscalYearId = context.findFiscalYearId();
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, request.quotationDate());
        }

        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + request.quotationDate().getYear();
        String quotationNumber = documentNumberService.nextNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

        SalesQuotation quotation = SalesQuotation.draft(
                quotationNumber,
                request.quotationDate(),
                request.validUntilDate(),
                customer.getId(),
                customer.getCode(),
                customer.getName(),
                customer.getPanNumber(),
                customer.getCurrency(),
                fiscalYearId,
                branchId,
                request.warehouseId(),
                request.reference(),
                request.termsAndConditions(),
                request.notes()
        );

        quotation.assignScope(tenantId, companyId);

        int lineNumber = 1;
        for (SalesQuotationLineRequest lineRequest : request.lines()) {
            quotation.addLine(buildLine(lineNumber++, lineRequest));
        }

        return quotationMapper.toResponse(quotationRepository.save(quotation));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public SalesQuotationResponse getQuotationById(Long tenantId, Long companyId, Long id) {
        SalesQuotation quotation = quotationRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Quotation not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && quotation.getBranchId() != null
                && !selectedBranch.equals(quotation.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Quotation " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && quotation.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(quotation.getBranchId());
        }

        return quotationMapper.toResponse(quotation);
    }

    private Long resolveReadBranch() {
        return branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public Page<SalesQuotationResponse> listQuotations(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return quotationRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                    .map(quotationMapper::toResponse);
        }
        return quotationRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(quotationMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public Page<SalesQuotationResponse> listQuotationsByStatus(Long tenantId, Long companyId,
                                                              SalesQuotationStatus status, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return quotationRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                    .map(quotationMapper::toResponse);
        }
        return quotationRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, status, pageable)
                .map(quotationMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_VIEW)
    public Page<SalesQuotationResponse> searchQuotations(Long tenantId, Long companyId, String term, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return quotationRepository.searchByBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                    .map(quotationMapper::toResponse);
        }
        return quotationRepository.search(tenantId, companyId, term, pageable)
                .map(quotationMapper::toResponse);
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_EDIT)
    public SalesQuotationResponse sendQuotation(Long tenantId, Long companyId, Long id) {
        SalesQuotation quotation = quotationRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Quotation not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && quotation.getBranchId() != null
                && !selectedBranch.equals(quotation.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Quotation " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && quotation.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(quotation.getBranchId());
        }
        quotation.markSent();
        return quotationMapper.toResponse(quotationRepository.save(quotation));
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_EDIT)
    public SalesQuotationResponse acceptQuotation(Long tenantId, Long companyId, Long id) {
        SalesQuotation quotation = quotationRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Quotation not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && quotation.getBranchId() != null
                && !selectedBranch.equals(quotation.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Quotation " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && quotation.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(quotation.getBranchId());
        }
        quotation.markAccepted();
        return quotationMapper.toResponse(quotationRepository.save(quotation));
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_EDIT)
    public SalesQuotationResponse rejectQuotation(Long tenantId, Long companyId, Long id, String reason) {
        SalesQuotation quotation = quotationRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Quotation not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && quotation.getBranchId() != null
                && !selectedBranch.equals(quotation.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Quotation " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && quotation.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(quotation.getBranchId());
        }
        quotation.markRejected(reason);
        return quotationMapper.toResponse(quotationRepository.save(quotation));
    }

    @Override
    @RequiresPermission(SalesOrderPermissions.SALES_ORDER_CREATE)
    public SalesOrderResponse convertToSalesOrder(Long tenantId, Long companyId, Long id) {
        SalesQuotation quotation = quotationRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Quotation not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && quotation.getBranchId() != null
                && !selectedBranch.equals(quotation.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Quotation " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && quotation.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(quotation.getBranchId());
        }

        if (quotation.getStatus() == SalesQuotationStatus.CONVERTED) {
            throw new IllegalStateException("Quotation " + quotation.getQuotationNumber()
                    + " is already converted to a Sales Order.");
        }
        if (quotation.getStatus() == SalesQuotationStatus.REJECTED) {
            throw new IllegalStateException("Quotation " + quotation.getQuotationNumber()
                    + " has been rejected and cannot be converted to a Sales Order.");
        }
        if (quotation.getValidUntilDate() != null && quotation.getValidUntilDate().isBefore(LocalDate.now())) {
            throw new IllegalStateException("Quotation " + quotation.getQuotationNumber()
                    + " expired on " + quotation.getValidUntilDate() + " and cannot be converted without renewal.");
        }
        if (quotation.getLines() == null || quotation.getLines().isEmpty()) {
            throw new IllegalStateException("Cannot convert Quotation " + quotation.getQuotationNumber()
                    + ": Quotation contains no line items.");
        }

        List<SalesOrderLineRequest> orderLines = quotation.getLines().stream()
                .map(ql -> new SalesOrderLineRequest(
                        ql.getItemId(),
                        ql.getUomCode(),
                        ql.getQuantity(),
                        ql.getUnitPrice(),
                        ql.getDiscountPercentage(),
                        ql.getTaxRate(),
                        ql.getDescription()
                ))
                .toList();

        Long resolvedBranchId = resolveWritableQuotationBranchId(
                companyId, quotation.getBranchId(), quotation.getWarehouseId());

        CreateSalesOrderRequest createOrderRequest = new CreateSalesOrderRequest(
                quotation.getCustomerId(),
                LocalDate.now(),
                quotation.getValidUntilDate(),
                resolvedBranchId,
                quotation.getWarehouseId(),
                null,
                quotation.getQuotationNumber(),
                "Converted from Quotation " + quotation.getQuotationNumber()
                        + (quotation.getNotes() != null ? ("\n" + quotation.getNotes()) : ""),
                orderLines
        );

        SalesOrderResponse createdOrder = salesOrderService.createOrder(tenantId, companyId, createOrderRequest);

        quotation.markConverted(createdOrder.id());
        quotationRepository.save(quotation);

        return createdOrder;
    }

    private SalesQuotationLine buildLine(int lineNumber, SalesQuotationLineRequest request) {
        ItemService.ItemResponse item = itemService.findById(request.itemId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Item not found with ID: " + request.itemId()));
        if (Boolean.FALSE.equals(item.getIsActive())) {
            throw new IllegalArgumentException("Item " + item.getSku() + " is not active");
        }
        return SalesQuotationLine.create(
                lineNumber,
                item.getId(),
                item.getSku(),
                item.getName(),
                request.uomCode() != null ? request.uomCode() : item.getUnitCode(),
                request.quantity(),
                request.unitPrice(),
                request.discountPercentage(),
                request.taxRate(),
                request.description()
        );
    }

    private Long resolveWritableQuotationBranchId(Long companyId, Long requestedBranchId, Long requestedWarehouseId) {
        Long candidate = positiveOrNull(requestedBranchId);
        if (candidate == null && requestedWarehouseId != null && warehouseService != null) {
            candidate = warehouseService.findById(requestedWarehouseId)
                    .map(WarehouseService.WarehouseResponse::getBranchId)
                    .map(SalesQuotationServiceImpl::positiveOrNull)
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
        throw new IllegalStateException("Branch context is missing; cannot resolve quotation branch");
    }

    private static Long positiveOrNull(Long value) {
        return (value != null && value > 0) ? value : null;
    }

    private String resolvePeriodKey(LocalDate quotationDate) {
        Long fiscalYearId = context.findFiscalYearId();
        return fiscalYearId != null ? "FY" + fiscalYearId : "CY" + quotationDate.getYear();
    }
}
