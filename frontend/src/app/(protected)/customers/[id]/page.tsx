"use client";

import * as React from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import {
  ArrowLeft,
  Ban,
  CheckCircle2,
  Coins,
  CreditCard,
  FileSpreadsheet,
  Loader2,
  Mail,
  MapPin,
  Phone,
  Plus,
  Printer,
  Receipt,
  RefreshCw,
  ShoppingBag,
  Wallet,
  X,
} from "lucide-react";
import { toast } from "sonner";
import { formatMoney } from "@/lib/sales-format";
import { safeAdToBs, safeAdToBsISO, safeBsToAd, todayISO } from "@/lib/nepali-date";
import {
  CUSTOMER_TYPE_LABELS,
  useGetCustomerOverviewQuery,
  useGetCustomerStatementQuery,
  type CustomerStatementLine,
} from "@/services/customer.service";
import {
  useGetInvoicesQuery,
  type SalesInvoice,
} from "@/services/sales-invoice.service";
import {
  PAYMENT_METHOD_LABELS,
  useBounceChequeMutation,
  useClearChequeMutation,
  useGetReceiptsQuery,
  type CustomerReceipt,
} from "@/services/customer-receipt.service";
import {
  POS_PAYMENT_METHOD_LABELS,
  useGetPosTransactionsQuery,
  useGetPosReceiptQuery,
  type PosTransaction,
  type PosTransactionStatus,
} from "@/services/pos-transaction.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ConsolidatedBranchToggle,
  ReportErrorBanner,
  useReportBranchScope,
} from "@/components/common/branch-scope-status";
import {
  ActiveBadge,
  ReceiptStatusBadge,
  SalesInvoiceStatusBadge,
} from "@/components/sales/sales-status-badge";
import { PosTransactionStatusBadge } from "@/components/pos/pos-status-badge";
import { CreateReceiptDialog } from "@/components/sales/create-receipt-dialog";
import { ApplyAdvanceDialog } from "@/components/sales/apply-advance-dialog";
import { TaxInvoiceViewDialog } from "@/components/sales/tax-invoice-view-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Separator } from "@/components/ui/separator";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { TableEmptyRow, TableSkeletonRows } from "@/components/common/table-state";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";

function getFy208384Range(): { from: string; to: string } {
  const from = safeBsToAd("2083-04-01") ?? "2026-07-17";
  const end = safeBsToAd("2084-03-32") ?? safeBsToAd("2084-03-31") ?? "2027-07-16";
  return { from, to: end };
}

function getThisMonthBsRange(): { from: string; to: string } {
  const today = todayISO();
  const bsToday = safeAdToBs(today);
  if (!bsToday) return { from: today.slice(0, 8) + "01", to: today };
  const from =
    safeBsToAd(`${bsToday.year}-${String(bsToday.month).padStart(2, "0")}-01`) ?? today;
  return { from, to: today };
}

function getStatementTypeMeta(type: CustomerStatementLine["documentType"]): {
  label: string;
  className: string;
} {
  switch (type) {
    case "INVOICE":
      return {
        label: "Invoice",
        className: "border-blue-500/30 bg-blue-500/10 text-blue-700 dark:text-blue-300",
      };
    case "POS_CREDIT":
      return {
        label: "POS Credit",
        className: "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300",
      };
    case "POS_PAYMENT":
      return {
        label: "POS Settlement",
        className: "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300",
      };
    case "RECEIPT":
      return {
        label: "Receipt",
        className: "border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300",
      };
    case "CREDIT_NOTE":
      return {
        label: "Credit Note",
        className: "border-purple-500/30 bg-purple-500/10 text-purple-700 dark:text-purple-300",
      };
    default:
      return { label: type, className: "" };
  }
}

export default function Customer360Page() {
  const params = useParams<{ id: string }>();
  const customerId = Number(params?.id);
  const validCustomerId = Number.isFinite(customerId) && customerId > 0 ? customerId : 0;

  const {
    activeBranchId,
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const [fromDate, setFromDate] = React.useState("");
  const [toDate, setToDate] = React.useState("");
  const [activeTab, setActiveTab] = React.useState("statement");

  const [invoicesPage, setInvoicesPage] = React.useState(0);
  const [receiptsPage, setReceiptsPage] = React.useState(0);
  const [posPage, setPosPage] = React.useState(0);
  const [posStatusFilter, setPosStatusFilter] = React.useState<"ALL" | PosTransactionStatus>("ALL");

  // Dialog & action states
  const [receivePaymentOpen, setReceivePaymentOpen] = React.useState(false);
  const [paymentInvoice, setPaymentInvoice] = React.useState<SalesInvoice | null>(null);
  const [advanceInvoice, setAdvanceInvoice] = React.useState<SalesInvoice | null>(null);
  const [viewTaxInvoiceId, setViewTaxInvoiceId] = React.useState<number | null>(null);
  const [posReceiptId, setPosReceiptId] = React.useState<number | null>(null);
  const [posDetailsTarget, setPosDetailsTarget] = React.useState<PosTransaction | null>(null);
  const [bounceTarget, setBounceTarget] = React.useState<CustomerReceipt | null>(null);
  const [bounceReason, setBounceReason] = React.useState("");

  const [clearCheque, { isLoading: clearing }] = useClearChequeMutation();
  const [bounceCheque, { isLoading: bouncing }] = useBounceChequeMutation();

  const scopeBlocked = !activeBranchId && !effectiveIncludeAllBranches;
  const skipQueries = !validCustomerId || scopeBlocked;

  const {
    data: overview,
    isLoading: overviewLoading,
    isFetching: overviewFetching,
    error: overviewError,
    refetch: refetchOverview,
  } = useGetCustomerOverviewQuery(
    {
      id: validCustomerId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
    },
    { skip: skipQueries }
  );

  const {
    data: statement,
    isLoading: statementLoading,
    isFetching: statementFetching,
    error: statementError,
    refetch: refetchStatement,
  } = useGetCustomerStatementQuery(
    {
      id: validCustomerId,
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    { skip: skipQueries }
  );

  const {
    data: invoicesData,
    isLoading: invoicesLoading,
    isFetching: invoicesFetching,
    refetch: refetchInvoices,
  } = useGetInvoicesQuery(
    {
      customerId: validCustomerId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
      page: invoicesPage,
      size: 20,
    },
    { skip: skipQueries }
  );

  const {
    data: receiptsData,
    isLoading: receiptsLoading,
    isFetching: receiptsFetching,
    refetch: refetchReceipts,
  } = useGetReceiptsQuery(
    {
      customerId: validCustomerId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
      page: receiptsPage,
      size: 20,
    },
    { skip: skipQueries }
  );

  const {
    data: posData,
    isLoading: posLoading,
    isFetching: posFetching,
    refetch: refetchPos,
  } = useGetPosTransactionsQuery(
    {
      customerId: validCustomerId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
      status: posStatusFilter === "ALL" ? undefined : posStatusFilter,
      page: posPage,
      size: 20,
    },
    { skip: skipQueries }
  );

  const { data: posReceipt } = useGetPosReceiptQuery(posReceiptId!, {
    skip: posReceiptId === null,
  });

  const invoices = React.useMemo(
    () => invoicesData?.content ?? [],
    [invoicesData?.content]
  );
  const receipts = receiptsData?.content ?? [];
  const posTransactions = posData?.content ?? [];
  const unpaidInvoices = React.useMemo(
    () =>
      invoices.filter(
        (inv) =>
          (inv.status === "ISSUED" || inv.status === "PARTIALLY_PAID") &&
          Number(inv.balanceAmount) > 0
      ),
    [invoices]
  );

  const currency = overview?.currency ?? statement?.currency ?? "NPR";
  const pageError = overviewError ?? statementError;

  const refetchAll = React.useCallback(() => {
    refetchOverview();
    refetchStatement();
    refetchInvoices();
    refetchReceipts();
    refetchPos();
  }, [refetchOverview, refetchStatement, refetchInvoices, refetchReceipts, refetchPos]);

  const handleClearCheque = async (receiptId: number) => {
    try {
      await clearCheque(receiptId).unwrap();
      toast.success("PDC cheque cleared and posted.");
      refetchAll();
    } catch (e) {
      toast.error("Failed to clear cheque", { description: getApiErrorMessage(e) });
    }
  };

  const handleBounceSubmit = async () => {
    if (!bounceTarget || !bounceReason.trim()) return;
    try {
      await bounceCheque({ id: bounceTarget.id, bounceReason: bounceReason.trim() }).unwrap();
      toast.success("Cheque marked as bounced.");
      setBounceTarget(null);
      setBounceReason("");
      refetchAll();
    } catch (e) {
      toast.error("Failed to bounce cheque", { description: getApiErrorMessage(e) });
    }
  };

  const handleExportStatementCsv = () => {
    if (!statement) return;
    const headers = [
      "Date (AD)",
      "Date (BS)",
      "Document Type",
      "Document Number",
      "Reference",
      "Description",
      "Debit (NPR)",
      "Credit (NPR)",
      "Running Balance (NPR)",
    ];
    const rows = statement.lines.map((line: CustomerStatementLine) => [
      line.date,
      safeAdToBsISO(line.date) ?? "",
      line.documentType,
      `"${(line.documentNumber || "").replace(/"/g, '""')}"`,
      `"${(line.referenceNumber || "").replace(/"/g, '""')}"`,
      `"${(line.description || "").replace(/"/g, '""')}"`,
      line.debitAmount.toFixed(2),
      line.creditAmount.toFixed(2),
      line.runningBalance.toFixed(2),
    ]);
    const csv = [headers.join(","), ...rows.map((r) => r.join(","))].join("\n");
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `customer-statement-${statement.customerCode}-${todayISO()}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  if (!validCustomerId) {
    return (
      <div className="space-y-4">
        <Button variant="ghost" size="sm" asChild>
          <Link href="/customers">
            <ArrowLeft className="mr-2 h-4 w-4" />
            Back to Customers
          </Link>
        </Button>
        <Card className="p-6 text-sm text-muted-foreground">
          Invalid customer identifier.
        </Card>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {/* Top Breadcrumb & Scope Strip */}
      <div className="flex flex-wrap items-center justify-between gap-3 print:hidden">
        <div className="flex items-center gap-2">
          <Button variant="ghost" size="sm" asChild>
            <Link href="/customers">
              <ArrowLeft className="mr-1.5 h-4 w-4" />
              Customers
            </Link>
          </Button>
          <BranchScopeBadge
            activeBranchId={activeBranchId}
            activeBranchName={activeBranchName}
            isConsolidated={effectiveIncludeAllBranches}
          />
          {isCompanyWideAdmin && (
            <ConsolidatedBranchToggle
              checked={includeAllBranches}
              onCheckedChange={setIncludeAllBranches}
            />
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={refetchAll}
            disabled={scopeBlocked || overviewFetching}
          >
            <RefreshCw className={`mr-1.5 h-4 w-4 ${overviewFetching ? "animate-spin" : ""}`} />
            Refresh
          </Button>
          <Button
            size="sm"
            onClick={() => {
              setPaymentInvoice(null);
              setReceivePaymentOpen(true);
            }}
            disabled={scopeBlocked}
          >
            <Plus className="mr-1.5 h-4 w-4" />
            Receive Payment
          </Button>
          <Button
            size="sm"
            variant="outline"
            disabled={
              scopeBlocked ||
              !overview ||
              overview.unallocatedAdvance <= 0 ||
              unpaidInvoices.length === 0
            }
            onClick={() => setAdvanceInvoice(unpaidInvoices[0] ?? null)}
            title={
              overview && overview.unallocatedAdvance <= 0
                ? "No unallocated advance available"
                : unpaidInvoices.length === 0
                ? "No unpaid invoices in current branch scope"
                : "Apply unallocated advance to oldest unpaid invoice"
            }
          >
            <Coins className="mr-1.5 h-4 w-4 text-emerald-600" />
            Apply Advance
          </Button>
          <Button size="sm" variant="outline" onClick={() => window.print()}>
            <Printer className="mr-1.5 h-4 w-4" />
            Print Statement
          </Button>
        </div>
      </div>

      {scopeBlocked && (
        <BranchRequiredBanner description="Select an active branch in the top bar (or enable All Branches if you are a company admin) to inspect this customer's 360° profile." />
      )}

      {pageError != null && !scopeBlocked && (
        <ReportErrorBanner
          error={pageError}
          fallbackMessage="Unable to load Customer 360° Profile"
          onRetry={refetchAll}
        />
      )}

      {/* Customer Profile Header */}
      <Card>
        <CardContent className="p-5">
          {overviewLoading ? (
            <div className="flex items-center gap-2 text-sm text-muted-foreground">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading customer details…
            </div>
          ) : overview ? (
            <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
              <div className="space-y-2">
                <div className="flex flex-wrap items-center gap-2">
                  <h1 className="text-2xl font-bold tracking-tight">{overview.name}</h1>
                  <Badge variant="outline" className="font-mono">
                    {overview.code}
                  </Badge>
                  <Badge variant="secondary">{CUSTOMER_TYPE_LABELS[overview.type]}</Badge>
                  <ActiveBadge active={overview.isActive} />
                  {overview.vatRegistered && (
                    <Badge variant="outline" className="border-emerald-300 text-emerald-700">
                      VAT Registered
                    </Badge>
                  )}
                </div>

                <div className="flex flex-wrap items-center gap-x-5 gap-y-1 text-sm text-muted-foreground">
                  <span>
                    <strong className="text-foreground">PAN:</strong>{" "}
                    <span className="font-mono">{overview.panNumber ?? "—"}</span>
                  </span>
                  {overview.phone && (
                    <span className="inline-flex items-center gap-1">
                      <Phone className="h-3.5 w-3.5" />
                      {overview.phone}
                    </span>
                  )}
                  {overview.email && (
                    <span className="inline-flex items-center gap-1">
                      <Mail className="h-3.5 w-3.5" />
                      {overview.email}
                    </span>
                  )}
                  {overview.address && (
                    <span className="inline-flex items-center gap-1">
                      <MapPin className="h-3.5 w-3.5" />
                      {overview.address}
                    </span>
                  )}
                  {overview.paymentTermsDays != null && (
                    <span>Terms: Net {overview.paymentTermsDays} days</span>
                  )}
                </div>
              </div>

              <div className="text-left md:text-right text-xs text-muted-foreground shrink-0">
                <p className="font-medium text-foreground">
                  {effectiveIncludeAllBranches
                    ? "Scope: All Branches (Consolidated)"
                    : `Scope: ${activeBranchName ?? `Branch #${activeBranchId ?? "—"}`}`}
                </p>
                {fromDate || toDate ? (
                  <p className="mt-0.5 font-mono">
                    Period: {fromDate ? `${safeAdToBsISO(fromDate) ?? fromDate} BS (${fromDate})` : "Start"} →{" "}
                    {toDate ? `${safeAdToBsISO(toDate) ?? toDate} BS (${toDate})` : "Today"}
                  </p>
                ) : (
                  <p className="mt-0.5">Showing full lifetime activity</p>
                )}
              </div>
            </div>
          ) : null}
        </CardContent>
      </Card>

      {/* 5 KPI Cards */}
      {overview && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
          <Card>
            <CardHeader className="pb-1.5 pt-4 px-4">
              <CardTitle className="text-xs font-medium text-muted-foreground flex items-center justify-between">
                Total Invoiced (NPR)
                <FileSpreadsheet className="h-3.5 w-3.5 text-muted-foreground" />
              </CardTitle>
            </CardHeader>
            <CardContent className="px-4 pb-4">
              <div className="text-xl font-bold font-mono">
                {formatMoney(overview.totalInvoiced, currency)}
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-1.5 pt-4 px-4">
              <CardTitle className="text-xs font-medium text-muted-foreground flex items-center justify-between">
                Total Received (NPR)
                <Receipt className="h-3.5 w-3.5 text-emerald-600" />
              </CardTitle>
            </CardHeader>
            <CardContent className="px-4 pb-4">
              <div className="text-xl font-bold font-mono text-emerald-700 dark:text-emerald-400">
                {formatMoney(overview.totalReceived, currency)}
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-1.5 pt-4 px-4">
              <CardTitle className="text-xs font-medium text-muted-foreground flex items-center justify-between">
                Open Balance (NPR)
                <Wallet className="h-3.5 w-3.5 text-amber-600" />
              </CardTitle>
            </CardHeader>
            <CardContent className="px-4 pb-4">
              <div className="text-xl font-bold font-mono text-amber-700 dark:text-amber-400">
                {formatMoney(overview.openBalance, currency)}
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-1.5 pt-4 px-4">
              <CardTitle className="text-xs font-medium text-muted-foreground flex items-center justify-between">
                Unallocated Advance (NPR)
                <Coins className="h-3.5 w-3.5 text-sky-600" />
              </CardTitle>
            </CardHeader>
            <CardContent className="px-4 pb-4">
              <div className="text-xl font-bold font-mono text-sky-700 dark:text-sky-400">
                {formatMoney(overview.unallocatedAdvance, currency)}
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-1.5 pt-4 px-4">
              <CardTitle className="text-xs font-medium text-muted-foreground flex items-center justify-between">
                Pending Cheques / Credit Limit
                <CreditCard className="h-3.5 w-3.5 text-muted-foreground" />
              </CardTitle>
            </CardHeader>
            <CardContent className="px-4 pb-4 space-y-0.5">
              <div className="text-lg font-bold font-mono">
                {formatMoney(overview.pendingChequesAmount, currency)}
                <span className="ml-1.5 text-xs font-normal text-muted-foreground">
                  ({overview.pendingChequesCount} PDC)
                </span>
              </div>
              <p className="text-[11px] font-mono text-muted-foreground">
                {overview.creditLimit && overview.creditLimit > 0
                  ? `Limit: ${formatMoney(overview.creditLimit, currency)} · Avail: ${formatMoney(
                      overview.availableCredit ?? 0,
                      currency
                    )}`
                  : "Credit limit: Unlimited"}
              </p>
            </CardContent>
          </Card>
        </div>
      )}

      {/* 4 Detail Tabs */}
      <Tabs value={activeTab} onValueChange={setActiveTab} className="space-y-4">
        <TabsList className="print:hidden">
          <TabsTrigger value="statement">Statement (Ledger)</TabsTrigger>
          <TabsTrigger value="invoices">
            Invoices ({invoicesData?.totalElements ?? invoices.length})
          </TabsTrigger>
          <TabsTrigger value="receipts">
            Receipts &amp; Cheques ({receiptsData?.totalElements ?? receipts.length})
          </TabsTrigger>
          <TabsTrigger value="pos">
            POS Orders ({posData?.totalElements ?? posTransactions.length})
          </TabsTrigger>
        </TabsList>

        {/* Tab 1: Statement (Ledger) */}
        <TabsContent value="statement" className="space-y-4">
          <div className="flex flex-wrap items-end justify-between gap-3 rounded-lg border bg-card p-3 print:hidden">
            <div className="flex flex-wrap items-end gap-3">
              <div>
                <Label className="text-xs">From Date (AD)</Label>
                <Input
                  type="date"
                  value={fromDate}
                  onChange={(e) => setFromDate(e.target.value)}
                  className="h-8 w-40 text-xs"
                />
                {fromDate && (
                  <p className="text-[11px] text-muted-foreground mt-0.5 font-mono">
                    BS: {safeAdToBsISO(fromDate) ?? "—"}
                  </p>
                )}
              </div>
              <div>
                <Label className="text-xs">To Date (AD)</Label>
                <Input
                  type="date"
                  value={toDate}
                  onChange={(e) => setToDate(e.target.value)}
                  className="h-8 w-40 text-xs"
                />
                {toDate && (
                  <p className="text-[11px] text-muted-foreground mt-0.5 font-mono">
                    BS: {safeAdToBsISO(toDate) ?? "—"}
                  </p>
                )}
              </div>
              <div className="flex flex-wrap items-center gap-1.5 pb-0.5">
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  className="h-8 text-xs"
                  onClick={() => {
                    const fy = getFy208384Range();
                    setFromDate(fy.from);
                    setToDate(fy.to);
                  }}
                >
                  Full FY 2083/84
                </Button>
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  className="h-8 text-xs"
                  onClick={() => {
                    const m = getThisMonthBsRange();
                    setFromDate(m.from);
                    setToDate(m.to);
                  }}
                >
                  This Month (BS)
                </Button>
                {(fromDate || toDate) && (
                  <Button
                    type="button"
                    size="sm"
                    variant="ghost"
                    className="h-8 text-xs"
                    onClick={() => {
                      setFromDate("");
                      setToDate("");
                    }}
                  >
                    All Dates
                  </Button>
                )}
              </div>
            </div>

            <div className="flex items-center gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-8 text-xs"
                onClick={handleExportStatementCsv}
                disabled={!statement?.lines.length}
              >
                <FileSpreadsheet className="mr-1.5 h-3.5 w-3.5" />
                Export CSV
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-8 text-xs"
                onClick={() => window.print()}
              >
                <Printer className="mr-1.5 h-3.5 w-3.5" />
                Print
              </Button>
            </div>
          </div>

          {statement && (
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
              <div className="rounded-lg border p-3 bg-muted/20">
                <span className="text-muted-foreground">Opening Balance</span>
                <p className="mt-0.5 text-sm font-mono font-semibold">
                  {formatMoney(statement.openingBalance, currency)}
                </p>
              </div>
              <div className="rounded-lg border p-3 bg-muted/20">
                <span className="text-muted-foreground">Period Invoiced</span>
                <p className="mt-0.5 text-sm font-mono font-semibold">
                  {formatMoney(statement.totalInvoiced, currency)}
                </p>
              </div>
              <div className="rounded-lg border p-3 bg-muted/20">
                <span className="text-muted-foreground">Period Received / Returns</span>
                <p className="mt-0.5 text-sm font-mono font-semibold text-emerald-700 dark:text-emerald-400">
                  {formatMoney(statement.totalReceived + statement.totalReturns, currency)}
                </p>
              </div>
              <div className="rounded-lg border p-3 bg-muted/20">
                <span className="text-muted-foreground">Closing Balance</span>
                <p className="mt-0.5 text-sm font-mono font-bold">
                  {formatMoney(statement.closingBalance, currency)}
                </p>
              </div>
            </div>
          )}

          <div className="rounded-md border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Date (BS / AD)</TableHead>
                  <TableHead>Document #</TableHead>
                  <TableHead>Type</TableHead>
                  <TableHead>Description</TableHead>
                  <TableHead className="text-right">Debit</TableHead>
                  <TableHead className="text-right">Credit</TableHead>
                  <TableHead className="text-right">Running Balance</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {statementLoading || statementFetching ? (
                  <TableSkeletonRows columns={7} />
                ) : !statement?.lines.length ? (
                  <TableEmptyRow
                    columns={7}
                    title="No ledger entries"
                    description="No invoices, receipts, or credit notes recorded for this customer in the selected scope/period."
                  />
                ) : (
                  statement.lines.map((line, idx) => (
                    <TableRow key={`${line.documentType}-${line.documentId}-${idx}`}>
                      <TableCell className="text-xs font-mono whitespace-nowrap">
                        <div>{safeAdToBsISO(line.date) ?? "—"} BS</div>
                        <div className="text-[11px] text-muted-foreground">{line.date}</div>
                      </TableCell>
                      <TableCell className="font-mono text-xs font-medium">
                        {line.documentNumber}
                        {line.referenceNumber && (
                          <div className="text-[11px] text-muted-foreground">
                            Ref: {line.referenceNumber}
                          </div>
                        )}
                      </TableCell>
                      <TableCell>
                        {(() => {
                          const meta = getStatementTypeMeta(line.documentType);
                          return (
                            <Badge variant="outline" className={`text-[11px] ${meta.className}`}>
                              {meta.label}
                            </Badge>
                          );
                        })()}
                      </TableCell>
                      <TableCell className="text-xs max-w-xs">{line.description}</TableCell>
                      <TableCell className="text-right font-mono text-xs">
                        {line.debitAmount > 0 ? formatMoney(line.debitAmount, currency) : "—"}
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs text-emerald-700 dark:text-emerald-400">
                        {line.creditAmount > 0 ? formatMoney(line.creditAmount, currency) : "—"}
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs font-semibold">
                        {formatMoney(line.runningBalance, currency)}
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>
        </TabsContent>

        {/* Tab 2: Invoices */}
        <TabsContent value="invoices" className="space-y-3">
          <div className="rounded-md border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Invoice #</TableHead>
                  <TableHead>Date (BS / AD)</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Total</TableHead>
                  <TableHead className="text-right">Paid</TableHead>
                  <TableHead className="text-right">Balance Due</TableHead>
                  <TableHead className="text-right">Actions</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {invoicesLoading || invoicesFetching ? (
                  <TableSkeletonRows columns={7} />
                ) : invoices.length === 0 ? (
                  <TableEmptyRow
                    columns={7}
                    title="No invoices found"
                    description="No sales tax invoices match this customer in the selected branch scope."
                  />
                ) : (
                  invoices.map((inv) => (
                    <TableRow key={inv.id}>
                      <TableCell className="font-mono text-xs font-medium">
                        {inv.invoiceNumber}
                      </TableCell>
                      <TableCell className="text-xs font-mono whitespace-nowrap">
                        <div>{inv.invoiceDateNp} BS</div>
                        <div className="text-[11px] text-muted-foreground">{inv.invoiceDate}</div>
                      </TableCell>
                      <TableCell>
                        <SalesInvoiceStatusBadge status={inv.status} />
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs">
                        {formatMoney(inv.totalAmount, inv.currency)}
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs text-emerald-700 dark:text-emerald-400">
                        {formatMoney(inv.paidAmount, inv.currency)}
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs font-semibold">
                        {formatMoney(inv.balanceAmount, inv.currency)}
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1.5">
                          {inv.status !== "CANCELLED" && (
                            <Button
                              size="sm"
                              variant="ghost"
                              onClick={() => setViewTaxInvoiceId(inv.id)}
                              title={inv.status === "DRAFT" ? "Preview Draft" : "Print Tax Invoice"}
                            >
                              <Printer className="h-3.5 w-3.5" />
                            </Button>
                          )}
                          {(inv.status === "ISSUED" || inv.status === "PARTIALLY_PAID") &&
                            inv.balanceAmount > 0 && (
                              <>
                                <Button
                                  size="sm"
                                  variant="outline"
                                  onClick={() => {
                                    setPaymentInvoice(inv);
                                    setReceivePaymentOpen(true);
                                  }}
                                >
                                  <Receipt className="mr-1 h-3.5 w-3.5" />
                                  Receive Payment
                                </Button>
                                {overview && overview.unallocatedAdvance > 0 && (
                                  <Button
                                    size="sm"
                                    variant="outline"
                                    onClick={() => setAdvanceInvoice(inv)}
                                  >
                                    <Coins className="mr-1 h-3.5 w-3.5 text-emerald-600" />
                                    Apply Advance
                                  </Button>
                                )}
                              </>
                            )}
                        </div>
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>

          {invoicesData && invoicesData.totalPages > 1 && (
            <div className="flex items-center justify-between">
              <Button
                variant="outline"
                size="sm"
                disabled={invoicesPage === 0}
                onClick={() => setInvoicesPage((p) => p - 1)}
              >
                Previous
              </Button>
              <span className="text-xs text-muted-foreground">
                Page {invoicesData.number + 1} of {invoicesData.totalPages}
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={invoicesData.last}
                onClick={() => setInvoicesPage((p) => p + 1)}
              >
                Next
              </Button>
            </div>
          )}
        </TabsContent>

        {/* Tab 3: Receipts & Cheques */}
        <TabsContent value="receipts" className="space-y-3">
          <div className="rounded-md border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Receipt #</TableHead>
                  <TableHead>Date (BS / AD)</TableHead>
                  <TableHead>Method &amp; Ref</TableHead>
                  <TableHead>Allocations</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Amount</TableHead>
                  <TableHead className="text-right">Actions</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {receiptsLoading || receiptsFetching ? (
                  <TableSkeletonRows columns={7} />
                ) : receipts.length === 0 ? (
                  <TableEmptyRow
                    columns={7}
                    title="No receipts found"
                    description="No customer receipts or cheques match this customer in the selected branch scope."
                  />
                ) : (
                  receipts.map((rec) => (
                    <TableRow key={rec.id}>
                      <TableCell className="font-mono text-xs font-medium">
                        {rec.receiptNumber}
                      </TableCell>
                      <TableCell className="text-xs font-mono whitespace-nowrap">
                        <div>{safeAdToBsISO(rec.receiptDate) ?? "—"} BS</div>
                        <div className="text-[11px] text-muted-foreground">{rec.receiptDate}</div>
                      </TableCell>
                      <TableCell className="text-xs">
                        <div className="font-medium">
                          {PAYMENT_METHOD_LABELS[rec.paymentMethod] ?? rec.paymentMethod}
                        </div>
                        {rec.reference && (
                          <div className="text-[11px] font-mono text-muted-foreground">
                            Ref: {rec.reference}
                          </div>
                        )}
                        {rec.chequeDate && (
                          <div className="text-[11px] font-mono text-amber-700 dark:text-amber-400">
                            Cheque Date: {safeAdToBsISO(rec.chequeDate) ?? rec.chequeDate} ({rec.chequeDate})
                          </div>
                        )}
                      </TableCell>
                      <TableCell className="text-xs">
                        {rec.allocations && rec.allocations.length > 0 ? (
                          <div className="flex flex-wrap gap-1">
                            {rec.allocations.map((a, idx) => (
                              <Badge
                                key={`${rec.id}-alloc-${idx}`}
                                variant="outline"
                                className="font-mono text-[11px]"
                              >
                                {a.invoiceNumber ?? `INV#${a.invoiceId}`}:{" "}
                                {formatMoney(a.allocatedAmount, currency)}
                              </Badge>
                            ))}
                          </div>
                        ) : rec.invoiceNumber ? (
                          <Badge variant="outline" className="font-mono text-[11px]">
                            {rec.invoiceNumber}
                          </Badge>
                        ) : (
                          <span className="text-muted-foreground">Unallocated / Advance</span>
                        )}
                      </TableCell>
                      <TableCell>
                        <ReceiptStatusBadge status={rec.status} />
                        {rec.status === "BOUNCED" && rec.bounceReason && (
                          <div className="mt-1 max-w-44 text-[11px] text-red-700">
                            {rec.bounceReason}
                          </div>
                        )}
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs">
                        <div className="font-semibold">{formatMoney(rec.amount, currency)}</div>
                        {rec.unallocatedAmount != null && rec.unallocatedAmount > 0 && (
                          <div className="text-[11px] text-sky-700 dark:text-sky-400">
                            Avail: {formatMoney(rec.unallocatedAmount, currency)}
                          </div>
                        )}
                      </TableCell>
                      <TableCell className="text-right">
                        {rec.status === "PENDING_CLEARANCE" && (
                          <div className="flex justify-end gap-1.5">
                            <Button
                              size="sm"
                              variant="outline"
                              disabled={clearing}
                              onClick={() => handleClearCheque(rec.id)}
                            >
                              <CheckCircle2 className="mr-1 h-3.5 w-3.5 text-emerald-600" />
                              Clear
                            </Button>
                            <Button
                              size="sm"
                              variant="outline"
                              className="text-red-700 border-red-200 hover:bg-red-50"
                              disabled={bouncing}
                              onClick={() => {
                                setBounceTarget(rec);
                                setBounceReason("");
                              }}
                            >
                              <Ban className="mr-1 h-3.5 w-3.5" />
                              Bounce
                            </Button>
                          </div>
                        )}
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>

          {receiptsData && receiptsData.totalPages > 1 && (
            <div className="flex items-center justify-between">
              <Button
                variant="outline"
                size="sm"
                disabled={receiptsPage === 0}
                onClick={() => setReceiptsPage((p) => p - 1)}
              >
                Previous
              </Button>
              <span className="text-xs text-muted-foreground">
                Page {receiptsData.number + 1} of {receiptsData.totalPages}
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={receiptsData.last}
                onClick={() => setReceiptsPage((p) => p + 1)}
              >
                Next
              </Button>
            </div>
          )}
        </TabsContent>

        {/* Tab 4: POS Orders */}
        <TabsContent value="pos" className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-1.5">
              {(
                [
                  { value: "ALL", label: "All Statuses" },
                  { value: "COMPLETED", label: "Completed" },
                  { value: "OPEN", label: "Open / Parked" },
                  { value: "VOIDED", label: "Voided" },
                ] as const
              ).map((option) => (
                <Button
                  key={option.value}
                  size="sm"
                  variant={posStatusFilter === option.value ? "default" : "outline"}
                  className="h-7 px-2.5 text-xs"
                  onClick={() => {
                    setPosStatusFilter(option.value);
                    setPosPage(0);
                  }}
                >
                  {option.label}
                </Button>
              ))}
            </div>
            <p className="text-xs text-muted-foreground">
              Voided and open orders are excluded from customer AR &amp; open balance totals.
            </p>
          </div>

          <div className="rounded-md border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Transaction #</TableHead>
                  <TableHead>Date (BS)</TableHead>
                  <TableHead>Cashier</TableHead>
                  <TableHead>Payment Method</TableHead>
                  <TableHead className="text-right">Total</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Actions</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {posLoading || posFetching ? (
                  <TableSkeletonRows columns={7} />
                ) : posTransactions.length === 0 ? (
                  <TableEmptyRow
                    columns={7}
                    title="No POS orders found"
                    description="No POS bills linked to this customer in the selected branch and status filter."
                  />
                ) : (
                  posTransactions.map((tx) => {
                    const isVoided = tx.status === "VOIDED";
                    const isOpen = tx.status === "OPEN";
                    return (
                      <TableRow
                        key={tx.id}
                        className={
                          isVoided
                            ? "bg-muted/35 text-muted-foreground opacity-75"
                            : isOpen
                            ? "bg-amber-50/40 dark:bg-amber-950/15"
                            : undefined
                        }
                      >
                        <TableCell className="font-mono text-xs font-medium">
                          {tx.transactionNumber ?? "Parked"}
                        </TableCell>
                        <TableCell className="font-mono text-xs">
                          {tx.transactionDateNp}
                        </TableCell>
                        <TableCell className="text-xs">{tx.cashierName}</TableCell>
                        <TableCell className="text-xs">
                          {tx.paymentMethod
                            ? POS_PAYMENT_METHOD_LABELS[tx.paymentMethod]
                            : "—"}
                        </TableCell>
                        <TableCell className="text-right font-mono text-xs font-semibold">
                          <span className={isVoided ? "line-through text-muted-foreground" : undefined}>
                            {formatMoney(tx.totalAmount, tx.currency)}
                          </span>
                          {isVoided && (
                            <span className="block text-[10px] font-normal text-muted-foreground">
                              Excluded from AR
                            </span>
                          )}
                          {isOpen && (
                            <span className="block text-[10px] font-normal text-amber-700 dark:text-amber-400">
                              Not settled
                            </span>
                          )}
                        </TableCell>
                        <TableCell>
                          <PosTransactionStatusBadge status={tx.status} />
                        </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end gap-1.5">
                          <Button
                            size="sm"
                            variant="ghost"
                            onClick={() => setPosReceiptId(tx.id)}
                          >
                            <Receipt className="mr-1 h-3.5 w-3.5" />
                            Receipt
                          </Button>
                          <Button
                            size="sm"
                            variant="ghost"
                            onClick={() => setPosDetailsTarget(tx)}
                          >
                            <ShoppingBag className="mr-1 h-3.5 w-3.5" />
                            Details
                          </Button>
                        </div>
                      </TableCell>
                    </TableRow>
                    );
                  })
                )}
              </TableBody>
            </Table>
          </div>

          {posData && posData.totalPages > 1 && (
            <div className="flex items-center justify-between">
              <Button
                variant="outline"
                size="sm"
                disabled={posPage === 0}
                onClick={() => setPosPage((p) => p - 1)}
              >
                Previous
              </Button>
              <span className="text-xs text-muted-foreground">
                Page {posData.number + 1} of {posData.totalPages}
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={posData.last}
                onClick={() => setPosPage((p) => p + 1)}
              >
                Next
              </Button>
            </div>
          )}
        </TabsContent>
      </Tabs>

      {/* Dialogs */}
      <CreateReceiptDialog
        invoice={paymentInvoice}
        defaultCustomerId={validCustomerId}
        open={receivePaymentOpen}
        onOpenChange={(open) => {
          setReceivePaymentOpen(open);
          if (!open) setPaymentInvoice(null);
        }}
        onSuccess={refetchAll}
      />

      <ApplyAdvanceDialog
        open={advanceInvoice !== null}
        onOpenChange={(open) => {
          if (!open) setAdvanceInvoice(null);
        }}
        invoice={advanceInvoice}
        onApplied={refetchAll}
      />

      <TaxInvoiceViewDialog
        invoiceId={viewTaxInvoiceId}
        open={viewTaxInvoiceId !== null}
        onOpenChange={(open) => {
          if (!open) setViewTaxInvoiceId(null);
        }}
      />

      {/* Bounce Cheque Reason Dialog */}
      <Dialog
        open={bounceTarget !== null}
        onOpenChange={(open) => {
          if (!open) {
            setBounceTarget(null);
            setBounceReason("");
          }
        }}
      >
        <DialogContent
          showCloseButton={false}
          className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl"
        >
          <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3 min-w-0 flex-1">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-destructive/10 text-destructive mt-0.5">
                  <Ban className="size-4" />
                </div>
                <div className="min-w-0 flex-1 space-y-0.5 text-left">
                  <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                    Bounce PDC Cheque
                  </DialogTitle>
                  <DialogDescription className="text-xs sm:text-sm text-muted-foreground text-left">
                    Mark receipt {bounceTarget?.receiptNumber} as bounced and reverse allocations.
                  </DialogDescription>
                </div>
              </div>
              <DialogClose asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-8 shrink-0 -mr-1 -mt-1 text-muted-foreground hover:text-foreground"
                  aria-label="Close"
                >
                  <X className="size-4" />
                </Button>
              </DialogClose>
            </div>
          </DialogHeader>

          <div className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-4 sm:px-6 space-y-4">
            <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
              <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                Bounce Details
              </h4>
              <div className="space-y-1.5">
                <Label htmlFor="bounce-reason">Bounce Reason</Label>
                <Input
                  id="bounce-reason"
                  placeholder="e.g., Insufficient funds / Signature mismatch"
                  value={bounceReason}
                  onChange={(e) => setBounceReason(e.target.value)}
                  className="w-full min-w-0"
                />
              </div>
            </div>
          </div>

          <div className="shrink-0 border-t bg-background px-4 py-3 sm:px-6">
            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setBounceTarget(null)}
                className="w-full sm:w-auto"
              >
                Cancel
              </Button>
              <Button
                type="button"
                variant="destructive"
                disabled={!bounceReason.trim() || bouncing}
                onClick={handleBounceSubmit}
                className="w-full sm:w-auto"
              >
                {bouncing && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Confirm Bounce
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>

      {/* POS Receipt Dialog */}
      <Dialog
        open={posReceiptId !== null}
        onOpenChange={(open) => !open && setPosReceiptId(null)}
      >
        <DialogContent
          showCloseButton={false}
          className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl"
        >
          <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3 min-w-0 flex-1">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary mt-0.5">
                  <Receipt className="size-4" />
                </div>
                <div className="min-w-0 flex-1 space-y-0.5 text-left">
                  <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                    POS Receipt
                  </DialogTitle>
                  <DialogDescription className="text-xs sm:text-sm text-muted-foreground text-left truncate">
                    {posReceipt
                      ? `${posReceipt.transaction.transactionNumber} · ${posReceipt.registerName}`
                      : "Loading receipt details"}
                  </DialogDescription>
                </div>
              </div>
              <DialogClose asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-8 shrink-0 -mr-1 -mt-1 text-muted-foreground hover:text-foreground"
                  aria-label="Close"
                >
                  <X className="size-4" />
                </Button>
              </DialogClose>
            </div>
          </DialogHeader>

          <div className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-4 sm:px-6 space-y-4">
            {posReceipt && (
              <>
                <div className="rounded-lg border bg-card p-3 sm:p-4 text-center space-y-1">
                  <p className="text-base sm:text-lg font-bold font-mono">
                    {posReceipt.transaction.transactionNumber}
                  </p>
                  <p className="text-xs sm:text-sm text-muted-foreground">
                    {posReceipt.transaction.transactionDateNp} · {posReceipt.registerName} (
                    {posReceipt.registerCode})
                  </p>
                  <p className="text-xs sm:text-sm text-muted-foreground">
                    Session {posReceipt.sessionNumber} · {posReceipt.transaction.cashierName}
                  </p>
                </div>

                <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                  <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                    Line Items
                  </h4>
                  <ul className="space-y-2 text-sm">
                    {posReceipt.transaction.lines.map((line) => (
                      <li key={line.id} className="flex items-start justify-between gap-3">
                        <span className="min-w-0 flex-1 break-words">
                          {line.quantity} × {line.itemName}
                        </span>
                        <span className="shrink-0 font-mono tabular-nums text-right">
                          {formatMoney(line.lineAmount, currency)}
                        </span>
                      </li>
                    ))}
                  </ul>
                  <Separator />
                  <div className="flex items-center justify-between gap-2 font-bold text-base">
                    <span>Total</span>
                    <span className="shrink-0 font-mono tabular-nums text-right">
                      {formatMoney(posReceipt.transaction.totalAmount, currency)}
                    </span>
                  </div>
                </div>
              </>
            )}
          </div>

          <div className="shrink-0 border-t bg-background px-4 py-3 sm:px-6">
            <div className="flex flex-col-reverse sm:flex-row sm:items-center sm:justify-between gap-2">
              <div className="text-xs sm:text-sm text-muted-foreground">
                {posReceipt ? (
                  <span>
                    Total:{" "}
                    <span className="font-semibold text-foreground tabular-nums">
                      {formatMoney(posReceipt.transaction.totalAmount, currency)}
                    </span>
                  </span>
                ) : null}
              </div>
              <Button
                type="button"
                variant="outline"
                onClick={() => setPosReceiptId(null)}
                className="w-full sm:w-auto"
              >
                Close
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>

      {/* POS Details Dialog */}
      <Dialog
        open={posDetailsTarget !== null}
        onOpenChange={(open) => !open && setPosDetailsTarget(null)}
      >
        <DialogContent
          showCloseButton={false}
          className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl"
        >
          <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3 min-w-0 flex-1">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary mt-0.5">
                  <ShoppingBag className="size-4" />
                </div>
                <div className="min-w-0 flex-1 space-y-0.5 text-left">
                  <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                    POS Order {posDetailsTarget?.transactionNumber ?? ""}
                  </DialogTitle>
                  <DialogDescription className="text-xs sm:text-sm text-muted-foreground text-left">
                    {posDetailsTarget
                      ? `${posDetailsTarget.transactionDateNp} · ${posDetailsTarget.warehouseName}`
                      : "Point of sale order summary"}
                  </DialogDescription>
                </div>
              </div>
              <DialogClose asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-8 shrink-0 -mr-1 -mt-1 text-muted-foreground hover:text-foreground"
                  aria-label="Close"
                >
                  <X className="size-4" />
                </Button>
              </DialogClose>
            </div>
          </DialogHeader>

          <div className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-4 sm:px-6 space-y-4">
            {posDetailsTarget && (
              <>
                <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                  <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                    Order Summary
                  </h4>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs sm:text-sm">
                    <div className="min-w-0">
                      <span className="text-muted-foreground block text-xs">Date (BS)</span>
                      <p className="font-mono">{posDetailsTarget.transactionDateNp}</p>
                    </div>
                    <div className="min-w-0">
                      <span className="text-muted-foreground block text-xs">Cashier</span>
                      <p className="truncate">{posDetailsTarget.cashierName}</p>
                    </div>
                    <div className="min-w-0">
                      <span className="text-muted-foreground block text-xs">Warehouse</span>
                      <p className="truncate">{posDetailsTarget.warehouseName}</p>
                    </div>
                    <div className="min-w-0">
                      <span className="text-muted-foreground block text-xs">Total</span>
                      <p className="font-mono font-semibold tabular-nums">
                        {formatMoney(posDetailsTarget.totalAmount, posDetailsTarget.currency)}
                      </p>
                    </div>
                  </div>
                </div>

                <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                  <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                    Items ({posDetailsTarget.lines.length})
                  </h4>
                  <div className="space-y-2 sm:hidden">
                    {posDetailsTarget.lines.map((line) => (
                      <div
                        key={line.id}
                        className="rounded-md border bg-muted/20 p-2.5 flex items-start justify-between gap-2 text-xs"
                      >
                        <div className="min-w-0 flex-1">
                          <div className="font-medium break-words">{line.itemName}</div>
                          <div className="text-muted-foreground font-mono mt-0.5">
                            {line.quantity} {line.uomCode}
                          </div>
                        </div>
                        <div className="shrink-0 font-mono font-semibold tabular-nums text-right">
                          {formatMoney(line.lineAmount, posDetailsTarget.currency)}
                        </div>
                      </div>
                    ))}
                  </div>
                  <div className="hidden sm:block rounded-md border overflow-hidden">
                    <Table>
                      <TableHeader>
                        <TableRow>
                          <TableHead>Item</TableHead>
                          <TableHead className="text-right">Qty</TableHead>
                          <TableHead className="text-right">Amount</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {posDetailsTarget.lines.map((line) => (
                          <TableRow key={line.id}>
                            <TableCell className="text-xs">{line.itemName}</TableCell>
                            <TableCell className="text-right text-xs font-mono tabular-nums">
                              {line.quantity} {line.uomCode}
                            </TableCell>
                            <TableCell className="text-right text-xs font-mono tabular-nums">
                              {formatMoney(line.lineAmount, posDetailsTarget.currency)}
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </div>
                </div>
              </>
            )}
          </div>

          <div className="shrink-0 border-t bg-background px-4 py-3 sm:px-6">
            <div className="flex flex-col-reverse sm:flex-row sm:items-center sm:justify-between gap-2">
              <div className="text-xs sm:text-sm text-muted-foreground">
                {posDetailsTarget ? (
                  <span>
                    {posDetailsTarget.lines.length} item(s) · Total{" "}
                    <span className="font-semibold text-foreground tabular-nums">
                      {formatMoney(posDetailsTarget.totalAmount, posDetailsTarget.currency)}
                    </span>
                  </span>
                ) : null}
              </div>
              <Button
                type="button"
                variant="outline"
                onClick={() => setPosDetailsTarget(null)}
                className="w-full sm:w-auto"
              >
                Close
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
