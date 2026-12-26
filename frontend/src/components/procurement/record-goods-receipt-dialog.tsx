"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Loader2, Minus, Plus, Truck, X } from "lucide-react";
import { toast } from "sonner";
import {
  useRecordGoodsReceiptMutation,
  type GoodsReceipt,
  type GoodsReceiptLineRequest,
} from "@/services/goods-receipt.service";
import type {
  PurchaseOrder,
  PurchaseOrderLine,
} from "@/services/purchase-order.service";
import {
  useGetWarehousesQuery,
  NON_RECEIVING_WAREHOUSE_TYPES,
  formatWarehouseType,
} from "@/services/warehouse.service";
import { useGetBranchQuery } from "@/services/branch.service";
import { useAppSelector } from "@/store/hooks";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatMoney, formatQuantity } from "@/lib/procurement-format";
import { cn } from "@/lib/utils";

import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Textarea } from "@/components/ui/textarea";

interface RecordGoodsReceiptDialogProps {
  /** The order the goods arrived against. */
  order: PurchaseOrder | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onRecorded?: (receipt: GoodsReceipt) => void;
}

/**
 * Records a delivery against a purchase order.
 *
 * Defaults receiving warehouse from:
 * 1. Purchase order's nominated warehouse (when present in available warehouses)
 * 2. Active/order branch's primary/default warehouse (or sole warehouse)
 * 3. Empty when multiple warehouses exist and none is nominated/default
 */
export function RecordGoodsReceiptDialog({
  order,
  open,
  onOpenChange,
  onRecorded,
}: RecordGoodsReceiptDialogProps) {
  const [selectedLines, setSelectedLines] = useState<number[]>([]);
  const [quantities, setQuantities] = useState<Record<number, string>>({});
  const [receiptDate, setReceiptDate] = useState("");
  const [deliveryChallanNo, setDeliveryChallanNo] = useState("");
  const [notes, setNotes] = useState("");
  const [warehouseId, setWarehouseId] = useState("");
  const [lineWarehouseIds, setLineWarehouseIds] = useState<Record<number, string>>(
    {}
  );
  const hasManualWarehouseRef = useRef(false);

  const [record, { isLoading }] = useRecordGoodsReceiptMutation();
  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);
  const effectiveBranchId = order?.branchId ?? activeBranchId ?? null;

  const { data: branchDetail } = useGetBranchQuery(effectiveBranchId ?? 0, {
    skip: !open || !effectiveBranchId,
  });

  const { data: warehouseData } = useGetWarehousesQuery(
    { page: 0, size: 100, sort: "name,asc" },
    { skip: !open }
  );

  const warehouses = useMemo(() => {
    const active = (warehouseData?.content ?? []).filter((w) => w.isActive);
    const nominatedId = order?.warehouseId;
    if (nominatedId != null && !active.some((w) => w.id === nominatedId)) {
      const nominated = (warehouseData?.content ?? []).find(
        (w) => w.id === nominatedId
      );
      if (nominated) active.unshift(nominated);
    }
    return active;
  }, [warehouseData, order?.warehouseId]);

  const outstandingLines = useMemo(
    () =>
      (order?.lines ?? []).filter(
        (line) => line.status === "OPEN" || line.status === "PARTIALLY_RECEIVED"
      ),
    [order]
  );

  const receivedLines = useMemo(
    () =>
      (order?.lines ?? []).filter(
        (line) => line.status === "RECEIVED" || line.status === "CANCELLED"
      ),
    [order]
  );

  const outstandingQuantity = useCallback(
    (line: PurchaseOrderLine) =>
      Math.max(0, Number(line.quantity) - Number(line.receivedQuantity ?? 0)),
    []
  );

  // Initialize form state when modal opens or order changes.
  useEffect(() => {
    if (!open) return;
    hasManualWarehouseRef.current = false;
    setSelectedLines(outstandingLines.map((line) => line.lineNumber));
    setQuantities(
      Object.fromEntries(
        outstandingLines.map((line) => [
          line.lineNumber,
          String(outstandingQuantity(line)),
        ])
      )
    );
    setReceiptDate(new Date().toISOString().slice(0, 10));
    setDeliveryChallanNo("");
    setNotes("");
    setWarehouseId("");
    setLineWarehouseIds({});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, order?.id]);

  // Auto-select receiving warehouse according to priority once warehouses / branch load.
  useEffect(() => {
    if (!open || !order || hasManualWarehouseRef.current) return;
    if (warehouses.length === 0) return;

    // 1. Nominated warehouse on PO, if it exists in available warehouses
    if (order.warehouseId != null) {
      const nominated = warehouses.find((w) => w.id === order.warehouseId);
      if (nominated) {
        setWarehouseId(String(nominated.id));
        return;
      }
    }

    // 2. Active branch's primary/default warehouse (or sole warehouse)
    const branchDefaultId = branchDetail?.defaultWarehouseId;
    const fallbackWarehouse =
      (branchDefaultId != null
        ? warehouses.find((w) => w.id === branchDefaultId)
        : undefined) ??
      (effectiveBranchId != null
        ? warehouses.find(
            (w) => w.branchId === effectiveBranchId && w.isDefault
          )
        : undefined) ??
      warehouses.find((w) => w.isDefault) ??
      (warehouses.length === 1 ? warehouses[0] : undefined);

    if (fallbackWarehouse) {
      setWarehouseId(String(fallbackWarehouse.id));
    }
  }, [
    open,
    order,
    warehouses,
    branchDetail?.defaultWarehouseId,
    effectiveBranchId,
  ]);

  const handleWarehouseChange = (value: string) => {
    hasManualWarehouseRef.current = true;
    setWarehouseId(value);
  };

  const quantityFor = (line: PurchaseOrderLine): number | null => {
    const raw = quantities[line.lineNumber];
    if (raw === undefined || raw.trim() === "") return null;
    const parsed = Number(raw);
    return Number.isFinite(parsed) ? parsed : null;
  };

  const toggleLine = (lineNumber: number) => {
    setSelectedLines((prev) =>
      prev.includes(lineNumber)
        ? prev.filter((n) => n !== lineNumber)
        : [...prev, lineNumber].sort((a, b) => a - b)
    );
  };

  const allSelected =
    outstandingLines.length > 0 &&
    selectedLines.length === outstandingLines.length;

  const toggleSelectAll = () => {
    if (allSelected) {
      setSelectedLines([]);
    } else {
      setSelectedLines(outstandingLines.map((line) => line.lineNumber));
    }
  };

  const setQuantity = (lineNumber: number, value: string) => {
    setQuantities((prev) => ({ ...prev, [lineNumber]: value }));
  };

  const stepQuantity = (line: PurchaseOrderLine, delta: number) => {
    const max = outstandingQuantity(line);
    const current = quantityFor(line) ?? 0;
    const next = Math.min(max, Math.max(0, Number((current + delta).toFixed(4))));
    setQuantity(line.lineNumber, String(next));
  };

  const setLineWarehouse = (lineNumber: number, value: string) => {
    setLineWarehouseIds((prev) => ({ ...prev, [lineNumber]: value }));
  };

  const anyLineOverride = useMemo(
    () => Object.values(lineWarehouseIds).some((v) => v !== ""),
    [lineWarehouseIds]
  );

  const lineAmountFor = (line: PurchaseOrderLine): number => {
    const ordered = Number(line.quantity);
    const arriving = quantityFor(line) ?? 0;
    const ratio = ordered > 0 ? arriving / ordered : 0;
    return Number(line.lineAmount) * ratio;
  };

  const selectedValue = useMemo(() => {
    const sum = outstandingLines
      .filter((line) => selectedLines.includes(line.lineNumber))
      .reduce((total, line) => {
        const ordered = Number(line.quantity);
        const raw = quantities[line.lineNumber];
        const parsed = raw !== undefined && raw.trim() !== "" ? Number(raw) : 0;
        const arriving = Number.isFinite(parsed) ? parsed : 0;
        const ratio = ordered > 0 ? arriving / ordered : 0;
        return total + Number(line.lineAmount) * ratio;
      }, 0);
    return order ? formatMoney(sum, order.currency) : "—";
  }, [outstandingLines, selectedLines, quantities, order]);

  const hasValidWarehouseSelection =
    warehouseId !== "" ||
    (selectedLines.length > 0 &&
      selectedLines.every((ln) => Boolean(lineWarehouseIds[ln])));

  const poHasNoWarehouse = order != null && order.warehouseId == null;

  const handleRecord = async () => {
    if (!order) return;

    if (selectedLines.length === 0) {
      toast.error("Select at least one line to receive");
      return;
    }

    if (!hasValidWarehouseSelection) {
      toast.error("Select a receiving warehouse", {
        description: "Choose where these goods landed before recording the receipt.",
      });
      return;
    }

    const arriving: GoodsReceiptLineRequest[] = [];
    for (const line of outstandingLines) {
      if (!selectedLines.includes(line.lineNumber)) continue;

      const outstanding = outstandingQuantity(line);
      const quantity = quantityFor(line);

      if (quantity === null || quantity <= 0) {
        toast.error(`Enter a quantity for line ${line.lineNumber}`);
        return;
      }
      if (quantity > outstanding) {
        toast.error(
          `Line ${line.lineNumber} has only ${outstanding} ${line.uomCode} outstanding`
        );
        return;
      }
      const lineWarehouseId = lineWarehouseIds[line.lineNumber];
      arriving.push({
        lineNumber: line.lineNumber,
        receivedQuantity: quantity,
        ...(lineWarehouseId ? { warehouseId: Number(lineWarehouseId) } : {}),
      });
    }

    const chosen = warehouseId
      ? warehouses.find((w) => String(w.id) === warehouseId)
      : null;

    try {
      const receipt = await record({
        purchaseOrderId: order.id,
        lines: arriving,
        ...(chosen
          ? {
              warehouseId: chosen.id,
              warehouseCode: chosen.code,
              warehouseName: chosen.name,
            }
          : {}),
        ...(receiptDate ? { receiptDate } : {}),
        ...(deliveryChallanNo.trim()
          ? { deliveryChallanNo: deliveryChallanNo.trim() }
          : {}),
        ...(notes.trim() ? { notes: notes.trim() } : {}),
      }).unwrap();

      toast.success(`Goods receipt ${receipt.grnNumber} recorded`, {
        description: `Posted against order ${order.poNumber}.`,
      });
      onRecorded?.(receipt);
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to record the goods receipt", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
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
                <Truck className="size-4" />
              </div>
              <div className="min-w-0 flex-1 space-y-0.5 text-left">
                <div className="flex flex-wrap items-center gap-2">
                  <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                    Record goods receipt
                  </DialogTitle>
                  {order && (
                    <Badge variant="secondary" className="font-mono text-xs">
                      {order.poNumber}
                    </Badge>
                  )}
                </div>
                <DialogDescription className="text-xs sm:text-sm text-muted-foreground">
                  {order
                    ? "Confirm received quantities and receiving warehouse."
                    : "Select a purchase order to record a delivery."}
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
          {order && outstandingLines.length === 0 ? (
            <div className="rounded-lg border bg-card p-3 sm:p-4 text-sm text-muted-foreground">
              Every line on {order.poNumber} has already been received. There is nothing
              left to post against this order.
            </div>
          ) : (
            <div className="space-y-4">
              {/* Card 1: Warehouse & Delivery */}
              <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                  Warehouse & Delivery
                </h3>

                <div className="min-w-0 space-y-1.5">
                  <Label htmlFor="grn-warehouse" className="text-xs font-medium">
                    Receiving warehouse
                  </Label>
                  <Select value={warehouseId} onValueChange={handleWarehouseChange}>
                    <SelectTrigger id="grn-warehouse" className="w-full min-w-0">
                      <SelectValue placeholder="Select warehouse" />
                    </SelectTrigger>
                    <SelectContent>
                      {warehouses.map((warehouse) => (
                        <SelectItem key={warehouse.id} value={String(warehouse.id)}>
                          {warehouse.name} ({warehouse.code})
                          {warehouse.type &&
                            NON_RECEIVING_WAREHOUSE_TYPES.includes(warehouse.type) && (
                              <span className="text-muted-foreground">
                                {" · "}
                                {formatWarehouseType(warehouse.type)}
                              </span>
                            )}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  {poHasNoWarehouse && (
                    <p className="text-xs text-muted-foreground">
                      {warehouseId
                        ? "No warehouse nominated on PO — defaulted to branch primary."
                        : "No warehouse nominated on PO — select where goods arrived."}
                    </p>
                  )}
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="min-w-0 space-y-1.5">
                    <Label htmlFor="grn-date" className="text-xs font-medium">
                      Receipt date
                    </Label>
                    <Input
                      id="grn-date"
                      type="date"
                      value={receiptDate}
                      onChange={(e) => setReceiptDate(e.target.value)}
                      className="w-full min-w-0"
                    />
                  </div>

                  <div className="min-w-0 space-y-1.5">
                    <Label htmlFor="grn-challan" className="text-xs font-medium">
                      Delivery challan / gate pass
                    </Label>
                    <Input
                      id="grn-challan"
                      value={deliveryChallanNo}
                      onChange={(e) => setDeliveryChallanNo(e.target.value)}
                      placeholder="Supplier delivery reference"
                      className="w-full min-w-0"
                    />
                  </div>
                </div>
              </div>

              {/* Card 2: Outstanding Lines */}
              <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                    Items to receive ({selectedLines.length}/{outstandingLines.length} selected)
                  </h3>
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={toggleSelectAll}
                    className="h-7 shrink-0 px-2 text-xs"
                  >
                    {allSelected ? "Clear" : "Select all"}
                  </Button>
                </div>

                <ul className="divide-y divide-border rounded-md border border-border overflow-hidden">
                  {outstandingLines.map((line) => {
                    const checked = selectedLines.includes(line.lineNumber);
                    const outstanding = outstandingQuantity(line);
                    const lineWarehouse = lineWarehouseIds[line.lineNumber] ?? "";
                    const computedAmount = lineAmountFor(line);

                    return (
                      <li
                        key={line.id}
                        className={cn(
                          "flex flex-col gap-3 px-3 py-3 transition-opacity sm:flex-row sm:items-center sm:justify-between",
                          !checked && "opacity-50"
                        )}
                      >
                        <div className="flex min-w-0 flex-1 items-start gap-3">
                          <div className="flex pt-0.5">
                            <Checkbox
                              checked={checked}
                              onCheckedChange={() => toggleLine(line.lineNumber)}
                              aria-label={`Receive line ${line.lineNumber}, ${line.itemName}`}
                              className="size-5"
                            />
                          </div>
                          <div className="min-w-0 flex-1 space-y-0.5">
                            <p className="text-sm font-medium leading-snug text-foreground break-words">
                              {line.lineNumber}. {line.itemName}
                            </p>
                            <p className="text-xs text-muted-foreground">
                              {line.itemCode} · {formatQuantity(outstanding)} {line.uomCode} outstanding
                              {Number(line.receivedQuantity) > 0 && (
                                <> · {formatQuantity(line.receivedQuantity)} already in</>
                              )}
                            </p>

                            {(anyLineOverride || lineWarehouse !== "") && checked && (
                              <div className="pt-1.5">
                                <Label
                                  htmlFor={`grn-line-warehouse-${line.lineNumber}`}
                                  className="text-xs text-muted-foreground"
                                >
                                  Different warehouse for this line
                                </Label>
                                <Select
                                  value={lineWarehouse}
                                  onValueChange={(v) =>
                                    setLineWarehouse(line.lineNumber, v)
                                  }
                                >
                                  <SelectTrigger
                                    id={`grn-line-warehouse-${line.lineNumber}`}
                                    className="mt-1 h-8 w-full min-w-0 text-xs"
                                  >
                                    <SelectValue placeholder="Same as receiving warehouse" />
                                  </SelectTrigger>
                                  <SelectContent>
                                    {warehouses.map((warehouse) => (
                                      <SelectItem
                                        key={warehouse.id}
                                        value={String(warehouse.id)}
                                      >
                                        {warehouse.name} ({warehouse.code})
                                      </SelectItem>
                                    ))}
                                  </SelectContent>
                                </Select>
                              </div>
                            )}
                          </div>
                        </div>

                        <div className="flex flex-wrap items-center justify-between gap-2 pl-8 sm:shrink-0 sm:flex-nowrap sm:justify-end sm:gap-3 sm:pl-0">
                          <div className="flex items-center gap-1">
                            <Button
                              type="button"
                              variant="outline"
                              size="icon"
                              disabled={!checked || (quantityFor(line) ?? 0) <= 0}
                              onClick={() => stepQuantity(line, -1)}
                              aria-label={`Decrease quantity for ${line.itemName}`}
                              className="size-8 shrink-0"
                            >
                              <Minus className="size-3.5" />
                            </Button>
                            <Label
                              htmlFor={`grn-qty-${line.lineNumber}`}
                              className="sr-only"
                            >
                              Quantity arriving on line {line.lineNumber}
                            </Label>
                            <Input
                              id={`grn-qty-${line.lineNumber}`}
                              type="number"
                              min={0}
                              max={outstanding}
                              step="any"
                              inputMode="decimal"
                              disabled={!checked}
                              value={quantities[line.lineNumber] ?? ""}
                              onChange={(e) => setQuantity(line.lineNumber, e.target.value)}
                              className="h-8 w-20 sm:w-24 min-w-0 text-right tabular-nums"
                              aria-label={`Quantity arriving on line ${line.lineNumber}, ${line.itemName}`}
                            />
                            <Button
                              type="button"
                              variant="outline"
                              size="icon"
                              disabled={!checked || (quantityFor(line) ?? 0) >= outstanding}
                              onClick={() => stepQuantity(line, 1)}
                              aria-label={`Increase quantity for ${line.itemName}`}
                              className="size-8 shrink-0"
                            >
                              <Plus className="size-3.5" />
                            </Button>
                          </div>

                          <div className="min-w-[72px] text-right text-xs">
                            <p className="text-muted-foreground tabular-nums">
                              of {formatQuantity(outstanding)}
                            </p>
                            <p className="font-medium text-foreground tabular-nums">
                              {formatMoney(computedAmount, order?.currency)}
                            </p>
                          </div>
                        </div>
                      </li>
                    );
                  })}
                </ul>

                {receivedLines.length > 0 && (
                  <details className="rounded-md border border-border">
                    <summary className="cursor-pointer px-3 py-2 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                      {receivedLines.length} line
                      {receivedLines.length === 1 ? "" : "s"} already complete
                    </summary>
                    <ul className="divide-y divide-border border-t border-border">
                      {receivedLines.map((line) => (
                        <li
                          key={line.id}
                          className="flex items-center justify-between gap-3 px-3 py-2 text-sm"
                        >
                          <span className="text-muted-foreground min-w-0 truncate">
                            {line.lineNumber}. {line.itemName}
                          </span>
                          <span className="shrink-0 text-xs text-muted-foreground">
                            {formatQuantity(line.receivedQuantity)} {line.uomCode}{" "}
                            received
                          </span>
                        </li>
                      ))}
                    </ul>
                  </details>
                )}
              </div>

              {/* Card 3: Notes */}
              <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                  Notes
                </h3>
                <div className="min-w-0 space-y-1.5">
                  <Label htmlFor="grn-notes" className="text-xs font-medium">
                    Arrival remarks <span className="font-normal text-muted-foreground">(optional)</span>
                  </Label>
                  <Textarea
                    id="grn-notes"
                    rows={2}
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    placeholder="Condition on arrival, shortages, damage…"
                    className="w-full min-w-0"
                  />
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Sticky Footer */}
        <DialogFooter className="shrink-0 border-t bg-background px-4 py-3 sm:px-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="text-xs text-muted-foreground sm:text-sm min-w-0">
            Receiving{" "}
            <span className="font-medium text-foreground">
              {selectedLines.length} item{selectedLines.length === 1 ? "" : "s"}
            </span>{" "}
            · Total{" "}
            <span className="font-semibold text-foreground tabular-nums">
              {selectedValue}
            </span>
          </div>

          <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2 w-full sm:w-auto">
            <Button
              type="button"
              variant="outline"
              onClick={() => onOpenChange(false)}
              disabled={isLoading}
              className="w-full sm:w-auto"
            >
              Cancel
            </Button>
            <Button
              type="button"
              onClick={handleRecord}
              disabled={
                isLoading ||
                selectedLines.length === 0 ||
                !hasValidWarehouseSelection
              }
              className="w-full sm:w-auto"
            >
              {isLoading ? (
                <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />
              ) : (
                <Truck className="mr-2 size-4" aria-hidden="true" />
              )}
              Record receipt
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
