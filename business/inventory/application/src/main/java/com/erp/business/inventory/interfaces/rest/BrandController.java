package com.erp.business.inventory.interfaces.rest;

import com.erp.business.inventory.brands.BrandService;
import com.erp.business.inventory.brands.dto.BrandResponse;
import com.erp.business.inventory.brands.dto.CreateBrandRequest;
import com.erp.business.inventory.brands.dto.UpdateBrandRequest;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.business.inventory.shared.security.InventoryPermissions;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/brands")
@RequiredArgsConstructor
@RequiresModule("INVENTORY")
public class BrandController {

    private final BrandService brandService;
    private final BusinessContextAccessor businessContextAccessor;

    @PostMapping
    @RequiresPermission(InventoryPermissions.BRAND_CREATE)
    public ResponseEntity<BrandResponse> createBrand(@Valid @RequestBody CreateBrandRequest request,
                                                     UriComponentsBuilder uriBuilder) {
        Long tenantId = businessContextAccessor.getTenantId();
        Long companyId = businessContextAccessor.getCompanyId();
        BrandResponse response = brandService.createBrand(tenantId, companyId, request);
        URI location = uriBuilder.path("/api/v1/inventory/brands/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    @RequiresPermission(InventoryPermissions.BRAND_VIEW)
    public ResponseEntity<Page<BrandResponse>> getBrands(Pageable pageable) {
        Long tenantId = businessContextAccessor.getTenantId();
        Long companyId = businessContextAccessor.getCompanyId();
        return ResponseEntity.ok(brandService.getBrands(tenantId, companyId, pageable));
    }

    @GetMapping("/active")
    @RequiresPermission(InventoryPermissions.BRAND_VIEW)
    public ResponseEntity<List<BrandResponse>> getActiveBrands() {
        Long tenantId = businessContextAccessor.getTenantId();
        Long companyId = businessContextAccessor.getCompanyId();
        return ResponseEntity.ok(brandService.getActiveBrands(tenantId, companyId));
    }

    @GetMapping("/{id}")
    @RequiresPermission(InventoryPermissions.BRAND_VIEW)
    public ResponseEntity<BrandResponse> getBrandById(@PathVariable Long id) {
        Long tenantId = businessContextAccessor.getTenantId();
        Long companyId = businessContextAccessor.getCompanyId();
        return ResponseEntity.ok(brandService.getBrandById(tenantId, companyId, id));
    }

    @PutMapping("/{id}")
    @RequiresPermission(InventoryPermissions.BRAND_UPDATE)
    public ResponseEntity<BrandResponse> updateBrand(@PathVariable Long id,
                                                     @Valid @RequestBody UpdateBrandRequest request) {
        Long tenantId = businessContextAccessor.getTenantId();
        Long companyId = businessContextAccessor.getCompanyId();
        return ResponseEntity.ok(brandService.updateBrand(tenantId, companyId, id, request));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission(InventoryPermissions.BRAND_DELETE)
    public ResponseEntity<Void> deleteBrand(@PathVariable Long id) {
        Long tenantId = businessContextAccessor.getTenantId();
        Long companyId = businessContextAccessor.getCompanyId();
        brandService.deleteBrand(tenantId, companyId, id);
        return ResponseEntity.noContent().build();
    }
}
