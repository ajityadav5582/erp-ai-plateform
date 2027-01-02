package com.erp.business.sales.salesreturn;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.invoice.dto.TaxInvoiceView;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.mapper.SalesPrintSupport;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.identity.infrastructure.persistence.DistrictRepository;
import com.erp.platform.identity.infrastructure.persistence.LocalLevelRepository;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.domain.SalesReturn;
import com.erp.business.sales.salesreturn.domain.SalesReturnLine;
import com.erp.business.sales.salesreturn.dto.CreateReturnRequest;
import com.erp.business.sales.salesreturn.dto.ReturnDecisionRequest;
import com.erp.business.sales.salesreturn.dto.ReturnLineRequest;
import com.erp.business.sales.salesreturn.dto.SalesReturnResponse;
import com.erp.business.sales.salesreturn.exception.SalesReturnNotFoundException;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.business.sales.salesreturn.mapper.SalesReturnMapper;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.business.sales.shared.security.SalesReturnPermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.erp.platform.shared.event.SalesReturnPostedEvent;
import com.erp.business.sales.salesreturn.domain.SalesReturnLine;

import java.time.Instant;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.PaymentMethod;
import com.erp.business.sales.receipt.domain.ReceiptStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Sales return (credit note) use-case implementation.
 *
 * <p>The issued invoice is never mutated: a credit note is a separate IRD document
 * that references it. Posting restocks the returned goods (an inbound movement in
 * Inventory) inside the same transaction as the status change, so a partial failure
 * leaves neither a half-posted credit note nor a stock movement without it.
 */
@Service
@Transactional
@Slf4j
public class SalesReturnServiceImpl implements SalesReturnService {

    private static final String DOCUMENT_TYPE = "SALES_RETURN";
    private static final String NUMBER_PREFIX = "CN-";
    private static final String STOCK_REFERENCE_TYPE = "SALES_RETURN";

    private final SalesReturnRepository returnRepository;
    private final SalesInvoiceService salesInvoiceService;
    private final ItemService itemService;
    private final StockMovementService stockMovementService;
    private final SalesReturnMapper returnMapper;
    private final SalesDocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;
    private WarehouseService warehouseService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseService(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }
    private final com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService;
    private final SalesInvoiceRepository invoiceRepository;
    private final CustomerReceiptRepository customerReceiptRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final JdbcTemplate jdbcTemplate;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private TaxInvoiceMapper taxInvoiceMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CompanyRepository companyRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CustomerRepository customerRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DistrictRepository districtRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private LocalLevelRepository localLevelRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CompanyInvoiceSettingsRepository companyInvoiceSettingsRepository;

    void setPrintViewSupport(TaxInvoiceMapper taxInvoiceMapper,
                             CompanyRepository companyRepository,
                             CustomerRepository customerRepository,
                             DistrictRepository districtRepository,
                             LocalLevelRepository localLevelRepository) {
        this.taxInvoiceMapper = taxInvoiceMapper;
        this.companyRepository = companyRepository;
        this.customerRepository = customerRepository;
        this.districtRepository = districtRepository;
        this.localLevelRepository = localLevelRepository;
    }

    public SalesReturnServiceImpl(SalesReturnRepository returnRepository,
                                   SalesInvoiceService salesInvoiceService,
                                   ItemService itemService,
                                   StockMovementService stockMovementService,
                                   SalesReturnMapper returnMapper,
                                   SalesDocumentNumberService documentNumberService,
                                   BusinessContextAccessor context,
                                   com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService,
                                   SalesInvoiceRepository invoiceRepository,
                                   CustomerReceiptRepository customerReceiptRepository) {
        this(returnRepository, salesInvoiceService, itemService, stockMovementService,
                returnMapper, documentNumberService, context, irdOutboxService,
                invoiceRepository, customerReceiptRepository, null, null);
    }

    public SalesReturnServiceImpl(SalesReturnRepository returnRepository,
                                   SalesInvoiceService salesInvoiceService,
                                   ItemService itemService,
                                   StockMovementService stockMovementService,
                                   SalesReturnMapper returnMapper,
                                   SalesDocumentNumberService documentNumberService,
                                   BusinessContextAccessor context,
                                   com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService,
                                   SalesInvoiceRepository invoiceRepository,
                                   CustomerReceiptRepository customerReceiptRepository,
                                   ApplicationEventPublisher eventPublisher) {
        this(returnRepository, salesInvoiceService, itemService, stockMovementService,
                returnMapper, documentNumberService, context, irdOutboxService,
                invoiceRepository, customerReceiptRepository, eventPublisher, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SalesReturnServiceImpl(SalesReturnRepository returnRepository,
                                   SalesInvoiceService salesInvoiceService,
                                   ItemService itemService,
                                   StockMovementService stockMovementService,
                                   SalesReturnMapper returnMapper,
                                   SalesDocumentNumberService documentNumberService,
                                   BusinessContextAccessor context,
                                   com.erpai.integration.ird.outbox.service.IrdOutboxService irdOutboxService,
                                   SalesInvoiceRepository invoiceRepository,
                                   CustomerReceiptRepository customerReceiptRepository,
                                   ApplicationEventPublisher eventPublisher,
                                   @org.springframework.beans.factory.annotation.Autowired(required = false) JdbcTemplate jdbcTemplate) {
        this.returnRepository = returnRepository;
        this.salesInvoiceService = salesInvoiceService;
        this.itemService = itemService;
        this.stockMovementService = stockMovementService;
        this.returnMapper = returnMapper;
        this.documentNumberService = documentNumberService;
        this.context = context;
        this.irdOutboxService = irdOutboxService;
        this.invoiceRepository = invoiceRepository;
        this.customerReceiptRepository = customerReceiptRepository;
        this.eventPublisher = eventPublisher;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_CREATE)
    public SalesReturnResponse createReturn(Long tenantId, Long companyId, CreateReturnRequest request) {
        SalesInvoiceResponse invoice = salesInvoiceService.getInvoiceById(tenantId, companyId, request.invoiceId());

        if (invoice.status() == com.erp.business.sales.invoice.domain.SalesInvoiceStatus.DRAFT) {
            throw new IllegalStateException("Cannot process Sales Return: Invoice " + invoice.invoiceNumber()
                    + " is in DRAFT status. Returns can only be issued against Issued or Paid invoices.");
        }
        if (invoice.status() == com.erp.business.sales.invoice.domain.SalesInvoiceStatus.CANCELLED) {
            throw new IllegalStateException("Cannot process Sales Return: Invoice " + invoice.invoiceNumber()
                    + " has been CANCELLED.");
        }
        if (request.reason() == null || request.reason().isBlank()) {
            throw new IllegalArgumentException("A valid return reason is legally required under Nepal VAT Rule 17(2) to issue a Credit Note.");
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Sales Return must contain at least one line item.");
        }

        java.util.Map<Long, java.math.BigDecimal> invoicedQtyByItem = invoice.lines().stream()
                .collect(java.util.stream.Collectors.toMap(
                        com.erp.business.sales.invoice.dto.SalesInvoiceLineResponse::itemId,
                        com.erp.business.sales.invoice.dto.SalesInvoiceLineResponse::quantity,
                        java.math.BigDecimal::add));

        for (ReturnLineRequest lineRequest : request.lines()) {
            if (lineRequest.quantity() == null || lineRequest.quantity().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Return quantity must be greater than zero.");
            }
            java.math.BigDecimal invoicedQty = invoicedQtyByItem.get(lineRequest.itemId());
            if (invoicedQty == null) {
                throw new IllegalArgumentException("Item ID " + lineRequest.itemId()
                        + " does not exist on original Invoice " + invoice.invoiceNumber() + ".");
            }
            if (lineRequest.quantity().compareTo(invoicedQty) > 0) {
                throw new IllegalStateException("Return quantity (" + lineRequest.quantity()
                        + ") exceeds the invoiced quantity (" + invoicedQty
                        + ") on Invoice " + invoice.invoiceNumber() + ".");
            }
        }

        Long branchId = resolveWritableReturnBranchId(companyId, invoice.branchId(), request.warehouseId());
        Long activeFiscalYearId = context.findFiscalYearId();
        Long fiscalYearId = (activeFiscalYearId != null && activeFiscalYearId > 0)
                ? activeFiscalYearId
                : invoice.fiscalYearId();
        if (fiscalYearId != null && fiscalYearId > 0) {
            context.assertFiscalYearWritable(fiscalYearId, request.returnDate());
        }
        String branchCode = resolveBranchCode(tenantId, companyId, branchId);
        String fiscalYearCode = resolveFiscalYearCode(companyId, fiscalYearId);
        String periodKey = (fiscalYearId != null && fiscalYearId > 0)
                ? "FY" + fiscalYearId : "CY" + request.returnDate().getYear();
        String creditNoteNumber = documentNumberService.nextFormattedNumber(
                tenantId, companyId, branchId, DOCUMENT_TYPE, periodKey, "SR", branchCode, fiscalYearCode, 6);

        SalesReturn salesReturn = SalesReturn.draft(
                creditNoteNumber, invoice.id(), invoice.invoiceNumber(),
                invoice.salesOrderId(), invoice.soNumber(),
                invoice.customerId(), invoice.customerCode(), invoice.customerName(),
                invoice.customerPanNumber(), request.warehouseId(), request.returnDate(),
                fiscalYearId, branchId, request.reason());
        salesReturn.assignScope(tenantId, companyId);

        int lineNumber = 1;
        for (ReturnLineRequest lineRequest : request.lines()) {
            salesReturn.addLine(buildLine(lineNumber++, lineRequest, invoice.isTaxInvoice()));
        }

        return returnMapper.toResponse(returnRepository.save(salesReturn));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_VIEW)
    public SalesReturnResponse getReturnById(Long tenantId, Long companyId, Long id) {
        SalesReturn salesReturn = loadReturn(tenantId, companyId, id);
        return returnMapper.toResponse(salesReturn);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_VIEW)
    public TaxInvoiceView getCreditNoteView(Long tenantId, Long companyId, Long id) {
        SalesReturn salesReturn = loadReturn(tenantId, companyId, id);
        SalesInvoice originalInvoice = invoiceRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, salesReturn.getInvoiceId())
                .orElse(null);

        String buyerAddress = null;
        if (customerRepository != null && salesReturn.getCustomerId() != null) {
            buyerAddress = customerRepository
                    .findByTenantIdAndCompanyIdAndId(tenantId, companyId, salesReturn.getCustomerId())
                    .map(Customer::getAddress)
                    .orElse(null);
        }

        Company company = companyRepository != null
                ? companyRepository.findById(companyId).orElse(null)
                : null;
        String sellerName = SalesPrintSupport.resolveSellerName(company);
        String sellerPan = company != null ? company.getPanNumber() : "";
        String sellerAddress = SalesPrintSupport.resolveCompanyAddress(company, districtRepository, localLevelRepository);
        String fiscalYear = resolveFiscalYearCode(companyId, salesReturn.getFiscalYearId());

        TaxInvoiceMapper mapper = taxInvoiceMapper != null ? taxInvoiceMapper : new TaxInvoiceMapper();
        TaxInvoiceView view = mapper.toCreditNoteView(
                salesReturn,
                originalInvoice,
                sellerName,
                sellerPan,
                sellerAddress,
                buyerAddress,
                fiscalYear
        );
        return SalesPrintSupport.applyStampAndSignature(
                view, tenantId, companyId, companyInvoiceSettingsRepository);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_VIEW)
    public SalesReturnResponse getReturnByNumber(Long tenantId, Long companyId, String creditNoteNumber) {
        SalesReturn salesReturn = returnRepository
                .findByTenantIdAndCompanyIdAndCreditNoteNumber(tenantId, companyId, creditNoteNumber)
                .orElseThrow(() -> new SalesReturnNotFoundException(
                        "Sales return not found with number: " + creditNoteNumber));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && salesReturn.getBranchId() != null
                && !selectedBranch.equals(salesReturn.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales return " + salesReturn.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && salesReturn.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(salesReturn.getBranchId());
        }

        return returnMapper.toResponse(salesReturn);
    }

    private Long resolveReadBranch() {
        return branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_VIEW)
    public Page<SalesReturnResponse> listReturns(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return returnRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                    .map(returnMapper::toResponse);
        }
        return returnRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(returnMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_VIEW)
    public Page<SalesReturnResponse> listReturnsByStatus(Long tenantId, Long companyId,
                                                         ReturnStatus status, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return returnRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                    .map(returnMapper::toResponse);
        }
        return returnRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, status, pageable)
                .map(returnMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_VIEW)
    public Page<SalesReturnResponse> listReturnsByInvoice(Long tenantId, Long companyId,
                                                          Long invoiceId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return returnRepository.findByTenantIdAndCompanyIdAndInvoiceIdAndBranchOrNull(tenantId, companyId, invoiceId, selectedBranch, pageable)
                    .map(returnMapper::toResponse);
        }
        return returnRepository.findByTenantIdAndCompanyIdAndInvoiceId(tenantId, companyId, invoiceId, pageable)
                .map(returnMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_VIEW)
    public Page<SalesReturnResponse> searchReturns(Long tenantId, Long companyId, String term, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return returnRepository.searchByNumberAndBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                    .map(returnMapper::toResponse);
        }
        return returnRepository.searchByNumber(tenantId, companyId, term, pageable)
                .map(returnMapper::toResponse);
    }

    private void assertReturnFiscalYearWritable(SalesReturn salesReturn) {
        if (context == null || salesReturn == null) {
            return;
        }
        if (salesReturn.getFiscalYearId() != null && salesReturn.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(salesReturn.getFiscalYearId(), salesReturn.getReturnDate());
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, salesReturn.getReturnDate());
        }
    }

    @Override
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_POST)
    public SalesReturnResponse postReturn(Long tenantId, Long companyId, Long id) {
        SalesReturn salesReturn = loadReturn(tenantId, companyId, id);
        assertReturnFiscalYearWritable(salesReturn);
        salesReturn.post(currentUser());
        SalesReturn saved = returnRepository.save(salesReturn);

        // Deduct receivable balance on source invoice
        SalesInvoice invoice = invoiceRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, salesReturn.getInvoiceId())
                .orElse(null);
        if (invoice != null) {
            BigDecimal previousBalance = invoice.getBalanceAmount();
            BigDecimal creditNoteTotal = salesReturn.getTotalAmount();
            invoice.recordCreditNote(creditNoteTotal);
            invoiceRepository.save(invoice);

            // If the credit note exceeds the outstanding invoice balance,
            // book the excess amount as an unallocated advance credit for the customer
            BigDecimal excess = creditNoteTotal.subtract(previousBalance);
            if (excess.compareTo(BigDecimal.ZERO) > 0) {
                String advReceiptNumber = "ADV-CN-" + salesReturn.getCreditNoteNumber();
                CustomerReceipt advanceCredit = CustomerReceipt.builder()
                        .receiptNumber(advReceiptNumber)
                        .receiptDate(salesReturn.getReturnDate() != null ? salesReturn.getReturnDate() : LocalDate.now())
                        .customerId(salesReturn.getCustomerId())
                        .customerCode(salesReturn.getCustomerCode())
                        .customerName(salesReturn.getCustomerName())
                        .branchId(salesReturn.getBranchId())
                        .fiscalYearId(salesReturn.getFiscalYearId())
                        .amount(excess)
                        .unallocatedAmount(excess)
                        .paymentMethod(PaymentMethod.OTHER)
                        .reference("CN-" + salesReturn.getCreditNoteNumber())
                        .status(ReceiptStatus.POSTED)
                        .notes("Automatic Credit Note advance credit from Sales Return " + salesReturn.getCreditNoteNumber()
                                + " exceeding settled invoice " + invoice.getInvoiceNumber())
                        .postedAt(Instant.now())
                        .postedBy(currentUser())
                        .build();
                advanceCredit.assignScope(tenantId, companyId);
                customerReceiptRepository.save(advanceCredit);
            }
        }

        // Restock the returned goods (an inbound movement), idempotent by reference.
        stockMovementService.postReceipt(buildStockRequest(saved));
        publishReturnEvent(saved);
        return returnMapper.toResponse(saved);
    }

    @Override
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_POST)
    public SalesReturnResponse approveSalesReturn(Long tenantId, Long companyId, Long id) {
        SalesReturn salesReturn = loadReturn(tenantId, companyId, id);
        SalesInvoiceResponse originalInvoice = salesInvoiceService.getInvoiceById(tenantId, companyId, salesReturn.getInvoiceId());

        com.erpai.integration.ird.port.FiscalCreditNoteCommand command = new com.erpai.integration.ird.port.FiscalCreditNoteCommand(
                salesReturn.getTenantId(),
                salesReturn.getCompanyId(),
                salesReturn.getCreditNoteNumber(),
                salesReturn.getReturnDate().toString(),
                originalInvoice.invoiceNumber(),
                null,
                salesReturn.getCustomerPanNumber(),
                salesReturn.getCustomerName(),
                salesReturn.getTotalAmount(),
                salesReturn.getSubtotalAmount(),
                salesReturn.getVatAmount(),
                java.math.BigDecimal.ZERO,
                java.math.BigDecimal.ZERO,
                salesReturn.getReason(),
                true
        );

        irdOutboxService.enqueueCreditNote(tenantId, companyId, salesReturn.getId(), command,
                com.erpai.integration.ird.outbox.entity.IrdSourceModule.SALES);

        return returnMapper.toResponse(salesReturn);
    }

    @Override
    @RequiresPermission(SalesReturnPermissions.SALES_RETURN_CANCEL)
    public SalesReturnResponse cancelReturn(Long tenantId, Long companyId, Long id,
                                            ReturnDecisionRequest request) {
        SalesReturn salesReturn = loadReturn(tenantId, companyId, id);
        assertReturnFiscalYearWritable(salesReturn);
        boolean wasPosted = salesReturn.getStatus() == ReturnStatus.POSTED;
        salesReturn.cancel(currentUser(), request.reason());
        SalesReturn saved = returnRepository.save(salesReturn);

        if (wasPosted) {
            // Reverse invoice balance adjustment
            invoiceRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, salesReturn.getInvoiceId())
                    .ifPresent(inv -> {
                        inv.reverseCreditNote(salesReturn.getTotalAmount());
                        invoiceRepository.save(inv);
                    });

            // Cancel any customer advance credit generated by this credit note
            customerReceiptRepository.findByTenantIdAndCompanyIdAndReceiptNumber(
                    tenantId, companyId, "ADV-CN-" + salesReturn.getCreditNoteNumber())
                    .ifPresent(cr -> {
                        cr.cancel(currentUser(), "Sales return " + salesReturn.getCreditNoteNumber() + " was cancelled");
                        customerReceiptRepository.save(cr);
                    });

            // Reverse the inbound stock movement if it was posted.
            stockMovementService.reverseReceipt(buildStockRequest(saved));
        }
        return returnMapper.toResponse(saved);
    }

    private SalesReturn loadReturn(Long tenantId, Long companyId, Long id) {
        SalesReturn salesReturn = returnRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new SalesReturnNotFoundException(
                        "Sales return not found with ID: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && salesReturn.getBranchId() != null
                && !selectedBranch.equals(salesReturn.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Sales return " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && salesReturn.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(salesReturn.getBranchId());
        }

        return salesReturn;
    }

    private SalesReturnLine buildLine(int lineNumber, ReturnLineRequest request) {
        return buildLine(lineNumber, request, true);
    }

    private SalesReturnLine buildLine(int lineNumber, ReturnLineRequest request, boolean isTaxInvoice) {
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
        BigDecimal vatRate = request.vatRate();
        if (!isTaxInvoice || vatType != VatType.TAXABLE) {
            vatType = VatType.EXEMPT;
            vatRate = BigDecimal.ZERO;
        }
        return SalesReturnLine.create(
                lineNumber, item.getId(), item.getSku(), item.getName(),
                request.uomCode(), request.quantity(), request.unitPrice(),
                vatType, vatRate, request.description());
    }

    private StockReceiptRequest buildStockRequest(SalesReturn salesReturn) {
        List<StockMovementLineRequest> stockLines = salesReturn.getLines().stream()
                .map(line -> new StockMovementLineRequest(
                        salesReturn.getWarehouseId(), line.getItemId(), line.getUomCode(), line.getQuantity()))
                .toList();
        return new StockReceiptRequest(
                STOCK_REFERENCE_TYPE, salesReturn.getId(), salesReturn.getCreditNoteNumber(),
                Instant.now(), currentUser(), null, stockLines, salesReturn.getBranchId(), salesReturn.getFiscalYearId());
    }

    private String currentUser() {
        return context.getUserId();
    }

    private void publishReturnEvent(SalesReturn sr) {
        if (eventPublisher == null || sr == null) return;
        try {
            BigDecimal taxable = BigDecimal.ZERO;
            BigDecimal nonTaxable = BigDecimal.ZERO;
            if (sr.getLines() != null) {
                for (SalesReturnLine line : sr.getLines()) {
                    if (line.getVatRate() != null && line.getVatRate().compareTo(BigDecimal.ZERO) > 0) {
                        taxable = taxable.add(line.getLineAmount() != null ? line.getLineAmount() : BigDecimal.ZERO);
                    } else {
                        nonTaxable = nonTaxable.add(line.getLineAmount() != null ? line.getLineAmount() : BigDecimal.ZERO);
                    }
                }
            }
            if (taxable.signum() == 0 && nonTaxable.signum() == 0 && sr.getSubtotalAmount() != null) {
                if (sr.getVatAmount() != null && sr.getVatAmount().signum() > 0) {
                    taxable = sr.getSubtotalAmount();
                } else {
                    nonTaxable = sr.getSubtotalAmount();
                }
            }

            eventPublisher.publishEvent(new SalesReturnPostedEvent(
                    sr.getTenantId(),
                    sr.getCompanyId(),
                    sr.getBranchId(),
                    sr.getId(),
                    sr.getCreditNoteNumber(),
                    sr.getInvoiceId(),
                    sr.getInvoiceNumber(),
                    sr.getReturnDate(),
                    sr.getCustomerId(),
                    sr.getCustomerCode(),
                    sr.getCustomerName(),
                    taxable,
                    nonTaxable,
                    sr.getVatAmount(),
                    sr.getTotalAmount(),
                    sr.getReason(),
                    Instant.now(),
                    currentUser()
            ));
        } catch (Exception ex) {
            log.error("Failed to publish SalesReturnPostedEvent for credit note {}", sr.getCreditNoteNumber(), ex);
        }
    }

    private Long resolveWritableReturnBranchId(Long companyId, Long invoiceBranchId, Long warehouseId) {
        Long candidate = positiveOrNull(invoiceBranchId);
        if (candidate != null) {
            if (branchScopeGuard != null) {
                branchScopeGuard.assertBranchAccess(candidate);
            }
            return candidate;
        }
        Long warehouseBranch = null;
        if (warehouseId != null && warehouseService != null) {
            warehouseBranch = warehouseService.findById(warehouseId)
                    .map(WarehouseService.WarehouseResponse::getBranchId)
                    .map(SalesReturnServiceImpl::positiveOrNull)
                    .orElse(null);
        }
        if (branchScopeGuard != null) {
            if (BranchContext.getBranchId() != null) {
                return branchScopeGuard.resolveWritableBranch(warehouseBranch);
            }
            if (warehouseBranch != null) {
                branchScopeGuard.assertBranchAccess(warehouseBranch);
                return warehouseBranch;
            }
            if (context != null) {
                Long resolved = positiveOrNull(context.resolveWritableBranchId(companyId, null));
                if (resolved != null) {
                    return resolved;
                }
            }
            return branchScopeGuard.resolveWritableBranch(null);
        }
        if (warehouseBranch != null) {
            return warehouseBranch;
        }
        Long resolved = context != null ? positiveOrNull(context.resolveWritableBranchId(companyId, null)) : null;
        if (resolved != null) {
            return resolved;
        }
        Long active = positiveOrNull(BranchContext.getBranchId());
        if (active != null) {
            return active;
        }
        throw new IllegalStateException("Branch context is missing; cannot create sales return without a valid branch");
    }

    private static Long positiveOrNull(Long value) {
        return (value != null && value > 0) ? value : null;
    }

    private String resolveBranchCode(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0 || jdbcTemplate == null) {
            return null;
        }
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
