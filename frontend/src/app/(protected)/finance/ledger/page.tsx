"use client";

import * as React from "react";
import Link from "next/link";
import {
  Printer,
  Receipt,
} from "lucide-react";
import {
  useGetAccountsQuery,
  useGetGeneralLedgerQuery,
  ROOT_TYPE_LABELS,
} from "@/services/finance.service";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import { safeAdToBs, todayISO, formatBs } from "@/lib/nepali-date";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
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

export default function GeneralLedgerPage() {
  const [selectedAccountId, setSelectedAccountId] = React.useState<number | undefined>(undefined);
  const [fromDate, setFromDate] = React.useState<string>(() => {
    const d = new Date();
    d.setDate(1); // 1st of current month
    return d.toISOString().slice(0, 10);
  });
  const [toDate, setToDate] = React.useState<string>(() => todayISO());

  // Queries
  const { data: accounts } = useGetAccountsQuery({ activeOnly: true });

  // Auto-select first account when list loads
  React.useEffect(() => {
    const firstAccount = accounts?.[0];
    if (firstAccount && !selectedAccountId) {
      setSelectedAccountId(firstAccount.id);
    }
  }, [accounts, selectedAccountId]);

  const isDateRangeInvalid = React.useMemo(() => {
    return Boolean(fromDate && toDate && fromDate > toDate);
  }, [fromDate, toDate]);

  const { data: ledger, isLoading: ledgerLoading, isFetching: ledgerFetching } = useGetGeneralLedgerQuery(
    {
      accountId: selectedAccountId!,
      fromDate,
      toDate,
    },
    { skip: !selectedAccountId || isDateRangeInvalid }
  );

  const selectedAccount = React.useMemo(
    () => accounts?.find((a) => a.id === selectedAccountId),
    [accounts, selectedAccountId]
  );

  const fromDateBs = React.useMemo(() => {
    const bs = safeAdToBs(fromDate);
    return bs ? formatBs(bs) : "";
  }, [fromDate]);

  const toDateBs = React.useMemo(() => {
    const bs = safeAdToBs(toDate);
    return bs ? formatBs(bs) : "";
  }, [toDate]);

  const handlePrint = () => {
    window.print();
  };

  return (
    <div className="space-y-4 p-4 sm:p-6">
      {/* Page Header */}
      <div className="print:hidden">
        <ListPageHeader
          title="खाता खाता (General Ledger Statement)"
          description="Chronological audit ledger with running balance, dual calendar (AD/BS), and double-entry postings."
          actions={
            <div className="flex flex-wrap items-center gap-2">
              <Button
                variant="outline"
                size="sm"
                onClick={handlePrint}
                disabled={!ledger}
                className="h-9"
              >
                <Printer className="mr-1.5 h-4 w-4" />
                प्रिन्ट (Print)
              </Button>
              <Link href="/finance/vouchers/new">
                <Button size="sm" className="h-9 bg-primary hover:bg-primary/90">
                  <Receipt className="mr-1.5 h-4 w-4" />
                  नयाँ भौचर (New Voucher)
                </Button>
              </Link>
            </div>
          }
        />
      </div>

      {/* Filter Bar */}
      <Card className="print:hidden shadow-sm">
        <CardContent className="p-4 sm:p-6 space-y-4">
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="space-y-1.5">
              <Label className="text-xs sm:text-sm font-medium">खाता छान्नुहोस् (Select Account) *</Label>
              <Select
                value={selectedAccountId ? String(selectedAccountId) : ""}
                onValueChange={(val) => setSelectedAccountId(Number(val))}
              >
                <SelectTrigger className="h-9 text-xs sm:text-sm">
                  <SelectValue placeholder="खाता चयन गर्नुहोस्..." />
                </SelectTrigger>
                <SelectContent className="max-h-72">
                  {accounts?.map((acc) => (
                    <SelectItem key={acc.id} value={String(acc.id)}>
                      <span className="font-mono text-xs text-muted-foreground mr-1.5">
                        [{acc.code}]
                      </span>
                      {acc.name}
                      {acc.nameNepali ? ` (${acc.nameNepali})` : ""}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <Label className="text-xs sm:text-sm font-medium">मिति देखि (From Date) *</Label>
                {fromDateBs && (
                  <span className="text-xs text-primary font-mono font-medium">
                    {fromDateBs} BS
                  </span>
                )}
              </div>
              <NepaliDatePicker value={fromDate} onChange={(d) => setFromDate(d)} />
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <Label className="text-xs sm:text-sm font-medium">मिति सम्म (To Date) *</Label>
                {toDateBs && (
                  <span className="text-xs text-primary font-mono font-medium">
                    {toDateBs} BS
                  </span>
                )}
              </div>
              <NepaliDatePicker value={toDate} onChange={(d) => setToDate(d)} />
            </div>
            {isDateRangeInvalid && (
              <div className="col-span-full p-2.5 rounded-md bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 text-rose-800 dark:text-rose-200 text-xs flex items-center gap-1.5 font-medium">
                सुरु मिति अन्त्य मिति भन्दा अगाडि हुनुपर्छ (From date must be earlier than To date)
              </div>
            )}
          </div>
        </CardContent>
      </Card>

      {/* Ledger Report Card */}
      {selectedAccount && ledger && (
        <div className="space-y-4">
          {/* Summary KPI Cards */}
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 print:grid-cols-4">
            <Card className="shadow-sm border">
              <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                <CardDescription className="text-[11px] sm:text-xs">सुरुवाती मौज्दात (Opening)</CardDescription>
                <CardTitle className="text-base sm:text-xl font-mono font-bold truncate">
                  रु.{" "}
                  {ledger.openingBalance.toLocaleString("en-US", {
                    minimumFractionDigits: 2,
                    maximumFractionDigits: 2,
                  })}
                </CardTitle>
              </CardHeader>
            </Card>

            <Card className="shadow-sm border">
              <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                <CardDescription className="text-[11px] sm:text-xs text-emerald-700 dark:text-emerald-400">कुल डेबिट (Total Dr)</CardDescription>
                <CardTitle className="text-base sm:text-xl font-mono font-bold text-emerald-700 dark:text-emerald-400 truncate">
                  रु.{" "}
                  {ledger.totalDebit.toLocaleString("en-US", {
                    minimumFractionDigits: 2,
                    maximumFractionDigits: 2,
                  })}
                </CardTitle>
              </CardHeader>
            </Card>

            <Card className="shadow-sm border">
              <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                <CardDescription className="text-[11px] sm:text-xs text-rose-700 dark:text-rose-400">कुल क्रेडिट (Total Cr)</CardDescription>
                <CardTitle className="text-base sm:text-xl font-mono font-bold text-rose-700 dark:text-rose-400 truncate">
                  रु.{" "}
                  {ledger.totalCredit.toLocaleString("en-US", {
                    minimumFractionDigits: 2,
                    maximumFractionDigits: 2,
                  })}
                </CardTitle>
              </CardHeader>
            </Card>

            <Card className="shadow-sm border border-l-4 border-l-primary">
              <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                <CardDescription className="text-[11px] sm:text-xs font-semibold">अन्तिम मौज्दात (Closing)</CardDescription>
                <CardTitle className="text-base sm:text-xl font-mono font-bold text-primary truncate">
                  रु.{" "}
                  {ledger.closingBalance.toLocaleString("en-US", {
                    minimumFractionDigits: 2,
                    maximumFractionDigits: 2,
                  })}
                </CardTitle>
              </CardHeader>
            </Card>
          </div>

          {/* Statement Header */}
          <div className="p-4 bg-card border rounded-lg flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 shadow-sm">
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-mono text-xs font-bold bg-primary/10 text-primary px-2 py-0.5 rounded border border-primary/20">
                  {ledger.accountCode}
                </span>
                <h2 className="text-base sm:text-lg font-bold text-foreground">{ledger.accountName}</h2>
                {ledger.accountNameNepali && (
                  <span className="text-xs sm:text-sm text-muted-foreground">
                    ({ledger.accountNameNepali})
                  </span>
                )}
              </div>
              <p className="text-xs text-muted-foreground mt-1">
                Root Type: {ROOT_TYPE_LABELS[ledger.rootType as keyof typeof ROOT_TYPE_LABELS] || ledger.rootType}
              </p>
            </div>
            <div className="text-left sm:text-right text-xs text-muted-foreground">
              <div>
                अवधि: <span className="font-semibold text-foreground">{fromDateBs}</span> देखि{" "}
                <span className="font-semibold text-foreground">{toDateBs} BS</span>
              </div>
              <div className="font-mono text-[11px] mt-0.5">
                ({fromDate} to {toDate} AD)
              </div>
            </div>
          </div>

          {/* Mobile Statement Cards (visible on < md screens) */}
          <div className="block md:hidden space-y-2.5 print:hidden">
            {/* Opening Balance Card */}
            <div className="p-3 bg-muted/40 rounded-lg border text-xs flex justify-between items-center">
              <div>
                <span className="font-medium text-muted-foreground block">सुरुवाती मौज्दात (Opening)</span>
                <span className="text-[11px] text-muted-foreground">{fromDateBs} BS ({fromDate})</span>
              </div>
              <span className="font-mono font-bold text-sm">
                रु. {ledger.openingBalance.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
              </span>
            </div>

            {ledgerLoading || ledgerFetching ? (
              <div className="p-8 text-center text-xs text-muted-foreground animate-pulse">
                खाता विवरण लोड हुँदैछ (Loading ledger transactions)...
              </div>
            ) : ledger.entries.length === 0 ? (
              <div className="p-6 text-center text-xs text-muted-foreground border rounded-lg">
                यस अवधिमा कुनै कारोबार भएको छैन (No transactions found).
              </div>
            ) : (
              ledger.entries.map((line, idx) => (
                <Card key={idx} className="p-3 space-y-2 border shadow-sm">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <span className="font-mono text-xs font-bold text-foreground">
                        {line.voucherNumber}
                      </span>
                      <span className="text-[10px] text-muted-foreground ml-1.5 uppercase font-medium">
                        [{line.voucherType}]
                      </span>
                    </div>
                    <div className="text-right">
                      <span className="text-[10px] text-muted-foreground block font-mono">
                        {line.voucherDateNp ? `${line.voucherDateNp} BS` : line.voucherDate}
                      </span>
                    </div>
                  </div>

                  <p className="text-xs text-foreground/90">{line.narration}</p>

                  <div className="grid grid-cols-3 gap-1 pt-1.5 border-t text-xs">
                    <div>
                      <span className="text-[10px] text-muted-foreground block">डेबिट (Dr)</span>
                      <span className="font-mono font-medium text-emerald-700 dark:text-emerald-400">
                        {line.debitAmount > 0
                          ? `रु. ${line.debitAmount.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                          : "-"}
                      </span>
                    </div>
                    <div>
                      <span className="text-[10px] text-muted-foreground block">क्रेडिट (Cr)</span>
                      <span className="font-mono font-medium text-rose-700 dark:text-rose-400">
                        {line.creditAmount > 0
                          ? `रु. ${line.creditAmount.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                          : "-"}
                      </span>
                    </div>
                    <div className="text-right">
                      <span className="text-[10px] text-muted-foreground block">मौज्दात (Bal)</span>
                      <span className="font-mono font-bold text-foreground">
                        रु. {line.runningBalance.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
                      </span>
                    </div>
                  </div>
                </Card>
              ))
            )}

            {/* Closing Balance Card */}
            <div className="p-3 bg-primary/5 rounded-lg border border-primary/20 text-xs flex justify-between items-center font-bold">
              <div>
                <span className="text-primary block">अन्तिम मौज्दात (Closing Balance)</span>
                <span className="text-[11px] text-muted-foreground font-normal">{toDateBs} BS ({toDate})</span>
              </div>
              <span className="font-mono text-primary text-sm font-bold">
                रु. {ledger.closingBalance.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
              </span>
            </div>
          </div>

          {/* Desktop Ledger Table (hidden on < md screens, visible on md+ and print) */}
          <div className="hidden md:block overflow-x-auto rounded-md border bg-card shadow-sm">
            <Table className="min-w-[700px]">
              <TableHeader>
                <TableRow className="bg-muted/40 text-xs">
                  <TableHead className="w-[140px]">मिति (Date AD / BS)</TableHead>
                  <TableHead className="w-[150px]">भौचर नं (Voucher #)</TableHead>
                  <TableHead className="w-[100px]">सन्दर्भ (Ref #)</TableHead>
                  <TableHead>विवरण / कैफियत (Particulars / Narration)</TableHead>
                  <TableHead className="w-[130px] text-right">डेबिट रु. (Dr)</TableHead>
                  <TableHead className="w-[130px] text-right">क्रेडिट रु. (Cr)</TableHead>
                  <TableHead className="w-[140px] text-right">मौज्दात रु. (Balance)</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {/* Opening balance line */}
                <TableRow className="bg-muted/20 text-xs font-semibold">
                  <TableCell>{fromDateBs} BS</TableCell>
                  <TableCell colSpan={3} className="text-muted-foreground">
                    सुरुवाती मौज्दात (Opening Balance as of {fromDate})
                  </TableCell>
                  <TableCell className="text-right font-mono">-</TableCell>
                  <TableCell className="text-right font-mono">-</TableCell>
                  <TableCell className="text-right font-mono font-bold">
                    {ledger.openingBalance.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </TableCell>
                </TableRow>

                {ledgerLoading || ledgerFetching ? (
                  <TableRow>
                    <TableCell colSpan={7} className="h-32 text-center text-muted-foreground animate-pulse">
                      खाता विवरण लोड हुँदैछ (Loading ledger transactions)...
                    </TableCell>
                  </TableRow>
                ) : ledger.entries.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={7} className="h-24 text-center text-muted-foreground text-xs">
                      यस अवधिमा कुनै कारोबार भएको छैन (No transactions found in this period).
                    </TableCell>
                  </TableRow>
                ) : (
                  ledger.entries.map((line, idx) => (
                    <TableRow key={idx} className="text-xs hover:bg-muted/20 transition-colors">
                      <TableCell>
                        <div className="font-medium text-foreground">
                          {line.voucherDateNp ? `${line.voucherDateNp} BS` : "-"}
                        </div>
                        <div className="text-[11px] text-muted-foreground font-mono">
                          {line.voucherDate} AD
                        </div>
                      </TableCell>
                      <TableCell className="font-mono font-medium">
                        {line.voucherNumber}
                        <span className="block text-[10px] text-muted-foreground font-normal">
                          {line.voucherType}
                        </span>
                      </TableCell>
                      <TableCell className="font-mono text-muted-foreground">
                        {line.referenceNo || "-"}
                      </TableCell>
                      <TableCell>
                        <div className="text-foreground">{line.narration}</div>
                        {line.subledgerType && line.subledgerType !== "NONE" && (
                          <span className="text-[10px] text-muted-foreground font-mono">
                            Subledger: {line.subledgerType} #{line.subledgerId}
                          </span>
                        )}
                      </TableCell>
                      <TableCell className="text-right font-mono text-emerald-700 dark:text-emerald-400 font-medium">
                        {line.debitAmount > 0
                          ? line.debitAmount.toLocaleString("en-US", {
                              minimumFractionDigits: 2,
                              maximumFractionDigits: 2,
                            })
                          : "-"}
                      </TableCell>
                      <TableCell className="text-right font-mono text-rose-700 dark:text-rose-400 font-medium">
                        {line.creditAmount > 0
                          ? line.creditAmount.toLocaleString("en-US", {
                              minimumFractionDigits: 2,
                              maximumFractionDigits: 2,
                            })
                          : "-"}
                      </TableCell>
                      <TableCell className="text-right font-mono font-bold text-foreground">
                        {line.runningBalance.toLocaleString("en-US", {
                          minimumFractionDigits: 2,
                          maximumFractionDigits: 2,
                        })}
                      </TableCell>
                    </TableRow>
                  ))
                )}

                {/* Closing balance summary line */}
                <TableRow className="bg-muted/40 text-xs font-bold border-t-2">
                  <TableCell colSpan={4} className="text-right">
                    कुल कारोबार तथा अन्तिम मौज्दात (Total & Closing Balance):
                  </TableCell>
                  <TableCell className="text-right font-mono text-emerald-700 dark:text-emerald-400">
                    {ledger.totalDebit.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </TableCell>
                  <TableCell className="text-right font-mono text-rose-700 dark:text-rose-400">
                    {ledger.totalCredit.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </TableCell>
                  <TableCell className="text-right font-mono text-primary text-sm">
                    {ledger.closingBalance.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </TableCell>
                </TableRow>
              </TableBody>
            </Table>
          </div>
        </div>
      )}
    </div>
  );
}
