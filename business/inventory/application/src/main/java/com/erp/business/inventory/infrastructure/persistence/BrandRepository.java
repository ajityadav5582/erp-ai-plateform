package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.Brand;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BrandRepository extends JpaRepository<Brand, Long> {

    Optional<Brand> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<Brand> findByTenantIdAndCompanyIdAndName(Long tenantId, Long companyId, String name);

    Page<Brand> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    List<Brand> findByTenantIdAndCompanyIdAndIsActiveTrue(Long tenantId, Long companyId);

    boolean existsByTenantIdAndCompanyIdAndName(Long tenantId, Long companyId, String name);
}

