package com.erp.business.inventory.interfaces.rest;

import com.erp.business.inventory.shared.security.InventoryPermissions;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;

import com.erp.business.inventory.domain.TaxabilityType;
import com.erp.business.inventory.items.ItemCsvService;
import com.erp.business.inventory.items.ItemService;
import com.erp.business.inventory.items.barcode.BarcodeLabelPdfService;
import com.erp.business.inventory.items.barcode.BarcodeLabelsPdfRequest;
import com.erp.business.inventory.items.barcode.GeneratedBarcodeResponse;
import com.erp.business.inventory.items.barcode.InStoreBarcodeService;
import com.erp.business.inventory.items.dto.CreateItemRequest;
import com.erp.business.inventory.items.dto.ItemImportResult;
import com.erp.business.inventory.items.dto.ItemListResponse;
import com.erp.business.inventory.items.dto.ItemResponse;
import com.erp.business.inventory.items.dto.UpdateItemRequest;
import com.erp.platform.business.context.BusinessContextAccessor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/items")
@RequiredArgsConstructor
@RequiresModule({"INVENTORY", "SALES", "PROCUREMENT", "POS"})
public class ItemController {

    private final ItemService itemService;
    private final ItemCsvService itemCsvService;
    private final BusinessContextAccessor context;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private InStoreBarcodeService inStoreBarcodeService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BarcodeLabelPdfService barcodeLabelPdfService;

    @PostMapping("/barcodes/generate")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_CREATE, InventoryPermissions.PRODUCT_UPDATE}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<GeneratedBarcodeResponse> generateInStoreBarcode() {
        if (inStoreBarcodeService == null) {
            throw new IllegalStateException("In-store barcode generator service is not configured");
        }
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        String barcode = inStoreBarcodeService.generateNextEan13(tenantId, companyId);
        return ResponseEntity.ok(new GeneratedBarcodeResponse(barcode, "EAN_13"));
    }

    @PostMapping(value = "/barcodes/labels-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<byte[]> generateBarcodeLabelsPdf(@Valid @RequestBody BarcodeLabelsPdfRequest request) {
        if (barcodeLabelPdfService == null) {
            throw new IllegalStateException("Barcode label PDF service is not configured");
        }
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        byte[] pdf = barcodeLabelPdfService.generateLabelsPdf(tenantId, companyId, request);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"barcode-labels.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping
    @RequiresPermission(InventoryPermissions.PRODUCT_CREATE)
    public ResponseEntity<ItemResponse> createItem(
            @Valid @RequestBody CreateItemRequest request,
            UriComponentsBuilder uriBuilder) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.createItem(tenantId, companyId, request);
        return ResponseEntity
                .created(uriBuilder.path("/api/v1/inventory/items/{id}").buildAndExpand(response.id()).toUri())
                .body(response);
    }

    @GetMapping(value = "/csv/template", produces = "text/csv; charset=UTF-8")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<byte[]> downloadCsvTemplate() {
        byte[] csv = itemCsvService.generateTemplateCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"items_template.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    @GetMapping(value = "/csv/export", produces = "text/csv; charset=UTF-8")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<byte[]> exportItemsCsv() {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        byte[] csv = itemCsvService.exportItemsCsv(tenantId, companyId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"items_export.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    @PostMapping(value = "/csv/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(InventoryPermissions.PRODUCT_CREATE)
    public ResponseEntity<ItemImportResult> importItemsCsv(
            @RequestParam("file") MultipartFile file) throws IOException {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemImportResult result = itemCsvService.importItemsCsv(tenantId, companyId, file.getInputStream());
        return ResponseEntity.ok(result);
    }

    @GetMapping
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<Page<ItemListResponse>> listItems(Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.listItems(tenantId, companyId, pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/search")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<Page<ItemListResponse>> searchItems(
            @RequestParam String query,
            Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.searchItems(tenantId, companyId, query, pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/active")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<Page<ItemListResponse>> listActiveItems(Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.listActiveItems(tenantId, companyId, pageable);
        return ResponseEntity.ok(page);
    }

    /**
     * Returns active items that may appear on a Purchase Order or Requisition.
     *
     * <p>Procurement module calls this endpoint to populate its item-picker so that
     * users are never offered a FINISHED_GOODS or SERVICE item to purchase.
     */
    @GetMapping("/components")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<Page<ItemListResponse>> listComponentItems(Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.listActiveItems(tenantId, companyId, pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/purchasable")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_VIEW, "PURCHASE_ORDER_VIEW", "PR_VIEW"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<Page<ItemListResponse>> listPurchasableItems(Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.listPurchasableItems(tenantId, companyId, pageable);
        return ResponseEntity.ok(page);
    }

    /**
     * Returns active items that may appear on a Sales Invoice, Sales Order, or POS transaction.
     *
     * <p>Sales and POS modules call this endpoint to populate their item-pickers so that
     * users are never offered a RAW_MATERIAL or CONSUMABLE item to sell.
     */
    @GetMapping("/sellable")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_VIEW, "SALES_ORDER_VIEW", "SALES_INVOICE_VIEW", "POS_TRANSACTION_VIEW", "POS_SCAN"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<Page<ItemListResponse>> listSellableItems(Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.listSellableItems(tenantId, companyId, pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/by-category/{categoryId}")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<Page<ItemListResponse>> listItemsByCategory(
            @PathVariable Long categoryId,
            Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.listItemsByCategory(tenantId, companyId, categoryId, pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/by-taxability/{taxabilityType}")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<Page<ItemListResponse>> listItemsByTaxability(
            @PathVariable TaxabilityType taxabilityType,
            Pageable pageable) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Page<ItemListResponse> page = itemService.listItemsByTaxability(tenantId, companyId, taxabilityType, pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/by-sku/{sku}")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<ItemResponse> getItemBySku(@PathVariable String sku) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.getItemBySku(tenantId, companyId, sku);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/by-barcode/{barcode}")
    @RequiresPermission(value = {InventoryPermissions.PRODUCT_VIEW, "POS_SCAN"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<ItemResponse> getItemByBarcode(@PathVariable String barcode) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.getItemByBarcode(tenantId, companyId, barcode);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{itemId}")
    @RequiresPermission(InventoryPermissions.PRODUCT_VIEW)
    public ResponseEntity<ItemResponse> getItemById(@PathVariable Long itemId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.getItemById(tenantId, companyId, itemId);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{itemId}")
    @RequiresPermission(InventoryPermissions.PRODUCT_UPDATE)
    public ResponseEntity<ItemResponse> updateItem(
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateItemRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.updateItem(tenantId, companyId, itemId, request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{itemId}")
    @RequiresPermission(InventoryPermissions.PRODUCT_UPDATE)
    public ResponseEntity<ItemResponse> patchItem(
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateItemRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.updateItem(tenantId, companyId, itemId, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{itemId}/activate")
    @RequiresPermission(InventoryPermissions.PRODUCT_UPDATE)
    public ResponseEntity<ItemResponse> activateItem(@PathVariable Long itemId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.activateItem(tenantId, companyId, itemId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{itemId}/deactivate")
    @RequiresPermission(InventoryPermissions.PRODUCT_UPDATE)
    public ResponseEntity<ItemResponse> deactivateItem(@PathVariable Long itemId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        ItemResponse response = itemService.deactivateItem(tenantId, companyId, itemId);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{itemId}")
    @RequiresPermission(InventoryPermissions.PRODUCT_DELETE)
    public ResponseEntity<Void> deleteItem(@PathVariable Long itemId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        itemService.deleteItem(tenantId, companyId, itemId);
        return ResponseEntity.noContent().build();
    }
}
