package com.erp.business.inventory.recipe.service;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Recipe;
import com.erp.business.inventory.domain.RecipeLine;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.RecipeRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.interfaces.recipe.ExplodedIngredientDto;
import com.erp.business.inventory.interfaces.recipe.RecipeDto;
import com.erp.business.inventory.interfaces.recipe.RecipeLineDto;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.interfaces.recipe.SaveRecipeRequest;
import com.erp.business.inventory.interfaces.uom.UomConversionPort;
import com.erp.business.inventory.items.exception.ItemNotFoundException;
import com.erp.business.inventory.unit.exception.UnitNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Application service managing kitchen / manufacturing Bills of Materials ({@link Recipe})
 * and recursive ingredient explosion on POS sales.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RecipeServiceImpl implements RecipePort {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int EXPLOSION_SCALE = 6;
    private static final int DIVISION_SCALE = 12;

    private final RecipeRepository recipeRepository;
    private final ItemRepository itemRepository;
    private final UnitRepository unitRepository;
    private final UomConversionPort uomConversionPort;

    @Transactional(readOnly = true)
    public Optional<RecipeDto> getActiveRecipeByItem(Long tenantId, Long companyId, Long finishedItemId) {
        validateScope(tenantId, companyId);
        if (finishedItemId == null) {
            return Optional.empty();
        }
        return recipeRepository.findActiveWithLinesByFinishedItemId(tenantId, companyId, finishedItemId)
                .map(this::toDto);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByTenantIdAndCompanyIdAndFinishedItemId(Long tenantId, Long companyId, Long finishedItemId) {
        validateScope(tenantId, companyId);
        if (finishedItemId == null) {
            return false;
        }
        return recipeRepository.existsByTenantIdAndCompanyIdAndFinishedItemIdAndIsActiveTrue(tenantId, companyId, finishedItemId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RecipeDto> findActiveByFinishedItemId(Long tenantId, Long companyId, Long finishedItemId) {
        return getActiveRecipeByItem(tenantId, companyId, finishedItemId);
    }

    public RecipeDto saveRecipeForItem(Long tenantId,
                                       Long companyId,
                                       Long finishedItemId,
                                       SaveRecipeRequest request,
                                       String actor) {
        validateScope(tenantId, companyId);
        if (finishedItemId == null || request == null) {
            throw new IllegalArgumentException("Finished item ID and recipe request are required");
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("At least one ingredient line is required");
        }

        Item finishedItem = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, finishedItemId)
                .orElseThrow(() -> new ItemNotFoundException("Finished item not found: " + finishedItemId));

        Long yieldUomId = request.yieldUomId() != null
                ? request.yieldUomId()
                : (finishedItem.getUom() != null ? finishedItem.getUom().getId() : null);
        if (yieldUomId == null) {
            throw new IllegalArgumentException("Yield unit is required");
        }

        Unit yieldUom = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, yieldUomId)
                .orElseThrow(() -> new UnitNotFoundException("Yield unit not found: " + yieldUomId));

        recipeRepository.findByTenantIdAndCompanyIdAndFinishedItemIdAndIsActiveTrue(tenantId, companyId, finishedItemId)
                .ifPresent(prior -> {
                    prior.deactivate();
                    recipeRepository.saveAndFlush(prior);
                });

        Integer maxVersion = recipeRepository.findMaxVersionNoByFinishedItemId(tenantId, companyId, finishedItemId);
        int nextVersion = (maxVersion != null ? maxVersion : 0) + 1;

        String code = (request.code() != null && !request.code().isBlank())
                ? request.code().trim().toUpperCase()
                : ("RCP-" + finishedItem.getSku() + "-V" + nextVersion);
        if (code.length() > 50) {
            code = code.substring(0, 50);
        }

        String name = (request.name() != null && !request.name().isBlank())
                ? request.name().trim()
                : (finishedItem.getNameEn() + " Recipe");
        if (name.length() > 255) {
            name = name.substring(0, 255);
        }

        BigDecimal yieldQty = request.yieldQty() != null && request.yieldQty().signum() > 0
                ? request.yieldQty()
                : BigDecimal.ONE;

        Recipe recipe = Recipe.create(
                tenantId,
                companyId,
                finishedItem,
                code,
                name,
                yieldQty,
                yieldUom,
                nextVersion,
                request.notes()
        );

        int lineNo = 1;
        for (SaveRecipeRequest.Line reqLine : request.lines()) {
            if (reqLine.ingredientItemId() != null && reqLine.ingredientItemId().equals(finishedItemId)) {
                throw new IllegalStateException("Circular recipe reference detected for item " + finishedItem.getSku());
            }
            Item ingredient = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, reqLine.ingredientItemId())
                    .orElseThrow(() -> new ItemNotFoundException("Ingredient item not found: " + reqLine.ingredientItemId()));

            Long lineUomId = reqLine.uomId() != null
                    ? reqLine.uomId()
                    : (ingredient.getUom() != null ? ingredient.getUom().getId() : null);
            Unit lineUom = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, lineUomId)
                    .orElseThrow(() -> new UnitNotFoundException("Ingredient unit not found: " + lineUomId));

            RecipeLine line = RecipeLine.create(
                    tenantId,
                    companyId,
                    lineNo,
                    ingredient,
                    reqLine.netQty(),
                    lineUom,
                    reqLine.wastagePct(),
                    reqLine.sortOrder() != null ? reqLine.sortOrder() : lineNo,
                    reqLine.notes()
            );
            recipe.addLine(line);
            lineNo++;
        }

        if (!Boolean.TRUE.equals(finishedItem.getIsManufactured())) {
            finishedItem.applyChanges(Item.ItemChanges.builder().isManufactured(true).build());
            itemRepository.save(finishedItem);
        }

        Recipe saved = recipeRepository.saveAndFlush(recipe);
        return toDto(saved);
    }

    @Override
    public RecipeDto saveRecipe(Long tenantId, Long companyId, SaveRecipeRequest request, String actor) {
        if (request == null || request.finishedItemId() == null) {
            throw new IllegalArgumentException("Finished item ID is required");
        }
        return saveRecipeForItem(tenantId, companyId, request.finishedItemId(), request, actor);
    }

    public void deactivateRecipeForItem(Long tenantId, Long companyId, Long finishedItemId) {
        validateScope(tenantId, companyId);
        if (finishedItemId == null) {
            return;
        }
        recipeRepository.findByTenantIdAndCompanyIdAndFinishedItemIdAndIsActiveTrue(tenantId, companyId, finishedItemId)
                .ifPresent(active -> {
                    active.deactivate();
                    recipeRepository.saveAndFlush(active);
                });

        itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, finishedItemId)
                .ifPresent(item -> {
                    if (Boolean.TRUE.equals(item.getIsManufactured())) {
                        item.applyChanges(Item.ItemChanges.builder().isManufactured(false).build());
                        itemRepository.save(item);
                    }
                });
    }

    @Override
    public void deactivateRecipe(Long tenantId, Long companyId, Long finishedItemId, String actor) {
        deactivateRecipeForItem(tenantId, companyId, finishedItemId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExplodedIngredientDto> explodeForSale(Long tenantId,
                                                      Long companyId,
                                                      Long finishedItemId,
                                                      BigDecimal soldQty) {
        validateScope(tenantId, companyId);
        if (finishedItemId == null || soldQty == null || soldQty.signum() <= 0) {
            return List.of();
        }

        Map<IngredientUnitKey, IngredientAccumulator> aggregated = new LinkedHashMap<>();
        Set<Long> visitedItemIds = new HashSet<>();
        explodeRecursive(tenantId, companyId, finishedItemId, soldQty, visitedItemIds, aggregated);

        return aggregated.values().stream()
                .map(acc -> new ExplodedIngredientDto(
                        acc.recipeId,
                        acc.finishedItemId,
                        acc.ingredientItemId,
                        acc.ingredientItemSku,
                        acc.ingredientItemName,
                        acc.quantity.setScale(EXPLOSION_SCALE, RoundingMode.HALF_UP),
                        acc.baseUnitId,
                        acc.baseUnitCode,
                        acc.rawRecipeQty.setScale(EXPLOSION_SCALE, RoundingMode.HALF_UP),
                        acc.recipeUnitId,
                        acc.wastagePct
                ))
                .toList();
    }

    private void explodeRecursive(Long tenantId,
                                  Long companyId,
                                  Long targetItemId,
                                  BigDecimal targetQty,
                                  Set<Long> visitedItemIds,
                                  Map<IngredientUnitKey, IngredientAccumulator> aggregated) {
        if (!visitedItemIds.add(targetItemId)) {
            throw new IllegalStateException("Circular recipe reference detected for item ID: " + targetItemId);
        }

        try {
            Optional<Recipe> recipeOpt = recipeRepository
                    .findActiveWithLinesByFinishedItemId(tenantId, companyId, targetItemId);
            if (recipeOpt.isEmpty()) {
                return;
            }
            Recipe recipe = recipeOpt.get();
            BigDecimal yieldQty = recipe.getYieldQty() != null && recipe.getYieldQty().signum() > 0
                    ? recipe.getYieldQty()
                    : BigDecimal.ONE;
            BigDecimal ratio = targetQty.divide(yieldQty, DIVISION_SCALE, RoundingMode.HALF_UP);

            for (RecipeLine line : recipe.getLines()) {
                Item ingredient = line.getIngredientItem();
                if (ingredient == null || line.getNetQty() == null || line.getNetQty().signum() <= 0) {
                    continue;
                }

                BigDecimal wastagePct = line.getWastagePct() != null ? line.getWastagePct() : BigDecimal.ZERO;
                BigDecimal wastageMultiplier = BigDecimal.ONE.add(
                        wastagePct.divide(HUNDRED, DIVISION_SCALE, RoundingMode.HALF_UP));
                BigDecimal grossRecipeQty = ratio
                        .multiply(line.getNetQty(), MathContext.DECIMAL128)
                        .multiply(wastageMultiplier, MathContext.DECIMAL128);

                Long fromUnitId = line.getUom().getId();
                Long targetUnitId = ingredient.getUom().getId();
                BigDecimal convertedQty = fromUnitId.equals(targetUnitId)
                        ? grossRecipeQty
                        : uomConversionPort.convert(
                                tenantId, companyId, ingredient.getId(), fromUnitId, targetUnitId, grossRecipeQty, true);

                boolean isUnstockedSubRecipe = Boolean.TRUE.equals(ingredient.getIsManufactured())
                        && !Boolean.TRUE.equals(ingredient.getIsInventoryTracked());
                if (isUnstockedSubRecipe) {
                    explodeRecursive(tenantId, companyId, ingredient.getId(), convertedQty, visitedItemIds, aggregated);
                } else {
                    IngredientUnitKey key = new IngredientUnitKey(ingredient.getId(), targetUnitId);
                    aggregated.compute(key, (k, existing) -> {
                        if (existing == null) {
                            return new IngredientAccumulator(
                                    recipe.getId(),
                                    recipe.getFinishedItem().getId(),
                                    ingredient.getId(),
                                    ingredient.getSku(),
                                    ingredient.getNameEn(),
                                    convertedQty,
                                    targetUnitId,
                                    ingredient.getUom().getCode(),
                                    grossRecipeQty,
                                    fromUnitId,
                                    wastagePct
                            );
                        }
                        existing.quantity = existing.quantity.add(convertedQty);
                        existing.rawRecipeQty = existing.rawRecipeQty.add(grossRecipeQty);
                        return existing;
                    });
                }
            }
        } finally {
            visitedItemIds.remove(targetItemId);
        }
    }

    private RecipeDto toDto(Recipe recipe) {
        List<RecipeLineDto> lineDtos = recipe.getLines().stream()
                .map(l -> new RecipeLineDto(
                        l.getId(),
                        l.getLineNumber(),
                        l.getIngredientItem().getId(),
                        l.getIngredientItem().getSku(),
                        l.getIngredientItem().getNameEn(),
                        l.getNetQty(),
                        l.getUom().getId(),
                        l.getUom().getCode(),
                        l.getUom().getName(),
                        l.getWastagePct(),
                        l.getSortOrder(),
                        l.getNotes()
                ))
                .toList();

        return new RecipeDto(
                recipe.getId(),
                recipe.getTenantId(),
                recipe.getCompanyId(),
                recipe.getFinishedItem().getId(),
                recipe.getFinishedItem().getSku(),
                recipe.getFinishedItem().getNameEn(),
                recipe.getCode(),
                recipe.getName(),
                recipe.getYieldQty(),
                recipe.getYieldUom().getId(),
                recipe.getYieldUom().getCode(),
                recipe.getVersionNo(),
                recipe.getIsActive(),
                recipe.getNotes(),
                lineDtos
        );
    }

    private void validateScope(Long tenantId, Long companyId) {
        if (tenantId == null || companyId == null) {
            throw new IllegalArgumentException("Tenant and company scope are required");
        }
    }

    private record IngredientUnitKey(Long ingredientItemId, Long baseUnitId) {
    }

    private static final class IngredientAccumulator {
        final Long recipeId;
        final Long finishedItemId;
        final Long ingredientItemId;
        final String ingredientItemSku;
        final String ingredientItemName;
        BigDecimal quantity;
        final Long baseUnitId;
        final String baseUnitCode;
        BigDecimal rawRecipeQty;
        final Long recipeUnitId;
        final BigDecimal wastagePct;

        private IngredientAccumulator(Long recipeId,
                                      Long finishedItemId,
                                      Long ingredientItemId,
                                      String ingredientItemSku,
                                      String ingredientItemName,
                                      BigDecimal quantity,
                                      Long baseUnitId,
                                      String baseUnitCode,
                                      BigDecimal rawRecipeQty,
                                      Long recipeUnitId,
                                      BigDecimal wastagePct) {
            this.recipeId = recipeId;
            this.finishedItemId = finishedItemId;
            this.ingredientItemId = ingredientItemId;
            this.ingredientItemSku = ingredientItemSku;
            this.ingredientItemName = ingredientItemName;
            this.quantity = quantity;
            this.baseUnitId = baseUnitId;
            this.baseUnitCode = baseUnitCode;
            this.rawRecipeQty = rawRecipeQty;
            this.recipeUnitId = recipeUnitId;
            this.wastagePct = wastagePct;
        }
    }
}

