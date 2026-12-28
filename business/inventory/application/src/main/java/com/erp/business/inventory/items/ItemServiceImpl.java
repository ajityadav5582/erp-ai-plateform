package com.erp.business.inventory.items;

import com.erp.business.inventory.categories.CategoryService;
import com.erp.business.inventory.domain.Brand;
import com.erp.business.inventory.domain.Category;
import com.erp.business.inventory.domain.ExciseType;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.ItemBarcode;
import com.erp.business.inventory.domain.ItemType;
import com.erp.business.inventory.domain.TaxabilityType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.infrastructure.persistence.BrandRepository;
import com.erp.business.inventory.infrastructure.persistence.CategoryRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemBarcodeRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.brands.exception.BrandNotFoundException;
import com.erp.business.inventory.items.dto.CreateItemRequest;
import com.erp.business.inventory.items.dto.ItemListResponse;
import com.erp.business.inventory.items.dto.ItemResponse;
import com.erp.business.inventory.categories.exception.CategoryNotFoundException;
import com.erp.business.inventory.items.dto.UpdateItemRequest;
import com.erp.business.inventory.items.exception.DuplicateItemBarcodeException;
import com.erp.business.inventory.items.exception.DuplicateItemSkuException;
import com.erp.business.inventory.items.exception.ItemNotFoundException;
import com.erp.business.inventory.items.exception.InvalidSearchTermException;
import com.erp.business.inventory.items.mapper.ItemMapper;
import com.erp.business.inventory.unit.exception.UnitNotFoundException;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ItemServiceImpl implements ItemService {

    private final ItemRepository itemRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final ItemBarcodeRepository itemBarcodeRepository;
    private final UnitRepository unitRepository;
    private final ItemMapper itemMapper;
    private final StockMovementService stockMovementService;
    private final StockMovementRepository stockMovementRepository;
    private final StockBalanceRepository stockBalanceRepository;
    private final RecipePort recipeRepository;

    @Override
    @Transactional
    public ItemResponse createItem(Long tenantId, Long companyId, CreateItemRequest request) {
        String formattedSku = request.sku().trim().toUpperCase();
        if (itemRepository.existsByTenantIdAndCompanyIdAndSku(tenantId, companyId, formattedSku)) {
            throw new DuplicateItemSkuException(formattedSku);
        }

        String trimmedBarcode = trimToNull(request.barcode());
        if (trimmedBarcode != null
                && itemRepository.existsByTenantIdAndCompanyIdAndBarcode(tenantId, companyId, trimmedBarcode)) {
            throw new DuplicateItemBarcodeException(trimmedBarcode);
        }

        // Related records are resolved against tenant AND company. Resolving on
        // tenantId alone let a company attach another company's unit or category to
        // its item, because every company in the tenant shares one tenantId.
        Unit primaryUom = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.uomId())
                .orElseThrow(() -> new UnitNotFoundException("Primary UOM not found: " + request.uomId()));

        Category category = null;
        if (request.categoryId() != null) {
            category = categoryRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.categoryId())
                    .orElseThrow(() -> new CategoryNotFoundException(
                            "Category not found: " + request.categoryId()));
        }

        Brand brand = null;
        if (request.brandId() != null) {
            brand = brandRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.brandId())
                    .orElseThrow(() -> new BrandNotFoundException("Brand not found: " + request.brandId()));
        }

        // Default selling price to 0 if omitted (e.g. For non-sellable expense/service or raw materials)
        BigDecimal effectiveSellingPrice = request.sellingPrice() != null
                ? request.sellingPrice()
                : BigDecimal.ZERO;

        // If purchase price is omitted, default to opening cost price if provided
        BigDecimal effectivePurchasePrice = request.purchasePrice() != null
                ? request.purchasePrice()
                : request.openingCostPrice();

        // Auto-disable inventory tracking for services, finished goods, and non-purchasable items when not explicitly provided
        Boolean isInventoryTracked = request.isInventoryTracked();
        if (isInventoryTracked == null) {
            if (request.itemType() == ItemType.SERVICE
                    || request.itemType() == ItemType.FINISHED_GOODS
                    || Boolean.FALSE.equals(request.isPurchasable())) {
                isInventoryTracked = false;
            }
        }

        Unit secondaryUom = null;
        if (request.secondaryUomId() != null) {
            secondaryUom = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.secondaryUomId())
                    .orElseThrow(() -> new UnitNotFoundException(
                            "Secondary UOM not found: " + request.secondaryUomId()));
        }

        // sku/nameEn/uom/sellingPrice stay explicit on create; everything else travels as
        // one validated change set so this path and updateItem share the same rules.
        Item item = Item.create(
                tenantId,
                companyId,
                request.sku(),
                request.nameEn(),
                primaryUom,
                effectiveSellingPrice,
                Item.ItemChanges.builder()
                        .nameNp(request.nameNp())
                        .hsCode(request.hsCode())
                        .barcode(trimmedBarcode)
                        .descriptionEn(request.descriptionEn())
                        .descriptionNp(request.descriptionNp())
                        .category(category)
                        .brand(brand)
                        .genericName(request.genericName())
                        .rackLocation(request.rackLocation())
                        .secondaryUom(secondaryUom)
                        .conversionFactor(request.conversionFactor())
                        .itemType(request.itemType())
                        .taxabilityType(request.taxabilityType())
                        .vatRate(request.vatRate())
                        .exciseType(request.exciseType())
                        .exciseRate(request.exciseRate())
                        .exciseAmount(request.exciseAmount())
                        .wholesalePrice(request.wholesalePrice())
                        .minSellingPrice(request.minSellingPrice())
                        .purchasePrice(effectivePurchasePrice)
                        .mrp(request.mrp())
                        .isVatInclusive(request.isVatInclusive())
                        .isInventoryTracked(isInventoryTracked)
                        .isBatchTracked(request.isBatchTracked())
                        .isExpiryTracked(request.isExpiryTracked())
                        .minStockLevel(request.minStockLevel())
                        .reorderLevel(request.reorderLevel())
                        .reorderQuantity(request.reorderQuantity())
                        // Usage flags: null lets the domain derive defaults from ItemType
                        .isPurchasable(request.isPurchasable())
                        .isSellable(request.isSellable())
                        .isComponent(request.isComponent())
                        .isManufactured(request.isManufactured())
                        .isPrescriptionRequired(request.isPrescriptionRequired())
                        .isSerialTracked(request.isSerialTracked())
                        .warrantyMonths(request.warrantyMonths())
                        .build()
        );

        if (request.additionalBarcodes() != null) {
            for (String extraBarcode : request.additionalBarcodes()) {
                String trimmedExtra = trimToNull(extraBarcode);
                if (trimmedExtra != null) {
                    if (itemRepository.existsByTenantIdAndCompanyIdAndBarcode(tenantId, companyId, trimmedExtra)
                            || itemBarcodeRepository.existsByTenantIdAndCompanyIdAndBarcode(tenantId, companyId, trimmedExtra)) {
                        throw new DuplicateItemBarcodeException(trimmedExtra);
                    }
                    ItemBarcode barcodeEntity = ItemBarcode.create(tenantId, companyId, item, trimmedExtra, null, null, false);
                    item.addBarcode(barcodeEntity);
                }
            }
        }

        Item saved = itemRepository.save(item);

        // Auto-post initial opening stock if provided and inventory tracking is enabled
        if (Boolean.TRUE.equals(saved.getIsInventoryTracked())
                && request.openingQuantity() != null
                && request.openingQuantity().compareTo(BigDecimal.ZERO) > 0) {
            if (request.openingWarehouseId() == null) {
                throw new IllegalArgumentException("Opening warehouse is required when initial opening stock quantity is provided");
            }
            stockMovementService.postReceipt(
                    tenantId,
                    companyId,
                    request.openingWarehouseId(),
                    saved.getId(),
                    primaryUom.getId(),
                    request.openingQuantity(),
                    "OPENING_BALANCE",
                    saved.getId(),
                    "OB-" + saved.getSku(),
                    Instant.now(),
                    "SYSTEM",
                    "Initial opening stock on item creation"
            );
        }

        return itemMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ItemResponse getItemById(Long tenantId, Long companyId, Long itemId) {
        Item item = findOrThrow(tenantId, companyId, itemId);
        return itemMapper.toResponse(item);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<ItemResponse> findItemById(Long tenantId, Long companyId, Long itemId) {
        if (tenantId == null || companyId == null || itemId == null) {
            return java.util.Optional.empty();
        }
        return itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, itemId)
                .map(itemMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ItemResponse getItemBySku(Long tenantId, Long companyId, String sku) {
        Item item = itemRepository.findByTenantIdAndCompanyIdAndSku(tenantId, companyId, sku.trim().toUpperCase())
                .orElseThrow(() -> new ItemNotFoundException("Item not found with SKU: " + sku));
        return itemMapper.toResponse(item);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<ItemResponse> findItemBySku(Long tenantId, Long companyId, String sku) {
        if (tenantId == null || companyId == null || sku == null || sku.isBlank()) {
            return java.util.Optional.empty();
        }
        return itemRepository.findByTenantIdAndCompanyIdAndSku(tenantId, companyId, sku.trim().toUpperCase())
                .map(itemMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ItemResponse getItemByBarcode(Long tenantId, Long companyId, String barcode) {
        Item item = itemRepository.findByTenantIdAndCompanyIdAndAnyBarcode(tenantId, companyId, barcode.trim())
                .orElseThrow(() -> new ItemNotFoundException("Item not found with barcode: " + barcode));
        return itemMapper.toResponse(item);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<ItemResponse> findItemByBarcode(Long tenantId, Long companyId, String barcode) {
        if (tenantId == null || companyId == null || barcode == null || barcode.isBlank()) {
            return java.util.Optional.empty();
        }
        return itemRepository.findByTenantIdAndCompanyIdAndAnyBarcode(tenantId, companyId, barcode.trim())
                .map(itemMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ItemListResponse> listItems(Long tenantId, Long companyId, Pageable pageable) {
        return itemRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(itemMapper::toListResponse);
    }

    /**
     * Longest search term accepted. Beyond this the LIKE comparison is doing far more
     * work than any caller needs, and the value could only be a probe.
     */
    private static final int MAX_SEARCH_TERM_LENGTH = 100;

    @Override
    @Transactional(readOnly = true)
    public Page<ItemListResponse> searchItems(Long tenantId, Long companyId, String query, Pageable pageable) {
        return itemRepository.searchItems(tenantId, companyId, normaliseSearchTerm(query), pageable)
                .map(itemMapper::toListResponse);
    }

    /**
     * Trims the term and escapes LIKE metacharacters.
     *
     * <p>The escaping is what stops {@code %} from meaning "match everything". The
     * repository query declares {@code ESCAPE '\'}, so a backslash-prefixed character is
     * matched literally instead of being reinterpreted as a wildcard.
     */
    private static String normaliseSearchTerm(String query) {
        if (query == null || query.isBlank()) {
            throw new InvalidSearchTermException("Search term must not be blank");
        }
        String term = query.trim();
        if (term.length() > MAX_SEARCH_TERM_LENGTH) {
            throw new InvalidSearchTermException(
                    "Search term must not exceed " + MAX_SEARCH_TERM_LENGTH + " characters");
        }
        return term.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ItemListResponse> listActiveItems(Long tenantId, Long companyId, Pageable pageable) {
        return itemRepository.findByTenantIdAndCompanyIdAndIsActiveTrue(tenantId, companyId, pageable)
                .map(itemMapper::toListResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ItemListResponse> listItemsByCategory(
            Long tenantId, Long companyId, Long categoryId, Pageable pageable) {
        return itemRepository.findByTenantIdAndCompanyIdAndCategoryId(tenantId, companyId, categoryId, pageable)
                .map(itemMapper::toListResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ItemListResponse> listItemsByTaxability(
            Long tenantId, Long companyId, TaxabilityType taxabilityType, Pageable pageable) {
        return itemRepository.findByTenantIdAndCompanyIdAndTaxabilityType(tenantId, companyId, taxabilityType, pageable)
                .map(itemMapper::toListResponse);
    }

    /**
     * Returns active items that may be placed on a Purchase Order or Requisition.
     *
     * <p>Procurement module calls this to populate item-picker dropdowns so that
     * users are never offered a FINISHED_GOODS or SERVICE item as something to buy.
     */
    @Override
    @Transactional(readOnly = true)
    public Page<ItemListResponse> listPurchasableItems(Long tenantId, Long companyId, Pageable pageable) {
        return itemRepository.findByTenantIdAndCompanyIdAndIsPurchasableTrueAndIsActiveTrue(
                tenantId, companyId, pageable)
                .map(itemMapper::toListResponse);
    }

    /**
     * Returns active items that may be placed on a Sales Invoice, Sales Order, or POS transaction.
     *
     * <p>Sales and POS modules call this to populate item-picker dropdowns so that
     * users are never offered a RAW_MATERIAL or CONSUMABLE as something to sell.
     */
    @Override
    @Transactional(readOnly = true)
    public Page<ItemListResponse> listSellableItems(Long tenantId, Long companyId, Pageable pageable) {
        return itemRepository.findByTenantIdAndCompanyIdAndIsSellableTrueAndIsActiveTrue(
                tenantId, companyId, pageable)
                .map(itemMapper::toListResponse);
    }

    @Override
    @Transactional
    public ItemResponse updateItem(Long tenantId, Long companyId, Long itemId, UpdateItemRequest request) {
        Item item = findOrThrow(tenantId, companyId, itemId);

        // Duplicate checks run before the change set is applied so a conflict leaves the
        // entity untouched. Both are scoped to the caller's companyId: findOrThrow proved
        // the item belongs to that company, and keying the checks on the same value keeps
        // them consistent with the load.
        String newSku = request.sku() == null ? null : request.sku().trim().toUpperCase();
        if (newSku != null
                && !newSku.equals(item.getSku())
                && itemRepository.existsByTenantIdAndCompanyIdAndSku(tenantId, companyId, newSku)) {
            throw new DuplicateItemSkuException(newSku);
        }

        String newBarcode = trimToNull(request.barcode());
        if (request.barcode() != null && newBarcode != null
                && !newBarcode.equals(item.getBarcode())
                && itemRepository.existsByTenantIdAndCompanyIdAndBarcode(tenantId, companyId, newBarcode)) {
            throw new DuplicateItemBarcodeException(newBarcode);
        }

        // Related records are resolved against tenant AND company, matching create.
        Category category = null;
        if (request.categoryId() != null) {
            category = categoryRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.categoryId())
                    .orElseThrow(() -> new CategoryNotFoundException(
                            "Category not found: " + request.categoryId()));
        }

        Brand brand = null;
        if (request.brandId() != null) {
            brand = brandRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.brandId())
                    .orElseThrow(() -> new BrandNotFoundException("Brand not found: " + request.brandId()));
        }

        Unit uom = null;
        if (request.uomId() != null) {
            uom = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.uomId())
                    .orElseThrow(() -> new UnitNotFoundException(
                            "Primary UOM not found: " + request.uomId()));
        }

        Unit secondaryUom = null;
        if (request.secondaryUomId() != null) {
            secondaryUom = unitRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.secondaryUomId())
                    .orElseThrow(() -> new UnitNotFoundException(
                            "Secondary UOM not found: " + request.secondaryUomId()));
        }

        // --- Item Type Transition Validation ---
        ItemType newItemType = request.itemType() != null ? request.itemType() : item.getItemType();
        Boolean newIsInventoryTracked = request.isInventoryTracked() != null ? request.isInventoryTracked() : item.getIsInventoryTracked();
        Boolean newIsManufactured = request.isManufactured() != null ? request.isManufactured() : item.getIsManufactured();
        Boolean newIsComponent = request.isComponent() != null ? request.isComponent() : item.getIsComponent();

        // Check if switching to Service (non-stocked)
        if (newItemType == ItemType.SERVICE) {
            // Check for existing stock movements
            if (stockMovementRepository.existsByTenantIdAndCompanyIdAndItemId(tenantId, companyId, itemId)) {
                throw new IllegalStateException("Cannot switch item [" + item.getSku() + "] to Service because it has existing stock movements. Archive the item and create a new one instead.");
            }
            // Check for active recipes
            if (recipeRepository != null && recipeRepository.existsByTenantIdAndCompanyIdAndFinishedItemId(tenantId, companyId, itemId)) {
                throw new IllegalStateException("Cannot switch item [" + item.getSku() + "] to Service because it is used in active recipes. Archive the item and create a new one instead.");
            }
            // Check for stock balances
            if (stockBalanceRepository.hasNonZeroStock(tenantId, companyId, itemId)) {
                throw new IllegalStateException("Cannot switch item [" + item.getSku() + "] to Service because it has non-zero stock on hand. Adjust stock to zero first.");
            }
        }

        // Check if disabling stock tracking (isInventoryTracked: true -> false)
        if (Boolean.TRUE.equals(item.getIsInventoryTracked()) && Boolean.FALSE.equals(newIsInventoryTracked)) {
            if (stockBalanceRepository.hasNonZeroStock(tenantId, companyId, itemId)) {
                throw new IllegalStateException("Cannot disable stock tracking for item [" + item.getSku() + "] because it has non-zero stock on hand. Post a stock adjustment to zero out balances first.");
            }
        }

        // Check if switching isManufactured: true -> false with active recipes
        if (Boolean.TRUE.equals(item.getIsManufactured()) && Boolean.FALSE.equals(newIsManufactured)) {
            if (recipeRepository != null && recipeRepository.existsByTenantIdAndCompanyIdAndFinishedItemId(tenantId, companyId, itemId)) {
                throw new IllegalStateException("Cannot disable manufacturing for item [" + item.getSku() + "] because it has active recipes. Deactivate or delete the recipes first.");
            }
        }

        // Product <-> Raw Material transitions are allowed freely
        // but we need to update usage flags appropriately
        // The applyChanges will handle this

        // Immutability Guard: Cannot alter inventory, batch, or expiry tracking flags if stock transactions already exist
        boolean hasTrackingChange = (request.isInventoryTracked() != null && !request.isInventoryTracked().equals(item.getIsInventoryTracked()))
                || (request.isBatchTracked() != null && !request.isBatchTracked().equals(item.getIsBatchTracked()))
                || (request.isExpiryTracked() != null && !request.isExpiryTracked().equals(item.getIsExpiryTracked()));

        if (hasTrackingChange && stockMovementRepository.existsByTenantIdAndCompanyIdAndItemId(tenantId, companyId, itemId)) {
            throw new IllegalStateException("Cannot alter inventory, batch, or expiry tracking flags for item ["
                    + item.getSku() + "] because stock movements already exist in ledger.");
        }

        item.applyChanges(Item.ItemChanges.builder()
                .sku(newSku)
                .barcode(request.barcode() == null ? null : request.barcode())
                .hsCode(request.hsCode())
                .nameEn(request.nameEn())
                .nameNp(request.nameNp())
                .descriptionEn(request.descriptionEn())
                .descriptionNp(request.descriptionNp())
                .category(category)
                .brand(brand)
                .genericName(request.genericName())
                .rackLocation(request.rackLocation())
                .uom(uom)
                .secondaryUom(secondaryUom)
                .conversionFactor(request.conversionFactor())
                .itemType(request.itemType())
                .taxabilityType(request.taxabilityType())
                .vatRate(request.vatRate())
                .exciseType(request.exciseType())
                .exciseRate(request.exciseRate())
                .exciseAmount(request.exciseAmount())
                .sellingPrice(request.sellingPrice())
                .wholesalePrice(request.wholesalePrice())
                .minSellingPrice(request.minSellingPrice())
                .purchasePrice(request.purchasePrice())
                .mrp(request.mrp())
                .isVatInclusive(request.isVatInclusive())
                .isInventoryTracked(request.isInventoryTracked())
                .isBatchTracked(request.isBatchTracked())
                .isExpiryTracked(request.isExpiryTracked())
                .minStockLevel(request.minStockLevel())
                .reorderLevel(request.reorderLevel())
                .reorderQuantity(request.reorderQuantity())
                // Usage flags: null leaves the stored value unchanged
                .isPurchasable(request.isPurchasable())
                .isSellable(request.isSellable())
                .isComponent(request.isComponent())
                .isManufactured(request.isManufactured())
                .isPrescriptionRequired(request.isPrescriptionRequired())
                .isSerialTracked(request.isSerialTracked())
                .warrantyMonths(request.warrantyMonths())
                .build());

        if (request.additionalBarcodes() != null) {
            item.clearAdditionalBarcodes();
            for (String extraBarcode : request.additionalBarcodes()) {
                String trimmedExtra = trimToNull(extraBarcode);
                if (trimmedExtra != null) {
                    if (itemRepository.existsByTenantIdAndCompanyIdAndBarcode(tenantId, companyId, trimmedExtra)
                            && !trimmedExtra.equals(item.getBarcode())) {
                        throw new DuplicateItemBarcodeException(trimmedExtra);
                    }
                    ItemBarcode barcodeEntity = ItemBarcode.create(tenantId, companyId, item, trimmedExtra, null, null, false);
                    item.addBarcode(barcodeEntity);
                }
            }
        }

        Item saved = itemRepository.save(item);
        return itemMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ItemResponse activateItem(Long tenantId, Long companyId, Long itemId) {
        Item item = findOrThrow(tenantId, companyId, itemId);
        item.activate();
        return itemMapper.toResponse(itemRepository.save(item));
    }

    @Override
    @Transactional
    public ItemResponse deactivateItem(Long tenantId, Long companyId, Long itemId) {
        Item item = findOrThrow(tenantId, companyId, itemId);
        item.deactivate();
        return itemMapper.toResponse(itemRepository.save(item));
    }

    @Override
    @Transactional
    public void deleteItem(Long tenantId, Long companyId, Long itemId) {
        Item item = findOrThrow(tenantId, companyId, itemId);
        itemRepository.delete(item);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Loads an item the caller is allowed to act on.
     *
     * <p>The company predicate is the point: loading on tenant alone meant any
     * authenticated user in the tenant could read, edit, deactivate or delete another
     * company's item purely by guessing its id.
     *
     * <p>A miss reports {@code 404} whether the id belongs to another company or does
     * not exist at all. That is deliberate — distinguishing the two would confirm the
     * existence of a record the caller is not allowed to know about.
     */
    private Item findOrThrow(Long tenantId, Long companyId, Long itemId) {
        return itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, itemId)
                .orElseThrow(() -> new ItemNotFoundException(itemId));
    }
}
