package com.erp.platform.monolith;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.BranchService;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.dto.BranchResponse;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.CreateBranchRequest;
import com.erp.platform.identity.application.dto.CreateCompanyRequest;
import com.erp.platform.identity.application.security.JwtAuthenticatedUser;
import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.domain.Action;
import com.erp.platform.identity.domain.ActionEntity;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.DataScope;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.Permission;
import com.erp.platform.identity.domain.ResourceMaster;
import com.erp.platform.identity.domain.ResourceStatus;
import com.erp.platform.identity.domain.Role;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.UserRole;
import com.erp.platform.identity.infrastructure.persistence.ActionRepository;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.PermissionRepository;
import com.erp.platform.identity.infrastructure.persistence.ResourceMasterRepository;
import com.erp.platform.identity.infrastructure.persistence.RoleRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRoleRepository;
import com.erp.platform.identity.interfaces.rest.filter.BranchFilter;
import com.erp.platform.identity.interfaces.rest.filter.FiscalYearFilter;
import com.erp.platform.tenant.domain.IsolationStrategy;
import com.erp.platform.tenant.domain.Tenant;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end monolith HTTP integration test proving strict branch-level isolation
 * across warehouses, stock on-hand, and stock valuation between Head Office (HO)
 * and Janakpur Branch (JNK).
 */
@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class InventoryBranchIsolationIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private BranchFilter branchFilter;
    @Autowired private FiscalYearFilter fiscalYearFilter;
    @Autowired private JwtService jwtService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private CompanyService companyService;
    @Autowired private BranchService branchService;
    @Autowired private BranchRepository branchRepository;
    @Autowired private CompanyFiscalYearRepository fiscalYearRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserBranchRepository userBranchRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ResourceMasterRepository resourceMasterRepository;
    @Autowired private ActionRepository actionRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private UnitRepository unitRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private StockMovementService stockMovementService;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("User scoped to Janakpur Branch (JNK) sees 0 rows and 0.00 valuation when stock only exists in HO WH-MAIN, and only sees JNK warehouses")
    void janakpurUserIsStrictlyIsolatedFromHeadOfficeStockAndWarehouses() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "JNK-" + suffix,
                "Nepal Distribution Co",
                "Nepal Distribution Co",
                "ndc-" + suffix + "@erp.local",
                "9800000100",
                "https://ndc.erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User adminUser = User.create(
                tenantId, "owner-" + suffix, "owner-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Owner", "Admin", null, null, null, null, null);
        adminUser.activate(Instant.now());
        adminUser = userRepository.save(adminUser);

        String pan = String.format("%09d", 800000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "Everest Trading " + suffix,
                        pan,
                        "Kathmandu",
                        "014111111",
                        "co-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.GENERAL_RETAIL,
                        FiscalYearType.NEPALI_BS,
                        true,
                        pan,
                        null,
                        null,
                        "Putalisadak",
                        "29",
                        "Street",
                        null,
                        null,
                        null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        Warehouse whMain = warehouseRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "WH-MAIN")
                .orElseThrow();
        assertThat(whMain.getBranchId()).isEqualTo(hoBranch.getId());

        // Creating Janakpur Branch (JNK) auto-provisions WH-JNK linked to JNK
        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Branch", "Janakpurdham", "4", null, null, null));
        assertThat(jnkBranch.defaultWarehouseId()).isNotNull();
        Warehouse whJnk = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, jnkBranch.defaultWarehouseId())
                .orElseThrow();
        assertThat(whJnk.getCode()).isEqualTo("WH-JNK");
        assertThat(whJnk.getBranchId()).isEqualTo(jnkBranch.id());

        // Seed stock ONLY in Head Office (HO) Main Store (WH-MAIN): 10 PCS @ 500.00 = 5,000.00
        Unit pcs = unitRepository.save(Unit.create(
                tenantId, companyId, "Piece", "PCS", UnitDimension.COUNT, "pc", 0, null, null, false));
        Item item = itemRepository.save(Item.create(
                tenantId, companyId, "SKU-HO-" + suffix, "Basmati Rice 25KG", pcs,
                new BigDecimal("600.00"),
                Item.ItemChanges.builder().purchasePrice(new BigDecimal("500.00")).build()));

        JwtAuthenticatedUser adminPrincipal = new JwtAuthenticatedUser(
                adminUser.getId().toString(), adminUser.getUsername(), adminUser.getEmail(),
                "Owner Admin", tenantId, List.of("TENANT_ADMIN"), List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                adminPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
        TenantContext.setTenantId(tenantId.toString());
        RequestContext.setTenantId(tenantId.toString());
        RequestContext.setCompanyId(companyId.toString());
        RequestContext.setUserId(adminUser.getId().toString());
        BranchContext.setScope(new BranchContext.BranchScope(hoBranch.getId(), java.util.Set.of(hoBranch.getId()), true));

        stockMovementService.postReceipt(tenantId, companyId, new StockReceiptRequest(
                "OPENING_STOCK", 7001L, "OPN-" + suffix, Instant.now(), "owner", "HO initial stock",
                List.of(new StockMovementLineRequest(
                        whMain.getId(), item.getId(), "PCS",
                        new BigDecimal("10.00"), new BigDecimal("500.00"), null, null)),
                hoBranch.getId()));

        // Create a branch-restricted user assigned ONLY to Janakpur Branch (JNK)
        User jnkUser = User.create(
                tenantId, "jnkuser-" + suffix, "jnk-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Janakpur", "Manager", null, null, null, jnkBranch.id(), null);
        jnkUser.activate(Instant.now());
        jnkUser = userRepository.save(jnkUser);

        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), jnkUser.getId(), jnkBranch.id(),
                tenantId, companyId, "system", Instant.now(), true));

        Role jnkRole = ensureInventoryRole(tenantId, "JNK_INVENTORY_" + suffix);
        userRoleRepository.save(UserRole.assign(
                jnkUser.getId(), jnkRole.getId(), tenantId, "system", Instant.now(), null, true));

        Long fyId = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .get(0).getId();

        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String jnkToken = jwtService.generateAccessToken(
                jnkUser.getId().toString(), tenantId, jnkUser.getUsername(),
                jnkUser.getEmail(), "Janakpur Manager",
                List.of(jnkRole.getRoleCode()),
                List.of("INVENTORY_VIEW", "WAREHOUSE_VIEW", "WAREHOUSE_CREATE"));

        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"),
                List.of("INVENTORY_VIEW", "WAREHOUSE_VIEW", "WAREHOUSE_CREATE"));

        // 1. Janakpur user querying GET /api/v1/inventory/stock/valuation gets 0 rows and 0.00 valuation
        mockMvc.perform(get("/api/v1/inventory/stock/valuation")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOnHandValue").value(0))
                .andExpect(jsonPath("$.totalReservedValue").value(0))
                .andExpect(jsonPath("$.totalAvailableValue").value(0))
                .andExpect(jsonPath("$.itemsValued").value(0))
                .andExpect(jsonPath("$.rows.content").isEmpty())
                .andExpect(jsonPath("$.rows.totalElements").value(0));

        // 2. Janakpur user querying GET /api/v1/inventory/stock/on-hand gets 0 rows
        mockMvc.perform(get("/api/v1/inventory/stock/on-hand")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        // 3. Janakpur user passing HO WH-MAIN warehouseId explicitly gets 403 Forbidden
        mockMvc.perform(get("/api/v1/inventory/stock/valuation")
                        .param("warehouseId", whMain.getId().toString())
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/inventory/stock/on-hand")
                        .param("warehouseId", whMain.getId().toString())
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 3b. Summary, ledger, low-stock, negative-stock, aging, and stock-balances/alerts also return 0 rows for JNK
        String fromIso = Instant.now().minusSeconds(3600).toString();
        String toIso = Instant.now().plusSeconds(3600).toString();

        mockMvc.perform(get("/api/v1/inventory/stock/summary")
                        .param("from", fromIso)
                        .param("to", toIso)
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows").isEmpty())
                .andExpect(jsonPath("$.totalClosing").value(0));

        mockMvc.perform(get("/api/v1/inventory/stock/ledger")
                        .param("itemId", item.getId().toString())
                        .param("from", fromIso)
                        .param("to", toIso)
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows").isEmpty())
                .andExpect(jsonPath("$.closingBalance").value(0));

        mockMvc.perform(get("/api/v1/inventory/stock/low-stock")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/inventory/stock/negative")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/inventory/stock/aging")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/inventory/stock-balances/alerts")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        // 4. Janakpur user listing warehouses only sees WH-JNK (not WH-MAIN)
        mockMvc.perform(get("/api/v1/inventory/warehouses")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].code").value("WH-JNK"))
                .andExpect(jsonPath("$.content[0].branchId").value(jnkBranch.id().intValue()));

        mockMvc.perform(get("/api/v1/inventory/warehouses/active")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value("WH-JNK"));

        // 5. Janakpur user cannot bypass via includeAllBranches=true
        mockMvc.perform(get("/api/v1/inventory/warehouses")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 6. Creating a warehouse without branchId in payload binds active BranchContext (JNK)
        mockMvc.perform(post("/api/v1/inventory/warehouses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"WH-JNK-2\",\"name\":\"Janakpur Cold Store\",\"type\":\"COLD_STORAGE\"}")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.branchId").value(jnkBranch.id().intValue()));

        // 7. Head Office user sees WH-MAIN stock and 5,000.00 valuation
        mockMvc.perform(get("/api/v1/inventory/stock/valuation")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemsValued").value(1))
                .andExpect(jsonPath("$.totalOnHandValue").value(5000.0))
                .andExpect(jsonPath("$.rows.content[0].warehouseCode").value("WH-MAIN"));

        // 8. Company-wide admin with includeAllBranches=true sees all 3 warehouses
        mockMvc.perform(get("/api/v1/inventory/warehouses")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    private Role ensureInventoryRole(Long tenantId, String roleCode) {
        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ActionEntity createAction = actionRepository.findByActionCode("CREATE")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.CREATE, true)));
        ResourceMaster invRes = resourceMasterRepository.findByResourceCode("INVENTORY")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "INVENTORY", "Inventory", "INVENTORY", "Inventory", ResourceStatus.ACTIVE, true)));
        ResourceMaster whRes = resourceMasterRepository.findByResourceCode("WAREHOUSE")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "WAREHOUSE", "Warehouse", "INVENTORY", "Warehouse", ResourceStatus.ACTIVE, true)));

        Permission invView = permissionRepository.findByPermissionCode("INVENTORY_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, invRes, viewAction, "View Inventory", "View inventory")));
        Permission whView = permissionRepository.findByPermissionCode("WAREHOUSE_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, whRes, viewAction, "View Warehouses", "View warehouses")));
        Permission whCreate = permissionRepository.findByPermissionCode("WAREHOUSE_CREATE")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, whRes, createAction, "Create Warehouse", "Create warehouse")));

        Role role = Role.createCustom(tenantId, roleCode, "Branch Inventory", "Branch-scoped inventory user");
        role.assignPermission(invView, DataScope.ALL, "system");
        role.assignPermission(whView, DataScope.ALL, "system");
        role.assignPermission(whCreate, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}
