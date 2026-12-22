package com.erp.platform.monolith;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Supplier;
import com.erp.business.inventory.domain.SupplierType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.SupplierRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceipt;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrder;
import com.erp.business.procurement.purchaseorder.infrastructure.persistence.PurchaseOrderRepository;
import com.erp.business.procurement.purchaserequisition.domain.PurchaseRequisition;
import com.erp.business.procurement.purchaserequisition.infrastructure.persistence.PurchaseRequisitionRepository;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.interfaces.rest.filter.BranchFilter;
import com.erp.platform.identity.interfaces.rest.filter.FiscalYearFilter;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class ProcurementFiscalYearMonolithIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private BranchFilter branchFilter;
    @Autowired private FiscalYearFilter fiscalYearFilter;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;

    @Autowired private TenantRepository tenantRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private CompanyFiscalYearRepository fiscalYearRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserBranchRepository userBranchRepository;
    @Autowired private UnitRepository unitRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private SupplierRepository supplierRepository;

    @Autowired private PurchaseRequisitionRepository requisitionRepository;
    @Autowired private PurchaseOrderRepository orderRepository;
    @Autowired private GoodsReceiptRepository goodsReceiptRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("ALTER TABLE procurement_document_sequences ADD COLUMN IF NOT EXISTS branch_id BIGINT NOT NULL DEFAULT 0");
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .addFilters(branchFilter, fiscalYearFilter)
                .build();
    }

    @Test
    @DisplayName("Procurement endpoints save company active fiscalYearId even if header sends stale/inactive/cross-company ID or is omitted")
    void procurementEndpointsPersistActiveCompanyFiscalYearOverStaleOrMissingHeader() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "FY-" + suffix,
                "Fiscal Year Test Tenant",
                "Fiscal Year Test Tenant",
                "fytest-" + suffix + "@erp.local",
                "9800000001",
                "https://erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        Company company = companyRepository.save(Company.create(
                tenantId,
                "FYCO-" + suffix,
                "Active FY Pvt Ltd",
                "600111222",
                "Kathmandu",
                "014000111",
                "fyco-" + suffix + "@erp.local",
                CompanyType.PRIVATE_LIMITED,
                BusinessType.GENERAL_RETAIL,
                FiscalYearType.NEPALI_BS,
                true));
        Long companyId = company.getId();

        Company otherCompany = companyRepository.save(Company.create(
                tenantId,
                "OTHER-" + suffix,
                "Other Co Pvt Ltd",
                "600111333",
                "Kathmandu",
                "014000222",
                "other-" + suffix + "@erp.local",
                CompanyType.PRIVATE_LIMITED,
                BusinessType.GENERAL_RETAIL,
                FiscalYearType.NEPALI_BS,
                true));
        CompanyFiscalYear otherCompanyFy = CompanyFiscalYear.create(
                tenantId, otherCompany.getId(), (short) 1, "Other Co FY", "2080-81",
                "2080-04-01", "2081-03-31", LocalDate.of(2023, 7, 17), LocalDate.of(2024, 7, 15), FiscalYearType.NEPALI_BS);
        otherCompanyFy.activate();
        otherCompanyFy = fiscalYearRepository.save(otherCompanyFy);

        CompanyFiscalYear inactiveOldFy = fiscalYearRepository.save(CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "Fiscal Year 2080/81", "2080-81",
                "2080-04-01", "2081-03-31", LocalDate.of(2023, 7, 17), LocalDate.of(2024, 7, 15), FiscalYearType.NEPALI_BS));

        CompanyFiscalYear activeFy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 2, "Fiscal Year 2083/84", "2083-84",
                "2083-04-01", "2084-03-31", LocalDate.of(2026, 7, 17), LocalDate.of(2027, 7, 16), FiscalYearType.NEPALI_BS);
        activeFy.activate();
        activeFy = fiscalYearRepository.save(activeFy);

        Branch branch = branchRepository.save(Branch.create(tenantId, companyId, "HQ" + suffix, "Head Office"));
        User user = User.create(
                tenantId, "procuser-" + suffix, "procuser-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Procurement", "User", null, null, null, branch.getId(), null);
        user.activate(Instant.now());
        user = userRepository.save(user);

        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), user.getId(), branch.getId(),
                tenantId, companyId, "system", Instant.now(), true));

        Unit unit = unitRepository.save(Unit.create(tenantId, companyId, "Piece", "PCS", UnitDimension.COUNT, "pc", 0, null, null, false));
        Warehouse warehouse = warehouseRepository.save(
                Warehouse.create(tenantId, companyId, "WH-" + suffix, "Main Warehouse",
                        WarehouseType.GENERAL, branch.getId(), "Kathmandu", "014000001"));
        Item item = itemRepository.save(Item.create(
                tenantId, companyId, "SKU-" + suffix, "Widget A", unit, new BigDecimal("100.00"), null));
        Supplier supplier = supplierRepository.save(Supplier.create(
                tenantId, companyId, "Himalayan Supplier", "SUP-" + suffix, SupplierType.DISTRIBUTOR,
                null, null, null, null, 30, "NPR"));

        String token = jwtService.generateAccessToken(
                user.getId().toString(),
                tenantId,
                user.getUsername(),
                user.getEmail(),
                "Procurement User",
                List.of("TENANT_ADMIN"),
                List.of(
                        PurchaseRequisitionPermissions.CREATE,
                        PurchaseRequisitionPermissions.VIEW,
                        PurchaseOrderPermissions.CREATE,
                        PurchaseOrderPermissions.APPROVE,
                        PurchaseOrderPermissions.VIEW,
                        ProcurementPermissions.GOODS_RECEIPT_CREATE,
                        ProcurementPermissions.GOODS_RECEIPT_VIEW
                ));

        // 1. Purchase Requisition created while stale inactive FY ID is sent -> saves activeFy.getId()
        String prBody = """
                {
                  "branchId": %d,
                  "requestDate": "%s",
                  "warehouseId": %d,
                  "warehouseCode": "%s",
                  "warehouseName": "%s",
                  "lines": [
                    {
                      "itemId": %d,
                      "itemCode": "%s",
                      "itemName": "%s",
                      "uomCode": "PCS",
                      "quantity": 5,
                      "estimatedUnitPrice": 100.00,
                      "taxRate": 13.00
                    }
                  ]
                }
                """.formatted(branch.getId(), LocalDate.now(), warehouse.getId(), warehouse.getCode(), warehouse.getName(),
                item.getId(), item.getSku(), item.getNameEn());

        MvcResult prResult = mockMvc.perform(post("/api/v1/procurement/purchase-requisitions")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", inactiveOldFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prBody))
                .andExpect(status().isCreated())
                .andReturn();
        Long prId = readId(prResult);
        PurchaseRequisition savedPr = requisitionRepository.findById(prId).orElseThrow();
        assertThat(savedPr.getFiscalYearId()).isEqualTo(activeFy.getId());
        assertThat(savedPr.getFiscalYearId()).isNotEqualTo(inactiveOldFy.getId());

        // 2. Cross-company X-Fiscal-Year-Id is rejected with 403; valid PO saves activeFy.getId()
        String directPoBody = """
                {
                  "supplierId": %d,
                  "supplierCode": "%s",
                  "supplierName": "%s",
                  "orderDate": "%s",
                  "branchId": %d,
                  "warehouseId": %d,
                  "warehouseCode": "%s",
                  "warehouseName": "%s",
                  "lines": [
                    {
                      "itemId": %d,
                      "itemCode": "%s",
                      "itemName": "%s",
                      "uomCode": "PCS",
                      "unitId": %d,
                      "quantity": 4,
                      "unitPrice": 120.00,
                      "taxRate": 13.00
                    }
                  ]
                }
                """.formatted(supplier.getId(), supplier.getCode(), supplier.getName(), LocalDate.now(),
                branch.getId(), warehouse.getId(), warehouse.getCode(), warehouse.getName(),
                item.getId(), item.getSku(), item.getNameEn(), unit.getId());

        mockMvc.perform(post("/api/v1/procurement/purchase-orders/direct")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", otherCompanyFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directPoBody))
                .andExpect(status().isForbidden());

        MvcResult poResult = mockMvc.perform(post("/api/v1/procurement/purchase-orders/direct")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(directPoBody))
                .andExpect(status().isCreated())
                .andReturn();
        Long poId = readId(poResult);
        PurchaseOrder savedPo = orderRepository.findById(poId).orElseThrow();
        assertThat(savedPo.getFiscalYearId()).isEqualTo(activeFy.getId());
        assertThat(savedPo.getFiscalYearId()).isNotEqualTo(otherCompanyFy.getId());

        // Approve PO so goods receipt can be recorded
        mockMvc.perform(post("/api/v1/procurement/purchase-orders/{id}/submit", poId)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/procurement/purchase-orders/{id}/approve", poId)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString()))
                .andExpect(status().isOk());

        // 3. Goods Receipt recorded without X-Fiscal-Year-Id header -> resolves activeFy.getId()
        String grnBody = """
                {
                  "purchaseOrderId": %d,
                  "receiptDate": "%s",
                  "warehouseId": %d
                }
                """.formatted(poId, LocalDate.now(), warehouse.getId());

        MvcResult grnResult = mockMvc.perform(post("/api/v1/procurement/goods-receipts")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(grnBody))
                .andExpect(status().isCreated())
                .andReturn();
        Long grnId = readId(grnResult);
        GoodsReceipt savedGrn = goodsReceiptRepository.findById(grnId).orElseThrow();
        assertThat(savedGrn.getFiscalYearId()).isEqualTo(activeFy.getId());

        // 4. Malformed X-Fiscal-Year-Id header is rejected at filter boundary with 400
        mockMvc.perform(get("/api/v1/procurement/purchase-orders")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", "bad-fy-id"))
                .andExpect(status().isBadRequest());

        // 5. Locked active fiscal year rejects procurement writes with 409, while GET reports remain accessible
        activeFy.lock("Year-end closing");
        fiscalYearRepository.saveAndFlush(activeFy);

        mockMvc.perform(post("/api/v1/procurement/purchase-orders/direct")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/procurement/purchase-orders")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branch.getId().toString())
                        .header("X-Fiscal-Year-Id", inactiveOldFy.getId().toString()))
                .andExpect(status().isOk());
    }

    private Long readId(MvcResult result) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        if (json.has("data") && json.get("data").has("id")) {
            return json.get("data").get("id").asLong();
        }
        return json.get("id").asLong();
    }
}
