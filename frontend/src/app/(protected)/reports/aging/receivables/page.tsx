"use client";

import * as React from "react";
import {
  Calendar,
  ChevronDown,
  ChevronRight,
  FileSpreadsheet,
  Loader2,
  Printer,
  RefreshCw,
  Users,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import {
  useGetAgedReceivablesQuery,
  type CustomerAgingRow,
} from "@/services/aging-reports.service";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { CustomerLink } from "@/components/sales/customer-link";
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

export default function AgedReceivablesPage() {
  const selectedCompany = useSelectedCompany();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id;

  const [asOfDate, setAsOfDate] = React.useState<string>(() => new Date().toISOString().split("T")[0] ?? "");
  const [expandedCustomers, setExpandedCustomers] = React.useState<Set<string>>(new Set());

  const { data, isLoading, isFetching, isError, error, refetch } = useGetAgedReceivablesQuery(
    { companyId, asOfDate: asOfDate || undefined },
    { skip: !companyId || !activeBranchId }
  );

  const toggleCustomer = (key: string) => {
    setExpandedCustomers((prev) => {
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
    if (!data?.customers?.length) {
      toast.error("No data to export");
      return;
    }

    const headers = [
      "Customer Code",
      "Customer Name",
      "PAN",
      "Phone",
      "Current",
      "1-30 Days",
      "31-60 Days",
      "61-90 Days",
      "90+ Days",
      "Total Outstanding",
    ];

    const rows = data.customers.map((c: CustomerAgingRow) => [
      `"${c.customerCode || ""}"`,
      `"${c.customerName || ""}"`,
      `"${c.customerPan || ""}"`,
      `"${c.phone || ""}"`,
      c.currentAmount.toFixed(2),
      c.days1To30.toFixed(2),
      c.days31To60.toFixed(2),
      c.days61To90.toFixed(2),
      c.daysOver90.toFixed(2),
      c.totalOutstanding.toFixed(2),
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8," +
      [headers.join(","), ...rows.map((e) => e.join(","))].join("\n");

    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute(
      "download",
      `aged-receivables-${data.asOfDate || "report"}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    toast.success("Aged Receivables exported to CSV");
  };

  return (
    <div className="space-y-6 print:m-0 print:p-0">
      {/* Header */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between print:hidden">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-bold tracking-tight">
              उधारो असुली उमेर विश्लेषण (Aged Receivables)
            </h1>
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-sm text-muted-foreground">
            Customer aging report categorized into Current, 1-30, 31-60, 61-90, and 90+ days overdue buckets.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" size="sm" onClick={() => refetch()} disabled={isFetching || !activeBranchId}>
            <RefreshCw className={`mr-1.5 h-4 w-4 ${isFetching ? "animate-spin" : ""}`} />
            रिफ्रेश
          </Button>
          <Button variant="outline" size="sm" onClick={handleExportCsv} disabled={!activeBranchId || !data?.customers?.length}>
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
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing or exporting Aged Receivables." />
      )}
      {isError && activeBranchId && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load Aged Receivables for the selected branch."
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

      {/* KPI Cards */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6 print:grid-cols-6">
        <Card className="border-l-4 border-l-slate-800 bg-slate-50/50">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-muted-foreground">कुल बक्यौता (Total)</p>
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

        <Card className="border-l-4 border-l-red-700 bg-red-50/40">
          <CardContent className="p-3.5">
            <p className="text-[11px] font-medium text-red-900">९०+ दिन (Over 90 Days)</p>
            <p className="text-base font-bold font-mono mt-1 text-red-800">
              {formatMoney(data?.totalDaysOver90 ?? 0)}
            </p>
          </CardContent>
        </Card>
      </div>

      {/* Main Table */}
      <Card>
        <CardContent className="p-0">
          <Table>
            <TableHeader>
              <TableRow className="bg-muted/40 text-xs">
                <TableHead className="w-[30px]"></TableHead>
                <TableHead>ग्राहक (Customer)</TableHead>
                <TableHead className="text-right w-[110px]">नपाकेको (Current)</TableHead>
                <TableHead className="text-right w-[110px]">१-३० दिन</TableHead>
                <TableHead className="text-right w-[110px]">३१-६० दिन</TableHead>
                <TableHead className="text-right w-[110px]">६१-९० दिन</TableHead>
                <TableHead className="text-right w-[110px]">९०+ दिन</TableHead>
                <TableHead className="text-right w-[130px] font-bold">जम्मा (Total)</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableRow>
                  <TableCell colSpan={8} className="h-32 text-center text-muted-foreground">
                    <Loader2 className="inline mr-2 h-4 w-4 animate-spin text-primary" />
                    लोड हुँदैछ (Loading Aged Receivables)...
                  </TableCell>
                </TableRow>
              ) : !data?.customers?.length ? (
                <TableRow>
                  <TableCell colSpan={8} className="h-32 text-center text-muted-foreground">
                    कुनै ग्राहक बक्यौता फेला परेन (No outstanding receivables found as of this date).
                  </TableCell>
                </TableRow>
              ) : (
                data.customers.map((c: CustomerAgingRow, idx: number) => {
                  const custKey = c.customerId?.toString() ?? c.customerName ?? `row-${idx}`;
                  const isExpanded = expandedCustomers.has(custKey);

                  return (
                    <React.Fragment key={custKey}>
                      <TableRow
                        className="hover:bg-muted/30 cursor-pointer font-medium text-xs"
                        onClick={() => toggleCustomer(custKey)}
                      >
                        <TableCell className="p-2 text-center">
                          {isExpanded ? (
                            <ChevronDown className="h-4 w-4 text-muted-foreground" />
                          ) : (
                            <ChevronRight className="h-4 w-4 text-muted-foreground" />
                          )}
                        </TableCell>
                        <TableCell>
                          <div className="font-semibold text-foreground flex items-center gap-1.5">
                            <Users className="h-3.5 w-3.5 text-muted-foreground" />
                            <CustomerLink customerId={c.customerId} name={c.customerName} />
                          </div>
                          <div className="text-[11px] text-muted-foreground font-mono flex items-center gap-2 mt-0.5">
                            <span>Code: {c.customerCode || "-"}</span>
                            {c.customerPan && <span>PAN: {c.customerPan}</span>}
                            {c.phone && <span>Ph: {c.phone}</span>}
                          </div>
                        </TableCell>
                        <TableCell className="text-right font-mono text-slate-700">
                          {c.currentAmount > 0 ? formatMoney(c.currentAmount) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-amber-700">
                          {c.days1To30 > 0 ? formatMoney(c.days1To30) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-orange-700">
                          {c.days31To60 > 0 ? formatMoney(c.days31To60) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-rose-700">
                          {c.days61To90 > 0 ? formatMoney(c.days61To90) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-red-800 font-semibold">
                          {c.daysOver90 > 0 ? formatMoney(c.daysOver90) : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono font-bold text-foreground">
                          {formatMoney(c.totalOutstanding)}
                        </TableCell>
                      </TableRow>

                      {/* Expanded Invoices Sub-table */}
                      {isExpanded && (
                        <TableRow className="bg-slate-50/80 hover:bg-slate-50/80">
                          <TableCell colSpan={8} className="p-3 pl-10">
                            <div className="border rounded-md bg-white overflow-hidden shadow-sm">
                              <Table>
                                <TableHeader>
                                  <TableRow className="bg-slate-100 text-[11px]">
                                    <TableHead className="w-[140px]">बिल नं (Invoice #)</TableHead>
                                    <TableHead className="w-[120px]">बिल मिति (Date)</TableHead>
                                    <TableHead className="w-[120px]">म्याद मिति (Due Date)</TableHead>
                                    <TableHead className="text-center w-[90px]">बाँकी दिन (Overdue)</TableHead>
                                    <TableHead className="text-right w-[110px]">कुल रकम (Total)</TableHead>
                                    <TableHead className="text-right w-[110px]">भुक्तान (Paid)</TableHead>
                                    <TableHead className="text-right w-[120px] font-bold">बक्यौता (Balance)</TableHead>
                                    <TableHead className="w-[100px] text-center">उमेर (Bucket)</TableHead>
                                  </TableRow>
                                </TableHeader>
                                <TableBody>
                                  {c.invoices.map((inv) => (
                                    <TableRow key={inv.invoiceId} className="text-xs hover:bg-slate-50">
                                      <TableCell className="font-mono font-semibold">
                                        <span>{inv.invoiceNumber}</span>
                                        {!!inv.dueDate && inv.dueDate < (data?.asOfDate ?? asOfDate)
                                          && inv.balanceAmount > 0 && (
                                          <Badge variant="outline" className="ml-2 border-amber-400 bg-amber-50 text-amber-800 text-[10px]">Overdue</Badge>
                                        )}
                                      </TableCell>
                                      <TableCell>
                                        <div>{inv.invoiceDateNp || "-"} BS</div>
                                        <div className="text-[10px] text-muted-foreground font-mono">{inv.invoiceDate}</div>
                                      </TableCell>
                                      <TableCell className="font-mono text-xs">
                                        {inv.dueDate || "-"}
                                      </TableCell>
                                      <TableCell className="text-center font-mono">
                                        <Badge
                                          variant="outline"
                                          className={`text-[10px] h-5 ${
                                            inv.daysOverdue === 0
                                              ? "border-emerald-300 text-emerald-700 bg-emerald-50"
                                              : inv.daysOverdue <= 30
                                              ? "border-amber-300 text-amber-700 bg-amber-50"
                                              : inv.daysOverdue <= 60
                                              ? "border-orange-300 text-orange-700 bg-orange-50"
                                              : "border-rose-400 text-rose-700 bg-rose-50"
                                          }`}
                                        >
                                          {inv.daysOverdue === 0 ? "Due" : `${inv.daysOverdue} days`}
                                        </Badge>
                                      </TableCell>
                                      <TableCell className="text-right font-mono">
                                        {formatMoney(inv.totalAmount)}
                                      </TableCell>
                                      <TableCell className="text-right font-mono text-emerald-700">
                                        {inv.paidAmount > 0 ? formatMoney(inv.paidAmount) : "-"}
                                      </TableCell>
                                      <TableCell className="text-right font-mono font-bold text-foreground">
                                        {formatMoney(inv.balanceAmount)}
                                      </TableCell>
                                      <TableCell className="text-center">
                                        <Badge variant="secondary" className="text-[10px] font-mono">
                                          {inv.agingBucket}
                                        </Badge>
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
