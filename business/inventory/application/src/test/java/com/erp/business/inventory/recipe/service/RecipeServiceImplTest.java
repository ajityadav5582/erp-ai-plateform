package com.erp.business.inventory.recipe.service;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.ItemType;
import com.erp.business.inventory.domain.Recipe;
import com.erp.business.inventory.domain.RecipeLine;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.UomConversion;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.RecipeRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.UomConversionRepository;
import com.erp.business.inventory.interfaces.recipe.ExplodedIngredientDto;
import com.erp.business.inventory.interfaces.recipe.RecipeDto;
import com.erp.business.inventory.interfaces.recipe.SaveRecipeRequest;
import com.erp.business.inventory.uom.service.UomConversionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecipeServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    @Mock private RecipeRepository recipeRepository;
    @Mock private ItemRepository itemRepository;
    @Mock private UnitRepository unitRepository;
    @Mock private UomConversionRepository conversionRepository;

    private RecipeServiceImpl recipeService;

    private Unit plate;
    private Unit kg;
    private Unit gram;
    private Item momo;
    private Item chicken;
    private Item flour;
    private Item momoFilling;

    @BeforeEach
    void setUp() {
        UomConversionServiceImpl uomService =
                new UomConversionServiceImpl(conversionRepository, unitRepository, itemRepository);
        recipeService = new RecipeServiceImpl(recipeRepository, itemRepository, unitRepository, uomService);

        plate = unit(1L, "PLATE", "Plate", UnitDimension.COUNT, 0);
        kg = unit(2L, "KG", "Kilogram", UnitDimension.MASS, 3);
        gram = unit(3L, "G", "Gram", UnitDimension.MASS, 3);

        momo = item(100L, "DISH-MOMO", "Chicken Momo", plate, ItemType.FINISHED_GOODS, false, false, false);
        chicken = item(200L, "RAW-CHKN", "Chicken Mince", kg, ItemType.RAW_MATERIAL, true, true, false);
        flour = item(201L, "RAW-FLR", "Maida Flour", kg, ItemType.RAW_MATERIAL, true, true, false);
        momoFilling = item(150L, "SEMI-FILL", "Prepared Momo Filling", kg, ItemType.SEMI_FINISHED, false, true, true);

        lenient().when(unitRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 1L)).thenReturn(Optional.of(plate));
        lenient().when(unitRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 2L)).thenReturn(Optional.of(kg));
        lenient().when(unitRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 3L)).thenReturn(Optional.of(gram));

        lenient().when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 100L)).thenReturn(Optional.of(momo));
        lenient().when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 200L)).thenReturn(Optional.of(chicken));
        lenient().when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 201L)).thenReturn(Optional.of(flour));
        lenient().when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 150L)).thenReturn(Optional.of(momoFilling));

        UomConversion kgToG = UomConversion.create(TENANT_ID, COMPANY_ID, kg, gram, null, new BigDecimal("1000"));
        lenient().when(conversionRepository.findActiveCompanyConversion(TENANT_ID, COMPANY_ID, 2L, 3L))
                .thenReturn(Optional.of(kgToG));
        lenient().when(conversionRepository.findActiveCompanyConversion(TENANT_ID, COMPANY_ID, 3L, 2L))
                .thenReturn(Optional.empty());
    }

    @Test
    @DisplayName("saveRecipeForItem deactivates prior active recipe, increments version, scopes lines, and marks item isManufactured=true")
    void saveRecipeForItem_versionsAndMarksManufactured() {
        Recipe oldRecipe = Recipe.create(TENANT_ID, COMPANY_ID, momo, "RCP-MOMO-V1", "Momo V1",
                BigDecimal.ONE, plate, 1, null);
        ReflectionTestUtils.setField(oldRecipe, "id", 10L);

        when(recipeRepository.findMaxVersionNoByFinishedItemId(TENANT_ID, COMPANY_ID, 100L)).thenReturn(1);
        when(recipeRepository.findByTenantIdAndCompanyIdAndFinishedItemIdAndIsActiveTrue(TENANT_ID, COMPANY_ID, 100L))
                .thenReturn(Optional.of(oldRecipe));
        when(recipeRepository.saveAndFlush(any(Recipe.class))).thenAnswer(inv -> {
            Recipe r = inv.getArgument(0);
            if (r.getId() == null) {
                ReflectionTestUtils.setField(r, "id", 11L);
            }
            return r;
        });

        SaveRecipeRequest request = new SaveRecipeRequest(
                100L, null, null, BigDecimal.ONE, 1L, "Standard plate",
                List.of(new SaveRecipeRequest.Line(200L, new BigDecimal("150"), 3L, new BigDecimal("10"), 1, null))
        );

        RecipeDto dto = recipeService.saveRecipeForItem(TENANT_ID, COMPANY_ID, 100L, request, "chef-1");

        assertThat(oldRecipe.getIsActive()).isFalse();
        assertThat(dto.versionNo()).isEqualTo(2);
        assertThat(dto.lines()).hasSize(1);
        assertThat(momo.getIsManufactured()).isTrue();

        ArgumentCaptor<Recipe> savedCaptor = ArgumentCaptor.forClass(Recipe.class);
        verify(recipeRepository).saveAndFlush(oldRecipe);
        verify(recipeRepository, atLeastOnce()).saveAndFlush(savedCaptor.capture());
        RecipeLine persistedLine = savedCaptor.getValue().getLines().get(0);
        assertThat(persistedLine.getTenantId()).isEqualTo(TENANT_ID);
        assertThat(persistedLine.getCompanyId()).isEqualTo(COMPANY_ID);
    }

    @Test
    @DisplayName("deactivateRecipeForItem disables active recipe and resets isManufactured=false")
    void deactivateRecipeForItem_clearsFlag() {
        momo.applyChanges(Item.ItemChanges.builder().isManufactured(true).build());
        Recipe active = Recipe.create(TENANT_ID, COMPANY_ID, momo, "RCP-MOMO-V1", "Momo V1",
                BigDecimal.ONE, plate, 1, null);
        when(recipeRepository.findByTenantIdAndCompanyIdAndFinishedItemIdAndIsActiveTrue(TENANT_ID, COMPANY_ID, 100L))
                .thenReturn(Optional.of(active));

        recipeService.deactivateRecipeForItem(TENANT_ID, COMPANY_ID, 100L);

        assertThat(active.getIsActive()).isFalse();
        assertThat(momo.getIsManufactured()).isFalse();
        verify(itemRepository).save(momo);
    }

    @Test
    @DisplayName("explodeForSale computes (soldQty/yieldQty)*netQty*(1+wastagePct/100), converts UOM, and recursively explodes unstocked sub-recipes")
    void explodeForSale_explodesSubRecipesAndWastage() {
        // 1 PLATE Momo uses:
        //   - 100 G Raw Maida Flour (+0% wastage) -> 0.1 KG
        //   - 200 G Prepared Momo Filling (unstocked sub-recipe, 0% wastage) -> 0.2 KG Filling
        // 1 KG Filling uses:
        //   - 500 G Chicken Mince (+10% wastage) -> 0.2 * 500 * 1.1 = 110 G = 0.11 KG Chicken per plate
        Recipe dishRecipe = Recipe.create(TENANT_ID, COMPANY_ID, momo, "RCP-MOMO", "Momo",
                BigDecimal.ONE, plate, 1, null);
        ReflectionTestUtils.setField(dishRecipe, "id", 10L);
        dishRecipe.addLine(RecipeLine.create(TENANT_ID, COMPANY_ID, 1, flour, new BigDecimal("100"), gram, BigDecimal.ZERO, 0, null));
        dishRecipe.addLine(RecipeLine.create(TENANT_ID, COMPANY_ID, 2, momoFilling, new BigDecimal("200"), gram, BigDecimal.ZERO, 1, null));

        Recipe fillingRecipe = Recipe.create(TENANT_ID, COMPANY_ID, momoFilling, "RCP-FILL", "Momo Filling",
                BigDecimal.ONE, kg, 1, null);
        ReflectionTestUtils.setField(fillingRecipe, "id", 11L);
        fillingRecipe.addLine(RecipeLine.create(TENANT_ID, COMPANY_ID, 1, chicken, new BigDecimal("500"), gram, new BigDecimal("10"), 0, null));

        when(recipeRepository.findActiveWithLinesByFinishedItemId(TENANT_ID, COMPANY_ID, 100L))
                .thenReturn(Optional.of(dishRecipe));
        when(recipeRepository.findActiveWithLinesByFinishedItemId(TENANT_ID, COMPANY_ID, 150L))
                .thenReturn(Optional.of(fillingRecipe));

        List<ExplodedIngredientDto> exploded = recipeService.explodeForSale(
                TENANT_ID, COMPANY_ID, 100L, new BigDecimal("2"));

        assertThat(exploded).hasSize(2);
        ExplodedIngredientDto flourReq = exploded.stream()
                .filter(e -> e.ingredientItemId().equals(201L)).findFirst().orElseThrow();
        ExplodedIngredientDto chickenReq = exploded.stream()
                .filter(e -> e.ingredientItemId().equals(200L)).findFirst().orElseThrow();

        assertThat(flourReq.quantity()).isEqualByComparingTo("0.200000");
        assertThat(flourReq.baseUnitCode()).isEqualTo("KG");
        assertThat(chickenReq.quantity()).isEqualByComparingTo("0.220000");
        assertThat(chickenReq.baseUnitCode()).isEqualTo("KG");
    }

    @Test
    @DisplayName("explodeForSale rejects cyclic sub-recipe definitions")
    void explodeForSale_rejectsCycle() {
        Recipe loopA = Recipe.create(TENANT_ID, COMPANY_ID, momoFilling, "RCP-LOOP", "Loop",
                BigDecimal.ONE, kg, 1, null);
        loopA.addLine(RecipeLine.create(TENANT_ID, COMPANY_ID, 1, momoFilling, BigDecimal.ONE, kg, BigDecimal.ZERO, 0, null));
        when(recipeRepository.findActiveWithLinesByFinishedItemId(TENANT_ID, COMPANY_ID, 150L))
                .thenReturn(Optional.of(loopA));

        assertThatThrownBy(() -> recipeService.explodeForSale(TENANT_ID, COMPANY_ID, 150L, BigDecimal.ONE))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Circular recipe reference");
    }

    private Unit unit(Long id, String code, String name, UnitDimension dimension, int scale) {
        Unit u = Unit.create(TENANT_ID, COMPANY_ID, name, code, dimension, code.toLowerCase(), scale, null, null, null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private Item item(Long id, String sku, String name, Unit uom, ItemType type,
                      boolean tracked, boolean component, boolean manufactured) {
        Item item = Item.create(TENANT_ID, COMPANY_ID, sku, name, uom, new BigDecimal("100"),
                Item.ItemChanges.builder()
                        .itemType(type)
                        .isInventoryTracked(tracked)
                        .isComponent(component)
                        .isManufactured(manufactured)
                        .build());
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
