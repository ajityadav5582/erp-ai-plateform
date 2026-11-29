package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.dto.AccountGroupResponse;
import com.erp.business.finance.dto.AccountResponse;
import com.erp.business.finance.dto.CreateAccountRequest;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChartOfAccountsServiceTest {

    @Mock
    private AccountGroupRepository groupRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private CompanyRepository companyRepository;

    @InjectMocks
    private ChartOfAccountsServiceImpl coaService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    @Test
    @DisplayName("seedStandardNepalCoa creates all root groups and default Nepal accounts when empty")
    void seedStandardNepalCoa_whenEmpty_seedsAccounts() {
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of());

        when(groupRepository.save(any(AccountGroup.class)))
                .thenAnswer(inv -> {
                    AccountGroup g = inv.getArgument(0);
                    return g;
                });

        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.empty());

        coaService.seedStandardNepalCoa(tenantId, companyId, "test-user");

        verify(groupRepository, atLeastOnce()).save(any(AccountGroup.class));
        verify(accountRepository, atLeastOnce()).save(any(Account.class));
        verify(configRepository).save(any());
    }

    @Test
    @DisplayName("createAccount throws ValidationException when account code already exists")
    void createAccount_duplicateCode_throwsException() {
        when(accountRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1010"))
                .thenReturn(true);

        CreateAccountRequest request = new CreateAccountRequest(
                1L, "1010", "Duplicate Cash", "नगद", true, false, "NPR"
        );

        assertThrows(ValidationException.class, () ->
                coaService.createAccount(tenantId, companyId, request, "test-user"));
    }

    @Test
    @DisplayName("createAccount with groupId fallback resolves group correctly")
    void createAccount_withGroupIdFallback_resolvesGroup() {
        AccountGroup group = AccountGroup.create(tenantId, companyId, "1100", "Current Assets", "चालु सम्पत्ति", AccountRootType.ASSET, null, 1);
        when(accountRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1050"))
                .thenReturn(false);
        when(groupRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 5L))
                .thenReturn(Optional.of(group));
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CreateAccountRequest request = new CreateAccountRequest(
                null, 5L, "1050", "Petty Cash", "खुद्रा नगद", true, false, "NPR"
        );

        AccountResponse response = coaService.createAccount(tenantId, companyId, request, "test-user");
        assertNotNull(response);
        assertEquals("1050", response.code());
        assertEquals("Petty Cash", response.name());
    }

    @Test
    @DisplayName("createAccount with no group throws ValidationException")
    void createAccount_withoutGroup_throwsValidationException() {
        when(accountRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1060"))
                .thenReturn(false);

        CreateAccountRequest request = new CreateAccountRequest(
                null, null, "1060", "No Group Account", null, false, false, "NPR"
        );

        assertThrows(ValidationException.class, () ->
                coaService.createAccount(tenantId, companyId, request, "test-user"));
    }

    @Test
    @DisplayName("seedCoa with NEPAL_PAN_RESTAURANT seeds kitchen heads, food revenue, and NO VAT accounts")
    void seedCoa_withPanRestaurant_seedsZeroVatAccountsAndKitchenHeads() {
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of());
        when(groupRepository.save(any(AccountGroup.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.empty());

        coaService.seedCoa(tenantId, companyId, CoaTemplateType.NEPAL_PAN_RESTAURANT, "test-user");

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository, atLeastOnce()).save(accountCaptor.capture());

        List<Account> savedAccounts = accountCaptor.getAllValues();
        List<String> codes = savedAccounts.stream().map(Account::getCode).toList();

        // Must NOT contain VAT Output (2030) or VAT Input (2040)
        assertFalse(codes.contains("2030"), "PAN Restaurant COA must not contain VAT Output");
        assertFalse(codes.contains("2040"), "PAN Restaurant COA must not contain VAT Input");

        // Must contain Kitchen Raw Materials (1040), Food & Beverage Sales (4010), COGS (5010), and TDS (2050)
        assertTrue(codes.contains("1040"), "Must contain Kitchen Inventory 1040");
        assertTrue(codes.contains("4010"), "Must contain Food Sales 4010");
        assertTrue(codes.contains("5010"), "Must contain Kitchen Raw Materials Consumed 5010");
        assertTrue(codes.contains("2050"), "Must contain TDS Payable 2050");

        ArgumentCaptor<CompanyFinanceConfig> configCaptor = ArgumentCaptor.forClass(CompanyFinanceConfig.class);
        verify(configRepository).save(configCaptor.capture());

        CompanyFinanceConfig savedConfig = configCaptor.getValue();
        assertNull(savedConfig.getDefaultVatOutputAccount(), "VAT Output in config must be null for PAN company");
        assertNull(savedConfig.getDefaultVatInputAccount(), "VAT Input in config must be null for PAN company");
        assertNotNull(savedConfig.getDefaultSalesAccount());
        assertEquals("4010", savedConfig.getDefaultSalesAccount().getCode());
        assertNotNull(savedConfig.getDefaultInventoryAccount());
        assertEquals("1040", savedConfig.getDefaultInventoryAccount().getCode());
    }

    @Test
    @DisplayName("seedCoa with NEPAL_VAT_RESTAURANT seeds both 2030 VAT Output and 2040 VAT Input")
    void seedCoa_withVatRestaurant_seedsVatAccounts() {
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of());
        when(groupRepository.save(any(AccountGroup.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.empty());

        coaService.seedCoa(tenantId, companyId, CoaTemplateType.NEPAL_VAT_RESTAURANT, "test-user");

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository, atLeastOnce()).save(accountCaptor.capture());

        List<String> codes = accountCaptor.getAllValues().stream().map(Account::getCode).toList();
        assertTrue(codes.contains("2030"), "VAT Restaurant COA must contain VAT Output 2030");
        assertTrue(codes.contains("2040"), "VAT Restaurant COA must contain VAT Input 2040");

        ArgumentCaptor<CompanyFinanceConfig> configCaptor = ArgumentCaptor.forClass(CompanyFinanceConfig.class);
        verify(configRepository).save(configCaptor.capture());

        CompanyFinanceConfig savedConfig = configCaptor.getValue();
        assertNotNull(savedConfig.getDefaultVatOutputAccount());
        assertEquals("2030", savedConfig.getDefaultVatOutputAccount().getCode());
        assertNotNull(savedConfig.getDefaultVatInputAccount());
        assertEquals("2040", savedConfig.getDefaultVatInputAccount().getCode());
    }

    @Test
    @DisplayName("seedCoa with NEPAL_PAN_SERVICES seeds no physical inventory asset account")
    void seedCoa_withPanServices_seedsNoInventoryAccount() {
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of());
        when(groupRepository.save(any(AccountGroup.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.empty());

        coaService.seedCoa(tenantId, companyId, CoaTemplateType.NEPAL_PAN_SERVICES, "test-user");

        ArgumentCaptor<CompanyFinanceConfig> configCaptor = ArgumentCaptor.forClass(CompanyFinanceConfig.class);
        verify(configRepository).save(configCaptor.capture());

        CompanyFinanceConfig savedConfig = configCaptor.getValue();
        assertNull(savedConfig.getDefaultInventoryAccount(), "Services company should have null defaultInventoryAccount");
    }

    @Test
    @DisplayName("seedCoa seeds QR and Card clearing accounts and maps them in CompanyFinanceConfig")
    void seedCoa_seedsQrAndCardClearingAccounts() {
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of());
        when(groupRepository.save(any(AccountGroup.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.empty());

        coaService.seedCoa(tenantId, companyId, CoaTemplateType.NEPAL_VAT_RESTAURANT, "test-user");

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository, atLeastOnce()).save(accountCaptor.capture());

        List<String> codes = accountCaptor.getAllValues().stream().map(Account::getCode).toList();
        assertTrue(codes.contains("1021"), "Must seed 1021 Fonepay QR Clearing");
        assertTrue(codes.contains("1022"), "Must seed 1022 Card Clearing");

        ArgumentCaptor<CompanyFinanceConfig> configCaptor = ArgumentCaptor.forClass(CompanyFinanceConfig.class);
        verify(configRepository).save(configCaptor.capture());

        CompanyFinanceConfig savedConfig = configCaptor.getValue();
        assertNotNull(savedConfig.getDefaultQrAccount(), "Config must map default QR account");
        assertEquals("1021", savedConfig.getDefaultQrAccount().getCode());
        assertNotNull(savedConfig.getDefaultCardAccount(), "Config must map default Card account");
        assertEquals("1022", savedConfig.getDefaultCardAccount().getCode());
    }

    @Test
    @DisplayName("createBranchTillAccount creates branch-specific till account with branchId")
    void createBranchTillAccount_createsBranchTill() {
        Long branchId = 5L;
        AccountGroup liquidGroup = AccountGroup.create(tenantId, companyId, "1100", "Current Assets", "चालु सम्पत्ति", AccountRootType.ASSET, null, 1);

        when(accountRepository.findFirstByTenantIdAndCompanyIdAndBranchIdAndIsBankOrCashTrueAndIsActiveTrue(tenantId, companyId, branchId))
                .thenReturn(Optional.empty());
        when(groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1100"))
                .thenReturn(Optional.of(liquidGroup));
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AccountResponse resp = coaService.createBranchTillAccount(tenantId, companyId, branchId, "POK", "Pokhara Branch", "admin");

        assertNotNull(resp);
        assertEquals("1010-POK", resp.code());
        assertEquals(branchId, resp.branchId());
        assertTrue(resp.name().contains("Pokhara Branch"));
        assertTrue(resp.isBankOrCash());
    }

    @Test
    @DisplayName("seedCoa assigns explicit AccountClassification to all seeded accounts")
    void seedCoa_assignsExplicitClassifications() {
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of());
        when(groupRepository.save(any(AccountGroup.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.empty());

        coaService.seedCoa(tenantId, companyId, CoaTemplateType.NEPAL_VAT_RESTAURANT, "test-user");

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository, atLeastOnce()).save(accountCaptor.capture());

        List<Account> accounts = accountCaptor.getAllValues();
        assertFalse(accounts.isEmpty());
        for (Account a : accounts) {
            assertNotNull(a.getClassification(), "Every seeded account must have an explicit classification: " + a.getCode());
        }

        Account cash = accounts.stream().filter(a -> "1010".equals(a.getCode())).findFirst().orElseThrow();
        assertEquals(AccountClassification.CASH, cash.getClassification());

        Account vatOutput = accounts.stream().filter(a -> "2030".equals(a.getCode())).findFirst().orElseThrow();
        assertEquals(AccountClassification.OUTPUT_VAT, vatOutput.getClassification());

        Account foodSales = accounts.stream().filter(a -> "4010".equals(a.getCode())).findFirst().orElseThrow();
        assertEquals(AccountClassification.OPERATING_REVENUE, foodSales.getClassification());

        Account cogs = accounts.stream().filter(a -> "5010".equals(a.getCode())).findFirst().orElseThrow();
        assertEquals(AccountClassification.COST_OF_GOODS_SOLD, cogs.getClassification());
        assertTrue(cogs.getClassification().isCogs());
    }

    @Test
    @DisplayName("getTree auto-seeds standard Nepal COA when groups are empty")
    void getTree_whenEmpty_autoSeedsNepalCoa() {
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of()) // initial check in getTree
                .thenReturn(List.of()) // empty check in seedCoa
                .thenReturn(List.of(AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1))); // after seed in getTree
        when(groupRepository.save(any(AccountGroup.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.empty());
        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId)).thenReturn(List.of());

        List<AccountGroupResponse> tree = coaService.getTree(tenantId, companyId);

        assertNotNull(tree);
        verify(groupRepository, atLeastOnce()).save(any(AccountGroup.class));
        verify(accountRepository, atLeastOnce()).save(any(Account.class));
    }

    @Test
    @DisplayName("getAllAccounts auto-seeds standard Nepal COA when accounts are empty")
    void getAllAccounts_whenEmpty_autoSeedsNepalCoa() {
        when(accountRepository.findByTenantIdAndCompanyIdOrderByCodeAsc(tenantId, companyId))
                .thenReturn(List.of())
                .thenReturn(List.of(Account.create(tenantId, companyId, null, "1010", "Cash", "नगद", AccountClassification.CASH, true, false, "NPR", true)));
        when(groupRepository.findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(tenantId, companyId))
                .thenReturn(List.of());
        when(groupRepository.save(any(AccountGroup.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(Optional.empty());

        List<AccountResponse> accounts = coaService.getAllAccounts(tenantId, companyId);

        assertNotNull(accounts);
        assertFalse(accounts.isEmpty());
        verify(accountRepository, atLeastOnce()).save(any(Account.class));
    }
}

