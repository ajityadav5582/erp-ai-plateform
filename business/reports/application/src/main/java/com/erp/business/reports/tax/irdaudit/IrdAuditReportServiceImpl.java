package com.erp.business.reports.tax.irdaudit;

import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Response;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Row;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.BalanceConfirmationResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartiesResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartyRow;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.PartyOptionDto;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.WalkInPosSummary;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IrdAuditReportServiceImpl implements IrdAuditReportService {

    private static final int SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
    private static final BigDecimal DEFAULT_THRESHOLD = new BigDecimal("100000.00");
    private static final ZoneId KTM_ZONE = ZoneId.of("Asia/Kathmandu");

    private final JdbcTemplate jdbc;

    @Override
    public OneLakhPartiesResponse getOneLakhParties(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            BigDecimal threshold,
            String partyTypeFilter,
            Long branchId
    ) {
        BigDecimal effectiveThreshold = (threshold != null && threshold.signum() >= 0)
                ? scale2(threshold)
                : DEFAULT_THRESHOLD;
        String effectiveType = normalizePartyFilter(partyTypeFilter);

        AuditDataset dataset = buildAuditDataset(tenantId, companyId, fiscalYearId, branchId);
        List<OneLakhPartyRow> filtered = new ArrayList<>();

        BigDecimal totalNetSales = ZERO;
        BigDecimal totalGrossSales = ZERO;
        BigDecimal totalNetPurchases = ZERO;
        BigDecimal totalGrossPurchases = ZERO;
        BigDecimal totalNetActivity = ZERO;
        int missingPanCount = 0;

        for (PartyAccumulator acc : dataset.parties()) {
            if ("CUSTOMER".equals(effectiveType) && acc.customerId == null) {
                continue;
            }
            if ("SUPPLIER".equals(effectiveType) && acc.supplierId == null) {
                continue;
            }

            BigDecimal netSales = acc.netTaxableSales();
            BigDecimal salesVat = acc.netSalesVat();
            BigDecimal grossSales = acc.netGrossSales();
            BigDecimal netPurch = acc.netTaxablePurchases();
            BigDecimal purchVat = acc.netPurchaseVat();
            BigDecimal grossPurch = acc.netGrossPurchases();
            BigDecimal activity = netSales.add(netPurch);
            BigDecimal grossActivity = grossSales.add(grossPurch);

            boolean meetsThreshold = switch (effectiveType) {
                case "CUSTOMER" -> netSales.compareTo(effectiveThreshold) >= 0;
                case "SUPPLIER" -> netPurch.compareTo(effectiveThreshold) >= 0;
                default -> netSales.compareTo(effectiveThreshold) >= 0
                        || netPurch.compareTo(effectiveThreshold) >= 0
                        || activity.compareTo(effectiveThreshold) >= 0;
            };
            if (!meetsThreshold) {
                continue;
            }

            if (acc.missingPan()) {
                missingPanCount++;
            }
            totalNetSales = totalNetSales.add(netSales);
            totalGrossSales = totalGrossSales.add(grossSales);
            totalNetPurchases = totalNetPurchases.add(netPurch);
            totalGrossPurchases = totalGrossPurchases.add(grossPurch);
            totalNetActivity = totalNetActivity.add(activity);

            filtered.add(new OneLakhPartyRow(
                    acc.partyKey,
                    acc.resolvedPartyType(),
                    acc.customerId,
                    acc.supplierId,
                    acc.bestName(),
                    acc.bestCode(),
                    acc.panNumber.isEmpty() ? "" : acc.panNumber,
                    acc.missingPan(),
                    acc.address,
                    acc.phone,
                    acc.email,
                    netSales,
                    salesVat,
                    grossSales,
                    scale2(acc.cashSales),
                    scale2(acc.creditSales),
                    scale2(acc.salesReturnNet),
                    netPurch,
                    purchVat,
                    grossPurch,
                    scale2(acc.cashPurchases),
                    scale2(acc.creditPurchases),
                    scale2(acc.purchaseReturnNet),
                    activity,
                    grossActivity
            ));
        }

        filtered.sort(Comparator.comparing(OneLakhPartyRow::totalNetActivity).reversed()
                .thenComparing(OneLakhPartyRow::partyName, String.CASE_INSENSITIVE_ORDER));

        return new OneLakhPartiesResponse(
                dataset.company().companyName,
                dataset.company().legalName,
                dataset.company().panNumber,
                dataset.company().address,
                dataset.fy().id,
                dataset.fy().code,
                dataset.fy().startAd,
                dataset.fy().endAd,
                dataset.fy().startBs,
                dataset.fy().endBs,
                effectiveThreshold,
                effectiveType,
                missingPanCount,
                filtered,
                totalNetSales,
                totalGrossSales,
                totalNetPurchases,
                totalGrossPurchases,
                totalNetActivity,
                filtered.size()
        );
    }

    @Override
    public Annexure13Response getAnnexure13(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long branchId
    ) {
        AuditDataset dataset = buildAuditDataset(tenantId, companyId, fiscalYearId, branchId);

        List<Annexure13Row> rows = new ArrayList<>();
        BigDecimal totalOpeningSigned = ZERO;
        BigDecimal totalNetSales = ZERO;
        BigDecimal totalSalesVat = ZERO;
        BigDecimal totalGrossSales = ZERO;
        BigDecimal totalNetPurchases = ZERO;
        BigDecimal totalPurchaseVat = ZERO;
        BigDecimal totalGrossPurchases = ZERO;
        BigDecimal totalClosingSigned = ZERO;
        int missingPanCount = 0;

        List<PartyAccumulator> activeRows = dataset.parties().stream()
                .filter(PartyAccumulator::hasAnyAnnexureActivity)
                .sorted(Comparator.comparing(PartyAccumulator::bestName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        int sn = 1;
        for (PartyAccumulator acc : activeRows) {
            if (acc.missingPan()) {
                missingPanCount++;
            }

            BigDecimal openingSigned = acc.openingSignedLedger(); // + = DR receivable, - = CR payable
            BigDecimal closingSigned = acc.closingSignedLedger();

            BigDecimal netSales = acc.netTaxableSales();
            BigDecimal salesVat = acc.netSalesVat();
            BigDecimal grossSales = acc.netGrossSales();
            BigDecimal netPurch = acc.netTaxablePurchases();
            BigDecimal purchVat = acc.netPurchaseVat();
            BigDecimal grossPurch = acc.netGrossPurchases();

            totalOpeningSigned = totalOpeningSigned.add(openingSigned);
            totalNetSales = totalNetSales.add(netSales);
            totalSalesVat = totalSalesVat.add(salesVat);
            totalGrossSales = totalGrossSales.add(grossSales);
            totalNetPurchases = totalNetPurchases.add(netPurch);
            totalPurchaseVat = totalPurchaseVat.add(purchVat);
            totalGrossPurchases = totalGrossPurchases.add(grossPurch);
            totalClosingSigned = totalClosingSigned.add(closingSigned);

            rows.add(new Annexure13Row(
                    sn++,
                    acc.partyKey,
                    acc.resolvedPartyType(),
                    acc.customerId,
                    acc.supplierId,
                    acc.bestName(),
                    acc.panNumber.isEmpty() ? "" : acc.panNumber,
                    acc.missingPan(),
                    openingSigned.abs(),
                    sideForSigned(openingSigned),
                    netSales,
                    salesVat,
                    grossSales,
                    scale2(acc.cashSales),
                    scale2(acc.creditSales),
                    netPurch,
                    purchVat,
                    grossPurch,
                    scale2(acc.cashPurchases),
                    scale2(acc.creditPurchases),
                    closingSigned.abs(),
                    sideForSigned(closingSigned)
            ));
        }

        return new Annexure13Response(
                dataset.company().companyName,
                dataset.company().legalName,
                dataset.company().panNumber,
                dataset.company().address,
                dataset.fy().id,
                dataset.fy().code,
                dataset.fy().startAd,
                dataset.fy().endAd,
                dataset.fy().startBs,
                dataset.fy().endBs,
                missingPanCount,
                rows,
                dataset.walkInPosSummary(),
                totalOpeningSigned,
                totalNetSales,
                totalSalesVat,
                totalGrossSales,
                totalNetPurchases,
                totalPurchaseVat,
                totalGrossPurchases,
                totalClosingSigned,
                rows.size()
        );
    }

    @Override
    public BalanceConfirmationResponse getBalanceConfirmation(
            Long tenantId,
            Long companyId,
            String partyType,
            Long partyId,
            Long fiscalYearId,
            Long branchId
    ) {
        if (partyId == null || partyId <= 0) {
            throw new ValidationException("partyId is required for Balance Confirmation");
        }
        String normalizedType = normalizeSinglePartyType(partyType);
        AuditDataset dataset = buildAuditDataset(tenantId, companyId, fiscalYearId, branchId);

        PartyMeta partyMeta = loadSinglePartyMeta(tenantId, companyId, normalizedType, partyId);
        LedgerStats ledgerStats = "CUSTOMER".equals(normalizedType)
                ? dataset.customerLedger().getOrDefault(partyId, new LedgerStats())
                : dataset.supplierLedger().getOrDefault(partyId, new LedgerStats());
        SubledgerActivity subStats = "CUSTOMER".equals(normalizedType)
                ? dataset.customerActivity().getOrDefault(partyId, new SubledgerActivity())
                : dataset.supplierActivity().getOrDefault(partyId, new SubledgerActivity());

        return buildConfirmationResponse(dataset, partyMeta, ledgerStats, subStats);
    }

    @Override
    public List<BalanceConfirmationResponse> getBulkBalanceConfirmations(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            String partyTypeFilter,
            Long branchId
    ) {
        String effectiveType = normalizePartyFilter(partyTypeFilter);
        AuditDataset dataset = buildAuditDataset(tenantId, companyId, fiscalYearId, branchId);
        List<BalanceConfirmationResponse> out = new ArrayList<>();

        if ("ALL".equals(effectiveType) || "CUSTOMER".equals(effectiveType)) {
            for (PartyMeta cust : dataset.customers().values()) {
                if (!cust.active) {
                    continue;
                }
                LedgerStats ledger = dataset.customerLedger().getOrDefault(cust.partyId, new LedgerStats());
                SubledgerActivity act = dataset.customerActivity().getOrDefault(cust.partyId, new SubledgerActivity());
                if (hasConfirmationActivity(ledger, act)) {
                    out.add(buildConfirmationResponse(dataset, cust, ledger, act));
                }
            }
        }

        if ("ALL".equals(effectiveType) || "SUPPLIER".equals(effectiveType)) {
            for (PartyMeta supp : dataset.suppliers().values()) {
                if (!supp.active) {
                    continue;
                }
                LedgerStats ledger = dataset.supplierLedger().getOrDefault(supp.partyId, new LedgerStats());
                SubledgerActivity act = dataset.supplierActivity().getOrDefault(supp.partyId, new SubledgerActivity());
                if (hasConfirmationActivity(ledger, act)) {
                    out.add(buildConfirmationResponse(dataset, supp, ledger, act));
                }
            }
        }

        out.sort(Comparator.comparing(BalanceConfirmationResponse::partyType)
                .thenComparing(BalanceConfirmationResponse::partyName, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    @Override
    public List<PartyOptionDto> listParties(Long tenantId, Long companyId, String partyTypeFilter) {
        String effectiveType = normalizePartyFilter(partyTypeFilter);
        List<PartyOptionDto> options = new ArrayList<>();
        if ("ALL".equals(effectiveType) || "CUSTOMER".equals(effectiveType)) {
            for (PartyMeta c : loadCustomers(tenantId, companyId).values()) {
                options.add(new PartyOptionDto(
                        "CUSTOMER", c.partyId, c.code, c.name,
                        c.normalizedPan, c.normalizedPan.isEmpty(), c.active
                ));
            }
        }
        if ("ALL".equals(effectiveType) || "SUPPLIER".equals(effectiveType)) {
            for (PartyMeta s : loadSuppliers(tenantId, companyId).values()) {
                options.add(new PartyOptionDto(
                        "SUPPLIER", s.partyId, s.code, s.name,
                        s.normalizedPan, s.normalizedPan.isEmpty(), s.active
                ));
            }
        }
        options.sort(Comparator.comparing(PartyOptionDto::partyName, String.CASE_INSENSITIVE_ORDER));
        return options;
    }

    private BalanceConfirmationResponse buildConfirmationResponse(
            AuditDataset dataset,
            PartyMeta party,
            LedgerStats ledger,
            SubledgerActivity act
    ) {
        boolean debitNormal = "CUSTOMER".equals(party.partyType);
        BigDecimal openingSigned = debitNormal
                ? scale2(ledger.openingDebit.subtract(ledger.openingCredit))
                : scale2(ledger.openingCredit.subtract(ledger.openingDebit));
        BigDecimal closingSigned = debitNormal
                ? scale2(openingSigned.add(ledger.periodDebit).subtract(ledger.periodCredit))
                : scale2(openingSigned.add(ledger.periodCredit).subtract(ledger.periodDebit));

        String openingSide = sideForNormal(openingSigned, debitNormal);
        String closingSide = sideForNormal(closingSigned, debitNormal);

        LocalDate asOfAd = dataset.fy().endAd != null ? dataset.fy().endAd : LocalDate.now(KTM_ZONE);
        String asOfBs = dataset.fy().endBs != null && !dataset.fy().endBs.isBlank()
                ? dataset.fy().endBs
                : safeBsDate(asOfAd);

        return new BalanceConfirmationResponse(
                dataset.company().companyName,
                dataset.company().legalName,
                dataset.company().panNumber,
                dataset.company().address,
                dataset.company().phone,
                dataset.company().email,
                dataset.fy().id,
                dataset.fy().code,
                dataset.fy().startAd,
                dataset.fy().endAd,
                dataset.fy().startBs,
                dataset.fy().endBs,
                asOfAd,
                asOfBs,
                party.partyType,
                party.partyId,
                party.code,
                party.name,
                party.normalizedPan.isEmpty() ? "" : party.normalizedPan,
                party.normalizedPan.isEmpty(),
                party.address,
                party.phone,
                party.email,
                openingSigned.abs(),
                openingSide,
                scale2(ledger.periodDebit),
                scale2(ledger.periodCredit),
                closingSigned.abs(),
                closingSide,
                act.invoiceCount,
                scale2(act.grossInvoiced),
                scale2(act.grossReturned),
                scale2(act.paidAmount),
                scale2(act.outstandingBalance)
        );
    }

    private AuditDataset buildAuditDataset(Long tenantId, Long companyId, Long fiscalYearId, Long branchId) {
        CompanyMeta company = loadCompany(tenantId, companyId);
        FiscalYearWindow fy = loadFiscalYear(tenantId, companyId, fiscalYearId);

        Map<Long, PartyMeta> customers = loadCustomers(tenantId, companyId);
        Map<Long, PartyMeta> suppliers = loadSuppliers(tenantId, companyId);

        Map<Long, LedgerStats> customerLedger = new HashMap<>();
        Map<Long, LedgerStats> supplierLedger = new HashMap<>();
        loadSubledgerStats(tenantId, companyId, fy, branchId, customerLedger, supplierLedger);

        Map<Long, SubledgerActivity> customerActivity = new HashMap<>();
        Map<Long, SubledgerActivity> supplierActivity = new HashMap<>();

        Map<String, PartyAccumulator> merged = new LinkedHashMap<>();

        // Seed from customers & suppliers maps
        for (PartyMeta cust : customers.values()) {
            String key = partyKeyFor("CUST", cust.partyId, cust.normalizedPan);
            PartyAccumulator acc = merged.computeIfAbsent(key, k -> new PartyAccumulator(key));
            acc.attachCustomer(cust, customerLedger.get(cust.partyId));
        }
        for (PartyMeta supp : suppliers.values()) {
            String key = partyKeyFor("SUPP", supp.partyId, supp.normalizedPan);
            PartyAccumulator acc = merged.computeIfAbsent(key, k -> new PartyAccumulator(key));
            acc.attachSupplier(supp, supplierLedger.get(supp.partyId));
        }

        // 1. Sales Invoices (excluding CANCELLED and DRAFT)
        StringBuilder siSql = new StringBuilder("""
            SELECT si.customer_id, si.customer_code, si.customer_name, si.customer_pan_number,
                   COALESCE(si.taxable_amount, 0) + COALESCE(si.exempt_amount, 0) + COALESCE(si.zero_rated_amount, 0) AS net_sales,
                   COALESCE(si.vat_amount, 0) AS vat_amount,
                   COALESCE(si.total_amount, 0) AS total_amount,
                   COALESCE(si.paid_amount, 0) AS paid_amount,
                   COALESCE(si.balance_amount, 0) AS balance_amount
            FROM sales_invoices si
            WHERE si.tenant_id = ? AND si.company_id = ?
              AND si.status NOT IN ('CANCELLED', 'DRAFT')
        """);
        List<Object> siParams = new ArrayList<>();
        siParams.add(tenantId);
        siParams.add(companyId);
        if (fy.id != null) {
            siSql.append(" AND si.fiscal_year_id = ?");
            siParams.add(fy.id);
        }
        if (branchId != null) {
            siSql.append(" AND si.branch_id = ?");
            siParams.add(branchId);
        }
        for (Map<String, Object> r : jdbc.queryForList(siSql.toString(), siParams.toArray())) {
            Long custId = toLong(r.get("customer_id"));
            String rowPan = normalizePan(str(r.get("customer_pan_number")));
            PartyMeta known = custId != null ? customers.get(custId) : null;
            String effectivePan = known != null && !known.normalizedPan.isEmpty() ? known.normalizedPan : rowPan;

            BigDecimal net = dec(r.get("net_sales"));
            BigDecimal vat = dec(r.get("vat_amount"));
            BigDecimal gross = dec(r.get("total_amount"));
            BigDecimal paid = dec(r.get("paid_amount"));
            BigDecimal bal = dec(r.get("balance_amount"));

            if (custId == null && effectivePan.isEmpty()) {
                continue;
            }
            if (custId != null) {
                customerActivity.computeIfAbsent(custId, k -> new SubledgerActivity())
                        .addInvoice(gross, paid, bal);
            }
            String key = partyKeyFor("CUST", custId != null ? custId : Math.abs((long) str(r.get("customer_name")).hashCode()), effectivePan);
            PartyAccumulator acc = merged.computeIfAbsent(key, k -> {
                PartyAccumulator created = new PartyAccumulator(key);
                created.customerId = custId;
                created.customerName = str(r.get("customer_name"));
                created.customerCode = str(r.get("customer_code"));
                created.panNumber = effectivePan;
                return created;
            });
            acc.salesNet = acc.salesNet.add(net);
            acc.salesVat = acc.salesVat.add(vat);
            acc.salesGross = acc.salesGross.add(gross);
            acc.cashSales = acc.cashSales.add(paid);
            acc.creditSales = acc.creditSales.add(bal);
        }

        // 2. Un-invoiced COMPLETED POS Transactions
        int walkInCount = 0;
        BigDecimal walkInNet = ZERO;
        BigDecimal walkInVat = ZERO;
        BigDecimal walkInGross = ZERO;
        BigDecimal walkInCash = ZERO;
        BigDecimal walkInCredit = ZERO;

        StringBuilder posSql = new StringBuilder("""
            SELECT pt.customer_id, pt.customer_name, pt.customer_pan_number,
                   COALESCE(pt.taxable_amount, 0) + COALESCE(pt.exempt_amount, 0) + COALESCE(pt.zero_rated_amount, 0) AS net_sales,
                   COALESCE(pt.vat_amount, 0) AS vat_amount,
                   COALESCE(pt.total_amount, 0) AS total_amount
            FROM pos_transactions pt
            WHERE pt.tenant_id = ? AND pt.company_id = ?
              AND pt.status = 'COMPLETED'
              AND COALESCE(pt.total_amount, 0) > 0
              AND NOT EXISTS (SELECT 1 FROM sales_invoices si WHERE si.pos_transaction_id = pt.id)
        """);
        List<Object> posParams = new ArrayList<>();
        posParams.add(tenantId);
        posParams.add(companyId);
        if (fy.id != null) {
            posSql.append(" AND pt.fiscal_year_id = ?");
            posParams.add(fy.id);
        }
        if (branchId != null) {
            posSql.append(" AND pt.branch_id = ?");
            posParams.add(branchId);
        }
        for (Map<String, Object> r : jdbc.queryForList(posSql.toString(), posParams.toArray())) {
            Long custId = toLong(r.get("customer_id"));
            String rowPan = normalizePan(str(r.get("customer_pan_number")));
            PartyMeta known = custId != null ? customers.get(custId) : null;
            String effectivePan = known != null && !known.normalizedPan.isEmpty() ? known.normalizedPan : rowPan;

            BigDecimal net = dec(r.get("net_sales"));
            BigDecimal vat = dec(r.get("vat_amount"));
            BigDecimal gross = dec(r.get("total_amount"));

            if (custId == null && effectivePan.isEmpty()) {
                walkInCount++;
                walkInNet = walkInNet.add(net);
                walkInVat = walkInVat.add(vat);
                walkInGross = walkInGross.add(gross);
                walkInCash = walkInCash.add(gross);
                continue;
            }
            if (custId != null) {
                customerActivity.computeIfAbsent(custId, k -> new SubledgerActivity())
                        .addInvoice(gross, gross, ZERO);
            }
            String key = partyKeyFor("CUST", custId != null ? custId : Math.abs((long) str(r.get("customer_name")).hashCode()), effectivePan);
            PartyAccumulator acc = merged.computeIfAbsent(key, k -> {
                PartyAccumulator created = new PartyAccumulator(key);
                created.customerId = custId;
                created.customerName = str(r.get("customer_name"));
                created.panNumber = effectivePan;
                return created;
            });
            acc.salesNet = acc.salesNet.add(net);
            acc.salesVat = acc.salesVat.add(vat);
            acc.salesGross = acc.salesGross.add(gross);
            acc.cashSales = acc.cashSales.add(gross);
        }

        // 3. Sales Returns / Credit Notes (excluding CANCELLED)
        StringBuilder srSql = new StringBuilder("""
            SELECT sr.customer_id, sr.customer_name, sr.customer_pan_number,
                   COALESCE(sr.subtotal_amount, 0) AS net_amount,
                   COALESCE(sr.vat_amount, 0) AS vat_amount,
                   COALESCE(sr.total_amount, 0) AS total_amount
            FROM sales_returns sr
            WHERE sr.tenant_id = ? AND sr.company_id = ?
              AND sr.status != 'CANCELLED'
        """);
        List<Object> srParams = new ArrayList<>();
        srParams.add(tenantId);
        srParams.add(companyId);
        if (fy.id != null) {
            srSql.append(" AND sr.fiscal_year_id = ?");
            srParams.add(fy.id);
        }
        if (branchId != null) {
            srSql.append(" AND sr.branch_id = ?");
            srParams.add(branchId);
        }
        for (Map<String, Object> r : jdbc.queryForList(srSql.toString(), srParams.toArray())) {
            Long custId = toLong(r.get("customer_id"));
            String rowPan = normalizePan(str(r.get("customer_pan_number")));
            PartyMeta known = custId != null ? customers.get(custId) : null;
            String effectivePan = known != null && !known.normalizedPan.isEmpty() ? known.normalizedPan : rowPan;

            BigDecimal net = dec(r.get("net_amount"));
            BigDecimal vat = dec(r.get("vat_amount"));
            BigDecimal gross = dec(r.get("total_amount"));

            if (custId == null && effectivePan.isEmpty()) {
                continue;
            }
            if (custId != null) {
                customerActivity.computeIfAbsent(custId, k -> new SubledgerActivity()).addReturn(gross);
            }
            String key = partyKeyFor("CUST", custId != null ? custId : Math.abs((long) str(r.get("customer_name")).hashCode()), effectivePan);
            PartyAccumulator acc = merged.computeIfAbsent(key, k -> {
                PartyAccumulator created = new PartyAccumulator(key);
                created.customerId = custId;
                created.customerName = str(r.get("customer_name"));
                created.panNumber = effectivePan;
                return created;
            });
            acc.salesReturnNet = acc.salesReturnNet.add(net);
            acc.salesReturnVat = acc.salesReturnVat.add(vat);
            acc.salesReturnGross = acc.salesReturnGross.add(gross);
        }

        // 4. Purchase Invoices (excluding CANCELLED and DRAFT)
        StringBuilder piSql = new StringBuilder("""
            SELECT pi.supplier_id, pi.supplier_code, pi.supplier_name,
                   COALESCE(NULLIF(BTRIM(pi.supplier_tax_id), ''), NULLIF(BTRIM(pi.supplier_vat_number), '')) AS supplier_pan,
                   COALESCE(pi.subtotal_amount, 0) AS net_purchases,
                   COALESCE(pi.tax_amount, 0) AS vat_amount,
                   COALESCE(pi.total_amount, 0) AS total_amount,
                   COALESCE(pi.paid_amount, 0) AS paid_amount,
                   COALESCE(pi.balance_amount, 0) AS balance_amount
            FROM purchase_invoices pi
            WHERE pi.tenant_id = ? AND pi.company_id = ?
              AND pi.status NOT IN ('CANCELLED', 'DRAFT')
        """);
        List<Object> piParams = new ArrayList<>();
        piParams.add(tenantId);
        piParams.add(companyId);
        if (fy.id != null) {
            piSql.append(" AND pi.fiscal_year_id = ?");
            piParams.add(fy.id);
        }
        if (branchId != null) {
            piSql.append(" AND pi.branch_id = ?");
            piParams.add(branchId);
        }
        for (Map<String, Object> r : jdbc.queryForList(piSql.toString(), piParams.toArray())) {
            Long suppId = toLong(r.get("supplier_id"));
            String rowPan = normalizePan(str(r.get("supplier_pan")));
            PartyMeta known = suppId != null ? suppliers.get(suppId) : null;
            String effectivePan = known != null && !known.normalizedPan.isEmpty() ? known.normalizedPan : rowPan;

            BigDecimal net = dec(r.get("net_purchases"));
            BigDecimal vat = dec(r.get("vat_amount"));
            BigDecimal gross = dec(r.get("total_amount"));
            BigDecimal paid = dec(r.get("paid_amount"));
            BigDecimal bal = dec(r.get("balance_amount"));

            if (suppId != null) {
                supplierActivity.computeIfAbsent(suppId, k -> new SubledgerActivity())
                        .addInvoice(gross, paid, bal);
            }
            String key = partyKeyFor("SUPP", suppId != null ? suppId : Math.abs((long) str(r.get("supplier_name")).hashCode()), effectivePan);
            PartyAccumulator acc = merged.computeIfAbsent(key, k -> {
                PartyAccumulator created = new PartyAccumulator(key);
                created.supplierId = suppId;
                created.supplierName = str(r.get("supplier_name"));
                created.supplierCode = str(r.get("supplier_code"));
                created.panNumber = effectivePan;
                return created;
            });
            acc.purchaseNet = acc.purchaseNet.add(net);
            acc.purchaseVat = acc.purchaseVat.add(vat);
            acc.purchaseGross = acc.purchaseGross.add(gross);
            acc.cashPurchases = acc.cashPurchases.add(paid);
            acc.creditPurchases = acc.creditPurchases.add(bal);
        }

        // 5. Purchase Returns / Debit Notes (POSTED only)
        StringBuilder prSql = new StringBuilder("""
            SELECT pr.supplier_id, pr.supplier_name, pr.supplier_pan_number,
                   COALESCE(pr.subtotal_amount, 0) AS net_amount,
                   COALESCE(pr.tax_amount, 0) AS vat_amount,
                   COALESCE(pr.total_amount, 0) AS total_amount
            FROM purchase_returns pr
            WHERE pr.tenant_id = ? AND pr.company_id = ?
              AND pr.status = 'POSTED'
        """);
        List<Object> prParams = new ArrayList<>();
        prParams.add(tenantId);
        prParams.add(companyId);
        if (fy.id != null) {
            prSql.append(" AND pr.fiscal_year_id = ?");
            prParams.add(fy.id);
        }
        if (branchId != null) {
            prSql.append(" AND pr.branch_id = ?");
            prParams.add(branchId);
        }
        for (Map<String, Object> r : jdbc.queryForList(prSql.toString(), prParams.toArray())) {
            Long suppId = toLong(r.get("supplier_id"));
            String rowPan = normalizePan(str(r.get("supplier_pan_number")));
            PartyMeta known = suppId != null ? suppliers.get(suppId) : null;
            String effectivePan = known != null && !known.normalizedPan.isEmpty() ? known.normalizedPan : rowPan;

            BigDecimal net = dec(r.get("net_amount"));
            BigDecimal vat = dec(r.get("vat_amount"));
            BigDecimal gross = dec(r.get("total_amount"));

            if (suppId != null) {
                supplierActivity.computeIfAbsent(suppId, k -> new SubledgerActivity()).addReturn(gross);
            }
            String key = partyKeyFor("SUPP", suppId != null ? suppId : Math.abs((long) str(r.get("supplier_name")).hashCode()), effectivePan);
            PartyAccumulator acc = merged.computeIfAbsent(key, k -> {
                PartyAccumulator created = new PartyAccumulator(key);
                created.supplierId = suppId;
                created.supplierName = str(r.get("supplier_name"));
                created.panNumber = effectivePan;
                return created;
            });
            acc.purchaseReturnNet = acc.purchaseReturnNet.add(net);
            acc.purchaseReturnVat = acc.purchaseReturnVat.add(vat);
            acc.purchaseReturnGross = acc.purchaseReturnGross.add(gross);
        }

        WalkInPosSummary walkInPosSummary = new WalkInPosSummary(
                walkInCount, scale2(walkInNet), scale2(walkInVat), scale2(walkInGross),
                scale2(walkInCash), scale2(walkInCredit)
        );

        return new AuditDataset(
                company,
                fy,
                customers,
                suppliers,
                customerLedger,
                supplierLedger,
                customerActivity,
                supplierActivity,
                new ArrayList<>(merged.values()),
                walkInPosSummary
        );
    }

    private CompanyMeta loadCompany(Long tenantId, Long companyId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT company_name, legal_name, pan_number, address, city, phone, email "
                        + "FROM companies WHERE id = ? AND tenant_id = ?",
                companyId, tenantId
        );
        if (rows.isEmpty()) {
            return new CompanyMeta("Company", "Company", "—", "", "", "");
        }
        Map<String, Object> r = rows.get(0);
        String companyName = firstNonBlank(str(r.get("company_name")), "Company");
        String legalName = firstNonBlank(str(r.get("legal_name")), companyName);
        String pan = firstNonBlank(str(r.get("pan_number")), "—");
        String address = firstNonBlank(str(r.get("address")), str(r.get("city")));
        return new CompanyMeta(companyName, legalName, pan, address, str(r.get("phone")), str(r.get("email")));
    }

    private FiscalYearWindow loadFiscalYear(Long tenantId, Long companyId, Long fiscalYearId) {
        List<Map<String, Object>> rows;
        if (fiscalYearId != null) {
            rows = jdbc.queryForList(
                    "SELECT id, code, start_date_ad, end_date_ad, start_date_bs, end_date_bs "
                            + "FROM company_fiscal_years WHERE id = ? AND company_id = ? AND tenant_id = ?",
                    fiscalYearId, companyId, tenantId
            );
        } else {
            rows = jdbc.queryForList(
                    "SELECT id, code, start_date_ad, end_date_ad, start_date_bs, end_date_bs "
                            + "FROM company_fiscal_years WHERE company_id = ? AND tenant_id = ? "
                            + "ORDER BY is_active DESC, start_date_ad DESC LIMIT 1",
                    companyId, tenantId
            );
        }
        if (rows.isEmpty()) {
            LocalDate today = LocalDate.now(KTM_ZONE);
            return new FiscalYearWindow(fiscalYearId, "All", null, today, "", safeBsDate(today));
        }
        Map<String, Object> r = rows.get(0);
        Long id = toLong(r.get("id"));
        String code = firstNonBlank(str(r.get("code")), "All");
        LocalDate startAd = toLocalDate(r.get("start_date_ad"));
        LocalDate endAd = toLocalDate(r.get("end_date_ad"));
        String startBs = firstNonBlank(str(r.get("start_date_bs")), startAd != null ? safeBsDate(startAd) : "");
        String endBs = firstNonBlank(str(r.get("end_date_bs")), endAd != null ? safeBsDate(endAd) : "");
        return new FiscalYearWindow(id, code, startAd, endAd, startBs, endBs);
    }

    private Map<Long, PartyMeta> loadCustomers(Long tenantId, Long companyId) {
        Map<Long, PartyMeta> map = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, name, code, email, phone, address, pan_number, is_active "
                        + "FROM customers WHERE tenant_id = ? AND company_id = ? ORDER BY name ASC",
                tenantId, companyId
        );
        for (Map<String, Object> r : rows) {
            Long id = toLong(r.get("id"));
            if (id == null) continue;
            map.put(id, new PartyMeta(
                    "CUSTOMER",
                    id,
                    str(r.get("code")),
                    str(r.get("name")),
                    normalizePan(str(r.get("pan_number"))),
                    str(r.get("address")),
                    str(r.get("phone")),
                    str(r.get("email")),
                    boolVal(r.get("is_active"), true)
            ));
        }
        return map;
    }

    private Map<Long, PartyMeta> loadSuppliers(Long tenantId, Long companyId) {
        Map<Long, PartyMeta> map = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, name, code, email, phone, address, "
                        + "COALESCE(NULLIF(BTRIM(tax_id), ''), NULLIF(BTRIM(vat_registration_number), '')) AS pan_number, "
                        + "is_active "
                        + "FROM suppliers WHERE tenant_id = ? AND company_id = ? ORDER BY name ASC",
                tenantId, companyId
        );
        for (Map<String, Object> r : rows) {
            Long id = toLong(r.get("id"));
            if (id == null) continue;
            map.put(id, new PartyMeta(
                    "SUPPLIER",
                    id,
                    str(r.get("code")),
                    str(r.get("name")),
                    normalizePan(str(r.get("pan_number"))),
                    str(r.get("address")),
                    str(r.get("phone")),
                    str(r.get("email")),
                    boolVal(r.get("is_active"), true)
            ));
        }
        return map;
    }

    private PartyMeta loadSinglePartyMeta(Long tenantId, Long companyId, String partyType, Long partyId) {
        if ("CUSTOMER".equals(partyType)) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id, name, code, email, phone, address, pan_number, is_active "
                            + "FROM customers WHERE id = ? AND tenant_id = ? AND company_id = ?",
                    partyId, tenantId, companyId
            );
            if (rows.isEmpty()) {
                throw new ResourceNotFoundException("Customer", partyId);
            }
            Map<String, Object> r = rows.get(0);
            return new PartyMeta(
                    "CUSTOMER", partyId, str(r.get("code")), str(r.get("name")),
                    normalizePan(str(r.get("pan_number"))), str(r.get("address")),
                    str(r.get("phone")), str(r.get("email")), boolVal(r.get("is_active"), true)
            );
        }

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, name, code, email, phone, address, "
                        + "COALESCE(NULLIF(BTRIM(tax_id), ''), NULLIF(BTRIM(vat_registration_number), '')) AS pan_number, "
                        + "is_active "
                        + "FROM suppliers WHERE id = ? AND tenant_id = ? AND company_id = ?",
                partyId, tenantId, companyId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Supplier", partyId);
        }
        Map<String, Object> r = rows.get(0);
        return new PartyMeta(
                "SUPPLIER", partyId, str(r.get("code")), str(r.get("name")),
                normalizePan(str(r.get("pan_number"))), str(r.get("address")),
                str(r.get("phone")), str(r.get("email")), boolVal(r.get("is_active"), true)
        );
    }

    private void loadSubledgerStats(
            Long tenantId,
            Long companyId,
            FiscalYearWindow fy,
            Long branchId,
            Map<Long, LedgerStats> customerLedger,
            Map<Long, LedgerStats> supplierLedger
    ) {
        StringBuilder sql = new StringBuilder("""
            SELECT jvl.subledger_type, jvl.subledger_id, jv.voucher_date,
                   COALESCE(jvl.debit_amount, 0) AS debit_amount,
                   COALESCE(jvl.credit_amount, 0) AS credit_amount
            FROM journal_voucher_lines jvl
            JOIN journal_vouchers jv ON jv.id = jvl.journal_voucher_id
            WHERE jv.tenant_id = ? AND jv.company_id = ?
              AND jv.status = 'POSTED'
              AND jvl.subledger_type IN ('CUSTOMER', 'SUPPLIER')
              AND jvl.subledger_id IS NOT NULL
        """);
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);
        if (branchId != null) {
            sql.append(" AND jv.branch_id = ?");
            params.add(branchId);
        }
        if (fy.endAd != null) {
            sql.append(" AND jv.voucher_date <= ?");
            params.add(Date.valueOf(fy.endAd));
        }

        for (Map<String, Object> r : jdbc.queryForList(sql.toString(), params.toArray())) {
            String type = str(r.get("subledger_type"));
            Long subId = toLong(r.get("subledger_id"));
            LocalDate vDate = toLocalDate(r.get("voucher_date"));
            if (subId == null || vDate == null) {
                continue;
            }
            BigDecimal dr = dec(r.get("debit_amount"));
            BigDecimal cr = dec(r.get("credit_amount"));

            Map<Long, LedgerStats> target = "CUSTOMER".equals(type) ? customerLedger : supplierLedger;
            LedgerStats stats = target.computeIfAbsent(subId, k -> new LedgerStats());
            if (fy.startAd != null && vDate.isBefore(fy.startAd)) {
                stats.openingDebit = stats.openingDebit.add(dr);
                stats.openingCredit = stats.openingCredit.add(cr);
            } else {
                stats.periodDebit = stats.periodDebit.add(dr);
                stats.periodCredit = stats.periodCredit.add(cr);
            }
        }
    }

    private boolean hasConfirmationActivity(LedgerStats ledger, SubledgerActivity act) {
        return ledger.hasNonZero() || act.hasActivity();
    }

    private String normalizePartyFilter(String partyTypeFilter) {
        if (partyTypeFilter == null || partyTypeFilter.isBlank()) {
            return "ALL";
        }
        String norm = partyTypeFilter.trim().toUpperCase(Locale.ROOT);
        if (!SetUtils.PARTY_FILTERS.contains(norm)) {
            throw new ValidationException("Invalid partyType filter: " + partyTypeFilter);
        }
        return norm;
    }

    private String normalizeSinglePartyType(String partyType) {
        if (partyType == null || partyType.isBlank()) {
            throw new ValidationException("partyType (CUSTOMER or SUPPLIER) is required");
        }
        String norm = partyType.trim().toUpperCase(Locale.ROOT);
        if (!"CUSTOMER".equals(norm) && !"SUPPLIER".equals(norm)) {
            throw new ValidationException("partyType must be CUSTOMER or SUPPLIER");
        }
        return norm;
    }

    private String partyKeyFor(String prefix, Long id, String normalizedPan) {
        if (normalizedPan != null && !normalizedPan.isEmpty()) {
            return "PAN:" + normalizedPan;
        }
        return prefix + ":" + id;
    }

    private String normalizePan(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private String sideForSigned(BigDecimal signedVal) {
        if (signedVal == null || signedVal.signum() == 0) {
            return "DR";
        }
        return signedVal.signum() >= 0 ? "DR" : "CR";
    }

    private String sideForNormal(BigDecimal signedVal, boolean debitNormal) {
        if (signedVal == null || signedVal.signum() == 0) {
            return debitNormal ? "DR" : "CR";
        }
        if (debitNormal) {
            return signedVal.signum() >= 0 ? "DR" : "CR";
        }
        return signedVal.signum() >= 0 ? "CR" : "DR";
    }

    private String safeBsDate(LocalDate adDate) {
        if (adDate != null && NepaliDateConverter.isConvertible(adDate)) {
            return NepaliDateConverter.format(adDate);
        }
        return adDate != null ? adDate.toString() : "";
    }

    private Long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : null;
    }

    private LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof LocalDate ld) return ld;
        if (val instanceof Date d) return d.toLocalDate();
        try {
            return LocalDate.parse(val.toString().trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean boolVal(Object val, boolean fallback) {
        if (val instanceof Boolean b) return b;
        return fallback;
    }

    private String str(Object val) {
        return val != null ? val.toString().trim() : "";
    }

    private BigDecimal dec(Object val) {
        if (val == null) return ZERO;
        if (val instanceof BigDecimal b) return b.setScale(SCALE, RoundingMode.HALF_UP);
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue()).setScale(SCALE, RoundingMode.HALF_UP);
        try {
            return new BigDecimal(val.toString().trim()).setScale(SCALE, RoundingMode.HALF_UP);
        } catch (Exception ignored) {
            return ZERO;
        }
    }

    private BigDecimal scale2(BigDecimal v) {
        return v != null ? v.setScale(SCALE, RoundingMode.HALF_UP) : ZERO;
    }

    private String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return "";
    }

    private static final class SetUtils {
        private static final java.util.Set<String> PARTY_FILTERS = java.util.Set.of("ALL", "CUSTOMER", "SUPPLIER");
    }

    private record CompanyMeta(String companyName, String legalName, String panNumber, String address, String phone, String email) {}
    private record FiscalYearWindow(Long id, String code, LocalDate startAd, LocalDate endAd, String startBs, String endBs) {}
    private record PartyMeta(
            String partyType, Long partyId, String code, String name, String normalizedPan,
            String address, String phone, String email, boolean active
    ) {}

    private record AuditDataset(
            CompanyMeta company,
            FiscalYearWindow fy,
            Map<Long, PartyMeta> customers,
            Map<Long, PartyMeta> suppliers,
            Map<Long, LedgerStats> customerLedger,
            Map<Long, LedgerStats> supplierLedger,
            Map<Long, SubledgerActivity> customerActivity,
            Map<Long, SubledgerActivity> supplierActivity,
            List<PartyAccumulator> parties,
            WalkInPosSummary walkInPosSummary
    ) {}

    private static final class LedgerStats {
        BigDecimal openingDebit = ZERO;
        BigDecimal openingCredit = ZERO;
        BigDecimal periodDebit = ZERO;
        BigDecimal periodCredit = ZERO;

        boolean hasNonZero() {
            return openingDebit.signum() != 0 || openingCredit.signum() != 0
                    || periodDebit.signum() != 0 || periodCredit.signum() != 0;
        }
    }

    private static final class SubledgerActivity {
        int invoiceCount = 0;
        BigDecimal grossInvoiced = ZERO;
        BigDecimal grossReturned = ZERO;
        BigDecimal paidAmount = ZERO;
        BigDecimal outstandingBalance = ZERO;

        void addInvoice(BigDecimal gross, BigDecimal paid, BigDecimal balance) {
            invoiceCount++;
            grossInvoiced = grossInvoiced.add(gross);
            paidAmount = paidAmount.add(paid);
            outstandingBalance = outstandingBalance.add(balance);
        }

        void addReturn(BigDecimal gross) {
            grossReturned = grossReturned.add(gross);
        }

        boolean hasActivity() {
            return invoiceCount > 0 || grossInvoiced.signum() != 0 || grossReturned.signum() != 0;
        }
    }

    private static final class PartyAccumulator {
        final String partyKey;
        Long customerId;
        Long supplierId;
        String customerName = "";
        String supplierName = "";
        String customerCode = "";
        String supplierCode = "";
        String panNumber = "";
        String address = "";
        String phone = "";
        String email = "";

        BigDecimal arOpening = ZERO; // debit normal: Dr - Cr
        BigDecimal arClosing = ZERO;
        BigDecimal apOpening = ZERO; // credit normal: Cr - Dr
        BigDecimal apClosing = ZERO;

        BigDecimal salesNet = ZERO;
        BigDecimal salesVat = ZERO;
        BigDecimal salesGross = ZERO;
        BigDecimal cashSales = ZERO;
        BigDecimal creditSales = ZERO;
        BigDecimal salesReturnNet = ZERO;
        BigDecimal salesReturnVat = ZERO;
        BigDecimal salesReturnGross = ZERO;

        BigDecimal purchaseNet = ZERO;
        BigDecimal purchaseVat = ZERO;
        BigDecimal purchaseGross = ZERO;
        BigDecimal cashPurchases = ZERO;
        BigDecimal creditPurchases = ZERO;
        BigDecimal purchaseReturnNet = ZERO;
        BigDecimal purchaseReturnVat = ZERO;
        BigDecimal purchaseReturnGross = ZERO;

        PartyAccumulator(String partyKey) {
            this.partyKey = partyKey;
        }

        void attachCustomer(PartyMeta cust, LedgerStats ledger) {
            this.customerId = cust.partyId;
            if (this.customerName.isEmpty()) this.customerName = cust.name;
            if (this.customerCode.isEmpty()) this.customerCode = cust.code;
            if (this.panNumber.isEmpty()) this.panNumber = cust.normalizedPan;
            if (this.address.isEmpty()) this.address = cust.address;
            if (this.phone.isEmpty()) this.phone = cust.phone;
            if (this.email.isEmpty()) this.email = cust.email;
            if (ledger != null) {
                BigDecimal open = ledger.openingDebit.subtract(ledger.openingCredit);
                BigDecimal close = open.add(ledger.periodDebit).subtract(ledger.periodCredit);
                this.arOpening = this.arOpening.add(open);
                this.arClosing = this.arClosing.add(close);
            }
        }

        void attachSupplier(PartyMeta supp, LedgerStats ledger) {
            this.supplierId = supp.partyId;
            if (this.supplierName.isEmpty()) this.supplierName = supp.name;
            if (this.supplierCode.isEmpty()) this.supplierCode = supp.code;
            if (this.panNumber.isEmpty()) this.panNumber = supp.normalizedPan;
            if (this.address.isEmpty()) this.address = supp.address;
            if (this.phone.isEmpty()) this.phone = supp.phone;
            if (this.email.isEmpty()) this.email = supp.email;
            if (ledger != null) {
                BigDecimal open = ledger.openingCredit.subtract(ledger.openingDebit);
                BigDecimal close = open.add(ledger.periodCredit).subtract(ledger.periodDebit);
                this.apOpening = this.apOpening.add(open);
                this.apClosing = this.apClosing.add(close);
            }
        }

        String resolvedPartyType() {
            if (customerId != null && supplierId != null) return "BOTH";
            if (customerId != null) return "CUSTOMER";
            return "SUPPLIER";
        }

        String bestName() {
            return !customerName.isEmpty() ? customerName : supplierName;
        }

        String bestCode() {
            if (!customerCode.isEmpty() && !supplierCode.isEmpty() && !customerCode.equals(supplierCode)) {
                return customerCode + " / " + supplierCode;
            }
            return !customerCode.isEmpty() ? customerCode : supplierCode;
        }

        boolean missingPan() {
            return panNumber == null || panNumber.isBlank();
        }

        BigDecimal netTaxableSales() {
            return salesNet.subtract(salesReturnNet).setScale(SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal netSalesVat() {
            return salesVat.subtract(salesReturnVat).setScale(SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal netGrossSales() {
            return salesGross.subtract(salesReturnGross).setScale(SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal netTaxablePurchases() {
            return purchaseNet.subtract(purchaseReturnNet).setScale(SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal netPurchaseVat() {
            return purchaseVat.subtract(purchaseReturnVat).setScale(SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal netGrossPurchases() {
            return purchaseGross.subtract(purchaseReturnGross).setScale(SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal openingSignedLedger() {
            return arOpening.subtract(apOpening).setScale(SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal closingSignedLedger() {
            return arClosing.subtract(apClosing).setScale(SCALE, RoundingMode.HALF_UP);
        }

        boolean hasAnyAnnexureActivity() {
            return netTaxableSales().signum() != 0
                    || netGrossSales().signum() != 0
                    || netTaxablePurchases().signum() != 0
                    || netGrossPurchases().signum() != 0
                    || openingSignedLedger().signum() != 0
                    || closingSignedLedger().signum() != 0;
        }
    }
}
