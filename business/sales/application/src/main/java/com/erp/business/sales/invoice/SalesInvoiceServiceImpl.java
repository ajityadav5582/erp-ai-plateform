package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.sales.invoice.dto.CreateDirectSalesInvoiceRequest;
import com.erp.business.sales.invoice.dto.CreateInvoiceRequest;
import com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceDateConstraintsResponse;
import com.erp.business.sales.invoice.dto.InvoiceDecisionRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.business.sales.invoice.dto.SalesInvoiceReprintResponse;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.invoice.dto.TaxInvoiceView;
import com.erp.business.sales.invoice.exception.SalesInvoiceNotFoundException;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.shared.infrastructure.persistence.DocumentNumberConfigRepository;
import com.erp.business.sales.invoice.mapper.SalesInvoiceMapper;
import com.erp.business.sales.invoice.mapper.SalesPrintSupport;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.CompanyInvoiceSettingsService;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.identity.infrastructure.persistence.DistrictRepository;
import com.erp.platform.identity.infrastructure.persistence.LocalLevelRepository;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.salesorder.dto.SalesOrderResponse;
import com.erp.business.sales.delivery.domain.DeliveryStatus;
import com.erp.business.sales.delivery.domain.SalesDelivery;
import com.erp.business.sales.delivery.domain.SalesDeliveryLine;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.business.sales.shared.security.SalesInvoicePermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.event.SalesInvoiceIssuedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Sales (tax) invoice use-case implementation.
 *
 * <p>The IRD invoice number is allocated inside the same transaction as the insert,
 * keeping the series sequential and gap-free. The customer snapshot - including the
 * buyer PAN that a B2B tax invoice must print - is copied from the sales order, and
 * each line's VAT treatment drives the register breakdown the aggregate derives.
 */
@Service
@Transactional
public class SalesInvoiceServiceImpl implements SalesInvoiceService {

    private static final String DOCUMENT_TYPE = "SALES_INVOICE";
    private static final String NUMBER_PREFIX = "INV-";

    private final SalesInvoiceRepository invoiceRepository;
    private final SalesOrderService salesOrderService;
    private final ItemService itemService;
    private final CustomerRepository customerRepository;
    private final SalesInvoiceMapper invoiceMapper;
    private final TaxInvoiceMapper taxInvoiceMapper;
    private final SalesDocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;
    private final SalesReturnRepository salesReturnRepository;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }
    private final CompanyRepository companyRepository;
    private final TaxRateService taxRateService;
    private final com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService;
    private final StockMovementService stockMovementService;
    private final CustomerCreditService customerCreditService;
    private final ApplicationEventPublisher eventPublisher;
    private final JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    private BranchService branchService;

    @Autowired(required = false)
    private DocumentNumberConfigRepository documentNumberConfigRepository;

    @Autowired(required = false)
    private DistrictRepository districtRepository;

    @Autowired(required = false)
    private LocalLevelRepository localLevelRepository;

    @Autowired(required = false)
    private CompanyFiscalYearRepository companyFiscalYearRepository;

    @Autowired(required = false)
    private InvoiceDateComplianceValidator invoiceDateComplianceValidator;

    @Autowired(required = false)
    private CompanyInvoiceSettingsRepository companyInvoiceSettingsRepository;

    @Autowired(required = false)
    private CompanyInvoiceSettingsService companyInvoiceSettingsService;

    @Autowired(required = false)
    private com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService;

    void setBatchSerialTrackingService(
            com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService batchSerialTrackingService) {
        this.batchSerialTrackingService = batchSerialTrackingService;
    }

    void setCompanyInvoiceSettingsSupport(CompanyInvoiceSettingsService settingsService,
                                        CompanyInvoiceSettingsRepository settingsRepository) {
        this.companyInvoiceSettingsService = settingsService;
        this.companyInvoiceSettingsRepository = settingsRepository;
    }

    private com.erp.business.sales.delivery.infrastructure.persistence.SalesDeliveryRepository salesDeliveryRepository;

    @Autowired(required = false)
    public void setSalesDeliveryRepository(
            com.erp.business.sales.delivery.infrastructure.persistence.SalesDeliveryRepository salesDeliveryRepository) {
        this.salesDeliveryRepository = salesDeliveryRepository;
    }

    public SalesInvoiceServiceImpl(SalesInvoiceRepository invoiceRepository,
                                   SalesOrderService salesOrderService,
                                   ItemService itemService,
                                   CustomerRepository customerRepository,
                                   SalesInvoiceMapper invoiceMapper,
                                   TaxInvoiceMapper taxInvoiceMapper,
                                   SalesDocumentNumberService documentNumberService,
                                   BusinessContextAccessor context,
                                   CompanyRepository companyRepository,
                                   TaxRateService taxRateService,
                                   com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService,
                                   StockMovementService stockMovementService,
                                   CustomerCreditService customerCreditService) {
        this(invoiceRepository, salesOrderService, itemService, customerRepository, invoiceMapper, taxInvoiceMapper,
                documentNumberService, context, companyRepository, taxRateService, irdOutboxService, stockMovementService,
                customerCreditService, null, null, null);
    }

    public SalesInvoiceServiceImpl(SalesInvoiceRepository invoiceRepository,
                                   SalesOrderService salesOrderService,
                                   ItemService itemService,
                                   CustomerRepository customerRepository,
                                   SalesInvoiceMapper invoiceMapper,
                                   TaxInvoiceMapper taxInvoiceMapper,
                                   SalesDocumentNumberService documentNumberService,
                                   BusinessContextAccessor context,
                                   CompanyRepository companyRepository,
                                   TaxRateService taxRateService,
                                   com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService,
                                   StockMovementService stockMovementService,
                                   CustomerCreditService customerCreditService,
                                   ApplicationEventPublisher eventPublisher) {
        this(invoiceRepository, salesOrderService, itemService, customerRepository, invoiceMapper, taxInvoiceMapper,
                documentNumberService, context, companyRepository, taxRateService, irdOutboxService, stockMovementService,
                customerCreditService, eventPublisher, null, null);
    }

    @Autowired
    public SalesInvoiceServiceImpl(SalesInvoiceRepository invoiceRepository,
                                   SalesOrderService salesOrderService,
                                   ItemService itemService,
                                   CustomerRepository customerRepository,
                                   SalesInvoiceMapper invoiceMapper,
                                   TaxInvoiceMapper taxInvoiceMapper,
                                   SalesDocumentNumberService documentNumberService,
                                   BusinessContextAccessor context,
                                   CompanyRepository companyRepository,
                                   TaxRateService taxRateService,
                                   com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService,
                                   StockMovementService stockMovementService,
                                   CustomerCreditService customerCreditService,
                                   ApplicationEventPublisher eventPublisher,
                                   @Autowired(required = false) JdbcTemplate jdbcTemplate,
                                   @Autowired(required = false) SalesReturnRepository salesReturnRepository) {
        this.invoiceRepository = invoiceRepository;
        this.salesOrderService = salesOrderService;
        this.itemService = itemService;
        this.customerRepository = customerRepository;
        this.invoiceMapper = invoiceMapper;
        this.taxInvoiceMapper = taxInvoiceMapper;
        this.documentNumberService = documentNumberService;
        this.context = context;
        this.companyRepository = companyRepository;
        this.taxRateService = taxRateService;
        this.irdOutboxService = irdOutboxService;
        this.stockMovementService = stockMovementService;
        this.customerCreditService = customerCreditService;
        this.eventPublisher = eventPublisher;
        this.jdbcTemplate = jdbcTemplate;
        this.salesReturnRepository = salesReturnRepository;
    }

    @Override
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_CREATE)
    public SalesInvoiceResponse createInvoice(Long tenantId, Long companyId, CreateInvoiceRequest request) {
        SalesOrderResponse order = salesOrderService.getOrderById(tenantId, companyId, request.salesOrderId());

        if (order.status() == com.erp.business.sales.salesorder.domain.SalesOrderStatus.DRAFT
                || order.status() == com.erp.business.sales.salesorder.domain.SalesOrderStatus.CANCELLED) {
            throw new IllegalStateException("Cannot create Tax Invoice for Sales Order " + order.soNumber()
                    + ": Order is in " + order.status() + " status. Sales orders must be Confirmed or Delivered before invoicing.");
        }

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Tax Invoice must contain at least one line item.");
        }

        for (InvoiceLineRequest lineRequest : request.lines()) {
            if (lineRequest.quantity() == null || lineRequest.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Invoice line quantity must be greater than zero.");
            }
            if (lineRequest.unitPrice() != null && lineRequest.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Unit price must not be negative.");
            }
        }

        Long branchId = (order.branchId() != null && order.branchId() > 0) ? order.branchId() : null;
        if (branchId == null && request.deliveryId() != null && salesDeliveryRepository != null) {
            branchId = salesDeliveryRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.deliveryId())
                    .map(SalesDelivery::getBranchId)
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
        Long activeFiscalYearId = context.findFiscalYearId();
        Long fiscalYearId = (activeFiscalYearId != null && activeFiscalYearId > 0)
                ? activeFiscalYearId
                : order.fiscalYearId();
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, request.invoiceDate());
        }
        validateInvoiceDateCompliance(tenantId, companyId, branchId, fiscalYearId, request.invoiceDate());

        // A tax invoice requires a VAT-registered seller (company) and a buyer PAN.
        // PAN-only companies or abbreviated tax invoices set isTaxInvoice = false.
        // Drafts receive a temporary DRAFT-* key; sequential fiscal numbering is allocated only when issued.
        java.util.Optional<com.erp.platform.identity.domain.Company> companyOpt = companyRepository.findById(companyId);
        boolean companyVatRegistered = companyOpt
                .map(c -> c.isVatEffectiveAsOf(request.invoiceDate()))
                .orElse(false);
        boolean companyExciseEnabled = companyOpt
                .map(com.erp.platform.identity.domain.Company::isExciseSelfReleaseEnabled)
                .orElse(true);
        SalesInvoiceType invoiceType = request.invoiceType() != null
                ? request.invoiceType()
                : SalesInvoiceType.TAX_INVOICE;
        boolean isTaxInvoice = invoiceType != SalesInvoiceType.ABBREVIATED_TAX_INVOICE
                && companyVatRegistered
                && order.customerPanNumber() != null && !order.customerPanNumber().isBlank();

        SalesInvoice invoice = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), order.id(), order.soNumber(),
                request.deliveryId(), null,
                order.customerId(), order.customerCode(), order.customerName(),
                order.customerPanNumber(), request.invoiceDate(), request.transactionDate(), request.dueDate(),
                isTaxInvoice, invoiceType, order.currency(), fiscalYearId, branchId,
                request.notes());
        invoice.assignScope(tenantId, companyId);

        int lineNumber = 1;
        for (InvoiceLineRequest lineRequest : request.lines()) {
            invoice.addLine(buildLine(lineNumber++, lineRequest, companyVatRegistered, companyExciseEnabled));
        }

        return invoiceMapper.toResponse(invoiceRepository.save(invoice));
    }

    @Override
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_CREATE)
    public SalesInvoiceResponse createDirectInvoice(Long tenantId, Long companyId, CreateDirectSalesInvoiceRequest request) {
        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(request.branchId())
                : request.branchId();

        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Tax Invoice must contain at least one line item.");
        }

        for (InvoiceLineRequest lineRequest : request.lines()) {
            if (lineRequest.quantity() == null || lineRequest.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Invoice line quantity must be greater than zero.");
            }
            if (lineRequest.unitPrice() != null && lineRequest.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Unit price must not be negative.");
            }
        }

        String customerCode = "WALK-IN";
        String customerName = "Cash Customer";
        String customerPan = request.customerPanNumber();

        if (request.customerId() != null) {
            Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.customerId())
                    .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + request.customerId()));
            customerCode = customer.getCode();
            customerName = customer.getName();
            if (customer.getPanNumber() != null && !customer.getPanNumber().isBlank()) {
                customerPan = customer.getPanNumber();
            }
        } else if (request.customerName() != null && !request.customerName().isBlank()) {
            customerName = request.customerName().trim();
        }

        Long fiscalYearId = (request.fiscalYearId() != null && request.fiscalYearId() > 0)
                ? request.fiscalYearId()
                : context.findFiscalYearId();
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, request.invoiceDate());
        }
        validateInvoiceDateCompliance(tenantId, companyId, branchId, fiscalYearId, request.invoiceDate());

        java.util.Optional<com.erp.platform.identity.domain.Company> companyOpt = companyRepository.findById(companyId);
        boolean companyVatRegistered = companyOpt
                .map(c -> c.isVatEffectiveAsOf(request.invoiceDate()))
                .orElse(false);
        boolean companyExciseEnabled = companyOpt
                .map(com.erp.platform.identity.domain.Company::isExciseSelfReleaseEnabled)
                .orElse(true);
        SalesInvoiceType invoiceType = request.invoiceType() != null
                ? request.invoiceType()
                : SalesInvoiceType.TAX_INVOICE;
        boolean isTaxInvoice = invoiceType != SalesInvoiceType.ABBREVIATED_TAX_INVOICE
                && companyVatRegistered
                && customerPan != null && !customerPan.isBlank();

        SalesInvoice invoice = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), null, null,
                null, null,
                request.customerId(), customerCode, customerName,
                customerPan, request.invoiceDate(), request.transactionDate(), request.dueDate(),
                isTaxInvoice, invoiceType, "NPR", fiscalYearId, branchId,
                request.notes());
        invoice.assignScope(tenantId, companyId);
        if (Boolean.TRUE.equals(request.isSettled())) {
            invoice.assignPaymentMethod(
                    request.paymentMethod() != null && !request.paymentMethod().isBlank()
                            ? request.paymentMethod() : "CASH");
        } else {
            invoice.assignPaymentMethod(
                    request.paymentMethod() != null && !request.paymentMethod().isBlank()
                            ? request.paymentMethod() : "CREDIT");
        }

        int lineNumber = 1;
        for (InvoiceLineRequest lineRequest : request.lines()) {
            invoice.addLine(buildLine(lineNumber++, lineRequest, companyVatRegistered, companyExciseEnabled));
        }

        invoice.validateAbbreviatedTaxInvoiceRules();

        if (request.customerId() != null) {
            customerCreditService.validateCreditLimit(tenantId, companyId, request.customerId(),
                    invoice.getTotalAmount(), "Direct Tax Invoice");
        }

        String invoiceNumber = allocateSequentialInvoiceNumber(
                tenantId, companyId, branchId, fiscalYearId, request.invoiceDate());
        validateInvoiceDateCompliance(tenantId, companyId, branchId, fiscalYearId, request.invoiceDate());
        invoice.issue(currentActorDisplay(), invoiceNumber);

        SalesInvoice saved = invoiceRepository.save(invoice);

        if (batchSerialTrackingService != null) {
            List<InvoiceLineRequest> lineRequests = request.lines();
            List<SalesInvoiceLine> savedLines = saved.getLines();
            for (int i = 0; i < savedLines.size(); i++) {
                SalesInvoiceLine line = savedLines.get(i);
                InvoiceLineRequest lineReq = i < lineRequests.size() ? lineRequests.get(i) : null;
                allocateTrackingForLine(
                        tenantId, companyId, saved.getBranchId(), saved.getId(), saved.getInvoiceDate(),
                        line,
                        lineReq != null ? lineReq.batchNumber() : line.getBatchNumber(),
                        lineReq != null ? lineReq.serialNumbers() : null);
            }
            saved = invoiceRepository.save(saved);
        }

        // Decrement warehouse inventory atomically if warehouse specified
        if (request.warehouseId() != null && stockMovementService != null) {
            List<StockMovementLineRequest> stockLines = new java.util.ArrayList<>();
            for (SalesInvoiceLine line : saved.getLines()) {
                ItemService.ItemResponse item = itemService.findById(line.getItemId()).orElse(null);
                if (item != null && Boolean.TRUE.equals(item.getIsStockable())
                        && !"SERVICE".equalsIgnoreCase(item.getItemType())
                        && !Boolean.FALSE.equals(item.getIsPurchasable())
                        && !"FINISHED_GOODS".equalsIgnoreCase(item.getItemType())) {
                    stockLines.add(new StockMovementLineRequest(
                            request.warehouseId(), line.getItemId(), line.getUomCode(), line.totalPhysicalQuantity(),
                            null, line.getBatchNumber(), line.getExpiryDate(),
                            line.getFreeQty() != null ? line.getFreeQty() : BigDecimal.ZERO, null
                    ));
                }
            }
            if (!stockLines.isEmpty()) {
                StockReceiptRequest stockRequest = new StockReceiptRequest(
                        "SALES_INVOICE", saved.getId(), saved.getInvoiceNumber(),
                        Instant.now(), currentUser(), "Direct Sales Tax Invoice Outbound Issue", stockLines, invoice.getBranchId(),
                        saved.getFiscalYearId()
                );
                stockMovementService.postIssue(stockRequest);
            }
        }

        // IRD CBMS outbox enqueue
        com.erpai.integration.ird.port.FiscalBillCommand command = new com.erpai.integration.ird.port.FiscalBillCommand(
                saved.getTenantId(),
                saved.getCompanyId(),
                saved.getInvoiceNumber(),
                null,
                null,
                saved.getCustomerPanNumber(),
                saved.getCustomerName() != null ? saved.getCustomerName() : "Cash Customer",
                saved.getTotalAmount(),
                saved.getTaxableAmount(),
                saved.getVatAmount(),
                saved.getExemptAmount(),
                true,
                saved.getInvoiceDate()
        );

        irdOutboxService.enqueueSalesBill(saved.getTenantId(), saved.getCompanyId(), saved.getId(), command,
                com.erpai.integration.ird.outbox.entity.IrdSourceModule.SALES);

        // Instant settlement if requested
        if (Boolean.TRUE.equals(request.isSettled()) && saved.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
            saved.recordPayment(saved.getTotalAmount());
        }

        SalesInvoice committed = invoiceRepository.save(saved);
        if (!Boolean.TRUE.equals(request.suppressAccountingEvent())) {
            publishInvoiceIssuedEvent(committed);
        }
        return invoiceMapper.toResponse(committed);
    }

    @Override
    public SalesInvoiceResponse createPosInvoice(Long tenantId, Long companyId, CreatePosInvoiceRequest request) {
        java.util.Optional<SalesInvoice> existing = invoiceRepository
                .findByTenantIdAndCompanyIdAndPosTransactionId(tenantId, companyId, request.posTransactionId());
        if (existing.isPresent()) {
            return invoiceMapper.toResponse(existing.get());
        }

        if (request.branchId() != null) {
            if (branchScopeGuard != null) {
                var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.isAuthenticated()
                        && !(auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken)) {
                    branchScopeGuard.assertBranchAccess(request.branchId());
                } else {
                    branchScopeGuard.verifyBranchOwnership(tenantId, companyId, request.branchId());
                }
            }
            Long selectedBranch = BranchReadScope.resolveReadBranchId();
            if (selectedBranch != null && !selectedBranch.equals(request.branchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + request.branchId() + " does not match selected branch " + selectedBranch);
            }
        }

        String customerCode = "WALK-IN";
        String customerName = "Walk-in Customer";
        String customerPan = request.customerPanNumber();

        if (request.customerId() != null) {
            Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.customerId())
                    .orElse(null);
            if (customer != null) {
                customerCode = customer.getCode();
                customerName = customer.getName();
                if (customer.getPanNumber() != null && !customer.getPanNumber().isBlank()) {
                    customerPan = customer.getPanNumber();
                }
            } else if (request.customerCode() != null && !request.customerCode().isBlank()) {
                customerCode = request.customerCode().trim();
            }
        } else if (request.customerCode() != null && !request.customerCode().isBlank()) {
            customerCode = request.customerCode().trim();
        }

        if (request.customerName() != null && !request.customerName().isBlank()) {
            customerName = request.customerName().trim();
        }

        Long branchId = request.branchId() != null ? request.branchId() : BranchContext.getBranchId();
        Long fiscalYearId = context.findFiscalYearId();
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, request.invoiceDate());
        }
        validatePosInvoiceDateCompliance(tenantId, companyId, branchId, fiscalYearId, request.invoiceDate());

        java.util.Optional<com.erp.platform.identity.domain.Company> companyOpt = companyRepository.findById(companyId);
        boolean companyVatRegistered = companyOpt
                .map(c -> c.isVatEffectiveAsOf(request.invoiceDate()))
                .orElse(false);
        boolean companyExciseEnabled = companyOpt
                .map(com.erp.platform.identity.domain.Company::isExciseSelfReleaseEnabled)
                .orElse(true);
        SalesInvoiceType invoiceType = request.invoiceType() != null
                ? request.invoiceType()
                : SalesInvoiceType.TAX_INVOICE;
        boolean isTaxInvoice = invoiceType != SalesInvoiceType.ABBREVIATED_TAX_INVOICE
                && companyVatRegistered
                && customerPan != null && !customerPan.isBlank();

        SalesInvoice invoice = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), null, null,
                null, null,
                request.customerId(), customerCode, customerName,
                customerPan, request.invoiceDate(), null,
                isTaxInvoice, invoiceType, "NPR", fiscalYearId, branchId,
                request.notes());
        invoice.setPosTransactionId(request.posTransactionId());
        invoice.assignScope(tenantId, companyId);
        invoice.assignPaymentMethod(
                request.paymentMethod() != null && !request.paymentMethod().isBlank()
                        ? request.paymentMethod() : "CASH");

        int lineNumber = 1;
        for (InvoiceLineRequest lineRequest : request.lines()) {
            invoice.addLine(buildLine(lineNumber++, lineRequest, companyVatRegistered, companyExciseEnabled));
        }

        invoice.applyPosAdjustments(
                request.discountAmount(),
                request.serviceChargeAmount(),
                request.deliveryCharge(),
                companyVatRegistered);

        invoice.validateAbbreviatedTaxInvoiceRules();

        String invoiceNumber = allocateSequentialInvoiceNumber(
                tenantId, companyId, branchId, fiscalYearId, request.invoiceDate());
        validatePosInvoiceDateCompliance(tenantId, companyId, branchId, fiscalYearId, request.invoiceDate());
        invoice.issue(currentActorDisplay(), invoiceNumber);

        SalesInvoice saved = invoiceRepository.save(invoice);
        BigDecimal immediatePayment = resolvePosImmediatePayment(request, saved.getTotalAmount());
        if (immediatePayment.signum() > 0) {
            saved.recordPayment(immediatePayment);
        }
        saved = invoiceRepository.save(saved);

        // IRD CBMS outbox enqueue (POS-originated invoices are issued immediately)
        com.erpai.integration.ird.port.FiscalBillCommand command = new com.erpai.integration.ird.port.FiscalBillCommand(
                saved.getTenantId(),
                saved.getCompanyId(),
                saved.getInvoiceNumber(),
                null,
                null,
                saved.getCustomerPanNumber(),
                saved.getCustomerName() != null ? saved.getCustomerName() : "Cash Customer",
                saved.getTotalAmount(),
                saved.getTaxableAmount(),
                saved.getVatAmount(),
                saved.getExemptAmount(),
                true,
                java.time.LocalDate.now()
        );
        irdOutboxService.enqueueSalesBill(saved.getTenantId(), saved.getCompanyId(), saved.getId(), command,
                com.erpai.integration.ird.outbox.entity.IrdSourceModule.SALES);

        return invoiceMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesInvoiceResponse getInvoiceById(Long tenantId, Long companyId, Long id) {
        return toResponseWithFormat(loadInvoice(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesInvoiceResponse getInvoiceByNumber(Long tenantId, Long companyId, String invoiceNumber) {
        SalesInvoice invoice = invoiceRepository
                .findByTenantIdAndCompanyIdAndInvoiceNumber(tenantId, companyId, invoiceNumber)
                .orElseThrow(() -> new SalesInvoiceNotFoundException(
                        "Sales invoice not found with number: " + invoiceNumber));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && invoice.getBranchId() != null
                && !selectedBranch.equals(invoice.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales invoice " + invoice.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && invoice.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(invoice.getBranchId());
        }

        return toResponseWithFormat(invoice);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesInvoiceResponse getInvoiceByOrder(Long tenantId, Long companyId, Long salesOrderId) {
        SalesInvoice invoice = invoiceRepository
                .findFirstByTenantIdAndCompanyIdAndSalesOrderIdOrderByInvoiceDateDesc(tenantId, companyId, salesOrderId)
                .orElseThrow(() -> new SalesInvoiceNotFoundException(
                        "Sales invoice not found for order: " + salesOrderId));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && invoice.getBranchId() != null
                && !selectedBranch.equals(invoice.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales invoice " + invoice.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && invoice.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(invoice.getBranchId());
        }

        return toResponseWithFormat(invoice);
    }

    /**
     * Resolves the branch a read must be scoped to, failing closed when no branch
     * is selected. This removes the historical “no branch ⇒ all branches” fallback
     * so an unscoped request can never leak other branches' invoices.
     */
    private Long requireReadBranch() {
        Long branchId = BranchReadScope.resolveReadBranchId();
        if (branchId == null) {
            throw new MissingBranchContextException();
        }
        return branchId;
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public Page<SalesInvoiceResponse> listInvoices(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return invoiceRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                .map(invoiceMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public Page<SalesInvoiceResponse> listInvoices(Long tenantId, Long companyId,
                                                   Long customerId, Long branchId,
                                                   boolean includeAllBranches, Pageable pageable) {
        if (customerId == null && branchId == null && !includeAllBranches) {
            return listInvoices(tenantId, companyId, pageable);
        }
        Long resolvedBranch;
        if (branchScopeGuard != null) {
            resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        } else if (includeAllBranches) {
            resolvedBranch = null;
        } else {
            resolvedBranch = branchId != null ? branchId : requireReadBranch();
        }
        if (resolvedBranch != null && isHeadOfficeBranch(tenantId, companyId, resolvedBranch)) {
            return invoiceRepository.findByFiltersHeadOffice(tenantId, companyId, customerId, resolvedBranch, pageable)
                    .map(invoiceMapper::toResponse);
        }
        return invoiceRepository.findByFiltersStrict(tenantId, companyId, customerId, resolvedBranch, pageable)
                .map(invoiceMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public Page<SalesInvoiceResponse> listInvoicesByStatus(Long tenantId, Long companyId,
                                                           SalesInvoiceStatus status, Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return invoiceRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                .map(invoiceMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public Page<SalesInvoiceResponse> listInvoicesByCustomer(Long tenantId, Long companyId,
                                                             Long customerId, Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch, pageable)
                .map(invoiceMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public Page<SalesInvoiceResponse> searchInvoices(Long tenantId, Long companyId, String term, Pageable pageable) {
        Long selectedBranch = requireReadBranch();
        return invoiceRepository.searchByNumberAndBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                .map(invoiceMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public List<SalesInvoiceResponse> listOutstandingInvoices(Long tenantId, Long companyId) {
        Long selectedBranch = requireReadBranch();
        List<SalesInvoice> invoices = invoiceRepository
                .findByTenantIdAndCompanyIdAndStatusInAndBalanceAmountGreaterThanAndBranchOrNullOrderByIdDesc(
                        tenantId, companyId,
                        List.of(SalesInvoiceStatus.ISSUED, SalesInvoiceStatus.PARTIALLY_PAID),
                        BigDecimal.ZERO, selectedBranch);
        return invoices.stream().map(invoiceMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public List<Long> getInvoicedOrderIds(Long tenantId, Long companyId) {
        Long selectedBranch = requireReadBranch();
        return invoiceRepository.findInvoicedSalesOrderIdsByBranch(tenantId, companyId, selectedBranch);
    }

    private void assertInvoiceFiscalYearWritable(SalesInvoice invoice) {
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
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_ISSUE)
    public SalesInvoiceResponse issueInvoice(Long tenantId, Long companyId, Long id) {
        SalesInvoice invoice = loadInvoiceForUpdate(tenantId, companyId, id);
        assertInvoiceFiscalYearWritable(invoice);

        if (invoice.getStatus() != SalesInvoiceStatus.DRAFT) {
            throw new IllegalStateException("Invoice " + invoice.getInvoiceNumber()
                    + " cannot be issued because it is already in " + invoice.getStatus() + " status.");
        }
        if (invoice.getLines() == null || invoice.getLines().isEmpty()) {
            throw new IllegalStateException("Cannot issue Tax Invoice " + invoice.getInvoiceNumber()
                    + ": Invoice has no line items.");
        }
        invoice.validateAbbreviatedTaxInvoiceRules();

        if (invoice.getCustomerId() != null) {
            customerCreditService.validateCreditLimit(tenantId, companyId, invoice.getCustomerId(),
                    invoice.getTotalAmount(), "Sales Invoice " + invoice.getInvoiceNumber());
        }

        SalesDelivery postedDelivery = resolvePostedDelivery(tenantId, companyId, invoice);
        if (invoice.getBranchId() == null || invoice.getBranchId() <= 0) {
            Long fallbackBranch = null;
            if (postedDelivery != null && postedDelivery.getBranchId() != null && postedDelivery.getBranchId() > 0) {
                fallbackBranch = postedDelivery.getBranchId();
            } else if (invoice.getDeliveryId() != null && salesDeliveryRepository != null) {
                fallbackBranch = salesDeliveryRepository
                        .findByTenantIdAndCompanyIdAndId(tenantId, companyId, invoice.getDeliveryId())
                        .map(SalesDelivery::getBranchId)
                        .filter(bId -> bId != null && bId > 0)
                        .orElse(null);
            }
            if (fallbackBranch == null) {
                fallbackBranch = branchScopeGuard != null
                        ? branchScopeGuard.currentBranchOrNull()
                        : BranchContext.getBranchId();
            }
            invoice.assignBranchIfMissing(fallbackBranch);
        }

        String assignedInvoiceNumber = invoice.isDraftNumber()
                ? allocateSequentialInvoiceNumber(
                        tenantId, companyId, invoice.getBranchId(),
                        invoice.getFiscalYearId(), invoice.getInvoiceDate())
                : invoice.getInvoiceNumber();
        validateInvoiceDateCompliance(
                tenantId, companyId, invoice.getBranchId(),
                invoice.getFiscalYearId(), invoice.getInvoiceDate());

        if (batchSerialTrackingService != null) {
            // Stock for a posted delivery has already left the warehouse: the delivery's
            // postDelivery() consumed the FEFO batch quantity for the delivered (+ free) units.
            // Re-running FEFO allocation here would deduct the same batch a second time
            // (double deduction) and drive the batch to 0 while the ledger still shows stock.
            // Only direct/cash invoices with no posted delivery deduct batches on issue.
            if (postedDelivery != null) {
                // Preserve the delivery's batch/expiry on the invoice lines for the tax
                // invoice display and the audit trail, without touching batch quantities.
                copyDeliveryTrackingToInvoiceLines(postedDelivery, invoice);
            } else {
                for (SalesInvoiceLine line : invoice.getLines()) {
                    allocateTrackingForLine(
                            tenantId, companyId, invoice.getBranchId(), invoice.getId(), invoice.getInvoiceDate(),
                            line, line.getBatchNumber(), null);
                }
            }
        }

        invoice.issue(currentActorDisplay(), assignedInvoiceNumber);

        // IRD CBMS outbox enqueue (only for issued invoices)
        com.erpai.integration.ird.port.FiscalBillCommand command = new com.erpai.integration.ird.port.FiscalBillCommand(
                invoice.getTenantId(),
                invoice.getCompanyId(),
                invoice.getInvoiceNumber(),
                null,
                null,
                invoice.getCustomerPanNumber(),
                invoice.getCustomerName() != null ? invoice.getCustomerName() : "Cash Customer",
                invoice.getTotalAmount(),
                invoice.getTaxableAmount(),
                invoice.getVatAmount(),
                invoice.getExemptAmount(),
                true,
                java.time.LocalDate.now()
        );

        irdOutboxService.enqueueSalesBill(invoice.getTenantId(), invoice.getCompanyId(), invoice.getId(), command,
                com.erpai.integration.ird.outbox.entity.IrdSourceModule.SALES);

        SalesInvoice committed = invoiceRepository.save(invoice);
        publishInvoiceIssuedEvent(committed);
        return invoiceMapper.toResponse(committed);
    }

    @Override
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_CANCEL)
    public SalesInvoiceResponse cancelInvoice(Long tenantId, Long companyId, Long id,
                                              InvoiceDecisionRequest request) {
        SalesInvoice invoice = loadInvoice(tenantId, companyId, id);

        if (invoice.getStatus() == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Invoice " + invoice.getInvoiceNumber() + " is already cancelled.");
        }
        if (invoice.getPaidAmount() != null && invoice.getPaidAmount().compareTo(BigDecimal.ZERO) > 0) {
            throw new IllegalStateException("Cannot cancel Tax Invoice " + invoice.getInvoiceNumber()
                    + ": Payments totaling NPR " + invoice.getPaidAmount()
                    + " have already been received. Under Nepal IRD regulations, please issue a Sales Return / Credit Note (अनुसूची ७) to refund the customer instead.");
        }
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("Cancellation reason (cancel_reason) is required to cancel Invoice "
                    + invoice.getInvoiceNumber() + ".");
        }

        if (salesReturnRepository != null
                && salesReturnRepository.existsByTenantIdAndCompanyIdAndInvoiceIdAndStatusNot(
                        tenantId, companyId, id, ReturnStatus.CANCELLED)) {
            throw new IllegalStateException("Cannot cancel Tax Invoice " + invoice.getInvoiceNumber()
                    + ": Active Credit Note / Sales Return exists against it.");
        }

        Company company = companyRepository.findById(companyId).orElse(null);
        LocalDate effectiveLockDate = company != null
                ? (company.getBooksLockDate() != null ? company.getBooksLockDate() : company.getBooksClosedUpTo())
                : null;
        if (effectiveLockDate != null
                && invoice.getInvoiceDate() != null
                && !invoice.getInvoiceDate().isAfter(effectiveLockDate)) {
            throw new IllegalStateException("Cannot cancel Tax Invoice " + invoice.getInvoiceNumber()
                    + ": Invoice date (" + invoice.getInvoiceDate()
                    + ") is on or before the company's books lock date ("
                    + effectiveLockDate
                    + "). Please issue a credit note dated today instead.");
        }

        assertInvoiceFiscalYearWritable(invoice);

        if (batchSerialTrackingService != null) {
            batchSerialTrackingService.releaseOutboundForInvoice(tenantId, companyId, id);
        }

        // Cancelling a posted (ISSUED / PARTIALLY_PAID) invoice is only allowed within
        // the same Bikram Sambat month.
        if (invoice.getStatus() == SalesInvoiceStatus.ISSUED || invoice.getStatus() == SalesInvoiceStatus.PARTIALLY_PAID) {
            NepaliDate invoiceBs = NepaliDateConverter.fromAd(invoice.getInvoiceDate());
            NepaliDate todayBs = NepaliDateConverter.fromAd(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu")));
            if (invoiceBs.year() != todayBs.year() || invoiceBs.month() != todayBs.month()) {
                throw new IllegalStateException("Cannot cancel Tax Invoice " + invoice.getInvoiceNumber()
                        + ": Invoice date (" + invoiceBs + ") is not in the current Bikram Sambat month ("
                        + todayBs + "). Under Nepal IRD rules, posted invoices from prior BS months "
                        + "must be reversed via a Sales Return / Credit Note (अनुसूची ७) instead.");
            }
        } else if (invoice.getStatus() != SalesInvoiceStatus.DRAFT) {
            throw new IllegalStateException("Cannot cancel Tax Invoice " + invoice.getInvoiceNumber()
                    + " in status " + invoice.getStatus() + ".");
        }

        invoice.cancel(currentUser(), request.reason().trim());
        SalesInvoice saved = invoiceRepository.save(invoice);

        // Enqueue a void/cancel event to the IRD CBMS outbox referencing the original invoice.
        if (irdOutboxService != null) {
            String sellerPan = company != null && company.getPanNumber() != null ? company.getPanNumber() : "";
            String fiscalYear = resolveFiscalYearCode(companyId, invoice.getFiscalYearId());
            String buyerPan = invoice.getCustomerPanNumber() != null ? invoice.getCustomerPanNumber() : "";
            String buyerName = invoice.getCustomerName() != null ? invoice.getCustomerName() : "Cash Customer";
            com.erpai.integration.ird.port.FiscalBillCommand cmd = new com.erpai.integration.ird.port.FiscalBillCommand(
                    tenantId, companyId, invoice.getInvoiceNumber(),
                    fiscalYear,
                    sellerPan,
                    buyerPan,
                    buyerName,
                    invoice.getTotalAmount(),
                    invoice.getTaxableAmount(),
                    invoice.getVatAmount(),
                    invoice.getExemptAmount(),
                    false,
                    invoice.getInvoiceDate());
            irdOutboxService.enqueueSalesBill(tenantId, companyId, id, cmd);
        }

        return invoiceMapper.toResponse(saved);
    }

    @Override
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesInvoiceResponse recordPayment(Long tenantId, Long companyId, Long id, BigDecimal amount) {
        SalesInvoice invoice = loadInvoice(tenantId, companyId, id);
        invoice.recordPayment(amount);
        return invoiceMapper.toResponse(invoiceRepository.save(invoice));
    }

    @Override
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesInvoiceResponse reversePayment(Long tenantId, Long companyId, Long id, BigDecimal amount) {
        SalesInvoice invoice = loadInvoice(tenantId, companyId, id);
        invoice.reversePayment(amount);
        return invoiceMapper.toResponse(invoiceRepository.save(invoice));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public TaxInvoiceView getTaxInvoiceView(Long tenantId, Long companyId, Long id) {
        SalesInvoice invoice = loadInvoice(tenantId, companyId, id);
        String buyerAddress = customerRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, invoice.getCustomerId())
                .map(Customer::getAddress)
                .orElse(null);
        Company company = companyRepository.findById(companyId).orElse(null);
        String sellerName = SalesPrintSupport.resolveSellerName(company);
        String sellerPan = company != null ? company.getPanNumber() : "";
        String sellerAddress = SalesPrintSupport.resolveCompanyAddress(company, districtRepository, localLevelRepository);
        String fiscalYear = resolveFiscalYearCode(companyId, invoice.getFiscalYearId());
        String billFormat = resolveBillFormat(invoice);
        TaxInvoiceView view = taxInvoiceMapper.toView(
                invoice, sellerName, sellerPan, sellerAddress, buyerAddress,
                fiscalYear, invoice.getPaymentMethod(), billFormat);
        return SalesPrintSupport.applyStampAndSignature(
                view, tenantId, companyId, companyInvoiceSettingsRepository);
    }

    private SalesInvoiceResponse toResponseWithFormat(SalesInvoice invoice) {
        SalesInvoiceResponse response = invoiceMapper.toResponse(invoice);
        if (response == null || (companyInvoiceSettingsService == null && companyInvoiceSettingsRepository == null)) {
            return response;
        }
        return response.withBillFormat(resolveBillFormat(invoice));
    }

    private String resolveBillFormat(SalesInvoice invoice) {
        String docType = invoice.getInvoiceType() != null
                ? invoice.getInvoiceType().name()
                : (Boolean.TRUE.equals(invoice.getIsTaxInvoice()) ? "TAX_INVOICE" : "INVOICE");
        return SalesPrintSupport.resolveBillFormat(
                invoice.getTenantId(),
                invoice.getCompanyId(),
                invoice.getCustomerPanNumber(),
                docType,
                invoice.getTotalAmount(),
                companyInvoiceSettingsService,
                companyInvoiceSettingsRepository
        );
    }

    @Override
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesInvoiceReprintResponse reprintInvoice(Long tenantId, Long companyId, Long id) {
        return reprintInvoice(tenantId, companyId, id, null);
    }

    @Override
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesInvoiceReprintResponse reprintInvoice(Long tenantId, Long companyId, Long id, String paperSize) {
        SalesInvoice invoice = loadInvoice(tenantId, companyId, id);
        if (invoice.getStatus() == SalesInvoiceStatus.DRAFT || invoice.getStatus() == SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException(
                    "Cannot print invoice " + invoice.getInvoiceNumber() + " in status " + invoice.getStatus()
                            + ". Only issued invoices may be officially printed.");
        }
        String actor = currentUser();
        int newCount = invoice.recordPrint(paperSize, actor, java.time.Instant.now());
        invoiceRepository.save(invoice);

        if (jdbcTemplate != null) {
            try {
                Long userId = null;
                try {
                    userId = Long.valueOf(actor);
                } catch (NumberFormatException ignored) {
                }
                jdbcTemplate.update(
                        "INSERT INTO fiscal_audit_logs (tenant_id, company_id, branch_id, action_type, entity_name, entity_id, user_id, user_name, details_json) "
                                + "VALUES (?, ?, ?, 'INVOICE_REPRINTED', 'SalesInvoice', ?, ?, ?, ?)",
                        invoice.getTenantId(),
                        invoice.getCompanyId(),
                        invoice.getBranchId(),
                        String.valueOf(invoice.getId()),
                        userId,
                        context.getCurrentUserFullName(),
                        "{\"invoiceNumber\":\"" + invoice.getInvoiceNumber() + "\",\"printCount\":" + newCount
                                + ",\"printPaperSize\":\"" + invoice.getPrintPaperSize() + "\"}"
                );
            } catch (Exception ignored) {
                // Keep print operational even when fiscal_audit_logs is absent in isolated tests.
            }
        }

        boolean isCopy = newCount > 1;
        int copyNumber = Math.max(0, newCount - 1);
        return new SalesInvoiceReprintResponse(
                isCopy, copyNumber, newCount, invoice.getFirstPrintedAt(), invoice.getPrintPaperSize());
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public InvoiceDateConstraintsResponse getInvoiceDateConstraints(Long tenantId, Long companyId,
                                                                    Long branchId, Long fiscalYearId) {
        Long resolvedBranch = branchId;
        if (resolvedBranch == null) {
            resolvedBranch = BranchReadScope.resolveReadBranchId();
        }
        if (resolvedBranch == null && branchScopeGuard != null) {
            try {
                resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranch(null, true);
            } catch (Exception ignored) {
                resolvedBranch = null;
            }
        }
        Long resolvedFy = (fiscalYearId != null && fiscalYearId > 0) ? fiscalYearId : context.findFiscalYearId();
        return resolveValidator().getConstraints(tenantId, companyId, resolvedBranch, resolvedFy);
    }

    private void validateInvoiceDateCompliance(Long tenantId, Long companyId, Long branchId,
                                               Long fiscalYearId, java.time.LocalDate invoiceDate) {
        resolveValidator().validate(tenantId, companyId, branchId, fiscalYearId, invoiceDate);
    }

    private void validatePosInvoiceDateCompliance(Long tenantId, Long companyId, Long branchId,
                                                  Long fiscalYearId, java.time.LocalDate invoiceDate) {
        resolveValidator().validateForPosMaterialization(tenantId, companyId, branchId, fiscalYearId, invoiceDate);
    }

    private InvoiceDateComplianceValidator resolveValidator() {
        if (invoiceDateComplianceValidator != null) {
            return invoiceDateComplianceValidator;
        }
        return new InvoiceDateComplianceValidator(companyRepository, companyFiscalYearRepository, invoiceRepository);
    }

    private String resolveCompanyAddress(Company company) {
        return SalesPrintSupport.resolveCompanyAddress(company, districtRepository, localLevelRepository);
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private SalesInvoice loadInvoice(Long tenantId, Long companyId, Long id) {
        SalesInvoice invoice = invoiceRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new SalesInvoiceNotFoundException(
                        "Sales invoice not found with ID: " + id));
        return verifyBranchAccess(id, invoice);
    }

    private SalesInvoice loadInvoiceForUpdate(Long tenantId, Long companyId, Long id) {
        SalesInvoice invoice = invoiceRepository.findByTenantIdAndCompanyIdAndIdForUpdate(tenantId, companyId, id)
                .or(() -> invoiceRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id))
                .orElseThrow(() -> new SalesInvoiceNotFoundException(
                        "Sales invoice not found with ID: " + id));
        return verifyBranchAccess(id, invoice);
    }

    private SalesInvoice verifyBranchAccess(Long id, SalesInvoice invoice) {
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && invoice.getBranchId() != null
                && !selectedBranch.equals(invoice.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales invoice " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && invoice.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(invoice.getBranchId());
        }

        return invoice;
    }

    private String allocateSequentialInvoiceNumber(Long tenantId, Long companyId, Long branchId,
                                                   Long fiscalYearId, java.time.LocalDate invoiceDate) {
        String branchCode = resolveBranchCode(tenantId, companyId, branchId);
        String fiscalYearCode = resolveFiscalYearCode(companyId, fiscalYearId);
        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + invoiceDate.getYear();
        String[] fmt = resolveInvoiceNumberFormat(tenantId, companyId, branchId);
        return documentNumberService.nextFormattedNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey,
                fmt[0], branchCode, fiscalYearCode, Integer.parseInt(fmt[1]));
    }

    private SalesInvoiceLine buildLine(int lineNumber, InvoiceLineRequest request) {
        return buildLine(lineNumber, request, true, true);
    }

    private SalesInvoiceLine buildLine(int lineNumber, InvoiceLineRequest request, boolean companyVatRegistered) {
        return buildLine(lineNumber, request, companyVatRegistered, true);
    }

    private SalesInvoiceLine buildLine(int lineNumber, InvoiceLineRequest request,
                                       boolean companyVatRegistered, boolean companyExciseEnabled) {
        ItemService.ItemResponse item = itemService.findById(request.itemId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Item not found with ID: " + request.itemId()));

        VatType vatType = request.vatType();
        if (vatType == null) {
            String itemTax = item.getTaxabilityType();
            if (itemTax != null) {
                vatType = switch (itemTax.toUpperCase()) {
                    case "EXEMPT" -> VatType.EXEMPT;
                    case "ZERO_RATED" -> VatType.ZERO_RATED;
                    case "EXPORT" -> VatType.EXPORT;
                    default -> VatType.TAXABLE;
                };
            } else {
                vatType = VatType.TAXABLE;
            }
        }

        if (!companyVatRegistered) {
            vatType = VatType.EXEMPT;
        }

        BigDecimal unitPrice = request.unitPrice();
        BigDecimal vatRate = request.vatRate();

        if (!companyVatRegistered || vatType != VatType.TAXABLE) {
            vatRate = BigDecimal.ZERO;
        } else if (vatRate == null) {
            com.erp.business.inventory.interfaces.tax.TaxRateService.TaxRate tr =
                    taxRateService.findActive(context.getTenantId() != null ? context.getTenantId() : 0L,
                            context.getCompanyId() != null ? context.getCompanyId() : 0L,
                            "VAT", java.time.LocalDate.now());
            if (tr == null) {
                throw new IllegalStateException("No active VAT tax rate configured");
            }
            vatRate = tr.rate();
        }
        boolean vatInclusivePrice = Boolean.TRUE.equals(request.priceIncludesVat())
                || Boolean.TRUE.equals(item.getIsVatInclusive());
        if (unitPrice != null && vatInclusivePrice
                && vatType == VatType.TAXABLE && vatRate != null && vatRate.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal divisor = BigDecimal.ONE.add(vatRate.divide(new BigDecimal("100"), 10, RoundingMode.HALF_UP));
            unitPrice = unitPrice.divide(divisor, 4, RoundingMode.HALF_UP);
        }

        if (unitPrice != null && item.getMinSellingPrice() != null && unitPrice.compareTo(item.getMinSellingPrice()) < 0) {
            throw new IllegalArgumentException("Unit price " + unitPrice + " for item " + item.getName()
                    + " is below minimum selling price floor (" + item.getMinSellingPrice() + ")");
        }
        BigDecimal exciseAmount = resolveLineExciseAmount(request, item, unitPrice, vatType, companyExciseEnabled);
        SalesInvoiceLine line = SalesInvoiceLine.create(
                lineNumber, item.getId(), item.getSku(), item.getName(),
                request.uomCode(), request.quantity(), unitPrice,
                request.discountPercentage(), vatType, vatRate, request.description(), item.getHsCode(),
                exciseAmount);
        line.assignFreeQty(request.freeQty());
        if (request.batchNumber() != null && !request.batchNumber().isBlank()) {
            line.assignTrackingMetadata(request.batchNumber(), null, null, null);
        }
        return line;
    }

    private void allocateTrackingForLine(Long tenantId, Long companyId, Long branchId,
                                         Long salesInvoiceId, java.time.LocalDate docDate,
                                         SalesInvoiceLine line,
                                         String requestedBatchNumber,
                                         List<String> requestedSerialNumbers) {
        com.erp.business.inventory.interfaces.batch.OutboundLotAllocation allocation =
                batchSerialTrackingService.allocateOutbound(
                        new com.erp.business.inventory.interfaces.batch.OutboundLotRequest(
                                tenantId, companyId, branchId, line.getItemId(),
                                line.totalPhysicalQuantity(), requestedBatchNumber, requestedSerialNumbers,
                                docDate, salesInvoiceId));
        if (allocation != null) {
            line.assignTrackingMetadata(
                    allocation.batchNumber(),
                    allocation.expiryDate(),
                    allocation.serialNumber(),
                    allocation.warrantyUntil());
        }
    }

    /**
     * Returns the posted {@link SalesDelivery} that already issued the stock for this invoice,
     * or {@code null} when the invoice's stock has not been issued by a delivery (e.g. a
     * direct/cash invoice).
     *
     * <p>A posted delivery has already consumed the FEFO batch quantity, so the invoice must
     * not deduct it again. Lookups are tenant/company scoped. When the invoice names a
     * delivery, only that delivery is consulted; otherwise any posted delivery for the
     * invoice's sales order counts.
     */
    private SalesDelivery resolvePostedDelivery(Long tenantId, Long companyId, SalesInvoice invoice) {
        if (salesDeliveryRepository == null || invoice == null) {
            return null;
        }
        Long deliveryId = invoice.getDeliveryId();
        if (deliveryId != null) {
            return salesDeliveryRepository
                    .findByTenantIdAndCompanyIdAndId(tenantId, companyId, deliveryId)
                    .filter(d -> d.getStatus() == DeliveryStatus.POSTED)
                    .orElse(null);
        }
        Long salesOrderId = invoice.getSalesOrderId();
        if (salesOrderId == null) {
            return null;
        }
        List<SalesDelivery> posted = salesDeliveryRepository
                .findByTenantIdAndCompanyIdAndSalesOrderIdAndStatus(
                        tenantId, companyId, salesOrderId, DeliveryStatus.POSTED);
        return posted == null || posted.isEmpty() ? null : posted.get(0);
    }

    /**
     * Copies batch number and expiry from the posted delivery's lines onto matching invoice
     * lines, so a tax invoice created from a delivery still shows the batch/expiry that was
     * actually issued - without deducting the batch again.
     *
     * <p>Lines are matched by item id, in line order, consuming each delivery line once.
     * Values already present on the invoice line (e.g. entered by the user) are preserved.
     */
    private void copyDeliveryTrackingToInvoiceLines(SalesDelivery delivery, SalesInvoice invoice) {
        if (delivery == null || delivery.getLines() == null || invoice.getLines() == null) {
            return;
        }
        List<SalesDeliveryLine> remaining = new java.util.ArrayList<>(delivery.getLines());
        for (SalesInvoiceLine line : invoice.getLines()) {
            if (line.getItemId() == null) {
                continue;
            }
            SalesDeliveryLine match = remaining.stream()
                    .filter(d -> line.getItemId().equals(d.getItemId()))
                    .findFirst()
                    .orElse(null);
            if (match == null) {
                continue;
            }
            remaining.remove(match);
            String batchNumber = line.getBatchNumber();
            LocalDate expiryDate = line.getExpiryDate();
            boolean batchMissing = batchNumber == null || batchNumber.isBlank();
            if (batchMissing && match.getBatchNumber() != null && !match.getBatchNumber().isBlank()) {
                batchNumber = match.getBatchNumber();
            }
            if (expiryDate == null && match.getExpiryDate() != null) {
                expiryDate = match.getExpiryDate();
            }
            line.assignTrackingMetadata(batchNumber, expiryDate, null, null);
        }
    }

    private BigDecimal resolveLineExciseAmount(InvoiceLineRequest request,
                                               ItemService.ItemResponse item,
                                               BigDecimal unitPrice,
                                               VatType vatType,
                                               boolean companyExciseEnabled) {
        // Schedule 13 / Nepal Excise Rules: zero-rated export sales do not carry excise or VAT.
        if (vatType == VatType.EXPORT || vatType == VatType.ZERO_RATED) {
            return BigDecimal.ZERO;
        }
        if (!companyExciseEnabled) {
            return BigDecimal.ZERO;
        }
        if (request.exciseAmount() != null && request.exciseAmount().compareTo(BigDecimal.ZERO) > 0) {
            return request.exciseAmount().setScale(4, RoundingMode.HALF_UP);
        }
        String exciseType = item.getExciseType();
        if (exciseType == null || "NONE".equalsIgnoreCase(exciseType)) {
            return BigDecimal.ZERO;
        }
        if (("PERCENTAGE".equalsIgnoreCase(exciseType) || "PERCENT".equalsIgnoreCase(exciseType))
                && item.getExciseRate() != null && item.getExciseRate().compareTo(BigDecimal.ZERO) > 0
                && unitPrice != null && request.quantity() != null) {
            // Schedule 13: line excise is calculated BEFORE discount on gross price.
            BigDecimal gross = request.quantity().multiply(unitPrice);
            return gross.multiply(item.getExciseRate())
                    .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        }
        if (("SPECIFIC_AMOUNT".equalsIgnoreCase(exciseType) || "PER_UNIT".equalsIgnoreCase(exciseType))
                && item.getExciseAmount() != null && item.getExciseAmount().compareTo(BigDecimal.ZERO) > 0
                && request.quantity() != null) {
            return request.quantity().multiply(item.getExciseAmount()).setScale(4, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    private String currentUser() {
        String userId = context.getUserId();
        return (userId == null || userId.isBlank()) ? "pos-integration" : userId;
    }

    private String currentActorDisplay() {
        String fullName = context.getCurrentUserFullName();
        if (fullName != null && !fullName.isBlank()) {
            return fullName.trim();
        }
        return currentUser();
    }

    private void publishInvoiceIssuedEvent(SalesInvoice invoice) {
        if (eventPublisher == null || invoice == null) return;
        List<SalesInvoiceIssuedEvent.SalesInvoiceItemLine> lines = invoice.getLines().stream()
                .map(l -> {
                    BigDecimal lineExcise = l.getExciseAmount() != null ? l.getExciseAmount() : BigDecimal.ZERO;
                    return new SalesInvoiceIssuedEvent.SalesInvoiceItemLine(
                            l.getItemId(), l.getItemCode(), l.getItemName(),
                            l.getQuantity(), l.getUnitPrice(), l.getVatRate(),
                            l.vatAmount(), l.getLineAmount().add(lineExcise).add(l.vatAmount()));
                })
                .toList();

        BigDecimal nonTaxableAmount = (invoice.getExemptAmount() != null ? invoice.getExemptAmount() : BigDecimal.ZERO)
                .add(invoice.getZeroRatedAmount() != null ? invoice.getZeroRatedAmount() : BigDecimal.ZERO);

        eventPublisher.publishEvent(new SalesInvoiceIssuedEvent(
                invoice.getTenantId(), invoice.getCompanyId(), invoice.getBranchId(), invoice.getFiscalYearId(), invoice.getId(),
                invoice.getInvoiceNumber(), invoice.getCustomerId(),
                invoice.getCustomerName(), invoice.getCustomerPanNumber(),
                invoice.getInvoiceDate(), invoice.getSubtotalAmount(),
                BigDecimal.ZERO, invoice.getTaxableAmount(),
                nonTaxableAmount, invoice.getVatAmount(),
                invoice.getTotalAmount(),
                invoice.getInvoiceType() != null
                        ? invoice.getInvoiceType().name()
                        : (Boolean.TRUE.equals(invoice.getIsTaxInvoice()) ? "TAX_INVOICE" : "SIMPLIFIED_INVOICE"),
                invoice.getIssuedAt() != null ? invoice.getIssuedAt() : Instant.now(),
                invoice.getIssuedBy(), lines,
                invoice.getExciseAmount() != null ? invoice.getExciseAmount() : BigDecimal.ZERO
        ));
    }

    private BigDecimal resolvePosImmediatePayment(CreatePosInvoiceRequest request, BigDecimal invoiceTotal) {
        String paymentMethod = request.paymentMethod() != null
                ? request.paymentMethod().trim().toUpperCase(java.util.Locale.ROOT) : "CASH";
        if ("CREDIT".equals(paymentMethod) || "ROOM_CHARGE".equals(paymentMethod)) {
            if (request.customerId() == null) {
                throw new IllegalArgumentException("A registered customer is required for POS credit sales");
            }
            return BigDecimal.ZERO;
        }
        if (!"SPLIT".equals(paymentMethod)) return invoiceTotal;
        BigDecimal cash = request.splitCashAmount() != null ? request.splitCashAmount() : BigDecimal.ZERO;
        BigDecimal digital = request.splitDigitalAmount() != null ? request.splitDigitalAmount() : BigDecimal.ZERO;
        BigDecimal settled = cash.add(digital);
        if (settled.compareTo(invoiceTotal) > 0) {
            throw new IllegalArgumentException("POS split settled amount cannot exceed the invoice total");
        }
        if (settled.compareTo(invoiceTotal) < 0 && request.customerId() == null) {
            throw new IllegalArgumentException("A registered customer is required for the credit portion of a split POS sale");
        }
        if (settled.signum() == 0) return BigDecimal.ZERO;
        return settled;
    }

    private String[] resolveInvoiceNumberFormat(Long tenantId, Long companyId, Long branchId) {
        String prefix = "SL";
        int width = 6;
        if (documentNumberConfigRepository != null) {
            try {
                java.util.Optional<com.erp.business.sales.shared.domain.DocumentNumberConfig> cfg =
                        documentNumberConfigRepository.findByTenantIdAndCompanyIdAndBranchIdAndDocumentType(
                                tenantId, companyId, branchId, DOCUMENT_TYPE);
                if (cfg.isEmpty()) {
                    cfg = documentNumberConfigRepository.findByTenantIdAndCompanyIdAndBranchIdIsNullAndDocumentType(
                            tenantId, companyId, DOCUMENT_TYPE);
                }
                if (cfg.isPresent() && Boolean.TRUE.equals(cfg.get().getIsActive())) {
                    if (cfg.get().getPrefix() != null && !cfg.get().getPrefix().isBlank()) {
                        prefix = cfg.get().getPrefix();
                    }
                    if (cfg.get().getWidth() != null && cfg.get().getWidth() > 0) {
                        width = cfg.get().getWidth();
                    }
                }
            } catch (Exception ignored) {
                // Fall back to defaults if config lookup fails.
            }
        }
        return new String[]{prefix, String.valueOf(width)};
    }

    private boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        if (context != null) {
            return context.isHeadOfficeBranch(tenantId, companyId, branchId);
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
            if (snapshot.headOfficeBranchId() != null) {
                return branchId.equals(snapshot.headOfficeBranchId());
            }
            return branchId.equals(snapshot.selectedBranchId()) && snapshot.selectedHeadOffice();
        }
        return false;
    }

    private String resolveBranchCode(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return null;
        }
        if (branchService != null) {
            try {
                com.erp.platform.identity.application.dto.BranchResponse br =
                        branchService.getBranchById(tenantId, companyId, branchId);
                if (br != null && br.branchCode() != null && !br.branchCode().isBlank()) {
                    return br.branchCode().trim().toUpperCase();
                }
            } catch (Exception ignored) {
            }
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
        return null;
    }

    private String resolveFiscalYearCode(Long companyId, Long fiscalYearId) {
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
        NepaliDate bs = NepaliDateConverter.fromAd(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu")));
        int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
        return formatFiscalYearForInvoice(startYear + "/" + String.format("%02d", (startYear + 1) % 100));
    }

    private String formatFiscalYearForInvoice(String raw) {
        if (raw == null || raw.isBlank()) {
            return currentNepaliFiscalYearCode();
        }
        String cleaned = raw.trim().replace("-", "/");
        if (cleaned.startsWith("20") && cleaned.length() == 7 && cleaned.charAt(4) == '/') {
            return "0" + cleaned.substring(2);
        }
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
}
