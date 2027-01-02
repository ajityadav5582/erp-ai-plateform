package com.erp.business.procurement.supplierpayment;

import com.erp.business.inventory.interfaces.supplier.SupplierService;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturn;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturnStatus;
import com.erp.business.procurement.purchasereturn.infrastructure.persistence.PurchaseReturnRepository;
import com.erp.business.procurement.shared.domain.DocumentSequence;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.business.procurement.supplierpayment.domain.SupplierPayment;
import com.erp.business.procurement.supplierpayment.domain.SupplierPaymentAllocation;
import com.erp.business.procurement.supplierpayment.domain.SupplierPaymentStatus;
import com.erp.business.procurement.supplierpayment.dto.ApplyAdvanceRequest;
import com.erp.business.procurement.supplierpayment.dto.CreatePaymentRequest;
import com.erp.business.procurement.supplierpayment.dto.PaymentAllocationRequest;
import com.erp.business.procurement.supplierpayment.dto.PaymentAllocationResponse;
import com.erp.business.procurement.supplierpayment.dto.SupplierBalanceSummaryResponse;
import com.erp.business.procurement.supplierpayment.dto.SupplierPaymentResponse;
import com.erp.business.procurement.supplierpayment.dto.SupplierStatementLineResponse;
import com.erp.business.procurement.supplierpayment.dto.SupplierStatementResponse;
import com.erp.business.procurement.supplierpayment.infrastructure.persistence.SupplierPaymentRepository;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.event.PdcChequeBouncedEvent;
import com.erp.platform.shared.event.PdcChequeRecordedEvent;
import com.erp.platform.shared.event.SupplierPaymentPostedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Records supplier payments and settles them against their invoices.
 *
 * <p><strong>Invoices are loaded under write locks in canonical order.</strong>
 * When settling multiple invoices, their IDs are sorted ascending before acquiring locks to
 * prevent database deadlocks. Two concurrent payments targeting overlapping sets of invoices
 * will always lock in the same sequence.
 *
 * <p><strong>The invoice is the single writer of the balance.</strong> This service does
 * not decrement anything itself; it asks each invoice to record its allocated payment
 * and lets the invoice re-derive both {@code paidAmount} and its status.
 */
@Service
@Slf4j
public class SupplierPaymentServiceImpl implements SupplierPaymentService {

    private static final String DOCUMENT_TYPE = "SUPPLIER_PAYMENT";
    private static final String PREFIX = "PAY-";
    private static final int NUMBER_WIDTH = 6;
    private static final int MONEY_SCALE = 4;

    private final SupplierPaymentRepository paymentRepository;
    private final PurchaseInvoiceRepository invoiceRepository;
    private final PurchaseReturnRepository purchaseReturnRepository;
    private final ProcurementDocumentSequenceRepository sequenceRepository;
    private final SupplierService supplierService;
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

    @Autowired
    public SupplierPaymentServiceImpl(SupplierPaymentRepository paymentRepository,
                                      PurchaseInvoiceRepository invoiceRepository,
                                      PurchaseReturnRepository purchaseReturnRepository,
                                      ProcurementDocumentSequenceRepository sequenceRepository,
                                      SupplierService supplierService,
                                      ApplicationEventPublisher events,
                                      BusinessContextAccessor context) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.purchaseReturnRepository = purchaseReturnRepository;
        this.sequenceRepository = sequenceRepository;
        this.supplierService = supplierService;
        this.events = events;
        this.context = java.util.Objects.requireNonNull(context, "BusinessContextAccessor is required");
    }

    public SupplierPaymentServiceImpl(SupplierPaymentRepository paymentRepository,
                                      PurchaseInvoiceRepository invoiceRepository,
                                      PurchaseReturnRepository purchaseReturnRepository,
                                      ProcurementDocumentSequenceRepository sequenceRepository,
                                      SupplierService supplierService,
                                      BusinessContextAccessor context) {
        this(paymentRepository, invoiceRepository, purchaseReturnRepository, sequenceRepository, supplierService, null, context);
    }

    @Override
    @Transactional
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_CREATE)
    public SupplierPaymentResponse pay(Long tenantId, Long companyId,
                                       CreatePaymentRequest request, String actor) {

        if (tenantId == null || companyId == null) {
            throw new ValidationException("A tenant and company scope are required");
        }
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new ValidationException("Payment amount must be greater than zero");
        }
        if (request.paymentMethod() == null) {
            throw new ValidationException("A payment method is required");
        }
        if (request.paymentMethod() == com.erp.business.procurement.supplierpayment.domain.PaymentMethod.PDC_CHEQUE && request.chequeDate() == null) {
            throw new ValidationException("Cheque date is required for a post-dated cheque");
        }

        boolean hasAllocations = request.allocations() != null && !request.allocations().isEmpty();

        if (hasAllocations) {
            return payMultiInvoice(tenantId, companyId, request, actor);
        } else if (request.purchaseInvoiceId() != null) {
            return paySingleInvoice(tenantId, companyId, request, actor);
        } else if (request.supplierId() != null) {
            return payAdvance(tenantId, companyId, request, actor);
        } else {
            throw new ValidationException("A supplier or purchase invoice is required to record a payment");
        }
    }

    /**
     * Advance payment flow (money paid upfront without invoice allocations).
     */
    private SupplierPaymentResponse payAdvance(Long tenantId, Long companyId,
                                               CreatePaymentRequest request, String actor) {
        SupplierService.SupplierResponse supplier = supplierService.findById(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier " + request.supplierId() + " was not found"));

        // An advance is branch-scoped: require a writable branch and stamp it so the
        // advance is only visible/allocatable within the branch that paid it.
        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.requireWritableBranch()
                : BranchReadScope.resolveReadBranchId();

        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();
        String paymentNumber = allocateNumber(tenantId, companyId, branchId, paymentDate);

        Long fiscalYearId = BusinessContextAccessor.resolveWritableFiscalYear(context, paymentDate);
        SupplierPayment payment = SupplierPayment.postMultiInvoice(
                paymentNumber,
                paymentDate,
                request.amount(),
                request.amount(), // 100% advance credit
                request.paymentMethod(),
                request.referenceNo(),
                request.paidFrom(),
                supplier.getId(),
                supplier.getCode(),
                supplier.getName(),
                "NPR",
                branchId,
                fiscalYearId,
                request.notes() != null && !request.notes().isBlank()
                        ? request.notes().trim()
                        : "Supplier advance payment",
                actor
        );
        payment.assignScope(tenantId, companyId);
        if (request.paymentMethod() == com.erp.business.procurement.supplierpayment.domain.PaymentMethod.PDC_CHEQUE) payment.markPendingClearance(request.chequeDate());
        SupplierPayment saved = paymentRepository.saveAndFlush(payment);
        if (saved.getStatus() == SupplierPaymentStatus.POSTED) {
            publishSupplierPaymentEvent(saved);
        } else if (saved.getStatus() == SupplierPaymentStatus.PENDING_CLEARANCE) {
            publishSupplierPdcRecordedEvent(saved);
        }
        return toResponse(saved);
    }

    /**
     * Legacy & quick single-invoice settlement flow.
     */
    private SupplierPaymentResponse paySingleInvoice(Long tenantId, Long companyId,
                                                     CreatePaymentRequest request, String actor) {
        PurchaseInvoice invoice = invoiceRepository
                .findByIdForUpdate(tenantId, companyId, request.purchaseInvoiceId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Purchase invoice " + request.purchaseInvoiceId() + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && invoice.getBranchId() != null
                && !selectedBranch.equals(invoice.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Purchase invoice " + request.purchaseInvoiceId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && invoice.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(invoice.getBranchId());
        }

        try {
            invoice.recordPayment(request.amount());
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new ValidationException(ex.getMessage());
        }

        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();

        SupplierPayment payment = SupplierPayment.post(
                allocateNumber(tenantId, companyId, invoice.getBranchId(), paymentDate),
                paymentDate,
                request.amount(),
                request.paymentMethod(),
                request.referenceNo(),
                request.paidFrom(),
                invoice,
                request.notes(),
                actor);
        payment.assignScope(tenantId, companyId);
        if (payment.getAllocations() != null) {
            for (SupplierPaymentAllocation allocation : payment.getAllocations()) {
                allocation.assignScope(tenantId, companyId);
            }
        }
        Long activeFiscalYearId = BusinessContextAccessor.resolveWritableFiscalYear(context, paymentDate);
        payment.assignFiscalYear(activeFiscalYearId);
        if (request.paymentMethod() == com.erp.business.procurement.supplierpayment.domain.PaymentMethod.PDC_CHEQUE) payment.markPendingClearance(request.chequeDate());

        invoiceRepository.saveAndFlush(invoice);
        SupplierPayment saved = paymentRepository.saveAndFlush(payment);
        if (saved.getStatus() == SupplierPaymentStatus.POSTED) {
            publishSupplierPaymentEvent(saved);
        } else if (saved.getStatus() == SupplierPaymentStatus.PENDING_CLEARANCE) {
            publishSupplierPdcRecordedEvent(saved);
        }
        return toResponse(saved);
    }

    /**
     * Multi-invoice settlement flow with deadlock-free canonical lock ordering.
     */
    private SupplierPaymentResponse payMultiInvoice(Long tenantId, Long companyId,
                                                    CreatePaymentRequest request, String actor) {
        List<PaymentAllocationRequest> allocationRequests = request.allocations();

        // 1. Guard against duplicate invoice allocation lines
        Set<Long> seenInvoiceIds = new HashSet<>();
        for (PaymentAllocationRequest allocReq : allocationRequests) {
            if (allocReq.purchaseInvoiceId() == null) {
                throw new ValidationException("Each allocation must specify a purchase invoice ID");
            }
            if (!seenInvoiceIds.add(allocReq.purchaseInvoiceId())) {
                throw new ValidationException("Duplicate invoice allocation for invoice ID " + allocReq.purchaseInvoiceId());
            }
        }

        // 2. Canonical lock ordering: sort invoice IDs ascending to avoid deadlocks
        List<Long> sortedInvoiceIds = allocationRequests.stream()
                .map(PaymentAllocationRequest::purchaseInvoiceId)
                .sorted()
                .toList();

        List<PurchaseInvoice> lockedInvoices = invoiceRepository
                .findAllByIdForUpdate(tenantId, companyId, sortedInvoiceIds);

        Map<Long, PurchaseInvoice> invoiceMap = lockedInvoices.stream()
                .collect(Collectors.toMap(PurchaseInvoice::getId, Function.identity()));

        // Ensure all target invoices exist
        for (Long invoiceId : sortedInvoiceIds) {
            if (!invoiceMap.containsKey(invoiceId)) {
                throw new ResourceNotFoundException("Purchase invoice " + invoiceId + " was not found");
            }
        }

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        for (PurchaseInvoice inv : lockedInvoices) {
            if (selectedBranch != null && inv.getBranchId() != null
                    && !selectedBranch.equals(inv.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Purchase invoice " + inv.getId() + " does not belong to branch " + selectedBranch);
            }
            if (branchScopeGuard != null && inv.getBranchId() != null) {
                branchScopeGuard.assertBranchAccess(inv.getBranchId());
            }
        }

        // 3. Validate supplier consistency
        PurchaseInvoice firstInvoice = lockedInvoices.get(0);
        Long supplierId = request.supplierId() != null ? request.supplierId() : firstInvoice.getSupplierId();
        String supplierCode = firstInvoice.getSupplierCode();
        String supplierName = firstInvoice.getSupplierName();
        String currency = firstInvoice.getCurrency();
        Long branchId = firstInvoice.getBranchId();
        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();
        Long fiscalYearId = BusinessContextAccessor.resolveWritableFiscalYear(context, paymentDate);

        for (PurchaseInvoice inv : lockedInvoices) {
            if (!supplierId.equals(inv.getSupplierId())) {
                throw new ValidationException("Invoice " + inv.getInvoiceNumber()
                        + " does not belong to the selected supplier");
            }
            if (!currency.equalsIgnoreCase(inv.getCurrency())) {
                throw new ValidationException("Cannot settle invoices in different currencies within one payment: expected "
                        + currency + ", got " + inv.getCurrency() + " for invoice " + inv.getInvoiceNumber());
            }
        }

        // 4. Validate and apply allocations to each invoice
        BigDecimal totalAllocated = BigDecimal.ZERO;
        for (PaymentAllocationRequest allocReq : allocationRequests) {
            PurchaseInvoice invoice = invoiceMap.get(allocReq.purchaseInvoiceId());
            BigDecimal allocAmount = allocReq.allocatedAmount();

            if (allocAmount == null || allocAmount.signum() <= 0) {
                throw new ValidationException("Allocated amount for invoice "
                        + invoice.getInvoiceNumber() + " must be greater than zero");
            }

            try {
                invoice.recordPayment(allocAmount);
            } catch (IllegalStateException | IllegalArgumentException ex) {
                throw new ValidationException("Invoice " + invoice.getInvoiceNumber() + ": " + ex.getMessage());
            }

            totalAllocated = totalAllocated.add(allocAmount);
        }

        // 5. Total payment must be >= total allocated
        if (request.amount().compareTo(totalAllocated) < 0) {
            throw new ValidationException(String.format(
                    "Total payment amount (%s) cannot be less than total allocated to invoices (%s)",
                    request.amount(), totalAllocated));
        }

        BigDecimal unallocatedAmount = request.amount().subtract(totalAllocated)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        SupplierPayment payment = SupplierPayment.postMultiInvoice(
                allocateNumber(tenantId, companyId, branchId, paymentDate),
                paymentDate,
                request.amount(),
                unallocatedAmount,
                request.paymentMethod(),
                request.referenceNo(),
                request.paidFrom(),
                supplierId,
                supplierCode,
                supplierName,
                currency,
                branchId,
                fiscalYearId,
                request.notes(),
                actor
        );
        payment.assignScope(tenantId, companyId);
        if (request.paymentMethod() == com.erp.business.procurement.supplierpayment.domain.PaymentMethod.PDC_CHEQUE) payment.markPendingClearance(request.chequeDate());

        for (PaymentAllocationRequest allocReq : allocationRequests) {
            PurchaseInvoice invoice = invoiceMap.get(allocReq.purchaseInvoiceId());
            SupplierPaymentAllocation allocation = SupplierPaymentAllocation.of(
                    payment,
                    invoice.getId(),
                    invoice.getInvoiceNumber(),
                    allocReq.allocatedAmount(),
                    allocReq.discountAmount(),
                    allocReq.notes()
            );
            allocation.assignScope(tenantId, companyId);
            payment.addAllocation(allocation);
        }

        // Save all updated invoices and the payment
        invoiceRepository.saveAllAndFlush(lockedInvoices);
        SupplierPayment saved = paymentRepository.saveAndFlush(payment);
        if (saved.getStatus() == SupplierPaymentStatus.POSTED) {
            publishSupplierPaymentEvent(saved);
        } else if (saved.getStatus() == SupplierPaymentStatus.PENDING_CLEARANCE) {
            publishSupplierPdcRecordedEvent(saved);
        }
        return toResponse(saved);
    }

    private void assertPaymentFiscalYearWritable(SupplierPayment payment) {
        if (context == null || payment == null) {
            return;
        }
        if (payment.getFiscalYearId() != null && payment.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(payment.getFiscalYearId(), payment.getPaymentDate());
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, payment.getPaymentDate());
        }
    }

    private void assertInvoiceFiscalYearWritable(PurchaseInvoice invoice) {
        if (context == null || invoice == null) {
            return;
        }
        if (invoice.getFiscalYearId() != null && invoice.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(invoice.getFiscalYearId(), invoice.getInvoiceDate());
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, invoice.getInvoiceDate());
        }
    }

    @Override
    @Transactional
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_CREATE)
    public SupplierPaymentResponse clearCheque(Long tenantId, Long companyId, Long id, String actor) {
        Long branchId = requireReadBranch();
        SupplierPayment payment = paymentRepository.findByIdForUpdate(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier payment " + id + " was not found"));
        assertPaymentBranchAccess(payment, branchId);
        assertPaymentFiscalYearWritable(payment);
        try { payment.clearCheque(actor); }
        catch (IllegalStateException ex) { throw new ValidationException(ex.getMessage()); }
        SupplierPayment saved = paymentRepository.saveAndFlush(payment);
        publishSupplierPaymentEvent(saved);
        return toResponse(saved);
    }

    @Override
    @Transactional
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_CREATE)
    public SupplierPaymentResponse bounceCheque(Long tenantId, Long companyId, Long id, String reason) {
        Long branchId = requireReadBranch();
        SupplierPayment payment = paymentRepository.findByIdForUpdate(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier payment " + id + " was not found"));
        assertPaymentBranchAccess(payment, branchId);
        assertPaymentFiscalYearWritable(payment);
        if (reason == null || reason.isBlank()) throw new ValidationException("A bounce reason is required");
        List<SupplierPaymentAllocation> allocations = payment.getAllocations() != null ? payment.getAllocations() : List.of();
        if (allocations.isEmpty() && payment.getPurchaseInvoiceId() != null) {
            PurchaseInvoice invoice = invoiceRepository.findByIdForUpdate(tenantId, companyId, payment.getPurchaseInvoiceId())
                    .orElseThrow(() -> new ResourceNotFoundException("Purchase invoice was not found"));
            invoice.reversePayment(payment.getAmount());
            invoiceRepository.saveAndFlush(invoice);
        } else {
            for (SupplierPaymentAllocation allocation : allocations.stream().sorted(java.util.Comparator.comparing(SupplierPaymentAllocation::getPurchaseInvoiceId)).toList()) {
                PurchaseInvoice invoice = invoiceRepository.findByIdForUpdate(tenantId, companyId, allocation.getPurchaseInvoiceId())
                        .orElseThrow(() -> new ResourceNotFoundException("Purchase invoice " + allocation.getPurchaseInvoiceId() + " was not found"));
                invoice.reversePayment(allocation.getAllocatedAmount());
                invoiceRepository.saveAndFlush(invoice);
            }
        }
        try { payment.bounceCheque(reason); }
        catch (IllegalStateException | IllegalArgumentException ex) { throw new ValidationException(ex.getMessage()); }
        SupplierPayment saved = paymentRepository.saveAndFlush(payment);
        if (events != null) {
            events.publishEvent(new PdcChequeBouncedEvent(
                    saved.getTenantId(), saved.getCompanyId(), saved.getBranchId(), saved.getFiscalYearId(),
                    "SUPPLIER_PAYMENT", saved.getId(), saved.getPaymentNumber(),
                    saved.getPaymentDate(), BigDecimal.ZERO, reason, saved.getCreatedBy()
            ));
        }
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_VIEW)
    public SupplierPaymentResponse getById(Long tenantId, Long companyId, Long id) {
        SupplierPayment payment = paymentRepository
                .findWithAllocationsById(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier payment " + id + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && payment.getBranchId() != null
                && !selectedBranch.equals(payment.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Supplier payment " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && payment.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(payment.getBranchId());
        }

        return toResponse(payment);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_VIEW)
    public Page<SupplierPaymentResponse> findAll(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return paymentRepository.findInScopeByBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                    .map(this::toResponse);
        }
        return paymentRepository.findInScope(tenantId, companyId, pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_VIEW)
    public Page<SupplierPaymentResponse> findByInvoice(Long tenantId, Long companyId, Long invoiceId,
                                                      Pageable pageable) {
        PurchaseInvoice invoice = invoiceRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Purchase invoice " + invoiceId + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && invoice.getBranchId() != null
                && !selectedBranch.equals(invoice.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Purchase invoice " + invoiceId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && invoice.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(invoice.getBranchId());
        }

        Long selectedBranch2 = BranchReadScope.resolveReadBranchId();
        if (selectedBranch2 != null) {
            return paymentRepository.findByInvoiceAndBranchOrNull(tenantId, companyId, invoiceId, selectedBranch2, pageable)
                    .map(this::toResponse);
        }
        return paymentRepository.findByInvoice(tenantId, companyId, invoiceId, pageable)
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_VIEW)
    public List<SupplierPaymentResponse> findAvailableAdvances(Long tenantId, Long companyId, Long supplierId) {
        if (tenantId == null || companyId == null || supplierId == null) {
            return Collections.emptyList();
        }
        Long selectedBranch = requireReadBranch();
        return paymentRepository.findAvailableAdvancesByBranchOrNull(tenantId, companyId, supplierId, selectedBranch)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_CREATE)
    public com.erp.business.procurement.supplierpayment.dto.SupplierAdvanceApplicationResponse applyAdvanceFifo(
            Long tenantId, Long companyId,
            com.erp.business.procurement.supplierpayment.dto.ApplyAdvanceFifoRequest request, String actor) {
        if (tenantId == null || companyId == null) throw new ValidationException("Tenant and company scope are required");
        Long branchId = requireReadBranch();
        PurchaseInvoice invoice = invoiceRepository.findByIdForUpdate(tenantId, companyId, request.purchaseInvoiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Purchase invoice " + request.purchaseInvoiceId() + " was not found"));
        if (!request.supplierId().equals(invoice.getSupplierId())) throw new ValidationException("Selected supplier does not own this purchase invoice");
        if (invoice.getBranchId() != null && !invoice.getBranchId().equals(branchId)) throw new UnauthorizedBranchAccessException("Purchase invoice is outside the selected branch");
        if (branchScopeGuard != null && invoice.getBranchId() != null) branchScopeGuard.assertBranchAccess(invoice.getBranchId());
        assertInvoiceFiscalYearWritable(invoice);

        List<SupplierPayment> advances = paymentRepository.findAvailableAdvancesForUpdate(tenantId, companyId, request.supplierId(), branchId);
        BigDecimal remaining = invoice.getBalanceAmount() != null ? invoice.getBalanceAmount() : BigDecimal.ZERO;
        BigDecimal applied = BigDecimal.ZERO;
        List<com.erp.business.procurement.supplierpayment.dto.SupplierAdvanceApplicationResponse.AppliedAdvance> appliedLines = new ArrayList<>();
        for (SupplierPayment advance : advances) {
            if (remaining.signum() <= 0) break;
            if (!invoice.getCurrency().equalsIgnoreCase(advance.getCurrency())) continue;
            if (advance.getBranchId() != null && !advance.getBranchId().equals(branchId)) continue;
            BigDecimal available = advance.getUnallocatedAmount() != null ? advance.getUnallocatedAmount() : BigDecimal.ZERO;
            BigDecimal amount = available.min(remaining);
            if (amount.signum() <= 0) continue;
            invoice.recordPayment(amount);
            advance.deductUnallocated(amount);
            SupplierPaymentAllocation allocation = SupplierPaymentAllocation.of(
                    advance, invoice.getId(), invoice.getInvoiceNumber(), amount,
                    BigDecimal.ZERO, "FIFO advance credit applied to invoice " + invoice.getInvoiceNumber());
            allocation.assignScope(tenantId, companyId);
            advance.addAllocation(allocation);
            paymentRepository.saveAndFlush(advance);
            appliedLines.add(new com.erp.business.procurement.supplierpayment.dto.SupplierAdvanceApplicationResponse.AppliedAdvance(advance.getPaymentNumber(), amount));
            applied = applied.add(amount);
            remaining = remaining.subtract(amount);
        }
        if (applied.signum() == 0) throw new ValidationException("No available supplier advance credit can be applied to this invoice");
        invoiceRepository.saveAndFlush(invoice);
        return new com.erp.business.procurement.supplierpayment.dto.SupplierAdvanceApplicationResponse(
                invoice.getInvoiceNumber(), applied, invoice.getBalanceAmount(), invoice.getStatus(), appliedLines);
    }

    @Override
    @Transactional
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_CREATE)
    public SupplierPaymentResponse applyAdvance(Long tenantId, Long companyId,
                                                ApplyAdvanceRequest request, String actor) {
        if (tenantId == null || companyId == null) {
            throw new ValidationException("A tenant and company scope are required");
        }
        if (request.amountToApply() == null || request.amountToApply().signum() <= 0) {
            throw new ValidationException("Amount to apply must be greater than zero");
        }

        SupplierPayment payment = paymentRepository
                .findByIdForUpdate(tenantId, companyId, request.advancePaymentId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Advance payment " + request.advancePaymentId() + " was not found"));

        if (payment.getStatus() != SupplierPaymentStatus.POSTED) {
            throw new ValidationException("Cannot apply advance from a " + payment.getStatus() + " payment");
        }

        if (payment.getUnallocatedAmount().compareTo(request.amountToApply()) < 0) {
            throw new ValidationException(String.format(
                    "Requested amount (%s) exceeds available advance balance (%s)",
                    request.amountToApply(), payment.getUnallocatedAmount()));
        }

        PurchaseInvoice invoice = invoiceRepository
                .findByIdForUpdate(tenantId, companyId, request.purchaseInvoiceId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Purchase invoice " + request.purchaseInvoiceId() + " was not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null) {
            if (payment.getBranchId() != null && !selectedBranch.equals(payment.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Advance payment " + payment.getId() + " does not belong to branch " + selectedBranch);
            }
            if (invoice.getBranchId() != null && !selectedBranch.equals(invoice.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Purchase invoice " + request.purchaseInvoiceId() + " does not belong to branch " + selectedBranch);
            }
        }
        if (branchScopeGuard != null) {
            if (payment.getBranchId() != null) {
                branchScopeGuard.assertBranchAccess(payment.getBranchId());
            }
            if (invoice.getBranchId() != null) {
                branchScopeGuard.assertBranchAccess(invoice.getBranchId());
            }
        }

        assertInvoiceFiscalYearWritable(invoice);
        if (!payment.getSupplierId().equals(invoice.getSupplierId())) {
            throw new ValidationException(String.format(
                    "Advance payment belongs to supplier %s but invoice belongs to supplier %s",
                    payment.getSupplierName(), invoice.getSupplierName()));
        }

        if (!payment.getCurrency().equalsIgnoreCase(invoice.getCurrency())) {
            throw new ValidationException(String.format(
                    "Currency mismatch: advance is in %s but invoice is in %s",
                    payment.getCurrency(), invoice.getCurrency()));
        }

        try {
            invoice.recordPayment(request.amountToApply());
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new ValidationException("Invoice " + invoice.getInvoiceNumber() + ": " + ex.getMessage());
        }

        payment.deductUnallocated(request.amountToApply());

        SupplierPaymentAllocation allocation = SupplierPaymentAllocation.of(
                payment,
                invoice.getId(),
                invoice.getInvoiceNumber(),
                request.amountToApply(),
                BigDecimal.ZERO,
                request.notes() != null && !request.notes().isBlank()
                        ? request.notes().trim()
                        : "Advance credit applied to invoice " + invoice.getInvoiceNumber()
        );
        allocation.assignScope(tenantId, companyId);
        payment.addAllocation(allocation);

        invoiceRepository.saveAndFlush(invoice);
        SupplierPayment saved = paymentRepository.saveAndFlush(payment);
        publishSupplierPaymentEvent(saved);
        return toResponse(saved);
    }

    /**
     * Allocates the next payment number for the payment's own fiscal period, taking the same
     * pessimistic write lock the other document sequences use.
     */
    private String allocateNumber(Long tenantId, Long companyId, Long branchId, LocalDate paymentDate) {
        String periodKey = fiscalPeriodKey(paymentDate);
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
            throw new IllegalStateException("Branch context is missing; cannot allocate supplier payment sequence");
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
     * Fiscal-year period key, matching the other document series so all of them reset at
     * the same boundary.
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
        Long highest = paymentRepository.findHighestIssuedNumber(
                tenantId, companyId, PREFIX, PREFIX.length());
        return highest == null ? 0L : highest;
    }

    private SupplierPaymentResponse toResponse(SupplierPayment payment) {
        List<PaymentAllocationResponse> allocationResponses = new ArrayList<>();
        if (payment.getAllocations() != null) {
            for (SupplierPaymentAllocation a : payment.getAllocations()) {
                allocationResponses.add(new PaymentAllocationResponse(
                        a.getId(),
                        a.getPurchaseInvoiceId(),
                        a.getInvoiceNumber(),
                        a.getAllocatedAmount(),
                        a.getDiscountAmount(),
                        a.getNotes()
                ));
            }
        }

        return new SupplierPaymentResponse(
                payment.getId(),
                payment.getPaymentNumber(),
                payment.getTenantId(),
                payment.getCompanyId(),
                payment.getBranchId(),
                payment.getFiscalYearId(),
                payment.getPurchaseInvoiceId(),
                payment.getInvoiceNumber(),
                payment.getPaymentDate(),
                payment.getSupplierId(),
                payment.getSupplierCode(),
                payment.getSupplierName(),
                payment.getAmount(),
                payment.getUnallocatedAmount(),
                payment.getCurrency(),
                payment.getPaymentMethod(),
                payment.getReferenceNo(),
                payment.getPaidFrom(),
                payment.getStatus(),
                payment.getNotes(),
                payment.getPostedAt(),
                payment.getPostedBy(),
                payment.getCancellationReason(),
                payment.getCreatedAt(),
                allocationResponses,
                payment.getChequeDate(),
                payment.getBounceReason());
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_VIEW)
    public SupplierBalanceSummaryResponse getSupplierBalanceSummary(Long tenantId, Long companyId, Long supplierId) {
        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        if (supplierId == null) {
            throw new ValidationException("Supplier ID is required");
        }

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        List<PurchaseInvoice> unpaidInvoices;
        if (selectedBranch != null) {
            unpaidInvoices = invoiceRepository.findOutstandingBySupplierAndBranchOrNull(
                    tenantId, companyId, supplierId, selectedBranch, Pageable.unpaged()).getContent();
        } else {
            unpaidInvoices = invoiceRepository.findOutstandingBySupplier(
                    tenantId, companyId, supplierId, Pageable.unpaged()).getContent();
        }

        BigDecimal totalOutstandingPayable = unpaidInvoices.stream()
                .map(PurchaseInvoice::getBalanceAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<SupplierPayment> advances;
        if (selectedBranch != null) {
            advances = paymentRepository.findAvailableAdvancesByBranchOrNull(
                    tenantId, companyId, supplierId, selectedBranch);
        } else {
            advances = paymentRepository.findAvailableAdvances(tenantId, companyId, supplierId);
        }

        BigDecimal totalAvailableAdvance = advances.stream()
                .map(SupplierPayment::getUnallocatedAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String currency = !unpaidInvoices.isEmpty()
                ? unpaidInvoices.get(0).getCurrency()
                : (!advances.isEmpty() ? advances.get(0).getCurrency() : "NPR");

        return new SupplierBalanceSummaryResponse(
                supplierId,
                totalOutstandingPayable,
                totalAvailableAdvance,
                unpaidInvoices.size(),
                advances.size(),
                currency
        );
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(ProcurementPermissions.SUPPLIER_PAYMENT_VIEW)
    public SupplierStatementResponse getSupplierStatement(Long tenantId, Long companyId, Long supplierId,
                                                          LocalDate fromDate, LocalDate toDate) {
        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        if (supplierId == null) {
            throw new ValidationException("Supplier ID is required");
        }

        SupplierService.SupplierResponse supplier = supplierService.findById(supplierId)
                .orElseThrow(() -> new ValidationException("Supplier not found: " + supplierId));

        // 1. Fetch all financial records for this supplier
        List<PurchaseInvoice> invoices = invoiceRepository.findByTenantIdAndCompanyIdAndSupplierId(
                tenantId, companyId, supplierId);
        List<SupplierPayment> payments = paymentRepository.findByTenantIdAndCompanyIdAndSupplierId(
                tenantId, companyId, supplierId);
        List<PurchaseReturn> returns = purchaseReturnRepository.findByTenantIdAndCompanyIdAndSupplierId(
                tenantId, companyId, supplierId);

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null) {
            invoices = invoices.stream()
                    .filter(inv -> inv.getBranchId() == null || selectedBranch.equals(inv.getBranchId()))
                    .toList();
            payments = payments.stream()
                    .filter(pay -> pay.getBranchId() == null || selectedBranch.equals(pay.getBranchId()))
                    .toList();
            returns = returns.stream()
                    .filter(ret -> ret.getBranchId() == null || selectedBranch.equals(ret.getBranchId()))
                    .toList();
        }

        // 2. Build flat list of all entries with date for sorting
        record RawEntry(LocalDate date, String type, Long id, String docNo, String refNo, String desc,
                        BigDecimal debit, BigDecimal credit) {}

        List<RawEntry> allEntries = new ArrayList<>();

        for (PurchaseInvoice inv : invoices) {
            if (inv.getStatus() == PurchaseInvoiceStatus.CANCELLED) {
                continue;
            }
            LocalDate d = inv.getInvoiceDate() != null ? inv.getInvoiceDate() : inv.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            BigDecimal amount = inv.getNetPayableAmount() != null ? inv.getNetPayableAmount() : inv.getTotalAmount();
            String desc = "Purchase Invoice" + (inv.getPoNumber() != null ? " (PO: " + inv.getPoNumber() + ")" : "");
            allEntries.add(new RawEntry(d, "INVOICE", inv.getId(), inv.getInvoiceNumber(), inv.getInvoiceNumber(), desc, BigDecimal.ZERO, amount));
        }

        for (SupplierPayment pay : payments) {
            if (pay.getStatus() == SupplierPaymentStatus.CANCELLED) {
                continue;
            }
            LocalDate d = pay.getPaymentDate() != null ? pay.getPaymentDate() : pay.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            String desc = "Supplier Payment (" + pay.getPaymentMethod() + (pay.getPaidFrom() != null ? " via " + pay.getPaidFrom() : "") + ")";
            allEntries.add(new RawEntry(d, "PAYMENT", pay.getId(), pay.getPaymentNumber(), pay.getReferenceNo(), desc, pay.getAmount(), BigDecimal.ZERO));
        }

        for (PurchaseReturn ret : returns) {
            if (ret.getStatus() == PurchaseReturnStatus.CANCELLED || ret.getStatus() == PurchaseReturnStatus.DRAFT) {
                continue;
            }
            LocalDate d = ret.getReturnDate() != null ? ret.getReturnDate() : ret.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            String desc = "Debit Note / Purchase Return (against " + ret.getInvoiceNumber() + ")";
            allEntries.add(new RawEntry(d, "DEBIT_NOTE", ret.getId(), ret.getDebitNoteNumber(), ret.getInvoiceNumber(), desc, ret.getTotalAmount(), BigDecimal.ZERO));
        }

        // Sort chronologically: earliest date first; if same date, invoices before payments/returns
        allEntries.sort((a, b) -> {
            int dateCmp = a.date().compareTo(b.date());
            if (dateCmp != 0) return dateCmp;
            if ("INVOICE".equals(a.type()) && !"INVOICE".equals(b.type())) return -1;
            if (!"INVOICE".equals(a.type()) && "INVOICE".equals(b.type())) return 1;
            return a.id().compareTo(b.id());
        });

        // 3. Compute opening balance (all transactions before fromDate)
        BigDecimal openingBalance = BigDecimal.ZERO;
        BigDecimal runningBalance = BigDecimal.ZERO;
        List<SupplierStatementLineResponse> statementLines = new ArrayList<>();
        BigDecimal totalInvoiced = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal totalReturns = BigDecimal.ZERO;

        for (RawEntry entry : allEntries) {
            if (fromDate != null && entry.date().isBefore(fromDate)) {
                openingBalance = openingBalance.add(entry.credit()).subtract(entry.debit());
            } else if (toDate == null || !entry.date().isAfter(toDate)) {
                if (statementLines.isEmpty()) {
                    runningBalance = openingBalance;
                }
                runningBalance = runningBalance.add(entry.credit()).subtract(entry.debit());
                if ("INVOICE".equals(entry.type())) {
                    totalInvoiced = totalInvoiced.add(entry.credit());
                } else if ("PAYMENT".equals(entry.type())) {
                    totalPaid = totalPaid.add(entry.debit());
                } else if ("DEBIT_NOTE".equals(entry.type())) {
                    totalReturns = totalReturns.add(entry.debit());
                }

                statementLines.add(new SupplierStatementLineResponse(
                        entry.date(),
                        entry.type(),
                        entry.id(),
                        entry.docNo(),
                        entry.refNo(),
                        entry.desc(),
                        entry.debit().setScale(2, RoundingMode.HALF_UP),
                        entry.credit().setScale(2, RoundingMode.HALF_UP),
                        runningBalance.setScale(2, RoundingMode.HALF_UP)
                ));
            }
        }

        if (statementLines.isEmpty()) {
            runningBalance = openingBalance;
        }

        BigDecimal closingBalance = runningBalance.setScale(2, RoundingMode.HALF_UP);

        return new SupplierStatementResponse(
                supplierId,
                supplier.getCode(),
                supplier.getName(),
                "NPR",
                fromDate,
                toDate,
                openingBalance.setScale(2, RoundingMode.HALF_UP),
                totalInvoiced.setScale(2, RoundingMode.HALF_UP),
                totalPaid.setScale(2, RoundingMode.HALF_UP),
                totalReturns.setScale(2, RoundingMode.HALF_UP),
                closingBalance,
                statementLines
        );
    }

    private void publishSupplierPaymentEvent(SupplierPayment saved) {
        if (events == null || saved == null) {
            return;
        }
        try {
            List<SupplierPaymentPostedEvent.SupplierPaymentAllocationDetail> allocationDetails;
            if (saved.getAllocations() != null && !saved.getAllocations().isEmpty()) {
                allocationDetails = saved.getAllocations().stream()
                        .map(a -> new SupplierPaymentPostedEvent.SupplierPaymentAllocationDetail(
                                a.getPurchaseInvoiceId(),
                                a.getInvoiceNumber(),
                                a.getAllocatedAmount()
                        ))
                        .toList();
            } else if (saved.getPurchaseInvoiceId() != null) {
                allocationDetails = List.of(new SupplierPaymentPostedEvent.SupplierPaymentAllocationDetail(
                        saved.getPurchaseInvoiceId(),
                        saved.getInvoiceNumber(),
                        saved.getAmount()
                ));
            } else {
                allocationDetails = List.of();
            }

            events.publishEvent(new SupplierPaymentPostedEvent(
                    saved.getTenantId(),
                    saved.getCompanyId(),
                    saved.getBranchId(),
                    saved.getFiscalYearId(),
                    saved.getId(),
                    saved.getPaymentNumber(),
                    saved.getSupplierId(),
                    saved.getSupplierName(),
                    null,
                    saved.getPaymentMethod() != null ? saved.getPaymentMethod().name() : null,
                    saved.getAmount(),
                    saved.getPaidFrom(),
                    saved.getReferenceNo(),
                    saved.getPaymentDate(),
                    saved.getPostedAt() != null ? saved.getPostedAt() : java.time.Instant.now(),
                    saved.getPostedBy(),
                    allocationDetails
            ));
        } catch (Exception ex) {
            log.error("Failed to publish SupplierPaymentPostedEvent for payment: {}", saved.getPaymentNumber(), ex);
        }
    }

    private void publishSupplierPdcRecordedEvent(SupplierPayment saved) {
        if (events == null || saved == null) return;
        try {
            events.publishEvent(new PdcChequeRecordedEvent(
                    saved.getTenantId(),
                    saved.getCompanyId(),
                    saved.getBranchId(),
                    saved.getFiscalYearId(),
                    "ISSUED",
                    "SUPPLIER_PAYMENT",
                    saved.getId(),
                    saved.getPaymentNumber(),
                    "SUPPLIER",
                    saved.getSupplierId(),
                    saved.getSupplierName(),
                    saved.getReferenceNo() != null && !saved.getReferenceNo().isBlank()
                            ? saved.getReferenceNo().trim() : saved.getPaymentNumber(),
                    saved.getChequeDate() != null ? saved.getChequeDate() : saved.getPaymentDate(),
                    null,
                    saved.getPaidFrom(),
                    saved.getAmount(),
                    BigDecimal.ZERO,
                    saved.getPaymentDate(),
                    saved.getCreatedBy()
            ));
        } catch (Exception ex) {
            log.error("Failed to publish PdcChequeRecordedEvent for payment: {}", saved.getPaymentNumber(), ex);
        }
    }

    /**
     * Resolves an authorized branch for read/list queries, failing closed when none
     * is selected for non-admin callers so unscoped requests cannot leak other branches.
     */
    private Long resolveReadBranch() {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        }
        return requireReadBranch();
    }

    /**
     * Resolves the branch a read must be scoped to, failing closed when none is
     * selected so an unscoped request can never list other branches' advances.
     */
    private Long requireReadBranch() {
        Long branchId = BranchReadScope.resolveReadBranchId();
        if (branchId == null) {
            throw new MissingBranchContextException();
        }
        return branchId;
    }

    private void assertPaymentBranchAccess(SupplierPayment payment, Long selectedBranchId) {
        Long paymentBranchId = payment.getBranchId();
        if (paymentBranchId != null && !paymentBranchId.equals(selectedBranchId)) {
            throw new UnauthorizedBranchAccessException("Supplier payment is outside the selected branch");
        }
        if (branchScopeGuard != null && paymentBranchId != null) {
            branchScopeGuard.assertBranchAccess(paymentBranchId);
        }
    }
}
