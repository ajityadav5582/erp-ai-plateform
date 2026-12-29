"use client";

import * as React from "react";
import { useSearchParams, useRouter } from "next/navigation";
import {
  MoreVertical,
  Eye,
  X,
  Plus,
  Receipt,
  Coins,
  CheckCircle2,
  Ban,
  Search,
  RefreshCw,
  Filter,
} from "lucide-react";
import {
  useGetReceiptsQuery,
  useCancelReceiptMutation,
  useClearChequeMutation,
  useBounceChequeMutation,
  PAYMENT_METHOD_LABELS,
  RECEIPT_STATUSES,
  RECEIPT_STATUS_LABELS,
  type CustomerReceipt,
  type ReceiptStatus,
} from "@/services/customer-receipt.service";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  useGetOutstandingInvoicesQuery,
  type SalesInvoice,
} from "@/services/sales-invoice.service";
import { ListPageHeader } from "@/components/common/list-page-header";
import { ListPagination } from "@/components/common/list-pagination";
import {
  ReceiptStatusBadge,
  SalesInvoiceStatusBadge,
} from "@/components/sales/sales-status-badge";
import { SalesDetailsSheet, type DetailField } from "@/components/sales/sales-details-sheet";
import { CreateReceiptDialog } from "@/components/sales/create-receipt-dialog";
import { CustomerLink } from "@/components/sales/customer-link";
import { formatMoney, formatDate } from "@/lib/sales-format";
import { Avatar, AvatarFallback } from "@/components/ui/avatar";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import {
  TableSkeletonRows,
  TableEmptyRow,
  TableErrorRow,
} from "@/components/common/table-state";

export default function CustomerReceiptsPage() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const page = Number(searchParams.get("page") ?? "0");
  const [pageSize, setPageSize] = React.useState(10);
  const [activeTab, setActiveTab] = React.useState<"receipts" | "outstanding">("receipts");
  const [searchTerm, setSearchTerm] = React.useState("");
  const [statusFilter, setStatusFilter] = React.useState<ReceiptStatus | "ALL">("ALL");
  const [selected, setSelected] = React.useState<CustomerReceipt | null>(null);
  const [createOpen, setCreateOpen] = React.useState(false);
  const [selectedInvoice, setSelectedInvoice] = React.useState<SalesInvoice | null>(null);

  const {
    data,
    isLoading,
    isFetching,
    isError,
    refetch,
  } = useGetReceiptsQuery({ page, size: pageSize, sort: "createdAt,desc" });
  const {
    data: outstandingInvoices,
    isLoading: outstandingLoading,
    isFetching: outstandingFetching,
    isError: outstandingError,
    refetch: refetchOutstanding,
  } = useGetOutstandingInvoicesQuery();
  const [cancel] = useCancelReceiptMutation();
  const [clearCheque] = useClearChequeMutation();
  const [bounceCheque] = useBounceChequeMutation();

  const handleCancelReceipt = async (id: number) => {
    const reason = window.prompt("Reason for voiding / cancelling this receipt (mandatory):");
    if (reason === null) return;
    try {
      await cancel({ id, data: { reason } }).unwrap();
      toast.success("Receipt cancelled successfully");
      setSelected(null);
    } catch (err) {
      toast.error("Failed to cancel receipt", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleClearCheque = async (id: number) => {
    try {
      await clearCheque(id).unwrap();
      toast.success("Cheque cleared and invoice allocations posted");
      setSelected(null);
    } catch (err) {
      toast.error("Failed to clear cheque", { description: getApiErrorMessage(err) });
    }
  };

  const handleBounceCheque = async (id: number) => {
    const bounceReason = window.prompt("Reason for cheque bounce (mandatory):");
    if (bounceReason === null || !bounceReason.trim()) return;
    try {
      await bounceCheque({ id, bounceReason: bounceReason.trim() }).unwrap();
      toast.success("Cheque marked as bounced");
      setSelected(null);
    } catch (err) {
      toast.error("Failed to bounce cheque", { description: getApiErrorMessage(err) });
    }
  };

  const rawRows = React.useMemo(
    () => (Array.isArray(data?.content) ? data.content : []),
    [data]
  );
  const rawUnpaidInvoices = React.useMemo(
    () => (Array.isArray(outstandingInvoices) ? outstandingInvoices : []),
    [outstandingInvoices]
  );

  const normalizedTerm = searchTerm.trim().toLowerCase();
  const rows = React.useMemo(() => {
    return rawRows.filter((r) => {
      if (statusFilter !== "ALL" && r.status !== statusFilter) return false;
      if (!normalizedTerm) return true;
      return (
        r.receiptNumber.toLowerCase().includes(normalizedTerm) ||
        r.customerName.toLowerCase().includes(normalizedTerm) ||
        (r.customerCode?.toLowerCase().includes(normalizedTerm) ?? false) ||
        (r.invoiceNumber?.toLowerCase().includes(normalizedTerm) ?? false) ||
        (r.reference?.toLowerCase().includes(normalizedTerm) ?? false)
      );
    });
  }, [rawRows, statusFilter, normalizedTerm]);

  const unpaidInvoices = React.useMemo(() => {
    if (!normalizedTerm) return rawUnpaidInvoices;
    return rawUnpaidInvoices.filter(
      (inv) =>
        inv.invoiceNumber.toLowerCase().includes(normalizedTerm) ||
        inv.customerName.toLowerCase().includes(normalizedTerm) ||
        (inv.customerCode?.toLowerCase().includes(normalizedTerm) ?? false)
    );
  }, [rawUnpaidInvoices, normalizedTerm]);

  const hasActiveFilters = Boolean(normalizedTerm) || (activeTab === "receipts" && statusFilter !== "ALL");
  const clearFilters = () => {
    setSearchTerm("");
    setStatusFilter("ALL");
  };

  const fields: DetailField[] = selected
    ? [
        {
          label: "Invoice",
          value:
            selected.invoiceNumber ||
            (selected.allocations && selected.allocations.length > 0
              ? `${selected.allocations.length} Invoices Allocated`
              : "Customer Advance Deposit"),
        },
        { label: "Customer", value: `${selected.customerName} (${selected.customerCode})` },
        { label: "Total Amount", value: formatMoney(selected.amount) },
        {
          label: "Advance Balance",
          value: selected.unallocatedAmount ? formatMoney(selected.unallocatedAmount) : "NPR 0.00",
        },
        { label: "Method", value: PAYMENT_METHOD_LABELS[selected.paymentMethod] },
        { label: "Receipt date", value: formatDate(selected.receiptDate) },
        { label: "Reference", value: selected.reference },
        { label: "Cheque date", value: selected.chequeDate ? formatDate(selected.chequeDate) : null },
        { label: "Bounce reason", value: selected.bounceReason, full: true },
        { label: "Notes", value: selected.notes, full: true },
      ]
    : [];

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Customer Receipts"
        description="Record customer collections, cheque clearances, and advance deposits."
        count={activeTab === "receipts" ? data?.totalElements : rawUnpaidInvoices.length}
        countLabel={activeTab === "receipts" ? "Receipts" : "Outstanding Invoices"}
        actions={
          <Button
            onClick={() => {
              setSelectedInvoice(null);
              setCreateOpen(true);
            }}
            className="gap-2 shadow-sm"
          >
            <Plus className="size-4" />
            New Receipt
          </Button>
        }
      />

      {/* Filter & View Toolbar (matches Master Data Items / Categories card toolbar) */}
      <div className="flex flex-col gap-3 rounded-xl border border-border bg-card p-3 shadow-sm">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <Tabs
            value={activeTab}
            onValueChange={(v) => setActiveTab(v as "receipts" | "outstanding")}
          >
            <TabsList>
              <TabsTrigger value="receipts">
                All Receipts ({data?.totalElements ?? 0})
              </TabsTrigger>
              <TabsTrigger value="outstanding" className="flex items-center gap-1.5">
                <Coins className="size-3.5" />
                Invoices Awaiting Payment ({rawUnpaidInvoices.length})
              </TabsTrigger>
            </TabsList>
          </Tabs>

          <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
            <div className="relative w-full sm:w-64">
              <Search className="absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                placeholder={
                  activeTab === "receipts"
                    ? "Search receipt #, customer or invoice..."
                    : "Search invoice # or customer..."
                }
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                className="h-9 pl-9"
              />
            </div>

            {activeTab === "receipts" && (
              <div className="flex items-center gap-1.5">
                <Filter className="hidden size-4 text-muted-foreground sm:block" />
                <select
                  aria-label="Filter by receipt status"
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value as ReceiptStatus | "ALL")}
                  className="h-9 w-full rounded-md border border-input bg-background px-3 py-1 text-xs shadow-sm transition-colors focus-visible:outline-none focus-visible:ring-1 focus-visible:ring-ring sm:w-44 sm:text-sm"
                >
                  <option value="ALL">All Statuses</option>
                  {RECEIPT_STATUSES.map((status) => (
                    <option key={status} value={status}>
                      {RECEIPT_STATUS_LABELS[status]}
                    </option>
                  ))}
                </select>
              </div>
            )}

            <Button
              variant="outline"
              size="sm"
              onClick={() => (activeTab === "receipts" ? refetch() : refetchOutstanding())}
              disabled={activeTab === "receipts" ? isFetching : outstandingFetching}
              className="h-9 gap-1.5 self-end sm:self-auto"
            >
              <RefreshCw
                className={`size-3.5 ${
                  (activeTab === "receipts" ? isFetching : outstandingFetching)
                    ? "animate-spin"
                    : ""
                }`}
              />
              Refresh
            </Button>
          </div>
        </div>
      </div>

      {/* Main Content Card (consistent bg-card + bg-muted/40 header + integrated pagination) */}
      {activeTab === "receipts" ? (
        <div className="overflow-hidden rounded-xl border border-border bg-card shadow-sm">
          {/* Mobile cards */}
          <div className="space-y-2 p-3 md:hidden">
            {isLoading || isFetching ? (
              <div className="space-y-2">
                {[1, 2, 3].map((i) => (
                  <div key={i} className="h-24 animate-pulse rounded-lg border bg-muted/30 p-3" />
                ))}
              </div>
            ) : isError ? (
              <div className="flex flex-col items-center justify-center gap-2 py-10 text-center">
                <p className="text-sm font-semibold text-foreground">Could not load receipts</p>
                <Button variant="outline" size="sm" onClick={() => refetch()} className="gap-1.5">
                  <RefreshCw className="size-3.5" />
                  Try again
                </Button>
              </div>
            ) : rows.length === 0 ? (
              <div className="flex h-56 flex-col items-center justify-center gap-2 text-center">
                <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                  <Receipt className="size-6 text-muted-foreground" />
                </div>
                <p className="text-base font-semibold text-foreground">No receipts found</p>
                <p className="max-w-sm text-sm text-muted-foreground">
                  {hasActiveFilters
                    ? "No receipts on this page match your active search or status filter."
                    : rawUnpaidInvoices.length > 0
                    ? `You have ${rawUnpaidInvoices.length} issued invoice(s) awaiting payment.`
                    : "Customer payments will appear here once recorded."}
                </p>
                {hasActiveFilters && (
                  <Button variant="link" size="sm" onClick={clearFilters}>
                    Clear Filters
                  </Button>
                )}
              </div>
            ) : (
              rows.map((r) => {
                const initials = r.customerName?.[0]?.toUpperCase() ?? "R";
                return (
                  <Card key={r.id} className="space-y-2 rounded-lg border bg-card p-3">
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex min-w-0 items-center gap-3">
                        <Avatar className="size-9 border border-border">
                          <AvatarFallback className="bg-primary/10 text-xs font-bold text-primary">
                            {initials}
                          </AvatarFallback>
                        </Avatar>
                        <div className="min-w-0">
                          <p className="truncate font-mono text-xs font-semibold text-foreground">
                            {r.receiptNumber}
                          </p>
                          <div className="truncate text-xs text-muted-foreground">
                            <CustomerLink customerId={r.customerId} name={r.customerName} />
                          </div>
                        </div>
                      </div>
                      <ReceiptStatusBadge status={r.status} />
                    </div>

                    <div className="flex items-center justify-between text-xs text-muted-foreground">
                      <span>{formatDate(r.receiptDate)} · {PAYMENT_METHOD_LABELS[r.paymentMethod]}</span>
                      <span className="font-mono font-semibold text-foreground">
                        {formatMoney(r.amount)}
                      </span>
                    </div>

                    <div className="flex items-center justify-between border-t pt-2 text-xs">
                      <span className="text-muted-foreground">
                        {r.invoiceNumber
                          ? r.invoiceNumber
                          : r.unallocatedAmount && r.unallocatedAmount > 0
                          ? "Advance Deposit"
                          : `${r.allocations?.length ?? 0} Invoices`}
                      </span>
                      <Button variant="ghost" size="sm" className="h-7 px-2" onClick={() => setSelected(r)}>
                        <Eye className="mr-1 size-3.5" />
                        View
                      </Button>
                    </div>
                  </Card>
                );
              })
            )}
          </div>

          {/* Desktop table */}
          <div className="hidden md:block">
            <Table>
              <TableHeader className="bg-muted/40">
                <TableRow>
                  <TableHead>Receipt &amp; Customer</TableHead>
                  <TableHead>Invoice / Allocation</TableHead>
                  <TableHead>Method</TableHead>
                  <TableHead>Date</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Amount</TableHead>
                  <TableHead className="w-12 text-right">Actions</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading || isFetching ? (
                  <TableSkeletonRows columns={7} />
                ) : isError ? (
                  <TableErrorRow
                    columns={7}
                    title="Could not load customer receipts"
                    onRetry={() => refetch()}
                  />
                ) : rows.length === 0 ? (
                  <TableEmptyRow
                    icon={Receipt}
                    columns={7}
                    title={hasActiveFilters ? "No receipts match your filters" : "No receipts yet"}
                    description={
                      hasActiveFilters
                        ? "Try clearing your search term or status filter."
                        : rawUnpaidInvoices.length > 0
                        ? `You have ${rawUnpaidInvoices.length} issued invoice(s) awaiting payment. Click 'Invoices Awaiting Payment' tab or 'New Receipt' to record collections.`
                        : "Issued tax invoices will show here once customer payments are recorded."
                    }
                    action={
                      hasActiveFilters ? (
                        <Button variant="link" size="sm" onClick={clearFilters}>
                          Clear Filters
                        </Button>
                      ) : undefined
                    }
                  />
                ) : (
                  rows.map((r) => {
                    const initials = r.customerName?.[0]?.toUpperCase() ?? "R";
                    return (
                      <TableRow key={r.id} className="group transition-colors hover:bg-muted/50">
                        <TableCell>
                          <div className="flex items-center gap-3">
                            <Avatar className="size-9 border border-border">
                              <AvatarFallback className="bg-primary/10 text-xs font-bold text-primary">
                                {initials}
                              </AvatarFallback>
                            </Avatar>
                            <div className="min-w-0">
                              <p className="truncate font-mono text-sm font-medium text-foreground">
                                {r.receiptNumber}
                              </p>
                              <div className="truncate text-xs text-muted-foreground">
                                <CustomerLink
                                  customerId={r.customerId}
                                  name={r.customerName}
                                  code={r.customerCode}
                                />
                              </div>
                            </div>
                          </div>
                        </TableCell>
                        <TableCell>
                          {r.invoiceNumber ? (
                            <span className="font-mono text-xs text-foreground">
                              {r.invoiceNumber}
                            </span>
                          ) : r.unallocatedAmount && r.unallocatedAmount > 0 ? (
                            <span className="inline-flex items-center rounded-md border border-emerald-200 bg-emerald-50 px-2 py-0.5 text-xs font-semibold text-emerald-700 dark:border-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-300">
                              Advance Deposit
                            </span>
                          ) : (
                            <span className="text-xs text-muted-foreground">
                              {r.allocations?.length ?? 0} Invoices
                            </span>
                          )}
                        </TableCell>
                        <TableCell className="text-sm text-muted-foreground">
                          {PAYMENT_METHOD_LABELS[r.paymentMethod]}
                          {r.reference && (
                            <span className="block truncate font-mono text-[11px] text-muted-foreground/80">
                              Ref: {r.reference}
                            </span>
                          )}
                        </TableCell>
                        <TableCell className="text-sm text-muted-foreground">
                          {formatDate(r.receiptDate)}
                        </TableCell>
                        <TableCell>
                          <ReceiptStatusBadge status={r.status} />
                          {r.status === "BOUNCED" && r.bounceReason && (
                            <div className="mt-1 max-w-48 text-[11px] text-destructive">
                              {r.bounceReason}
                            </div>
                          )}
                        </TableCell>
                        <TableCell className="text-right">
                          <div className="font-mono text-sm font-medium text-foreground">
                            {formatMoney(r.amount)}
                          </div>
                          {r.unallocatedAmount != null && r.unallocatedAmount > 0 && (
                            <div className="font-mono text-[11px] font-medium text-emerald-600 dark:text-emerald-400">
                              Avail: {formatMoney(r.unallocatedAmount)}
                            </div>
                          )}
                        </TableCell>
                        <TableCell className="text-right">
                          <DropdownMenu modal>
                            <DropdownMenuTrigger asChild>
                              <Button variant="ghost" size="icon" className="size-8">
                                <MoreVertical className="size-4" />
                                <span className="sr-only">Open menu</span>
                              </Button>
                            </DropdownMenuTrigger>
                            <DropdownMenuContent align="end" className="z-[9999] w-48">
                              <DropdownMenuItem onClick={() => setSelected(r)}>
                                <Eye className="mr-2 size-4 text-muted-foreground" />
                                View Details
                              </DropdownMenuItem>
                              {r.status === "PENDING_CLEARANCE" && (
                                <>
                                  <DropdownMenuSeparator />
                                  <DropdownMenuItem onClick={() => handleClearCheque(r.id)}>
                                    <CheckCircle2 className="mr-2 size-4 text-emerald-600" />
                                    Clear Cheque
                                  </DropdownMenuItem>
                                  <DropdownMenuItem
                                    className="text-destructive focus:text-destructive"
                                    onClick={() => handleBounceCheque(r.id)}
                                  >
                                    <Ban className="mr-2 size-4" />
                                    Bounce Cheque
                                  </DropdownMenuItem>
                                </>
                              )}
                              {r.status === "POSTED" && (
                                <>
                                  <DropdownMenuSeparator />
                                  <DropdownMenuItem
                                    className="text-destructive focus:text-destructive"
                                    onClick={() => handleCancelReceipt(r.id)}
                                  >
                                    <X className="mr-2 size-4" />
                                    Cancel Receipt
                                  </DropdownMenuItem>
                                </>
                              )}
                            </DropdownMenuContent>
                          </DropdownMenu>
                        </TableCell>
                      </TableRow>
                    );
                  })
                )}
              </TableBody>
            </Table>
          </div>

          <ListPagination
            page={page}
            pageSize={pageSize}
            totalPages={data?.totalPages ?? 1}
            totalElements={data?.totalElements ?? 0}
            itemLabel="receipts"
            isFetching={isFetching}
            onPageChange={(p) => router.push(`/customer-receipts?page=${p}`)}
            onPageSizeChange={(nextSize) => {
              setPageSize(nextSize);
              if (page !== 0) {
                router.push("/customer-receipts?page=0");
              }
            }}
          />
        </div>
      ) : (
        <div className="overflow-hidden rounded-xl border border-border bg-card shadow-sm">
          <Table>
            <TableHeader className="bg-muted/40">
              <TableRow>
                <TableHead>Invoice #</TableHead>
                <TableHead>Customer</TableHead>
                <TableHead>Date (BS)</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Total Invoice</TableHead>
                <TableHead className="text-right">Balance Due</TableHead>
                <TableHead className="text-right">Action</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {outstandingLoading || outstandingFetching ? (
                <TableSkeletonRows columns={7} />
              ) : outstandingError ? (
                <TableErrorRow
                  columns={7}
                  title="Could not load unpaid invoices"
                  onRetry={() => refetchOutstanding()}
                />
              ) : unpaidInvoices.length === 0 ? (
                <TableEmptyRow
                  icon={Coins}
                  columns={7}
                  title={normalizedTerm ? "No matching unpaid invoices" : "No unpaid invoices"}
                  description={
                    normalizedTerm
                      ? "Try clearing your search term."
                      : "All issued invoices have been fully settled or no issued invoices exist yet."
                  }
                  action={
                    normalizedTerm ? (
                      <Button variant="link" size="sm" onClick={() => setSearchTerm("")}>
                        Clear Search
                      </Button>
                    ) : undefined
                  }
                />
              ) : (
                unpaidInvoices.map((inv) => {
                  const initials = inv.customerName?.[0]?.toUpperCase() ?? "C";
                  return (
                    <TableRow key={inv.id} className="group transition-colors hover:bg-muted/50">
                      <TableCell className="font-mono text-sm font-medium text-foreground">
                        {inv.invoiceNumber}
                      </TableCell>
                      <TableCell>
                        <div className="flex items-center gap-3">
                          <Avatar className="size-8 border border-border">
                            <AvatarFallback className="bg-primary/10 text-xs font-bold text-primary">
                              {initials}
                            </AvatarFallback>
                          </Avatar>
                          <div className="min-w-0 text-sm">
                            <CustomerLink
                              customerId={inv.customerId}
                              name={inv.customerName}
                              code={inv.customerCode}
                            />
                          </div>
                        </div>
                      </TableCell>
                      <TableCell className="font-mono text-sm text-muted-foreground">
                        {inv.invoiceDateNp}
                      </TableCell>
                      <TableCell>
                        <SalesInvoiceStatusBadge status={inv.status} />
                      </TableCell>
                      <TableCell className="text-right font-mono text-sm text-muted-foreground">
                        {formatMoney(inv.totalAmount, inv.currency)}
                      </TableCell>
                      <TableCell className="text-right font-mono text-sm font-semibold text-emerald-700 dark:text-emerald-400">
                        {formatMoney(inv.balanceAmount, inv.currency)}
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          size="sm"
                          className="gap-1.5 shadow-sm"
                          onClick={() => {
                            setSelectedInvoice(inv);
                            setCreateOpen(true);
                          }}
                        >
                          <Receipt className="size-3.5" />
                          Receive Payment
                        </Button>
                      </TableCell>
                    </TableRow>
                  );
                })
              )}
            </TableBody>
          </Table>
        </div>
      )}

      <CreateReceiptDialog
        invoice={selectedInvoice}
        open={createOpen}
        onOpenChange={(open) => {
          setCreateOpen(open);
          if (!open) setSelectedInvoice(null);
        }}
        onSuccess={() => setActiveTab("receipts")}
      />

      <SalesDetailsSheet
        open={!!selected}
        onOpenChange={(o) => !o && setSelected(null)}
        title={selected ? `Receipt ${selected.receiptNumber}` : ""}
        subtitle={
          selected ? `${selected.customerName} (${selected.customerCode})` : "Customer receipt"
        }
        badge={selected ? <ReceiptStatusBadge status={selected.status} /> : null}
        fields={fields}
        actions={
          selected ? (
            <div className="ml-auto flex flex-wrap items-center gap-2">
              {selected.status === "PENDING_CLEARANCE" && (
                <>
                  <Button variant="outline" size="sm" onClick={() => handleClearCheque(selected.id)}>
                    <CheckCircle2 className="mr-1.5 size-3.5" />
                    Clear Cheque
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    className="text-destructive hover:text-destructive"
                    onClick={() => handleBounceCheque(selected.id)}
                  >
                    <Ban className="mr-1.5 size-3.5" />
                    Bounce Cheque
                  </Button>
                </>
              )}
              {selected.status === "POSTED" && (
                <Button
                  variant="outline"
                  size="sm"
                  className="text-destructive hover:bg-destructive/10 hover:text-destructive"
                  onClick={() => handleCancelReceipt(selected.id)}
                >
                  <X className="mr-1.5 size-3.5" />
                  Cancel Receipt
                </Button>
              )}
            </div>
          ) : undefined
        }
      />
    </div>
  );
}
