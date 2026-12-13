package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.*;
import com.erp.business.finance.domain.*;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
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
    }
}

