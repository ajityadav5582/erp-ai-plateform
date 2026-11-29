package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.ItemBarcode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ItemBarcodeRepository extends JpaRepository<ItemBarcode, Long> {

    Optional<ItemBarcode> findByTenantIdAndCompanyIdAndBarcode(Long tenantId, Long companyId, String barcode);

    List<ItemBarcode> findByTenantIdAndCompanyIdAndItemId(Long tenantId, Long companyId, Long itemId);

    boolean existsByTenantIdAndCompanyIdAndBarcode(Long tenantId, Long companyId, String barcode);

    void deleteByTenantIdAndCompanyIdAndItemId(Long tenantId, Long companyId, Long itemId);
}

