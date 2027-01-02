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
import com.erp.platform.shared.event.CustomerReceiptCancelledEvent;
import com.erp.platform.shared.event.CustomerAdvanceAppliedEvent;
import com.erp.platform.shared.event.PdcChequeBouncedEvent;
import com.erp.platform.shared.event.PdcChequeRecordedEvent;
import com.erp.business.sales.receipt.domain.PaymentMethod;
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

        if (request.paymentMethod() == PaymentMethod.CHEQUE && request.isPostDated() && request.chequeDate() == null) {
            throw new IllegalArgumentException("Cheque date is required for a post-dated cheque.");
        }
        if (request.paymentMethod() == PaymentMethod.CHEQUE && request.chequeDate() != null
                && request.chequeDate().isAfter(request.receiptDate())) {
            request = withAllocations(request, request.allocations(), false);
        }
        if (request.autoAllocate() && (request.allocations() == null || request.allocations().isEmpty())) {
            request = buildFifoAllocationRequest(tenantId, companyId, request);
        }

        // Case 1: Multi-invoice allocation provided
        if (request.allocations() != null && !request.allocations().isEmpty()) {
            return processMultiInvoiceReceipt(tenantId, companyId, request, periodKey);
        }

        // Case 2: Pure advance payment (no invoiceId and no allocations)
        if (request.invoiceId() == null) {
            return processPureAdvanceReceipt(tenantId, companyId, request, periodKey);
        }

        // Case 3: Single invoice payment (legacy / shortcut)
        return processSingleInvoiceReceipt(tenantId, companyId, request, periodKey);
    }

    private CustomerReceiptResponse processMultiInvoiceReceipt(Long tenantId, Long companyId,
                                                               CreateReceiptRequest request,
                                                               String periodKey) {
        Long customerId = request.customerId();
        SalesInvoiceResponse firstInvoice = salesInvoiceService.getInvoiceById(
                tenantId, companyId, request.allocations().get(0).invoiceId());
        if (customerId == null) {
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

        Long branchId = resolveWritableReceiptBranchId(companyId, firstInvoice.branchId());
        String receiptNumber = documentNumberService.nextNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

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

            if (!isPendingCheque(request)) {
                salesInvoiceService.recordPayment(tenantId, companyId, alloc.invoiceId(), alloc.allocatedAmount());
            }
        }

        markPendingIfNeeded(receipt, request);
        CustomerReceipt saved = receiptRepository.save(receipt);
        if (isPendingCheque(request)) {
            publishCustomerPdcRecordedEvent(saved);
        } else {
            publishCustomerReceiptEvent(saved);
        }
        return receiptMapper.toResponse(saved);
    }

    private CustomerReceiptResponse processPureAdvanceReceipt(Long tenantId, Long companyId,
                                                             CreateReceiptRequest request,
                                                             String periodKey) {
        if (request.customerId() == null) {
            throw new IllegalArgumentException("Customer ID is required when recording an advance receipt.");
        }
        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.customerId())
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + request.customerId()));

        Long branchId = resolveWritableReceiptBranchId(companyId, null);
        String receiptNumber = documentNumberService.nextNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

        CustomerReceipt receipt = CustomerReceipt.multi(
                receiptNumber, customer.getId(), customer.getCode(), customer.getName(),
                request.amount(), request.amount(), request.paymentMethod(), request.receiptDate(),
                resolveWritableFiscalYearId(null, request.receiptDate()), branchId, request.reference(), request.notes(),
                currentUser());
        receipt.assignScope(tenantId, companyId);

        markPendingIfNeeded(receipt, request);
        CustomerReceipt saved = receiptRepository.save(receipt);
        if (isPendingCheque(request)) {
            publishCustomerPdcRecordedEvent(saved);
        } else {
            publishCustomerReceiptEvent(saved);
        }
        return receiptMapper.toResponse(saved);
    }

    private CustomerReceiptResponse processSingleInvoiceReceipt(Long tenantId, Long companyId,
                                                               CreateReceiptRequest request,
                                                               String periodKey) {
        SalesInvoiceResponse invoice = salesInvoiceService.getInvoiceById(tenantId, companyId, request.invoiceId());
        validateInvoiceForPayment(invoice);
        Long branchId = resolveWritableReceiptBranchId(companyId, invoice.branchId());
        String receiptNumber = documentNumberService.nextNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, NUMBER_PREFIX);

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
                branchId, request.reference(), request.notes(),
                currentUser());
        receipt.setUnallocatedAmount(unallocatedAmount);
        receipt.assignScope(tenantId, companyId);

        if (allocatedAmount.compareTo(BigDecimal.ZERO) > 0) {
            CustomerReceiptAllocation allocation = CustomerReceiptAllocation.of(
                    invoice.id(), invoice.invoiceNumber(), allocatedAmount, BigDecimal.ZERO, null);
            allocation.assignScope(tenantId, companyId);
            receipt.addAllocation(allocation);

            if (!isPendingCheque(request)) {
                salesInvoiceService.recordPayment(tenantId, companyId, invoice.id(), allocatedAmount);
            }
        }

        markPendingIfNeeded(receipt, request);
        CustomerReceipt saved = receiptRepository.save(receipt);
        if (isPendingCheque(request)) {
            publishCustomerPdcRecordedEvent(saved);
        } else {
            publishCustomerReceiptEvent(saved);
        }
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
        resolveWritableFiscalYearId(receipt.getFiscalYearId(), java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu")));

        if (receipt.getStatus() != ReceiptStatus.POSTED) {
            throw new IllegalStateException("Cannot apply advance from a " + receipt.getStatus() + " receipt.");
        }
        if (receipt.getUnallocatedAmount().compareTo(request.amountToApply()) < 0) {
            throw new IllegalStateException(String.format(
                    "Requested amount (%s) exceeds available advance balance (%s) on receipt %s.",
                    request.amountToApply(), receipt.getUnallocatedAmount(), receipt.getReceiptNumber()));
        }

        if (request.autoAllocate()) {
            BigDecimal remaining = request.amountToApply().min(receipt.getUnallocatedAmount());
            List<SalesInvoiceResponse> open = salesInvoiceService.listOutstandingInvoices(tenantId, companyId).stream()
                    .filter(i -> receipt.getCustomerId().equals(i.customerId()))
                    .sorted(java.util.Comparator.comparing(SalesInvoiceResponse::dueDate,
                                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                            .thenComparing(SalesInvoiceResponse::invoiceDate,
                                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                            .thenComparing(SalesInvoiceResponse::id,
                                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                    .toList();
            BigDecimal applied = BigDecimal.ZERO;
            java.util.ArrayList<CustomerReceiptAllocation> newAllocations = new java.util.ArrayList<>();
            for (SalesInvoiceResponse openInvoice : open) {
                if (remaining.signum() <= 0) break;
                BigDecimal amount = remaining.min(openInvoice.balanceAmount());
                if (amount.signum() <= 0) continue;
                CustomerReceiptAllocation allocation = CustomerReceiptAllocation.of(
                        openInvoice.id(), openInvoice.invoiceNumber(), amount, BigDecimal.ZERO,
                        request.notes() != null ? request.notes() : "FIFO advance application");
                allocation.assignScope(tenantId, companyId);
                receipt.addAllocation(allocation);
                newAllocations.add(allocation);
                salesInvoiceService.recordPayment(tenantId, companyId, openInvoice.id(), amount);
                remaining = remaining.subtract(amount);
                applied = applied.add(amount);
            }
            if (applied.signum() == 0) throw new IllegalStateException("No open invoice balances are available for this customer.");
            receipt.reduceUnallocatedAmount(applied);
            CustomerReceipt saved = receiptRepository.save(receipt);
            if (eventPublisher != null) {
                for (CustomerReceiptAllocation allocation : newAllocations) {
                    eventPublisher.publishEvent(new CustomerAdvanceAppliedEvent(
                            saved.getTenantId(), saved.getCompanyId(), saved.getBranchId(), saved.getId(),
                            allocation.getId(), saved.getReceiptNumber(), saved.getCustomerId(),
                            saved.getCustomerName(), allocation.getAllocatedAmount(), java.time.LocalDate.now()));
                }
            }
            return receiptMapper.toResponse(saved);
        }
        if (request.salesInvoiceId() == null) throw new IllegalArgumentException("Sales invoice ID is required.");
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
        if (eventPublisher != null) eventPublisher.publishEvent(new CustomerAdvanceAppliedEvent(
                saved.getTenantId(), saved.getCompanyId(), saved.getBranchId(), saved.getId(),
                allocation.getId(), saved.getReceiptNumber(), saved.getCustomerId(), saved.getCustomerName(),
                request.amountToApply(), java.time.LocalDate.now()));
        return receiptMapper.toResponse(saved);
    }

    private boolean isPendingCheque(CreateReceiptRequest request) {
        return request.paymentMethod() == PaymentMethod.CHEQUE
                && (request.isPostDated() || (request.chequeDate() != null
                && request.chequeDate().isAfter(request.receiptDate())));
    }

    private void markPendingIfNeeded(CustomerReceipt receipt, CreateReceiptRequest request) {
        if (isPendingCheque(request)) receipt.markPendingClearance(request.chequeDate());
    }

    private CreateReceiptRequest withAllocations(CreateReceiptRequest r,
                                                  List<ReceiptAllocationRequest> allocations,
                                                  boolean autoAllocate) {
        return new CreateReceiptRequest(r.invoiceId(), r.customerId(), r.amount(), r.paymentMethod(),
                r.receiptDate(), r.reference(), r.notes(), allocations, autoAllocate, r.isPostDated(), r.chequeDate());
    }

    private CreateReceiptRequest buildFifoAllocationRequest(Long tenantId, Long companyId, CreateReceiptRequest request) {
        Long customerId = request.customerId();
        if (customerId == null && request.invoiceId() != null) {
            customerId = salesInvoiceService.getInvoiceById(tenantId, companyId, request.invoiceId()).customerId();
        }
        if (customerId == null) throw new IllegalArgumentException("Customer ID is required for FIFO allocation.");
        final Long targetCustomerId = customerId;
        List<SalesInvoiceResponse> open = salesInvoiceService.listOutstandingInvoices(tenantId, companyId).stream()
                .filter(i -> targetCustomerId.equals(i.customerId()))
                .sorted(java.util.Comparator.comparing(SalesInvoiceResponse::dueDate,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                        .thenComparing(SalesInvoiceResponse::invoiceDate,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                        .thenComparing(SalesInvoiceResponse::id,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
        BigDecimal remaining = request.amount();
        java.util.ArrayList<ReceiptAllocationRequest> allocations = new java.util.ArrayList<>();
        for (SalesInvoiceResponse invoice : open) {
            if (remaining.signum() <= 0) break;
            BigDecimal amount = remaining.min(invoice.balanceAmount());
            if (amount.signum() > 0) {
                allocations.add(new ReceiptAllocationRequest(invoice.id(), amount, BigDecimal.ZERO, "FIFO auto-allocation"));
                remaining = remaining.subtract(amount);
            }
        }
        return new CreateReceiptRequest(null, customerId, request.amount(), request.paymentMethod(),
                request.receiptDate(), request.reference(), request.notes(), allocations, false,
                request.isPostDated(), request.chequeDate());
    }

    private CustomerReceiptCancelledEvent cancelledEvent(CustomerReceipt receipt, String reason) {
        BigDecimal allocated = receipt.getAllocations() == null ? BigDecimal.ZERO
                : receipt.getAllocations().stream().map(CustomerReceiptAllocation::getAllocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CustomerReceiptCancelledEvent(receipt.getTenantId(), receipt.getCompanyId(), receipt.getBranchId(),
                receipt.getId(), receipt.getReceiptNumber(), receipt.getCustomerId(), receipt.getCustomerName(),
                receipt.getAmount(), allocated, receipt.getUnallocatedAmount(), null,
                receipt.getPaymentMethod().name(), receipt.getReceiptDate(), reason);
    }

    @Override
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_CANCEL)
    public CustomerReceiptResponse clearCheque(Long tenantId, Long companyId, Long receiptId) {
        CustomerReceipt receipt = receiptRepository.findByTenantIdAndCompanyIdAndIdForUpdate(tenantId, companyId, receiptId)
                .orElseThrow(() -> new CustomerReceiptNotFoundException("Customer receipt not found with ID: " + receiptId));
        assertReceiptBranchAccess(receipt);
        assertReceiptFiscalYearWritable(receipt);
        if (receipt.getStatus() != ReceiptStatus.PENDING_CLEARANCE
                && receipt.getStatus() != ReceiptStatus.DEPOSITED) {
            throw new IllegalStateException("Only a pending-clearance cheque can be cleared.");
        }
        receipt.clearCheque(currentUser());
        for (CustomerReceiptAllocation allocation : receipt.getAllocations()) {
            salesInvoiceService.recordPayment(tenantId, companyId, allocation.getSalesInvoiceId(), allocation.getAllocatedAmount());
        }
        CustomerReceipt saved = receiptRepository.save(receipt);
        publishCustomerReceiptEvent(saved);
        return receiptMapper.toResponse(saved);
    }

    @Override
    @RequiresPermission(CustomerReceiptPermissions.CUSTOMER_RECEIPT_CANCEL)
    public CustomerReceiptResponse bounceCheque(Long tenantId, Long companyId, Long receiptId, String reason) {
        CustomerReceipt receipt = receiptRepository.findByTenantIdAndCompanyIdAndIdForUpdate(tenantId, companyId, receiptId)
                .orElseThrow(() -> new CustomerReceiptNotFoundException("Customer receipt not found with ID: " + receiptId));
        assertReceiptBranchAccess(receipt);
        assertReceiptFiscalYearWritable(receipt);
        boolean wasPosted = receipt.getStatus() == ReceiptStatus.POSTED;
        receipt.bounceCheque(reason);
        if (wasPosted) {
            for (CustomerReceiptAllocation allocation : receipt.getAllocations()) {
                salesInvoiceService.reversePayment(tenantId, companyId, allocation.getSalesInvoiceId(), allocation.getAllocatedAmount());
            }
        }
        CustomerReceipt saved = receiptRepository.save(receipt);
        if (wasPosted && eventPublisher != null) {
            eventPublisher.publishEvent(cancelledEvent(saved, reason));
        } else if (!wasPosted && eventPublisher != null) {
            eventPublisher.publishEvent(new PdcChequeBouncedEvent(
                    saved.getTenantId(), saved.getCompanyId(), saved.getBranchId(), saved.getFiscalYearId(),
                    "CUSTOMER_RECEIPT", saved.getId(), saved.getReceiptNumber(),
                    saved.getReceiptDate(), java.math.BigDecimal.ZERO, reason, currentUser()
            ));
        }
        return receiptMapper.toResponse(saved);
    }

    private void assertReceiptFiscalYearWritable(CustomerReceipt receipt) {
        if (receipt == null) {
            return;
        }
        java.time.LocalDate effectiveDate = receipt.getReceiptDate();
        if (receipt.getFiscalYearId() != null && receipt.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(receipt.getFiscalYearId(), effectiveDate);
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, effectiveDate);
        }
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
    public Page<CustomerReceiptResponse> listReceipts(Long tenantId, Long companyId,
                                                      Long customerId, Long branchId,
                                                      boolean includeAllBranches, Pageable pageable) {
        if (customerId == null && branchId == null && !includeAllBranches) {
            return listReceipts(tenantId, companyId, pageable);
        }
        Long resolvedBranch;
        if (branchScopeGuard != null) {
            resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        } else if (includeAllBranches) {
            resolvedBranch = null;
        } else {
            resolvedBranch = branchId != null ? branchId : resolveReadBranch();
        }
        return receiptRepository.findByFiltersStrict(tenantId, companyId, customerId, resolvedBranch, pageable)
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
        assertReceiptFiscalYearWritable(receipt);
        if (receipt.getStatus() == ReceiptStatus.CANCELLED) {
            throw new IllegalStateException("Customer receipt " + receipt.getReceiptNumber() + " is already cancelled.");
        }
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("A cancellation reason is required to cancel Customer receipt " + receipt.getReceiptNumber() + ".");
        }
        boolean wasPosted = receipt.getStatus() == ReceiptStatus.POSTED;
        receipt.cancel(currentUser(), request.reason());
        CustomerReceipt saved = receiptRepository.save(receipt);

        // Only a posted receipt changed AR; a pending cheque never settled invoices.
        if (wasPosted && saved.getAllocations() != null && !saved.getAllocations().isEmpty()) {
            for (CustomerReceiptAllocation alloc : saved.getAllocations()) {
                salesInvoiceService.reversePayment(tenantId, companyId, alloc.getSalesInvoiceId(), alloc.getAllocatedAmount());
            }
        } else if (wasPosted && saved.getInvoiceId() != null) {
            BigDecimal amountToReverse = saved.getAmount().subtract(saved.getUnallocatedAmount());
            if (amountToReverse.compareTo(BigDecimal.ZERO) > 0) {
                salesInvoiceService.reversePayment(tenantId, companyId, saved.getInvoiceId(), amountToReverse);
            }
        }

        if (wasPosted && eventPublisher != null) eventPublisher.publishEvent(cancelledEvent(saved, request.reason()));
        return receiptMapper.toResponse(saved);
    }

    private void assertReceiptBranchAccess(CustomerReceipt receipt) {
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && receipt.getBranchId() != null
                && !selectedBranch.equals(receipt.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Customer receipt " + receipt.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && receipt.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(receipt.getBranchId());
        }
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

        return receipt;
    }

    private Long resolveWritableReceiptBranchId(Long companyId, Long candidateBranchId) {
        Long candidate = positiveOrNull(candidateBranchId);
        if (candidate != null) {
            if (branchScopeGuard != null) {
                branchScopeGuard.assertBranchAccess(candidate);
            }
            return candidate;
        }
        if (branchScopeGuard != null) {
            if (BranchContext.getBranchId() != null) {
                return branchScopeGuard.requireWritableBranch();
            }
            if (context != null) {
                Long resolved = positiveOrNull(context.resolveWritableBranchId(companyId, null));
                if (resolved != null) {
                    return resolved;
                }
            }
            return branchScopeGuard.requireWritableBranch();
        }
        Long resolved = context != null ? positiveOrNull(context.resolveWritableBranchId(companyId, null)) : null;
        if (resolved != null) {
            return resolved;
        }
        Long active = positiveOrNull(BranchReadScope.resolveReadBranchId());
        if (active != null) {
            return active;
        }
        throw new IllegalStateException("Branch context is missing; cannot create customer receipt without a valid branch");
    }

    private static Long positiveOrNull(Long value) {
        return (value != null && value > 0) ? value : null;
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
                saved.getTenantId(), saved.getCompanyId(), saved.getBranchId(), saved.getFiscalYearId(), saved.getId(),
                saved.getReceiptNumber(), saved.getCustomerId(),
                saved.getCustomerName(), null,
                saved.getPaymentMethod() != null ? saved.getPaymentMethod().name() : "CASH",
                saved.getAmount(), saved.getUnallocatedAmount(),
                saved.getReference(), saved.getReceiptDate(),
                saved.getPostedAt() != null ? saved.getPostedAt() : java.time.Instant.now(),
                saved.getCreatedBy(), allocDetails
        ));
    }

    private void publishCustomerPdcRecordedEvent(CustomerReceipt saved) {
        if (eventPublisher == null || saved == null) return;
        eventPublisher.publishEvent(new PdcChequeRecordedEvent(
                saved.getTenantId(),
                saved.getCompanyId(),
                saved.getBranchId(),
                saved.getFiscalYearId(),
                "RECEIVED",
                "CUSTOMER_RECEIPT",
                saved.getId(),
                saved.getReceiptNumber(),
                "CUSTOMER",
                saved.getCustomerId(),
                saved.getCustomerName(),
                saved.getReference() != null && !saved.getReference().isBlank()
                        ? saved.getReference().trim() : saved.getReceiptNumber(),
                saved.getChequeDate() != null ? saved.getChequeDate() : saved.getReceiptDate(),
                null,
                null,
                saved.getAmount(),
                saved.getUnallocatedAmount(),
                saved.getReceiptDate(),
                saved.getCreatedBy()
        ));
    }
}
