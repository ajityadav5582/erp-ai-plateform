"use client";

import * as React from "react";
import {
  Calendar,
  Download,
  Filter,
  Loader2,
  Percent,
  Printer,
  RotateCcw,
  ShieldCheck,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetTdsRegisterQuery } from "@/services/tds-register.service";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Badge } from "@/components/ui/badge";
import { formatMoney } from "@/lib/format";

const NEPALI_MONTHS = [
  { id: 0, name: "All Months / सम्पूर्ण आर्थिक वर्ष" },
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

export default function TdsRegisterPage() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id ?? 1;
  const fiscalYearId = fiscalSelection?.fiscalYearId;

  const [selectedMonth, setSelectedMonth] = React.useState<number>(0);
  const [fromDate, setFromDate] = React.useState<string>("");
  const [toDate, setToDate] = React.useState<string>("");

  const queryParams = React.useMemo(() => {
    return {
      companyId,
      fiscalYearId: fiscalYearId ?? undefined,
      nepaliMonth: selectedMonth > 0 ? selectedMonth : undefined,
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
    };
  }, [companyId, fiscalYearId, selectedMonth, fromDate, toDate]);

  const { data, isLoading, isError, error, refetch } = useGetTdsRegisterQuery(queryParams, {
    skip: !companyId || !activeBranchId,
  });

  const handleExportCSV = () => {
    if (!data || data.entries.length === 0) {
      toast.error("No TDS records to export");
      return;
    }

    const headers = [
      "S.N.",
      "Invoice #",
      "Invoice Date (AD)",
      "Invoice Date (BS)",
      "Supplier Name",
      "Supplier PAN",
      "TDS Section",
      "TDS Rate (%)",
      "Taxable Base Amount (NPR)",
      "VAT Amount (NPR)",
      "Gross Total (NPR)",
      "TDS Withheld (NPR)",
      "Net Payable (NPR)",
      "Status",
    ];

    const rows = data.entries.map((r, idx) => [
      idx + 1,
      `"${r.invoiceNumber}"`,
      `"${r.invoiceDate}"`,
      `"${r.invoiceDateNp}"`,
      `"${r.supplierName.replace(/"/g, '""')}"`,
      `"${r.supplierPan}"`,
      `"${r.tdsSection}"`,
      r.tdsRate.toFixed(2),
      r.taxableBaseAmount.toFixed(2),
      r.vatAmount.toFixed(2),
      r.grossAmount.toFixed(2),
      r.tdsAmount.toFixed(2),
      r.netPayableAmount.toFixed(2),
      `"${r.status}"`,
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8," +
      [headers.join(","), ...rows.map((e) => e.join(","))].join("\n");
    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute(
      "download",
      `nepal_e_tds_register_${data.fiscalYearCode || "all"}_${selectedMonth || "annual"}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("e-TDS Register exported successfully");
  };

  const handleResetFilters = () => {
    setSelectedMonth(0);
    setFromDate("");
    setToDate("");
  };

  return (
    <div className="space-y-6">
      {/* Title & Action Bar */}
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <Percent className="h-7 w-7 text-primary" />
            <h1 className="text-2xl font-bold tracking-tight">
              TDS Withholding Tax Register (कर कट्टी प्रतिवेदन)
            </h1>
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-sm text-muted-foreground mt-1">
            Statutory withholding tax register under Nepal Income Tax Act 2058 (आयकर ऐन २०५८, दफा ८७, ८८, ८९) for e-TDS return filing.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={handleExportCSV}
            disabled={!activeBranchId || !data || data.entries.length === 0}
          >
            <Download className="h-4 w-4 mr-2" />
            Export e-TDS CSV
          </Button>
          <Button
            variant="outline"
            size="sm"
            onClick={() => window.print()}
            disabled={!activeBranchId || !data || data.entries.length === 0}
          >
            <Printer className="h-4 w-4 mr-2" />
            Print
          </Button>
          <Button
            variant="outline"
            size="sm"
            onClick={() => refetch()}
            disabled={isLoading || !activeBranchId}
          >
            <RotateCcw className={`h-4 w-4 mr-2 ${isLoading ? "animate-spin" : ""}`} />
            Refresh
          </Button>
        </div>
      </div>

      {!activeBranchId && (
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing or exporting the TDS Withholding Tax Register." />
      )}
      {isError && activeBranchId && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load TDS Register for the selected branch."
          onRetry={refetch}
        />
      )}

      {/* Filter Card */}
      <Card>
        <CardContent className="pt-6">
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4 items-end">
            <div>
              <label className="text-sm font-medium mb-1.5 flex items-center gap-1.5">
                <Calendar className="h-4 w-4 text-muted-foreground" />
                Nepali Month (महिना)
              </label>
              <Select
                value={String(selectedMonth)}
                onValueChange={(val) => setSelectedMonth(Number(val))}
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {NEPALI_MONTHS.map((m) => (
                    <SelectItem key={m.id} value={String(m.id)}>
                      {m.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            <div>
              <label className="text-sm font-medium mb-1.5 block">
                Custom From Date (वैकल्पिक सुरु मिति)
              </label>
              <NepaliDatePicker
                value={fromDate}
                onChange={(ad) => setFromDate(ad)}
                placeholder="From date..."
              />
            </div>

            <div>
              <label className="text-sm font-medium mb-1.5 block">
                Custom To Date (वैकल्पिक अन्त्य मिति)
              </label>
              <NepaliDatePicker
                value={toDate}
                onChange={(ad) => setToDate(ad)}
                placeholder="To date..."
              />
            </div>

            <div>
              <Button
                variant="ghost"
                size="sm"
                className="w-full"
                onClick={handleResetFilters}
              >
                <Filter className="h-4 w-4 mr-2" />
                Reset Filters
              </Button>
            </div>
          </div>
        </CardContent>
      </Card>

      {/* Summary KPI Cards */}
      {data && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <Card className="border-l-4 border-l-blue-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Taxable Base (कर योग्य रकम)
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono">
                {formatMoney(data.totalTaxableBaseAmount)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0">
              <p className="text-xs text-muted-foreground">
                Base amount subject to withholding
              </p>
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-emerald-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Gross Invoice Total (कुल बिल रकम)
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono">
                {formatMoney(data.totalGrossAmount)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0">
              <p className="text-xs text-muted-foreground">
                Includes VAT {formatMoney(data.totalVatAmount)}
              </p>
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-rose-500 bg-rose-50/20 dark:bg-rose-950/20">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-rose-700 dark:text-rose-300">
                Total TDS Withheld (कुल कर कट्टी)
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono text-rose-700 dark:text-rose-300">
                {formatMoney(data.totalTdsWithheld)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0">
              <p className="text-xs text-muted-foreground">
                Payable to IRD Revenue Account 2050
              </p>
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-indigo-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Net Payable (खुद भुक्तानी)
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono text-indigo-700 dark:text-indigo-300">
                {formatMoney(data.totalNetPayable)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0">
              <p className="text-xs text-muted-foreground">
                Disbursed to suppliers across {data.totalRecords} invoices
              </p>
            </CardContent>
          </Card>
        </div>
      )}

      {/* Section-wise Summaries */}
      {data && data.sectionSummaries.length > 0 && (
        <Card>
          <CardHeader className="pb-3">
            <CardTitle className="text-sm font-semibold flex items-center gap-2">
              <ShieldCheck className="h-4 w-4 text-primary" />
              e-TDS Section Summary Breakdown (दफा अनुसार कर कट्टी सारांश)
            </CardTitle>
          </CardHeader>
          <CardContent className="pt-0">
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              {data.sectionSummaries.map((sec) => (
                <div
                  key={sec.section + sec.rate}
                  className="p-3 rounded-lg border bg-muted/40 space-y-1"
                >
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-semibold">{sec.sectionName}</span>
                    <Badge variant="outline" className="text-[11px] font-mono">
                      {sec.rate}% TDS
                    </Badge>
                  </div>
                  <div className="flex items-center justify-between text-xs pt-1">
                    <span className="text-muted-foreground">Base Amount:</span>
                    <span className="font-mono font-medium">{formatMoney(sec.totalTaxableBase)}</span>
                  </div>
                  <div className="flex items-center justify-between text-xs font-semibold text-rose-600">
                    <span>Tax Withheld:</span>
                    <span className="font-mono">{formatMoney(sec.totalTdsAmount)}</span>
                  </div>
                  <div className="text-[11px] text-muted-foreground pt-0.5">
                    {sec.transactionCount} transaction(s)
                  </div>
                </div>
              ))}
            </div>
          </CardContent>
        </Card>
      )}

      {/* Official Heading for Printable View */}
      <div className="text-center space-y-1 py-2 border-b">
        <h2 className="text-lg font-bold">{data?.companyName || "Company"}</h2>
        <p className="text-xs text-muted-foreground">
          स्थायी लेखा नं. (PAN): <span className="font-mono font-semibold">{data?.companyPan || "—"}</span>
          {" | "}आर्थिक वर्ष: <span className="font-semibold">{data?.fiscalYearCode || "—"}</span>
          {" | "}अवधि: <span className="font-semibold">{data?.nepaliMonthName || "All"}</span>
        </p>
      </div>

      {/* Table */}
      <Card>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <Table>
              <TableHeader>
                <TableRow className="bg-muted/50 text-[12px]">
                  <TableHead className="w-12 text-center">क्र.सं.</TableHead>
                  <TableHead>बिल नम्बर (Invoice #)</TableHead>
                  <TableHead>मिति (Date)</TableHead>
                  <TableHead>आपूर्तिकर्ता (Supplier)</TableHead>
                  <TableHead>प्यान नं. (PAN)</TableHead>
                  <TableHead>कर कट्टी दफा (Section)</TableHead>
                  <TableHead className="text-right">दर (%)</TableHead>
                  <TableHead className="text-right">कर योग्य रकम (Base)</TableHead>
                  <TableHead className="text-right">भ्याट (VAT)</TableHead>
                  <TableHead className="text-right">कुल बिल (Gross)</TableHead>
                  <TableHead className="text-right font-bold text-rose-600">कट्टी कर (TDS)</TableHead>
                  <TableHead className="text-right font-bold text-indigo-600">खुद भुक्तानी (Net)</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading ? (
                  <TableRow>
                    <TableCell colSpan={12} className="text-center py-12 text-muted-foreground">
                      <Loader2 className="h-6 w-6 animate-spin mx-auto mb-2 text-primary" />
                      Loading TDS Register transactions...
                    </TableCell>
                  </TableRow>
                ) : !data || data.entries.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={12} className="text-center py-12 text-muted-foreground">
                      कुनै कर कट्टी (TDS) प्रविष्टि फेला परेन। (No TDS entries found for this period.)
                    </TableCell>
                  </TableRow>
                ) : (
                  data.entries.map((row, idx) => (
                    <TableRow key={row.invoiceId} className="text-xs hover:bg-muted/30">
                      <TableCell className="text-center font-mono text-muted-foreground">
                        {idx + 1}
                      </TableCell>
                      <TableCell className="font-mono font-semibold">
                        {row.invoiceNumber}
                      </TableCell>
                      <TableCell className="whitespace-nowrap">
                        <div>{row.invoiceDate}</div>
                        <div className="text-[11px] text-muted-foreground font-mono">
                          {row.invoiceDateNp}
                        </div>
                      </TableCell>
                      <TableCell className="font-medium max-w-[180px] truncate">
                        {row.supplierName}
                      </TableCell>
                      <TableCell className="font-mono">{row.supplierPan}</TableCell>
                      <TableCell>
                        <Badge variant="outline" className="text-[11px]">
                          {row.tdsSection}
                        </Badge>
                      </TableCell>
                      <TableCell className="text-right font-mono font-semibold">
                        {row.tdsRate.toFixed(2)}%
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {formatMoney(row.taxableBaseAmount)}
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {formatMoney(row.vatAmount)}
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {formatMoney(row.grossAmount)}
                      </TableCell>
                      <TableCell className="text-right font-mono font-bold text-rose-600">
                        {formatMoney(row.tdsAmount)}
                      </TableCell>
                      <TableCell className="text-right font-mono font-bold text-indigo-600">
                        {formatMoney(row.netPayableAmount)}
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
  );
}
