package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.dto.CompanyFinanceConfigResponse;
import com.erp.business.finance.dto.UpdateFinanceConfigRequest;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class CompanyFinanceConfigServiceImpl implements CompanyFinanceConfigService {

    private final CompanyFinanceConfigRepository configRepository;
    private final AccountRepository accountRepository;
    private final ChartOfAccountsService coaService;

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public CompanyFinanceConfigResponse getConfig(Long tenantId, Long companyId) {
        CompanyFinanceConfig config = configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> {
                    // Seed standard COA and default config if not present
                    coaService.seedStandardNepalCoa(tenantId, companyId, "system");
                    return configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                            .orElseGet(() -> configRepository.save(CompanyFinanceConfig.createDefault(tenantId, companyId)));
                });
        return toResponse(config);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public CompanyFinanceConfigResponse updateConfig(Long tenantId, Long companyId, UpdateFinanceConfigRequest request, String actor) {
        CompanyFinanceConfig config = configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> CompanyFinanceConfig.createDefault(tenantId, companyId));

        Account cash = loadAccount(tenantId, companyId, request.defaultCashAccountId());
        Account bank = loadAccount(tenantId, companyId, request.defaultBankAccountId());
        Account ar = loadAccount(tenantId, companyId, request.defaultReceivableAccountId());
        Account ap = loadAccount(tenantId, companyId, request.defaultPayableAccountId());
        Account sales = loadAccount(tenantId, companyId, request.defaultSalesAccountId());
        Account cogs = loadAccount(tenantId, companyId, request.defaultCogsAccountId());
        Account inventory = loadAccount(tenantId, companyId, request.defaultInventoryAccountId());
        Account vatOutput = loadAccount(tenantId, companyId, request.defaultVatOutputAccountId());
        Account vatInput = loadAccount(tenantId, companyId, request.defaultVatInputAccountId());
        Account retainedEarnings = loadAccount(tenantId, companyId, request.defaultRetainedEarningsAccountId());
        Account tdsPayable = loadAccount(tenantId, companyId, request.defaultTdsPayableAccountId());
        Account qrAccount = loadAccount(tenantId, companyId, request.defaultQrAccountId());
        Account cardAccount = loadAccount(tenantId, companyId, request.defaultCardAccountId());
        Account customerAdvance = loadAccount(tenantId, companyId, request.defaultCustomerAdvanceAccountId());
        Account pdcReceivable = loadAccount(tenantId, companyId, request.defaultPdcReceivableAccountId());
        Account pdcPayable = loadAccount(tenantId, companyId, request.defaultPdcPayableAccountId());

        // Validate account root types for proper double-entry accounting
        validateAccountType(cash, AccountRootType.ASSET, "Cash Account (नगद खाता)");
        validateAccountType(bank, AccountRootType.ASSET, "Bank Account (बैंक खाता)");
        validateAccountType(ar, AccountRootType.ASSET, "Receivable Account / Debtors (उधारो असुली खाता)");
        validateAccountType(ap, AccountRootType.LIABILITY, "Payable Account / Creditors (साहु/दायित्व खाता)");
        validateAccountType(sales, AccountRootType.REVENUE, "Sales Account (बिक्री/आम्दानी खाता)");
        validateAccountType(cogs, AccountRootType.EXPENSE, "COGS Account (बिक्री भएको वस्तुको लागत खाता)");
        validateAccountType(inventory, AccountRootType.ASSET, "Inventory Asset Account (मौज्दात सम्पत्ति खाता)");
        validateAccountType(vatOutput, AccountRootType.LIABILITY, "VAT Output Account (बिक्री भ्याट दायित्व खाता)");
        validateAccountType(vatInput, AccountRootType.ASSET, "VAT Input Account (खरिद भ्याट सम्पत्ति खाता)");
        validateAccountType(retainedEarnings, AccountRootType.EQUITY, "Retained Earnings Account (पूँजी कोष खाता)");
        validateAccountType(tdsPayable, AccountRootType.LIABILITY, "TDS Payable Account (कर कट्टी दायित्व खाता)");
        validateAccountType(qrAccount, AccountRootType.ASSET, "QR / Fonepay Clearing Account (क्युआर हिसाब)");
        validateAccountType(cardAccount, AccountRootType.ASSET, "Card Clearing Account (कार्ड हिसाब)");
        validateAccountType(customerAdvance, AccountRootType.LIABILITY, "Customer Advance Account");
        validateAccountType(pdcReceivable, AccountRootType.ASSET, "PDC Receivable Account");
        validateAccountType(pdcPayable, AccountRootType.LIABILITY, "PDC Payable Account");

        if (cash != null && !Boolean.TRUE.equals(cash.getIsBankOrCash())) {
            throw new ValidationException(String.format("Default Cash Account '%s' (%s) must be marked as Bank/Cash (नगद/बैंक खाता चिन्हित हुनुपर्छ)", cash.getName(), cash.getCode()));
        }
        if (bank != null && !Boolean.TRUE.equals(bank.getIsBankOrCash())) {
            throw new ValidationException(String.format("Default Bank Account '%s' (%s) must be marked as Bank/Cash (नगद/बैंक खाता चिन्हित हुनुपर्छ)", bank.getName(), bank.getCode()));
        }
        if (qrAccount != null && !Boolean.TRUE.equals(qrAccount.getIsBankOrCash())) {
            throw new ValidationException(String.format("Default QR Account '%s' (%s) must be marked as Bank/Cash (नगद/बैंक खाता चिन्हित हुनुपर्छ)", qrAccount.getName(), qrAccount.getCode()));
        }
        if (cardAccount != null && !Boolean.TRUE.equals(cardAccount.getIsBankOrCash())) {
            throw new ValidationException(String.format("Default Card Account '%s' (%s) must be marked as Bank/Cash (नगद/बैंक खाता चिन्हित हुनुपर्छ)", cardAccount.getName(), cardAccount.getCode()));
        }

        config.updateAccounts(cash, bank, ar, ap, sales, cogs, inventory, vatOutput, vatInput, retainedEarnings, tdsPayable, qrAccount, cardAccount);
        if (customerAdvance != null) config.setDefaultCustomerAdvanceAccount(customerAdvance);
        if (pdcReceivable != null) config.setDefaultPdcReceivableAccount(pdcReceivable);
        if (pdcPayable != null) config.setDefaultPdcPayableAccount(pdcPayable);

        if (request.autoPostSalesInvoices() != null) config.setAutoPostSalesInvoices(request.autoPostSalesInvoices());
        if (request.autoPostCustomerReceipts() != null) config.setAutoPostCustomerReceipts(request.autoPostCustomerReceipts());
        if (request.autoPostSupplierPayments() != null) config.setAutoPostSupplierPayments(request.autoPostSupplierPayments());
        if (request.autoPostPosSales() != null) config.setAutoPostPosSales(request.autoPostPosSales());
        if (request.autoPostStockAdjustments() != null) config.setAutoPostStockAdjustments(request.autoPostStockAdjustments());
        if (request.autoPostPurchaseInvoices() != null) config.setAutoPostPurchaseInvoices(request.autoPostPurchaseInvoices());

        return toResponse(configRepository.save(config));
    }

    private void validateAccountType(Account account, AccountRootType expectedType, String roleLabel) {
        if (account == null) return;
        if (account.getRootType() != expectedType) {
            throw new ValidationException(String.format(
                    "Default %s '%s' (%s) must be of type %s (%s). Found: %s (%s) / डिफल्ट %s को प्रकार %s हुनुपर्छ।",
                    roleLabel, account.getName(), account.getCode(),
                    expectedType.name(), getRootTypeNepali(expectedType),
                    account.getRootType().name(), getRootTypeNepali(account.getRootType()),
                    roleLabel, getRootTypeNepali(expectedType)));
        }
    }

    private String getRootTypeNepali(AccountRootType type) {
        if (type == null) return "";
        return switch (type) {
            case ASSET -> "सम्पत्ति (Asset)";
            case LIABILITY -> "दायित्व (Liability)";
            case EQUITY -> "पूँजी (Equity)";
            case REVENUE -> "आम्दानी (Revenue)";
            case EXPENSE -> "खर्च (Expense)";
        };
    }

    private Account loadAccount(Long tenantId, Long companyId, Long accountId) {
        if (accountId == null) return null;
        return accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + accountId + " not found"));
    }

    private CompanyFinanceConfigResponse toResponse(CompanyFinanceConfig c) {
        return new CompanyFinanceConfigResponse(
                c.getId(),
                c.getDefaultCashAccount() != null ? c.getDefaultCashAccount().getId() : null,
                c.getDefaultCashAccount() != null ? c.getDefaultCashAccount().getName() : null,
                c.getDefaultBankAccount() != null ? c.getDefaultBankAccount().getId() : null,
                c.getDefaultBankAccount() != null ? c.getDefaultBankAccount().getName() : null,
                c.getDefaultReceivableAccount() != null ? c.getDefaultReceivableAccount().getId() : null,
                c.getDefaultReceivableAccount() != null ? c.getDefaultReceivableAccount().getName() : null,
                c.getDefaultPayableAccount() != null ? c.getDefaultPayableAccount().getId() : null,
                c.getDefaultPayableAccount() != null ? c.getDefaultPayableAccount().getName() : null,
                c.getDefaultSalesAccount() != null ? c.getDefaultSalesAccount().getId() : null,
                c.getDefaultSalesAccount() != null ? c.getDefaultSalesAccount().getName() : null,
                c.getDefaultCogsAccount() != null ? c.getDefaultCogsAccount().getId() : null,
                c.getDefaultCogsAccount() != null ? c.getDefaultCogsAccount().getName() : null,
                c.getDefaultInventoryAccount() != null ? c.getDefaultInventoryAccount().getId() : null,
                c.getDefaultInventoryAccount() != null ? c.getDefaultInventoryAccount().getName() : null,
                c.getDefaultVatOutputAccount() != null ? c.getDefaultVatOutputAccount().getId() : null,
                c.getDefaultVatOutputAccount() != null ? c.getDefaultVatOutputAccount().getName() : null,
                c.getDefaultVatInputAccount() != null ? c.getDefaultVatInputAccount().getId() : null,
                c.getDefaultVatInputAccount() != null ? c.getDefaultVatInputAccount().getName() : null,
                c.getDefaultRetainedEarningsAccount() != null ? c.getDefaultRetainedEarningsAccount().getId() : null,
                c.getDefaultRetainedEarningsAccount() != null ? c.getDefaultRetainedEarningsAccount().getName() : null,
                c.getDefaultTdsPayableAccount() != null ? c.getDefaultTdsPayableAccount().getId() : null,
                c.getDefaultTdsPayableAccount() != null ? c.getDefaultTdsPayableAccount().getName() : null,
                c.getDefaultQrAccount() != null ? c.getDefaultQrAccount().getId() : null,
                c.getDefaultQrAccount() != null ? c.getDefaultQrAccount().getName() : null,
                c.getDefaultCardAccount() != null ? c.getDefaultCardAccount().getId() : null,
                c.getDefaultCardAccount() != null ? c.getDefaultCardAccount().getName() : null,
                c.getDefaultCustomerAdvanceAccount() != null ? c.getDefaultCustomerAdvanceAccount().getId() : null,
                c.getDefaultCustomerAdvanceAccount() != null ? c.getDefaultCustomerAdvanceAccount().getName() : null,
                c.getDefaultPdcReceivableAccount() != null ? c.getDefaultPdcReceivableAccount().getId() : null,
                c.getDefaultPdcReceivableAccount() != null ? c.getDefaultPdcReceivableAccount().getName() : null,
                c.getDefaultPdcPayableAccount() != null ? c.getDefaultPdcPayableAccount().getId() : null,
                c.getDefaultPdcPayableAccount() != null ? c.getDefaultPdcPayableAccount().getName() : null,
                c.getAutoPostSalesInvoices(),
                c.getAutoPostCustomerReceipts(),
                c.getAutoPostSupplierPayments(),
                c.getAutoPostPosSales(),
                c.getAutoPostStockAdjustments(),
                c.getAutoPostPurchaseInvoices()
        );
    }
}

