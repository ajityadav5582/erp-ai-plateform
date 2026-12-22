package com.erp.platform.monolith;

import com.erp.business.fuel.application.FuelMeterShiftService;
import com.erp.business.fuel.domain.FuelCreditSlip;
import com.erp.business.fuel.domain.FuelMeterShift;
import com.erp.business.fuel.infrastructure.persistence.FuelCreditSlipRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelMeterShiftRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelNozzleRepository;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.stock.StockBalanceService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.domain.CustomerType;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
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
import com.erp.platform.identity.domain.CompanyFiscalYear;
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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = ErpMonolithApplication.class,
        properties = "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP"
)
@ActiveProfiles("test")
class PetrolPumpMvpIntegrationTest {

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
    @Autowired private StockBalanceService stockBalanceService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private SalesInvoiceRepository salesInvoiceRepository;
    @Autowired private FuelNozzleRepository fuelNozzleRepository;
    @Autowired private FuelMeterShiftRepository fuelMeterShiftRepository;
    @Autowired private FuelCreditSlipRepository fuelCreditSlipRepository;
    @Autowired private FuelMeterShiftService fuelMeterShiftService;

    @AfterEach
    void clearContexts() {
        BranchContext.clear();
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("PETROL_PUMP company setup, branch-isolated -15.50 L tank dip variance, and shift close (net 495 L + Ba 2 Kha 4412 credit slip)")
    void petrolPumpEndToEndWorkflowAndBranchIsolation() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "FUEL-" + suffix,
                "AK Petrol Pump Group",
                "AK Petrol Pump Group",
                "fuel-" + suffix + "@erp.local",
                "9800000900",
                "https://akfuel.erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User adminUser = User.create(
                tenantId, "owner-fuel-" + suffix, "owner-fuel-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Owner", "Admin", null, null, null, null, null);
        adminUser.activate(Instant.now());
        adminUser = userRepository.save(adminUser);

        String pan = String.format("%09d", 700000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "AK Petrol Pump " + suffix,
                        pan,
                        "Kathmandu",
                        "014333333",
                        "co-fuel-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.PETROL_PUMP,
                        FiscalYearType.NEPALI_BS,
                        false,
                        pan,
                        null, null, "Kalanki", "14", "Ring Road", null, null, null));
        Long companyId = company.id();
        assertThat(company.businessType()).isEqualTo(BusinessType.PETROL_PUMP);

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        Warehouse whMain = warehouseRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "WH-MAIN")
                .orElseThrow();
        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Station", "Janakpurdham", "4", null, null, null));
        Long fyId = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .get(0).getId();

        Unit literUnit = unitRepository.save(Unit.create(
                tenantId, companyId, "Liter", "LTR", UnitDimension.VOLUME, "L", 3, null, null, false));
        Item petrolItem = itemRepository.save(Item.create(
                tenantId, companyId, "MS-PETROL-" + suffix, "MS Petrol", literUnit,
                new BigDecimal("165.00"),
                Item.ItemChanges.builder().purchasePrice(new BigDecimal("152.00")).build()));

        Customer fleetCustomer = customerRepository.save(Customer.create(
                tenantId, companyId,
                "Narayani Transport Pvt Ltd", "FLEET-" + suffix, CustomerType.WHOLESALE,
                "fleet-" + suffix + "@erp.local", "9801000222", "Birgunj",
                "309998887", false, new BigDecimal("500000.00"), 15, "NPR"));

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
                "OPENING_STOCK", 9901L, "OPN-FUEL-" + suffix, Instant.now(), "owner", "Initial tank fill",
                List.of(new StockMovementLineRequest(
                        whMain.getId(), petrolItem.getId(), "LTR",
                        new BigDecimal("5000.000"), new BigDecimal("152.00"), null, null)),
                hoBranch.getId()));

        User jnkUser = User.create(
                tenantId, "jnk-fuel-" + suffix, "jnk-fuel-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Ram", "Yadav", null, null, null, jnkBranch.id(), null);
        jnkUser.activate(Instant.now());
        jnkUser = userRepository.save(jnkUser);
        userBranchRepository.save(UserBranch.assign(
                UUID.randomUUID(), jnkUser.getId(), jnkBranch.id(),
                tenantId, companyId, "system", Instant.now(), true));
        Role jnkRole = ensureFuelOperatorRole(tenantId, "FUEL_BRANCH_" + suffix);
        userRoleRepository.save(UserRole.assign(
                jnkUser.getId(), jnkRole.getId(), tenantId, "system", Instant.now(), null, true));

        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner Admin",
                List.of("TENANT_ADMIN"),
                List.of("INVENTORY_VIEW", "INVENTORY_ADJUST", "POS_SESSION_VIEW", "POS_SESSION_OPEN", "POS_SESSION_CLOSE"));

        String jnkToken = jwtService.generateAccessToken(
                jnkUser.getId().toString(), tenantId, jnkUser.getUsername(),
                jnkUser.getEmail(), "Ram Yadav",
                List.of(jnkRole.getRoleCode()),
                List.of("INVENTORY_VIEW", "INVENTORY_ADJUST", "POS_SESSION_VIEW"));

        MvcResult tankRes = mockMvc.perform(post("/api/v1/fuel/tanks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "TNK-MS-1",
                                  "name": "Petrol Underground Tank 1",
                                  "fuelItemId": %d,
                                  "warehouseId": %d,
                                  "capacityLiters": 20000
                                }
                                """.formatted(petrolItem.getId(), whMain.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.liveStockLiters").value(5000.0))
                .andReturn();
        Long tankId = objectMapper.readTree(tankRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult nozzleRes = mockMvc.perform(post("/api/v1/fuel/nozzles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "NZ-1",
                                  "name": "Petrol Nozzle 1",
                                  "dispenserName": "Bay 1 - Pump A",
                                  "tankId": %d,
                                  "fuelItemId": %d,
                                  "currentMeterReading": 1000.000,
                                  "unitPrice": 165.00
                                }
                                """.formatted(tankId, petrolItem.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentMeterReading").value(1000.0))
                .andReturn();
        Long nozzleId = objectMapper.readTree(nozzleRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/v1/fuel/tank-dips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tankId": %d,
                                  "dipMm": 1420.00,
                                  "physicalLiters": 4984.500,
                                  "notes": "Morning dip check",
                                  "postAdjustment": false
                                }
                                """.formatted(tankId))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookLiters").value(5000.0))
                .andExpect(jsonPath("$.physicalLiters").value(4984.5))
                .andExpect(jsonPath("$.varianceLiters").value(-15.5));

        mockMvc.perform(get("/api/v1/fuel/tank-dips")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/fuel/tank-dips")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        MvcResult openShiftRes = mockMvc.perform(post("/api/v1/fuel/shifts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shiftName": "MORNING",
                                  "attendantName": "Bikram"
                                }
                                """)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.readings[0].openingMeter").value(1000.0))
                .andReturn();
        Long shiftId = objectMapper.readTree(openShiftRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/v1/fuel/shifts/" + shiftId + "/credit-slips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "slipNo": "SLP-4412",
                                  "customerId": %d,
                                  "vehicleNo": "Ba 2 Kha 4412",
                                  "driverName": "Hari",
                                  "fuelItemId": %d,
                                  "liters": 100.000,
                                  "unitPrice": 165.00
                                }
                                """.formatted(fleetCustomer.getId(), petrolItem.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCreditAmount").value(16500.0));

        MvcResult closeRes = mockMvc.perform(post("/api/v1/fuel/shifts/" + shiftId + "/close")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cashCollected": 50000.00,
                                  "digitalCollected": 15175.00,
                                  "readings": [
                                    {
                                      "nozzleId": %d,
                                      "closingMeter": 1500.000,
                                      "testingLiters": 5.000
                                    }
                                  ],
                                  "notes": "Morning shift handed over cleanly"
                                }
                                """.formatted(nozzleId))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.totalGrossLiters").value(500.0))
                .andExpect(jsonPath("$.totalTestingLiters").value(5.0))
                .andExpect(jsonPath("$.totalNetLiters").value(495.0))
                .andExpect(jsonPath("$.totalSalesAmount").value(81675.0))
                .andExpect(jsonPath("$.totalCreditAmount").value(16500.0))
                .andExpect(jsonPath("$.cashShortOver").value(0.0))
                .andReturn();

        JsonNode closedJson = objectMapper.readTree(closeRes.getResponse().getContentAsString());
        Long linkedInvoiceId = closedJson.get("creditSlips").get(0).get("salesInvoiceId").asLong();
        assertThat(linkedInvoiceId).isPositive();

        assertThat(fuelNozzleRepository.findById(nozzleId).orElseThrow().getCurrentMeterReading())
                .isEqualByComparingTo(new BigDecimal("1500.000"));

        assertThat(stockBalanceService.getOnHand(petrolItem.getId(), whMain.getId()))
                .isEqualByComparingTo(new BigDecimal("4505.000"));

        SalesInvoice creditInvoice = salesInvoiceRepository.findById(linkedInvoiceId).orElseThrow();
        assertThat(creditInvoice.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(creditInvoice.getCustomerId()).isEqualTo(fleetCustomer.getId());

        // Verify Daily Stock Register (DSR) report math & branch scoping
        String todayIso = LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString();
        mockMvc.perform(get("/api/v1/fuel/reports/dsr")
                        .param("fromDate", todayIso)
                        .param("toDate", todayIso)
                        .param("tankId", tankId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tankCode").value("TNK-MS-1"))
                .andExpect(jsonPath("$[0].openingBookStockL").value(0.0))
                .andExpect(jsonPath("$[0].receiptsL").value(5000.0))
                .andExpect(jsonPath("$[0].netSalesL").value(495.0))
                .andExpect(jsonPath("$[0].closingBookStockL").value(4505.0))
                .andExpect(jsonPath("$[0].physicalDipL").value(4984.5))
                .andExpect(jsonPath("$[0].varianceL").value(479.5))
                .andExpect(jsonPath("$[0].varianceAmountNpr").value(72884.0));

        mockMvc.perform(get("/api/v1/fuel/reports/dsr")
                        .param("fromDate", todayIso)
                        .param("toDate", todayIso)
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/v1/fuel/reports/dsr")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // Verify Vehicle-Wise Credit Slip Statement endpoint & branch scoping
        mockMvc.perform(get("/api/v1/fuel/reports/credit-slips")
                        .param("fromDate", todayIso)
                        .param("toDate", todayIso)
                        .param("customerId", fleetCustomer.getId().toString())
                        .param("vehicleNo", "4412")
                        .param("status", "UNPAID")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.rows[0].slipNumber").value("SLP-4412"))
                .andExpect(jsonPath("$.rows[0].vehicleNo").value("Ba 2 Kha 4412"))
                .andExpect(jsonPath("$.rows[0].customerName").value("Narayani Transport Pvt Ltd"))
                .andExpect(jsonPath("$.rows[0].invoiceId").value(linkedInvoiceId))
                .andExpect(jsonPath("$.totalLiters").value(100.0))
                .andExpect(jsonPath("$.totalAmountNpr").value(16500.0));

        mockMvc.perform(get("/api/v1/fuel/reports/credit-slips")
                        .param("fromDate", todayIso)
                        .param("toDate", todayIso)
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(0));

        mockMvc.perform(get("/api/v1/fuel/reports/credit-slips")
                        .param("includeAllBranches", "true")
                        .header("Authorization", "Bearer " + jnkToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isForbidden());

        // Open a second shift while first shift remains POSTED and verify price propagation
        MvcResult openShift2Res = mockMvc.perform(post("/api/v1/fuel/shifts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shiftName": "EVENING",
                                  "attendantName": "Suresh"
                                }
                                """)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.readings[0].unitPrice").value(165.0))
                .andReturn();
        Long shift2Id = objectMapper.readTree(openShift2Res.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/v1/fuel/nozzles/" + nozzleId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "NZ-1",
                                  "name": "Petrol Nozzle 1",
                                  "dispenserName": "Bay 1 - Pump A",
                                  "tankId": %d,
                                  "fuelItemId": %d,
                                  "currentMeterReading": 1500.000,
                                  "unitPrice": 172.50,
                                  "isActive": true
                                }
                                """.formatted(tankId, petrolItem.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unitPrice").value(172.5));

        mockMvc.perform(get("/api/v1/fuel/shifts/" + shiftId)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.readings[0].unitPrice").value(165.0))
                .andExpect(jsonPath("$.totalSalesAmount").value(81675.0));

        mockMvc.perform(get("/api/v1/fuel/shifts/" + shift2Id)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.readings[0].unitPrice").value(172.5));

        // Verify Fiscal Year persistence on Tank Dip & Open Shift, plus date-bounds & locked FY rejection
        assertThat(openShift2Res.getResponse().getContentAsString()).contains("\"fiscalYearId\":" + fyId);
        CompanyFiscalYear activeFy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fyId)
                .orElseThrow();
        assertThat(objectMapper.readTree(openShift2Res.getResponse().getContentAsString()).get("shiftNumber").asText())
                .startsWith("SHF-HO-");

        // Reject tank dip outside any configured fiscal year range
        mockMvc.perform(post("/api/v1/fuel/tank-dips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tankId": %d,
                                  "dipDate": "2010-01-15",
                                  "dipMm": 1000.00,
                                  "physicalLiters": 4000.000
                                }
                                """.formatted(tankId))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isBadRequest());

        // Reject dip against a locked/closed past fiscal year
        CompanyFiscalYear closedPastFy = CompanyFiscalYear.create(
                tenantId, companyId, null,
                "FY 2080/81", "2080/81",
                "2080-04-01", "2081-03-31",
                LocalDate.of(2023, 7, 17), LocalDate.of(2024, 7, 15),
                FiscalYearType.NEPALI_BS);
        closedPastFy.lock("auditor");
        fiscalYearRepository.save(closedPastFy);

        // Dip date outside active FY fails with 400 (no silent fallback to another FY)
        mockMvc.perform(post("/api/v1/fuel/tank-dips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tankId": %d,
                                  "dipDate": "2024-01-15",
                                  "dipMm": 1000.00,
                                  "physicalLiters": 4000.000
                                }
                                """.formatted(tankId))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isBadRequest());

        // Write carrying locked historical X-Fiscal-Year-Id is blocked with 409 even when active FY is unlocked
        mockMvc.perform(post("/api/v1/fuel/tank-dips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tankId": %d,
                                  "dipDate": "2024-01-15",
                                  "dipMm": 1000.00,
                                  "physicalLiters": 4000.000
                                }
                                """.formatted(tankId))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", closedPastFy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isConflict());

        // Report with explicit past fiscalYearId has zero sales/dips (no boundary drift from current FY)
        MvcResult pastDsrRes = mockMvc.perform(get("/api/v1/fuel/reports/dsr")
                        .param("fiscalYearId", closedPastFy.getId().toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pastDsrRows = objectMapper.readTree(pastDsrRes.getResponse().getContentAsString());
        assertThat(pastDsrRows.size()).isGreaterThan(0);
        for (JsonNode row : pastDsrRows) {
            assertThat(row.get("netSalesL").decimalValue()).isEqualByComparingTo("0.000");
            assertThat(row.get("receiptsL").decimalValue()).isEqualByComparingTo("0.000");
            assertThat(row.get("physicalDipL").isNull()).isTrue();
        }

        mockMvc.perform(get("/api/v1/fuel/reports/credit-slips")
                        .param("fiscalYearId", closedPastFy.getId().toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(0));

        // Open shift in unlocked future FY resets shift sequence cleanly to 00001
        CompanyFiscalYear nextFy = CompanyFiscalYear.create(
                tenantId, companyId, null,
                "FY 2084/85", "2084/85",
                "2084-04-01", "2085-03-31",
                activeFy.getEndDateAd().plusDays(1), activeFy.getEndDateAd().plusYears(1),
                FiscalYearType.NEPALI_BS);
        nextFy = fiscalYearRepository.save(nextFy);

        // Close shift #2 in HO, then open first shift in nextFy -> sequence resets cleanly to 00001
        mockMvc.perform(post("/api/v1/fuel/shifts/" + shift2Id + "/close")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cashCollected": 0.00,
                                  "digitalCollected": 0.00,
                                  "readings": [
                                    {
                                      "nozzleId": %d,
                                      "closingMeter": 1500.000,
                                      "testingLiters": 0.000
                                    }
                                  ]
                                }
                                """.formatted(nozzleId))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk());

        activeFy.deactivate();
        fiscalYearRepository.save(activeFy);
        nextFy.activate();
        nextFy = fiscalYearRepository.save(nextFy);

        // Also verify non-VAT shift appeared in VAT-201 (/api/v1/sales/register) and Sales Book (/api/v1/pos/reports/sales-book)
        mockMvc.perform(get("/api/v1/sales/register")
                        .param("from", todayIso)
                        .param("to", todayIso)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceCount").value(2))
                .andExpect(jsonPath("$.exemptSales").value(81675.0));

        mockMvc.perform(get("/api/v1/pos/reports/sales-book")
                        .param("companyId", companyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(post("/api/v1/fuel/shifts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shiftDate": "%s",
                                  "shiftName": "MORNING",
                                  "attendantName": "NextFY"
                                }
                                """.formatted(nextFy.getStartDateAd()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", nextFy.getId().toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fiscalYearId").value(nextFy.getId()))
                .andExpect(jsonPath("$.shiftNumber").value("SHF-HO-2084/85-00001"));

    }

    @Test
    @DisplayName("VAT-registered Petrol Pump shift (1000L Diesel + 1500L Petrol = NPR 495,000) flows to VAT-201, Sales Book, and Annex 5 without double-counting")
    void vatRegisteredFuelShiftAppearsInVat201SalesBookAndAnnex5AndReconcilesRetroactively() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        Tenant tenant = tenantRepository.save(Tenant.create(
                "FUELVAT-" + suffix,
                "AK Fuel VAT Group",
                "AK Fuel VAT Group",
                "fuelvat-" + suffix + "@erp.local",
                "9800000901",
                "https://akfuelvat.erp.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User adminUser = User.create(
                tenantId, "owner-vat-" + suffix, "owner-vat-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "Owner", "VAT", null, null, null, null, null);
        adminUser.activate(Instant.now());
        adminUser = userRepository.save(adminUser);

        String pan = String.format("%09d", 800000000L + (System.nanoTime() % 99999999L));
        CompanyResponse company = companyService.createCompany(
                tenantId,
                adminUser.getId(),
                new CreateCompanyRequest(
                        "AK Petrol Pump VAT " + suffix,
                        pan,
                        "Kathmandu",
                        "014333334",
                        "co-fuelvat-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.PETROL_PUMP,
                        FiscalYearType.NEPALI_BS,
                        true,
                        pan,
                        null, null, "Kalanki", "14", "Ring Road", null, null, null));
        Long companyId = company.id();

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        Warehouse whMain = warehouseRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "WH-MAIN")
                .orElseThrow();
        BranchResponse jnkBranch = branchService.createBranch(
                tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Station", "Janakpurdham", "4", null, null, null));
        Long fyId = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .get(0).getId();

        Unit literUnit = unitRepository.save(Unit.create(
                tenantId, companyId, "Liter", "LTR", UnitDimension.VOLUME, "L", 3, null, null, false));
        // Diesel @ 165.00/L (1,000 L = 165,000) and Petrol @ 220.00/L (1,500 L = 330,000) => Total = NPR 495,000.00
        Item dieselItem = itemRepository.save(Item.create(
                tenantId, companyId, "HSD-DIESEL-" + suffix, "HSD Diesel", literUnit,
                new BigDecimal("165.00"),
                Item.ItemChanges.builder().purchasePrice(new BigDecimal("150.00")).build()));
        Item petrolItem = itemRepository.save(Item.create(
                tenantId, companyId, "MS-PETROL-" + suffix, "MS Petrol", literUnit,
                new BigDecimal("220.00"),
                Item.ItemChanges.builder().purchasePrice(new BigDecimal("200.00")).build()));

        Customer fleetCustomer = customerRepository.save(Customer.create(
                tenantId, companyId,
                "Sagarmatha Logistics Pvt Ltd", "FLT-" + suffix, CustomerType.WHOLESALE,
                "sagar-" + suffix + "@erp.local", "9801000333", "Kathmandu",
                "309997776", false, new BigDecimal("1000000.00"), 15, "NPR"));

        JwtAuthenticatedUser adminPrincipal = new JwtAuthenticatedUser(
                adminUser.getId().toString(), adminUser.getUsername(), adminUser.getEmail(),
                "Owner VAT", tenantId, List.of("TENANT_ADMIN"), List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                adminPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
        TenantContext.setTenantId(tenantId.toString());
        RequestContext.setTenantId(tenantId.toString());
        RequestContext.setCompanyId(companyId.toString());
        RequestContext.setUserId(adminUser.getId().toString());
        BranchContext.setScope(new BranchContext.BranchScope(hoBranch.getId(), Set.of(hoBranch.getId()), true));

        stockMovementService.postReceipt(tenantId, companyId, new StockReceiptRequest(
                "OPENING_STOCK", 9902L, "OPN-FVAT-" + suffix, Instant.now(), "owner", "Initial tank fill",
                List.of(
                        new StockMovementLineRequest(whMain.getId(), dieselItem.getId(), "LTR",
                                new BigDecimal("5000.000"), new BigDecimal("150.00"), null, null),
                        new StockMovementLineRequest(whMain.getId(), petrolItem.getId(), "LTR",
                                new BigDecimal("5000.000"), new BigDecimal("200.00"), null, null)),
                hoBranch.getId()));
        clearContexts();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain, branchFilter, fiscalYearFilter)
                .build();

        String adminToken = jwtService.generateAccessToken(
                adminUser.getId().toString(), tenantId, adminUser.getUsername(),
                adminUser.getEmail(), "Owner VAT",
                List.of("TENANT_ADMIN"),
                List.of("INVENTORY_VIEW", "INVENTORY_ADJUST", "POS_SESSION_VIEW", "POS_SESSION_OPEN", "POS_SESSION_CLOSE"));

        MvcResult dieselTankRes = mockMvc.perform(post("/api/v1/fuel/tanks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TNK-HSD-1\",\"name\":\"Diesel Tank 1\",\"fuelItemId\":%d,\"warehouseId\":%d,\"capacityLiters\":20000}"
                                .formatted(dieselItem.getId(), whMain.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated()).andReturn();
        Long dieselTankId = objectMapper.readTree(dieselTankRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult petrolTankRes = mockMvc.perform(post("/api/v1/fuel/tanks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TNK-MS-1\",\"name\":\"Petrol Tank 1\",\"fuelItemId\":%d,\"warehouseId\":%d,\"capacityLiters\":20000}"
                                .formatted(petrolItem.getId(), whMain.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated()).andReturn();
        Long petrolTankId = objectMapper.readTree(petrolTankRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult nzDieselRes = mockMvc.perform(post("/api/v1/fuel/nozzles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"NZ-HSD-1\",\"name\":\"Diesel Nozzle\",\"dispenserName\":\"Bay 1\",\"tankId\":%d,\"fuelItemId\":%d,\"currentMeterReading\":0.000,\"unitPrice\":165.00}"
                                .formatted(dieselTankId, dieselItem.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated()).andReturn();
        Long nzDieselId = objectMapper.readTree(nzDieselRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult nzPetrolRes = mockMvc.perform(post("/api/v1/fuel/nozzles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"NZ-MS-1\",\"name\":\"Petrol Nozzle\",\"dispenserName\":\"Bay 2\",\"tankId\":%d,\"fuelItemId\":%d,\"currentMeterReading\":0.000,\"unitPrice\":220.00}"
                                .formatted(petrolTankId, petrolItem.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated()).andReturn();
        Long nzPetrolId = objectMapper.readTree(nzPetrolRes.getResponse().getContentAsString()).get("id").asLong();

        String todayIso = LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString();
        MvcResult openShiftRes = mockMvc.perform(post("/api/v1/fuel/shifts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shiftDate\":\"%s\",\"shiftName\":\"MORNING\",\"attendantName\":\"Ramesh\"}"
                                .formatted(todayIso))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isCreated()).andReturn();
        Long shiftId = objectMapper.readTree(openShiftRes.getResponse().getContentAsString()).get("id").asLong();

        // Credit slip for 200 L Diesel = NPR 33,000.00; remaining walk-in = 800 L Diesel (132,000) + 1,500 L Petrol (330,000) = NPR 462,000.00
        mockMvc.perform(post("/api/v1/fuel/shifts/" + shiftId + "/credit-slips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slipNo\":\"SLP-1001\",\"customerId\":%d,\"vehicleNo\":\"Ba 3 Kha 8899\",\"driverName\":\"Suman\",\"fuelItemId\":%d,\"liters\":200.000,\"unitPrice\":165.00}"
                                .formatted(fleetCustomer.getId(), dieselItem.getId()))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCreditAmount").value(33000.0));

        MvcResult closeRes = mockMvc.perform(post("/api/v1/fuel/shifts/" + shiftId + "/close")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cashCollected": 300000.00,
                                  "digitalCollected": 162000.00,
                                  "readings": [
                                    { "nozzleId": %d, "closingMeter": 1000.000, "testingLiters": 0.000 },
                                    { "nozzleId": %d, "closingMeter": 1500.000, "testingLiters": 0.000 }
                                  ]
                                }
                                """.formatted(nzDieselId, nzPetrolId))
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.totalSalesAmount").value(495000.0))
                .andReturn();

        JsonNode closedJson = objectMapper.readTree(closeRes.getResponse().getContentAsString());
        Long creditInvId = closedJson.get("creditSlips").get(0).get("salesInvoiceId").asLong();
        assertThat(creditInvId).isPositive();

        // Expect 2 invoices: 1 ISSUED credit slip invoice (33,000) + 1 PAID consolidated walk-in invoice (462,000) => 495,000 total
        List<SalesInvoice> invoices = salesInvoiceRepository.findAll().stream()
                .filter(i -> companyId.equals(i.getCompanyId()))
                .toList();
        assertThat(invoices).hasSize(2);
        SalesInvoice walkInInv = invoices.stream().filter(i -> !i.getId().equals(creditInvId)).findFirst().orElseThrow();
        assertThat(walkInInv.getStatus()).isEqualTo(SalesInvoiceStatus.PAID);
        assertThat(walkInInv.getBalanceAmount()).isEqualByComparingTo("0.00");

        BigDecimal combinedTotal = invoices.stream().map(SalesInvoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal combinedTaxable = invoices.stream().map(SalesInvoice::getTaxableAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal combinedVat = invoices.stream().map(SalesInvoice::getVatAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(combinedTotal).isBetween(new BigDecimal("494999.00"), new BigDecimal("495001.00"));
        assertThat(combinedTaxable).isBetween(new BigDecimal("438050.00"), new BigDecimal("438055.00"));
        assertThat(combinedVat).isBetween(new BigDecimal("56945.00"), new BigDecimal("56949.00"));

        // 1. VAT-201 (/api/v1/sales/register) shows both bills & 13% VAT for HO, and 0 for JNK
        mockMvc.perform(get("/api/v1/sales/register")
                        .param("from", todayIso)
                        .param("to", todayIso)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceCount").value(2))
                .andExpect(jsonPath("$.taxableSales").isNumber())
                .andExpect(jsonPath("$.outputVat").isNumber());

        mockMvc.perform(get("/api/v1/sales/register")
                        .param("from", todayIso)
                        .param("to", todayIso)
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoiceCount").value(0))
                .andExpect(jsonPath("$.taxableSales").value(0.0));

        // 2. Sales Book (/api/v1/pos/reports/sales-book used by /reports/vat/sales-book?mode=vat) shows 2 rows
        mockMvc.perform(get("/api/v1/pos/reports/sales-book")
                        .param("companyId", companyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 3. Annex 5 (/api/v1/reports/vat/annex-5) shows 2 records for HO and 0 for JNK
        mockMvc.perform(get("/api/v1/reports/vat/annex-5")
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(2));

        mockMvc.perform(get("/api/v1/reports/vat/annex-5")
                        .param("fiscalYearId", fyId.toString())
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Fiscal-Year-Id", fyId.toString())
                        .header("X-Branch-Id", jnkBranch.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecords").value(0));

        // 4. Simulate legacy pre-V102 shift (walkInInvoiced=false) and verify startup/reconciliation is idempotent (still 2 invoices, zero duplicates)
        FuelMeterShift shiftEntity = fuelMeterShiftRepository.findById(shiftId).orElseThrow();
        shiftEntity.setWalkInInvoiced(false);
        fuelMeterShiftRepository.save(shiftEntity);

        fuelMeterShiftService.onApplicationReady();
        assertThat(fuelMeterShiftRepository.findById(shiftId).orElseThrow().getWalkInInvoiced()).isTrue();
        List<SalesInvoice> afterReconcile = salesInvoiceRepository.findAll().stream()
                .filter(i -> companyId.equals(i.getCompanyId()))
                .toList();
        assertThat(afterReconcile).hasSize(2);
    }

    private Role ensureFuelOperatorRole(Long tenantId, String roleCode) {
        ActionEntity viewAction = actionRepository.findByActionCode("VIEW")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.VIEW, true)));
        ActionEntity adjustAction = actionRepository.findByActionCode("UPDATE")
                .orElseGet(() -> actionRepository.save(ActionEntity.fromEnum(Action.UPDATE, true)));
        ResourceMaster invRes = resourceMasterRepository.findByResourceCode("INVENTORY")
                .orElseGet(() -> resourceMasterRepository.save(ResourceMaster.create(
                        "INVENTORY", "Inventory", "INVENTORY", "Inventory", ResourceStatus.ACTIVE, true)));
        Permission invView = permissionRepository.findByPermissionCode("INVENTORY_VIEW")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, invRes, viewAction, "View Inventory", "View inventory")));
        Permission invAdjust = permissionRepository.findByPermissionCode("INVENTORY_ADJUST")
                .orElseGet(() -> permissionRepository.save(Permission.create(
                        null, invRes, adjustAction, "Adjust Inventory", "Adjust inventory")));
        Role role = Role.createCustom(tenantId, roleCode, "Fuel Operator", "Branch-scoped fuel operator");
        role.assignPermission(invView, DataScope.ALL, "system");
        role.assignPermission(invAdjust, DataScope.ALL, "system");
        return roleRepository.save(role);
    }
}

