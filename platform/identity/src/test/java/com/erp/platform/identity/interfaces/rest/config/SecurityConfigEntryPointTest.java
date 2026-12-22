package com.erp.platform.identity.interfaces.rest.config;

import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.interfaces.rest.filter.JwtAuthenticationFilter;
import com.erp.platform.identity.interfaces.rest.filter.RateLimitFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = SecurityConfigEntryPointTest.TestConfig.class)
class SecurityConfigEntryPointTest {

    @Configuration
    @EnableWebMvc
    @Import(SecurityConfig.class)
    static class TestConfig {
        @Bean
        JwtService jwtService() {
            JwtService mock = mock(JwtService.class);
            when(mock.parseAccessToken(anyString())).thenThrow(new IllegalArgumentException("Invalid or expired JWT"));
            return mock;
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter(JwtService jwtService) {
            return new JwtAuthenticationFilter(jwtService);
        }

        @Bean
        RateLimitFilter rateLimitFilter() {
            return new RateLimitFilter();
        }

        @Bean
        ObjectMapper objectMapper() {
            ObjectMapper mapper = new ObjectMapper();
            mapper.findAndRegisterModules();
            return mapper;
        }

        @RestController
        static class ProbeCompaniesController {
            @GetMapping("/api/v1/identity/companies")
            String list() {
                return "[]";
            }
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy springSecurityFilterChain;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    @DisplayName("Missing Authorization header on /api/v1/identity/companies returns 401 UNAUTHORIZED (not 403)")
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/identity/companies"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("Invalid/stale Bearer token on /api/v1/identity/companies returns 401 UNAUTHORIZED (not 403)")
    void invalidBearerTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/identity/companies")
                        .header("Authorization", "Bearer stale.invalid.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
