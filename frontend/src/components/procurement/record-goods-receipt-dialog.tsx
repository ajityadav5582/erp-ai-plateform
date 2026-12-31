"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Loader2, Minus, Plus, Truck, X } from "lucide-react";
import { toast } from "sonner";
import {
  useAllocateLandedCostsMutation,
  useRecordGoodsReceiptMutation,
  type GoodsReceipt,
  type GoodsReceiptLineRequest,
  type LandedCostAllocationMethod,
} from "@/services/goods-receipt.service";
import { safeAdToBsISO } from "@/lib/nepali-date";
import type {
  PurchaseOrder,
  PurchaseOrderLine,
} from "@/services/purchase-order.service";
import {
  useGetWarehousesQuery,
  NON_RECEIVING_WAREHOUSE_TYPES,
  formatWarehouseType,
} from "@/services/warehouse.service";
import { useGetActiveItemsQuery, type ItemListResponse } from "@/services/item.service";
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
  const [freeQtys, setFreeQtys] = useState<Record<number, string>>({});
  const [receiptDate, setReceiptDate] = useState("");
  const [deliveryChallanNo, setDeliveryChallanNo] = useState("");
  const [notes, setNotes] = useState("");
  const [warehouseId, setWarehouseId] = useState("");
  const [lineWarehouseIds, setLineWarehouseIds] = useState<Record<number, string>>(
    {}
  );
  const [lineLots, setLineLots] = useState<
    Record<
      number,
      {
        batchNumber: string;
        manufacturedDate: string;
        expiryDate: string;
        serialNumbersText: string;
        customsValue: string;
        customsDuty: string;
        volumeCbm: string;
        weightKg: string;
      }
    >
  >({});
  const [isImport, setIsImport] = useState(false);
  const [customsDeclarationNo, setCustomsDeclarationNo] = useState("");
  const [customsDeclarationDate, setCustomsDeclarationDate] = useState("");
  const [allocateLanded, setAllocateLanded] = useState(false);
  const [allocationMethod, setAllocationMethod] = useState<LandedCostAllocationMethod>("BY_AMOUNT");
  const [landedCharges, setLandedCharges] = useState<
    Array<{ id: string; chargeType: string; amount: string; referenceNumber: string }>
  >([{ id: "lc-1", chargeType: "FREIGHT", amount: "", referenceNumber: "" }]);
  const hasManualWarehouseRef = useRef(false);

  const [record, { isLoading }] = useRecordGoodsReceiptMutation();
  const [allocateLandedCosts] = useAllocateLandedCostsMutation();
  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);
  const effectiveBranchId = order?.branchId ?? activeBranchId ?? null;

  const { data: branchDetail } = useGetBranchQuery(effectiveBranchId ?? 0, {
    skip: !open || !effectiveBranchId,
  });

  const { data: warehouseData } = useGetWarehousesQuery(
    { page: 0, size: 100, sort: "name,asc" },
    { skip: !open }
  );

  const { data: itemsPage } = useGetActiveItemsQuery(
    { page: 0, size: 500, sort: "nameEn,asc" },
    { skip: !open }
  );

  const itemById = useMemo(() => {
    const map = new Map<number, ItemListResponse>();
    for (const item of itemsPage?.content ?? []) {
      map.set(item.id, item);
    }
    return map;
  }, [itemsPage]);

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
    setFreeQtys({});
    setReceiptDate(new Date().toISOString().slice(0, 10));
    setDeliveryChallanNo("");
    setNotes("");
    setWarehouseId("");
    setLineWarehouseIds({});
    setLineLots({});
    setIsImport(false);
    setCustomsDeclarationNo("");
    setCustomsDeclarationDate("");
    setAllocateLanded(false);
    setAllocationMethod("BY_AMOUNT");
    setLandedCharges([{ id: `lc-${Date.now()}`, chargeType: "FREIGHT", amount: "", referenceNumber: "" }]);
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
      const itemMeta = itemById.get(line.itemId);
      const lot = lineLots[line.lineNumber];
      const isBatchTracked =
        itemMeta != null &&
        itemMeta.itemType !== "SERVICE" &&
        itemMeta.itemType !== "FINISHED_GOODS" &&
        Boolean(itemMeta.isBatchTracked || itemMeta.isExpiryTracked);
      const isExpiryRequired = Boolean(itemMeta?.isExpiryTracked);
      const isSerialTracked =
        itemMeta != null &&
        itemMeta.itemType !== "SERVICE" &&
        itemMeta.itemType !== "FINISHED_GOODS" &&
        itemMeta.itemType !== "RAW_MATERIAL" &&
        Boolean(itemMeta.isSerialTracked);

      if (isBatchTracked && !(lot?.batchNumber ?? "").trim()) {
        toast.error(`Batch number is required for ${line.itemName}`);
        return;
      }
      if (isExpiryRequired && !(lot?.expiryDate ?? "").trim()) {
        toast.error(`Expiry date is required for ${line.itemName}`);
        return;
      }
      const serials = (lot?.serialNumbersText ?? "")
        .split(/[\n,]+/)
        .map((s) => s.trim())
        .filter(Boolean);
      if (isSerialTracked && serials.length !== quantity) {
        toast.error(
          `Enter ${quantity} serial number(s) for ${line.itemName} (currently ${serials.length}).`
        );
        return;
      }

      const parsedCustomsVal = lot?.customsValue ? Number(lot.customsValue) : undefined;
      const parsedCustomsDuty = lot?.customsDuty ? Number(lot.customsDuty) : undefined;
      const parsedVol = lot?.volumeCbm ? Number(lot.volumeCbm) : undefined;
      const parsedWeight = lot?.weightKg ? Number(lot.weightKg) : undefined;
      const rawFree = freeQtys[line.lineNumber];
      const parsedFree = rawFree ? Number(rawFree) : 0;
      if (rawFree && (!Number.isFinite(parsedFree) || parsedFree < 0)) {
        toast.error(`Invalid free quantity on line ${line.lineNumber} (${line.itemName}).`);
        return;
      }

      arriving.push({
        lineNumber: line.lineNumber,
        receivedQuantity: quantity,
        ...(parsedFree > 0 ? { freeQty: parsedFree } : {}),
        ...(lineWarehouseId ? { warehouseId: Number(lineWarehouseId) } : {}),
        ...(isBatchTracked
          ? {
              batchNumber: lot?.batchNumber.trim(),
              ...(lot?.manufacturedDate ? { manufacturedDate: lot.manufacturedDate } : {}),
              ...(lot?.expiryDate ? { expiryDate: lot.expiryDate } : {}),
            }
          : {}),
        ...(isSerialTracked ? { serialNumbers: serials } : {}),
        ...(isImport && parsedCustomsVal !== undefined && Number.isFinite(parsedCustomsVal)
          ? { customsValue: parsedCustomsVal }
          : {}),
        ...(isImport && parsedCustomsDuty !== undefined && Number.isFinite(parsedCustomsDuty) && parsedCustomsDuty > 0
          ? { customsDuty: parsedCustomsDuty }
          : {}),
        ...(allocateLanded && allocationMethod === "BY_VOLUME" && parsedVol !== undefined && Number.isFinite(parsedVol)
          ? { volumeCbm: parsedVol }
          : {}),
        ...(allocateLanded && allocationMethod === "BY_WEIGHT" && parsedWeight !== undefined && Number.isFinite(parsedWeight)
          ? { weightKg: parsedWeight }
          : {}),
      });
    }

    const validExpenses = allocateLanded
      ? landedCharges
          .map((ch) => ({
            chargeType: ch.chargeType.trim() || "FREIGHT",
            amount: Number(ch.amount),
            ...(ch.referenceNumber.trim() ? { referenceNumber: ch.referenceNumber.trim() } : {}),
          }))
          .filter((ch) => Number.isFinite(ch.amount) && ch.amount > 0)
      : [];

    if (allocateLanded && validExpenses.length > 0 && allocationMethod === "BY_VOLUME") {
      const totalCbm = arriving.reduce((acc, l) => acc + (l.volumeCbm ?? 0), 0);
      if (totalCbm <= 0) {
        toast.error("Enter Volume (CBM) on at least one received line to split BY_VOLUME");
        return;
      }
    }
    if (allocateLanded && validExpenses.length > 0 && allocationMethod === "BY_WEIGHT") {
      const totalKg = arriving.reduce((acc, l) => acc + (l.weightKg ?? 0), 0);
      if (totalKg <= 0) {
        toast.error("Enter Weight (kg) on at least one received line to split BY_WEIGHT");
        return;
      }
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
        ...(isImport
          ? {
              isImport: true,
              ...(customsDeclarationNo.trim()
                ? { customsDeclarationNo: customsDeclarationNo.trim() }
                : {}),
              ...(customsDeclarationDate
                ? {
                    customsDeclarationDate,
                    ...(safeAdToBsISO(customsDeclarationDate)
                      ? { customsDeclarationDateNp: safeAdToBsISO(customsDeclarationDate)! }
                      : {}),
                  }
                : {}),
            }
          : {}),
      }).unwrap();

      if (allocateLanded && validExpenses.length > 0) {
        await allocateLandedCosts({
          goodsReceiptId: receipt.id,
          allocationMethod,
          expenses: validExpenses,
        }).unwrap();
      }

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
                    const itemMeta = itemById.get(line.itemId);
                    const isBatchLine =
                      itemMeta != null &&
                      itemMeta.itemType !== "SERVICE" &&
                      itemMeta.itemType !== "FINISHED_GOODS" &&
                      Boolean(itemMeta.isBatchTracked || itemMeta.isExpiryTracked);
                    const isSerialLine =
                      itemMeta != null &&
                      itemMeta.itemType !== "SERVICE" &&
                      itemMeta.itemType !== "FINISHED_GOODS" &&
                      itemMeta.itemType !== "RAW_MATERIAL" &&
                      Boolean(itemMeta.isSerialTracked);
                    const lot = lineLots[line.lineNumber] ?? {
                      batchNumber: "",
                      manufacturedDate: "",
                      expiryDate: "",
                      serialNumbersText: "",
                      customsValue: "",
                      customsDuty: "",
                      volumeCbm: "",
                      weightKg: "",
                    };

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

                            {checked && isBatchLine && (
                              <div className="mt-2 grid grid-cols-1 gap-2 rounded-md border border-border/70 bg-muted/20 p-2 sm:grid-cols-3">
                                <div>
                                  <Label className="text-[11px] text-muted-foreground">
                                    Batch No. *
                                  </Label>
                                  <Input
                                    className="mt-0.5 h-8 text-xs font-mono"
                                    placeholder="e.g. BATCH-01"
                                    value={lot.batchNumber}
                                    onChange={(e) =>
                                      setLineLots((prev) => ({
                                        ...prev,
                                        [line.lineNumber]: {
                                          ...lot,
                                          batchNumber: e.target.value,
                                        },
                                      }))
                                    }
                                  />
                                </div>
                                <div>
                                  <Label className="text-[11px] text-muted-foreground">
                                    Mfg Date
                                  </Label>
                                  <Input
                                    type="date"
                                    className="mt-0.5 h-8 text-xs"
                                    value={lot.manufacturedDate}
                                    onChange={(e) =>
                                      setLineLots((prev) => ({
                                        ...prev,
                                        [line.lineNumber]: {
                                          ...lot,
                                          manufacturedDate: e.target.value,
                                        },
                                      }))
                                    }
                                  />
                                </div>
                                <div>
                                  <Label className="text-[11px] text-muted-foreground">
                                    Expiry Date{itemMeta?.isExpiryTracked ? " *" : ""}
                                  </Label>
                                  <Input
                                    type="date"
                                    className="mt-0.5 h-8 text-xs"
                                    value={lot.expiryDate}
                                    onChange={(e) =>
                                      setLineLots((prev) => ({
                                        ...prev,
                                        [line.lineNumber]: {
                                          ...lot,
                                          expiryDate: e.target.value,
                                        },
                                      }))
                                    }
                                  />
                                </div>
                              </div>
                            )}

                            {checked && isSerialLine && (
                              <div className="mt-2 rounded-md border border-border/70 bg-muted/20 p-2">
                                <Label className="text-[11px] text-muted-foreground">
                                  Serial Numbers ({quantityFor(line) ?? 0} required — comma or newline separated) *
                                </Label>
                                <Textarea
                                  rows={2}
                                  className="mt-1 text-xs font-mono"
                                  placeholder="SN-1001, SN-1002"
                                  value={lot.serialNumbersText}
                                  onChange={(e) =>
                                    setLineLots((prev) => ({
                                      ...prev,
                                      [line.lineNumber]: {
                                        ...lot,
                                        serialNumbersText: e.target.value,
                                      },
                                    }))
                                  }
                                />
                              </div>
                            )}

                            {checked && (isImport || (allocateLanded && (allocationMethod === "BY_VOLUME" || allocationMethod === "BY_WEIGHT"))) && (
                              <div className="mt-2 grid grid-cols-2 gap-2 rounded-md border border-border/70 bg-muted/20 p-2 sm:grid-cols-4">
                                {isImport && (
                                  <>
                                    <div>
                                      <Label className="text-[11px] text-muted-foreground">Customs Value</Label>
                                      <Input
                                        type="number"
                                        min="0"
                                        step="0.01"
                                        placeholder="Auto"
                                        className="mt-0.5 h-8 text-xs font-mono"
                                        value={lot.customsValue}
                                        onChange={(e) =>
                                          setLineLots((prev) => ({
                                            ...prev,
                                            [line.lineNumber]: { ...lot, customsValue: e.target.value },
                                          }))
                                        }
                                      />
                                    </div>
                                    <div>
                                      <Label className="text-[11px] text-muted-foreground">Customs Duty</Label>
                                      <Input
                                        type="number"
                                        min="0"
                                        step="0.01"
                                        placeholder="0.00"
                                        className="mt-0.5 h-8 text-xs font-mono"
                                        value={lot.customsDuty}
                                        onChange={(e) =>
                                          setLineLots((prev) => ({
                                            ...prev,
                                            [line.lineNumber]: { ...lot, customsDuty: e.target.value },
                                          }))
                                        }
                                      />
                                    </div>
                                  </>
                                )}
                                {allocateLanded && allocationMethod === "BY_VOLUME" && (
                                  <div>
                                    <Label className="text-[11px] text-muted-foreground">Volume (CBM) *</Label>
                                    <Input
                                      type="number"
                                      min="0"
                                      step="0.0001"
                                      placeholder="0.0000"
                                      className="mt-0.5 h-8 text-xs font-mono"
                                      value={lot.volumeCbm}
                                      onChange={(e) =>
                                        setLineLots((prev) => ({
                                          ...prev,
                                          [line.lineNumber]: { ...lot, volumeCbm: e.target.value },
                                        }))
                                      }
                                    />
                                  </div>
                                )}
                                {allocateLanded && allocationMethod === "BY_WEIGHT" && (
                                  <div>
                                    <Label className="text-[11px] text-muted-foreground">Weight (kg) *</Label>
                                    <Input
                                      type="number"
                                      min="0"
                                      step="0.0001"
                                      placeholder="0.0000"
                                      className="mt-0.5 h-8 text-xs font-mono"
                                      value={lot.weightKg}
                                      onChange={(e) =>
                                        setLineLots((prev) => ({
                                          ...prev,
                                          [line.lineNumber]: { ...lot, weightKg: e.target.value },
                                        }))
                                      }
                                    />
                                  </div>
                                )}
                              </div>
                            )}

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

                          <div className="flex flex-col items-end gap-0.5">
                            <Label
                              htmlFor={`grn-free-${line.lineNumber}`}
                              className="text-[10px] text-muted-foreground"
                            >
                              Free Qty
                            </Label>
                            <Input
                              id={`grn-free-${line.lineNumber}`}
                              type="number"
                              min={0}
                              step="any"
                              inputMode="decimal"
                              placeholder="0"
                              disabled={!checked}
                              value={freeQtys[line.lineNumber] ?? ""}
                              onChange={(e) =>
                                setFreeQtys((prev) => ({
                                  ...prev,
                                  [line.lineNumber]: e.target.value,
                                }))
                              }
                              className="h-8 w-16 text-right tabular-nums text-xs"
                              aria-label={`Free quantity on line ${line.lineNumber}, ${line.itemName}`}
                            />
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

              {/* Progressive disclosure: Import & Landed Costs */}
              <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
                <div className="flex flex-wrap gap-4">
                  <label className="inline-flex items-center gap-2 text-xs font-medium cursor-pointer">
                    <Checkbox
                      checked={isImport}
                      onCheckedChange={(v) => setIsImport(Boolean(v))}
                    />
                    <span>Import (प्रज्ञापन पत्र / Customs Declaration)</span>
                  </label>

                  <label className="inline-flex items-center gap-2 text-xs font-medium cursor-pointer">
                    <Checkbox
                      checked={allocateLanded}
                      onCheckedChange={(v) => setAllocateLanded(Boolean(v))}
                    />
                    <span>Allocate Landed Costs (Freight / Clearing / Insurance)</span>
                  </label>
                </div>

                {isImport && (
                  <div className="grid gap-3 rounded-md border border-border/70 bg-muted/20 p-3 sm:grid-cols-2">
                    <div className="space-y-1">
                      <Label className="text-xs text-muted-foreground">
                        Declaration No. (प्रज्ञापन पत्र नं.)
                      </Label>
                      <Input
                        className="h-8 text-xs font-mono"
                        placeholder="e.g. CUS-2083-00412"
                        value={customsDeclarationNo}
                        onChange={(e) => setCustomsDeclarationNo(e.target.value)}
                      />
                    </div>
                    <div className="space-y-1">
                      <Label className="text-xs text-muted-foreground">
                        Declaration Date (AD)
                        {customsDeclarationDate && safeAdToBsISO(customsDeclarationDate) && (
                          <span className="ml-2 font-mono text-[10px] text-primary">
                            BS: {safeAdToBsISO(customsDeclarationDate)}
                          </span>
                        )}
                      </Label>
                      <Input
                        type="date"
                        className="h-8 text-xs"
                        value={customsDeclarationDate}
                        onChange={(e) => setCustomsDeclarationDate(e.target.value)}
                      />
                    </div>
                  </div>
                )}

                {allocateLanded && (
                  <div className="space-y-3 rounded-md border border-border/70 bg-muted/20 p-3">
                    <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                      <Label className="text-xs font-medium">Split method</Label>
                      <Select
                        value={allocationMethod}
                        onValueChange={(v) => setAllocationMethod(v as LandedCostAllocationMethod)}
                      >
                        <SelectTrigger className="h-8 w-full sm:w-56 text-xs">
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="BY_AMOUNT">Value (BY_AMOUNT)</SelectItem>
                          <SelectItem value="BY_QUANTITY">Quantity (BY_QUANTITY)</SelectItem>
                          <SelectItem value="BY_VOLUME">Volume — CBM (BY_VOLUME)</SelectItem>
                          <SelectItem value="BY_WEIGHT">Weight — kg (BY_WEIGHT)</SelectItem>
                        </SelectContent>
                      </Select>
                    </div>

                    <div className="space-y-2">
                      {landedCharges.map((ch, idx) => (
                        <div key={ch.id} className="grid grid-cols-1 gap-2 sm:grid-cols-[1fr_7rem_1fr_auto] items-center">
                          <Select
                            value={ch.chargeType}
                            onValueChange={(v) =>
                              setLandedCharges((prev) =>
                                prev.map((row, i) => (i === idx ? { ...row, chargeType: v } : row))
                              )
                            }
                          >
                            <SelectTrigger className="h-8 text-xs">
                              <SelectValue />
                            </SelectTrigger>
                            <SelectContent>
                              <SelectItem value="FREIGHT">Sea / Air Freight</SelectItem>
                              <SelectItem value="CLEARING">Clearing Agent</SelectItem>
                              <SelectItem value="INSURANCE">Insurance</SelectItem>
                              <SelectItem value="OTHER">Other Landed Charge</SelectItem>
                            </SelectContent>
                          </Select>
                          <Input
                            type="number"
                            min="0"
                            step="0.01"
                            placeholder="Amount"
                            className="h-8 text-xs font-mono"
                            value={ch.amount}
                            onChange={(e) =>
                              setLandedCharges((prev) =>
                                prev.map((row, i) => (i === idx ? { ...row, amount: e.target.value } : row))
                              )
                            }
                          />
                          <Input
                            placeholder="Bill / Ref No."
                            className="h-8 text-xs"
                            value={ch.referenceNumber}
                            onChange={(e) =>
                              setLandedCharges((prev) =>
                                prev.map((row, i) => (i === idx ? { ...row, referenceNumber: e.target.value } : row))
                              )
                            }
                          />
                          <Button
                            type="button"
                            variant="ghost"
                            size="icon"
                            className="size-8"
                            disabled={landedCharges.length <= 1}
                            onClick={() =>
                              setLandedCharges((prev) => prev.filter((_, i) => i !== idx))
                            }
                          >
                            <X className="size-3.5" />
                          </Button>
                        </div>
                      ))}
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        className="h-7 text-xs"
                        onClick={() =>
                          setLandedCharges((prev) => [
                            ...prev,
                            { id: `lc-${Date.now()}`, chargeType: "CLEARING", amount: "", referenceNumber: "" },
                          ])
                        }
                      >
                        <Plus className="mr-1 size-3" /> Add Charge
                      </Button>
                    </div>
                  </div>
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
