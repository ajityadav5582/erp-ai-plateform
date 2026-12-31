package com.erpai.integration.payment;

import com.erp.platform.shared.payment.*;
import com.erpai.integration.ird.adapter.out.crypto.AesGcmCryptoAdapter;
import com.erpai.integration.payment.adapter.in.web.PaymentWebhookController;
import com.erpai.integration.payment.adapter.out.gateway.esewa.EsewaPaymentAdapter;
import com.erpai.integration.payment.adapter.out.gateway.esewa.EsewaSignatureHelper;
import com.erpai.integration.payment.adapter.out.gateway.khalti.KhaltiPaymentAdapter;
import com.erpai.integration.payment.adapter.out.persistence.PaymentTransactionRepository;
import com.erpai.integration.payment.adapter.out.persistence.PaymentWebhookEventRepository;
import com.erpai.integration.payment.adapter.out.persistence.TenantPaymentConfigRepository;
import com.erpai.integration.payment.application.PaymentConfigVerificationListener;
import com.erpai.integration.payment.application.PaymentOrchestrationService;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.PaymentWebhookEvent;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PaymentWebhookControllerTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private TenantPaymentConfigRepository configRepository;

    @Mock
    private PaymentWebhookEventRepository webhookEventRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private AesGcmCryptoAdapter cryptoAdapter;
    private MockRestServiceServer restServer;
    private PaymentOrchestrationService orchestrationService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        cryptoAdapter = new AesGcmCryptoAdapter("TestWebhookSecretKey123456789012");
        RestClient.Builder builder = RestClient.builder();
        restServer = MockRestServiceServer.bindTo(builder).build();
        EsewaPaymentAdapter esewaAdapter = new EsewaPaymentAdapter(builder.build(), cryptoAdapter);
        KhaltiPaymentAdapter khaltiAdapter = new KhaltiPaymentAdapter(builder.build(), cryptoAdapter);

        orchestrationService = new PaymentOrchestrationService(
                transactionRepository,
                configRepository,
                List.of(esewaAdapter, khaltiAdapter),
                eventPublisher
        );

        PaymentWebhookController controller = new PaymentWebhookController(
                orchestrationService,
                transactionRepository,
                configRepository,
                webhookEventRepository,
                cryptoAdapter,
                new ObjectMapper()
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void esewaWebhook_verifiesServerToServer_confirmsAndPublishesEvent_andHandlesDuplicateRetry() throws Exception {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setId(9L);
        cfg.setTenantId(1L);
        cfg.setCompanyId(10L);
        cfg.setBranchId(5L);
        cfg.setProvider(PaymentProviderType.ESEWA);
        cfg.setMode(PaymentMode.SANDBOX);
        cfg.setQrMode(PaymentQrMode.DYNAMIC_API);
        cfg.setMerchantCode("EPAYTEST");
        cfg.setEncryptedSecretKey(cryptoAdapter.encrypt("8gBm/:&EnhH.1/q"));
        cfg.setClearingAccountId(1021L);
        cfg.setEnabled(true);

        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(401L);
        tx.setTenantId(1L);
        tx.setCompanyId(10L);
        tx.setBranchId(5L);
        tx.setProvider(PaymentProviderType.ESEWA);
        tx.setSourceType(PaymentSourceType.POS_ORDER);
        tx.setSourceId(88L);
        tx.setInternalRef("PAY-WH-1");
        tx.setAmount(new BigDecimal("100.00"));
        tx.setCurrency("NPR");
        tx.setStatus(PaymentStatus.PENDING);

        AtomicReference<PaymentWebhookEvent> savedWebhook = new AtomicReference<>();

        when(webhookEventRepository.findByProviderAndEventId(PaymentProviderType.ESEWA, "EVT-ESW-1"))
                .thenAnswer(inv -> Optional.ofNullable(savedWebhook.get()));
        when(webhookEventRepository.save(any(PaymentWebhookEvent.class))).thenAnswer(inv -> {
            PaymentWebhookEvent ev = inv.getArgument(0);
            savedWebhook.set(ev);
            return ev;
        });
        when(transactionRepository.findByInternalRef("PAY-WH-1")).thenReturn(Optional.of(tx));
        when(transactionRepository.findByTenantIdAndCompanyIdAndInternalRef(1L, 10L, "PAY-WH-1"))
                .thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.ESEWA))
                .thenReturn(Optional.of(cfg));

        String sig = EsewaSignatureHelper.signPaymentRequest(
                new BigDecimal("100.00"), "PAY-WH-1", "EPAYTEST", "8gBm/:&EnhH.1/q");
        String esewaDataJson = String.format(
                "{\"transaction_code\":\"ESW-TC-1\",\"status\":\"COMPLETE\",\"total_amount\":\"100.00\","
                        + "\"transaction_uuid\":\"PAY-WH-1\",\"product_code\":\"EPAYTEST\","
                        + "\"signed_field_names\":\"total_amount,transaction_uuid,product_code\",\"signature\":\"%s\"}",
                sig);
        String base64Data = Base64.getEncoder().encodeToString(esewaDataJson.getBytes(StandardCharsets.UTF_8));

        restServer.expect(requestTo(containsString("https://rc.esewa.com.np/api/epay/transaction/status/")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"status\":\"COMPLETE\",\"total_amount\":100.0,\"ref_id\":\"ESW-REF-777\"}",
                        MediaType.APPLICATION_JSON));

        mockMvc.perform(get("/api/v1/integration/payments/webhooks/esewa")
                        .param("event_id", "EVT-ESW-1")
                        .param("data", base64Data))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.paymentStatus").value("CONFIRMED"));

        restServer.verify();
        assertThat(tx.getStatus()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(tx.getProviderRef()).isEqualTo("ESW-REF-777");

        ArgumentCaptor<PaymentVerifiedEvent> eventCaptor = ArgumentCaptor.forClass(PaymentVerifiedEvent.class);
        verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().internalRef()).isEqualTo("PAY-WH-1");
        assertThat(eventCaptor.getValue().clearingAccountId()).isEqualTo(1021L);

        // Duplicate retry returns 200 OK without calling gateway or publishing a second event
        mockMvc.perform(post("/api/v1/integration/payments/webhooks/esewa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_id\":\"EVT-ESW-1\",\"transaction_uuid\":\"PAY-WH-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.duplicate").value(true));

        verify(eventPublisher, times(1)).publishEvent(any(PaymentVerifiedEvent.class));
    }

    @Test
    void adminSmokeTestListener_updatesLastVerifiedAtWithoutBusinessSideEffects() {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setId(9L);
        cfg.setTenantId(1L);
        cfg.setCompanyId(10L);
        cfg.setProvider(PaymentProviderType.ESEWA);
        assertThat(cfg.getLastVerifiedAt()).isNull();

        when(configRepository.findByIdAndTenantIdAndCompanyId(9L, 1L, 10L)).thenReturn(Optional.of(cfg));

        PaymentConfigVerificationListener listener = new PaymentConfigVerificationListener(configRepository);
        Instant verifiedAt = Instant.parse("2026-12-30T07:45:00Z");

        listener.onPaymentVerified(new PaymentVerifiedEvent(
                99L, 1L, 10L, null,
                PaymentProviderType.ESEWA, PaymentSourceType.ADMIN_SMOKE_TEST, 9L,
                "PAY-SMOKE-1", "ESW-SMOKE", new BigDecimal("10.00"), "NPR", 1021L, verifiedAt));

        assertThat(cfg.getLastVerifiedAt()).isEqualTo(verifiedAt);
        verify(configRepository).save(cfg);

        // Non-smoke-test events are ignored by config verification listener
        reset(configRepository);
        listener.onPaymentVerified(new PaymentVerifiedEvent(
                100L, 1L, 10L, 5L,
                PaymentProviderType.ESEWA, PaymentSourceType.POS_ORDER, 50L,
                "PAY-POS-1", "ESW-POS", new BigDecimal("500.00"), "NPR", 1021L, verifiedAt));
        verifyNoInteractions(configRepository);
    }

    @Test
    void esewaFailedCallback_withoutQueryParams_returnsCleanFailedStatus() throws Exception {
        mockMvc.perform(get("/api/v1/integration/payments/webhooks/esewa/failed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.provider").value("ESEWA"));
    }

    @Test
    void khaltiGetCallback_alwaysVerifiesViaServerLookupAndDoesNotTrustQueryStatus() throws Exception {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setId(11L);
        cfg.setTenantId(1L);
        cfg.setCompanyId(10L);
        cfg.setBranchId(5L);
        cfg.setProvider(PaymentProviderType.KHALTI);
        cfg.setMode(PaymentMode.SANDBOX);
        cfg.setQrMode(PaymentQrMode.DYNAMIC_API);
        cfg.setEncryptedSecretKey(cryptoAdapter.encrypt("live_secret_key_test"));
        cfg.setClearingAccountId(1021L);
        cfg.setEnabled(true);

        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(402L);
        tx.setTenantId(1L);
        tx.setCompanyId(10L);
        tx.setBranchId(5L);
        tx.setProvider(PaymentProviderType.KHALTI);
        tx.setSourceType(PaymentSourceType.POS_ORDER);
        tx.setSourceId(89L);
        tx.setInternalRef("PAY-KHL-CB-1");
        tx.setProviderRef("PIDX-CB-1");
        tx.setAmount(new BigDecimal("1118.70"));
        tx.setCurrency("NPR");
        tx.setStatus(PaymentStatus.PENDING);

        when(transactionRepository.findByInternalRef("PAY-KHL-CB-1")).thenReturn(Optional.of(tx));
        when(transactionRepository.findByTenantIdAndCompanyIdAndInternalRef(1L, 10L, "PAY-KHL-CB-1"))
                .thenReturn(Optional.of(tx));
        when(transactionRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(configRepository.resolveEffectiveConfig(1L, 10L, 5L, PaymentProviderType.KHALTI))
                .thenReturn(Optional.of(cfg));

        // Caller spoofs status=Completed in GET query params, but server lookup returns User canceled
        restServer.expect(requestTo("https://dev.khalti.com/api/v2/epayment/lookup/"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"pidx\":\"PIDX-CB-1\",\"total_amount\":111870,\"status\":\"User canceled\",\"refunded\":false}",
                        MediaType.APPLICATION_JSON));

        mockMvc.perform(get("/api/v1/integration/payments/webhooks/khalti")
                        .param("pidx", "PIDX-CB-1")
                        .param("status", "Completed")
                        .param("tidx", "TXN-SPOOF")
                        .param("purchase_order_id", "PAY-KHL-CB-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("FAILED"));

        restServer.verify();
        verify(eventPublisher, never()).publishEvent(any());
    }
}
