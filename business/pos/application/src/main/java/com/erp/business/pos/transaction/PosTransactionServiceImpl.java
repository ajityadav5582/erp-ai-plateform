package com.erp.business.pos.transaction;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.platform.data.tx.TransactionCallbacks;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosSessionStatus;
import com.erp.business.pos.domain.PosCheckoutIdempotency;
import com.erp.business.pos.domain.PosSalesIntegrationJob;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.domain.PosInvoiceType;
import com.erp.business.pos.domain.PosPaymentMethod;
import com.erp.platform.common.constants.IrdBillingConstants;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.pricing.PosPricingService;
import com.erp.business.pos.pricing.PricedLine;
import com.erp.business.pos.restaurant.PosTableService;
import com.erp.business.pos.poscompanyconfig.PosCompanyConfigService;
import com.erp.business.pos.poscompanyconfig.dto.PosCompanyConfigResponse;
import com.erp.business.pos.register.exception.PosRegisterNotFoundException;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.session.exception.PosSessionNotFoundException;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.business.pos.shared.numbering.PosDocumentNumberService;
import com.erp.business.pos.shared.security.PosTransactionPermissions;
import com.erp.business.sales.interfaces.customer.CustomerCreditCheckPort;
import com.erp.business.sales.interfaces.invoice.PosSalesInvoiceLookupPort;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import com.erp.platform.shared.event.PosSaleVoidedEvent;
import com.erp.platform.shared.event.PosRecipeCogsPostedEvent;
import org.springframework.context.ApplicationEventPublisher;
import com.erp.business.pos.transaction.dto.CheckoutLineRequest;
import com.erp.business.pos.transaction.dto.CheckoutRequest;
import com.erp.business.pos.transaction.dto.ParkTransactionRequest;
import com.erp.business.pos.transaction.dto.PosReceiptResponse;
import com.erp.business.pos.transaction.dto.PosTransactionResponse;
import com.erp.business.pos.transaction.dto.UpdateLineRequest;
import com.erp.business.pos.transaction.dto.VoidTransactionRequest;
import com.erp.business.pos.transaction.exception.PosTransactionNotFoundException;
import com.erp.business.pos.integration.PosSalesIntegrationJobRepository;
import com.erp.business.pos.transaction.infrastructure.persistence.PosCheckoutIdempotencyRepository;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.business.pos.transaction.mapper.PosTransactionMapper;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.security.authentication.AuthenticatedUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * POS checkout use-case implementation.
 *
 * <p><strong>Checkout is the coordination point of the sell side.</strong> One
 * atomic call re-prices every line server-side, allocates the gap-free document
 * number, issues the outbound stock in Inventory and advances the session's
 * running totals — all inside a single {@code @Transactional} method, so a
 * partial failure leaves neither a half-rung sale nor a stock movement without
 * its transaction. Voiding reverses both, mirroring
 * {@code SalesDeliveryServiceImpl}.
 *
 * <p><strong>Server-authoritative pricing.</strong> No unit price is ever read
 * from the request: each line is re-resolved from the Inventory catalogue
 * through {@link PosPricingService} and computed by the domain, so a tampered
 * client cannot write its own price and a price that drifted between
 * add-to-cart and pay is silently corrected.
 *
 * <p><strong>Numbers are allocated on completion only.</strong> A parked or
 * abandoned cart never consumes a number from the IRD-compliant sequential
 * series.
 */
@Service
@Transactional
public class PosTransactionServiceImpl implements PosTransactionService {

    private static final String DOCUMENT_TYPE = "POS_TRANSACTION";
    private static final String NUMBER_PREFIX = "POS";
    private static final String STOCK_REFERENCE_TYPE = "POS_TRANSACTION";

    private final PosTransactionRepository transactionRepository;
    private final PosCheckoutIdempotencyRepository idempotencyRepository;
    private final PosSalesIntegrationJobRepository integrationJobRepository;
    private final PosSessionRepository sessionRepository;
    private final PosRegisterRepository registerRepository;
    private final PosPricingService pricingService;
    private final ItemService itemService;
    private final CompanyRepository companyRepository;
    private final PosCompanyConfigService posCompanyConfigService;
    private final StockMovementService stockMovementService;
    private final PosTransactionMapper transactionMapper;
    private final PosDocumentNumberService documentNumberService;
    private final PosTableService posTableService;
    private final BusinessContextAccessor context;
    private final ApplicationEventPublisher eventPublisher;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BranchService branchService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private WarehouseService warehouseService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private PosStockDeductionService posStockDeductionService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CustomerCreditCheckPort customerCreditCheckPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private PosSalesInvoiceLookupPort posSalesInvoiceLookupPort;

    public void setPosStockDeductionService(PosStockDeductionService posStockDeductionService) {
        this.posStockDeductionService = posStockDeductionService;
    }

    public void setCustomerCreditCheckPort(CustomerCreditCheckPort customerCreditCheckPort) {
        this.customerCreditCheckPort = customerCreditCheckPort;
    }

    public void setPosSalesInvoiceLookupPort(PosSalesInvoiceLookupPort posSalesInvoiceLookupPort) {
        this.posSalesInvoiceLookupPort = posSalesInvoiceLookupPort;
    }

    public PosTransactionServiceImpl(PosTransactionRepository transactionRepository,
                                     PosCheckoutIdempotencyRepository idempotencyRepository,
                                     PosSalesIntegrationJobRepository integrationJobRepository,
                                     PosSessionRepository sessionRepository,
                                     PosRegisterRepository registerRepository,
                                     PosPricingService pricingService,
                                     ItemService itemService,
                                     PosCompanyConfigService posCompanyConfigService,
                                     StockMovementService stockMovementService,
                                     PosTransactionMapper transactionMapper,
                                     PosDocumentNumberService documentNumberService,
                                     CompanyRepository companyRepository,
                                     PosTableService posTableService,
                                     BusinessContextAccessor context,
                                     ApplicationEventPublisher eventPublisher) {
        this.transactionRepository = transactionRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.integrationJobRepository = integrationJobRepository;
        this.sessionRepository = sessionRepository;
        this.registerRepository = registerRepository;
        this.pricingService = pricingService;
        this.itemService = itemService;
        this.companyRepository = companyRepository;
        this.posCompanyConfigService = posCompanyConfigService;
        this.stockMovementService = stockMovementService;
        this.transactionMapper = transactionMapper;
        this.documentNumberService = documentNumberService;
        this.posTableService = posTableService;
        this.context = context;
        this.eventPublisher = eventPublisher;
    }

    // -----------------------------------------------------------------------
    // Checkout
    // -----------------------------------------------------------------------

    @Override
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_CHECKOUT)
    public PosTransactionResponse checkout(Long tenantId, Long companyId, String idempotencyKey, CheckoutRequest request) {
        String userId = context.getUserId();

        // Idempotency: if a key is supplied, look for a prior attempt scoped to
        // this tenant/company/cashier. A matching payload returns the original
        // result; a differing payload is rejected.
        PosCheckoutIdempotency idempotencyRecord = null;
        String requestHash = null;
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            requestHash = hashRequest(request);
            java.util.Optional<PosCheckoutIdempotency> existing =
                    idempotencyRepository.findByTenantIdAndCompanyIdAndUserIdAndIdempotencyKey(
                            tenantId, companyId, userId, idempotencyKey);
            if (existing.isPresent()) {
                PosCheckoutIdempotency prior = existing.get();
                if (!requestHash.equals(prior.getRequestHash())) {
                    throw new IllegalArgumentException(
                            "Idempotency key reused with a different checkout payload");
                }
                if (prior.getTransactionId() != null) {
                    return transactionMapper.toResponse(
                            loadTransaction(tenantId, companyId, prior.getTransactionId()));
                }
                throw new IllegalStateException("Checkout with this idempotency key is already in progress");
            }
            idempotencyRecord = PosCheckoutIdempotency.builder()
                    .userId(userId)
                    .idempotencyKey(idempotencyKey)
                    .requestHash(requestHash)
                    .status("IN_PROGRESS")
                    .build();
            idempotencyRecord.assignScope(tenantId, companyId);
            try {
                idempotencyRepository.saveAndFlush(idempotencyRecord);
            } catch (org.springframework.dao.DataIntegrityViolationException ex) {
                // Concurrent request won the race; reconcile with its result.
                PosCheckoutIdempotency concurrent = idempotencyRepository
                        .findByTenantIdAndCompanyIdAndUserIdAndIdempotencyKey(
                                tenantId, companyId, userId, idempotencyKey)
                        .orElseThrow(() -> ex);
                if (!requestHash.equals(concurrent.getRequestHash())) {
                    throw new IllegalArgumentException(
                            "Idempotency key reused with a different checkout payload");
                }
                if (concurrent.getTransactionId() != null) {
                    return transactionMapper.toResponse(
                            loadTransaction(tenantId, companyId, concurrent.getTransactionId()));
                }
                throw new IllegalStateException("Checkout with this idempotency key is already in progress");
            }
        }

        PosSession session = loadSession(tenantId, companyId, request.sessionId());
        PosRegister register = loadRegister(tenantId, companyId, session.getRegisterId());

        LocalDate transactionDate = LocalDate.now();
        Long activeFiscalYearId = context.findFiscalYearId();
        Long resolvedFiscalYearId = (activeFiscalYearId != null && activeFiscalYearId > 0)
                ? activeFiscalYearId
                : session.getFiscalYearId();
        if (resolvedFiscalYearId != null && resolvedFiscalYearId > 0) {
            context.assertFiscalYearWritable(resolvedFiscalYearId, transactionDate);
        }

        PosTransaction transaction = PosTransaction.open(
                session.getId(), register.getId(),
                register.getWarehouseId(), register.getWarehouseCode(), register.getWarehouseName(),
                context.getUserId(), context.getCurrentUserFullName(),
                transactionDate, NepaliDateConverter.format(transactionDate),
                resolvedFiscalYearId, register.getBranchId(),
                request.customerId(), null, request.customerName(), request.customerPanNumber(),
                null, request.notes());
        transaction.assignScope(tenantId, companyId);

        // IRD tax scheme: VAT-registered companies issue tax invoices; PAN-only
        // companies issue Section 15 cash bills with zero VAT.
        boolean vatApplicable = companyRepository.findById(companyId)
                .map(c -> c.getTaxScheme().isVatApplicable())
                .orElse(false);
        transaction.setTaxInvoice(vatApplicable);

        // Per-company payment method enablement (PosCompanyConfig).
        if (request.paymentMethod() != null && !posCompanyConfigService.isPaymentMethodEnabled(
                tenantId, companyId, request.paymentMethod().name())) {
            throw new IllegalArgumentException(
                    "Payment method '" + request.paymentMethod() + "' is not enabled for this company");
        }

        // On-account credit payment (उधारो) requires a registered customer
        if (request.paymentMethod() == PosPaymentMethod.CREDIT) {
            if (request.customerId() == null) {
                throw new IllegalArgumentException("A valid registered customer must be selected for Credit (उधारो) payment");
            }
        }

        // Persist first: the aggregate needs its id before it can own lines.
        PosTransaction saved = transactionRepository.save(transaction);
        Map<Long, ItemService.ItemResponse> itemCache = new HashMap<>();
        int lineNumber = 1;
        for (CheckoutLineRequest lineRequest : request.lines()) {
            saved.addLine(buildLine(lineNumber++, lineRequest, vatApplicable, itemCache));
        }

        if (request.discountAmount() != null || request.serviceChargeAmount() != null) {
            saved.applyHospitalityBilling(
                    request.discountAmount(),
                    request.discountReason(),
                    request.serviceChargeAmount()
            );
        }
        if (request.roomNumber() != null || request.guestName() != null || request.splitPaymentDetails() != null
                || request.splitCashAmount() != null || request.splitDigitalAmount() != null) {
            saved.setHospitalityDetails(
                    request.roomNumber(),
                    request.guestName(),
                    request.splitPaymentDetails(),
                    request.splitCashAmount(),
                    request.splitDigitalAmount()
            );
        }
        if (request.orderType() != null || request.tokenNumber() != null || request.deliveryPartner() != null
                || request.deliveryAddress() != null || request.customerPhone() != null || request.deliveryCharge() != null) {
            saved.setDeliveryAndTokenDetails(
                    request.orderType(),
                    request.tokenNumber(),
                    request.deliveryPartner(),
                    request.deliveryAddress(),
                    request.customerPhone(),
                    request.deliveryCharge()
            );
        }

        if (request.paymentMethod() == PosPaymentMethod.SPLIT) {
            BigDecimal cash = request.splitCashAmount() != null ? request.splitCashAmount() : BigDecimal.ZERO;
            BigDecimal digital = request.splitDigitalAmount() != null ? request.splitDigitalAmount() : BigDecimal.ZERO;
            BigDecimal settled = cash.add(digital);
            if (settled.signum() > 0 && settled.compareTo(saved.getTotalAmount()) > 0) {
                throw new IllegalArgumentException("Split tender amounts cannot exceed the POS transaction total");
            }
            if (settled.compareTo(saved.getTotalAmount()) < 0 && request.customerId() == null) {
                throw new IllegalArgumentException(
                        "A registered customer is required when a split POS sale leaves a credit balance");
            }
        }

        if (request.customerId() != null && customerCreditCheckPort != null) {
            BigDecimal creditExposure = resolveCreditExposure(
                    request.paymentMethod(),
                    saved.getTotalAmount(),
                    request.splitCashAmount(),
                    request.splitDigitalAmount());
            if (creditExposure.signum() > 0) {
                customerCreditCheckPort.validateCreditLimit(
                        tenantId, companyId, request.customerId(), creditExposure, "POS Checkout");
            }
        }

        PosCompanyConfigResponse posConfig = posCompanyConfigService.get(tenantId, companyId);
        boolean cashRoundingEnabled = posConfig == null || posConfig.cashRounding();
        BigDecimal roundingAmount = resolveValidatedRoundingAmount(
                saved.getTotalAmount(),
                request.paymentMethod(),
                cashRoundingEnabled,
                request.roundingAmount());

        // Allocate the number, then deduct stock, then complete — the domain
        // contract. All three share this transaction, so a failure at any step
        // rolls the whole sale back, number allocation included.
        boolean hasExciseDuty = hasExciseItems(itemCache.values());
        PosInvoiceType resolvedInvoiceType = resolvePosInvoiceType(
                vatApplicable,
                request.invoiceType(),
                request.customerPanNumber(),
                saved.getTotalAmount(),
                hasExciseDuty);
        saved.assignInvoiceType(resolvedInvoiceType);

        String transactionNumber = allocateNumber(tenantId, companyId, saved);
        saved = transactionRepository.save(saved);
        transactionRepository.flush();

        BigDecimal recipeCogsCost = BigDecimal.ZERO;
        if (posStockDeductionService != null) {
            validateWarehouseBranch(saved);
            PosStockDeductionService.DeductionOutcome outcome =
                    posStockDeductionService.deductForCheckout(saved, transactionNumber, saved.getLines(), itemCache);
            recipeCogsCost = outcome.recipeCogsCost() != null ? outcome.recipeCogsCost() : BigDecimal.ZERO;
            if (outcome.standardRequest() != null || outcome.recipeRequest() != null) {
                TransactionCallbacks.onRollback(() -> posStockDeductionService.reverseOnRollback(outcome));
            }
        } else {
            StockReceiptRequest stockRequest = buildStockRequest(saved, transactionNumber, itemCache);
            if (!stockRequest.lines().isEmpty()) {
                validateWarehouseBranch(saved);
                stockMovementService.postIssue(stockRequest);
                // If completing the sale or saving the session fails and the checkout rolls
                // back, the stock was already deducted in Inventory - reverse it so the
                // ledger and the (absent) sale stay consistent. Idempotent by
                // (POS_TRANSACTION, id, IN).
                TransactionCallbacks.onRollback(() -> stockMovementService.reverseIssue(stockRequest));
            }
        }

        saved.complete(transactionNumber, request.paymentMethod(), request.amountTendered(),
                request.paymentReference(), context.getUserId(), roundingAmount);
        PosTransaction completed = transactionRepository.save(saved);

        session.recordCompletedTransaction(
                completed.getPaymentMethod(), completed.getPayableAmount(), completed.getVatAmount(),
                completed.getSplitCashAmount(), completed.getSplitDigitalAmount());
        sessionRepository.save(session);

        if (idempotencyRecord != null) {
            idempotencyRecord.complete(completed.getId());
            idempotencyRepository.save(idempotencyRecord);
        }

        if (request.tableId() != null) {
            posTableService.closeTableSessionOnCheckout(tenantId, companyId, request.tableId(), completed.getId());
        } else if (request.tokenNumber() != null) {
            posTableService.closeTakeawayOrderOnCheckout(tenantId, companyId, request.tokenNumber(), completed.getId());
        }

        // Durable integration outbox: one job per completed POS transaction.
        if (integrationJobRepository.findByTenantIdAndCompanyIdAndPosTransactionId(
                tenantId, companyId, completed.getId()).isEmpty()) {
            PosSalesIntegrationJob job = PosSalesIntegrationJob.builder()
                    .posTransactionId(completed.getId())
                    .status("PENDING")
                    .attemptCount(0)
                    .nextRetryAt(Instant.now())
                    .build();
            job.assignScope(tenantId, companyId);
            integrationJobRepository.save(job);
        }

        // Emit Spring Domain Event for decoupled Finance/Ledger posting
        if (eventPublisher != null) {
            if (recipeCogsCost.signum() > 0 && completed.getBranchId() != null && resolvedFiscalYearId != null) {
                eventPublisher.publishEvent(new PosRecipeCogsPostedEvent(tenantId, companyId, completed.getBranchId(),
                        resolvedFiscalYearId, completed.getId(), completed.getTransactionNumber(),
                        completed.getTransactionDate(), recipeCogsCost));
            }
            List<PosSaleCompletedEvent.PosSaleItemLine> itemLines = completed.getLines().stream()
                    .map(l -> {
                        BigDecimal taxAmount = l.getVatRate() != null && l.getVatRate().signum() > 0
                                ? l.getLineAmount().multiply(l.getVatRate()).divide(new BigDecimal("100"), 4, java.math.RoundingMode.HALF_UP)
                                : BigDecimal.ZERO;
                        BigDecimal lineTotal = l.getLineAmount().add(taxAmount);
                        return new PosSaleCompletedEvent.PosSaleItemLine(
                                l.getItemId(), l.getItemCode(), l.getItemName(),
                                l.getQuantity(), l.getUnitPrice(), l.getVatRate(),
                                taxAmount, lineTotal);
                    })
                    .toList();

            BigDecimal nonTaxable = (completed.getExemptAmount() != null ? completed.getExemptAmount() : BigDecimal.ZERO)
                    .add(completed.getZeroRatedAmount() != null ? completed.getZeroRatedAmount() : BigDecimal.ZERO);

            eventPublisher.publishEvent(new PosSaleCompletedEvent(
                    tenantId, companyId, completed.getBranchId(), completed.getFiscalYearId(),
                    completed.getId(), completed.getTransactionNumber(),
                    completed.getCustomerId(), completed.getCustomerName(), completed.getCustomerPanNumber(),
                    completed.getPaymentMethod() != null ? completed.getPaymentMethod().name() : "CASH",
                    completed.getSubtotalAmount(), completed.getDiscountAmount(),
                    completed.getTaxableAmount(), nonTaxable,
                    completed.getVatAmount(), completed.getPayableAmount(),
                    completed.getAmountTendered(), completed.getChangeAmount(),
                    completed.getSplitCashAmount(), completed.getSplitDigitalAmount(),
                    completed.getTransactionDate(),
                    completed.getCompletedAt() != null ? completed.getCompletedAt() : Instant.now(),
                    completed.getCashierId(), itemLines,
                    completed.getRoundingAmount()
            ));
        }

        // Integration is handled by PosSalesIntegrationWorker (transactional outbox).

        return transactionMapper.toResponse(completed);
    }

    // -----------------------------------------------------------------------
    // Park / resume (an OPEN transaction persisted for later)
    // -----------------------------------------------------------------------

    @Override
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_CHECKOUT)
    public PosTransactionResponse parkTransaction(Long tenantId, Long companyId, ParkTransactionRequest request) {
        PosSession session = loadSession(tenantId, companyId, request.sessionId());
        PosRegister register = loadRegister(tenantId, companyId, session.getRegisterId());

        LocalDate transactionDate = LocalDate.now();
        Long activeFiscalYearId = context.findFiscalYearId();
        Long resolvedFiscalYearId = (activeFiscalYearId != null && activeFiscalYearId > 0)
                ? activeFiscalYearId
                : session.getFiscalYearId();
        if (resolvedFiscalYearId != null && resolvedFiscalYearId > 0) {
            context.assertFiscalYearWritable(resolvedFiscalYearId, transactionDate);
        }

        PosTransaction transaction = PosTransaction.open(
                session.getId(), register.getId(),
                register.getWarehouseId(), register.getWarehouseCode(), register.getWarehouseName(),
                context.getUserId(), context.getCurrentUserFullName(),
                transactionDate, NepaliDateConverter.format(transactionDate),
                resolvedFiscalYearId, register.getBranchId(),
                request.customerId(), null, request.customerName(), request.customerPanNumber(),
                null, request.notes());
        transaction.assignScope(tenantId, companyId);

        boolean vatApplicable = companyRepository.findById(companyId)
                .map(c -> c.getTaxScheme().isVatApplicable())
                .orElse(false);

        PosTransaction saved = transactionRepository.save(transaction);
        int lineNumber = 1;
        for (CheckoutLineRequest lineRequest : request.lines()) {
            saved.addLine(buildLine(lineNumber++, lineRequest, vatApplicable));
        }

        return transactionMapper.toResponse(transactionRepository.save(saved));
    }

    @Override
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_CHECKOUT)
    public PosTransactionResponse addLine(Long tenantId, Long companyId, Long transactionId,
                                          CheckoutLineRequest request) {
        PosTransaction transaction = loadTransaction(tenantId, companyId, transactionId);
        assertTransactionFiscalYearWritable(transaction);
        int nextLineNumber = transaction.getLines().stream()
                .mapToInt(PosTransactionLine::getLineNumber)
                .max()
                .orElse(0) + 1;
        boolean vatApplicable = companyRepository.findById(companyId)
                .map(c -> c.getTaxScheme().isVatApplicable())
                .orElse(false);
        transaction.addLine(buildLine(nextLineNumber, request, vatApplicable));
        return transactionMapper.toResponse(transactionRepository.save(transaction));
    }

    @Override
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_CHECKOUT)
    public PosTransactionResponse updateLine(Long tenantId, Long companyId, Long transactionId,
                                             int lineNumber, UpdateLineRequest request) {
        if (request.quantity() == null && request.discountPercentage() == null) {
            throw new IllegalArgumentException(
                    "Provide a quantity and/or a discount percentage to update the line.");
        }
        PosTransaction transaction = loadTransaction(tenantId, companyId, transactionId);
        assertTransactionFiscalYearWritable(transaction);
        if (request.quantity() != null) {
            transaction.updateLineQuantity(lineNumber, request.quantity());
        }
        if (request.discountPercentage() != null) {
            transaction.applyLineDiscount(lineNumber, request.discountPercentage());
        }
        return transactionMapper.toResponse(transactionRepository.save(transaction));
    }

    @Override
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_CHECKOUT)
    public PosTransactionResponse removeLine(Long tenantId, Long companyId, Long transactionId, int lineNumber) {
        PosTransaction transaction = loadTransaction(tenantId, companyId, transactionId);
        assertTransactionFiscalYearWritable(transaction);
        transaction.removeLine(lineNumber);
        return transactionMapper.toResponse(transactionRepository.save(transaction));
    }

    private void assertTransactionFiscalYearWritable(PosTransaction transaction) {
        if (context == null || transaction == null) {
            return;
        }
        LocalDate txDate = transaction.getTransactionDate() != null
                ? transaction.getTransactionDate()
                : LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu"));
        if (transaction.getFiscalYearId() != null && transaction.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(transaction.getFiscalYearId(), txDate);
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, txDate);
        }
    }

    // -----------------------------------------------------------------------
    // Void
    // -----------------------------------------------------------------------

    @Override
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VOID)
    public PosTransactionResponse voidTransaction(Long tenantId, Long companyId, Long id,
                                                  VoidTransactionRequest request) {
        PosTransaction transaction = loadTransaction(tenantId, companyId, id);
        assertTransactionFiscalYearWritable(transaction);
        boolean wasCompleted = transaction.getStatus() == PosTransactionStatus.COMPLETED;

        if (wasCompleted && posSalesInvoiceLookupPort != null) {
            posSalesInvoiceLookupPort.findActiveByPosTransactionId(tenantId, companyId, transaction.getId())
                    .ifPresent(inv -> {
                        throw new ConflictException(
                                "Cannot void POS transaction " + transaction.getTransactionNumber()
                                        + " because fiscal Sales Invoice " + inv.invoiceNumber()
                                        + " (" + inv.status() + ") has already been issued. "
                                        + "Issue a credit note / sales return via POS Returns instead.");
                    });
        }

        // A completed sale has stock out and session totals up: reverse both
        // before the aggregate flips to VOIDED. An OPEN cart has neither.
        if (wasCompleted) {
            integrationJobRepository.findByTenantIdAndCompanyIdAndPosTransactionId(
                            tenantId, companyId, transaction.getId())
                    .ifPresent(job -> {
                        if (!"COMPLETED".equalsIgnoreCase(job.getStatus())
                                && !"CANCELLED".equalsIgnoreCase(job.getStatus())) {
                            job.cancel("POS transaction voided");
                            integrationJobRepository.save(job);
                        }
                    });

            PosSession session = loadSession(tenantId, companyId, transaction.getSessionId());
            if (posStockDeductionService != null) {
                validateWarehouseBranch(transaction);
                posStockDeductionService.reverseForVoid(transaction);
            } else {
                StockReceiptRequest voidStockRequest = buildStockRequest(transaction, transaction.getTransactionNumber());
                if (!voidStockRequest.lines().isEmpty()) {
                    validateWarehouseBranch(transaction);
                    stockMovementService.reverseIssue(voidStockRequest);
                }
            }
            session.recordVoidedTransaction(
                    transaction.getPaymentMethod(), transaction.getPayableAmount(), transaction.getVatAmount(),
                    transaction.getSplitCashAmount(), transaction.getSplitDigitalAmount());
            sessionRepository.save(session);
        }

        transaction.voidTransaction(context.getUserId(), request.reason());
        PosTransaction voided = transactionRepository.save(transaction);

        if (wasCompleted && eventPublisher != null) {
            BigDecimal nonTaxable = (voided.getExemptAmount() != null ? voided.getExemptAmount() : BigDecimal.ZERO)
                    .add(voided.getZeroRatedAmount() != null ? voided.getZeroRatedAmount() : BigDecimal.ZERO);
            eventPublisher.publishEvent(new PosSaleVoidedEvent(
                    tenantId, companyId, voided.getBranchId(), voided.getFiscalYearId(),
                    voided.getId(), voided.getTransactionNumber(),
                    voided.getCustomerId(), voided.getCustomerName(), voided.getCustomerPanNumber(),
                    voided.getPaymentMethod() != null ? voided.getPaymentMethod().name() : "CASH",
                    voided.getSubtotalAmount(), voided.getDiscountAmount(),
                    voided.getTaxableAmount(), nonTaxable,
                    voided.getVatAmount(), voided.getPayableAmount(),
                    voided.getSplitCashAmount(), voided.getSplitDigitalAmount(),
                    voided.getRoundingAmount(),
                    voided.getTransactionDate(),
                    voided.getVoidedAt() != null ? voided.getVoidedAt() : Instant.now(),
                    voided.getVoidedBy(),
                    voided.getVoidReason()
            ));
        }

        return transactionMapper.toResponse(voided);
    }

    // -----------------------------------------------------------------------
    // Reads
    // -----------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public PosTransactionResponse getTransactionById(Long tenantId, Long companyId, Long id) {
        return transactionMapper.toResponse(loadTransaction(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public PosTransactionResponse getTransactionByNumber(Long tenantId, Long companyId, String transactionNumber) {
        PosTransaction transaction = transactionRepository
                .findByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, transactionNumber)
                .orElseThrow(() -> new PosTransactionNotFoundException(
                        "Transaction not found with number: " + transactionNumber));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && transaction.getBranchId() != null
                && !selectedBranch.equals(transaction.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Transaction " + transaction.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && transaction.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(transaction.getBranchId());
        }

        return transactionMapper.toResponse(transaction);
    }

    @Override
    @Transactional
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public PosReceiptResponse getReceipt(Long tenantId, Long companyId, Long id) {
        return getReceipt(tenantId, companyId, id, null);
    }

    @Override
    @Transactional
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public PosReceiptResponse getReceipt(Long tenantId, Long companyId, Long id, String paperSize) {
        PosTransaction transaction = loadTransaction(tenantId, companyId, id);
        if (transaction.getStatus() == PosTransactionStatus.COMPLETED) {
            transaction.recordReprint(resolveCurrentUserId(), paperSize);
            transactionRepository.save(transaction);
        }
        PosSession session = loadSession(tenantId, companyId, transaction.getSessionId());
        return new PosReceiptResponse(
                transactionMapper.toResponse(transaction),
                session.getSessionNumber(),
                session.getRegisterCode(),
                session.getRegisterName());
    }

    private Long resolveCurrentUserId() {
        String rawUserId = context != null ? context.getUserId() : null;
        if (rawUserId == null || rawUserId.isBlank()) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null
                    && authentication.isAuthenticated()
                    && authentication.getPrincipal() instanceof AuthenticatedUser user) {
                rawUserId = user.getUserId();
            }
        }
        if (rawUserId == null || rawUserId.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(rawUserId.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public Page<PosTransactionResponse> listTransactions(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return transactionRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                .map(transactionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public Page<PosTransactionResponse> listTransactionsByStatus(Long tenantId, Long companyId,
                                                                 PosTransactionStatus status,
                                                                 Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return transactionRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                .map(transactionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public Page<PosTransactionResponse> listTransactionsBySession(Long tenantId, Long companyId,
                                                                  Long sessionId, Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return transactionRepository.findByTenantIdAndCompanyIdAndSessionIdAndBranchOrNull(tenantId, companyId, sessionId, selectedBranch, pageable)
                .map(transactionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public Page<PosTransactionResponse> listTransactionsByRegister(Long tenantId, Long companyId,
                                                                   Long registerId, Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return transactionRepository.findByTenantIdAndCompanyIdAndRegisterIdAndBranchOrNull(tenantId, companyId, registerId, selectedBranch, pageable)
                .map(transactionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public Page<PosTransactionResponse> searchTransactions(Long tenantId, Long companyId, String term,
                                                           Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return transactionRepository.searchByBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                .map(transactionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public Page<PosTransactionResponse> filterTransactions(Long tenantId, Long companyId,
                                                           PosTransactionStatus status,
                                                           Long registerId,
                                                           Long sessionId,
                                                           String term,
                                                           Pageable pageable) {
        String cleanTerm = (term != null && !term.isBlank()) ? term.trim() : null;
        Long selectedBranch = requireReadBranch();
        if (cleanTerm == null) {
            return transactionRepository.filterTransactionsNoTermAndBranchOrNull(tenantId, companyId, status, registerId, sessionId, selectedBranch, pageable)
                    .map(transactionMapper::toResponse);
        }
        return transactionRepository.filterTransactionsWithPatternAndBranchOrNull(tenantId, companyId, status, registerId, sessionId, "%" + cleanTerm.toLowerCase() + "%", selectedBranch, pageable)
                .map(transactionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public Page<PosTransactionResponse> filterTransactions(Long tenantId, Long companyId,
                                                           Long customerId,
                                                           PosTransactionStatus status,
                                                           Long registerId,
                                                           Long sessionId,
                                                           String term,
                                                           Long branchId,
                                                           boolean includeAllBranches,
                                                           Pageable pageable) {
        if (customerId == null && branchId == null && !includeAllBranches) {
            return filterTransactions(tenantId, companyId, status, registerId, sessionId, term, pageable);
        }
        Long resolvedBranch;
        if (branchScopeGuard != null) {
            resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        } else if (includeAllBranches) {
            resolvedBranch = null;
        } else {
            resolvedBranch = branchId != null ? branchId : requireReadBranch();
        }
        String cleanTerm = (term != null && !term.isBlank()) ? term.trim() : null;
        if (cleanTerm == null) {
            return transactionRepository.filterTransactionsNoTermStrict(
                    tenantId, companyId, customerId, status, registerId, sessionId, resolvedBranch, pageable)
                    .map(transactionMapper::toResponse);
        }
        return transactionRepository.filterTransactionsWithPatternStrict(
                tenantId, companyId, customerId, status, registerId, sessionId,
                "%" + cleanTerm.toLowerCase() + "%", resolvedBranch, pageable)
                .map(transactionMapper::toResponse);
    }

    // -----------------------------------------------------------------------
    // Helpers

    /**
     * Resolves the branch a read must be scoped to, failing closed when no branch
     * is selected so an unscoped request can never list other branches' transactions.
     */
    private Long requireReadBranch() {
        Long branchId = BranchReadScope.resolveReadBranchId();
        if (branchId == null) {
            throw new MissingBranchContextException();
        }
        return branchId;
    }
    // -----------------------------------------------------------------------

    private void validateWarehouseBranch(PosTransaction transaction) {
        if (transaction == null || transaction.getWarehouseId() == null || warehouseService == null) {
            return;
        }
        WarehouseService.WarehouseResponse warehouse = warehouseService.findById(transaction.getWarehouseId()).orElse(null);
        if (warehouse == null) {
            throw new IllegalArgumentException("Warehouse not found with ID: " + transaction.getWarehouseId());
        }
        Long transactionBranch = transaction.getBranchId();
        if (transactionBranch != null && warehouse.getBranchId() != null
                && !transactionBranch.equals(warehouse.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Warehouse " + transaction.getWarehouseId() + " does not belong to branch " + transactionBranch);
        }
        if (branchScopeGuard != null && warehouse.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(warehouse.getBranchId());
        }
    }

    private PosTransaction loadTransaction(Long tenantId, Long companyId, Long id) {
        PosTransaction transaction = transactionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new PosTransactionNotFoundException(
                        "Transaction not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && transaction.getBranchId() != null
                && !selectedBranch.equals(transaction.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Transaction " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && transaction.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(transaction.getBranchId());
        }

        return transaction;
    }

    private BigDecimal resolveCreditExposure(PosPaymentMethod paymentMethod,
                                             BigDecimal totalAmount,
                                             BigDecimal splitCashAmount,
                                             BigDecimal splitDigitalAmount) {
        if (totalAmount == null || totalAmount.signum() <= 0 || paymentMethod == null) {
            return BigDecimal.ZERO;
        }
        if (paymentMethod == PosPaymentMethod.CREDIT || paymentMethod == PosPaymentMethod.ROOM_CHARGE) {
            return totalAmount;
        }
        if (paymentMethod == PosPaymentMethod.SPLIT) {
            BigDecimal cash = splitCashAmount != null ? splitCashAmount : BigDecimal.ZERO;
            BigDecimal digital = splitDigitalAmount != null ? splitDigitalAmount : BigDecimal.ZERO;
            BigDecimal remainder = totalAmount.subtract(cash).subtract(digital);
            return remainder.signum() > 0 ? remainder : BigDecimal.ZERO;
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal resolveValidatedRoundingAmount(BigDecimal unroundedTotal,
                                                      PosPaymentMethod paymentMethod,
                                                      boolean cashRoundingEnabled,
                                                      BigDecimal requestedRounding) {
        if (paymentMethod != PosPaymentMethod.CASH || !cashRoundingEnabled) {
            if (requestedRounding != null && requestedRounding.compareTo(BigDecimal.ZERO) != 0) {
                throw new IllegalArgumentException(
                        "Cash rounding adjustment is only permitted for CASH payments when cash rounding is enabled.");
            }
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }

        BigDecimal expectedRounding = PosTransaction.computeCashRoundingAdjustment(unroundedTotal);
        if (requestedRounding != null) {
            if (requestedRounding.abs().compareTo(new BigDecimal("0.50")) > 0) {
                throw new IllegalArgumentException(
                        "Cash rounding adjustment (" + requestedRounding.toPlainString() + ") must be within ±0.50.");
            }
            if (requestedRounding.setScale(2, RoundingMode.HALF_UP)
                    .compareTo(expectedRounding.setScale(2, RoundingMode.HALF_UP)) != 0) {
                throw new IllegalArgumentException(
                        "Cash rounding adjustment (" + requestedRounding.toPlainString()
                                + ") does not match expected nearest-rupee rounding ("
                                + expectedRounding.setScale(2, RoundingMode.HALF_UP).toPlainString() + ").");
            }
        }
        return expectedRounding;
    }

    private PosSession loadSession(Long tenantId, Long companyId, Long id) {
        PosSession session = sessionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new PosSessionNotFoundException("Session not found with ID: " + id));
        if (session.getStatus() != PosSessionStatus.OPEN) {
            throw new IllegalStateException(
                    "Session '" + session.getSessionNumber() + "' is " + session.getStatus()
                            + ". Sales can only be rung on an OPEN session.");
        }
        return session;
    }

    private PosRegister loadRegister(Long tenantId, Long companyId, Long id) {
        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new PosRegisterNotFoundException("Register not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && register.getBranchId() != null
                && !selectedBranch.equals(register.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Register " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && register.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(register.getBranchId());
        }

        return register;
    }

    /**
     * Re-prices one requested line server-side and freezes the snapshot onto a
     * domain line. The unit price and VAT come from the catalogue via
     * {@link PosPricingService}; the amounts are computed by the domain.
     *
     * <p>The sellable guard runs first: a RAW_MATERIAL, CONSUMABLE, or SEMI_FINISHED
     * item cannot be added to a customer receipt regardless of what the client sends.
     */
    private PosTransactionLine buildLine(int lineNumber, CheckoutLineRequest request, boolean vatApplicable) {
        return buildLine(lineNumber, request, vatApplicable, null);
    }

    private PosTransactionLine buildLine(int lineNumber, CheckoutLineRequest request, boolean vatApplicable,
                                         Map<Long, ItemService.ItemResponse> itemCache) {
        ItemService.ItemResponse item = itemCache != null
                ? itemCache.computeIfAbsent(request.itemId(), id -> itemService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Item not found with ID: " + id)))
                : itemService.findById(request.itemId())
                .orElseThrow(() -> new IllegalArgumentException("Item not found with ID: " + request.itemId()));

        // Enforce the sellable flag: only items that have been explicitly enabled
        // for sale may appear on a POS transaction. This prevents staff from
        // accidentally selling Sugar or Tea Leaf directly to a customer when it
        // should only be consumed internally through a recipe.
        if (!Boolean.TRUE.equals(item.getIsSellable())) {
            throw new IllegalArgumentException(
                    "Item '" + item.getName() + "' (ID: " + request.itemId()
                            + ") is not marked as sellable and cannot be added to a POS transaction.");
        }

        PricedLine priced = pricingService.priceLine(item, request.quantity(), request.discountPercentage(), vatApplicable);
        PosTransactionLine line = PosTransactionLine.of(
                lineNumber, priced.itemId(), priced.itemCode(), priced.itemName(), item.getBarcode(),
                priced.uomCode(), priced.quantity(), priced.unitPrice(), priced.discountPercentage(),
                priced.vatType(), priced.vatRate(), null);
        line.assignFreeAndBatch(request.freeQty(), request.batchNumber(), null);
        return line;
    }

    private boolean hasExciseItems(java.util.Collection<ItemService.ItemResponse> items) {
        if (items == null || items.isEmpty()) {
            return false;
        }
        return items.stream().anyMatch(this::isItemExciseApplicable);
    }

    private boolean isItemExciseApplicable(ItemService.ItemResponse item) {
        if (item == null) {
            return false;
        }
        String exciseType = item.getExciseType();
        if (exciseType != null && !exciseType.isBlank() && !"NONE".equalsIgnoreCase(exciseType.trim())) {
            return true;
        }
        if (item.getExciseRate() != null && item.getExciseRate().compareTo(BigDecimal.ZERO) > 0) {
            return true;
        }
        return item.getExciseAmount() != null && item.getExciseAmount().compareTo(BigDecimal.ZERO) > 0;
    }

    private PosInvoiceType resolvePosInvoiceType(boolean vatApplicable,
                                                 PosInvoiceType requestedType,
                                                 String customerPanNumber,
                                                 BigDecimal grandTotal,
                                                 boolean hasExciseDuty) {
        if (!vatApplicable) {
            if (requestedType == PosInvoiceType.ABBREVIATED_TAX_INVOICE) {
                IrdBillingConstants.validateAbbreviatedTaxInvoice(grandTotal, hasExciseDuty);
            }
            return PosInvoiceType.PAN_INVOICE;
        }
        if (requestedType == PosInvoiceType.PAN_INVOICE) {
            throw new IllegalArgumentException(
                    "VAT-registered companies must issue TAX_INVOICE or ABBREVIATED_TAX_INVOICE.");
        }
        PosInvoiceType targetType;
        if (requestedType != null) {
            targetType = requestedType;
        } else {
            boolean hasBuyerPan = customerPanNumber != null && customerPanNumber.trim().length() == 9;
            boolean exceedsLimit = grandTotal != null
                    && grandTotal.compareTo(IrdBillingConstants.ABBREVIATED_MAX_GRAND_TOTAL) > 0;
            targetType = (hasBuyerPan || hasExciseDuty || exceedsLimit)
                    ? PosInvoiceType.TAX_INVOICE
                    : PosInvoiceType.ABBREVIATED_TAX_INVOICE;
        }
        if (targetType == PosInvoiceType.ABBREVIATED_TAX_INVOICE) {
            IrdBillingConstants.validateAbbreviatedTaxInvoice(grandTotal, hasExciseDuty);
        }
        return targetType;
    }

    /**
     * Allocates the next gap-free transaction number for the sale's fiscal
     * period. Incorporates the period key (e.g. FY3 or CY2026) so that numbers
     * remain unique across fiscal years under the company-level unique constraint,
     * and guards against collisions.
     */
    private String allocateNumber(Long tenantId, Long companyId, PosTransaction transaction) {
        Long fiscalYearId = transaction.getFiscalYearId();
        Long branchId = transaction.getBranchId();
        if ((branchId == null || branchId <= 0) && context != null) {
            branchId = context.resolveSequenceBranchId(companyId, branchId, false);
        }
        String periodKey = fiscalYearId != null
                ? "FY" + fiscalYearId : "CY" + transaction.getTransactionDate().getYear();
        String branchCode = resolvePosBranchCode(branchId);
        String fiscalYearCode = resolvePosFiscalYearCode(companyId, fiscalYearId);

        // Configurable format (B5): consult document_number_configs if present.
        String prefix = NUMBER_PREFIX;
        int width = 6;
        if (jdbcTemplate != null) {
            try {
                List<Object[]> cfg = jdbcTemplate.query(
                        "SELECT prefix, width FROM document_number_configs " +
                                "WHERE tenant_id = ? AND company_id = ? " +
                                "AND (branch_id = ? OR branch_id IS NULL) AND document_type = ? " +
                                "AND is_active = TRUE ORDER BY branch_id NULLS LAST LIMIT 1",
                        (rs, rowNum) -> new Object[]{rs.getString("prefix"), rs.getInt("width")},
                        tenantId, companyId, branchId, DOCUMENT_TYPE);
                if (!cfg.isEmpty()) {
                    if (cfg.get(0)[0] != null) prefix = (String) cfg.get(0)[0];
                    if (cfg.get(0)[1] != null) width = (Integer) cfg.get(0)[1];
                }
            } catch (Exception ignored) {
            }
        }

        String candidate;
        int maxAttempts = 100;
        int attempts = 0;
        do {
            candidate = documentNumberService.nextFormattedNumber(
                    tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, prefix, branchCode, fiscalYearCode, width);
            attempts++;
            if (attempts > maxAttempts) {
                throw new IllegalStateException("Unable to allocate a unique transaction number after " + maxAttempts + " attempts");
            }
        } while (transactionRepository.existsByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, candidate));

        return candidate;
    }

    private String resolvePosBranchCode(Long branchId) {
        if (branchId == null) {
            return "HO";
        }
        if (jdbcTemplate != null) {
            try {
                List<String> codes = jdbcTemplate.query(
                        "SELECT branch_code FROM branches WHERE id = ?",
                        (rs, rowNum) -> rs.getString("branch_code"),
                        branchId
                );
                if (!codes.isEmpty() && codes.get(0) != null && !codes.get(0).isBlank()) {
                    return codes.get(0).trim().toUpperCase();
                }
            } catch (Exception ignored) {
            }
        }
        return "HO";
    }

    private String resolvePosFiscalYearCode(Long companyId, Long fiscalYearId) {
        if (jdbcTemplate != null) {
            if (fiscalYearId != null && fiscalYearId > 0) {
                try {
                    List<String> codes = jdbcTemplate.query(
                            "SELECT cfy.code FROM company_fiscal_years cfy WHERE cfy.id = ? AND cfy.company_id = ?",
                            (rs, rowNum) -> rs.getString("code"),
                            fiscalYearId, companyId
                    );
                    if (!codes.isEmpty() && codes.get(0) != null && !codes.get(0).isBlank()) {
                        return formatFiscalYearForInvoice(codes.get(0));
                    }
                } catch (Exception ignored) {
                }
            }
            try {
                List<String> codes = jdbcTemplate.query(
                        "SELECT cfy.code FROM company_fiscal_years cfy WHERE cfy.company_id = ? AND cfy.is_active = true ORDER BY cfy.start_date_ad DESC LIMIT 1",
                        (rs, rowNum) -> rs.getString("code"),
                        companyId
                );
                if (!codes.isEmpty() && codes.get(0) != null && !codes.get(0).isBlank()) {
                    return formatFiscalYearForInvoice(codes.get(0));
                }
            } catch (Exception ignored) {
            }
        }
        return currentNepaliFiscalYearCode();
    }

    private String currentNepaliFiscalYearCode() {
        com.erp.platform.common.nepali.date.NepaliDate bs =
                NepaliDateConverter.fromAd(LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu")));
        int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
        return formatFiscalYearForInvoice(startYear + "/" + String.format("%02d", (startYear + 1) % 100));
    }

    private String formatFiscalYearForInvoice(String code) {
        if (code == null || code.isBlank()) return currentNepaliFiscalYearCode();
        String cleaned = code.trim().replace("-", "/");
        if (cleaned.contains("/")) {
            String[] parts = cleaned.split("/");
            if (parts.length == 2) {
                String p1 = parts[0].replaceAll("[^0-9]", "");
                String p2 = parts[1].replaceAll("[^0-9]", "");
                if (p1.length() >= 2 && p2.length() >= 2) {
                    String y1 = p1.length() == 4 ? p1.substring(1) : (p1.length() == 2 ? "0" + p1 : p1);
                    return y1 + "/" + (p2.length() > 2 ? p2.substring(p2.length() - 2) : p2);
                }
            }
        }
        return cleaned;
    }

    /**
     * Builds the idempotent outbound stock request for this transaction. The
     * {@code (referenceType, referenceId)} pair is the idempotency key shared by
     * the issue and its reversal, so a retried checkout after a timeout returns
     * the movements already posted rather than deducting stock twice.
     */
    private StockReceiptRequest buildStockRequest(PosTransaction transaction, String transactionNumber) {
        return buildStockRequest(transaction, transactionNumber, null);
    }

    private StockReceiptRequest buildStockRequest(PosTransaction transaction, String transactionNumber,
                                                  Map<Long, ItemService.ItemResponse> itemCache) {
        // Only inventory-tracked goods consume stock. Non-tracked items (services,
        // and products such as tea, dishes, or sweets that are produced in-house and never purchased)
        // are sold without a stock movement, so a zero on-hand balance never blocks
        // the sale. Unknown items are skipped rather than posted, so a stale catalogue
        // reference cannot create a phantom stock movement.
        List<StockMovementLineRequest> stockLines = transaction.getLines().stream()
                .filter(line -> {
                    ItemService.ItemResponse item = itemCache != null && itemCache.containsKey(line.getItemId())
                            ? itemCache.get(line.getItemId())
                            : itemService.findById(line.getItemId()).orElse(null);
                    return isInventoryIssueRequired(item);
                })
                .map(line -> new StockMovementLineRequest(
                        transaction.getWarehouseId(), line.getItemId(), line.getUomCode(),
                        line.totalPhysicalQuantity(), null, line.getBatchNumber(), line.getExpiryDate(),
                        line.getFreeQty() != null ? line.getFreeQty() : BigDecimal.ZERO, null))
                .toList();
        // The number is allocated before stock is posted, so use the freshly
        // allocated value rather than transaction.getTransactionNumber(), which is
        // only set when the aggregate is completed (after this point).
        String referenceNumber = transactionNumber != null ? transactionNumber : transaction.getTransactionNumber();
        return new StockReceiptRequest(
                STOCK_REFERENCE_TYPE, transaction.getId(), referenceNumber,
                Instant.now(), context.getUserId(), null, stockLines, transaction.getBranchId(),
                transaction.getFiscalYearId());
    }

    private boolean isInventoryIssueRequired(ItemService.ItemResponse item) {
        if (item == null) {
            return false;
        }
        // Non-tracked items consume no stock
        if (!Boolean.TRUE.equals(item.getIsStockable())) {
            return false;
        }
        // Services have no physical warehouse inventory
        if ("SERVICE".equalsIgnoreCase(item.getItemType())) {
            return false;
        }
        // Items that cannot be purchased from suppliers (kitchen prepared dishes, sweets like Lalmohan/Rashbari,
        // coffee/tea, produced in-house) have no vendor warehouse stock receipts to issue from on sale.
        if (Boolean.FALSE.equals(item.getIsPurchasable())) {
            return false;
        }
        // Finished goods produced on demand or kitchen dishes
        if ("FINISHED_GOODS".equalsIgnoreCase(item.getItemType())) {
            return false;
        }
        return true;
    }

    private String hashRequest(CheckoutRequest request) {
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            String json = mapper.writeValueAsString(request);
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash checkout request", ex);
        }
    }
}
