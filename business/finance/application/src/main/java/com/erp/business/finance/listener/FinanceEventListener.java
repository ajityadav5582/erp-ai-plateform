package com.erp.business.finance.listener;

import com.erp.business.finance.application.pdc.PdcService;
import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.domain.pdc.PdcSourceType;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.event.CompanyCreatedEvent;
import com.erp.platform.shared.event.CustomerReceiptPostedEvent;
import com.erp.platform.shared.event.CustomerReceiptCancelledEvent;
import com.erp.platform.shared.event.CustomerAdvanceAppliedEvent;
import com.erp.platform.shared.event.EmployeeLoanDisbursedEvent;
import com.erp.platform.shared.event.PayrollApprovedEvent;
import com.erp.platform.shared.event.PayrollDisbursedEvent;
import com.erp.platform.shared.event.PdcChequeBouncedEvent;
import com.erp.platform.shared.event.PdcChequeRecordedEvent;
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import com.erp.platform.shared.event.PosSaleVoidedEvent;
import com.erp.platform.shared.event.PosRecipeCogsPostedEvent;
import com.erp.platform.shared.event.PosSessionClosedEvent;
import com.erp.platform.shared.event.GoodsReceiptLandedCostAllocatedEvent;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import com.erp.platform.shared.event.PurchaseReturnPostedEvent;
import com.erp.platform.shared.event.SalesDeliveryCompletedEvent;
import com.erp.platform.shared.event.SalesInvoiceIssuedEvent;
import com.erp.platform.shared.event.SalesReturnPostedEvent;
import com.erp.platform.shared.event.StockAdjustmentPostedEvent;
import com.erp.platform.shared.event.StockTransferDispatchedEvent;
import com.erp.platform.shared.event.StockTransferReceivedEvent;
import com.erp.platform.shared.event.SupplierPaymentPostedEvent;
import com.erp.platform.shared.numbering.DocumentNumberService;
import com.erp.platform.security.authorization.CompanyModuleResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import com.erp.business.finance.domain.JournalVoucherStatus;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Decoupled event listener that converts operational ERP events into balanced
 * double-entry Journal Vouchers when the Finance module is enabled.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class FinanceEventListener {

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private final CompanyFinanceConfigRepository configRepository;
    private final JournalVoucherRepository voucherRepository;
    private final DocumentNumberService documentNumberService;
    private final ChartOfAccountsService coaService;
    private final AccountRepository accountRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final ObjectProvider<CompanyModuleResolver> moduleResolverProvider;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.erp.platform.identity.infrastructure.persistence.CompanyRepository companyRepository;

    public void setCompanyRepository(com.erp.platform.identity.infrastructure.persistence.CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.erp.platform.business.context.BusinessContextAccessor businessContextAccessor;

    public void setBusinessContextAccessor(
            com.erp.platform.business.context.BusinessContextAccessor businessContextAccessor) {
        this.businessContextAccessor = businessContextAccessor;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.erp.platform.identity.infrastructure.persistence.BranchRepository branchRepository;

    public void setBranchRepository(com.erp.platform.identity.infrastructure.persistence.BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private PdcService pdcService;

    public void setPdcService(PdcService pdcService) {
        this.pdcService = pdcService;
    }

    private boolean isCompanyVatRegistered(Long tenantId, Long companyId) {
        if (companyRepository == null || tenantId == null || companyId == null) {
            return false;
        }
        try {
            return companyRepository.findByTenantIdAndId(tenantId, companyId)
                    .map(com.erp.platform.identity.domain.Company::isVatRegistered)
                    .orElse(false);
        } catch (Exception ex) {
            log.debug("Could not determine VAT registration status for company {}: {}", companyId, ex.getMessage());
            return false;
        }
    }

    private boolean isAlreadyProcessed(Long tenantId, Long companyId, String sourceModule, String sourceReference) {
        if (tenantId == null || companyId == null || sourceReference == null) {
            return false;
        }
        return voucherRepository.existsByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                tenantId, companyId, sourceModule, sourceReference, JournalVoucherStatus.CANCELLED);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onCompanyCreated(CompanyCreatedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (configRepository.findByTenantIdAndCompanyId(event.tenantId(), event.companyId()).isPresent()) {
                log.debug("Company finance config already initialized for company {}. Skipping duplicate init.", event.companyId());
                return;
            }
            log.info("Auto-initializing Chart of Accounts and Finance Config for new company {} (VAT={}, businessType={})",
                    event.companyId(), event.vatRegistered(), event.businessType());
            coaService.seedCoa(event.tenantId(), event.companyId(), null, "system");
        } catch (Exception ex) {
            log.error("Failed to auto-initialize Chart of Accounts for company {}", event.companyId(), ex);
        }
    }

    private void validateEventBranch(Object event) {
        if (branchScopeGuard == null || event == null) {
            return;
        }
        Long tenantId = readLong(event, "tenantId");
        Long companyId = readLong(event, "companyId");
        if (tenantId == null || companyId == null) {
            return;
        }
        Long branchId = readLong(event, "branchId");
        if (branchId != null && branchId > 0) {
            branchScopeGuard.verifyBranchOwnership(tenantId, companyId, branchId);
        }
        Long sourceBranchId = readLong(event, "sourceBranchId");
        if (sourceBranchId != null && sourceBranchId > 0) {
            branchScopeGuard.verifyBranchOwnership(tenantId, companyId, sourceBranchId);
        }
        Long destinationBranchId = readLong(event, "destinationBranchId");
        if (destinationBranchId != null && destinationBranchId > 0) {
            branchScopeGuard.verifyBranchOwnership(tenantId, companyId, destinationBranchId);
        }
    }

    private Long resolveEventBranchId(Long tenantId, Long companyId, Long rawBranchId) {
        if (businessContextAccessor != null) {
            try {
                if (rawBranchId != null && rawBranchId > 0) {
                    return businessContextAccessor.resolveWritableBranchId(companyId, rawBranchId);
                }
                Long hoId = businessContextAccessor.resolveHeadOfficeBranchId(tenantId, companyId);
                if (hoId != null && hoId > 0) {
                    return hoId;
                }
                return businessContextAccessor.resolveWritableBranchId(companyId, null);
            } catch (Exception ex) {
                log.debug("Could not resolve branch for tenant {} company {} (rawBranchId={}): {}",
                        tenantId, companyId, rawBranchId, ex.getMessage());
            }
        }
        return (rawBranchId != null && rawBranchId > 0) ? rawBranchId : null;
    }

    private Long readLong(Object target, String methodName) {
        try {
            java.lang.reflect.Method method = target.getClass().getMethod(methodName);
            Object value = method.invoke(target);
            return value instanceof Long ? (Long) value : null;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private boolean isFinanceEnabled(Long tenantId, Long companyId) {
        if (tenantId == null || companyId == null) {
            return true;
        }
        CompanyModuleResolver resolver = moduleResolverProvider != null ? moduleResolverProvider.getIfAvailable() : null;
        if (resolver != null && !resolver.isModuleEnabled(tenantId, companyId, "FINANCE")) {
            log.debug("Skipping Finance auto-posting for tenant {} company {}: FINANCE module not enabled", tenantId, companyId);
            return false;
        }
        return true;
    }

    private Account resolveCashAccount(Long tenantId, Long companyId, Long branchId, CompanyFinanceConfig config) {
        if (branchId != null) {
            java.util.Optional<Account> branchCash = accountRepository
                    .findFirstByTenantIdAndCompanyIdAndBranchIdAndIsBankOrCashTrueAndIsActiveTrue(tenantId, companyId, branchId);
            if (branchCash.isPresent()) {
                return branchCash.get();
            }
        }
        return config.getDefaultCashAccount();
    }

    private Account resolvePaymentAccount(String paymentMethod, Long tenantId, Long companyId, Long branchId, CompanyFinanceConfig config) {
        if (paymentMethod == null) {
            return resolveCashAccount(tenantId, companyId, branchId, config);
        }
        String method = paymentMethod.trim().toUpperCase();
        return switch (method) {
            case "CASH", "PHYSICAL_CASH" ->
                resolveCashAccount(tenantId, companyId, branchId, config);
            case "QR", "FONEPAY", "DIGITAL_WALLET", "ESEWA", "KHALTI", "CONNECT_IPS" ->
                config.getDefaultQrAccount() != null ? config.getDefaultQrAccount() : config.getDefaultBankAccount();
            case "CARD", "CREDIT_CARD", "DEBIT_CARD", "POS_CARD", "VISA", "MASTERCARD" ->
                config.getDefaultCardAccount() != null ? config.getDefaultCardAccount() : config.getDefaultBankAccount();
            case "BANK", "BANK_TRANSFER", "CHEQUE", "PDC_CHEQUE", "NEFT", "RTGS", "ONLINE_BANKING" ->
                config.getDefaultBankAccount();
            case "CREDIT", "ON_ACCOUNT", "UDHARO", "ROOM", "ROOM_CHARGE" ->
                config.getDefaultReceivableAccount();
            default ->
                resolveCashAccount(tenantId, companyId, branchId, config);
        };
    }

    /**
     * Converts a raw payment method value into a human-readable tender label
     * for use in voucher narrations, so clearing-account entries are
     * unambiguous in reconciliation (Cash vs Fonepay QR vs Card/POS).
     */
    private String tenderLabel(String paymentMethod) {
        if (paymentMethod == null) {
            return "Cash";
        }
        String method = paymentMethod.trim().toUpperCase();
        return switch (method) {
            case "CASH", "PHYSICAL_CASH" -> "Cash";
            case "QR", "FONEPAY", "DIGITAL_WALLET", "ESEWA", "KHALTI", "CONNECT_IPS" ->
                "Fonepay QR";
            case "CARD", "CREDIT_CARD", "DEBIT_CARD", "POS_CARD", "VISA", "MASTERCARD" ->
                "Card/POS";
            case "BANK", "BANK_TRANSFER", "CHEQUE", "PDC_CHEQUE", "NEFT", "RTGS", "ONLINE_BANKING" ->
                "Bank Transfer";
            case "CREDIT", "ON_ACCOUNT", "UDHARO", "ROOM", "ROOM_CHARGE" ->
                "Customer Credit";
            default -> paymentMethod.trim();
        };
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSalesInvoiceIssued(SalesInvoiceIssuedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "SALES", event.invoiceNumber())) {
                log.info("Journal voucher already exists for sales invoice {}. Skipping duplicate.", event.invoiceNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostSalesInvoices())) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.invoiceDate())) {
                log.warn("Cannot auto-post sales invoice {}: Fiscal year is locked", event.invoiceNumber());
                return;
            }

            Account receivable = config.getDefaultReceivableAccount();
            Account sales = config.getDefaultSalesAccount();
            Account vatOutput = config.getDefaultVatOutputAccount();

            if (receivable == null || sales == null) {
                log.warn("Cannot auto-post sales invoice {}: default receivable or sales account not mapped", event.invoiceNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.invoiceDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.invoiceDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "SV-" + periodKey + "-");

            Long effectiveBranchId = resolveEventBranchId(event.tenantId(), event.companyId(), event.branchId());
            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.invoiceDate(),
                    fiscalYearId, effectiveBranchId,
                    "Auto-posted Tax Invoice: " + event.invoiceNumber() + " (" + event.customerName() + ")",
                    "SALES", event.invoiceNumber()
            );

            int lineNo = 1;
            // Dr. Accounts Receivable (Total Invoice Amount)
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, receivable, event.totalAmount(),
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                    "Receivable for Invoice " + event.invoiceNumber(), event.invoiceNumber()));

            // Cr. Sales Revenue (Subtotal: Taxable + Non-taxable, excluding Output Excise)
            BigDecimal excise = event.exciseAmount() != null ? event.exciseAmount() : BigDecimal.ZERO;
            BigDecimal netSales = (event.taxableAmount() != null ? event.taxableAmount() : BigDecimal.ZERO)
                    .add(event.nonTaxableAmount() != null ? event.nonTaxableAmount() : BigDecimal.ZERO)
                    .subtract(excise)
                    .max(BigDecimal.ZERO);

            if (netSales.signum() > 0) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, sales, netSales,
                        SubledgerType.NONE, null, null,
                        "Sales revenue for Invoice " + event.invoiceNumber(), event.invoiceNumber()));
            }

            // Cr. Excise Duty Payable (Distinct from 2040 INPUT_VAT)
            if (excise.signum() > 0) {
                Account excisePayable = resolveOrCreateExcisePayableAccount(event.tenantId(), event.companyId(), config);
                if (excisePayable != null) {
                    voucher.addLine(JournalVoucherLine.ofCredit(
                            lineNo++, excisePayable, excise,
                            SubledgerType.NONE, null, null,
                            "Excise Duty Payable for Invoice " + event.invoiceNumber(), event.invoiceNumber()));
                } else {
                    log.warn("Excise Duty {} present on invoice {} but no Excise Duty Payable account could be resolved.",
                            excise, event.invoiceNumber());
                }
            }

            // Cr. VAT Output 13%
            if (event.vatAmount() != null && event.vatAmount().signum() > 0 && vatOutput != null) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, vatOutput, event.vatAmount(),
                        SubledgerType.NONE, null, null,
                        "13% Output VAT for Invoice " + event.invoiceNumber(), event.invoiceNumber()));
            }

            voucher.post("sales-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted sales voucher {} for invoice {}", voucherNumber, event.invoiceNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post sales invoice {} to finance ledger", event.invoiceNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPdcChequeRecorded(PdcChequeRecordedEvent event) {
        try {
            if (pdcService == null || !isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.recordDate())) {
                log.warn("Cannot record PDC {}: Fiscal year is locked", event.chequeNumber());
                return;
            }
            pdcService.recordFromOperationalEvent(event);
        } catch (Exception ex) {
            log.error("Failed to register PDC {} in finance ledger", event.chequeNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPdcChequeBounced(PdcChequeBouncedEvent event) {
        try {
            if (pdcService == null || !isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.actionDate())) {
                log.warn("Cannot bounce PDC {}: Fiscal year is locked", event.sourceNumber());
                return;
            }
            pdcService.bounceFromSourceEvent(event);
        } catch (Exception ex) {
            log.error("Failed to process PDC bounce for {} in finance ledger", event.sourceNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onCustomerReceiptPosted(CustomerReceiptPostedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "SALES", event.receiptNumber())) {
                log.info("Journal voucher already exists for customer receipt {}. Skipping duplicate.", event.receiptNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostCustomerReceipts())) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.receiptDate())) {
                log.warn("Cannot auto-post customer receipt {}: Fiscal year is locked", event.receiptNumber());
                return;
            }
            if (pdcService != null && pdcService.clearFromSourceEventIfPresent(
                    event.tenantId(), event.companyId(), PdcSourceType.CUSTOMER_RECEIPT,
                    event.receiptId(), event.receiptDate(), null, event.postedBy())) {
                log.info("Cleared Customer Receipt PDC {} via PdcService (Dr Bank / Cr PDC Receivable).", event.receiptNumber());
                return;
            }

            Account receivable = config.getDefaultReceivableAccount();
            Account cashOrBank = resolvePaymentAccount(event.paymentMethod(), event.tenantId(), event.companyId(), event.branchId(), config);

            if (cashOrBank == null || receivable == null) {
                log.warn("Cannot auto-post receipt {}: cash/bank or receivable account not mapped", event.receiptNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.receiptDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.receiptDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "RV-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.RECEIPT, event.receiptDate(),
                    fiscalYearId, event.branchId(),
                    "Customer Receipt: " + event.receiptNumber() + " (" + event.customerName() + ")",
                    "SALES", event.receiptNumber()
            );

            int lineNo = 1;
            // Dr. Cash / Bank
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, cashOrBank, event.receiptAmount(),
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                    "Receipt via " + tenderLabel(event.paymentMethod()) + ": " + event.receiptNumber(), event.reference()));

            BigDecimal unallocated = event.unallocatedAdvanceAmount() != null
                    ? event.unallocatedAdvanceAmount().max(BigDecimal.ZERO).min(event.receiptAmount())
                    : BigDecimal.ZERO;
            BigDecimal allocated = event.receiptAmount().subtract(unallocated);
            if (allocated.signum() > 0) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, receivable, allocated,
                        SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                        "Settlement against Accounts Receivable", event.receiptNumber()));
            }
            if (unallocated.signum() > 0) {
                Account advance = resolveCustomerAdvanceAccount(event.tenantId(), event.companyId(), config, receivable);
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, advance, unallocated,
                        SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                        "Unallocated customer advance", event.receiptNumber()));
            }

            voucher.post("receipt-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted receipt voucher {} for receipt {}", voucherNumber, event.receiptNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post customer receipt {} to finance ledger", event.receiptNumber(), ex);
        }
    }

    private Account resolveCustomerAdvanceAccount(Long tenantId, Long companyId,
                                                  CompanyFinanceConfig config, Account fallback) {
        if (config.getDefaultCustomerAdvanceAccount() != null) return config.getDefaultCustomerAdvanceAccount();
        return accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                tenantId, companyId, AccountClassification.CUSTOMER_ADVANCE).orElse(fallback);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onCustomerReceiptCancelled(CustomerReceiptCancelledEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) return;
            validateEventBranch(event);
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.receiptDate())) {
                log.warn("Skipping finance auto-post for cancelled receipt {}: fiscal year is locked for date {}",
                        event.receiptNumber(), event.receiptDate());
                return;
            }
            String source = event.receiptNumber() + "-CANCEL";
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "SALES", source)) return;
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostCustomerReceipts())) return;
            Account receivable = config.getDefaultReceivableAccount();
            Account cash = event.depositAccountId() != null
                    ? accountRepository.findByTenantIdAndCompanyIdAndId(event.tenantId(), event.companyId(), event.depositAccountId())
                        .orElse(null)
                    : resolvePaymentAccount(event.paymentMethod(), event.tenantId(), event.companyId(), event.branchId(), config);
            if (receivable == null || cash == null) {
                log.warn("Cannot reverse receipt {}: cash/bank or receivable account not mapped", event.receiptNumber());
                return;
            }
            BigDecimal allocated = event.allocatedAmount() != null ? event.allocatedAmount() : BigDecimal.ZERO;
            BigDecimal unallocated = event.unallocatedAmount() != null ? event.unallocatedAmount() : BigDecimal.ZERO;
            Account advance = resolveCustomerAdvanceAccount(event.tenantId(), event.companyId(), config, receivable);
            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), null, event.receiptDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.receiptDate());
            String number = documentNumberService.nextNumber(event.tenantId(), event.companyId(),
                    "JOURNAL_VOUCHER", periodKey, "RV-" + periodKey + "-");
            JournalVoucher voucher = JournalVoucher.createDraft(event.tenantId(), event.companyId(), number,
                    JournalVoucherType.JOURNAL, event.receiptDate(), fiscalYearId, event.branchId(),
                    "Reverse customer receipt: " + event.receiptNumber() + " (" + event.reason() + ")",
                    "SALES", source);
            int line = 1;
            if (allocated.signum() > 0) voucher.addLine(JournalVoucherLine.ofDebit(line++, receivable, allocated,
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(), "Reverse receipt AR settlement", event.receiptNumber()));
            if (unallocated.signum() > 0) voucher.addLine(JournalVoucherLine.ofDebit(line++, advance, unallocated,
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(), "Reverse customer advance", event.receiptNumber()));
            voucher.addLine(JournalVoucherLine.ofCredit(line, cash, event.amount(),
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(), "Receipt cash/bank reversal", event.receiptNumber()));
            voucher.post("receipt-cancellation-integration");
            voucherRepository.save(voucher);
        } catch (Exception ex) {
            log.error("Failed to reverse customer receipt {} in finance ledger", event.receiptNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onCustomerAdvanceApplied(CustomerAdvanceAppliedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) return;
            validateEventBranch(event);
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.applicationDate())) {
                log.warn("Skipping finance auto-post for customer advance application {}: fiscal year is locked for date {}",
                        event.receiptNumber(), event.applicationDate());
                return;
            }
            String source = event.receiptNumber() + "-ADV-" + event.allocationId();
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "SALES", source)) return;
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostCustomerReceipts())) return;
            Account receivable = config.getDefaultReceivableAccount();
            if (receivable == null) return;
            Account advance = resolveCustomerAdvanceAccount(event.tenantId(), event.companyId(), config, receivable);
            if (advance == receivable) {
                log.debug("Customer advance account not configured; advance was initially posted to AR, skipping reclassification.");
                return;
            }
            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), null, event.applicationDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.applicationDate());
            String number = documentNumberService.nextNumber(event.tenantId(), event.companyId(),
                    "JOURNAL_VOUCHER", periodKey, "JV-" + periodKey + "-");
            JournalVoucher voucher = JournalVoucher.createDraft(event.tenantId(), event.companyId(), number,
                    JournalVoucherType.JOURNAL, event.applicationDate(), fiscalYearId, event.branchId(),
                    "Apply customer advance: " + event.receiptNumber(), "SALES", source);
            voucher.addLine(JournalVoucherLine.ofDebit(1, advance, event.amount(),
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(), "Apply customer advance", event.receiptNumber()));
            voucher.addLine(JournalVoucherLine.ofCredit(2, receivable, event.amount(),
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(), "Settle accounts receivable", event.receiptNumber()));
            voucher.post("customer-advance-application");
            voucherRepository.save(voucher);
        } catch (Exception ex) {
            log.error("Failed to reclassify customer advance {} in finance ledger", event.receiptNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSupplierPaymentPosted(SupplierPaymentPostedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "PROCUREMENT", event.paymentNumber())) {
                log.info("Journal voucher already exists for supplier payment {}. Skipping duplicate.", event.paymentNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostSupplierPayments())) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.paymentDate())) {
                log.warn("Cannot auto-post supplier payment {}: Fiscal year is locked", event.paymentNumber());
                return;
            }
            if (pdcService != null && pdcService.clearFromSourceEventIfPresent(
                    event.tenantId(), event.companyId(), PdcSourceType.SUPPLIER_PAYMENT,
                    event.paymentId(), event.paymentDate(), event.bankAccountId(), event.postedBy())) {
                log.info("Cleared Supplier Payment PDC {} via PdcService (Dr PDC Payable / Cr Bank).", event.paymentNumber());
                return;
            }

            Account cashOrBank = null;
            if (event.bankAccountId() != null && !event.bankAccountId().isBlank()) {
                try {
                    Long accId = Long.parseLong(event.bankAccountId().trim());
                    cashOrBank = accountRepository.findByTenantIdAndCompanyIdAndId(event.tenantId(), event.companyId(), accId).orElse(null);
                } catch (NumberFormatException ignored) {
                    cashOrBank = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), event.bankAccountId().trim()).orElse(null);
                }
            }
            if (cashOrBank == null) {
                cashOrBank = resolvePaymentAccount(event.paymentMethod(), event.tenantId(), event.companyId(), event.branchId(), config);
            }
            Account payable = config.getDefaultPayableAccount();

            if (cashOrBank == null || payable == null) {
                log.warn("Cannot auto-post supplier payment {}: cash/bank or payable account not mapped", event.paymentNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.paymentDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.paymentDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "PV-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.PAYMENT, event.paymentDate(),
                    fiscalYearId, event.branchId(),
                    "Supplier Payment: " + event.paymentNumber() + " (" + event.supplierName() + ")",
                    "PROCUREMENT", event.paymentNumber()
            );

            int lineNo = 1;
            // Dr. Accounts Payable
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, payable, event.paymentAmount(),
                    SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                    "Payable reduction for " + event.supplierName(), event.paymentNumber()));

            // Cr. Cash / Bank
            String paymentMethod = event.paymentMethod() != null && !event.paymentMethod().isBlank()
                    ? event.paymentMethod().trim() : "UNKNOWN";
            String reference = event.chequeNumber() != null ? event.chequeNumber().trim() : "";
            String paymentNarration = "Payment via " + paymentMethod
                    + (reference.isBlank() ? "" : " (" + reference + ")");
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, cashOrBank, event.paymentAmount(),
                    SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                    paymentNarration, event.paymentNumber()));

            voucher.post("payment-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted payment voucher {} for supplier payment {}", voucherNumber, event.paymentNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post supplier payment {} to finance ledger", event.paymentNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPosSaleCompleted(PosSaleCompletedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "POS", event.invoiceNumber())) {
                log.info("Journal voucher already exists for POS sale {}. Skipping duplicate.", event.invoiceNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostPosSales())) {
                return;
            }
            LocalDate txDate = event.effectiveTransactionDate();
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), txDate)) {
                log.warn("Cannot auto-post POS sale {}: Fiscal year is locked", event.invoiceNumber());
                return;
            }

            Account sales = config.getDefaultSalesAccount();
            Account vatOutput = config.getDefaultVatOutputAccount();

            if (sales == null) {
                log.warn("Cannot auto-post POS sale {}: sales account not mapped", event.invoiceNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), txDate);
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, txDate);
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "POS-" + periodKey + "-");

            Long effectiveBranchId = resolveEventBranchId(event.tenantId(), event.companyId(), event.branchId());
            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.RECEIPT, txDate,
                    fiscalYearId, effectiveBranchId,
                    "POS Retail Sale: " + event.invoiceNumber() + " (" + event.paymentMethod() + ")",
                    "POS", event.invoiceNumber()
            );

            int lineNo = 1;
            boolean isSplit = "SPLIT".equalsIgnoreCase(event.paymentMethod());

            if (isSplit) {
                BigDecimal cashAmt = event.splitCashAmount() != null ? event.splitCashAmount() : BigDecimal.ZERO;
                BigDecimal digitalAmt = event.splitDigitalAmount() != null ? event.splitDigitalAmount() : BigDecimal.ZERO;
                if (cashAmt.signum() == 0 && digitalAmt.signum() == 0 && event.totalAmount() != null) {
                    cashAmt = event.totalAmount();
                }
                BigDecimal splitTotal = cashAmt.add(digitalAmt);
                BigDecimal creditAmount = (event.totalAmount() != null ? event.totalAmount() : BigDecimal.ZERO)
                        .subtract(splitTotal);
                if (creditAmount.signum() < 0) {
                    throw new IllegalStateException("POS split tender exceeds transaction total for " + event.invoiceNumber());
                }
                if (creditAmount.signum() > 0
                        && (event.customerId() == null || config.getDefaultReceivableAccount() == null)) {
                    log.warn("Cannot post split POS credit {} for {}: customer or receivable account is missing",
                            creditAmount, event.invoiceNumber());
                    return;
                }

                if (cashAmt.signum() > 0) {
                    Account cashAcc = resolveCashAccount(event.tenantId(), event.companyId(), event.branchId(), config);
                    if (cashAcc != null) {
                        voucher.addLine(JournalVoucherLine.ofDebit(
                                lineNo++, cashAcc, cashAmt,
                                event.customerId() != null ? SubledgerType.CUSTOMER : SubledgerType.NONE,
                                event.customerId(), event.customerName(),
                                "POS split tender (Cash) " + event.invoiceNumber(), event.invoiceNumber()));
                    }
                }

                if (digitalAmt.signum() > 0) {
                    Account digitalAcc = config.getDefaultQrAccount() != null
                            ? config.getDefaultQrAccount()
                            : (config.getDefaultCardAccount() != null ? config.getDefaultCardAccount() : config.getDefaultBankAccount());
                    if (digitalAcc != null) {
                        voucher.addLine(JournalVoucherLine.ofDebit(
                                lineNo++, digitalAcc, digitalAmt,
                                event.customerId() != null ? SubledgerType.CUSTOMER : SubledgerType.NONE,
                                event.customerId(), event.customerName(),
                                "POS split tender (" + tenderLabel(event.paymentMethod()) + ") " + event.invoiceNumber(), event.invoiceNumber()));
                    }
                }

                if (creditAmount.signum() > 0) {
                    voucher.addLine(JournalVoucherLine.ofDebit(
                            lineNo++, config.getDefaultReceivableAccount(), creditAmount,
                            SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                            "POS split tender (Customer Credit) " + event.invoiceNumber(), event.invoiceNumber()));
                }
            } else {
                Account debitAccount = resolvePaymentAccount(event.paymentMethod(), event.tenantId(), event.companyId(), event.branchId(), config);
                if (debitAccount == null) {
                    log.warn("Cannot auto-post POS sale {}: debit account not mapped for method {}", event.invoiceNumber(), event.paymentMethod());
                    return;
                }
                boolean isCredit = "CREDIT".equalsIgnoreCase(event.paymentMethod()) || "ROOM_CHARGE".equalsIgnoreCase(event.paymentMethod());
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, debitAccount, event.totalAmount(),
                        (isCredit || event.customerId() != null) ? SubledgerType.CUSTOMER : SubledgerType.NONE,
                        event.customerId(), event.customerName(),
                        "POS receipt " + event.invoiceNumber() + " via " + tenderLabel(event.paymentMethod()), event.invoiceNumber()));
            }

            // Cr. Sales Revenue
            BigDecimal netSales = (event.taxableAmount() != null ? event.taxableAmount() : BigDecimal.ZERO)
                    .add(event.nonTaxableAmount() != null ? event.nonTaxableAmount() : BigDecimal.ZERO);

            if (netSales.signum() > 0) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, sales, netSales,
                        SubledgerType.NONE, null, null,
                        "Retail revenue for POS " + event.invoiceNumber(), event.invoiceNumber()));
            }

            // Cr. VAT Output
            if (event.vatAmount() != null && event.vatAmount().signum() > 0 && vatOutput != null) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, vatOutput, event.vatAmount(),
                        SubledgerType.NONE, null, null,
                        "13% VAT for POS " + event.invoiceNumber(), event.invoiceNumber()));
            }

            // Cash rounding adjustment (paisa rounding on cash settlement):
            // negative rounding (e.g. -0.30) reduces cash collected, so debit rounding adjustment;
            // positive rounding (e.g. +0.40) increases cash collected, so credit rounding adjustment.
            BigDecimal rounding = event.roundingAmount() != null ? event.roundingAmount() : BigDecimal.ZERO;
            if (rounding.compareTo(BigDecimal.ZERO) != 0) {
                Account roundingAccount = resolveOrCreatePosRoundingAccount(event.tenantId(), event.companyId(), sales);
                if (rounding.signum() < 0) {
                    voucher.addLine(JournalVoucherLine.ofDebit(
                            lineNo++, roundingAccount, rounding.abs(),
                            SubledgerType.NONE, null, null,
                            "Cash rounding adjustment for POS " + event.invoiceNumber(), event.invoiceNumber()));
                } else {
                    voucher.addLine(JournalVoucherLine.ofCredit(
                            lineNo++, roundingAccount, rounding,
                            SubledgerType.NONE, null, null,
                            "Cash rounding adjustment for POS " + event.invoiceNumber(), event.invoiceNumber()));
                }
            }

            voucher.post("pos-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted POS voucher {} for receipt {}", voucherNumber, event.invoiceNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post POS sale {} to finance ledger", event.invoiceNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPosSaleVoided(PosSaleVoidedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            String voidSourceRef = event.invoiceNumber() + "-VOID";
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "POS", voidSourceRef)) {
                log.info("Void reversal voucher already exists for POS sale {}. Skipping duplicate.", event.invoiceNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostPosSales())) {
                return;
            }
            LocalDate txDate = event.effectiveTransactionDate();
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), txDate)) {
                log.warn("Cannot auto-post POS void reversal {}: Fiscal year is locked", event.invoiceNumber());
                return;
            }

            Account sales = config.getDefaultSalesAccount();
            Account vatOutput = config.getDefaultVatOutputAccount();
            if (sales == null) {
                log.warn("Cannot auto-post POS void reversal {}: sales account not mapped", event.invoiceNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), txDate);
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, txDate);
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "POSV-" + periodKey + "-");

            String reasonSuffix = event.voidReason() != null && !event.voidReason().isBlank()
                    ? " — " + event.voidReason().trim()
                    : "";
            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, txDate,
                    fiscalYearId, event.branchId(),
                    "POS Void Reversal: " + event.invoiceNumber() + " (" + event.paymentMethod() + ")" + reasonSuffix,
                    "POS", voidSourceRef
            );

            int lineNo = 1;

            // Dr. Sales Revenue (reversing Cr. Sales Revenue)
            BigDecimal netSales = (event.taxableAmount() != null ? event.taxableAmount() : BigDecimal.ZERO)
                    .add(event.nonTaxableAmount() != null ? event.nonTaxableAmount() : BigDecimal.ZERO);
            if (netSales.signum() > 0) {
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, sales, netSales,
                        SubledgerType.NONE, null, null,
                        "Reverse retail revenue for voided POS " + event.invoiceNumber(), event.invoiceNumber()));
            }

            // Dr. VAT Output (reversing Cr. VAT Output)
            if (event.vatAmount() != null && event.vatAmount().signum() > 0 && vatOutput != null) {
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, vatOutput, event.vatAmount(),
                        SubledgerType.NONE, null, null,
                        "Reverse 13% VAT for voided POS " + event.invoiceNumber(), event.invoiceNumber()));
            }

            // Reverse cash rounding adjustment if applied on the original POS sale
            BigDecimal rounding = event.roundingAmount() != null ? event.roundingAmount() : BigDecimal.ZERO;
            if (rounding.compareTo(BigDecimal.ZERO) != 0) {
                Account roundingAccount = resolveOrCreatePosRoundingAccount(event.tenantId(), event.companyId(), sales);
                if (rounding.signum() < 0) {
                    voucher.addLine(JournalVoucherLine.ofCredit(
                            lineNo++, roundingAccount, rounding.abs(),
                            SubledgerType.NONE, null, null,
                            "Reverse cash rounding adjustment for voided POS " + event.invoiceNumber(), event.invoiceNumber()));
                } else {
                    voucher.addLine(JournalVoucherLine.ofDebit(
                            lineNo++, roundingAccount, rounding,
                            SubledgerType.NONE, null, null,
                            "Reverse cash rounding adjustment for voided POS " + event.invoiceNumber(), event.invoiceNumber()));
                }
            }

            // Cr. Payment / Receivable account(s) (reversing original Debits)
            boolean isSplit = "SPLIT".equalsIgnoreCase(event.paymentMethod());
            if (isSplit) {
                BigDecimal cashAmt = event.splitCashAmount() != null ? event.splitCashAmount() : BigDecimal.ZERO;
                BigDecimal digitalAmt = event.splitDigitalAmount() != null ? event.splitDigitalAmount() : BigDecimal.ZERO;
                if (cashAmt.signum() == 0 && digitalAmt.signum() == 0 && event.totalAmount() != null && event.customerId() == null) {
                    cashAmt = event.totalAmount();
                }
                BigDecimal splitTotal = cashAmt.add(digitalAmt);
                BigDecimal creditAmount = (event.totalAmount() != null ? event.totalAmount() : BigDecimal.ZERO)
                        .subtract(splitTotal);
                if (creditAmount.signum() > 0 && config.getDefaultReceivableAccount() == null) {
                    log.warn("Cannot post split POS void reversal {} for customer credit: receivable account missing", event.invoiceNumber());
                    return;
                }
                if (cashAmt.signum() > 0) {
                    Account cashAcc = resolveCashAccount(event.tenantId(), event.companyId(), event.branchId(), config);
                    if (cashAcc != null) {
                        voucher.addLine(JournalVoucherLine.ofCredit(
                                lineNo++, cashAcc, cashAmt,
                                event.customerId() != null ? SubledgerType.CUSTOMER : SubledgerType.NONE,
                                event.customerId(), event.customerName(),
                                "Reverse POS split tender (Cash) " + event.invoiceNumber(), event.invoiceNumber()));
                    }
                }
                if (digitalAmt.signum() > 0) {
                    Account digitalAcc = config.getDefaultQrAccount() != null
                            ? config.getDefaultQrAccount()
                            : (config.getDefaultCardAccount() != null ? config.getDefaultCardAccount() : config.getDefaultBankAccount());
                    if (digitalAcc != null) {
                        voucher.addLine(JournalVoucherLine.ofCredit(
                                lineNo++, digitalAcc, digitalAmt,
                                event.customerId() != null ? SubledgerType.CUSTOMER : SubledgerType.NONE,
                                event.customerId(), event.customerName(),
                                "Reverse POS split tender (Digital) " + event.invoiceNumber(), event.invoiceNumber()));
                    }
                }
                if (creditAmount.signum() > 0) {
                    voucher.addLine(JournalVoucherLine.ofCredit(
                            lineNo++, config.getDefaultReceivableAccount(), creditAmount,
                            SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                            "Reverse POS split tender (Customer Credit) " + event.invoiceNumber(), event.invoiceNumber()));
                }
            } else {
                Account creditAccount = resolvePaymentAccount(event.paymentMethod(), event.tenantId(), event.companyId(), event.branchId(), config);
                if (creditAccount == null) {
                    log.warn("Cannot auto-post POS void reversal {}: payment account not mapped for method {}", event.invoiceNumber(), event.paymentMethod());
                    return;
                }
                boolean isCredit = "CREDIT".equalsIgnoreCase(event.paymentMethod()) || "ROOM_CHARGE".equalsIgnoreCase(event.paymentMethod());
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, creditAccount, event.totalAmount(),
                        (isCredit || event.customerId() != null) ? SubledgerType.CUSTOMER : SubledgerType.NONE,
                        event.customerId(), event.customerName(),
                        "Reverse POS receipt " + event.invoiceNumber() + " via " + tenderLabel(event.paymentMethod()), event.invoiceNumber()));
            }

            voucher.post("pos-void-reversal");
            voucherRepository.save(voucher);
            log.info("Auto-posted POS void reversal voucher {} for transaction {}", voucherNumber, event.invoiceNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post POS void reversal {} to finance ledger", event.invoiceNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPosRecipeCogsPosted(PosRecipeCogsPostedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) return;
            validateEventBranch(event);
            if (event.totalCogsCost() == null || event.totalCogsCost().signum() <= 0) return;
            String source = event.transactionNumber() + "-RECIPE-COGS";
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "POS_RECIPE_COGS", source)) return;
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.transactionDate())) {
                log.warn("Cannot auto-post POS recipe COGS {}: fiscal year is locked", event.transactionNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostPosSales())) return;
            Account cogs = config.getDefaultCogsAccount();
            Account inventory = config.getDefaultInventoryAccount();
            if (cogs == null || inventory == null) {
                log.warn("Cannot auto-post POS recipe COGS {}: COGS or inventory account is not mapped", event.transactionNumber());
                return;
            }
            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.transactionDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.transactionDate());
            String number = documentNumberService.nextNumber(event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "POS-COGS-" + periodKey + "-");
            JournalVoucher voucher = JournalVoucher.createDraft(event.tenantId(), event.companyId(), number,
                    JournalVoucherType.JOURNAL, event.transactionDate(), fiscalYearId, event.branchId(),
                    "POS recipe ingredient consumption: " + event.transactionNumber(), "POS_RECIPE_COGS", source);
            voucher.addLine(JournalVoucherLine.ofDebit(1, cogs, event.totalCogsCost(),
                    SubledgerType.NONE, null, null, "Recipe ingredient COGS for " + event.transactionNumber(), event.transactionNumber()));
            voucher.addLine(JournalVoucherLine.ofCredit(2, inventory, event.totalCogsCost(),
                    SubledgerType.NONE, null, null, "Inventory consumed by POS recipe " + event.transactionNumber(), event.transactionNumber()));
            voucher.post("pos-recipe-cogs-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted POS recipe COGS voucher {} for transaction {}", number, event.transactionNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post POS recipe COGS for transaction {}", event.transactionNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPurchaseInvoicePosted(PurchaseInvoicePostedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "PROCUREMENT", event.invoiceNumber())) {
                log.info("Journal voucher already exists for purchase invoice {}. Skipping duplicate.", event.invoiceNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostPurchaseInvoices())) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.invoiceDate())) {
                log.warn("Cannot auto-post purchase invoice {}: Fiscal year is locked", event.invoiceNumber());
                return;
            }

            Account inventory = config.getDefaultInventoryAccount();
            Account payable = config.getDefaultPayableAccount();
            Account vatInput = config.getDefaultVatInputAccount();

            if (inventory == null || payable == null) {
                log.warn("Cannot auto-post purchase invoice {}: default inventory or payable account not mapped", event.invoiceNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.invoiceDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.invoiceDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "PIV-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.invoiceDate(),
                    fiscalYearId, event.branchId(),
                    "Auto-posted Purchase Bill: " + event.invoiceNumber() + " (" + event.supplierName() + ")",
                    "PROCUREMENT", event.invoiceNumber()
            );

            boolean isVat = isCompanyVatRegistered(event.tenantId(), event.companyId());

            BigDecimal claimableExcise = event.claimableExciseAmount() != null ? event.claimableExciseAmount() : BigDecimal.ZERO;
            BigDecimal nonClaimableExcise = event.nonClaimableExciseAmount() != null ? event.nonClaimableExciseAmount() : BigDecimal.ZERO;

            int lineNo = 1;
            // Dr. Inventory Asset / Direct Expense (Net amount: Taxable + Non-taxable + Non-claimable Excise)
            BigDecimal netPurchase = (event.taxableAmount() != null ? event.taxableAmount() : BigDecimal.ZERO)
                    .add(event.nonTaxableAmount() != null ? event.nonTaxableAmount() : BigDecimal.ZERO);
            if (netPurchase.signum() == 0 && event.subtotalAmount() != null && event.subtotalAmount().signum() > 0) {
                netPurchase = event.subtotalAmount();
            }

            if (isVat && vatInput != null && (event.vatAmount() != null && event.vatAmount().signum() > 0 || claimableExcise.signum() > 0)) {
                // 1. VAT Registered Entity: Split into Net Inventory (+ non-claimable excise), Claimable Excise, and Input VAT
                BigDecimal capitalizedInventory = netPurchase.add(nonClaimableExcise);
                if (capitalizedInventory.signum() > 0) {
                    voucher.addLine(JournalVoucherLine.ofDebit(
                            lineNo++, inventory, capitalizedInventory,
                            SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                            nonClaimableExcise.signum() > 0
                                    ? "Purchase of goods/services (incl. capitalized excise) on bill " + event.invoiceNumber()
                                    : "Purchase of goods/services on bill " + event.invoiceNumber(),
                            event.invoiceNumber()));
                }

                if (claimableExcise.signum() > 0) {
                    Account exciseReceivable = resolveOrCreateExciseReceivableAccount(event.tenantId(), event.companyId(), config);
                    if (exciseReceivable != null) {
                        voucher.addLine(JournalVoucherLine.ofDebit(
                                lineNo++, exciseReceivable, claimableExcise,
                                SubledgerType.NONE, null, null,
                                "Claimable input Excise Duty credit on bill " + event.invoiceNumber(), event.invoiceNumber()));
                    } else if (capitalizedInventory.signum() == 0) {
                        voucher.addLine(JournalVoucherLine.ofDebit(
                                lineNo++, inventory, claimableExcise,
                                SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                                "Input Excise Duty on bill " + event.invoiceNumber(), event.invoiceNumber()));
                    }
                }

                if (event.vatAmount() != null && event.vatAmount().signum() > 0) {
                    voucher.addLine(JournalVoucherLine.ofDebit(
                            lineNo++, vatInput, event.vatAmount(),
                            SubledgerType.NONE, null, null,
                            "13% Input VAT claim for bill " + event.invoiceNumber(), event.invoiceNumber()));
                }
            } else if (isVat && nonClaimableExcise.signum() > 0) {
                BigDecimal capitalizedInventory = netPurchase.add(nonClaimableExcise);
                if (capitalizedInventory.signum() > 0) {
                    voucher.addLine(JournalVoucherLine.ofDebit(
                            lineNo++, inventory, capitalizedInventory,
                            SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                            "Purchase of goods/services (incl. capitalized excise) on bill " + event.invoiceNumber(),
                            event.invoiceNumber()));
                }
            } else {
                // 2. PAN-Only (Non-VAT) Entity: Gross-Up Rule (Nepal Income Tax Act Sec 15)
                // Non-recoverable VAT charged by supplier is capitalized into Inventory Asset / Cost
                BigDecimal grossPurchase = (event.totalAmount() != null && event.totalAmount().signum() > 0)
                        ? event.totalAmount()
                        : netPurchase.add(event.vatAmount() != null ? event.vatAmount() : BigDecimal.ZERO);

                if (grossPurchase.signum() > 0) {
                    voucher.addLine(JournalVoucherLine.ofDebit(
                            lineNo++, inventory, grossPurchase,
                            SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                            "Gross purchase cost (including non-recoverable VAT) on bill " + event.invoiceNumber(), event.invoiceNumber()));
                }
            }

            // Cr. TDS Payable (if applicable)
            Account tdsPayable = null;
            if (event.tdsAmount() != null && event.tdsAmount().signum() > 0) {
                tdsPayable = config.getDefaultTdsPayableAccount();
                if (tdsPayable == null) {
                    tdsPayable = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), "2050")
                            .orElse(null);
                }
                if (tdsPayable != null) {
                    voucher.addLine(JournalVoucherLine.ofCredit(
                            lineNo++, tdsPayable, event.tdsAmount(),
                            SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                            "Withholding Tax (TDS) deducted on bill " + event.invoiceNumber(), event.invoiceNumber()));
                } else {
                    log.warn("TDS amount {} deducted on bill {} but no TDS Payable account mapped. Crediting full amount to Accounts Payable to maintain balance.",
                            event.tdsAmount(), event.invoiceNumber());
                }
            }

            // Cr. Accounts Payable (Creditors) - Net Payable after TDS if TDS account is mapped, else full Total
            BigDecimal apCredit;
            if (tdsPayable != null && event.netPayableAmount() != null && event.netPayableAmount().signum() > 0) {
                apCredit = event.netPayableAmount();
            } else {
                apCredit = event.totalAmount();
            }

            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, payable, apCredit,
                    SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                    "Accounts Payable to " + event.supplierName() + " for bill " + event.invoiceNumber(), event.invoiceNumber()));

            voucher.post("procurement-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted purchase voucher {} for bill {}", voucherNumber, event.invoiceNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post purchase invoice {} to finance ledger", event.invoiceNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStockAdjustmentPosted(StockAdjustmentPostedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "INVENTORY", event.adjustmentNumber())) {
                log.info("Journal voucher already exists for stock adjustment {}. Skipping duplicate.", event.adjustmentNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostStockAdjustments())) {
                return;
            }
            if (event.totalCost() == null || event.totalCost().signum() <= 0) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.adjustmentDate())) {
                log.warn("Cannot auto-post stock adjustment {}: Fiscal year is locked", event.adjustmentNumber());
                return;
            }

            Account inventory = config.getDefaultInventoryAccount();
            Account shrinkageCogs = config.getDefaultCogsAccount();

            if (inventory == null || shrinkageCogs == null) {
                log.warn("Cannot auto-post stock adjustment {}: inventory or COGS/shrinkage account not mapped", event.adjustmentNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.adjustmentDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.adjustmentDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "STK-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.adjustmentDate(),
                    fiscalYearId, event.branchId(),
                    "Stock Adjustment: " + event.adjustmentNumber() + " (" + event.adjustmentType() + " - " + (event.reason() != null ? event.reason() : "Audit") + ")",
                    "INVENTORY", event.adjustmentNumber()
            );

            int lineNo = 1;
            if ("INCREASE".equalsIgnoreCase(event.adjustmentType())) {
                // Physical stock overage: Dr. Inventory Asset, Cr. Stock Adjustment Gain
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, inventory, event.totalCost(),
                        SubledgerType.NONE, null, null,
                        "Stock count surplus asset recognition - " + event.adjustmentNumber(), event.adjustmentNumber()));

                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, shrinkageCogs, event.totalCost(),
                        SubledgerType.NONE, null, null,
                        "Stock count surplus gain - " + event.adjustmentNumber(), event.adjustmentNumber()));
            } else {
                // Physical stock shortage/damage: Dr. Shrinkage Loss Expense, Cr. Inventory Asset
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, shrinkageCogs, event.totalCost(),
                        SubledgerType.NONE, null, null,
                        "Stock shrinkage & loss expense - " + event.adjustmentNumber(), event.adjustmentNumber()));

                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, inventory, event.totalCost(),
                        SubledgerType.NONE, null, null,
                        "Inventory asset reduction from audit count - " + event.adjustmentNumber(), event.adjustmentNumber()));
            }

            voucher.post("inventory-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted stock adjustment voucher {} for {}", voucherNumber, event.adjustmentNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post stock adjustment {} to finance ledger", event.adjustmentNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSalesReturnPosted(SalesReturnPostedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "SALES", event.creditNoteNumber())) {
                log.info("Journal voucher already exists for credit note {}. Skipping duplicate.", event.creditNoteNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostSalesInvoices())) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.returnDate())) {
                log.warn("Cannot auto-post credit note {}: Fiscal year is locked", event.creditNoteNumber());
                return;
            }

            Account receivable = config.getDefaultReceivableAccount();
            Account sales = config.getDefaultSalesAccount();
            Account vatOutput = config.getDefaultVatOutputAccount();

            if (receivable == null || sales == null) {
                log.warn("Cannot auto-post credit note {}: receivable or sales account not mapped", event.creditNoteNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), null, event.returnDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.returnDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "CN-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.returnDate(),
                    fiscalYearId, event.branchId(),
                    "Credit Note: " + event.creditNoteNumber() + " against Invoice " + event.invoiceNumber() + " (" + event.customerName() + ")",
                    "SALES", event.creditNoteNumber()
            );

            int lineNo = 1;
            // Dr. Sales Revenue (Return)
            BigDecimal netReturn = (event.taxableAmount() != null ? event.taxableAmount() : BigDecimal.ZERO)
                    .add(event.nonTaxableAmount() != null ? event.nonTaxableAmount() : BigDecimal.ZERO);
            if (netReturn.signum() == 0 && event.totalAmount() != null) {
                netReturn = event.vatAmount() != null ? event.totalAmount().subtract(event.vatAmount()) : event.totalAmount();
            }

            if (netReturn.signum() > 0) {
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, sales, netReturn,
                        SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                        "Sales return reversal for Credit Note " + event.creditNoteNumber(), event.creditNoteNumber()));
            }

            // Dr. VAT Output 13% (Reversal of collected VAT)
            if (event.vatAmount() != null && event.vatAmount().signum() > 0 && vatOutput != null) {
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, vatOutput, event.vatAmount(),
                        SubledgerType.NONE, null, null,
                        "13% Output VAT credit reversal for " + event.creditNoteNumber(), event.creditNoteNumber()));
            }

            // Cr. Accounts Receivable (Customer balance deduction)
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, receivable, event.totalAmount(),
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                    "Receivable reduction for Credit Note " + event.creditNoteNumber(), event.creditNoteNumber()));

            voucher.post("sales-return-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted sales return voucher {} for credit note {}", voucherNumber, event.creditNoteNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post credit note {} to finance ledger", event.creditNoteNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPurchaseReturnPosted(PurchaseReturnPostedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "PROCUREMENT", event.debitNoteNumber())) {
                log.info("Journal voucher already exists for debit note {}. Skipping duplicate.", event.debitNoteNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostPurchaseInvoices())) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.returnDate())) {
                log.warn("Cannot auto-post debit note {}: Fiscal year is locked", event.debitNoteNumber());
                return;
            }

            Account payable = config.getDefaultPayableAccount();
            Account inventory = config.getDefaultInventoryAccount();
            Account vatInput = config.getDefaultVatInputAccount();

            if (payable == null || inventory == null) {
                log.warn("Cannot auto-post debit note {}: payable or inventory account not mapped", event.debitNoteNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.returnDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.returnDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "DN-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.returnDate(),
                    fiscalYearId, event.branchId(),
                    "Debit Note: " + event.debitNoteNumber() + " against Invoice " + event.invoiceNumber() + " (" + event.supplierName() + ")",
                    "PROCUREMENT", event.debitNoteNumber()
            );

            boolean isVat = isCompanyVatRegistered(event.tenantId(), event.companyId());

            int lineNo = 1;
            // Dr. Accounts Payable (Reduction in vendor liability)
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, payable, event.totalAmount(),
                    SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                    "Payable reduction for Debit Note " + event.debitNoteNumber(), event.debitNoteNumber()));

            // Cr. Inventory Asset (Reduction in inventory asset)
            BigDecimal netReturn = (event.taxableAmount() != null ? event.taxableAmount() : BigDecimal.ZERO)
                    .add(event.nonTaxableAmount() != null ? event.nonTaxableAmount() : BigDecimal.ZERO);
            if (netReturn.signum() == 0 && event.totalAmount() != null) {
                netReturn = event.vatAmount() != null ? event.totalAmount().subtract(event.vatAmount()) : event.totalAmount();
            }

            if (isVat && vatInput != null && event.vatAmount() != null && event.vatAmount().signum() > 0) {
                // VAT Company: Cr. Inventory (Net) + Cr. VAT Input (Reversal of Claim)
                if (netReturn.signum() > 0) {
                    voucher.addLine(JournalVoucherLine.ofCredit(
                            lineNo++, inventory, netReturn,
                            SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                            "Inventory outbound credit for Debit Note " + event.debitNoteNumber(), event.debitNoteNumber()));
                }

                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, vatInput, event.vatAmount(),
                        SubledgerType.NONE, null, null,
                        "13% Input VAT reversal for Debit Note " + event.debitNoteNumber(), event.debitNoteNumber()));
            } else {
                // PAN-Only Company: Cr. Inventory at Gross cost (Total debit note amount)
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, inventory, event.totalAmount(),
                        SubledgerType.SUPPLIER, event.supplierId(), event.supplierName(),
                        "Inventory reversal at gross cost for Debit Note " + event.debitNoteNumber(), event.debitNoteNumber()));
            }

            voucher.post("purchase-return-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted purchase return voucher {} for debit note {}", voucherNumber, event.debitNoteNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post debit note {} to finance ledger", event.debitNoteNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSalesDeliveryCompleted(SalesDeliveryCompletedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "DELIVERY", event.deliveryNumber())) {
                log.info("Journal voucher already exists for sales delivery {}. Skipping duplicate.", event.deliveryNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostSalesInvoices())) {
                return;
            }
            if (event.totalCogsCost() == null || event.totalCogsCost().signum() <= 0) {
                log.debug("Skipping COGS voucher for delivery {}: total cost is zero", event.deliveryNumber());
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.deliveryDate())) {
                log.warn("Cannot auto-post delivery COGS {}: Fiscal year is locked", event.deliveryNumber());
                return;
            }

            Account cogsAccount = config.getDefaultCogsAccount();
            Account inventoryAccount = config.getDefaultInventoryAccount();

            if (cogsAccount == null || inventoryAccount == null) {
                log.warn("Cannot auto-post delivery COGS {}: default COGS or inventory account not mapped", event.deliveryNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), null, event.deliveryDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.deliveryDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "COG-" + periodKey + "-");

            Long effectiveBranchId = resolveEventBranchId(event.tenantId(), event.companyId(), event.branchId());
            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.deliveryDate(),
                    fiscalYearId, effectiveBranchId,
                    "Cost of Goods Sold (COGS) for Delivery: " + event.deliveryNumber() + " (" + event.customerName() + ")",
                    "SALES_DELIVERY", event.deliveryNumber()
            );

            int lineNo = 1;
            // Dr. Cost of Goods Sold (COGS Expense)
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, cogsAccount, event.totalCogsCost(),
                    SubledgerType.CUSTOMER, event.customerId(), event.customerName(),
                    "COGS for dispatched goods on delivery " + event.deliveryNumber(), event.deliveryNumber()));

            // Cr. Inventory Asset (Reduction of warehouse stock asset)
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, inventoryAccount, event.totalCogsCost(),
                    SubledgerType.NONE, null, null,
                    "Inventory asset reduction for delivery " + event.deliveryNumber(), event.deliveryNumber()));

            voucher.post("inventory-cogs-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted COGS voucher {} for delivery {}", voucherNumber, event.deliveryNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post delivery COGS {} to finance ledger", event.deliveryNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPosSessionClosed(PosSessionClosedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "POS_SESSION", event.zReportNumber())) {
                log.info("Journal voucher already exists for POS session {}. Skipping duplicate.", event.zReportNumber());
                return;
            }
            if (event.variance() == null || event.variance().signum() == 0) {
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostPosSales())) {
                return;
            }
            LocalDate sessionDate = event.effectiveSessionDate();
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), sessionDate)) {
                log.warn("Cannot auto-post POS session variance {}: Fiscal year is locked", event.zReportNumber());
                return;
            }

            Account cashInTill = resolveCashAccount(event.tenantId(), event.companyId(), event.branchId(), config);
            Account expenseOrLoss = config.getDefaultCogsAccount(); // Shrinkage/loss/variance account

            if (cashInTill == null || expenseOrLoss == null) {
                log.warn("Cannot auto-post POS session variance {}: default cash or expense account not mapped", event.zReportNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), sessionDate);
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, sessionDate);
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "VAR-" + periodKey + "-");

            BigDecimal absVariance = event.variance().abs();
            boolean isShortage = event.variance().signum() < 0;

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, sessionDate,
                    fiscalYearId, event.branchId(),
                    "POS Session Cash " + (isShortage ? "Shortage" : "Overage") + " Variance: " + event.zReportNumber(),
                    "POS_SESSION", event.zReportNumber()
            );

            int lineNo = 1;
            if (isShortage) {
                // Shortage: Dr. Cash Shortage Expense, Cr. Cash in Till
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, expenseOrLoss, absVariance,
                        SubledgerType.NONE, null, null,
                        "Cash shortage expense at session close - " + event.zReportNumber(), event.zReportNumber()));

                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, cashInTill, absVariance,
                        SubledgerType.NONE, null, null,
                        "Cash in till reduction due to shortage - " + event.zReportNumber(), event.zReportNumber()));
            } else {
                // Overage: Dr. Cash in Till, Cr. Miscellaneous Gain/Income
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, cashInTill, absVariance,
                        SubledgerType.NONE, null, null,
                        "Cash in till surplus at session close - " + event.zReportNumber(), event.zReportNumber()));

                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, expenseOrLoss, absVariance,
                        SubledgerType.NONE, null, null,
                        "Cash overage gain at session close - " + event.zReportNumber(), event.zReportNumber()));
            }

            voucher.post("pos-session-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted POS session variance voucher {} for {}", voucherNumber, event.zReportNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post POS session variance {} to finance ledger", event.zReportNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onGoodsReceiptLandedCostAllocated(GoodsReceiptLandedCostAllocatedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (!Boolean.TRUE.equals(config.getAutoPostPurchaseInvoices())) {
                return;
            }
            if (event.totalLandedCost() == null || event.totalLandedCost().signum() <= 0) {
                log.debug("Skipping landed cost voucher for GRN {}: total cost is zero", event.receiptNumber());
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.allocationDate())) {
                log.warn("Cannot auto-post landed cost for GRN {}: Fiscal year is locked", event.receiptNumber());
                return;
            }

            if (voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                    event.tenantId(), event.companyId(), "LANDED_COST", event.receiptNumber(),
                    com.erp.business.finance.domain.JournalVoucherStatus.CANCELLED).isPresent()) {
                log.warn("Landed cost voucher already exists for GRN {}", event.receiptNumber());
                return;
            }

            Account inventoryAccount = config.getDefaultInventoryAccount();
            if (inventoryAccount == null) {
                inventoryAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), "1040")
                        .orElse(null);
            }

            Account payableAccount = config.getDefaultPayableAccount();
            if (payableAccount == null) {
                payableAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), "2010")
                        .orElse(null);
            }

            if (inventoryAccount == null || payableAccount == null) {
                log.warn("Cannot auto-post landed cost for GRN {}: default inventory or payable account not mapped", event.receiptNumber());
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), null, event.allocationDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.allocationDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "LC-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.allocationDate(),
                    fiscalYearId, null,
                    "Landed Cost Allocation (NAS 2) for GRN: " + event.receiptNumber() + " [" + event.allocationMethod() + "]",
                    "LANDED_COST", event.receiptNumber()
            );

            int lineNo = 1;
            // Dr. Inventory Asset (Capitalize freight, customs duties, clearing fees into inventory value)
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, inventoryAccount, event.totalLandedCost(),
                    SubledgerType.NONE, null, null,
                    "Capitalized landed cost for GRN " + event.receiptNumber(), event.receiptNumber()));

            // Cr. Landed Cost Clearing / Accounts Payable per charge vendor
            if (event.charges() != null && !event.charges().isEmpty()) {
                BigDecimal sumCr = BigDecimal.ZERO;
                for (GoodsReceiptLandedCostAllocatedEvent.LandedCostCharge charge : event.charges()) {
                    if (charge.amount() != null && charge.amount().signum() > 0) {
                        SubledgerType subledger = charge.vendorId() != null ? SubledgerType.SUPPLIER : SubledgerType.NONE;
                        String desc = charge.chargeType() + (charge.description() != null ? " - " + charge.description() : "");
                        voucher.addLine(JournalVoucherLine.ofCredit(
                                lineNo++, payableAccount, charge.amount(),
                                subledger, charge.vendorId(), charge.vendorName(),
                                desc, charge.referenceNumber() != null ? charge.referenceNumber() : event.receiptNumber()));
                        sumCr = sumCr.add(charge.amount());
                    }
                }
                BigDecimal diff = event.totalLandedCost().subtract(sumCr);
                if (diff.signum() != 0) {
                    voucher.addLine(JournalVoucherLine.ofCredit(
                            lineNo++, payableAccount, diff,
                            SubledgerType.NONE, null, null,
                            "Landed cost clearing balancing difference", event.receiptNumber()));
                }
            } else {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, payableAccount, event.totalLandedCost(),
                        SubledgerType.NONE, null, null,
                        "Landed cost clearing for GRN " + event.receiptNumber(), event.receiptNumber()));
            }

            voucher.post("procurement-landed-cost-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted Landed Cost voucher {} for GRN {}", voucherNumber, event.receiptNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post landed cost for GRN {} to finance ledger", event.receiptNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStockTransferDispatched(StockTransferDispatchedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "INVENTORY_TRANSFER", event.transferNumber() + "-DISPATCH")) {
                log.info("Journal voucher already exists for stock transfer dispatch {}. Skipping duplicate.", event.transferNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (event.totalTransferCost() == null || event.totalTransferCost().signum() <= 0) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.transferDate())) {
                log.warn("Cannot auto-post stock transfer dispatch {}: Fiscal year is locked", event.transferNumber());
                return;
            }

            Account inventoryAccount = config.getDefaultInventoryAccount();
            if (inventoryAccount == null) {
                inventoryAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), "1040")
                        .orElse(null);
            }
            if (inventoryAccount == null) {
                log.warn("Cannot auto-post stock transfer dispatch {}: inventory account 1040 not found", event.transferNumber());
                return;
            }

            final Account effectiveInventory = inventoryAccount;
            Account inTransitAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), "1045")
                    .orElseGet(() -> {
                        Account acc = Account.create(
                                event.tenantId(), event.companyId(), effectiveInventory.getAccountGroup(), "1045",
                                "Inventory in Transit", "मार्गस्थ मौज्दात",
                                AccountClassification.INVENTORY, false, false, "NPR", true
                        );
                        return accountRepository.save(acc);
                    });

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.transferDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.transferDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "TRF-DISP-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.transferDate(),
                    fiscalYearId, event.sourceBranchId(),
                    "Inter-Branch Stock Transfer Dispatch: " + event.transferNumber() + " (Wh #" + event.sourceWarehouseId() + " -> Wh #" + event.destinationWarehouseId() + ")",
                    "INVENTORY", event.transferNumber()
            );

            int lineNo = 1;
            // Dr. Inventory In-Transit (1045)
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, inTransitAccount, event.totalTransferCost(),
                    SubledgerType.NONE, null, null,
                    "Inventory In-Transit dispatched for " + event.transferNumber(), event.transferNumber()
            ));

            // Cr. Source Inventory Asset (1040)
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, inventoryAccount, event.totalTransferCost(),
                    SubledgerType.NONE, null, null,
                    "Stock transfer dispatch out of source warehouse for " + event.transferNumber(), event.transferNumber()
            ));

            voucher.post("inventory-transfer-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted Stock Transfer Dispatch voucher {} for {}", voucherNumber, event.transferNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post stock transfer dispatch {} to finance ledger", event.transferNumber(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStockTransferReceived(StockTransferReceivedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "INVENTORY_TRANSFER", event.transferNumber() + "-RECEIVE")) {
                log.info("Journal voucher already exists for stock transfer receipt {}. Skipping duplicate.", event.transferNumber());
                return;
            }
            CompanyFinanceConfig config = getOrCreateConfig(event.tenantId(), event.companyId());
            if (event.totalTransferCost() == null || event.totalTransferCost().signum() <= 0) {
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.receiptDate())) {
                log.warn("Cannot auto-post stock transfer receipt {}: Fiscal year is locked", event.transferNumber());
                return;
            }

            Account inventoryAccount = config.getDefaultInventoryAccount();
            if (inventoryAccount == null) {
                inventoryAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), "1040")
                        .orElse(null);
            }
            if (inventoryAccount == null) {
                log.warn("Cannot auto-post stock transfer receipt {}: inventory account 1040 not found", event.transferNumber());
                return;
            }

            final Account effectiveInventory = inventoryAccount;
            Account inTransitAccount = accountRepository.findByTenantIdAndCompanyIdAndCode(event.tenantId(), event.companyId(), "1045")
                    .orElseGet(() -> {
                        Account acc = Account.create(
                                event.tenantId(), event.companyId(), effectiveInventory.getAccountGroup(), "1045",
                                "Inventory in Transit", "मार्गस्थ मौज्दात",
                                AccountClassification.INVENTORY, false, false, "NPR", true
                        );
                        return accountRepository.save(acc);
                    });

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.receiptDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.receiptDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "TRF-REC-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.receiptDate(),
                    fiscalYearId, event.destinationBranchId(),
                    "Inter-Branch Stock Transfer Receipt: " + event.transferNumber() + " (Wh #" + event.sourceWarehouseId() + " -> Wh #" + event.destinationWarehouseId() + ")",
                    "INVENTORY", event.transferNumber()
            );

            int lineNo = 1;
            // Dr. Destination Inventory Asset (1040)
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, inventoryAccount, event.totalTransferCost(),
                    SubledgerType.NONE, null, null,
                    "Stock transfer received into destination warehouse for " + event.transferNumber(), event.transferNumber()
            ));

            // Cr. Inventory In-Transit (1045)
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, inTransitAccount, event.totalTransferCost(),
                    SubledgerType.NONE, null, null,
                    "Clear Inventory In-Transit on receipt for " + event.transferNumber(), event.transferNumber()
            ));

            voucher.post("inventory-transfer-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted Stock Transfer Receipt voucher {} for {}", voucherNumber, event.transferNumber());
        } catch (Exception ex) {
            log.error("Failed to auto-post stock transfer receipt {} to finance ledger", event.transferNumber(), ex);
        }
    }

    private Long resolveFiscalYearId(Long tenantId, Long companyId, Long explicitFiscalYearId, LocalDate date) {
        if (explicitFiscalYearId != null) {
            if (explicitFiscalYearId <= 0) {
                throw new IllegalArgumentException(
                        "Fiscal year ID must be a positive company fiscal year ID: " + explicitFiscalYearId);
            }
            if (fiscalYearRepository != null) {
                fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, explicitFiscalYearId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Fiscal year " + explicitFiscalYearId + " does not belong to company " + companyId));
            }
            return explicitFiscalYearId;
        }
        if (fiscalYearRepository == null) {
            return null;
        }
        try {
            List<CompanyFiscalYear> fiscalYears =
                    fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            if (fiscalYears == null || fiscalYears.isEmpty()) {
                return null;
            }
            if (date != null) {
                for (CompanyFiscalYear fy : fiscalYears) {
                    if (fy.isDateWithinFiscalPeriod(date)) {
                        return fy.getId();
                    }
                }
            }
            return fiscalYears.stream()
                    .filter(CompanyFiscalYear::isActive)
                    .map(CompanyFiscalYear::getId)
                    .findFirst()
                    .orElse(null);
        } catch (Exception ex) {
            log.debug("Could not resolve fiscalYearId from repository: {}", ex.getMessage());
            return null;
        }
    }

    private String resolveFiscalPeriodKey(Long tenantId, Long companyId, LocalDate date) {
        return resolveFiscalPeriodKey(tenantId, companyId, null, date);
    }

    private String resolveFiscalPeriodKey(Long tenantId, Long companyId, Long explicitFiscalYearId, LocalDate date) {
        if (date == null) date = LocalDate.now(ZoneId.of("Asia/Kathmandu"));
        if (fiscalYearRepository != null) {
            try {
                List<CompanyFiscalYear> fiscalYears = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
                if (explicitFiscalYearId != null) {
                    for (CompanyFiscalYear fy : fiscalYears) {
                        if (explicitFiscalYearId.equals(fy.getId())) {
                            return fy.getCode().replaceAll("[^a-zA-Z0-9-]", "");
                        }
                    }
                }
                for (CompanyFiscalYear fy : fiscalYears) {
                    if (fy.isDateWithinFiscalPeriod(date)) {
                        return fy.getCode().replaceAll("[^a-zA-Z0-9-]", "");
                    }
                }
            } catch (Exception ex) {
                log.debug("Could not resolve CompanyFiscalYear from repository: {}", ex.getMessage());
            }
        }
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(date);
            int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
            return startYear + "-" + String.format("%02d", (startYear + 1) % 100);
        } catch (Exception ex) {
            return String.valueOf(date.getYear());
        }
    }

    private boolean isFiscalYearLocked(Long tenantId, Long companyId, LocalDate date) {
        return isFiscalYearLocked(tenantId, companyId, null, date);
    }

    private boolean isFiscalYearLocked(Long tenantId, Long companyId, Long explicitFiscalYearId, LocalDate date) {
        if (fiscalYearRepository == null) return false;
        try {
            List<CompanyFiscalYear> fiscalYears = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            if (explicitFiscalYearId != null) {
                for (CompanyFiscalYear fy : fiscalYears) {
                    if (explicitFiscalYearId.equals(fy.getId()) && fy.isLocked()) {
                        return true;
                    }
                }
            }
            if (date != null) {
                for (CompanyFiscalYear fy : fiscalYears) {
                    if (fy.isDateWithinFiscalPeriod(date) && fy.isLocked()) {
                        return true;
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("Error checking fiscal year lock: {}", ex.getMessage());
        }
        return false;
    }

    private Account resolveOrCreatePosRoundingAccount(Long tenantId, Long companyId, Account fallbackSales) {
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "4090")
                .orElseGet(() -> {
                    if (fallbackSales == null || fallbackSales.getAccountGroup() == null) {
                        return fallbackSales;
                    }
                    Account created = accountRepository.save(Account.create(
                            tenantId, companyId, fallbackSales.getAccountGroup(),
                            "4090", "Cash Rounding Adjustment", "नगद मिलान हिसाब",
                            AccountClassification.NON_OPERATING_REVENUE,
                            false, false, "NPR", true));
                    return created != null ? created : fallbackSales;
                });
    }

    private Account resolveOrCreateExcisePayableAccount(Long tenantId, Long companyId, CompanyFinanceConfig config) {
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2060")
                .orElseGet(() -> {
                    Account ref = config.getDefaultVatOutputAccount() != null
                            ? config.getDefaultVatOutputAccount()
                            : accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2050")
                                    .orElse(config.getDefaultPayableAccount());
                    if (ref == null || ref.getAccountGroup() == null) {
                        return null;
                    }
                    return accountRepository.save(Account.create(
                            tenantId, companyId, ref.getAccountGroup(),
                            "2060", "Excise Duty Payable", "अन्तःशुल्क तिर्नुपर्ने",
                            AccountClassification.DUTIES_AND_TAXES,
                            false, false, "NPR", true));
                });
    }

    private Account resolveOrCreateExciseReceivableAccount(Long tenantId, Long companyId, CompanyFinanceConfig config) {
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1055")
                .orElseGet(() -> {
                    Account ref = config.getDefaultInventoryAccount() != null
                            ? config.getDefaultInventoryAccount()
                            : config.getDefaultReceivableAccount();
                    if (ref == null || ref.getAccountGroup() == null) {
                        return null;
                    }
                    return accountRepository.save(Account.create(
                            tenantId, companyId, ref.getAccountGroup(),
                            "1055", "Excise Duty Receivable", "दाबी गर्न मिल्ने अन्तःशुल्क",
                            AccountClassification.OTHER_CURRENT_ASSET,
                            false, false, "NPR", true));
                });
    }

    private CompanyFinanceConfig getOrCreateConfig(Long tenantId, Long companyId) {
        return configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> {
                    coaService.seedStandardNepalCoa(tenantId, companyId, "system");
                    return configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                            .orElseGet(() -> configRepository.save(CompanyFinanceConfig.createDefault(tenantId, companyId)));
                });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onEmployeeLoanDisbursed(EmployeeLoanDisbursedEvent event) {
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            String sourceRef = event.sourceReference();
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "HR", sourceRef)) {
                log.info("Journal voucher already exists for HR loan disbursement {}. Skipping duplicate.", sourceRef);
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.disbursementDate())) {
                log.warn("Cannot auto-post HR loan {}: Fiscal year is locked", sourceRef);
                return;
            }

            Account advanceReceivable = resolveAccountById(event.tenantId(), event.companyId(), event.advanceReceivableAccountId());
            Account paymentAccount = resolveAccountById(event.tenantId(), event.companyId(), event.paymentAccountId());
            if (advanceReceivable == null || paymentAccount == null) {
                log.warn("Cannot auto-post HR loan {}: advance receivable or payment account missing", sourceRef);
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.disbursementDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.disbursementDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "HR-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.PAYMENT, event.disbursementDate(),
                    fiscalYearId, event.branchId(),
                    "Employee loan/advance disbursed (" + sourceRef + ")",
                    "HR", sourceRef
            );

            voucher.addLine(JournalVoucherLine.ofDebit(
                    1, advanceReceivable, event.principalAmount(),
                    SubledgerType.NONE, null, null,
                    "Staff loan/advance receivable for " + sourceRef, sourceRef));
            voucher.addLine(JournalVoucherLine.ofCredit(
                    2, paymentAccount, event.principalAmount(),
                    SubledgerType.NONE, null, null,
                    "Payment for staff loan/advance " + sourceRef, sourceRef));

            voucher.post(event.disbursedBy() != null ? event.disbursedBy() : "hr-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted HR loan voucher {} for {}", voucherNumber, sourceRef);
        } catch (Exception ex) {
            log.error("Failed to auto-post HR employee loan {} to finance ledger", event.sourceReference(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPayrollApproved(PayrollApprovedEvent event) {
        String sourceRef = "PAYROLL-ACCRUAL-" + event.runNumber();
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "HR", sourceRef)) {
                log.info("Journal voucher already exists for payroll accrual {}. Skipping duplicate.", sourceRef);
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.postingDate())) {
                log.warn("Cannot auto-post payroll accrual {}: Fiscal year is locked", sourceRef);
                return;
            }

            Account salaryExpense = resolveAccountById(event.tenantId(), event.companyId(), event.salaryExpenseAccountId());
            Account salaryPayable = resolveAccountById(event.tenantId(), event.companyId(), event.salaryPayableAccountId());
            if (salaryExpense == null || salaryPayable == null) {
                log.warn("Cannot auto-post payroll accrual {}: salary expense or salary payable account missing", sourceRef);
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.postingDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.postingDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "HR-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.JOURNAL, event.postingDate(),
                    fiscalYearId, event.branchId(),
                    "Payroll accrual for " + event.runNumber() + " (BS " + event.bsYear() + "-" + String.format("%02d", event.bsMonth()) + ")",
                    "HR", sourceRef
            );

            int lineNo = 1;
            if (isPositive(event.totalGross())) {
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, salaryExpense, event.totalGross(),
                        SubledgerType.NONE, null, null,
                        "Gross salary expense for " + event.runNumber(), sourceRef));
            }
            Account employerSsfExpense = resolveAccountById(event.tenantId(), event.companyId(), event.employerSsfExpenseAccountId());
            if (isPositive(event.totalEmployerSsf())) {
                Account expAccount = employerSsfExpense != null ? employerSsfExpense : salaryExpense;
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, expAccount, event.totalEmployerSsf(),
                        SubledgerType.NONE, null, null,
                        "Employer SSF contribution for " + event.runNumber(), sourceRef));
            }
            if (isPositive(event.totalEmployerEpf())) {
                Account expAccount = employerSsfExpense != null ? employerSsfExpense : salaryExpense;
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, expAccount, event.totalEmployerEpf(),
                        SubledgerType.NONE, null, null,
                        "Employer EPF contribution for " + event.runNumber(), sourceRef));
            }

            if (isPositive(event.totalNetPay())) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, salaryPayable, event.totalNetPay(),
                        SubledgerType.NONE, null, null,
                        "Net salary payable for " + event.runNumber(), sourceRef));
            }
            BigDecimal totalSsf = safeAdd(event.totalEmployerSsf(), event.totalEmployeeSsf());
            if (isPositive(totalSsf)) {
                Account ssfPayable = resolveAccountById(event.tenantId(), event.companyId(), event.ssfPayableAccountId());
                if (ssfPayable == null) {
                    log.warn("Missing SSF payable account for payroll accrual {}", sourceRef);
                    return;
                }
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, ssfPayable, totalSsf,
                        SubledgerType.NONE, null, null,
                        "SSF payable (Employer + Employee) for " + event.runNumber(), sourceRef));
            }
            BigDecimal totalEpf = safeAdd(event.totalEmployerEpf(), event.totalEmployeeEpf());
            if (isPositive(totalEpf)) {
                Account epfPayable = resolveAccountById(event.tenantId(), event.companyId(), event.epfPayableAccountId());
                if (epfPayable == null) {
                    log.warn("Missing EPF payable account for payroll accrual {}", sourceRef);
                    return;
                }
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, epfPayable, totalEpf,
                        SubledgerType.NONE, null, null,
                        "EPF payable (Employer + Employee) for " + event.runNumber(), sourceRef));
            }
            if (isPositive(event.totalCit())) {
                Account citPayable = resolveAccountById(event.tenantId(), event.companyId(), event.citPayableAccountId());
                if (citPayable == null) {
                    log.warn("Missing CIT payable account for payroll accrual {}", sourceRef);
                    return;
                }
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, citPayable, event.totalCit(),
                        SubledgerType.NONE, null, null,
                        "CIT deduction payable for " + event.runNumber(), sourceRef));
            }
            if (isPositive(event.totalTds())) {
                Account tdsPayable = resolveAccountById(event.tenantId(), event.companyId(), event.tdsPayableAccountId());
                if (tdsPayable == null) {
                    log.warn("Missing TDS payable account for payroll accrual {}", sourceRef);
                    return;
                }
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, tdsPayable, event.totalTds(),
                        SubledgerType.NONE, null, null,
                        "Payroll TDS/SST withholding for " + event.runNumber(), sourceRef));
            }
            if (isPositive(event.totalLoanDeduction())) {
                Account advanceReceivable = resolveAccountById(event.tenantId(), event.companyId(), event.advanceReceivableAccountId());
                if (advanceReceivable == null) {
                    log.warn("Missing advance receivable account for payroll accrual {}", sourceRef);
                    return;
                }
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, advanceReceivable, event.totalLoanDeduction(),
                        SubledgerType.NONE, null, null,
                        "Staff loan/advance recovery for " + event.runNumber(), sourceRef));
            }

            voucher.post(event.approvedBy() != null ? event.approvedBy() : "hr-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted payroll accrual voucher {} for {}", voucherNumber, sourceRef);
        } catch (Exception ex) {
            log.error("Failed to auto-post payroll accrual {} to finance ledger", sourceRef, ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPayrollDisbursed(PayrollDisbursedEvent event) {
        String batchSuffix = (event.paymentReference() != null && !event.paymentReference().isBlank())
                ? event.paymentReference().trim()
                : event.runNumber();
        String sourceRef = batchSuffix.startsWith("PAYROLL-DISB-") ? batchSuffix : "PAYROLL-DISB-" + batchSuffix;
        try {
            if (!isFinanceEnabled(event.tenantId(), event.companyId())) {
                return;
            }
            validateEventBranch(event);
            if (!isPositive(event.totalNetPaid())) {
                return;
            }
            if (isAlreadyProcessed(event.tenantId(), event.companyId(), "HR", sourceRef)) {
                log.info("Journal voucher already exists for payroll disbursement {}. Skipping duplicate.", sourceRef);
                return;
            }
            if (isFiscalYearLocked(event.tenantId(), event.companyId(), event.fiscalYearId(), event.disbursementDate())) {
                log.warn("Cannot auto-post payroll disbursement {}: Fiscal year is locked", sourceRef);
                return;
            }

            Account salaryPayable = resolveAccountById(event.tenantId(), event.companyId(), event.salaryPayableAccountId());
            Account paymentAccount = resolveAccountById(event.tenantId(), event.companyId(), event.paymentAccountId());
            if (salaryPayable == null || paymentAccount == null) {
                log.warn("Cannot auto-post payroll disbursement {}: salary payable or payment account missing", sourceRef);
                return;
            }

            Long fiscalYearId = resolveFiscalYearId(event.tenantId(), event.companyId(), event.fiscalYearId(), event.disbursementDate());
            String periodKey = resolveFiscalPeriodKey(event.tenantId(), event.companyId(), fiscalYearId, event.disbursementDate());
            String voucherNumber = documentNumberService.nextNumber(
                    event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "HR-" + periodKey + "-");

            JournalVoucher voucher = JournalVoucher.createDraft(
                    event.tenantId(), event.companyId(), voucherNumber,
                    JournalVoucherType.PAYMENT, event.disbursementDate(),
                    fiscalYearId, event.branchId(),
                    "Payroll disbursement for " + event.runNumber() + " (" + batchSuffix + ")",
                    "HR", sourceRef
            );

            voucher.addLine(JournalVoucherLine.ofDebit(
                    1, salaryPayable, event.totalNetPaid(),
                    SubledgerType.NONE, null, null,
                    "Settlement of net salary payable for " + event.runNumber(), sourceRef));
            voucher.addLine(JournalVoucherLine.ofCredit(
                    2, paymentAccount, event.totalNetPaid(),
                    SubledgerType.NONE, null, null,
                    "Salary payment disbursement for " + event.runNumber(), sourceRef));

            voucher.post(event.disbursedBy() != null ? event.disbursedBy() : "hr-integration");
            voucherRepository.save(voucher);
            log.info("Auto-posted payroll disbursement voucher {} for {}", voucherNumber, sourceRef);
        } catch (Exception ex) {
            log.error("Failed to auto-post payroll disbursement {} to finance ledger", sourceRef, ex);
        }
    }

    private Account resolveAccountById(Long tenantId, Long companyId, Long accountId) {
        if (accountId == null) {
            return null;
        }
        return accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, accountId).orElse(null);
    }

    private boolean isPositive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private BigDecimal safeAdd(BigDecimal a, BigDecimal b) {
        return (a != null ? a : BigDecimal.ZERO).add(b != null ? b : BigDecimal.ZERO);
    }
}
