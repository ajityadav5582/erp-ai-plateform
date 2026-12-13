package com.erp.business.sales.receipt;

import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.CustomerReceiptAllocation;
import com.erp.business.sales.receipt.domain.ReceiptStatus;
import com.erp.business.sales.receipt.dto.ApplyCustomerAdvanceRequest;
import com.erp.business.sales.receipt.dto.CreateReceiptRequest;
import com.erp.business.sales.receipt.dto.CustomerReceiptResponse;
import com.erp.business.sales.receipt.dto.ReceiptAllocationRequest;
import com.erp.business.sales.receipt.dto.ReceiptDecisionRequest;
import com.erp.business.sales.receipt.exception.CustomerReceiptNotFoundException;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptAllocationRepository;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.business.sales.receipt.mapper.CustomerReceiptMapper;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.business.sales.shared.security.CustomerReceiptPermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.shared.event.CustomerReceiptPostedEvent;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Customer receipt use-case implementation.
 *
 * <p>Supports:
 * <ul>
 *   <li>Single-invoice receipt (legacy/shortcut) with automatic advance balance for overpayments</li>
 *   <li>Multi-invoice settlement across multiple sales invoices</li>
 *   <li>Pure advance customer deposits (unallocated_amount)</li>
 *   <li>Applying unallocated advance balance against open invoices via {@link #applyAdvance}</li>
 * </ul>
 */
@Service
@Transactional
public class CustomerReceiptServiceImpl implements CustomerReceiptService {

    private static final String DOCUMENT_TYPE = "CUSTOMER_RECEIPT";
    private static final String NUMBER_PREFIX = "RCT-";
    private static final int MONEY_SCALE = 4;

    private final CustomerReceiptRepository receiptRepository;
    private final CustomerReceiptAllocationRepository allocationRepository;
    private final CustomerRepository customerRepository;
    private final SalesInvoiceService salesInvoiceService;
    private final CustomerReceiptMapper receiptMapper;
    private final SalesDocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;
    private final ApplicationEventPublisher eventPublisher;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    public CustomerReceiptServiceImpl(CustomerReceiptRepository receiptRepository,
                                      CustomerReceiptAllocationRepository allocationRepository,
                                      CustomerRepository customerRepository,
                                      SalesInvoiceService salesInvoiceService,
                                      CustomerReceiptMapper receiptMapper,
                                      SalesDocumentNumberService documentNumberService,
                                      BusinessContextAccessor context) {
        this(receiptRepository, allocationRepository, customerRepository, salesInvoiceService,
                receiptMapper, documentNumberService, context, null);
    }

    @Autowired
    public CustomerReceiptServiceImpl(CustomerReceiptRepository receiptRepository,
                                      CustomerReceiptAllocationRepository allocationRepository,
                                      CustomerRepository customerRepository,
                                      SalesInvoiceService salesInvoiceService,
                                      CustomerReceiptMapper receiptMapper,
                                      SalesDocumentNumberService documentNumberService,
                                      BusinessContextAccessor context,
                                      ApplicationEventPublisher eventPublisher) {
        this.receiptRepository = receiptRepository;
        this.allocationRepository = allocationRepository;
        this.customerRepository = customerRepository;
        this.salesInvoiceService = salesInvoiceService;
        this.receiptMapper = receiptMapper;
        this.documentNumberService = documentNumberService;
        this.context = context;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_CREATE)
    public CustomerReceiptResponse createReceipt(Long tenantId, Long companyId, CreateReceiptRequest request) {
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Receipt payment amount must be greater than zero.");
        }

        Long fiscalYearId = resolveWritableFiscalYearId(null, request.receiptDate());
        String periodKey = fiscalYearId != null
                ? "FY" + fiscalYearId : "CY" + request.receiptDate().getYear();
        String receiptNumber = documentNumberService.nextNumber(
                tenantId, companyId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

        // Case 1: Multi-invoice allocation provided
        if (request.allocations() != null && !request.allocations().isEmpty()) {
            return processMultiInvoiceReceipt(tenantId, companyId, request, receiptNumber);
        }

        // Case 2: Pure advance payment (no invoiceId and no allocations)
        if (request.invoiceId() == null) {
            return processPureAdvanceReceipt(tenantId, companyId, request, receiptNumber);
        }

        // Case 3: Single invoice payment (legacy / shortcut)
        return processSingleInvoiceReceipt(tenantId, companyId, request, receiptNumber);
    }

    private CustomerReceiptResponse processMultiInvoiceReceipt(Long tenantId, Long companyId,
                                                               CreateReceiptRequest request,
                                                               String receiptNumber) {
        Long customerId = request.customerId();
        if (customerId == null) {
            // Infer customer from the first invoice
            Long firstInvoiceId = request.allocations().get(0).invoiceId();
            SalesInvoiceResponse firstInvoice = salesInvoiceService.getInvoiceById(tenantId, companyId, firstInvoiceId);
            customerId = firstInvoice.customerId();
        }

        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + request.customerId()));

        BigDecimal totalAllocated = BigDecimal.ZERO;
        for (ReceiptAllocationRequest alloc : request.allocations()) {
            if (alloc.allocatedAmount() == null || alloc.allocatedAmount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Allocated amount for invoice " + alloc.invoiceId() + " must be positive.");
            }
            SalesInvoiceResponse invoice = salesInvoiceService.getInvoiceById(tenantId, companyId, alloc.invoiceId());
            validateInvoiceForPayment(invoice);
            if (!invoice.customerId().equals(customer.getId())) {
                throw new IllegalArgumentException("Invoice " + invoice.invoiceNumber()
                        + " belongs to customer " + invoice.customerName()
                        + ", not " + customer.getName());
            }
            if (alloc.allocatedAmount().compareTo(invoice.balanceAmount()) > 0) {
                throw new IllegalStateException("Allocation amount (" + alloc.allocatedAmount()
                        + ") exceeds remaining balance (" + invoice.balanceAmount()
                        + ") on invoice " + invoice.invoiceNumber());
            }
            totalAllocated = totalAllocated.add(alloc.allocatedAmount());
        }

        if (totalAllocated.compareTo(request.amount()) > 0) {
            throw new IllegalStateException("Total allocated amount (" + totalAllocated
                    + ") exceeds receipt payment amount (" + request.amount() + ").");
        }

        BigDecimal unallocated = request.amount().subtract(totalAllocated)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.requireWritableBranch()
                : BranchReadScope.resolveReadBranchId();

        CustomerReceipt receipt = CustomerReceipt.multi(
                receiptNumber, customer.getId(), customer.getCode(), customer.getName(),
                request.amount(), unallocated, request.paymentMethod(), request.receiptDate(),
                resolveWritableFiscalYearId(null, request.receiptDate()), branchId, request.reference(), request.notes(),
                currentUser());
        receipt.assignScope(tenantId, companyId);

        for (ReceiptAllocationRequest alloc : request.allocations()) {
            SalesInvoiceResponse invoice = salesInvoiceService.getInvoiceById(tenantId, companyId, alloc.invoiceId());
            CustomerReceiptAllocation allocation = CustomerReceiptAllocation.of(
                    alloc.invoiceId(), invoice.invoiceNumber(), alloc.allocatedAmount(),
                    alloc.discountAmount(), alloc.notes());
            allocation.assignScope(tenantId, companyId);
            receipt.addAllocation(allocation);

            salesInvoiceService.recordPayment(tenantId, companyId, alloc.invoiceId(), alloc.allocatedAmount());
        }

        CustomerReceipt saved = receiptRepository.save(receipt);
        publishCustomerReceiptEvent(saved);
        return receiptMapper.toResponse(saved);
    }

    private CustomerReceiptResponse processPureAdvanceReceipt(Long tenantId, Long companyId,
                                                             CreateReceiptRequest request,
                                                             String receiptNumber) {
        if (request.customerId() == null) {
            throw new IllegalArgumentException("Customer ID is required when recording an advance receipt.");
        }
        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.customerId())
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + request.customerId()));

        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.requireWritableBranch()
                : BranchReadScope.resolveReadBranchId();

        CustomerReceipt receipt = CustomerReceipt.multi(
                receiptNumber, customer.getId(), customer.getCode(), customer.getName(),
                request.amount(), request.amount(), request.paymentMethod(), request.receiptDate(),
                resolveWritableFiscalYearId(null, request.receiptDate()), branchId, request.reference(), request.notes(),
                currentUser());
        receipt.assignScope(tenantId, companyId);

        CustomerReceipt saved = receiptRepository.save(receipt);
        publishCustomerReceiptEvent(saved);
        return receiptMapper.toResponse(saved);
    }

    private CustomerReceiptResponse processSingleInvoiceReceipt(Long tenantId, Long companyId,
                                                               CreateReceiptRequest request,
                                                               String receiptNumber) {
        SalesInvoiceResponse invoice = salesInvoiceService.getInvoiceById(tenantId, companyId, request.invoiceId());
        validateInvoiceForPayment(invoice);
        if (branchScopeGuard != null && invoice.branchId() != null) {
            branchScopeGuard.assertBranchAccess(invoice.branchId());
        }

        BigDecimal allocatedAmount;
        BigDecimal unallocatedAmount;

        if (request.amount().compareTo(invoice.balanceAmount()) > 0) {
            // Overpayment: settle the remaining balance in full, treat the surplus as an advance balance
            allocatedAmount = invoice.balanceAmount();
            unallocatedAmount = request.amount().subtract(invoice.balanceAmount())
                    .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        } else {
            allocatedAmount = request.amount();
            unallocatedAmount = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        }

        CustomerReceipt receipt = CustomerReceipt.posted(
                receiptNumber, invoice.id(), invoice.invoiceNumber(),
                invoice.customerId(), invoice.customerCode(), invoice.customerName(),
                request.amount(), request.paymentMethod(), request.receiptDate(),
                resolveWritableFiscalYearId(invoice.fiscalYearId(), request.receiptDate()),
                invoice.branchId(), request.reference(), request.notes(),
                currentUser());
        receipt.setUnallocatedAmount(unallocatedAmount);
        receipt.assignScope(tenantId, companyId);

        if (allocatedAmount.compareTo(BigDecimal.ZERO) > 0) {
            CustomerReceiptAllocation allocation = CustomerReceiptAllocation.of(
                    invoice.id(), invoice.invoiceNumber(), allocatedAmount, BigDecimal.ZERO, null);
            allocation.assignScope(tenantId, companyId);
            receipt.addAllocation(allocation);

            salesInvoiceService.recordPayment(tenantId, companyId, invoice.id(), allocatedAmount);
        }

        CustomerReceipt saved = receiptRepository.save(receipt);
        publishCustomerReceiptEvent(saved);
        return receiptMapper.toResponse(saved);
    }

    @Override
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_CREATE)
    public CustomerReceiptResponse applyAdvance(Long tenantId, Long companyId, ApplyCustomerAdvanceRequest request) {
        if (request.amountToApply() == null || request.amountToApply().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount to apply must be greater than zero.");
        }

        CustomerReceipt receipt = receiptRepository
                .findByTenantIdAndCompanyIdAndIdForUpdate(tenantId, companyId, request.advanceReceiptId())
                .orElseThrow(() -> new IllegalArgumentException("Customer receipt not found with ID: " + request.advanceReceiptId()));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Customer receipt " + receipt.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }
        resolveWritableFiscalYearId(receipt.getFiscalYearId(), null);

        if (receipt.getStatus() != ReceiptStatus.POSTED) {
            throw new IllegalStateException("Cannot apply advance from a " + receipt.getStatus() + " receipt.");
        }
        if (receipt.getUnallocatedAmount().compareTo(request.amountToApply()) < 0) {
            throw new IllegalStateException(String.format(
                    "Requested amount (%s) exceeds available advance balance (%s) on receipt %s.",
                    request.amountToApply(), receipt.getUnallocatedAmount(), receipt.getReceiptNumber()));
        }

        SalesInvoiceResponse invoice = salesInvoiceService.getInvoiceById(tenantId, companyId, request.salesInvoiceId());
        validateInvoiceForPayment(invoice);

        if (!receipt.getCustomerId().equals(invoice.customerId())) {
            throw new IllegalStateException("Invoice customer (" + invoice.customerName()
                    + ") does not match advance receipt customer (" + receipt.getCustomerName() + ").");
        }
        if (request.amountToApply().compareTo(invoice.balanceAmount()) > 0) {
            throw new IllegalStateException(String.format(
                    "Amount to apply (%s) exceeds remaining invoice balance (%s) on invoice %s.",
                    request.amountToApply(), invoice.balanceAmount(), invoice.invoiceNumber()));
        }

        receipt.reduceUnallocatedAmount(request.amountToApply());

        CustomerReceiptAllocation allocation = CustomerReceiptAllocation.of(
                invoice.id(), invoice.invoiceNumber(), request.amountToApply(),
                request.discountAmount(), request.notes());
        allocation.assignScope(tenantId, companyId);
        receipt.addAllocation(allocation);

        salesInvoiceService.recordPayment(tenantId, companyId, invoice.id(), request.amountToApply());

        CustomerReceipt saved = receiptRepository.save(receipt);
        publishCustomerReceiptEvent(saved);
        return receiptMapper.toResponse(saved);
    }

    private Long resolveWritableFiscalYearId(Long fallbackFiscalYearId, java.time.LocalDate receiptDate) {
        Long activeFiscalYearId = context.findFiscalYearId();
        Long fiscalYearId = (activeFiscalYearId != null && activeFiscalYearId > 0)
                ? activeFiscalYearId
                : fallbackFiscalYearId;
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, receiptDate);
        }
        return fiscalYearId;
    }

    private void validateInvoiceForPayment(SalesInvoiceResponse invoice) {
        if (invoice.status() == com.erp.business.sales.invoice.domain.SalesInvoiceStatus.DRAFT) {
            throw new IllegalStateException("Cannot record payment: Invoice " + invoice.invoiceNumber()
                    + " is in DRAFT status. It must be issued before customer payments can be recorded.");
        }
        if (invoice.status() == com.erp.business.sales.invoice.domain.SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Cannot record payment: Invoice " + invoice.invoiceNumber()
                    + " has been CANCELLED.");
        }
        if (invoice.status() == com.erp.business.sales.invoice.domain.SalesInvoiceStatus.PAID
                || invoice.balanceAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Invoice " + invoice.invoiceNumber()
                    + " is already fully paid (Balance: NPR 0.00).");
        }
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_VIEW)
    public CustomerReceiptResponse getReceiptById(Long tenantId, Long companyId, Long id) {
        return receiptMapper.toResponse(loadReceipt(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_VIEW)
    public CustomerReceiptResponse getReceiptByNumber(Long tenantId, Long companyId, String receiptNumber) {
        CustomerReceipt receipt = receiptRepository
                .findByTenantIdAndCompanyIdAndReceiptNumber(tenantId, companyId, receiptNumber)
                .orElseThrow(() -> new CustomerReceiptNotFoundException(
                        "Customer receipt not found with number: " + receiptNumber));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Customer receipt " + receipt.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }
        resolveWritableFiscalYearId(receipt.getFiscalYearId(), null);

        return receiptMapper.toResponse(receipt);
    }

    private Long resolveReadBranch() {
        return branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_VIEW)
    public Page<CustomerReceiptResponse> listReceipts(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return receiptRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                    .map(receiptMapper::toResponse);
        }
        return receiptRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(receiptMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_VIEW)
    public Page<CustomerReceiptResponse> listReceiptsByStatus(Long tenantId, Long companyId,
                                                             ReceiptStatus status, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return receiptRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                    .map(receiptMapper::toResponse);
        }
        return receiptRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, status, pageable)
                .map(receiptMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_VIEW)
    public Page<CustomerReceiptResponse> listReceiptsByInvoice(Long tenantId, Long companyId,
                                                              Long invoiceId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return receiptRepository.findByTenantIdAndCompanyIdAndInvoiceIdAndBranchOrNull(tenantId, companyId, invoiceId, selectedBranch, pageable)
                    .map(receiptMapper::toResponse);
        }
        return receiptRepository.findByTenantIdAndCompanyIdAndInvoiceId(tenantId, companyId, invoiceId, pageable)
                .map(receiptMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_VIEW)
    public Page<CustomerReceiptResponse> listReceiptsByCustomer(Long tenantId, Long companyId,
                                                               Long customerId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch, pageable)
                    .map(receiptMapper::toResponse);
        }
        return receiptRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId, pageable)
                .map(receiptMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_VIEW)
    public Page<CustomerReceiptResponse> searchReceipts(Long tenantId, Long companyId, String term, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return receiptRepository.searchByNumberAndBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                    .map(receiptMapper::toResponse);
        }
        return receiptRepository.searchByNumber(tenantId, companyId, term, pageable)
                .map(receiptMapper::toResponse);
    }

    @Override
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_CANCEL)
    public CustomerReceiptResponse cancelReceipt(Long tenantId, Long companyId, Long id,
                                                 ReceiptDecisionRequest request) {
        CustomerReceipt receipt = loadReceipt(tenantId, companyId, id);
        if (receipt.getStatus() == ReceiptStatus.CANCELLED) {
            throw new IllegalStateException("Customer receipt " + receipt.getReceiptNumber() + " is already cancelled.");
        }
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("A cancellation reason is required to cancel Customer receipt " + receipt.getReceiptNumber() + ".");
        }
        receipt.cancel(currentUser(), request.reason());
        CustomerReceipt saved = receiptRepository.save(receipt);

        // Reverse payments on allocated invoices
        if (saved.getAllocations() != null && !saved.getAllocations().isEmpty()) {
            for (CustomerReceiptAllocation alloc : saved.getAllocations()) {
                salesInvoiceService.reversePayment(tenantId, companyId, alloc.getSalesInvoiceId(), alloc.getAllocatedAmount());
            }
        } else if (saved.getInvoiceId() != null) {
            BigDecimal amountToReverse = saved.getAmount().subtract(saved.getUnallocatedAmount());
            if (amountToReverse.compareTo(BigDecimal.ZERO) > 0) {
                salesInvoiceService.reversePayment(tenantId, companyId, saved.getInvoiceId(), amountToReverse);
            }
        }

        return receiptMapper.toResponse(saved);
    }

    private CustomerReceipt loadReceipt(Long tenantId, Long companyId, Long id) {
        CustomerReceipt receipt = receiptRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new CustomerReceiptNotFoundException(
                        "Customer receipt not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Customer receipt " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }
        resolveWritableFiscalYearId(receipt.getFiscalYearId(), null);

        return receipt;
    }

    private String currentUser() {
        return context.getUserId();
    }

    private void publishCustomerReceiptEvent(CustomerReceipt saved) {
        if (eventPublisher == null || saved == null) return;
        List<CustomerReceiptPostedEvent.CustomerReceiptAllocationDetail> allocDetails = saved.getAllocations() != null
                ? saved.getAllocations().stream()
                    .map(a -> new CustomerReceiptPostedEvent.CustomerReceiptAllocationDetail(
                            a.getSalesInvoiceId(), a.getInvoiceNumber(), a.getAllocatedAmount()))
                    .toList()
                : java.util.Collections.emptyList();

        eventPublisher.publishEvent(new CustomerReceiptPostedEvent(
                saved.getTenantId(), saved.getCompanyId(), saved.getBranchId(), saved.getId(),
                saved.getReceiptNumber(), saved.getCustomerId(),
                saved.getCustomerName(), null,
                saved.getPaymentMethod() != null ? saved.getPaymentMethod().name() : "CASH",
                saved.getAmount(), saved.getUnallocatedAmount(),
                saved.getReference(), saved.getReceiptDate(),
                saved.getPostedAt() != null ? saved.getPostedAt() : java.time.Instant.now(),
                saved.getCreatedBy(), allocDetails
        ));
    }
}
