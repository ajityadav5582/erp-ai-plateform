package com.erp.business.finance.infrastructure.persistence;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountRootType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {

    List<Account> findByTenantIdAndCompanyIdOrderByCodeAsc(Long tenantId, Long companyId);

    Optional<Account> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<Account> findByTenantIdAndCompanyIdAndCode(Long tenantId, Long companyId, String code);

    List<Account> findByTenantIdAndCompanyIdAndRootTypeOrderByCodeAsc(Long tenantId, Long companyId, AccountRootType rootType);

    List<Account> findByTenantIdAndCompanyIdAndAccountGroupIdOrderByCodeAsc(Long tenantId, Long companyId, Long accountGroupId);

    @Query("SELECT a FROM Account a WHERE a.tenantId = :tenantId AND a.companyId = :companyId AND a.isBankOrCash = true ORDER BY a.code ASC")
    List<Account> findByTenantIdAndCompanyIdAndIsBankOrCashTrueOrderByCodeAsc(@Param("tenantId") Long tenantId, @Param("companyId") Long companyId);

    @Query("SELECT a FROM Account a WHERE a.tenantId = :tenantId AND a.companyId = :companyId AND a.branchId = :branchId AND a.isBankOrCash = true AND a.isActive = true")
    Optional<Account> findFirstByTenantIdAndCompanyIdAndBranchIdAndIsBankOrCashTrueAndIsActiveTrue(@Param("tenantId") Long tenantId, @Param("companyId") Long companyId, @Param("branchId") Long branchId);

    List<Account> findByTenantIdAndCompanyIdAndBranchIdOrderByCodeAsc(Long tenantId, Long companyId, Long branchId);

    List<Account> findByTenantIdAndCompanyIdAndClassificationOrderByCodeAsc(Long tenantId, Long companyId, AccountClassification classification);

    Optional<Account> findFirstByTenantIdAndCompanyIdAndClassification(Long tenantId, Long companyId, AccountClassification classification);

    Optional<Account> findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(Long tenantId, Long companyId, AccountClassification classification);

    boolean existsByTenantIdAndCompanyIdAndCode(Long tenantId, Long companyId, String code);
}

