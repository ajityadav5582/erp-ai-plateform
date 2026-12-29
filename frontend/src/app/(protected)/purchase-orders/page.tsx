"use client";

import { Suspense, useEffect, useMemo, useState } from "react";
import dynamic from "next/dynamic";
import Link from "next/link";
import {
  Eye,
  MoreVertical,
  PackageCheck,
  PackageOpen,
  Plus,
  Search,
  ShoppingCart,
  Truck,
  ChevronLeft,
  ChevronRight,
} from "lucide-react";
import { useSearchParams } from "next/navigation";
import {
  useGetRequisitionsQuery,
  type RequisitionListResponse,
} from "@/services/purchase-requisition.service";
import {
  useGetPurchaseOrdersQuery,
  type GetPurchaseOrdersParams,
  type PurchaseOrder,
  type PurchaseOrderStatus,
} from "@/services/purchase-order.service";
import { RequisitionStatusBadge } from "@/components/requisitions/requisition-status-badge";
import { PurchaseOrderStatusBadge } from "@/components/procurement/procurement-status-badge";
import { ListPageHeader } from "@/components/common/list-page-header";
import { ListToolbar } from "@/components/common/list-toolbar";
import { PageLoader } from "@/components/common/page-loading";
import { ScopeTabs } from "@/components/common/scope-tabs";
import {
  TableEmptyRow,
  TableErrorRow,
  TableSkeletonRows,
} from "@/components/common/table-state";
import { formatMoney, formatDate } from "@/lib/procurement-format";
import { cn } from "@/lib/utils";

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
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";

/**
 * These three weigh ~44 kB of JS combined and stay closed for the whole time
 * this list is on screen. Code-splitting them keeps them out of the initial
 * payload, so the order list becomes interactive without parsing them.
 * `loading: () => null` matches the closed state, so opening one causes no
 * layout shift.
 */
const ConvertToPurchaseOrderDialog = dynamic(
  () =>
    import("@/components/procurement/convert-to-purchase-order-dialog").then(
      (mod) => ({ default: mod.ConvertToPurchaseOrderDialog })
    ),
  { ssr: false, loading: () => null }
);

const PurchaseOrderDetailsSheet = dynamic(
  () =>
    import("@/components/procurement/purchase-order-details-sheet").then((mod) => ({
      default: mod.PurchaseOrderDetailsSheet,
    })),
  { ssr: false, loading: () => null }
);

const RecordGoodsReceiptDialog = dynamic(
  () =>
    import("@/components/procurement/record-goods-receipt-dialog").then((mod) => ({
      default: mod.RecordGoodsReceiptDialog,
    })),
  { ssr: false, loading: () => null }
);

const CreateDirectPurchaseOrderDialog = dynamic(
  () =>
    import("@/components/procurement/create-direct-purchase-order-dialog").then(
      (mod) => ({ default: mod.CreateDirectPurchaseOrderDialog })
    ),
  { ssr: false, loading: () => null }
);

/**
 * Statuses in which a delivery can no longer be booked against the order. Offering
 * "record receipt" on a closed or cancelled order would only produce a rejection
 * from the server after the operator has already typed the delivery out.
 */
const RECEIPT_BLOCKED_STATUSES: PurchaseOrderStatus[] = ["DRAFT", "SUBMITTED", "REJECTED", "CANCELLED", "CLOSED", "RECEIVED"];

type OrderScope = "orders" | "awaiting";

/**
 * Purchase orders: the order book, and the approved requisitions waiting to become one.
 *
 * Two queues, because a buyer does two different jobs here:
 *
 * 1. **Orders** - every order the company has issued, paged from `GET /purchase-orders`.
 *    This is the screen people actually spend their day on: what did we commit to
 *    suppliers, what has arrived, and what is still owed.
 * 2. **Awaiting an order** - approved requisitions not yet converted. This is the work
 *    queue: an order takes its item, quantity, price and tax from the requisition, so
 *    raising one is a single step.
 *
 * They were two stacked tables and are now two scopes on one table, matching how
 * requisitions and invoices already switch between queues. Both queues answer "what
 * should I do next", and stacking them meant the page grew without bound while the
 * second table sat below the fold on every screen short of a large monitor.
 *
 * **Why search filters what is loaded rather than asking the server.** The backend
 * `Pageable` binder only reads `page`, `size` and `sort`, so a `search` parameter would
 * be accepted and silently dropped - the same trap that made the supplier picker appear
 * broken earlier. Filtering the current page client-side is honest about what it covers,
 * and the toolbar says how many rows are hidden.
 */
export default function PurchaseOrdersPage() {
  // `useSearchParams` opts a route out of static prerendering, so the reading part of
  // this page sits behind a Suspense boundary with a matching fallback. Without it the
  // production build fails on a route that otherwise renders fine.
  return (
    <Suspense fallback={<PurchaseOrdersFallback />}>
      <PurchaseOrdersView />
    </Suspense>
  );
}

function PurchaseOrdersFallback() {
  return <PageLoader showTabs columns={7} label="Loading purchase orders…" />;
}

function PurchaseOrdersView() {
  const searchParams = useSearchParams();

  const [scope, setScope] = useState<OrderScope>("orders");
  const [page, setPage] = useState(0);
  const [pageSize] = useState(10);
  const [searchTerm, setSearchTerm] = useState("");

  const [convertTarget, setConvertTarget] =
    useState<RequisitionListResponse | null>(null);
  const [detailsId, setDetailsId] = useState<number | null>(null);
  const [isDirectOrderOpen, setIsDirectOrderOpen] = useState(false);
  /** The order a delivery is being recorded against. */
  const [recordOrder, setRecordOrder] = useState<PurchaseOrder | null>(null);

  /** Check if URL requests opening the direct PO creator */
  const actionParam = searchParams.get("action");
  useEffect(() => {
    if (actionParam === "new-direct" || actionParam === "new") {
      setIsDirectOrderOpen(true);
    }
  }, [actionParam]);

  /**
   * Opens an order passed in the URL.
   *
   * The goods receipts screen links here as `/purchase-orders?id=42`, because an order
   * can only be fetched by its numeric id and the receipt screen has nothing else to go
   * on. Honouring that link is what makes "record a delivery" reachable from the screen
   * an operator lands on first. A non-numeric or absent id is ignored rather than
   * treated as an error, so an ordinary visit to `/purchase-orders` still works.
   */
  const linkedOrderId = searchParams.get("id");
  useEffect(() => {
    if (linkedOrderId && /^\d+$/.test(linkedOrderId)) {
      setDetailsId(Number(linkedOrderId));
    }
  }, [linkedOrderId]);

  const orderParams = useMemo<GetPurchaseOrdersParams>(
    () => ({ page, size: pageSize, sort: "orderDate,desc" }),
    [page, pageSize]
  );

  const {
    data: orderData,
    isLoading: ordersLoading,
    isFetching: ordersFetching,
    isError: ordersError,
    refetch: refetchOrders,
  } = useGetPurchaseOrdersQuery(orderParams, { skip: scope !== "orders" });

  const requisitionParams = useMemo(
    () => ({
      page,
      size: pageSize,
      sort: "requestDate,desc",
      status: "APPROVED" as const,
    }),
    [page, pageSize]
  );

  const {
    data: requisitionData,
    isLoading: requisitionsLoading,
    isFetching: requisitionsFetching,
    isError: requisitionsError,
    refetch: refetchRequisitions,
  } = useGetRequisitionsQuery(requisitionParams, { skip: scope !== "awaiting" });

  // Memoised because `?? []` builds a fresh array on every render, which would make the
  // filtering useMemo below recompute on every render for no reason.
  const orders = useMemo(() => orderData?.content ?? [], [orderData]);
  const requisitions = useMemo(
    () => requisitionData?.content ?? [],
    [requisitionData]
  );

  const normalizedTerm = searchTerm.trim().toLowerCase();

  const visibleOrders = useMemo(() => {
    if (!normalizedTerm) return orders;
    return orders.filter(
      (order) =>
        order.poNumber.toLowerCase().includes(normalizedTerm) ||
        order.supplierName.toLowerCase().includes(normalizedTerm) ||
        order.supplierCode.toLowerCase().includes(normalizedTerm)
    );
  }, [orders, normalizedTerm]);

  const visibleRequisitions = useMemo(() => {
    if (!normalizedTerm) return requisitions;
    return requisitions.filter((requisition) =>
      requisition.prNumber.toLowerCase().includes(normalizedTerm)
    );
  }, [requisitions, normalizedTerm]);

  const isAwaiting = scope === "awaiting";
  const rows = isAwaiting ? visibleRequisitions : visibleOrders;
  const loadedRows = isAwaiting ? requisitions : orders;
  const activeData = isAwaiting ? requisitionData : orderData;
  const isLoading = isAwaiting ? requisitionsLoading : ordersLoading;
  const isFetching = isAwaiting ? requisitionsFetching : ordersFetching;
  const isError = isAwaiting ? requisitionsError : ordersError;

  const totalElements = activeData?.totalElements ?? 0;
  const firstRowOnPage = totalElements === 0 ? 0 : page * pageSize + 1;
  const lastRowOnPage = Math.min((page + 1) * pageSize, totalElements);
  const safeTotalPages = Math.max(activeData?.totalPages ?? 1, 1);
  const isFirstPage = page <= 0;
  const isLastPage = page >= safeTotalPages - 1;

  const handleConverted = (order: PurchaseOrder) => {
    // Open the new draft straight away: the buyer has just committed spend and needs
    // to see what was actually created, especially since only they chose the supplier.
    setDetailsId(order.id);
  };

  const handleScopeChange = (next: string) => {
    setScope(next as OrderScope);
    // The two queues page independently, so a page index that was valid for the queue
    // being left is meaningless - and often out of range - for the one being opened.
    setPage(0);
  };

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Purchase Orders"
        count={orderData?.totalElements ?? 0}
        countLabel="orders"
        actions={
          <Button
            onClick={() => setIsDirectOrderOpen(true)}
            size="sm"
            className="gap-1.5 text-xs font-semibold shadow-sm h-10 w-full sm:w-auto whitespace-nowrap"
          >
            <Plus className="size-3.5" />
            <span>Direct Purchase Order</span>
          </Button>
        }
      />

      {/* KPI Stats Cards - Interactive & Linkable */}
      <div className="grid grid-cols-2 gap-3.5 sm:grid-cols-2 lg:grid-cols-4">
        <button
          type="button"
          onClick={() => handleScopeChange("orders")}
          className={cn(
            "group flex flex-col justify-between rounded-xl border p-4 text-left shadow-sm transition-all hover:-translate-y-0.5 hover:shadow-md cursor-pointer",
            scope === "orders" ? "border-primary/50 bg-primary/5 ring-1 ring-primary/20" : "border-border bg-card hover:border-border/80"
          )}
        >
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">Total Orders</span>
            <div className="flex size-8 items-center justify-center rounded-lg bg-primary/10 text-primary transition-colors group-hover:bg-primary/20">
              <ShoppingCart className="size-4" />
            </div>
          </div>
          <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">{orderData?.totalElements ?? 0}</div>
          <p className="mt-1 flex items-center justify-between text-xs text-muted-foreground">
            <span>Committed spend</span>
            <span className="text-[11px] font-medium text-primary opacity-0 transition-opacity group-hover:opacity-100">View orders →</span>
          </p>
        </button>

        <button
          type="button"
          onClick={() => handleScopeChange("awaiting")}
          className={cn(
            "group flex flex-col justify-between rounded-xl border p-4 text-left shadow-sm transition-all hover:-translate-y-0.5 hover:shadow-md cursor-pointer",
            scope === "awaiting" ? "border-amber-500/50 bg-amber-500/5 ring-1 ring-amber-500/20" : "border-border bg-card hover:border-amber-500/40"
          )}
        >
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">Awaiting PO Issue</span>
            <div className="flex size-8 items-center justify-center rounded-lg bg-amber-500/10 text-amber-600 dark:text-amber-400 transition-colors group-hover:bg-amber-500/20">
              <PackageCheck className="size-4" />
            </div>
          </div>
          <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">{requisitionData?.totalElements ?? 0}</div>
          <p className="mt-1 flex items-center justify-between text-xs text-muted-foreground">
            <span>Approved requisitions</span>
            <span className="text-[11px] font-medium text-amber-600 dark:text-amber-400 opacity-0 transition-opacity group-hover:opacity-100">Raise orders →</span>
          </p>
        </button>

        <Link
          href="/goods-receipts"
          className="group flex flex-col justify-between rounded-xl border border-border bg-card p-4 text-left shadow-sm transition-all hover:-translate-y-0.5 hover:border-teal-500/40 hover:shadow-md cursor-pointer"
        >
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">Goods Receipts</span>
            <div className="flex size-8 items-center justify-center rounded-lg bg-teal-500/10 text-teal-600 dark:text-teal-400 transition-colors group-hover:bg-teal-500/20">
              <Truck className="size-4" />
            </div>
          </div>
          <div className="mt-2 text-2xl font-bold tracking-tight text-foreground">
            {(orderData?.content ?? []).filter((o) => o.status === "RECEIVED" || o.status === "PARTIALLY_RECEIVED").length}
          </div>
          <p className="mt-1 flex items-center justify-between text-xs text-muted-foreground">
            <span>Delivered consignments</span>
            <span className="text-[11px] font-medium text-teal-600 dark:text-teal-400 opacity-0 transition-opacity group-hover:opacity-100">View receipts →</span>
          </p>
        </Link>

        <Link
          href="/procurement"
          className="group flex flex-col justify-between rounded-xl border border-border bg-card p-4 text-left shadow-sm transition-all hover:-translate-y-0.5 hover:border-sky-500/40 hover:shadow-md cursor-pointer"
        >
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">Committed Value</span>
            <div className="flex size-8 items-center justify-center rounded-lg bg-sky-500/10 text-sky-600 dark:text-sky-400 transition-colors group-hover:bg-sky-500/20">
              <ShoppingCart className="size-4" />
            </div>
          </div>
          <div className="mt-2 truncate text-xl font-bold tracking-tight text-foreground sm:text-2xl">
            {formatMoney((orderData?.content ?? []).reduce((sum, o) => sum + Number(o.totalAmount || 0), 0), (orderData?.content ?? [])[0]?.currency ?? "NPR")}
          </div>
          <p className="mt-1 flex items-center justify-between text-xs text-muted-foreground">
            <span>Across issued orders</span>
            <span className="text-[11px] font-medium text-sky-600 dark:text-sky-400 opacity-0 transition-opacity group-hover:opacity-100">Overview →</span>
          </p>
        </Link>
      </div>

      <ScopeTabs
        ariaLabel="Order scope"
        value={scope}
        onValueChange={handleScopeChange}
        tabs={[
          {
            value: "orders",
            label: "Orders",
            icon: ShoppingCart,
            hint: "Every order this company has issued.",
          },
          {
            value: "awaiting",
            label: "Awaiting an order",
            icon: PackageCheck,
            hint:
              "Approved requisitions that have not been converted to an order yet.",
            badge: requisitionData?.totalElements,
          },
        ]}
      />

      <ListToolbar
        searchValue={searchTerm}
        onSearchChange={setSearchTerm}
        searchPlaceholder={
          isAwaiting
            ? "Filter requisitions by number on this page..."
            : "Filter orders by number or supplier on this page..."
        }
        isFetching={ordersFetching || requisitionsFetching}
        onRefresh={() => {
          refetchOrders();
          refetchRequisitions();
        }}
      />

      {normalizedTerm && (
        <p className="-mt-3 text-sm text-muted-foreground">
          Showing {rows.length} of {loadedRows.length}{" "}
          {isAwaiting ? "requisition" : "order"}
          {loadedRows.length === 1 ? "" : "s"} on this page.
          {rows.length === 0 && " No match on this page - try another page or clear the filter."}
        </p>
      )}

      {/* Mobile cards */}
      <div className="md:hidden space-y-3">
        {isLoading ? (
          <div className="h-32 flex flex-col items-center justify-center gap-2">
            <TableSkeletonRows columns={2} />
          </div>
        ) : rows.length === 0 ? (
          <div className="h-64 flex flex-col items-center justify-center gap-2">
            <div className="flex size-12 items-center justify-center rounded-full bg-muted">
              {isAwaiting ? (
                <PackageCheck className="size-6 text-muted-foreground" />
              ) : (
                <ShoppingCart className="size-6 text-muted-foreground" />
              )}
            </div>
            <p className="text-base font-semibold text-foreground">
              {isAwaiting ? "No approved requisitions waiting" : "No purchase orders yet"}
            </p>
            <p className="text-sm text-muted-foreground max-w-sm">
              {normalizedTerm ? "No matches on this page." : isAwaiting ? "When a requisition is approved it appears here, ready to be turned into a purchase order." : "Once an approved requisition is converted into an order, it appears here."}
            </p>
          </div>
        ) : (
          rows.map((row) => {
            const isReq = "prNumber" in row;
            return (
              <Card
                key={row.id}
                className="rounded-lg border bg-card p-3 space-y-2 hover:bg-muted/40 transition-colors cursor-pointer"
                onClick={() => setDetailsId(row.id)}
              >
                <div className="flex items-start justify-between gap-2 min-w-0">
                  <div className="min-w-0">
                    <span className="font-mono font-medium text-primary text-sm truncate min-w-0">
                      {isReq ? row.prNumber : row.poNumber}
                    </span>
                    {isReq ? (
                      <p className="text-xs text-muted-foreground truncate min-w-0">
                        Priority: {row.priority.toLowerCase()}
                      </p>
                    ) : (
                      <p className="text-xs text-muted-foreground truncate min-w-0">
                        {row.lines.length} line{row.lines.length === 1 ? "" : "s"}
                      </p>
                    )}
                  </div>
                  <span className="shrink-0 whitespace-nowrap">
                    {isReq ? (
                      <RequisitionStatusBadge status={row.status} />
                    ) : (
                      <PurchaseOrderStatusBadge status={row.status} />
                    )}
                  </span>
                </div>
                <div className="flex items-center gap-1 text-sm text-muted-foreground truncate min-w-0">
                  <span className="font-medium truncate min-w-0">
                    {isReq ? `Priority: ${row.priority}` : row.supplierName}
                  </span>
                </div>
                <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground min-w-0">
                  <div className="flex items-center gap-2 min-w-0">
                    {isReq ? (
                      <>
                        <span className="font-medium text-foreground">
                          {formatDate(row.requestDate)}
                        </span>
                        <span className="text-muted-foreground">·</span>
                        <span className="text-muted-foreground">
                          {row.requiredByDate
                            ? formatDate(row.requiredByDate)
                            : "—"}
                        </span>
                      </>
                    ) : (
                      formatDate(row.orderDate)
                    )}
                  </div>
                  <span className="font-mono font-semibold tabular-nums min-w-0 text-right">
                    {formatMoney(
                      isReq
                        ? row.approvedTotalAmount
                        : row.totalAmount,
                      row.currency,
                    )}
                  </span>
                </div>
              </Card>
            );
          })
        )}
      </div>

      {/* Desktop table */}
      <div className="hidden md:block overflow-x-auto rounded-xl border border-border bg-card shadow-sm">
        <div className="rounded-md border">
          <Table>
            <TableHeader className="bg-muted/40">
              {isAwaiting ? (
                <TableRow>
                  <TableHead>Requisition</TableHead>
                  <TableHead>Requested</TableHead>
                  <TableHead>Needed by</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Approved value</TableHead>
                  <TableHead className="text-right">Actions</TableHead>
                </TableRow>
              ) : (
                <TableRow>
                  <TableHead>Order</TableHead>
                  <TableHead>Supplier</TableHead>
                  <TableHead>Order date</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Total</TableHead>
                  <TableHead className="text-right">Outstanding</TableHead>
                  <TableHead className="text-right">Actions</TableHead>
                </TableRow>
              )}
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableSkeletonRows columns={isAwaiting ? 6 : 7} />
              ) : isError ? (
                <TableErrorRow
                  columns={isAwaiting ? 6 : 7}
                  title={isAwaiting ? "Could not load requisitions" : "Could not load orders"}
                  description={
                    isAwaiting
                      ? "The approved requisition list could not be loaded."
                      : "The order list could not be loaded. Check your connection and try again."
                  }
                  onRetry={isAwaiting ? refetchRequisitions : refetchOrders}
                />
              ) : loadedRows.length === 0 ? (
                isAwaiting ? (
                  <TableEmptyRow
                    icon={PackageCheck}
                    title="No approved requisitions waiting"
                    description="When a requisition is approved it appears here, ready to be turned into a purchase order."
                    columns={6}
                  />
                ) : (
                  <TableEmptyRow
                    icon={ShoppingCart}
                    title="No purchase orders yet"
                    description="Once an approved requisition is converted into an order, it appears here with its supplier, value and delivery progress."
                    columns={7}
                  />
                )
              ) : rows.length === 0 ? (
                <TableEmptyRow
                  icon={Search}
                  title={isAwaiting ? "No requisition matches" : "No order matches that search"}
                  description="Nothing on this page matches. Try a different term, clear the filter, or look at another page."
                  columns={isAwaiting ? 6 : 7}
                  action={
                    <Button variant="link" size="sm" onClick={() => setSearchTerm("")}>
                      Clear search
                    </Button>
                  }
                />
              ) : isAwaiting ? (
                visibleRequisitions.map((requisition) => (
                  <TableRow
                    key={requisition.id}
                    className="group transition-colors hover:bg-muted/40 border-b last:border-b-0"
                  >
                    <TableCell>
                      <button
                        type="button"
                        onClick={() => setDetailsId(requisition.id)}
                        className="font-mono text-sm font-medium text-foreground underline-offset-4 hover:underline"
                      >
                        {requisition.prNumber}
                      </button>
                      <p className="text-xs text-muted-foreground">
                        Priority: {requisition.priority.toLowerCase()}
                      </p>
                    </TableCell>
                    <TableCell className="text-sm text-muted-foreground">
                      {formatDate(requisition.requestDate)}
                    </TableCell>
                    <TableCell className="text-sm text-muted-foreground">
                      {formatDate(requisition.requiredByDate)}
                    </TableCell>
                    <TableCell>
                      <RequisitionStatusBadge status={requisition.status} />
                    </TableCell>
                    <TableCell className="text-right text-sm font-medium text-foreground tabular-nums">
                      {formatMoney(requisition.approvedTotalAmount, requisition.currency)}
                    </TableCell>
                    <TableCell className="text-right">
                      <DropdownMenu modal>
                        <DropdownMenuTrigger asChild>
                          <Button variant="ghost" size="icon" className="size-8">
                            <MoreVertical className="size-4" />
                            <span className="sr-only">Open menu</span>
                          </Button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end" className="z-[9999] w-52">
                          <DropdownMenuItem onClick={() => setConvertTarget(requisition)}>
                            <ShoppingCart className="mr-2 size-4 text-muted-foreground" />
                            Raise order
                          </DropdownMenuItem>
                          <DropdownMenuSeparator />
                          <DropdownMenuItem asChild>
                            <Link href="/purchase-requisitions">
                              <PackageOpen className="mr-2 size-4 text-muted-foreground" />
                              All requisitions
                            </Link>
                          </DropdownMenuItem>
                        </DropdownMenuContent>
                      </DropdownMenu>
                    </TableCell>
                  </TableRow>
                ))
              ) : (
                visibleOrders.map((order) => (
                  <TableRow
                    key={order.id}
                    className="group transition-colors hover:bg-muted/40 border-b last:border-b-0"
                  >
                    <TableCell>
                      <button
                        type="button"
                        onClick={() => setDetailsId(order.id)}
                        className="font-mono text-sm font-medium text-foreground underline-offset-4 hover:underline"
                      >
                        {order.poNumber}
                      </button>
                      <span className="block text-xs text-muted-foreground">
                        {order.lines.length} line{order.lines.length === 1 ? "" : "s"}
                      </span>
                    </TableCell>
                    <TableCell className="text-sm text-foreground">
                      {order.supplierName}
                    </TableCell>
                    <TableCell className="text-sm text-muted-foreground">
                      {formatDate(order.orderDate)}
                    </TableCell>
                    <TableCell>
                      <PurchaseOrderStatusBadge status={order.status} />
                    </TableCell>
                    <TableCell className="text-right text-sm font-medium text-foreground tabular-nums">
                      {formatMoney(order.totalAmount, order.currency)}
                    </TableCell>
                    <TableCell className="text-right text-sm text-muted-foreground tabular-nums">
                      {formatMoney(order.outstandingAmount, order.currency)}
                    </TableCell>
                    <TableCell className="text-right">
                      <DropdownMenu modal>
                        <DropdownMenuTrigger asChild>
                          <Button variant="ghost" size="icon" className="size-8">
                            <MoreVertical className="size-4" />
                            <span className="sr-only">Open menu</span>
                          </Button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end" className="z-[9999] w-56">
                          <DropdownMenuItem onClick={() => setDetailsId(order.id)}>
                            <Eye className="mr-2 size-4 text-muted-foreground" />
                            View details
                          </DropdownMenuItem>
                          {!RECEIPT_BLOCKED_STATUSES.includes(order.status) && (
                            <DropdownMenuItem onClick={() => setRecordOrder(order)}>
                              <Truck className="mr-2 size-4 text-muted-foreground" />
                              Record goods receipt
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
      {loadedRows.length > 0 && (
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 border-t border-border px-3 py-2.5 sm:px-4 text-xs sm:text-sm text-muted-foreground">
          <div className="tabular-nums font-medium text-foreground">
            Showing {firstRowOnPage}–{lastRowOnPage} of {activeData?.totalElements ?? 0} {isAwaiting ? "approved requisitions" : "orders"}
          </div>
          <div className="flex items-center justify-between sm:justify-end gap-2">
            <span className="whitespace-nowrap">
              Page {page + 1} of {activeData?.totalPages ?? 1}
            </span>
            <div className="flex items-center gap-1">
              <Button
                variant="outline"
                size="icon"
                className="h-8 w-8 rounded-md border flex items-center justify-center disabled:opacity-40"
                onClick={() => (isFirstPage || isFetching ? undefined : setPage(page - 1))}
                disabled={isFirstPage || isFetching}
                aria-label="Previous page"
              >
                <ChevronLeft className="size-4" />
              </Button>
              <Button
                variant="outline"
                size="icon"
                className="h-8 w-8 rounded-md border flex items-center justify-center disabled:opacity-40"
                onClick={() => (isLastPage || isFetching ? undefined : setPage(page + 1))}
                disabled={isLastPage || isFetching}
                aria-label="Next page"
              >
                <ChevronRight className="size-4" />
              </Button>
            </div>
          </div>
        </div>
      )}

      <ConvertToPurchaseOrderDialog
        requisition={convertTarget}
        open={convertTarget !== null}
        onOpenChange={(open) => !open && setConvertTarget(null)}
        onConverted={handleConverted}
      />

      <PurchaseOrderDetailsSheet
        purchaseOrderId={detailsId}
        open={detailsId !== null}
        onOpenChange={(open) => {
          if (!open) setDetailsId(null);
        }}
        onRecordReceipt={setRecordOrder}
      />

      <RecordGoodsReceiptDialog
        order={recordOrder}
        open={recordOrder !== null}
        onOpenChange={(open) => !open && setRecordOrder(null)}
        onRecorded={(receipt) => {
          // The order has just moved to PARTIALLY_RECEIVED or RECEIVED, so re-open it:
          // the operator needs to see which lines the delivery cleared.
          setRecordOrder(null);
          setDetailsId(null);
          setTimeout(() => setDetailsId(receipt.purchaseOrderId), 0);
        }}
      />

      <CreateDirectPurchaseOrderDialog
        open={isDirectOrderOpen}
        onOpenChange={setIsDirectOrderOpen}
        onCreated={(order) => {
          refetchOrders();
          setDetailsId(order.id);
        }}
      />
    </div>
  );
}
