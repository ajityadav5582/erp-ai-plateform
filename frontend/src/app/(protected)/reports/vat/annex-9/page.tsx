"use client";

import * as React from "react";
import {
  Calendar,
  FileSpreadsheet,
  Loader2,
  Printer,
  RotateCcw,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetAnnex9CreditNotesQuery } from "@/services/annex-9.service";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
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

export default function SalesReturnAnnex9Page() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id ?? 1;
  const fiscalYearId = fiscalSelection?.fiscalYearId;

  const [selectedMonth, setSelectedMonth] = React.useState<number>(0);

  const queryParams = React.useMemo(() => {
    return {
      companyId,
      fiscalYearId: fiscalYearId ?? undefined,
      nepaliMonth: selectedMonth > 0 ? selectedMonth : undefined,
    };
  }, [companyId, fiscalYearId, selectedMonth]);

  const { data, isLoading, isError, error, refetch } = useGetAnnex9CreditNotesQuery(
    queryParams,
    { skip: !companyId || !activeBranchId }
  );

  const handlePrint = () => {
    window.print();
  };

  const handleExportCsv = () => {
    if (!data?.entries?.length) {
      toast.error("No entries to export");
      return;
    }

    const headers = [
      "मिति (BS)",
      "Date (AD)",
      "क्रेडिट नोट नं.",
      "कर बिजक नं.",
      "क्रेताको नाम",
      "स्थायी लेखा नं. (PAN)",
      "फिर्ता वस्तु/सेवा विवरण",
      "परिमाण",
      "एकाई",
      "करयोग्य मूल्य (रु)",
      "कर छुट मूल्य (रु)",
      "१३% भ्याट (रु)",
      "कुल जम्मा रकम (रु)",
      "स्रोत",
      "फिर्ताको कारण",
    ];

    const rows = data.entries.map((e) => [
      `"${e.returnDateNp || ""}"`,
      `"${e.returnDate || ""}"`,
      `"${e.creditNoteNumber || ""}"`,
      `"${e.originalInvoiceNumber || ""}"`,
      `"${(e.customerName || "").replace(/"/g, '""')}"`,
      `"${e.customerPan || ""}"`,
      `"${(e.itemDescription || "").replace(/"/g, '""')}"`,
      e.returnQuantity || 0,
      `"${e.uomCode || ""}"`,
      e.taxableAmount || 0,
      e.exemptAmount || 0,
      e.vatAmount || 0,
      e.totalAmount || 0,
      `"${e.source || ""}"`,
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
      `Annex_9_Credit_Notes_${data.fiscalYearCode || "FY"}_Month_${selectedMonth}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Annex 9 Credit Notes CSV exported successfully");
  };

  return (
    <div className="space-y-6 print:space-y-4 print:p-0">
      {/* Top Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 print:hidden">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-bold tracking-tight text-foreground flex items-center gap-2">
              <RotateCcw className="h-6 w-6 text-primary" />
              Sales Return Register (Annex 9) / बिक्री फिर्ता खाता
            </h1>
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-xs text-muted-foreground mt-1">
            Statutory Credit Note Register under Government of Nepal VAT Act 2052, Rule 23(1) (अनुसूची - ९)
          </p>
        </div>

        <div className="flex items-center gap-2">
          {/* Month Selector */}
          <Select
            value={String(selectedMonth)}
            onValueChange={(val) => setSelectedMonth(Number(val))}
          >
            <SelectTrigger className="w-[200px] h-9 text-xs">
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

          <Button variant="outline" size="sm" onClick={handleExportCsv} disabled={!activeBranchId || !data} className="h-9 gap-1.5 text-xs">
            <FileSpreadsheet className="h-3.5 w-3.5" />
            Export CSV
          </Button>

          <Button variant="outline" size="sm" onClick={handlePrint} className="h-9 gap-1.5 text-xs">
            <Printer className="h-3.5 w-3.5" />
            Print
          </Button>
        </div>
      </div>

      {!activeBranchId && (
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing or exporting Annex 9 Sales Return Register." />
      )}
      {isError && activeBranchId && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Annex 9 Sales Return Register for the selected branch."
          onRetry={refetch}
        />
      )}

      {/* Official IRD Statutory Header (Shown in Print & Screen) */}
      <div className="rounded-lg border bg-card p-4 text-center space-y-1 shadow-sm">
        <h2 className="text-sm font-semibold tracking-wide text-foreground">
          नेपाल सरकार / अर्थ मन्त्रालय / आन्तरिक राजस्व विभाग
        </h2>
        <h3 className="text-xs font-medium text-muted-foreground">
          अनुसूची - ९ (नियम २३ को उपनियम (१) सँग सम्बन्धित)
        </h3>
        <h1 className="text-base font-bold text-foreground">
          बिक्री फिर्ता खाता (Sales Return / Credit Note Register)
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
          <div className="text-[11px] text-muted-foreground">Total Credit Notes (जम्मा फिर्ता)</div>
          <div className="text-lg font-bold font-mono mt-1">
            {data?.totalRecords ?? 0} <span className="text-xs font-normal text-muted-foreground">docs</span>
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Taxable Returns (करयोग्य फिर्ता रकम)</div>
          <div className="text-lg font-bold font-mono text-foreground mt-1">
            {formatMoney(data?.totalTaxableAmount ?? 0, "NPR")}
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">13% Output VAT Reversed (१३% भ्याट)</div>
          <div className="text-lg font-bold font-mono text-purple-600 dark:text-purple-400 mt-1">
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
        {isLoading ? (
          <div className="flex flex-col items-center justify-center py-16 text-muted-foreground text-xs gap-2">
            <Loader2 className="h-6 w-6 animate-spin text-primary" />
            <span>Loading statutory Annex 9 Credit Note Register...</span>
          </div>
        ) : !data?.entries?.length ? (
          <div className="text-center py-16 text-xs text-muted-foreground space-y-1">
            <p className="font-semibold text-foreground text-sm">No Sales Returns Found</p>
            <p>There are no credit notes recorded for this fiscal year/month.</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <Table className="text-xs">
              <TableHeader>
                <TableRow className="bg-muted/50 text-[11px]">
                  <TableHead className="w-12 text-center">क्र.सं.</TableHead>
                  <TableHead>मिति (BS / AD)</TableHead>
                  <TableHead>क्रेडिट नोट नं.</TableHead>
                  <TableHead>कर बिजक नं.</TableHead>
                  <TableHead>क्रेताको नाम</TableHead>
                  <TableHead>प्यान नं.</TableHead>
                  <TableHead>फिर्ता विवरण</TableHead>
                  <TableHead className="text-right">परिमाण</TableHead>
                  <TableHead className="text-right">करयोग्य मूल्य (रु)</TableHead>
                  <TableHead className="text-right">कर छुट मूल्य (रु)</TableHead>
                  <TableHead className="text-right">१३% भ्याट (रु)</TableHead>
                  <TableHead className="text-right font-semibold">कुल फिर्ता रकम (रु)</TableHead>
                  <TableHead className="text-center">स्रोत</TableHead>
                  <TableHead>कैफियत</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {data.entries.map((row, idx) => (
                  <TableRow key={row.id ?? idx} className="hover:bg-muted/30">
                    <TableCell className="text-center font-mono text-muted-foreground">
                      {idx + 1}
                    </TableCell>
                    <TableCell>
                      <div className="font-medium font-mono">{row.returnDateNp || "—"}</div>
                      <div className="text-[10px] text-muted-foreground font-mono">{row.returnDate}</div>
                    </TableCell>
                    <TableCell className="font-mono font-semibold text-primary">
                      {row.creditNoteNumber}
                    </TableCell>
                    <TableCell className="font-mono text-muted-foreground">
                      {row.originalInvoiceNumber}
                    </TableCell>
                    <TableCell className="font-medium max-w-[180px] truncate" title={row.customerName}>
                      {row.customerName}
                    </TableCell>
                    <TableCell className="font-mono text-muted-foreground">
                      {row.customerPan || "—"}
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
                    <TableCell className="text-right font-mono text-purple-600 dark:text-purple-400">
                      {formatMoney(row.vatAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-right font-mono font-bold">
                      {formatMoney(row.totalAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-center">
                      <Badge variant="outline" className={`text-[10px] ${row.source === 'POS' ? 'border-amber-500/40 text-amber-600' : 'border-blue-500/40 text-blue-600'}`}>
                        {row.source}
                      </Badge>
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
                  <TableCell className="text-right font-mono font-bold text-purple-600 dark:text-purple-400">
                    {formatMoney(data.totalVatAmount, "NPR")}
                  </TableCell>
                  <TableCell className="text-right font-mono font-bold text-primary">
                    {formatMoney(data.grandTotalAmount, "NPR")}
                  </TableCell>
                  <TableCell colSpan={2}></TableCell>
                </TableRow>
              </TableBody>
            </Table>
          </div>
        )}
      </div>
    </div>
  );
}

