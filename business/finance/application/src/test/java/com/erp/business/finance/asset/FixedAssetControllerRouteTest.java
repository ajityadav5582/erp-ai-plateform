package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.Annex5PoolRowResponse;
import com.erp.business.finance.asset.dto.Annex5ScheduleResponse;
import com.erp.business.finance.asset.dto.DepreciationRunItemResponse;
import com.erp.business.finance.asset.dto.DepreciationScheduleResponse;
import com.erp.business.finance.asset.dto.FixedAssetResponse;
import com.erp.business.finance.domain.AssetPurchaseSource;
import com.erp.business.finance.domain.BookDepreciationMethod;
import com.erp.business.finance.domain.DepreciationPool;
import com.erp.business.finance.domain.DepreciationRunStatus;
import com.erp.business.finance.domain.FixedAssetStatus;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class FixedAssetControllerRouteTest {

    @Mock
    private FixedAssetService assetService;
    @Mock
    private BusinessContextAccessor contextAccessor;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(contextAccessor.getTenantId()).thenReturn(1L);
        when(contextAccessor.getCompanyId()).thenReturn(2L);
        mockMvc = MockMvcBuilders.standaloneSetup(new FixedAssetController(assetService, contextAccessor))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void depreciationScheduleRouteDoesNotCollideWithNumericIdRoute() throws Exception {
        DepreciationScheduleResponse blockB = new DepreciationScheduleResponse(
                DepreciationPool.BLOCK_B,
                DepreciationPool.BLOCK_B.getDescription(),
                new BigDecimal("0.2500"),
                new BigDecimal("200000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("200000.00"),
                new BigDecimal("50000.00"),
                new BigDecimal("150000.00"),
                1
        );
        when(assetService.calculateDepreciationSchedule(1L, 2L, "2083/84"))
                .thenReturn(List.of(blockB));

        mockMvc.perform(get("/api/v1/finance/fixed-assets/depreciation-schedule")
                        .param("fiscalYearCode", "2083/84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pool").value("BLOCK_B"))
                .andExpect(jsonPath("$[0].depreciationAmount").value(50000.00));

        verify(assetService).calculateDepreciationSchedule(1L, 2L, "2083/84");
    }

    @Test
    void annex5RouteDoesNotCollideWithNumericIdRoute() throws Exception {
        Annex5PoolRowResponse row = new Annex5PoolRowResponse(
                DepreciationPool.BLOCK_B,
                DepreciationPool.BLOCK_B.getDescription(),
                new BigDecimal("25.00"),
                new BigDecimal("100000.00"),
                new BigDecimal("90000.00"),
                new BigDecimal("90000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("90000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("190000.00"),
                new BigDecimal("47500.00"),
                new BigDecimal("142500.00"),
                2
        );
        Annex5ScheduleResponse response = new Annex5ScheduleResponse(
                "Himalayan Co.",
                "600123456",
                82L,
                "2082/83",
                LocalDate.of(2025, 7, 17),
                LocalDate.of(2026, 7, 16),
                List.of(row),
                new BigDecimal("100000.00"),
                new BigDecimal("90000.00"),
                new BigDecimal("90000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("190000.00"),
                new BigDecimal("47500.00"),
                new BigDecimal("142500.00")
        );
        when(assetService.calculateAnnex5Schedule(1L, 2L, 82L, null)).thenReturn(response);

        mockMvc.perform(get("/api/v1/finance/fixed-assets/annex-5").param("fiscalYearId", "82"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fiscalYearId").value(82))
                .andExpect(jsonPath("$.pools[0].pool").value("BLOCK_B"))
                .andExpect(jsonPath("$.totalEligibleDepreciation").value(47500.00));

        mockMvc.perform(get("/api/v1/finance/fixed-assets/annex-5/export/excel").param("fiscalYearId", "82"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));

        verify(assetService, org.mockito.Mockito.times(2)).calculateAnnex5Schedule(1L, 2L, 82L, null);
    }

    @Test
    void numericIdRouteRoutesToGetAssetById() throws Exception {
        FixedAssetResponse asset = new FixedAssetResponse(
                1L,
                3L,
                "FA-001",
                "MacBook Pro",
                null,
                DepreciationPool.BLOCK_B,
                DepreciationPool.BLOCK_B.getDescription(),
                LocalDate.of(2026, 1, 10),
                "2082-09-26",
                LocalDate.of(2026, 1, 10),
                AssetPurchaseSource.OPENING_BALANCE,
                null,
                null,
                BookDepreciationMethod.WDV,
                new BigDecimal("25.00"),
                null,
                null,
                new BigDecimal("200000.00"),
                BigDecimal.ZERO,
                new BigDecimal("200000.00"),
                new BigDecimal("200000.00"),
                BigDecimal.ZERO,
                new BigDecimal("0.2500"),
                null,
                FixedAssetStatus.ACTIVE,
                null,
                null
        );
        when(assetService.getAssetById(1L, 2L, 1L)).thenReturn(asset);

        mockMvc.perform(get("/api/v1/finance/fixed-assets/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.assetCode").value("FA-001"));

        verify(assetService).getAssetById(1L, 2L, 1L);
    }

    @Test
    void undoDepreciationRunRouteRoutesCleanly() throws Exception {
        DepreciationRunItemResponse reversed = new DepreciationRunItemResponse(
                9L,
                82L,
                "2082/83",
                1L,
                "FA-001",
                "MacBook Pro",
                LocalDate.of(2026, 7, 16),
                new BigDecimal("50000.00"),
                new BigDecimal("200000.00"),
                new BigDecimal("150000.00"),
                701L,
                "DEP-2082-83-000001",
                702L,
                DepreciationRunStatus.REVERSED
        );
        when(assetService.undoDepreciationRun(1L, 2L, 9L)).thenReturn(reversed);

        mockMvc.perform(post("/api/v1/finance/fixed-assets/depreciation-runs/9/undo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.status").value("REVERSED"));

        verify(assetService).undoDepreciationRun(1L, 2L, 9L);
    }
}

