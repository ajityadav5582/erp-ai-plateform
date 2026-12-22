package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.dto.CreateJournalVoucherRequest;
import com.erp.business.finance.dto.JournalVoucherLineRequest;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinanceBranchIsolationTest {

    @Mock private JournalVoucherRepository voucherRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private AccountGroupRepository groupRepository;
    @Mock private JournalVoucherLineRepository voucherLineRepository;
    @Mock private DocumentNumberService documentNumberService;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;

    private BranchScopeGuard guard;
    private JournalVoucherServiceImpl voucherService;
    private FinancialReportServiceImpl reportService;

    @BeforeEach
    void setUp() {
        BranchContext.clear();
        guard = new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator);
        voucherService = new JournalVoucherServiceImpl(
                voucherRepository, accountRepository, documentNumberService, fiscalYearRepository);
        voucherService.setBranchScopeGuard(guard);

        reportService = new FinancialReportServiceImpl(accountRepository, groupRepository, voucherLineRepository);
        reportService.setBranchScopeGuard(guard);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void findVouchersFailsClosedForNonOwnerWithoutBranchContext() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(1L), false));

        assertThatThrownBy(() -> voucherService.findVouchers(
                1L, 10L, null, null, null, null, null, PageRequest.of(0, 20)))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void findVouchersAllowsCompanyWideForOwnerWithoutBranchContext() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(), true));
        when(voucherRepository.findInScope(eq(1L), eq(10L), any(), any(), any(), any(), any(), any()))
                .thenReturn(Page.empty());

        voucherService.findVouchers(1L, 10L, null, null, null, null, null, PageRequest.of(0, 20));

        verify(voucherRepository).findInScope(eq(1L), eq(10L), any(), any(), any(), any(), any(), any());
    }

    @Test
    void createVoucherStampsHeaderBranchWhenBodyBranchIsNull() {
        BranchContext.setScope(new BranchContext.BranchScope(7L, Set.of(7L), false));
        AccountGroup assetGroup = AccountGroup.create(1L, 10L, "1000", "Assets", "Assets", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(1L, 10L, assetGroup, "1010", "Cash", "Cash", true, false, "NPR", false);
        Account bank = Account.create(1L, 10L, assetGroup, "1020", "Bank", "Bank", true, false, "NPR", false);
        ReflectionTestUtils.setField(cash, "id", 101L);
        ReflectionTestUtils.setField(bank, "id", 102L);

        com.erp.platform.identity.domain.CompanyFiscalYear fy = com.erp.platform.identity.domain.CompanyFiscalYear.create(
                1L, 10L, (short) 1, "FY 2081/82", "2081/82",
                "2081-04-01", "2082-03-32",
                LocalDate.of(2024, 7, 16), LocalDate.of(2025, 7, 16),
                com.erp.platform.identity.domain.FiscalYearType.NEPALI_BS);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(1L, 10L, 1L))
                .thenReturn(java.util.Optional.of(fy));
        when(documentNumberService.nextNumber(eq(1L), eq(10L), anyString(), anyString(), anyString()))
                .thenReturn("JV-001");
        when(accountRepository.findAllById(any())).thenReturn(List.of(cash, bank));
        when(voucherRepository.save(any(JournalVoucher.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateJournalVoucherRequest req = new CreateJournalVoucherRequest(
                JournalVoucherType.JOURNAL, LocalDate.of(2025, 1, 1),
                1L, null, "Test", "MANUAL", null,
                List.of(
                        new JournalVoucherLineRequest(101L, BigDecimal.TEN, null, null, null, null, "Dr", null),
                        new JournalVoucherLineRequest(102L, null, BigDecimal.TEN, null, null, null, "Cr", null)
                ),
                false
        );

        voucherService.createVoucher(1L, 10L, req, "tester");

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(7L);
    }

    @Test
    void generateTrialBalanceRejectsNonOwnerWithoutBranchContext() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(1L), false));

        assertThatThrownBy(() -> reportService.generateTrialBalance(1L, 10L, null, LocalDate.now()))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void generateTrialBalanceRejectsMismatchedBranchQueryParam() {
        BranchContext.setScope(new BranchContext.BranchScope(1L, Set.of(1L), false));

        assertThatThrownBy(() -> reportService.generateTrialBalance(1L, 10L, 2L, LocalDate.now()))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }
}
