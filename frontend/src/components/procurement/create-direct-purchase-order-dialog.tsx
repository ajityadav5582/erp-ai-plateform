"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import {
  CheckCircle2,
  Loader2,
  Package,
  Plus,
  ShoppingCart,
  Trash2,
  X,
} from "lucide-react";
import { toast } from "sonner";
import {
  useCreateDirectPurchaseOrderMutation,
  useSubmitPurchaseOrderMutation,
  type PurchaseOrder,
} from "@/services/purchase-order.service";
import {
  useGetSuppliersQuery,
  type SupplierListResponse,
} from "@/services/supplier.service";
import {
  useGetActiveItemsQuery,
  type ItemListResponse,
} from "@/services/item.service";
import { useAppSelector } from "@/store/hooks";
import { useGetBranchesQuery, useGetBranchQuery } from "@/services/branch.service";
import {
  useGetWarehousesQuery,
  NON_RECEIVING_WAREHOUSE_TYPES,
} from "@/services/warehouse.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatMoney } from "@/lib/procurement-format";
import { SupplierCombobox } from "@/components/procurement/supplier-combobox";
import { ItemCombobox } from "@/components/requisitions/item-combobox";
import { todayISO, safeAdToBsISO } from "@/lib/nepali-date";

import { Button } from "@/components/ui/button";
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
import { Textarea } from "@/components/ui/textarea";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Badge } from "@/components/ui/badge";

interface OrderLineState {
  id: string; // client-side key
  itemId: number | null;
  item: ItemListResponse | null;
  quantity: number | "";
  unitPrice: number | "";
  discountPercentage: number | "";
  taxRate: number | "";
  notes: string;
}

const createInitialLine = (): OrderLineState => ({
  id: `line-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
  itemId: null,
  item: null,
  quantity: 1,
  unitPrice: "",
  discountPercentage: 0,
  taxRate: 13,
  notes: "",
});

interface CreateDirectPurchaseOrderDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onCreated?: (order: PurchaseOrder) => void;
}

export function CreateDirectPurchaseOrderDialog({
  open,
  onOpenChange,
  onCreated,
}: CreateDirectPurchaseOrderDialogProps) {
  // Master data queries
  const { data: suppliersPage, isLoading: suppliersLoading } = useGetSuppliersQuery(
    { page: 0, size: 250, sort: "name,asc" },
    { skip: !open }
  );
  const suppliers = suppliersPage?.content ?? [];

  const { data: itemsPage } = useGetActiveItemsQuery(
    { page: 0, size: 250, sort: "nameEn,asc" },
    { skip: !open }
  );
  const items = useMemo(() => itemsPage?.content ?? [], [itemsPage]);

  const { data: branchesPage } = useGetBranchesQuery(
    { page: 0, size: 100 },
    { skip: !open }
  );
  const branches = useMemo(() => branchesPage?.content ?? [], [branchesPage]);

  const { data: warehousesPage } = useGetWarehousesQuery(
    { page: 0, size: 100 },
    { skip: !open }
  );
  const warehouses = useMemo(
    () =>
      (warehousesPage?.content ?? []).filter(
        (w) =>
          w.isActive &&
          (!w.type ||
            !NON_RECEIVING_WAREHOUSE_TYPES.includes(
              w.type as (typeof NON_RECEIVING_WAREHOUSE_TYPES)[number]
            ))
      ),
    [warehousesPage]
  );

  // Form State
  const [selectedSupplier, setSelectedSupplier] = useState<SupplierListResponse | null>(null);
  const [branchId, setBranchId] = useState<string>("");
  const [warehouseId, setWarehouseId] = useState<string>("");
  const [orderDate, setOrderDate] = useState<string>(todayISO());
  const [expectedDeliveryDate, setExpectedDeliveryDate] = useState<string>("");
  const [reference, setReference] = useState<string>("");
  const [notes, setNotes] = useState<string>("");
  const [currency] = useState<string>("NPR");
  const [lines, setLines] = useState<OrderLineState[]>([createInitialLine()]);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const hasManualWarehouseRef = useRef(false);

  // Mutations
  const [createDirectOrder, { isLoading: isCreating }] = useCreateDirectPurchaseOrderMutation();
  const [submitOrder, { isLoading: isSubmitting }] = useSubmitPurchaseOrderMutation();

  const isSaving = isCreating || isSubmitting;
  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);
  const availableBranches = useAppSelector((state) => state.branch.availableBranches);
  const effectiveBranchId = branchId ? Number(branchId) : activeBranchId;
  const { data: branchDetail } = useGetBranchQuery(effectiveBranchId ?? 0, {
    skip: !open || !effectiveBranchId,
  });

  // Reset form only when dialog opens
  useEffect(() => {
    if (!open) return;
    hasManualWarehouseRef.current = false;
    setSelectedSupplier(null);
    setBranchId("");
    setWarehouseId("");
    setOrderDate(todayISO());
    setExpectedDeliveryDate("");
    setReference("");
    setNotes("");
    setLines([createInitialLine()]);
    setErrors({});
  }, [open]);

  // Seed default branch once branch options resolve
  useEffect(() => {
    if (!open || branchId) return;
    const preferred =
      (activeBranchId != null && availableBranches.find((b) => b.id === activeBranchId)) ||
      (activeBranchId != null && branches.find((b) => b.id === activeBranchId)) ||
      availableBranches[0] ||
      branches[0];
    if (preferred) {
      setBranchId(String(preferred.id));
    }
  }, [open, branchId, branches, availableBranches, activeBranchId]);

  // Auto-select branch primary/default warehouse once warehouses resolve
  useEffect(() => {
    if (!open || hasManualWarehouseRef.current || warehouses.length === 0) return;
    const branchDefaultId = branchDetail?.defaultWarehouseId;
    const resolvedBranchId = branchId ? Number(branchId) : activeBranchId;
    const preferred =
      (branchDefaultId != null
        ? warehouses.find((w) => w.id === branchDefaultId)
        : undefined) ??
      (resolvedBranchId != null
        ? warehouses.find((w) => w.branchId === resolvedBranchId && w.isDefault)
        : undefined) ??
      warehouses.find((w) => w.isDefault) ??
      (resolvedBranchId != null
        ? warehouses.find((w) => w.branchId === resolvedBranchId)
        : undefined) ??
      warehouses[0];

    if (preferred) {
      setWarehouseId(String(preferred.id));
    }
  }, [open, warehouses, branchDetail?.defaultWarehouseId, branchId, activeBranchId]);

  // Derived financial computations
  const calculations = useMemo(() => {
    let subtotal = 0;
    let totalDiscount = 0;
    let totalTax = 0;

    const computedLines = lines.map((l) => {
      const q = typeof l.quantity === "number" ? l.quantity : 0;
      const p = typeof l.unitPrice === "number" ? l.unitPrice : 0;
      const d = typeof l.discountPercentage === "number" ? l.discountPercentage : 0;
      const t = typeof l.taxRate === "number" ? l.taxRate : 0;

      const gross = q * p;
      const disc = gross * (d / 100);
      const net = Math.max(0, gross - disc);
      const tax = net * (t / 100);
      const total = net + tax;

      subtotal += gross;
      totalDiscount += disc;
      totalTax += tax;

      return {
        gross,
        discountAmount: disc,
        netAmount: net,
        taxAmount: tax,
        lineTotal: total,
      };
    });

    const grandTotal = subtotal - totalDiscount + totalTax;

    return {
      subtotal,
      totalDiscount,
      totalTax,
      grandTotal,
      computedLines,
    };
  }, [lines]);

  // Line item handlers
  const handleAddLine = () => {
    setLines((prev) => [...prev, createInitialLine()]);
  };

  const handleRemoveLine = (index: number) => {
    if (lines.length <= 1) {
      // Clear line instead of removing last
      setLines([createInitialLine()]);
      return;
    }
    setLines((prev) => prev.filter((_, i) => i !== index));
  };

  const handleSelectItem = (index: number, item: ItemListResponse) => {
    setLines((prev) =>
      prev.map((l, i) => {
        if (i !== index) return l;
        const defaultTax = item.taxabilityType === "EXEMPT" || item.taxabilityType === "ZERO_RATED" ? 0 : 13;
        const rawPrice = item.purchasePrice ?? item.sellingPrice;
        const defaultPrice: number | "" = typeof rawPrice === "number" ? rawPrice : "";
        return {
          ...l,
          itemId: item.id,
          item,
          unitPrice: defaultPrice,
          taxRate: defaultTax,
        };
      })
    );
  };

  const handleUpdateLine = (
    index: number,
    field: keyof OrderLineState,
    value: string | number
  ) => {
    setLines((prev) =>
      prev.map((l, i) => {
        if (i !== index) return l;
        return { ...l, [field]: value };
      })
    );
  };

  // Validation
  const validateForm = (): boolean => {
    const newErrors: Record<string, string> = {};

    if (!selectedSupplier) {
      newErrors.supplier = "Supplier is required";
    }

    if (!orderDate) {
      newErrors.orderDate = "Order date is required";
    }

    if (lines.length === 0) {
      newErrors.lines = "At least one order line is required";
    } else {
      lines.forEach((l, idx) => {
        if (!l.itemId) {
          newErrors[`line_${idx}_item`] = "Item must be selected";
        }
        if (typeof l.quantity !== "number" || l.quantity <= 0) {
          newErrors[`line_${idx}_qty`] = "Qty > 0";
        }
        if (typeof l.unitPrice !== "number" || l.unitPrice < 0) {
          newErrors[`line_${idx}_price`] = "Price >= 0";
        }
      });
    }

    setErrors(newErrors);
    if (Object.keys(newErrors).length > 0) {
      toast.error("Please correct the highlighted errors before saving");
      return false;
    }
    return true;
  };

  const handleSave = async (autoSubmit: boolean) => {
    if (!validateForm()) return;
    if (!selectedSupplier) return;

    const selectedWarehouse = warehouseId
      ? warehouses.find((w) => String(w.id) === warehouseId)
      : undefined;

    const payload = {
      supplierId: selectedSupplier.id,
      supplierCode: selectedSupplier.code,
      supplierName: selectedSupplier.name,
      orderDate,
      expectedDeliveryDate: expectedDeliveryDate || undefined,
      branchId: branchId ? Number(branchId) : undefined,
      warehouseId: selectedWarehouse ? selectedWarehouse.id : warehouseId ? Number(warehouseId) : undefined,
      warehouseCode: selectedWarehouse?.code,
      warehouseName: selectedWarehouse?.name,
      currency,
      reference: reference.trim() || undefined,
      notes: notes.trim() || undefined,
      lines: lines.map((l) => ({
        itemId: l.itemId!,
        itemCode: l.item?.sku,
        itemName: l.item?.nameEn,
        uomCode: l.item?.uomCode ?? undefined,
        unitId: l.item?.uomId ?? undefined,
        quantity: Number(l.quantity),
        unitPrice: Number(l.unitPrice),
        discountPercentage: Number(l.discountPercentage || 0),
        taxRate: Number(l.taxRate || 0),
        notes: l.notes.trim() || undefined,
      })),
    };

    try {
      const createdOrder = await createDirectOrder(payload).unwrap();

      if (autoSubmit) {
        try {
          const submitted = await submitOrder(createdOrder.id).unwrap();
          toast.success(`Purchase order ${submitted.poNumber} created and submitted for approval!`);
          onCreated?.(submitted);
        } catch (subErr) {
          toast.warning(
            `Purchase order ${createdOrder.poNumber} created as draft, but auto-submission failed: ${getApiErrorMessage(subErr)}`
          );
          onCreated?.(createdOrder);
        }
      } else {
        toast.success(`Direct purchase order ${createdOrder.poNumber} created as Draft`);
        onCreated?.(createdOrder);
      }

      onOpenChange(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent
        showCloseButton={false}
        className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl"
      >
        <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
          <div className="flex items-start justify-between gap-3">
            <div className="flex min-w-0 flex-1 items-start gap-3">
              <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <ShoppingCart className="size-4" />
              </div>
              <div className="min-w-0 flex-1 space-y-0.5 text-left">
                <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                  Create Direct Purchase Order
                </DialogTitle>
                <DialogDescription className="text-xs sm:text-sm text-muted-foreground">
                  Issue a direct commercial order to a vendor.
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
          {/* Card 1: Supplier & Scope */}
          <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
            <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
              Supplier & Scope
            </h3>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {/* Supplier Selector */}
              <div className="min-w-0 space-y-1.5 sm:col-span-2">
                <Label className="text-xs font-medium">
                  Supplier <span className="text-destructive">*</span>
                </Label>
                <SupplierCombobox
                  value={selectedSupplier?.id ?? null}
                  suppliers={suppliers}
                  isLoading={suppliersLoading}
                  onSelect={(s) => {
                    setSelectedSupplier(s);
                    if (errors.supplier) {
                      setErrors((prev) => {
                        const next = { ...prev };
                        delete next.supplier;
                        return next;
                      });
                    }
                  }}
                  error={!!errors.supplier}
                  placeholder="Search vendor / supplier…"
                  className="w-full min-w-0"
                />
                {errors.supplier && (
                  <p className="text-[11px] text-destructive">{errors.supplier}</p>
                )}
              </div>

              {/* Branch */}
              <div className="min-w-0 space-y-1.5">
                <Label className="text-xs font-medium">Issuing Branch</Label>
                <Select value={branchId} onValueChange={setBranchId}>
                  <SelectTrigger className="w-full min-w-0 text-xs">
                    <SelectValue placeholder="Select branch…" />
                  </SelectTrigger>
                  <SelectContent>
                    {branches.map((b) => (
                      <SelectItem key={b.id} value={String(b.id)} className="text-xs">
                        {b.branchName} ({b.branchCode})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              {/* Warehouse Destination */}
              <div className="min-w-0 space-y-1.5">
                <Label className="text-xs font-medium">Destination Warehouse</Label>
                <Select
                  value={warehouseId}
                  onValueChange={(value) => {
                    hasManualWarehouseRef.current = true;
                    setWarehouseId(value);
                  }}
                >
                  <SelectTrigger className="w-full min-w-0 text-xs">
                    <SelectValue placeholder="Select warehouse…" />
                  </SelectTrigger>
                  <SelectContent>
                    {warehouses.map((w) => (
                      <SelectItem key={w.id} value={String(w.id)} className="text-xs">
                        {w.name} ({w.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>
          </div>

          {/* Card 2: Dates & Reference */}
          <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
            <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
              Dates & Reference
            </h3>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {/* Order Date (AD & BS) */}
              <div className="min-w-0 space-y-1.5">
                <Label className="text-xs font-medium">
                  Order Date <span className="text-destructive">*</span>
                </Label>
                <Input
                  type="date"
                  value={orderDate}
                  onChange={(e) => setOrderDate(e.target.value)}
                  className="w-full min-w-0 text-xs"
                />
                <p className="text-[10px] text-muted-foreground font-mono">
                  BS: {safeAdToBsISO(orderDate) || "—"}
                </p>
              </div>

              {/* Expected Delivery Date */}
              <div className="min-w-0 space-y-1.5">
                <Label className="text-xs font-medium">Expected Delivery</Label>
                <Input
                  type="date"
                  value={expectedDeliveryDate}
                  onChange={(e) => setExpectedDeliveryDate(e.target.value)}
                  className="w-full min-w-0 text-xs"
                />
              </div>

              {/* External Reference */}
              <div className="min-w-0 space-y-1.5 sm:col-span-2">
                <Label className="text-xs font-medium">Quotation / Ref No.</Label>
                <Input
                  placeholder="e.g. QUOTE-2026-99"
                  value={reference}
                  onChange={(e) => setReference(e.target.value)}
                  className="w-full min-w-0 text-xs"
                />
              </div>
            </div>
          </div>

          {/* Card 3: Line Items */}
          <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 min-w-0">
                <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                  Line Items
                </h3>
                <Badge variant="secondary" className="text-[10px] font-mono">
                  {lines.length} {lines.length === 1 ? "Item" : "Items"}
                </Badge>
              </div>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleAddLine}
                className="h-8 shrink-0 gap-1.5 text-xs text-primary hover:text-primary"
              >
                <Plus className="size-3.5" />
                <span>Add Item</span>
              </Button>
            </div>

            <div className="space-y-3">
              {lines.map((line, idx) => {
                const comp = calculations.computedLines[idx];
                const itemErr = errors[`line_${idx}_item`];
                const qtyErr = errors[`line_${idx}_qty`];
                const priceErr = errors[`line_${idx}_price`];

                return (
                  <div
                    key={line.id}
                    className="rounded-md border border-border/80 bg-background p-3 space-y-3"
                  >
                    <div className="flex items-center justify-between gap-2 border-b border-border/60 pb-2">
                      <div className="flex items-center gap-2 min-w-0">
                        <span className="flex size-5 shrink-0 items-center justify-center rounded bg-primary/10 font-mono text-[11px] font-semibold text-primary">
                          {idx + 1}
                        </span>
                        <span className="text-xs font-semibold text-muted-foreground uppercase tracking-wider">
                          Line #{idx + 1}
                        </span>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <div className="text-right font-mono text-xs font-semibold text-foreground tabular-nums">
                          {formatMoney(comp ? comp.lineTotal : 0, currency)}
                        </div>
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon"
                          onClick={() => handleRemoveLine(idx)}
                          className="size-7 text-muted-foreground hover:text-destructive hover:bg-destructive/10"
                          aria-label={`Remove line ${idx + 1}`}
                        >
                          <Trash2 className="size-3.5" />
                        </Button>
                      </div>
                    </div>

                    <div className="min-w-0 space-y-1">
                      <Label className="text-xs font-medium">
                        Item <span className="text-destructive">*</span>
                      </Label>
                      <ItemCombobox
                        value={line.itemId ? String(line.itemId) : ""}
                        items={items}
                        onSelect={(item) => handleSelectItem(idx, item)}
                        error={!!itemErr}
                        placeholder="Search item SKU / name…"
                        className="w-full min-w-0 text-xs"
                      />
                      {itemErr && (
                        <p className="text-[10px] text-destructive">{itemErr}</p>
                      )}
                      {line.item && (
                        <div className="flex flex-wrap items-center gap-1.5 text-[10px] text-muted-foreground">
                          <span>UOM: {line.item.uomCode || "PCS"}</span>
                          {line.item.taxabilityType && (
                            <span>• Tax: {line.item.taxabilityType}</span>
                          )}
                          {comp && comp.discountAmount > 0 && (
                            <span>• Net: {formatMoney(comp.netAmount, currency)}</span>
                          )}
                        </div>
                      )}
                    </div>

                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                      <div className="min-w-0 space-y-1">
                        <Label className="text-xs font-medium">
                          Quantity <span className="text-destructive">*</span>
                        </Label>
                        <Input
                          type="number"
                          min="0.001"
                          step="any"
                          value={line.quantity}
                          onChange={(e) =>
                            handleUpdateLine(
                              idx,
                              "quantity",
                              e.target.value === "" ? "" : Number(e.target.value)
                            )
                          }
                          className="h-8 w-full min-w-0 text-xs font-mono"
                        />
                        {qtyErr && (
                          <p className="text-[10px] text-destructive">{qtyErr}</p>
                        )}
                      </div>

                      <div className="min-w-0 space-y-1">
                        <Label className="text-xs font-medium">
                          Price ({currency}) <span className="text-destructive">*</span>
                        </Label>
                        <Input
                          type="number"
                          min="0"
                          step="any"
                          value={line.unitPrice}
                          onChange={(e) =>
                            handleUpdateLine(
                              idx,
                              "unitPrice",
                              e.target.value === "" ? "" : Number(e.target.value)
                            )
                          }
                          className="h-8 w-full min-w-0 text-xs font-mono"
                          placeholder="0.00"
                        />
                        {priceErr && (
                          <p className="text-[10px] text-destructive">{priceErr}</p>
                        )}
                      </div>

                      <div className="min-w-0 space-y-1">
                        <Label className="text-xs font-medium">Disc %</Label>
                        <Input
                          type="number"
                          min="0"
                          max="100"
                          value={line.discountPercentage}
                          onChange={(e) =>
                            handleUpdateLine(
                              idx,
                              "discountPercentage",
                              e.target.value === "" ? "" : Number(e.target.value)
                            )
                          }
                          className="h-8 w-full min-w-0 text-xs font-mono"
                          placeholder="0"
                        />
                      </div>

                      <div className="min-w-0 space-y-1">
                        <Label className="text-xs font-medium">VAT %</Label>
                        <Input
                          type="number"
                          min="0"
                          max="100"
                          value={line.taxRate}
                          onChange={(e) =>
                            handleUpdateLine(
                              idx,
                              "taxRate",
                              e.target.value === "" ? "" : Number(e.target.value)
                            )
                          }
                          className="h-8 w-full min-w-0 text-xs font-mono"
                          placeholder="13"
                        />
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Card 4: Notes & Totals */}
          <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
            <h3 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
              Notes & Summary
            </h3>

            <div className="min-w-0 space-y-1.5">
              <Label className="text-xs font-medium">Notes / Terms & Conditions</Label>
              <Textarea
                placeholder="Commercial terms, payment agreements, or delivery instructions…"
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                rows={2}
                className="w-full min-w-0 text-xs"
              />
            </div>

            <div className="rounded-md border border-border/70 bg-muted/30 p-3 space-y-2">
              <div className="flex justify-between gap-3 text-xs text-muted-foreground">
                <span>Subtotal (Gross)</span>
                <span className="font-mono text-foreground font-medium tabular-nums">
                  {formatMoney(calculations.subtotal, currency)}
                </span>
              </div>
              {calculations.totalDiscount > 0 && (
                <div className="flex justify-between gap-3 text-xs text-emerald-600 dark:text-emerald-400">
                  <span>Discount</span>
                  <span className="font-mono font-medium tabular-nums">
                    -{formatMoney(calculations.totalDiscount, currency)}
                  </span>
                </div>
              )}
              <div className="flex justify-between gap-3 text-xs text-muted-foreground">
                <span>Tax / VAT</span>
                <span className="font-mono text-foreground font-medium tabular-nums">
                  +{formatMoney(calculations.totalTax, currency)}
                </span>
              </div>
              <div className="border-t border-border/80 pt-2 flex justify-between gap-3 text-sm font-bold text-foreground">
                <span>Grand Total</span>
                <span className="font-mono text-primary text-sm sm:text-base font-bold tabular-nums">
                  {formatMoney(calculations.grandTotal, currency)}
                </span>
              </div>
            </div>
          </div>
        </div>

        <DialogFooter className="shrink-0 border-t bg-background px-4 py-3 sm:px-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="text-xs text-muted-foreground sm:text-sm min-w-0">
            <span className="font-medium text-foreground">
              {lines.length} {lines.length === 1 ? "item" : "items"}
            </span>
            {" · "}
            Total{" "}
            <span className="font-semibold text-foreground tabular-nums">
              {formatMoney(calculations.grandTotal, currency)}
            </span>
          </div>

          <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2 w-full sm:w-auto">
            <Button
              type="button"
              variant="outline"
              onClick={() => onOpenChange(false)}
              disabled={isSaving}
              className="w-full sm:w-auto"
            >
              Cancel
            </Button>

            <Button
              type="button"
              variant="secondary"
              onClick={() => handleSave(false)}
              disabled={isSaving}
              className="w-full sm:w-auto gap-1.5"
            >
              {isCreating && !isSubmitting ? (
                <Loader2 className="size-4 animate-spin" />
              ) : (
                <Package className="size-4" />
              )}
              <span>Save as Draft</span>
            </Button>

            <Button
              type="button"
              onClick={() => handleSave(true)}
              disabled={isSaving}
              className="w-full sm:w-auto gap-1.5 bg-primary text-primary-foreground"
            >
              {isSubmitting ? (
                <Loader2 className="size-4 animate-spin" />
              ) : (
                <CheckCircle2 className="size-4" />
              )}
              <span>Create Purchase Order</span>
            </Button>
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
