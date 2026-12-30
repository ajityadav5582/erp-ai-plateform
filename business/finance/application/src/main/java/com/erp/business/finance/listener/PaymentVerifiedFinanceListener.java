package com.erp.business.finance.listener;

import com.erp.business.finance.domain.*;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.security.authorization.CompanyModuleResolver;
import com.erp.platform.shared.numbering.DocumentNumberService;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentSourceType;
import com.erp.platform.shared.payment.PaymentVerifiedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Posts balanced GL settlement entries for verified digital/bank payments
 * ({@code SALES_INVOICE}, {@code CUSTOMER_RECEIPT}).
 * <p>{@code ADMIN_SMOKE_TEST} events never touch the GL, and {@code POS_ORDER} /
 * {@code RESTAURANT_TABLE} events are skipped because POS checkout owns the full receipt
 * voucher via {@code PosSaleCompletedEvent} in {@link FinanceEventListener}.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class PaymentVerifiedFinanceListener {

    private static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");

    private final CompanyFinanceConfigRepository configRepository;
    private final JournalVoucherRepository voucherRepository;
    private final AccountRepository accountRepository;
    private final ChartOfAccountsService coaService;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final DocumentNumberService documentNumberService;
    private final ObjectProvider<CompanyModuleResolver> moduleResolverProvider;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPaymentVerified(PaymentVerifiedEvent event) {
        if (event == null || event.sourceType() == PaymentSourceType.ADMIN_SMOKE_TEST) {
            return;
        }
        // POS checkout posts its own full JournalVoucher (debiting QR/Bank/Split clearing account
        // and crediting Sales/VAT) via PosSaleCompletedEvent -> FinanceEventListener.onPosSaleCompleted.
        // Posting here as well would double-debit the clearing account and leave AR credited.
        if (event.sourceType() == PaymentSourceType.POS_ORDER
                || event.sourceType() == PaymentSourceType.RESTAURANT_TABLE) {
            log.debug("Skipping gateway GL settlement for {} ({}): POS checkout owns the JournalVoucher",
                    event.internalRef(), event.sourceType());
            return;
        }
        if (event.amount() == null || event.amount().signum() <= 0) {
            return;
        }
        CompanyModuleResolver resolver = moduleResolverProvider != null ? moduleResolverProvider.getIfAvailable() : null;
        if (resolver != null && !resolver.isModuleEnabled(event.tenantId(), event.companyId(), "FINANCE")) {
            return;
        }
        if (branchScopeGuard != null && event.branchId() != null) {
            branchScopeGuard.verifyBranchOwnership(event.tenantId(), event.companyId(), event.branchId());
        }
        if (voucherRepository.existsByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                event.tenantId(), event.companyId(), "PAYMENT_GATEWAY", event.internalRef(),
                JournalVoucherStatus.CANCELLED)) {
            return;
        }

        CompanyFinanceConfig config = configRepository.findByTenantIdAndCompanyId(event.tenantId(), event.companyId())
                .orElseGet(() -> {
                    coaService.seedCoa(event.tenantId(), event.companyId(), null, "system");
                    return configRepository.findByTenantIdAndCompanyId(event.tenantId(), event.companyId())
                            .orElse(null);
                });
        if (config == null) {
            return;
        }

        LocalDate txDate = event.verifiedAt() != null
                ? event.verifiedAt().atZone(NEPAL_ZONE).toLocalDate()
                : LocalDate.now(NEPAL_ZONE);

        CompanyFiscalYear fy = resolveFiscalYear(event.tenantId(), event.companyId(), txDate);
        if (fy != null && fy.isLocked()) {
            log.warn("Skipping gateway GL settlement for {}: fiscal year is locked", event.internalRef());
            return;
        }

        Account clearingAccount = resolveClearingAccount(event, config);
        Account creditAccount = resolveCreditAccount(event, config);
        if (clearingAccount == null || creditAccount == null) {
            log.warn("Cannot post gateway GL settlement {}: clearing or offset account unavailable", event.internalRef());
            return;
        }

        String periodKey = fy != null && fy.getCode() != null
                ? fy.getCode().replaceAll("[^a-zA-Z0-9-]", "")
                : "FY" + txDate.getYear();
        String voucherNumber = documentNumberService.nextNumber(
                event.tenantId(), event.companyId(), "JOURNAL_VOUCHER", periodKey, "PG-" + periodKey + "-");

        JournalVoucher voucher = JournalVoucher.createDraft(
                event.tenantId(),
                event.companyId(),
                voucherNumber,
                JournalVoucherType.RECEIPT,
                txDate,
                fy != null ? fy.getId() : null,
                event.branchId(),
                "Gateway Payment Settled (" + event.provider() + "): " + event.internalRef(),
                "PAYMENT_GATEWAY",
                event.internalRef()
        );

        String ref = event.providerRef() != null ? event.providerRef() : event.internalRef();
        voucher.addLine(JournalVoucherLine.ofDebit(
                1, clearingAccount, event.amount(),
                SubledgerType.NONE, null, null,
                "Cleared via " + event.provider() + " (" + event.sourceType() + ")", ref));
        voucher.addLine(JournalVoucherLine.ofCredit(
                2, creditAccount, event.amount(),
                SubledgerType.NONE, null, null,
                "Settlement offset for " + event.sourceType() + " (" + event.internalRef() + ")", ref));

        voucher.post("payment-hub");
        voucherRepository.save(voucher);
    }

    private Account resolveClearingAccount(PaymentVerifiedEvent event, CompanyFinanceConfig config) {
        if (event.clearingAccountId() != null) {
            Account byId = accountRepository
                    .findByTenantIdAndCompanyIdAndId(event.tenantId(), event.companyId(), event.clearingAccountId())
                    .orElse(null);
            if (byId != null) {
                return byId;
            }
        }
        if (event.provider() == PaymentProviderType.BANK_TRANSFER) {
            return config.getDefaultBankAccount();
        }
        return config.getDefaultQrAccount() != null ? config.getDefaultQrAccount() : config.getDefaultBankAccount();
    }

    private static Account resolveCreditAccount(PaymentVerifiedEvent event, CompanyFinanceConfig config) {
        return config.getDefaultReceivableAccount() != null
                ? config.getDefaultReceivableAccount()
                : config.getDefaultCustomerAdvanceAccount();
    }

    private CompanyFiscalYear resolveFiscalYear(Long tenantId, Long companyId, LocalDate date) {
        if (fiscalYearRepository == null) {
            return null;
        }
        List<CompanyFiscalYear> years = fiscalYearRepository
                .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
        for (CompanyFiscalYear fy : years) {
            if (fy.isDateWithinFiscalPeriod(date)) {
                return fy;
            }
        }
        return years.isEmpty() ? null : years.get(0);
    }
}
