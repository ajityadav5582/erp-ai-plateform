package com.erp.business.finance.application.loan;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.domain.loan.DisbursementMode;
import com.erp.business.finance.domain.loan.Loan;
import com.erp.business.finance.domain.loan.LoanPayment;
import com.erp.business.finance.domain.loan.LoanPaymentType;
import com.erp.business.finance.domain.loan.LoanType;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class FinanceLoanVoucherAdapter implements LoanVoucherPort {

    private final AccountRepository accountRepository;
    private final AccountGroupRepository groupRepository;
    private final CompanyFinanceConfigRepository configRepository;
    private final JournalVoucherRepository voucherRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final DocumentNumberService documentNumberService;

    @Override
    public Optional<Long> postDisbursementVoucher(Loan loan, Long bankAccountId, String actor) {
        if (loan == null) {
            return Optional.empty();
        }
        if (loan.getDisbursementMode() != DisbursementMode.BANK_CASH
                && loan.getDisbursementMode() != DisbursementMode.OPENING_BALANCE) {
            return Optional.empty();
        }

        Long tenantId = loan.getTenantId();
        Long companyId = loan.getCompanyId();

        Account liabilityAccount = resolveOrCreateLiabilityAccount(loan);
        if (liabilityAccount == null) {
            log.debug("Skipping GL voucher for loan {}: no liability account or COA group available", loan.getLoanNumber());
            return Optional.empty();
        }

        if (loan.getDisbursementMode() == DisbursementMode.BANK_CASH) {
            postBankCashDisbursement(tenantId, companyId, loan, liabilityAccount, bankAccountId, actor);
        } else {
            postOpeningBalanceEntry(tenantId, companyId, loan, liabilityAccount, actor);
        }

        return Optional.ofNullable(liabilityAccount.getId());
    }

    @Override
    public Optional<Long> postPaymentVoucher(Loan loan, LoanPayment payment, String actor) {
        if (loan == null || payment == null) {
            return Optional.empty();
        }
        Long tenantId = loan.getTenantId();
        Long companyId = loan.getCompanyId();

        Account liabilityAccount = resolveOrCreateLiabilityAccount(loan);
        if (liabilityAccount == null) {
            log.debug("Skipping payment GL voucher for {}: no liability account available", payment.getPaymentNumber());
            return Optional.empty();
        }

        String periodKey = resolvePeriodKey(tenantId, companyId, payment.getPaymentDate(), payment.getFiscalYearId());

        if (payment.getPaymentType() == LoanPaymentType.INTEREST_ADDED) {
            BigDecimal interest = safeMoney(payment.getInterestAmount());
            BigDecimal tds = safeMoney(payment.getTdsAmount());
            BigDecimal netLiabilityIncrease = interest.subtract(tds).max(BigDecimal.ZERO);
            if (interest.signum() <= 0) {
                return Optional.empty();
            }

            Account interestExpense = resolveOrCreateInterestExpenseAccount(tenantId, companyId);
            if (interestExpense == null) {
                return Optional.empty();
            }

            Account tdsPayable = tds.signum() > 0 ? resolveOrCreateTdsPayableAccount(tenantId, companyId) : null;
            if (tds.signum() > 0 && tdsPayable == null) {
                return Optional.empty();
            }

            String voucherNumber = nextVoucherNumber(tenantId, companyId, loan.getBranchId(), periodKey, "JV-" + periodKey + "-");
            JournalVoucher voucher = JournalVoucher.createDraft(
                    tenantId, companyId, voucherNumber,
                    JournalVoucherType.JOURNAL, payment.getPaymentDate(),
                    payment.getFiscalYearId(), loan.getBranchId(),
                    "Interest capitalized on " + loan.getLoanNumber() + " (" + payment.getPaymentNumber() + ")",
                    "LOANS", payment.getPaymentNumber()
            );

            int lineNo = 1;
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, interestExpense, interest,
                    SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                    "Accrued interest expense - " + payment.getPaymentNumber(), payment.getPaymentNumber()
            ));
            if (tds.signum() > 0 && tdsPayable != null) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, tdsPayable, tds,
                        SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                        "TDS withheld on capitalized interest - " + payment.getPaymentNumber(), payment.getPaymentNumber()
                ));
            }
            if (netLiabilityIncrease.signum() > 0) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo, liabilityAccount, netLiabilityIncrease,
                        SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                        "Capitalized interest added to loan - " + payment.getPaymentNumber(), payment.getPaymentNumber()
                ));
            }

            voucher.post(actor);
            JournalVoucher saved = voucherRepository.save(voucher);
            return Optional.ofNullable(saved.getId());
        }

        // INSTALMENT or EXTRA_REPAYMENT
        BigDecimal principal = safeMoney(payment.getPrincipalAmount());
        BigDecimal interest = safeMoney(payment.getInterestAmount());
        BigDecimal penal = safeMoney(payment.getPenalCharges());
        BigDecimal tds = safeMoney(payment.getTdsAmount());
        BigDecimal netPaid = safeMoney(payment.getNetAmountPaid());

        Account bankAccount = netPaid.signum() > 0 ? resolveBankAccount(tenantId, companyId, payment.getBankAccountId()) : null;
        if (netPaid.signum() > 0 && bankAccount == null) {
            log.debug("Skipping payment GL voucher for {}: no bank account available", payment.getPaymentNumber());
            return Optional.empty();
        }
        Account interestExpense = interest.signum() > 0 ? resolveOrCreateInterestExpenseAccount(tenantId, companyId) : null;
        if (interest.signum() > 0 && interestExpense == null) {
            return Optional.empty();
        }
        Account penalExpense = penal.signum() > 0 ? resolveOrCreateFinanceChargesAccount(tenantId, companyId) : null;
        if (penal.signum() > 0 && penalExpense == null) {
            return Optional.empty();
        }
        Account tdsPayable = tds.signum() > 0 ? resolveOrCreateTdsPayableAccount(tenantId, companyId) : null;
        if (tds.signum() > 0 && tdsPayable == null) {
            return Optional.empty();
        }

        String voucherNumber = nextVoucherNumber(tenantId, companyId, loan.getBranchId(), periodKey, "PV-" + periodKey + "-");
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNumber,
                JournalVoucherType.PAYMENT, payment.getPaymentDate(),
                payment.getFiscalYearId(), loan.getBranchId(),
                "Loan repayment " + payment.getPaymentNumber() + " for " + loan.getLoanNumber() + " (" + loan.getLenderName() + ")",
                "LOANS", payment.getPaymentNumber()
        );

        int lineNo = 1;
        if (principal.signum() > 0) {
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, liabilityAccount, principal,
                    SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                    "Loan principal repaid - " + payment.getPaymentNumber(), payment.getPaymentNumber()
            ));
        }
        if (interest.signum() > 0 && interestExpense != null) {
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, interestExpense, interest,
                    SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                    "Loan interest expense - " + payment.getPaymentNumber(), payment.getPaymentNumber()
            ));
        }
        if (penal.signum() > 0 && penalExpense != null) {
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, penalExpense, penal,
                    SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                    "Loan penal/late charges - " + payment.getPaymentNumber(), payment.getPaymentNumber()
            ));
        }
        if (tds.signum() > 0 && tdsPayable != null) {
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, tdsPayable, tds,
                    SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                    "TDS withheld on loan interest - " + payment.getPaymentNumber(), payment.getPaymentNumber()
            ));
        }
        if (netPaid.signum() > 0 && bankAccount != null) {
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo, bankAccount, netPaid,
                    SubledgerType.BANK, bankAccount.getId(), bankAccount.getName(),
                    "Loan payment net payout - " + payment.getPaymentNumber(), payment.getPaymentNumber()
            ));
        }

        voucher.post(actor);
        JournalVoucher saved = voucherRepository.save(voucher);
        return Optional.ofNullable(saved.getId());
    }

    @Override
    public Optional<Long> postPaymentReversalVoucher(Loan loan, LoanPayment payment, String reason, String actor) {
        if (loan == null || payment == null) {
            return Optional.empty();
        }
        Long tenantId = loan.getTenantId();
        Long companyId = loan.getCompanyId();

        if (payment.getVoucherId() == null) {
            return Optional.empty();
        }

        Optional<JournalVoucher> origOpt = voucherRepository.findByTenantIdAndCompanyIdAndId(
                tenantId, companyId, payment.getVoucherId());
        if (origOpt.isEmpty() || origOpt.get().getLines().isEmpty()) {
            return Optional.empty();
        }

        JournalVoucher orig = origOpt.get();
        String periodKey = resolvePeriodKey(tenantId, companyId, payment.getPaymentDate(), payment.getFiscalYearId());
        String revNumber = nextVoucherNumber(tenantId, companyId, loan.getBranchId(), periodKey, "REV-" + periodKey + "-");
        String safeReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Loan payment cancelled";

        JournalVoucher reversal = JournalVoucher.createDraft(
                tenantId, companyId, revNumber,
                JournalVoucherType.JOURNAL, payment.getPaymentDate(),
                payment.getFiscalYearId(), loan.getBranchId(),
                "[REVERSAL] " + safeReason + " (" + payment.getPaymentNumber() + ")",
                "LOANS", payment.getPaymentNumber() + "-REV"
        );

        int lineNo = 1;
        for (JournalVoucherLine origLine : orig.getLines()) {
            if (origLine.getDebitAmount() != null && origLine.getDebitAmount().signum() > 0) {
                reversal.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, origLine.getAccount(), origLine.getDebitAmount(),
                        origLine.getSubledgerType(), origLine.getSubledgerId(), origLine.getSubledgerName(),
                        "Reversal of " + payment.getPaymentNumber(), orig.getVoucherNumber()
                ));
            } else if (origLine.getCreditAmount() != null && origLine.getCreditAmount().signum() > 0) {
                reversal.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, origLine.getAccount(), origLine.getCreditAmount(),
                        origLine.getSubledgerType(), origLine.getSubledgerId(), origLine.getSubledgerName(),
                        "Reversal of " + payment.getPaymentNumber(), orig.getVoucherNumber()
                ));
            }
        }

        reversal.post(actor);
        JournalVoucher saved = voucherRepository.save(reversal);
        return Optional.ofNullable(saved.getId());
    }

    @Override
    public Optional<YearEndVoucherResult> postYearEndAccrualAndReversal(
            Loan loan,
            Long fiscalYearId,
            String fiscalYearCode,
            LocalDate ashadhEndDate,
            LocalDate reversalDate,
            Long nextFiscalYearId,
            BigDecimal accruedAmount,
            String actor
    ) {
        if (loan == null || accruedAmount == null || accruedAmount.signum() <= 0) {
            return Optional.empty();
        }
        Long tenantId = loan.getTenantId();
        Long companyId = loan.getCompanyId();

        Account interestExpense = resolveOrCreateInterestExpenseAccount(tenantId, companyId);
        Account interestPayable = resolveOrCreateInterestPayableAccount(tenantId, companyId);
        if (interestExpense == null || interestPayable == null) {
            log.debug("Skipping year-end accrual GL vouchers for loan {}: missing expense or payable account", loan.getLoanNumber());
            return Optional.empty();
        }

        String periodKey = fiscalYearCode != null && !fiscalYearCode.isBlank()
                ? fiscalYearCode.replaceAll("[^a-zA-Z0-9-]", "")
                : resolvePeriodKey(tenantId, companyId, ashadhEndDate, fiscalYearId);

        String accrualVoucherNo = nextVoucherNumber(tenantId, companyId, loan.getBranchId(), periodKey, "JV-" + periodKey + "-");
        JournalVoucher accrualVoucher = JournalVoucher.createDraft(
                tenantId,
                companyId,
                accrualVoucherNo,
                JournalVoucherType.JOURNAL,
                ashadhEndDate,
                fiscalYearId,
                loan.getBranchId(),
                "Year-end accrued loan interest for " + loan.getLoanNumber() + " (" + loan.getLenderName() + ") FY " + periodKey,
                "LOANS",
                loan.getLoanNumber() + "-FY" + fiscalYearId + "-ACCRUAL"
        );
        accrualVoucher.addLine(JournalVoucherLine.ofDebit(
                1, interestExpense, accruedAmount,
                SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                "Accrued interest expense to Ashadh end - " + loan.getLoanNumber(), loan.getLoanNumber()
        ));
        accrualVoucher.addLine(JournalVoucherLine.ofCredit(
                2, interestPayable, accruedAmount,
                SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                "Accrued interest payable - " + loan.getLoanNumber(), loan.getLoanNumber()
        ));
        accrualVoucher.post(actor);
        JournalVoucher savedAccrual = voucherRepository.save(accrualVoucher);

        String nextPeriodKey = resolvePeriodKey(tenantId, companyId, reversalDate, nextFiscalYearId);
        String reversalVoucherNo = nextVoucherNumber(tenantId, companyId, loan.getBranchId(), nextPeriodKey, "REV-" + nextPeriodKey + "-");
        JournalVoucher reversalVoucher = JournalVoucher.createDraft(
                tenantId,
                companyId,
                reversalVoucherNo,
                JournalVoucherType.JOURNAL,
                reversalDate,
                nextFiscalYearId,
                loan.getBranchId(),
                "[1 SHRAWAN AUTO-REVERSAL] Year-end accrued interest reversal for " + loan.getLoanNumber() + " (FY " + periodKey + ")",
                "LOANS",
                loan.getLoanNumber() + "-FY" + fiscalYearId + "-ACCRUAL-REV"
        );
        reversalVoucher.addLine(JournalVoucherLine.ofDebit(
                1, interestPayable, accruedAmount,
                SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                "Reversal of prior-year accrued interest payable - " + loan.getLoanNumber(), savedAccrual.getVoucherNumber()
        ));
        reversalVoucher.addLine(JournalVoucherLine.ofCredit(
                2, interestExpense, accruedAmount,
                SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                "Reversal of prior-year accrued interest expense - " + loan.getLoanNumber(), savedAccrual.getVoucherNumber()
        ));
        reversalVoucher.post(actor);
        JournalVoucher savedReversal = voucherRepository.save(reversalVoucher);

        return Optional.of(new YearEndVoucherResult(savedAccrual.getId(), savedReversal.getId()));
    }

    private void postBankCashDisbursement(Long tenantId, Long companyId, Loan loan,
                                          Account liabilityAccount, Long bankAccountId, String actor) {
        BigDecimal principal = loan.getPrincipalAmount();
        if (principal == null || principal.signum() <= 0) {
            return;
        }

        Account bankAccount = resolveBankAccount(tenantId, companyId, bankAccountId);
        if (bankAccount == null) {
            log.debug("Skipping BANK_CASH GL voucher for loan {}: no bank/cash account configured", loan.getLoanNumber());
            return;
        }

        BigDecimal fee = loan.getProcessingFee() != null ? loan.getProcessingFee() : BigDecimal.ZERO;
        BigDecimal netBankProceeds = principal.subtract(fee).setScale(2, RoundingMode.HALF_UP);
        Account feeAccount = fee.signum() > 0 ? resolveOrCreateFinanceChargesAccount(tenantId, companyId) : null;
        if (fee.signum() > 0 && feeAccount == null) {
            netBankProceeds = principal;
            fee = BigDecimal.ZERO;
        }

        if (netBankProceeds.signum() <= 0) {
            log.warn("Skipping BANK_CASH GL voucher for loan {}: processing fee >= principal", loan.getLoanNumber());
            return;
        }

        String periodKey = resolvePeriodKey(tenantId, companyId, loan.getDisbursementDate(), loan.getFiscalYearId());
        String voucherNumber = nextVoucherNumber(tenantId, companyId, loan.getBranchId(), periodKey, "RV-" + periodKey + "-");

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNumber,
                JournalVoucherType.RECEIPT, loan.getDisbursementDate(),
                loan.getFiscalYearId(), loan.getBranchId(),
                "Loan disbursement " + loan.getLoanNumber() + " from " + loan.getLenderName(),
                "LOANS", loan.getLoanNumber()
        );

        int lineNo = 1;
        voucher.addLine(JournalVoucherLine.ofDebit(
                lineNo++, bankAccount, netBankProceeds,
                SubledgerType.BANK, bankAccount.getId(), bankAccount.getName(),
                "Loan proceeds received - " + loan.getLoanNumber(), loan.getLoanNumber()
        ));

        if (fee.signum() > 0 && feeAccount != null) {
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, feeAccount, fee,
                    SubledgerType.NONE, null, null,
                    "Loan processing fee - " + loan.getLoanNumber(), loan.getLoanNumber()
            ));
        }

        voucher.addLine(JournalVoucherLine.ofCredit(
                lineNo, liabilityAccount, principal,
                SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                "Loan liability recognized - " + loan.getLoanNumber(), loan.getLoanNumber()
        ));

        voucher.post(actor);
        voucherRepository.save(voucher);
        log.info("Posted BANK_CASH disbursement voucher {} for loan {}", voucherNumber, loan.getLoanNumber());
    }

    private void postOpeningBalanceEntry(Long tenantId, Long companyId, Loan loan,
                                         Account liabilityAccount, String actor) {
        BigDecimal outstanding = loan.getOutstandingPrincipal();
        if (outstanding == null || outstanding.signum() <= 0) {
            return;
        }

        Account offsetAccount = resolveOpeningOffsetAccount(tenantId, companyId);
        if (offsetAccount == null) {
            log.debug("Skipping OPENING_BALANCE GL voucher for loan {}: no opening offset account found", loan.getLoanNumber());
            return;
        }

        String periodKey = resolvePeriodKey(tenantId, companyId, loan.getDisbursementDate(), loan.getFiscalYearId());
        String voucherNumber = nextVoucherNumber(tenantId, companyId, loan.getBranchId(), periodKey, "JV-" + periodKey + "-");

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNumber,
                JournalVoucherType.JOURNAL, loan.getDisbursementDate(),
                loan.getFiscalYearId(), loan.getBranchId(),
                "Opening balance migration for loan " + loan.getLoanNumber() + " (" + loan.getLenderName() + ")",
                "LOANS", loan.getLoanNumber() + "-OPENING"
        );

        voucher.addLine(JournalVoucherLine.ofDebit(
                1, offsetAccount, outstanding,
                SubledgerType.NONE, null, null,
                "Opening balance offset - " + loan.getLoanNumber(), loan.getLoanNumber()
        ));
        voucher.addLine(JournalVoucherLine.ofCredit(
                2, liabilityAccount, outstanding,
                SubledgerType.NONE, loan.getId(), loan.getLenderName(),
                "Opening loan balance - " + loan.getLoanNumber(), loan.getLoanNumber()
        ));

        voucher.post(actor);
        voucherRepository.save(voucher);
        log.info("Posted OPENING_BALANCE voucher {} for loan {}", voucherNumber, loan.getLoanNumber());
    }

    private String nextVoucherNumber(Long tenantId, Long companyId, Long branchId, String periodKey, String prefix) {
        String generated = documentNumberService.nextNumber(
                tenantId, companyId, branchId, "JOURNAL_VOUCHER", periodKey, prefix);
        return (generated != null && !generated.isBlank())
                ? generated
                : prefix + System.currentTimeMillis() % 1_000_000L;
    }

    private Account resolveOrCreateLiabilityAccount(Loan loan) {
        Long tenantId = loan.getTenantId();
        Long companyId = loan.getCompanyId();
        if (loan.getLedgerAccountId() != null) {
            Optional<Account> explicit = accountRepository.findByTenantIdAndCompanyIdAndId(
                    tenantId, companyId, loan.getLedgerAccountId());
            if (explicit.isPresent()) {
                return explicit.get();
            }
        }

        boolean shortTerm = loan.getLoanType() == LoanType.OVERDRAFT;
        AccountClassification classification = shortTerm
                ? AccountClassification.SHORT_TERM_BORROWING
                : AccountClassification.LONG_TERM_BORROWING;
        String code = shortTerm ? "2150" : "2310";
        String name = shortTerm ? "Short-Term Borrowings & Overdraft" : "Long-Term Loans & Borrowings";
        String nameNp = shortTerm ? "अल्पकालीन ऋण तथा ओभरड्राफ्ट" : "दीर्घकालीन ऋण दायित्व";

        Optional<Account> byCode = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, code);
        if (byCode.isPresent()) {
            return byCode.get();
        }
        Optional<Account> byClass = accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                tenantId, companyId, classification);
        if (byClass.isPresent()) {
            return byClass.get();
        }

        Optional<AccountGroup> liabilityGroup = groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2100")
                .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2000"));
        if (liabilityGroup.isEmpty()) {
            return null;
        }

        Account created = Account.create(
                tenantId, companyId, liabilityGroup.get(), code, name, nameNp,
                classification, false, false, loan.getCurrencyCode(), true
        );
        return accountRepository.save(created);
    }

    private Account resolveBankAccount(Long tenantId, Long companyId, Long bankAccountId) {
        if (bankAccountId != null) {
            Optional<Account> explicit = accountRepository.findByTenantIdAndCompanyIdAndId(
                    tenantId, companyId, bankAccountId);
            if (explicit.isPresent()) {
                return explicit.get();
            }
        }
        Optional<CompanyFinanceConfig> config = configRepository.findByTenantIdAndCompanyId(tenantId, companyId);
        if (config.isPresent() && config.get().getDefaultBankAccount() != null) {
            return config.get().getDefaultBankAccount();
        }
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1020")
                .or(() -> accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                        tenantId, companyId, AccountClassification.BANK))
                .or(() -> accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1010"))
                .orElse(null);
    }

    private Account resolveOrCreateInterestExpenseAccount(Long tenantId, Long companyId) {
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6061")
                .or(() -> accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                        tenantId, companyId, AccountClassification.FINANCIAL_EXPENSE))
                .orElseGet(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6000")
                        .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "5000"))
                        .map(grp -> accountRepository.save(Account.create(
                                tenantId, companyId, grp, "6061",
                                "Interest Expense on Loans", "ऋण ब्याज खर्च",
                                AccountClassification.FINANCIAL_EXPENSE, false, false, "NPR", true
                        )))
                        .orElse(null));
    }

    private Account resolveOrCreateFinanceChargesAccount(Long tenantId, Long companyId) {
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6060")
                .or(() -> accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                        tenantId, companyId, AccountClassification.FINANCIAL_EXPENSE))
                .orElseGet(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6000")
                        .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "5000"))
                        .map(grp -> accountRepository.save(Account.create(
                                tenantId, companyId, grp, "6060",
                                "Finance & Bank Charges", "बैंक तथा वित्तीय खर्च",
                                AccountClassification.FINANCIAL_EXPENSE, false, false, "NPR", true
                        )))
                        .orElse(null));
    }

    private Account resolveOrCreateInterestPayableAccount(Long tenantId, Long companyId) {
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2160")
                .orElseGet(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2100")
                        .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2000"))
                        .map(grp -> accountRepository.save(Account.create(
                                tenantId, companyId, grp, "2160",
                                "Interest Payable on Loans", "तिर्नुपर्ने ऋण ब्याज",
                                AccountClassification.OTHER_CURRENT_LIABILITY, false, false, "NPR", true
                        )))
                        .orElse(null));
    }

    private Account resolveOrCreateTdsPayableAccount(Long tenantId, Long companyId) {
        Optional<CompanyFinanceConfig> config = configRepository.findByTenantIdAndCompanyId(tenantId, companyId);
        if (config.isPresent() && config.get().getDefaultTdsPayableAccount() != null) {
            return config.get().getDefaultTdsPayableAccount();
        }
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2050")
                .or(() -> accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                        tenantId, companyId, AccountClassification.TDS_PAYABLE))
                .orElseGet(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2200")
                        .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2100"))
                        .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2000"))
                        .map(grp -> accountRepository.save(Account.create(
                                tenantId, companyId, grp, "2050",
                                "TDS Payable", "कट्टी कर तिर्नुपर्ने",
                                AccountClassification.TDS_PAYABLE, false, false, "NPR", true
                        )))
                        .orElse(null));
    }

    private Account resolveOpeningOffsetAccount(Long tenantId, Long companyId) {
        Optional<CompanyFinanceConfig> config = configRepository.findByTenantIdAndCompanyId(tenantId, companyId);
        if (config.isPresent() && config.get().getDefaultRetainedEarningsAccount() != null) {
            return config.get().getDefaultRetainedEarningsAccount();
        }
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "3020")
                .or(() -> accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                        tenantId, companyId, AccountClassification.RETAINED_EARNINGS))
                .orElse(null);
    }

    private String resolvePeriodKey(Long tenantId, Long companyId, LocalDate date, Long fiscalYearId) {
        LocalDate effectiveDate = date != null ? date : LocalDate.now();
        if (fiscalYearRepository != null && fiscalYearId != null) {
            try {
                Optional<CompanyFiscalYear> fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(
                        tenantId, companyId, fiscalYearId);
                if (fy.isPresent()) {
                    return fy.get().getCode().replaceAll("[^a-zA-Z0-9-]", "");
                }
            } catch (Exception ignored) {
            }
        }
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(effectiveDate);
            int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
            return startYear + "-" + String.format("%02d", (startYear + 1) % 100);
        } catch (Exception ex) {
            return String.valueOf(effectiveDate.getYear());
        }
    }

    private static BigDecimal safeMoney(BigDecimal v) {
        return (v != null ? v : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}

