package com.erpai.integration.payment;

import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.shared.payment.*;
import com.erpai.integration.payment.adapter.out.persistence.PaymentTransactionRepository;
import com.erpai.integration.payment.adapter.out.persistence.TenantPaymentConfigRepository;
import com.erpai.integration.payment.application.PaymentOrchestrationService;
import com.erpai.integration.payment.application.PaymentProviderStrategy;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentOrchestrationServiceTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private TenantPaymentConfigRepository configRepository;

    @Mock
    private PaymentProviderStrategy khaltiStrategy;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private PaymentOrchestrationService service;

    @BeforeEach
    void setUp() {
        when(khaltiStrategy.providerType()).thenReturn(PaymentProviderType.KHALTI);
        service = new PaymentOrchestrationService(
                transactionRepository,
                configRepository,
                List.of(khaltiStrategy),
                eventPublisher
        );
    }

    @Test
    void initiatePayment_deduplicatesByIdempotencyKey() {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setId(1L);
        cfg.setTenantId(1L);
        cfg.setCompanyId(10L);
        cfg.setBranchId(5L);
        cfg.setProvider(PaymentProviderType.KHALTI);
        cfg.setMode(PaymentMode.SANDBOX);
        cfg.setQrMode(PaymentQrMode.DYNAMIC_API);
        cfg.setClearingAccountId(1021L);
        cfg.setEnabled(true);

        AtomicReference<PaymentTransaction> stored = new AtomicReference<>();

        when(transactionRepository.findByIdempotencyKey("IDEM-POS-100"))
                .thenAnswer(inv -> Optional.ofNullable(stored.get()));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.KHALTI))
                .thenReturn(Optional.of(cfg));
        when(transactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction tx = inv.getArgument(0);
            if (tx.getId() == null) {
                tx.setId(501L);
            }
            stored.set(tx);
            return tx;
        });
        when(transactionRepository.findById(501L)).thenAnswer(inv -> Optional.ofNullable(stored.get()));
        when(khaltiStrategy.initiate(eq(cfg), any(PaymentTransaction.class)))
                .thenReturn(new PaymentProviderStrategy.ProviderCallResult(
                        PaymentStatus.PENDING,
                        "KHALTI-PIDX-99",
                        null,
                        "https://test-pay.khalti.com/?pidx=KHALTI-PIDX-99",
                        Instant.now().plusSeconds(600),
                        "{}",
                        "{\"pidx\":\"KHALTI-PIDX-99\"}"
                ));

        PaymentIntentRequest req = new PaymentIntentRequest(
                1L, 10L, 5L,
                PaymentProviderType.KHALTI,
                PaymentSourceType.POS_ORDER,
                99L,
                new BigDecimal("1500.00"),
                "NPR",
                "IDEM-POS-100",
                "POS Bill #99",
                "https://erp.local/return",
                "https://erp.local/fail",
                "Sita Rai",
                "9800000000",
                "cashier-1"
        );

        PaymentIntentResponse first = service.initiatePayment(req);
        PaymentIntentResponse second = service.initiatePayment(req);

        assertThat(first.internalRef()).isEqualTo(second.internalRef());
        assertThat(second.providerRef()).isEqualTo("KHALTI-PIDX-99");
        assertThat(second.status()).isEqualTo(PaymentStatus.PENDING);
        verify(khaltiStrategy, times(1)).initiate(eq(cfg), any(PaymentTransaction.class));
    }

    @Test
    void transitionStatus_enforcesValidTransitions_andPublishesEventOnConfirm() {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(701L);
        tx.setTenantId(1L);
        tx.setCompanyId(10L);
        tx.setBranchId(5L);
        tx.setProvider(PaymentProviderType.KHALTI);
        tx.setSourceType(PaymentSourceType.SALES_INVOICE);
        tx.setSourceId(300L);
        tx.setInternalRef("PAY-ABC123");
        tx.setAmount(new BigDecimal("2500.00"));
        tx.setCurrency("NPR");
        tx.setStatus(PaymentStatus.PENDING);

        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setClearingAccountId(1021L);

        when(transactionRepository.findByTenantIdAndCompanyIdAndInternalRef(1L, 10L, "PAY-ABC123"))
                .thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.KHALTI))
                .thenReturn(Optional.of(cfg));

        PaymentStatusResponse confirmed = service.transitionStatus(
                1L, 10L, "PAY-ABC123", PaymentStatus.CONFIRMED, "KHALTI-TXN-88", "{\"status\":\"Completed\"}", "webhook");

        assertThat(confirmed.status()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(confirmed.verifiedAt()).isNotNull();

        ArgumentCaptor<PaymentVerifiedEvent> eventCaptor = ArgumentCaptor.forClass(PaymentVerifiedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().internalRef()).isEqualTo("PAY-ABC123");
        assertThat(eventCaptor.getValue().clearingAccountId()).isEqualTo(1021L);

        assertThatThrownBy(() -> service.transitionStatus(
                1L, 10L, "PAY-ABC123", PaymentStatus.FAILED, null, null, "webhook"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Invalid payment status transition");

        PaymentStatusResponse refunded = service.transitionStatus(
                1L, 10L, "PAY-ABC123", PaymentStatus.REFUNDED, null, null, "admin");
        assertThat(refunded.status()).isEqualTo(PaymentStatus.REFUNDED);

        assertThatThrownBy(() -> service.transitionStatus(
                1L, 10L, "PAY-ABC123", PaymentStatus.CONFIRMED, null, null, "webhook"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getEnabledProvidersForBranch_appliesBranchOverrideOverCompanyDefault() {
        TenantPaymentConfig companyEsewa = new TenantPaymentConfig();
        companyEsewa.setProvider(PaymentProviderType.ESEWA);
        companyEsewa.setBranchId(null);
        companyEsewa.setMode(PaymentMode.SANDBOX);
        companyEsewa.setQrMode(PaymentQrMode.DYNAMIC_API);
        companyEsewa.setEnabled(true);
        companyEsewa.setClearingAccountId(1021L);

        TenantPaymentConfig branchEsewaDisabled = new TenantPaymentConfig();
        branchEsewaDisabled.setProvider(PaymentProviderType.ESEWA);
        branchEsewaDisabled.setBranchId(5L);
        branchEsewaDisabled.setMode(PaymentMode.LIVE);
        branchEsewaDisabled.setQrMode(PaymentQrMode.STATIC_QR);
        branchEsewaDisabled.setEnabled(false);

        TenantPaymentConfig companyBank = new TenantPaymentConfig();
        companyBank.setProvider(PaymentProviderType.BANK_TRANSFER);
        companyBank.setBranchId(null);
        companyBank.setMode(PaymentMode.LIVE);
        companyBank.setQrMode(PaymentQrMode.NOT_APPLICABLE);
        companyBank.setBankName("Nabil Bank");
        companyBank.setBankAccountNumber("0123456");
        companyBank.setEnabled(true);
        companyBank.setClearingAccountId(1020L);

        when(configRepository.findByTenantIdAndCompanyIdOrderByBranchIdAscProviderAsc(1L, 10L))
                .thenReturn(List.of(companyEsewa, branchEsewaDisabled, companyBank));

        List<EnabledPaymentProviderSummary> branch5Providers =
                service.getEnabledProvidersForBranch(1L, 10L, 5L);

        assertThat(branch5Providers).hasSize(1);
        assertThat(branch5Providers.get(0).provider()).isEqualTo(PaymentProviderType.BANK_TRANSFER);
        assertThat(branch5Providers.get(0).clearingAccountId()).isEqualTo(1020L);
    }

    @Test
    void recheckPayment_raceCondition_rowsUpdatedZero_doesNotPublishSecondEventAndReturnsConfirmed() {
        PaymentTransaction pendingTx = pendingKhaltiTx(801L, "PAY-RACE-1", Instant.now().plusSeconds(300));
        PaymentTransaction alreadyConfirmedTx = pendingKhaltiTx(801L, "PAY-RACE-1", Instant.now().plusSeconds(300));
        alreadyConfirmedTx.setStatus(PaymentStatus.CONFIRMED);
        alreadyConfirmedTx.setProviderRef("KHL-WIN-1");
        alreadyConfirmedTx.setVerifiedAt(Instant.now());

        TenantPaymentConfig cfg = activeKhaltiConfig();

        when(transactionRepository.findByTenantIdAndCompanyIdAndInternalRef(1L, 10L, "PAY-RACE-1"))
                .thenReturn(Optional.of(pendingTx))
                .thenReturn(Optional.of(alreadyConfirmedTx));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.KHALTI))
                .thenReturn(Optional.of(cfg));
        when(khaltiStrategy.verify(eq(cfg), eq(pendingTx), anyMap()))
                .thenReturn(new PaymentProviderStrategy.ProviderCallResult(
                        PaymentStatus.CONFIRMED, "KHL-WIN-1", null, null, null, null, "{\"status\":\"Completed\"}"));
        when(transactionRepository.transitionPendingTransaction(
                eq(801L), eq("CONFIRMED"), any(Instant.class), eq("KHL-WIN-1"), anyString()))
                .thenReturn(0);

        PaymentStatusResponse res = service.recheckPayment(1L, 10L, "PAY-RACE-1", "RECONCILER");

        assertThat(res.status()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(res.providerRef()).isEqualTo("KHL-WIN-1");
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void recheckPayment_terminalConfirmed_doesNotCallProviderAdapter() {
        PaymentTransaction confirmedTx = pendingKhaltiTx(802L, "PAY-TERM-1", Instant.now().plusSeconds(300));
        confirmedTx.setStatus(PaymentStatus.CONFIRMED);
        confirmedTx.setVerifiedAt(Instant.now());

        TenantPaymentConfig cfg = activeKhaltiConfig();

        when(transactionRepository.findByTenantIdAndCompanyIdAndInternalRef(1L, 10L, "PAY-TERM-1"))
                .thenReturn(Optional.of(confirmedTx));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.KHALTI))
                .thenReturn(Optional.of(cfg));

        PaymentStatusResponse res = service.recheckPayment(1L, 10L, "PAY-TERM-1", "cashier-1");

        assertThat(res.status()).isEqualTo(PaymentStatus.CONFIRMED);
        verify(khaltiStrategy, never()).verify(any(), any(), any());
        verify(transactionRepository, never()).transitionPendingTransaction(any(), any(), any(), any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void recheckPayment_delayedPendingConfirmedByProvider_transitionsAtomicallyAndPublishesOnce() {
        PaymentTransaction pendingTx = pendingKhaltiTx(803L, "PAY-DELAY-1", Instant.now().plusSeconds(300));
        TenantPaymentConfig cfg = activeKhaltiConfig();

        when(transactionRepository.findByTenantIdAndCompanyIdAndInternalRef(1L, 10L, "PAY-DELAY-1"))
                .thenReturn(Optional.of(pendingTx));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.KHALTI))
                .thenReturn(Optional.of(cfg));
        when(khaltiStrategy.verify(eq(cfg), eq(pendingTx), anyMap()))
                .thenReturn(new PaymentProviderStrategy.ProviderCallResult(
                        PaymentStatus.CONFIRMED, "KHL-OK-99", null, null, null, null, "{\"status\":\"Completed\"}"));
        when(transactionRepository.transitionPendingTransaction(
                eq(803L), eq("CONFIRMED"), any(Instant.class), eq("KHL-OK-99"), anyString()))
                .thenReturn(1);

        PaymentStatusResponse res = service.recheckPayment(1L, 10L, "PAY-DELAY-1", "cashier-1");

        assertThat(res.status()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(res.providerRef()).isEqualTo("KHL-OK-99");
        verify(eventPublisher, times(1)).publishEvent(any(PaymentVerifiedEvent.class));
    }

    @Test
    void recheckPayment_expiredPendingPastGrace_transitionsAtomicallyToExpired() {
        PaymentTransaction expiredTx = pendingKhaltiTx(804L, "PAY-EXP-1", Instant.now().minusSeconds(180));
        TenantPaymentConfig cfg = activeKhaltiConfig();

        when(transactionRepository.findByTenantIdAndCompanyIdAndInternalRef(1L, 10L, "PAY-EXP-1"))
                .thenReturn(Optional.of(expiredTx));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.KHALTI))
                .thenReturn(Optional.of(cfg));
        when(khaltiStrategy.verify(eq(cfg), eq(expiredTx), anyMap()))
                .thenReturn(new PaymentProviderStrategy.ProviderCallResult(
                        PaymentStatus.PENDING, "PIDX-EXP", null, null, null, null, "{\"status\":\"Pending\"}"));
        when(transactionRepository.transitionPendingTransaction(
                eq(804L), eq("EXPIRED"), eq(null), eq("PIDX-EXP"), anyString()))
                .thenReturn(1);

        PaymentStatusResponse res = service.recheckPayment(1L, 10L, "PAY-EXP-1", "RECONCILER");

        assertThat(res.status()).isEqualTo(PaymentStatus.EXPIRED);
        verify(eventPublisher, never()).publishEvent(any());
    }

    private static PaymentTransaction pendingKhaltiTx(Long id, String internalRef, Instant expiresAt) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(id);
        tx.setTenantId(1L);
        tx.setCompanyId(10L);
        tx.setBranchId(5L);
        tx.setProvider(PaymentProviderType.KHALTI);
        tx.setSourceType(PaymentSourceType.POS_ORDER);
        tx.setSourceId(12L);
        tx.setInternalRef(internalRef);
        tx.setAmount(new BigDecimal("1200.00"));
        tx.setCurrency("NPR");
        tx.setStatus(PaymentStatus.PENDING);
        tx.setExpiresAt(expiresAt);
        return tx;
    }

    private static TenantPaymentConfig activeKhaltiConfig() {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setTenantId(1L);
        cfg.setCompanyId(10L);
        cfg.setBranchId(5L);
        cfg.setProvider(PaymentProviderType.KHALTI);
        cfg.setMode(PaymentMode.SANDBOX);
        cfg.setQrMode(PaymentQrMode.DYNAMIC_API);
        cfg.setClearingAccountId(1021L);
        cfg.setEnabled(true);
        return cfg;
    }
}
