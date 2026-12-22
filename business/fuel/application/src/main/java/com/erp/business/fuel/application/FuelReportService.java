package com.erp.business.fuel.application;

import com.erp.business.fuel.domain.FuelMeterShift;
import com.erp.business.fuel.domain.FuelShiftName;
import com.erp.business.fuel.domain.FuelTank;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVariancePeriodTotals;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceReportResponse;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceRowDto;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceStatus;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceSummaryDto;
import com.erp.business.fuel.dto.FuelDtos.FuelCreditSlipStatementResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelCreditSlipStatementRow;
import com.erp.business.fuel.dto.FuelDtos.FuelDsrRowResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelSalesMarginResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelSalesMarginRow;
import com.erp.business.fuel.dto.FuelDtos.FuelSalesMarginTotals;
import com.erp.business.fuel.infrastructure.persistence.FuelMeterShiftRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelTankRepository;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.nepali.date.NepaliDateException;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FuelReportService {

    private static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");
    private static final BigDecimal ZERO_3 = BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final FuelTankRepository tankRepository;
    private final FuelMeterShiftRepository shiftRepository;
    private final ItemService itemService;
    private final BranchScopeGuard branchScopeGuard;
    private final FuelFiscalYearSupport fiscalYearSupport;
    private final FiscalYearScopeGuard fiscalYearScopeGuard;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final BranchRepository branchRepository;
    private final BusinessContextAccessor businessContext;
    private final JdbcTemplate jdbcTemplate;

    @Transactional(readOnly = true)
    public List<FuelDsrRowResponse> getDailyStockRegister(
            LocalDate fromDate,
            LocalDate toDate,
            Long tankId,
            Long fiscalYearId,
            Long branchId,
            boolean includeAllBranches
    ) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        CompanyFiscalYear fy = fiscalYearSupport.resolveReadableFiscalYear(tenantId, companyId, fiscalYearId);
        Long resolvedFyId = fy != null ? fy.getId() : null;

        LocalDate today = LocalDate.now(NEPAL_ZONE);
        LocalDate fyStart = fy != null ? fy.getStartDateAd() : null;
        LocalDate fyEnd = fy != null ? fy.getEndDateAd() : null;

        LocalDate effectiveFrom;
        LocalDate effectiveTo;
        if (fromDate == null && toDate == null && fyStart != null && fyEnd != null) {
            if (!today.isBefore(fyStart) && !today.isAfter(fyEnd)) {
                effectiveTo = today;
                LocalDate sevenDaysAgo = today.minusDays(6);
                effectiveFrom = sevenDaysAgo.isBefore(fyStart) ? fyStart : sevenDaysAgo;
            } else {
                effectiveFrom = fyStart;
                effectiveTo = fyEnd;
            }
        } else {
            effectiveTo = toDate != null ? toDate : (fyEnd != null && today.isAfter(fyEnd) ? fyEnd : today);
            effectiveFrom = fromDate != null ? fromDate : (fyStart != null ? fyStart : effectiveTo.minusDays(6));
            if (effectiveFrom.isAfter(effectiveTo)) {
                throw new IllegalArgumentException("fromDate cannot be after toDate");
            }
            if (fyStart != null && effectiveFrom.isBefore(fyStart)) {
                effectiveFrom = fyStart;
            }
            if (fyEnd != null && effectiveTo.isAfter(fyEnd)) {
                effectiveTo = fyEnd;
            }
            if (effectiveFrom.isAfter(effectiveTo)) {
                return List.of();
            }
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > 366) {
            throw new IllegalArgumentException("Date range cannot exceed 366 days");
        }

        List<FuelTank> tanks;
        if (tankId != null) {
            FuelTank tank = tankRepository.findByIdAndTenantIdAndCompanyId(tankId, tenantId, companyId)
                    .orElseThrow(() -> new EntityNotFoundException("Fuel tank not found: " + tankId));
            branchScopeGuard.assertEntityBranchAccess(tank.getBranchId());
            if (resolvedBranch != null && !resolvedBranch.equals(tank.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Fuel tank " + tankId + " does not belong to active branch " + resolvedBranch);
            }
            tanks = List.of(tank);
        } else {
            tanks = tankRepository.findAllScoped(tenantId, companyId, resolvedBranch).stream()
                    .sorted(Comparator.comparing(FuelTank::getCode, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        }

        if (tanks.isEmpty()) {
            return List.of();
        }

        Map<Long, String> branchNames = branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getBranchName, (a, b) -> a));

        Map<Long, String> fuelNames = new HashMap<>();
        Map<WarehouseItemKey, BigDecimal> costRates = new HashMap<>();
        for (FuelTank tank : tanks) {
            fuelNames.computeIfAbsent(tank.getFuelItemId(), id ->
                    itemService.findById(id).map(ItemService.ItemResponse::getName).orElse("Item #" + id));
            WarehouseItemKey wiKey = new WarehouseItemKey(tank.getWarehouseId(), tank.getFuelItemId());
            costRates.computeIfAbsent(wiKey, key -> loadCostRate(tenantId, companyId, key.warehouseId(), key.itemId()));
        }

        Instant rangeStart = effectiveFrom.atStartOfDay(NEPAL_ZONE).toInstant();
        Instant rangeEndExclusive = effectiveTo.plusDays(1).atStartOfDay(NEPAL_ZONE).toInstant();

        Map<WarehouseItemKey, BigDecimal> openingBeforeRange = loadOpeningStockBefore(
                tenantId, companyId, rangeStart);
        DailyMovements rangeMovements = loadRangeMovements(
                tenantId, companyId, rangeStart, rangeEndExclusive);
        Map<DateTankKey, BigDecimal> postedSalesByDateTank = loadPostedShiftSales(
                tenantId, companyId, resolvedBranch, resolvedFyId, effectiveFrom, effectiveTo);
        Map<DateTankKey, DipSnapshot> dipsByDateTank = loadLatestDips(
                tenantId, companyId, resolvedBranch, resolvedFyId, effectiveFrom, effectiveTo);

        Map<Long, BigDecimal> runningOpeningByTank = new HashMap<>();
        for (FuelTank tank : tanks) {
            WarehouseItemKey wiKey = new WarehouseItemKey(tank.getWarehouseId(), tank.getFuelItemId());
            runningOpeningByTank.put(tank.getId(), scale3(openingBeforeRange.getOrDefault(wiKey, ZERO_3)));
        }

        List<FuelDsrRowResponse> rows = new ArrayList<>();
        for (LocalDate date = effectiveFrom; !date.isAfter(effectiveTo); date = date.plusDays(1)) {
            String dateBs = toBsString(date);
            for (FuelTank tank : tanks) {
                WarehouseItemKey wiKey = new WarehouseItemKey(tank.getWarehouseId(), tank.getFuelItemId());
                DateWarehouseItemKey dwiKey = new DateWarehouseItemKey(date, tank.getWarehouseId(), tank.getFuelItemId());
                DateTankKey dtKey = new DateTankKey(date, tank.getId());

                BigDecimal opening = runningOpeningByTank.getOrDefault(tank.getId(), ZERO_3);
                BigDecimal receipts = scale3(rangeMovements.receiptsByDateKey().getOrDefault(dwiKey, ZERO_3));
                BigDecimal netSales = scale3(postedSalesByDateTank.getOrDefault(dtKey, ZERO_3));
                BigDecimal closing = opening.add(receipts).subtract(netSales).setScale(3, RoundingMode.HALF_UP);

                DipSnapshot dip = dipsByDateTank.get(dtKey);
                BigDecimal dipMm = dip != null ? dip.dipMm() : null;
                BigDecimal physicalDipL = dip != null ? scale3(dip.physicalLiters()) : null;
                BigDecimal waterLevelMm = dip != null ? dip.waterLevelMm() : null;

                BigDecimal varianceL = null;
                BigDecimal costRate = costRates.getOrDefault(wiKey, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                BigDecimal varianceAmountNpr = null;
                if (physicalDipL != null) {
                    varianceL = physicalDipL.subtract(closing).setScale(3, RoundingMode.HALF_UP);
                    varianceAmountNpr = varianceL.multiply(costRate).setScale(2, RoundingMode.HALF_UP);
                }

                rows.add(new FuelDsrRowResponse(
                        date,
                        dateBs,
                        tank.getId(),
                        tank.getBranchId(),
                        branchNames.get(tank.getBranchId()),
                        tank.getCode(),
                        tank.getName(),
                        tank.getFuelItemId(),
                        fuelNames.get(tank.getFuelItemId()),
                        tank.getWarehouseId(),
                        opening,
                        receipts,
                        netSales,
                        closing,
                        dipMm,
                        physicalDipL,
                        waterLevelMm,
                        varianceL,
                        costRate,
                        varianceAmountNpr
                ));

                BigDecimal actualDelta = rangeMovements.netDeltaByDateKey().getOrDefault(dwiKey, ZERO_3);
                runningOpeningByTank.put(tank.getId(), opening.add(actualDelta).setScale(3, RoundingMode.HALF_UP));
            }
        }

        return rows;
    }


    @Transactional(readOnly = true)
    public FuelCreditSlipStatementResponse getCreditSlipStatement(
            LocalDate fromDate,
            LocalDate toDate,
            Long customerId,
            String vehicleNo,
            Long fuelItemId,
            String status,
            Long fiscalYearId,
            Long branchId,
            boolean includeAllBranches
    ) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        CompanyFiscalYear fy = fiscalYearSupport.resolveReadableFiscalYear(tenantId, companyId, fiscalYearId);
        Long resolvedFyId = fy != null ? fy.getId() : null;

        LocalDate today = LocalDate.now(NEPAL_ZONE);
        LocalDate fyStart = fy != null ? fy.getStartDateAd() : null;
        LocalDate fyEnd = fy != null ? fy.getEndDateAd() : null;

        LocalDate effectiveFrom;
        LocalDate effectiveTo;
        if (fromDate == null && toDate == null && fyStart != null && fyEnd != null) {
            if (!today.isBefore(fyStart) && !today.isAfter(fyEnd)) {
                effectiveTo = today;
                LocalDate bsMonthStart = startOfBsMonth(today);
                effectiveFrom = bsMonthStart.isBefore(fyStart) ? fyStart : bsMonthStart;
            } else {
                effectiveFrom = fyStart;
                effectiveTo = fyEnd;
            }
        } else {
            effectiveTo = toDate != null ? toDate : (fyEnd != null && today.isAfter(fyEnd) ? fyEnd : today);
            effectiveFrom = fromDate != null ? fromDate : (fyStart != null ? fyStart : startOfBsMonth(effectiveTo));
            if (effectiveFrom.isAfter(effectiveTo)) {
                throw new IllegalArgumentException("fromDate cannot be after toDate");
            }
            if (fyStart != null && effectiveFrom.isBefore(fyStart)) {
                effectiveFrom = fyStart;
            }
            if (fyEnd != null && effectiveTo.isAfter(fyEnd)) {
                effectiveTo = fyEnd;
            }
            if (effectiveFrom.isAfter(effectiveTo)) {
                return new FuelCreditSlipStatementResponse(
                        List.of(), ZERO_3, scale2(BigDecimal.ZERO), scale2(BigDecimal.ZERO), scale2(BigDecimal.ZERO));
            }
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > 366) {
            throw new IllegalArgumentException("Date range cannot exceed 366 days");
        }

        Map<Long, String> branchNames = branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getBranchName, (a, b) -> a));
        Map<Long, String> fuelNames = new HashMap<>();

        StringBuilder sql = new StringBuilder("""
                SELECT cs.id AS slip_id,
                       s.shift_date,
                       s.shift_number,
                       s.branch_id,
                       cs.slip_no,
                       cs.customer_id,
                       c.name AS customer_name,
                       c.code AS customer_code,
                       cs.vehicle_no,
                       cs.driver_name,
                       cs.fuel_item_id,
                       cs.liters,
                       cs.unit_price,
                       cs.amount,
                       cs.sales_invoice_id,
                       si.invoice_number,
                       si.status AS raw_invoice_status,
                       si.paid_amount AS invoice_paid,
                       si.balance_amount AS invoice_balance
                FROM fuel_credit_slips cs
                JOIN fuel_meter_shifts s ON s.id = cs.shift_id
                LEFT JOIN customers c ON c.id = cs.customer_id
                LEFT JOIN sales_invoices si ON si.id = cs.sales_invoice_id
                WHERE cs.tenant_id = ?
                  AND cs.company_id = ?
                  AND s.shift_date >= ?
                  AND s.shift_date <= ?
                """);
        List<Object> params = new ArrayList<>(List.of(
                tenantId, companyId, Date.valueOf(effectiveFrom), Date.valueOf(effectiveTo)));

        if (resolvedFyId != null) {
            sql.append(" AND cs.fiscal_year_id = ?");
            params.add(resolvedFyId);
        }
        if (resolvedBranch != null) {
            sql.append(" AND s.branch_id = ?");
            params.add(resolvedBranch);
        }
        if (customerId != null) {
            sql.append(" AND cs.customer_id = ?");
            params.add(customerId);
        }
        if (fuelItemId != null) {
            sql.append(" AND cs.fuel_item_id = ?");
            params.add(fuelItemId);
        }
        if (vehicleNo != null && !vehicleNo.isBlank()) {
            sql.append(" AND LOWER(cs.vehicle_no) LIKE ?");
            params.add("%" + vehicleNo.trim().toLowerCase(Locale.ROOT) + "%");
        }
        sql.append(" ORDER BY s.shift_date DESC, cs.id DESC");

        String statusFilter = (status != null && !status.isBlank())
                ? status.trim().toUpperCase(Locale.ROOT)
                : "ALL";

        List<FuelCreditSlipStatementRow> rows = new ArrayList<>();
        BigDecimal totalLiters = BigDecimal.ZERO;
        BigDecimal totalAmountNpr = BigDecimal.ZERO;
        BigDecimal totalPaidNpr = BigDecimal.ZERO;
        BigDecimal totalOutstandingNpr = BigDecimal.ZERO;

        final LocalDate fallbackDate = effectiveTo;
        List<FuelCreditSlipStatementRow> fetched = jdbcTemplate.query(sql.toString(), (rs, rowNum) -> {
            Date shiftDateSql = rs.getDate("shift_date");
            LocalDate dateAd = shiftDateSql != null ? shiftDateSql.toLocalDate() : fallbackDate;
            String dateBs = toBsString(dateAd);

            BigDecimal liters = scale3(rs.getBigDecimal("liters"));
            BigDecimal rateNpr = scale2(rs.getBigDecimal("unit_price"));
            BigDecimal amountNpr = scale2(rs.getBigDecimal("amount"));

            long invoiceIdRaw = rs.getLong("sales_invoice_id");
            Long invoiceId = rs.wasNull() ? null : invoiceIdRaw;
            String invoiceNumber = rs.getString("invoice_number");
            String rawStatus = rs.getString("raw_invoice_status");
            String invoiceStatus = (rawStatus != null && !rawStatus.isBlank()) ? rawStatus : "UNPAID";

            BigDecimal paidNpr;
            BigDecimal balanceNpr;
            if (invoiceId == null) {
                paidNpr = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                balanceNpr = amountNpr;
            } else if ("CANCELLED".equalsIgnoreCase(invoiceStatus)) {
                paidNpr = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                balanceNpr = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            } else {
                paidNpr = scale2(rs.getBigDecimal("invoice_paid"));
                balanceNpr = rs.getBigDecimal("invoice_balance") != null
                        ? scale2(rs.getBigDecimal("invoice_balance"))
                        : amountNpr;
            }

            long rowBranchId = rs.getLong("branch_id");
            long rowFuelItemId = rs.getLong("fuel_item_id");
            String fuelName = fuelNames.computeIfAbsent(rowFuelItemId, id ->
                    itemService.findById(id).map(ItemService.ItemResponse::getName).orElse("Item #" + id));

            return new FuelCreditSlipStatementRow(
                    rs.getLong("slip_id"),
                    dateAd,
                    dateBs,
                    rowBranchId,
                    branchNames.get(rowBranchId),
                    rs.getString("shift_number"),
                    rs.getString("slip_no"),
                    rs.getLong("customer_id"),
                    rs.getString("customer_name"),
                    rs.getString("customer_code"),
                    rs.getString("vehicle_no"),
                    rs.getString("driver_name"),
                    rowFuelItemId,
                    fuelName,
                    liters,
                    rateNpr,
                    amountNpr,
                    invoiceId,
                    invoiceNumber,
                    invoiceStatus,
                    paidNpr,
                    balanceNpr
            );
        }, params.toArray());

        for (FuelCreditSlipStatementRow row : fetched) {
            if (!matchesSlipStatus(row.invoiceStatus(), statusFilter)) {
                continue;
            }
            rows.add(row);
            totalLiters = totalLiters.add(row.liters());
            totalAmountNpr = totalAmountNpr.add(row.amountNpr());
            totalPaidNpr = totalPaidNpr.add(row.paidAmountNpr());
            totalOutstandingNpr = totalOutstandingNpr.add(row.balanceDueNpr());
        }

        return new FuelCreditSlipStatementResponse(
                rows,
                scale3(totalLiters),
                scale2(totalAmountNpr),
                scale2(totalPaidNpr),
                scale2(totalOutstandingNpr)
        );
    }

    @Transactional(readOnly = true)
    public FuelSalesMarginResponse getFuelSalesMargin(
            LocalDate fromDate,
            LocalDate toDate,
            Long fuelItemId,
            Long tankId,
            Long fiscalYearId,
            Long branchId,
            boolean includeAllBranches
    ) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);

        // Fiscal year validated through FiscalYearScopeGuard; defaults to the active company fiscal year id.
        Long resolvedFyId = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);
        CompanyFiscalYear fy = resolvedFyId != null
                ? fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, resolvedFyId).orElse(null)
                : null;
        LocalDate fyStart = fy != null ? fy.getStartDateAd() : null;
        LocalDate fyEnd = fy != null ? fy.getEndDateAd() : null;

        LocalDate today = LocalDate.now(NEPAL_ZONE);
        LocalDate effectiveFrom;
        LocalDate effectiveTo;
        if (fromDate == null && toDate == null && fyStart != null && fyEnd != null) {
            if (!today.isBefore(fyStart) && !today.isAfter(fyEnd)) {
                effectiveTo = today;
                LocalDate bsMonthStart = startOfBsMonth(today);
                effectiveFrom = bsMonthStart.isBefore(fyStart) ? fyStart : bsMonthStart;
            } else {
                effectiveFrom = fyStart;
                effectiveTo = fyEnd;
            }
        } else {
            effectiveTo = toDate != null ? toDate : (fyEnd != null && today.isAfter(fyEnd) ? fyEnd : today);
            effectiveFrom = fromDate != null ? fromDate : startOfBsMonth(today);
            if (fyStart != null && effectiveFrom.isBefore(fyStart)) {
                effectiveFrom = fyStart;
            }
            if (fyEnd != null && effectiveTo.isAfter(fyEnd)) {
                effectiveTo = fyEnd;
            }
            if (effectiveFrom.isAfter(effectiveTo)) {
                throw new IllegalArgumentException("fromDate cannot be after toDate");
            }
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > 366) {
            throw new IllegalArgumentException("Date range cannot exceed 366 days");
        }

        if (fuelItemId != null) {
            itemService.findById(fuelItemId)
                    .orElseThrow(() -> new IllegalArgumentException("Fuel item not found: " + fuelItemId));
        }

        List<FuelTank> tanks;
        if (tankId != null) {
            FuelTank tank = tankRepository.findByIdAndTenantIdAndCompanyId(tankId, tenantId, companyId)
                    .orElseThrow(() -> new EntityNotFoundException("Fuel tank not found: " + tankId));
            branchScopeGuard.assertEntityBranchAccess(tank.getBranchId());
            if (resolvedBranch != null && !resolvedBranch.equals(tank.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Fuel tank " + tankId + " does not belong to active branch " + resolvedBranch);
            }
            tanks = List.of(tank);
        } else {
            tanks = tankRepository.findAllScoped(tenantId, companyId, resolvedBranch);
        }
        if (fuelItemId != null) {
            tanks = tanks.stream().filter(t -> t.getFuelItemId().equals(fuelItemId)).toList();
        }

        Map<Long, SalesAggregate> salesByFuel = loadPostedShiftSalesByFuel(
                tenantId, companyId, resolvedBranch, resolvedFyId, effectiveFrom, effectiveTo, tankId, fuelItemId);
        Map<Long, BigDecimal> dipVarianceLByFuel = loadPostedDipVarianceByFuel(
                tenantId, companyId, resolvedBranch, resolvedFyId, effectiveFrom, effectiveTo, tankId, fuelItemId);

        Set<Long> fuelIds = new LinkedHashSet<>();
        if (fuelItemId != null) {
            fuelIds.add(fuelItemId);
        } else {
            tanks.stream().map(FuelTank::getFuelItemId).forEach(fuelIds::add);
            fuelIds.addAll(salesByFuel.keySet());
            fuelIds.addAll(dipVarianceLByFuel.keySet());
        }

        Map<Long, String> fuelNames = new HashMap<>();
        Map<Long, BigDecimal> costRates = new HashMap<>();
        Map<Long, List<Long>> warehousesByFuel = new HashMap<>();
        for (FuelTank tank : tanks) {
            warehousesByFuel.computeIfAbsent(tank.getFuelItemId(), k -> new ArrayList<>()).add(tank.getWarehouseId());
        }
        for (Long id : fuelIds) {
            fuelNames.computeIfAbsent(id, k -> itemService.findById(k).map(ItemService.ItemResponse::getName)
                    .orElse("Item #" + k));
            costRates.computeIfAbsent(id, k -> loadFuelCostRate(tenantId, companyId, k, warehousesByFuel.get(k)));
        }

        List<FuelSalesMarginRow> rows = new ArrayList<>();
        for (Long fuelId : fuelIds) {
            SalesAggregate s = salesByFuel.getOrDefault(fuelId, SalesAggregate.EMPTY);
            BigDecimal grossL = scale3(s.grossLiters());
            BigDecimal testingL = scale3(s.testingLiters());
            BigDecimal netL = scale3(s.netLiters());
            BigDecimal revenue = scale2(s.revenueNpr());

            BigDecimal avgSellingRate = netL.signum() != 0
                    ? revenue.divide(netL, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal costRate = costRates.getOrDefault(fuelId, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            BigDecimal cogs = netL.multiply(costRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal grossMargin = revenue.subtract(cogs).setScale(2, RoundingMode.HALF_UP);
            BigDecimal marginPercent = revenue.signum() != 0
                    ? grossMargin.multiply(HUNDRED).divide(revenue, 4, RoundingMode.HALF_UP).setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            BigDecimal dipVarL = dipVarianceLByFuel.containsKey(fuelId)
                    ? scale3(dipVarianceLByFuel.get(fuelId))
                    : null;
            BigDecimal dipVarNpr = dipVarL != null
                    ? dipVarL.multiply(costRate).setScale(2, RoundingMode.HALF_UP)
                    : null;
            BigDecimal netAdjusted = grossMargin.add(dipVarNpr != null ? dipVarNpr : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                    .setScale(2, RoundingMode.HALF_UP);

            rows.add(new FuelSalesMarginRow(
                    fuelId,
                    fuelNames.getOrDefault(fuelId, "Item #" + fuelId),
                    grossL,
                    testingL,
                    netL,
                    avgSellingRate,
                    revenue,
                    costRate,
                    cogs,
                    grossMargin,
                    marginPercent,
                    dipVarL,
                    dipVarNpr,
                    netAdjusted
            ));
        }
        rows.sort(Comparator.comparing((FuelSalesMarginRow r) -> String.valueOf(r.fuelName()).toLowerCase(Locale.ROOT))
                .thenComparing(FuelSalesMarginRow::fuelItemId));

        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalTesting = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;
        BigDecimal totalRevenue = BigDecimal.ZERO;
        BigDecimal totalCogs = BigDecimal.ZERO;
        BigDecimal totalGrossMargin = BigDecimal.ZERO;
        BigDecimal totalDipVarL = BigDecimal.ZERO;
        BigDecimal totalDipVarNpr = BigDecimal.ZERO;
        BigDecimal totalNetAdjusted = BigDecimal.ZERO;
        boolean anyDip = false;
        for (FuelSalesMarginRow row : rows) {
            totalGross = totalGross.add(row.grossDispensedL());
            totalTesting = totalTesting.add(row.testingL());
            totalNet = totalNet.add(row.netSalesL());
            totalRevenue = totalRevenue.add(row.salesRevenueNpr());
            totalCogs = totalCogs.add(row.totalCogsNpr());
            totalGrossMargin = totalGrossMargin.add(row.grossMarginNpr());
            totalNetAdjusted = totalNetAdjusted.add(row.netAdjustedMarginNpr());
            if (row.dipVarianceL() != null) {
                anyDip = true;
                totalDipVarL = totalDipVarL.add(row.dipVarianceL());
                totalDipVarNpr = totalDipVarNpr.add(row.dipVarianceNpr());
            }
        }
        BigDecimal overallMarginPercent = totalRevenue.signum() != 0
                ? totalGrossMargin.multiply(HUNDRED).divide(totalRevenue, 4, RoundingMode.HALF_UP).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        FuelSalesMarginTotals totals = new FuelSalesMarginTotals(
                scale3(totalGross),
                scale3(totalTesting),
                scale3(totalNet),
                scale2(totalRevenue),
                scale2(totalCogs),
                scale2(totalGrossMargin),
                overallMarginPercent,
                anyDip ? scale3(totalDipVarL) : null,
                anyDip ? scale2(totalDipVarNpr) : null,
                scale2(totalNetAdjusted)
        );
        return new FuelSalesMarginResponse(rows, totals);
    }

    @Transactional(readOnly = true)
    public AttendantCashVarianceReportResponse getAttendantCashVarianceReport(
            LocalDate fromDate,
            LocalDate toDate,
            Long attendantId,
            Long fiscalYearId,
            Long branchId,
            boolean includeAllBranches
    ) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);

        // Fiscal year validated through FiscalYearScopeGuard; defaults to the active company fiscal year id.
        Long resolvedFyId = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);

        LocalDate today = LocalDate.now(NEPAL_ZONE);

        LocalDate effectiveTo = toDate != null ? toDate : today;
        LocalDate effectiveFrom = fromDate != null ? fromDate : startOfBsMonth(today);
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new IllegalArgumentException("fromDate cannot be after toDate");
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > 366) {
            throw new IllegalArgumentException("Date range cannot exceed 366 days");
        }

        List<FuelMeterShift> shifts = shiftRepository.findPostedShiftsForVarianceReport(
                tenantId, companyId, resolvedBranch, resolvedFyId, effectiveFrom, effectiveTo, attendantId);

        List<AttendantCashVarianceRowDto> shiftRows = new ArrayList<>();
        BigDecimal periodExpected = ZERO_2;
        BigDecimal periodActual = ZERO_2;
        BigDecimal periodShort = ZERO_2;
        BigDecimal periodOver = ZERO_2;
        int totalShifts = 0;

        Map<Long, AttendantSummaryAccumulator> byAttendant = new LinkedHashMap<>();

        for (FuelMeterShift s : shifts) {
            totalShifts++;

            BigDecimal totalSales = scale2(s.getTotalSalesAmount());
            BigDecimal cashCollected = scale2(s.getTotalCashCollected());
            BigDecimal digitalCollected = scale2(s.getTotalDigitalCollected());
            BigDecimal creditAmount = scale2(s.getTotalCreditAmount());

            // expectedCash = cash-only portion of sales expected (sales minus digital/credit)
            // actualCashCollected = cash collected on the shift
            // cashVariance = actualCashCollected - expectedCash  (== cashShortOver, consistent with closeShift)
            BigDecimal expectedCash = totalSales.subtract(digitalCollected).subtract(creditAmount).setScale(2, RoundingMode.HALF_UP);
            BigDecimal actualCashCollected = cashCollected;
            BigDecimal cashVariance = actualCashCollected.subtract(expectedCash);

            AttendantCashVarianceStatus status;
            if (cashVariance.signum() < 0) {
                status = AttendantCashVarianceStatus.SHORT;
            } else if (cashVariance.signum() > 0) {
                status = AttendantCashVarianceStatus.OVER;
            } else {
                status = AttendantCashVarianceStatus.BALANCED;
            }

            String shiftLabel = s.getShiftName() != null
                    ? s.getShiftName().name().charAt(0) + s.getShiftName().name().substring(1).toLowerCase(Locale.ROOT)
                    : "Shift";

            String dateBs = toBsString(s.getShiftDate());

            AttendantCashVarianceRowDto row = new AttendantCashVarianceRowDto(
                    s.getId(),
                    s.getShiftNumber(),
                    s.getShiftDate(),
                    dateBs,
                    shiftLabel,
                    s.getCashierUserId(),
                    s.getAttendantName(),
                    expectedCash,
                    actualCashCollected,
                    digitalCollected,
                    creditAmount,
                    cashVariance,
                    status,
                    "POSTED",
                    s.getNotes()
            );
            shiftRows.add(row);

            periodExpected = periodExpected.add(expectedCash);
            periodActual = periodActual.add(actualCashCollected);
            if (cashVariance.signum() < 0) {
                periodShort = periodShort.add(cashVariance.negate());
            } else if (cashVariance.signum() > 0) {
                periodOver = periodOver.add(cashVariance);
            }

            Long key = s.getCashierUserId() != null ? s.getCashierUserId() : -1L;
            AttendantSummaryAccumulator acc = byAttendant.computeIfAbsent(key, k ->
                    new AttendantSummaryAccumulator(s.getCashierUserId(), s.getAttendantName()));
            acc.shiftCount++;
            switch (status) {
                case SHORT -> acc.shortCount++;
                case OVER -> acc.overCount++;
                default -> acc.balancedCount++;
            }
            acc.totalExpected = acc.totalExpected.add(expectedCash);
            acc.totalActual = acc.totalActual.add(actualCashCollected);
            if (cashVariance.signum() < 0) {
                acc.totalShort = acc.totalShort.add(cashVariance.negate());
            } else if (cashVariance.signum() > 0) {
                acc.totalOver = acc.totalOver.add(cashVariance);
            }
            acc.netVariance = acc.netVariance.add(cashVariance);
        }

        List<AttendantCashVarianceSummaryDto> summaries = byAttendant.values().stream()
                .map(acc -> new AttendantCashVarianceSummaryDto(
                        acc.attendantId,
                        acc.attendantName,
                        acc.shiftCount,
                        acc.shortCount,
                        acc.overCount,
                        acc.balancedCount,
                        acc.totalExpected.setScale(2, RoundingMode.HALF_UP),
                        acc.totalActual.setScale(2, RoundingMode.HALF_UP),
                        acc.totalShort.setScale(2, RoundingMode.HALF_UP),
                        acc.totalOver.setScale(2, RoundingMode.HALF_UP),
                        acc.netVariance.setScale(2, RoundingMode.HALF_UP)
                ))
                .sorted(Comparator.comparing((AttendantCashVarianceSummaryDto s) -> s.attendantName() == null ? "" : s.attendantName())
                        .thenComparing(AttendantCashVarianceSummaryDto::attendantId))
                .toList();

        AttendantCashVariancePeriodTotals totals = new AttendantCashVariancePeriodTotals(
                totalShifts,
                periodExpected.setScale(2, RoundingMode.HALF_UP),
                periodActual.setScale(2, RoundingMode.HALF_UP),
                periodShort.setScale(2, RoundingMode.HALF_UP),
                periodOver.setScale(2, RoundingMode.HALF_UP),
                periodActual.subtract(periodExpected).setScale(2, RoundingMode.HALF_UP)
        );

        return new AttendantCashVarianceReportResponse(shiftRows, summaries, totals);
    }

    private Map<Long, SalesAggregate> loadPostedShiftSalesByFuel(
            Long tenantId,
            Long companyId,
            Long resolvedBranch,
            Long resolvedFyId,
            LocalDate fromDate,
            LocalDate toDate,
            Long tankId,
            Long fuelItemId
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT COALESCE(n.fuel_item_id, t.fuel_item_id) AS fuel_item_id,
                       COALESCE(SUM(r.gross_liters), 0) AS gross_l,
                       COALESCE(SUM(r.testing_liters), 0) AS testing_l,
                       COALESCE(SUM(r.net_billable_liters), 0) AS net_l,
                       COALESCE(SUM(r.sales_amount), 0) AS revenue
                FROM fuel_nozzle_shift_readings r
                JOIN fuel_meter_shifts s ON s.id = r.shift_id
                JOIN fuel_nozzles n ON n.id = r.nozzle_id
                LEFT JOIN fuel_tanks t ON t.id = n.tank_id
                   AND t.tenant_id = r.tenant_id AND t.company_id = r.company_id
                WHERE r.tenant_id = ?
                  AND r.company_id = ?
                  AND s.status = 'POSTED'
                  AND s.shift_date >= ?
                  AND s.shift_date <= ?
                """);
        List<Object> params = new ArrayList<>(List.of(
                tenantId, companyId, Date.valueOf(fromDate), Date.valueOf(toDate)));
        if (resolvedFyId != null) {
            sql.append(" AND s.fiscal_year_id = ?");
            params.add(resolvedFyId);
        }
        if (resolvedBranch != null) {
            sql.append(" AND s.branch_id = ?");
            params.add(resolvedBranch);
        }
        if (tankId != null) {
            sql.append(" AND n.tank_id = ?");
            params.add(tankId);
        }
        if (fuelItemId != null) {
            sql.append(" AND COALESCE(n.fuel_item_id, t.fuel_item_id) = ?");
            params.add(fuelItemId);
        }
        sql.append(" GROUP BY COALESCE(n.fuel_item_id, t.fuel_item_id)");

        Map<Long, SalesAggregate> map = new HashMap<>();
        jdbcTemplate.query(sql.toString(), rs -> {
            long fuelId = rs.getLong("fuel_item_id");
            BigDecimal gross = rs.getBigDecimal("gross_l");
            BigDecimal testing = rs.getBigDecimal("testing_l");
            BigDecimal net = rs.getBigDecimal("net_l");
            BigDecimal revenue = rs.getBigDecimal("revenue");
            map.put(fuelId, new SalesAggregate(
                    gross != null ? gross : ZERO_3,
                    testing != null ? testing : ZERO_3,
                    net != null ? net : ZERO_3,
                    revenue != null ? revenue : BigDecimal.ZERO));
        }, params.toArray());
        return map;
    }

    private Map<Long, BigDecimal> loadPostedDipVarianceByFuel(
            Long tenantId,
            Long companyId,
            Long resolvedBranch,
            Long resolvedFyId,
            LocalDate fromDate,
            LocalDate toDate,
            Long tankId,
            Long fuelItemId
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT tt.fuel_item_id AS fuel_item_id, COALESCE(SUM(x.variance_liters), 0) AS var_l
                FROM (
                    SELECT d.id, d.tank_id, d.variance_liters,
                           ROW_NUMBER() OVER (PARTITION BY d.tank_id, d.dip_date ORDER BY d.id DESC) AS rn
                    FROM fuel_tank_dips d
                    WHERE d.tenant_id = ?
                      AND d.company_id = ?
                      AND d.status = 'POSTED'
                      AND d.dip_date >= ?
                      AND d.dip_date <= ?
                """);
        List<Object> params = new ArrayList<>(List.of(
                tenantId, companyId, Date.valueOf(fromDate), Date.valueOf(toDate)));
        if (resolvedFyId != null) {
            sql.append(" AND d.fiscal_year_id = ?");
            params.add(resolvedFyId);
        }
        if (resolvedBranch != null) {
            sql.append(" AND d.branch_id = ?");
            params.add(resolvedBranch);
        }
        if (tankId != null) {
            sql.append(" AND d.tank_id = ?");
            params.add(tankId);
        }
        sql.append("""
                ) x
                JOIN fuel_tanks tt ON tt.id = x.tank_id
                   AND tt.tenant_id = ? AND tt.company_id = ?
                WHERE x.rn = 1
                """);
        params.add(tenantId);
        params.add(companyId);
        if (fuelItemId != null) {
            sql.append(" AND tt.fuel_item_id = ?");
            params.add(fuelItemId);
        }
        sql.append(" GROUP BY tt.fuel_item_id");

        Map<Long, BigDecimal> map = new HashMap<>();
        jdbcTemplate.query(sql.toString(), rs -> {
            long fuelId = rs.getLong("fuel_item_id");
            BigDecimal varL = rs.getBigDecimal("var_l");
            map.put(fuelId, varL != null ? varL : ZERO_3);
        }, params.toArray());
        return map;
    }

    private BigDecimal loadFuelCostRate(Long tenantId, Long companyId, Long itemId, List<Long> warehouses) {
        StringBuilder sql = new StringBuilder("""
                SELECT sb.warehouse_id, sb.unit_cost, sb.on_hand_qty
                FROM stock_balances sb
                WHERE sb.id IN (
                      SELECT MAX(sb2.id) FROM stock_balances sb2
                      WHERE sb2.tenant_id = ? AND sb2.company_id = ? AND sb2.item_id = ?
                      GROUP BY sb2.warehouse_id
                )
                  AND sb.tenant_id = ? AND sb.company_id = ? AND sb.item_id = ?
                """);
        List<Object> params = new ArrayList<>(List.of(tenantId, companyId, itemId, tenantId, companyId, itemId));
        if (warehouses != null && !warehouses.isEmpty()) {
            sql.append(" AND sb.warehouse_id IN (");
            sql.append(warehouses.stream().map(w -> "?").collect(Collectors.joining(",")));
            sql.append(")");
            params.addAll(warehouses);
        }
        List<BigDecimal[]> rows = new ArrayList<>();
        jdbcTemplate.query(sql.toString(), rs -> {
            rows.add(new BigDecimal[]{rs.getBigDecimal("unit_cost"), rs.getBigDecimal("on_hand_qty")});
        }, params.toArray());

        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal weighted = BigDecimal.ZERO;
        BigDecimal anyCost = BigDecimal.ZERO;
        boolean hasCost = false;
        for (BigDecimal[] row : rows) {
            BigDecimal cost = row[0];
            BigDecimal qty = row[1] != null ? row[1] : BigDecimal.ZERO;
            if (cost != null && cost.signum() > 0) {
                hasCost = true;
                anyCost = cost;
            }
            if (qty.signum() > 0 && cost != null && cost.signum() > 0) {
                totalQty = totalQty.add(qty);
                weighted = weighted.add(cost.multiply(qty));
            }
        }
        if (totalQty.signum() > 0) {
            return weighted.divide(totalQty, 2, RoundingMode.HALF_UP);
        }
        if (hasCost) {
            // on-hand is empty: average of the balance rows that still carry a unit cost
            BigDecimal sum = BigDecimal.ZERO;
            int count = 0;
            for (BigDecimal[] row : rows) {
                BigDecimal cost = row[0];
                if (cost != null && cost.signum() > 0) {
                    sum = sum.add(cost);
                    count++;
                }
            }
            if (count > 0) {
                return sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
            }
            return anyCost.setScale(2, RoundingMode.HALF_UP);
        }

        // Fallback: latest purchase cost booked against the fuel item's warehouses
        StringBuilder purchaseSql = new StringBuilder("""
                SELECT sm.unit_cost
                FROM stock_movements sm
                WHERE sm.tenant_id = ? AND sm.company_id = ? AND sm.item_id = ?
                  AND sm.movement_type = 'IN' AND sm.unit_cost IS NOT NULL AND sm.unit_cost > 0
                """);
        List<Object> purchaseParams = new ArrayList<>(List.of(tenantId, companyId, itemId));
        if (warehouses != null && !warehouses.isEmpty()) {
            purchaseSql.append(" AND sm.warehouse_id IN (");
            purchaseSql.append(warehouses.stream().map(w -> "?").collect(Collectors.joining(",")));
            purchaseSql.append(")");
            purchaseParams.addAll(warehouses);
        }
        purchaseSql.append(" ORDER BY sm.movement_date DESC, sm.id DESC LIMIT 1");
        BigDecimal purchaseRate = jdbcTemplate.query(
                purchaseSql.toString(),
                (ResultSetExtractor<BigDecimal>) rs -> rs.next() ? rs.getBigDecimal("unit_cost") : null,
                purchaseParams.toArray());
        if (purchaseRate != null && purchaseRate.signum() > 0) {
            return purchaseRate.setScale(2, RoundingMode.HALF_UP);
        }

        // Fallback: item master purchase price (last purchase price / standard cost analogue)
        BigDecimal itemRate = jdbcTemplate.queryForObject(
                "SELECT i.purchase_price FROM items i WHERE i.id = ?",
                BigDecimal.class, itemId);
        if (itemRate != null && itemRate.signum() > 0) {
            return itemRate.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean matchesSlipStatus(String invoiceStatus, String statusFilter) {
        if ("ALL".equals(statusFilter)) {
            return true;
        }
        String norm = invoiceStatus != null ? invoiceStatus.toUpperCase(Locale.ROOT) : "UNPAID";
        return switch (statusFilter) {
            case "PAID" -> "PAID".equals(norm);
            case "PARTIAL", "PARTIALLY_PAID" -> "PARTIALLY_PAID".equals(norm);
            case "UNPAID" -> "UNPAID".equals(norm) || "ISSUED".equals(norm) || "DRAFT".equals(norm);
            default -> statusFilter.equals(norm);
        };
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value != null ? value.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static LocalDate startOfBsMonth(LocalDate adDate) {
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(adDate);
            return NepaliDate.of(bs.year(), bs.month(), 1).toAdDate();
        } catch (NepaliDateException ex) {
            return adDate.withDayOfMonth(1);
        }
    }

    private Map<WarehouseItemKey, BigDecimal> loadOpeningStockBefore(
            Long tenantId,
            Long companyId,
            Instant rangeStart
    ) {
        String sql = """
                SELECT warehouse_id, item_id,
                       COALESCE(SUM(CASE
                           WHEN movement_type = 'IN' THEN quantity
                           WHEN movement_type = 'OUT' THEN -quantity
                           WHEN movement_type = 'ADJUST' THEN quantity
                           ELSE 0
                       END), 0) AS net_qty
                FROM stock_movements
                WHERE tenant_id = ?
                  AND company_id = ?
                  AND movement_date < ?
                GROUP BY warehouse_id, item_id
                """;
        Map<WarehouseItemKey, BigDecimal> map = new HashMap<>();
        jdbcTemplate.query(sql, rs -> {
            long warehouseId = rs.getLong("warehouse_id");
            long itemId = rs.getLong("item_id");
            BigDecimal netQty = rs.getBigDecimal("net_qty");
            map.put(new WarehouseItemKey(warehouseId, itemId), netQty != null ? netQty : ZERO_3);
        }, tenantId, companyId, Timestamp.from(rangeStart));
        return map;
    }

    private DailyMovements loadRangeMovements(
            Long tenantId,
            Long companyId,
            Instant rangeStart,
            Instant rangeEndExclusive
    ) {
        String sql = """
                SELECT warehouse_id, item_id, movement_type, quantity, movement_date
                FROM stock_movements
                WHERE tenant_id = ?
                  AND company_id = ?
                  AND movement_date >= ?
                  AND movement_date < ?
                """;
        Map<DateWarehouseItemKey, BigDecimal> receipts = new HashMap<>();
        Map<DateWarehouseItemKey, BigDecimal> netDelta = new HashMap<>();

        jdbcTemplate.query(sql, rs -> {
            long warehouseId = rs.getLong("warehouse_id");
            long itemId = rs.getLong("item_id");
            String type = rs.getString("movement_type");
            BigDecimal qty = rs.getBigDecimal("quantity");
            Timestamp ts = rs.getTimestamp("movement_date");
            if (qty == null || ts == null || type == null) {
                return;
            }
            LocalDate date = ts.toInstant().atZone(NEPAL_ZONE).toLocalDate();
            DateWarehouseItemKey key = new DateWarehouseItemKey(date, warehouseId, itemId);

            BigDecimal delta = switch (type) {
                case "IN" -> qty;
                case "OUT" -> qty.negate();
                case "ADJUST" -> qty;
                default -> BigDecimal.ZERO;
            };
            if (delta.signum() != 0) {
                netDelta.merge(key, delta, BigDecimal::add);
            }

            if ("IN".equals(type) || ("ADJUST".equals(type) && qty.signum() > 0)) {
                receipts.merge(key, qty, BigDecimal::add);
            }
        }, tenantId, companyId, Timestamp.from(rangeStart), Timestamp.from(rangeEndExclusive));

        return new DailyMovements(receipts, netDelta);
    }

    private Map<DateTankKey, BigDecimal> loadPostedShiftSales(
            Long tenantId,
            Long companyId,
            Long resolvedBranch,
            Long resolvedFyId,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT s.shift_date, n.tank_id, COALESCE(SUM(r.net_billable_liters), 0) AS net_sales_l
                FROM fuel_nozzle_shift_readings r
                JOIN fuel_meter_shifts s ON s.id = r.shift_id
                JOIN fuel_nozzles n ON n.id = r.nozzle_id
                WHERE s.tenant_id = ?
                  AND s.company_id = ?
                  AND s.status = 'POSTED'
                  AND s.shift_date >= ?
                  AND s.shift_date <= ?
                """);
        List<Object> params = new ArrayList<>(List.of(tenantId, companyId, Date.valueOf(fromDate), Date.valueOf(toDate)));
        if (resolvedFyId != null) {
            sql.append(" AND s.fiscal_year_id = ?");
            params.add(resolvedFyId);
        }
        if (resolvedBranch != null) {
            sql.append(" AND s.branch_id = ?");
            params.add(resolvedBranch);
        }
        sql.append(" GROUP BY s.shift_date, n.tank_id");

        Map<DateTankKey, BigDecimal> map = new HashMap<>();
        jdbcTemplate.query(sql.toString(), rs -> {
            Date shiftDateSql = rs.getDate("shift_date");
            long tId = rs.getLong("tank_id");
            BigDecimal netSales = rs.getBigDecimal("net_sales_l");
            if (shiftDateSql != null) {
                map.put(new DateTankKey(shiftDateSql.toLocalDate(), tId), netSales != null ? netSales : ZERO_3);
            }
        }, params.toArray());
        return map;
    }

    private Map<DateTankKey, DipSnapshot> loadLatestDips(
            Long tenantId,
            Long companyId,
            Long resolvedBranch,
            Long resolvedFyId,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT tank_id, dip_date, dip_mm, physical_liters, water_level_mm
                FROM fuel_tank_dips
                WHERE tenant_id = ?
                  AND company_id = ?
                  AND dip_date >= ?
                  AND dip_date <= ?
                """);
        List<Object> params = new ArrayList<>(List.of(tenantId, companyId, Date.valueOf(fromDate), Date.valueOf(toDate)));
        if (resolvedFyId != null) {
            sql.append(" AND fiscal_year_id = ?");
            params.add(resolvedFyId);
        }
        if (resolvedBranch != null) {
            sql.append(" AND branch_id = ?");
            params.add(resolvedBranch);
        }
        sql.append(" ORDER BY dip_date ASC, id DESC");

        Map<DateTankKey, DipSnapshot> map = new LinkedHashMap<>();
        jdbcTemplate.query(sql.toString(), rs -> {
            Date dipDateSql = rs.getDate("dip_date");
            long tId = rs.getLong("tank_id");
            if (dipDateSql == null) {
                return;
            }
            DateTankKey key = new DateTankKey(dipDateSql.toLocalDate(), tId);
            map.putIfAbsent(key, new DipSnapshot(
                    rs.getBigDecimal("dip_mm"),
                    rs.getBigDecimal("physical_liters"),
                    rs.getBigDecimal("water_level_mm")
            ));
        }, params.toArray());
        return map;
    }

    private BigDecimal loadCostRate(Long tenantId, Long companyId, Long warehouseId, Long itemId) {
        String sql = """
                SELECT COALESCE(
                    (SELECT sb.unit_cost
                     FROM stock_balances sb
                     WHERE sb.tenant_id = ?
                       AND sb.company_id = ?
                       AND sb.warehouse_id = ?
                       AND sb.item_id = ?
                     ORDER BY sb.id DESC
                     LIMIT 1),
                    (SELECT i.purchase_price
                     FROM items i
                     WHERE i.id = ?),
                    0
                ) AS cost_rate
                """;
        BigDecimal rate = jdbcTemplate.queryForObject(
                sql,
                BigDecimal.class,
                tenantId,
                companyId,
                warehouseId,
                itemId,
                itemId
        );
        return rate != null ? rate.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale3(BigDecimal value) {
        return value != null ? value.setScale(3, RoundingMode.HALF_UP) : ZERO_3;
    }

    private static String toBsString(LocalDate adDate) {
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(adDate);
            return String.format("%04d-%02d-%02d", bs.year(), bs.month(), bs.day());
        } catch (NepaliDateException ex) {
            return adDate.toString();
        }
    }

    private record WarehouseItemKey(Long warehouseId, Long itemId) {}
    private record DateWarehouseItemKey(LocalDate date, Long warehouseId, Long itemId) {}
    private record DateTankKey(LocalDate date, Long tankId) {}
    private record DipSnapshot(BigDecimal dipMm, BigDecimal physicalLiters, BigDecimal waterLevelMm) {}
    private record DailyMovements(
            Map<DateWarehouseItemKey, BigDecimal> receiptsByDateKey,
            Map<DateWarehouseItemKey, BigDecimal> netDeltaByDateKey
    ) {}
    private record SalesAggregate(BigDecimal grossLiters, BigDecimal testingLiters, BigDecimal netLiters, BigDecimal revenueNpr) {
        static final SalesAggregate EMPTY = new SalesAggregate(ZERO_3, ZERO_3, ZERO_3, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
    }

    private static class AttendantSummaryAccumulator {
            Long attendantId;
            String attendantName;
            int shiftCount;
            int shortCount;
            int overCount;
            int balancedCount;
            BigDecimal totalExpected = ZERO_2;
            BigDecimal totalActual = ZERO_2;
            BigDecimal totalShort = ZERO_2;
            BigDecimal totalOver = ZERO_2;
            BigDecimal netVariance = ZERO_2;

            AttendantSummaryAccumulator(Long attendantId, String attendantName) {
                this.attendantId = attendantId;
                this.attendantName = attendantName;
            }
        }
    }
