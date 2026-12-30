package com.erpai.integration.payment;

import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentStatus;
import com.erp.platform.shared.payment.PaymentStatusResponse;
import com.erpai.integration.payment.adapter.out.persistence.PaymentTransactionRepository;
import com.erpai.integration.payment.application.PaymentOrchestrationService;
import com.erpai.integration.payment.application.PaymentPendingReconciler;
import com.erpai.integration.payment.domain.PaymentTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentPendingReconcilerTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentOrchestrationService orchestrationService;

    private PaymentPendingReconciler reconciler;

    @BeforeEach
    void setUp() {
        reconciler = new PaymentPendingReconciler(transactionRepository, orchestrationService);
    }

    @Test
    void repositoryQuery_excludesBankTransferAndStaticQrAndUsesSkipLocked() throws Exception {
        Method method = PaymentTransactionRepository.class.getMethod(
                "fetchPendingDynamicForReconciliation", Instant.class, int.class);
        Query query = method.getAnnotation(Query.class);

        assertThat(query).isNotNull();
        assertThat(query.nativeQuery()).isTrue();
        assertThat(query.value())
                .contains("BANK_TRANSFER")
                .contains("STATIC_QR")
                .contains("FOR UPDATE OF pt SKIP LOCKED");
    }

    @Test
    void reconcilePendingTransactions_continuesOnItemException_andExpiresTimedOutPastGrace() {
        PaymentTransaction txConflict = tx(1L, "PAY-CONFLICT", Instant.now().minusSeconds(180));
        PaymentTransaction txOk = tx(2L, "PAY-OK", Instant.now().plusSeconds(120));
        PaymentTransaction txTimedOutExpired = tx(3L, "PAY-EXPIRED", Instant.now().minusSeconds(180));

        when(transactionRepository.fetchPendingDynamicForReconciliation(any(Instant.class), eq(50)))
                .thenReturn(List.of(txConflict, txOk, txTimedOutExpired));

        when(orchestrationService.recheckPayment(1L, 10L, "PAY-CONFLICT", "RECONCILER"))
                .thenThrow(new ConflictException("Verified amount mismatch"));
        when(orchestrationService.recheckPayment(1L, 10L, "PAY-OK", "RECONCILER"))
                .thenReturn(new PaymentStatusResponse(
                        2L, "PAY-OK", "EXT-2", PaymentProviderType.ESEWA,
                        null, null, PaymentStatus.CONFIRMED, null, "NPR", 1021L, Instant.now(), null));
        when(orchestrationService.recheckPayment(1L, 10L, "PAY-EXPIRED", "RECONCILER"))
                .thenThrow(new RuntimeException("Gateway HTTP 504"));

        reconciler.reconcilePendingTransactions();

        verify(orchestrationService).recheckPayment(1L, 10L, "PAY-CONFLICT", "RECONCILER");
        verify(orchestrationService).recheckPayment(1L, 10L, "PAY-OK", "RECONCILER");
        verify(orchestrationService).recheckPayment(1L, 10L, "PAY-EXPIRED", "RECONCILER");
        verify(orchestrationService, never()).expireIfPastGrace(1L, 10L, "PAY-CONFLICT");
        verify(orchestrationService, never()).expireIfPastGrace(1L, 10L, "PAY-OK");
        verify(orchestrationService).expireIfPastGrace(1L, 10L, "PAY-EXPIRED");
    }

    private static PaymentTransaction tx(Long id, String internalRef, Instant expiresAt) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(id);
        tx.setTenantId(1L);
        tx.setCompanyId(10L);
        tx.setBranchId(5L);
        tx.setProvider(PaymentProviderType.ESEWA);
        tx.setInternalRef(internalRef);
        tx.setStatus(PaymentStatus.PENDING);
        tx.setExpiresAt(expiresAt);
        return tx;
    }
}
