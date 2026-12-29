"use client";

import * as React from "react";
import { useSearchParams, useRouter } from "next/navigation";
import {
  MoreVertical,
  Eye,
  Send,
  X,
  Plus,
  Truck,
  Printer,
  FileText,
  ChevronLeft,
  ChevronRight,
} from "lucide-react";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  useGetDeliveriesQuery,
  usePostDeliveryMutation,
  useCancelDeliveryMutation,
  type SalesDelivery,
} from "@/services/sales-delivery.service";
import {
  useGetOpenSalesOrdersQuery,
  useLazyGetSalesOrderQuery,
  type SalesOrder,
} from "@/services/sales-order.service";
import { ListPageHeader } from "@/components/common/list-page-header";
import { DeliveryStatusBadge, SalesOrderStatusBadge } from "@/components/sales/sales-status-badge";
import { SalesDetailsSheet, type DetailField } from "@/components/sales/sales-details-sheet";
import { CreateDeliveryDialog } from "@/components/sales/create-delivery-dialog";
import { CreateInvoiceDialog } from "@/components/sales/create-invoice-dialog";
import { DeliveryChallanViewDialog } from "@/components/sales/delivery-challan-view-dialog";
import { formatDate, formatMoney, formatQty } from "@/lib/sales-format";
import { Button } from "@/components/ui/button";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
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
  DropdownMenuSeparator,
} from "@/components/ui/dropdown-menu";
import { TableSkeletonRows, TableEmptyRow } from "@/components/common/table-state";

export default function DeliveriesPage() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const page = Number(searchParams.get("page") ?? "0");
  const [activeTab, setActiveTab] = React.useState<"deliveries" | "pending">("deliveries");
  const [selected, setSelected] = React.useState<SalesDelivery | null>(null);
  const [createOpen, setCreateOpen] = React.useState(false);
  const [selectedOrder, setSelectedOrder] = React.useState<SalesOrder | null>(null);

  // Challan & Invoicing shortcuts
  const [challanDelivery, setChallanDelivery] = React.useState<SalesDelivery | null>(null);
  const [invoiceOrder, setInvoiceOrder] = React.useState<SalesOrder | null>(null);
  const [invoiceOpen, setInvoiceOpen] = React.useState(false);

  const { data, isLoading, isFetching } = useGetDeliveriesQuery({ page, size: 20, sort: "createdAt,desc" });
  const { data: openOrders, isLoading: ordersLoading } = useGetOpenSalesOrdersQuery();
  const [getOrderTrigger] = useLazyGetSalesOrderQuery();
  const [post] = usePostDeliveryMutation();
  const [cancel] = useCancelDeliveryMutation();

  const handlePostDelivery = async (id: number) => {
    try {
      await post(id).unwrap();
      toast.success("Delivery posted: Stock relieved from warehouse");
      if (selected?.id === id) setSelected(null);
    } catch (err) {
      toast.error("Cannot post delivery", { description: getApiErrorMessage(err) });
    }
  };

  const handleCancelDelivery = async (id: number) => {
    try {
      await cancel({ id, data: { reason: "Cancelled by user" } }).unwrap();
      toast.success("Delivery cancelled: Stock movement reversed");
      if (selected?.id === id) setSelected(null);
    } catch (err) {
      toast.error("Cannot cancel delivery", { description: getApiErrorMessage(err) });
    }
  };

  const rows = data?.content ?? [];
  const pendingOrders = React.useMemo(() => {
    return (openOrders ?? []).filter((o) => o.lines.some((l) => l.outstandingQuantity > 0));
  }, [openOrders]);

  const totalElements = activeTab === "deliveries" ? data?.totalElements ?? 0 : pendingOrders.length;
  const totalPages = activeTab === "deliveries" ? data?.totalPages ?? 1 : 1;
  const safeTotalPages = Math.max(totalPages, 1);

  const handleCreateInvoiceFromDelivery = async (delivery: SalesDelivery) => {
    try {
      const res = await getOrderTrigger(delivery.salesOrderId).unwrap();
      setInvoiceOrder(res);
      setInvoiceOpen(true);
    } catch (e) {
      console.error("Failed to fetch order for invoice", e);
    }
  };

  const fields: DetailField[] = selected
    ? [
        { label: "Sales order", value: selected.soNumber },
        { label: "Customer", value: `${selected.customerName} (${selected.customerCode})` },
        { label: "Warehouse", value: selected.warehouseName ?? selected.warehouseId },
        { label: "Delivery date", value: formatDate(selected.deliveryDate) },
        {
          label: "Inventory impact",
          value:
            selected.status === "POSTED"
              ? "Physical stock deducted from warehouse ledger"
              : selected.status === "CANCELLED"
                ? "Cancelled (Stock returned)"
                : "Draft (Stock not yet issued)",
        },
        {
          label: "Next action",
          value:
            selected.status === "POSTED"
              ? "Print Delivery Challan (ढुवानी चलानी) for driver & Create Tax Invoice (कर बीजक) for customer billing."
              : selected.status === "DRAFT"
                ? "Click 'Post (issue stock)' once items are dispatched from warehouse."
                : "No further action needed.",
          full: true,
        },
        { label: "Notes", value: selected.notes, full: true },
      ]
    : [];

  const firstRowOnPage = totalElements === 0 ? 0 : page * 20 + 1;
  const lastRowOnPage = Math.min((page + 1) * 20, totalElements);
  const isFirstPage = page <= 0;
  const isLastPage = page >= safeTotalPages - 1;

  return (
    <div className="space-y-4 p-4">
      {/* Header: no subheading, title + count badge + New Delivery button */}
      <ListPageHeader
        title="Deliveries"
        count={totalElements}
        countLabel={activeTab === "deliveries" ? "Deliveries" : "Pending Orders"}
        actions={
          <Button
            onClick={() => { setSelectedOrder(null); setCreateOpen(true); }}
            className="h-10 w-full sm:w-auto whitespace-nowrap"
          >
            <Plus className="mr-1 h-4 w-4" />New Delivery
          </Button>
        }
      />

      {/* Tabs */}
      <div className="flex items-center justify-between">
        <Tabs value={activeTab} onValueChange={(v) => setActiveTab(v as "deliveries" | "pending")}>
          <TabsList>
            <TabsTrigger value="deliveries">
              All Deliveries ({activeTab === "deliveries" ? data?.totalElements ?? 0 : pendingOrders.length})
            </TabsTrigger>
            <TabsTrigger value="pending" className="flex items-center gap-1.5 whitespace-nowrap">
              <Truck className="h-3.5 w-3.5" />
              Orders Ready for Delivery ({pendingOrders.length})
            </TabsTrigger>
          </TabsList>
        </Tabs>
      </div>

      {activeTab === "deliveries" ? (
        <>
          {/* Mobile cards */}
          <div className="md:hidden space-y-3">
            {isLoading || isFetching ? (
              <div className="h-32 flex flex-col items-center justify-center gap-2">
                <TableSkeletonRows columns={2} />
              </div>
            ) : rows.length === 0 ? (
              <div className="h-64 flex flex-col items-center justify-center gap-2">
                <div className="flex size-12 items-center justify-center rounded-full bg-muted">
                  <Truck className="size-6 text-muted-foreground" />
                </div>
                <p className="text-base font-semibold text-foreground">No deliveries yet</p>
                <p className="text-sm text-muted-foreground max-w-sm">
                  {pendingOrders.length > 0
                    ? `You have ${pendingOrders.length} confirmed order(s) waiting for delivery. Click 'Orders Ready for Delivery' tab or 'New Delivery' to record a dispatch.`
                    : "Confirmed sales orders appear here once dispatches are recorded."}
                </p>
              </div>
            ) : (
              rows.map((d) => (
                <Card
                  key={d.id}
                  className="rounded-lg border bg-card p-3 space-y-2 hover:bg-muted/40 transition-colors cursor-pointer"
                  onClick={() => setSelected(d)}
                >
                  <div className="flex items-start justify-between gap-2 min-w-0">
                    <span className="font-mono font-medium text-primary text-sm truncate min-w-0">
                      {d.deliveryNumber}
                    </span>
                    <span className="shrink-0 whitespace-nowrap">
                      <DeliveryStatusBadge status={d.status} />
                    </span>
                  </div>
                  <div className="flex items-center gap-1 text-sm text-muted-foreground truncate min-w-0">
                    <span className="font-medium truncate min-w-0">{d.soNumber}</span>
                    <span className="text-muted-foreground">·</span>
                    <span className="font-medium truncate min-w-0">{d.customerName}</span>
                  </div>
                  <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground min-w-0">
                    <div className="flex items-center gap-2 min-w-0">
                      <span className="font-medium text-foreground">{formatDate(d.deliveryDate)}</span>
                    </div>
                    <span className="font-mono font-semibold tabular-nums min-w-0 text-right">
                      —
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
                    <TableHead>Delivery #</TableHead>
                    <TableHead>Sales order</TableHead>
                    <TableHead>Customer</TableHead>
                    <TableHead>Date</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="w-10" />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {isLoading || isFetching ? (
                    <TableSkeletonRows columns={6} />
                  ) : rows.length === 0 ? (
                    <TableEmptyRow
                      columns={6}
                      title="No deliveries yet"
                      description={
                        pendingOrders.length > 0
                          ? `You have ${pendingOrders.length} confirmed order(s) waiting for delivery. Click 'Orders Ready for Delivery' tab or 'New Delivery' to record a dispatch.`
                          : "Confirmed sales orders appear here once dispatches are recorded."
                      }
                    />
                  ) : (
                    rows.map((d) => (
                      <TableRow
                        key={d.id}
                        className="group transition-colors hover:bg-muted/40 border-b last:border-b-0"
                      >
                        <TableCell className="font-medium">{d.deliveryNumber}</TableCell>
                        <TableCell>{d.soNumber}</TableCell>
                        <TableCell>{d.customerName}</TableCell>
                        <TableCell>{formatDate(d.deliveryDate)}</TableCell>
                        <TableCell><DeliveryStatusBadge status={d.status} /></TableCell>
                        <TableCell>
                          <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                              <Button variant="ghost" size="icon"><MoreVertical className="h-4 w-4" /></Button>
                            </DropdownMenuTrigger>
                            <DropdownMenuContent align="end">
                              <DropdownMenuItem onClick={() => setSelected(d)}>
                                <Eye className="mr-2 h-4 w-4" />View Details
                              </DropdownMenuItem>
                              {d.status === "POSTED" && (
                                <>
                                  <DropdownMenuItem onClick={() => setChallanDelivery(d)}>
                                    <Printer className="mr-2 h-4 w-4 text-primary" />Print Challan (चलानी)
                                  </DropdownMenuItem>
                                  <DropdownMenuItem onClick={() => handleCreateInvoiceFromDelivery(d)}>
                                    <FileText className="mr-2 h-4 w-4 text-emerald-600" />Create Tax Invoice (बीजक)
                                  </DropdownMenuItem>
                                  <DropdownMenuSeparator />
                                  <DropdownMenuItem
                                    className="text-red-600"
                                    onClick={() => handleCancelDelivery(d.id)}
                                  >
                                    <X className="mr-2 h-4 w-4" />Cancel Delivery
                                  </DropdownMenuItem>
                                </>
                              )}
                              {d.status === "DRAFT" && (
                                <DropdownMenuItem onClick={() => handlePostDelivery(d.id)}>
                                  <Send className="mr-2 h-4 w-4 text-emerald-600" />Post (issue stock)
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
        </>
      ) : (
        <div className="rounded-md border">
          <Table>
            <TableHeader className="bg-muted/40">
              <TableRow>
                <TableHead>SO #</TableHead>
                <TableHead>Customer</TableHead>
                <TableHead>Order Date</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Total Order</TableHead>
                <TableHead className="text-right">Delivered Value</TableHead>
                <TableHead className="text-right">Action</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {ordersLoading ? (
                <TableSkeletonRows columns={7} />
              ) : pendingOrders.length === 0 ? (
                <TableEmptyRow
                  columns={7}
                  title="No orders awaiting delivery"
                  description="When sales orders are confirmed, they will show up here ready for warehouse fulfillment."
                />
              ) : (
                pendingOrders.map((o) => (
                  <TableRow key={o.id}>
                    <TableCell className="font-medium">{o.soNumber}</TableCell>
                    <TableCell>{o.customerName} ({o.customerCode})</TableCell>
                    <TableCell>{formatDate(o.orderDate)}</TableCell>
                    <TableCell><SalesOrderStatusBadge status={o.status} /></TableCell>
                    <TableCell className="text-right font-medium tabular-nums">
                      {formatMoney(o.totalAmount, o.currency)}
                    </TableCell>
                    <TableCell className="text-right text-muted-foreground tabular-nums">
                      {formatMoney(o.deliveredAmount, o.currency)}
                    </TableCell>
                    <TableCell className="text-right">
                      <Button
                        size="sm"
                        onClick={() => {
                          setSelectedOrder(o);
                          setCreateOpen(true);
                        }}
                      >
                        <Truck className="mr-1.5 h-3.5 w-3.5" />Deliver Goods
                      </Button>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </div>
      )}

      {/* Clean footer / pagination bar */}
      {totalElements > 0 && (
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 border-t border-border px-3 py-2.5 sm:px-4 text-xs sm:text-sm text-muted-foreground">
          <div className="tabular-nums font-medium text-foreground">
            Showing {firstRowOnPage}–{lastRowOnPage} of {totalElements} {activeTab === "deliveries" ? "deliveries" : "pending orders"}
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
                onClick={() => (isFirstPage || isFetching ? undefined : router.push(`/deliveries?page=${page - 1}`))}
                disabled={isFirstPage || isFetching}
                aria-label="Previous page"
              >
                <ChevronLeft className="size-4" />
              </Button>
              <Button
                variant="outline"
                size="icon"
                className="h-8 w-8 rounded-md border flex items-center justify-center disabled:opacity-40"
                onClick={() => (isLastPage || isFetching ? undefined : router.push(`/deliveries?page=${page + 1}`))}
                disabled={isLastPage || isFetching}
                aria-label="Next page"
              >
                <ChevronRight className="size-4" />
              </Button>
            </div>
          </div>
        </div>
      )}

      <CreateDeliveryDialog
        order={selectedOrder}
        open={createOpen}
        onOpenChange={(open) => {
          setCreateOpen(open);
          if (!open) setSelectedOrder(null);
        }}
        onSuccess={() => setActiveTab("deliveries")}
      />

      <DeliveryChallanViewDialog
        delivery={challanDelivery}
        open={!!challanDelivery}
        onOpenChange={(o) => !o && setChallanDelivery(null)}
      />

      <CreateInvoiceDialog
        order={invoiceOrder}
        open={invoiceOpen}
        onOpenChange={(o) => {
          setInvoiceOpen(o);
          if (!o) setInvoiceOrder(null);
        }}
        onSuccess={() => router.push("/sales-invoices")}
      />

      <SalesDetailsSheet
        open={!!selected}
        onOpenChange={(o) => !o && setSelected(null)}
        title={selected ? `Delivery ${selected.deliveryNumber}` : ""}
        subtitle={selected ? `${selected.customerName} (${selected.customerCode})` : "Goods issue"}
        badge={selected ? <DeliveryStatusBadge status={selected.status} /> : null}
        fields={fields}
        lines={selected ? {
          headers: ["Item", "Qty"],
          rows: selected.lines.map((l) => ({ key: String(l.id), cells: [`${l.itemCode} — ${l.itemName}`, formatQty(l.quantity)] })),
        } : undefined}
        actions={
          selected ? (
            <>
              {selected.status === "POSTED" ? (
                <>
                  <Button
                    variant="outline"
                    className="text-red-600 hover:text-red-700 hover:bg-red-50 h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap border-red-200"
                    onClick={() => handleCancelDelivery(selected.id)}
                  >
                    <X className="mr-1.5 h-3.5 w-3.5" />Cancel Delivery
                  </Button>
                  <Button
                    variant="outline"
                    className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                    onClick={() => setChallanDelivery(selected)}
                  >
                    <Printer className="mr-1.5 h-3.5 w-3.5" />Print Challan
                  </Button>
                  <Button
                    className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                    onClick={() => handleCreateInvoiceFromDelivery(selected)}
                  >
                    <FileText className="mr-1.5 h-3.5 w-3.5" />Create Tax Invoice
                  </Button>
                </>
              ) : selected.status === "DRAFT" ? (
                <Button
                  className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap"
                  onClick={() => handlePostDelivery(selected.id)}
                >
                  <Send className="mr-1.5 h-3.5 w-3.5" />Post Delivery (Issue Stock)
                </Button>
              ) : null}
            </>
          ) : undefined
        }
      />
    </div>
  );
}
