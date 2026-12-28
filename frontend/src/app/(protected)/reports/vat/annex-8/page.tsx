"use client";

import * as React from "react";
import {
  Calendar,
  FileSpreadsheet,
  Loader2,
  Printer,
  ShoppingBag,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetAnnex8PurchaseBookQuery } from "@/services/annex-8.service";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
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
import { Badge } from "@/components/ui/badge";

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

export default function PurchaseBookAnnex8Page() {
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

  const { data, isLoading, isError, error, refetch } = useGetAnnex8PurchaseBookQuery(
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
      "खरिद बिजक नं.",
      "आपूर्तिकर्ताको नाम",
      "स्थायी लेखा नं. (PAN)",
      "कुल जम्मा खरिद (रु)",
      "कर छुट खरिद (रु)",
      "करयोग्य खरिद (रु)",
      "१३% भ्याट (रु)",
      "अवस्था",
    ];

    const rows = data.entries.map((e) => [
      `"${e.invoiceDateNp || ""}"`,
      `"${e.invoiceDate || ""}"`,
      `"${e.invoiceNumber || ""}"`,
      `"${(e.supplierName || "").replace(/"/g, '""')}"`,
      `"${e.supplierPan || ""}"`,
      e.totalAmount || 0,
      e.exemptAmount || 0,
      e.taxableAmount || 0,
      e.vatAmount || 0,
      `"${e.status || ""}"`,
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8,\uFEFF" +
      [headers.join(","), ...rows.map((r) => r.join(","))].join("\n");

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute(
      "download",
      `Annex8_Purchase_Book_${data.companyPan || "tax"}_${data.fiscalYearCode || "FY"}_M${selectedMonth}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Annex 8 Purchase Book CSV exported successfully");
  };

  return (
    <div className="space-y-6 print:space-y-4 print:p-0">
      {/* Top Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 print:hidden">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-bold tracking-tight text-foreground flex items-center gap-2">
              <ShoppingBag className="h-6 w-6 text-primary" />
              Purchase Register (Annex 8) / खरिद खाता
            </h1>
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-xs text-muted-foreground mt-1">
            Statutory Purchase Book under Government of Nepal VAT Act 2052, Rule 23(1) (अनुसूची - ८)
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
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing or exporting Annex 8 Purchase Register." />
      )}
      {isError && activeBranchId && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Annex 8 Purchase Register for the selected branch."
          onRetry={refetch}
        />
      )}

      {/* Official IRD Statutory Header (Shown in Print & Screen) */}
      <div className="rounded-lg border bg-card p-4 text-center space-y-1 shadow-sm">
        <h2 className="text-sm font-semibold tracking-wide text-foreground">
          नेपाल सरकार / अर्थ मन्त्रालय / आन्तरिक राजस्व विभाग
        </h2>
        <h3 className="text-xs font-medium text-muted-foreground">
          अनुसूची - ८ (नियम २३ को उपनियम (१) सँग सम्बन्धित)
        </h3>
        <h1 className="text-base font-bold text-foreground">
          खरिद खाता (Purchase Book / Register)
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
      <div className="grid grid-cols-2 md:grid-cols-5 gap-3 print:hidden">
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Total Bills (जम्मा खरिद बिल संख्या)</div>
          <div className="text-lg font-bold font-mono mt-1">
            {data?.totalRecords ?? 0} <span className="text-xs font-normal text-muted-foreground">bills</span>
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Taxable Purchases (करयोग्य खरिद)</div>
          <div className="text-lg font-bold font-mono text-foreground mt-1">
            {formatMoney(data?.totalTaxableAmount ?? 0, "NPR")}
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Exempt Purchases (कर छुट खरिद)</div>
          <div className="text-lg font-bold font-mono text-muted-foreground mt-1">
            {formatMoney(data?.totalExemptAmount ?? 0, "NPR")}
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">13% Input VAT (१३% इनपुट भ्याट)</div>
          <div className="text-lg font-bold font-mono text-emerald-600 dark:text-emerald-400 mt-1">
            {formatMoney(data?.totalVatAmount ?? 0, "NPR")}
          </div>
        </Card>
        <Card className="p-3">
          <div className="text-[11px] text-muted-foreground">Grand Total (कुल जम्मा खरिद)</div>
          <div className="text-lg font-bold font-mono text-primary mt-1">
            {formatMoney(data?.grandTotalAmount ?? 0, "NPR")}
          </div>
        </Card>
      </div>

      {/* Statutory Register Table */}
      <div className="rounded-lg border bg-card shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          <Table>
            <TableHeader className="bg-muted/50">
              <TableRow className="text-[11px]">
                <TableHead className="w-[50px] text-center">क्र.सं.</TableHead>
                <TableHead className="w-[90px]">मिति (BS)</TableHead>
                <TableHead className="w-[85px]">Date (AD)</TableHead>
                <TableHead className="w-[120px]">बीजक नं.</TableHead>
                <TableHead>आपूर्तिकर्ताको नाम</TableHead>
                <TableHead className="w-[100px]">PAN नं.</TableHead>
                <TableHead className="text-right">कुल खरिद (रु)</TableHead>
                <TableHead className="text-right">कर छुट (रु)</TableHead>
                <TableHead className="text-right">करयोग्य खरिद (रु)</TableHead>
                <TableHead className="text-right">१३% भ्याट (रु)</TableHead>
                <TableHead className="w-[80px] text-center">अवस्था</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableRow>
                  <TableCell colSpan={11} className="h-32 text-center text-xs text-muted-foreground">
                    <div className="flex items-center justify-center gap-2">
                      <Loader2 className="h-4 w-4 animate-spin text-primary" />
                      Loading Annex 8 Purchase Book...
                    </div>
                  </TableCell>
                </TableRow>
              ) : !data?.entries?.length ? (
                <TableRow>
                  <TableCell colSpan={11} className="h-28 text-center text-xs text-muted-foreground">
                    No purchase bills recorded for this tax period.
                  </TableCell>
                </TableRow>
              ) : (
                data.entries.map((row, idx) => (
                  <TableRow key={row.id} className="text-xs hover:bg-muted/30">
                    <TableCell className="text-center font-mono text-[11px] text-muted-foreground">
                      {idx + 1}
                    </TableCell>
                    <TableCell className="font-mono text-[11px]">{row.invoiceDateNp || "—"}</TableCell>
                    <TableCell className="font-mono text-[11px] text-muted-foreground">
                      {row.invoiceDate || "—"}
                    </TableCell>
                    <TableCell className="font-mono font-medium text-foreground">
                      <div>{row.invoiceNumber}</div>
                      {row.customsDeclarationNumber && (
                        <div className="text-[10px] font-normal text-primary">
                          प्रज्ञापन पत्र: {row.customsDeclarationNumber}
                        </div>
                      )}
                    </TableCell>
                    <TableCell className="font-medium max-w-[200px] truncate" title={row.supplierName}>
                      {row.supplierName}
                    </TableCell>
                    <TableCell className="font-mono text-[11px]">
                      {row.supplierPan || "—"}
                    </TableCell>
                    <TableCell className="text-right font-mono font-medium">
                      {formatMoney(row.totalAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-right font-mono text-muted-foreground">
                      {formatMoney(row.exemptAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-right font-mono">
                      {formatMoney(row.taxableAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-right font-mono text-emerald-600 dark:text-emerald-400 font-medium">
                      {formatMoney(row.vatAmount, "NPR")}
                    </TableCell>
                    <TableCell className="text-center">
                      <Badge variant="outline" className="text-[10px] px-1 py-0">
                        {row.status}
                      </Badge>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </div>

        {/* Table Footer Totals */}
        {data && data.entries.length > 0 && (
          <div className="border-t bg-muted/30 p-3 flex flex-wrap items-center justify-between gap-4 text-xs font-semibold">
            <span>कुल जम्मा ({data.totalRecords} वटा बिल):</span>
            <div className="flex items-center gap-6 font-mono text-sm">
              <span>कुल खरिद: {formatMoney(data.grandTotalAmount, "NPR")}</span>
              <span>कर छुट: {formatMoney(data.totalExemptAmount, "NPR")}</span>
              <span>करयोग्य: {formatMoney(data.totalTaxableAmount, "NPR")}</span>
              <span className="text-emerald-600 dark:text-emerald-400">
                १३% इनपुट भ्याट: {formatMoney(data.totalVatAmount, "NPR")}
              </span>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

