"use client";

import * as React from "react";
import {
  CheckCircle2,
  Clock,
  Download,
  Printer,
  RefreshCw,
  Undo2,
} from "lucide-react";
import { useGetAccountsQuery } from "@/services/finance.service";
import {
  bankReconciliationService,
  type BankReconciliationStatement,
  type BankReconciliationLine,
} from "@/services/bank-reconciliation.service";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import { todayISO } from "@/lib/nepali-date";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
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
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Badge } from "@/components/ui/badge";
import { Checkbox } from "@/components/ui/checkbox";

export default function BankReconciliationPage() {
  const [selectedAccountId, setSelectedAccountId] = React.useState<number | undefined>(undefined);
  const [asOfDate, setAsOfDate] = React.useState<string>(() => todayISO());
  const [statusFilter, setStatusFilter] = React.useState<"ALL" | "UNCLEARED" | "RECONCILED">("ALL");
  const [statement, setStatement] = React.useState<BankReconciliationStatement | null>(null);
  const [loading, setLoading] = React.useState(false);
  const [errorMsg, setErrorMsg] = React.useState<string | null>(null);

  // Selection for batch actions
  const [selectedLineIds, setSelectedLineIds] = React.useState<number[]>([]);

  // Modal for Reconciling single or multiple lines
  const [reconcileModalOpen, setReconcileModalOpen] = React.useState(false);
  const [targetLine, setTargetLine] = React.useState<BankReconciliationLine | null>(null);
  const [clearedDate, setClearedDate] = React.useState<string>(() => todayISO());
  const [bankReference, setBankReference] = React.useState<string>("");
  const [actionLoading, setActionLoading] = React.useState(false);

  // Get active accounts
  const { data: accounts, isLoading: accountsLoading } = useGetAccountsQuery({ activeOnly: true });

  // Bank & Cash accounts list
  const bankAccounts = React.useMemo(() => {
    if (!accounts) return [];
    return accounts.filter((a) => a.isBankAccount || a.rootType === "ASSET");
  }, [accounts]);

  // Default selection
  React.useEffect(() => {
    if (bankAccounts.length > 0 && !selectedAccountId) {
      const preferred = bankAccounts.find((a) => a.isBankAccount) || bankAccounts[0];
      if (preferred) {
        setSelectedAccountId(preferred.id);
      }
    }
  }, [bankAccounts, selectedAccountId]);

  // Load statement
  const loadStatement = React.useCallback(async () => {
    if (!selectedAccountId) return;
    setLoading(true);
    setErrorMsg(null);
    try {
      const reconciledParam =
        statusFilter === "ALL" ? undefined : statusFilter === "RECONCILED";
      const data = await bankReconciliationService.getStatement(
        selectedAccountId,
        asOfDate,
        reconciledParam
      );
      setStatement(data);
      setSelectedLineIds([]);
    } catch (err: unknown) {
      const message =
        err instanceof Error
          ? err.message
          : typeof err === "object" && err !== null && "response" in err
          ? (err as { response?: { data?: { message?: string } } }).response?.data?.message ||
            "Failed to load Bank Reconciliation statement"
          : "Failed to load Bank Reconciliation statement";
      setErrorMsg(message);
    } finally {
      setLoading(false);
    }
  }, [selectedAccountId, asOfDate, statusFilter]);

  React.useEffect(() => {
    loadStatement();
  }, [loadStatement]);

  const formatNpr = (val?: number | null) => {
    const num = Number(val ?? 0);
    return num.toLocaleString("en-IN", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    });
  };

  const openReconcileSingle = (line: BankReconciliationLine) => {
    setTargetLine(line);
    setClearedDate(todayISO());
    setBankReference(line.referenceNo || "");
    setReconcileModalOpen(true);
  };

  const openBatchReconcile = () => {
    if (selectedLineIds.length === 0) return;
    setTargetLine(null);
    setClearedDate(todayISO());
    setBankReference("");
    setReconcileModalOpen(true);
  };

  const handleConfirmReconcile = async () => {
    if (!selectedAccountId) return;
    setActionLoading(true);
    try {
      if (targetLine) {
        await bankReconciliationService.reconcileLine({
          lineId: targetLine.lineId,
          clearedDate,
          bankReference,
        });
      } else {
        await bankReconciliationService.batchReconcile({
          accountId: selectedAccountId,
          lines: selectedLineIds.map((id) => ({
            lineId: id,
            clearedDate,
            bankReference,
          })),
        });
      }
      setReconcileModalOpen(false);
      await loadStatement();
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : "Reconciliation failed");
    } finally {
      setActionLoading(false);
    }
  };

  const handleUnreconcile = async (lineId: number) => {
    if (!confirm("Are you sure you want to mark this transaction as uncleared?")) return;
    setActionLoading(true);
    try {
      await bankReconciliationService.unreconcileLine(lineId);
      await loadStatement();
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : "Failed to unreconcile");
    } finally {
      setActionLoading(false);
    }
  };

  const toggleSelectAll = (checked: boolean) => {
    if (!statement) return;
    if (checked) {
      const uncleared = statement.lines
        .filter((l) => !l.isReconciled)
        .map((l) => l.lineId);
      setSelectedLineIds(uncleared);
    } else {
      setSelectedLineIds([]);
    }
  };

  const toggleSelectLine = (id: number) => {
    setSelectedLineIds((prev) =>
      prev.includes(id) ? prev.filter((i) => i !== id) : [...prev, id]
    );
  };

  const handleExportCSV = () => {
    if (!statement || statement.lines.length === 0) return;
    const headers = [
      "Voucher #",
      "Voucher Date (AD)",
      "Voucher Date (BS)",
      "Narration",
      "Reference / Cheque #",
      "Debit (Deposit NPR)",
      "Credit (Cheque NPR)",
      "Status",
      "Cleared Date (AD)",
      "Bank Reference",
      "Reconciled By",
    ];
    const rows = statement.lines.map((l) => [
      `"${l.voucherNumber}"`,
      `"${l.voucherDate}"`,
      `"${l.voucherDateNp}"`,
      `"${(l.narration || "").replace(/"/g, '""')}"`,
      `"${l.referenceNo || ""}"`,
      l.debitAmount.toFixed(2),
      l.creditAmount.toFixed(2),
      l.isReconciled ? "CLEARED" : "UNCLEARED",
      `"${l.clearedAt || ""}"`,
      `"${l.bankReference || ""}"`,
      `"${l.reconciledBy || ""}"`,
    ]);

    const csvContent =
      "data:text/csv;charset=utf-8," +
      [headers.join(","), ...rows.map((r) => r.join(","))].join("\n");
    const encodedUri = encodeURI(csvContent);
    const link = document.createElement("a");
    link.setAttribute("href", encodedUri);
    link.setAttribute(
      "download",
      `bank_reconciliation_${statement.accountCode}_${asOfDate}.csv`
    );
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  return (
    <div className="space-y-4 p-4 sm:p-6">
      {/* Header */}
      <div className="print:hidden">
        <ListPageHeader
          title="बैंक हिसाब मिलान (Bank Reconciliation)"
          description="Reconcile general ledger bank accounts against bank statements under Nepal Accounting Standards (NAS/NFRS)."
          actions={
            <div className="flex flex-wrap items-center gap-2">
              {selectedLineIds.length > 0 && (
                <Button
                  onClick={openBatchReconcile}
                  className="bg-emerald-600 hover:bg-emerald-700 text-white h-9"
                  size="sm"
                >
                  <CheckCircle2 className="h-4 w-4 mr-1.5" />
                  Reconcile Selected ({selectedLineIds.length})
                </Button>
              )}
              <Button variant="outline" size="sm" onClick={loadStatement} disabled={loading} className="h-9">
                <RefreshCw className={`h-4 w-4 mr-1.5 ${loading ? "animate-spin" : ""}`} />
                Refresh
              </Button>
              <Button variant="outline" size="sm" onClick={handleExportCSV} disabled={!statement || statement.lines.length === 0} className="h-9">
                <Download className="h-4 w-4 mr-1.5" />
                Export CSV
              </Button>
              <Button variant="outline" size="sm" onClick={() => window.print()} disabled={!statement} className="h-9">
                <Printer className="h-4 w-4 mr-1.5" />
                Print
              </Button>
            </div>
          }
        />
      </div>

      {/* Filter Card */}
      <Card className="print:hidden shadow-sm">
        <CardContent className="p-4 sm:p-6">
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="space-y-1.5">
              <Label className="text-xs sm:text-sm font-medium">बैंक खाता (Bank Account)</Label>
              <Select
                value={selectedAccountId ? String(selectedAccountId) : ""}
                onValueChange={(val) => setSelectedAccountId(Number(val))}
                disabled={accountsLoading}
              >
                <SelectTrigger className="h-9 text-xs sm:text-sm">
                  <SelectValue placeholder="Select Bank Account..." />
                </SelectTrigger>
                <SelectContent>
                  {bankAccounts.map((acc) => (
                    <SelectItem key={acc.id} value={String(acc.id)}>
                      <div className="flex items-center justify-between gap-2 w-full">
                        <span>
                          <span className="font-mono text-xs mr-2 text-muted-foreground">
                            {acc.code}
                          </span>
                          {acc.name}
                        </span>
                        {acc.isBankAccount && (
                          <Badge variant="outline" className="text-[10px] py-0 px-1">
                            Bank
                          </Badge>
                        )}
                      </div>
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs sm:text-sm font-medium">मिति सम्म (As of Date)</Label>
              <NepaliDatePicker
                value={asOfDate}
                onChange={(ad) => setAsOfDate(ad)}
              />
            </div>

            <div className="space-y-1.5">
              <Label className="text-xs sm:text-sm font-medium">स्थिति फिल्टर (Status Filter)</Label>
              <Select
                value={statusFilter}
                onValueChange={(val: "ALL" | "UNCLEARED" | "RECONCILED") =>
                  setStatusFilter(val)
                }
              >
                <SelectTrigger className="h-9 text-xs sm:text-sm">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="ALL">All Entries (सबै विवरण)</SelectItem>
                  <SelectItem value="UNCLEARED">Uncleared / Transit Only (मिलान हुन बाँकी)</SelectItem>
                  <SelectItem value="RECONCILED">Cleared / Reconciled Only (मिलान भइसकेको)</SelectItem>
                </SelectContent>
              </Select>
            </div>
          </div>
        </CardContent>
      </Card>

      {/* Error Message */}
      {errorMsg && (
        <div className="p-4 rounded-lg bg-destructive/10 text-destructive text-sm border border-destructive/20">
          {errorMsg}
        </div>
      )}

      {/* Summary KPI Cards */}
      {statement && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
          <Card className="border-l-4 border-l-blue-500 shadow-sm">
            <CardHeader className="p-4 pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                GL Book Balance (खाता मौज्दात)
              </CardDescription>
              <CardTitle className="text-lg sm:text-xl font-bold font-mono">
                {statement.currency} {formatNpr(statement.glBookBalance)}
              </CardTitle>
            </CardHeader>
            <CardContent className="p-4 pt-0">
              <p className="text-xs text-muted-foreground">
                As of {statement.asOfDate} ({statement.asOfDateNp} BS)
              </p>
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-amber-500 shadow-sm">
            <CardHeader className="p-4 pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Less: Uncleared Deposits (जम्मा बाँकी)
              </CardDescription>
              <CardTitle className="text-lg sm:text-xl font-bold font-mono text-amber-600 dark:text-amber-400">
                - {statement.currency} {formatNpr(statement.totalUnclearedDeposits)}
              </CardTitle>
            </CardHeader>
            <CardContent className="p-4 pt-0">
              <p className="text-xs text-muted-foreground">
                {statement.unclearedDepositsCount} deposits in transit
              </p>
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-indigo-500 shadow-sm">
            <CardHeader className="p-4 pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Add: Unpresented Cheques (भुक्तानी बाँकी)
              </CardDescription>
              <CardTitle className="text-lg sm:text-xl font-bold font-mono text-indigo-600 dark:text-indigo-400">
                + {statement.currency} {formatNpr(statement.totalUnclearedCheques)}
              </CardTitle>
            </CardHeader>
            <CardContent className="p-4 pt-0">
              <p className="text-xs text-muted-foreground">
                {statement.unclearedChequesCount} outstanding cheques issued
              </p>
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-emerald-500 bg-emerald-50/20 dark:bg-emerald-950/20 shadow-sm">
            <CardHeader className="p-4 pb-2">
              <CardDescription className="text-xs font-semibold uppercase tracking-wider text-emerald-700 dark:text-emerald-300">
                Bank Statement Balance (बैंक मौज्दात)
              </CardDescription>
              <CardTitle className="text-lg sm:text-xl font-bold font-mono text-emerald-700 dark:text-emerald-300">
                {statement.currency} {formatNpr(statement.expectedBankBalance)}
              </CardTitle>
            </CardHeader>
            <CardContent className="p-4 pt-0">
              <p className="text-xs text-muted-foreground">
                Reconciled bank passbook expected balance
              </p>
            </CardContent>
          </Card>
        </div>
      )}

      {/* Transactions Table */}
      <Card className="shadow-sm border">
        <CardHeader className="flex flex-col sm:flex-row sm:items-center sm:justify-between p-4 pb-3 gap-2">
          <div>
            <CardTitle className="text-sm sm:text-base font-semibold">
              Bank Ledger Entries & Clearance
            </CardTitle>
            <CardDescription className="text-xs">
              Review and clear journal entries against your monthly bank statement
            </CardDescription>
          </div>
          {statement && (
            <div className="flex items-center gap-2 text-xs">
              <Badge variant="outline" className="bg-emerald-50 dark:bg-emerald-950/40 text-emerald-700 dark:text-emerald-300 border-emerald-200 dark:border-emerald-800">
                <CheckCircle2 className="h-3 w-3 mr-1" />
                {statement.reconciledCount} Cleared
              </Badge>
              <Badge variant="outline" className="bg-amber-50 dark:bg-amber-950/40 text-amber-700 dark:text-amber-300 border-amber-200 dark:border-amber-800">
                <Clock className="h-3 w-3 mr-1" />
                {statement.unclearedDepositsCount + statement.unclearedChequesCount} Pending
              </Badge>
            </div>
          )}
        </CardHeader>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <Table className="min-w-[700px]">
              <TableHeader>
                <TableRow className="bg-muted/50 text-xs">
                  <TableHead className="w-10">
                    <Checkbox
                      checked={Boolean(
                        statement &&
                        statement.lines.filter((l) => !l.isReconciled).length > 0 &&
                        selectedLineIds.length ===
                          statement.lines.filter((l) => !l.isReconciled).length
                      )}
                      onCheckedChange={(checked) => toggleSelectAll(!!checked)}
                      aria-label="Select all uncleared"
                    />
                  </TableHead>
                  <TableHead className="text-xs">Voucher</TableHead>
                  <TableHead className="text-xs">Date (AD / BS)</TableHead>
                  <TableHead className="text-xs">Narration & Cheque Ref</TableHead>
                  <TableHead className="text-xs text-right">Debit (Deposit)</TableHead>
                  <TableHead className="text-xs text-right">Credit (Payment)</TableHead>
                  <TableHead className="text-xs text-center">Status</TableHead>
                  <TableHead className="text-xs">Bank Cleared Details</TableHead>
                  <TableHead className="text-xs text-right">Action</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {loading ? (
                  <TableRow>
                    <TableCell colSpan={9} className="text-center py-12 text-muted-foreground animate-pulse text-xs">
                      <RefreshCw className="h-6 w-6 animate-spin mx-auto mb-2 text-primary" />
                      Loading Bank Reconciliation transactions...
                    </TableCell>
                  </TableRow>
                ) : !statement || statement.lines.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={9} className="text-center py-12 text-muted-foreground text-xs">
                      No voucher entries found for this bank account within the selected criteria.
                    </TableCell>
                  </TableRow>
                ) : (
                  statement.lines.map((line) => {
                    const isSelected = selectedLineIds.includes(line.lineId);
                    return (
                      <TableRow
                        key={line.lineId}
                        className={isSelected ? "bg-muted/30" : "hover:bg-muted/20 transition-colors"}
                      >
                        <TableCell>
                          {!line.isReconciled && (
                            <Checkbox
                              checked={isSelected}
                              onCheckedChange={() => toggleSelectLine(line.lineId)}
                              aria-label={`Select line ${line.lineId}`}
                            />
                          )}
                        </TableCell>
                        <TableCell className="font-mono text-xs font-semibold">
                          {line.voucherNumber}
                        </TableCell>
                        <TableCell className="text-xs whitespace-nowrap">
                          <div>{line.voucherDate}</div>
                          <div className="text-[11px] text-muted-foreground font-mono">
                            {line.voucherDateNp} BS
                          </div>
                        </TableCell>
                        <TableCell className="text-xs max-w-xs">
                          <div className="font-medium truncate">{line.narration}</div>
                          {line.referenceNo && (
                            <div className="text-[11px] text-muted-foreground font-mono">
                              Ref: {line.referenceNo}
                            </div>
                          )}
                        </TableCell>
                        <TableCell className="text-xs text-right font-mono text-emerald-600 dark:text-emerald-400 font-semibold">
                          {line.debitAmount > 0 ? formatNpr(line.debitAmount) : "-"}
                        </TableCell>
                        <TableCell className="text-xs text-right font-mono text-indigo-600 dark:text-indigo-400 font-semibold">
                          {line.creditAmount > 0 ? formatNpr(line.creditAmount) : "-"}
                        </TableCell>
                        <TableCell className="text-center">
                          {line.isReconciled ? (
                            <Badge className="bg-emerald-500/10 text-emerald-700 dark:text-emerald-400 border border-emerald-500/20 text-[11px]">
                              Cleared
                            </Badge>
                          ) : (
                            <Badge variant="outline" className="text-amber-600 dark:text-amber-400 border-amber-300 dark:border-amber-700 text-[11px]">
                              Uncleared
                            </Badge>
                          )}
                        </TableCell>
                        <TableCell className="text-xs">
                          {line.isReconciled ? (
                            <div>
                              <div className="font-medium text-emerald-700 dark:text-emerald-400">
                                Cleared: {line.clearedAt}
                              </div>
                              {line.bankReference && (
                                <div className="text-[11px] text-muted-foreground truncate">
                                  Ref: {line.bankReference}
                                </div>
                              )}
                            </div>
                          ) : (
                            <span className="text-muted-foreground italic text-[11px]">In transit</span>
                          )}
                        </TableCell>
                        <TableCell className="text-right">
                          {line.isReconciled ? (
                            <Button
                              variant="ghost"
                              size="sm"
                              className="h-7 text-xs text-muted-foreground hover:text-destructive"
                              onClick={() => handleUnreconcile(line.lineId)}
                              disabled={actionLoading}
                            >
                              <Undo2 className="h-3.5 w-3.5 mr-1" />
                              Unmark
                            </Button>
                          ) : (
                            <Button
                              variant="outline"
                              size="sm"
                              className="h-7 text-xs border-emerald-500/50 text-emerald-700 dark:text-emerald-400 hover:bg-emerald-50 dark:hover:bg-emerald-950/50"
                              onClick={() => openReconcileSingle(line)}
                              disabled={actionLoading}
                            >
                              <CheckCircle2 className="h-3.5 w-3.5 mr-1" />
                              Clear
                            </Button>
                          )}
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

      {/* Reconciliation Action Modal */}
      <Dialog open={reconcileModalOpen} onOpenChange={setReconcileModalOpen}>
        <DialogContent className="max-w-md sm:max-w-lg">
          <DialogHeader>
            <DialogTitle>
              {targetLine ? "Mark Entry as Cleared (बैंक मिलान)" : `Batch Reconcile (${selectedLineIds.length} Entries)`}
            </DialogTitle>
            <DialogDescription>
              Specify the date and reference that appeared on your bank statement.
            </DialogDescription>
          </DialogHeader>

          <div className="space-y-4 py-2">
            <div>
              <Label className="text-xs sm:text-sm font-medium">Bank Statement Cleared Date</Label>
              <NepaliDatePicker
                value={clearedDate}
                onChange={(ad) => setClearedDate(ad)}
                className="mt-1"
              />
            </div>

            <div>
              <Label className="text-xs sm:text-sm font-medium">Bank Reference / Description</Label>
              <Input
                placeholder="उदा. STMT-202411-9876 वा Cheque clearing #..."
                value={bankReference}
                onChange={(e) => setBankReference(e.target.value)}
                className="mt-1 font-mono text-xs sm:text-sm h-9"
              />
            </div>
          </div>

          <DialogFooter className="flex flex-col sm:flex-row gap-2">
            <Button
              variant="outline"
              onClick={() => setReconcileModalOpen(false)}
              disabled={actionLoading}
            >
              Cancel
            </Button>
            <Button
              onClick={handleConfirmReconcile}
              disabled={actionLoading}
              className="bg-emerald-600 hover:bg-emerald-700 text-white"
            >
              {actionLoading ? "Processing..." : "Confirm Clearance"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
