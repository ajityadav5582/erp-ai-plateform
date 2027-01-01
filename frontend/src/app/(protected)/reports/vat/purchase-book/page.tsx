"use client";

import * as React from "react";
import Link from "next/link";
import {
  FileSpreadsheet,
  Calendar,
  Percent,
  CheckCircle2,
  TrendingDown,
  AlertCircle,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetPurchaseBookQuery } from "@/services/report.service";
import { axiosInstance } from "@/services/http-client";
import { useAppSelector } from "@/store/hooks";
import { ReportErrorBanner } from "@/components/common/branch-scope-status";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
  TableFooter,
} from "@/components/ui/table";
import { TableSkeletonRows, TableErrorRow } from "@/components/common/table-state";
import { formatMoney } from "@/lib/format";
import { ReportPageHeader } from "@/components/reports/report-page-header";
import { ReportExportDropdown } from "@/components/reports/report-export-dropdown";
import { ReportMetricCard } from "@/components/reports/report-metric-card";
import { ReportFilterBar } from "@/components/reports/report-filter-bar";
import { ReportViewToggle, type ReportViewMode } from "@/components/reports/report-view-toggle";

export default function PurchaseBookPage() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id ?? 1;
  const fiscalYearId = fiscalSelection?.fiscalYearId;
  const isCompanyVatRegistered = Boolean(selectedCompany?.vatRegistered ?? fiscalSelection?.vatRegistered);

  const [searchTerm, setSearchTerm] = React.useState("");
  const [startDateNp, setStartDateNp] = React.useState("");
  const [endDateNp, setEndDateNp] = React.useState("");
  const [isExportingExcel, setIsExportingExcel] = React.useState(false);
  const [viewMode, setViewMode] = React.useState<ReportViewMode>("table");

  // Auto-switch to cards on mobile
  React.useEffect(() => {
    if (typeof window !== "undefined" && window.innerWidth < 640) {
      setViewMode("cards");
    }
  }, []);

  const queryParams = React.useMemo(() => {
    return {
      companyId,
      fiscalYearId: fiscalYearId ?? undefined,
      startDateNp: startDateNp || undefined,
      endDateNp: endDateNp || undefined,
    };
  }, [companyId, fiscalYearId, startDateNp, endDateNp]);

  const { data, isLoading, isFetching, isError, error, refetch } = useGetPurchaseBookQuery(
    queryParams,
    { skip: !companyId }
  );

  const rows = React.useMemo(() => data?.rows ?? [], [data?.rows]);
  const totals = data?.totals ?? {
    totalPurchaseAmount: 0,
    exemptPurchaseAmount: 0,
    taxablePurchaseAmount: 0,
    inputVatAmount: 0,
    importTaxableAmount: 0,
    importVatAmount: 0,
  };

  const filteredRows = React.useMemo(() => {
    if (!searchTerm.trim()) return rows;
    const term = searchTerm.toLowerCase();
    return rows.filter(
      (r) =>
        r.invoiceNumber?.toLowerCase().includes(term) ||
        r.supplierName?.toLowerCase().includes(term) ||
        r.supplierPan?.toLowerCase().includes(term) ||
        r.mitiBs?.toLowerCase().includes(term)
    );
  }, [rows, searchTerm]);

  const handleExportExcel = async () => {
    setIsExportingExcel(true);
    try {
      const params: Record<string, string> = {};
      if (fiscalYearId) params.fiscalYearId = String(fiscalYearId);
      if (startDateNp) params.startDateNp = startDateNp;
      if (endDateNp) params.endDateNp = endDateNp;

      const response = await axiosInstance.get("/api/v1/procurement/reports/purchase-book/export-excel", {
        params,
        responseType: "blob",
      });

      const blob = response.data as Blob;
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `Purchase_Book_Annex8_${new Date().toISOString().slice(0, 10)}.xlsx`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      window.URL.revokeObjectURL(url);
      toast.success("Purchase Book Excel downloaded successfully");
    } catch (err) {
      toast.error("Failed to export Excel", {
        description: err instanceof Error ? err.message : "Network error",
      });
    } finally {
      setIsExportingExcel(false);
    }
  };

  const handleExportCsv = () => {
    if (filteredRows.length === 0) {
      toast.info("No data available to export");
      return;
    }
    const headers = [
      "Miti (BS)",
      "Date (AD)",
      "Invoice #",
      "Supplier Name",
      "Supplier PAN",
      "Total Purchase (NPR)",
      "Exempt Purchase (NPR)",
      "Taxable Purchase (NPR)",
      "Input VAT (NPR)",
      "Import Taxable (NPR)",
      "Import VAT (NPR)",
      "Capital Asset",
    ];

    const csvData = filteredRows.map((r) => [
      `"${r.mitiBs ?? ""}"`,
      `"${r.dateAd ?? ""}"`,
      `"${r.invoiceNumber ?? ""}"`,
      `"${(r.supplierName ?? "").replace(/"/g, '""')}"`,
      `"${r.supplierPan ?? "—"}"`,
      Number(r.totalPurchaseAmount || 0).toFixed(2),
      Number(r.exemptPurchaseAmount || 0).toFixed(2),
      Number(r.taxablePurchaseAmount || 0).toFixed(2),
      Number(r.inputVatAmount || 0).toFixed(2),
      Number(r.importTaxableAmount || 0).toFixed(2),
      Number(r.importVatAmount || 0).toFixed(2),
      r.capitalAsset ? "Yes" : "No",
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8," +
      [headers.join(","), ...csvData.map((e) => e.join(","))].join("\n");

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute("download", `VAT_Purchase_Book_Annex8_${new Date().toISOString().slice(0, 10)}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Purchase Book CSV exported successfully");
  };

  const handleCopyJson = () => {
    if (filteredRows.length === 0) return;
    navigator.clipboard.writeText(JSON.stringify(filteredRows, null, 2));
    toast.success("Purchase Book data copied to clipboard");
  };

  const handlePrint = () => {
    window.print();
  };

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Official Print Header */}
      <div className="hidden print:block text-center border-b pb-4 mb-4">
        <h2 className="text-xs uppercase tracking-wider text-muted-foreground">Government of Nepal • Inland Revenue Department</h2>
        <h1 className="text-lg font-bold text-foreground">खरिद खाता (अनुसूची ७) • VAT Purchase Book (Annex 7)</h1>
        <p className="text-xs font-medium">Company: {selectedCompany?.name ?? "ERP AI Platform"}</p>
        <p className="text-[10px] text-muted-foreground">Generated Date: {new Date().toLocaleDateString()}</p>
      </div>

      {/* Header */}
      <ReportPageHeader
        title="VAT Purchase Book"
        subtitleNp="खरिद खाता (अनुसूची ७)"
        description="Statutory register of local and imported goods and services purchases under Rule 23(1) of Nepal VAT Rules, 2052."
        badgeText="Annex 7"
        badgeVariant="default"
        icon={FileSpreadsheet}
        companyName={selectedCompany?.name}
        companyType={selectedCompany?.businessType}
        activeBranchId={activeBranchId}
        activeBranchName={activeBranchName}
        branchFallbackLabel="All Branches (Owner Only)"
        fiscalYearActive={!!fiscalSelection?.fiscalYearId}
        onRefresh={refetch}
        isRefreshing={isFetching}
        actions={
          <ReportExportDropdown
            onExportExcel={handleExportExcel}
            onExportCsv={handleExportCsv}
            onPrint={handlePrint}
            onCopyData={handleCopyJson}
            isExportingExcel={isExportingExcel}
            disabled={filteredRows.length === 0}
          />
        }
      />

      {isError && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Purchase Book. Non-owner users must select an active branch first."
          onRetry={refetch}
        />
      )}

      {/* Advisory Guard for PAN-only companies */}
      {!isCompanyVatRegistered && (
        <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-3.5 sm:p-4 text-xs text-amber-950 dark:text-amber-100 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-start gap-3">
            <AlertCircle className="h-5 w-5 text-amber-600 dark:text-amber-400 shrink-0 mt-0.5" />
            <div className="space-y-0.5">
              <p className="font-semibold text-amber-800 dark:text-amber-300">
                Notice: Statutory VAT Purchase Book (Annex 7) is for VAT-Registered Businesses
              </p>
              <p className="text-muted-foreground leading-relaxed">
                Your active company (<strong>{selectedCompany?.name}</strong>) is registered with <strong>PAN only</strong>. Non-VAT businesses do not claim input VAT credits; total supplier invoices are recorded directly to expenses.
              </p>
            </div>
          </div>
          <Link
            href="/purchase-invoices"
            className="shrink-0 inline-flex items-center justify-center gap-1.5 px-3 py-1.5 rounded-lg bg-background border border-border text-xs font-semibold text-foreground hover:bg-muted transition-colors"
          >
            View Purchase Invoices
          </Link>
        </div>
      )}

      {/* KPI Overview Grid */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-4 print:grid-cols-4">
        <ReportMetricCard
          title="Total Purchases"
          value={formatMoney(totals.totalPurchaseAmount, "NPR")}
          subtitle="Gross procurement"
          icon={TrendingDown}
          variant="primary"
        />
        <ReportMetricCard
          title="Taxable Purchases"
          value={formatMoney(Number(totals.taxablePurchaseAmount || 0) + Number(totals.importTaxableAmount || 0), "NPR")}
          subtitle="Local & import VAT base"
          icon={FileSpreadsheet}
          variant="success"
        />
        <ReportMetricCard
          title="Claimable Input VAT"
          value={formatMoney(Number(totals.inputVatAmount || 0) + Number(totals.importVatAmount || 0), "NPR")}
          subtitle="Tax credit deductible"
          icon={Percent}
          variant="warning"
        />
        <ReportMetricCard
          title="Total Invoices"
          value={`${filteredRows.length} bills`}
          subtitle={totals.exemptPurchaseAmount > 0 ? `Exempt: ${formatMoney(totals.exemptPurchaseAmount)}` : "Verified register"}
          icon={CheckCircle2}
          variant="purple"
        />
      </div>

      {/* Filter Bar with BS Date Range */}
      <ReportFilterBar
        searchTerm={searchTerm}
        onSearchChange={setSearchTerm}
        searchPlaceholder="Filter by supplier name, PAN, invoice #, BS miti..."
        extraFilters={
          <div className="flex flex-wrap items-center gap-2 w-full sm:w-auto">
            <span className="text-[11px] font-medium text-muted-foreground flex items-center gap-1">
              <Calendar className="size-3" /> Miti Range (BS):
            </span>
            <div className="flex items-center gap-1.5 flex-1 sm:flex-initial">
              <Input
                type="text"
                placeholder="From: YYYY-MM-DD"
                value={startDateNp}
                onChange={(e) => setStartDateNp(e.target.value)}
                className="h-7 w-28 sm:w-32 text-xs"
              />
              <span className="text-muted-foreground text-xs">to</span>
              <Input
                type="text"
                placeholder="To: YYYY-MM-DD"
                value={endDateNp}
                onChange={(e) => setEndDateNp(e.target.value)}
                className="h-7 w-28 sm:w-32 text-xs"
              />
              {(startDateNp || endDateNp) && (
                <button
                  type="button"
                  onClick={() => {
                    setStartDateNp("");
                    setEndDateNp("");
                  }}
                  className="text-xs text-muted-foreground hover:text-foreground underline px-1"
                >
                  Clear
                </button>
              )}
            </div>
          </div>
        }
        rightSlot={
          <ReportViewToggle
            value={viewMode}
            onChange={setViewMode}
            rowCount={filteredRows.length}
          />
        }
      />

      {/* Mobile Touch Cards View */}
      {viewMode === "cards" && (
        <div className="space-y-3 sm:hidden print:hidden">
          {isLoading ? (
            <div className="space-y-2.5">
              {[1, 2, 3, 4].map((i) => (
                <div key={i} className="h-28 rounded-xl bg-muted/40 animate-pulse border" />
              ))}
            </div>
          ) : isError ? (
            <Card className="p-6 text-center text-xs text-destructive">
              Failed to load purchase book data. Please retry.
            </Card>
          ) : filteredRows.length === 0 ? (
            <Card className="p-8 text-center text-xs text-muted-foreground border-dashed">
              No purchase bills found matching current filters.
            </Card>
          ) : (
            filteredRows.map((row, idx) => (
              <Card key={idx} className="border-border/80 shadow-2xs hover:border-primary/40 transition-all">
                <CardContent className="p-3.5 space-y-2.5">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-1.5 min-w-0">
                      <span className="font-mono text-xs font-bold text-foreground truncate">
                        {row.invoiceNumber}
                      </span>
                      <Badge variant="outline" className="text-[10px] px-1.5 py-0 shrink-0">
                        {row.mitiBs}
                      </Badge>
                    </div>
                    {row.capitalAsset && (
                      <Badge variant="secondary" className="text-[10px] px-1.5 py-0">
                        Capital Asset
                      </Badge>
                    )}
                  </div>

                  <div className="text-xs">
                    <p className="font-medium text-foreground truncate">
                      {row.supplierName}
                    </p>
                    <p className="text-[11px] text-muted-foreground font-mono">
                      PAN: {row.supplierPan || "—"}
                    </p>
                  </div>

                  <div className="grid grid-cols-3 gap-1.5 rounded-lg bg-muted/50 p-2 text-center text-xs">
                    <div>
                      <span className="block text-[10px] text-muted-foreground">Taxable</span>
                      <span className="font-semibold text-foreground">
                        {formatMoney(Number(row.taxablePurchaseAmount || 0) + Number(row.importTaxableAmount || 0))}
                      </span>
                    </div>
                    <div>
                      <span className="block text-[10px] text-emerald-600 dark:text-emerald-400">Input VAT</span>
                      <span className="font-semibold text-emerald-600 dark:text-emerald-400">
                        {formatMoney(Number(row.inputVatAmount || 0) + Number(row.importVatAmount || 0))}
                      </span>
                    </div>
                    <div>
                      <span className="block text-[10px] text-primary">Gross</span>
                      <span className="font-bold text-foreground">
                        {formatMoney(row.totalPurchaseAmount)}
                      </span>
                    </div>
                  </div>
                </CardContent>
              </Card>
            ))
          )}
        </div>
      )}

      {/* Dense Table View */}
      <div
        className={`rounded-xl border border-border/80 bg-card shadow-2xs overflow-hidden ${
          viewMode === "cards" ? "hidden sm:block" : "block"
        }`}
      >
        <div className="sm:hidden px-3 py-1.5 bg-muted/30 border-b text-[10px] text-muted-foreground flex items-center justify-between">
          <span>Purchase Register Ledger</span>
          <span className="text-primary font-medium">Scroll horizontally ➔</span>
        </div>

        <div className="overflow-x-auto">
          <Table className="min-w-[900px] text-sm">
            <TableHeader className="bg-muted/50 sticky top-0 z-10 backdrop-blur">
              <TableRow className="border-b border-border hover:bg-transparent">
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Miti (BS)</TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Invoice #</TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Supplier Name</TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Supplier PAN</TableHead>
                <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Total Purchase</TableHead>
                <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Exempt</TableHead>
                <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Taxable Purchase</TableHead>
                <TableHead className="text-right font-semibold text-xs uppercase tracking-wider px-4 h-11 w-28 text-emerald-600 dark:text-emerald-400">
                  Input VAT
                </TableHead>
                <TableHead className="text-center font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-24">Type</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableSkeletonRows columns={9} />
              ) : isError ? (
                <TableErrorRow
                  columns={9}
                  title="Failed to load purchase book"
                  description="Could not fetch data from the procurement reporting service."
                  onRetry={refetch}
                />
              ) : filteredRows.length === 0 ? (
                <TableRow>
                  <TableCell colSpan={9} className="h-40 text-center">
                    <div className="flex flex-col items-center justify-center gap-1.5 text-muted-foreground">
                      <FileSpreadsheet className="size-8 stroke-[1.5] text-muted-foreground/40" />
                      <p className="text-sm font-medium">No purchase invoices found</p>
                      <p className="text-xs">Adjust your search query or date range</p>
                    </div>
                  </TableCell>
                </TableRow>
              ) : (
                filteredRows.map((row, idx) => (
                  <TableRow key={idx} className="hover:bg-muted/30 transition-colors">
                    <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">
                      {row.mitiBs || "—"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 font-mono font-semibold text-foreground">
                      <div>{row.invoiceNumber}</div>
                      {row.customDeclarationNumber && (
                        <div className="mt-0.5 text-[10px] font-normal text-primary">
                          प्रज्ञापन पत्र: {row.customDeclarationNumber}
                        </div>
                      )}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 max-w-[200px] truncate text-foreground font-medium">
                      {row.supplierName}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">
                      {row.supplierPan || "—"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right font-semibold text-foreground">
                      {formatMoney(row.totalPurchaseAmount)}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right text-muted-foreground">
                      {Number(row.exemptPurchaseAmount || 0) > 0 ? formatMoney(row.exemptPurchaseAmount) : "—"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right font-medium text-foreground">
                      {formatMoney(Number(row.taxablePurchaseAmount || 0) + Number(row.importTaxableAmount || 0))}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right font-semibold text-emerald-600 dark:text-emerald-400">
                      {formatMoney(Number(row.inputVatAmount || 0) + Number(row.importVatAmount || 0))}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-center">
                      {row.capitalAsset ? (
                        <Badge variant="outline" className="text-xs px-2 py-0.5 border-primary/40 text-primary">
                          Asset
                        </Badge>
                      ) : (
                        <Badge variant="secondary" className="text-xs px-2 py-0.5">
                          General
                        </Badge>
                      )}
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>

            {filteredRows.length > 0 && (
              <TableFooter className="bg-muted/70 font-bold border-t-2 border-border/80 sticky bottom-0">
                <TableRow>
                  <TableCell colSpan={4} className="py-3.5 px-4 text-xs uppercase tracking-wider text-foreground">
                    Total ({filteredRows.length} Invoices)
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-foreground">
                    {formatMoney(totals.totalPurchaseAmount, "NPR")}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-muted-foreground">
                    {formatMoney(totals.exemptPurchaseAmount)}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-foreground">
                    {formatMoney(Number(totals.taxablePurchaseAmount || 0) + Number(totals.importTaxableAmount || 0))}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-emerald-600 dark:text-emerald-400">
                    {formatMoney(Number(totals.inputVatAmount || 0) + Number(totals.importVatAmount || 0))}
                  </TableCell>
                  <TableCell className="py-3.5 px-4" />
                </TableRow>
              </TableFooter>
            )}
          </Table>
        </div>
      </div>
    </div>
  );
}
