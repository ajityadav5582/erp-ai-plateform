package com.erp.business.finance.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JournalVoucherTest {

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    @Test
    @DisplayName("createDraft correctly projects BS date and starts in DRAFT status")
    void createDraft_setsBsDateAndStatus() {
        LocalDate date = LocalDate.of(2024, 7, 30);
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-2081/82-000001",
                JournalVoucherType.JOURNAL, date, 1L, 1L,
                "Office supplies purchase", "MANUAL", null
        );

        assertEquals("JV-2081/82-000001", voucher.getVoucherNumber());
        assertEquals(JournalVoucherStatus.DRAFT, voucher.getStatus());
        assertNotNull(voucher.getVoucherDateNp());
        assertEquals(date, voucher.getVoucherDate());
        assertEquals(BigDecimal.ZERO.setScale(4), voucher.getTotalDebit());
        assertEquals(BigDecimal.ZERO.setScale(4), voucher.getTotalCredit());
    }

    @Test
    @DisplayName("post succeeds when total debit equals total credit")
    void post_balancedVoucher_succeeds() {
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-001",
                JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Balanced test", "MANUAL", null
        );

        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash", "नगद", true, false, "NPR", false);
        Account bank = Account.create(tenantId, companyId, assetGroup, "1020", "Bank", "बैंक", true, false, "NPR", false);

        voucher.addLine(JournalVoucherLine.ofDebit(1, cash, new BigDecimal("5000.00"), SubledgerType.NONE, null, null, "Cash received", null));
        voucher.addLine(JournalVoucherLine.ofCredit(2, bank, new BigDecimal("5000.00"), SubledgerType.NONE, null, null, "Bank withdrawn", null));

        assertEquals(new BigDecimal("5000.0000"), voucher.getTotalDebit());
        assertEquals(new BigDecimal("5000.0000"), voucher.getTotalCredit());

        voucher.post("auditor");

        assertEquals(JournalVoucherStatus.POSTED, voucher.getStatus());
        assertEquals("auditor", voucher.getPostedBy());
        assertNotNull(voucher.getPostedAt());
    }

    @Test
    @DisplayName("post throws IllegalStateException when voucher is out of balance")
    void post_outOfBalance_throwsException() {
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-002",
                JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Unbalanced test", "MANUAL", null
        );

        AccountGroup assetGroup = AccountGroup.create(tenantId, companyId, "1000", "Assets", "सम्पत्ति", AccountRootType.ASSET, null, 1);
        Account cash = Account.create(tenantId, companyId, assetGroup, "1010", "Cash", "नगद", true, false, "NPR", false);

        voucher.addLine(JournalVoucherLine.ofDebit(1, cash, new BigDecimal("5000.00"), SubledgerType.NONE, null, null, "Cash debit only", null));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> voucher.post("auditor"));
        org.junit.jupiter.api.Assertions.assertTrue(ex.getMessage().contains("out of balance"));
    }

    @Test
    @DisplayName("post throws IllegalStateException when lines are empty")
    void post_emptyLines_throwsException() {
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-003",
                JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Empty lines test", "MANUAL", null
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> voucher.post("auditor"));
        org.junit.jupiter.api.Assertions.assertTrue(ex.getMessage().contains("zero line items"));
    }

    @Test
    @DisplayName("cancel moves voucher to CANCELLED with reason")
    void cancel_withReason_cancelsVoucher() {
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, "JV-004",
                JournalVoucherType.JOURNAL, LocalDate.now(),
                1L, 1L, "Cancel test", "MANUAL", null
        );

        voucher.cancel("auditor", "Entered duplicate voucher by mistake");

        assertEquals(JournalVoucherStatus.CANCELLED, voucher.getStatus());
        assertEquals("Entered duplicate voucher by mistake", voucher.getCancellationReason());
        assertEquals("auditor", voucher.getCancelledBy());
        assertNotNull(voucher.getCancelledAt());
    }
}

