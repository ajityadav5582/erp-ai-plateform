"use client";

import * as React from "react";
import {
  RotateCcw,
  Percent,
  CheckCircle2,
  Receipt,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetCreditNotesQuery } from "@/services/report.service";
import { useAppSelector } from "@/store/hooks";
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

export default function CreditNotesPage() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id ?? 1;

  const [searchTerm, setSearchTerm] = React.useState("");
  const [statusFilter, setStatusFilter] = React.useState<string>("ALL");
  const [viewMode, setViewMode] = React.useState<ReportViewMode>("table");

  // Auto-switch to cards on mobile
  React.useEffect(() => {
    if (typeof window !== "undefined" && window.innerWidth < 640) {
      setViewMode("cards");
    }
  }, []);

  const { data: rows = [], isLoading, isFetching, isError, error, refetch } = useGetCreditNotesQuery(
    { companyId },
    { skip: !companyId }
  );

  const filteredRows = React.useMemo(() => {
    return rows.filter((r) => {
      const term = searchTerm.toLowerCase();
      const matchesSearch =
        !searchTerm.trim() ||
        r.creditNoteNumber?.toLowerCase().includes(term) ||
        r.originalInvoiceNumber?.toLowerCase().includes(term) ||
        r.buyerName?.toLowerCase().includes(term) ||
        r.buyerPan?.toLowerCase().includes(term) ||
        r.reason?.toLowerCase().includes(term) ||
        r.returnDateBs?.toLowerCase().includes(term);

      const matchesStatus =
        statusFilter === "ALL" ||
        (statusFilter === "SYNCED" && (r.cbmsStatus === "SYNCED" || !r.cbmsStatus)) ||
        (statusFilter === "PENDING" && r.cbmsStatus === "PENDING");

      return matchesSearch && matchesStatus;
    });
  }, [rows, searchTerm, statusFilter]);

  // Aggregate Totals
  const totals = React.useMemo(() => {
    return filteredRows.reduce(
      (acc, r) => ({
        returnAmount: acc.returnAmount + (Number(r.returnAmount) || 0),
        taxableReturnAmount: acc.taxableReturnAmount + (Number(r.taxableReturnAmount) || 0),
        vatDeducted: acc.vatDeducted + (Number(r.vatDeducted) || 0),
      }),
      { returnAmount: 0, taxableReturnAmount: 0, vatDeducted: 0 }
    );
  }, [filteredRows]);

  const handleExportCsv = () => {
    if (filteredRows.length === 0) {
      toast.info("No credit note data to export");
      return;
    }
    const headers = [
      "Return Date (BS)",
      "Credit Note #",
      "Original Invoice #",
      "Buyer Name",
      "Buyer PAN",
      "Total Return (NPR)",
      "Taxable Return (NPR)",
      "VAT Deducted (NPR)",
      "Reason",
      "CBMS Status",
    ];

    const csvData = filteredRows.map((r) => [
      `"${r.returnDateBs ?? ""}"`,
      `"${r.creditNoteNumber ?? ""}"`,
      `"${r.originalInvoiceNumber ?? ""}"`,
      `"${(r.buyerName ?? "Walk-in Customer").replace(/"/g, '""')}"`,
      `"${r.buyerPan ?? "—"}"`,
      Number(r.returnAmount || 0).toFixed(2),
      Number(r.taxableReturnAmount || 0).toFixed(2),
      Number(r.vatDeducted || 0).toFixed(2),
      `"${(r.reason ?? "").replace(/"/g, '""')}"`,
      `"${r.cbmsStatus ?? "SYNCED"}"`,
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8," +
      [headers.join(","), ...csvData.map((e) => e.join(","))].join("\n");

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute("download", `Credit_Notes_Annex6_${new Date().toISOString().slice(0, 10)}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Credit Notes CSV exported successfully");
  };

  const handleCopyJson = () => {
    if (filteredRows.length === 0) return;
    navigator.clipboard.writeText(JSON.stringify(filteredRows, null, 2));
    toast.success("Credit Notes data copied to clipboard");
  };

  const handlePrint = () => {
    window.print();
  };

  const PRESETS = [
    { label: "All Returns", value: "ALL" },
    { label: "CBMS Synced", value: "SYNCED" },
    { label: "Pending Sync", value: "PENDING" },
  ];

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Official Print Header */}
      <div className="hidden print:block text-center border-b pb-4 mb-4">
        <h2 className="text-xs uppercase tracking-wider text-muted-foreground">Government of Nepal • Inland Revenue Department</h2>
        <h1 className="text-lg font-bold text-foreground">क्रेडिट नोट दर्ता (अनुसूची ६) • Credit Note Register (Annex 6)</h1>
        <p className="text-xs font-medium">Company: {selectedCompany?.name ?? "ERP AI Platform"}</p>
        <p className="text-[10px] text-muted-foreground">Generated Date: {new Date().toLocaleDateString()}</p>
      </div>

      {/* Header */}
      <ReportPageHeader
        title="Credit Note Register"
        subtitleNp="क्रेडिट नोट दर्ता (अनुसूची ६)"
        description="Official sales return and credit note register linking return invoices to original tax bills with CBMS sync."
        badgeText="Annex 6"
        badgeVariant="default"
        icon={RotateCcw}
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
          fallbackMessage="Could not load Credit Notes. Non-owner users must select an active branch first."
          onRetry={refetch}
        />
      )}

      {/* KPI Overview Grid */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-4 print:grid-cols-4">
        <ReportMetricCard
          title="Total Gross Returns"
          value={formatMoney(totals.returnAmount, "NPR")}
          subtitle="Total credit adjustments"
          icon={RotateCcw}
          variant="primary"
        />
        <ReportMetricCard
          title="Taxable Returns"
          value={formatMoney(totals.taxableReturnAmount, "NPR")}
          subtitle="Base adjustment"
          icon={Receipt}
          variant="warning"
        />
        <ReportMetricCard
          title="VAT Deducted (13%)"
          value={formatMoney(totals.vatDeducted, "NPR")}
          subtitle="Output VAT reduced"
          icon={Percent}
          variant="success"
        />
        <ReportMetricCard
          title="Credit Notes Count"
          value={`${filteredRows.length} notes`}
          subtitle="Processed & linked"
          icon={CheckCircle2}
          variant="purple"
        />
      </div>

      {/* Filter Bar */}
      <ReportFilterBar
        searchTerm={searchTerm}
        onSearchChange={setSearchTerm}
        searchPlaceholder="Filter by credit note #, original invoice #, buyer PAN..."
        presets={PRESETS}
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
              Failed to load credit notes data. Please retry.
            </Card>
          ) : filteredRows.length === 0 ? (
            <Card className="p-8 text-center text-xs text-muted-foreground border-dashed">
              No credit notes match your current filters.
            </Card>
          ) : (
            filteredRows.map((row, idx) => (
              <Card key={idx} className="border-border/80 shadow-2xs hover:border-primary/40 transition-all">
                <CardContent className="p-3.5 space-y-2.5">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-1.5 min-w-0">
                      <span className="font-mono text-xs font-bold text-foreground truncate">
                        {row.creditNoteNumber}
                      </span>
                      <Badge variant="outline" className="text-[10px] px-1.5 py-0 shrink-0">
                        {row.returnDateBs}
                      </Badge>
                    </div>
                    <Badge
                      variant={row.cbmsStatus === "PENDING" ? "outline" : "secondary"}
                      className="text-[10px] px-1.5 py-0 shrink-0"
                    >
                      {row.cbmsStatus ?? "Synced"}
                    </Badge>
                  </div>

                  <div className="text-xs space-y-0.5">
                    <p className="font-medium text-foreground truncate">
                      {row.buyerName || "Walk-in Customer"}
                    </p>
                    <p className="text-[11px] text-muted-foreground flex items-center gap-2">
                      <span className="font-mono">PAN: {row.buyerPan || "—"}</span>
                      <span>• Ref: <strong className="font-mono text-foreground">{row.originalInvoiceNumber}</strong></span>
                    </p>
                    {row.reason && (
                      <p className="text-[11px] text-muted-foreground/80 italic truncate">
                        Reason: {row.reason}
                      </p>
                    )}
                  </div>

                  <div className="grid grid-cols-3 gap-1.5 rounded-lg bg-muted/50 p-2 text-center text-xs">
                    <div>
                      <span className="block text-[10px] text-muted-foreground">Taxable</span>
                      <span className="font-semibold text-foreground">
                        {formatMoney(row.taxableReturnAmount)}
                      </span>
                    </div>
                    <div>
                      <span className="block text-[10px] text-amber-600 dark:text-amber-400">VAT Adj</span>
                      <span className="font-semibold text-amber-600 dark:text-amber-400">
                        {formatMoney(row.vatDeducted)}
                      </span>
                    </div>
                    <div>
                      <span className="block text-[10px] text-primary">Total Return</span>
                      <span className="font-bold text-foreground">
                        {formatMoney(row.returnAmount)}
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
          <span>Credit Notes Register</span>
          <span className="text-primary font-medium">Scroll horizontally ➔</span>
        </div>

        <div className="overflow-x-auto">
          <Table className="min-w-[900px] text-sm">
            <TableHeader className="bg-muted/50 sticky top-0 z-10 backdrop-blur">
              <TableRow className="border-b border-border hover:bg-transparent">
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Date (BS)</TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Credit Note #</TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Orig. Invoice #</TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Buyer Name</TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Buyer PAN</TableHead>
                <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Total Return</TableHead>
                <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Taxable Return</TableHead>
                <TableHead className="text-right font-semibold text-xs uppercase tracking-wider px-4 h-11 w-28 text-amber-600 dark:text-amber-400">
                  VAT Deducted
                </TableHead>
                <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-36">Reason</TableHead>
                <TableHead className="text-center font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-24">CBMS</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableSkeletonRows columns={10} />
              ) : isError ? (
                <TableErrorRow
                  columns={10}
                  title="Failed to load credit notes"
                  description="Could not fetch data from the POS credit note service."
                  onRetry={refetch}
                />
              ) : filteredRows.length === 0 ? (
                <TableRow>
                  <TableCell colSpan={10} className="h-40 text-center">
                    <div className="flex flex-col items-center justify-center gap-1.5 text-muted-foreground">
                      <RotateCcw className="size-8 stroke-[1.5] text-muted-foreground/40" />
                      <p className="text-sm font-medium">No credit notes found</p>
                      <p className="text-xs">No returns have been issued matching this criteria</p>
                    </div>
                  </TableCell>
                </TableRow>
              ) : (
                filteredRows.map((row, idx) => (
                  <TableRow key={idx} className="hover:bg-muted/30 transition-colors">
                    <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">
                      {row.returnDateBs || "—"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 font-mono font-semibold text-foreground">
                      {row.creditNoteNumber}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 font-mono text-primary font-medium">
                      {row.originalInvoiceNumber}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 max-w-[180px] truncate text-foreground font-medium">
                      {row.buyerName || "Walk-in Customer"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">
                      {row.buyerPan || "—"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right font-semibold text-foreground">
                      {formatMoney(row.returnAmount)}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right font-medium text-foreground">
                      {formatMoney(row.taxableReturnAmount)}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-right font-semibold text-amber-600 dark:text-amber-400">
                      {formatMoney(row.vatDeducted)}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 max-w-[140px] truncate text-muted-foreground">
                      {row.reason || "Sales Return"}
                    </TableCell>
                    <TableCell className="py-3.5 px-4 text-center">
                      <Badge
                        variant={row.cbmsStatus === "PENDING" ? "outline" : "secondary"}
                        className="text-xs px-2 py-0.5"
                      >
                        {row.cbmsStatus ?? "Synced"}
                      </Badge>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>

            {filteredRows.length > 0 && (
              <TableFooter className="bg-muted/70 font-bold border-t-2 border-border/80 sticky bottom-0">
                <TableRow>
                  <TableCell colSpan={5} className="py-3.5 px-4 text-xs uppercase tracking-wider text-foreground">
                    Total ({filteredRows.length} Credit Notes)
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-foreground">
                    {formatMoney(totals.returnAmount, "NPR")}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-foreground">
                    {formatMoney(totals.taxableReturnAmount)}
                  </TableCell>
                  <TableCell className="py-3.5 px-4 text-right text-sm font-bold text-amber-600 dark:text-amber-400">
                    {formatMoney(totals.vatDeducted)}
                  </TableCell>
                  <TableCell colSpan={2} className="py-3.5 px-4" />
                </TableRow>
              </TableFooter>
            )}
          </Table>
        </div>
      </div>
    </div>
  );
}
