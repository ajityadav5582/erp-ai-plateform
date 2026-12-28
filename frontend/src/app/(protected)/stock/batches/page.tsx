"use client";

import { useState } from "react";
import Link from "next/link";
import { ArrowLeft, CalendarClock, RefreshCw, Search, ShieldAlert } from "lucide-react";
import {
  useGetBatchesQuery,
  useGetExpiryReportQuery,
  useLazyGetBatchTraceQuery,
  type ItemBatchRow,
} from "@/services/stock.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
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
import { formatMoney } from "@/lib/sales-format";

function ExpiryBadge({ status, daysRemaining }: { status: ItemBatchRow["expiryStatus"]; daysRemaining: number | null }) {
  if (status === "EXPIRED") {
    return (
      <Badge variant="destructive" className="text-[10px]">
        Expired ({daysRemaining != null ? `${Math.abs(daysRemaining)}d ago` : "—"})
      </Badge>
    );
  }
  if (status === "EXPIRING_SOON") {
    return (
      <Badge className="bg-amber-100 text-amber-800 hover:bg-amber-100 text-[10px]">
        {daysRemaining}d left
      </Badge>
    );
  }
  if (status === "OK") {
    return (
      <Badge variant="secondary" className="text-[10px]">
        {daysRemaining != null ? `${daysRemaining}d left` : "Valid"}
      </Badge>
    );
  }
  return <Badge variant="outline" className="text-[10px]">No expiry</Badge>;
}

export default function BatchesAndExpiryPage() {
  const [activeTab, setActiveTab] = useState<"expiry" | "batches" | "trace">("expiry");
  const [daysHorizon, setDaysHorizon] = useState(90);
  const [traceItemId, setTraceItemId] = useState("");
  const [traceBatchNumber, setTraceBatchNumber] = useState("");

  const {
    data: expiryReport,
    isLoading: isLoadingExpiry,
    isFetching: isFetchingExpiry,
    refetch: refetchExpiry,
  } = useGetExpiryReportQuery({ days: daysHorizon });

  const {
    data: allBatches = [],
    isLoading: isLoadingBatches,
    isFetching: isFetchingBatches,
    refetch: refetchBatches,
  } = useGetBatchesQuery({ includeZero: false });

  const { data: itemsPage } = useGetActiveItemsQuery({ page: 0, size: 300, sort: "nameEn,asc" });
  const batchEligibleItems = (itemsPage?.content ?? []).filter(
    (item) => item.isBatchTracked || item.isExpiryTracked
  );

  const [runTrace, { data: traceData, isFetching: isTracing }] = useLazyGetBatchTraceQuery();

  const handleTrace = (e: React.FormEvent) => {
    e.preventDefault();
    if (!traceItemId || !traceBatchNumber.trim()) return;
    runTrace({ itemId: Number(traceItemId), batchNumber: traceBatchNumber.trim() });
  };

  const quickTrace = (itemId: number, batchNumber: string) => {
    setTraceItemId(String(itemId));
    setTraceBatchNumber(batchNumber);
    setActiveTab("trace");
    runTrace({ itemId, batchNumber });
  };

  return (
    <div className="container mx-auto space-y-6 py-6 px-4 max-w-7xl">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-3">
          <Button variant="ghost" size="icon" asChild>
            <Link href="/stock">
              <ArrowLeft className="size-4" />
            </Link>
          </Button>
          <div>
            <h1 className="text-xl font-semibold tracking-tight flex items-center gap-2">
              <CalendarClock className="size-5 text-primary" />
              Batches, Expiry Report &amp; Recall Trace
            </h1>
            <p className="text-xs text-muted-foreground">
              Opt-in FEFO inventory batches, expiry risk monitoring, and supplier-to-customer batch recall trace.
            </p>
          </div>
        </div>

        <Button
          variant="outline"
          size="sm"
          onClick={() => (activeTab === "expiry" ? refetchExpiry() : refetchBatches())}
          disabled={isFetchingExpiry || isFetchingBatches}
        >
          <RefreshCw className={`mr-1.5 size-3.5 ${(isFetchingExpiry || isFetchingBatches) ? "animate-spin" : ""}`} />
          Refresh
        </Button>
      </div>

      {/* Tab Strip */}
      <div className="flex flex-wrap gap-2 border-b pb-2">
        <Button
          size="sm"
          variant={activeTab === "expiry" ? "default" : "ghost"}
          onClick={() => setActiveTab("expiry")}
        >
          Expiry Report ({expiryReport ? expiryReport.rows.length : 0})
        </Button>
        <Button
          size="sm"
          variant={activeTab === "batches" ? "default" : "ghost"}
          onClick={() => setActiveTab("batches")}
        >
          Active Batches ({allBatches.length})
        </Button>
        <Button
          size="sm"
          variant={activeTab === "trace" ? "default" : "ghost"}
          onClick={() => setActiveTab("trace")}
        >
          Batch Trace (Recall)
        </Button>
      </div>

      {activeTab === "expiry" && (
        <div className="space-y-4">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div className="rounded-lg border bg-card p-3">
              <p className="text-xs text-muted-foreground">Expired Batches (Blocked from sale)</p>
              <p className="text-2xl font-bold text-destructive mt-1">
                {expiryReport?.expiredCount ?? 0}
              </p>
            </div>
            <div className="rounded-lg border bg-card p-3">
              <p className="text-xs text-muted-foreground">Expiring within {daysHorizon} days</p>
              <p className="text-2xl font-bold text-amber-600 mt-1">
                {expiryReport?.expiringSoonCount ?? 0}
              </p>
            </div>
            <div className="rounded-lg border bg-card p-3">
              <p className="text-xs text-muted-foreground">Stock Cost at Risk</p>
              <p className="text-2xl font-bold font-mono mt-1">
                {formatMoney(expiryReport?.totalAtRiskValue ?? 0, "NPR")}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <Label htmlFor="days-horizon" className="text-xs text-muted-foreground">
              Expiry window (days):
            </Label>
            <Input
              id="days-horizon"
              type="number"
              min={1}
              max={3650}
              value={daysHorizon}
              onChange={(e) => setDaysHorizon(Math.max(1, Number(e.target.value) || 90))}
              className="h-8 w-24 text-xs"
            />
          </div>

          <div className="rounded-lg border overflow-x-auto bg-card">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Item</TableHead>
                  <TableHead>Batch No.</TableHead>
                  <TableHead>Expiry Date</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Qty On Hand</TableHead>
                  <TableHead className="text-right">Cost Value</TableHead>
                  <TableHead className="text-right">Recall</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoadingExpiry ? (
                  <TableRow>
                    <TableCell colSpan={7} className="text-center py-8 text-xs text-muted-foreground">
                      Loading expiry report...
                    </TableCell>
                  </TableRow>
                ) : (expiryReport?.rows ?? []).length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={7} className="text-center py-8 text-xs text-muted-foreground">
                      No expired or expiring batches within {daysHorizon} days.
                    </TableCell>
                  </TableRow>
                ) : (
                  (expiryReport?.rows ?? []).map((row) => (
                    <TableRow key={row.id}>
                      <TableCell className="text-xs font-medium">
                        {row.itemCode} — {row.itemName}
                      </TableCell>
                      <TableCell className="font-mono text-xs">{row.batchNumber}</TableCell>
                      <TableCell className="text-xs">{row.expiryDate ?? "—"}</TableCell>
                      <TableCell>
                        <ExpiryBadge status={row.expiryStatus} daysRemaining={row.daysRemaining} />
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs">
                        {row.quantityOnHand}
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs">
                        {formatMoney(row.costValue, "NPR")}
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          size="sm"
                          variant="ghost"
                          className="h-7 text-xs"
                          onClick={() => quickTrace(row.itemId, row.batchNumber)}
                        >
                          Trace
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>
        </div>
      )}

      {activeTab === "batches" && (
        <div className="rounded-lg border overflow-x-auto bg-card">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Item</TableHead>
                <TableHead>Batch No.</TableHead>
                <TableHead>Mfg Date</TableHead>
                <TableHead>Expiry Date</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Qty On Hand</TableHead>
                <TableHead className="text-right">Unit Cost</TableHead>
                <TableHead className="text-right">Trace</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoadingBatches ? (
                <TableRow>
                  <TableCell colSpan={8} className="text-center py-8 text-xs text-muted-foreground">
                    Loading batches...
                  </TableCell>
                </TableRow>
              ) : allBatches.length === 0 ? (
                <TableRow>
                  <TableCell colSpan={8} className="text-center py-8 text-xs text-muted-foreground">
                    No active batches recorded yet.
                  </TableCell>
                </TableRow>
              ) : (
                allBatches.map((row) => (
                  <TableRow key={row.id}>
                    <TableCell className="text-xs font-medium">
                      {row.itemCode} — {row.itemName}
                    </TableCell>
                    <TableCell className="font-mono text-xs">{row.batchNumber}</TableCell>
                    <TableCell className="text-xs">{row.manufacturedDate ?? "—"}</TableCell>
                    <TableCell className="text-xs">{row.expiryDate ?? "—"}</TableCell>
                    <TableCell>
                      <ExpiryBadge status={row.expiryStatus} daysRemaining={row.daysRemaining} />
                    </TableCell>
                    <TableCell className="text-right font-mono text-xs">
                      {row.quantityOnHand}
                    </TableCell>
                    <TableCell className="text-right font-mono text-xs">
                      {formatMoney(row.unitCost, "NPR")}
                    </TableCell>
                    <TableCell className="text-right">
                      <Button
                        size="sm"
                        variant="ghost"
                        className="h-7 text-xs"
                        onClick={() => quickTrace(row.itemId, row.batchNumber)}
                      >
                        Trace
                      </Button>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </div>
      )}

      {activeTab === "trace" && (
        <div className="space-y-4">
          <form onSubmit={handleTrace} className="grid grid-cols-1 gap-3 rounded-lg border bg-card p-4 sm:grid-cols-3 sm:items-end">
            <div>
              <Label className="text-xs">Item</Label>
              <Select value={traceItemId} onValueChange={setTraceItemId}>
                <SelectTrigger className="mt-1 h-9 text-xs">
                  <SelectValue placeholder="Select batch-tracked item" />
                </SelectTrigger>
                <SelectContent className="max-h-64">
                  {(batchEligibleItems.length > 0 ? batchEligibleItems : itemsPage?.content ?? []).map((item) => (
                    <SelectItem key={item.id} value={String(item.id)}>
                      {item.sku} — {item.nameEn}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label className="text-xs">Batch Number</Label>
              <Input
                className="mt-1 h-9 text-xs font-mono"
                placeholder="e.g. BATCH-01"
                value={traceBatchNumber}
                onChange={(e) => setTraceBatchNumber(e.target.value)}
              />
            </div>
            <Button type="submit" size="sm" className="h-9" disabled={isTracing || !traceItemId || !traceBatchNumber.trim()}>
              <Search className="mr-1.5 size-3.5" />
              Trace Batch
            </Button>
          </form>

          {traceData && (
            <div className="space-y-4">
              <div className="rounded-lg border bg-muted/20 p-3 flex flex-wrap items-center justify-between gap-2 text-xs">
                <div>
                  <span className="font-semibold">{traceData.itemCode} — {traceData.itemName}</span>
                  {" · "}
                  <span className="font-mono">Batch {traceData.batchNumber}</span>
                </div>
                <div className="text-muted-foreground">
                  Remaining On Hand: <span className="font-mono font-semibold text-foreground">{traceData.quantityOnHand}</span>
                  {traceData.expiryDate && <> · Expiry: {traceData.expiryDate}</>}
                </div>
              </div>

              <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                <div className="rounded-lg border bg-card p-3 space-y-2">
                  <h2 className="text-sm font-semibold flex items-center gap-1.5">
                    Supplier / Goods Receipt Sources ({traceData.sources.length})
                  </h2>
                  {traceData.sources.length === 0 ? (
                    <p className="text-xs text-muted-foreground">No GRN receipts found for this batch.</p>
                  ) : (
                    <ul className="divide-y text-xs">
                      {traceData.sources.map((src) => (
                        <li key={`${src.goodsReceiptId}-${src.grnNumber}`} className="py-2 flex justify-between gap-2">
                          <div>
                            <p className="font-medium">{src.supplierName || "Supplier"} ({src.grnNumber})</p>
                            <p className="text-muted-foreground">
                              PO: {src.poNumber || "—"} · Date: {src.receiptDate || "—"} · {src.warehouseName || "—"}
                            </p>
                          </div>
                          <div className="text-right font-mono shrink-0">
                            +{src.quantity}
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>

                <div className="rounded-lg border bg-card p-3 space-y-2">
                  <h2 className="text-sm font-semibold flex items-center gap-1.5">
                    <ShieldAlert className="size-4 text-amber-600" />
                    Customer Invoices / Recall List ({traceData.sales.length})
                  </h2>
                  {traceData.sales.length === 0 ? (
                    <p className="text-xs text-muted-foreground">No customers have been billed from this batch yet.</p>
                  ) : (
                    <ul className="divide-y text-xs">
                      {traceData.sales.map((sale) => (
                        <li key={`${sale.salesInvoiceId}-${sale.invoiceNumber}`} className="py-2 flex justify-between gap-2">
                          <div>
                            <p className="font-medium">{sale.customerName || "Customer"} ({sale.invoiceNumber})</p>
                            <p className="text-muted-foreground">
                              Date: {sale.invoiceDate || "—"}
                              {sale.customerPanNumber ? ` · PAN ${sale.customerPanNumber}` : ""} · {sale.status}
                            </p>
                          </div>
                          <div className="text-right font-mono shrink-0">
                            -{sale.quantity}
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

