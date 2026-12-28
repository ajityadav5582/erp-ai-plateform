"use client";

import * as React from "react";
import {
  AlertTriangle,
  Building2,
  Calendar,
  ChevronDown,
  ChevronRight,
  FileSpreadsheet,
  Loader2,
  Printer,
  RefreshCw,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import {
  useGetAgedPayablesQuery,
  type SupplierAgingRow,
} from "@/services/aging-reports.service";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { Button } from "@/components/ui/button";
import { Card, CardContent } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatMoney } from "@/lib/format";

export default function AgedPayablesPage() {
  const selectedCompany = useSelectedCompany();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id;

  const [asOfDate, setAsOfDate] = React.useState<string>(() => new Date().toISOString().split("T")[0] ?? "");
  const [expandedSuppliers, setExpandedSuppliers] = React.useState<Set<string>>(new Set());

  const { data, isLoading, isFetching, isError, error, refetch } = useGetAgedPayablesQuery(
    { companyId, asOfDate: asOfDate || undefined },
    { skip: !companyId || !activeBranchId }
  );

  const toggleSupplier = (key: string) => {
    setExpandedSuppliers((prev) => {
      const next = new Set(prev);
      if (next.has(key)) {
        next.delete(key);
      } else {
        next.add(key);
      }
      return next;
    });
  };

  const handlePrint = () => {
    window.print();
  };

  const handleExportCsv = () => {
    if (!data?.suppliers?.length) {
      toast.error("No data to export");
      return;
    }

    const headers = [
      "Supplier Code",
      "Supplier Name",
      "PAN / Tax ID",
      "Current",
      "1-30 Days",
      "31-60 Days",
      "61-90 Days",
      "91-180 Days",
      "Over 180 Days",
      "Total Outstanding",
    ];

    const rows = data.suppliers.map((s: SupplierAgingRow) => {
      const days91To180 = s.days91To180 ?? s.daysOver90;
      const over180 = s.over180Amount ?? 0;
      return [
        `"${s.supplierCode || ""}"`,
        `"${s.supplierName || ""}"`,
        `"${s.supplierTaxId || ""}"`,
        s.currentAmount.toFixed(2),
        s.days1To30.toFixed(2),
        s.days31To60.toFixed(2),
        s.days61To90.toFixed(2),
        days91To180.toFixed(2),
        over180.toFixed(2),
        s.totalOutstanding.toFixed(2),
      ];
    });

    const csvContent =
      "data:text/csv;charset=utf-8," +
      [headers.join(","), ...rows.map((e) => e.join(","))].join("\n");

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute(
      "download",
      `aged-payables-${data.asOfDate || "report"}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Aged Payables exported to CSV");
  };

  return (
    <div className="space-y-6 print:m-0 print:p-0">
      {/* Header */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between print:hidden">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-bold tracking-tight">
              साहु भुक्तानी उमेर विश्लेषण (Aged Payables)
            </h1>
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-sm text-muted-foreground">
            Supplier aging report categorized into Current, 1-30, 31-60, 61-90, 91-180, and Over 180 days overdue buckets.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" size="sm" onClick={() => refetch()} disabled={isFetching || !activeBranchId}>
            <RefreshCw className={`mr-1.5 h-4 w-4 ${isFetching ? "animate-spin" : ""}`} />
            रिफ्रेश
          </Button>
          <Button variant="outline" size="sm" onClick={handleExportCsv} disabled={!activeBranchId || !data?.suppliers?.length}>
            <FileSpreadsheet className="mr-1.5 h-4 w-4" />
            CSV निर्यात
          </Button>
          <Button size="sm" onClick={handlePrint} className="bg-primary text-primary-foreground">
            <Printer className="mr-1.5 h-4 w-4" />
            प्रिन्ट (Print)
          </Button>
        </div>
      </div>

      {!activeBranchId && (
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing or exporting Aged Payables." />
      )}
      {isError && activeBranchId && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Aged Payables for the selected branch."
          onRetry={refetch}
        />
      )}

      {/* Filter Card */}
      <Card className="print:hidden">
        <CardContent className="pt-6">
          <div className="flex flex-wrap items-center gap-4">
            <div className="flex items-center gap-2">
              <Calendar className="h-4 w-4 text-muted-foreground" />
              <span className="text-xs font-semibold">गणना मिति (As of Date):</span>
              <Input
                type="date"
                value={asOfDate}
                onChange={(e) => setAsOfDate(e.target.value)}
                className="w-44 text-xs h-9"
              />
            </div>
            {data?.asOfDateNp && (
              <Badge variant="outline" className="text-xs bg-slate-50 font-mono">
                {data.asOfDateNp} BS
              </Badge>
            )}
          </div>
        </CardContent>
      </Card>

      {(data?.totalOver180Days ?? 0) > 0 && (
        <div
          role="alert"
          className="flex flex-col gap-2 rounded-xl border border-amber-300 bg-amber-50/90 p-3.5 text-amber-950 shadow-xs sm:flex-row sm:items-start sm:gap-3 dark:border-amber-800/60 dark:bg-amber-950/30 dark:text-amber-100"
        >
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-700 dark:text-amber-400" />
          <div className="space-y-1 text-xs leading-relaxed">
            <div className="flex flex-wrap items-center gap-2 font-semibold">
              <span>Finance Ordinance 2083: 180-Day Supplier Payment Warning</span>
              <Badge
                variant="outline"
                className="border-red-300 bg-red-50 text-[10px] font-semibold text-red-700 dark:border-red-800 dark:bg-red-950/50 dark:text-red-300"
              >
                VAT credit risk
              </Badge>
            </div>
            <p className="text-amber-900/90 dark:text-amber-200/90">
              {formatMoney(data?.totalOver180Days ?? 0)} across {data?.over180BillCount ?? 0} unpaid supplier bill
              {(data?.over180BillCount ?? 0) === 1 ? "" : "s"} has remained overdue for more than 180 days. Under Nepal&apos;s Finance Ordinance 2083, input VAT credits tied to supplier bills unpaid beyond 180 days may be disallowed unless settled promptly.
            </p>
          </div>
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-7 print:grid-cols-7">
        <Card className="border-l-4 border-l-slate-800 bg-slate-50/50">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-muted-foreground">कुल साहु बक्यौता (Total Payables)</p>
            <p className="text-base font-bold font-mono mt-1">
              {formatMoney(data?.grandTotalOutstanding ?? 0)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-emerald-600 bg-emerald-50/40">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-emerald-800">नपाकेको (Current)</p>
            <p className="text-base font-bold font-mono mt-1 text-emerald-700">
              {formatMoney(data?.totalCurrent ?? 0)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-amber-500 bg-amber-50/40">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-amber-800">१-३० दिन (1-30 Days)</p>
            <p className="text-base font-bold font-mono mt-1 text-amber-700">
              {formatMoney(data?.totalDays1To30 ?? 0)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-orange-500 bg-orange-50/40">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-orange-800">३१-६० दिन (31-60 Days)</p>
            <p className="text-base font-bold font-mono mt-1 text-orange-700">
              {formatMoney(data?.totalDays31To60 ?? 0)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-rose-500 bg-rose-50/40">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-rose-800">६१-९० दिन (61-90 Days)</p>
            <p className="text-base font-bold font-mono mt-1 text-rose-700">
              {formatMoney(data?.totalDays61To90 ?? 0)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-rose-700 bg-rose-50/60">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-rose-900">९१-१८० दिन (91-180 Days)</p>
            <p className="text-base font-bold font-mono mt-1 text-rose-800">
              {formatMoney(data?.totalDays91To180 ?? data?.totalDaysOver90 ?? 0)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-red-700 bg-red-50/50">
          <CardContent className="p-3.5">
            <div className="flex flex-wrap items-center justify-between gap-1">
              <p className="text-[11px] font-medium text-red-900">१८०+ दिन (Over 180 Days)</p>
              {(data?.totalOver180Days ?? 0) > 0 && (
                <Badge
                  variant="outline"
                  className="border-red-300 bg-red-100/80 px-1.5 py-0 text-[9px] font-semibold text-red-800"
                >
                  VAT credit risk
                </Badge>
              )}
            </div>
            <p className="text-base font-bold font-mono mt-1 text-red-800">
              {formatMoney(data?.totalOver180Days ?? 0)}
            </p>
          </CardContent>
        </Card>
      </div>

      {/* Main Table */}
      <Card>
        <CardContent className="p-0 overflow-x-auto">
          <Table>
            <TableHeader>
              <TableRow className="bg-muted/40 text-xs">
                <TableHead className="w-[30px]"></TableHead>
                <TableHead className="min-w-[180px]">आपूर्तिकर्ता / साहु (Supplier)</TableHead>
                <TableHead className="text-right w-[105px]">नपाकेको (Current)</TableHead>
                <TableHead className="text-right w-[100px]">१-३० दिन</TableHead>
                <TableHead className="text-right w-[100px]">३१-६० दिन</TableHead>
                <TableHead className="text-right w-[100px]">६१-९० दिन</TableHead>
                <TableHead className="text-right w-[105px]">९१-१८० दिन</TableHead>
                <TableHead className="text-right w-[125px] text-red-800">१८०+ दिन (Over 180d)</TableHead>
                <TableHead className="text-right w-[125px] font-bold">जम्मा (Total)</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableRow>
                  <TableCell colSpan={9} className="h-32 text-center text-muted-foreground">
                    <Loader2 className="inline mr-2 h-4 w-4 animate-spin text-primary" />
                    लोड हुँदैछ (Loading Aged Payables)...
                  </TableCell>
                </TableRow>
              ) : !data?.suppliers?.length ? (
                <TableRow>
                  <TableCell colSpan={9} className="h-32 text-center text-muted-foreground">
                    कुनै साहु बक्यौता फेला परेन (No outstanding payables found as of this date).
                  </TableCell>
                </TableRow>
              ) : (
                data.suppliers.map((s: SupplierAgingRow, idx: number) => {
                  const suppKey = s.supplierId?.toString() ?? s.supplierName ?? `row-${idx}`;
                  const isExpanded = expandedSuppliers.has(suppKey);
                  const days91To180 = s.days91To180 ?? s.daysOver90;
                  const over180Amount = s.over180Amount ?? 0;

                  return (
                    <React.Fragment key={suppKey}>
                      <TableRow
                        className="hover:bg-muted/30 cursor-pointer font-medium text-xs"
                        onClick={() => toggleSupplier(suppKey)}
                      >
                        <TableCell className="p-2 text-center">
                          {isExpanded ? (
                            <ChevronDown className="h-4 w-4 text-muted-foreground" />
                          ) : (
                            <ChevronRight className="h-4 w-4 text-muted-foreground" />
                          )}
                        </TableCell>
                        <TableCell>
                          <div className="font-semibold text-foreground flex flex-wrap items-center gap-1.5">
                            <Building2 className="h-3.5 w-3.5 text-muted-foreground" />
                            <span>{s.supplierName}</span>
                            {over180Amount > 0 && (
                              <Badge
                                variant="outline"
                                className="border-red-300 bg-red-50 px-1.5 py-0 text-[9px] font-semibold text-red-700"
                              >
                                VAT credit risk
                              </Badge>
                            )}
                          </div>
                          <div className="text-[11px] text-muted-foreground font-mono flex flex-wrap items-center gap-2 mt-0.5">
                            <span>Code: {s.supplierCode || "-"}</span>
                            {s.supplierTaxId && <span>PAN/Tax ID: {s.supplierTaxId}</span>}
                          </div>
                        </TableCell>
                        <TableCell className="text-right font-mono text-slate-700">
                          {s.currentAmount > 0 ? formatMoney(s.currentAmount) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-amber-700">
                          {s.days1To30 > 0 ? formatMoney(s.days1To30) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-orange-700">
                          {s.days31To60 > 0 ? formatMoney(s.days31To60) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-rose-700">
                          {s.days61To90 > 0 ? formatMoney(s.days61To90) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-rose-800">
                          {days91To180 > 0 ? formatMoney(days91To180) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-red-800 font-semibold">
                          {over180Amount > 0 ? (
                            <span className="inline-flex items-center gap-1 rounded bg-red-50 px-1.5 py-0.5 text-red-800">
                              <AlertTriangle className="h-3 w-3 shrink-0 text-red-600" />
                              {formatMoney(over180Amount)}
                            </span>
                          ) : (
                            "-"
                          )}
                        </TableCell>
                        <TableCell className="text-right font-mono font-bold text-foreground">
                          {formatMoney(s.totalOutstanding)}
                        </TableCell>
                      </TableRow>

                      {/* Expanded Bills Sub-table */}
                      {isExpanded && (
                        <TableRow className="bg-slate-50/80 hover:bg-slate-50/80">
                          <TableCell colSpan={9} className="p-3 pl-6 sm:pl-10">
                            <div className="border rounded-md bg-white overflow-hidden shadow-sm">
                              <Table>
                                <TableHeader>
                                  <TableRow className="bg-slate-100 text-[11px]">
                                    <TableHead className="w-[140px]">बिल नं (Bill #)</TableHead>
                                    <TableHead className="w-[120px]">बिल मिति (Bill Date)</TableHead>
                                    <TableHead className="w-[120px]">म्याद मिति (Due Date)</TableHead>
                                    <TableHead className="text-center w-[90px]">बाँकी दिन (Overdue)</TableHead>
                                    <TableHead className="text-right w-[110px]">कुल रकम (Total)</TableHead>
                                    <TableHead className="text-right w-[110px]">भुक्तान (Paid)</TableHead>
                                    <TableHead className="text-right w-[120px] font-bold">बक्यौता (Balance)</TableHead>
                                    <TableHead className="w-[100px] text-center">उमेर (Bucket)</TableHead>
                                  </TableRow>
                                </TableHeader>
                                <TableBody>
                                  {s.bills.map((bill) => (
                                    <TableRow key={bill.invoiceId} className="text-xs hover:bg-slate-50">
                                      <TableCell className="font-mono font-semibold">
                                        {bill.invoiceNumber}
                                      </TableCell>
                                      <TableCell className="font-mono text-xs">
                                        {bill.invoiceDate}
                                      </TableCell>
                                      <TableCell className="font-mono text-xs">
                                        {bill.dueDate || "-"}
                                      </TableCell>
                                      <TableCell className="text-center font-mono">
                                        <Badge
                                          variant="outline"
                                          className={`text-[10px] h-5 ${
                                            bill.daysOverdue === 0
                                              ? "border-emerald-300 text-emerald-700 bg-emerald-50"
                                              : bill.daysOverdue <= 30
                                              ? "border-amber-300 text-amber-700 bg-amber-50"
                                              : bill.daysOverdue <= 60
                                              ? "border-orange-300 text-orange-700 bg-orange-50"
                                              : "border-rose-400 text-rose-700 bg-rose-50"
                                          }`}
                                        >
                                          {bill.daysOverdue === 0 ? "Due" : `${bill.daysOverdue} days`}
                                        </Badge>
                                      </TableCell>
                                      <TableCell className="text-right font-mono">
                                        {formatMoney(bill.totalAmount)}
                                      </TableCell>
                                      <TableCell className="text-right font-mono text-emerald-700">
                                        {bill.paidAmount > 0 ? formatMoney(bill.paidAmount) : "-"}
                                      </TableCell>
                                      <TableCell className="text-right font-mono font-bold text-foreground">
                                        {formatMoney(bill.balanceAmount)}
                                      </TableCell>
                                      <TableCell className="text-center">
                                        <div className="inline-flex flex-wrap items-center justify-center gap-1">
                                          <Badge
                                            variant={bill.over180Days || bill.daysOverdue > 180 ? "destructive" : "secondary"}
                                            className="text-[10px] font-mono"
                                          >
                                            {bill.agingBucket}
                                          </Badge>
                                          {(bill.over180Days || bill.daysOverdue > 180) && (
                                            <Badge
                                              variant="outline"
                                              className="border-amber-300 bg-amber-50 px-1.5 py-0 text-[9px] font-semibold text-amber-800"
                                            >
                                              VAT credit risk
                                            </Badge>
                                          )}
                                        </div>
                                      </TableCell>
                                    </TableRow>
                                  ))}
                                </TableBody>
                              </Table>
                            </div>
                          </TableCell>
                        </TableRow>
                      )}
                    </React.Fragment>
                  );
                })
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>
    </div>
  );
}
