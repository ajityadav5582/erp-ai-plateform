package com.erpai.integration.payment;

import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.payment.PaymentMode;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentQrMode;
import com.erp.platform.shared.payment.PaymentStatus;
import com.erpai.integration.ird.adapter.out.crypto.AesGcmCryptoAdapter;
import com.erpai.integration.payment.adapter.out.gateway.bank.BankTransferAdapter;
import com.erpai.integration.payment.adapter.out.gateway.esewa.EsewaPaymentAdapter;
import com.erpai.integration.payment.adapter.out.gateway.esewa.EsewaSignatureHelper;
import com.erpai.integration.payment.adapter.out.gateway.fonepay.FonepayPaymentAdapter;
import com.erpai.integration.payment.adapter.out.gateway.fonepay.FonepayQrHelper;
import com.erpai.integration.payment.adapter.out.gateway.khalti.KhaltiPaymentAdapter;
import com.erpai.integration.payment.application.PaymentProviderStrategy;
import com.erpai.integration.payment.domain.PaymentTransaction;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PaymentGatewayAdaptersTest {

    private AesGcmCryptoAdapter cryptoAdapter;
    private MockRestServiceServer server;
    private RestClient restClient;

    @BeforeEach
    void setUp() {
        cryptoAdapter = new AesGcmCryptoAdapter("TestGatewaySecretKey123456789012");
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        restClient = builder.build();
    }

    @Test
    void esewa_initiateSignsPayload_verifySuccessAndRejectsAmountMismatch() {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setProvider(PaymentProviderType.ESEWA);
        cfg.setMode(PaymentMode.SANDBOX);
        cfg.setQrMode(PaymentQrMode.DYNAMIC_API);
        cfg.setMerchantCode("EPAYTEST");
        cfg.setEncryptedSecretKey(cryptoAdapter.encrypt("8gBm/:&EnhH.1/q"));

        PaymentTransaction tx = new PaymentTransaction();
        tx.setInternalRef("PAY-ESEWA-1");
        tx.setAmount(new BigDecimal("100.00"));
        tx.setRawRequestSanitized(
                "{\"returnUrl\":\"https://api-staging.kodbiz.com/api/v1/integration/payments/webhooks/esewa?foo=bar\","
                        + "\"failureUrl\":\"https://api-staging.kodbiz.com/api/v1/integration/payments/webhooks/esewa/failed?status=FAILED\"}");

        EsewaPaymentAdapter adapter = new EsewaPaymentAdapter(restClient, cryptoAdapter);
        PaymentProviderStrategy.ProviderCallResult init = adapter.initiate(cfg, tx);

        assertThat(init.status()).isEqualTo(PaymentStatus.PENDING);
        assertThat(init.redirectUrl()).isEqualTo("https://rc-epay.esewa.com.np/api/epay/main/v2/form");
        assertThat(init.formFields()).isNotNull();
        assertThat(init.formFields()).containsEntry("amount", "100.00");
        assertThat(init.formFields()).containsEntry("tax_amount", "0");
        assertThat(init.formFields()).containsEntry("total_amount", "100.00");
        assertThat(init.formFields()).containsEntry("transaction_uuid", "PAY-ESEWA-1");
        assertThat(init.formFields()).containsEntry("product_code", "EPAYTEST");
        assertThat(init.formFields()).containsEntry("product_service_charge", "0");
        assertThat(init.formFields()).containsEntry("product_delivery_charge", "0");
        assertThat(init.formFields().get("success_url"))
                .isEqualTo("https://api-staging.kodbiz.com/api/v1/integration/payments/webhooks/esewa")
                .doesNotContain("?");
        assertThat(init.formFields().get("failure_url"))
                .isEqualTo("https://api-staging.kodbiz.com/api/v1/integration/payments/webhooks/esewa/failed")
                .doesNotContain("?");
        String expectedSig = EsewaSignatureHelper.signPaymentRequest(
                new BigDecimal("100.00"), "PAY-ESEWA-1", "EPAYTEST", "8gBm/:&EnhH.1/q");
        assertThat(init.formFields()).containsEntry("signature", expectedSig);
        assertThat(EsewaSignatureHelper.verifySignedFields(
                Map.of("total_amount", "100.00", "transaction_uuid", "PAY-ESEWA-1", "product_code", "EPAYTEST"),
                "total_amount,transaction_uuid,product_code",
                expectedSig,
                "8gBm/:&EnhH.1/q")).isTrue();

        server.expect(requestTo(containsString("https://rc.esewa.com.np/api/epay/transaction/status/")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"status\":\"COMPLETE\",\"total_amount\":100.0,\"ref_id\":\"ESW-999\"}",
                        MediaType.APPLICATION_JSON));

        PaymentProviderStrategy.ProviderCallResult verified = adapter.verify(cfg, tx, Map.of());
        assertThat(verified.status()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(verified.providerRef()).isEqualTo("ESW-999");

        server.reset();
        server.expect(requestTo(containsString("https://rc.esewa.com.np/api/epay/transaction/status/")))
                .andRespond(withSuccess("{\"status\":\"COMPLETE\",\"total_amount\":50.0,\"ref_id\":\"ESW-TAMPER\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> adapter.verify(cfg, tx, Map.of()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("amount mismatch");

        // Live mode switches both POST form action URL and status check URL to epay.esewa.com.np
        cfg.setMode(PaymentMode.LIVE);
        PaymentProviderStrategy.ProviderCallResult liveInit = adapter.initiate(cfg, tx);
        assertThat(liveInit.redirectUrl()).isEqualTo("https://epay.esewa.com.np/api/epay/main/v2/form");
        server.reset();
        server.expect(requestTo(containsString("https://epay.esewa.com.np/api/epay/transaction/status/")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"status\":\"COMPLETE\",\"total_amount\":100.0,\"ref_id\":\"ESW-LIVE-1\"}",
                        MediaType.APPLICATION_JSON));
        assertThat(adapter.verify(cfg, tx, Map.of()).providerRef()).isEqualTo("ESW-LIVE-1");
        server.verify();
    }

    @Test
    void khalti_initiatePaisa_verifySuccessAndRejectsAmountMismatch() {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setProvider(PaymentProviderType.KHALTI);
        cfg.setMode(PaymentMode.SANDBOX);
        cfg.setQrMode(PaymentQrMode.DYNAMIC_API);
        cfg.setEncryptedSecretKey(cryptoAdapter.encrypt("test_secret_key_abc"));

        PaymentTransaction tx = new PaymentTransaction();
        tx.setInternalRef("PAY-KHALTI-1");
        tx.setAmount(new BigDecimal("250.50"));
        tx.setRawRequestSanitized(
                "{\"returnUrl\":\"https://api-staging.kodbiz.com/api/v1/integration/payments/webhooks/khalti\","
                        + "\"description\":\"POS Table 4 Bill\"}");

        KhaltiPaymentAdapter adapter = new KhaltiPaymentAdapter(restClient, cryptoAdapter);

        server.expect(requestTo("https://dev.khalti.com/api/v2/epayment/initiate/"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Key test_secret_key_abc"))
                .andExpect(jsonPath("$.amount").value(25050))
                .andExpect(jsonPath("$.purchase_order_id").value("PAY-KHALTI-1"))
                .andExpect(jsonPath("$.return_url").value("https://api-staging.kodbiz.com/api/v1/integration/payments/webhooks/khalti"))
                .andExpect(jsonPath("$.website_url").value("https://api-staging.kodbiz.com"))
                .andExpect(jsonPath("$.purchase_order_name").value("POS Table 4 Bill"))
                .andRespond(withSuccess("{\"pidx\":\"PIDX-123\",\"payment_url\":\"https://test-pay.khalti.com/?pidx=PIDX-123\"}",
                        MediaType.APPLICATION_JSON));

        PaymentProviderStrategy.ProviderCallResult init = adapter.initiate(cfg, tx);
        assertThat(init.providerRef()).isEqualTo("PIDX-123");
        assertThat(init.redirectUrl()).isEqualTo("https://test-pay.khalti.com/?pidx=PIDX-123");

        // Enforce 1000 paisa (NPR 10) minimum
        PaymentTransaction tinyTx = new PaymentTransaction();
        tinyTx.setInternalRef("PAY-KHALTI-TINY");
        tinyTx.setAmount(new BigDecimal("5.00"));
        assertThatThrownBy(() -> adapter.initiate(cfg, tinyTx))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("1000 paisa");

        server.reset();
        server.expect(requestTo("https://dev.khalti.com/api/v2/epayment/lookup/"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Key test_secret_key_abc"))
                .andRespond(withSuccess("{\"pidx\":\"PIDX-123\",\"total_amount\":25050,\"status\":\"Completed\",\"refunded\":false,\"transaction_id\":\"KHL-888\"}",
                        MediaType.APPLICATION_JSON));

        PaymentProviderStrategy.ProviderCallResult ok = adapter.verify(cfg, tx, Map.of("pidx", "PIDX-123"));
        assertThat(ok.status()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(ok.providerRef()).isEqualTo("KHL-888");

        // Refunded=true, Expired, User canceled, Refunded -> FAILED (not paid)
        server.reset();
        server.expect(requestTo("https://dev.khalti.com/api/v2/epayment/lookup/"))
                .andRespond(withSuccess("{\"pidx\":\"PIDX-123\",\"total_amount\":25050,\"status\":\"Completed\",\"refunded\":true,\"transaction_id\":\"KHL-888\"}",
                        MediaType.APPLICATION_JSON));
        assertThat(adapter.verify(cfg, tx, Map.of("pidx", "PIDX-123")).status()).isEqualTo(PaymentStatus.FAILED);

        server.reset();
        server.expect(requestTo("https://dev.khalti.com/api/v2/epayment/lookup/"))
                .andRespond(withSuccess("{\"pidx\":\"PIDX-123\",\"total_amount\":25050,\"status\":\"User canceled\",\"refunded\":false}",
                        MediaType.APPLICATION_JSON));
        assertThat(adapter.verify(cfg, tx, Map.of("pidx", "PIDX-123")).status()).isEqualTo(PaymentStatus.FAILED);

        server.reset();
        server.expect(requestTo("https://dev.khalti.com/api/v2/epayment/lookup/"))
                .andRespond(withSuccess("{\"pidx\":\"PIDX-123\",\"total_amount\":1000,\"status\":\"Completed\",\"refunded\":false}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> adapter.verify(cfg, tx, Map.of("pidx", "PIDX-123")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("amount mismatch");

        // Live mode switches to khalti.com/api/v2/
        cfg.setMode(PaymentMode.LIVE);
        server.reset();
        server.expect(requestTo("https://khalti.com/api/v2/epayment/initiate/"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"pidx\":\"PIDX-LIVE-1\",\"payment_url\":\"https://pay.khalti.com/?pidx=PIDX-LIVE-1\"}",
                        MediaType.APPLICATION_JSON));
        assertThat(adapter.initiate(cfg, tx).providerRef()).isEqualTo("PIDX-LIVE-1");

        server.reset();
        server.expect(requestTo("https://khalti.com/api/v2/epayment/lookup/"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"pidx\":\"PIDX-LIVE-1\",\"total_amount\":25050,\"status\":\"Completed\",\"refunded\":false,\"transaction_id\":\"KHL-LIVE\"}",
                        MediaType.APPLICATION_JSON));
        assertThat(adapter.verify(cfg, tx, Map.of("pidx", "PIDX-LIVE-1")).status()).isEqualTo(PaymentStatus.CONFIRMED);
    }

    @Test
    void fonepay_dynamicQrAndStaticQr_andAmountMismatch() {
        TenantPaymentConfig dynamicCfg = new TenantPaymentConfig();
        dynamicCfg.setProvider(PaymentProviderType.FONEPAY);
        dynamicCfg.setMode(PaymentMode.SANDBOX);
        dynamicCfg.setQrMode(PaymentQrMode.DYNAMIC_API);
        dynamicCfg.setMerchantCode("FP-MERCH-1");
        dynamicCfg.setTerminalId("TERM-1");
        dynamicCfg.setApiUsername("fp_user");
        dynamicCfg.setEncryptedSecretKey(cryptoAdapter.encrypt("fp_hmac_secret"));

        PaymentTransaction tx = new PaymentTransaction();
        tx.setInternalRef("PAY-FP-1");
        tx.setAmount(new BigDecimal("500.00"));

        FonepayPaymentAdapter adapter = new FonepayPaymentAdapter(restClient, cryptoAdapter);

        server.expect(requestTo(containsString("thirdPartyDynamicQrDownload")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.prn").value("PAY-FP-1"))
                .andExpect(jsonPath("$.amount").value("500.00"))
                .andRespond(withSuccess("{\"qrMessage\":\"0002010102122937...\",\"qrId\":\"QR-55\"}",
                        MediaType.APPLICATION_JSON));

        Instant before = Instant.now();
        PaymentProviderStrategy.ProviderCallResult dynInit = adapter.initiate(dynamicCfg, tx);
        assertThat(dynInit.qrPayload()).isEqualTo("0002010102122937...");
        assertThat(dynInit.expiresAt()).isAfter(before.plusSeconds(240)).isBefore(before.plusSeconds(360));

        String cbSig = FonepayQrHelper.computeHmacHex("PAY-FP-1,500.00,TRACE-1", "fp_hmac_secret");
        server.reset();
        server.expect(requestTo(containsString("thirdPartyDynamicQrGetStatus")))
                .andRespond(withSuccess("{\"paymentStatus\":\"success\",\"amount\":400.00,\"traceId\":\"TRACE-1\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> adapter.verify(dynamicCfg, tx,
                Map.of("prn", "PAY-FP-1", "amount", "500.00", "traceId", "TRACE-1", "dataValidation", cbSig)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("amount mismatch");

        TenantPaymentConfig staticCfg = new TenantPaymentConfig();
        staticCfg.setProvider(PaymentProviderType.FONEPAY);
        staticCfg.setQrMode(PaymentQrMode.STATIC_QR);
        staticCfg.setStaticQrPayload("STATIC-NPQR-PAYLOAD");

        PaymentProviderStrategy.ProviderCallResult staticInit = adapter.initiate(staticCfg, tx);
        assertThat(staticInit.qrPayload()).isEqualTo("STATIC-NPQR-PAYLOAD");

        PaymentProviderStrategy.ProviderCallResult staticVerified =
                adapter.verify(staticCfg, tx, Map.of("traceId", "MANUAL-TRACE-77"));
        assertThat(staticVerified.status()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(staticVerified.providerRef()).isEqualTo("MANUAL-TRACE-77");
    }

    @Test
    void bankTransfer_initiateAndManualReferenceVerification() {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setProvider(PaymentProviderType.BANK_TRANSFER);
        cfg.setQrMode(PaymentQrMode.NOT_APPLICABLE);
        cfg.setBankName("Nabil Bank Ltd.");
        cfg.setBankAccountName("Himalayan Foods Pvt. Ltd.");
        cfg.setBankAccountNumber("019001234567");
        cfg.setStaticQrPayload("BANK-QR-01");

        PaymentTransaction tx = new PaymentTransaction();
        tx.setInternalRef("PAY-BANK-1");
        tx.setAmount(new BigDecimal("1000.00"));

        BankTransferAdapter adapter = new BankTransferAdapter();
        PaymentProviderStrategy.ProviderCallResult init = adapter.initiate(cfg, tx);
        assertThat(init.status()).isEqualTo(PaymentStatus.PENDING);
        assertThat(init.sanitizedResponse()).contains("Nabil Bank Ltd.").contains("019001234567");
        assertThat(init.qrPayload()).isEqualTo("BANK-QR-01");

        assertThatThrownBy(() -> adapter.verify(cfg, tx, Map.of()))
                .isInstanceOf(ValidationException.class);

        assertThatThrownBy(() -> adapter.verify(cfg, tx, Map.of("reference", "NBL-1", "amount", "500.00")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("amount mismatch");

        PaymentProviderStrategy.ProviderCallResult ok =
                adapter.verify(cfg, tx, Map.of("reference", "NBL-TXN-2026-01", "amount", "1000.00"));
        assertThat(ok.status()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(ok.providerRef()).isEqualTo("NBL-TXN-2026-01");
    }
}
