package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.dto.CompanyFinanceConfigResponse;
import com.erp.business.finance.dto.UpdateFinanceConfigRequest;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.platform.common.exception.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompanyFinanceConfigServiceTest {

    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private ChartOfAccountsService coaService;

    @InjectMocks
    private CompanyFinanceConfigServiceImpl configService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    @Test
    @DisplayName("updateConfig throws ValidationException when account root type is mismatched")
    void updateConfig_mismatchedAccountType_throwsValidationException() {
        AccountGroup expGroup = AccountGroup.create(tenantId, companyId, "6000", "Operating Expenses", "खर्च", AccountRootType.EXPENSE, null, 1);
        Account expenseAcc = Account.create(tenantId, companyId, expGroup, "6010", "Office Rent", "घरभाडा", false, false, "NPR", false);
        ReflectionTestUtils.setField(expenseAcc, "id", 201L);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.of(CompanyFinanceConfig.createDefault(tenantId, companyId)));
        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 201L))
                .thenReturn(Optional.of(expenseAcc));

        // Attempt to assign an EXPENSE account as defaultCashAccount (which requires ASSET)
        UpdateFinanceConfigRequest req = new UpdateFinanceConfigRequest(
                201L, null, null, null, null, null, null, null, null, null,
                true, true, true, true, true, true
        );

        ValidationException ex = assertThrows(ValidationException.class, () ->
                configService.updateConfig(tenantId, companyId, req, "admin"));
        assertTrue(ex.getMessage().contains("must be of type ASSET"));
    }

    @Test
    @DisplayName("updateConfig updates accounts and auto-posting flags successfully")
    void updateConfig_validAccounts_updatesSuccessfully() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash in Hand", "नगद", true, false, "NPR", true);
        ReflectionTestUtils.setField(cash, "id", 101L);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.of(CompanyFinanceConfig.createDefault(tenantId, companyId)));
        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 101L))
                .thenReturn(Optional.of(cash));
        when(configRepository.save(any(CompanyFinanceConfig.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        UpdateFinanceConfigRequest req = new UpdateFinanceConfigRequest(
                101L, null, null, null, null, null, null, null, null, null,
                true, true, true, true, true, false
        );

        CompanyFinanceConfigResponse resp = configService.updateConfig(tenantId, companyId, req, "admin");
        assertNotNull(resp);
        assertEquals(101L, resp.defaultCashAccountId());
        assertEquals(Boolean.FALSE, resp.autoPostPurchaseInvoices());
    }

    @Test
    @DisplayName("updateConfig updates QR and Card clearing accounts successfully")
    void updateConfig_withQrAndCardAccounts_updatesSuccessfully() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account qr = Account.create(tenantId, companyId, assetGroup, "1021", "Fonepay QR Clearing", "क्युआर", true, true, "NPR", true);
        Account card = Account.create(tenantId, companyId, assetGroup, "1022", "Card Clearing", "कार्ड", true, true, "NPR", true);
        ReflectionTestUtils.setField(qr, "id", 121L);
        ReflectionTestUtils.setField(card, "id", 122L);

        when(configRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(Optional.of(CompanyFinanceConfig.createDefault(tenantId, companyId)));
        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 121L))
                .thenReturn(Optional.of(qr));
        when(accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 122L))
                .thenReturn(Optional.of(card));
        when(configRepository.save(any(CompanyFinanceConfig.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        UpdateFinanceConfigRequest req = new UpdateFinanceConfigRequest(
                null, null, null, null, null, null, null, null, null, null, null,
                121L, 122L,
                true, true, true, true, true, true
        );

        CompanyFinanceConfigResponse resp = configService.updateConfig(tenantId, companyId, req, "admin");
        assertNotNull(resp);
        assertEquals(121L, resp.defaultQrAccountId());
        assertEquals(122L, resp.defaultCardAccountId());
    }
}

