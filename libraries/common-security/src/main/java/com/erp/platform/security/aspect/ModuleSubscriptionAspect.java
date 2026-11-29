package com.erp.platform.security.aspect;

import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.authorization.CompanyModuleResolver;
import com.erp.platform.security.context.BusinessContext;
import com.erp.platform.security.context.SecurityContext;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Enforces company module subscription checks based on @RequiresModule annotations.
 *
 * <p>Reads the active tenantId and companyId from the request context and evaluates
 * whether the company has subscribed to at least one of the required modules.
 */
@Aspect
@Component
public class ModuleSubscriptionAspect {

    private final ObjectProvider<CompanyModuleResolver> resolverProvider;
    private final SecurityContext securityContext;

    public ModuleSubscriptionAspect(ObjectProvider<CompanyModuleResolver> resolverProvider,
                                  SecurityContext securityContext) {
        this.resolverProvider = resolverProvider;
        this.securityContext = securityContext;
    }

    @Before("@annotation(requiresModule)")
    public void checkMethodModule(JoinPoint joinPoint, RequiresModule requiresModule) {
        enforce(joinPoint, requiresModule);
    }

    @Before("@within(requiresModule) && !@annotation(com.erp.platform.security.annotation.RequiresModule)")
    public void checkClassModule(JoinPoint joinPoint, RequiresModule requiresModule) {
        enforce(joinPoint, requiresModule);
    }

    private void enforce(JoinPoint joinPoint, RequiresModule requiresModule) {
        CompanyModuleResolver resolver = resolverProvider.getIfAvailable();
        if (resolver == null) {
            return;
        }

        Long tenantId = null;
        if (securityContext.getTenantPrincipal() != null) {
            tenantId = securityContext.getTenantPrincipal().tenantId();
        } else if (securityContext.getCurrentUser() != null) {
            tenantId = securityContext.getCurrentUser().getTenantId();
        } else {
            String tidStr = com.erp.platform.common.context.RequestContext.getTenantId();
            if (tidStr != null && !tidStr.isBlank()) {
                try {
                    tenantId = Long.valueOf(tidStr);
                } catch (NumberFormatException ignored) {}
            }
        }
        Long companyId = BusinessContext.getCompanyId();

        if (tenantId == null || companyId == null) {
            // Cannot evaluate without company context; allow through or defer to permission checks
            return;
        }

        final Long resolvedTenantId = tenantId;
        String[] requiredModules = requiresModule.value();
        boolean anyEnabled = Arrays.stream(requiredModules)
                .map(String::trim)
                .map(String::toUpperCase)
                .anyMatch(mod -> resolver.isModuleEnabled(resolvedTenantId, companyId, mod));

        if (!anyEnabled) {
            throw new AccessDeniedException(String.format(
                    "Module subscription error: The active company has not subscribed to module(s) [%s]. " +
                    "कृपया यो मोड्युल सुचारु गर्न कम्पनी व्यवस्थापनमा सम्पर्क गर्नुहोस्।",
                    String.join(", ", requiredModules)));
        }
    }
}
