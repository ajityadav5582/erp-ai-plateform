package com.erp.business.inventory.brands;

import com.erp.business.inventory.brands.dto.BrandResponse;
import com.erp.business.inventory.brands.dto.CreateBrandRequest;
import com.erp.business.inventory.brands.dto.UpdateBrandRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface BrandService {
    BrandResponse createBrand(Long tenantId, Long companyId, CreateBrandRequest request);
    BrandResponse getBrandById(Long tenantId, Long companyId, Long id);
    Page<BrandResponse> getBrands(Long tenantId, Long companyId, Pageable pageable);
    List<BrandResponse> getActiveBrands(Long tenantId, Long companyId);
    BrandResponse updateBrand(Long tenantId, Long companyId, Long id, UpdateBrandRequest request);
    void deleteBrand(Long tenantId, Long companyId, Long id);
}

