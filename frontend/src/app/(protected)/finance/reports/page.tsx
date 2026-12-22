"use client";

import * as React from "react";
import {
  Scale,
  Printer,
  CheckCircle2,
  AlertTriangle,
  Wallet,
  ArrowUpRight,
  ArrowDownRight,
  Download,
  Building2,
  Coins,
} from "lucide-react";
import {
  useGetTrialBalanceQuery,
  useGetProfitLossQuery,
  useGetBalanceSheetQuery,
  useGetCashFlowStatementQuery,
  ROOT_TYPE_LABELS,
} from "@/services/finance.service";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { useAppSelector } from "@/store/hooks";
import { ReportErrorBanner } from "@/components/common/branch-scope-status";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { safeAdToBs, todayISO, formatBs } from "@/lib/nepali-date";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

function ReportLoadingSkeleton({ label }: { label: string }) {
  return (
    <div role="status" aria-label={"Loading " + label} className="space-y-3 animate-pulse">
      <div className="h-16 rounded-lg bg-muted" />
      <div className="h-72 rounded-lg bg-muted" />
    </div>
  );
}

export default function FinancialReportsPage() {
  const [activeTab, setActiveTab] = React.useState("trial-balance");
  const selectedCompany = useSelectedCompany();
  const selectedFiscalYear = useSelectedFiscalYear();
  const companyId = selectedCompany?.id ?? null;
  const { data: fiscalYears = [], isLoading: fiscalYearsLoading } = useGetCompanyFiscalYearsQuery(companyId ?? 0, { skip: !companyId });
  const fiscalYear = fiscalYears.find((year) => year.id === selectedFiscalYear?.id)
    ?? fiscalYears.find((year) => year.active)
    ?? null;
  const fiscalYearId = fiscalYear?.id ?? null;
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const [branchScope, setBranchScope] = React.useState<"active" | "consolidated">(activeBranchId ? "active" : "consolidated");
  const effectiveBranchScope = activeBranchId ? branchScope : "consolidated";

  React.useEffect(() => {
    setBranchScope(activeBranchId ? "active" : "consolidated");
  }, [activeBranchId]);

  React.useEffect(() => {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      const tab = params.get("tab");
      if (tab && ["trial-balance", "profit-loss", "balance-sheet", "cash-flow"].includes(tab)) {
        setActiveTab(tab);
      }
    }
  }, []);

  // Date fields are AD strings; NepaliDatePicker presents the BS equivalent.
  const [asOfDate, setAsOfDate] = React.useState<string>(() => todayISO());
  const [fromDate, setFromDate] = React.useState<string>(() => todayISO());
  const [toDate, setToDate] = React.useState<string>(() => todayISO());
  const dateDefaultsForFiscalYear = React.useRef<number | null>(null);

  React.useEffect(() => {
    if (!fiscalYearId || !fiscalYear?.startDateAd || !fiscalYear.endDateAd || dateDefaultsForFiscalYear.current === fiscalYearId) return;
    const today = todayISO();
    const defaultEnd = today < fiscalYear.startDateAd ? fiscalYear.startDateAd : today > fiscalYear.endDateAd ? fiscalYear.endDateAd : today;
    setFromDate(fiscalYear.startDateAd);
    setAsOfDate(defaultEnd);
    setToDate(defaultEnd);
    dateDefaultsForFiscalYear.current = fiscalYearId;
  }, [fiscalYearId, fiscalYear?.startDateAd, fiscalYear?.endDateAd]);

  const branchParams = effectiveBranchScope === "consolidated"
    ? { consolidated: true as const }
    : { branchId: activeBranchId ?? undefined, consolidated: false as const };
  const reportScopeReady = Boolean(companyId && fiscalYearId && fiscalYear?.startDateAd && fiscalYear.endDateAd);

  const isAsOfDateOutsideFiscalYear = Boolean(fiscalYear?.startDateAd && fiscalYear.endDateAd && (
    asOfDate < fiscalYear.startDateAd || asOfDate > fiscalYear.endDateAd
  ));
  const isRangeOutsideFiscalYear = Boolean(fiscalYear?.startDateAd && fiscalYear.endDateAd && (
    fromDate < fiscalYear.startDateAd || fromDate > fiscalYear.endDateAd ||
    toDate < fiscalYear.startDateAd || toDate > fiscalYear.endDateAd
  ));
  const isDateRangeInvalid = React.useMemo(() => {
    return Boolean(fromDate && toDate && (fromDate > toDate || isRangeOutsideFiscalYear));
  }, [fromDate, toDate, isRangeOutsideFiscalYear]);

  // Queries
  const reportParams = { companyId: companyId ?? 0, fiscalYearId: fiscalYearId ?? 0, ...branchParams };
  const { data: tb, isLoading: isTbLoading, isError: isTbError, error: tbError, refetch: refetchTb } = useGetTrialBalanceQuery(
    { ...reportParams, asOfDate },
    { skip: activeTab !== "trial-balance" || !reportScopeReady || !asOfDate || isAsOfDateOutsideFiscalYear }
  );

  const { data: pl, isLoading: isPlLoading, isError: isPlError, error: plError, refetch: refetchPl } = useGetProfitLossQuery(
    { ...reportParams, fromDate, toDate },
    { skip: activeTab !== "profit-loss" || !reportScopeReady || isDateRangeInvalid || !fromDate || !toDate }
  );

  const { data: bs, isLoading: isBsLoading, isError: isBsError, error: bsError, refetch: refetchBs } = useGetBalanceSheetQuery(
    { ...reportParams, asOfDate },
    { skip: activeTab !== "balance-sheet" || !reportScopeReady || !asOfDate || isAsOfDateOutsideFiscalYear }
  );

  const { data: cf, isLoading: isCfLoading, isError: isCfError, error: cfError, refetch: refetchCf } = useGetCashFlowStatementQuery(
    { ...reportParams, fromDate, toDate },
    { skip: activeTab !== "cash-flow" || !reportScopeReady || isDateRangeInvalid || !fromDate || !toDate }
  );

  const asOfDateBs = React.useMemo(() => {
    const b = safeAdToBs(asOfDate);
    return b ? formatBs(b) : "";
  }, [asOfDate]);

  const fromDateBs = React.useMemo(() => {
    const b = safeAdToBs(fromDate);
    return b ? formatBs(b) : "";
  }, [fromDate]);

  const toDateBs = React.useMemo(() => {
    const b = safeAdToBs(toDate);
    return b ? formatBs(b) : "";
  }, [toDate]);

  const setReportPeriod = (start: string, end: string) => {
    setFromDate(start);
    setToDate(end);
    setAsOfDate(end);
  };

  const setQuarter = (quarter: number) => {
    if (!fiscalYear?.startDateAd || !fiscalYear.endDateAd) return;
    const start = new Date(fiscalYear.startDateAd + "T00:00:00Z");
    start.setUTCMonth(start.getUTCMonth() + (quarter - 1) * 3);
    const next = new Date(start);
    next.setUTCMonth(next.getUTCMonth() + 3);
    next.setUTCDate(next.getUTCDate() - 1);
    const startIso = start.toISOString().slice(0, 10);
    const nextIso = next.toISOString().slice(0, 10);
    setReportPeriod(startIso, nextIso > fiscalYear.endDateAd ? fiscalYear.endDateAd : nextIso);
  };

  const setCurrentBsMonth = () => {
    if (!fiscalYear?.startDateAd || !fiscalYear.endDateAd) return;
    const target = safeAdToBs(toDate) ?? safeAdToBs(todayISO());
    if (!target) return;
    let first: string | null = null;
    let last: string | null = null;
    const cursor = new Date(fiscalYear.startDateAd + "T00:00:00Z");
    const end = new Date(fiscalYear.endDateAd + "T00:00:00Z");
    while (cursor <= end) {
      const iso = cursor.toISOString().slice(0, 10);
      const bsDate = safeAdToBs(iso);
      if (bsDate?.year === target.year && bsDate.month === target.month) {
        first ??= iso;
        last = iso;
      }
      cursor.setUTCDate(cursor.getUTCDate() + 1);
    }
    if (first && last) setReportPeriod(first, last);
  };

  const handlePrint = () => {
    window.print();
  };

  const handleExportCashFlowCsv = () => {
    if (!cf) return;
    const rows: string[][] = [
      ["Statutory Cash Flow Statement (NAS 7 / NFRS - नगद प्रवाह विवरण)"],
      ["From Date", `${cf.fromDate} (${cf.fromDateNepali || ""} BS)`],
      ["To Date", `${cf.toDate} (${cf.toDateNepali || ""} BS)`],
      [""],
      ["Section", "Particulars", "Type", "Amount (NPR)"],
      ["Operating Activities", cf.operatingActivities.titleNepali || "", "", ""],
      ...cf.operatingActivities.lines.map((l) => [
        "Operating",
        `"${l.description} (${l.descriptionNepali || ""})"`,
        l.flowType,
        l.amount.toString(),
      ]),
      ["Net Operating Cash Flow", "", "", cf.netOperatingCashFlow.toString()],
      [""],
      ["Investing Activities", cf.investingActivities.titleNepali || "", "", ""],
      ...cf.investingActivities.lines.map((l) => [
        "Investing",
        `"${l.description} (${l.descriptionNepali || ""})"`,
        l.flowType,
        l.amount.toString(),
      ]),
      ["Net Investing Cash Flow", "", "", cf.netInvestingCashFlow.toString()],
      [""],
      ["Financing Activities", cf.financingActivities.titleNepali || "", "", ""],
      ...cf.financingActivities.lines.map((l) => [
        "Financing",
        `"${l.description} (${l.descriptionNepali || ""})"`,
        l.flowType,
        l.amount.toString(),
      ]),
      ["Net Financing Cash Flow", "", "", cf.netFinancingCashFlow.toString()],
      [""],
      ["Summary", "", "", ""],
      ["Net Change in Cash and Cash Equivalents", "", "", cf.netCashFlow.toString()],
      ["Cash and Cash Equivalents at Beginning of Period", "", "", cf.openingCashBalance.toString()],
      ["Cash and Cash Equivalents at End of Period", "", "", cf.closingCashBalance.toString()],
      ["Reconciled", cf.isReconciled ? "YES" : "NO", "", ""],
      [""],
      ["Cash & Bank Breakdown", "", "", ""],
      ["Account Code", "Account Head", "Opening Balance", "Inflow", "Outflow", "Closing Balance"],
      ...cf.cashAccounts.map((a) => [
        a.accountCode,
        `"${a.accountName} (${a.accountNameNepali || ""})"`,
        a.openingBalance.toString(),
        a.totalInflow.toString(),
        a.totalOutflow.toString(),
        a.closingBalance.toString(),
      ]),
    ];

    const csvContent =
      "data:text/csv;charset=utf-8," + rows.map((e) => e.join(",")).join("\n");
    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute("download", `cash_flow_${cf.fromDate}_to_${cf.toDate}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  return (
    <div className="space-y-4 p-4 sm:p-6">
      {/* Header */}
      <div className="print:hidden">
        <ListPageHeader
          title="वित्तीय विवरणहरू (Financial Statements)"
          description="Standard statutory accounting reports compliant with Nepalese Accounting Standards (NAS/NFRS)."
          actions={
            <div className="flex flex-wrap items-center gap-2">
              {activeTab === "cash-flow" && cf && (
                <Button variant="outline" size="sm" onClick={handleExportCashFlowCsv} className="h-9">
                  <Download className="mr-1.5 h-4 w-4" />
                  एक्सेल / CSV (Export)
                </Button>
              )}
              <Button variant="outline" size="sm" onClick={handlePrint} className="h-9">
                <Printer className="mr-1.5 h-4 w-4" />
                प्रिन्ट (Print)
              </Button>
            </div>
          }
        />
      </div>
      <div className="hidden print:block border-b pb-2 text-sm">
        <strong>{selectedCompany?.name ?? "Company"}</strong>
        {" · "}{fiscalYear?.name ?? selectedFiscalYear?.name ?? "Fiscal Year"}
        {" · "}{effectiveBranchScope === "consolidated" ? "All Branches (Consolidated)" : activeBranchName ?? "Active Branch"}
      </div>

      {/* Responsive Tabs Navigation */}
      <Tabs value={activeTab} onValueChange={setActiveTab} className="space-y-4">
        <div className="overflow-x-auto pb-1 print:hidden">
          <TabsList className="inline-flex w-auto min-w-full sm:min-w-0 sm:w-auto p-1 h-auto gap-1">
            <TabsTrigger value="trial-balance" className="text-xs sm:text-sm py-1.5 px-3 whitespace-nowrap">
              सन्तुलन परीक्षण (Trial Balance)
            </TabsTrigger>
            <TabsTrigger value="profit-loss" className="text-xs sm:text-sm py-1.5 px-3 whitespace-nowrap">
              नाफा नोक्सान (P&L)
            </TabsTrigger>
            <TabsTrigger value="balance-sheet" className="text-xs sm:text-sm py-1.5 px-3 whitespace-nowrap">
              वासलात (Balance Sheet)
            </TabsTrigger>
            <TabsTrigger value="cash-flow" className="text-xs sm:text-sm py-1.5 px-3 whitespace-nowrap">
              नगद प्रवाह (Cash Flow)
            </TabsTrigger>
          </TabsList>
        </div>

        <Card className="print:hidden shadow-sm">
          <CardContent className="flex flex-col gap-3 p-4">
            <div className="flex flex-wrap items-center gap-2 text-sm">
              <Badge variant="outline">Company: {selectedCompany?.name ?? "Select a company"}</Badge>
              <Badge variant="outline">Fiscal Year: {fiscalYear?.name ?? selectedFiscalYear?.name ?? "Select a fiscal year"}</Badge>
              <Select value={effectiveBranchScope} onValueChange={(value) => setBranchScope(value as "active" | "consolidated")}>
                <SelectTrigger className="w-full sm:w-[290px]" aria-label="Branch scope"><SelectValue placeholder="Branch scope" /></SelectTrigger>
                <SelectContent>
                  {activeBranchId && <SelectItem value="active">Active Branch: {activeBranchName || "#" + activeBranchId}</SelectItem>}
                  <SelectItem value="consolidated">All Branches (Consolidated)</SelectItem>
                </SelectContent>
              </Select>
              <span className="hidden print:inline text-xs">{selectedCompany?.name ?? ""} · {fiscalYear?.name ?? selectedFiscalYear?.name ?? ""} · {effectiveBranchScope === "consolidated" ? "All Branches (Consolidated)" : activeBranchName ?? "Active Branch"}</span>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button type="button" size="sm" variant="outline" disabled={!reportScopeReady} onClick={() => fiscalYear?.startDateAd && fiscalYear.endDateAd && setReportPeriod(fiscalYear.startDateAd, fiscalYear.endDateAd)}>Full Fiscal Year</Button>
              <Button type="button" size="sm" variant="outline" disabled={!reportScopeReady} onClick={setCurrentBsMonth}>This Month (BS)</Button>
              {[1, 2, 3, 4].map((quarter) => <Button key={quarter} type="button" size="sm" variant="outline" disabled={!reportScopeReady} onClick={() => setQuarter(quarter)}>Q{quarter} (BS)</Button>)}
            </div>
            {!reportScopeReady && !fiscalYearsLoading && <p className="text-sm text-muted-foreground">Select a company and an active fiscal year with AD date bounds to load these statements.</p>}
            {reportScopeReady && ((activeTab === "trial-balance" || activeTab === "balance-sheet") ? isAsOfDateOutsideFiscalYear : isRangeOutsideFiscalYear) && <p className="text-sm text-destructive">Report dates must stay within the selected fiscal year ({fiscalYear?.startDateBs}–{fiscalYear?.endDateBs} BS).</p>}
          </CardContent>
        </Card>

        {/* -------------------- 1. TRIAL BALANCE TAB -------------------- */}
        <TabsContent value="trial-balance" className="space-y-4 mt-0">
          <Card className="print:hidden shadow-sm">
            <CardContent className="p-4 sm:p-6">
              <div className="flex flex-col sm:flex-row sm:items-center gap-4">
                <div className="space-y-1.5 flex-1 max-w-xs">
                  <div className="flex items-center justify-between">
                    <Label className="text-xs sm:text-sm font-medium">मिति सम्म (As of Date)</Label>
                    {asOfDateBs && (
                      <span className="text-xs text-primary font-mono font-medium">
                        {asOfDateBs} BS
                      </span>
                    )}
                  </div>
                  <NepaliDatePicker value={asOfDate} onChange={(d) => setAsOfDate(d)} />
                </div>
              </div>
            </CardContent>
          </Card>

          {isTbLoading && <ReportLoadingSkeleton label="Trial Balance" />}
          { tbError && <ReportErrorBanner error={tbError} onRetry={refetchTb} fallbackMessage="Unable to load Trial Balance for this scope." />}
          { !isTbLoading && !tbError && !tb && reportScopeReady && (
            <Card><CardContent className="p-6 text-sm text-muted-foreground">No Trial Balance response was returned for this company, fiscal year, and branch scope.</CardContent></Card>
          )}

          {tb && (
            <div className="space-y-4">
              {/* Balance status alert */}
              <div
                className={`p-3.5 sm:p-4 rounded-lg border flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 text-xs sm:text-sm ${
                  tb.isBalanced
                    ? "bg-emerald-50 dark:bg-emerald-950/40 border-emerald-200 dark:border-emerald-800 text-emerald-900 dark:text-emerald-200"
                    : "bg-rose-50 dark:bg-rose-950/40 border-rose-200 dark:border-rose-800 text-rose-900 dark:text-rose-200"
                }`}
              >
                <div className="flex items-center gap-2">
                  {tb.isBalanced ? (
                    <CheckCircle2 className="h-5 w-5 text-emerald-600 dark:text-emerald-400 flex-shrink-0" />
                  ) : (
                    <AlertTriangle className="h-5 w-5 text-rose-600 dark:text-rose-400 flex-shrink-0" />
                  )}
                  <div>
                    <span className="font-semibold block sm:inline">
                      {tb.isBalanced
                        ? "सन्तुलन परीक्षण मिलेको छ (Trial Balance in Equilibrium)"
                        : "सन्तुलन परीक्षण फरक छ (Trial Balance Out of Equilibrium)"}
                    </span>
                    <span className="block text-xs text-muted-foreground mt-0.5">
                      As of {asOfDateBs} BS ({tb.asOfDate} AD)
                    </span>
                  </div>
                </div>
                <div className="text-left sm:text-right font-mono font-bold text-xs sm:text-sm">
                  Dr रु. {tb.totalDebit.toLocaleString("en-US", { minimumFractionDigits: 2 })} = Cr रु. {tb.totalCredit.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                </div>
              </div>

              {/* Table with responsive horizontal scroll */}
              <div className="overflow-x-auto rounded-md border bg-card shadow-sm">
                {tb.lines.length === 0 && (
                  <p className="p-4 text-center text-sm text-muted-foreground">No posted journal activity in this fiscal year and branch scope.</p>
                )}
                <Table className="min-w-[650px]">
                  <TableHeader>
                    <TableRow className="bg-muted/40 text-xs">
                      <TableHead className="w-[120px]">खाता कोड (Code)</TableHead>
                      <TableHead>खाता नाम (Account Name)</TableHead>
                      <TableHead className="w-[180px]">समूह (Group)</TableHead>
                      <TableHead className="w-[120px]">प्रकार (Type)</TableHead>
                      <TableHead className="w-[130px] text-right">डेबिट रु. (Debit)</TableHead>
                      <TableHead className="w-[130px] text-right">क्रेडिट रु. (Credit)</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {tb.lines.map((line) => (
                      <TableRow key={line.accountId} className="text-xs hover:bg-muted/20 transition-colors">
                        <TableCell className="font-mono font-medium">{line.accountCode}</TableCell>
                        <TableCell>
                          <span className="font-semibold">{line.accountName}</span>
                          {line.accountNameNepali && (
                            <span className="ml-1 text-muted-foreground">
                              ({line.accountNameNepali})
                            </span>
                          )}
                        </TableCell>
                        <TableCell className="text-muted-foreground">{line.accountGroupName}</TableCell>
                        <TableCell>
                          <Badge variant="outline" className="text-[10px]">
                            {ROOT_TYPE_LABELS[line.rootType as keyof typeof ROOT_TYPE_LABELS] || line.rootType}
                          </Badge>
                        </TableCell>
                        <TableCell className="text-right font-mono font-medium">
                          {line.debitAmount > 0
                            ? line.debitAmount.toLocaleString("en-US", {
                                minimumFractionDigits: 2,
                                maximumFractionDigits: 2,
                              })
                            : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono font-medium">
                          {line.creditAmount > 0
                            ? line.creditAmount.toLocaleString("en-US", {
                                minimumFractionDigits: 2,
                                maximumFractionDigits: 2,
                              })
                            : "-"}
                        </TableCell>
                      </TableRow>
                    ))}

                    {/* Total */}
                    <TableRow className="bg-muted/40 text-xs font-bold border-t-2">
                      <TableCell colSpan={4} className="text-right">
                        कुल जम्मा (Grand Total):
                      </TableCell>
                      <TableCell className="text-right font-mono text-sm">
                        {tb.totalDebit.toLocaleString("en-US", {
                          minimumFractionDigits: 2,
                          maximumFractionDigits: 2,
                        })}
                      </TableCell>
                      <TableCell className="text-right font-mono text-sm">
                        {tb.totalCredit.toLocaleString("en-US", {
                          minimumFractionDigits: 2,
                          maximumFractionDigits: 2,
                        })}
                      </TableCell>
                    </TableRow>
                  </TableBody>
                </Table>
              </div>
            </div>
          )}
        </TabsContent>

        {/* -------------------- 2. PROFIT & LOSS TAB -------------------- */}
        <TabsContent value="profit-loss" className="space-y-4 mt-0">
          <Card className="print:hidden shadow-sm">
            <CardContent className="p-4 sm:p-6">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 max-w-md">
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between">
                    <Label className="text-xs sm:text-sm font-medium">मिति देखि (From Date)</Label>
                    {fromDateBs && (
                      <span className="text-xs text-primary font-mono font-medium">
                        {fromDateBs} BS
                      </span>
                    )}
                  </div>
                  <NepaliDatePicker value={fromDate} onChange={(d) => setFromDate(d)} />
                </div>
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between">
                    <Label className="text-xs sm:text-sm font-medium">मिति सम्म (To Date)</Label>
                    {toDateBs && (
                      <span className="text-xs text-primary font-mono font-medium">
                        {toDateBs} BS
                      </span>
                    )}
                  </div>
                  <NepaliDatePicker value={toDate} onChange={(d) => setToDate(d)} />
                </div>
                {isDateRangeInvalid && (
                  <div className="col-span-full p-2.5 rounded-md bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 text-rose-800 dark:text-rose-200 text-xs flex items-center gap-1.5 font-medium">
                    सुरु मिति अन्त्य मिति भन्दा अगाडि हुनुपर्छ (From date must be earlier than To date)
                  </div>
                )}
              </div>
            </CardContent>
          </Card>

          {isPlLoading && <ReportLoadingSkeleton label="Profit & Loss" />}
          { plError && <ReportErrorBanner error={plError} onRetry={refetchPl} fallbackMessage="Unable to load Profit & Loss for this scope." />}
          { !isPlLoading && !plError && !pl && reportScopeReady && (
            <Card><CardContent className="p-6 text-sm text-muted-foreground">No Profit & Loss response was returned for this company, fiscal year, and branch scope.</CardContent></Card>
          )}

          {pl && (
            <div className="space-y-4 sm:space-y-6">
              {/* Net Profit Summary Banner */}
              <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-5 gap-3 sm:gap-4">
                <Card className="border-l-4 border-l-emerald-500 shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs text-emerald-800 dark:text-emerald-400 font-semibold">
                      कुल आम्दानी (Total Revenue)
                    </CardDescription>
                    <CardTitle className="text-lg sm:text-xl font-mono text-emerald-700 dark:text-emerald-300">
                      रु. {pl.totalRevenue.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </CardTitle>
                  </CardHeader>
                </Card>

                <Card className="border-l-4 border-l-rose-500 shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs text-rose-800 dark:text-rose-400 font-semibold">
                      कुल खर्च (Total Expense)
                    </CardDescription>
                    <CardTitle className="text-lg sm:text-xl font-mono text-rose-700 dark:text-rose-300">
                      रु. {pl.totalOperatingExpenses.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </CardTitle>
                  </CardHeader>
                </Card>

                <Card className="border-l-4 border-l-orange-500 shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs font-semibold">बिक्री लागत (Cost of Goods Sold)</CardDescription>
                    <CardTitle className="text-lg sm:text-xl font-mono text-orange-700 dark:text-orange-300">रु. {pl.totalCogs.toLocaleString("en-US", { minimumFractionDigits: 2 })}</CardTitle>
                  </CardHeader>
                </Card>
                <Card className="border-l-4 border-l-violet-500 shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs font-semibold">कुल नाफा (Gross Profit)</CardDescription>
                    <CardTitle className="text-lg sm:text-xl font-mono text-violet-700 dark:text-violet-300">रु. {pl.grossProfit.toLocaleString("en-US", { minimumFractionDigits: 2 })}</CardTitle>
                  </CardHeader>
                </Card>

                <Card
                  className={`border-l-4 shadow-sm ${
                    pl.netProfitOrLoss >= 0
                      ? "border-l-blue-600 bg-blue-50/40 dark:bg-blue-950/30"
                      : "border-l-amber-600 bg-amber-50/40 dark:bg-amber-950/30"
                  }`}
                >
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs font-semibold text-foreground">
                      {pl.netProfitOrLoss >= 0 ? "खुद नाफा (Net Profit)" : "खुद नोक्सान (Net Loss)"}
                    </CardDescription>
                    <CardTitle
                      className={`text-lg sm:text-xl font-mono font-bold ${
                        pl.netProfitOrLoss >= 0 ? "text-blue-700 dark:text-blue-300" : "text-amber-700 dark:text-amber-300"
                      }`}
                    >
                      रु. {Math.abs(pl.netProfitOrLoss).toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </CardTitle>
                  </CardHeader>
                </Card>
              </div>

              {/* Revenues Section */}
              <Card className="shadow-sm border">
                <CardHeader className="bg-emerald-50/50 dark:bg-emerald-950/30 border-b p-4 pb-3">
                  <CardTitle className="text-sm font-bold text-emerald-900 dark:text-emerald-200 flex items-center justify-between">
                    <span>१. आम्दानी खाताहरू (Revenues)</span>
                    <span className="font-mono">
                      रु. {pl.totalRevenue.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </span>
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-0">
                  <div className="overflow-x-auto">
                    <Table className="min-w-[500px]">
                      <TableHeader>
                        <TableRow className="bg-muted/40 text-xs">
                          <TableHead className="w-[120px]">खाता कोड</TableHead>
                          <TableHead>खाता नाम (Account Particulars)</TableHead>
                          <TableHead className="w-[200px]">समूह (Group)</TableHead>
                          <TableHead className="w-[160px] text-right">रकम रु. (Amount)</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {pl.revenueLines.length === 0 ? (
                          <TableRow>
                            <TableCell colSpan={4} className="h-16 text-center text-muted-foreground text-xs">
                              यस अवधिमा कुनै आम्दानी कारोबार छैन (No revenues recorded).
                            </TableCell>
                          </TableRow>
                        ) : (
                          pl.revenueLines.map((r, i) => (
                            <TableRow key={i} className="text-xs hover:bg-muted/20">
                              <TableCell className="font-mono">{r.accountCode}</TableCell>
                              <TableCell className="font-semibold">
                                {r.accountName}
                                {r.accountNameNepali && (
                                  <span className="ml-1 text-muted-foreground font-normal">
                                    ({r.accountNameNepali})
                                  </span>
                                )}
                              </TableCell>
                              <TableCell className="text-muted-foreground">{r.groupName}</TableCell>
                              <TableCell className="text-right font-mono font-medium text-emerald-700 dark:text-emerald-400">
                                {r.amount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                              </TableCell>
                            </TableRow>
                          ))
                        )}
                      </TableBody>
                    </Table>
                  </div>
                </CardContent>
              </Card>

              {/* Cost of Goods Sold Section */}
              <Card className="shadow-sm border">
                <CardHeader className="bg-orange-50/50 dark:bg-orange-950/30 border-b p-4 pb-3">
                  <CardTitle className="text-sm font-bold text-orange-900 dark:text-orange-200 flex items-center justify-between">
                    <span>२. बिक्री लागत (Cost of Goods Sold)</span>
                    <span className="font-mono">रु. {pl.totalCogs.toLocaleString("en-US", { minimumFractionDigits: 2 })}</span>
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-0">
                  <div className="overflow-x-auto">
                    <Table className="min-w-[500px]">
                      <TableHeader><TableRow className="bg-muted/40 text-xs">
                        <TableHead className="w-[120px]">खाता कोड</TableHead><TableHead>खाता नाम (Account Particulars)</TableHead>
                        <TableHead className="w-[200px]">समूह (Group)</TableHead><TableHead className="w-[160px] text-right">रकम रु. (Amount)</TableHead>
                      </TableRow></TableHeader>
                      <TableBody>
                        {pl.cogsLines.length === 0 ? <TableRow><TableCell colSpan={4} className="h-16 text-center text-muted-foreground text-xs">यस अवधिमा बिक्री लागत छैन (No cost of goods sold recorded).</TableCell></TableRow> : pl.cogsLines.map((line, i) => (
                          <TableRow key={i} className="text-xs hover:bg-muted/20"><TableCell className="font-mono">{line.accountCode}</TableCell>
                            <TableCell className="font-semibold">{line.accountName}{line.accountNameNepali && <span className="ml-1 text-muted-foreground font-normal">({line.accountNameNepali})</span>}</TableCell>
                            <TableCell className="text-muted-foreground">{line.groupName}</TableCell>
                            <TableCell className="text-right font-mono font-medium text-orange-700 dark:text-orange-400">{line.amount.toLocaleString("en-US", { minimumFractionDigits: 2 })}</TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </div>
                </CardContent>
              </Card>

              {/* Expenses Section */}
              <Card className="shadow-sm border">
                <CardHeader className="bg-rose-50/50 dark:bg-rose-950/30 border-b p-4 pb-3">
                  <CardTitle className="text-sm font-bold text-rose-900 dark:text-rose-200 flex items-center justify-between">
                    <span>३. सञ्चालन खर्च खाताहरू (Operating Expenses)</span>
                    <span className="font-mono">
                      रु. {pl.totalOperatingExpenses.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </span>
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-0">
                  <div className="overflow-x-auto">
                    <Table className="min-w-[500px]">
                      <TableHeader>
                        <TableRow className="bg-muted/40 text-xs">
                          <TableHead className="w-[120px]">खाता कोड</TableHead>
                          <TableHead>खाता नाम (Account Particulars)</TableHead>
                          <TableHead className="w-[200px]">समूह (Group)</TableHead>
                          <TableHead className="w-[160px] text-right">रकम रु. (Amount)</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {pl.expenseLines.length === 0 ? (
                          <TableRow>
                            <TableCell colSpan={4} className="h-16 text-center text-muted-foreground text-xs">
                              यस अवधिमा कुनै खर्च कारोबार छैन (No expenses recorded).
                            </TableCell>
                          </TableRow>
                        ) : (
                          pl.expenseLines.map((e, i) => (
                            <TableRow key={i} className="text-xs hover:bg-muted/20">
                              <TableCell className="font-mono">{e.accountCode}</TableCell>
                              <TableCell className="font-semibold">
                                {e.accountName}
                                {e.accountNameNepali && (
                                  <span className="ml-1 text-muted-foreground font-normal">
                                    ({e.accountNameNepali})
                                  </span>
                                )}
                              </TableCell>
                              <TableCell className="text-muted-foreground">{e.groupName}</TableCell>
                              <TableCell className="text-right font-mono font-medium text-rose-700 dark:text-rose-400">
                                {e.amount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                              </TableCell>
                            </TableRow>
                          ))
                        )}
                      </TableBody>
                    </Table>
                  </div>
                </CardContent>
              </Card>
            </div>
          )}
        </TabsContent>

        {/* -------------------- 3. BALANCE SHEET TAB -------------------- */}
        <TabsContent value="balance-sheet" className="space-y-4 mt-0">
          <Card className="print:hidden shadow-sm">
            <CardContent className="p-4 sm:p-6">
              <div className="space-y-1.5 max-w-xs">
                <div className="flex items-center justify-between">
                  <Label className="text-xs sm:text-sm font-medium">मिति सम्म (As of Date)</Label>
                  {asOfDateBs && (
                    <span className="text-xs text-primary font-mono font-medium">
                      {asOfDateBs} BS
                    </span>
                  )}
                </div>
                <NepaliDatePicker value={asOfDate} onChange={(d) => setAsOfDate(d)} />
              </div>
            </CardContent>
          </Card>

          {isBsLoading && <ReportLoadingSkeleton label="Balance Sheet" />}
          { bsError && <ReportErrorBanner error={bsError} onRetry={refetchBs} fallbackMessage="Unable to load Balance Sheet for this scope." />}
          { !isBsLoading && !bsError && !bs && reportScopeReady && (
            <Card><CardContent className="p-6 text-sm text-muted-foreground">No Balance Sheet response was returned for this company, fiscal year, and branch scope.</CardContent></Card>
          )}

          {bs && (
            <div className="space-y-4 sm:space-y-6">
              {bs.assetSections.length === 0 && bs.liabilitySections.length === 0 && bs.equitySections.length === 0 && (
                <Card><CardContent className="p-6 text-sm text-muted-foreground">No posted balances exist in this fiscal year and branch scope.</CardContent></Card>
              )}
              {/* Balance Sheet Verification Banner */}
              <div
                className={`p-3.5 sm:p-4 rounded-lg border flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 text-xs sm:text-sm ${
                  bs.isBalanced
                    ? "bg-emerald-50 dark:bg-emerald-950/40 border-emerald-200 dark:border-emerald-800 text-emerald-900 dark:text-emerald-200"
                    : "bg-rose-50 dark:bg-rose-950/40 border-rose-200 dark:border-rose-800 text-rose-900 dark:text-rose-200"
                }`}
              >
                <div className="flex items-center gap-2">
                  {bs.isBalanced ? (
                    <CheckCircle2 className="h-5 w-5 text-emerald-600 dark:text-emerald-400 flex-shrink-0" />
                  ) : (
                    <AlertTriangle className="h-5 w-5 text-rose-600 dark:text-rose-400 flex-shrink-0" />
                  )}
                  <div>
                    <span className="font-semibold block sm:inline">
                      सम्पत्ति = दायित्व + पूँजी (Assets = Liabilities + Equity)
                    </span>
                    <span className="block text-xs text-muted-foreground mt-0.5">
                      {bs.isBalanced ? "Balanced" : "Difference"}: रु. {(bs.totalAssets - bs.totalLiabilitiesAndEquity).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
                    </span>
                  </div>
                </div>
                <div className="text-left sm:text-right font-mono font-bold text-xs sm:text-sm">
                  कुल रु. {bs.totalAssets.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                </div>
              </div>

              {/* Two Column Layout: Assets vs Liabilities & Equity */}
              <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 sm:gap-6">
                {/* Left: Assets */}
                <Card className="border-t-4 border-t-blue-600 shadow-sm">
                  <CardHeader className="bg-muted/20 border-b p-4 pb-3">
                    <CardTitle className="text-sm sm:text-base flex items-center justify-between">
                      <span>सम्पत्ति (Assets)</span>
                      <span className="font-mono text-primary font-bold">
                        रु. {bs.totalAssets.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                      </span>
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-3 sm:p-4 space-y-3">
                    {bs.assetSections.map((sec, idx) => (
                      <div key={idx} className="space-y-1 border rounded-md p-3">
                        <div className="flex items-center justify-between font-semibold text-xs border-b pb-1 text-foreground">
                          <span>{sec.groupName}</span>
                          <span className="font-mono">
                            रु. {sec.groupTotal.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                          </span>
                        </div>
                        {sec.accounts.map((a, i) => (
                          <div key={i} className="flex items-center justify-between text-xs py-1 hover:bg-muted/30">
                            <span className="text-muted-foreground truncate mr-2">
                              <span className="font-mono text-[11px] mr-1">[{a.accountCode}]</span>
                              {a.accountName}
                            </span>
                            <span className="font-mono font-medium flex-shrink-0">
                              {a.balance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                            </span>
                          </div>
                        ))}
                      </div>
                    ))}
                  </CardContent>
                </Card>

                {/* Right: Liabilities & Equity */}
                <Card className="border-t-4 border-t-purple-600 shadow-sm">
                  <CardHeader className="bg-muted/20 border-b p-4 pb-3">
                    <CardTitle className="text-sm sm:text-base flex items-center justify-between">
                      <span>दायित्व तथा पूँजी (Liabilities & Equity)</span>
                      <span className="font-mono text-purple-700 dark:text-purple-300 font-bold">
                        रु. {bs.totalLiabilitiesAndEquity.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                      </span>
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-3 sm:p-4 space-y-3">
                    {/* Liabilities */}
                    {bs.liabilitySections.map((sec, idx) => (
                      <div key={idx} className="space-y-1 border rounded-md p-3">
                        <div className="flex items-center justify-between font-semibold text-xs border-b pb-1 text-foreground">
                          <span>दायित्व: {sec.groupName}</span>
                          <span className="font-mono">
                            रु. {sec.groupTotal.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                          </span>
                        </div>
                        {sec.accounts.map((a, i) => (
                          <div key={i} className="flex items-center justify-between text-xs py-1 hover:bg-muted/30">
                            <span className="text-muted-foreground truncate mr-2">
                              <span className="font-mono text-[11px] mr-1">[{a.accountCode}]</span>
                              {a.accountName}
                            </span>
                            <span className="font-mono font-medium flex-shrink-0">
                              {a.balance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                            </span>
                          </div>
                        ))}
                      </div>
                    ))}

                    {/* Equities */}
                    {bs.equitySections.map((sec, idx) => (
                      <div key={idx} className="space-y-1 border rounded-md p-3">
                        <div className="flex items-center justify-between font-semibold text-xs border-b pb-1 text-foreground">
                          <span>पूँजी: {sec.groupName}</span>
                          <span className="font-mono">
                            रु. {sec.groupTotal.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                          </span>
                        </div>
                        {sec.accounts.map((a, i) => (
                          <div key={i} className="flex items-center justify-between text-xs py-1 hover:bg-muted/30">
                            <span className="text-muted-foreground truncate mr-2">
                              <span className="font-mono text-[11px] mr-1">[{a.accountCode}]</span>
                              {a.accountName}
                            </span>
                            <span className="font-mono font-medium flex-shrink-0">
                              {a.balance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                            </span>
                          </div>
                        ))}
                      </div>
                    ))}

                    {/* Current Period Profit line */}
                    <div className="border border-blue-200 dark:border-blue-900 bg-blue-50/40 dark:bg-blue-950/30 rounded-md p-3">
                      <div className="flex items-center justify-between text-xs font-semibold text-blue-900 dark:text-blue-200">
                        <span>चालु आर्थिक वर्षको नाफा / (नोक्सान) (Current Profit)</span>
                        <span className="font-mono">
                          रु. {bs.currentPeriodProfit.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                        </span>
                      </div>
                    </div>
                  </CardContent>
                </Card>
              </div>
            </div>
          )}
        </TabsContent>

        {/* -------------------- 4. CASH FLOW STATEMENT TAB (NAS 7) -------------------- */}
        <TabsContent value="cash-flow" className="space-y-4 mt-0">
          <Card className="print:hidden shadow-sm">
            <CardContent className="p-4 sm:p-6">
              <div className="flex flex-col sm:flex-row sm:items-end gap-4">
                <div className="space-y-1.5 flex-1 max-w-xs">
                  <div className="flex items-center justify-between">
                    <Label className="text-xs sm:text-sm font-medium">मिति देखि (From Date)</Label>
                    {fromDateBs && (
                      <span className="text-xs text-primary font-mono font-medium">
                        {fromDateBs} BS
                      </span>
                    )}
                  </div>
                  <NepaliDatePicker value={fromDate} onChange={(d) => setFromDate(d)} />
                </div>
                <div className="space-y-1.5 flex-1 max-w-xs">
                  <div className="flex items-center justify-between">
                    <Label className="text-xs sm:text-sm font-medium">मिति सम्म (To Date)</Label>
                    {toDateBs && (
                      <span className="text-xs text-primary font-mono font-medium">
                        {toDateBs} BS
                      </span>
                    )}
                  </div>
                  <NepaliDatePicker value={toDate} onChange={(d) => setToDate(d)} />
                </div>
                <div className="flex gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    className="h-9"
                    onClick={() => {
                      const d = new Date();
                      d.setDate(1);
                      setFromDate(d.toISOString().slice(0, 10));
                      setToDate(todayISO());
                    }}
                  >
                    चालु महिना (This Month)
                  </Button>
                </div>
              </div>
              {isDateRangeInvalid && (
                <p className="text-xs text-destructive mt-2">
                  From Date cannot be later than To Date.
                </p>
              )}
            </CardContent>
          </Card>

          {isCfLoading && <ReportLoadingSkeleton label="Cash Flow" />}
          { cfError && <ReportErrorBanner error={cfError} onRetry={refetchCf} fallbackMessage="Unable to load Cash Flow for this scope." />}
          { !isCfLoading && !cfError && !cf && reportScopeReady && (
            <Card><CardContent className="p-6 text-sm text-muted-foreground">No Cash Flow response was returned for this company, fiscal year, and branch scope.</CardContent></Card>
          )}

          {cf && (
            <div className="space-y-4 sm:space-y-6">
              {/* Reconciliation Banner */}
              <div
                className={`p-3.5 sm:p-4 rounded-lg border flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 text-xs sm:text-sm ${
                  cf.isReconciled
                    ? "bg-emerald-50 dark:bg-emerald-950/40 border-emerald-200 dark:border-emerald-800 text-emerald-900 dark:text-emerald-200"
                    : "bg-rose-50 dark:bg-rose-950/40 border-rose-200 dark:border-rose-800 text-rose-900 dark:text-rose-200"
                }`}
              >
                <div className="flex items-center gap-2">
                  {cf.isReconciled ? (
                    <CheckCircle2 className="h-5 w-5 text-emerald-600 dark:text-emerald-400 shrink-0" />
                  ) : (
                    <AlertTriangle className="h-5 w-5 text-rose-600 dark:text-rose-400 shrink-0" />
                  )}
                  <div>
                    <span className="font-semibold block sm:inline">
                      {cf.isReconciled
                        ? "नगद प्रवाह मौज्दात पूर्ण मिलान भएको छ (Cash Flow Statement Reconciled)"
                        : "नगद प्रवाह मौज्दात मिलान भएको छैन (Cash Flow Discrepancy Detected)"}
                    </span>
                    <p className="text-xs text-muted-foreground mt-0.5">
                      Opening (रु. {cf.openingCashBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}) + Net Cash Flow (रु. {cf.netCashFlow.toLocaleString("en-US", { minimumFractionDigits: 2 })}) = Ending (रु. {cf.closingCashBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}).
                    </p>
                  </div>
                </div>
                <Badge variant={cf.isReconciled ? "default" : "destructive"} className="self-start sm:self-auto">
                  {cf.isReconciled ? "RECONCILED (NAS 7)" : "DISCREPANCY"}
                </Badge>
              </div>

              {/* KPI Cards */}
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
                <Card className="shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs flex items-center justify-between">
                      <span>सञ्चालन प्रवाह (Operating)</span>
                      <Wallet className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
                    </CardDescription>
                    <CardTitle className={`text-lg sm:text-xl font-mono ${cf.netOperatingCashFlow >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                      रु. {cf.netOperatingCashFlow.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-4 pt-0 text-[11px] text-muted-foreground">
                    From operational turnover
                  </CardContent>
                </Card>

                <Card className="shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs flex items-center justify-between">
                      <span>लगानी प्रवाह (Investing)</span>
                      <Building2 className="h-4 w-4 text-blue-600 dark:text-blue-400" />
                    </CardDescription>
                    <CardTitle className={`text-lg sm:text-xl font-mono ${cf.netInvestingCashFlow >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                      रु. {cf.netInvestingCashFlow.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-4 pt-0 text-[11px] text-muted-foreground">
                    Fixed assets & acquisitions
                  </CardContent>
                </Card>

                <Card className="shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs flex items-center justify-between">
                      <span>वित्तीय प्रवाह (Financing)</span>
                      <Scale className="h-4 w-4 text-purple-600 dark:text-purple-400" />
                    </CardDescription>
                    <CardTitle className={`text-lg sm:text-xl font-mono ${cf.netFinancingCashFlow >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                      रु. {cf.netFinancingCashFlow.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-4 pt-0 text-[11px] text-muted-foreground">
                    Equity, borrowings & dividends
                  </CardContent>
                </Card>

                <Card className="bg-slate-900 text-white dark:bg-slate-950 shadow-sm">
                  <CardHeader className="p-4 pb-2">
                    <CardDescription className="text-xs text-slate-400 flex items-center justify-between">
                      <span>कूल नगद मौज्दात (Ending Cash)</span>
                      <Coins className="h-4 w-4 text-amber-400" />
                    </CardDescription>
                    <CardTitle className="text-lg sm:text-xl font-mono text-white">
                      रु. {cf.closingCashBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-4 pt-0 text-[11px] text-slate-400">
                    Net: {cf.netCashFlow >= 0 ? "+" : ""}रु. {cf.netCashFlow.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                  </CardContent>
                </Card>
              </div>

              {/* 3 Activities Breakdown */}
              <div className="space-y-4">
                {/* 1. Operating Activities */}
                <Card className="border-t-4 border-t-emerald-600 shadow-sm">
                  <CardHeader className="bg-muted/20 border-b p-4 pb-3">
                    <CardTitle className="text-sm sm:text-base flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <Wallet className="h-4 w-4 text-emerald-600" />
                        <span>१. {cf.operatingActivities.title}</span>
                      </div>
                      <span className={`font-mono font-bold ${cf.operatingActivities.totalAmount >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                        रु. {cf.operatingActivities.totalAmount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                      </span>
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-0">
                    {cf.operatingActivities.lines.length === 0 ? (
                      <div className="p-4 text-xs text-muted-foreground text-center">
                        यस अवधिमा कुनै सञ्चालन नगद कारोबार छैन (No operating cash activities in this period).
                      </div>
                    ) : (
                      <div className="overflow-x-auto">
                        <Table className="min-w-[500px]">
                          <TableHeader>
                            <TableRow className="text-xs bg-muted/30">
                              <TableHead className="w-[55%]">विवरण (Particulars)</TableHead>
                              <TableHead>प्रकार (Type)</TableHead>
                              <TableHead className="text-right">रकम रु. (Amount)</TableHead>
                            </TableRow>
                          </TableHeader>
                          <TableBody>
                            {cf.operatingActivities.lines.map((l, idx) => (
                              <TableRow key={idx} className="text-xs hover:bg-muted/20">
                                <TableCell>
                                  <div className="font-medium text-foreground">{l.description}</div>
                                  {l.descriptionNepali && (
                                    <div className="text-[11px] text-muted-foreground">{l.descriptionNepali}</div>
                                  )}
                                </TableCell>
                                <TableCell>
                                  <Badge variant={l.flowType === "INFLOW" ? "default" : "outline"} className="text-[10px]">
                                    {l.flowType === "INFLOW" ? (
                                      <ArrowDownRight className="h-3 w-3 mr-1 text-emerald-600" />
                                    ) : (
                                      <ArrowUpRight className="h-3 w-3 mr-1 text-rose-600" />
                                    )}
                                    {l.flowType}
                                  </Badge>
                                </TableCell>
                                <TableCell className={`text-right font-mono font-semibold ${l.amount >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                                  {l.amount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                                </TableCell>
                              </TableRow>
                            ))}
                          </TableBody>
                        </Table>
                      </div>
                    )}
                  </CardContent>
                </Card>

                {/* 2. Investing Activities */}
                <Card className="border-t-4 border-t-blue-600 shadow-sm">
                  <CardHeader className="bg-muted/20 border-b p-4 pb-3">
                    <CardTitle className="text-sm sm:text-base flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <Building2 className="h-4 w-4 text-blue-600" />
                        <span>२. {cf.investingActivities.title}</span>
                      </div>
                      <span className={`font-mono font-bold ${cf.investingActivities.totalAmount >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                        रु. {cf.investingActivities.totalAmount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                      </span>
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-0">
                    {cf.investingActivities.lines.length === 0 ? (
                      <div className="p-4 text-xs text-muted-foreground text-center">
                        यस अवधिमा कुनै स्थिर सम्पत्ति वा लगानी कारोबार छैन (No investing cash activities in this period).
                      </div>
                    ) : (
                      <div className="overflow-x-auto">
                        <Table className="min-w-[500px]">
                          <TableHeader>
                            <TableRow className="text-xs bg-muted/30">
                              <TableHead className="w-[55%]">विवरण (Particulars)</TableHead>
                              <TableHead>प्रकार (Type)</TableHead>
                              <TableHead className="text-right">रकम रु. (Amount)</TableHead>
                            </TableRow>
                          </TableHeader>
                          <TableBody>
                            {cf.investingActivities.lines.map((l, idx) => (
                              <TableRow key={idx} className="text-xs hover:bg-muted/20">
                                <TableCell>
                                  <div className="font-medium text-foreground">{l.description}</div>
                                  {l.descriptionNepali && (
                                    <div className="text-[11px] text-muted-foreground">{l.descriptionNepali}</div>
                                  )}
                                </TableCell>
                                <TableCell>
                                  <Badge variant={l.flowType === "INFLOW" ? "default" : "outline"} className="text-[10px]">
                                    {l.flowType === "INFLOW" ? (
                                      <ArrowDownRight className="h-3 w-3 mr-1 text-emerald-600" />
                                    ) : (
                                      <ArrowUpRight className="h-3 w-3 mr-1 text-rose-600" />
                                    )}
                                    {l.flowType}
                                  </Badge>
                                </TableCell>
                                <TableCell className={`text-right font-mono font-semibold ${l.amount >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                                  {l.amount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                                </TableCell>
                              </TableRow>
                            ))}
                          </TableBody>
                        </Table>
                      </div>
                    )}
                  </CardContent>
                </Card>

                {/* 3. Financing Activities */}
                <Card className="border-t-4 border-t-purple-600 shadow-sm">
                  <CardHeader className="bg-muted/20 border-b p-4 pb-3">
                    <CardTitle className="text-sm sm:text-base flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <Scale className="h-4 w-4 text-purple-600" />
                        <span>३. {cf.financingActivities.title}</span>
                      </div>
                      <span className={`font-mono font-bold ${cf.financingActivities.totalAmount >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                        रु. {cf.financingActivities.totalAmount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                      </span>
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-0">
                    {cf.financingActivities.lines.length === 0 ? (
                      <div className="p-4 text-xs text-muted-foreground text-center">
                        यस अवधिमा कुनै ऋण वा शेयर पूँजी कारोबार छैन (No financing cash activities in this period).
                      </div>
                    ) : (
                      <div className="overflow-x-auto">
                        <Table className="min-w-[500px]">
                          <TableHeader>
                            <TableRow className="text-xs bg-muted/30">
                              <TableHead className="w-[55%]">विवरण (Particulars)</TableHead>
                              <TableHead>प्रकार (Type)</TableHead>
                              <TableHead className="text-right">रकम रु. (Amount)</TableHead>
                            </TableRow>
                          </TableHeader>
                          <TableBody>
                            {cf.financingActivities.lines.map((l, idx) => (
                              <TableRow key={idx} className="text-xs hover:bg-muted/20">
                                <TableCell>
                                  <div className="font-medium text-foreground">{l.description}</div>
                                  {l.descriptionNepali && (
                                    <div className="text-[11px] text-muted-foreground">{l.descriptionNepali}</div>
                                  )}
                                </TableCell>
                                <TableCell>
                                  <Badge variant={l.flowType === "INFLOW" ? "default" : "outline"} className="text-[10px]">
                                    {l.flowType === "INFLOW" ? (
                                      <ArrowDownRight className="h-3 w-3 mr-1 text-emerald-600" />
                                    ) : (
                                      <ArrowUpRight className="h-3 w-3 mr-1 text-rose-600" />
                                    )}
                                    {l.flowType}
                                  </Badge>
                                </TableCell>
                                <TableCell className={`text-right font-mono font-semibold ${l.amount >= 0 ? "text-emerald-700 dark:text-emerald-400" : "text-rose-700 dark:text-rose-400"}`}>
                                  {l.amount.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                                </TableCell>
                              </TableRow>
                            ))}
                          </TableBody>
                        </Table>
                      </div>
                    )}
                  </CardContent>
                </Card>

                {/* 4. Cash and Bank Accounts Breakdown Table */}
                <Card className="border-t-4 border-t-amber-600 shadow-sm">
                  <CardHeader className="bg-muted/20 border-b p-4 pb-3">
                    <CardTitle className="text-sm sm:text-base flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <Coins className="h-4 w-4 text-amber-600" />
                        <span>४. नगद तथा बैंक खाता मिलान विवरण (Cash Equivalents Breakdown)</span>
                      </div>
                      <Badge variant="outline" className="font-mono text-xs">
                        {cf.cashAccounts.length} Accounts
                      </Badge>
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="p-0">
                    <div className="overflow-x-auto">
                      <Table className="min-w-[650px]">
                        <TableHeader>
                          <TableRow className="text-xs bg-muted/30">
                            <TableHead className="w-[12%]">खाता कोड</TableHead>
                            <TableHead className="w-[28%]">खाता नाम (Account Head)</TableHead>
                            <TableHead className="text-right">सुरु मौज्दात (Opening)</TableHead>
                            <TableHead className="text-right">प्राप्त रकम (Inflow)</TableHead>
                            <TableHead className="text-right">भुक्तानी रकम (Outflow)</TableHead>
                            <TableHead className="text-right">अन्तिम मौज्दात (Closing)</TableHead>
                          </TableRow>
                        </TableHeader>
                        <TableBody>
                          {cf.cashAccounts.map((acc) => (
                            <TableRow key={acc.accountId} className="text-xs hover:bg-muted/20">
                              <TableCell className="font-mono text-xs font-semibold text-primary">
                                {acc.accountCode}
                              </TableCell>
                              <TableCell>
                                <div className="font-medium text-foreground">{acc.accountName}</div>
                                {acc.accountNameNepali && (
                                  <div className="text-[11px] text-muted-foreground">{acc.accountNameNepali}</div>
                                )}
                              </TableCell>
                              <TableCell className="text-right font-mono">
                                {acc.openingBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                              </TableCell>
                              <TableCell className="text-right font-mono text-emerald-700 dark:text-emerald-400 font-medium">
                                +{acc.totalInflow.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                              </TableCell>
                              <TableCell className="text-right font-mono text-rose-700 dark:text-rose-400 font-medium">
                                -{acc.totalOutflow.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                              </TableCell>
                              <TableCell className="text-right font-mono font-bold">
                                {acc.closingBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                              </TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                        <tfoot>
                          <tr className="border-t-2 bg-muted/30 font-semibold text-xs">
                            <td colSpan={2} className="p-3 text-foreground font-bold">
                              कूल नगद तथा बैंक मौज्दात (Total Cash Equivalents)
                            </td>
                            <td className="p-3 text-right font-mono">
                              {cf.openingCashBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                            </td>
                            <td className="p-3 text-right font-mono text-emerald-700 dark:text-emerald-400">
                              +{cf.cashAccounts.reduce((s, a) => s + a.totalInflow, 0).toLocaleString("en-US", { minimumFractionDigits: 2 })}
                            </td>
                            <td className="p-3 text-right font-mono text-rose-700 dark:text-rose-400">
                              -{cf.cashAccounts.reduce((s, a) => s + a.totalOutflow, 0).toLocaleString("en-US", { minimumFractionDigits: 2 })}
                            </td>
                            <td className="p-3 text-right font-mono font-bold text-primary">
                              {cf.closingCashBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}
                            </td>
                          </tr>
                        </tfoot>
                      </Table>
                    </div>
                  </CardContent>
                </Card>
              </div>
            </div>
          )}
        </TabsContent>
      </Tabs>
    </div>
  );
}
