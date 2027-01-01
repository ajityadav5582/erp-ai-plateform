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
  Lock,
  Plus,
  Loader2,
  FileCheck2,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import {
  useGetFiledVatReturnsQuery,
  useGetVatReturnQuery,
  useRecordFiledVatReturnMutation,
} from "@/services/report.service";
import { useGetCompanyQuery } from "@/services/company.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useIsAdmin } from "@/hooks/use-permission";
import { safeAdToBsISO, todayISO } from "@/lib/nepali-date";
import { axiosInstance } from "@/services/http-client";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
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
  const isAdmin = useIsAdmin();

  const [selectedMonth, setSelectedMonth] = React.useState<number>(1);
  const [isExportingPdf, setIsExportingPdf] = React.useState(false);

  const defaultBsYear = React.useMemo(() => {
    const bsNow = safeAdToBsISO(todayISO());
    const parsed = bsNow ? Number(bsNow.split("-")[0]) : NaN;
    return Number.isInteger(parsed) && parsed >= 2000 ? parsed : 2083;
  }, []);

  const [recordOpen, setRecordOpen] = React.useState(false);
  const [filingBsYear, setFilingBsYear] = React.useState<string>(String(defaultBsYear));
  const [filingBsMonth, setFilingBsMonth] = React.useState<string>("1");
  const [submissionNumber, setSubmissionNumber] = React.useState("");
  const [filedDate, setFiledDate] = React.useState(() => todayISO());
  const [filingOutputVat, setFilingOutputVat] = React.useState("0");
  const [filingInputVat, setFilingInputVat] = React.useState("0");
  const [filingNetVat, setFilingNetVat] = React.useState("0");
  const [filingNotes, setFilingNotes] = React.useState("");
  const [filingError, setFilingError] = React.useState<string | null>(null);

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
  const { data: companyDetail, refetch: refetchCompany } = useGetCompanyQuery(companyId, {
    skip: !companyId,
  });
  const {
    data: filedReturns = [],
    isLoading: isLoadingFiledReturns,
    refetch: refetchFiledReturns,
  } = useGetFiledVatReturnsQuery(
    fiscalYearId ? { fiscalYearId } : undefined,
    { skip: !companyId }
  );
  const [recordFiledReturn, { isLoading: isRecording }] = useRecordFiledVatReturnMutation();

  const currentBooksLockDate =
    companyDetail?.booksLockDate ??
    filedReturns[0]?.companyBooksLockDate ??
    null;

  const openRecordDialog = () => {
    setFilingError(null);
    setFilingBsYear(String(defaultBsYear));
    setFilingBsMonth(String(selectedMonth));
    setSubmissionNumber("");
    setFiledDate(todayISO());
    const outVat = Number(data?.outputVatCollected ?? 0);
    const inVat = Number(data?.netEligibleInputVat ?? 0);
    const netVat =
      data != null
        ? Number(data.netVatPayableToGoN) > 0
          ? Number(data.netVatPayableToGoN)
          : outVat - inVat
        : 0;
    setFilingOutputVat(outVat.toFixed(2));
    setFilingInputVat(inVat.toFixed(2));
    setFilingNetVat(netVat.toFixed(2));
    setFilingNotes("");
    setRecordOpen(true);
  };

  const handleRecordReturn = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isRecording) return;
    setFilingError(null);

    if (!submissionNumber.trim()) {
      setFilingError("Submission number is required.");
      return;
    }
    const bsYearNum = Number(filingBsYear);
    const bsMonthNum = Number(filingBsMonth);
    if (!Number.isInteger(bsYearNum) || bsYearNum < 2000 || bsYearNum > 2090) {
      setFilingError("Please enter a valid BS year.");
      return;
    }

    try {
      const saved = await recordFiledReturn({
        fiscalYearId: fiscalYearId ?? undefined,
        bsYear: bsYearNum,
        bsMonth: bsMonthNum,
        submissionNumber: submissionNumber.trim(),
        filedDate,
        outputVat: Number(filingOutputVat) || 0,
        inputVat: Number(filingInputVat) || 0,
        netVatPayable: Number(filingNetVat) || 0,
        notes: filingNotes.trim() || undefined,
      }).unwrap();

      toast.success("VAT return recorded", {
        description: saved.companyBooksLockDate
          ? `Books Lock Date updated: locked through ${saved.companyBooksLockDate} (BS ${safeAdToBsISO(saved.companyBooksLockDate) ?? ""}).`
          : undefined,
      });
      setRecordOpen(false);
      await Promise.all([refetchFiledReturns(), refetchCompany()]);
    } catch (err) {
      const msg = getApiErrorMessage(err, "Failed to record filed VAT return");
      setFilingError(msg);
      toast.error(msg);
    }
  };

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
            value={formatMoney(Number(data.totalLocalPurchases || 0) + Number(data.importPurchasesTotal ?? data.importPurchasesTaxable ?? 0), "NPR")}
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
                        {formatMoney(Number(data.totalLocalPurchases || 0) + Number(data.importPurchasesTotal ?? data.importPurchasesTaxable ?? 0))}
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
                        {formatMoney(Number(data.taxableLocalPurchases || 0) + Number(data.importPurchasesTaxable || 0))}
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

      {/* Filed VAT Returns & Lock Status (Company-Wide across all branches) */}
      <Card className="border-border/80 shadow-2xs overflow-hidden print:hidden">
        <CardHeader className="bg-muted/30 p-3.5 sm:p-4 border-b flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="space-y-1">
            <CardTitle className="text-sm font-semibold text-foreground flex items-center gap-2">
              <FileCheck2 className="size-4 text-primary shrink-0" />
              Filed VAT Returns &amp; Books Lock Status
            </CardTitle>
            <CardDescription className="text-xs flex flex-wrap items-center gap-2">
              <span>VAT returns are filed at company/PAN level across all branches.</span>
              {currentBooksLockDate ? (
                <Badge
                  variant="secondary"
                  className="bg-amber-500/15 text-amber-800 dark:text-amber-300 border-amber-500/25 text-[11px]"
                >
                  <Lock className="size-3 mr-1" />
                  Locked through {currentBooksLockDate}
                  {safeAdToBsISO(currentBooksLockDate)
                    ? ` (BS ${safeAdToBsISO(currentBooksLockDate)})`
                    : ""}
                </Badge>
              ) : (
                <Badge variant="outline" className="text-[11px] text-muted-foreground">
                  No books lock date set
                </Badge>
              )}
            </CardDescription>
          </div>

          {isAdmin && (
            <Button
              type="button"
              size="sm"
              className="gap-1.5 shrink-0 h-9"
              onClick={openRecordDialog}
            >
              <Plus className="size-4" />
              Record Filed Return
            </Button>
          )}
        </CardHeader>

        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <Table className="min-w-[680px] text-sm">
              <TableHeader>
                <TableRow className="bg-muted/50 border-b border-border">
                  <TableHead className="font-semibold text-xs uppercase tracking-wider px-4 h-10">BS Month</TableHead>
                  <TableHead className="font-semibold text-xs uppercase tracking-wider px-4 h-10">Submission No.</TableHead>
                  <TableHead className="font-semibold text-xs uppercase tracking-wider px-4 h-10">Filed Date</TableHead>
                  <TableHead className="text-right font-semibold text-xs uppercase tracking-wider px-4 h-10">Net VAT</TableHead>
                  <TableHead className="font-semibold text-xs uppercase tracking-wider px-4 h-10">Period Lock</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoadingFiledReturns ? (
                  <TableRow>
                    <TableCell colSpan={5} className="h-24 text-center text-xs text-muted-foreground">
                      Loading filed VAT return history...
                    </TableCell>
                  </TableRow>
                ) : filedReturns.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={5} className="h-24 text-center text-xs text-muted-foreground">
                      No filed VAT returns recorded yet for this company.
                    </TableCell>
                  </TableRow>
                ) : (
                  filedReturns.map((entry) => (
                    <TableRow key={entry.id} className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3 px-4 font-medium">
                        {entry.bsYear}-{String(entry.bsMonth).padStart(2, "0")} ({entry.bsMonthName})
                      </TableCell>
                      <TableCell className="py-3 px-4 font-mono text-xs font-semibold">
                        {entry.submissionNumber}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-xs text-muted-foreground">
                        {entry.filedDate}
                      </TableCell>
                      <TableCell className="py-3 px-4 text-right font-mono font-semibold">
                        {formatMoney(entry.netVatPayable, "NPR")}
                      </TableCell>
                      <TableCell className="py-3 px-4">
                        <Badge
                          variant="outline"
                          className="text-[11px] bg-emerald-500/10 text-emerald-700 dark:text-emerald-300 border-emerald-500/20"
                        >
                          <Lock className="size-3 mr-1" />
                          Locked through {entry.periodEndDate}
                        </Badge>
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      {/* Record Filed VAT Return Dialog (Admin Only) */}
      <Dialog open={recordOpen} onOpenChange={setRecordOpen}>
        <DialogContent className="sm:max-w-lg">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <FileCheck2 className="size-5 text-primary" />
              Record Filed VAT Return (Annex 10)
            </DialogTitle>
            <DialogDescription>
              Log an official IRD portal VAT submission for <strong>{selectedCompany?.name}</strong>.
            </DialogDescription>
          </DialogHeader>

          <form onSubmit={handleRecordReturn} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label htmlFor="vatBsYear">BS Year *</Label>
                <Input
                  id="vatBsYear"
                  type="number"
                  min={2000}
                  max={2090}
                  value={filingBsYear}
                  onChange={(e) => setFilingBsYear(e.target.value)}
                  required
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="vatBsMonth">BS Month *</Label>
                <Select value={filingBsMonth} onValueChange={setFilingBsMonth}>
                  <SelectTrigger id="vatBsMonth">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {NEPALI_MONTHS.map((m) => (
                      <SelectItem key={m.id} value={String(m.id)}>
                        {String(m.id).padStart(2, "0")} — {m.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label htmlFor="vatSubmissionNo">IRD Submission Number *</Label>
                <Input
                  id="vatSubmissionNo"
                  value={submissionNumber}
                  onChange={(e) => setSubmissionNumber(e.target.value)}
                  placeholder="e.g. IRD-VAT-2083-01-9981"
                  maxLength={100}
                  required
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="vatFiledDate">Filed Date (AD) *</Label>
                <Input
                  id="vatFiledDate"
                  type="date"
                  value={filedDate}
                  onChange={(e) => setFiledDate(e.target.value)}
                  required
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <div className="space-y-1.5">
                <Label htmlFor="vatOutputAmt">Output VAT (NPR)</Label>
                <Input
                  id="vatOutputAmt"
                  type="number"
                  step="0.01"
                  min={0}
                  value={filingOutputVat}
                  onChange={(e) => {
                    setFilingOutputVat(e.target.value);
                    const diff = (Number(e.target.value) || 0) - (Number(filingInputVat) || 0);
                    setFilingNetVat(diff.toFixed(2));
                  }}
                />
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="vatInputAmt">Input VAT (NPR)</Label>
                <Input
                  id="vatInputAmt"
                  type="number"
                  step="0.01"
                  min={0}
                  value={filingInputVat}
                  onChange={(e) => {
                    setFilingInputVat(e.target.value);
                    const diff = (Number(filingOutputVat) || 0) - (Number(e.target.value) || 0);
                    setFilingNetVat(diff.toFixed(2));
                  }}
                />
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="vatNetAmt">Net VAT (NPR)</Label>
                <Input
                  id="vatNetAmt"
                  type="number"
                  step="0.01"
                  value={filingNetVat}
                  onChange={(e) => setFilingNetVat(e.target.value)}
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="vatNotes">Notes (Optional)</Label>
              <Input
                id="vatNotes"
                value={filingNotes}
                onChange={(e) => setFilingNotes(e.target.value)}
                placeholder="Voucher or payment challan reference"
                maxLength={500}
              />
            </div>

            <div className="rounded-lg border border-blue-500/20 bg-blue-500/10 p-3 text-xs text-blue-900 dark:text-blue-200 flex items-start gap-2">
              <Lock className="size-4 shrink-0 mt-0.5" />
              <span>
                Saving this return will automatically advance the company&apos;s <strong>Books Lock Date</strong> to the end of that BS month (forward-only; existing later lock dates are preserved).
              </span>
            </div>

            {filingError && (
              <div className="rounded-md border border-destructive/30 bg-destructive/10 p-3 text-xs text-destructive">
                {filingError}
              </div>
            )}

            <DialogFooter className="gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setRecordOpen(false)}
                disabled={isRecording}
              >
                Cancel
              </Button>
              <Button type="submit" disabled={isRecording}>
                {isRecording ? (
                  <>
                    <Loader2 className="mr-1.5 size-4 animate-spin" />
                    Saving…
                  </>
                ) : (
                  "Record Filed Return"
                )}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
