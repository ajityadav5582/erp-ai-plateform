package com.erpai.integration.payment;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.shared.payment.*;
import com.erpai.integration.ird.config.IntegrationAccessGuard;
import com.erpai.integration.payment.adapter.in.web.PaymentConfigController;
import com.erpai.integration.payment.adapter.in.web.PaymentController;
import com.erpai.integration.payment.application.PaymentConfigService;
import com.erpai.integration.payment.application.PaymentOrchestrationService;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private PaymentConfigService configService;

    @Mock
    private PaymentOrchestrationService orchestrationService;

    @Mock
    private IntegrationAccessGuard accessGuard;

    @Mock
    private BusinessContextAccessor context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        PaymentConfigController configController =
                new PaymentConfigController(configService, orchestrationService, accessGuard, context);
        PaymentController paymentController =
                new PaymentController(orchestrationService, accessGuard, context);
        mockMvc = MockMvcBuilders.standaloneSetup(configController, paymentController).build();
    }

    @Test
    void smokeTest_createsTenRupeeAdminSmokeTestIntent() throws Exception {
        TenantPaymentConfig cfg = new TenantPaymentConfig();
        cfg.setId(9L);
        cfg.setTenantId(1L);
        cfg.setCompanyId(10L);
        cfg.setBranchId(5L);
        cfg.setProvider(PaymentProviderType.ESEWA);

        when(accessGuard.resolveTenantId(null)).thenReturn(1L);
        when(accessGuard.requireAuthorizedCompanyId(10L)).thenReturn(10L);
        when(context.getUserId()).thenReturn("admin-1");
        when(configService.getRequiredConfig(1L, 10L, 9L)).thenReturn(cfg);
        when(orchestrationService.initiatePayment(any())).thenReturn(new PaymentIntentResponse(
                100L, "PAY-SMOKE1", "SMOKE-REF", PaymentProviderType.ESEWA, PaymentMode.SANDBOX,
                PaymentQrMode.DYNAMIC_API, PaymentStatus.PENDING, new BigDecimal("10.00"), "NPR",
                null, "https://rc-epay.esewa.com.np", null, null, null, 1021L, Instant.now()));

        mockMvc.perform(post("/api/v1/integration/payments/config/9/smoke-test")
                        .param("companyId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.internalRef").value("PAY-SMOKE1"))
                .andExpect(jsonPath("$.amount").value(10.00));

        ArgumentCaptor<PaymentIntentRequest> reqCaptor = ArgumentCaptor.forClass(PaymentIntentRequest.class);
        verify(orchestrationService).initiatePayment(reqCaptor.capture());
        assertThat(reqCaptor.getValue().sourceType()).isEqualTo(PaymentSourceType.ADMIN_SMOKE_TEST);
        assertThat(reqCaptor.getValue().amount()).isEqualByComparingTo("10.00");
    }

    @Test
    void enabledRoute_doesNotCollideWithInternalRefStatusRoute() throws Exception {
        when(accessGuard.resolveTenantId(null)).thenReturn(1L);
        when(context.getCompanyId()).thenReturn(10L);
        when(accessGuard.requireAuthorizedCompanyId(10L)).thenReturn(10L);
        when(orchestrationService.getEnabledProvidersForBranch(1L, 10L, 5L))
                .thenReturn(List.of(new EnabledPaymentProviderSummary(
                        PaymentProviderType.ESEWA, PaymentMode.SANDBOX, PaymentQrMode.DYNAMIC_API,
                        null, null, null, null, 1021L)));
        when(orchestrationService.getStatus(1L, 10L, "PAY-123"))
                .thenReturn(new PaymentStatusResponse(
                        1L, "PAY-123", "EXT-1", PaymentProviderType.ESEWA,
                        PaymentSourceType.POS_ORDER, 99L, PaymentStatus.CONFIRMED,
                        new BigDecimal("500.00"), "NPR", 1021L, Instant.now(), null));

        mockMvc.perform(get("/api/v1/integration/payments/enabled")
                        .param("branchId", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].provider").value("ESEWA"));

        mockMvc.perform(get("/api/v1/integration/payments/PAY-123/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void recheckRoute_callsOrchestrationRecheckAndReturnsStatus() throws Exception {
        when(accessGuard.resolveTenantId(null)).thenReturn(1L);
        when(context.getCompanyId()).thenReturn(10L);
        when(accessGuard.requireAuthorizedCompanyId(10L)).thenReturn(10L);
        when(context.getUserId()).thenReturn("cashier-1");
        when(orchestrationService.recheckPayment(1L, 10L, "PAY-123", "cashier-1"))
                .thenReturn(new PaymentStatusResponse(
                        1L, "PAY-123", "EXT-9", PaymentProviderType.KHALTI,
                        PaymentSourceType.POS_ORDER, 99L, PaymentStatus.CONFIRMED,
                        new BigDecimal("500.00"), "NPR", 1021L, Instant.now(), null));

        mockMvc.perform(post("/api/v1/integration/payments/PAY-123/recheck"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.internalRef").value("PAY-123"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        verify(orchestrationService).recheckPayment(1L, 10L, "PAY-123", "cashier-1");
    }
}
