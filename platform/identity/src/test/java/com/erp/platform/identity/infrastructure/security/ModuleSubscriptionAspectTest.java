package com.erp.platform.identity.infrastructure.security;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.aspect.ModuleSubscriptionAspect;
import com.erp.platform.security.authorization.CompanyModuleResolver;
import com.erp.platform.security.context.SecurityContext;
import com.erp.platform.security.principal.TenantPrincipal;
import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.annotation.Annotation;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModuleSubscriptionAspectTest {

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private SecurityContext securityContext;

    @Mock
    private JoinPoint joinPoint;

    private IdentityCompanyModuleResolver moduleResolver;
    private ModuleSubscriptionAspect aspect;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        moduleResolver = new IdentityCompanyModuleResolver(companyRepository);
        ObjectProvider<CompanyModuleResolver> provider = mock(ObjectProvider.class);
        lenient().when(provider.getIfAvailable()).thenReturn(moduleResolver);

        aspect = new ModuleSubscriptionAspect(provider, securityContext);
        RequestContext.setCompanyId(String.valueOf(companyId));
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    private RequiresModule createAnnotation(String... modules) {
        return new RequiresModule() {
            @Override
            public Class<? extends Annotation> annotationType() {
                return RequiresModule.class;
            }

            @Override
            public String[] value() {
                return modules;
            }
        };
    }

    @Test
    @DisplayName("IdentityCompanyModuleResolver checks company enabled modules")
    void resolver_checksCompanyModules() {
        Company company = Company.create(tenantId, "TEST", "Test Co");
        ReflectionTestUtils.setField(company, "enabledModules", "FINANCE,SALES,INVENTORY");
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        assertTrue(moduleResolver.isModuleEnabled(tenantId, companyId, "FINANCE"));
        assertTrue(moduleResolver.isModuleEnabled(tenantId, companyId, "SALES"));
        assertFalse(moduleResolver.isModuleEnabled(tenantId, companyId, "POS"));
    }

    @Test
    @DisplayName("Aspect allows access when required module is subscribed")
    void aspect_allowsSubscribedModule() {
        when(securityContext.getTenantPrincipal()).thenReturn(TenantPrincipal.of(tenantId, null, null));
        Company company = Company.create(tenantId, "TEST", "Test Co");
        ReflectionTestUtils.setField(company, "enabledModules", "FINANCE,POS");
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        RequiresModule annotation = createAnnotation("POS");

        assertDoesNotThrow(() -> aspect.checkMethodModule(joinPoint, annotation));
    }

    @Test
    @DisplayName("Aspect denies access with AccessDeniedException when module is not subscribed")
    void aspect_deniesUnsubscribedModule() {
        when(securityContext.getTenantPrincipal()).thenReturn(TenantPrincipal.of(tenantId, null, null));
        Company company = Company.create(tenantId, "TEST", "Test Co");
        // Company has only FINANCE, no POS
        ReflectionTestUtils.setField(company, "enabledModules", "FINANCE");
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        RequiresModule annotation = createAnnotation("POS");

        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () ->
                aspect.checkMethodModule(joinPoint, annotation));

        assertTrue(ex.getMessage().contains("has not subscribed to module(s) [POS]"));
        assertTrue(ex.getMessage().contains("मोड्युल सुचारु गर्न"));
    }
}
