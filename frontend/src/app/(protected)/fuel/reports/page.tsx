"use client";

import * as React from "react";
import { FileSpreadsheet, PieChart, Printer, RefreshCw, Truck } from "lucide-react";
import {
  useGetFuelAttendantCashVarianceQuery,
  useGetFuelCreditSlipStatementQuery,
  useGetFuelDsrReportQuery,
  useGetFuelNozzlesQuery,
  useGetFuelSalesMarginQuery,
  useGetFuelTanksQuery,
  type FuelCreditSlipStatusFilter,
  type FuelDsrRowResponse,
} from "@/services/fuel.service";
import { useGetActiveCustomersQuery } from "@/services/customer.service";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { bsToAd, formatBs, safeAdToBs, todayISO } from "@/lib/nepali-date";
import { exportRowsToCsv } from "@/lib/export-utils";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ConsolidatedBranchToggle,
  ReportErrorBanner,
  useReportBranchScope,
} from "@/components/common/branch-scope-status";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import { PrintPortal, usePrintDocument } from "@/components/print/print-portal";
import {
  PrintDocumentHeader,
  useActiveCompanyPrintContext,
} from "@/components/print/print-document-header";
import {
  companyInvoiceSettingsService,
  type CompanyInvoiceSettings,
} from "@/services/company-invoice-settings.service";
import { PrintSignatureBlock } from "@/components/print/print-signature-block";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Checkbox } from "@/components/ui/checkbox";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";

function defaultFromDate() {
  const d = new Date();
  d.setDate(d.getDate() - 6);
  return d.toISOString().slice(0, 10);
}

function defaultStartOfBsMonth() {
  const today = todayISO();
  const bs = safeAdToBs(today);
  if (bs) {
    try {
      return bsToAd(bs.year, bs.month, 1);
    } catch {
      return defaultFromDate();
    }
  }
  return defaultFromDate();
}

function fmtQty(n: number | null | undefined, digits = 3) {
  if (n == null) return "—";
  return Number(n).toLocaleString("en-NP", {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function fmtMoney(n: number | null | undefined) {
  if (n == null) return "—";
  return Number(n).toLocaleString("en-NP", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

function fmtDualDate(adIso: string, bsIso?: string | null) {
  if (bsIso) return `${bsIso} BS (${adIso})`;
  const bs = safeAdToBs(adIso);
  return bs ? `${formatBs(bs)} BS (${adIso})` : adIso;
}

function isBeyondNegativeTolerance(row: FuelDsrRowResponse) {
  if (row.varianceL == null || row.varianceL >= 0) return false;
  const tolerance = Math.max(10, Math.abs(row.netSalesL ?? 0) * 0.005);
  return row.varianceL < -tolerance;
}

function formatSlipStatusLabel(rawStatus: string) {
  const norm = rawStatus.toUpperCase();
  if (norm === "PAID") return "PAID";
  if (norm === "PARTIALLY_PAID" || norm === "PARTIAL") return "PARTIAL";
  if (norm === "CANCELLED") return "VOID";
  return "UNPAID";
}

function slipStatusBadgeVariant(label: string): "default" | "secondary" | "destructive" | "outline" {
  if (label === "PAID") return "default";
  if (label === "PARTIAL") return "secondary";
  if (label === "VOID") return "outline";
  return "destructive";
}

type FuelReportTab = "dsr" | "credit-slips" | "sales-margin" | "attendant-cash-variance";

export default function FuelReportsPage() {
  const {
    activeBranchId,
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const scopeMissing = !effectiveIncludeAllBranches && !activeBranchId;

  const [activeTab, setActiveTab] = React.useState<FuelReportTab>("dsr");

  // Tab 1: DSR filters
  const [dsrFromDate, setDsrFromDate] = React.useState<string>(defaultFromDate);
  const [dsrToDate, setDsrToDate] = React.useState<string>(todayISO);
  const [selectedTankId, setSelectedTankId] = React.useState<string>("ALL");
  const [hideEmptyDays, setHideEmptyDays] = React.useState(true);

  // Tab 2: Credit Slip Statement filters
  const [slipFromDate, setSlipFromDate] = React.useState<string>(defaultStartOfBsMonth);
  const [slipToDate, setSlipToDate] = React.useState<string>(todayISO);
  const [selectedCustomerId, setSelectedCustomerId] = React.useState<string>("ALL");
  const [vehicleSearch, setVehicleSearch] = React.useState<string>("");
  const [selectedFuelItemId, setSelectedFuelItemId] = React.useState<string>("ALL");
  const [selectedStatus, setSelectedStatus] = React.useState<FuelCreditSlipStatusFilter>("ALL");

  // Tab 3: Sales & Margin filters
  const [marginFromDate, setMarginFromDate] = React.useState<string>(defaultStartOfBsMonth);
  const [marginToDate, setMarginToDate] = React.useState<string>(todayISO);
  const [marginFuelId, setMarginFuelId] = React.useState<string>("ALL");
  const [marginTankId, setMarginTankId] = React.useState<string>("ALL");

  // Tab 4: Attendant Cash Variance filters
  const [varianceFromDate, setVarianceFromDate] = React.useState<string>(defaultStartOfBsMonth);
  const [varianceToDate, setVarianceToDate] = React.useState<string>(todayISO);
  const [varianceAttendantId, setVarianceAttendantId] = React.useState<string>("ALL");

  const scopeParams = React.useMemo(
    () => ({
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [effectiveBranchId, effectiveIncludeAllBranches]
  );

  const { data: tanks = [] } = useGetFuelTanksQuery(scopeParams, {
    skip: scopeMissing,
  });
  const { data: nozzles = [] } = useGetFuelNozzlesQuery(scopeParams, {
    skip: scopeMissing,
  });
  const { data: customers = [] } = useGetActiveCustomersQuery(undefined, {
    skip: scopeMissing,
  });

  const tankFilterId =
    selectedTankId !== "ALL" && Number.isFinite(Number(selectedTankId))
      ? Number(selectedTankId)
      : undefined;

  const { triggerPrint, isPrinting } = usePrintDocument();
  const printCtx = useActiveCompanyPrintContext(!scopeMissing);
  const companyId = printCtx.company?.id;
  const [invoiceSettings, setInvoiceSettings] =
    React.useState<CompanyInvoiceSettings | null>(null);

  React.useEffect(() => {
    if (!companyId) return;
    let cancelled = false;
    companyInvoiceSettingsService
      .getSettings(companyId)
      .then((settings) => {
        if (!cancelled) setInvoiceSettings(settings);
      })
      .catch(() => {
        if (!cancelled) setInvoiceSettings(null);
      });
    return () => {
      cancelled = true;
    };
  }, [companyId]);
  const {
    data: fiscalYears = [],
    isLoading: isFiscalYearsLoading,
    isSuccess: isFiscalYearsLoaded,
  } = useGetCompanyFiscalYearsQuery(companyId!, {
    skip: scopeMissing || !companyId,
  });
  const skipReports = scopeMissing || !companyId || isFiscalYearsLoading || !isFiscalYearsLoaded;
  const [selectedFyId, setSelectedFyId] = React.useState<string>("ACTIVE");

  const activeFy = React.useMemo(
    () => fiscalYears.find((fy) => fy.active) ?? fiscalYears[0] ?? null,
    [fiscalYears]
  );

  const selectedFy = React.useMemo(() => {
    if (selectedFyId === "ACTIVE") return activeFy;
    return fiscalYears.find((fy) => String(fy.id) === selectedFyId) ?? activeFy;
  }, [selectedFyId, fiscalYears, activeFy]);

  const effectiveFyId = selectedFy?.id;

  const handleFiscalYearChange = (val: string) => {
    setSelectedFyId(val);
    const fy =
      val === "ACTIVE"
        ? activeFy
        : fiscalYears.find((f) => String(f.id) === val) ?? activeFy;
    if (fy?.startDateAd && fy?.endDateAd) {
      const today = todayISO();
      const inCurrentFy = today >= fy.startDateAd && today <= fy.endDateAd;
      if (inCurrentFy) {
        setDsrFromDate(defaultFromDate() < fy.startDateAd ? fy.startDateAd : defaultFromDate());
        setDsrToDate(today);
        setSlipFromDate(
          defaultStartOfBsMonth() < fy.startDateAd ? fy.startDateAd : defaultStartOfBsMonth()
        );
        setSlipToDate(today);
        setMarginFromDate(
          defaultStartOfBsMonth() < fy.startDateAd ? fy.startDateAd : defaultStartOfBsMonth()
        );
        setMarginToDate(today);
        setVarianceFromDate(
          defaultStartOfBsMonth() < fy.startDateAd ? fy.startDateAd : defaultStartOfBsMonth()
        );
        setVarianceToDate(today);
      } else {
        setDsrFromDate(fy.startDateAd);
        setDsrToDate(fy.endDateAd);
        setSlipFromDate(fy.startDateAd);
        setSlipToDate(fy.endDateAd);
        setMarginFromDate(fy.startDateAd);
        setMarginToDate(fy.endDateAd);
        setVarianceFromDate(fy.startDateAd);
        setVarianceToDate(fy.endDateAd);
      }
    }
  };

  const {
    data: dsrRows = [],
    isLoading: dsrLoading,
    isFetching: dsrFetching,
    error: dsrError,
    refetch: refetchDsr,
  } = useGetFuelDsrReportQuery(
    {
      fromDate: dsrFromDate,
      toDate: dsrToDate,
      tankId: tankFilterId,
      fiscalYearId: effectiveFyId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    { skip: skipReports }
  );

  const customerFilterId =
    selectedCustomerId !== "ALL" && Number.isFinite(Number(selectedCustomerId))
      ? Number(selectedCustomerId)
      : undefined;

  const fuelFilterId =
    selectedFuelItemId !== "ALL" && Number.isFinite(Number(selectedFuelItemId))
      ? Number(selectedFuelItemId)
      : undefined;

  const marginFuelFilterId =
    marginFuelId !== "ALL" && Number.isFinite(Number(marginFuelId))
      ? Number(marginFuelId)
      : undefined;
  const marginTankFilterId =
    marginTankId !== "ALL" && Number.isFinite(Number(marginTankId))
      ? Number(marginTankId)
      : undefined;

  const {
    data: slipStatement,
    isLoading: slipsLoading,
    isFetching: slipsFetching,
    error: slipsError,
    refetch: refetchSlips,
  } = useGetFuelCreditSlipStatementQuery(
    {
      fromDate: slipFromDate,
      toDate: slipToDate,
      customerId: customerFilterId,
      vehicleNo: vehicleSearch.trim() || undefined,
      fuelItemId: fuelFilterId,
      status: selectedStatus,
      fiscalYearId: effectiveFyId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    { skip: skipReports }
  );

  const {
    data: marginReport,
    isLoading: marginLoading,
    isFetching: marginFetching,
    error: marginError,
    refetch: refetchMargin,
  } = useGetFuelSalesMarginQuery(
    {
      fromDate: marginFromDate,
      toDate: marginToDate,
      fuelItemId: marginFuelFilterId,
      tankId: marginTankFilterId,
      fiscalYearId: effectiveFyId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    { skip: skipReports }
  );

  const varianceAttendantFilterId =
    varianceAttendantId !== "ALL" && Number.isFinite(Number(varianceAttendantId))
      ? Number(varianceAttendantId)
      : undefined;

  const {
    data: varianceReport,
    isLoading: varianceLoading,
    isFetching: varianceFetching,
    error: varianceError,
    refetch: refetchVariance,
  } = useGetFuelAttendantCashVarianceQuery(
    {
      fromDate: varianceFromDate,
      toDate: varianceToDate,
      attendantId: varianceAttendantFilterId,
      fiscalYearId: effectiveFyId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    { skip: skipReports }
  );

  const attendantOptions = React.useMemo(() => {
    const map = new Map<number | null, string>();
    for (const r of varianceReport?.shifts ?? []) {
      if (r.attendantId != null && !map.has(r.attendantId)) {
        map.set(r.attendantId, r.attendantName ?? `Attendant #${r.attendantId}`);
      }
    }
    return Array.from(map.entries()).map(([id, name]) => ({ id, name }));
  }, [varianceReport?.shifts]);

  const fuelOptions = React.useMemo(() => {
    const map = new Map<number, string>();
    for (const t of tanks) {
      if (!map.has(t.fuelItemId)) {
        map.set(t.fuelItemId, t.fuelItemName ?? `Fuel #${t.fuelItemId}`);
      }
    }
    for (const n of nozzles) {
      if (!map.has(n.fuelItemId)) {
        map.set(n.fuelItemId, n.fuelItemName ?? `Fuel #${n.fuelItemId}`);
      }
    }
    return Array.from(map.entries()).map(([id, name]) => ({ id, name }));
  }, [tanks, nozzles]);

  const visibleDsrRows = React.useMemo(() => {
    if (!hideEmptyDays) return dsrRows;
    return dsrRows.filter(
      (r) =>
        Number(r.openingBookStockL ?? 0) !== 0 ||
        Number(r.receiptsL ?? 0) !== 0 ||
        Number(r.netSalesL ?? 0) !== 0 ||
        Number(r.closingBookStockL ?? 0) !== 0 ||
        r.physicalDipL != null
    );
  }, [dsrRows, hideEmptyDays]);

  const dsrTotals = React.useMemo(() => {
    let receipts = 0;
    let netSales = 0;
    let varianceL = 0;
    let varianceAmt = 0;
    let hasVariance = false;
    for (const r of visibleDsrRows) {
      receipts += Number(r.receiptsL ?? 0);
      netSales += Number(r.netSalesL ?? 0);
      if (r.varianceL != null) {
        varianceL += Number(r.varianceL);
        hasVariance = true;
      }
      if (r.varianceAmountNpr != null) {
        varianceAmt += Number(r.varianceAmountNpr);
      }
    }
    return { receipts, netSales, varianceL, varianceAmt, hasVariance };
  }, [visibleDsrRows]);

  const selectedTankLabel = React.useMemo(() => {
    if (!tankFilterId) return "All Tanks";
    const found = tanks.find((t) => t.id === tankFilterId);
    return found ? `${found.code} · ${found.name}` : `Tank #${tankFilterId}`;
  }, [tankFilterId, tanks]);

  const selectedCustomerLabel = React.useMemo(() => {
    if (!customerFilterId) return "All Fleet & Credit Customers";
    const found = customers.find((c) => c.id === customerFilterId);
    return found ? `${found.name} (${found.code})` : `Customer #${customerFilterId}`;
  }, [customerFilterId, customers]);

  const selectedFuelLabel = React.useMemo(() => {
    if (!fuelFilterId) return "All Fuels";
    return fuelOptions.find((f) => f.id === fuelFilterId)?.name ?? `Fuel #${fuelFilterId}`;
  }, [fuelFilterId, fuelOptions]);

  const marginFuelLabel = React.useMemo(() => {
    if (!marginFuelFilterId) return "All Fuels";
    return fuelOptions.find((f) => f.id === marginFuelFilterId)?.name ?? `Fuel #${marginFuelFilterId}`;
  }, [marginFuelFilterId, fuelOptions]);

  const marginTankLabel = React.useMemo(() => {
    if (!marginTankFilterId) return "All Tanks";
    const found = tanks.find((t) => t.id === marginTankFilterId);
    return found ? `${found.code} · ${found.name}` : `Tank #${marginTankFilterId}`;
  }, [marginTankFilterId, tanks]);

  const marginRows = marginReport?.rows ?? [];
  const marginTotals = marginReport?.totals;

  const fmtPercent = (n: number | null | undefined) => {
    if (n == null) return "—";
    return Number(n).toLocaleString("en-NP", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }) + "%";
  };

  const slipRows = slipStatement?.rows ?? [];
  const activeFetching =
    activeTab === "dsr"
      ? dsrFetching
      : activeTab === "credit-slips"
        ? slipsFetching
        : activeTab === "attendant-cash-variance"
          ? varianceFetching
          : marginFetching;
  const activeError =
    activeTab === "dsr"
      ? dsrError
      : activeTab === "credit-slips"
        ? slipsError
        : activeTab === "attendant-cash-variance"
          ? varianceError
          : marginError;
  const activeRefetch =
    activeTab === "dsr"
      ? refetchDsr
      : activeTab === "credit-slips"
        ? refetchSlips
        : activeTab === "attendant-cash-variance"
          ? refetchVariance
          : refetchMargin;

  return (
    <div className="space-y-6 p-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Fuel Station Reports</h1>
          <p className="text-sm text-muted-foreground">
            Daily underground tank stock &amp; dip reconciliation and vehicle-wise credit slip statements.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {fiscalYears.length > 0 && (
            <Select value={selectedFyId} onValueChange={handleFiscalYearChange}>
              <SelectTrigger className="h-8 w-[180px] text-xs">
                <SelectValue placeholder="Fiscal Year" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="ACTIVE">
                  Active FY ({activeFy?.code ?? "Current"})
                </SelectItem>
                {fiscalYears.map((fy) => (
                  <SelectItem key={fy.id} value={String(fy.id)}>
                    {fy.name} {fy.locked ? "(Closed)" : ""}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          )}
          <BranchScopeBadge
            activeBranchId={activeBranchId}
            activeBranchName={activeBranchName}
            isConsolidated={effectiveIncludeAllBranches}
          />
          {isCompanyWideAdmin && (
            <ConsolidatedBranchToggle
              checked={includeAllBranches}
              onCheckedChange={setIncludeAllBranches}
            />
          )}
          <Button variant="outline" size="sm" onClick={() => activeRefetch()} disabled={activeFetching}>
            <RefreshCw className={`mr-1.5 h-4 w-4 ${activeFetching ? "animate-spin" : ""}`} />
            Refresh
          </Button>
          {(activeTab === "dsr" || activeTab === "credit-slips") && (
            <Button
              size="sm"
              disabled={scopeMissing || isPrinting}
              onClick={() => triggerPrint({ variant: "a4-landscape", delayMs: 80 })}
            >
              <Printer className="mr-1.5 h-4 w-4" />
              {activeTab === "dsr"
                ? "Print DSR (A4 Landscape)"
                : "Print Statement (A4 Landscape)"}
            </Button>
          )}
        </div>
      </div>

      {scopeMissing && <BranchRequiredBanner />}
      {activeError && <ReportErrorBanner error={activeError} onRetry={activeRefetch} />}

      {!scopeMissing && (
        <Tabs
          value={activeTab}
          onValueChange={(v) => setActiveTab(v as FuelReportTab)}
          className="space-y-4"
        >
          <TabsList>
            <TabsTrigger value="dsr" className="gap-1.5">
              <FileSpreadsheet className="h-4 w-4" />
              DSR (Tank Stock &amp; Dip)
            </TabsTrigger>
            <TabsTrigger value="credit-slips" className="gap-1.5">
              <Truck className="h-4 w-4" />
              Vehicle Credit Slips (कुप्पन)
            </TabsTrigger>
            <TabsTrigger value="sales-margin" className="gap-1.5">
              <PieChart className="h-4 w-4" />
              Sales &amp; Margin (इन्धन बिक्री तथा नाफा विश्लेषण)
            </TabsTrigger>
            <TabsTrigger value="attendant-cash-variance" className="gap-1.5">
              <FileSpreadsheet className="h-4 w-4" />
              Attendant Cash Variance (नगद घटबढ विवरण)
            </TabsTrigger>
          </TabsList>

          <TabsContent value="dsr" className="space-y-4">
            <Card>
              <CardContent className="pt-5">
                <div className="grid grid-cols-1 gap-4 sm:grid-cols-4 items-end">
                  <div className="space-y-1.5">
                    <Label className="text-xs">From Date (BS / AD)</Label>
                    <NepaliDatePicker value={dsrFromDate} onChange={setDsrFromDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">To Date (BS / AD)</Label>
                    <NepaliDatePicker value={dsrToDate} onChange={setDsrToDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Underground Tank</Label>
                    <Select value={selectedTankId} onValueChange={setSelectedTankId}>
                      <SelectTrigger>
                        <SelectValue placeholder="All Tanks" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Tanks</SelectItem>
                        {tanks.map((t) => (
                          <SelectItem key={t.id} value={String(t.id)}>
                            {t.code} · {t.name}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="flex flex-col items-start sm:items-end justify-end gap-2">
                    <label
                      htmlFor="dsr-hide-empty-days"
                      className="flex items-center gap-2 rounded-md border border-border bg-muted/40 px-3 py-1.5 text-xs font-medium cursor-pointer select-none"
                    >
                      <Checkbox
                        id="dsr-hide-empty-days"
                        checked={hideEmptyDays}
                        onCheckedChange={(checked) => setHideEmptyDays(checked === true)}
                      />
                      <span>Hide empty days</span>
                    </label>
                    <div className="flex items-center gap-2 text-xs text-muted-foreground">
                      <FileSpreadsheet className="h-4 w-4 text-primary shrink-0" />
                      <span>
                        {visibleDsrRows.length}
                        {hideEmptyDays && visibleDsrRows.length !== dsrRows.length
                          ? ` of ${dsrRows.length}`
                          : ""}{" "}
                        tank-day row{visibleDsrRows.length === 1 ? "" : "s"}
                      </span>
                    </div>
                  </div>
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-3">
                <CardTitle className="text-base">
                  Daily Tank Stock &amp; Dip Variance: {fmtDualDate(dsrFromDate)} — {fmtDualDate(dsrToDate)}
                </CardTitle>
              </CardHeader>
              <CardContent className="p-0">
                <div className="overflow-x-auto">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Date (BS / AD)</TableHead>
                        {effectiveIncludeAllBranches && <TableHead>Branch</TableHead>}
                        <TableHead>Tank</TableHead>
                        <TableHead>Fuel</TableHead>
                        <TableHead className="text-right">Opening (L)</TableHead>
                        <TableHead className="text-right">Receipts (L)</TableHead>
                        <TableHead className="text-right">Net Sales (L)</TableHead>
                        <TableHead className="text-right">Closing Book (L)</TableHead>
                        <TableHead className="text-right">Dip (mm)</TableHead>
                        <TableHead className="text-right">Physical Dip (L)</TableHead>
                        <TableHead className="text-right">Water (mm)</TableHead>
                        <TableHead className="text-right">Variance (L)</TableHead>
                        <TableHead className="text-right">Variance (NPR)</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {dsrLoading ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 13 : 12} className="py-8 text-center text-muted-foreground">
                            Loading Daily Stock Register...
                          </TableCell>
                        </TableRow>
                      ) : visibleDsrRows.length === 0 ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 13 : 12} className="py-8 text-center text-muted-foreground">
                            {dsrRows.length > 0 && hideEmptyDays
                              ? 'All tank-day rows in this range have zero activity. Uncheck "Hide empty days" to view them.'
                              : "No tanks or movements found for the selected period."}
                          </TableCell>
                        </TableRow>
                      ) : (
                        <>
                          {visibleDsrRows.map((row) => {
                            const redHighlight = isBeyondNegativeTolerance(row);
                            return (
                              <TableRow
                                key={`${row.dateAd}-${row.tankId}`}
                                className={redHighlight ? "bg-rose-50/70 dark:bg-rose-950/20" : undefined}
                              >
                                <TableCell className="text-xs whitespace-nowrap">
                                  <div className="font-medium">{row.dateBs} BS</div>
                                  <div className="text-muted-foreground">{row.dateAd}</div>
                                </TableCell>
                                {effectiveIncludeAllBranches && (
                                  <TableCell className="text-xs">{row.branchName ?? `#${row.branchId}`}</TableCell>
                                )}
                                <TableCell className="text-xs">
                                  <div className="font-medium">{row.tankCode}</div>
                                  <div className="text-muted-foreground">{row.tankName}</div>
                                </TableCell>
                                <TableCell className="text-xs">{row.fuelName ?? `#${row.fuelItemId}`}</TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtQty(row.openingBookStockL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs text-emerald-700 dark:text-emerald-400">
                                  {fmtQty(row.receiptsL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtQty(row.netSalesL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs font-semibold">
                                  {fmtQty(row.closingBookStockL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {row.dipMm != null ? fmtQty(row.dipMm, 2) : "—"}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtQty(row.physicalDipL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {row.waterLevelMm != null ? fmtQty(row.waterLevelMm, 2) : "—"}
                                </TableCell>
                                <TableCell
                                  className={`text-right font-mono text-xs font-semibold ${
                                    redHighlight
                                      ? "text-rose-600 dark:text-rose-400"
                                      : row.varianceL != null && row.varianceL < 0
                                      ? "text-amber-600 dark:text-amber-400"
                                      : row.varianceL != null && row.varianceL > 0
                                      ? "text-emerald-600 dark:text-emerald-400"
                                      : "text-muted-foreground"
                                  }`}
                                >
                                  {row.varianceL != null
                                    ? `${row.varianceL > 0 ? "+" : ""}${fmtQty(row.varianceL)}`
                                    : "—"}
                                </TableCell>
                                <TableCell
                                  className={`text-right font-mono text-xs font-semibold ${
                                    redHighlight
                                      ? "text-rose-600 dark:text-rose-400"
                                      : "text-foreground"
                                  }`}
                                >
                                  {row.varianceAmountNpr != null
                                    ? `${row.varianceAmountNpr > 0 ? "+" : ""}${fmtMoney(row.varianceAmountNpr)}`
                                    : "—"}
                                </TableCell>
                              </TableRow>
                            );
                          })}
                          <TableRow className="bg-muted/50 font-bold border-t-2">
                            <TableCell colSpan={effectiveIncludeAllBranches ? 5 : 4} className="text-right text-xs">
                              Period Totals:
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtQty(dsrTotals.receipts)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtQty(dsrTotals.netSales)}
                            </TableCell>
                            <TableCell colSpan={4} className="text-right text-xs text-muted-foreground">
                              —
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {dsrTotals.hasVariance
                                ? `${dsrTotals.varianceL > 0 ? "+" : ""}${fmtQty(dsrTotals.varianceL)}`
                                : "—"}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {dsrTotals.hasVariance
                                ? `${dsrTotals.varianceAmt > 0 ? "+" : ""}${fmtMoney(dsrTotals.varianceAmt)}`
                                : "—"}
                            </TableCell>
                          </TableRow>
                        </>
                      )}
                    </TableBody>
                  </Table>
                </div>
              </CardContent>
            </Card>
          </TabsContent>

          <TabsContent value="credit-slips" className="space-y-4">
            <Card>
              <CardContent className="pt-5">
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 lg:grid-cols-6 items-end">
                  <div className="space-y-1.5">
                    <Label className="text-xs">From Date (BS / AD)</Label>
                    <NepaliDatePicker value={slipFromDate} onChange={setSlipFromDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">To Date (BS / AD)</Label>
                    <NepaliDatePicker value={slipToDate} onChange={setSlipToDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Customer Account</Label>
                    <Select value={selectedCustomerId} onValueChange={setSelectedCustomerId}>
                      <SelectTrigger>
                        <SelectValue placeholder="All Customers" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Customers</SelectItem>
                        {customers.map((c) => (
                          <SelectItem key={c.id} value={String(c.id)}>
                            {c.name} ({c.code})
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Vehicle No.</Label>
                    <Input
                      value={vehicleSearch}
                      onChange={(e) => setVehicleSearch(e.target.value)}
                      placeholder="e.g. Ba 2 Kha 4412"
                    />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Fuel</Label>
                    <Select value={selectedFuelItemId} onValueChange={setSelectedFuelItemId}>
                      <SelectTrigger>
                        <SelectValue placeholder="All Fuels" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Fuels</SelectItem>
                        {fuelOptions.map((f) => (
                          <SelectItem key={f.id} value={String(f.id)}>
                            {f.name}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Payment Status</Label>
                    <Select
                      value={selectedStatus}
                      onValueChange={(v) => setSelectedStatus(v as FuelCreditSlipStatusFilter)}
                    >
                      <SelectTrigger>
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Statuses</SelectItem>
                        <SelectItem value="PAID">Paid</SelectItem>
                        <SelectItem value="PARTIAL">Partial</SelectItem>
                        <SelectItem value="UNPAID">Unpaid</SelectItem>
                      </SelectContent>
                    </Select>
                  </div>
                </div>
              </CardContent>
            </Card>

            {/* Summary Strip */}
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Total Slips</div>
                  <div className="text-lg font-bold font-mono">{slipRows.length}</div>
                </CardContent>
              </Card>
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Total Liters</div>
                  <div className="text-lg font-bold font-mono">
                    {fmtQty(slipStatement?.totalLiters ?? 0)} L
                  </div>
                </CardContent>
              </Card>
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Total Amount (NPR)</div>
                  <div className="text-lg font-bold font-mono">
                    NPR {fmtMoney(slipStatement?.totalAmountNpr ?? 0)}
                  </div>
                </CardContent>
              </Card>
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Paid (NPR)</div>
                  <div className="text-lg font-bold font-mono text-emerald-600 dark:text-emerald-400">
                    NPR {fmtMoney(slipStatement?.totalPaidNpr ?? 0)}
                  </div>
                </CardContent>
              </Card>
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Outstanding Due (NPR)</div>
                  <div className="text-lg font-bold font-mono text-rose-600 dark:text-rose-400">
                    NPR {fmtMoney(slipStatement?.totalOutstandingNpr ?? 0)}
                  </div>
                </CardContent>
              </Card>
            </div>

            <Card>
              <CardHeader className="pb-3">
                <CardTitle className="text-base">
                  Vehicle-Wise Credit Slips (कुप्पन): {fmtDualDate(slipFromDate)} — {fmtDualDate(slipToDate)}
                </CardTitle>
              </CardHeader>
              <CardContent className="p-0">
                <div className="overflow-x-auto">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Date (BS / AD)</TableHead>
                        {effectiveIncludeAllBranches && <TableHead>Branch</TableHead>}
                        <TableHead>Slip #</TableHead>
                        <TableHead>Shift #</TableHead>
                        <TableHead>Customer</TableHead>
                        <TableHead>Vehicle No.</TableHead>
                        <TableHead>Fuel</TableHead>
                        <TableHead className="text-right">Liters</TableHead>
                        <TableHead className="text-right">Rate (NPR)</TableHead>
                        <TableHead className="text-right">Amount (NPR)</TableHead>
                        <TableHead>Invoice #</TableHead>
                        <TableHead>Status</TableHead>
                        <TableHead className="text-right">Balance Due (NPR)</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {slipsLoading ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 13 : 12} className="py-8 text-center text-muted-foreground">
                            Loading Vehicle Credit Slips...
                          </TableCell>
                        </TableRow>
                      ) : slipRows.length === 0 ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 13 : 12} className="py-8 text-center text-muted-foreground">
                            No credit slips match the selected filters.
                          </TableCell>
                        </TableRow>
                      ) : (
                        <>
                          {slipRows.map((row) => {
                            const statusLabel = formatSlipStatusLabel(row.invoiceStatus);
                            return (
                              <TableRow key={row.slipId}>
                                <TableCell className="text-xs whitespace-nowrap">
                                  <div className="font-medium">{row.dateBs} BS</div>
                                  <div className="text-muted-foreground">{row.dateAd}</div>
                                </TableCell>
                                {effectiveIncludeAllBranches && (
                                  <TableCell className="text-xs">{row.branchName ?? `#${row.branchId}`}</TableCell>
                                )}
                                <TableCell className="text-xs font-mono font-medium">
                                  {row.slipNumber}
                                </TableCell>
                                <TableCell className="text-xs font-mono">{row.shiftNumber}</TableCell>
                                <TableCell className="text-xs">
                                  <div className="font-medium">
                                    {row.customerName ?? `Customer #${row.customerId}`}
                                  </div>
                                  {row.customerCode && (
                                    <div className="text-muted-foreground">{row.customerCode}</div>
                                  )}
                                </TableCell>
                                <TableCell className="text-xs">
                                  <div className="font-medium">{row.vehicleNo}</div>
                                  {row.driverName && (
                                    <div className="text-muted-foreground">{row.driverName}</div>
                                  )}
                                </TableCell>
                                <TableCell className="text-xs">{row.fuelName ?? `#${row.fuelItemId}`}</TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtQty(row.liters)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtMoney(row.rateNpr)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs font-semibold">
                                  {fmtMoney(row.amountNpr)}
                                </TableCell>
                                <TableCell className="text-xs font-mono">
                                  {row.invoiceNumber ?? (row.invoiceId ? `#${row.invoiceId}` : "Pending")}
                                </TableCell>
                                <TableCell>
                                  <Badge variant={slipStatusBadgeVariant(statusLabel)}>
                                    {statusLabel}
                                  </Badge>
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs font-semibold">
                                  {fmtMoney(row.balanceDueNpr)}
                                </TableCell>
                              </TableRow>
                            );
                          })}
                          <TableRow className="bg-muted/50 font-bold border-t-2">
                            <TableCell colSpan={effectiveIncludeAllBranches ? 7 : 6} className="text-right text-xs">
                              Statement Totals ({slipRows.length} Slips):
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtQty(slipStatement?.totalLiters ?? 0)}
                            </TableCell>
                            <TableCell className="text-right text-xs text-muted-foreground">—</TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtMoney(slipStatement?.totalAmountNpr ?? 0)}
                            </TableCell>
                            <TableCell colSpan={2} className="text-right text-xs text-muted-foreground">
                              Paid: NPR {fmtMoney(slipStatement?.totalPaidNpr ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtMoney(slipStatement?.totalOutstandingNpr ?? 0)}
                            </TableCell>
                          </TableRow>
                        </>
                      )}
                    </TableBody>
                  </Table>
                </div>
              </CardContent>
            </Card>
          </TabsContent>

          <TabsContent value="sales-margin" className="space-y-4">
            <Card>
              <CardContent className="pt-5">
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-4 lg:grid-cols-6 items-end">
                  <div className="space-y-1.5">
                    <Label className="text-xs">From Date (BS / AD)</Label>
                    <NepaliDatePicker value={marginFromDate} onChange={setMarginFromDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">To Date (BS / AD)</Label>
                    <NepaliDatePicker value={marginToDate} onChange={setMarginToDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Fuel</Label>
                    <Select value={marginFuelId} onValueChange={setMarginFuelId}>
                      <SelectTrigger>
                        <SelectValue placeholder="All Fuels" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Fuels</SelectItem>
                        {fuelOptions.map((f) => (
                          <SelectItem key={f.id} value={String(f.id)}>
                            {f.name}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Underground Tank</Label>
                    <Select value={marginTankId} onValueChange={setMarginTankId}>
                      <SelectTrigger>
                        <SelectValue placeholder="All Tanks" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Tanks</SelectItem>
                        {tanks.map((t) => (
                          <SelectItem key={t.id} value={String(t.id)}>
                            {t.code} · {t.name}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="flex flex-col items-start sm:items-end justify-end gap-2">
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => refetchMargin()}
                      disabled={marginFetching}
                    >
                      <RefreshCw className={`mr-1.5 h-4 w-4 ${marginFetching ? "animate-spin" : ""}`} />
                      Refresh
                    </Button>
                    <Button
                      size="sm"
                      disabled={scopeMissing || isPrinting}
                      onClick={() => triggerPrint({ variant: "a4-landscape", delayMs: 80 })}
                    >
                      <Printer className="mr-1.5 h-4 w-4" />
                      Print Margin Summary (A4 Landscape)
                    </Button>
                  </div>
                </div>
              </CardContent>
            </Card>

            {/* Summary Strip */}
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Total Net Sales</div>
                  <div className="text-lg font-bold font-mono">
                    {fmtQty(marginTotals?.totalNetSalesL ?? 0)} L
                  </div>
                  <div className="text-xs text-muted-foreground">खुद बिक्री</div>
                  <div className="text-sm font-mono font-semibold">
                    NPR {fmtMoney(marginTotals?.totalRevenueNpr ?? 0)}
                  </div>
                </CardContent>
              </Card>
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Total COGS</div>
                  <div className="text-lg font-bold font-mono text-rose-600 dark:text-rose-400">
                    NPR {fmtMoney(marginTotals?.totalCogsNpr ?? 0)}
                  </div>
                  <div className="text-xs text-muted-foreground">बिक्री लागत</div>
                </CardContent>
              </Card>
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">Gross Margin</div>
                  <div className="text-lg font-bold font-mono text-emerald-600 dark:text-emerald-400">
                    NPR {fmtMoney(marginTotals?.totalGrossMarginNpr ?? 0)}
                  </div>
                  <div className="text-xs text-muted-foreground">कुल नाफा</div>
                  <div className="text-sm font-mono font-semibold">
                    {fmtPercent(marginTotals?.overallMarginPercent ?? 0)}
                  </div>
                </CardContent>
              </Card>
              <Card>
                <CardContent className="p-3.5">
                  <div className="text-xs text-muted-foreground">
                    Net Margin After Dip Variance
                  </div>
                  <div className="text-lg font-bold font-mono text-indigo-600 dark:text-indigo-400">
                    NPR {fmtMoney(marginTotals?.totalNetAdjustedMarginNpr ?? 0)}
                  </div>
                  <div className="text-xs text-muted-foreground">डिप घटबढ पछिको खुद नाफा</div>
                </CardContent>
              </Card>
            </div>

            <Card>
              <CardHeader className="pb-3">
                <CardTitle className="text-base">
                  Fuel-Wise Sales &amp; Margin Summary: {fmtDualDate(marginFromDate)} — {fmtDualDate(
                    marginToDate
                  )}
                </CardTitle>
              </CardHeader>
              <CardContent className="p-0">
                <div className="overflow-x-auto">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Fuel</TableHead>
                        {effectiveIncludeAllBranches && <TableHead>Branch</TableHead>}
                        <TableHead className="text-right">Gross</TableHead>
                        <TableHead className="text-right">Testing</TableHead>
                        <TableHead className="text-right">Net Sales</TableHead>
                        <TableHead className="text-right">Avg Sell Rate</TableHead>
                        <TableHead className="text-right">Revenue</TableHead>
                        <TableHead className="text-right">Avg Cost Rate</TableHead>
                        <TableHead className="text-right">COGS</TableHead>
                        <TableHead className="text-right">Gross Margin</TableHead>
                        <TableHead className="text-right">Margin %</TableHead>
                        <TableHead className="text-right">Dip Var</TableHead>
                        <TableHead className="text-right">Net Margin</TableHead>
                      </TableRow>
                      <TableRow>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          इन्धन
                        </TableHead>
                        {effectiveIncludeAllBranches && (
                          <TableHead className="text-right text-[11px] font-normal text-slate-500">
                            शाखा
                          </TableHead>
                        )}
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          कुल लि.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          टेस्टिङ लि.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          खुद बिक्री लि.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          बिक्री दर
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          कुल बिक्री रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          लागत दर
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          लागत रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          कुल नाफा रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          नाफा %
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          डिप घटबढ लि./रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          खुद नाफा रु.
                        </TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {marginLoading ? (
                        <TableRow>
                          <TableCell
                            colSpan={effectiveIncludeAllBranches ? 13 : 12}
                            className="py-8 text-center text-muted-foreground"
                          >
                            Loading Fuel-Wise Sales &amp; Margin Summary...
                          </TableCell>
                        </TableRow>
                      ) : marginRows.length === 0 ? (
                        <TableRow>
                          <TableCell
                            colSpan={effectiveIncludeAllBranches ? 13 : 12}
                            className="py-8 text-center text-muted-foreground"
                          >
                            No posted fuel sales found for the selected period and filters.
                          </TableCell>
                        </TableRow>
                      ) : (
                        <>
                          {marginRows.map((row) => {
                            const dipVarL = row.dipVarianceL ?? 0;
                            const dipVarNpr = row.dipVarianceNpr ?? 0;
                            const hasDip = row.dipVarianceL != null;
                            return (
                              <TableRow key={row.fuelItemId}>
                                <TableCell className="text-xs font-medium whitespace-nowrap">
                                  {row.fuelName}
                                </TableCell>
                                {effectiveIncludeAllBranches && (
                                  <TableCell className="text-xs">
                                    {/* branch name not in row; show fuel tank branch via tanks lookup */}
                                    {tanks.find((t) => t.fuelItemId === row.fuelItemId)?.branchName ??
                                      ""}
                                  </TableCell>
                                )}
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtQty(row.grossDispensedL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtQty(row.testingL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtQty(row.netSalesL)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  NPR {fmtMoney(row.avgSellingRateNpr)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtMoney(row.salesRevenueNpr)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  NPR {fmtMoney(row.avgCostRateNpr)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs">
                                  {fmtMoney(row.totalCogsNpr)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs font-semibold">
                                  {fmtMoney(row.grossMarginNpr)}
                                </TableCell>
                                <TableCell
                                  className={`text-right font-mono text-xs font-semibold ${
                                    row.marginPercent! >= 0
                                      ? "text-emerald-600 dark:text-emerald-400"
                                      : "text-rose-600 dark:text-rose-400"
                                  }`}
                                >
                                  {fmtPercent(row.marginPercent)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs font-semibold">
                                  {hasDip
                                    ? `${dipVarL >= 0 ? "+" : ""}${fmtQty(dipVarL)} L · NPR ${
                                        dipVarNpr >= 0 ? "+" : ""
                                      }${fmtMoney(dipVarNpr)}`
                                    : "—"}
                                </TableCell>
                                <TableCell className="text-right font-mono text-xs font-semibold">
                                  {fmtMoney(row.netAdjustedMarginNpr)}
                                </TableCell>
                              </TableRow>
                            );
                          })}
                          <TableRow className="bg-muted/50 font-bold border-t-2">
                            <TableCell
                              colSpan={effectiveIncludeAllBranches ? 2 : 1}
                              className="text-right text-xs"
                            >
                              Period Totals:
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtQty(marginTotals?.totalGrossL ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtQty(marginTotals?.totalTestingL ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtQty(marginTotals?.totalNetSalesL ?? 0)}
                            </TableCell>
                            <TableCell className="text-right text-xs text-muted-foreground">
                              —
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtMoney(marginTotals?.totalRevenueNpr ?? 0)}
                            </TableCell>
                            <TableCell className="text-right text-xs text-muted-foreground">
                              —
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs">
                              {fmtMoney(marginTotals?.totalCogsNpr ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs font-semibold">
                              {fmtMoney(marginTotals?.totalGrossMarginNpr ?? 0)}
                            </TableCell>
                            <TableCell
                              className="text-right font-mono text-xs font-semibold text-emerald-600 dark:text-emerald-400"
                            >
                              {fmtPercent(marginTotals?.overallMarginPercent ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs font-semibold">
                              {marginTotals?.totalDipVarianceL != null
                                ? `${marginTotals.totalDipVarianceL >= 0 ? "+" : ""}${fmtQty(
                                    marginTotals.totalDipVarianceL
                                  )} L · NPR ${
                                      marginTotals.totalDipVarianceNpr! >= 0 ? "+" : ""
                                    }${fmtMoney(marginTotals.totalDipVarianceNpr)}`
                                : "—"}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs font-semibold">
                              {fmtMoney(marginTotals?.totalNetAdjustedMarginNpr ?? 0)}
                            </TableCell>
                          </TableRow>
                        </>
                      )}
                    </TableBody>
                  </Table>
                </div>
              </CardContent>
            </Card>
          </TabsContent>

          <TabsContent value="attendant-cash-variance" className="space-y-4">
            <Card>
              <CardContent className="pt-5">
                <div className="grid grid-cols-1 gap-4 sm:grid-cols-4 items-end">
                  <div className="space-y-1.5">
                    <Label className="text-xs">From Date (BS / AD)</Label>
                    <NepaliDatePicker value={varianceFromDate} onChange={setVarianceFromDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">To Date (BS / AD)</Label>
                    <NepaliDatePicker value={varianceToDate} onChange={setVarianceToDate} />
                  </div>
                  <div className="space-y-1.5">
                    <Label className="text-xs">Attendant</Label>
                    <Select value={varianceAttendantId} onValueChange={setVarianceAttendantId}>
                      <SelectTrigger className="h-8 w-[220px] text-xs">
                        <SelectValue placeholder="All Attendants" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Attendants</SelectItem>
                        {attendantOptions.map((a) => (
                          <SelectItem key={String(a.id)} value={String(a.id)}>
                            {a.name} {a.id ? `(#${a.id})` : ""}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="flex flex-col items-start sm:items-end justify-end gap-2">
                    <div className="flex items-center gap-2 text-xs text-muted-foreground">
                      <FileSpreadsheet className="h-4 w-4 text-primary shrink-0" />
                      <span>{varianceReport?.shifts.length ?? 0} shifts</span>
                    </div>
                    <Button
                      size="sm"
                      disabled={scopeMissing || varianceFetching}
                      onClick={() => {
                        const headers = [
                          "Shift #",
                          "Shift Date BS",
                          "Shift Date AD",
                          "Shift",
                          "Attendant",
                          "Expected Cash (NPR)",
                          "Actual Cash Collected (NPR)",
                          "Digital/QR (NPR)",
                          "Credit Slips (NPR)",
                          "Cash Variance (NPR)",
                          "Status",
                          "Notes",
                        ];
                        const rows = varianceReport?.shifts.map((r) => [
                          r.shiftNumber,
                          r.shiftDateBs,
                          r.shiftDateAd,
                          r.shiftLabel,
                          r.attendantName ?? "",
                          String(r.expectedCash ?? 0),
                          String(r.actualCashCollected ?? 0),
                          String(r.digitalAmount ?? 0),
                          String(r.creditSlipAmount ?? 0),
                          String(r.cashVariance ?? 0),
                          r.varianceStatus,
                          r.notes ?? "",
                        ]) ?? [];
                        exportRowsToCsv({
                          headers,
                          rows,
                          filename: `Attendant_Cash_Variance_${varianceFromDate}_to_${varianceToDate}`,
                        });
                      }}
                    >
                      <FileSpreadsheet className="mr-1.5 h-4 w-4" />
                      Export Shift Detail CSV
                    </Button>
                    <Button
                      size="sm"
                      disabled={scopeMissing || isPrinting}
                      onClick={() => triggerPrint({ variant: "a4-landscape", delayMs: 80 })}
                    >
                      <Printer className="mr-1.5 h-4 w-4" />
                      Print Cash Variance Report (A4 Landscape)
                    </Button>
                  </div>
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardContent className="pt-5">
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-6">
                  <Card>
                    <CardContent className="p-3.5">
                      <div className="text-xs text-muted-foreground">Total Shifts</div>
                      <div className="text-lg font-bold font-mono">
                        {varianceReport?.totals.totalShifts ?? 0}
                      </div>
                    </CardContent>
                  </Card>
                  <Card>
                    <CardContent className="p-3.5">
                      <div className="text-xs text-muted-foreground">Total Expected Cash</div>
                      <div className="text-lg font-bold font-mono">
                        NPR {fmtMoney(varianceReport?.totals.totalExpectedCash ?? 0)}
                      </div>
                    </CardContent>
                  </Card>
                  <Card>
                    <CardContent className="p-3.5">
                      <div className="text-xs text-muted-foreground">Total Actual Cash</div>
                      <div className="text-lg font-bold font-mono">
                        NPR {fmtMoney(varianceReport?.totals.totalActualCash ?? 0)}
                      </div>
                    </CardContent>
                  </Card>
                  <Card>
                    <CardContent className="p-3.5">
                      <div className="text-xs text-muted-foreground">Total Short (घट)</div>
                      <div className="text-lg font-bold font-mono text-rose-600 dark:text-rose-400">
                        NPR {fmtMoney(varianceReport?.totals.totalShortAmount ?? 0)}
                      </div>
                    </CardContent>
                  </Card>
                  <Card>
                    <CardContent className="p-3.5">
                      <div className="text-xs text-muted-foreground">Total Over (बढेको)</div>
                      <div className="text-lg font-bold font-mono text-emerald-600 dark:text-emerald-400">
                        NPR {fmtMoney(varianceReport?.totals.totalOverAmount ?? 0)}
                      </div>
                    </CardContent>
                  </Card>
                  <Card>
                    <CardContent className="p-3.5">
                      <div className="text-xs text-muted-foreground">
                        Net Cash Variance (खुद घटबढ)
                      </div>
                      <div className={`text-lg font-bold font-mono ${varianceReport?.totals.netVariance ?? 0 < 0 ? "text-rose-600 dark:text-rose-400" : "text-emerald-600 dark:text-emerald-400"}`}>
                      </div>
                      <div className="text-sm font-mono font-semibold">
                        NPR {fmtMoney(varianceReport?.totals.netVariance ?? 0)}
                      </div>
                    </CardContent>
                  </Card>
                </div>
              </CardContent>
            </Card>

            {/* Attendant Summary Table */}
            <Card>
              <CardHeader className="pb-3">
                <CardTitle className="text-base">
                  Attendant Summary — {fmtDualDate(varianceFromDate)} to {fmtDualDate(
                    varianceToDate
                  )}
                </CardTitle>
              </CardHeader>
              <CardContent className="p-0">
                <div className="overflow-x-auto">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Attendant</TableHead>
                        {effectiveIncludeAllBranches && <TableHead>Branch</TableHead>}
                        <TableHead className="text-center">Shifts</TableHead>
                        <TableHead className="text-center">Short</TableHead>
                        <TableHead className="text-center">Over</TableHead>
                        <TableHead className="text-center">Balanced</TableHead>
                        <TableHead className="text-right">Expected Cash</TableHead>
                        <TableHead className="text-right">Actual Cash</TableHead>
                        <TableHead className="text-right">Total Short</TableHead>
                        <TableHead className="text-right">Total Over</TableHead>
                        <TableHead className="text-right">Net Variance</TableHead>
                      </TableRow>
                      <TableRow>
                        <TableHead className="text-left text-[11px] font-normal text-slate-500">
                          अटेन्डेन्ट
                        </TableHead>
                        {effectiveIncludeAllBranches && (
                          <TableHead className="text-left text-[11px] font-normal text-slate-500">
                            शाखा
                          </TableHead>
                        )}
                        <TableHead className="text-center text-[11px] font-normal text-slate-500">
                          शिफ्ट
                        </TableHead>
                        <TableHead className="text-center text-[11px] font-normal text-slate-500">
                          घट
                        </TableHead>
                        <TableHead className="text-center text-[11px] font-normal text-slate-500">
                          बढेको
                        </TableHead>
                        <TableHead className="text-center text-[11px] font-normal text-slate-500">
                          सन्तुलित
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          अपेक्षित नगद रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          वास्तविक नगद रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          कुल घट रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          कुल बढेको रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          खुद घटबढ रु.
                        </TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {varianceLoading ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 12 : 11} className="py-8 text-center text-muted-foreground">
                            Loading Attendant Cash Variance...
                          </TableCell>
                        </TableRow>
                      ) : varianceReport?.summaries.length === 0 ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 12 : 11} className="py-8 text-center text-muted-foreground">
                            No attendant cash shifts found for the selected period.
                          </TableCell>
                        </TableRow>
                      ) : (
                        <>
                          {varianceReport?.summaries.map((s) => {
                            const netSign = s.netVariance < 0 ? "-" : "+";
                            return (
                              <TableRow key={String(s.attendantId ?? "null") + s.attendantName}>
                                <TableCell className="font-mono font-semibold">
                                  {s.attendantName ?? "Unassigned"}
                                </TableCell>
                                {effectiveIncludeAllBranches && (
                                  <TableCell>{s.attendantId}</TableCell>
                                )}
                                <TableCell className="text-center font-mono">
                                  {s.shiftCount}
                                </TableCell>
                                <TableCell className="text-center font-mono text-rose-600 dark:text-rose-400">
                                  {s.shortShiftCount}
                                </TableCell>
                                <TableCell className="text-center font-mono text-emerald-600 dark:text-emerald-400">
                                  {s.overShiftCount}
                                </TableCell>
                                <TableCell className="text-center font-mono">
                                  {s.balancedShiftCount}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {fmtMoney(s.totalExpectedCash)}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {fmtMoney(s.totalActualCash)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-rose-600 dark:text-rose-400">
                                  {fmtMoney(s.totalShortAmount)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-emerald-600 dark:text-emerald-400">
                                  {fmtMoney(s.totalOverAmount)}
                                </TableCell>
                                <TableCell className="text-right font-mono font-bold">
                                  {netSign === "-" ? "-" : ""}NPR {fmtMoney(Math.abs(s.netVariance))}
                                </TableCell>
                              </TableRow>
                            );
                          })}
                          <TableRow className="bg-slate-50 font-bold">
                            <TableCell colSpan={effectiveIncludeAllBranches ? 2 : 1} className="text-right">
                              Period Totals:
                            </TableCell>
                            <TableCell className="text-center font-mono">
                              {varianceReport?.totals.totalShifts}
                            </TableCell>
                            <TableCell className="text-center font-mono"></TableCell>
                            <TableCell className="text-center font-mono"></TableCell>
                            <TableCell className="text-center font-mono"></TableCell>
                            <TableCell className="text-right font-mono">
                              {fmtMoney(varianceReport?.totals.totalExpectedCash ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {fmtMoney(varianceReport?.totals.totalActualCash ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-rose-600 dark:text-rose-400">
                              {fmtMoney(varianceReport?.totals.totalShortAmount ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-emerald-600 dark:text-emerald-400">
                              {fmtMoney(varianceReport?.totals.totalOverAmount ?? 0)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-bold">
                              {(varianceReport?.totals.netVariance ?? 0) < 0 ? "-" : ""}NPR {fmtMoney(
                                Math.abs(varianceReport?.totals.netVariance ?? 0)
                              )}
                            </TableCell>
                          </TableRow>
                        </>
                      )}
                    </TableBody>
                  </Table>
                </div>
              </CardContent>
            </Card>

            {/* Shift-Wise Detail Table */}
            <Card>
              <CardHeader className="pb-3">
                <CardTitle className="text-base">
                  Shift-Wise Cash Variance Detail — {fmtDualDate(varianceFromDate)} to {fmtDualDate(
                    varianceToDate
                  )}
                </CardTitle>
              </CardHeader>
              <CardContent className="p-0">
                <div className="overflow-x-auto">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Date BS / AD</TableHead>
                        {effectiveIncludeAllBranches && <TableHead>Branch</TableHead>}
                        <TableHead>Shift #</TableHead>
                        <TableHead>Shift</TableHead>
                        <TableHead>Attendant</TableHead>
                        <TableHead className="text-right">Expected Cash</TableHead>
                        <TableHead className="text-right">Actual Cash</TableHead>
                        <TableHead className="text-right">Digital/QR</TableHead>
                        <TableHead className="text-right">Credit Slips</TableHead>
                        <TableHead className="text-right">Variance</TableHead>
                        <TableHead className="text-center">Status</TableHead>
                        <TableHead>Notes</TableHead>
                      </TableRow>
                      <TableRow>
                        <TableHead className="text-left text-[11px] font-normal text-slate-500">
                          मिति BS / AD
                        </TableHead>
                        {effectiveIncludeAllBranches && (
                          <TableHead className="text-left text-[11px] font-normal text-slate-500">
                            शाखा
                          </TableHead>
                        )}
                        <TableHead className="text-left text-[11px] font-normal text-slate-500">
                          शिफ्ट नं.
                        </TableHead>
                        <TableHead className="text-left text-[11px] font-normal text-slate-500">
                          शिफ्ट
                        </TableHead>
                        <TableHead className="text-left text-[11px] font-normal text-slate-500">
                          अटेन्डेन्ट
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          अपेक्षित रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          संकलित नगद रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          डिजिटल/QR रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          कुप्पन रु.
                        </TableHead>
                        <TableHead className="text-right text-[11px] font-normal text-slate-500">
                          घटबढ रु.
                        </TableHead>
                        <TableHead className="text-center text-[11px] font-normal text-slate-500">
                          अवस्था
                        </TableHead>
                        <TableHead className="text-left text-[11px] font-normal text-slate-500">
                          कुराकानी
                        </TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {varianceLoading ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 13 : 12} className="py-8 text-center text-muted-foreground">
                            Loading Shift-Wise Variance Detail...
                          </TableCell>
                        </TableRow>
                      ) : varianceReport?.shifts.length === 0 ? (
                        <TableRow>
                          <TableCell colSpan={effectiveIncludeAllBranches ? 13 : 12} className="py-8 text-center text-muted-foreground">
                            No posted shift cash entries found for the selected period.
                          </TableCell>
                        </TableRow>
                      ) : (
                        <>
                          {varianceReport?.shifts.map((r) => {
                            const isShort = r.varianceStatus === "SHORT";
                            const isOver = r.varianceStatus === "OVER";
                            return (
                              <TableRow key={String(r.shiftId)}>
                                <TableCell className="font-mono whitespace-nowrap">
                                  {fmtDualDate(r.shiftDateAd, r.shiftDateBs)}
                                </TableCell>
                                {effectiveIncludeAllBranches && (
                                  <TableCell className="font-mono">{r.attendantId}</TableCell>
                                )}
                                <TableCell className="font-mono">{r.shiftNumber}</TableCell>
                                <TableCell className="font-mono">{r.shiftLabel}</TableCell>
                                <TableCell className="font-mono">{r.attendantName ?? "Unassigned"}</TableCell>
                                <TableCell className="text-right font-mono">
                                  {fmtMoney(r.expectedCash)}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {fmtMoney(r.actualCashCollected)}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {fmtMoney(r.digitalAmount)}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {fmtMoney(r.creditSlipAmount)}
                                </TableCell>
                                <TableCell className={`text-right font-mono font-bold ${isShort ? "text-rose-600 dark:text-rose-400" : isOver ? "text-emerald-600 dark:text-emerald-400" : "text-slate-600"}`}>
                                  {r.cashVariance < 0 ? "-" : "+"} {fmtMoney(Math.abs(r.cashVariance))}
                                </TableCell>
                                <TableCell className="text-center font-mono font-semibold">
                                  <Badge variant={isShort ? "destructive" : isOver ? "default" : "secondary"} className="text-xs">
                                    {r.varianceStatus}
                                  </Badge>
                                </TableCell>
                                <TableCell className="font-mono text-xs text-muted-foreground">
                                  {r.notes ?? "—"}
                                </TableCell>
                              </TableRow>
                            );
                          })}
                        </>
                      )}
                    </TableBody>
                  </Table>
                </div>
              </CardContent>
            </Card>
          </TabsContent>

        </Tabs>
      )}

      <PrintPortal variant="a4-landscape" enabled={!scopeMissing}>
        {activeTab === "dsr" ? (
          <div className="space-y-4 text-xs text-black bg-white">
            <PrintDocumentHeader
              company={printCtx.company}
              municipalityName={printCtx.municipalityName}
              districtName={printCtx.districtName}
              fiscalYear={selectedFy?.name ?? printCtx.fiscalYearName}
              documentTitle="Daily Stock Register (DSR) & Dip Variance Report"
              documentSubtitle={`Fuel Inventory · ${
                effectiveIncludeAllBranches ? "All Branches (Consolidated)" : activeBranchName ?? "Active Branch"
              }`}
              primaryColor={invoiceSettings?.primaryColor}
              logoUrl={invoiceSettings?.logoUrl}
            />

            <div className="flex flex-wrap justify-between gap-4 rounded border border-slate-400 bg-slate-50 px-3 py-1.5 text-[11px]">
              <div>
                <span className="font-semibold">Period:</span> {fmtDualDate(dsrFromDate)} to {fmtDualDate(dsrToDate)}
              </div>
              <div>
                <span className="font-semibold">Tank Filter:</span> {selectedTankLabel}
              </div>
            </div>

            <table className="w-full border-collapse border border-slate-400 text-[10px]">
              <thead>
                <tr className="bg-slate-100 font-semibold">
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Date (BS / AD)</th>
                  {effectiveIncludeAllBranches && (
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Branch</th>
                  )}
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Tank</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Fuel</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Opening (L)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Receipts (L)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Net Sales (L)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Closing Book (L)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Dip (mm)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Physical Dip (L)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Water (mm)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Variance (L)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Variance (NPR)</th>
                </tr>
              </thead>
              <tbody>
                {visibleDsrRows.length === 0 ? (
                  <tr>
                    <td colSpan={effectiveIncludeAllBranches ? 13 : 12} className="border border-slate-400 px-2 py-3 text-center">
                      No DSR entries found for this period.
                    </td>
                  </tr>
                ) : (
                  <>
                    {visibleDsrRows.map((row) => (
                      <tr key={`print-dsr-${row.dateAd}-${row.tankId}`}>
                        <td className="border border-slate-400 px-1.5 py-1 whitespace-nowrap">
                          {row.dateBs} BS ({row.dateAd})
                        </td>
                        {effectiveIncludeAllBranches && (
                          <td className="border border-slate-400 px-1.5 py-1">
                            {row.branchName ?? `#${row.branchId}`}
                          </td>
                        )}
                        <td className="border border-slate-400 px-1.5 py-1">
                          {row.tankCode} · {row.tankName}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1">
                          {row.fuelName ?? `#${row.fuelItemId}`}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {fmtQty(row.openingBookStockL)}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {fmtQty(row.receiptsL)}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {fmtQty(row.netSalesL)}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                          {fmtQty(row.closingBookStockL)}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {row.dipMm != null ? fmtQty(row.dipMm, 2) : "—"}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {fmtQty(row.physicalDipL)}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {row.waterLevelMm != null ? fmtQty(row.waterLevelMm, 2) : "—"}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                          {row.varianceL != null
                            ? `${row.varianceL > 0 ? "+" : ""}${fmtQty(row.varianceL)}`
                            : "—"}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                          {row.varianceAmountNpr != null
                            ? `${row.varianceAmountNpr > 0 ? "+" : ""}${fmtMoney(row.varianceAmountNpr)}`
                            : "—"}
                        </td>
                      </tr>
                    ))}
                    <tr className="bg-slate-100 font-bold">
                      <td colSpan={effectiveIncludeAllBranches ? 5 : 4} className="border border-slate-400 px-1.5 py-1 text-right">
                        Period Totals:
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtQty(dsrTotals.receipts)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtQty(dsrTotals.netSales)}
                      </td>
                      <td colSpan={4} className="border border-slate-400 px-1.5 py-1 text-right">
                        —
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {dsrTotals.hasVariance
                          ? `${dsrTotals.varianceL > 0 ? "+" : ""}${fmtQty(dsrTotals.varianceL)}`
                          : "—"}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {dsrTotals.hasVariance
                          ? `${dsrTotals.varianceAmt > 0 ? "+" : ""}${fmtMoney(dsrTotals.varianceAmt)}`
                          : "—"}
                      </td>
                    </tr>
                  </>
                )}
              </tbody>
            </table>

            <PrintSignatureBlock
              signatories={[
                { label: "Prepared By", nepaliLabel: "तयार गर्ने" },
                { label: "Station Manager", nepaliLabel: "स्टेशन म्यानेजर" },
                { label: "Owner / Authorized Signatory", nepaliLabel: "अख्तियार प्राप्त दस्तखत" },
              ]}
            />
          </div>
        ) : activeTab === "credit-slips" ? (
          <div className="space-y-4 text-xs text-black bg-white">
            <PrintDocumentHeader
              company={printCtx.company}
              municipalityName={printCtx.municipalityName}
              districtName={printCtx.districtName}
              fiscalYear={selectedFy?.name ?? printCtx.fiscalYearName}
              documentTitle="Vehicle-Wise Credit Slip Statement (कुप्पन विवरण)"
              documentSubtitle={`Fleet Credit Ledger · ${
                effectiveIncludeAllBranches ? "All Branches (Consolidated)" : activeBranchName ?? "Active Branch"
              }`}
              primaryColor={invoiceSettings?.primaryColor}
              logoUrl={invoiceSettings?.logoUrl}
            />

            <div className="flex flex-wrap justify-between gap-4 rounded border border-slate-400 bg-slate-50 px-3 py-1.5 text-[11px]">
              <div>
                <span className="font-semibold">Customer:</span> {selectedCustomerLabel}
              </div>
              <div>
                <span className="font-semibold">Period:</span> {fmtDualDate(slipFromDate)} to {fmtDualDate(slipToDate)}
              </div>
              <div>
                <span className="font-semibold">Filters:</span> {selectedFuelLabel} · Status: {selectedStatus}
                {vehicleSearch.trim() ? ` · Vehicle: "${vehicleSearch.trim()}"` : ""}
              </div>
            </div>

            <div className="grid grid-cols-5 gap-2 rounded border border-slate-400 p-2 text-[11px]">
              <div>
                <div className="text-slate-600">Total Slips</div>
                <div className="font-mono font-bold">{slipRows.length}</div>
              </div>
              <div>
                <div className="text-slate-600">Total Liters</div>
                <div className="font-mono font-bold">{fmtQty(slipStatement?.totalLiters ?? 0)} L</div>
              </div>
              <div>
                <div className="text-slate-600">Total Amount</div>
                <div className="font-mono font-bold">NPR {fmtMoney(slipStatement?.totalAmountNpr ?? 0)}</div>
              </div>
              <div>
                <div className="text-slate-600">Paid</div>
                <div className="font-mono font-bold">NPR {fmtMoney(slipStatement?.totalPaidNpr ?? 0)}</div>
              </div>
              <div>
                <div className="text-slate-600">Outstanding Due</div>
                <div className="font-mono font-bold">NPR {fmtMoney(slipStatement?.totalOutstandingNpr ?? 0)}</div>
              </div>
            </div>

            <table className="w-full border-collapse border border-slate-400 text-[10px]">
              <thead>
                <tr className="bg-slate-100 font-semibold">
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Date (BS / AD)</th>
                  {effectiveIncludeAllBranches && (
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Branch</th>
                  )}
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Slip #</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Shift #</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Customer</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Vehicle No.</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Fuel</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Liters</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Rate (NPR)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Amount (NPR)</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-left">Invoice #</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-center">Status</th>
                  <th className="border border-slate-400 px-1.5 py-1 text-right">Balance Due (NPR)</th>
                </tr>
              </thead>
              <tbody>
                {slipRows.length === 0 ? (
                  <tr>
                    <td colSpan={effectiveIncludeAllBranches ? 13 : 12} className="border border-slate-400 px-2 py-3 text-center">
                      No credit slips match the selected filters.
                    </td>
                  </tr>
                ) : (
                  <>
                    {slipRows.map((row) => {
                      const statusLabel = formatSlipStatusLabel(row.invoiceStatus);
                      return (
                        <tr key={`print-slip-${row.slipId}`}>
                          <td className="border border-slate-400 px-1.5 py-1 whitespace-nowrap">
                            {row.dateBs} BS ({row.dateAd})
                          </td>
                          {effectiveIncludeAllBranches && (
                            <td className="border border-slate-400 px-1.5 py-1">
                              {row.branchName ?? `#${row.branchId}`}
                            </td>
                          )}
                          <td className="border border-slate-400 px-1.5 py-1 font-mono">
                            {row.slipNumber}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1 font-mono">
                            {row.shiftNumber}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1">
                            {row.customerName ?? `Customer #${row.customerId}`}
                            {row.customerCode ? ` (${row.customerCode})` : ""}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1">
                            {row.vehicleNo}
                            {row.driverName ? ` · ${row.driverName}` : ""}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1">
                            {row.fuelName ?? `#${row.fuelItemId}`}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                            {fmtQty(row.liters)}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                            {fmtMoney(row.rateNpr)}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                            {fmtMoney(row.amountNpr)}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1 font-mono">
                            {row.invoiceNumber ?? (row.invoiceId ? `#${row.invoiceId}` : "Pending")}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1 text-center font-semibold">
                            {statusLabel}
                          </td>
                          <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                            {fmtMoney(row.balanceDueNpr)}
                          </td>
                        </tr>
                      );
                    })}
                    <tr className="bg-slate-100 font-bold">
                      <td colSpan={effectiveIncludeAllBranches ? 7 : 6} className="border border-slate-400 px-1.5 py-1 text-right">
                        Totals ({slipRows.length} Slips):
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtQty(slipStatement?.totalLiters ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right">—</td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtMoney(slipStatement?.totalAmountNpr ?? 0)}
                      </td>
                      <td colSpan={2} className="border border-slate-400 px-1.5 py-1 text-right">
                        Paid: NPR {fmtMoney(slipStatement?.totalPaidNpr ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtMoney(slipStatement?.totalOutstandingNpr ?? 0)}
                      </td>
                    </tr>
                  </>
                )}
              </tbody>
            </table>

            <PrintSignatureBlock
              signatories={[
                { label: "Prepared By", nepaliLabel: "तयार गर्ने" },
                { label: "Verified By", nepaliLabel: "जाँच गर्ने" },
                { label: "Customer / Receiver Signature", nepaliLabel: "ग्राहक / बुझिलिनेको दस्तखत" },
              ]}
            />
          </div>
        ) : activeTab === "sales-margin" ? (
          <div className="space-y-4 text-xs text-black bg-white">
            <PrintDocumentHeader
              company={printCtx.company}
              municipalityName={printCtx.municipalityName}
              districtName={printCtx.districtName}
              fiscalYear={selectedFy?.name ?? printCtx.fiscalYearName}
              documentTitle="Fuel-Wise Sales &amp; Margin Summary (इन्धन बिक्री तथा नाफा विवरण)"
              documentSubtitle={`Fuel Margin Analysis · ${
                effectiveIncludeAllBranches ? "All Branches (Consolidated)" : activeBranchName ?? "Active Branch"
              }`}
              primaryColor={invoiceSettings?.primaryColor}
              logoUrl={invoiceSettings?.logoUrl}
            />

            <div className="flex flex-wrap justify-between gap-4 rounded border border-slate-400 bg-slate-50 px-3 py-1.5 text-[11px]">
              <div>
                <span className="font-semibold">Fiscal Year:</span>{" "}
                {selectedFy?.name ?? printCtx.fiscalYearName ?? "Active FY"}
              </div>
              <div>
                <span className="font-semibold">Branch:</span>{" "}
                {effectiveIncludeAllBranches
                  ? "All Branches (Consolidated)"
                  : activeBranchName ?? "Active Branch"}
              </div>
              <div>
                <span className="font-semibold">Period:</span> {fmtDualDate(marginFromDate)} to{" "}
                {fmtDualDate(marginToDate)}
              </div>
              <div>
                <span className="font-semibold">Fuel:</span> {marginFuelLabel}
              </div>
              <div>
                <span className="font-semibold">Tank:</span> {marginTankLabel}
              </div>
            </div>

            <div className="grid grid-cols-4 gap-2 rounded border border-slate-400 p-2 text-[11px]">
              <div>
                <div className="text-slate-600">Net Sales (L)</div>
                <div className="font-mono font-bold">
                  {fmtQty(marginTotals?.totalNetSalesL ?? 0)}
                </div>
              </div>
              <div>
                <div className="text-slate-600">Revenue (NPR)</div>
                <div className="font-mono font-bold">
                  NPR {fmtMoney(marginTotals?.totalRevenueNpr ?? 0)}
                </div>
              </div>
              <div>
                <div className="text-slate-600">COGS (NPR)</div>
                <div className="font-mono font-bold text-rose-600 dark:text-rose-400">
                  NPR {fmtMoney(marginTotals?.totalCogsNpr ?? 0)}
                </div>
              </div>
              <div>
                <div className="text-slate-600">Net Margin (NPR)</div>
                <div className="font-mono font-bold text-indigo-600 dark:text-indigo-400">
                  NPR {fmtMoney(marginTotals?.totalNetAdjustedMarginNpr ?? 0)}
                </div>
              </div>
            </div>

            <table className="w-full border-collapse border border-slate-400 text-[9px]">
              <thead>
                <tr className="bg-slate-100 font-semibold">
                  <th className="border border-slate-400 px-1 py-1 text-left">Fuel</th>
                  {effectiveIncludeAllBranches && (
                    <th className="border border-slate-400 px-1 py-1 text-left">Branch</th>
                  )}
                  <th className="border border-slate-400 px-1 py-1 text-right">Gross (L)</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Testing (L)</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Net Sales (L)</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Avg Sell Rate</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Revenue</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Avg Cost Rate</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">COGS</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Gross Margin</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Margin %</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Dip Var</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Net Margin</th>
                </tr>
                <tr className="bg-slate-100 text-[9px] font-normal text-slate-500">
                  <th className="border border-slate-400 px-1 py-1 text-right">इन्धन</th>
                  {effectiveIncludeAllBranches && (
                    <th className="border border-slate-400 px-1 py-1 text-right">शाखा</th>
                  )}
                  <th className="border border-slate-400 px-1 py-1 text-right">कुल लि.</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">टेस्टिङ लि.</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">खुद बिक्री लि.</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">बिक्री दर</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">कुल बिक्री रु.</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">लागत दर</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">लागत रु.</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">कुल नाफा रु.</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">नाफा %</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">डिप घटबढ लि./रु.</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">खुद नाफा रु.</th>
                </tr>
              </thead>
              <tbody>
                {marginRows.length === 0 ? (
                  <tr>
                    <td
                      colSpan={effectiveIncludeAllBranches ? 13 : 12}
                      className="border border-slate-400 px-2 py-3 text-center"
                    >
                      No posted fuel sales found for the selected period.
                    </td>
                  </tr>
                ) : (
                  <>
                    {marginRows.map((row) => {
                      const dipVarL = row.dipVarianceL ?? 0;
                      const dipVarNpr = row.dipVarianceNpr ?? 0;
                      const hasDip = row.dipVarianceL != null;
                      return (
                        <tr key={row.fuelItemId}>
                          <td className="border border-slate-400 px-1 py-1 font-mono">
                            {row.fuelName}
                          </td>
                          {effectiveIncludeAllBranches && (
                            <td className="border border-slate-400 px-1 py-1 font-mono">
                              {tanks.find((t) => t.fuelItemId === row.fuelItemId)?.branchName ?? ""}
                            </td>
                          )}
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                            {fmtQty(row.grossDispensedL)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                            {fmtQty(row.testingL)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                            {fmtQty(row.netSalesL)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                            {fmtMoney(row.avgSellingRateNpr)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                            {fmtMoney(row.salesRevenueNpr)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                            {fmtMoney(row.avgCostRateNpr)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                            {fmtMoney(row.totalCogsNpr)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                            {fmtMoney(row.grossMarginNpr)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                            {fmtPercent(row.marginPercent)}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                            {hasDip
                              ? `${dipVarL >= 0 ? "+" : ""}${fmtQty(dipVarL)} L · NPR ${
                                  dipVarNpr >= 0 ? "+" : ""
                                }${fmtMoney(dipVarNpr)}`
                              : "—"}
                          </td>
                          <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                            {fmtMoney(row.netAdjustedMarginNpr)}
                          </td>
                        </tr>
                      );
                    })}
                    <tr className="bg-slate-100 font-bold">
                      <td
                        colSpan={effectiveIncludeAllBranches ? 2 : 1}
                        className="border border-slate-400 px-1 py-1 text-right"
                      >
                        Period Totals:
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtQty(marginTotals?.totalGrossL ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtQty(marginTotals?.totalTestingL ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtQty(marginTotals?.totalNetSalesL ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        —
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtMoney(marginTotals?.totalRevenueNpr ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        —
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtMoney(marginTotals?.totalCogsNpr ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                        {fmtMoney(marginTotals?.totalGrossMarginNpr ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                        {fmtPercent(marginTotals?.overallMarginPercent ?? 0)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                        {marginTotals?.totalDipVarianceL != null
                          ? `${marginTotals.totalDipVarianceL >= 0 ? "+" : ""}${fmtQty(
                              marginTotals.totalDipVarianceL
                            )} L · NPR ${
                                marginTotals.totalDipVarianceNpr! >= 0 ? "+" : ""
                              }${fmtMoney(marginTotals.totalDipVarianceNpr)}`
                          : "—"}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono font-semibold">
                        {fmtMoney(marginTotals?.totalNetAdjustedMarginNpr ?? 0)}
                      </td>
                    </tr>
                  </>
                )}
              </tbody>
            </table>

            <PrintSignatureBlock
              signatories={[
                { label: "Prepared By", nepaliLabel: "तयार गर्ने" },
                { label: "Verified By", nepaliLabel: "जाँच गर्ने" },
                { label: "Owner / Manager", nepaliLabel: "मालिक / प्रबन्धक" },
              ]}
            />
          </div>
        ) : (
          <div className="space-y-4 text-xs text-black bg-white">
            <PrintDocumentHeader
              company={printCtx.company}
              municipalityName={printCtx.municipalityName}
              districtName={printCtx.districtName}
              fiscalYear={selectedFy?.name ?? printCtx.fiscalYearName}
              documentTitle="Attendant Cash Variance Report (नगद घटबढ विवरण)"
              documentSubtitle={`Shift-Wise Cash Variance · ${
                effectiveIncludeAllBranches ? "All Branches (Consolidated)" : activeBranchName ?? "Active Branch"
              }`}
              primaryColor={invoiceSettings?.primaryColor}
              logoUrl={invoiceSettings?.logoUrl}
            />

            <div className="flex flex-wrap justify-between gap-4 rounded border border-slate-400 bg-slate-50 px-3 py-1.5 text-[11px]">
              <div>
                <span className="font-semibold">Period:</span> {fmtDualDate(varianceFromDate)} to{" "}
                {fmtDualDate(varianceToDate)}
              </div>
              <div>
                <span className="font-semibold">Attendant:</span>{" "}
                {varianceAttendantId === "ALL" ? "All Attendants" : varianceAttendantId}
              </div>
              <div>
                <span className="font-semibold">Branch:</span>{" "}
                {effectiveIncludeAllBranches
                  ? "All Branches (Consolidated)"
                  : activeBranchName ?? "Active Branch"}
              </div>
            </div>

            <div className="grid grid-cols-4 gap-2 rounded border border-slate-400 p-2 text-[11px]">
              <div>
                <div className="text-slate-600">Total Shifts</div>
                <div className="font-mono font-bold">
                  {varianceReport?.totals.totalShifts ?? 0}
                </div>
              </div>
              <div>
                <div className="text-slate-600">Expected Cash</div>
                <div className="font-mono font-bold">
                  NPR {fmtMoney(varianceReport?.totals.totalExpectedCash ?? 0)}
                </div>
              </div>
              <div>
                <div className="text-slate-600">Actual Cash</div>
                <div className="font-mono font-bold">
                  NPR {fmtMoney(varianceReport?.totals.totalActualCash ?? 0)}
                </div>
              </div>
              <div>
                <div className="text-slate-600">Net Variance</div>
                <div className={`font-mono font-bold ${varianceReport?.totals.netVariance ?? 0 < 0 ? "text-rose-600 dark:text-rose-400" : "text-emerald-600 dark:text-emerald-400"}`}>
                </div>
                <div className="text-sm font-mono font-semibold">
                  NPR {fmtMoney(varianceReport?.totals.netVariance ?? 0)}
                </div>
              </div>
            </div>

            <table className="w-full border-collapse border border-slate-400 text-[9px]">
              <thead>
                <tr className="bg-slate-100 font-semibold">
                  <th className="border border-slate-400 px-1 py-1 text-left">Shift #</th>
                  <th className="border border-slate-400 px-1 py-1 text-left">Date (BS / AD)</th>
                  {effectiveIncludeAllBranches && (
                    <th className="border border-slate-400 px-1 py-1 text-left">Branch</th>
                  )}
                  <th className="border border-slate-400 px-1 py-1 text-left">Shift</th>
                  <th className="border border-slate-400 px-1 py-1 text-left">Attendant</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Expected</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Actual</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Digital</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Credit Slips</th>
                  <th className="border border-slate-400 px-1 py-1 text-right">Variance</th>
                  <th className="border border-slate-400 px-1 py-1 text-center">Status</th>
                </tr>
              </thead>
              <tbody>
                {varianceReport?.shifts.map((r) => {
                  const isShort = r.varianceStatus === "SHORT";
                  const isOver = r.varianceStatus === "OVER";
                  return (
                    <tr key={String(r.shiftId)}>
                      <td className="border border-slate-400 px-1 py-1 font-mono">
                        {r.shiftNumber}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 font-mono whitespace-nowrap">
                        {fmtDualDate(r.shiftDateAd, r.shiftDateBs)}
                      </td>
                      {effectiveIncludeAllBranches && (
                        <td className="border border-slate-400 px-1 py-1 font-mono">
                          {r.attendantId}
                        </td>
                      )}
                      <td className="border border-slate-400 px-1 py-1 font-mono">
                        {r.shiftLabel}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 font-mono">
                        {r.attendantName ?? "Unknown"}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtMoney(r.expectedCash)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtMoney(r.actualCashCollected)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtMoney(r.digitalAmount)}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                        {fmtMoney(r.creditSlipAmount)}
                      </td>
                      <td className={`border border-slate-400 px-1 py-1 text-right font-mono font-bold ${isShort ? "text-rose-600 dark:text-rose-400" : isOver ? "text-emerald-600 dark:text-emerald-400" : "text-slate-600"}`}>
                        {r.cashVariance < 0 ? "-" : "+"} {fmtMoney(Math.abs(r.cashVariance))}
                      </td>
                      <td className="border border-slate-400 px-1 py-1 text-center font-mono text-xs">
                        {r.varianceStatus}
                      </td>
                    </tr>
                  );
                })}
                <tr className="bg-slate-100 font-bold">
                  <td colSpan={effectiveIncludeAllBranches ? 5 : 4} className="border border-slate-400 px-1 py-1 text-right">
                    Period Totals:
                  </td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono"></td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono"></td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono"></td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                    {fmtMoney(varianceReport?.totals.totalExpectedCash ?? 0)}
                  </td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                    {fmtMoney(varianceReport?.totals.totalActualCash ?? 0)}
                  </td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono"></td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono"></td>
                  <td className="border border-slate-400 px-1 py-1 text-right font-mono">
                    {fmtMoney(varianceReport?.totals.netVariance ?? 0)}
                  </td>
                  <td className="border border-slate-400 px-1 py-1 text-center"></td>
                </tr>
              </tbody>
            </table>

            <PrintSignatureBlock
              signatories={[
                { label: "Prepared By", nepaliLabel: "तयार गर्ने" },
                { label: "Station Manager", nepaliLabel: "स्टेशन म्यानेजर" },
                { label: "Owner / Authorized Signatory", nepaliLabel: "अख्तियार प्राप्त दस्तखत" },
              ]}
            />
          </div>
        )}
        {invoiceSettings?.footerMessage && (
          <div className="text-[10px] text-center text-slate-600 pt-2 mt-2 border-t border-slate-300">
            {invoiceSettings.footerMessage}
          </div>
        )}
      </PrintPortal>
    </div>
  );
}
