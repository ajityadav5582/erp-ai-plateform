package com.erp.platform.monolith;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.StockMovement;
import com.erp.business.inventory.domain.StockMovementType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.UomConversionRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.uom.UomConversionPort;
import com.erp.business.inventory.stock.InsufficientStockException;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.business.pos.domain.PosPaymentMethod;
import com.erp.business.pos.domain.PosRecipeConsumption;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.business.pos.transaction.infrastructure.persistence.PosRecipeConsumptionRepository;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.identity.application.CompanyService;
import com.erp.platform.identity.application.dto.CompanyResponse;
import com.erp.platform.identity.application.dto.CreateCompanyRequest;
import com.erp.platform.identity.application.security.JwtService;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BusinessType;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.CompanyType;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.domain.MasterFiscalYear;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.MasterFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.identity.interfaces.rest.filter.BranchFilter;
import com.erp.platform.identity.interfaces.rest.filter.FiscalYearFilter;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.annotation.Transactional;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = ErpMonolithApplication.class)
@ActiveProfiles("test")
@Transactional
class RestaurantRecipeBomPosIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private BranchFilter branchFilter;
    @Autowired private FiscalYearFilter fiscalYearFilter;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;

    @Autowired private TenantRepository tenantRepository;
    @Autowired private CompanyService companyService;
    @Autowired private MasterFiscalYearRepository masterFiscalYearRepository;
    @Autowired private CompanyFiscalYearRepository fiscalYearRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserBranchRepository userBranchRepository;

    @Autowired private UnitRepository unitRepository;
    @Autowired private UomConversionRepository uomConversionRepository;
    @Autowired private UomConversionPort uomConversionPort;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private StockMovementService stockMovementService;
    @Autowired private StockMovementRepository stockMovementRepository;

    @Autowired private PosRegisterRepository posRegisterRepository;
    @Autowired private PosSessionRepository posSessionRepository;
    @Autowired private PosTransactionRepository posTransactionRepository;
    @Autowired private PosRecipeConsumptionRepository consumptionRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .addFilters(branchFilter, fiscalYearFilter)
                .build();
    }

    /**
     * Seeds standard units (KG, G, LTR, ML, PLATE) and their UOM conversions
     * (1 KG = 1000 G, 1 LTR = 1000 ML, 1 PLATE = 1 PCS) for the given tenant and company.
     * This must be called before each test that relies on standard units.
     */
    private void seedStandardUnits(Long tenantId, Long companyId) {
        // Create base units
        Unit kg = unitRepository.save(Unit.create(tenantId, companyId, "Kilogram", "KG", UnitDimension.MASS, "kg", 3, null, null, true));
        Unit g = unitRepository.save(Unit.create(tenantId, companyId, "Gram", "G", UnitDimension.MASS, "g", 3, kg.getId(), new BigDecimal("1000"), false));
        Unit ltr = unitRepository.save(Unit.create(tenantId, companyId, "Litre", "LTR", UnitDimension.VOLUME, "L", 3, null, null, true));
        Unit ml = unitRepository.save(Unit.create(tenantId, companyId, "Millilitre", "ML", UnitDimension.VOLUME, "ml", 3, ltr.getId(), new BigDecimal("1000"), false));
        Unit plate = unitRepository.save(Unit.create(tenantId, companyId, "Plate", "PLATE", UnitDimension.COUNT, "plate", 0, null, null, true));
        Unit pcs = unitRepository.save(Unit.create(tenantId, companyId, "Piece", "PCS", UnitDimension.COUNT, "pcs", 0, plate.getId(), new BigDecimal("1"), false));

        // Create UOM conversions
        uomConversionPort.saveConversion(tenantId, companyId, g.getId(), kg.getId(), null, new BigDecimal("0.001")); // 1 G = 0.001 KG
        uomConversionPort.saveConversion(tenantId, companyId, kg.getId(), g.getId(), null, new BigDecimal("1000")); // 1 KG = 1000 G
        uomConversionPort.saveConversion(tenantId, companyId, ml.getId(), ltr.getId(), null, new BigDecimal("0.001")); // 1 ML = 0.001 LTR
        uomConversionPort.saveConversion(tenantId, companyId, ltr.getId(), ml.getId(), null, new BigDecimal("1000")); // 1 LTR = 1000 ML
        uomConversionPort.saveConversion(tenantId, companyId, pcs.getId(), plate.getId(), null, BigDecimal.ONE); // 1 PCS = 1 PLATE
        uomConversionPort.saveConversion(tenantId, companyId, plate.getId(), pcs.getId(), null, BigDecimal.ONE); // 1 PLATE = 1 PCS
        
        // Flush to ensure units are visible for subsequent queries
        unitRepository.flush();
    }
 
     @Test
    @DisplayName("Restaurant negative-stock policy + Recipe BOM deduction, partial return, void reversal, and alerts")
    void restaurantRecipeBomCheckoutReturnVoidAndAlerts() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);

        // Ensure an active master fiscal year exists covering today for CompanyServiceImpl bootstrap
        LocalDate today = LocalDate.now();
        if (masterFiscalYearRepository.findByIsActiveTrueOrderByDisplayOrderAsc().isEmpty()) {
            masterFiscalYearRepository.save(MasterFiscalYear.create(
                    "FY 2082/83",
                    "2082-83",
                    "2082-04-01",
                    "2083-03-31",
                    today.minusMonths(2),
                    today.plusMonths(10),
                    (short) 1));
        }

        Tenant tenant = tenantRepository.save(Tenant.create(
                "AKR-" + suffix,
                "AK Hospitality Tenant",
                "AK Hospitality Tenant",
                "ak-" + suffix + "@erp.local",
                "9800000002",
                "https://akrestaurant.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User creator = User.create(
                tenantId,
                "chef-" + suffix,
                "chef-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "AK",
                "Owner",
                null,
                null,
                null,
                null,
                null);
        creator.activate(Instant.now());
        creator = userRepository.save(creator);

        String restaurantPan = String.format("%09d", 600000000L + (System.nanoTime() % 9999999L));
        CompanyResponse restaurantCo = companyService.createCompany(
                tenantId,
                creator.getId(),
                new CreateCompanyRequest(
                        "AK Restaurant " + suffix,
                        restaurantPan,
                        "Kathmandu",
                        "014440001",
                        "akrest-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.RESTAURANT,
                        FiscalYearType.NEPALI_BS,
                        true,
                        restaurantPan,
                        null,
                        null,
                        "Thamel",
                        "26",
                        "Marg",
                        null,
                        null,
                        null
                ));
        Long companyId = restaurantCo.id();

        // Seed standard units (KG, G, LTR, ML, PLATE) and their UOM conversions
        seedStandardUnits(tenantId, companyId);

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        CompanyFiscalYear activeFy = fiscalYearRepository
                .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .stream()
                .filter(CompanyFiscalYear::isActive)
                .findFirst()
                .orElseThrow();
        assertThat(activeFy.getCalendarType()).isEqualTo(FiscalYearType.NEPALI_BS);

        Warehouse whMain = warehouseRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "WH-MAIN")
                .orElseThrow();
        assertThat(whMain.getAllowNegativeStock()).isTrue();

        // Non-hospitality retail company must default allowNegativeStock = false and block negative OUT movements
        String retailPan = String.format("%09d", 700000000L + (System.nanoTime() % 9999999L));
        CompanyResponse retailCo = companyService.createCompany(
                tenantId,
                creator.getId(),
                new CreateCompanyRequest(
                        "AK Retail " + suffix,
                        retailPan,
                        "Kathmandu",
                        "014440002",
                        "akretail-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.GENERAL_RETAIL,
                        FiscalYearType.NEPALI_BS,
                        true,
                        retailPan,
                        null,
                        null,
                        "New Road",
                        "22",
                        "Main",
                        null,
                        null,
                        null
                ));
        Warehouse retailWh = warehouseRepository
                .findByTenantIdAndCompanyIdAndCode(tenantId, retailCo.id(), "WH-MAIN")
                .orElseThrow();

        // Seed standard units for retail company as well
        seedStandardUnits(tenantId, retailCo.id());

        Unit retailKg = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, retailCo.id(), "KG").orElseThrow();
        Item retailItem = itemRepository.save(Item.create(
                tenantId, retailCo.id(), "RET-" + suffix, "Retail Sugar", retailKg, new BigDecimal("120.00"), null));
        assertThatThrownBy(() -> stockMovementService.postIssue(
                tenantId, retailCo.id(), retailWh.getId(), retailItem.getId(), retailKg.getId(),
                new BigDecimal("1.000"), "POS_TRANSACTION", 999L, "RET-1", Instant.now(), "tester", "block negative"))
                .isInstanceOf(InsufficientStockException.class);

        // Ensure UserBranch assignment exists for HO
        if (!userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                tenantId, companyId, creator.getId(), hoBranch.getId())) {
            userBranchRepository.save(UserBranch.assign(
                    UUID.randomUUID(), creator.getId(), hoBranch.getId(), tenantId, companyId, "system", Instant.now(), true));
        }

        // 1. Verify seeded units (KG, G, LTR, ML, PLATE) and 1 KG = 1000 G conversion
        Unit kg = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "KG").orElseThrow();
        Unit g = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "G").orElseThrow();
        Unit ltr = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "LTR").orElseThrow();
        Unit ml = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "ML").orElseThrow();
        Unit plate = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "PLATE").orElseThrow();
        assertThat(ltr).isNotNull();
        assertThat(ml).isNotNull();
        assertThat(uomConversionRepository.findActiveCompanyConversion(tenantId, companyId, kg.getId(), g.getId()))
                .isPresent()
                .get()
                .satisfies(c -> assertThat(c.getConversionFactor()).isEqualByComparingTo("1000"));

        String token = jwtService.generateAccessToken(
                creator.getId().toString(),
                tenantId,
                creator.getUsername(),
                creator.getEmail(),
                "AK Owner",
                List.of("TENANT_ADMIN"),
                List.of(
                        "PRODUCT_CREATE", "PRODUCT_UPDATE", "PRODUCT_VIEW",
                        "INVENTORY_VIEW", "INVENTORY_ADJUST",
                        "POS_TRANSACTION_CHECKOUT", "POS_TRANSACTION_VOID", "POS_TRANSACTION_VIEW",
                        "POS_RETURN_CREATE"
                ));

        // 2. Create Boneless Chicken (10 KG, reorderLevel=10 so alert catches when <10) and Maida (20 KG)
        Long chickenId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "RAW-CHKN-%s",
                  "nameEn": "Boneless Chicken",
                  "uomId": %d,
                  "itemType": "RAW_MATERIAL",
                  "taxabilityType": "EXEMPT",
                  "vatRate": 0,
                  "purchasePrice": 450.00,
                  "sellingPrice": 0,
                  "isComponent": true,
                  "isPurchasable": true,
                  "isSellable": false,
                  "isInventoryTracked": true,
                  "reorderLevel": 10.0,
                  "openingQuantity": 10.0,
                  "openingCostPrice": 450.00,
                  "openingWarehouseId": %d
                }
                """.formatted(suffix, kg.getId(), whMain.getId()));

        Long maidaId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "RAW-MAIDA-%s",
                  "nameEn": "Maida",
                  "uomId": %d,
                  "itemType": "RAW_MATERIAL",
                  "taxabilityType": "EXEMPT",
                  "vatRate": 0,
                  "purchasePrice": 90.00,
                  "sellingPrice": 0,
                  "isComponent": true,
                  "isPurchasable": true,
                  "isSellable": false,
                  "isInventoryTracked": true,
                  "reorderLevel": 5.0,
                  "openingQuantity": 20.0,
                  "openingCostPrice": 90.00,
                  "openingWarehouseId": %d
                }
                """.formatted(suffix, kg.getId(), whMain.getId()));

        // Verify /api/v1/inventory/items/components returns the component items
        MvcResult compRes = mockMvc.perform(get("/api/v1/inventory/items/components")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode compContent = objectMapper.readTree(compRes.getResponse().getContentAsString()).path("content");
        assertThat(compContent.toString()).contains("Boneless Chicken", "Maida");

        // 3. Create Chicken Momo (FINISHED_GOODS, PLATE) + active recipe, and Plain Tea (FINISHED_GOODS, isManufactured=false)
        Long momoId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "DISH-MOMO-%s",
                  "nameEn": "Chicken Momo",
                  "uomId": %d,
                  "itemType": "FINISHED_GOODS",
                  "taxabilityType": "TAXABLE",
                  "vatRate": 13,
                  "sellingPrice": 250.00,
                  "isPurchasable": false,
                  "isSellable": true,
                  "isInventoryTracked": false,
                  "isManufactured": false
                }
                """.formatted(suffix, plate.getId()));

        String recipePayload = """
                {
                  "finishedItemId": %d,
                  "code": "RCP-MOMO-%s",
                  "name": "Chicken Momo Recipe",
                  "yieldQty": 1,
                  "yieldUomId": %d,
                  "notes": "10 pct chicken trim wastage",
                  "lines": [
                    {
                      "ingredientItemId": %d,
                      "netQty": 120,
                      "uomId": %d,
                      "wastagePct": 10,
                      "sortOrder": 1
                    },
                    {
                      "ingredientItemId": %d,
                      "netQty": 80,
                      "uomId": %d,
                      "wastagePct": 0,
                      "sortOrder": 2
                    }
                  ]
                }
                """.formatted(momoId, suffix, plate.getId(), chickenId, g.getId(), maidaId, g.getId());

        mockMvc.perform(put("/api/v1/inventory/recipes/by-item/{itemId}", momoId)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recipePayload))
                .andExpect(status().isOk());

        Item momoAfterRecipe = itemRepository.findById(momoId).orElseThrow();
        assertThat(momoAfterRecipe.getIsManufactured()).isTrue();

        Long teaId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "DISH-TEA-%s",
                  "nameEn": "Plain Tea",
                  "uomId": %d,
                  "itemType": "FINISHED_GOODS",
                  "taxabilityType": "TAXABLE",
                  "vatRate": 13,
                  "sellingPrice": 40.00,
                  "isPurchasable": false,
                  "isSellable": true,
                  "isInventoryTracked": false,
                  "isManufactured": false
                }
                """.formatted(suffix, plate.getId()));

        // Open POS Register and Cashier Session for AK Restaurant HO
        PosRegister register = PosRegister.create(
                "REG-" + suffix, "Main Counter",
                whMain.getId(), whMain.getCode(), whMain.getName(),
                hoBranch.getId(), hoBranch.getBranchName(), null);
        register.assignScope(tenantId, companyId);
        register = posRegisterRepository.save(register);

        PosSession session = PosSession.open(
                "SES-" + suffix,
                register.getId(), register.getRegisterCode(), register.getRegisterName(),
                creator.getId().toString(), "AK Owner",
                BigDecimal.ZERO, activeFy.getId(), "Morning shift");
        session.assignScope(tenantId, companyId);
        session.assignBranch(hoBranch.getId());
        session = posSessionRepository.save(session);
        register.recordSessionOpened(session.getId());
        posRegisterRepository.save(register);

        // 4. Checkout 2x Chicken Momo + 1x Plain Tea
        String checkout1Body = """
                {
                  "sessionId": %d,
                  "lines": [
                    { "itemId": %d, "quantity": 2, "discountPercentage": 0 },
                    { "itemId": %d, "quantity": 1, "discountPercentage": 0 }
                  ],
                  "paymentMethod": "CASH",
                  "amountTendered": 650.00
                }
                """.formatted(session.getId(), momoId, teaId);

        MvcResult checkout1Res = mockMvc.perform(post("/api/v1/pos/transactions")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkout1Body))
                .andExpect(status().isCreated())
                .andReturn();
        Long tx1Id = readId(checkout1Res);

        // Assert POS_RECIPE stock_movements: -0.2640 KG Chicken, -0.1600 KG Maida, with branch_id and fiscal_year_id
        List<StockMovement> tx1RecipeMovements = stockMovementRepository
                .findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                        tenantId, companyId, "POS_RECIPE", tx1Id, StockMovementType.OUT);
        assertThat(tx1RecipeMovements).hasSize(2);

        StockMovement chickenOut = tx1RecipeMovements.stream()
                .filter(m -> m.getItemId().equals(chickenId))
                .findFirst()
                .orElseThrow();
        assertThat(chickenOut.getSignedQuantity()).isEqualByComparingTo("-0.264000");
        assertThat(chickenOut.getUnitId()).isEqualTo(kg.getId());
        assertThat(chickenOut.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(chickenOut.getFiscalYearId()).isEqualTo(activeFy.getId());

        StockMovement maidaOut = tx1RecipeMovements.stream()
                .filter(m -> m.getItemId().equals(maidaId))
                .findFirst()
                .orElseThrow();
        assertThat(maidaOut.getSignedQuantity()).isEqualByComparingTo("-0.160000");
        assertThat(maidaOut.getUnitId()).isEqualTo(kg.getId());
        assertThat(maidaOut.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(maidaOut.getFiscalYearId()).isEqualTo(activeFy.getId());

        // Plain Tea creates zero stock movements
        assertThat(stockMovementRepository
                .findByTenantIdAndCompanyIdAndItemId(tenantId, companyId, teaId, org.springframework.data.domain.Pageable.unpaged())
                .getContent()).isEmpty();

        // Assert pos_recipe_consumptions has 2 snapshot rows
        List<PosRecipeConsumption> tx1Consumptions = consumptionRepository
                .findByTenantIdAndCompanyIdAndPosTransactionId(tenantId, companyId, tx1Id);
        assertThat(tx1Consumptions).hasSize(2);
        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), chickenId, kg.getId()))
                .isEqualByComparingTo("9.736000");
        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), maidaId, kg.getId()))
                .isEqualByComparingTo("19.840000");

        // 5. Partially return 1x Chicken Momo -> +0.1320 KG Chicken & +0.0800 KG Maida (POS_RECIPE_RETURN)
        String partialReturnBody = """
                {
                  "reason": "Guest returned 1 plate",
                  "lines": [
                    { "itemId": %d, "quantity": 1 }
                  ]
                }
                """.formatted(momoId);

        MvcResult returnRes = mockMvc.perform(post("/api/v1/pos/returns/{transactionId}", tx1Id)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(partialReturnBody))
                .andExpect(status().isOk())
                .andReturn();
        Long creditNoteId = objectMapper.readTree(returnRes.getResponse().getContentAsString()).path("returnTransactionId").asLong();

        List<StockMovement> recipeReturnMovements = stockMovementRepository
                .findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                        tenantId, companyId, "POS_RECIPE_RETURN", creditNoteId, StockMovementType.IN);
        assertThat(recipeReturnMovements).hasSize(2);

        StockMovement chickenReturnIn = recipeReturnMovements.stream()
                .filter(m -> m.getItemId().equals(chickenId))
                .findFirst()
                .orElseThrow();
        assertThat(chickenReturnIn.getSignedQuantity()).isEqualByComparingTo("0.132000");
        assertThat(chickenReturnIn.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(chickenReturnIn.getFiscalYearId()).isEqualTo(activeFy.getId());

        StockMovement maidaReturnIn = recipeReturnMovements.stream()
                .filter(m -> m.getItemId().equals(maidaId))
                .findFirst()
                .orElseThrow();
        assertThat(maidaReturnIn.getSignedQuantity()).isEqualByComparingTo("0.080000");

        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), chickenId, kg.getId()))
                .isEqualByComparingTo("9.868000");
        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), maidaId, kg.getId()))
                .isEqualByComparingTo("19.920000");

        // 6. Checkout a second Chicken Momo transaction (1x Chicken Momo) and void it -> full 1:1 IN reversal
        String checkout2Body = """
                {
                  "sessionId": %d,
                  "lines": [
                    { "itemId": %d, "quantity": 1, "discountPercentage": 0 }
                  ],
                  "paymentMethod": "CASH",
                  "amountTendered": 300.00
                }
                """.formatted(session.getId(), momoId);

        MvcResult checkout2Res = mockMvc.perform(post("/api/v1/pos/transactions")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkout2Body))
                .andExpect(status().isCreated())
                .andReturn();
        Long tx2Id = readId(checkout2Res);

        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), chickenId, kg.getId()))
                .isEqualByComparingTo("9.736000");

        mockMvc.perform(post("/api/v1/pos/transactions/{id}/void", tx2Id)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"Wrong order punched\"}"))
                .andExpect(status().isOk());

        PosTransaction voidedTx2 = posTransactionRepository.findById(tx2Id).orElseThrow();
        assertThat(voidedTx2.getStatus()).isEqualTo(PosTransactionStatus.VOIDED);

        List<StockMovement> tx2VoidInMovements = stockMovementRepository
                .findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                        tenantId, companyId, "POS_RECIPE", tx2Id, StockMovementType.IN);
        assertThat(tx2VoidInMovements).hasSize(2);
        assertThat(tx2VoidInMovements.stream().filter(m -> m.getItemId().equals(chickenId)).findFirst().orElseThrow().getSignedQuantity())
                .isEqualByComparingTo("0.132000");
        assertThat(tx2VoidInMovements.stream().filter(m -> m.getItemId().equals(maidaId)).findFirst().orElseThrow().getSignedQuantity())
                .isEqualByComparingTo("0.080000");

        // Balances restored 1:1 back to post-return state
        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), chickenId, kg.getId()))
                .isEqualByComparingTo("9.868000");
        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), maidaId, kg.getId()))
                .isEqualByComparingTo("19.920000");

        // 7. Restaurant Negative-Stock Policy allows selling before supplier bills arrive, and alerts endpoint lists both low & negative stock
        Long garlicButterId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "RAW-BUTTER-%s",
                  "nameEn": "Cooking Butter",
                  "uomId": %d,
                  "itemType": "RAW_MATERIAL",
                  "taxabilityType": "EXEMPT",
                  "vatRate": 0,
                  "purchasePrice": 600.00,
                  "sellingPrice": 0,
                  "isComponent": true,
                  "isPurchasable": true,
                  "isSellable": false,
                  "isInventoryTracked": true,
                  "reorderLevel": 2.0
                }
                """.formatted(suffix, kg.getId()));

        Long naanId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "DISH-NAAN-%s",
                  "nameEn": "Butter Naan",
                  "uomId": %d,
                  "itemType": "FINISHED_GOODS",
                  "taxabilityType": "TAXABLE",
                  "vatRate": 13,
                  "sellingPrice": 120.00,
                  "isPurchasable": false,
                  "isSellable": true,
                  "isInventoryTracked": false,
                  "isManufactured": false
                }
                """.formatted(suffix, plate.getId()));

        mockMvc.perform(put("/api/v1/inventory/recipes/by-item/{itemId}", naanId)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "finishedItemId": %d,
                                  "yieldQty": 1,
                                  "yieldUomId": %d,
                                  "lines": [
                                    { "ingredientItemId": %d, "netQty": 50, "uomId": %d, "wastagePct": 0 }
                                  ]
                                }
                                """.formatted(naanId, plate.getId(), garlicButterId, g.getId())))
                .andExpect(status().isOk());

        // Selling 2x Butter Naan with zero opening stock succeeds on RESTAURANT WH-MAIN and takes Butter to -0.100000 KG
        mockMvc.perform(post("/api/v1/pos/transactions")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": %d,
                                  "lines": [
                                    { "itemId": %d, "quantity": 2, "discountPercentage": 0 }
                                  ],
                                  "paymentMethod": "CASH",
                                  "amountTendered": 300.00
                                }
                                """.formatted(session.getId(), naanId)))
                .andExpect(status().isCreated());

        assertThat(stockMovementService.onHand(tenantId, companyId, whMain.getId(), garlicButterId, kg.getId()))
                .isEqualByComparingTo("-0.100000");

        // GET /api/v1/inventory/stock-balances/alerts returns negative stock (Cooking Butter) and low stock (Boneless Chicken 9.868 <= 10), excluding Maida (19.92 > 5)
        MvcResult alertsRes = mockMvc.perform(get("/api/v1/inventory/stock-balances/alerts")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString()))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode alerts = objectMapper.readTree(alertsRes.getResponse().getContentAsString());
        assertThat(alerts).hasSize(2);
        assertThat(alerts.get(0).path("itemName").asText()).isEqualTo("Cooking Butter");
        assertThat(alerts.get(0).path("alertType").asText()).isEqualTo("NEGATIVE_STOCK");
        assertThat(alerts.get(0).path("negativeStockAllowed").asBoolean()).isTrue();
        assertThat(alerts.get(1).path("itemName").asText()).isEqualTo("Boneless Chicken");
        assertThat(alerts.get(1).path("alertType").asText()).isEqualTo("LOW_STOCK");
    }

    @Test
    @DisplayName("Kitchen wastage, batch prep, and TVA variance report end-to-end")
    void kitchenWastageBatchPrepAndTvaVarianceReportEndToEnd() throws Exception {
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);

        // Ensure an active master fiscal year exists covering today for CompanyServiceImpl bootstrap
        LocalDate today = LocalDate.now();
        if (masterFiscalYearRepository.findByIsActiveTrueOrderByDisplayOrderAsc().isEmpty()) {
            masterFiscalYearRepository.save(MasterFiscalYear.create(
                    "FY 2082/83",
                    "2082-83",
                    "2082-04-01",
                    "2083-03-31",
                    today.minusMonths(2),
                    today.plusMonths(10),
                    (short) 1));
        }

        Tenant tenant = tenantRepository.save(Tenant.create(
                "AKR-" + suffix,
                "AK Hospitality Tenant",
                "AK Hospitality Tenant",
                "ak-" + suffix + "@erp.local",
                "9800000002",
                "https://akrestaurant.local",
                "Asia/Kathmandu",
                "NPR",
                "en",
                IsolationStrategy.SHARED_SCHEMA));
        Long tenantId = tenant.getId();

        User creator = User.create(
                tenantId,
                "chef-" + suffix,
                "chef-" + suffix + "@erp.local",
                "$2a$10$dummyhashdummyhashdummyhashdummyhashdummyhashdummy",
                "AK",
                "Owner",
                null,
                null,
                null,
                null,
                null);
        creator.activate(Instant.now());
        creator = userRepository.save(creator);

        String restaurantPan = String.format("%09d", 600000000L + (System.nanoTime() % 9999999L));
        CompanyResponse restaurantCo = companyService.createCompany(
                tenantId,
                creator.getId(),
                new CreateCompanyRequest(
                        "AK Restaurant " + suffix,
                        restaurantPan,
                        "Kathmandu",
                        "014440001",
                        "akrest-" + suffix + "@erp.local",
                        CompanyType.PRIVATE_LIMITED,
                        BusinessType.RESTAURANT,
                        FiscalYearType.NEPALI_BS,
                        true,
                        restaurantPan,
                        null,
                        null,
                        "Thamel",
                        "26",
                        "Marg",
                        null,
                        null,
                        null
                ));
        Long companyId = restaurantCo.id();

        // Seed standard units (KG, G, LTR, ML, PLATE) and their UOM conversions
        seedStandardUnits(tenantId, companyId);

        Branch hoBranch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "HO")
                .orElseThrow();
        CompanyFiscalYear activeFy = fiscalYearRepository
                .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                .stream()
                .filter(CompanyFiscalYear::isActive)
                .findFirst()
                .orElseThrow();

        Warehouse whMain = warehouseRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "WH-MAIN")
                .orElseThrow();

        // Ensure UserBranch assignment exists for HO
        if (!userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                tenantId, companyId, creator.getId(), hoBranch.getId())) {
            userBranchRepository.save(UserBranch.assign(
                    UUID.randomUUID(), creator.getId(), hoBranch.getId(), tenantId, companyId, "system", Instant.now(), true));
        }

        // Seeded units
        Unit kg = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "KG").orElseThrow();
        Unit g = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "G").orElseThrow();
        Unit plate = unitRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "PLATE").orElseThrow();

        String token = jwtService.generateAccessToken(
                creator.getId().toString(),
                tenantId,
                creator.getUsername(),
                creator.getEmail(),
                "AK Owner",
                List.of("TENANT_ADMIN"),
                List.of(
                        "PRODUCT_CREATE", "PRODUCT_UPDATE", "PRODUCT_VIEW",
                        "INVENTORY_VIEW", "INVENTORY_ADJUST",
                        "POS_TRANSACTION_CHECKOUT", "POS_TRANSACTION_VOID", "POS_TRANSACTION_VIEW",
                        "POS_RETURN_CREATE"
                ));

        // Create raw ingredients: Boneless Chicken (10 KG) and Maida (20 KG)
        Long chickenId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "RAW-CHKN-%s",
                  "nameEn": "Boneless Chicken",
                  "uomId": %d,
                  "itemType": "RAW_MATERIAL",
                  "taxabilityType": "EXEMPT",
                  "vatRate": 0,
                  "purchasePrice": 450.00,
                  "sellingPrice": 0,
                  "isComponent": true,
                  "isPurchasable": true,
                  "isSellable": false,
                  "isInventoryTracked": true,
                  "reorderLevel": 10.0,
                  "openingQuantity": 10.0,
                  "openingCostPrice": 450.00,
                  "openingWarehouseId": %d
                }
                """.formatted(suffix, kg.getId(), whMain.getId()));

        Long maidaId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "RAW-MAIDA-%s",
                  "nameEn": "Maida",
                  "uomId": %d,
                  "itemType": "RAW_MATERIAL",
                  "taxabilityType": "EXEMPT",
                  "vatRate": 0,
                  "purchasePrice": 90.00,
                  "sellingPrice": 0,
                  "isComponent": true,
                  "isPurchasable": true,
                  "isSellable": false,
                  "isInventoryTracked": true,
                  "reorderLevel": 5.0,
                  "openingQuantity": 20.0,
                  "openingCostPrice": 90.00,
                  "openingWarehouseId": %d
                }
                """.formatted(suffix, kg.getId(), whMain.getId()));

        // Create finished item: Chicken Momo (PLATE) with active recipe
        Long momoId = createItemViaApi(token, companyId, hoBranch.getId(), activeFy.getId(), """
                {
                  "sku": "DISH-MOMO-%s",
                  "nameEn": "Chicken Momo",
                  "uomId": %d,
                  "itemType": "FINISHED_GOODS",
                  "taxabilityType": "TAXABLE",
                  "vatRate": 13,
                  "sellingPrice": 250.00,
                  "isPurchasable": false,
                  "isSellable": true,
                  "isInventoryTracked": false,
                  "isManufactured": false
                }
                """.formatted(suffix, plate.getId()));

        // Create recipe: 120g chicken (10% wastage) + 80g maida per plate
        String recipePayload = """
                {
                  "finishedItemId": %d,
                  "code": "RCP-MOMO-%s",
                  "name": "Chicken Momo Recipe",
                  "yieldQty": 1,
                  "yieldUomId": %d,
                  "notes": "10 pct chicken trim wastage",
                  "lines": [
                    {
                      "ingredientItemId": %d,
                      "netQty": 120,
                      "uomId": %d,
                      "wastagePct": 10,
                      "sortOrder": 1
                    },
                    {
                      "ingredientItemId": %d,
                      "netQty": 80,
                      "uomId": %d,
                      "wastagePct": 0,
                      "sortOrder": 2
                    }
                  ]
                }
                """.formatted(momoId, suffix, plate.getId(), chickenId, g.getId(), maidaId, g.getId());

        mockMvc.perform(put("/api/v1/inventory/recipes/by-item/{itemId}", momoId)
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recipePayload))
                .andExpect(status().isOk());

        // Verify item is marked manufactured after recipe creation
        Item momoAfterRecipe = itemRepository.findById(momoId).orElseThrow();
        assertThat(momoAfterRecipe.getIsManufactured()).isTrue();

        // -------------------------------------------------------------------
        // 1. POST /api/v1/inventory/wastage  (2.0 KG chicken spoilage)
        // -------------------------------------------------------------------
        String wastagePayload = """
                {
                  "branchId": %d,
                  "warehouseId": %d,
                  "fiscalYearId": %d,
                  "wastageDate": "%s",
                  "reason": "SPOILAGE",
                  "notes": "Test spoilage",
                  "lines": [
                    {
                      "itemId": %d,
                      "unitId": %d,
                      "quantity": 2.0
                    }
                  ]
                }
                """.formatted(
                hoBranch.getId(),
                whMain.getId(),
                activeFy.getId(),
                Instant.now().toString(),
                chickenId,
                kg.getId()
        );

        MvcResult wastageRes = mockMvc.perform(post("/api/v1/inventory/wastage")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wastagePayload))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode wastageJson = objectMapper.readTree(wastageRes.getResponse().getContentAsString());
        String wastageRef = wastageJson.path("referenceNumber").asText();
        assertThat(wastageRef).isNotBlank();
        assertThat(wastageRef).startsWith("WST-");

        // Verify stock movement OUT with referenceType KITCHEN_WASTAGE
        List<StockMovement> wastageMovements = stockMovementRepository
                .findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                        tenantId, companyId, "KITCHEN_WASTAGE", wastageJson.path("referenceId").asLong(), StockMovementType.OUT);
        assertThat(wastageMovements).hasSize(1);
        StockMovement chickenWastage = wastageMovements.get(0);
        assertThat(chickenWastage.getItemId()).isEqualTo(chickenId);
        assertThat(chickenWastage.getSignedQuantity()).isEqualByComparingTo("-2.000");
        assertThat(chickenWastage.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(chickenWastage.getFiscalYearId()).isEqualTo(activeFy.getId());

        // -------------------------------------------------------------------
        // 2. POST /api/v1/inventory/batch-prep  (produce 5.0 PLATE momos)
        // -------------------------------------------------------------------
        String prepPayload = """
                {
                  "branchId": %d,
                  "warehouseId": %d,
                  "fiscalYearId": %d,
                  "prepDate": "%s",
                  "finishedItemId": %d,
                  "producedQty": 5.0,
                  "unitId": %d,
                  "notes": "Batch prep for lunch"
                }
                """.formatted(
                hoBranch.getId(),
                whMain.getId(),
                activeFy.getId(),
                Instant.now().toString(),
                momoId,
                plate.getId()
        );

        MvcResult prepRes = mockMvc.perform(post("/api/v1/inventory/batch-prep")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(prepPayload))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode prepJson = objectMapper.readTree(prepRes.getResponse().getContentAsString());
        String prepRef = prepJson.path("referenceNumber").asText();
        assertThat(prepRef).isNotBlank();
        assertThat(prepRef).startsWith("PREP-");

        // Verify BATCH_PREP_CONSUME OUT movements for raw ingredients
        List<StockMovement> consumeMovements = stockMovementRepository
                .findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                        tenantId, companyId, "BATCH_PREP_CONSUME", prepJson.path("referenceId").asLong(), StockMovementType.OUT);
        assertThat(consumeMovements).hasSize(2);

        StockMovement chickenConsume = consumeMovements.stream()
                .filter(m -> m.getItemId().equals(chickenId))
                .findFirst()
                .orElseThrow();
        // 5 plates * (120g * 1.10 wastage) = 660g = 0.660 KG
        assertThat(chickenConsume.getSignedQuantity()).isEqualByComparingTo("-0.660");
        assertThat(chickenConsume.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(chickenConsume.getFiscalYearId()).isEqualTo(activeFy.getId());

        StockMovement maidaConsume = consumeMovements.stream()
                .filter(m -> m.getItemId().equals(maidaId))
                .findFirst()
                .orElseThrow();
        // 5 plates * 80g = 400g = 0.400 KG
        assertThat(maidaConsume.getSignedQuantity()).isEqualByComparingTo("-0.400");

        // Verify BATCH_PREP_PRODUCE IN movement for finished item
        List<StockMovement> produceMovements = stockMovementRepository
                .findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                        tenantId, companyId, "BATCH_PREP_PRODUCE", prepJson.path("referenceId").asLong(), StockMovementType.IN);
        assertThat(produceMovements).hasSize(1);
        StockMovement momoProduce = produceMovements.get(0);
        assertThat(momoProduce.getItemId()).isEqualTo(momoId);
        assertThat(momoProduce.getSignedQuantity()).isEqualByComparingTo("5.000");
        assertThat(momoProduce.getBranchId()).isEqualTo(hoBranch.getId());
        assertThat(momoProduce.getFiscalYearId()).isEqualTo(activeFy.getId());

        // -------------------------------------------------------------------
        // 3. GET /api/v1/inventory/reports/tva-variance
        // -------------------------------------------------------------------
        String fromDate = LocalDate.now().toString() + "T00:00:00.000Z";
        String toDate = LocalDate.now().toString() + "T23:59:59.999Z";

        MvcResult tvaRes = mockMvc.perform(get("/api/v1/inventory/reports/tva-variance")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", hoBranch.getId().toString())
                        .header("X-Fiscal-Year-Id", activeFy.getId().toString())
                        .param("branchId", hoBranch.getId().toString())
                        .param("warehouseId", whMain.getId().toString())
                        .param("fiscalYearId", activeFy.getId().toString())
                        .param("fromDate", fromDate)
                        .param("toDate", toDate))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode tvaJson = objectMapper.readTree(tvaRes.getResponse().getContentAsString());
        JsonNode lines = tvaJson.path("lines");
        assertThat(lines.isArray()).isTrue();

        // Find chicken line in the variance report
        JsonNode chickenLine = null;
        for (JsonNode line : lines) {
            if (line.path("itemId").asLong() == chickenId) {
                chickenLine = line;
                break;
            }
        }
        assertThat(chickenLine).isNotNull();

        // theoreticalPrepQty > 0 (0.660 KG for 5 plates with 10% wastage)
        assertThat(chickenLine.path("theoreticalPrepQty").asDouble()).isGreaterThan(0);
        // recordedWastageQty == 2.0
        assertThat(chickenLine.path("recordedWastageQty").asDouble()).isEqualTo(2.0);
        // actualUsageQty == theoreticalUsageQty + recordedWastageQty + actualShrinkageQty
        double theoreticalUsage = chickenLine.path("theoreticalUsageQty").asDouble();
        double recordedWastage = chickenLine.path("recordedWastageQty").asDouble();
        double actualShrinkage = chickenLine.path("actualShrinkageQty").asDouble();
        double actualUsage = chickenLine.path("actualUsageQty").asDouble();
        assertThat(actualUsage).isEqualTo(theoreticalUsage + recordedWastage + actualShrinkage);

        // closingQty matches exact ledger balance
        double ledgerOnHand = stockMovementService.onHand(tenantId, companyId, whMain.getId(), chickenId, kg.getId()).doubleValue();
        double closingQty = chickenLine.path("closingQty").asDouble();
        assertThat(closingQty).isEqualTo(ledgerOnHand);
    }

    private Long createItemViaApi(String token, Long companyId, Long branchId, Long fiscalYearId, String body) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/inventory/items")
                        .header("Authorization", "Bearer " + token)
                        .header("X-Company-Id", companyId.toString())
                        .header("X-Branch-Id", branchId.toString())
                        .header("X-Fiscal-Year-Id", fiscalYearId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(res);
    }

    private Long readId(MvcResult result) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        if (json.has("data") && json.get("data").has("id")) {
            return json.get("data").get("id").asLong();
        }
        return json.get("id").asLong();
    }
}
