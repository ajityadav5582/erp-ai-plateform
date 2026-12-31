package com.erp.platform.monolith;

import com.erp.business.inventory.brands.exception.BrandNotFoundException;
import com.erp.business.inventory.brands.exception.DuplicateBrandNameException;
import com.erp.business.inventory.stock.InsufficientStockException;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.data.audit.AuditingConfig;
import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.exception.DepartmentNotFoundException;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.tenant.domain.TenantNotFoundException;
import com.erp.platform.tenant.domain.exception.TenantOperationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = ErpMonolithApplication.class)
@ActiveProfiles("test")
@Import(MonolithSecurityAndExceptionRegressionTest.ExceptionProbeController.class)
class MonolithSecurityAndExceptionRegressionTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private FilterChainProxy filterChainProxy;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AuditingConfig auditingConfig;

    @Autowired
    private CompanyRepository companyRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("Every ERP/Integration controller path is covered by a SecurityFilterChain")
    void allControllerEndpointsAreMatchedBySecurityFilterChain() {
        List<SecurityFilterChain> chains = filterChainProxy.getFilterChains();
        List<String> uncovered = new ArrayList<>();

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            String packageName = entry.getValue().getBeanType().getPackageName();
            if (!packageName.startsWith("com.erp.") && !packageName.startsWith("com.erpai.")) {
                continue;
            }
            Set<String> patterns = entry.getKey().getPatternValues();
            for (String pattern : patterns) {
                String samplePath = pattern.replaceAll("\\{[^/]+}", "1");
                MockHttpServletRequest req = new MockHttpServletRequest("GET", samplePath);
                req.setServletPath(samplePath);
                boolean matched = chains.stream().anyMatch(chain -> chain.matches(req));
                if (!matched) {
                    uncovered.add(entry.getValue().getBeanType().getSimpleName() + ": " + pattern);
                }
            }
        }

        assertThat(uncovered)
                .as("Controllers without matching SecurityFilterChain")
                .isEmpty();
    }

    @Test
    @DisplayName("Integration endpoints reject unauthenticated callers and cross-tenant/cross-company access")
    void integrationEndpointsEnforceAuthTenantAndCompanyScope() throws Exception {
        mockMvc.perform(get("/api/v1/integration/ird/companies/1/sync-status"))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(get("/api/v1/ird/company-config").param("companyId", "1"))
                .andExpect(status().is4xxClientError());

        String cashierToken = jwtService.generateAccessToken(
                "9001",
                10L,
                "cashier",
                "cashier@example.com",
                "Cashier User",
                List.of("CASHIER"),
                List.of());

        // Non-admin without COMPANY_VIEW permission blocked with 403
        mockMvc.perform(get("/api/v1/ird/company-config")
                        .param("companyId", "1")
                        .header("Authorization", "Bearer " + cashierToken)
                        .header("X-Company-Id", "1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        String tenantAdminToken = jwtService.generateAccessToken(
                "9002",
                10L,
                "admin",
                "admin@example.com",
                "Tenant Admin",
                List.of("TENANT_ADMIN"),
                List.of());

        // Even an admin passing another tenant's tenantId query param is blocked with 403
        mockMvc.perform(get("/api/v1/ird/company-config")
                        .param("tenantId", "99")
                        .param("companyId", "1")
                        .header("Authorization", "Bearer " + tenantAdminToken)
                        .header("X-Company-Id", "1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Admin accessing their own tenant's companies (multi-company drawer workflow) succeeds
        mockMvc.perform(get("/api/v1/integration/ird/companies/1/sync-status")
                        .header("Authorization", "Bearer " + tenantAdminToken)
                        .header("X-Company-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCount").isNumber());

        mockMvc.perform(get("/api/v1/integration/ird/companies/2/sync-status")
                        .header("Authorization", "Bearer " + tenantAdminToken)
                        .header("X-Company-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCount").isNumber());

        // Non-admin without EMPLOYEE_CREATE is blocked with 403 naming EMPLOYEE_CREATE
        Company hrCompany;
        TenantContext.setTenantId("10");
        try {
            hrCompany = companyRepository.save(Company.create(
                    10L, "HRREG" + (System.nanoTime() % 1_000_000), "Test HR Company"));
        } finally {
            TenantContext.clear();
        }
        String companyIdHeader = String.valueOf(hrCompany.getId());
        String validEmployeeJson = """
                {
                  "employeeCode": "EMP-T01",
                  "fullName": "Test Employee",
                  "joinDate": "2026-01-01",
                  "baseMonthlySalary": 25000
                }
                """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/hr/employees")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(validEmployeeJson)
                        .header("Authorization", "Bearer " + cashierToken)
                        .header("X-Company-Id", companyIdHeader))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("EMPLOYEE_CREATE")));

        // TENANT_ADMIN passes @RequiresPermission("EMPLOYEE_CREATE") & @RequiresModule("HR") cleanly
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/hr/employees")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(validEmployeeJson)
                        .header("Authorization", "Bearer " + tenantAdminToken)
                        .header("X-Company-Id", companyIdHeader))
                .andExpect(status().is(not(403)));

        // Company without HR enabled returns 403 naming [HR], never misleading role refusal
        Company financeOnlyCompany;
        TenantContext.setTenantId("10");
        try {
            financeOnlyCompany = companyRepository.save(Company.create(
                    10L, "FINONLY" + (System.nanoTime() % 1_000_000), "Finance Only Co")
                    .toBuilder()
                    .enabledModules("FINANCE")
                    .build());
        } finally {
            TenantContext.clear();
        }
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/hr/employees")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(validEmployeeJson)
                        .header("Authorization", "Bearer " + tenantAdminToken)
                        .header("X-Company-Id", String.valueOf(financeOnlyCompany.getId())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("[HR]")));
    }

    @Test
    @DisplayName("Monolith advices resolve TenantOperation, NotFound, InsufficientStock, IllegalState, and sanitized 500 without conflict")
    void monolithExceptionHandlersPreserveAllMappings() throws Exception {
        String token = jwtService.generateAccessToken(
                "admin-1",
                10L,
                "admin",
                "admin@example.com",
                "Admin User",
                List.of("TENANT_ADMIN"),
                List.of());

        mockMvc.perform(get("/api/v1/identity/test-errors/tenant-op")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TENANT_OPERATION_CONFLICT"));

        mockMvc.perform(get("/api/v1/identity/test-errors/not-found")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(get("/api/v1/identity/test-errors/insufficient-stock")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.message").value(containsString("SKU-1")));

        mockMvc.perform(get("/api/v1/identity/test-errors/illegal-state")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));

        mockMvc.perform(get("/api/v1/identity/test-errors/unexpected")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value(not(containsString("secret-internal-db"))));

        mockMvc.perform(get("/api/v1/identity/test-errors/brand-not-found")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BRAND_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/identity/test-errors/duplicate-brand")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_BRAND_NAME"));

        mockMvc.perform(get("/api/v1/identity/test-errors/tenant-not-found")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/identity/test-errors/department-not-found")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_NOT_FOUND"));
    }

    @Test
    @DisplayName("AuditingConfig attributes tenant when userId is absent and no runtime config uses ddl-auto update")
    void auditingFallbackAndConfigGuardrailsHold() throws Exception {
        RequestContext.clear();
        TenantContext.setTenantId("42");
        try {
            assertThat(auditingConfig.getCurrentAuditor()).contains("tenant:42");
        } finally {
            TenantContext.clear();
            RequestContext.clear();
        }

        Path repoRoot = Path.of("").toAbsolutePath().getParent().getParent();
        List<String> unsafeConfigs = new ArrayList<>();
        for (String folder : List.of("platform", "business")) {
            Path root = repoRoot.resolve(folder);
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(root)) {
                List<Path> ymls = walk
                        .filter(Files::isRegularFile)
                        .filter(p -> p.toString().contains("/src/main/resources/"))
                        .filter(p -> p.getFileName().toString().startsWith("application")
                                && p.getFileName().toString().endsWith(".yml"))
                        .toList();
                for (Path yml : ymls) {
                    String content = Files.readString(yml);
                    if (content.contains("ddl-auto: update")) {
                        unsafeConfigs.add(repoRoot.relativize(yml).toString());
                    }
                }
            }
        }
        assertThat(unsafeConfigs)
                .as("Runtime YAML configs must never use ddl-auto: update")
                .isEmpty();
    }

    @RestController
    @RequestMapping("/api/v1/identity/test-errors")
    static class ExceptionProbeController {

        @GetMapping("/tenant-op")
        public void tenantOp() {
            throw new ProbeTenantOperationException("Tenant transition refused");
        }

        @GetMapping("/not-found")
        public void notFound() {
            throw new ResourceNotFoundException("PurchaseOrder", 999L);
        }

        @GetMapping("/insufficient-stock")
        public void insufficientStock() {
            throw new InsufficientStockException("SKU-1", "MAIN", new BigDecimal("5"), new BigDecimal("1"));
        }

        @GetMapping("/illegal-state")
        public void illegalState() {
            throw new IllegalStateException("Already posted");
        }

        @GetMapping("/unexpected")
        public void unexpected() {
            throw new RuntimeException("jdbc:postgresql://secret-internal-db:5432/prod failed");
        }

        @GetMapping("/brand-not-found")
        public void brandNotFound() {
            throw new BrandNotFoundException("Brand not found: 404");
        }

        @GetMapping("/duplicate-brand")
        public void duplicateBrand() {
            throw new DuplicateBrandNameException("Acme");
        }

        @GetMapping("/tenant-not-found")
        public void tenantNotFound() {
            throw new TenantNotFoundException(404L);
        }

        @GetMapping("/department-not-found")
        public void departmentNotFound() {
            throw new DepartmentNotFoundException("Department not found");
        }

        private static class ProbeTenantOperationException extends TenantOperationException {
            private static final long serialVersionUID = 1L;

            ProbeTenantOperationException(String message) {
                super(message);
            }
        }
    }
}
