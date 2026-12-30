package com.erp.business.finance.listener;

import com.erp.business.finance.domain.*;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentSourceType;
import com.erp.platform.shared.payment.PaymentVerifiedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentVerifiedFinanceListenerTest {

    @Mock
    private CompanyFinanceConfigRepository configRepository;
    @Mock
    private JournalVoucherRepository voucherRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private ChartOfAccountsService coaService;
    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock
    private DocumentNumberService documentNumberService;

    private PaymentVerifiedFinanceListener listener;

    @BeforeEach
    void setUp() {
        listener = new PaymentVerifiedFinanceListener(
                configRepository,
                voucherRepository,
                accountRepository,
                coaService,
                fiscalYearRepository,
                documentNumberService,
                null
        );
    }

    @Test
    void ignoresAdminSmokeTestAndPosOrders_andPostsBalancedVoucherForSalesInvoice() {
        listener.onPaymentVerified(new PaymentVerifiedEvent(
                1L, 1L, 10L, null, PaymentProviderType.ESEWA, PaymentSourceType.ADMIN_SMOKE_TEST, 9L,
                "PAY-SMOKE", "REF-1", new BigDecimal("10.00"), "NPR", 1021L, Instant.now()));
        listener.onPaymentVerified(new PaymentVerifiedEvent(
                3L, 1L, 10L, 5L, PaymentProviderType.FONEPAY, PaymentSourceType.POS_ORDER, 77L,
                "PAY-POS-1", "FP-1", new BigDecimal("1118.70"), "NPR", 1021L, Instant.now()));
        listener.onPaymentVerified(new PaymentVerifiedEvent(
                4L, 1L, 10L, 5L, PaymentProviderType.KHALTI, PaymentSourceType.RESTAURANT_TABLE, 12L,
                "PAY-TBL-1", "KHL-1", new BigDecimal("500.00"), "NPR", 1021L, Instant.now()));

        verifyNoInteractions(voucherRepository, configRepository);

        Account clearing1021 = Account.create(1L, 10L, null, "1021", "Fonepay QR Clearing", "क्युआर",
                AccountClassification.DIGITAL_WALLET, true, true, "NPR", true);
        Account receivable1030 = Account.create(1L, 10L, null, "1030", "Accounts Receivable", "उधारो",
                AccountClassification.ACCOUNTS_RECEIVABLE, false, true, "NPR", true);

        CompanyFinanceConfig cfg = CompanyFinanceConfig.builder()
                .defaultQrAccount(clearing1021)
                .defaultReceivableAccount(receivable1030)
                .build();

        when(voucherRepository.existsByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
                1L, 10L, "PAYMENT_GATEWAY", "PAY-INV-1", JournalVoucherStatus.CANCELLED)).thenReturn(false);
        when(configRepository.findByTenantIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(cfg));
        when(accountRepository.findByTenantIdAndCompanyIdAndId(1L, 10L, 1021L)).thenReturn(Optional.of(clearing1021));
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(1L, 10L)).thenReturn(List.of());
        when(documentNumberService.nextNumber(eq(1L), eq(10L), eq("JOURNAL_VOUCHER"), anyString(), anyString()))
                .thenReturn("PG-2026-000001");

        listener.onPaymentVerified(new PaymentVerifiedEvent(
                2L, 1L, 10L, 5L, PaymentProviderType.KHALTI, PaymentSourceType.SALES_INVOICE, 55L,
                "PAY-INV-1", "KHL-TXN-1", new BigDecimal("1500.00"), "NPR", 1021L, Instant.now()));

        ArgumentCaptor<JournalVoucher> voucherCaptor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(voucherCaptor.capture());
        JournalVoucher posted = voucherCaptor.getValue();
        assertThat(posted.getStatus()).isEqualTo(JournalVoucherStatus.POSTED);
        assertThat(posted.getLines()).hasSize(2);
        assertThat(posted.getLines().get(0).getAccount().getCode()).isEqualTo("1021");
        assertThat(posted.getLines().get(0).getDebitAmount()).isEqualByComparingTo("1500.00");
        assertThat(posted.getLines().get(1).getAccount().getCode()).isEqualTo("1030");
        assertThat(posted.getLines().get(1).getCreditAmount()).isEqualByComparingTo("1500.00");
    }
}
