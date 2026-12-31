"use client";

import { useState } from "react";
import { PackageCheck, Receipt, X } from "lucide-react";
import { toast } from "sonner";
import { useGetGoodsReceiptQuery, useRetryGoodsReceiptStockPostMutation } from "@/services/goods-receipt.service";
import {
  formatAmount,
  formatDate,
  formatMoney,
  formatQuantity,
  formatTimestamp,
} from "@/lib/procurement-format";

import { Badge } from "@/components/ui/badge";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Skeleton } from "@/components/ui/skeleton";
import { Button } from "@/components/ui/button";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { GoodsReceiptStatusBadge } from "@/components/procurement/procurement-status-badge";
import { RecordPurchaseInvoiceDialog } from "@/components/procurement/record-purchase-invoice-dialog";
import { AllocateLandedCostsDialog } from "@/components/procurement/allocate-landed-costs-dialog";
import type { PurchaseInvoice } from "@/services/purchase-invoice.service";

interface GoodsReceiptDetailsSheetProps {
  goodsReceiptId: number | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

function DetailItem({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <div className="min-w-0 space-y-0.5">
      <p className="text-[11px] font-medium text-muted-foreground">{label}</p>
      <div className="text-sm font-medium text-foreground break-words">{value}</div>
    </div>
  );
}

/**
 * Read-only view of a goods receipt note.
 *
 * A receipt has no lifecycle actions of its own: it is created already posted, so the
 * only thing this screen can legitimately do is hand the delivery on to invoicing. That
 * is why the only button here is "record invoice" - a receipt that has been billed is
 * finished, and one that has not still has work outstanding against it.
 *
 * The warehouse shown here is the note's frozen snapshot, not a live lookup. A
 * warehouse renamed after this receipt was posted must not change what the printed
 * document says it received, which is the same reason the supplier code is frozen too.
 */
export function GoodsReceiptDetailsSheet({
  goodsReceiptId,
  open,
  onOpenChange,
}: GoodsReceiptDetailsSheetProps) {
  const [invoiceTarget, setInvoiceTarget] =
    useState<{ receiptId: number } | null>(null);
  const [isLandedOpen, setIsLandedOpen] = useState(false);

  const [retryStockPost, { isLoading: isRetrying }] = useRetryGoodsReceiptStockPostMutation();

  const {
    data: receipt,
    isLoading,
    error,
    refetch,
  } = useGetGoodsReceiptQuery(goodsReceiptId ?? 0, {
    skip: !goodsReceiptId || !open,
  });

  const handleRetryStockPost = async () => {
    if (!receipt) return;
    try {
      await retryStockPost(receipt.id).unwrap();
      toast.success("Stock posted successfully");
      refetch();
    } catch {
      toast.error("Retry failed");
    }
  };

  const handleInvoiceCreated = (invoice: PurchaseInvoice) => {
    toast.success(`Supplier invoice ${invoice.invoiceNumber} recorded`, {
      description: `${formatMoney(
        invoice.totalAmount,
        invoice.currency
      )} is now payable for ${invoice.grnNumber}.`,
    });
    refetch();
  };

  return (
    <>
      <Dialog open={open} onOpenChange={onOpenChange}>
        <DialogContent
          showCloseButton={false}
          className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl"
        >
          {/* Sticky Header */}
          <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex min-w-0 flex-1 items-start gap-3">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                  <PackageCheck className="size-4" />
                </div>
                <div className="min-w-0 flex-1 space-y-0.5 text-left">
                  <div className="flex flex-wrap items-center gap-2">
                    <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                      Goods Receipt
                    </DialogTitle>
                    {receipt && (
                      <Badge variant="secondary" className="font-mono text-xs">
                        {receipt.grnNumber}
                      </Badge>
                    )}
                    {receipt && <GoodsReceiptStatusBadge status={receipt.status} />}
                  </div>
                  <DialogDescription className="text-xs sm:text-sm text-muted-foreground">
                    {receipt
                      ? `Against purchase order ${receipt.poNumber}`
                      : "Loading receipt details…"}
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

          {/* Scrollable Body */}
          <div className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-4 sm:px-6 space-y-4">
            {isLoading && (
              <div className="space-y-3">
                <Skeleton className="h-24 w-full rounded-lg" />
                <Skeleton className="h-36 w-full rounded-lg" />
              </div>
            )}

            {!isLoading && error && (
              <div className="rounded-lg border bg-card p-4 text-center space-y-3">
                <p className="text-sm text-muted-foreground">
                  This receipt could not be loaded. It may belong to another company or may
                  have been deleted.
                </p>
                <Button variant="outline" size="sm" onClick={refetch}>
                  Try again
                </Button>
              </div>
            )}

            {!isLoading && !error && receipt && (
              <>
                {receipt.stockPostStatus === "FAILED" && (
                  <div className="rounded-lg border border-destructive/40 bg-destructive/5 p-3 sm:p-4 text-sm space-y-2">
                    <p className="font-medium text-destructive">Stock post failed</p>
                    {receipt.stockPostError && (
                      <p className="text-xs text-muted-foreground">{receipt.stockPostError}</p>
                    )}
                    <Button
                      size="sm"
                      onClick={handleRetryStockPost}
                      disabled={isRetrying}
                    >
                      {isRetrying ? "Retrying…" : "Retry stock post"}
                    </Button>
                  </div>
                )}

                {/* Card 1: Receipt Details */}
                <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                  <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                    Receipt Details
                  </h3>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    <DetailItem
                      label="Receipt date"
                      value={formatDate(receipt.receiptDate)}
                    />
                    <DetailItem
                      label="Purchase order"
                      value={<span className="font-mono">{receipt.poNumber}</span>}
                    />
                    <DetailItem
                      label="Supplier"
                      value={`${receipt.supplierCode} — ${receipt.supplierName}`}
                    />
                    <DetailItem
                      label="Received into"
                      value={
                        receipt.warehouseName
                          ? `${receipt.warehouseName} (${receipt.warehouseCode})`
                          : "—"
                      }
                    />
                    <DetailItem
                      label="Delivery challan"
                      value={receipt.deliveryChallanNo ?? "—"}
                    />
                    <DetailItem
                      label="Received value"
                      value={
                        <span className="font-semibold tabular-nums">
                          {formatMoney(receipt.receivedAmount, receipt.currency)}
                        </span>
                      }
                    />
                    <DetailItem
                      label="Posted"
                      value={formatTimestamp(receipt.postedAt)}
                    />
                    <DetailItem
                      label="Posted by"
                      value={receipt.postedBy ?? "—"}
                    />
                    {receipt.cancellationReason && (
                      <div className="sm:col-span-2">
                        <DetailItem
                          label="Cancellation reason"
                          value={receipt.cancellationReason}
                        />
                      </div>
                    )}
                  </div>
                </div>

                {/* Card 2: Lines Received */}
                <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                      Lines Received
                    </h3>
                    <Badge variant="secondary" className="font-mono text-[10px]">
                      {receipt.lines.length} {receipt.lines.length === 1 ? "Line" : "Lines"}
                    </Badge>
                  </div>

                  {/* Mobile cards (< sm) */}
                  <ul className="divide-y divide-border rounded-md border border-border sm:hidden">
                    {receipt.lines.map((line) => (
                      <li key={line.id} className="p-3 space-y-1.5">
                        <div className="flex items-start justify-between gap-2">
                          <div className="min-w-0 flex-1">
                            <p className="text-sm font-medium text-foreground break-words">
                              {line.lineNumber}. {line.itemName}
                            </p>
                            <p className="text-xs text-muted-foreground">
                              {line.itemCode} · {line.uomCode}
                            </p>
                          </div>
                          <span className="shrink-0 font-mono text-xs font-semibold text-foreground tabular-nums">
                            {formatAmount(line.lineAmount)}
                          </span>
                        </div>
                        <div className="flex items-center justify-between text-xs text-muted-foreground tabular-nums">
                          <span>
                            Qty: {formatQuantity(line.receivedQuantity)}
                            {Number(line.freeQty ?? 0) > 0 && ` (+${formatQuantity(line.freeQty!)} free)`}{" "}
                            {line.uomCode}
                          </span>
                          <span>@ {formatAmount(line.unitPrice)}</span>
                        </div>
                        {(line.batchNumber || line.expiryDate) && (
                          <p className="text-[11px] font-mono text-muted-foreground">
                            {line.batchNumber ? `Batch: ${line.batchNumber}` : ""}
                            {line.batchNumber && line.expiryDate ? " · " : ""}
                            {line.expiryDate ? `Exp: ${line.expiryDate}` : ""}
                          </p>
                        )}
                        {line.warehouseId !== receipt.warehouseId && (
                          <p className="text-xs font-medium text-amber-600 dark:text-amber-400">
                            Split delivery — received elsewhere
                          </p>
                        )}
                      </li>
                    ))}
                  </ul>

                  {/* Desktop table (>= sm) */}
                  <div className="hidden overflow-hidden rounded-md border border-border sm:block">
                    <Table>
                      <TableHeader className="bg-muted/40">
                        <TableRow>
                          <TableHead>#</TableHead>
                          <TableHead>Item</TableHead>
                          <TableHead className="text-right">Qty</TableHead>
                          <TableHead className="text-right">Price</TableHead>
                          <TableHead className="text-right">Amount</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {receipt.lines.map((line) => (
                          <TableRow key={line.id}>
                            <TableCell className="text-muted-foreground">
                              {line.lineNumber}
                            </TableCell>
                            <TableCell className="max-w-[240px]">
                              <span className="block font-medium text-foreground break-words">
                                {line.itemName}
                              </span>
                              <span className="block text-xs text-muted-foreground">
                                {line.itemCode} · {line.uomCode}
                              </span>
                              {line.warehouseId !== receipt.warehouseId && (
                                <span className="block text-xs font-medium text-amber-600 dark:text-amber-400">
                                  Split delivery — received elsewhere
                                </span>
                              )}
                              {(line.batchNumber || line.expiryDate) && (
                                <span className="block text-[11px] font-mono text-muted-foreground">
                                  {line.batchNumber ? `Batch: ${line.batchNumber}` : ""}
                                  {line.batchNumber && line.expiryDate ? " · " : ""}
                                  {line.expiryDate ? `Exp: ${line.expiryDate}` : ""}
                                </span>
                              )}
                            </TableCell>
                            <TableCell className="text-right tabular-nums">
                              {formatQuantity(line.receivedQuantity)}
                              {Number(line.freeQty ?? 0) > 0 && (
                                <span className="block text-[11px] text-emerald-600 dark:text-emerald-400">
                                  +{formatQuantity(line.freeQty!)} free
                                </span>
                              )}
                            </TableCell>
                            <TableCell className="text-right tabular-nums">
                              {formatAmount(line.unitPrice)}
                            </TableCell>
                            <TableCell className="text-right font-medium tabular-nums">
                              {formatAmount(line.lineAmount)}
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </div>
                </div>

                {/* Card 3: Notes */}
                {receipt.notes && (
                  <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-2">
                    <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                      Notes
                    </h3>
                    <p className="whitespace-pre-wrap text-sm text-foreground break-words">
                      {receipt.notes}
                    </p>
                  </div>
                )}
              </>
            )}
          </div>

          {/* Sticky Footer */}
          <DialogFooter className="shrink-0 border-t bg-background px-4 py-3 sm:px-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="text-xs text-muted-foreground sm:text-sm min-w-0">
              {receipt ? (
                receipt.invoiceNumber ? (
                  <span>
                    Invoiced as{" "}
                    <span className="font-medium text-foreground font-mono">
                      {receipt.invoiceNumber}
                    </span>{" "}
                    · Total{" "}
                    <span className="font-semibold text-foreground tabular-nums">
                      {formatMoney(receipt.receivedAmount, receipt.currency)}
                    </span>
                  </span>
                ) : (
                  <span>
                    {receipt.lines.length} line{receipt.lines.length === 1 ? "" : "s"} · Total{" "}
                    <span className="font-semibold text-foreground tabular-nums">
                      {formatMoney(receipt.receivedAmount, receipt.currency)}
                    </span>
                  </span>
                )
              ) : (
                <span>Goods receipt details</span>
              )}
            </div>

            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2 w-full sm:w-auto">
              <Button
                type="button"
                variant="outline"
                onClick={() => onOpenChange(false)}
                className="w-full sm:w-auto"
              >
                Close
              </Button>
              {!isLoading && !error && receipt && receipt.status === "POSTED" && (
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setIsLandedOpen(true)}
                  className="w-full sm:w-auto"
                >
                  Allocate landed costs
                </Button>
              )}
              {!isLoading && !error && receipt && receipt.status === "POSTED" && !receipt.invoiceNumber && (
                <Button
                  type="button"
                  onClick={() => setInvoiceTarget({ receiptId: receipt.id })}
                  className="w-full sm:w-auto"
                >
                  <Receipt className="mr-2 size-4" aria-hidden="true" />
                  Record supplier invoice
                </Button>
              )}
            </div>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <AllocateLandedCostsDialog
        receipt={receipt ?? null}
        open={isLandedOpen}
        onOpenChange={setIsLandedOpen}
        onAllocated={() => refetch()}
      />

      {invoiceTarget && (
        <RecordPurchaseInvoiceDialog
          goodsReceiptId={invoiceTarget.receiptId}
          open={invoiceTarget !== null}
          onOpenChange={(next) => !next && setInvoiceTarget(null)}
          onCreated={handleInvoiceCreated}
        />
      )}
    </>
  );
}
