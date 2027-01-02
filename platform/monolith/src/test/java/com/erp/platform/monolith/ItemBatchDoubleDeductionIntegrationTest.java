package com.erp.platform.monolith;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.ItemBatch;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemBatchRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService;
import com.erp.business.inventory.interfaces.batch.InboundBatchSerialRequest;
import com.erp.business.inventory.interfaces.batch.OutboundLotAllocation;
import com.erp.business.inventory.interfaces.batch.OutboundLotRequest;
import com.erp.business.pos.domain.PosPaymentMethod;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.domain.PosVatType;
import com.erp.business.pos.transaction.PosStockDeductionService;
import com.erp.business.sales.delivery.domain.DeliveryStatus;
import com.erp.business.sales.delivery.domain.SalesDelivery;
import com.erp.business.sales.delivery.domain.SalesDeliveryLine;
import com.erp.business.sales.delivery.infrastructure.persistence.SalesDeliveryRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.security.JwtAuthenticatedUser;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end guard against FEFO batch double-deduction:
 * GRN (10 + 2 free) -> Delivery OUT (5 + 1 free) -> SalesInvoice issueInvoice() -> POS checkout (2)
 * must leave {@code item_batches.quantity_on_hand} at 12 -> 6 -> 6 -> 4 (not 0).
 */
@SpringBootTest(classes = ErpMonolithApplication.class)
@ActiveProfiles("test")
class ItemBatchDoubleDeductionIntegrationTest {

    @Autowired private TenantRepository tenantRepository;
    @Autowired private CompanyService companyService;
    @Autowired private BranchRepository branchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UnitRepository unitRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private ItemBatchRepository itemBatchRepository;
    @Autowired private BatchSerialTrackingService batchSerialTrackingService;
    @Autowired private com.erp.business.inventory.interfaces.stock.StockMovementService stockMovementService;
    @Autowired private SalesDeliveryRepository salesDeliveryRepository;
    @Autowired private SalesInvoiceRepository salesInvoiceRepository;
    @Autowired private SalesInvoiceService salesInvoiceService;
    @Autowired private PosStockDeductionService posStockDeductionService;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GRN(10+2) -> Delivery OUT(5+1) -> SalesInvoice issue -> POS checkout(2) keeps batch on-hand 12->6->6->4")
    void invoiceIssueDoesNotDeductBatchAlreadyConsumedByPostedDelivery() {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);

        Tenant tenant = tenantRepository.save(Tenant.create(
                "DD-" + suffix, "Double Deduction Co", "Double Deduction Co",
                "dd-" + suffix + "@erp.local", "9800000200", "https://dd.erp.local",
                "Asia/Kathmandu", "NPR", "en", IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User adminUser = User.create(
                tenantId, "owner-" + suffix, "owner-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummy",
                "Owner", "Admin", null, null, null, null, null);
        adminUser.activate(Instant.now());
        adminUser = userRepository.save(adminUser);

        String pan = String.format("%09d", 850000000L + (System.nanoTime() % 99999999L));
        var company = companyService.createCompany(
                tenantId, adminUser.getId(),
                new com.erp.platform.identity.application.dto.CreateCompanyRequest(
                        "Batch Co " + suffix, pan, "Kathmandu", "014111222",
                        "bco-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED, BusinessType.GENERAL_RETAIL,
                        FiscalYearType.NEPALI_BS, true, pan, null, null,
                        "Putalisadak", "29", "Street", null, null, null));
        Long companyId = company.id();
        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        Warehouse whMain = warehouseRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "WH-MAIN")
                .orElseThrow();
        Long branchId = hoBranch.getId();
        Long warehouseId = whMain.getId();

        Unit unit = unitRepository.save(Unit.create(
                tenantId, companyId, "Bottle", "BTL", UnitDimension.COUNT, "btl", 0, null, null, false));
        Item item = Item.create(
                tenantId, companyId, "ITM-" + suffix, "Sunflower Cooking Oil (1L)", unit,
                new BigDecimal("500"),
                Item.ItemChanges.builder()
                        .itemType(com.erp.business.inventory.domain.ItemType.GOODS)
                        .isInventoryTracked(true).isBatchTracked(true).isExpiryTracked(true).build());
        item = itemRepository.save(item);
        Long itemId = item.getId();

        JwtAuthenticatedUser principal = new JwtAuthenticatedUser(
                adminUser.getId().toString(), adminUser.getUsername(), adminUser.getEmail(),
                "Owner Admin", tenantId, List.of("TENANT_ADMIN"), List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
        TenantContext.setTenantId(tenantId.toString());
        RequestContext.setTenantId(tenantId.toString());
        RequestContext.setCompanyId(companyId.toString());
        RequestContext.setUserId(adminUser.getId().toString());
        BranchContext.setScope(new BranchContext.BranchScope(branchId, Set.of(branchId), true));

        LocalDate expiry = LocalDate.now().plusYears(1);
        String batchNo = "B-001";

        // 0. GRN stock receipt (IN 12 = 10 + 2 free) so the warehouse ledger matches the batch.
        stockMovementService.postReceipt(tenantId, companyId, new com.erp.business.inventory.interfaces.stock.StockReceiptRequest(
                "GOODS_RECEIPT", 9001L, "GRN" + suffix, Instant.now(), "owner", "GRN",
                List.of(new com.erp.business.inventory.interfaces.stock.StockMovementLineRequest(
                        warehouseId, itemId, "BTL", new BigDecimal("12"), new BigDecimal("500"),
                        batchNo, expiry, new BigDecimal("2"), null)),
                branchId));

        // 1. GRN: 10 + 2 free = 12 -> batch quantity_on_hand 12
        batchSerialTrackingService.recordInbound(new InboundBatchSerialRequest(
                tenantId, companyId, branchId, itemId, new BigDecimal("12"), new BigDecimal("500"),
                batchNo, null, expiry, null, null, warehouseId));
        assertThat(batchQuantity(tenantId, companyId, branchId, itemId, batchNo))
                .isEqualByComparingTo("12");

        // 2. Delivery OUT: 5 + 1 free = 6 (this is what SalesDeliveryServiceImpl.postDelivery does)
        OutboundLotAllocation deliveryAlloc = batchSerialTrackingService.allocateOutbound(
                new OutboundLotRequest(tenantId, companyId, branchId, itemId, new BigDecimal("6"),
                        null, null, LocalDate.now(), null, warehouseId));
        assertThat(deliveryAlloc.batchNumber()).isEqualTo(batchNo);
        assertThat(batchQuantity(tenantId, companyId, branchId, itemId, batchNo))
                .isEqualByComparingTo("6");

        // The delivery also issues the stock (OUT 6) so the ledger matches.
        stockMovementService.postIssue(tenantId, companyId, new com.erp.business.inventory.interfaces.stock.StockReceiptRequest(
                "SALES_DELIVERY", 9002L, "DEL" + suffix, Instant.now(), "owner", "Delivery OUT",
                List.of(new com.erp.business.inventory.interfaces.stock.StockMovementLineRequest(
                        warehouseId, itemId, "BTL", new BigDecimal("6"), null, batchNo, expiry,
                        new BigDecimal("1"), null)),
                branchId));

        // Persist the POSTED delivery + its line (batch carried on the line) and link the invoice to it.
        SalesDelivery delivery = SalesDelivery.draft(
                "DEL-" + suffix, 70L, "SO-" + suffix, 55L, "C-55", "Buyer",
                warehouseId, "WH-MAIN", "Main Store", LocalDate.now(), 1L, branchId, "Delivery");
        delivery.assignScope(tenantId, companyId);
        delivery.addLine(SalesDeliveryLine.create(
                1, 1, itemId, item.getSku(), item.getNameEn(), "BTL",
                new BigDecimal("5"), new BigDecimal("1"), "Delivery", batchNo, expiry));
        delivery.post("owner");
        delivery = salesDeliveryRepository.saveAndFlush(delivery);

        // 3. SalesInvoice created from the delivery -> issueInvoice() must NOT deduct the batch again
        SalesInvoice invoice = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), 70L, "SO-" + suffix, delivery.getId(), delivery.getDeliveryNumber(),
                55L, "C-55", "Buyer", "601234567", LocalDate.now(), LocalDate.now(),
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, branchId, null);
        invoice.assignScope(tenantId, companyId);
        invoice.addLine(SalesInvoiceLine.create(
                1, itemId, item.getSku(), item.getNameEn(), "BTL",
                new BigDecimal("5"), new BigDecimal("500"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), null, null, BigDecimal.ZERO));
        invoice.getLines().get(0).assignFreeQty(new BigDecimal("1"));
        invoice = salesInvoiceRepository.saveAndFlush(invoice);

        salesInvoiceService.issueInvoice(tenantId, companyId, invoice.getId());
        assertThat(salesInvoiceRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, invoice.getId())
                .orElseThrow().getStatus()).isEqualTo(SalesInvoiceStatus.ISSUED);
        // Batch must be unchanged (6) after the invoice is issued.
        assertThat(batchQuantity(tenantId, companyId, branchId, itemId, batchNo))
                .isEqualByComparingTo("6");

        // 4. POS checkout for 2 -> batch quantity_on_hand 6 -> 4
        PosTransaction tx = PosTransaction.builder()
                .transactionNumber("POS-" + suffix)
                .sessionId(10L)
                .registerId(1L)
                .warehouseId(warehouseId)
                .warehouseCode("WH-MAIN")
                .warehouseName("Main Store")
                .customerCode("WALK-IN")
                .customerName("Walk-in Customer")
                .cashierId("owner")
                .cashierName("Owner")
                .transactionDate(LocalDate.now())
                .transactionDateNp("2082-04-01")
                .status(PosTransactionStatus.OPEN)
                .branchId(branchId)
                .fiscalYearId(1L)
                .build();
        tx.assignScope(tenantId, companyId);
        org.springframework.test.util.ReflectionTestUtils.setField(tx, "id", 9001L);
        PosTransactionLine line = PosTransactionLine.of(
                1, itemId, item.getSku(), item.getNameEn(), null, "BTL",
                new BigDecimal("2"), new BigDecimal("500"), BigDecimal.ZERO,
                PosVatType.TAXABLE, new BigDecimal("13"), null);
        tx.addLine(line);

        posStockDeductionService.deductForCheckout(tx, tx.getTransactionNumber(), tx.getLines(), Map.of());

        assertThat(batchQuantity(tenantId, companyId, branchId, itemId, batchNo))
                .isEqualByComparingTo("4");
    }

    private BigDecimal batchQuantity(Long tenantId, Long companyId, Long branchId, Long itemId, String batchNumber) {
        return itemBatchRepository.findBatches(tenantId, companyId, branchId, itemId, true).stream()
                .filter(b -> batchNumber.equals(b.getBatchNumber()))
                .findFirst()
                .map(ItemBatch::getQuantityOnHand)
                .orElseThrow(() -> new AssertionError("Batch " + batchNumber + " not found"));
    }
}