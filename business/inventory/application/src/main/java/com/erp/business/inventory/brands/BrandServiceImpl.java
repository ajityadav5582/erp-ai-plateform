package com.erp.business.inventory.brands;

import com.erp.business.inventory.brands.dto.BrandResponse;
import com.erp.business.inventory.brands.dto.CreateBrandRequest;
import com.erp.business.inventory.brands.dto.UpdateBrandRequest;
import com.erp.business.inventory.brands.exception.BrandNotFoundException;
import com.erp.business.inventory.brands.exception.DuplicateBrandNameException;
import com.erp.business.inventory.domain.Brand;
import com.erp.business.inventory.infrastructure.persistence.BrandRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BrandServiceImpl implements BrandService {

    private final BrandRepository brandRepository;

    @Override
    @Transactional
    public BrandResponse createBrand(Long tenantId, Long companyId, CreateBrandRequest request) {
        String trimmedName = request.name().trim();
        if (brandRepository.existsByTenantIdAndCompanyIdAndName(tenantId, companyId, trimmedName)) {
            throw new DuplicateBrandNameException(trimmedName);
        }

        Brand brand = Brand.create(
                tenantId,
                companyId,
                trimmedName,
                request.code(),
                request.description()
        );

        Brand saved = brandRepository.save(brand);
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public BrandResponse getBrandById(Long tenantId, Long companyId, Long id) {
        Brand brand = brandRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new BrandNotFoundException("Brand not found: " + id));
        return mapToResponse(brand);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BrandResponse> getBrands(Long tenantId, Long companyId, Pageable pageable) {
        return brandRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(this::mapToResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BrandResponse> getActiveBrands(Long tenantId, Long companyId) {
        return brandRepository.findByTenantIdAndCompanyIdAndIsActiveTrue(tenantId, companyId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional
    public BrandResponse updateBrand(Long tenantId, Long companyId, Long id, UpdateBrandRequest request) {
        Brand brand = brandRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new BrandNotFoundException("Brand not found: " + id));

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (!trimmedName.equalsIgnoreCase(brand.getName())
                    && brandRepository.existsByTenantIdAndCompanyIdAndName(tenantId, companyId, trimmedName)) {
                throw new DuplicateBrandNameException(trimmedName);
            }
        }

        brand.update(request.name(), request.code(), request.description(), request.isActive());
        return mapToResponse(brand);
    }

    @Override
    @Transactional
    public void deleteBrand(Long tenantId, Long companyId, Long id) {
        Brand brand = brandRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new BrandNotFoundException("Brand not found: " + id));
        brand.setIsActive(false);
    }

    private BrandResponse mapToResponse(Brand brand) {
        return new BrandResponse(
                brand.getId(),
                brand.getTenantId(),
                brand.getCompanyId(),
                brand.getName(),
                brand.getCode(),
                brand.getDescription(),
                brand.getIsActive(),
                brand.getCreatedAt(),
                brand.getUpdatedAt()
        );
    }
}

