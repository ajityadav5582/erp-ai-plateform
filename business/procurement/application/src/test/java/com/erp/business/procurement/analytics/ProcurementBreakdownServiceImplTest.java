package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.ProcurementBreakdownsResponse;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcurementBreakdownServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 4L;

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private CurrentBranchProvider currentBranchProvider;
    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;

    private ProcurementBreakdownServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProcurementBreakdownServiceImpl(jdbc, context);
        service.setBranchScopeGuard(new BranchScopeGuard(currentBranchProvider, branchAccessEvaluator));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void rejectsCompanyWideBreakdownForNonAdmin() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        assertThatThrownBy(() -> service.getBreakdowns(
                TENANT_ID, COMPANY_ID,
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 1),
                null, true, null, 10))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void aggregatesSupplierScorecardItemsWarehousesLandedCostAgingAndVariances() {
        BranchContext.setScope(new BranchContext.BranchScope(6L, Set.of(6L), false));
        lenient().when(context.hasPermission(anyString())).thenAnswer(inv -> {
            String perm = inv.getArgument(0, String.class);
            return PurchaseOrderPermissions.VIEW.equals(perm)
                    || ProcurementPermissions.GOODS_RECEIPT_VIEW.equals(perm)
                    || ProcurementPermissions.PURCHASE_INVOICE_VIEW.equals(perm)
                    || ProcurementPermissions.PURCHASE_RETURN_VIEW.equals(perm)
                    || ProcurementPermissions.SUPPLIER_PAYMENT_VIEW.equals(perm);
        });

        when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("NPR"));

        LocalDate today = LocalDate.now();
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("MAX(pi.supplier_vat_registration_status)") && sql.contains("pi.invoice_date BETWEEN")) {
                return List.of(
                        Map.of(
                                "supplier_id", 10L,
                                "supplier_code", "SUP-10",
                                "supplier_name", "Himalayan Distributors",
                                "vat_status", "VAT_REGISTERED",
                                "pan_number", "301234567",
                                "invoice_count", 4L,
                                "billed_spend", new BigDecimal("80000.0000")
                        ),
                        Map.of(
                                "supplier_id", 20L,
                                "supplier_code", "SUP-20",
                                "supplier_name", "Kathmandu Logistics",
                                "vat_status", "PAN_ONLY",
                                "pan_number", "600999888",
                                "invoice_count", 1L,
                                "billed_spend", new BigDecimal("20000.0000")
                        )
                );
            }
            if (sql.contains("AS open_payable")) {
                return List.of(Map.of(
                        "supplier_id", 10L,
                        "supplier_code", "SUP-10",
                        "supplier_name", "Himalayan Distributors",
                        "vat_status", "VAT_REGISTERED",
                        "pan_number", "301234567",
                        "open_payable", new BigDecimal("35000.0000")
                ));
            }
            if (sql.contains("FROM purchase_orders o") && sql.contains("COUNT(*) AS order_count")) {
                return List.of(Map.of(
                        "supplier_id", 10L,
                        "supplier_code", "SUP-10",
                        "supplier_name", "Himalayan Distributors",
                        "order_count", 5L
                ));
            }
            if (sql.contains("AS grn_with_expected")) {
                return List.of(Map.of(
                        "supplier_id", 10L,
                        "supplier_code", "SUP-10",
                        "supplier_name", "Himalayan Distributors",
                        "grn_with_expected", 4L,
                        "on_time_count", 3L
                ));
            }
            if (sql.contains("FROM purchase_returns pr")) {
                return List.of(Map.of(
                        "supplier_id", 10L,
                        "supplier_code", "SUP-10",
                        "supplier_name", "Himalayan Distributors",
                        "returned_value", new BigDecimal("8000.0000")
                ));
            }
            if (sql.contains("FROM goods_receipt_lines grl")) {
                return List.of(Map.of(
                        "warehouse_id", 2L,
                        "warehouse_code", "WH-KTM",
                        "warehouse_name", "Kathmandu Central",
                        "receipt_count", 4L,
                        "base_value", new BigDecimal("90000.0000"),
                        "landed_value", new BigDecimal("9000.0000")
                ));
            }
            if (sql.contains("FROM goods_receipt_landed_costs lc")) {
                return List.of(Map.of(
                        "charge_type", "FREIGHT",
                        "charge_count", 2L,
                        "total_amount", new BigDecimal("9000.0000")
                ));
            }
            if (sql.contains("SELECT pi.invoice_date, pi.due_date, pi.balance_amount")) {
                return List.of(
                        Map.of(
                                "invoice_date", Date.valueOf(today.minusDays(5)),
                                "due_date", Date.valueOf(today.plusDays(10)),
                                "balance_amount", new BigDecimal("15000.0000")
                        ),
                        Map.of(
                                "invoice_date", Date.valueOf(today.minusDays(50)),
                                "due_date", Date.valueOf(today.minusDays(20)),
                                "balance_amount", new BigDecimal("20000.0000")
                        ),
                        Map.of(
                                "invoice_date", Date.valueOf(today.minusDays(181)),
                                "due_date", Date.valueOf(today.minusDays(181)),
                                "balance_amount", new BigDecimal("5000.0000")
                        )
                );
            }
            if (sql.contains("FROM supplier_payments sp")) {
                return List.of(Map.of(
                        "payment_method", "BANK_TRANSFER",
                        "payment_count", 3L,
                        "total_amt", new BigDecimal("65000.0000")
                ));
            }
            return List.of();
        });

        when(jdbc.queryForMap(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("AS base_value")) {
                return Map.of("base_value", new BigDecimal("90000.0000"));
            }
            if (sql.contains("AS tds_total")) {
                return Map.of(
                        "tds_total", new BigDecimal("1200.0000"),
                        "direct_count", 1L,
                        "direct_amt", new BigDecimal("20000.0000"),
                        "grn_count", 4L,
                        "grn_amt", new BigDecimal("80000.0000")
                );
            }
            return Map.of();
        });

        when(jdbc.query(anyString(), ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class)))
                .thenAnswer(inv -> {
                    String sql = inv.getArgument(0, String.class);
                    RowMapper<?> mapper = inv.getArgument(1, RowMapper.class);
                    if (sql.contains("GROUP BY pil.item_id")) {
                        ResultSet rs = mock(ResultSet.class);
                        when(rs.getLong("item_id")).thenReturn(700L);
                        when(rs.getString("item_code")).thenReturn("SKU-700");
                        when(rs.getString("item_name")).thenReturn("Industrial Motor");
                        when(rs.getString("uom_code")).thenReturn("PCS");
                        when(rs.getBigDecimal("total_qty")).thenReturn(new BigDecimal("10.000000"));
                        when(rs.getBigDecimal("total_spend")).thenReturn(new BigDecimal("80000.0000"));
                        when(rs.getLong("invoice_count")).thenReturn(3L);
                        return List.of(mapper.mapRow(rs, 0));
                    }
                    if (sql.contains("GROUP BY pil.tax_category")) {
                        ResultSet rs = mock(ResultSet.class);
                        when(rs.getString("tax_category")).thenReturn("TAXABLE");
                        when(rs.getBigDecimal("line_amt")).thenReturn(new BigDecimal("80000.0000"));
                        when(rs.getBigDecimal("taxable_amt")).thenReturn(new BigDecimal("70796.4600"));
                        when(rs.getBigDecimal("tax_amt")).thenReturn(new BigDecimal("9203.5400"));
                        return List.of(mapper.mapRow(rs, 0));
                    }
                    if (sql.contains("JOIN purchase_order_lines pol")) {
                        ResultSet rs = mock(ResultSet.class);
                        when(rs.getLong("invoice_id")).thenReturn(301L);
                        when(rs.getString("invoice_number")).thenReturn("SINV-301");
                        when(rs.getObject("invoice_date")).thenReturn(Date.valueOf(today.minusDays(2)));
                        when(rs.getString("po_number")).thenReturn("PO-0012");
                        when(rs.getString("grn_number")).thenReturn("GRN-0018");
                        when(rs.getString("supplier_name")).thenReturn("Himalayan Distributors");
                        when(rs.getString("item_code")).thenReturn("SKU-700");
                        when(rs.getString("item_name")).thenReturn("Industrial Motor");
                        when(rs.getString("uom_code")).thenReturn("PCS");
                        when(rs.getString("currency")).thenReturn("NPR");
                        when(rs.getBigDecimal("po_unit_price")).thenReturn(new BigDecimal("7800.0000"));
                        when(rs.getBigDecimal("billed_unit_price")).thenReturn(new BigDecimal("8000.0000"));
                        when(rs.getBigDecimal("received_qty")).thenReturn(new BigDecimal("5.000000"));
                        when(rs.getBigDecimal("billed_qty")).thenReturn(new BigDecimal("5.000000"));
                        when(rs.getBigDecimal("impact_amt")).thenReturn(new BigDecimal("1000.0000"));
                        return List.of(mapper.mapRow(rs, 0));
                    }
                    return List.of();
                });

        ProcurementBreakdownsResponse resp = service.getBreakdowns(
                TENANT_ID, COMPANY_ID, today.minusDays(60), today, null, false, null, 10);

        assertThat(resp.chartCurrency()).isEqualTo("NPR");
        assertThat(resp.totalBilledSpend()).isEqualByComparingTo("100000.0000");

        assertThat(resp.topSuppliers()).hasSize(2);
        assertThat(resp.topSuppliers().get(0).supplierName()).isEqualTo("Himalayan Distributors");
        assertThat(resp.topSuppliers().get(0).spendSharePercent()).isEqualTo(80.0);
        assertThat(resp.topSuppliers().get(0).onTimeDeliveryPercent()).isEqualTo(75.0);
        assertThat(resp.topSuppliers().get(0).returnRatePercent()).isEqualTo(10.0);
        assertThat(resp.topSuppliers().get(0).openPayable()).isEqualByComparingTo("35000.0000");

        assertThat(resp.topItems()).hasSize(1);
        assertThat(resp.topItems().get(0).avgUnitPrice()).isEqualByComparingTo("8000.0000");

        assertThat(resp.warehouses()).hasSize(1);
        assertThat(resp.warehouses().get(0).effectiveValue()).isEqualByComparingTo("99000.0000");

        assertThat(resp.landedCost().upliftPercent()).isEqualTo(10.0);
        assertThat(resp.landedCost().charges()).hasSize(1);

        assertThat(resp.apAging()).hasSize(6);
        assertThat(resp.apAging().get(0).amount()).isEqualByComparingTo("15000.0000");
        assertThat(resp.apAging().get(1).amount()).isEqualByComparingTo("20000.0000");
        assertThat(resp.apAging().get(4).bucketKey()).isEqualTo("91_180");
        assertThat(resp.apAging().get(4).amount()).isEqualByComparingTo("0.0000");
        assertThat(resp.apAging().get(5).bucketKey()).isEqualTo("180_PLUS");
        assertThat(resp.apAging().get(5).amount()).isEqualByComparingTo("5000.0000");

        assertThat(resp.taxAndSettlement().tdsWithheldTotal()).isEqualByComparingTo("1200.0000");
        assertThat(resp.threeWayVariances()).hasSize(1);
        assertThat(resp.threeWayVariances().get(0).priceVariancePerUnit()).isEqualByComparingTo("200.0000");
    }
}
