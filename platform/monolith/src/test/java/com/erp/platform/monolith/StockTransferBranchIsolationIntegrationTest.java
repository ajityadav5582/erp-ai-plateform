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
import com.erp.platform.identity.domain.ActionStatus;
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
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end monolith HTTP integration test for GET/POST /api/v1/inventory/stock-transfers
 * and cross-branch dispatch/receive visibility between Head Office (HO), Janakpur (JNK),
 * and an unrelated branch (PKR).
 */
@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class StockTransferBranchIsolationIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private BranchFilter branchFilter;
    @Autowired private FiscalYearFilter fiscalYearFilter;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;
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
    @DisplayName("GET/POST /api/v1/inventory/stock-transfers supports HO -> JNK cross-branch transfer and branch-scoped visibility")
    void crossBranchStockTransferSucceedsAndIsVisibleToSourceAndDestinationBranchesOnly() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "TRF-" + suffix,
                "AK Restaurant Group",
                "AK Restaurant Group",
                "ak-" + suffix + "@erp.local",
                "9800000200",
                "https://ak.erp.local",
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

        String pan = String.format("%09d", 700000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "AK Restaurant " + suffix,
                        pan,
                        "Kathmandu",
                        "014111111",
                        "ak-co-" + suffix + "@erp.local",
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

        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Branch", "Janakpurdham", "4", null, null, null));
        Warehouse whJnk = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, jnkBranch.defaultWarehouseId())
                .orElseThrow();

        BranchResponse pkrBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("PKR", "Pokhara Branch", "Pokhara", "6", null, null, null));

        // 4th branch created directly without provisioning a warehouse to verify empty-warehouseIds guard returns 200 empty page
        Branch zeroWhBranch = branchRepository.save(Branch.create(
                tenantId, companyId, "BRT", "Biratnagar Desk"));

        Unit pcs = unitRepository.save(Unit.create(
                tenantId, companyId, "Piece", "PCS", UnitDimension.COUNT, "pc", 0, null, null, false));
        Item item = itemRepository.save(Item.create(
                tenantId, companyId, "SKU-TRF-" + suffix, "Momo Steamer Tray", pcs,
                new BigDecimal("1200.00"),
                Item.ItemChanges.builder().purchasePrice(new BigDecimal("800.00")).build()));

        // Seed opening stock of 10 PCS into HO WH-MAIN
        JwtAuthenticatedUser adminPrincipal = new JwtAuthenticatedUser(
                adminUser.getId().toString(), adminUser.getUsername(), adminUser.getEmail(),
                "Owner Admin", tenantId, List.of("TENANT_ADMIN"), List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                adminPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
        TenantContext.setTenantId(tenantId.toString());
        RequestContext.setTenantId(tenantId.toString());
        RequestContext.setCompanyId(companyId.toString());
        RequestContext.setUserId(adminUser.getId().toString());
        BranchContext.setScope(new BranchContext.BranchScope(hoBranch.getId(), Set.of(hoBranch.getId()), true));

        stockMovementService.postReceipt(tenantId, companyId, new StockReceiptRequest(
                "OPENING_STOCK", 8001L, "OPN-TRF-" + suffix, Instant.now(), "owner", "Initial HO stock",
                List.of(new StockMovementLineRequest(
                        whMain.getId(), item.getId(), "PCS",
                        new BigDecimal("10.00"), new BigDecimal("800.00"), null, null)),
                hoBranch.getId()));

        Role transferRole = ensureTransferRole(tenantId, "TRF_BRANCH_USER_" + suffix);

        User ryUser = createBranchUser(tenantId, companyId, jnkBranch.id(), "ry-" + suffix, transferRole);
        User pkrUser = createBranchUser(tenantId, companyId, pkrBranch.id(), "pkr-" + suffix, transferRole);

        Long fyId = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .get(0).getId();

        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        List<String> transferPerms = List.of(
                "STOCK_TRANSFER_VIEW",
                "STOCK_TRANSFER_CREATE",
                "STOCK_TRANSFER_DISPATCH",
                "STOCK_TRANSFER_RECEIVE",
                "STOCK_TRANSFER_CANCEL",
                "INVENTORY_VIEW");
        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"), transferPerms);
        String ryToken = jwtService.generateAccessToken(
                ryUser.getId().toString(), tenantId, ryUser.getUsername(),
                ryUser.getEmail(), "RY Janakpur",
                List.of(transferRole.getRoleCode()), transferPerms);
        String pkrToken = jwtService.generateAccessToken(
                pkrUser.getId().toString(), tenantId, pkrUser.getUsername(),
                pkrUser.getEmail(), "PKR Manager",
                List.of(transferRole.getRoleCode()), transferPerms);

        // 1. Initial GET /api/v1/inventory/stock-transfers returns 200 OK (empty list, with sort & omitted term)
        mockMvc.perform(get("/api/v1/inventory/stock-transfers")
                        .param("page", "0")
                        .param("size", "20")
                        .param("sort", "createdAt,desc")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // 2. Branch with zero warehouses also gets 200 OK empty page instead of IN () SQL 500
        mockMvc.perform(get("/api/v1/inventory/stock-transfers")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", zeroWhBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // 3. Non-admin RY (JNK) cannot request includeAllBranches=true
        mockMvc.perform(get("/api/v1/inventory/stock-transfers")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 3b. Cross-branch destination warehouse lookup returns all company active warehouses with branch metadata
        // even for branch-restricted user RY (without hasAllBranchAccess)
        mockMvc.perform(get("/api/v1/inventory/warehouses/transfer-destinations")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.code == 'WH-MAIN')].branchCode").value("HO"))
                .andExpect(jsonPath("$[?(@.code == 'WH-JNK')].branchCode").value("JNK"))
                .andExpect(jsonPath("$[?(@.code == 'WH-JNK')].branchName").value("Janakpur Branch"));

        // 4. RY (JNK) cannot create a transfer shipping FROM HO WH-MAIN
        String createPayload = objectMapper.writeValueAsString(java.util.Map.of(
                "sourceWarehouseId", whMain.getId(),
                "destinationWarehouseId", whJnk.getId(),
                "transferDate", "2026-08-01",
                "notes", "Replenish Janakpur",
                "lines", List.of(java.util.Map.of(
                        "itemId", item.getId(),
                        "uomId", pcs.getId(),
                        "requestedQuantity", 3))));

        mockMvc.perform(post("/api/v1/inventory/stock-transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload)
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 5. HO admin creates cross-branch transfer WH-MAIN (HO) -> WH-JNK (JNK)
        MvcResult createResult = mockMvc.perform(post("/api/v1/inventory/stock-transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.sourceWarehouseId").value(whMain.getId().intValue()))
                .andExpect(jsonPath("$.sourceBranchCode").value("HO"))
                .andExpect(jsonPath("$.destinationWarehouseId").value(whJnk.getId().intValue()))
                .andExpect(jsonPath("$.destinationBranchCode").value("JNK"))
                .andExpect(jsonPath("$.destinationBranchName").value("Janakpur Branch"))
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].itemSku").value("SKU-TRF-" + suffix))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long transferId = createdJson.get("id").asLong();
        String transferNumber = createdJson.get("transferNumber").asText();
        assertThat(transferNumber).startsWith("TRF-");

        // 6. Both HO and JNK see the transfer; PKR does not
        mockMvc.perform(get("/api/v1/inventory/stock-transfers")
                        .param("sort", "createdAt,desc")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value((int) transferId));

        mockMvc.perform(get("/api/v1/inventory/stock-transfers")
                        .param("term", "TRF")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value((int) transferId));

        mockMvc.perform(get("/api/v1/inventory/stock-transfers")
                        .header("Authorization", "Bearer " + pkrToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", pkrBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/inventory/stock-transfers/" + transferId)
                        .header("Authorization", "Bearer " + pkrToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", pkrBranch.id().toString()))
                .andExpect(status().isForbidden());

        // 7. HO dispatches, JNK receives, and both branch valuations update cleanly
        mockMvc.perform(post("/api/v1/inventory/stock-transfers/" + transferId + "/dispatch")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        mockMvc.perform(post("/api/v1/inventory/stock-transfers/" + transferId + "/receive")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        mockMvc.perform(get("/api/v1/inventory/stock/valuation")
                        .header("Authorization", "Bearer " + ryToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemsValued").value(1))
                .andExpect(jsonPath("$.totalOnHandValue").value(2400.0));
    }

    private User createBranchUser(Long tenantId, Long companyId, Long branchId, String username, Role role) {
        User user = User.create(
                tenantId, username, username + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Branch", "User", null, null, null, branchId, null);
        user.activate(Instant.now());
        user = userRepository.save(user);
        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), user.getId(), branchId,
                tenantId, companyId, "system", Instant.now(), true));
        userRoleRepository.save(UserRole.assign(
                user.getId(), role.getId(), tenantId, "system", Instant.now(), null, true));
        return user;
    }

    private Role ensureTransferRole(Long tenantId, String roleCode) {
        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ActionEntity createAction = actionRepository.findByActionCode("CREATE")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.CREATE, true)));
        ActionEntity dispatchAction = actionRepository.findByActionCode("DISPATCH")
                .orElseGet(() -> actionRepository.save(ActionEntity.create(
                        "DISPATCH", "Dispatch", "Dispatch stock transfer", ActionStatus.ACTIVE, false)));
        ActionEntity receiveAction = actionRepository.findByActionCode("RECEIVE")
                .orElseGet(() -> actionRepository.save(ActionEntity.create(
                        "RECEIVE", "Receive", "Receive stock transfer", ActionStatus.ACTIVE, false)));
        ActionEntity cancelAction = actionRepository.findByActionCode("CANCEL")
                .orElseGet(() -> actionRepository.save(ActionEntity.create(
                        "CANCEL", "Cancel", "Cancel stock transfer", ActionStatus.ACTIVE, false)));

        ResourceMaster invRes = resourceMasterRepository.findByResourceCode("INVENTORY")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "INVENTORY", "Inventory", "INVENTORY", "Inventory", ResourceStatus.ACTIVE, true)));
        ResourceMaster trfRes = resourceMasterRepository.findByResourceCode("STOCK_TRANSFER")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "STOCK_TRANSFER", "Stock Transfer", "INVENTORY", "Stock Transfer", ResourceStatus.ACTIVE, true)));

        Permission invView = permissionRepository.findByPermissionCode("INVENTORY_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, invRes, viewAction, "View Inventory", "View inventory")));
        Permission trfView = permissionRepository.findByPermissionCode("STOCK_TRANSFER_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, trfRes, viewAction, "View Transfers", "View transfers")));
        Permission trfCreate = permissionRepository.findByPermissionCode("STOCK_TRANSFER_CREATE")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, trfRes, createAction, "Create Transfer", "Create transfer")));
        Permission trfDispatch = permissionRepository.findByPermissionCode("STOCK_TRANSFER_DISPATCH")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, trfRes, dispatchAction, "Dispatch Transfer", "Dispatch transfer")));
        Permission trfReceive = permissionRepository.findByPermissionCode("STOCK_TRANSFER_RECEIVE")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, trfRes, receiveAction, "Receive Transfer", "Receive transfer")));
        Permission trfCancel = permissionRepository.findByPermissionCode("STOCK_TRANSFER_CANCEL")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, trfRes, cancelAction, "Cancel Transfer", "Cancel transfer")));

        Role role = Role.createCustom(tenantId, roleCode, "Transfer Operator", "Branch transfer operator");
        role.assignPermission(invView, DataScope.ALL, "system");
        role.assignPermission(trfView, DataScope.ALL, "system");
        role.assignPermission(trfCreate, DataScope.ALL, "system");
        role.assignPermission(trfDispatch, DataScope.ALL, "system");
        role.assignPermission(trfReceive, DataScope.ALL, "system");
        role.assignPermission(trfCancel, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}
