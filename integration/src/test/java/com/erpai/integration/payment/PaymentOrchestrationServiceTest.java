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
}
