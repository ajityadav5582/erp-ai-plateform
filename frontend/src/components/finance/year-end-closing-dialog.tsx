"use client";

import * as React from "react";
import {
  AlertTriangle,
  CheckCircle2,
  Copy,
  FolderLock,
  Loader2,
  RefreshCw,
  TrendingDown,
  TrendingUp,
} from "lucide-react";
import { toast } from "sonner";
import {
  useGetYearEndPreviewQuery,
  useExecuteYearEndClosingMutation,
  type YearEndClosingResult,
} from "@/services/year-end-closing.service";
import {
  useGetCompanyFiscalYearsQuery,
  type CompanyFiscalYear,
} from "@/services/company.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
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

interface YearEndClosingDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  companyId: number;
  fiscalYear: CompanyFiscalYear | null;
  onSuccess?: (result: YearEndClosingResult) => void;
}

export function YearEndClosingDialog({
  open,
  onOpenChange,
  companyId,
  fiscalYear,
  onSuccess,
}: YearEndClosingDialogProps) {
  const fiscalYearId = fiscalYear?.id ?? 0;

  const {
    data: preview,
    isLoading: isPreviewLoading,
    isFetching: isPreviewFetching,
    refetch: refetchPreview,
  } = useGetYearEndPreviewQuery(fiscalYearId, {
    skip: !open || !fiscalYearId,
  });

  const { data: allFiscalYears = [] } = useGetCompanyFiscalYearsQuery(companyId, {
    skip: !open || !companyId,
  });

  const candidateNextYears = React.useMemo(() => {
    return allFiscalYears.filter(
      (fy) => fy.id !== fiscalYearId && !fy.locked
    );
  }, [allFiscalYears, fiscalYearId]);

  const [selectedNextFyId, setSelectedNextFyId] = React.useState<string>("");
  const [closingDate, setClosingDate] = React.useState<string>("");
  const [narration, setNarration] = React.useState<string>("");
  const [closingResult, setClosingResult] = React.useState<YearEndClosingResult | null>(null);

  const [executeClosing, { isLoading: isSubmitting }] = useExecuteYearEndClosingMutation();

  React.useEffect(() => {
    if (fiscalYear) {
      setClosingDate(fiscalYear.endDateAd ?? "");
      setNarration(
        `Year-End Nominal Closing & Retained Earnings Transfer for FY ${fiscalYear.code} (आर्थिक वर्ष ${fiscalYear.code} अन्त्य हिसाब मिलान)`
      );
      setClosingResult(null);

      // Default next fiscal year if available
      const nextYear = candidateNextYears.find((fy) => !fy.locked && !fy.active);
      if (nextYear) {
        setSelectedNextFyId(String(nextYear.id));
      } else {
        setSelectedNextFyId("");
      }
    }
  }, [fiscalYear, candidateNextYears]);

  const formatNpr = (val?: number) => {
    if (val === undefined || val === null) return "NPR 0.00";
    return `NPR ${Number(val).toLocaleString("en-US", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    })}`;
  };

  const handleCopyVoucher = () => {
    if (closingResult?.closingVoucherNumber) {
      navigator.clipboard.writeText(closingResult.closingVoucherNumber);
      toast.success("Voucher number copied to clipboard");
    }
  };

  const handleExecuteClosing = async () => {
    if (!fiscalYearId) return;

    try {
      const res = await executeClosing({
        fiscalYearId,
        nextFiscalYearId: selectedNextFyId ? Number(selectedNextFyId) : undefined,
        closingDate: closingDate || undefined,
        narration: narration.trim() || undefined,
      }).unwrap();

      setClosingResult(res);
      toast.success("Year-End closing completed successfully!", {
        description: res.message,
      });
      onSuccess?.(res);
    } catch (err) {
      toast.error("Failed to execute year-end closing", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-3xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <div className="flex items-center gap-2">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <FolderLock className="h-5 w-5" />
            </div>
            <div>
              <DialogTitle className="text-lg">
                Year-End Closing Wizard / आर्थिक वर्ष अन्त्य हिसाब मिलान
              </DialogTitle>
              <DialogDescription className="text-xs">
                Close nominal accounts into Retained Earnings (A/C 3020) and roll forward Balance Sheet opening balances.
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        {closingResult ? (
          /* Success Screen */
          <div className="py-6 space-y-4 text-center">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-full bg-emerald-100 text-emerald-600 dark:bg-emerald-950/50 dark:text-emerald-400">
              <CheckCircle2 className="h-8 w-8" />
            </div>
            <div className="space-y-1">
              <h3 className="text-base font-semibold">
                Fiscal Year {closingResult.closedFiscalYearCode} Successfully Closed!
              </h3>
              <p className="text-xs text-muted-foreground max-w-md mx-auto">
                {closingResult.message}
              </p>
            </div>

            <div className="rounded-lg border bg-muted/30 p-4 max-w-md mx-auto text-xs space-y-2 text-left">
              <div className="flex items-center justify-between">
                <span className="text-muted-foreground">Closing Voucher (गोश्वारा भौचर):</span>
                <div className="flex items-center gap-1 font-mono font-medium">
                  <span>{closingResult.closingVoucherNumber}</span>
                  <Button
                    variant="ghost"
                    size="icon"
                    className="h-6 w-6"
                    onClick={handleCopyVoucher}
                  >
                    <Copy className="h-3.5 w-3.5" />
                  </Button>
                </div>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-muted-foreground">Net Position:</span>
                <span
                  className={`font-semibold ${
                    closingResult.isProfit
                      ? "text-emerald-600 dark:text-emerald-400"
                      : "text-amber-600 dark:text-amber-400"
                  }`}
                >
                  {closingResult.isProfit ? "Net Profit" : "Net Loss"}:{" "}
                  {formatNpr(Math.abs(closingResult.netProfitOrLoss))}
                </span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-muted-foreground">Nominal Accounts Closed:</span>
                <span className="font-medium">{closingResult.nominalAccountsClosedCount} accounts</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-muted-foreground">Balance Sheet Accounts Rolled:</span>
                <span className="font-medium">{closingResult.balanceSheetAccountsRolledCount} accounts</span>
              </div>
              {closingResult.activatedFiscalYearCode && (
                <div className="flex items-center justify-between">
                  <span className="text-muted-foreground">Activated Fiscal Year:</span>
                  <Badge variant="outline" className="font-mono">
                    {closingResult.activatedFiscalYearCode}
                  </Badge>
                </div>
              )}
            </div>

            <div className="pt-2">
              <Button onClick={() => onOpenChange(false)}>Close Wizard</Button>
            </div>
          </div>
        ) : isPreviewLoading ? (
          <div className="py-12 flex flex-col items-center justify-center gap-2 text-muted-foreground text-xs">
            <Loader2 className="h-6 w-6 animate-spin text-primary" />
            <span>Calculating year-end financial position and nominal account balances...</span>
          </div>
        ) : !preview ? (
          <div className="py-8 text-center text-xs text-muted-foreground">
            No fiscal year data available.
          </div>
        ) : (
          /* Wizard Content */
          <div className="space-y-4 pt-1">
            {/* Warnings Alert Banner */}
            {preview.warnings.length > 0 && (
              <div className="rounded-lg border border-amber-500/30 bg-amber-500/10 p-3 text-xs space-y-1">
                <div className="flex items-center gap-1.5 font-medium text-amber-600 dark:text-amber-400">
                  <AlertTriangle className="h-4 w-4" />
                  <span>Important Notices Before Closing / सावधानी</span>
                </div>
                <ul className="list-disc pl-5 space-y-0.5 text-muted-foreground text-[11px]">
                  {preview.warnings.map((warn, idx) => (
                    <li key={idx}>{warn}</li>
                  ))}
                </ul>
              </div>
            )}

            {/* Financial Summary Cards */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              {/* Total Revenue */}
              <div className="rounded-lg border bg-card p-3 space-y-1">
                <div className="flex items-center justify-between text-[11px] text-muted-foreground">
                  <span>Total Revenue (आम्दानी)</span>
                  <TrendingUp className="h-3.5 w-3.5 text-emerald-600" />
                </div>
                <div className="text-base font-bold font-mono text-foreground">
                  {formatNpr(preview.totalRevenue)}
                </div>
              </div>

              {/* Total Expenses & COGS */}
              <div className="rounded-lg border bg-card p-3 space-y-1">
                <div className="flex items-center justify-between text-[11px] text-muted-foreground">
                  <span>Total Expenses & COGS (खर्च)</span>
                  <TrendingDown className="h-3.5 w-3.5 text-amber-600" />
                </div>
                <div className="text-base font-bold font-mono text-foreground">
                  {formatNpr(preview.totalExpense)}
                </div>
              </div>

              {/* Net Profit / Loss */}
              <div
                className={`rounded-lg border p-3 space-y-1 ${
                  preview.isProfit
                    ? "bg-emerald-500/5 border-emerald-500/20"
                    : "bg-red-500/5 border-red-500/20"
                }`}
              >
                <div className="flex items-center justify-between text-[11px] text-muted-foreground">
                  <span>{preview.isProfit ? "Net Profit (खुद नाफा)" : "Net Loss (खुद नोक्सान)"}</span>
                  <Badge
                    variant={preview.isProfit ? "default" : "destructive"}
                    className="text-[10px] h-4 px-1"
                  >
                    {preview.isProfit ? "PROFIT" : "LOSS"}
                  </Badge>
                </div>
                <div
                  className={`text-base font-bold font-mono ${
                    preview.isProfit
                      ? "text-emerald-600 dark:text-emerald-400"
                      : "text-red-600 dark:text-red-400"
                  }`}
                >
                  {formatNpr(Math.abs(preview.netProfitOrLoss))}
                </div>
                <p className="text-[10px] text-muted-foreground truncate">
                  Transfer to: {preview.retainedEarningsAccountCode} - {preview.retainedEarningsAccountName}
                </p>
              </div>
            </div>

            {/* Detailed Tabs: Nominals vs Balance Sheet */}
            <Tabs defaultValue="nominals" className="w-full">
              <TabsList className="grid w-full grid-cols-2 h-8">
                <TabsTrigger value="nominals" className="text-xs">
                  Nominal Accounts to Close ({preview.nominalAccountsToClose.length})
                </TabsTrigger>
                <TabsTrigger value="rollover" className="text-xs">
                  Balance Sheet Rollover ({preview.balanceSheetAccountsToRoll.length})
                </TabsTrigger>
              </TabsList>

              {/* Tab 1: Nominals */}
              <TabsContent value="nominals" className="space-y-2 pt-2">
                <p className="text-[11px] text-muted-foreground">
                  These Profit & Loss accounts will be zeroed out into Retained Earnings via the year-end closing journal entry.
                </p>
                <div className="rounded-md border max-h-48 overflow-y-auto">
                  <Table>
                    <TableHeader>
                      <TableRow className="text-[11px]">
                        <TableHead>Account</TableHead>
                        <TableHead>Type</TableHead>
                        <TableHead className="text-right">Balance</TableHead>
                        <TableHead className="text-right">Closing Action</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {preview.nominalAccountsToClose.length === 0 ? (
                        <TableRow>
                          <TableCell colSpan={4} className="text-center text-xs text-muted-foreground py-4">
                            All nominal accounts are already at zero balance.
                          </TableCell>
                        </TableRow>
                      ) : (
                        preview.nominalAccountsToClose.map((acc) => (
                          <TableRow key={acc.accountId} className="text-xs">
                            <TableCell className="font-medium">
                              {acc.accountCode} - {acc.accountName}
                            </TableCell>
                            <TableCell>
                              <Badge variant="outline" className="text-[10px]">
                                {acc.rootType}
                              </Badge>
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatNpr(acc.currentBalance)}
                            </TableCell>
                            <TableCell className="text-right">
                              <span
                                className={`font-mono text-[11px] font-semibold ${
                                  acc.closingAction === "DEBIT" ? "text-blue-600" : "text-amber-600"
                                }`}
                              >
                                {acc.closingAction} {formatNpr(acc.closingAmount)}
                              </span>
                            </TableCell>
                          </TableRow>
                        ))
                      )}
                    </TableBody>
                  </Table>
                </div>
              </TabsContent>

              {/* Tab 2: Balance Sheet */}
              <TabsContent value="rollover" className="space-y-2 pt-2">
                <p className="text-[11px] text-muted-foreground">
                  Real/permanent accounts carry their closing balances forward to become the opening balances for the next fiscal year.
                </p>
                <div className="rounded-md border max-h-48 overflow-y-auto">
                  <Table>
                    <TableHeader>
                      <TableRow className="text-[11px]">
                        <TableHead>Account</TableHead>
                        <TableHead>Type</TableHead>
                        <TableHead className="text-right">Closing Balance</TableHead>
                        <TableHead className="text-right">New Opening Balance</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {preview.balanceSheetAccountsToRoll.map((acc) => (
                        <TableRow key={acc.accountId} className="text-xs">
                          <TableCell className="font-medium">
                            {acc.accountCode} - {acc.accountName}
                          </TableCell>
                          <TableCell>
                            <Badge variant="outline" className="text-[10px]">
                              {acc.rootType}
                            </Badge>
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatNpr(acc.closingBalance)}
                          </TableCell>
                          <TableCell className="text-right font-mono font-semibold text-emerald-600 dark:text-emerald-400">
                            {formatNpr(acc.newOpeningBalance)}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </div>
              </TabsContent>
            </Tabs>

            {/* Next Fiscal Year Activation & Closing Options */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3 pt-2 border-t">
              <div className="space-y-1">
                <Label htmlFor="nextFy" className="text-xs font-medium">
                  Next Fiscal Year to Activate / नयाँ आर्थिक वर्ष
                </Label>
                <Select value={selectedNextFyId} onValueChange={setSelectedNextFyId}>
                  <SelectTrigger id="nextFy" className="text-xs h-8">
                    <SelectValue placeholder="Select target fiscal year (Optional)" />
                  </SelectTrigger>
                  <SelectContent>
                    {candidateNextYears.map((fy) => (
                      <SelectItem key={fy.id} value={String(fy.id)} className="text-xs">
                        {fy.name} ({fy.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                <p className="text-[10px] text-muted-foreground">
                  Will automatically activate this fiscal year and carry over opening balances.
                </p>
              </div>

              <div className="space-y-1">
                <Label htmlFor="closeDate" className="text-xs font-medium">
                  Closing Voucher Date (AD)
                </Label>
                <Input
                  id="closeDate"
                  type="date"
                  value={closingDate}
                  onChange={(e) => setClosingDate(e.target.value)}
                  className="text-xs h-8 font-mono"
                />
              </div>
            </div>

            <div className="space-y-1">
              <Label htmlFor="narration" className="text-xs font-medium">
                Closing Voucher Narration (कैफियत)
              </Label>
              <Textarea
                id="narration"
                value={narration}
                onChange={(e) => setNarration(e.target.value)}
                rows={2}
                className="text-xs resize-none"
              />
            </div>

            <DialogFooter className="pt-2 border-t flex items-center justify-between">
              <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => refetchPreview()}
                  disabled={isPreviewFetching}
                  className="h-7 px-2 text-[11px] gap-1"
                >
                  <RefreshCw className={`h-3 w-3 ${isPreviewFetching ? "animate-spin" : ""}`} />
                  Recalculate
                </Button>
              </div>
              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  onClick={() => onOpenChange(false)}
                  disabled={isSubmitting}
                >
                  Cancel
                </Button>
                <Button
                  onClick={handleExecuteClosing}
                  disabled={isSubmitting || !preview.canClose}
                  className="gap-2 bg-emerald-600 hover:bg-emerald-700 text-white"
                >
                  {isSubmitting ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" />
                      Closing Fiscal Year...
                    </>
                  ) : (
                    <>
                      <FolderLock className="h-4 w-4" />
                      Finalize & Close Year
                    </>
                  )}
                </Button>
              </div>
            </DialogFooter>
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}

