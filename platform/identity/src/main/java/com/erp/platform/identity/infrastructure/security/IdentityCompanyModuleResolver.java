package com.erp.platform.identity.infrastructure.security;

import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.authorization.CompanyModuleResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Resolves module subscription status using the Company aggregate in the Identity context.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class IdentityCompanyModuleResolver implements CompanyModuleResolver {

    private final CompanyRepository companyRepository;

    @Override
    public boolean isModuleEnabled(Long tenantId, Long companyId, String moduleName) {
        if (tenantId == null || companyId == null || moduleName == null) {
            return true;
        }
        Optional<Company> companyOpt = companyRepository.findByTenantIdAndId(tenantId, companyId);
        if (companyOpt.isEmpty()) {
            return false;
        }
        return companyOpt.get().isModuleEnabled(moduleName);
    }
}

