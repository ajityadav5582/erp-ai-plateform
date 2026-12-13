"use client";

import * as React from "react";
import {
  BarChart3,
  Calendar,
  Percent,
  Receipt,
  RotateCcw,
  TrendingUp,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetSalesRegisterQuery } from "@/services/sales-register.service";
import { useAppSelector } from "@/store/hooks";
import { ReportErrorBanner } from "@/components/common/branch-scope-status";
import { formatMoney } from "@/lib/sales-format";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { ReportPageHeader } from "@/components/reports/report-page-header";
import { ReportExportDropdown } from "@/components/reports/report-export-dropdown";
import { ReportMetricCard } from "@/components/reports/report-metric-card";

function today() {
  return new Date().toISOString().slice(0, 10);
}

function firstOfMonth() {
  const d = new Date();
  return new Date(d.getFullYear(), d.getMonth(), 1).toISOString().slice(0, 10);
}

function firstOfYear() {
  const d = new Date();
  return new Date(d.getFullYear(), 0, 1).toISOString().slice(0, 10);
}

export default function SalesRegisterPage() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);

  const [from, setFrom] = React.useState(firstOfMonth());
  const [to, setTo] = React.useState(today());
  const [activePreset, setActivePreset] = React.useState<"today" | "month" | "year">("month");
  const [query, setQuery] = React.useState({ from: firstOfMonth(), to: today() });

  const { data, isLoading, isFetching, isError, error, refetch } = useGetSalesRegisterQuery(
    query,
    { skip: !query.from || !query.to }
  );

  const rows: Array<[string, number, string]> = data
    ? [
        ["Taxable Sales (करयोग्य बिक्री)", data.taxableSales, "Base amount subject to 13% VAT"],
        ["Exempt Sales (कर छुट बिक्री)", data.exemptSales, "VAT exempt goods and services"],
        ["Zero-Rated Sales (शून्य दर बिक्री)", data.zeroRatedSales, "Exports and international supplies"],
        ["Output VAT on Sales (संकलित कर)", data.outputVat, "13% tax collected from customers"],
        ["Credit Notes — Taxable (फिर्ता करयोग्य)", data.creditTaxable, "Taxable sales reversed via credit notes"],
        ["Credit Notes — VAT Reversed (फिर्ता कर)", data.creditVat, "VAT adjustment on sales returns"],
        ["Net Taxable Sales (खुद करयोग्य बिक्री)", data.netTaxableSales, "Taxable sales net of credit notes"],
        ["Net Output VAT (खुद कर - VAT-201)", data.netOutputVat, "Official VAT-201 filing obligation"],
      ]
    : [];

  const handlePreset = (preset: "today" | "month" | "year") => {
    setActivePreset(preset);
    let f = firstOfMonth();
    const t = today();
    if (preset === "today") f = t;
    if (preset === "year") f = firstOfYear();
    setFrom(f);
    setTo(t);
    setQuery({ from: f, to: t });
  };

  const handleApplyCustomDates = () => {
    setQuery({ from, to });
    toast.success("Applied custom date range");
  };

  const handleExportCsv = () => {
    if (!data) return;
    const headers = ["Measure", "Amount (NPR)", "Description"];
    const csvData = rows.map(([label, val, desc]) => [
      `"${label}"`,
      Number(val || 0).toFixed(2),
      `"${desc}"`,
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8," +
      [headers.join(","), ...csvData.map((e) => e.join(","))].join("\n");

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute("download", `Sales_Register_${query.from}_to_${query.to}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Sales Register CSV downloaded");
  };

  const handleCopyJson = () => {
    if (!data) return;
    navigator.clipboard.writeText(JSON.stringify(data, null, 2));
    toast.success("Sales Register data copied to clipboard");
  };

  const handlePrint = () => {
    window.print();
  };

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Official Print Header */}
      <div className="hidden print:block text-center border-b pb-4 mb-4">
        <h2 className="text-xs uppercase tracking-wider text-muted-foreground">Government of Nepal • Inland Revenue Department</h2>
        <h1 className="text-lg font-bold text-foreground">बिक्री दर्ता तथा विश्लेषण (VAT-201) • Sales Register & Periodic Analysis</h1>
        <p className="text-xs font-medium">Company: {selectedCompany?.name ?? "ERP AI Platform"} | Period: {query.from} to {query.to}</p>
        <p className="text-[10px] text-muted-foreground">Generated Date: {new Date().toLocaleDateString()}</p>
      </div>

      {/* Header */}
      <ReportPageHeader
        title="Sales Register (VAT-201)"
        subtitleNp="बिक्री दर्ता तथा विश्लेषण"
        description="Period sales summary, taxable revenue, output VAT, and credit note deductions for VAT-201 filing."
        badgeText="VAT-201"
        badgeVariant="default"
        icon={BarChart3}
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
            disabled={!data}
          />
        }
      />

      {isError && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Sales Register. Non-owner users must select an active branch first."
          onRetry={refetch}
        />
      )}

      {/* Filter and Date Presets Bar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs print:hidden">
        {/* Preset Buttons */}
        <div className="flex items-center gap-2 overflow-x-auto pb-1 sm:pb-0 scrollbar-none">
          <span className="text-xs font-medium uppercase tracking-wider text-muted-foreground flex items-center gap-1.5 mr-1 shrink-0">
            <Calendar className="size-4" /> Presets:
          </span>
          <Button
            type="button"
            variant={activePreset === "today" ? "default" : "outline"}
            size="sm"
            onClick={() => handlePreset("today")}
            className="h-9 text-xs sm:text-sm font-medium px-3 rounded-md"
          >
            Today
          </Button>
          <Button
            type="button"
            variant={activePreset === "month" ? "default" : "outline"}
            size="sm"
            onClick={() => handlePreset("month")}
            className="h-9 text-xs sm:text-sm font-medium px-3 rounded-md"
          >
            This Month
          </Button>
          <Button
            type="button"
            variant={activePreset === "year" ? "default" : "outline"}
            size="sm"
            onClick={() => handlePreset("year")}
            className="h-9 text-xs sm:text-sm font-medium px-3 rounded-md"
          >
            This Fiscal Year
          </Button>
        </div>

        {/* Custom Date Inputs */}
        <div className="flex items-center gap-2 pt-2 sm:pt-0 border-t sm:border-t-0 border-border/60">
          <Input
            type="date"
            value={from}
            onChange={(e) => setFrom(e.target.value)}
            className="h-9 w-36 text-xs sm:text-sm"
          />
          <span className="text-xs text-muted-foreground">to</span>
          <Input
            type="date"
            value={to}
            onChange={(e) => setTo(e.target.value)}
            className="h-9 w-36 text-xs sm:text-sm"
          />
          <Button
            type="button"
            size="sm"
            variant="secondary"
            onClick={handleApplyCustomDates}
            className="h-9 text-xs sm:text-sm px-3 shadow-xs"
          >
            Apply
          </Button>
        </div>
      </div>

      {/* KPI Overview Grid */}
      {data && (
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 print:grid-cols-4">
          <ReportMetricCard
            title="Taxable Sales"
            value={formatMoney(data.taxableSales, "NPR")}
            subtitle="Gross taxable base"
            icon={TrendingUp}
            variant="primary"
          />
          <ReportMetricCard
            title="Exempt Sales"
            value={formatMoney(data.exemptSales, "NPR")}
            subtitle="VAT-free supplies"
            icon={Receipt}
            variant="default"
          />
          <ReportMetricCard
            title="Gross Output VAT"
            value={formatMoney(data.outputVat, "NPR")}
            subtitle="13% collected"
            icon={Percent}
            variant="warning"
          />
          <ReportMetricCard
            title="Net Output VAT"
            value={formatMoney(data.netOutputVat, "NPR")}
            subtitle="After credit note deductions"
            icon={BarChart3}
            variant="success"
          />
        </div>
      )}

      {/* VAT-201 Breakdown Card & Table */}
      <Card className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <CardHeader className="bg-muted/40 p-4 sm:p-5 border-b border-border">
          <div className="flex items-center justify-between">
            <div className="space-y-1">
              <CardTitle className="text-base font-bold text-foreground sm:text-lg">
                VAT-201 Periodic Register Summary
              </CardTitle>
              <p className="text-xs sm:text-sm text-muted-foreground">
                Period: <strong className="font-mono text-foreground">{query.from}</strong> to{" "}
                <strong className="font-mono text-foreground">{query.to}</strong>
              </p>
            </div>
            {data && Number(data.creditTaxable) > 0 && (
              <Badge variant="outline" className="text-xs text-amber-600 dark:text-amber-400 border-amber-500/30 px-2.5 py-0.5">
                <RotateCcw className="size-3.5 mr-1" />
                Returns Deducted
              </Badge>
            )}
          </div>
        </CardHeader>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <Table className="min-w-[700px] text-sm">
              <TableHeader>
                <TableRow className="bg-muted/50 border-b border-border">
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Measure / Revenue Component</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-48">Amount (NPR)</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-80 hidden sm:table-cell">Tax Nature / Description</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading ? (
                  <TableRow>
                    <TableCell colSpan={3} className="h-40 text-center text-sm text-muted-foreground">
                      Loading sales register data...
                    </TableCell>
                  </TableRow>
                ) : !data ? (
                  <TableRow>
                    <TableCell colSpan={3} className="h-40 text-center text-sm text-muted-foreground">
                      No sales data found for selected period
                    </TableCell>
                  </TableRow>
                ) : (
                  rows.map(([label, val, desc], i) => {
                    const isNetOutput = label.includes("Net Output VAT");
                    const isCredit = label.includes("Credit Notes");
                    const isNetTaxable = label.includes("Net Taxable");

                    return (
                      <TableRow
                        key={i}
                        className={`hover:bg-muted/30 transition-colors ${
                          isNetOutput
                            ? "bg-primary/[0.04] font-black border-t-2"
                            : isNetTaxable
                            ? "bg-muted/20 font-bold"
                            : isCredit
                            ? "text-muted-foreground/90 italic"
                            : ""
                        }`}
                      >
                        <TableCell className="py-3.5 px-4 font-semibold text-foreground">
                          {label}
                        </TableCell>
                        <TableCell
                          className={`py-3.5 px-4 text-right font-mono ${
                            isNetOutput
                              ? "text-lg font-black text-primary"
                              : isNetTaxable
                              ? "text-base font-bold text-foreground"
                              : "text-sm font-semibold text-foreground"
                          }`}
                        >
                          {formatMoney(val)}
                        </TableCell>
                        <TableCell className="py-3.5 px-4 text-sm text-muted-foreground hidden sm:table-cell">
                          {desc}
                        </TableCell>
                      </TableRow>
                    );
                  })
                )}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}
