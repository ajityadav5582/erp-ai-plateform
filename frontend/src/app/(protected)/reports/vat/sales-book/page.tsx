"use client";

import * as React from "react";
import { useSearchParams } from "next/navigation";
import {
  Receipt,
  Percent,
  CheckCircle2,
  TrendingUp,
  FileText,
  AlertTriangle,
  ShieldCheck,
  Building2,
  Hash,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetSalesBookQuery } from "@/services/report.service";
import { useAppSelector } from "@/store/hooks";
import { exportRowsToCsv } from "@/lib/export-utils";
import { ReportErrorBanner } from "@/components/common/branch-scope-status";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent } from "@/components/ui/card";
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
import { cn } from "@/lib/utils";
import { adToBs } from "@/lib/nepali-date";

function formatSalesDateBs(dateBs?: string, dateAd?: string): string {
  const rawBs = (dateBs ?? "").trim();
  const rawAd = (dateAd ?? "").trim().slice(0, 10);
  // Convert AD fallback dates (e.g. 2026-12-28) to BS (2083-09-13) if backend sent AD in dateBs
  if (rawAd && /^\d{4}-\d{2}-\d{2}$/.test(rawAd)) {
    const looksLikeAd = !rawBs || rawBs === rawAd || Number(rawBs.slice(0, 4)) < 2050;
    if (looksLikeAd) {
      try {
        const bs = adToBs(rawAd);
        return `${bs.year}-${String(bs.month).padStart(2, "0")}-${String(bs.day).padStart(2, "0")}`;
      } catch {
        // Fallback to rawBs / rawAd
      }
    }
  }
  return rawBs || rawAd || "—";
}

type ReportTaxMode = "general" | "vat";

function SalesBookContent() {
  const searchParams = useSearchParams();
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id;

  // Determine if the active company is officially VAT registered
  const isCompanyVatRegistered = Boolean(selectedCompany?.vatRegistered ?? fiscalSelection?.vatRegistered);

  // Set initial mode based on query param ?mode=general or ?mode=vat, otherwise default based on company VAT status
  const queryMode = searchParams.get("mode");
  const initialMode: ReportTaxMode =
    queryMode === "vat"
      ? "vat"
      : queryMode === "general"
      ? "general"
      : isCompanyVatRegistered
      ? "vat"
      : "general";

  const [taxMode, setTaxMode] = React.useState<ReportTaxMode>(initialMode);
  const [searchTerm, setSearchTerm] = React.useState("");
  const [statusFilter, setStatusFilter] = React.useState<string>("ALL");
  const [viewMode, setViewMode] = React.useState<ReportViewMode>("table");

  // Keep mode in sync if search param changes
  React.useEffect(() => {
    if (queryMode === "vat" || queryMode === "general") {
      setTaxMode(queryMode);
    }
  }, [queryMode]);

  // Fetch sales book data
  const { data: rows = [], isLoading, isFetching, isError, error, refetch } = useGetSalesBookQuery(
    {
      companyId: companyId ?? 0,
      fiscalYearId: fiscalSelection?.fiscalYearId ?? undefined,
    },
    { skip: !companyId }
  );

  // Auto-switch to cards on mobile on first mount if small screen
  React.useEffect(() => {
    if (typeof window !== "undefined" && window.innerWidth < 640) {
      setViewMode("cards");
    }
  }, []);

  // Filter rows
  const filteredRows = React.useMemo(() => {
    return rows.filter((r) => {
      const displayBs = formatSalesDateBs(r.dateBs, r.dateAd);
      const matchesSearch =
        !searchTerm.trim() ||
        r.billNumber?.toLowerCase().includes(searchTerm.toLowerCase()) ||
        r.buyerName?.toLowerCase().includes(searchTerm.toLowerCase()) ||
        r.buyerPan?.toLowerCase().includes(searchTerm.toLowerCase()) ||
        displayBs.toLowerCase().includes(searchTerm.toLowerCase());

      const matchesStatus =
        statusFilter === "ALL" ||
        (statusFilter === "COMPLETED" &&
          (!r.status ||
            r.status === "COMPLETED" ||
            r.status === "ISSUED" ||
            r.status === "PAID" ||
            r.status === "PARTIALLY_PAID")) ||
        (statusFilter === "VOID" &&
          (r.status === "VOID" || r.status === "VOIDED" || r.status === "CANCELLED"));

      return matchesSearch && matchesStatus;
    });
  }, [rows, searchTerm, statusFilter]);

  // Aggregate Totals
  const totals = React.useMemo(() => {
    return filteredRows.reduce(
      (acc, r) => ({
        totalSales: acc.totalSales + (Number(r.totalSales) || 0),
        taxableSales: acc.taxableSales + (Number(r.taxableSales) || 0),
        vatAmount: acc.vatAmount + (Number(r.vatAmount) || 0),
        exemptSales: acc.exemptSales + (Number(r.exemptSales) || 0),
        zeroRatedSales: acc.zeroRatedSales + (Number(r.zeroRatedSales) || 0),
      }),
      { totalSales: 0, taxableSales: 0, vatAmount: 0, exemptSales: 0, zeroRatedSales: 0 }
    );
  }, [filteredRows]);

  const handleExportCsv = () => {
    if (filteredRows.length === 0) {
      toast.info("No data available to export");
      return;
    }

    if (taxMode === "general") {
      // Clean General Sales Register (PAN) format: No 13% VAT / Taxable columns
      const headers = [
        "Date (BS)",
        "Date (AD)",
        "Bill Number",
        "Buyer Name",
        "Buyer PAN",
        "Total Sales (NPR)",
        "Non-Taxable / Exempt (NPR)",
        "Status",
      ];

      const rows = filteredRows.map((r) => [
        formatSalesDateBs(r.dateBs, r.dateAd),
        r.dateAd ?? "",
        r.billNumber ?? "",
        r.buyerName ?? "Walk-in Customer",
        r.buyerPan ?? "—",
        Number(r.totalSales || 0).toFixed(2),
        Number(r.exemptSales || 0).toFixed(2),
        r.status ?? "COMPLETED",
      ]);

      exportRowsToCsv({
        headers,
        rows,
        filename: `General_Sales_Register_PAN_${new Date().toISOString().slice(0, 10)}`,
      });

      toast.success("General Sales Register CSV exported successfully");
    } else {
      // Statutory VAT Sales Book (Annex 5) format
      const headers = [
        "Date (BS)",
        "Date (AD)",
        "Bill Number",
        "Buyer Name",
        "Buyer PAN",
        "Total Sales (NPR)",
        "Exempt Sales (NPR)",
        "Zero-Rated (NPR)",
        "Taxable Sales (NPR)",
        "13% VAT (NPR)",
        "Status",
      ];

      const rows = filteredRows.map((r) => [
        formatSalesDateBs(r.dateBs, r.dateAd),
        r.dateAd ?? "",
        r.billNumber ?? "",
        r.buyerName ?? "Walk-in Customer",
        r.buyerPan ?? "—",
        Number(r.totalSales || 0).toFixed(2),
        Number(r.exemptSales || 0).toFixed(2),
        Number(r.zeroRatedSales || 0).toFixed(2),
        Number(r.taxableSales || 0).toFixed(2),
        Number(r.vatAmount || 0).toFixed(2),
        r.status ?? "COMPLETED",
      ]);

      exportRowsToCsv({
        headers,
        rows,
        filename: `VAT_Sales_Book_Annex5_${new Date().toISOString().slice(0, 10)}`,
      });

      toast.success("VAT Sales Book (Annex 5) CSV exported successfully");
    }
  };

  const handleCopyJson = () => {
    if (filteredRows.length === 0) return;
    navigator.clipboard.writeText(JSON.stringify(filteredRows, null, 2));
    toast.success("Sales register data copied to clipboard");
  };

  const handlePrint = () => {
    window.print();
  };

  const STATUS_PRESETS = [
    { label: "All Bills", value: "ALL" },
    { label: "Completed", value: "COMPLETED" },
    { label: "Voided / Returns", value: "VOID" },
  ];

  const averageBillValue =
    filteredRows.length > 0 ? totals.totalSales / filteredRows.length : 0;

  return (
    <div className="flex flex-1 flex-col space-y-5 p-4 sm:p-6 lg:p-8">
      {/* Official Print Header (Visible only when printing) */}
      <div className="hidden print:block text-center border-b pb-4 mb-4">
        <h2 className="text-xs uppercase tracking-wider text-muted-foreground">
          Government of Nepal • Inland Revenue Department
        </h2>
        {taxMode === "general" ? (
          <>
            <h1 className="text-lg font-bold text-foreground">
              सामान्य बिक्री खाता (आयकर प्रयोजनार्थ) • General Sales Register
            </h1>
            <p className="text-xs font-medium">
              Company: {selectedCompany?.name ?? "ERP AI Platform"} (PAN-Registered / Non-VAT)
            </p>
          </>
        ) : (
          <>
            <h1 className="text-lg font-bold text-foreground">
              बिक्री खाता (अनुसूची ५) • VAT Sales Book (Annex 5)
            </h1>
            <p className="text-xs font-medium">
              Company: {selectedCompany?.name ?? "ERP AI Platform"}
            </p>
          </>
        )}
        <p className="text-[10px] text-muted-foreground">
          Generated Date: {new Date().toLocaleDateString()}
        </p>
      </div>

      {/* Reusable Mobile-First Header */}
      <ReportPageHeader
        title={taxMode === "general" ? "General Sales Register" : "VAT Sales Book"}
        subtitleNp={
          taxMode === "general"
            ? "सामान्य बिक्री खाता (आयकर प्रयोजन)"
            : "बिक्री खाता (अनुसूची ५)"
        }
        description={
          taxMode === "general"
            ? "Itemized sales register maintained for Income Tax turnover reporting under Nepal Income Tax Act, 2058 (आयकर ऐन, २०५८)."
            : "Official statutory sales register mandated under Rule 23(1) of Nepal Value Added Tax Rules, 2052 (मूल्य अभिवृद्धि कर नियमावली, २०५२)."
        }
        badgeText={taxMode === "general" ? "PAN / Income Tax" : "Annex 5 (VAT)"}
        badgeVariant={taxMode === "general" ? "secondary" : "default"}
        icon={taxMode === "general" ? FileText : Receipt}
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
            onExportCsv={handleExportCsv}
            onPrint={handlePrint}
            onCopyData={handleCopyJson}
            disabled={filteredRows.length === 0}
          />
        }
      />

      {isError && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Sales Book. Non-owner users must select an active branch first."
          onRetry={refetch}
        />
      )}

      {/* Mode Switcher & Company Tax Registration Indicator */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border pb-3">
        {isCompanyVatRegistered ? (
          <div className="flex items-center gap-1.5 sm:gap-2 bg-muted/60 p-1 rounded-lg border border-border/80">
            <button
              type="button"
              onClick={() => setTaxMode("vat")}
              className={cn(
                "flex items-center gap-1.5 sm:gap-2 px-3 py-1.5 rounded-md text-xs font-semibold transition-all",
                taxMode === "vat"
                  ? "bg-background text-foreground shadow-xs border border-border/80"
                  : "text-muted-foreground hover:text-foreground hover:bg-background/50"
              )}
            >
              <Receipt className="h-3.5 w-3.5 text-amber-500" />
              <span>VAT Sales Book (Annex 5)</span>
              <Badge
                variant="outline"
                className="text-[10px] px-1 py-0 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/30"
              >
                VAT Statutory
              </Badge>
            </button>

            <button
              type="button"
              onClick={() => setTaxMode("general")}
              className={cn(
                "flex items-center gap-1.5 sm:gap-2 px-3 py-1.5 rounded-md text-xs font-semibold transition-all",
                taxMode === "general"
                  ? "bg-background text-foreground shadow-xs border border-border/80"
                  : "text-muted-foreground hover:text-foreground hover:bg-background/50"
              )}
            >
              <FileText className="h-3.5 w-3.5 text-blue-500" />
              <span>General Sales Register</span>
            </button>
          </div>
        ) : (
          <div className="flex items-center gap-2">
            <Badge
              variant="secondary"
              className="text-xs px-2.5 py-1 bg-blue-500/10 text-blue-700 dark:text-blue-300 border-blue-500/30 flex items-center gap-1.5"
            >
              <ShieldCheck className="h-3.5 w-3.5 text-blue-600 dark:text-blue-400" />
              <span>General Sales Register (PAN Non-VAT)</span>
            </Badge>
            <span className="text-xs text-muted-foreground hidden sm:inline">
              Records all sales turnover for Income Tax filing (आयकर प्रयोजन)
            </span>
          </div>
        )}

        <div className="text-xs text-muted-foreground flex items-center gap-2">
          <Building2 className="h-3.5 w-3.5 text-muted-foreground" />
          <span>Registration:</span>
          <Badge
            variant={isCompanyVatRegistered ? "default" : "secondary"}
            className="text-[11px] font-medium"
          >
            {isCompanyVatRegistered ? "VAT Registered (भ्याट दर्ता)" : "PAN Only (गैर-भ्याट / पान)"}
          </Badge>
        </div>
      </div>

      {/* Compliance Guidance Banner */}
      {taxMode === "general" ? (
        <div className="rounded-xl border border-blue-500/30 bg-blue-500/5 p-3.5 sm:p-4 text-xs text-blue-950 dark:text-blue-100 flex items-start gap-3">
          <ShieldCheck className="h-5 w-5 text-blue-600 dark:text-blue-400 shrink-0 mt-0.5" />
          <div className="space-y-1">
            <p className="font-semibold text-blue-800 dark:text-blue-300">
              General Sales Register • सामान्य बिक्री खाता (आयकर प्रयोजनार्थ)
            </p>
            <p className="text-muted-foreground leading-relaxed">
              This register accounts for all POS settlements and sales receipts for annual Income Tax turnover reporting.
              {!isCompanyVatRegistered
                ? " As a PAN-only restaurant/business, all transactions are classified as non-VAT sales bills without 13% VAT, strictly conforming with IRD income tax guidelines."
                : " This view provides aggregate turnover analysis alongside your statutory VAT compliance records."}
            </p>
          </div>
        </div>
      ) : (
        !isCompanyVatRegistered && (
          <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-3.5 sm:p-4 text-xs text-amber-950 dark:text-amber-100 flex items-start gap-3">
            <AlertTriangle className="h-5 w-5 text-amber-600 dark:text-amber-400 shrink-0 mt-0.5" />
            <div className="space-y-1">
              <p className="font-semibold text-amber-800 dark:text-amber-300">
                Notice: Statutory VAT Sales Book (Annex 5) applies to VAT-Registered Businesses
              </p>
              <p className="text-muted-foreground leading-relaxed">
                Your company is registered with <strong>PAN only</strong>. Under Rule 23 of Nepal Value Added Tax Rules 2052, Annex 5 is the statutory register required for businesses that collect 13% VAT on Tax Invoices. Since your business does not charge VAT, transactions appear with 0.00 VAT liability. For official tax and accounting purposes, please use the <strong>General Sales Register</strong>.
              </p>
            </div>
          </div>
        )
      )}

      {/* Dynamic KPI Overview Grid based on active mode */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-4 print:grid-cols-4">
        <ReportMetricCard
          title="Total Gross Sales"
          value={formatMoney(totals.totalSales, "NPR")}
          subtitle="All sales turnover"
          icon={TrendingUp}
          variant="primary"
        />

        {taxMode === "general" ? (
          <>
            <ReportMetricCard
              title="Total Bills Issued"
              value={`${filteredRows.length} bills`}
              subtitle="Completed POS bills"
              icon={CheckCircle2}
              variant="purple"
            />
            <ReportMetricCard
              title="Average Bill Value"
              value={formatMoney(averageBillValue, "NPR")}
              subtitle="Per transaction average"
              icon={Hash}
              variant="success"
            />
            <ReportMetricCard
              title="Non-Taxable / Exempt"
              value={formatMoney(totals.exemptSales, "NPR")}
              subtitle={!isCompanyVatRegistered ? "PAN non-VAT revenue" : "Tax-exempt sales"}
              icon={Receipt}
              variant="warning"
            />
          </>
        ) : (
          <>
            <ReportMetricCard
              title="Taxable Sales"
              value={formatMoney(totals.taxableSales, "NPR")}
              subtitle="13% VAT base"
              icon={Receipt}
              variant="success"
            />
            <ReportMetricCard
              title="13% Output VAT"
              value={formatMoney(totals.vatAmount, "NPR")}
              subtitle="Tax liability"
              icon={Percent}
              variant="warning"
            />
            <ReportMetricCard
              title="Total Tax Invoices"
              value={`${filteredRows.length} bills`}
              subtitle={totals.exemptSales > 0 ? `Exempt: ${formatMoney(totals.exemptSales)}` : "Verified register"}
              icon={CheckCircle2}
              variant="purple"
            />
          </>
        )}
      </div>

      {/* Responsive Filter Bar */}
      <ReportFilterBar
        searchTerm={searchTerm}
        onSearchChange={setSearchTerm}
        searchPlaceholder="Filter by bill #, buyer name, PAN, BS date..."
        presets={STATUS_PRESETS}
        activePreset={statusFilter}
        onPresetSelect={setStatusFilter}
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
              Failed to load sales register data. Please retry.
            </Card>
          ) : filteredRows.length === 0 ? (
            <Card className="p-8 text-center text-xs text-muted-foreground border-dashed">
              No sales bills match your current filters.
            </Card>
          ) : (
            filteredRows.map((row, idx) => (
              <Card
                key={idx}
                className="border-border/80 shadow-2xs hover:border-primary/40 transition-all"
              >
                <CardContent className="p-3.5 space-y-2.5">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-1.5 min-w-0">
                      <span className="font-mono text-xs font-bold text-foreground truncate">
                        {row.billNumber}
                      </span>
                      <Badge variant="outline" className="text-[10px] px-1.5 py-0 shrink-0">
                        {formatSalesDateBs(row.dateBs, row.dateAd)}
                      </Badge>
                    </div>
                    <Badge
                      variant={row.status === "VOID" ? "destructive" : "secondary"}
                      className="text-[10px] px-1.5 py-0 capitalize shrink-0"
                    >
                      {row.status ?? "Completed"}
                    </Badge>
                  </div>

                  <div className="text-xs">
                    <p className="font-medium text-foreground truncate">
                      {row.buyerName || "Walk-in Customer"}
                    </p>
                    <p className="text-[11px] text-muted-foreground font-mono">
                      PAN: {row.buyerPan || "—"}
                    </p>
                  </div>

                  {taxMode === "general" ? (
                    <div className="grid grid-cols-2 gap-1.5 rounded-lg bg-muted/50 p-2 text-center text-xs">
                      <div>
                        <span className="block text-[10px] text-muted-foreground">Exempt / Non-VAT</span>
                        <span className="font-semibold text-foreground">
                          {formatMoney(row.exemptSales)}
                        </span>
                      </div>
                      <div>
                        <span className="block text-[10px] text-primary">Total Gross Sales</span>
                        <span className="font-bold text-foreground">
                          {formatMoney(row.totalSales)}
                        </span>
                      </div>
                    </div>
                  ) : (
                    <div className="grid grid-cols-3 gap-1.5 rounded-lg bg-muted/50 p-2 text-center text-xs">
                      <div>
                        <span className="block text-[10px] text-muted-foreground">Taxable</span>
                        <span className="font-semibold text-foreground">
                          {formatMoney(row.taxableSales)}
                        </span>
                      </div>
                      <div>
                        <span className="block text-[10px] text-amber-600 dark:text-amber-400">13% VAT</span>
                        <span className="font-semibold text-amber-600 dark:text-amber-400">
                          {formatMoney(row.vatAmount)}
                        </span>
                      </div>
                      <div>
                        <span className="block text-[10px] text-primary">Gross</span>
                        <span className="font-bold text-foreground">
                          {formatMoney(row.totalSales)}
                        </span>
                      </div>
                    </div>
                  )}
                </CardContent>
              </Card>
            ))
          )}
        </div>
      )}

      {/* Dense Data Table (Desktop, Tablet, or when Table view selected) */}
      <div
        className={`rounded-xl border border-border/80 bg-card shadow-2xs overflow-hidden ${
          viewMode === "cards" ? "hidden sm:block" : "block"
        }`}
      >
        <div className="sm:hidden px-3 py-1.5 bg-muted/30 border-b text-[10px] text-muted-foreground flex items-center justify-between">
          <span>{taxMode === "general" ? "General Sales Register" : "VAT Sales Book"}</span>
          <span className="text-primary font-medium">Scroll horizontally ➔</span>
        </div>

        <div className="overflow-x-auto">
          <Table className="min-w-[800px] text-sm">
            <TableHeader className="bg-muted/50 sticky top-0 z-10 backdrop-blur">
              <TableRow className="border-b border-border hover:bg-transparent">
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">
                  Date (BS)
                </TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">
                  Bill Number
                </TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">
                  Buyer Name
                </TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">
                  Buyer PAN
                </TableHead>
                <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">
                  Total Sales
                </TableHead>
                <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">
                  {taxMode === "general" ? "Non-Taxable" : "Exempt"}
                </TableHead>
                {taxMode === "vat" && (
                  <>
                    <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">
                      Taxable Sales
                    </TableHead>
                    <TableHead className="text-right font-semibold text-xs uppercase tracking-wider px-4 h-11 w-28 text-amber-600 dark:text-amber-400">
                      13% VAT
                    </TableHead>
                  </>
                )}
                <TableHead className="text-center font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-24">
                  Status
                </TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableSkeletonRows columns={taxMode === "general" ? 7 : 9} />
              ) : isError ? (
                <TableErrorRow
                  columns={taxMode === "general" ? 7 : 9}
                  title="Failed to load sales register"
                  description="Could not fetch data from the POS reporting engine. Please retry."
                  onRetry={refetch}
                />
              ) : filteredRows.length === 0 ? (
                <TableRow>
                  <TableCell colSpan={taxMode === "general" ? 7 : 9} className="h-40 text-center">
                    <div className="flex flex-col items-center justify-center gap-1.5 text-muted-foreground">
                      <Receipt className="size-8 stroke-[1.5] text-muted-foreground/40" />
                      <p className="text-sm font-medium">No sales bills found</p>
                      <p className="text-xs">Adjust your search term or filters above</p>
                    </div>
                  </TableCell>
                </TableRow>
              ) : (
                filteredRows.map((row, idx) => (
                  <TableRow key={idx} className="hover:bg-muted/30 transition-colors">
                    <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">
                      {formatSalesDateBs(row.dateBs, row.dateAd)}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 font-mono font-semibold text-foreground">
                      {row.billNumber}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 max-w-[200px] truncate text-foreground font-medium">
                      {row.buyerName || "Walk-in Customer"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">
                      {row.buyerPan || "—"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right font-semibold text-foreground">
                      {formatMoney(row.totalSales)}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right text-muted-foreground">
                      {Number(row.exemptSales || 0) > 0 ? formatMoney(row.exemptSales) : "—"}
                    </TableCell>
                    {taxMode === "vat" && (
                      <>
                        <TableCell className="py-3.5 px-4 text-right font-medium text-foreground">
                          {formatMoney(row.taxableSales)}
                        </TableCell>
                        <TableCell className="py-3.5 px-4 text-right font-semibold text-amber-600 dark:text-amber-400">
                          {formatMoney(row.vatAmount)}
                        </TableCell>
                      </>
                    )}
                    <TableCell className="py-3.5 px-4 text-center">
                      <Badge
                        variant={row.status === "VOID" ? "destructive" : "secondary"}
                        className="text-xs px-2 py-0.5 capitalize"
                      >
                        {row.status ?? "Completed"}
                      </Badge>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>

            {/* Sticky Totals Footer */}
            {filteredRows.length > 0 && (
              <TableFooter className="bg-muted/70 font-bold border-t-2 border-border/80 sticky bottom-0">
                <TableRow>
                  <TableCell
                    colSpan={4}
                    className="py-3.5 px-4 text-xs uppercase tracking-wider text-foreground"
                  >
                    Total ({filteredRows.length} Bills)
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-foreground">
                    {formatMoney(totals.totalSales, "NPR")}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-muted-foreground">
                    {formatMoney(totals.exemptSales)}
                  </TableCell>
                  {taxMode === "vat" && (
                    <>
                      <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-foreground">
                        {formatMoney(totals.taxableSales)}
                      </TableCell>
                      <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-amber-600 dark:text-amber-400">
                        {formatMoney(totals.vatAmount)}
                      </TableCell>
                    </>
                  )}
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

export default function SalesBookPage() {
  return (
    <React.Suspense
      fallback={
        <div className="flex flex-1 items-center justify-center p-12 text-sm text-muted-foreground">
          Loading sales register…
        </div>
      }
    >
      <SalesBookContent />
    </React.Suspense>
  );
}
