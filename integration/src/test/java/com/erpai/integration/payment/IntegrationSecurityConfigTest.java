package com.erpai.integration.payment;

import com.erp.platform.security.filter.PlatformJwtAuthenticationFilter;
import com.erpai.integration.ird.config.IntegrationSecurityConfig;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.web.servlet.handler.HandlerMappingIntrospector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

@SpringJUnitConfig(classes = {IntegrationSecurityConfig.class, IntegrationSecurityConfigTest.TestConfig.class})
@WebAppConfiguration
class IntegrationSecurityConfigTest {

    @Autowired
    private SecurityFilterChain integrationSecurityFilterChain;

    @Test
    void securityChain_coversPaymentsAndPermitsOnlyWebhooks() throws Exception {
        MockHttpServletRequest webhookReq = new MockHttpServletRequest("POST", "/api/v1/integration/payments/webhooks/esewa");
        webhookReq.setServletPath("/api/v1/integration/payments/webhooks/esewa");
        assertThat(integrationSecurityFilterChain.matches(webhookReq)).isTrue();

        MockHttpServletResponse webhookRes = new MockHttpServletResponse();
        executeChain(webhookReq, webhookRes);
        assertThat(webhookRes.getStatus()).isEqualTo(200);

        MockHttpServletRequest configReq = new MockHttpServletRequest("GET", "/api/v1/integration/payments/config");
        configReq.setServletPath("/api/v1/integration/payments/config");
        assertThat(integrationSecurityFilterChain.matches(configReq)).isTrue();

        MockHttpServletResponse configRes = new MockHttpServletResponse();
        executeChain(configReq, configRes);
        assertThat(configRes.getStatus()).isIn(401, 403);

        MockHttpServletRequest initiateReq = new MockHttpServletRequest("POST", "/api/v1/integration/payments/initiate");
        initiateReq.setServletPath("/api/v1/integration/payments/initiate");
        assertThat(integrationSecurityFilterChain.matches(initiateReq)).isTrue();

        MockHttpServletResponse initiateRes = new MockHttpServletResponse();
        executeChain(initiateReq, initiateRes);
        assertThat(initiateRes.getStatus()).isIn(401, 403);
    }

    private void executeChain(MockHttpServletRequest req, MockHttpServletResponse res) throws Exception {
        MockFilterChain terminal = new MockFilterChain();
        var filters = integrationSecurityFilterChain.getFilters();
        FilterChain[] chainHolder = new FilterChain[1];
        chainHolder[0] = new FilterChain() {
            int idx = 0;

            @Override
            public void doFilter(jakarta.servlet.ServletRequest request, jakarta.servlet.ServletResponse response)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                if (idx < filters.size()) {
                    filters.get(idx++).doFilter(request, response, this);
                } else {
                    terminal.doFilter(request, response);
                }
            }
        };
        chainHolder[0].doFilter(req, res);
    }

    @Configuration
    static class TestConfig {
        @Bean
        PlatformJwtAuthenticationFilter platformJwtAuthenticationFilter() throws Exception {
            PlatformJwtAuthenticationFilter filter = mock(PlatformJwtAuthenticationFilter.class);
            doAnswer(inv -> {
                jakarta.servlet.ServletRequest req = inv.getArgument(0);
                jakarta.servlet.ServletResponse res = inv.getArgument(1);
                FilterChain chain = inv.getArgument(2);
                chain.doFilter(req, res);
                return null;
            }).when(filter).doFilter(any(), any(), any());
            return filter;
        }

        @Bean(name = "mvcHandlerMappingIntrospector")
        HandlerMappingIntrospector mvcHandlerMappingIntrospector() {
            return new HandlerMappingIntrospector();
        }
    }
}
