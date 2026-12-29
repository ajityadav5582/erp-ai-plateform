"use client";

import * as React from "react";
import { useSearchParams, useRouter } from "next/navigation";
import { Plus, MoreVertical, Eye, Pencil, Check, X, Lock, Truck, Receipt } from "lucide-react";
import {
  useGetSalesOrdersQuery,
  useConfirmSalesOrderMutation,
  useCancelSalesOrderMutation,
  useCloseSalesOrderMutation,
  type SalesOrder,
} from "@/services/sales-order.service";
import { useGetInvoicedOrderIdsQuery } from "@/services/sales-invoice.service";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import { ListPageHeader } from "@/components/common/list-page-header";
import { SalesOrderStatusBadge } from "@/components/sales/sales-status-badge";
import { CreateSalesOrderDialog } from "@/components/sales/create-sales-order-dialog";
import { EditSalesOrderDialog } from "@/components/sales/edit-sales-order-dialog";
import { CreateDeliveryDialog } from "@/components/sales/create-delivery-dialog";
import { CreateInvoiceDialog } from "@/components/sales/create-invoice-dialog";
import { SalesDetailsSheet, type DetailField } from "@/components/sales/sales-details-sheet";
import { formatMoney, formatDate, formatQty } from "@/lib/sales-format";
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
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { TableSkeletonRows, TableEmptyRow } from "@/components/common/table-state";
import { ChevronLeft, ChevronRight } from "lucide-react";

export default function SalesOrdersPage() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const page = Number(searchParams.get("page") ?? "0");
  const [createOpen, setCreateOpen] = React.useState(false);
  const [editOrder, setEditOrder] = React.useState<SalesOrder | null>(null);
  const [deliveryOrder, setDeliveryOrder] = React.useState<SalesOrder | null>(null);
  const [invoiceOrder, setInvoiceOrder] = React.useState<SalesOrder | null>(null);
  const [selected, setSelected] = React.useState<SalesOrder | null>(null);

  const { data, isLoading, isFetching } = useGetSalesOrdersQuery({ page, size: 20, sort: "createdAt,desc" });
  const { data: invoicedOrderIds } = useGetInvoicedOrderIdsQuery();
  const [confirm] = useConfirmSalesOrderMutation();
  const [cancel] = useCancelSalesOrderMutation();
  const [close] = useCloseSalesOrderMutation();

  const handleConfirmOrder = async (id: number) => {
    try {
      await confirm(id).unwrap();
      toast.success("Sales order confirmed successfully");
      if (selected?.id === id) setSelected(null);
    } catch (err) {
      toast.error("Cannot confirm sales order", { description: getApiErrorMessage(err) });
    }
  };

  const handleCancelOrder = async (id: number) => {
    try {
      await cancel({ id, data: { reason: "Cancelled by user" } }).unwrap();
      toast.success("Sales order cancelled");
      if (selected?.id === id) setSelected(null);
    } catch (err) {
      toast.error("Cannot cancel sales order", { description: getApiErrorMessage(err) });
    }
  };

  const handleCloseOrder = async (id: number) => {
    try {
      await close(id).unwrap();
      toast.success("Sales order closed");
      if (selected?.id === id) setSelected(null);
    } catch (err) {
      toast.error("Cannot close sales order", { description: getApiErrorMessage(err) });
    }
  };

  const invoicedSet = React.useMemo(() => new Set(invoicedOrderIds ?? []), [invoicedOrderIds]);

  const orders = data?.content ?? [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 1;
  const safeTotalPages = Math.max(totalPages, 1);

  const fields: DetailField[] = selected
    ? [
        { label: "Customer", value: `${selected.customerName} (${selected.customerCode})` },
        { label: "Order date", value: formatDate(selected.orderDate) },
        { label: "Expected delivery", value: formatDate(selected.expectedDeliveryDate) },
        { label: "Currency", value: selected.currency },
        { label: "Subtotal", value: formatMoney(selected.subtotalAmount, selected.currency) },
        { label: "VAT", value: formatMoney(selected.taxAmount, selected.currency) },
        { label: "Total", value: formatMoney(selected.totalAmount, selected.currency) },
        { label: "Delivered", value: formatMoney(selected.deliveredAmount, selected.currency) },
        { label: "Reference", value: selected.reference },
        { label: "Notes", value: selected.notes, full: true },
      ]
    : [];

  const firstRowOnPage = totalElements === 0 ? 0 : page * 20 + 1;
  const lastRowOnPage = Math.min((page + 1) * 20, totalElements);
  const isFirstPage = page <= 0;
  const isLastPage = page >= safeTotalPages - 1;

  return (
    <div className="space-y-4 p-4">
      {/* Header: no subheading, title + count badge + New Order button */}
      <ListPageHeader
        title="Sales Orders"
        count={totalElements}
        countLabel="Orders"
        actions={
          <Button
            onClick={() => setCreateOpen(true)}
            className="h-10 w-full sm:w-auto whitespace-nowrap"
          >
            <Plus className="mr-1 h-4 w-4" />New Order
          </Button>
        }
      />

      {/* Mobile cards */}
      <div className="md:hidden space-y-3">
        {isLoading || isFetching ? (
          <div className="h-32 flex flex-col items-center justify-center gap-2">
            <TableSkeletonRows columns={2} />
          </div>
        ) : orders.length === 0 ? (
          <div className="h-64 flex flex-col items-center justify-center gap-2">
            <div className="flex size-12 items-center justify-center rounded-full bg-muted">
              <Plus className="size-6 text-muted-foreground" />
            </div>
            <p className="text-base font-semibold text-foreground">No orders yet</p>
            <p className="text-sm text-muted-foreground max-w-sm">
              Commitments to customers start with a sales order.
            </p>
          </div>
        ) : (
          orders.map((o) => (
            <Card
              key={o.id}
              className="rounded-lg border bg-card p-3 space-y-2 hover:bg-muted/40 transition-colors cursor-pointer"
              onClick={() => setSelected(o)}
            >
              <div className="flex items-start justify-between gap-2 min-w-0">
                <span className="font-mono font-medium text-primary text-sm truncate min-w-0">
                  {o.soNumber}
                </span>
                <span className="shrink-0 whitespace-nowrap">
                  <SalesOrderStatusBadge status={o.status} />
                </span>
              </div>
              <div className="flex items-center gap-1 text-sm text-muted-foreground truncate min-w-0">
                <span className="font-medium truncate min-w-0">{o.customerName}</span>
                <span className="text-muted-foreground">·</span>
                <span className="font-mono truncate min-w-0">{o.customerCode}</span>
              </div>
              <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground min-w-0">
                <div className="flex items-center gap-2 min-w-0">
                  <span className="font-medium text-foreground">{formatDate(o.orderDate)}</span>
                </div>
                <span className="font-mono font-semibold tabular-nums min-w-0 text-right">
                  {formatMoney(o.totalAmount, o.currency)}
                </span>
              </div>
            </Card>
          ))
        )}
      </div>

      {/* Desktop table */}
      <div className="hidden md:block overflow-x-auto rounded-xl border border-border bg-card shadow-sm">
        <div className="rounded-md border">
          <Table>
            <TableHeader className="bg-muted/40">
              <TableRow>
                <TableHead>SO #</TableHead>
                <TableHead>Customer</TableHead>
                <TableHead>Date</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Total</TableHead>
                <TableHead className="w-10" />
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading || isFetching ? (
                <TableSkeletonRows columns={6} />
              ) : orders.length === 0 ? (
                <TableEmptyRow columns={6} title="No results" />
              ) : (
                orders.map((o) => (
                  <TableRow
                    key={o.id}
                    className="group transition-colors hover:bg-muted/40 border-b last:border-b-0"
                  >
                    <TableCell className="font-medium">{o.soNumber}</TableCell>
                    <TableCell>{o.customerName}</TableCell>
                    <TableCell>{formatDate(o.orderDate)}</TableCell>
                    <TableCell><SalesOrderStatusBadge status={o.status} /></TableCell>
                    <TableCell className="text-right font-medium tabular-nums">
                      {formatMoney(o.totalAmount, o.currency)}
                    </TableCell>
                    <TableCell>
                      <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                          <Button variant="ghost" size="icon"><MoreVertical className="h-4 w-4" /></Button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end">
                          <DropdownMenuItem onClick={() => setSelected(o)}><Eye className="mr-2 h-4 w-4" />View</DropdownMenuItem>
                          {o.status === "DRAFT" && (
                            <DropdownMenuItem onClick={() => setEditOrder(o)}><Pencil className="mr-2 h-4 w-4" />Edit</DropdownMenuItem>
                          )}
                          {o.status === "DRAFT" && (
                            <DropdownMenuItem onClick={() => handleConfirmOrder(o.id)}>
                              <Check className="mr-2 h-4 w-4 text-emerald-600" />Confirm
                            </DropdownMenuItem>
                          )}
                          {(o.status === "CONFIRMED" || o.status === "PARTIALLY_DELIVERED") && (
                            <>
                              {o.lines.some((l) => l.outstandingQuantity > 0) && (
                                <DropdownMenuItem onClick={() => setDeliveryOrder(o)}>
                                  <Truck className="mr-2 h-4 w-4" />Create Delivery
                                </DropdownMenuItem>
                              )}
                              {!invoicedSet.has(o.id) && (
                                <DropdownMenuItem onClick={() => setInvoiceOrder(o)}>
                                  <Receipt className="mr-2 h-4 w-4" />Create Invoice
                                </DropdownMenuItem>
                              )}
                            </>
                          )}
                          {(o.status === "DRAFT" || o.status === "CONFIRMED") && (
                            <DropdownMenuItem onClick={() => handleCancelOrder(o.id)}>
                              <X className="mr-2 h-4 w-4 text-red-600" />Cancel
                            </DropdownMenuItem>
                          )}
                          {(o.status === "DELIVERED" || o.status === "CONFIRMED") && (
                            <DropdownMenuItem onClick={() => handleCloseOrder(o.id)}>
                              <Lock className="mr-2 h-4 w-4" />Close
                            </DropdownMenuItem>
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

      {/* Clean footer / pagination bar */}
      {totalElements > 0 && (
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 border-t border-border px-3 py-2.5 sm:px-4 text-xs sm:text-sm text-muted-foreground">
          <div className="tabular-nums font-medium text-foreground">
            Showing {firstRowOnPage}–{lastRowOnPage} of {totalElements} orders
          </div>
          <div className="flex items-center justify-between sm:justify-end gap-2">
            <span className="whitespace-nowrap">
              Page {page + 1} of {safeTotalPages}
            </span>
            <div className="flex items-center gap-1">
              <Button
                variant="outline"
                size="icon"
                className="h-8 w-8 rounded-md border flex items-center justify-center disabled:opacity-40"
                onClick={() => (isFirstPage || isFetching ? undefined : router.push(`/sales-orders?page=${page - 1}`))}
                disabled={isFirstPage || isFetching}
                aria-label="Previous page"
              >
                <ChevronLeft className="size-4" />
              </Button>
              <Button
                variant="outline"
                size="icon"
                className="h-8 w-8 rounded-md border flex items-center justify-center disabled:opacity-40"
                onClick={() => (isLastPage || isFetching ? undefined : router.push(`/sales-orders?page=${page + 1}`))}
                disabled={isLastPage || isFetching}
                aria-label="Next page"
              >
                <ChevronRight className="size-4" />
              </Button>
            </div>
          </div>
        </div>
      )}

      <CreateSalesOrderDialog open={createOpen} onOpenChange={setCreateOpen} />
      <EditSalesOrderDialog order={editOrder} open={!!editOrder} onOpenChange={(open) => !open && setEditOrder(null)} />
      <CreateDeliveryDialog
        order={deliveryOrder}
        open={!!deliveryOrder}
        onOpenChange={(open) => !open && setDeliveryOrder(null)}
        onSuccess={() => router.push("/deliveries")}
      />
      <CreateInvoiceDialog
        order={invoiceOrder}
        open={!!invoiceOrder}
        onOpenChange={(open) => !open && setInvoiceOrder(null)}
        onSuccess={() => router.push("/sales-invoices")}
      />
      <SalesDetailsSheet
        open={!!selected}
        onOpenChange={(o) => !o && setSelected(null)}
        title={selected ? `Order ${selected.soNumber}` : ""}
        subtitle={selected ? `${selected.customerName} (${selected.customerCode})` : "Sales order details"}
        badge={selected ? <SalesOrderStatusBadge status={selected.status} /> : null}
        fields={fields}
        lines={selected ? {
          headers: ["#", "Item", "Qty", "Price", "Amount"],
          rows: selected.lines.map((l) => ({
            key: String(l.id),
            cells: [l.lineNumber, `${l.itemCode} — ${l.itemName}`, formatQty(l.quantity), formatMoney(l.unitPrice, selected.currency), formatMoney(l.lineAmount, selected.currency)],
          })),
        } : undefined}
        actions={
          selected ? (
            <>
              {(selected.status === "DRAFT" || selected.status === "CONFIRMED") && (
                <Button
                  variant="outline"
                  className="text-red-600 hover:text-red-700 hover:bg-red-50 h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap border-red-200"
                  onClick={() => handleCancelOrder(selected.id)}
                >
                  <X className="mr-1.5 h-3.5 w-3.5" />Cancel Order
                </Button>
              )}
              <div className="flex items-center gap-2 ml-auto">
                {selected.status === "DRAFT" && (
                  <Button className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap" onClick={() => handleConfirmOrder(selected.id)}>
                    <Check className="mr-1.5 h-3.5 w-3.5" />Confirm Order
                  </Button>
                )}
                {(selected.status === "CONFIRMED" || selected.status === "PARTIALLY_DELIVERED") && (
                  <>
                    <Button
                      variant="outline"
                      className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                      onClick={() => {
                        setDeliveryOrder(selected);
                        setSelected(null);
                      }}
                    >
                      <Truck className="mr-1.5 h-3.5 w-3.5" />Deliver Goods
                    </Button>
                    {!invoicedSet.has(selected.id) && (
                      <Button
                        className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                        onClick={() => {
                          setInvoiceOrder(selected);
                          setSelected(null);
                        }}
                      >
                        <Receipt className="mr-1.5 h-3.5 w-3.5" />Create Invoice
                      </Button>
                    )}
                  </>
                )}
              </div>
            </>
          ) : null
        }
      />
    </div>
  );
}
