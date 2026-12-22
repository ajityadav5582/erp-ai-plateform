package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.dto.CreateJournalVoucherRequest;
import com.erp.business.finance.dto.JournalVoucherLineRequest;
import com.erp.business.finance.dto.JournalVoucherResponse;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.dto.ReverseVoucherRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JournalVoucherServiceTest {

    @Mock
    private JournalVoucherRepository voucherRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private DocumentNumberService documentNumberService;
    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;

    @InjectMocks
    private JournalVoucherServiceImpl voucherService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    @Test
    @DisplayName("createVoucher with postImmediately creates and posts a balanced voucher")
    void createVoucher_balanced_postsImmediately() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash", "नगद", true, false, "NPR", false);
        Account bank = Account.create(tenantId, companyId, assetGroup, "1020", "Bank", "बैंक", true, false, "NPR", false);
        ReflectionTestUtils.setField(cash, "id", 101L);
        ReflectionTestUtils.setField(bank, "id", 102L);

        CompanyFiscalYear activeFy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "FY 2081/82", "2081/82",
                "2081-04-01", "2082-03-32",
                LocalDate.of(2024, 7, 16), LocalDate.of(2025, 7, 16),
                FiscalYearType.NEPALI_BS
        );
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L))
                .thenReturn(Optional.of(activeFy));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("JV-2081-000001");

        when(accountRepository.findAllById(any()))
                .thenReturn(List.of(cash, bank));

        when(voucherRepository.save(any(JournalVoucher.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CreateJournalVoucherRequest request = new CreateJournalVoucherRequest(
                JournalVoucherType.JOURNAL,
                LocalDate.of(2024, 8, 1),
                1L, 1L,
                "Bank withdrawal test",
                "MANUAL", null,
                List.of(
                        new JournalVoucherLineRequest(cash.getId(), new BigDecimal("25000.00"), null, null, null, null, "Cash debit", null),
                        new JournalVoucherLineRequest(bank.getId(), null, new BigDecimal("25000.00"), null, null, null, "Bank credit", null)
                ),
                true
        );

        JournalVoucherResponse response = voucherService.createVoucher(tenantId, companyId, request, "auditor");

        assertNotNull(response);
        assertEquals("JV-2081-000001", response.voucherNumber());
        assertEquals(JournalVoucherStatus.POSTED, response.status());
        assertEquals(0, response.totalDebit().compareTo(new BigDecimal("25000.00")));
        assertEquals(0, response.totalCredit().compareTo(new BigDecimal("25000.00")));
    }

    @Test
    @DisplayName("createVoucher with postImmediately throws ValidationException when out of balance")
    void createVoucher_outOfBalance_throwsException() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash", "नगद", true, false, "NPR", false);
        Account bank = Account.create(tenantId, companyId, assetGroup, "1020", "Bank", "बैंक", true, false, "NPR", false);
        ReflectionTestUtils.setField(cash, "id", 101L);
        ReflectionTestUtils.setField(bank, "id", 102L);

        CompanyFiscalYear activeFy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "FY 2081/82", "2081/82",
                "2081-04-01", "2082-03-32",
                LocalDate.of(2024, 7, 16), LocalDate.of(2025, 7, 16),
                FiscalYearType.NEPALI_BS
        );
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L))
                .thenReturn(Optional.of(activeFy));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), anyString(), anyString(), anyString()))
                .thenReturn("JV-2081-000002");

        when(accountRepository.findAllById(any()))
                .thenReturn(List.of(cash, bank));

        CreateJournalVoucherRequest request = new CreateJournalVoucherRequest(
                JournalVoucherType.JOURNAL,
                LocalDate.of(2024, 8, 1),
                1L, 1L,
                "Unbalanced voucher",
                "MANUAL", null,
                List.of(
                        new JournalVoucherLineRequest(cash.getId(), new BigDecimal("25000.00"), null, null, null, null, "Cash debit", null),
                        new JournalVoucherLineRequest(bank.getId(), null, new BigDecimal("20000.00"), null, null, null, "Bank credit short", null)
                ),
                true
        );

        assertThrows(ValidationException.class, () ->
                voucherService.createVoucher(tenantId, companyId, request, "auditor"));
    }

    @Test
    @DisplayName("createVoucher into locked fiscal year throws ValidationException")
    void createVoucher_lockedFiscalYear_throwsValidationException() {
        LocalDate voucherDate = LocalDate.of(2024, 7, 20);
        CompanyFiscalYear lockedYear = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "FY 2080/81", "2080/81",
                "2080-04-01", "2081-03-31",
                LocalDate.of(2023, 7, 17), LocalDate.of(2024, 7, 15),
                FiscalYearType.NEPALI_BS
        );
        lockedYear.lock("audit-manager");

        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 99L))
                .thenReturn(Optional.of(lockedYear));

        CreateJournalVoucherRequest request = new CreateJournalVoucherRequest(
                JournalVoucherType.JOURNAL,
                voucherDate,
                99L, 1L,
                "Test locked FY voucher",
                "MANUAL", null,
                List.of(
                        new JournalVoucherLineRequest(101L, new BigDecimal("1000.00"), null, null, null, null, "Debit", null),
                        new JournalVoucherLineRequest(102L, null, new BigDecimal("1000.00"), null, null, null, "Credit", null)
                ),
                false
        );

        ValidationException ex = assertThrows(ValidationException.class, () ->
                voucherService.createVoucher(tenantId, companyId, request, "auditor"));
        org.assertj.core.api.Assertions.assertThat(ex.getMessage()).contains("locked fiscal year");
    }

    @Test
    @DisplayName("reverseVoucher successfully inverts lines and posts reversal voucher")
    void reverseVoucher_postedVoucher_createsAndPostsReversal() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash", "नगद", true, false, "NPR", false);
        Account bank = Account.create(tenantId, companyId, assetGroup, "1020", "Bank", "बैंक", true, false, "NPR", false);
        ReflectionTestUtils.setField(cash, "id", 101L);
        ReflectionTestUtils.setField(bank, "id", 102L);

        JournalVoucher original = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081-000010", JournalVoucherType.JOURNAL,
                LocalDate.of(2024, 8, 1), 1L, 1L, "Original payment", "MANUAL", "REF-001");
        original.addLine(JournalVoucherLine.ofDebit(1, cash, new BigDecimal("15000.00"), null, null, null, "Cash debit", null));
        original.addLine(JournalVoucherLine.ofCredit(2, bank, new BigDecimal("15000.00"), null, null, null, "Bank credit", null));
        original.post("acc-manager");
        ReflectionTestUtils.setField(original, "id", 10L);

        when(voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 10L))
                .thenReturn(Optional.of(original));
        when(voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                tenantId, companyId, "REVERSAL", "JV-2081-000010", JournalVoucherStatus.CANCELLED))
                .thenReturn(Optional.empty());

        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), eq("JOURNAL_VOUCHER"), anyString(), anyString()))
                .thenReturn("REV-2081-000001");
        when(voucherRepository.save(any(JournalVoucher.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        ReverseVoucherRequest request = new ReverseVoucherRequest(
                LocalDate.of(2024, 8, 2), "Correction of duplicate transaction");

        JournalVoucherResponse response = voucherService.reverseVoucher(tenantId, companyId, 10L, request, "auditor");

        assertNotNull(response);
        assertEquals("REV-2081-000001", response.voucherNumber());
        assertEquals(JournalVoucherStatus.POSTED, response.status());
        assertEquals("REVERSAL", response.sourceModule());
        assertEquals("JV-2081-000010", response.sourceReference());
        assertEquals(0, response.totalDebit().compareTo(new BigDecimal("15000.00")));
        assertEquals(0, response.totalCredit().compareTo(new BigDecimal("15000.00")));
        assertEquals(2, response.lines().size());

        // Line 1 was debit Cash, in reversal it must be credit Cash
        assertEquals(cash.getId(), response.lines().get(0).accountId());
        assertEquals(0, response.lines().get(0).creditAmount().compareTo(new BigDecimal("15000.00")));

        // Line 2 was credit Bank, in reversal it must be debit Bank
        assertEquals(bank.getId(), response.lines().get(1).accountId());
        assertEquals(0, response.lines().get(1).debitAmount().compareTo(new BigDecimal("15000.00")));
    }

    @Test
    @DisplayName("reverseVoucher on draft voucher throws ValidationException")
    void reverseVoucher_draftVoucher_throwsValidationException() {
        JournalVoucher draft = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081-000011", JournalVoucherType.JOURNAL,
                LocalDate.of(2024, 8, 1), 1L, 1L, "Draft voucher", "MANUAL", null);
        ReflectionTestUtils.setField(draft, "id", 11L);

        when(voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 11L))
                .thenReturn(Optional.of(draft));

        ReverseVoucherRequest request = new ReverseVoucherRequest(LocalDate.of(2024, 8, 2), "Reason");

        ValidationException ex = assertThrows(ValidationException.class, () ->
                voucherService.reverseVoucher(tenantId, companyId, 11L, request, "auditor"));
        org.assertj.core.api.Assertions.assertThat(ex.getMessage()).contains("Only POSTED vouchers can be reversed");
    }

    @Test
    @DisplayName("reverseVoucher on already reversed voucher throws ValidationException")
    void reverseVoucher_alreadyReversed_throwsValidationException() {
        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash", "नगद", true, false, "NPR", false);
        Account bank = Account.create(tenantId, companyId, assetGroup, "1020", "Bank", "बैंक", true, false, "NPR", false);

        JournalVoucher original = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081-000012", JournalVoucherType.JOURNAL,
                LocalDate.of(2024, 8, 1), 1L, 1L, "Original payment", "MANUAL", null);
        original.addLine(JournalVoucherLine.ofDebit(1, cash, new BigDecimal("5000.00"), null, null, null, "Cash debit", null));
        original.addLine(JournalVoucherLine.ofCredit(2, bank, new BigDecimal("5000.00"), null, null, null, "Bank credit", null));
        original.post("acc-manager");
        ReflectionTestUtils.setField(original, "id", 12L);

        JournalVoucher existingReversal = JournalVoucher.createDraft(
                tenantId, companyId, "REV-2081-000001", JournalVoucherType.JOURNAL,
                LocalDate.of(2024, 8, 2), 1L, 1L, "Reversal", "REVERSAL", "JV-2081-000012");

        when(voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 12L))
                .thenReturn(Optional.of(original));
        when(voucherRepository.findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                tenantId, companyId, "REVERSAL", "JV-2081-000012", JournalVoucherStatus.CANCELLED))
                .thenReturn(Optional.of(existingReversal));

        ReverseVoucherRequest request = new ReverseVoucherRequest(LocalDate.of(2024, 8, 2), "Reason");

        ValidationException ex = assertThrows(ValidationException.class, () ->
                voucherService.reverseVoucher(tenantId, companyId, 12L, request, "auditor"));
        org.assertj.core.api.Assertions.assertThat(ex.getMessage()).contains("already been reversed");
    }

    @Test
    @DisplayName("createVoucher rejects foreign or non-existent company fiscalYearId")
    void createVoucher_unownedFiscalYear_throwsValidationException() {
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 999L))
                .thenReturn(Optional.empty());

        CreateJournalVoucherRequest request = new CreateJournalVoucherRequest(
                JournalVoucherType.JOURNAL,
                LocalDate.of(2024, 8, 1),
                999L, 1L,
                "Foreign FY voucher",
                "MANUAL", null,
                List.of(
                        new JournalVoucherLineRequest(101L, new BigDecimal("100.00"), null, null, null, null, "Dr", null),
                        new JournalVoucherLineRequest(102L, null, new BigDecimal("100.00"), null, null, null, "Cr", null)
                ),
                false
        );

        ValidationException ex = assertThrows(ValidationException.class, () ->
                voucherService.createVoucher(tenantId, companyId, request, "auditor"));
        org.assertj.core.api.Assertions.assertThat(ex.getMessage()).contains("does not belong to company");
    }
}
