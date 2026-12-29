"use client";

import * as React from "react";
import { useSearchParams, useRouter } from "next/navigation";
import { MoreVertical, Eye, Send, X, Plus, Receipt, Coins, Printer, Undo, Zap, Sparkles, Ban } from "lucide-react";
import {
  useGetInvoicesQuery,
  useGetInvoicedOrderIdsQuery,
  useIssueInvoiceMutation,
  useCancelInvoiceMutation,
  type SalesInvoice,
} from "@/services/sales-invoice.service";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  useGetOpenSalesOrdersQuery,
  type SalesOrder,
} from "@/services/sales-order.service";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { ListPageHeader } from "@/components/common/list-page-header";
import { ListPagination } from "@/components/common/list-pagination";
import { SalesInvoiceStatusBadge, SalesOrderStatusBadge } from "@/components/sales/sales-status-badge";
import { SalesDetailsSheet, type DetailField } from "@/components/sales/sales-details-sheet";
import { CreateInvoiceDialog } from "@/components/sales/create-invoice-dialog";
import { CreateDirectSalesInvoiceDialog } from "@/components/sales/create-direct-sales-invoice-dialog";
import { CreateReceiptDialog } from "@/components/sales/create-receipt-dialog";
import { ApplyAdvanceDialog } from "@/components/sales/apply-advance-dialog";
import { CustomerLink } from "@/components/sales/customer-link";
import { TaxInvoiceViewDialog } from "@/components/sales/tax-invoice-view-dialog";
import { CreateReturnDialog } from "@/components/sales/create-return-dialog";
import { formatMoney, formatDate, formatDateTime } from "@/lib/sales-format";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from "@/components/ui/table";
import {
  DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger, DropdownMenuSeparator,
} from "@/components/ui/dropdown-menu";
import { TableSkeletonRows, TableEmptyRow } from "@/components/common/table-state";

export default function SalesInvoicesPage() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const page = Number(searchParams.get("page") ?? "0");
  const [activeTab, setActiveTab] = React.useState<"invoices" | "pending">("invoices");
  const [selected, setSelected] = React.useState<SalesInvoice | null>(null);
  const [createOpen, setCreateOpen] = React.useState(false);
  const [directOpen, setDirectOpen] = React.useState(false);
  const [selectedOrder, setSelectedOrder] = React.useState<SalesOrder | null>(null);
  const [receiptOpen, setReceiptOpen] = React.useState(false);
  const [receiptInvoice, setReceiptInvoice] = React.useState<SalesInvoice | null>(null);
  const [advanceOpen, setAdvanceOpen] = React.useState(false);
  const [advanceInvoice, setAdvanceInvoice] = React.useState<SalesInvoice | null>(null);
  const [viewInvoiceId, setViewInvoiceId] = React.useState<number | null>(null);
  const [returnOpen, setReturnOpen] = React.useState(false);
  const [returnInvoice, setReturnInvoice] = React.useState<SalesInvoice | null>(null);
  const [cancelOpen, setCancelOpen] = React.useState(false);
  const [cancelInvoiceId, setCancelInvoiceId] = React.useState<number | null>(null);
  const [cancelReason, setCancelReason] = React.useState<string>("");
  const [issueError, setIssueError] = React.useState<string | null>(null);

  const { data, isLoading, isFetching } = useGetInvoicesQuery({ page, size: 20, sort: "createdAt,desc" });
  const { data: openOrders, isLoading: ordersLoading } = useGetOpenSalesOrdersQuery();
  const { data: invoicedOrderIds } = useGetInvoicedOrderIdsQuery();
  const [issue] = useIssueInvoiceMutation();
  const [cancel] = useCancelInvoiceMutation();

  const handleIssueInvoice = async (id: number) => {
    setIssueError(null);
    try {
      const issued = await issue(id).unwrap();
      toast.success(`Tax invoice ${issued.invoiceNumber} issued successfully and queued for IRD CBMS sync`);
      if (selected?.id === id) setSelected(null);
    } catch (err) {
      const message = getApiErrorMessage(err);
      setIssueError(message);
      toast.error("Cannot issue invoice", { description: message });
    }
  };

  const handleCancelInvoice = async (id: number, reason: string) => {
    try {
      await cancel({ id, data: { reason } }).unwrap();
      toast.success("Tax invoice cancelled");
      if (selected?.id === id) setSelected(null);
      setCancelOpen(false);
      setCancelInvoiceId(null);
      setCancelReason("");
    } catch (err) {
      toast.error("Cannot cancel invoice", { description: getApiErrorMessage(err) });
    }
  };

  const invoices = data?.content ?? [];
  const invoicedSet = React.useMemo(() => new Set(invoicedOrderIds ?? []), [invoicedOrderIds]);
  const pendingOrders = React.useMemo(() => {
    return openOrders ?? [];
  }, [openOrders]);

  const isDraftSelected = selected?.status === "DRAFT";
  const isDraftNumSelected = !selected || selected.invoiceNumber.startsWith("DRAFT-");
  const selectedPaymentMode = selected
    ? selected.paymentMethod ??
      (selected.status === "PAID"
        ? "CASH"
        : selected.status === "PARTIALLY_PAID"
          ? "PARTIAL"
          : "CREDIT")
    : "—";
  const selectedPrints = selected?.printCount ?? 0;
  const selectedPrintedDisplay =
    selectedPrints <= 0
      ? "Not yet"
      : `${selectedPrints === 1 ? "1 time" : `${selectedPrints} times`}${
          selected?.firstPrintedAt ? ` (1st: ${formatDateTime(selected.firstPrintedAt)})` : ""
        }`;

  const fields: DetailField[] = selected
    ? [
        { label: "Document", value: selected.isTaxInvoice ? "Tax Invoice" : "Invoice" },
        {
          label: "Invoice #",
          value: isDraftSelected && isDraftNumSelected ? "No. assigned when issued" : selected.invoiceNumber,
        },
        { label: "Customer", value: `${selected.customerName} (${selected.customerCode})` },
        { label: "Buyer PAN", value: selected.customerPanNumber ?? "—" },
        { label: "Invoice date (AD)", value: formatDate(selected.invoiceDate) },
        { label: "Invoice date (BS)", value: selected.invoiceDateNp },
        {
          label: "Transaction date",
          value: formatDateTime(selected.issuedAt ?? selected.createdAt) || formatDate(selected.invoiceDate),
        },
        { label: "Payment mode", value: selectedPaymentMode },
        {
          label: "Issued by",
          value: isDraftSelected ? "Not yet issued" : selected.issuedBy ?? "—",
        },
        { label: "Printed", value: selectedPrintedDisplay },
        { label: "Sales order", value: selected.soNumber ?? "—" },
        { label: "Taxable", value: formatMoney(selected.taxableAmount, selected.currency) },
        { label: "Exempt", value: formatMoney(selected.exemptAmount, selected.currency) },
        { label: "Zero-rated", value: formatMoney(selected.zeroRatedAmount, selected.currency) },
        { label: "VAT", value: formatMoney(selected.vatAmount, selected.currency) },
        { label: "Total", value: formatMoney(selected.totalAmount, selected.currency) },
        { label: "Balance", value: formatMoney(selected.balanceAmount, selected.currency) },
      ]
    : [];

  return (
    <div className="space-y-4 p-4">
      <ListPageHeader
        title="Sales Invoices"
        count={activeTab === "invoices" ? data?.totalElements : pendingOrders.length}
        countLabel={activeTab === "invoices" ? "Invoices" : "Pending Orders"}
        actions={
          <div className="grid grid-cols-2 gap-2 sm:flex sm:items-center sm:w-auto sm:justify-end">
            <Button
              variant="outline"
              onClick={() => setDirectOpen(true)}
              className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap min-w-[0] gap-1.5"
            >
              <Zap className="size-4 text-amber-500" />Direct / Cash Sale
            </Button>
            <Button
              onClick={() => { setSelectedOrder(null); setCreateOpen(true); }}
              className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap min-w-[0] gap-1.5"
            >
              <span className="sm:hidden">+ From Order</span>
              <span className="hidden sm:inline">+ From Sales Order</span>
              <Plus className="mr-1 h-4 w-4" />
            </Button>
          </div>
        }
      />

      <div className="flex items-center justify-between">
        <Tabs value={activeTab} onValueChange={(v) => setActiveTab(v as "invoices" | "pending")}>
          <TabsList className="flex overflow-x-auto no-scrollbar gap-1">
            <TabsTrigger value="invoices" className="whitespace-nowrap">
              All Invoices ({data?.totalElements ?? 0})
            </TabsTrigger>
            <TabsTrigger value="pending" className="flex items-center gap-1.5 whitespace-nowrap">
              <Receipt className="h-3.5 w-3.5" />
              Orders Ready for Invoicing ({pendingOrders.length})
            </TabsTrigger>
          </TabsList>
        </Tabs>
      </div>

      {issueError && (
        <div
          role="alert"
          className="flex items-start justify-between gap-3 rounded-lg border border-destructive/30 bg-destructive/10 px-4 py-3 text-sm text-destructive"
        >
          <span>{issueError}</span>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            className="h-6 w-6 shrink-0 text-destructive hover:text-destructive"
            onClick={() => setIssueError(null)}
            aria-label="Dismiss error"
          >
            <X className="h-4 w-4" />
          </Button>
        </div>
      )}

      {activeTab === "invoices" ? (
        <>
          {/* Mobile cards */}
          <div className="md:hidden space-y-3">
            {isLoading || isFetching ? (
              <div className="h-24 flex items-center justify-center">
                <TableSkeletonRows columns={2} />
              </div>
            ) : invoices.length === 0 ? (
              <div className="h-64 flex flex-col items-center justify-center gap-2">
                <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                  <Receipt className="size-6 text-muted-foreground" />
                </div>
                <p className="text-base font-semibold text-foreground">No invoices yet</p>
                <p className="text-sm text-muted-foreground max-w-sm">
                  {pendingOrders.length > 0
                    ? `You have ${pendingOrders.length} confirmed order(s) waiting to be invoiced. Click 'Orders Ready for Invoicing' tab or 'New Invoice' to generate a tax invoice.`
                    : "Confirmed sales orders appear here once tax invoices are generated."}
                </p>
                {pendingOrders.length > 0 && (
                  <Button variant="link" size="sm" onClick={() => setActiveTab("pending")}>
                    View Orders Ready for Invoicing
                  </Button>
                )}
              </div>
            ) : (
              invoices.map((i) => (
                <Card key={i.id} className="rounded-lg border bg-card p-3 space-y-1.5">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-1.5">
                        <span className="font-mono font-medium text-primary truncate">
                          {i.status === "DRAFT" || i.invoiceNumber.startsWith("DRAFT-")
                            ? "Draft"
                            : i.invoiceNumber}
                        </span>
                        <span className="shrink-0 whitespace-nowrap">
                          <SalesInvoiceStatusBadge status={i.status} />
                        </span>
                      </div>
                      <p className="text-sm text-muted-foreground truncate">{i.invoiceDateNp}</p>
                    </div>
                    <span className="font-mono text-right font-semibold tabular-nums min-w-0">
                      {formatMoney(i.totalAmount, i.currency)}
                    </span>
                  </div>
                  <div className="text-xs text-muted-foreground">
                    <CustomerLink customerId={i.customerId} name={i.customerName} />
                  </div>
                  <div className="flex items-center justify-end gap-2 pt-1 border-t">
                    <DropdownMenu>
                      <DropdownMenuTrigger asChild>
                        <Button variant="ghost" size="icon" className="size-8 text-muted-foreground hover:text-foreground">
                          <MoreVertical className="size-4" />
                          <span className="sr-only">Open menu</span>
                        </Button>
                      </DropdownMenuTrigger>
                      <DropdownMenuContent align="end" className="z-[9999] w-48">
                        {i.status !== "CANCELLED" && (
                          <DropdownMenuItem onClick={() => setViewInvoiceId(i.id)}>
                            <Printer className="mr-2 size-4" />
                            {i.status === "DRAFT" ? "Preview Draft" : "Print Tax Invoice (अनुसूची ५)"}
                          </DropdownMenuItem>
                        )}
                        <DropdownMenuItem onClick={() => setSelected(i)}>
                          <Eye className="mr-2 size-4" />View Details
                        </DropdownMenuItem>
                        {i.status === "DRAFT" && (
                          <DropdownMenuItem onClick={() => handleIssueInvoice(i.id)}>
                            <Send className="mr-2 size-4 text-emerald-600" />Issue
                          </DropdownMenuItem>
                        )}
                        {(i.status === "ISSUED" || i.status === "PARTIALLY_PAID") && i.balanceAmount > 0 && (
                          <>
                            <DropdownMenuItem onClick={() => { setReceiptInvoice(i); setReceiptOpen(true); }}>
                              <Coins className="mr-2 size-4 text-primary" />Record Payment
                            </DropdownMenuItem>
                            <DropdownMenuItem onClick={() => { setAdvanceInvoice(i); setAdvanceOpen(true); }}>
                              <Sparkles className="mr-2 size-4 text-emerald-600" />Apply Advance
                            </DropdownMenuItem>
                          </>
                        )}
                        {(i.status === "ISSUED" || i.status === "PARTIALLY_PAID" || i.status === "PAID") && (
                          <DropdownMenuItem onClick={() => { setReturnInvoice(i); setReturnOpen(true); }}>
                            <Undo className="mr-2 size-4 text-amber-600" />Sales Return
                          </DropdownMenuItem>
                        )}
                        {(i.status === "DRAFT" || (i.status === "ISSUED" && i.paidAmount === 0)) && (
                          <>
                            <DropdownMenuSeparator />
                            <DropdownMenuItem className="text-red-600" onClick={() => { setCancelInvoiceId(i.id); setCancelOpen(true); }}>
                              <X className="mr-2 size-4" />Cancel
                            </DropdownMenuItem>
                          </>
                        )}
                      </DropdownMenuContent>
                    </DropdownMenu>
                  </div>
                </Card>
              ))
            )}
          </div>

          {/* Desktop table */}
          <div className="hidden md:block overflow-x-auto rounded-xl border border-border bg-card shadow-sm">
            <div className="rounded-md border">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Invoice #</TableHead>
                    <TableHead>Customer</TableHead>
                    <TableHead>Date (BS)</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Total</TableHead>
                    <TableHead className="text-right">Balance</TableHead>
                    <TableHead className="w-10" />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {isLoading || isFetching ? (
                    <TableSkeletonRows columns={7} />
                  ) : invoices.length === 0 ? (
                    <TableEmptyRow
                      columns={7}
                      title="No invoices yet"
                      description={
                        pendingOrders.length > 0
                          ? `You have ${pendingOrders.length} confirmed order(s) waiting to be invoiced. Click 'Orders Ready for Invoicing' tab or 'New Invoice' to generate a tax invoice.`
                          : "Confirmed sales orders appear here once tax invoices are generated."
                      }
                    />
                  ) : (
                    invoices.map((i) => (
                      <TableRow key={i.id}>
                        <TableCell className="font-medium">
                          {i.status === "DRAFT" || i.invoiceNumber.startsWith("DRAFT-") ? (
                            <span className="text-muted-foreground italic" title="No. assigned when issued">
                              Draft
                            </span>
                          ) : (
                            i.invoiceNumber
                          )}
                        </TableCell>
                        <TableCell>
                          <CustomerLink customerId={i.customerId} name={i.customerName} />
                        </TableCell>
                        <TableCell>{i.invoiceDateNp}</TableCell>
                        <TableCell><SalesInvoiceStatusBadge status={i.status} /></TableCell>
                        <TableCell className="text-right font-medium tabular-nums">
                          {formatMoney(i.totalAmount, i.currency)}
                        </TableCell>
                        <TableCell className="text-right font-medium tabular-nums">
                          {formatMoney(i.balanceAmount, i.currency)}
                        </TableCell>
                        <TableCell>
                          <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                              <Button variant="ghost" size="icon"><MoreVertical className="h-4 w-4" /></Button>
                            </DropdownMenuTrigger>
                            <DropdownMenuContent align="end">
                              {i.status !== "CANCELLED" && (
                                <DropdownMenuItem onClick={() => setViewInvoiceId(i.id)}>
                                  <Printer className="mr-2 h-4 w-4" />
                                  {i.status === "DRAFT" ? "Preview Draft" : "Print Tax Invoice (अनुसूची ५)"}
                                </DropdownMenuItem>
                              )}
                              <DropdownMenuItem onClick={() => setSelected(i)}>
                                <Eye className="mr-2 h-4 w-4" />View Details
                              </DropdownMenuItem>
                              {i.status === "DRAFT" && (
                                <DropdownMenuItem onClick={() => handleIssueInvoice(i.id)}>
                                  <Send className="mr-2 h-4 w-4 text-emerald-600" />Issue
                                </DropdownMenuItem>
                              )}
                              {(i.status === "ISSUED" || i.status === "PARTIALLY_PAID") && i.balanceAmount > 0 && (
                                <>
                                  <DropdownMenuItem onClick={() => { setReceiptInvoice(i); setReceiptOpen(true); }}>
                                    <Coins className="mr-2 h-4 w-4 text-primary" />Record Payment
                                  </DropdownMenuItem>
                                  <DropdownMenuItem onClick={() => { setAdvanceInvoice(i); setAdvanceOpen(true); }}>
                                    <Sparkles className="mr-2 h-4 w-4 text-emerald-600" />Apply Advance
                                  </DropdownMenuItem>
                                </>
                              )}
                              {(i.status === "ISSUED" || i.status === "PARTIALLY_PAID" || i.status === "PAID") && (
                                <DropdownMenuItem onClick={() => { setReturnInvoice(i); setReturnOpen(true); }}>
                                  <Undo className="mr-2 h-4 w-4 text-amber-600" />Sales Return
                                </DropdownMenuItem>
                              )}
                              {(i.status === "DRAFT" || (i.status === "ISSUED" && i.paidAmount === 0)) && (
                                <>
                                  <DropdownMenuSeparator />
                                  <DropdownMenuItem className="text-red-600" onClick={() => { setCancelInvoiceId(i.id); setCancelOpen(true); }}>
                                    <X className="mr-2 h-4 w-4" />Cancel
                                  </DropdownMenuItem>
                                </>
                              )}
                            </DropdownMenuContent>
                          </DropdownMenu>
                        </TableCell>
                      </TableRow>
                    ))
                  )}
                </TableBody>
              </Table>
            </div>
          </div>

          <ListPagination
            page={page}
            pageSize={20}
            totalPages={data?.totalPages ?? 0}
            totalElements={data?.totalElements ?? 0}
            itemLabel="invoices"
            onPageChange={(p) => router.push(`/sales-invoices?page=${p}`)}
          />
        </>
      ) : (
        <div className="rounded-md border">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>SO #</TableHead>
                <TableHead>Customer</TableHead>
                <TableHead>Order Date</TableHead>
                <TableHead>Status</TableHead>
                <TableHead>Billing State</TableHead>
                <TableHead>Items</TableHead>
                <TableHead className="text-right">Total Order</TableHead>
                <TableHead className="text-right">Action</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {ordersLoading ? (
                <TableSkeletonRows columns={8} />
              ) : pendingOrders.length === 0 ? (
                <TableEmptyRow
                  columns={8}
                  title="No orders awaiting invoicing"
                  description="When sales orders are confirmed, they will show up here ready for legal tax invoicing."
                />
              ) : (
                pendingOrders.map((o) => (
                  <TableRow key={o.id}>
                    <TableCell className="font-medium">{o.soNumber}</TableCell>
                    <TableCell>{o.customerName} ({o.customerCode})</TableCell>
                    <TableCell>{formatDate(o.orderDate)}</TableCell>
                    <TableCell><SalesOrderStatusBadge status={o.status} /></TableCell>
                    <TableCell>
                      {invoicedSet.has(o.id) ? (
                        <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-blue-50 text-blue-700 border border-blue-200">
                          Partially Invoiced
                        </span>
                      ) : (
                        <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-amber-50 text-amber-700 border border-amber-200">
                          Ready to Bill
                        </span>
                      )}
                    </TableCell>
                    <TableCell>{o.lines.length} line(s)</TableCell>
                    <TableCell className="text-right font-medium">{formatMoney(o.totalAmount, o.currency)}</TableCell>
                    <TableCell className="text-right">
                      <Button
                        size="sm"
                        onClick={() => {
                          setSelectedOrder(o);
                          setCreateOpen(true);
                        }}
                      >
                        <Receipt className="mr-1.5 h-3.5 w-3.5" />Create Invoice
                      </Button>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </div>
      )}

      <CreateDirectSalesInvoiceDialog
        open={directOpen}
        onOpenChange={setDirectOpen}
        onSuccess={() => setActiveTab("invoices")}
      />

      <CreateInvoiceDialog
        order={selectedOrder}
        open={createOpen}
        onOpenChange={(open) => {
          setCreateOpen(open);
          if (!open) setSelectedOrder(null);
        }}
        onSuccess={() => setActiveTab("invoices")}
      />

      <CreateReceiptDialog
        invoice={receiptInvoice}
        open={receiptOpen}
        onOpenChange={(open) => {
          setReceiptOpen(open);
          if (!open) setReceiptInvoice(null);
        }}
        onSuccess={() => setActiveTab("invoices")}
      />

      <ApplyAdvanceDialog
        invoice={advanceInvoice}
        open={advanceOpen}
        onOpenChange={(open) => {
          setAdvanceOpen(open);
          if (!open) setAdvanceInvoice(null);
        }}
        onApplied={() => setActiveTab("invoices")}
      />

      <TaxInvoiceViewDialog
        invoiceId={viewInvoiceId}
        open={!!viewInvoiceId}
        onOpenChange={(open) => !open && setViewInvoiceId(null)}
      />

      <CreateReturnDialog
        invoice={returnInvoice}
        open={returnOpen}
        onOpenChange={(open) => {
          setReturnOpen(open);
          if (!open) setReturnInvoice(null);
        }}
        onSuccess={() => setActiveTab("invoices")}
      />

      <Dialog open={cancelOpen} onOpenChange={setCancelOpen}>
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
                    Cancel Tax Invoice
                  </DialogTitle>
                  <DialogDescription className="text-xs sm:text-sm text-muted-foreground text-left">
                    Zeroes the receivable balance and queues a void event to IRD CBMS.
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
                Cancellation Details
              </h4>
              <div className="space-y-1.5">
                <Label htmlFor="cancel-invoice-reason">Cancellation Reason (Required)</Label>
                <Textarea
                  id="cancel-invoice-reason"
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  placeholder="e.g. Duplicate entry, wrong customer, cancelled by customer"
                  className="w-full min-w-0 min-h-[100px]"
                />
                {cancelReason.trim() === "" && (
                  <p className="text-xs text-destructive">A reason is required to cancel.</p>
                )}
              </div>
            </div>
          </div>

          <div className="shrink-0 border-t bg-background px-4 py-3 sm:px-6">
            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setCancelOpen(false)}
                className="w-full sm:w-auto"
              >
                Cancel
              </Button>
              <Button
                type="button"
                variant="destructive"
                onClick={() => {
                  if (!cancelReason.trim() || !cancelInvoiceId) return;
                  handleCancelInvoice(cancelInvoiceId, cancelReason.trim());
                }}
                disabled={!cancelReason.trim() || !cancelInvoiceId}
                className="w-full sm:w-auto"
              >
                Confirm Cancel
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>

      <SalesDetailsSheet
        open={!!selected}
        onOpenChange={(o) => !o && setSelected(null)}
        title={
          selected
            ? selected.status === "DRAFT" || selected.invoiceNumber.startsWith("DRAFT-")
              ? "Draft Invoice (No. assigned when issued)"
              : `Invoice ${selected.invoiceNumber}`
            : ""
        }
        subtitle={selected ? `${selected.customerName} (${selected.customerCode})` : "IRD tax invoice"}
        badge={selected ? <SalesInvoiceStatusBadge status={selected.status} /> : null}
        fields={fields}
        lines={selected ? {
          headers: ["Item", "VAT", "Net", "VAT amt"],
          rows: selected.lines.map((l) => ({
            key: String(l.id),
            cells: [`${l.itemCode} — ${l.itemName}`, l.vatType, formatMoney(l.lineAmount, selected.currency), formatMoney(l.vatAmount, selected.currency)],
          })),
        } : undefined}
        actions={
          selected ? (
            <>
              {(selected.status === "DRAFT" || (selected.status === "ISSUED" && selected.paidAmount === 0)) && (
                <Button
                  variant="outline"
                  className="text-red-600 hover:text-red-700 hover:bg-red-50 h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap border-red-200"
                  onClick={() => { setCancelInvoiceId(selected.id); setCancelOpen(true); }}
                >
                  <X className="mr-1.5 h-3.5 w-3.5" />Cancel Invoice
                </Button>
              )}
              {selected.status !== "CANCELLED" && (
                <Button
                  variant="outline"
                  className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                  onClick={() => setViewInvoiceId(selected.id)}
                >
                  <Printer className="mr-1.5 h-3.5 w-3.5" />
                  {selected.status === "DRAFT" ? "Preview Draft" : "Print Invoice"}
                </Button>
              )}
              {selected.status === "DRAFT" && (
                <Button
                  className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                  onClick={() => handleIssueInvoice(selected.id)}
                >
                  <Send className="mr-1.5 h-3.5 w-3.5" />Issue Invoice
                </Button>
              )}
              {(selected.status === "ISSUED" || selected.status === "PARTIALLY_PAID") && selected.balanceAmount > 0 && (
                <>
                  <Button
                    variant="outline"
                    className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                    onClick={() => {
                      setAdvanceInvoice(selected);
                      setAdvanceOpen(true);
                      setSelected(null);
                    }}
                  >
                    <Sparkles className="mr-1.5 h-3.5 w-3.5 text-emerald-600" />Apply Advance
                  </Button>
                  <Button
                    className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                    onClick={() => {
                      setReceiptInvoice(selected);
                      setReceiptOpen(true);
                      setSelected(null);
                    }}
                  >
                    <Coins className="mr-1.5 h-3.5 w-3.5" />Record Payment
                  </Button>
                </>
              )}
            </>
          ) : undefined
        }
      />
    </div>
  );
}
