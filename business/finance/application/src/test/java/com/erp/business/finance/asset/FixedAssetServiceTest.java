package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.*;
import com.erp.business.finance.domain.*;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.erp.platform.common.tenancy.BranchContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FixedAssetServiceTest {

    @Mock private FixedAssetRepository assetRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private AccountGroupRepository groupRepository;
    @Mock private JournalVoucherRepository voucherRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private DocumentNumberService documentNumberService;
    @Mock private CompanyRepository companyRepository;
    @Mock private FixedAssetDepreciationRunRepository depreciationRunRepository;

    private FixedAssetServiceImpl service;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    @BeforeEach
    void setUp() {
        service = new FixedAssetServiceImpl(
                assetRepository,
                accountRepository,
                groupRepository,
                voucherRepository,
                fiscalYearRepository,
                documentNumberService
        );
        service.setCompanyRepository(companyRepository);
        service.setDepreciationRunRepository(depreciationRunRepository);

        when(assetRepository.save(any(FixedAsset.class))).thenAnswer(inv -> {
            FixedAsset a = inv.getArgument(0);
            if (a.getId() == null) {
                ReflectionTestUtils.setField(a, "id", 1001L);
            }
            return a;
        });

        when(voucherRepository.save(any(JournalVoucher.class))).thenAnswer(inv -> {
            JournalVoucher v = inv.getArgument(0);
            if (v.getId() == null) {
                ReflectionTestUtils.setField(v, "id", 5001L);
            }
            return v;
        });
        BranchContext.setBranchId(1L);
    }

    @Test
    @DisplayName("createAsset should set default Schedule 2 rate and assign scope")
    void testCreateAssetSuccess() {
        CreateFixedAssetRequest request = new CreateFixedAssetRequest(
                "VEH-001", "Delivery Van", "Tata Ace delivery van",
                DepreciationPool.BLOCK_C, LocalDate.of(2024, 8, 1),
                new BigDecimal("2000000.00"), BigDecimal.ZERO, null, 1L
        );

        when(assetRepository.existsByTenantIdAndCompanyIdAndAssetCode(tenantId, companyId, "VEH-001")).thenReturn(false);

        FixedAssetResponse res = service.createAsset(tenantId, companyId, request);

        assertNotNull(res);
        assertEquals("VEH-001", res.assetCode());
        assertEquals(DepreciationPool.BLOCK_C, res.pool());
        assertEquals(new BigDecimal("0.2000"), res.depreciationRate());
        assertEquals(new BigDecimal("2000000.00"), res.currentWdv());
        verify(assetRepository).save(any(FixedAsset.class));
    }

    @Test
    @DisplayName("calculateDepreciationSchedule applies 25% WDV for Block B computers & office equipment")
    void testScheduleBlockB() {
        FixedAsset computer = FixedAsset.create(
                tenantId, companyId, null, "IT-001", "MacBook Pro",
                "Laptop", DepreciationPool.BLOCK_B, LocalDate.of(2023, 8, 1),
                new BigDecimal("200000.00"), BigDecimal.ZERO, null
        );

        when(assetRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(List.of(computer));

        List<DepreciationScheduleResponse> schedules = service.calculateDepreciationSchedule(tenantId, companyId, "2081-82");

        DepreciationScheduleResponse blockB = schedules.stream()
                .filter(s -> s.pool() == DepreciationPool.BLOCK_B)
                .findFirst().orElseThrow();

        assertEquals(new BigDecimal("200000.00"), blockB.openingWdv());
        assertEquals(new BigDecimal("0.2500"), blockB.depreciationRate());
        // 200,000 * 25% = 50,000
        assertEquals(new BigDecimal("50000.00"), blockB.depreciationAmount());
        assertEquals(new BigDecimal("150000.00"), blockB.closingWdv());
    }

    @Test
    @DisplayName("postDepreciationVoucher generates balanced Dr. 5030, Cr. 1290 voucher and updates asset WDV")
    void testPostDepreciationVoucher() {
        FixedAsset building = FixedAsset.create(
                tenantId, companyId, null, "BLD-001", "Factory Building",
                "Plant Building", DepreciationPool.BLOCK_A, LocalDate.of(2023, 7, 20),
                new BigDecimal("10000000.00"), BigDecimal.ZERO, null
        );

        when(assetRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(List.of(building));
        when(assetRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, FixedAssetStatus.ACTIVE))
                .thenReturn(List.of(building));

        Account expAcc = mock(Account.class);
        when(expAcc.getId()).thenReturn(503L);
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "5030")).thenReturn(Optional.of(expAcc));

        Account depAcc = mock(Account.class);
        when(depAcc.getId()).thenReturn(129L);
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1290")).thenReturn(Optional.of(depAcc));

        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), eq("JOURNAL_VOUCHER"), anyString(), anyString()))
                .thenReturn("DEP-2081-000001");

        DepreciationRunResponse run = service.postDepreciationVoucher(tenantId, companyId, "2081-82", 1L);

        assertNotNull(run);
        // Block A: 10,000,000 * 5% = 500,000
        assertEquals(new BigDecimal("500000.00"), run.totalDepreciation());
        assertEquals("DEP-2081-000001", run.voucherNumber());

        ArgumentCaptor<JournalVoucher> captor = ArgumentCaptor.forClass(JournalVoucher.class);
        verify(voucherRepository).save(captor.capture());
        JournalVoucher voucher = captor.getValue();

        assertEquals(new BigDecimal("500000.0000"), voucher.getTotalDebit());
        assertEquals(new BigDecimal("500000.0000"), voucher.getTotalCredit());
        assertEquals(JournalVoucherStatus.POSTED, voucher.getStatus());
        verify(depreciationRunRepository).save(any(FixedAssetDepreciationRun.class));
    }

    @Test
    @DisplayName("books_lock_date blocks createAsset, postDepreciationVoucher, and undoDepreciationRun with ConflictException")
    void testBooksLockDateGuards() {
        Company lockedCompany = mock(Company.class);
        when(lockedCompany.getBooksLockDate()).thenReturn(LocalDate.of(2026, 7, 16));
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(lockedCompany));

        CreateFixedAssetRequest createReq = new CreateFixedAssetRequest(
                "FA-LOCK", "Generator", null,
                DepreciationPool.BLOCK_D, LocalDate.of(2026, 7, 16),
                new BigDecimal("500000.00"), BigDecimal.ZERO, null, 1L
        );

        assertThrows(ConflictException.class, () -> service.createAsset(tenantId, companyId, createReq));

        FixedAsset building = FixedAsset.create(
                tenantId, companyId, 1L, "BLD-LOCK", "Warehouse",
                null, DepreciationPool.BLOCK_A, LocalDate.of(2023, 8, 1),
                new BigDecimal("1000000.00"), BigDecimal.ZERO, null
        );
        ReflectionTestUtils.setField(building, "id", 2001L);

        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "2082/83", "2082/83",
                "2082-04-01", "2083-03-32",
                LocalDate.of(2025, 7, 17), LocalDate.of(2026, 7, 16),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fy, "id", 82L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of(fy));
        when(assetRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(List.of(building));

        assertThrows(ConflictException.class,
                () -> service.postDepreciationVoucher(tenantId, companyId, "2082/83", 1L));

        FixedAssetDepreciationRun lockedRun = FixedAssetDepreciationRun.create(
                tenantId, companyId, 1L, 82L, "2082/83", 2001L,
                LocalDate.of(2026, 7, 16), new BigDecimal("50000.00"),
                new BigDecimal("1000000.00"), new BigDecimal("950000.00"),
                9001L, "DEP-1", "admin"
        );
        ReflectionTestUtils.setField(lockedRun, "id", 301L);
        when(depreciationRunRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 301L))
                .thenReturn(Optional.of(lockedRun));

        assertThrows(ConflictException.class, () -> service.undoDepreciationRun(tenantId, companyId, 301L));
    }

    @Test
    @DisplayName("Duplicate depreciation posting for same asset and fiscal year throws ConflictException")
    void testDuplicateDepreciationThrowsConflict() {
        FixedAsset computer = FixedAsset.create(
                tenantId, companyId, 1L, "IT-DUP", "Workstation",
                null, DepreciationPool.BLOCK_B, LocalDate.of(2023, 8, 1),
                new BigDecimal("200000.00"), BigDecimal.ZERO, null
        );
        ReflectionTestUtils.setField(computer, "id", 2002L);

        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 2, "2083/84", "2083/84",
                "2083-04-01", "2084-03-31",
                LocalDate.of(2026, 7, 17), LocalDate.of(2027, 7, 16),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fy, "id", 83L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId))
                .thenReturn(List.of(fy));
        when(assetRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(List.of(computer));
        when(assetRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, FixedAssetStatus.ACTIVE))
                .thenReturn(List.of(computer));
        when(depreciationRunRepository.existsByTenantIdAndCompanyIdAndAssetIdAndFiscalYearIdAndStatus(
                tenantId, companyId, 2002L, 83L, DepreciationRunStatus.POSTED)).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> service.postDepreciationVoucher(tenantId, companyId, "2083/84", 1L));
    }

    @Test
    @DisplayName("Missing asset throws ResourceNotFoundException and undoDepreciationRun reverses WDV & voucher")
    void testMissingAssetThrowsNotFoundAndUndoReversesRun() {
        when(assetRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 999L))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getAssetById(tenantId, companyId, 999L));

        FixedAsset asset = FixedAsset.create(
                tenantId, companyId, 1L, "VEH-UNDO", "Pickup Truck",
                null, DepreciationPool.BLOCK_C, LocalDate.of(2024, 8, 1),
                new BigDecimal("1000000.00"), BigDecimal.ZERO, null
        );
        ReflectionTestUtils.setField(asset, "id", 2003L);
        asset.applyDepreciation(new BigDecimal("200000.00"));

        FixedAssetDepreciationRun run = FixedAssetDepreciationRun.create(
                tenantId, companyId, 1L, 83L, "2083/84", 2003L,
                LocalDate.of(2027, 7, 16), new BigDecimal("200000.00"),
                new BigDecimal("1000000.00"), new BigDecimal("800000.00"),
                9002L, "DEP-2083-1", "admin"
        );
        ReflectionTestUtils.setField(run, "id", 302L);

        when(depreciationRunRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 302L))
                .thenReturn(Optional.of(run));
        when(depreciationRunRepository.save(any(FixedAssetDepreciationRun.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(assetRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2003L))
                .thenReturn(Optional.of(asset));

        Account expAcc = mock(Account.class);
        when(expAcc.getId()).thenReturn(503L);
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "5030"))
                .thenReturn(Optional.of(expAcc));
        Account depAcc = mock(Account.class);
        when(depAcc.getId()).thenReturn(129L);
        when(accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1290"))
                .thenReturn(Optional.of(depAcc));
        when(documentNumberService.nextNumber(eq(tenantId), eq(companyId), eq("JOURNAL_VOUCHER"), anyString(), anyString()))
                .thenReturn("DEPREV-2083-000001");

        DepreciationRunItemResponse undone = service.undoDepreciationRun(tenantId, companyId, 302L);

        assertEquals(DepreciationRunStatus.REVERSED, undone.status());
        assertEquals(0, asset.getCurrentWdv().compareTo(new BigDecimal("1000000.00")));
        assertEquals(0, asset.getAccumulatedDepreciation().compareTo(BigDecimal.ZERO));
        verify(voucherRepository).save(any(JournalVoucher.class));
    }

    @Test
    @DisplayName("Annex 5 Schedule 2 computes 100%, 2/3, 1/3 absorption tiers, disposals, closing WDV carry-forward & Excel")
    void testAnnex5AbsorptionTiersAndClosingCarryForward() {
        CompanyFiscalYear fy = CompanyFiscalYear.create(
                tenantId, companyId, (short) 1, "2082/83", "2082/83",
                "2082-04-01", "2083-03-32",
                LocalDate.of(2025, 7, 17), LocalDate.of(2026, 7, 16),
                FiscalYearType.NEPALI_BS
        );
        ReflectionTestUtils.setField(fy, "id", 82L);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 82L))
                .thenReturn(Optional.of(fy));

        Company company = mock(Company.class);
        when(company.getCompanyName()).thenReturn("Himalayan Manufacturing");
        when(company.getPanNumber()).thenReturn("600123456");
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        FixedAsset priorLaptop = FixedAsset.create(
                tenantId, companyId, 1L, "IT-PRIOR", "Old Server", null,
                DepreciationPool.BLOCK_B, LocalDate.of(2024, 9, 1),
                new BigDecimal("100000.00"), BigDecimal.ZERO, null
        );
        FixedAsset shrawanAdd = FixedAsset.create(
                tenantId, companyId, 1L, "IT-Q1", "Workstation", null,
                DepreciationPool.BLOCK_B, LocalDate.of(2025, 8, 1),
                new BigDecimal("90000.00"), BigDecimal.ZERO, null
        );
        FixedAsset maghAdd = FixedAsset.create(
                tenantId, companyId, 1L, "IT-Q3", "Firewall", null,
                DepreciationPool.BLOCK_B, LocalDate.of(2026, 2, 1),
                new BigDecimal("90000.00"), BigDecimal.ZERO, null
        );
        FixedAsset baisakhAdd = FixedAsset.create(
                tenantId, companyId, 1L, "IT-Q4", "Switch", null,
                DepreciationPool.BLOCK_B, LocalDate.of(2026, 5, 1),
                new BigDecimal("90000.00"), BigDecimal.ZERO, null
        );
        FixedAsset disposedAsset = FixedAsset.create(
                tenantId, companyId, 1L, "IT-DISP", "Old Printer", null,
                DepreciationPool.BLOCK_B, LocalDate.of(2023, 8, 1),
                new BigDecimal("20000.00"), BigDecimal.ZERO, null
        );
        disposedAsset.dispose(LocalDate.of(2025, 10, 1), new BigDecimal("20000.00"), "Sold");

        when(assetRepository.findByTenantIdAndCompanyId(tenantId, companyId))
                .thenReturn(List.of(priorLaptop, shrawanAdd, maghAdd, baisakhAdd, disposedAsset));

        Annex5ScheduleResponse res = service.calculateAnnex5Schedule(tenantId, companyId, 82L, 1L);

        assertEquals("Himalayan Manufacturing", res.companyName());
        assertEquals("2082/83", res.fiscalYearCode());

        Annex5PoolRowResponse blockB = res.pools().stream()
                .filter(p -> p.pool() == DepreciationPool.BLOCK_B)
                .findFirst()
                .orElseThrow();

        assertEquals(0, blockB.openingWdv().compareTo(new BigDecimal("120000.00")));
        assertEquals(0, blockB.additionsFullTerm().compareTo(new BigDecimal("90000.00")));
        assertEquals(0, blockB.additionsTwoThirds().compareTo(new BigDecimal("90000.00")));
        assertEquals(0, blockB.additionsOneThird().compareTo(new BigDecimal("90000.00")));
        assertEquals(0, blockB.absorbedAdditions().compareTo(new BigDecimal("180000.00")));
        assertEquals(0, blockB.unabsorbedAdditions().compareTo(new BigDecimal("90000.00")));
        assertEquals(0, blockB.disposals().compareTo(new BigDecimal("20000.00")));
        assertEquals(0, blockB.depreciationBase().compareTo(new BigDecimal("280000.00")));
        assertEquals(0, blockB.eligibleDepreciation().compareTo(new BigDecimal("70000.00")));
        assertEquals(0, blockB.closingWdv().compareTo(new BigDecimal("300000.00")));

        byte[] xlsx = new FixedAssetExportService().exportAnnex5Excel(res);
        assertTrue(xlsx.length > 100);
        assertEquals((byte) 'P', xlsx[0]);
        assertEquals((byte) 'K', xlsx[1]);
    }
}

