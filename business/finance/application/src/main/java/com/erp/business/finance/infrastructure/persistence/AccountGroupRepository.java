package com.erp.business.finance.infrastructure.persistence;

import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccountGroupRepository extends JpaRepository<AccountGroup, Long> {

    List<AccountGroup> findByTenantIdAndCompanyIdOrderByDisplayOrderAscCodeAsc(Long tenantId, Long companyId);

    List<AccountGroup> findByTenantIdAndCompanyIdAndParentIsNullOrderByDisplayOrderAscCodeAsc(Long tenantId, Long companyId);

    List<AccountGroup> findByTenantIdAndCompanyIdAndRootTypeOrderByDisplayOrderAscCodeAsc(Long tenantId, Long companyId, AccountRootType rootType);

    Optional<AccountGroup> findByTenantIdAndCompanyIdAndCode(Long tenantId, Long companyId, String code);

    Optional<AccountGroup> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    boolean existsByTenantIdAndCompanyIdAndCode(Long tenantId, Long companyId, String code);
}

