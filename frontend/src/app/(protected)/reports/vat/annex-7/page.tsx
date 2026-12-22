"use client";

import * as React from "react";
import Link from "next/link";
import {
  AlertCircle,
  AlertTriangle,
  Building2,
  Calendar,
  Download,
  FileSpreadsheet,
  FileText,
  Loader2,
  Printer,
  RefreshCw,
  RotateCcw,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetAnnex7DebitNotesQuery } from "@/services/annex-7.service";
import { useAppSelector } from "@/store/hooks";
import { axiosInstance } from "@/services/http-client";
import { getApiErrorMessage } from "@/services/error-handler";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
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

export default function PurchaseReturnAnnex7Page() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);

  const companyId = fiscalSelection?.companyId ?? selectedCompany?.id ?? null;
  const activeFiscalYearId = fiscalSelection?.fiscalYearId ?? null;

  const [fiscalScope, setFiscalScope] = React.useState<"active" | "all">("active");
  const [selectedMonth, setSelectedMonth] = React.useState<number>(0);
  const [exportingType, setExportingType] = React.useState<"excel" | "pdf" | null>(null);

  const fiscalYearId = fiscalScope === "active" ? (activeFiscalYearId ?? undefined) : undefined;

  const queryParams = React.useMemo(() => {
    return {
      companyId: companyId ?? undefined,
      fiscalYearId: fiscalYearId ?? undefined,
      nepaliMonth: selectedMonth > 0 ? selectedMonth : undefined,
    };
  }, [companyId, fiscalYearId, selectedMonth]);

  const { data, isLoading, isFetching, isError, error, refetch } =
    useGetAnnex7DebitNotesQuery(queryParams, {
      skip: !companyId || !activeBranchId,
    });

  const handlePrint = () => {
    window.print();
  };

  const handleDownloadBinary = async (format: "excel" | "pdf") => {
    if (!activeBranchId) {
      toast.error("Please select an active branch before exporting Annex 7.");
      return;
    }
    setExportingType(format);
    try {
      const response = await axiosInstance.get<Blob>(
        `/reports/vat/annex-7/export/${format}`,
        {
          params: queryParams,
          responseType: "blob",
        }
      );
      const ext = format === "excel" ? "xlsx" : "pdf";
      const url = window.URL.createObjectURL(response.data);
      const link = document.createElement("a");
      link.href = url;
      link.download = `annex-7-debit-notes-month-${selectedMonth}.${ext}`;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      window.URL.revokeObjectURL(url);
      toast.success(`Exported Annex 7 ${format.toUpperCase()} successfully`);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    } finally {
      setExportingType(null);
    }
  };

  const handleExportCsv = () => {
    if (!data?.entries?.length) {
      toast.error("No entries to export");
      return;
    }

    const headers = [
      "मिति (BS)",
      "Date (AD)",
      "डेबिट नोट नं.",
      "खरिद बिजक नं.",
      "आपूर्तिकर्ताको नाम",
      "स्थायी लेखा नं. (PAN)",
      "फिर्ता वस्तु/सेवा विवरण",
      "परिमाण",
      "एकाई",
      "करयोग्य मूल्य (रु)",
      "कर छुट मूल्य (रु)",
      "१३% भ्याट (रु)",
      "कुल जम्मा रकम (रु)",
      "फिर्ताको कारण",
    ];

    const rows = data.entries.map((e) => [
      `"${e.returnDateNp || ""}"`,
      `"${e.returnDate || ""}"`,
      `"${e.debitNoteNumber || ""}"`,
      `"${e.originalInvoiceNumber || ""}"`,
      `"${(e.supplierName || "").replace(/"/g, '""')}"`,
      `"${e.supplierPan || ""}"`,
      `"${(e.itemDescription || "").replace(/"/g, '""')}"`,
      e.returnQuantity || 0,
      `"${e.uomCode || ""}"`,
      e.taxableAmount || 0,
      e.exemptAmount || 0,
      e.vatAmount || 0,
      e.totalAmount || 0,
      `"${(e.reason || "").replace(/"/g, '""')}"`,
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8,\uFEFF" +
      [headers.join(","), ...rows.map((r) => r.join(","))].join("\n");

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute(
      "download",
      `Annex_7_Debit_Notes_${data.fiscalYearCode || "FY"}_Month_${selectedMonth}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Debit Notes CSV exported successfully");
  };

  return (
    <div className="space-y-6 p-4 sm:p-6 print:space-y-4 print:p-0">
      {/* Top Header */}
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4 print:hidden">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-bold tracking-tight text-foreground flex items-center gap-2">
              <RotateCcw className="h-6 w-6 text-primary" />
              Purchase Return Register (Annex 7) / खरिद फिर्ता खाता
            </h1>
            <Badge variant={activeBranchId ? "secondary" : "destructive"} className="gap-1 text-xs">
              <Building2 className="h-3.5 w-3.5" />
              {activeBranchId ? activeBranchName || `Branch #${activeBranchId}` : "Select Branch"}
            </Badge>
          </div>
          <p className="text-xs text-muted-foreground mt-1">
            Statutory Debit Note Register under Government of Nepal VAT Act 2052, Rule 23(1)(g) (अनुसूची - ७)
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {/* Fiscal Year Scope Selector */}
          {activeFiscalYearId && (
            <Select
              value={fiscalScope}
              onValueChange={(val) => setFiscalScope(val as "active" | "all")}
            >
              <SelectTrigger className="w-[180px] h-9 text-xs">
                <SelectValue placeholder="Fiscal Year Scope" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="active" className="text-xs">
                  {fiscalSelection?.fiscalYearName || "Active Fiscal Year"}
                </SelectItem>
                <SelectItem value="all" className="text-xs">
                  All Fiscal Years
                </SelectItem>
              </SelectContent>
            </Select>
          )}

          {/* Month Selector */}
          <Select
            value={String(selectedMonth)}
            onValueChange={(val) => setSelectedMonth(Number(val))}
          >
            <SelectTrigger className="w-[210px] h-9 text-xs">
              <Calendar className="h-3.5 w-3.5 mr-1.5 text-muted-foreground" />
              <SelectValue placeholder="Select Month" />
            </SelectTrigger>
            <SelectContent>
              {NEPALI_MONTHS.map((m) => (
                <SelectItem key={m.id} value={String(m.id)} className="text-xs">
                  {m.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          <Button variant="outline" size="sm" asChild className="h-9 gap-1.5 text-xs">
            <Link href="/purchase-returns">
              <RotateCcw className="h-3.5 w-3.5" />
              Manage Returns
            </Link>
          </Button>

          <Button variant="outline" size="sm" onClick={handleExportCsv} className="h-9 gap-1.5 text-xs">
            <FileSpreadsheet className="h-3.5 w-3.5" />
            CSV
          </Button>

          <Button
            variant="outline"
            size="sm"
            onClick={() => handleDownloadBinary("excel")}
            disabled={exportingType !== null || !activeBranchId}
            className="h-9 gap-1.5 text-xs"
          >
            {exportingType === "excel" ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Download className="h-3.5 w-3.5" />
            )}
            Excel
          </Button>

          <Button
            variant="outline"
            size="sm"
            onClick={() => handleDownloadBinary("pdf")}
            disabled={exportingType !== null || !activeBranchId}
            className="h-9 gap-1.5 text-xs"
          >
            {exportingType === "pdf" ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <FileText className="h-3.5 w-3.5" />
            )}
            PDF
          </Button>

          <Button variant="outline" size="sm" onClick={handlePrint} className="h-9 gap-1.5 text-xs">
            <Printer className="h-3.5 w-3.5" />
            Print
          </Button>
        </div>
      </div>

      {/* Missing Branch Warning */}
      {!activeBranchId && (
        <div className="flex items-start gap-2.5 rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-xs text-amber-900 dark:text-amber-200 print:hidden">
          <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600 dark:text-amber-400 mt-0.5" />
          <div>
            <p className="font-semibold">Select a specific branch to view Annex 7 Debit Note Register</p>
            <p className="text-[11px] opacity-90 mt-0.5">
              Statutory VAT registers are strictly branch-isolated. Choose a branch in the header bar to generate this report.
            </p>
          </div>
        </div>
      )}

      {/* Error State Banner */}
      {isError && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-destructive/30 bg-destructive/5 p-3.5 text-xs print:hidden">
          <div className="flex items-center gap-2 text-destructive">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>Failed to load Annex 7 Debit Note Register: {getApiErrorMessage(error)}</span>
          </div>
          <Button variant="outline" size="sm" onClick={() => refetch()} className="h-7 gap-1 text-xs">
            <RefreshCw className="h-3 w-3" />
            Retry
          </Button>
        </div>
      )}

      {/* Official IRD Statutory Header (Shown in Print & Screen) */}
      <div className="rounded-lg border bg-card p-4 text-center space-y-1 shadow-sm">
        <h2 className="text-sm font-semibold tracking-wide text-foreground">
          नेपाल सरकार / अर्थ मन्त्रालय / आन्तरिक राजस्व विभाग
        </h2>
        <h3 className="text-xs font-medium text-muted-foreground">
          अनुसूची - ७ (नियम २३ को उपनियम (१) को खण्ड (छ) सँग सम्बन्धित)
        </h3>
        <h1 className="text-base font-bold text-foreground">
          खरिद फिर्ता खाता (Purchase Return / Debit Note Register)
        </h1>
        <div className="flex flex-wrap items-center justify-center gap-4 text-xs text-muted-foreground pt-2 border-t mt-2">
          <span>
            करदाताको नाम:{" "}
            <strong className="text-foreground">
              {data?.companyName || selectedCompany?.name || "Company"}
            </strong>
          </span>
          <span>&bull;</span>
          <span>
            स्थायी लेखा नम्बर (PAN):{" "}
            <strong className="text-foreground font-mono">
              {data?.companyPan || "—"}
            </strong>
          </span>
          <span>&bull;</span>
          <span>
            आर्थिक वर्ष:{" "}
            <strong className="text-foreground font-mono">
              {data?.fiscalYearCode || "—"}
            </strong>
          </span>
          <span>&bull;</span>
          <span>
            कर अवधि:{" "}
            <strong className="text-foreground">
              {data?.nepaliMonthName || "All Months"}
            </strong>
          </span>
        </div>
      </div>

      {/* KPI Metric Cards */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-3 print:hidden">
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Total Debit Notes (जम्मा फिर्ता)</div>
          <div className="text-lg font-bold font-mono mt-1">
            {data?.totalRecords ?? 0} <span className="text-xs font-normal text-muted-foreground">docs</span>
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Taxable Returns (करयोग्य रकम)</div>
          <div className="text-lg font-bold font-mono text-foreground mt-1">
            {formatMoney(data?.totalTaxableAmount ?? 0, "NPR")}
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">13% VAT Reversed (१३% भ्याट)</div>
          <div className="text-lg font-bold font-mono text-emerald-600 dark:text-emerald-400 mt-1">
            {formatMoney(data?.totalVatAmount ?? 0, "NPR")}
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Grand Total (कुल फिर्ता रकम)</div>
          <div className="text-lg font-bold font-mono text-foreground mt-1">
            {formatMoney(data?.grandTotalAmount ?? 0, "NPR")}
          </div>
        </Card>
      </div>

      {/* Statutory Register Table */}
      <div className="rounded-lg border bg-card shadow-sm overflow-hidden">
        {!activeBranchId ? (
          <div className="text-center py-14 text-xs text-muted-foreground space-y-1">
            <p className="font-semibold text-foreground text-sm">Branch Selection Required</p>
            <p>Choose a branch from the header bar above to view Annex 7 Debit Note entries.</p>
          </div>
        ) : isLoading || isFetching ? (
          <div className="flex flex-col items-center justify-center py-16 text-muted-foreground text-xs gap-2">
            <Loader2 className="h-6 w-6 animate-spin text-primary" />
            <span>Loading statutory Annex 7 Debit Note Register...</span>
          </div>
        ) : !data?.entries?.length ? (
          <div className="text-center py-16 text-xs text-muted-foreground space-y-1">
            <p className="font-semibold text-foreground text-sm">No Purchase Returns Found</p>
            <p>There are no debit notes recorded for this fiscal year/month.</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <Table className="text-xs">
              <TableHeader>
                <TableRow className="bg-muted/50 text-[11px]">
                  <TableHead className="w-12 text-center">क्र.सं.</TableHead>
                  <TableHead>मिति (BS / AD)</TableHead>
                  <TableHead>डेबिट नोट नं.</TableHead>
                  <TableHead>खरिद बिजक नं.</TableHead>
                  <TableHead>आपूर्तिकर्ताको नाम</TableHead>
                  <TableHead>प्यान नं.</TableHead>
                  <TableHead>फिर्ता विवरण</TableHead>
                  <TableHead className="text-right">परिमाण</TableHead>
                  <TableHead className="text-right">करयोग्य मूल्य (रु)</TableHead>
                  <TableHead className="text-right">कर छुट मूल्य (रु)</TableHead>
                  <TableHead className="text-right">१३% भ्याट (रु)</TableHead>
                  <TableHead className="text-right font-semibold">कुल फिर्ता रकम (रु)</TableHead>
                  <TableHead>कैफियत</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {data.entries.map((row, idx) => (
                  <TableRow key={`${row.id ?? "row"}-${idx}`} className="hover:bg-muted/30">
                    <TableCell className="text-center font-mono text-muted-foreground">
                      {idx + 1}
                    </TableCell>
                    <TableCell>
                      <div className="font-medium font-mono">{row.returnDateNp || "—"}</div>
                      <div className="text-[10px] text-muted-foreground font-mono">{row.returnDate}</div>
                    </TableCell>
                    <TableCell className="font-mono font-semibold text-primary">
                      {row.debitNoteNumber}
                    </TableCell>
                    <TableCell className="font-mono text-muted-foreground">
                      {row.originalInvoiceNumber}
                    </TableCell>
                    <TableCell className="font-medium max-w-[180px] truncate" title={row.supplierName}>
                      {row.supplierName}
                    </TableCell>
                    <TableCell className="font-mono text-muted-foreground">
                      {row.supplierPan || "—"}
                    </TableCell>
                    <TableCell className="max-w-[180px] truncate" title={row.itemDescription}>
                      {row.itemDescription || "General Return"}
                    </TableCell>
                    <TableCell className="text-right font-mono">
                      {row.returnQuantity ? `${row.returnQuantity} ${row.uomCode || ""}` : "—"}
                    </TableCell>
                    <TableCell className="text-right font-mono">
                      {formatMoney(row.taxableAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-right font-mono">
                      {formatMoney(row.exemptAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-right font-mono text-emerald-600 dark:text-emerald-400">
                      {formatMoney(row.vatAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-right font-mono font-bold">
                      {formatMoney(row.totalAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-muted-foreground text-[11px] max-w-[140px] truncate" title={row.reason}>
                      {row.reason || "—"}
                    </TableCell>
                  </TableRow>
                ))}

                {/* Grand Totals Footer */}
                <TableRow className="bg-muted font-bold text-xs border-t-2">
                  <TableCell colSpan={8} className="text-right uppercase tracking-wider">
                    जम्मा कुल रकम (Grand Total):
                  </TableCell>
                  <TableCell className="text-right font-mono font-bold">
                    {formatMoney(data.totalTaxableAmount, "NPR")}
                  </TableCell>
                  <TableCell className="text-right font-mono font-bold">
                    {formatMoney(data.totalExemptAmount, "NPR")}
                  </TableCell>
                  <TableCell className="text-right font-mono font-bold text-emerald-600 dark:text-emerald-400">
                    {formatMoney(data.totalVatAmount, "NPR")}
                  </TableCell>
                  <TableCell className="text-right font-mono font-bold text-primary">
                    {formatMoney(data.grandTotalAmount, "NPR")}
                  </TableCell>
                  <TableCell></TableCell>
                </TableRow>
              </TableBody>
            </Table>
          </div>
        )}
      </div>
    </div>
  );
}
