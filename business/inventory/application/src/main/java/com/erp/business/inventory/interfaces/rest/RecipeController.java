package com.erp.business.inventory.interfaces.rest;

import com.erp.business.inventory.interfaces.recipe.RecipeDto;
import com.erp.business.inventory.interfaces.recipe.SaveRecipeRequest;
import com.erp.business.inventory.interfaces.uom.UomConversionDto;
import com.erp.business.inventory.interfaces.uom.UomConversionPort;
import com.erp.business.inventory.recipe.service.RecipeServiceImpl;
import com.erp.business.inventory.shared.security.InventoryPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * REST endpoints for managing item recipes (BOM) and company/item UOM conversion rules.
 */
@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
@RequiresModule({"INVENTORY", "POS", "MANUFACTURING"})
public class RecipeController {

    private final RecipeServiceImpl recipeService;
    private final UomConversionPort uomConversionPort;
    private final BusinessContextAccessor context;

    @GetMapping("/recipes/by-item/{finishedItemId}")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_VIEW, "POS_TRANSACTION_VIEW"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<RecipeDto> getRecipeByItem(@PathVariable Long finishedItemId) {
        return recipeService.getActiveRecipeByItem(context.getTenantId(), context.getCompanyId(), finishedItemId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/recipes/by-item/{finishedItemId}")
    @RequiresPermission(InventoryPermissions.PRODUCT_UPDATE)
    public ResponseEntity<RecipeDto> saveRecipeForItem(
            @PathVariable Long finishedItemId,
            @Valid @RequestBody SaveRecipeRequest request) {
        String actor = context.getUserId() != null ? context.getUserId() : "system";
        RecipeDto saved = recipeService.saveRecipeForItem(
                context.getTenantId(), context.getCompanyId(), finishedItemId, request, actor);
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/recipes/by-item/{finishedItemId}")
    @RequiresPermission(InventoryPermissions.PRODUCT_UPDATE)
    public ResponseEntity<Void> deactivateRecipeForItem(@PathVariable Long finishedItemId) {
        recipeService.deactivateRecipeForItem(context.getTenantId(), context.getCompanyId(), finishedItemId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/uom-conversions")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_VIEW, InventoryPermissions.UNIT_VIEW, "POS_TRANSACTION_VIEW"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<List<UomConversionDto>> listUomConversions() {
        return ResponseEntity.ok(uomConversionPort.listConversions(context.getTenantId(), context.getCompanyId()));
    }

    @PostMapping("/uom-conversions")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_UPDATE, InventoryPermissions.UNIT_UPDATE}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<UomConversionDto> saveUomConversion(
            @Valid @RequestBody CreateUomConversionRequest request) {
        UomConversionDto saved = uomConversionPort.saveConversion(
                context.getTenantId(),
                context.getCompanyId(),
                request.fromUnitId(),
                request.toUnitId(),
                request.itemId(),
                request.conversionFactor()
        );
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/uom-conversions/{conversionId}")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_UPDATE, InventoryPermissions.UNIT_UPDATE}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<Void> deactivateUomConversion(@PathVariable Long conversionId) {
        uomConversionPort.deactivateConversion(context.getTenantId(), context.getCompanyId(), conversionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/uom-conversions/convert")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_VIEW, InventoryPermissions.UNIT_VIEW, "POS_TRANSACTION_VIEW"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<BigDecimal> convertUom(
            @RequestParam Long itemId,
            @RequestParam Long fromUnitId,
            @RequestParam Long toUnitId,
            @RequestParam BigDecimal qty,
            @RequestParam(required = false, defaultValue = "false") boolean forRecipeExplosion) {
        BigDecimal converted = uomConversionPort.convert(
                context.getTenantId(),
                context.getCompanyId(),
                itemId,
                fromUnitId,
                toUnitId,
                qty,
                forRecipeExplosion);
        return ResponseEntity.ok(converted);
    }

    public record CreateUomConversionRequest(
            @NotNull Long fromUnitId,
            @NotNull Long toUnitId,
            Long itemId,
            @NotNull @Positive BigDecimal conversionFactor
    ) {
    }
}

