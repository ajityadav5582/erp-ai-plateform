"use client";

import * as React from "react";
import Link from "next/link";
import {
  Scale,
  Calendar,
  AlertCircle,
  CheckCircle2,
  TrendingUp,
  TrendingDown,
  Receipt,
  Percent,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetVatReturnQuery } from "@/services/report.service";
import { axiosInstance } from "@/services/http-client";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatMoney } from "@/lib/format";
import { ReportPageHeader } from "@/components/reports/report-page-header";
import { ReportExportDropdown } from "@/components/reports/report-export-dropdown";
import { ReportMetricCard } from "@/components/reports/report-metric-card";

const NEPALI_MONTHS = [
  { id: 1, name: "Baisakh (बैशाख)" },
  { id: 2, name: "Jestha (जेठ)" },
  { id: 3, name: "Ashadh (असार)" },
  { id: 4, name: "Shrawan (साउन)" },
  { id: 5, name: "Bhadra (भदौ)" },
  { id: 6, name: "Ashwin (असोज)" },
  { id: 7, name: "Kartik (कार्तिक)" },
  { id: 8, name: "Mangsir (मंसिर)" },
  { id: 9, name: "Poush (पुस)" },
  { id: 10, name: "Magh (माघ)" },
  { id: 11, name: "Falgun (फागुन)" },
  { id: 12, name: "Chaitra (चैत)" },
];

export default function VatReturnAnnex10Page() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id ?? 1;
  const fiscalYearId = fiscalSelection?.fiscalYearId;
  const isCompanyVatRegistered = Boolean(selectedCompany?.vatRegistered ?? fiscalSelection?.vatRegistered);

  const [selectedMonth, setSelectedMonth] = React.useState<number>(1);
  const [isExportingPdf, setIsExportingPdf] = React.useState(false);

  const queryParams = React.useMemo(() => {
    return {
      companyId,
      fiscalYearId: fiscalYearId ?? undefined,
      nepaliMonth: selectedMonth,
    };
  }, [companyId, fiscalYearId, selectedMonth]);

  const { data, isLoading, isFetching, isError, error, refetch } = useGetVatReturnQuery(
    queryParams,
    { skip: !companyId || !activeBranchId }
  );

  const handleExportPdf = async () => {
    if (!activeBranchId) {
      toast.error("Please select an active branch before exporting Annex 10 PDF.");
      return;
    }
    setIsExportingPdf(true);
    try {
      const params: Record<string, string> = {};
      if (fiscalYearId) params.fiscalYearId = String(fiscalYearId);
      params.nepaliMonth = String(selectedMonth);

      const response = await axiosInstance.get("/api/v1/reports/vat/annex-10/export-pdf", {
        params,
        responseType: "blob",
      });

      const blob = response.data as Blob;
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `VAT_Return_Annex10_Month_${selectedMonth}.pdf`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      window.URL.revokeObjectURL(url);
      toast.success("Annex 10 PDF downloaded successfully");
    } catch (err) {
      toast.error("Failed to export PDF", {
        description: err instanceof Error ? err.message : "Network error",
      });
    } finally {
      setIsExportingPdf(false);
    }
  };

  const handleCopyJson = () => {
    if (!data) return;
    navigator.clipboard.writeText(JSON.stringify(data, null, 2));
    toast.success("Annex 10 data copied to clipboard");
  };

  const handlePrint = () => {
    window.print();
  };

  const currentMonthName = NEPALI_MONTHS.find((m) => m.id === selectedMonth)?.name ?? `Month ${selectedMonth}`;

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Official Print Header */}
      <div className="hidden print:block text-center border-b pb-4 mb-4">
        <h2 className="text-xs uppercase tracking-wider text-muted-foreground">Government of Nepal • Inland Revenue Department</h2>
        <h1 className="text-lg font-bold text-foreground">मूल्य अभिवृद्धि कर विवरण (अनुसूची १०) • Monthly VAT Return (Annex 10)</h1>
        <p className="text-xs font-medium">Company: {selectedCompany?.name ?? "ERP AI Platform"} | Month: {currentMonthName}</p>
        <p className="text-[10px] text-muted-foreground">Generated Date: {new Date().toLocaleDateString()}</p>
      </div>

      {/* Header */}
      <ReportPageHeader
        title="VAT Return (Annex 10)"
        subtitleNp="मूल्य अभिवृद्धि कर विवरण (अनुसूची १०)"
        description="Official monthly reconciliation of Sales Output VAT vs Purchase Input VAT under Rule 27 of Nepal VAT Rules, 2052."
        badgeText="Statutory Filing"
        badgeVariant="default"
        icon={Scale}
        companyName={selectedCompany?.name}
        companyType={selectedCompany?.businessType}
        activeBranchId={activeBranchId}
        activeBranchName={activeBranchName}
        branchFallbackLabel="Select Branch"
        fiscalYearActive={!!fiscalSelection?.fiscalYearId}
        onRefresh={refetch}
        isRefreshing={isFetching}
        actions={
          <ReportExportDropdown
            onExportPdf={handleExportPdf}
            onPrint={handlePrint}
            onCopyData={handleCopyJson}
            isExportingPdf={isExportingPdf}
            disabled={!data || !activeBranchId}
          />
        }
      />

      {!activeBranchId && (
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing or exporting Annex 10 VAT Return." />
      )}
      {isError && activeBranchId && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Annex 10 VAT Return for the selected branch."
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
                Notice: Statutory VAT Return (Annex 10) is for VAT-Registered Businesses
              </p>
              <p className="text-muted-foreground leading-relaxed">
                Your active company (<strong>{selectedCompany?.name}</strong>) is registered with <strong>PAN only</strong>. Non-VAT taxpayers do not file VAT-201 returns with the IRD.
              </p>
            </div>
          </div>
          <Link
            href="/reports/vat/sales-book?mode=general"
            className="shrink-0 inline-flex items-center justify-center gap-1.5 px-3 py-1.5 rounded-lg bg-background border border-border text-xs font-semibold text-foreground hover:bg-muted transition-colors"
          >
            Open General Sales Register
          </Link>
        </div>
      )}

      {/* Nepali Month Selector - Mobile Scrollable Carousel */}
      <div className="rounded-xl border border-border/80 bg-card p-3 shadow-2xs print:hidden">
        <div className="flex items-center justify-between mb-2">
          <span className="text-xs font-semibold text-foreground flex items-center gap-1.5">
            <Calendar className="size-3.5 text-primary" /> Select Nepali Month:
          </span>
          <span className="text-xs text-primary font-medium">
            Active: {currentMonthName}
          </span>
        </div>
        <div className="flex items-center gap-1 overflow-x-auto pb-1 scrollbar-none">
          {NEPALI_MONTHS.map((m) => {
            const isActive = selectedMonth === m.id;
            return (
              <Button
                key={m.id}
                type="button"
                variant={isActive ? "default" : "outline"}
                size="sm"
                onClick={() => setSelectedMonth(m.id)}
                className={`h-7 px-2.5 text-xs font-medium shrink-0 rounded-md transition-colors ${
                  isActive ? "shadow-2xs" : "text-muted-foreground hover:text-foreground"
                }`}
              >
                {m.name.split(" ")[0]}
              </Button>
            );
          })}
        </div>
      </div>

      {/* KPI Overview Grid */}
      {data && (
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-4 print:grid-cols-4">
          <ReportMetricCard
            title="Total Sales (Row 1)"
            value={formatMoney(data.totalSales, "NPR")}
            subtitle="Gross monthly revenue"
            icon={TrendingUp}
            variant="primary"
          />
          <ReportMetricCard
            title="Total Purchases (Row 5)"
            value={formatMoney(data.totalLocalPurchases, "NPR")}
            subtitle="Local & import procurement"
            icon={TrendingDown}
            variant="default"
          />
          <ReportMetricCard
            title="Output VAT (Row 4)"
            value={formatMoney(data.outputVatCollected, "NPR")}
            subtitle="Tax collected on sales"
            icon={Receipt}
            variant="warning"
          />
          <ReportMetricCard
            title="Input VAT (Row 8)"
            value={formatMoney(data.netEligibleInputVat, "NPR")}
            subtitle="Tax credit claimable"
            icon={Percent}
            variant="success"
          />
        </div>
      )}

      {/* Net Tax Position Alert Banner */}
      {data && (
        <Card
          className={`border shadow-2xs ${
            Number(data.netVatPayableToGoN) > 0
              ? "border-amber-500/30 bg-amber-500/[0.04]"
              : "border-emerald-500/30 bg-emerald-500/[0.04]"
          }`}
        >
          <CardContent className="p-3.5 sm:p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-3">
              {Number(data.netVatPayableToGoN) > 0 ? (
                <AlertCircle className="size-5 sm:size-6 text-amber-600 dark:text-amber-400 mt-0.5 shrink-0" />
              ) : (
                <CheckCircle2 className="size-5 sm:size-6 text-emerald-600 dark:text-emerald-400 mt-0.5 shrink-0" />
              )}
              <div className="space-y-0.5">
                <span className="text-xs uppercase tracking-wider font-semibold text-muted-foreground block">
                  Monthly Net Filing Position • {currentMonthName}
                </span>
                <p className="text-sm sm:text-base font-bold text-foreground">
                  {Number(data.netVatPayableToGoN) > 0
                    ? "Net VAT Payable to Government of Nepal (IRD)"
                    : "Net VAT Credit Carried Forward to Next Month"}
                </p>
                <p className="text-xs text-muted-foreground">
                  {Number(data.netVatPayableToGoN) > 0
                    ? "Output VAT exceeds claimable input VAT. Settle within 25 days of month end."
                    : "Claimable Input VAT exceeds output VAT. Surplus carried over as tax credit."}
                </p>
              </div>
            </div>

            <div className="sm:text-right shrink-0 pt-2 sm:pt-0 border-t sm:border-t-0 border-border/60">
              <span className="text-[10px] uppercase font-semibold text-muted-foreground block">
                Net Position Amount
              </span>
              <span
                className={`text-lg sm:text-2xl font-black font-mono ${
                  Number(data.netVatPayableToGoN) > 0
                    ? "text-amber-600 dark:text-amber-400"
                    : "text-emerald-600 dark:text-emerald-400"
                }`}
              >
                {formatMoney(
                  Number(data.netVatPayableToGoN) > 0
                    ? data.netVatPayableToGoN
                    : data.netVatCarriedForward,
                  "NPR"
                )}
              </span>
            </div>
          </CardContent>
        </Card>
      )}

      {/* Official Computation Breakdown Table */}
      <Card className="border-border/80 shadow-2xs overflow-hidden">
        <CardHeader className="bg-muted/30 p-3.5 sm:p-4 border-b">
          <div className="flex items-center justify-between">
            <div className="space-y-0.5">
              <CardTitle className="text-sm font-semibold text-foreground">
                Inland Revenue Department Schedule 10 Computation
              </CardTitle>
              <p className="text-xs text-muted-foreground">
                Nepali Statutory Format for Periodic Value Added Tax Reconciliation
              </p>
            </div>
            <Badge variant="outline" className="text-[10px] hidden sm:inline-flex">
              Official IRD Specs
            </Badge>
          </div>
        </CardHeader>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <Table className="min-w-[750px] text-sm">
              <TableHeader>
                <TableRow className="bg-muted/50 border-b border-border">
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-16">Row</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Description / Particulars (विवरण)</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-44">Amount (NPR)</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-40">VAT (13%)</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading ? (
                  <TableRow>
                    <TableCell colSpan={4} className="h-40 text-center text-sm text-muted-foreground">
                      Computing statutory return figures...
                    </TableCell>
                  </TableRow>
                ) : !data ? (
                  <TableRow>
                    <TableCell colSpan={4} className="h-40 text-center text-sm text-muted-foreground">
                      No VAT data available for this month
                    </TableCell>
                  </TableRow>
                ) : (
                  <>
                    {/* SECTION A: SALES */}
                    <TableRow className="bg-muted/30 font-semibold border-t border-b border-border">
                      <TableCell colSpan={4} className="py-3 px-4 text-primary text-xs uppercase tracking-wider">
                        खण्ड क : बिक्री विवरण (Section A: Sales Breakdown)
                      </TableCell>
                    </TableRow>
                    <TableRow className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-mono text-muted-foreground">१</TableCell>
                      <TableCell className="py-3 px-4 font-medium text-foreground">
                        कुल बिक्री (Total Sales Turnover)
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right font-semibold text-foreground">
                        {formatMoney(data.totalSales)}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">—</TableCell>
                    </TableRow>
                    <TableRow className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-mono text-muted-foreground">२</TableCell>
                      <TableCell className="py-3 px-4 text-muted-foreground">
                        कर छुट हुने बिक्री (Tax-Exempt Sales)
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">
                        {formatMoney(data.taxExemptSales)}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">—</TableCell>
                    </TableRow>
                    <TableRow className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-mono text-muted-foreground">३</TableCell>
                      <TableCell className="py-3 px-4 font-medium text-foreground">
                        कर लाग्ने बिक्री (Taxable Sales at 13%)
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right font-semibold text-foreground">
                        {formatMoney(data.taxableSales)}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">—</TableCell>
                    </TableRow>
                    <TableRow className="bg-primary/[0.03] hover:bg-primary/[0.06] transition-colors">
                      <TableCell className="py-3.5 px-4 font-mono font-bold text-primary">४</TableCell>
                      <TableCell className="py-3.5 px-4 font-bold text-primary">
                        संकलन भएको मूल्य अभिवृद्धि कर (Output VAT Collected)
                      </TableCell>
                      <TableCell className="py-3.5 px-4 text-right text-muted-foreground">—</TableCell>
                      <TableCell className="py-3.5 px-4 text-right font-bold text-primary font-mono text-base">
                        {formatMoney(data.outputVatCollected)}
                      </TableCell>
                    </TableRow>

                    {/* SECTION B: PURCHASES */}
                    <TableRow className="bg-muted/30 font-semibold border-t border-b border-border">
                      <TableCell colSpan={4} className="py-3 px-4 text-primary text-xs uppercase tracking-wider">
                        खण्ड ख : खरिद विवरण (Section B: Purchases & Imports Breakdown)
                      </TableCell>
                    </TableRow>
                    <TableRow className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-mono text-muted-foreground">५</TableCell>
                      <TableCell className="py-3 px-4 font-medium text-foreground">
                        कुल खरिद तथा पैठारी (Total Purchases & Imports)
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right font-semibold text-foreground">
                        {formatMoney(data.totalLocalPurchases)}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">—</TableCell>
                    </TableRow>
                    <TableRow className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-mono text-muted-foreground">६</TableCell>
                      <TableCell className="py-3 px-4 text-muted-foreground">
                        कर छुट हुने खरिद (Tax-Exempt Purchases)
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">
                        {formatMoney(data.taxExemptPurchases)}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">—</TableCell>
                    </TableRow>
                    <TableRow className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-mono text-muted-foreground">७</TableCell>
                      <TableCell className="py-3 px-4 font-medium text-foreground">
                        कर लाग्ने खरिद (Taxable Purchases)
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right font-semibold text-foreground">
                        {formatMoney(data.taxableLocalPurchases)}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">—</TableCell>
                    </TableRow>
                    <TableRow className="bg-emerald-500/[0.03] hover:bg-emerald-500/[0.06] transition-colors">
                      <TableCell className="py-3.5 px-4 font-mono font-bold text-emerald-600 dark:text-emerald-400">८</TableCell>
                      <TableCell className="py-3.5 px-4 font-bold text-emerald-600 dark:text-emerald-400">
                        दाबी गर्न पाउने खरिद कर (Claimable Input VAT)
                      </TableCell>
                      <TableCell className="py-3.5 px-4 text-right text-muted-foreground">—</TableCell>
                      <TableCell className="py-3.5 px-4 text-right font-bold text-emerald-600 dark:text-emerald-400 font-mono text-base">
                        {formatMoney(data.netEligibleInputVat)}
                      </TableCell>
                    </TableRow>

                    {/* SECTION C: NET POSITION */}
                    <TableRow className="bg-muted/40 font-bold border-t border-b border-border">
                      <TableCell colSpan={4} className="py-3 px-4 text-foreground text-xs uppercase tracking-wider">
                        खण्ड ग : कर मिलान तथा तिर्नुपर्ने रकम (Section C: Net Reconciliation)
                      </TableCell>
                    </TableRow>
                    <TableRow className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-mono text-muted-foreground">९</TableCell>
                      <TableCell className="py-3 px-4 text-foreground">
                        अघिल्लो महिनाबाट सरेको कर क्रेडिट (Prior Month Carried-Forward Credit)
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right text-muted-foreground">—</TableCell>
                      <TableCell className="py-3 px-4 text-right font-mono text-muted-foreground">
                        {formatMoney(data.previousMonthCreditBroughtForward ?? 0)}
                      </TableCell>
                    </TableRow>
                    <TableRow className="bg-muted/70 font-black border-t-2 border-border">
                      <TableCell className="py-4 px-4 font-mono text-primary text-base">१०</TableCell>
                      <TableCell className="py-4 px-4 text-foreground text-sm sm:text-base font-bold">
                        {Number(data.netVatPayableToGoN) > 0
                          ? "नेपाल सरकारलाई तिर्नुपर्ने खुद कर (Net VAT Payable to GoN)"
                          : "अर्को महिनामा सार्ने खुद कर (Net VAT Credit Carried Forward)"}
                      </TableCell>
                      <TableCell className="py-4 px-4 text-right text-muted-foreground">—</TableCell>
                      <TableCell
                        className={`py-4 px-4 text-right font-mono text-base sm:text-lg font-bold ${
                          Number(data.netVatPayableToGoN) > 0
                            ? "text-amber-600 dark:text-amber-400"
                            : "text-emerald-600 dark:text-emerald-400"
                        }`}
                      >
                        {formatMoney(
                          Number(data.netVatPayableToGoN) > 0
                            ? data.netVatPayableToGoN
                            : data.netVatCarriedForward,
                          "NPR"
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
    </div>
  );
}
