"use client";

import * as React from "react";
import {
  AlertTriangle,
  Building2,
  FileCheck2,
  FileSpreadsheet,
  Filter,
  Loader2,
  Printer,
  RotateCcw,
  Scale,
  Search,
  Users,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import {
  exportAnnexure13Csv,
  exportAnnexure13Excel,
  exportBalanceConfirmationPdf,
  exportBulkBalanceConfirmationsPdf,
  exportOneLakhPartiesExcel,
  useGetAnnexure13Query,
  useGetBalanceConfirmationQuery,
  useGetIrdAuditPartiesQuery,
  useGetOneLakhPartiesQuery,
  type PartyOptionDto,
} from "@/services/ird-audit.service";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ConsolidatedBranchToggle,
  ReportErrorBanner,
  useReportBranchScope,
} from "@/components/common/branch-scope-status";
import { PrintDocumentHeader } from "@/components/print/print-document-header";
import { ReportExportDropdown } from "@/components/reports/report-export-dropdown";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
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
import { formatMoney } from "@/lib/format";

export default function IrdAuditPackPage() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const {
    activeBranchId,
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const companyId = selectedCompany?.id ?? 1;
  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(companyId, {
    skip: !companyId,
  });

  const [fiscalYearId, setFiscalYearId] = React.useState<number | undefined>(
    fiscalSelection?.fiscalYearId ?? undefined
  );

  React.useEffect(() => {
    if (!fiscalYearId && fiscalYears.length > 0) {
      const current = fiscalYears.find((fy) => fy.active) ?? fiscalYears[0];
      if (current) {
        setFiscalYearId(current.id);
      }
    }
  }, [fiscalYearId, fiscalYears]);

  const [activeTab, setActiveTab] = React.useState<string>("one-lakh");

  // One Lakh filters
  const [thresholdInput, setThresholdInput] = React.useState<string>("100000");
  const [oneLakhPartyType, setOneLakhPartyType] = React.useState<"ALL" | "CUSTOMER" | "SUPPLIER">("ALL");

  // Shared Search across tables
  const [tableSearch, setTableSearch] = React.useState<string>("");

  // Balance Confirmation selector
  const [letterPartyTypeFilter, setLetterPartyTypeFilter] = React.useState<"ALL" | "CUSTOMER" | "SUPPLIER">("ALL");
  const [partySearch, setPartySearch] = React.useState<string>("");
  const [selectedParty, setSelectedParty] = React.useState<{ partyType: "CUSTOMER" | "SUPPLIER"; partyId: number } | null>(null);

  // Export loading indicators
  const [exportingKey, setExportingKey] = React.useState<string | null>(null);

  const parsedThreshold = React.useMemo(() => {
    const val = Number(thresholdInput);
    return Number.isFinite(val) && val >= 0 ? val : 100000;
  }, [thresholdInput]);

  const canQueryBranch = Boolean(effectiveBranchId || effectiveIncludeAllBranches);

  const oneLakhParams = React.useMemo(
    () => ({
      fiscalYearId,
      threshold: parsedThreshold,
      partyType: oneLakhPartyType,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [fiscalYearId, parsedThreshold, oneLakhPartyType, effectiveBranchId, effectiveIncludeAllBranches]
  );

  const annex13Params = React.useMemo(
    () => ({
      fiscalYearId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [fiscalYearId, effectiveBranchId, effectiveIncludeAllBranches]
  );

  const {
    data: oneLakhData,
    isLoading: isOneLakhLoading,
    isFetching: isOneLakhFetching,
    isError: isOneLakhError,
    error: oneLakhError,
    refetch: refetchOneLakh,
  } = useGetOneLakhPartiesQuery(oneLakhParams, {
    skip: !companyId || !canQueryBranch,
  });

  const {
    data: annex13Data,
    isLoading: isAnnex13Loading,
    isFetching: isAnnex13Fetching,
    isError: isAnnex13Error,
    error: annex13Error,
    refetch: refetchAnnex13,
  } = useGetAnnexure13Query(annex13Params, {
    skip: !companyId || !canQueryBranch || activeTab !== "annexure-13",
  });

  const { data: partyOptions = [], isLoading: isPartiesLoading } = useGetIrdAuditPartiesQuery(
    { partyType: letterPartyTypeFilter },
    { skip: !companyId || activeTab !== "balance-confirmation" }
  );

  const filteredPartyOptions = React.useMemo(() => {
    const q = partySearch.trim().toLowerCase();
    if (!q) return partyOptions;
    return partyOptions.filter(
      (p) =>
        p.partyName.toLowerCase().includes(q) ||
        (p.partyCode && p.partyCode.toLowerCase().includes(q)) ||
        (p.panNumber && p.panNumber.toLowerCase().includes(q))
    );
  }, [partyOptions, partySearch]);

  React.useEffect(() => {
    if (!selectedParty && filteredPartyOptions.length > 0 && activeTab === "balance-confirmation") {
      const first = filteredPartyOptions[0];
      if (first) {
        setSelectedParty({
          partyType: first.partyType === "SUPPLIER" ? "SUPPLIER" : "CUSTOMER",
          partyId: first.partyId,
        });
      }
    }
  }, [filteredPartyOptions, selectedParty, activeTab]);

  const {
    data: confirmationData,
    isLoading: isConfirmationLoading,
    isFetching: isConfirmationFetching,
    isError: isConfirmationError,
    error: confirmationError,
    refetch: refetchConfirmation,
  } = useGetBalanceConfirmationQuery(
    {
      partyType: selectedParty?.partyType ?? "CUSTOMER",
      partyId: selectedParty?.partyId ?? 0,
      fiscalYearId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    {
      skip: !companyId || !canQueryBranch || !selectedParty || activeTab !== "balance-confirmation",
    }
  );

  const filteredOneLakhEntries = React.useMemo(() => {
    const entries = oneLakhData?.entries ?? [];
    const q = tableSearch.trim().toLowerCase();
    if (!q) return entries;
    return entries.filter(
      (row) =>
        row.partyName.toLowerCase().includes(q) ||
        (row.panNumber && row.panNumber.toLowerCase().includes(q)) ||
        (row.partyCode && row.partyCode.toLowerCase().includes(q))
    );
  }, [oneLakhData?.entries, tableSearch]);

  const filteredAnnex13Entries = React.useMemo(() => {
    const entries = annex13Data?.entries ?? [];
    const q = tableSearch.trim().toLowerCase();
    if (!q) return entries;
    return entries.filter(
      (row) =>
        row.partyName.toLowerCase().includes(q) ||
        (row.panNumber && row.panNumber.toLowerCase().includes(q))
    );
  }, [annex13Data?.entries, tableSearch]);

  const handleRunExport = async (key: string, fn: () => Promise<void>) => {
    try {
      setExportingKey(key);
      await fn();
      toast.success("Export downloaded successfully");
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Failed to download export");
    } finally {
      setExportingKey(null);
    }
  };

  const handleSelectPartyValue = (compositeValue: string) => {
    const [pType, idStr] = compositeValue.split(":");
    const idNum = Number(idStr);
    if ((pType === "CUSTOMER" || pType === "SUPPLIER") && Number.isFinite(idNum) && idNum > 0) {
      setSelectedParty({ partyType: pType, partyId: idNum });
    }
  };

  const activePartyOption: PartyOptionDto | undefined = React.useMemo(() => {
    if (!selectedParty) return undefined;
    return partyOptions.find(
      (p) => p.partyType === selectedParty.partyType && p.partyId === selectedParty.partyId
    );
  }, [partyOptions, selectedParty]);

  const refreshActiveTab = () => {
    if (activeTab === "one-lakh") refetchOneLakh();
    else if (activeTab === "annexure-13") refetchAnnex13();
    else if (selectedParty) refetchConfirmation();
  };

  return (
    <div className="space-y-6">
      {/* Header & Controls */}
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4 print:hidden">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <Scale className="h-7 w-7 text-primary" />
            <h1 className="text-2xl font-bold tracking-tight">
              IRD Audit Pack (आन्तरिक राजस्व परीक्षण प्याक)
            </h1>
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              isConsolidated={effectiveIncludeAllBranches}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-sm text-muted-foreground mt-1">
            One Lakh Above Party thresholds (रु १ लाख माथि), Annexure 13 (अनुसूची-१३), and Party Balance Confirmation Letters under Nepal Income Tax Act 2058.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {isCompanyWideAdmin && (
            <ConsolidatedBranchToggle
              checked={includeAllBranches}
              onCheckedChange={setIncludeAllBranches}
            />
          )}
          <Button
            variant="outline"
            size="sm"
            onClick={refreshActiveTab}
            disabled={!canQueryBranch || isOneLakhFetching || isAnnex13Fetching || isConfirmationFetching}
          >
            <RotateCcw
              className={`h-4 w-4 mr-2 ${
                isOneLakhFetching || isAnnex13Fetching || isConfirmationFetching ? "animate-spin" : ""
              }`}
            />
            Refresh
          </Button>
        </div>
      </div>

      {!canQueryBranch && (
        <BranchRequiredBanner description="Select an active branch from the header switcher (or toggle All Branches if Head Office admin) to view and export IRD Audit Pack reports." />
      )}

      {/* Global Fiscal Year & Search Strip */}
      <Card className="print:hidden">
        <CardContent className="pt-5 pb-5">
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4 items-end">
            <div>
              <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-1.5 block">
                Fiscal Year (आर्थिक वर्ष)
              </label>
              <Select
                value={fiscalYearId ? String(fiscalYearId) : ""}
                onValueChange={(v) => setFiscalYearId(Number(v))}
              >
                <SelectTrigger>
                  <SelectValue placeholder="Select Fiscal Year" />
                </SelectTrigger>
                <SelectContent>
                  {fiscalYears.map((fy) => (
                    <SelectItem key={fy.id} value={String(fy.id)}>
                      {fy.code} ({fy.startDateBs} – {fy.endDateBs})
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            {activeTab !== "balance-confirmation" && (
              <div>
                <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-1.5 block">
                  Search Party / PAN
                </label>
                <div className="relative">
                  <Search className="h-4 w-4 text-muted-foreground absolute left-2.5 top-2.5" />
                  <Input
                    value={tableSearch}
                    onChange={(e) => setTableSearch(e.target.value)}
                    placeholder="Party name, code or PAN..."
                    className="pl-8"
                  />
                </div>
              </div>
            )}

            {activeTab === "one-lakh" && (
              <>
                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-1.5 block">
                    Threshold (NPR)
                  </label>
                  <Input
                    type="number"
                    min={0}
                    step={1000}
                    value={thresholdInput}
                    onChange={(e) => setThresholdInput(e.target.value)}
                  />
                </div>
                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-1.5 block">
                    Party Scope
                  </label>
                  <Select
                    value={oneLakhPartyType}
                    onValueChange={(v) => setOneLakhPartyType(v as "ALL" | "CUSTOMER" | "SUPPLIER")}
                  >
                    <SelectTrigger>
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="ALL">All Parties (Combined PAN)</SelectItem>
                      <SelectItem value="CUSTOMER">Customers Only (Sales)</SelectItem>
                      <SelectItem value="SUPPLIER">Suppliers Only (Purchases)</SelectItem>
                    </SelectContent>
                  </Select>
                </div>
              </>
            )}
          </div>
        </CardContent>
      </Card>

      {/* Main 3 Tabs */}
      <Tabs value={activeTab} onValueChange={setActiveTab} className="space-y-4">
        <TabsList className="print:hidden grid w-full grid-cols-3 lg:w-auto lg:inline-grid">
          <TabsTrigger value="one-lakh" className="gap-1.5">
            <Users className="h-4 w-4" />
            <span>One Lakh Above (रु १ लाख माथि)</span>
          </TabsTrigger>
          <TabsTrigger value="annexure-13" className="gap-1.5">
            <FileSpreadsheet className="h-4 w-4" />
            <span>Annexure 13 (अनुसूची-१३)</span>
          </TabsTrigger>
          <TabsTrigger value="balance-confirmation" className="gap-1.5">
            <FileCheck2 className="h-4 w-4" />
            <span>Balance Confirmation Letters</span>
          </TabsTrigger>
        </TabsList>

        {/* TAB 1: ONE LAKH ABOVE PARTY */}
        <TabsContent value="one-lakh" className="space-y-4">
          {isOneLakhError && canQueryBranch && (
            <ReportErrorBanner
              error={oneLakhError}
              fallbackMessage="Could not load One Lakh Above Party report."
              onRetry={refetchOneLakh}
            />
          )}

          {oneLakhData && (
            <>
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <Card className="border-l-4 border-l-blue-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Qualifying Parties
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono">
                      {oneLakhData.totalRecords}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    Threshold &ge; NPR {formatMoney(oneLakhData.threshold)}
                  </CardContent>
                </Card>

                <Card className="border-l-4 border-l-emerald-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Net Sales (Qualifying)
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono">
                      {formatMoney(oneLakhData.totalNetSales)}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    Gross: {formatMoney(oneLakhData.totalGrossSales)}
                  </CardContent>
                </Card>

                <Card className="border-l-4 border-l-indigo-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Net Purchases (Qualifying)
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono">
                      {formatMoney(oneLakhData.totalNetPurchases)}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    Gross: {formatMoney(oneLakhData.totalGrossPurchases)}
                  </CardContent>
                </Card>

                <Card className="border-l-4 border-l-amber-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Missing PAN Warnings
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono text-amber-600">
                      {oneLakhData.missingPanCount}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    Parties crossing threshold without PAN
                  </CardContent>
                </Card>
              </div>

              <Card>
                <CardHeader className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                  <div>
                    <CardTitle className="text-base">
                      Parties Above Threshold — FY {oneLakhData.fiscalYearCode} ({oneLakhData.periodStartBs} to {oneLakhData.periodEndBs})
                    </CardTitle>
                    <CardDescription>
                      Cumulative net sales &amp; net purchases after subtracting posted credit/debit notes and excluding cancelled/draft invoices.
                    </CardDescription>
                  </div>
                  <ReportExportDropdown
                    onExportExcel={() =>
                      handleRunExport("one-lakh-xlsx", () => exportOneLakhPartiesExcel(oneLakhParams))
                    }
                    onPrint={() => window.print()}
                    isExportingExcel={exportingKey === "one-lakh-xlsx"}
                    disabled={!canQueryBranch || oneLakhData.entries.length === 0}
                  />
                </CardHeader>
                <CardContent>
                  {isOneLakhLoading ? (
                    <div className="flex items-center justify-center py-12 text-muted-foreground">
                      <Loader2 className="h-5 w-5 animate-spin mr-2" />
                      Loading One Lakh Above Party report...
                    </div>
                  ) : filteredOneLakhEntries.length === 0 ? (
                    <div className="text-center py-12 text-muted-foreground text-sm">
                      No parties cross NPR {formatMoney(oneLakhData.threshold)} for the selected scope.
                    </div>
                  ) : (
                    <div className="overflow-x-auto">
                      <Table>
                        <TableHeader>
                          <TableRow>
                            <TableHead>S.N.</TableHead>
                            <TableHead>Type</TableHead>
                            <TableHead>Party Name</TableHead>
                            <TableHead>PAN Number</TableHead>
                            <TableHead className="text-right">Net Sales</TableHead>
                            <TableHead className="text-right">Sales VAT</TableHead>
                            <TableHead className="text-right">Gross Sales</TableHead>
                            <TableHead className="text-right">Net Purchases</TableHead>
                            <TableHead className="text-right">Purchase VAT</TableHead>
                            <TableHead className="text-right">Gross Purchases</TableHead>
                            <TableHead className="text-right">Total Net Activity</TableHead>
                          </TableRow>
                        </TableHeader>
                        <TableBody>
                          {filteredOneLakhEntries.map((row, idx) => (
                            <TableRow key={row.partyKey}>
                              <TableCell className="font-mono text-xs">{idx + 1}</TableCell>
                              <TableCell>
                                <Badge variant={row.partyType === "BOTH" ? "default" : "secondary"}>
                                  {row.partyType}
                                </Badge>
                              </TableCell>
                              <TableCell className="font-medium">
                                <div>{row.partyName}</div>
                                {row.partyCode && (
                                  <div className="text-xs text-muted-foreground">{row.partyCode}</div>
                                )}
                              </TableCell>
                              <TableCell>
                                {row.missingPan ? (
                                  <Badge variant="outline" className="border-amber-500 text-amber-700 bg-amber-50 gap-1">
                                    <AlertTriangle className="h-3 w-3" />
                                    MISSING PAN
                                  </Badge>
                                ) : (
                                  <span className="font-mono text-xs">{row.panNumber}</span>
                                )}
                              </TableCell>
                              <TableCell className="text-right font-mono">{formatMoney(row.netTaxableSales)}</TableCell>
                              <TableCell className="text-right font-mono text-muted-foreground">{formatMoney(row.salesVat)}</TableCell>
                              <TableCell className="text-right font-mono">{formatMoney(row.grossSales)}</TableCell>
                              <TableCell className="text-right font-mono">{formatMoney(row.netTaxablePurchases)}</TableCell>
                              <TableCell className="text-right font-mono text-muted-foreground">{formatMoney(row.purchaseVat)}</TableCell>
                              <TableCell className="text-right font-mono">{formatMoney(row.grossPurchases)}</TableCell>
                              <TableCell className="text-right font-mono font-semibold">{formatMoney(row.totalNetActivity)}</TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </div>
                  )}
                </CardContent>
              </Card>
            </>
          )}
        </TabsContent>

        {/* TAB 2: ANNEXURE 13 */}
        <TabsContent value="annexure-13" className="space-y-4">
          {isAnnex13Error && canQueryBranch && (
            <ReportErrorBanner
              error={annex13Error}
              fallbackMessage="Could not load Annexure 13 report."
              onRetry={refetchAnnex13}
            />
          )}

          {isAnnex13Loading && canQueryBranch && (
            <Card>
              <CardContent className="flex items-center justify-center py-12 text-muted-foreground">
                <Loader2 className="h-5 w-5 animate-spin mr-2" />
                Loading Annexure 13 (अनुसूची-१३)...
              </CardContent>
            </Card>
          )}

          {annex13Data && (
            <>
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <Card className="border-l-4 border-l-blue-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Listed Parties
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono">
                      {annex13Data.totalRecords}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    Missing PAN: {annex13Data.missingPanCount}
                  </CardContent>
                </Card>

                <Card className="border-l-4 border-l-emerald-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Total Net Sales (खुद बिक्री)
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono">
                      {formatMoney(annex13Data.totalNetSales)}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    VAT: {formatMoney(annex13Data.totalSalesVat)}
                  </CardContent>
                </Card>

                <Card className="border-l-4 border-l-indigo-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Total Net Purchases (खुद खरिद)
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono">
                      {formatMoney(annex13Data.totalNetPurchases)}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    VAT: {formatMoney(annex13Data.totalPurchaseVat)}
                  </CardContent>
                </Card>

                <Card className="border-l-4 border-l-slate-500">
                  <CardHeader className="pb-2">
                    <CardDescription className="text-xs font-semibold uppercase">
                      Walk-in POS Sales
                    </CardDescription>
                    <CardTitle className="text-2xl font-bold font-mono">
                      {formatMoney(annex13Data.walkInPosSummary?.grossSales ?? 0)}
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="pt-0 text-xs text-muted-foreground">
                    {annex13Data.walkInPosSummary?.transactionCount ?? 0} anonymous POS txns (footnote)
                  </CardContent>
                </Card>
              </div>

              <Card>
                <CardHeader className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                  <div>
                    <CardTitle className="text-base">
                      Annexure 13 (अनुसूची-१३) — FY {annex13Data.fiscalYearCode} ({annex13Data.periodStartBs} to {annex13Data.periodEndBs})
                    </CardTitle>
                    <CardDescription>
                      Party-wise opening balance, cash vs. credit sales &amp; purchases, VAT, and closing GL balance merged cleanly on PAN.
                    </CardDescription>
                  </div>
                  <ReportExportDropdown
                    onExportExcel={() =>
                      handleRunExport("annex13-xlsx", () => exportAnnexure13Excel(annex13Params))
                    }
                    onExportCsv={() =>
                      handleRunExport("annex13-csv", () => exportAnnexure13Csv(annex13Params))
                    }
                    onPrint={() => window.print()}
                    isExportingExcel={exportingKey === "annex13-xlsx"}
                    disabled={!canQueryBranch || annex13Data.entries.length === 0}
                  />
                </CardHeader>
                <CardContent className="space-y-4">
                  {filteredAnnex13Entries.length === 0 ? (
                    <div className="text-center py-10 text-muted-foreground text-sm">
                      No party activity found for Annexure 13 in this fiscal year &amp; branch.
                    </div>
                  ) : (
                    <div className="overflow-x-auto">
                      <Table>
                        <TableHeader>
                          <TableRow>
                            <TableHead>S.N.</TableHead>
                            <TableHead>Type</TableHead>
                            <TableHead>Party Name</TableHead>
                            <TableHead>PAN Number</TableHead>
                            <TableHead className="text-right">Opening Bal.</TableHead>
                            <TableHead className="text-right">Net Sales</TableHead>
                            <TableHead className="text-right">Cash Sales</TableHead>
                            <TableHead className="text-right">Credit Sales</TableHead>
                            <TableHead className="text-right">Net Purchases</TableHead>
                            <TableHead className="text-right">Cash Purch.</TableHead>
                            <TableHead className="text-right">Credit Purch.</TableHead>
                            <TableHead className="text-right">Closing Bal.</TableHead>
                          </TableRow>
                        </TableHeader>
                        <TableBody>
                          {filteredAnnex13Entries.map((row) => (
                            <TableRow key={row.partyKey}>
                              <TableCell className="font-mono text-xs">{row.sn}</TableCell>
                              <TableCell>
                                <Badge variant={row.partyType === "BOTH" ? "default" : "secondary"}>
                                  {row.partyType}
                                </Badge>
                              </TableCell>
                              <TableCell className="font-medium">{row.partyName}</TableCell>
                              <TableCell>
                                {row.missingPan ? (
                                  <Badge variant="outline" className="border-amber-500 text-amber-700 bg-amber-50">
                                    MISSING PAN
                                  </Badge>
                                ) : (
                                  <span className="font-mono text-xs">{row.panNumber}</span>
                                )}
                              </TableCell>
                              <TableCell className="text-right font-mono">
                                {formatMoney(row.openingBalance)}{" "}
                                <span className="text-[11px] text-muted-foreground">{row.openingBalanceSide}</span>
                              </TableCell>
                              <TableCell className="text-right font-mono">{formatMoney(row.netTaxableSales)}</TableCell>
                              <TableCell className="text-right font-mono text-muted-foreground">{formatMoney(row.cashSales)}</TableCell>
                              <TableCell className="text-right font-mono text-muted-foreground">{formatMoney(row.creditSales)}</TableCell>
                              <TableCell className="text-right font-mono">{formatMoney(row.netTaxablePurchases)}</TableCell>
                              <TableCell className="text-right font-mono text-muted-foreground">{formatMoney(row.cashPurchases)}</TableCell>
                              <TableCell className="text-right font-mono text-muted-foreground">{formatMoney(row.creditPurchases)}</TableCell>
                              <TableCell className="text-right font-mono font-semibold">
                                {formatMoney(row.closingBalance)}{" "}
                                <span className="text-[11px] text-muted-foreground">{row.closingBalanceSide}</span>
                              </TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </div>
                  )}

                  {annex13Data.walkInPosSummary && annex13Data.walkInPosSummary.transactionCount > 0 && (
                    <div className="rounded-lg border border-dashed border-border bg-muted/30 p-3 text-xs flex flex-wrap items-center justify-between gap-2">
                      <div>
                        <span className="font-semibold">Walk-in POS Customers Footnote (Anonymous / Below Threshold): </span>
                        <span>{annex13Data.walkInPosSummary.transactionCount} completed un-invoiced POS receipts</span>
                      </div>
                      <div className="font-mono">
                        Net: {formatMoney(annex13Data.walkInPosSummary.netTaxableSales)} | VAT:{" "}
                        {formatMoney(annex13Data.walkInPosSummary.salesVat)} | Gross:{" "}
                        {formatMoney(annex13Data.walkInPosSummary.grossSales)}
                      </div>
                    </div>
                  )}
                </CardContent>
              </Card>
            </>
          )}
        </TabsContent>

        {/* TAB 3: BALANCE CONFIRMATION LETTERS */}
        <TabsContent value="balance-confirmation" className="space-y-4">
          <Card className="print:hidden">
            <CardContent className="pt-5 pb-5">
              <div className="grid grid-cols-1 md:grid-cols-4 gap-4 items-end">
                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-1.5 block">
                    Party Category
                  </label>
                  <Select
                    value={letterPartyTypeFilter}
                    onValueChange={(v) => {
                      setLetterPartyTypeFilter(v as "ALL" | "CUSTOMER" | "SUPPLIER");
                      setSelectedParty(null);
                    }}
                  >
                    <SelectTrigger>
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="ALL">All Parties</SelectItem>
                      <SelectItem value="CUSTOMER">Customers (Debtors)</SelectItem>
                      <SelectItem value="SUPPLIER">Suppliers (Creditors)</SelectItem>
                    </SelectContent>
                  </Select>
                </div>

                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-1.5 block">
                    Filter Party List
                  </label>
                  <div className="relative">
                    <Filter className="h-4 w-4 text-muted-foreground absolute left-2.5 top-2.5" />
                    <Input
                      value={partySearch}
                      onChange={(e) => setPartySearch(e.target.value)}
                      placeholder="Filter by name, code, PAN..."
                      className="pl-8"
                    />
                  </div>
                </div>

                <div>
                  <label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mb-1.5 block">
                    Select Party
                  </label>
                  <Select
                    value={selectedParty ? `${selectedParty.partyType}:${selectedParty.partyId}` : ""}
                    onValueChange={handleSelectPartyValue}
                    disabled={isPartiesLoading || filteredPartyOptions.length === 0}
                  >
                    <SelectTrigger>
                      <SelectValue placeholder={isPartiesLoading ? "Loading parties..." : "Select a party"} />
                    </SelectTrigger>
                    <SelectContent>
                      {filteredPartyOptions.map((opt) => (
                        <SelectItem
                          key={`${opt.partyType}:${opt.partyId}`}
                          value={`${opt.partyType}:${opt.partyId}`}
                        >
                          [{opt.partyType === "CUSTOMER" ? "CUST" : "SUPP"}] {opt.partyName}
                          {opt.panNumber ? ` — PAN ${opt.panNumber}` : " — Missing PAN"}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>

                <div className="flex flex-wrap gap-2 justify-end">
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => window.print()}
                    disabled={!confirmationData}
                  >
                    <Printer className="h-4 w-4 mr-1.5" />
                    Print Letter
                  </Button>
                  <ReportExportDropdown
                    label="PDF Actions"
                    onExportPdf={
                      selectedParty
                        ? () =>
                            handleRunExport("single-pdf", () =>
                              exportBalanceConfirmationPdf({
                                ...annex13Params,
                                partyType: selectedParty.partyType,
                                partyId: selectedParty.partyId,
                              })
                            )
                        : undefined
                    }
                    extraItems={[
                      {
                        key: "bulk-pdf",
                        label: "Download Bulk Confirmation PDF (All Active)",
                        description: "Combined multi-page A4 PDF for all parties with activity",
                        icon: <Building2 className="h-4 w-4" />,
                        onClick: () =>
                          handleRunExport("bulk-pdf", () =>
                            exportBulkBalanceConfirmationsPdf({
                              ...annex13Params,
                              partyType: letterPartyTypeFilter,
                            })
                          ),
                      },
                    ]}
                    isExportingPdf={exportingKey === "single-pdf" || exportingKey === "bulk-pdf"}
                    disabled={!canQueryBranch}
                  />
                </div>
              </div>
            </CardContent>
          </Card>

          {isConfirmationError && canQueryBranch && (
            <ReportErrorBanner
              error={confirmationError}
              fallbackMessage="Could not load Balance Confirmation Letter for the selected party."
              onRetry={refetchConfirmation}
            />
          )}

          {isConfirmationLoading && canQueryBranch && (
            <Card>
              <CardContent className="flex items-center justify-center py-12 text-muted-foreground">
                <Loader2 className="h-5 w-5 animate-spin mr-2" />
                Generating Balance Confirmation preview...
              </CardContent>
            </Card>
          )}

          {!isConfirmationLoading && confirmationData && (
            <Card className="max-w-4xl mx-auto border shadow-sm print:border-0 print:shadow-none">
              <CardContent className="p-8 space-y-6">
                <PrintDocumentHeader
                  company={selectedCompany}
                  companyName={confirmationData.companyName}
                  companyAddress={confirmationData.companyAddress}
                  panNumber={confirmationData.companyPan}
                  phone={confirmationData.companyPhone}
                  email={confirmationData.companyEmail}
                  documentTitle="BALANCE CONFIRMATION LETTER (मौज्दात प्रमाणीकरण पत्र)"
                  documentSubtitle={`As of ${confirmationData.asOfDateBs} BS (${confirmationData.asOfDateAd} AD)`}
                  fiscalYear={`${confirmationData.fiscalYearCode} (${confirmationData.periodStartBs} – ${confirmationData.periodEndBs})`}
                  variant="a4"
                />

                {confirmationData.missingPan && (
                  <div className="rounded-md border border-amber-300 bg-amber-50 px-3 py-2 text-xs text-amber-900 flex items-center gap-2 print:hidden">
                    <AlertTriangle className="h-4 w-4 text-amber-600 shrink-0" />
                    <span>
                      <strong>Missing PAN Warning:</strong>{" "}
                      {activePartyOption?.partyName || confirmationData.partyName} does not have a PAN/VAT number recorded in master data.
                    </span>
                  </div>
                )}

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4 rounded-lg border bg-muted/20 p-4 text-sm">
                  <div className="space-y-1">
                    <div className="text-xs font-semibold uppercase text-muted-foreground">
                      To Party ({confirmationData.partyType})
                    </div>
                    <div className="font-semibold text-base">{confirmationData.partyName}</div>
                    <div className="text-muted-foreground">
                      Code: <span className="font-mono">{confirmationData.partyCode || "—"}</span> | PAN:{" "}
                      <span className="font-mono">
                        {confirmationData.missingPan ? "MISSING" : confirmationData.partyPan}
                      </span>
                    </div>
                    {confirmationData.partyAddress && (
                      <div className="text-muted-foreground">Address: {confirmationData.partyAddress}</div>
                    )}
                    {(confirmationData.partyPhone || confirmationData.partyEmail) && (
                      <div className="text-muted-foreground">
                        Tel: {confirmationData.partyPhone || "—"} | Email: {confirmationData.partyEmail || "—"}
                      </div>
                    )}
                  </div>

                  <div className="space-y-1 md:text-right">
                    <div className="text-xs font-semibold uppercase text-muted-foreground">
                      Statement Period
                    </div>
                    <div>
                      Fiscal Year: <span className="font-semibold">{confirmationData.fiscalYearCode}</span>
                    </div>
                    <div className="text-muted-foreground">
                      BS: {confirmationData.periodStartBs} to {confirmationData.periodEndBs}
                    </div>
                    <div className="text-muted-foreground">
                      AD: {confirmationData.periodStartAd} to {confirmationData.periodEndAd}
                    </div>
                    <div className="font-medium">
                      As-Of Date: {confirmationData.asOfDateBs} BS ({confirmationData.asOfDateAd} AD)
                    </div>
                  </div>
                </div>

                <p className="text-sm leading-relaxed text-foreground">
                  Dear Sir / Madam,
                  <br />
                  In connection with our annual statutory audit and IRD compliance verification for Fiscal Year{" "}
                  <strong>{confirmationData.fiscalYearCode}</strong>, please confirm the closing balance of your
                  account as per our General Ledger subledger records summarized below:
                </p>

                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>GL Subledger Particulars</TableHead>
                      <TableHead className="text-right">Amount (NPR)</TableHead>
                      <TableHead className="text-center w-20">Side</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    <TableRow>
                      <TableCell>Opening Balance (Brought Forward)</TableCell>
                      <TableCell className="text-right font-mono">{formatMoney(confirmationData.openingBalance)}</TableCell>
                      <TableCell className="text-center font-semibold">{confirmationData.openingSide}</TableCell>
                    </TableRow>
                    <TableRow>
                      <TableCell>Total Debit During Period (DR)</TableCell>
                      <TableCell className="text-right font-mono">{formatMoney(confirmationData.periodDebit)}</TableCell>
                      <TableCell className="text-center text-muted-foreground">DR</TableCell>
                    </TableRow>
                    <TableRow>
                      <TableCell>Total Credit During Period (CR)</TableCell>
                      <TableCell className="text-right font-mono">{formatMoney(confirmationData.periodCredit)}</TableCell>
                      <TableCell className="text-center text-muted-foreground">CR</TableCell>
                    </TableRow>
                    <TableRow className="bg-primary/5 font-semibold">
                      <TableCell>Closing Balance (As of {confirmationData.asOfDateBs} BS)</TableCell>
                      <TableCell className="text-right font-mono text-base">
                        {formatMoney(confirmationData.closingBalance)}
                      </TableCell>
                      <TableCell className="text-center font-bold">{confirmationData.closingSide}</TableCell>
                    </TableRow>
                  </TableBody>
                </Table>

                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Trade &amp; Settlement Breakdown ({confirmationData.invoiceCount} Documents)</TableHead>
                      <TableHead className="text-right">Amount (NPR)</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    <TableRow>
                      <TableCell>Total Invoiced Value (Gross)</TableCell>
                      <TableCell className="text-right font-mono">{formatMoney(confirmationData.totalInvoicedAmount)}</TableCell>
                    </TableRow>
                    <TableRow>
                      <TableCell>Total Returns / Credit &amp; Debit Notes</TableCell>
                      <TableCell className="text-right font-mono">{formatMoney(confirmationData.totalReturnedAmount)}</TableCell>
                    </TableRow>
                    <TableRow>
                      <TableCell>Total Receipts / Payments Settled</TableCell>
                      <TableCell className="text-right font-mono">{formatMoney(confirmationData.totalSettledAmount)}</TableCell>
                    </TableRow>
                    <TableRow>
                      <TableCell className="font-medium">Outstanding Document Reference Balance</TableCell>
                      <TableCell className="text-right font-mono font-semibold">
                        {formatMoney(confirmationData.outstandingInvoiceBalance)}
                      </TableCell>
                    </TableRow>
                  </TableBody>
                </Table>

                <p className="text-xs text-muted-foreground leading-relaxed">
                  Kindly verify the above closing balance of{" "}
                  <strong>
                    NPR {formatMoney(confirmationData.closingBalance)} ({confirmationData.closingSide})
                  </strong>{" "}
                  and return a signed and stamped copy of this confirmation letter. Mention any reconciling differences below.
                </p>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-6 pt-4">
                  <div className="rounded-lg border p-4 space-y-6">
                    <div className="text-xs font-semibold uppercase text-muted-foreground">
                      For {confirmationData.companyName}
                    </div>
                    <div className="border-t pt-2 text-xs space-y-1">
                      <div className="font-semibold">Authorized Signatory &amp; Company Seal</div>
                      <div className="text-muted-foreground">Name / Designation: ________________________</div>
                      <div className="text-muted-foreground">Date: ________________________</div>
                    </div>
                  </div>

                  <div className="rounded-lg border p-4 space-y-6">
                    <div className="text-xs font-semibold uppercase text-muted-foreground">
                      Confirmation by {confirmationData.partyName}
                    </div>
                    <div className="text-xs text-muted-foreground">
                      Balance Confirmed: [ ] Agreed &nbsp;&nbsp; [ ] Discrepancy Attached
                    </div>
                    <div className="border-t pt-2 text-xs space-y-1">
                      <div className="font-semibold">Authorized Signatory &amp; Party Stamp</div>
                      <div className="text-muted-foreground">Remarks: ________________________</div>
                    </div>
                  </div>
                </div>
              </CardContent>
            </Card>
          )}
        </TabsContent>
      </Tabs>
    </div>
  );
}
