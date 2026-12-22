package com.erp.business.pos.service;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.domain.PosVatType;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import com.erpai.integration.ird.port.FiscalCreditNoteCommand;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.util.FiscalYearCodeFormatter;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional
public class PosReturnServiceImpl implements PosReturnService {

    private final PosTransactionRepository transactionRepository;
    private final IrdOutboxService irdOutboxService;
    private final ApplicationEventPublisher eventPublisher;
    private final com.erp.business.pos.service.sequence.FiscalSequenceService fiscalSequenceService;
    private final StockMovementService stockMovementService;
    private final ItemService itemService;

    private BranchScopeGuard branchScopeGuard;
    private BusinessContextAccessor context;
    private CompanyFiscalYearRepository fiscalYearRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.erp.business.pos.transaction.PosStockDeductionService posStockDeductionService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBusinessContextAccessor(BusinessContextAccessor context) {
        this.context = context;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setFiscalYearRepository(CompanyFiscalYearRepository fiscalYearRepository) {
        this.fiscalYearRepository = fiscalYearRepository;
    }

    public void setPosStockDeductionService(com.erp.business.pos.transaction.PosStockDeductionService posStockDeductionService) {
        this.posStockDeductionService = posStockDeductionService;
    }

    public PosReturnServiceImpl(PosTransactionRepository transactionRepository,
                               IrdOutboxService irdOutboxService,
                               ApplicationEventPublisher eventPublisher,
                               com.erp.business.pos.service.sequence.FiscalSequenceService fiscalSequenceService) {
        this(transactionRepository, irdOutboxService, eventPublisher, fiscalSequenceService, null, null);
    }

    @Autowired
    public PosReturnServiceImpl(PosTransactionRepository transactionRepository,
                               IrdOutboxService irdOutboxService,
                               ApplicationEventPublisher eventPublisher,
                               com.erp.business.pos.service.sequence.FiscalSequenceService fiscalSequenceService,
                               @Autowired(required = false) StockMovementService stockMovementService,
                               @Autowired(required = false) ItemService itemService) {
        this.transactionRepository = transactionRepository;
        this.irdOutboxService = irdOutboxService;
        this.eventPublisher = eventPublisher;
        this.fiscalSequenceService = fiscalSequenceService;
        this.stockMovementService = stockMovementService;
        this.itemService = itemService;
    }

    @Override
    public PosReturnResponse processSalesReturn(Long originalTransactionId, ReturnRequestDto dto) {
        PosTransaction original = transactionRepository.findById(originalTransactionId)
                .orElseThrow(() -> new IllegalArgumentException("Original transaction not found: " + originalTransactionId));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && original.getBranchId() != null
                && !selectedBranch.equals(original.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Transaction " + originalTransactionId + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && original.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(original.getBranchId());
        }

        if (original.getStatus() == PosTransactionStatus.VOIDED || original.getStatus() == PosTransactionStatus.CREDIT_NOTE) {
            throw new IllegalStateException("Transaction " + original.getTransactionNumber()
                    + " cannot be returned because it is in status: " + original.getStatus());
        }

        LocalDate returnDate = LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu"));
        String returnDateNp = NepaliDateConverter.format(returnDate);

        Long resolvedFiscalYearId = context != null ? context.findFiscalYearId() : null;
        CompanyFiscalYear resolvedFiscalYear = resolveWritableFiscalYear(
                original.getTenantId(), original.getCompanyId(), resolvedFiscalYearId, returnDate);
        if (resolvedFiscalYear != null) {
            resolvedFiscalYearId = resolvedFiscalYear.getId();
        }
        if (resolvedFiscalYearId == null || resolvedFiscalYearId <= 0) {
            throw FiscalYearOperationException.missingContext();
        }
        String fiscalYearCode = resolveCreditNoteFiscalYearCode(resolvedFiscalYear, returnDate);
        String creditNotePrefix = "CN-" + fiscalYearCode + "-";
        String creditNoteNumber = fiscalSequenceService.nextNumber(
                original.getTenantId(), original.getCompanyId(), resolvedFiscalYearId, "CREDIT_NOTE", creditNotePrefix);
        String reason = (dto.reason() != null && !dto.reason().isBlank())
                ? dto.reason().trim()
                : "Customer Counter Return";

        boolean isPartialReturn = false;
        BigDecimal creditSubtotal = original.getSubtotalAmount() != null ? original.getSubtotalAmount().abs() : BigDecimal.ZERO;
        BigDecimal creditDiscount = original.getDiscountAmount() != null ? original.getDiscountAmount().abs() : BigDecimal.ZERO;
        BigDecimal creditTaxable = original.getTaxableAmount() != null ? original.getTaxableAmount().abs() : BigDecimal.ZERO;
        BigDecimal creditExempt = original.getExemptAmount() != null ? original.getExemptAmount().abs() : BigDecimal.ZERO;
        BigDecimal creditZeroRated = original.getZeroRatedAmount() != null ? original.getZeroRatedAmount().abs() : BigDecimal.ZERO;
        BigDecimal creditVat = original.getVatAmount() != null ? original.getVatAmount().abs() : BigDecimal.ZERO;
        BigDecimal creditTotal = original.getTotalAmount() != null ? original.getTotalAmount().abs() : BigDecimal.ZERO;

        List<PosTransactionLine> pendingCreditLines = new ArrayList<>();
        int lineNo = 1;
        if (dto.lines() != null && !dto.lines().isEmpty()) {
            java.util.Map<Long, BigDecimal> requestedByItem = new java.util.LinkedHashMap<>();
            for (ReturnRequestDto.ReturnLineRequest reqLine : dto.lines()) {
                if (reqLine.itemId() != null && reqLine.quantity() != null && reqLine.quantity().signum() > 0) {
                    requestedByItem.merge(reqLine.itemId(), reqLine.quantity(), BigDecimal::add);
                }
            }
            BigDecimal partialSub = BigDecimal.ZERO;
            BigDecimal partialTaxable = BigDecimal.ZERO;
            BigDecimal partialExempt = BigDecimal.ZERO;
            BigDecimal partialZeroRated = BigDecimal.ZERO;
            BigDecimal partialVat = BigDecimal.ZERO;
            BigDecimal partialTotal = BigDecimal.ZERO;

            for (PosTransactionLine originalLine : original.getLines()) {
                BigDecimal origQty = originalLine.getQuantity() != null
                        ? originalLine.getQuantity().abs()
                        : BigDecimal.ONE;
                BigDecimal reqQty = requestedByItem.get(originalLine.getItemId());
                if (reqQty == null || reqQty.signum() <= 0) {
                    isPartialReturn = true;
                    continue;
                }
                BigDecimal returnQty = reqQty.min(origQty);
                if (returnQty.compareTo(origQty) < 0) {
                    isPartialReturn = true;
                }
                BigDecimal unitPrice = originalLine.getUnitPrice() != null
                        ? originalLine.getUnitPrice().abs()
                        : BigDecimal.ZERO;
                BigDecimal discPct = originalLine.getDiscountPercentage() != null
                        ? originalLine.getDiscountPercentage()
                        : BigDecimal.ZERO;
                BigDecimal ratio = origQty.signum() > 0
                        ? returnQty.divide(origQty, 8, java.math.RoundingMode.HALF_UP)
                        : BigDecimal.ONE;
                BigDecimal lineAmt = originalLine.getLineAmount() != null
                        ? originalLine.getLineAmount().abs().multiply(ratio).setScale(4, java.math.RoundingMode.HALF_UP)
                        : returnQty.multiply(unitPrice).setScale(4, java.math.RoundingMode.HALF_UP);
                partialSub = partialSub.add(lineAmt);
                PosVatType vatType = originalLine.getVatType() != null ? originalLine.getVatType() : PosVatType.TAXABLE;
                BigDecimal vatRate = originalLine.getVatRate() != null ? originalLine.getVatRate() : BigDecimal.ZERO;
                if (vatType == PosVatType.TAXABLE) {
                    partialTaxable = partialTaxable.add(lineAmt);
                    BigDecimal lineVat = lineAmt.multiply(vatRate)
                            .divide(new BigDecimal("100"), 4, java.math.RoundingMode.HALF_UP);
                    partialVat = partialVat.add(lineVat);
                    partialTotal = partialTotal.add(lineAmt).add(lineVat);
                } else if (vatType == PosVatType.EXEMPT) {
                    partialExempt = partialExempt.add(lineAmt);
                    partialTotal = partialTotal.add(lineAmt);
                } else {
                    partialZeroRated = partialZeroRated.add(lineAmt);
                    partialTotal = partialTotal.add(lineAmt);
                }

                PosTransactionLine creditLine = PosTransactionLine.builder()
                        .posTransactionId(0L)
                        .lineNumber(lineNo++)
                        .itemId(originalLine.getItemId())
                        .itemCode(originalLine.getItemCode())
                        .itemName(originalLine.getItemName())
                        .barcode(originalLine.getBarcode())
                        .uomCode(originalLine.getUomCode())
                        .quantity(returnQty)
                        .unitPrice(unitPrice)
                        .discountPercentage(discPct)
                        .lineAmount(lineAmt)
                        .vatType(vatType)
                        .vatRate(vatRate)
                        .description(originalLine.getDescription())
                        .build();
                creditLine.assignScope(original.getTenantId(), original.getCompanyId());
                pendingCreditLines.add(creditLine);
            }
            if (isPartialReturn) {
                creditSubtotal = partialSub;
                creditDiscount = BigDecimal.ZERO;
                creditTaxable = partialTaxable;
                creditExempt = partialExempt;
                creditZeroRated = partialZeroRated;
                creditVat = partialVat;
                creditTotal = partialTotal;
            }
        } else {
            for (PosTransactionLine originalLine : original.getLines()) {
                BigDecimal absQty = originalLine.getQuantity() != null
                        ? originalLine.getQuantity().abs()
                        : BigDecimal.ONE;
                BigDecimal unitPrice = originalLine.getUnitPrice() != null
                        ? originalLine.getUnitPrice().abs()
                        : BigDecimal.ZERO;
                BigDecimal discPct = originalLine.getDiscountPercentage() != null
                        ? originalLine.getDiscountPercentage()
                        : BigDecimal.ZERO;
                BigDecimal lineAmt = originalLine.getLineAmount() != null
                        ? originalLine.getLineAmount().abs()
                        : absQty.multiply(unitPrice);
                PosTransactionLine creditLine = PosTransactionLine.builder()
                        .posTransactionId(0L)
                        .lineNumber(lineNo++)
                        .itemId(originalLine.getItemId())
                        .itemCode(originalLine.getItemCode())
                        .itemName(originalLine.getItemName())
                        .barcode(originalLine.getBarcode())
                        .uomCode(originalLine.getUomCode())
                        .quantity(absQty)
                        .unitPrice(unitPrice)
                        .discountPercentage(discPct)
                        .lineAmount(lineAmt)
                        .vatType(originalLine.getVatType() != null ? originalLine.getVatType() : PosVatType.TAXABLE)
                        .vatRate(originalLine.getVatRate() != null ? originalLine.getVatRate() : BigDecimal.ZERO)
                        .description(originalLine.getDescription())
                        .build();
                creditLine.assignScope(original.getTenantId(), original.getCompanyId());
                pendingCreditLines.add(creditLine);
            }
        }

        PosTransaction creditNote = PosTransaction.builder()
                .transactionNumber(creditNoteNumber)
                .sessionId(original.getSessionId() != null ? original.getSessionId() : 0L)
                .registerId(original.getRegisterId() != null ? original.getRegisterId() : 0L)
                .fiscalYearId(resolvedFiscalYearId)
                .branchId(original.getBranchId())
                .transactionDate(returnDate)
                .transactionDateNp(returnDateNp)
                .customerId(original.getCustomerId())
                .customerCode(original.getCustomerCode())
                .customerName(original.getCustomerName() != null ? original.getCustomerName() : "Walk-in Customer")
                .customerPanNumber(original.getCustomerPanNumber())
                .cashierId(original.getCashierId() != null ? original.getCashierId() : "system")
                .cashierName(original.getCashierName() != null ? original.getCashierName() : "System")
                .warehouseId(original.getWarehouseId() != null ? original.getWarehouseId() : 0L)
                .warehouseCode(original.getWarehouseCode() != null ? original.getWarehouseCode() : "DEFAULT")
                .warehouseName(original.getWarehouseName() != null ? original.getWarehouseName() : "Default Warehouse")
                .currency(original.getCurrency() != null ? original.getCurrency() : "NPR")
                .status(PosTransactionStatus.CREDIT_NOTE)
                .subtotalAmount(creditSubtotal)
                .discountAmount(creditDiscount)
                .taxableAmount(creditTaxable)
                .exemptAmount(creditExempt)
                .zeroRatedAmount(creditZeroRated)
                .vatAmount(creditVat)
                .totalAmount(creditTotal)
                .paymentMethod(original.getPaymentMethod())
                .completedAt(Instant.now())
                .voidReason(reason)
                .isTaxInvoice(original.isTaxInvoice())
                .build();

        creditNote.assignScope(original.getTenantId(), original.getCompanyId());
        creditNote = transactionRepository.save(creditNote);

        if (!pendingCreditLines.isEmpty()) {
            Long creditNoteId = creditNote.getId();
            List<PosTransactionLine> savedLines = new ArrayList<>();
            for (PosTransactionLine pending : pendingCreditLines) {
                PosTransactionLine attached = PosTransactionLine.builder()
                        .posTransactionId(creditNoteId)
                        .lineNumber(pending.getLineNumber())
                        .itemId(pending.getItemId())
                        .itemCode(pending.getItemCode())
                        .itemName(pending.getItemName())
                        .barcode(pending.getBarcode())
                        .uomCode(pending.getUomCode())
                        .quantity(pending.getQuantity())
                        .unitPrice(pending.getUnitPrice())
                        .discountPercentage(pending.getDiscountPercentage())
                        .lineAmount(pending.getLineAmount())
                        .vatType(pending.getVatType())
                        .vatRate(pending.getVatRate())
                        .description(pending.getDescription())
                        .build();
                attached.assignScope(original.getTenantId(), original.getCompanyId());
                savedLines.add(attached);
            }
            creditNote.getLines().addAll(savedLines);
            if (creditNote.getId() != null) {
                creditNote = transactionRepository.save(creditNote);
            }
        }

        // Restock returned items to warehouse inventory (standard tracked goods + recipe ingredient reversal)
        if (posStockDeductionService != null && original.getWarehouseId() != null) {
            posStockDeductionService.reverseForReturn(creditNote, original, creditNote.getLines());
        } else if (stockMovementService != null && original.getWarehouseId() != null) {
            List<StockMovementLineRequest> stockLines = new ArrayList<>();
            for (PosTransactionLine originalLine : original.getLines()) {
                if (originalLine.getItemId() != null && originalLine.getQuantity() != null
                        && originalLine.getQuantity().signum() > 0) {
                    if (itemService != null) {
                        ItemService.ItemResponse item = itemService.findById(originalLine.getItemId()).orElse(null);
                        if (item != null && (!Boolean.TRUE.equals(item.getIsStockable())
                                || "SERVICE".equalsIgnoreCase(item.getItemType())
                                || Boolean.FALSE.equals(item.getIsPurchasable())
                                || "FINISHED_GOODS".equalsIgnoreCase(item.getItemType()))) {
                            continue; // Skip restocking for non-stock items / dishes / services
                        }
                    }
                    stockLines.add(new StockMovementLineRequest(
                            original.getWarehouseId(),
                            originalLine.getItemId(),
                            originalLine.getUomCode(),
                            originalLine.getQuantity()
                    ));
                }
            }
            if (!stockLines.isEmpty()) {
                StockReceiptRequest stockReq = new StockReceiptRequest(
                        "POS_RETURN",
                        creditNote.getId(),
                        creditNote.getTransactionNumber(),
                        Instant.now(),
                        original.getCashierId() != null ? original.getCashierId() : "system",
                        "POS Bill Return restock: " + (dto.reason() != null ? dto.reason() : "Customer Return"),
                        stockLines,
                        original.getBranchId(),
                        resolvedFiscalYearId
                );
                stockMovementService.postReceipt(stockReq);
            }
        }

        if (!isPartialReturn) {
            original.voidTransaction(null, dto.reason() != null ? dto.reason() : "Customer Counter Return");
            transactionRepository.save(original);
        }

        FiscalCreditNoteCommand command = new FiscalCreditNoteCommand(
                original.getTenantId(),
                original.getCompanyId(),
                creditNote.getTransactionNumber(),
                returnDateNp,
                original.getTransactionNumber(),
                fiscalYearCode,
                original.getCustomerPanNumber(),
                original.getCustomerName(),
                creditNote.getTotalAmount(),
                creditNote.getTaxableAmount(),
                creditNote.getVatAmount(),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                dto.reason(),
                true
        );

        irdOutboxService.enqueueCreditNote(
                original.getTenantId(),
                original.getCompanyId(),
                creditNote.getId(),
                command
        );

        return new PosReturnResponse(
                creditNote.getId(),
                creditNote.getTransactionNumber(),
                original.getId(),
                original.getTransactionNumber(),
                original.getCustomerName(),
                creditNote.getTotalAmount(),
                creditNote.getTaxableAmount(),
                creditNote.getVatAmount(),
                dto.reason()
        );
    }

    private CompanyFiscalYear resolveWritableFiscalYear(Long tenantId, Long companyId, Long activeFiscalYearId, LocalDate txDate) {
        CompanyFiscalYear fy = null;
        if (fiscalYearRepository != null) {
            if (activeFiscalYearId != null && activeFiscalYearId > 0) {
                fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, activeFiscalYearId)
                        .orElseThrow(() -> FiscalYearOperationException.unauthorizedAccess(
                                "Fiscal year " + activeFiscalYearId + " does not belong to company " + companyId + "."));
            } else {
                List<CompanyFiscalYear> years = fiscalYearRepository
                        .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
                fy = years.stream()
                        .filter(y -> y.isActive() && !y.isLocked())
                        .findFirst()
                        .orElseGet(() -> years.stream().filter(CompanyFiscalYear::isActive).findFirst().orElse(null));
            }
            if (fy == null) {
                throw FiscalYearOperationException.missingContext();
            }
            if (fy.isLocked()) {
                throw FiscalYearOperationException.locked(
                        "Cannot process POS return in locked fiscal year: " + fy.getCode() + " (" + fy.getName() + ")");
            }
            if (!fy.isDateWithinFiscalPeriod(txDate)) {
                throw new FiscalYearOperationException(
                        org.springframework.http.HttpStatus.BAD_REQUEST,
                        "FISCAL_YEAR_OUT_OF_RANGE",
                        "Return date " + txDate + " falls outside the active fiscal year "
                                + fy.getCode() + " [" + fy.getStartDateAd() + " .. " + fy.getEndDateAd() + "]."
                );
            }
        }
        Long effectiveId = fy != null ? fy.getId() : activeFiscalYearId;
        if (context != null && effectiveId != null && effectiveId > 0) {
            context.assertFiscalYearWritable(effectiveId, txDate);
        }
        return fy;
    }

    private String resolveCreditNoteFiscalYearCode(CompanyFiscalYear fy, LocalDate returnDate) {
        if (fy != null && fy.getCode() != null && !fy.getCode().isBlank()) {
            return FiscalYearCodeFormatter.format(fy.getCode().replace("-", "/"));
        }
        NepaliDate bs = NepaliDateConverter.fromAd(returnDate);
        int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
        return FiscalYearCodeFormatter.format(startYear + "/" + String.format("%02d", (startYear + 1) % 100));
    }
}
