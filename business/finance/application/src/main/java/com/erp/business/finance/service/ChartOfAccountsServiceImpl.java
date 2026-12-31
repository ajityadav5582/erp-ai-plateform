package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.dto.AccountGroupResponse;
import com.erp.business.finance.dto.AccountResponse;
import com.erp.business.finance.dto.CreateAccountGroupRequest;
import com.erp.business.finance.dto.CreateAccountRequest;
import com.erp.business.finance.dto.UpdateAccountRequest;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class ChartOfAccountsServiceImpl implements ChartOfAccountsService {

    private final AccountGroupRepository groupRepository;
    private final AccountRepository accountRepository;
    private final CompanyFinanceConfigRepository configRepository;

    @Autowired(required = false)
    private CompanyRepository companyRepository;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    public void setCompanyRepository(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public List<AccountGroupResponse> getTree(Long tenantId, Long companyId) {
        List<AccountGroup> allGroups = groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId);
        if (allGroups.isEmpty() && companyId != null) {
            log.info("Chart of accounts empty for tenant {} company {}. Triggering Just-In-Time Nepal COA auto-seed...", tenantId, companyId);
            seedCoa(tenantId, companyId, null, "system");
            allGroups = groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId);
        }
        List<Account> allAccounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null) {
            allAccounts = allAccounts.stream()
                    .filter(a -> a.getBranchId() == null || selectedBranch.equals(a.getBranchId()))
                    .toList();
        }

        Map<Long, List<Account>> accountsByGroup = allAccounts.stream()
                .filter(a -> a.getAccountGroup() != null)
                .collect(Collectors.groupingBy(a -> a.getAccountGroup().getId()));

        Map<Long, List<AccountGroup>> subgroupsByParent = allGroups.stream()
                .filter(g -> g.getParent() != null)
                .collect(Collectors.groupingBy(g -> g.getParent().getId()));

        return allGroups.stream()
                .filter(g -> g.getParent() == null)
                .map(root -> toGroupResponse(root, subgroupsByParent, accountsByGroup))
                .toList();
    }

    private AccountGroupResponse toGroupResponse(AccountGroup group,
                                                 Map<Long, List<AccountGroup>> subgroupsMap,
                                                 Map<Long, List<Account>> accountsMap) {
        List<AccountGroup> childGroups = subgroupsMap.getOrDefault(group.getId(), List.of());
        List<AccountGroupResponse> subgroupResponses = childGroups.stream()
                .map(child -> toGroupResponse(child, subgroupsMap, accountsMap))
                .toList();

        List<Account> accounts = accountsMap.getOrDefault(group.getId(), List.of());
        List<AccountResponse> accountResponses = accounts.stream()
                .map(this::toAccountResponse)
                .toList();

        return new AccountGroupResponse(
                group.getId(),
                group.getCode(),
                group.getName(),
                group.getNameNepali(),
                group.getRootType(),
                group.getParent() != null ? group.getParent().getId() : null,
                group.getParent() != null ? group.getParent().getName() : null,
                group.getDisplayOrder(),
                group.getIsActive(),
                subgroupResponses,
                accountResponses
        );
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public List<AccountGroupResponse> getAllGroups(Long tenantId, Long companyId) {
        List<AccountGroup> groups = groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId);
        if (groups.isEmpty() && companyId != null) {
            log.info("Account groups empty for tenant {} company {}. Triggering Just-In-Time Nepal COA auto-seed...", tenantId, companyId);
            seedCoa(tenantId, companyId, null, "system");
            groups = groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId);
        }
        return groups.stream()
                .map(g -> new AccountGroupResponse(
                        g.getId(), g.getCode(), g.getName(), g.getNameNepali(),
                        g.getRootType(), g.getParent() != null ? g.getParent().getId() : null,
                        g.getParent() != null ? g.getParent().getName() : null,
                        g.getDisplayOrder(), g.getIsActive(), List.of(), List.of()
                ))
                .toList();
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public List<AccountResponse> getAllAccounts(Long tenantId, Long companyId) {
        List<Account> accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        if (accounts.isEmpty() && companyId != null) {
            log.info("Accounts empty for tenant {} company {}. Triggering Just-In-Time Nepal COA auto-seed...", tenantId, companyId);
            seedCoa(tenantId, companyId, null, "system");
            accounts = accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId);
        }

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null) {
            accounts = accounts.stream()
                    .filter(a -> a.getBranchId() == null || selectedBranch.equals(a.getBranchId()))
                    .toList();
        }

        return accounts.stream()
                .map(this::toAccountResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public AccountResponse getAccountById(Long tenantId, Long companyId, Long id) {
        Account account = accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + id + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && account.getBranchId() != null
                && !selectedBranch.equals(account.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Account " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && account.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(account.getBranchId());
        }

        return toAccountResponse(account);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public AccountResponse createAccount(Long tenantId, Long companyId, CreateAccountRequest request, String actor) {
        if (accountRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, request.code().trim().toUpperCase())) {
            throw new ValidationException("Account code '" + request.code() + "' already exists in this company");
        }

        Long groupId = request.resolveGroupId();
        if (groupId == null) {
            throw new ValidationException("Account group is required (खाता समूह अनिवार्य छ)");
        }
        AccountGroup group = groupRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Account group " + groupId + " not found"));

        if (request.branchId() != null) {
            if (branchScopeGuard != null) {
                branchScopeGuard.assertBranchAccess(request.branchId());
            }
            Long selectedBranch = BranchReadScope.resolveReadBranchId();
            if (selectedBranch != null && !selectedBranch.equals(request.branchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + request.branchId() + " does not match selected branch " + selectedBranch);
            }
        }

        Account account = Account.create(
                tenantId, companyId, request.branchId(), group,
                request.code(), request.name(), request.nameNepali(),
                request.classification(),
                request.isBankOrCash(), request.isReconciliation(),
                request.currency(), false
        );

        Account saved = accountRepository.save(account);
        return toAccountResponse(saved);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public AccountResponse updateAccount(Long tenantId, Long companyId, Long id, UpdateAccountRequest request, String actor) {
        Account account = accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + id + " not found"));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && account.getBranchId() != null
                && !selectedBranch.equals(account.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Account " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && account.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(account.getBranchId());
        }

        if (Boolean.TRUE.equals(account.getIsSystemAccount()) && Boolean.FALSE.equals(request.isActive())) {
            throw new ValidationException("Cannot deactivate system account " + account.getCode() + " - " + account.getName());
        }

        account.updateDetails(
                request.name(), request.nameNepali(), request.classification(),
                request.isBankOrCash(), request.isReconciliation(),
                request.isActive()
        );
        return toAccountResponse(accountRepository.save(account));
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public AccountGroupResponse createGroup(Long tenantId, Long companyId, CreateAccountGroupRequest request, String actor) {
        if (groupRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, request.code().trim().toUpperCase())) {
            throw new ValidationException("Account group code '" + request.code() + "' already exists");
        }

        AccountGroup parent = null;
        if (request.parentId() != null) {
            parent = groupRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.parentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent group " + request.parentId() + " not found"));
            if (parent.getRootType() != request.rootType()) {
                throw new ValidationException("Child group root type (" + request.rootType() + ") must match parent group root type (" + parent.getRootType() + ")");
            }
        }

        AccountGroup group = AccountGroup.create(
                tenantId, companyId, request.code(), request.name(),
                request.nameNepali(), request.rootType(), parent, request.displayOrder()
        );
        AccountGroup saved = groupRepository.save(group);
        return new AccountGroupResponse(
                saved.getId(), saved.getCode(), saved.getName(), saved.getNameNepali(),
                saved.getRootType(), parent != null ? parent.getId() : null,
                parent != null ? parent.getName() : null, saved.getDisplayOrder(),
                saved.getIsActive(), List.of(), List.of()
        );
    }

    @Override
    @Transactional
    public void seedStandardNepalCoa(Long tenantId, Long companyId, String actor) {
        seedCoa(tenantId, companyId, null, actor);
    }

    @Override
    @Transactional
    public void seedCoa(Long tenantId, Long companyId, CoaTemplateType templateType, String actor) {
        if (!groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId).isEmpty()) {
            log.info("Company {} already has Chart of Accounts. Skipping seed.", companyId);
            return;
        }

        CoaTemplateType resolvedType = templateType != null ? templateType : resolveTemplateForCompany(tenantId, companyId);
        log.info("Seeding {} Chart of Accounts for company {}", resolvedType, companyId);

        // 1. Root Groups (NAS Standard)
        AccountGroup assets = groupRepository.save(AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1));
        AccountGroup liabilities = groupRepository.save(AccountGroup.create(tenantId, companyId, "2000", "Liabilities", "दायित्व", AccountRootType.LIABILITY, null, 2));
        AccountGroup equity = groupRepository.save(AccountGroup.create(tenantId, companyId, "3000", "Equity", "पूँजी तथा शेयरधनी कोष", AccountRootType.EQUITY, null, 3));
        AccountGroup revenue = groupRepository.save(AccountGroup.create(tenantId, companyId, "4000", "Revenue", "बिक्री तथा आम्दानी", AccountRootType.REVENUE, null, 4));
        AccountGroup cogs = groupRepository.save(AccountGroup.create(tenantId, companyId, "5000", "Cost of Goods Sold", "बिक्री भएको वस्तुको लागत", AccountRootType.EXPENSE, null, 5));
        AccountGroup expenses = groupRepository.save(AccountGroup.create(tenantId, companyId, "6000", "Operating Expenses", "सञ्चालन खर्च", AccountRootType.EXPENSE, null, 6));

        // 2. Sub-Groups
        AccountGroup currentAssets = groupRepository.save(AccountGroup.create(tenantId, companyId, "1100", "Current Assets", "चालु सम्पत्ति", AccountRootType.ASSET, assets, 1));
        AccountGroup currentLiabilities = groupRepository.save(AccountGroup.create(tenantId, companyId, "2100", "Current Liabilities", "चालु दायित्व", AccountRootType.LIABILITY, liabilities, 1));
        AccountGroup dutiesAndTaxes = groupRepository.save(AccountGroup.create(tenantId, companyId, "2200", "Duties & Taxes", "कर तथा भ्याट", AccountRootType.LIABILITY, liabilities, 2));

        // 3. Core Liquid & Settlement Accounts (Common)
        Account cash = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1010", "Cash in Hand", "नगद मौज्दात", AccountClassification.CASH, true, false, "NPR", true));
        Account bank = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1020", "Bank Account (Primary)", "बैंक खाता", AccountClassification.BANK, true, true, "NPR", true));
        Account qrClearing = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1021", "Fonepay QR / Digital Wallet Clearing", "डिजिटल वालेट / क्युआर हिसाब", AccountClassification.DIGITAL_WALLET, true, true, "NPR", true));
        Account cardClearing = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1022", "Card Clearing / POS Terminal Settlement", "कार्ड भुक्तानी हिसाब", AccountClassification.CARD_CLEARING, true, true, "NPR", true));
        Account debtors = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1030", "Accounts Receivable (Debtors)", "उधारो असुली", AccountClassification.ACCOUNTS_RECEIVABLE, false, true, "NPR", true));
        Account pdcReceivable = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1025", "Cheques in Hand / PDC Receivable", "पछिको मितिको चेक (प्राप्त)", AccountClassification.OTHER_CURRENT_ASSET, false, true, "NPR", true));
        Account inventoryInTransit = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1045", "Inventory in Transit", "मार्गस्थ मौज्दात", AccountClassification.INVENTORY, false, false, "NPR", true));

        Account creditors = accountRepository.save(Account.create(tenantId, companyId, currentLiabilities, "2010", "Accounts Payable (Creditors)", "तिर्नुपर्ने हिसाब", AccountClassification.ACCOUNTS_PAYABLE, false, true, "NPR", true));
        Account pdcPayable = accountRepository.save(Account.create(tenantId, companyId, currentLiabilities, "2015", "PDC Payable / Post-Dated Cheques Issued", "पछिको मितिको चेक (भुक्तानी)", AccountClassification.OTHER_CURRENT_LIABILITY, false, true, "NPR", true));
        Account customerAdvance = accountRepository.save(Account.create(tenantId, companyId, currentLiabilities, "2020", "Customer Advance Deposits", "अग्रिम ग्राहक भुक्तानी", AccountClassification.CUSTOMER_ADVANCE, false, true, "NPR", true));

        // Mandatory e-TDS for both PAN and VAT entities under Nepal Income Tax Act 2058
        Account tdsPayable = accountRepository.save(Account.create(tenantId, companyId, dutiesAndTaxes, "2050", "TDS Payable", "कट्टी कर तिर्नुपर्ने", AccountClassification.TDS_PAYABLE, false, false, "NPR", true));

        // VAT Accounts (ONLY for VAT-registered templates)
        Account vatOutput = null;
        Account vatInput = null;
        if (resolvedType.isVatApplicable()) {
            vatOutput = accountRepository.save(Account.create(tenantId, companyId, dutiesAndTaxes, "2030", "VAT Output 13%", "बिक्री भ्याट", AccountClassification.OUTPUT_VAT, false, false, "NPR", true));
            vatInput = accountRepository.save(Account.create(tenantId, companyId, dutiesAndTaxes, "2040", "VAT Input 13%", "खरिद भ्याट", AccountClassification.INPUT_VAT, false, false, "NPR", true));
        }

        // Equity (Common)
        Account shareCapital = accountRepository.save(Account.create(tenantId, companyId, equity, "3010", "Share Capital", "शेयर पूँजी", AccountClassification.SHARE_CAPITAL, false, false, "NPR", true));
        Account retainedEarnings = accountRepository.save(Account.create(tenantId, companyId, equity, "3020", "Retained Earnings", "संचित नाफा / जगेडा कोष", AccountClassification.RETAINED_EARNINGS, false, false, "NPR", true));

        // Operating Expenses (Common)
        accountRepository.save(Account.create(tenantId, companyId, expenses, "6010", "Rent Expense", "भाडा खर्च", AccountClassification.OPERATING_EXPENSE, false, false, "NPR", false));
        accountRepository.save(Account.create(tenantId, companyId, expenses, "6020", "Salaries & Wages", "तलब तथा ज्याला", AccountClassification.PAYROLL_EXPENSE, false, false, "NPR", false));
        accountRepository.save(Account.create(tenantId, companyId, expenses, "6030", "Electricity & Utilities", "बिजुली तथा पानी खर्च", AccountClassification.OPERATING_EXPENSE, false, false, "NPR", false));

        // Industry-Specific Accounts & Config Mapping
        Account sales;
        Account cogsAccount;
        Account inventory = null;

        switch (resolvedType) {
            case NEPAL_PAN_RESTAURANT, NEPAL_VAT_RESTAURANT -> {
                inventory = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1040", "Kitchen Raw Materials Inventory", "भान्सा कच्चा पदार्थ मौज्दात", AccountClassification.INVENTORY, false, false, "NPR", true));
                sales = accountRepository.save(Account.create(tenantId, companyId, revenue, "4010", "Food & Beverage Sales Revenue", "खाना तथा परिकार बिक्री आम्दानी", AccountClassification.OPERATING_REVENUE, false, false, "NPR", true));
                cogsAccount = accountRepository.save(Account.create(tenantId, companyId, cogs, "5010", "Kitchen Raw Materials Consumed", "खाद्य सामग्री खपत लागत", AccountClassification.COST_OF_GOODS_SOLD, false, false, "NPR", true));
                accountRepository.save(Account.create(tenantId, companyId, cogs, "5020", "Food Wastage & Spoilage", "खेर गएको परिकार/सामग्री खर्च", AccountClassification.COST_OF_GOODS_SOLD, false, false, "NPR", true));
                accountRepository.save(Account.create(tenantId, companyId, expenses, "6040", "Food Aggregator Commission", "डेलिभरी कमिसन खर्च", AccountClassification.OPERATING_EXPENSE, false, false, "NPR", false));
            }
            case NEPAL_PAN_SERVICES, NEPAL_VAT_SERVICES -> {
                sales = accountRepository.save(Account.create(tenantId, companyId, revenue, "4010", "Professional & Service Revenue", "सेवा शुल्क आम्दानी", AccountClassification.OPERATING_REVENUE, false, false, "NPR", true));
                cogsAccount = accountRepository.save(Account.create(tenantId, companyId, cogs, "5010", "Direct Project & Subcontract Costs", "प्रत्यक्ष परियोजना खर्च", AccountClassification.COST_OF_GOODS_SOLD, false, false, "NPR", true));
                accountRepository.save(Account.create(tenantId, companyId, expenses, "6040", "Internet & Communications", "इन्टरनेट तथा संचार खर्च", AccountClassification.OPERATING_EXPENSE, false, false, "NPR", false));
            }
            default -> {
                inventory = accountRepository.save(Account.create(tenantId, companyId, currentAssets, "1040", "Inventory Asset", "मौज्दात सम्पत्ति", AccountClassification.INVENTORY, false, false, "NPR", true));
                sales = accountRepository.save(Account.create(tenantId, companyId, revenue, "4010", "Sales Revenue", "बिक्री आम्दानी", AccountClassification.OPERATING_REVENUE, false, false, "NPR", true));
                cogsAccount = accountRepository.save(Account.create(tenantId, companyId, cogs, "5010", "Cost of Goods Sold (COGS)", "बिक्री लागत", AccountClassification.COST_OF_GOODS_SOLD, false, false, "NPR", true));
                accountRepository.save(Account.create(tenantId, companyId, cogs, "5020", "Stock Shrinkage & Adjustments", "स्टक मिलान खर्च", AccountClassification.COST_OF_GOODS_SOLD, false, false, "NPR", true));
            }
        }

        // 4. Create or update CompanyFinanceConfig
        CompanyFinanceConfig config = configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> CompanyFinanceConfig.createDefault(tenantId, companyId));

        config.updateAccounts(cash, bank, debtors, creditors, sales, cogsAccount, inventory, vatOutput, vatInput, retainedEarnings, tdsPayable, qrClearing, cardClearing);
        config.setDefaultPdcReceivableAccount(pdcReceivable);
        config.setDefaultPdcPayableAccount(pdcPayable);
        configRepository.save(config);

        log.info("Successfully initialized Nepal {} Chart of Accounts and Finance Config for company {}", resolvedType, companyId);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public AccountResponse createBranchTillAccount(Long tenantId, Long companyId, Long branchId, String branchCode, String branchName, String actor) {
        if (branchId == null) {
            throw new ValidationException("Branch ID is required to create a branch cash/till account");
        }

        // Return existing branch cash account if already provisioned
        Optional<Account> existing = accountRepository
                .findFirstByTenantIdAndCompanyIdAndBranchIdAndIsBankOrCashTrueAndIsActiveTrue(tenantId, companyId, branchId);
        if (existing.isPresent()) {
            return toAccountResponse(existing.get());
        }

        // Find Current Assets or Assets group
        AccountGroup group = groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1100")
                .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1000"))
                .orElseThrow(() -> new ValidationException("Cannot create branch till account: Current Assets group (1100) not found"));

        String suffix = (branchCode != null && !branchCode.trim().isBlank())
                ? branchCode.trim().toUpperCase()
                : String.valueOf(branchId);
        String code = "1010-" + suffix;
        String name = "Cash in Till - " + (branchName != null && !branchName.trim().isBlank() ? branchName.trim() : "Branch " + suffix);
        String nepaliName = "नगद काउन्टर - " + (branchName != null && !branchName.trim().isBlank() ? branchName.trim() : "शाखा " + suffix);

        Account till = Account.create(
                tenantId, companyId, branchId, group, code, name, nepaliName,
                AccountClassification.CASH, true, false, "NPR", true
        );
        Account saved = accountRepository.save(till);
        log.info("Provisioned branch-specific cash till account {} ({}) for branch {}", code, name, branchId);
        return toAccountResponse(saved);
    }

    private CoaTemplateType resolveTemplateForCompany(Long tenantId, Long companyId) {
        if (companyRepository == null) {
            return CoaTemplateType.NEPAL_VAT_RETAIL;
        }
        Optional<Company> companyOpt = tenantId != null
                ? companyRepository.findByTenantIdAndId(tenantId, companyId)
                : Optional.empty();
        if (companyOpt.isEmpty()) {
            companyOpt = companyRepository.findById(companyId);
        }
        return companyOpt.map(company -> {
                    boolean isVat = company.isVatRegistered();
                    BusinessType bt = company.getBusinessType();
                    if (bt == BusinessType.RESTAURANT || bt == BusinessType.CAFE || bt == BusinessType.HOTEL || bt == BusinessType.SWEETS_RETAIL) {
                        return isVat ? CoaTemplateType.NEPAL_VAT_RESTAURANT : CoaTemplateType.NEPAL_PAN_RESTAURANT;
                    }
                    if (bt == BusinessType.SERVICES) {
                        return isVat ? CoaTemplateType.NEPAL_VAT_SERVICES : CoaTemplateType.NEPAL_PAN_SERVICES;
                    }
                    return isVat ? CoaTemplateType.NEPAL_VAT_RETAIL : CoaTemplateType.NEPAL_PAN_RETAIL;
                })
                .orElse(CoaTemplateType.NEPAL_VAT_RETAIL);
    }

    private AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountGroup() != null ? account.getAccountGroup().getId() : null,
                account.getAccountGroup() != null ? account.getAccountGroup().getName() : null,
                account.getBranchId(),
                account.getCode(),
                account.getName(),
                account.getNameNepali(),
                account.getRootType(),
                account.resolveClassification(),
                account.getIsBankOrCash(),
                account.getIsReconciliation(),
                account.getCurrency(),
                account.getIsSystemAccount(),
                account.getIsActive(),
                account.getOpeningBalance()
        );
    }
}

