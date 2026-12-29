"use client";

import * as React from "react";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
  DialogFooter,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select, SelectContent, SelectItem, SelectTrigger, SelectValue,
} from "@/components/ui/select";
import { Plus, Trash2, Loader2 } from "lucide-react";
import {
  useCreateSalesOrderMutation,
  type CreateSalesOrderRequest,
  type SalesOrderLineRequest,
} from "@/services/sales-order.service";
import { useGetActiveCustomersQuery } from "@/services/customer.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { useGetActiveWarehousesQuery } from "@/services/warehouse.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useSelectedCompany } from "@/config/company-context";

interface DraftLine extends Omit<SalesOrderLineRequest, "quantity"> {
  key: number;
  quantity: string;
}

const emptyLine = (key: number, isVatRegistered = true): DraftLine => ({
  key,
  itemId: 0,
  uomCode: "PCS",
  quantity: "1",
  unitPrice: 0,
  discountPercentage: 0,
  taxRate: isVatRegistered ? 13 : 0,
});

const money = (n: number) =>
  n.toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });

export function CreateSalesOrderDialog({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const selectedCompany = useSelectedCompany();
  const isCompanyVatRegistered = Boolean(selectedCompany?.vatRegistered);
  const [createOrder, { isLoading }] = useCreateSalesOrderMutation();
  const { data: customers, isLoading: customersLoading } =
    useGetActiveCustomersQuery(undefined, { skip: !open });
  const { data: itemsPage, isLoading: itemsLoading } =
    useGetActiveItemsQuery({ size: 100 }, { skip: !open });
  const { data: warehouses, isLoading: warehousesLoading } =
    useGetActiveWarehousesQuery(undefined, { skip: !open });
  const items = itemsPage?.content ?? [];

  const [customerId, setCustomerId] = React.useState("");
  const [warehouseId, setWarehouseId] = React.useState("");
  const [orderDate, setOrderDate] = React.useState(() => new Date().toISOString().slice(0, 10));
  const [expectedDeliveryDate, setExpectedDeliveryDate] = React.useState("");
  const [reference, setReference] = React.useState("");
  const [notes, setNotes] = React.useState("");
  const [lines, setLines] = React.useState<DraftLine[]>([emptyLine(1)]);
  const [error, setError] = React.useState<string | null>(null);
  const nextKey = React.useRef(2);

  React.useEffect(() => {
    if (open) {
      setCustomerId("");
      setWarehouseId("");
      setOrderDate(new Date().toISOString().slice(0, 10));
      setExpectedDeliveryDate("");
      setReference("");
      setNotes("");
      setLines([emptyLine(1, isCompanyVatRegistered)]);
      nextKey.current = 2;
      setError(null);
    }
  }, [open, isCompanyVatRegistered]);

  const updateLine = (key: number, patch: Partial<DraftLine>) =>
    setLines((ls) => ls.map((l) => (l.key === key ? { ...l, ...patch } : l)));

  // Selecting an item defaults the UOM, unit price, and tax rate from master.
  // If the same item already exists in another line, merge by increasing quantity
  // instead of creating a duplicate row.
  const selectItem = (key: number, itemId: number) => {
    const item = items.find((it) => it.id === itemId);
    const isTaxable = isCompanyVatRegistered && item?.taxabilityType !== "EXEMPT" && item?.taxabilityType !== "ZERO_RATED";
    const defaults = {
      itemId,
      uomCode: item?.uomCode ?? "PCS",
      unitPrice: item?.sellingPrice ?? 0,
      taxRate: isTaxable ? (item?.vatRate ?? 13) : 0,
      discountPercentage: 0,
    };

    // Merge into an existing line that already has this item (and is not the
    // line being edited), increasing its quantity by 1.
    const existingLine = lines.find((l) => l.itemId === itemId && l.key !== key);
    if (existingLine) {
      setLines((ls) =>
        ls.map((l) =>
          l.key === existingLine.key
            ? {
                ...l,
                quantity: String(Number(l.quantity) + 1),
                ...defaults,
              }
            : l
        )
      );
      return;
    }

    updateLine(key, defaults);
  };

  const validLines = lines.filter((l) => l.itemId > 0 && Number(l.quantity) > 0);

  const { subtotal, totalDiscount, taxableSubtotal, totalTax, grandTotal } = React.useMemo(() => {
    let sub = 0;
    let disc = 0;
    let tax = 0;

    for (const l of validLines) {
      const gross = Number(l.quantity) * l.unitPrice;
      const lineDisc = (gross * (l.discountPercentage ?? 0)) / 100;
      const net = gross - lineDisc;
      const lineTax = (net * (l.taxRate ?? 0)) / 100;

      sub += gross;
      disc += lineDisc;
      tax += lineTax;
    }

    return {
      subtotal: sub,
      totalDiscount: disc,
      taxableSubtotal: sub - disc,
      totalTax: tax,
      grandTotal: sub - disc + tax,
    };
  }, [validLines]);

  const canSubmit = !!customerId && validLines.length > 0 && !isLoading;

  const submit = async () => {
    setError(null);
    if (!customerId) return setError("Select a customer.");
    if (validLines.length === 0) return setError("Add at least one line with an item and quantity.");

    const body: CreateSalesOrderRequest = {
      customerId: Number(customerId),
      orderDate,
      warehouseId: warehouseId ? Number(warehouseId) : undefined,
      expectedDeliveryDate: expectedDeliveryDate || undefined,
      reference: reference.trim() || undefined,
      notes: notes.trim() || undefined,
      lines: validLines.map(({ key: _, ...l }) => ({
        ...l,
        quantity: Number(l.quantity),
        discountPercentage: l.discountPercentage ?? 0,
        taxRate: l.taxRate ?? 13,
      })),
    };
    try {
      await createOrder(body).unwrap();
      onOpenChange(false);
    } catch (e: unknown) {
      setError(getApiErrorMessage(e));
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent
        className="flex flex-col w-full sm:w-full max-w-4xl max-h-[90dvh] overflow-hidden"
        style={{ maxWidth: "56rem" }}
      >
        {/* Pinned Header */}
        <DialogHeader className="shrink-0 sticky top-0 z-20 border-b bg-background px-4 py-3 sm:px-6 sm:py-4">
          <DialogTitle className="text-base sm:text-lg font-semibold">New Sales Order</DialogTitle>
          <DialogDescription className="hidden sm:block mt-0.5 text-xs sm:text-sm">
            Raise a confirmed sales order. Taxes, discounts, and expected delivery date can be configured per line.
          </DialogDescription>
        </DialogHeader>

        {/* Scrollable Body */}
        <div className="flex-1 min-h-0 overflow-y-auto overflow-x-hidden px-3 py-2 sm:px-6 sm:py-4 space-y-3 text-sm sm:text-base">
          <div className="grid grid-cols-1 md:grid-cols-3 gap-3 sm:gap-4">
            <div className="grid gap-1 sm:gap-1.5 min-w-0">
              <Label className="text-xs sm:text-sm">Customer *</Label>
              <Select value={customerId} onValueChange={setCustomerId}>
                <SelectTrigger className="h-10 sm:h-10 w-full min-w-0">
                  <SelectValue placeholder={customersLoading ? "Loading customers…" : "Select customer"} />
                </SelectTrigger>
                <SelectContent className="max-h-60">
                  {customersLoading ? (
                    <div className="flex items-center gap-2 px-2 py-1.5 text-muted-foreground">
                      <Loader2 className="h-3 w-3 animate-spin" /> Loading…
                    </div>
                  ) : (customers ?? []).length === 0 ? (
                    <div className="px-2 py-1.5 text-muted-foreground">No customers yet</div>
                  ) : (
                    (customers ?? []).map((c) => (
                      <SelectItem key={c.id} value={String(c.id)}>
                        {c.name} {c.panNumber ? `(PAN: ${c.panNumber})` : ""}
                      </SelectItem>
                    ))
                  )}
                </SelectContent>
              </Select>
            </div>

            <div className="grid gap-1 sm:gap-1.5 min-w-0">
              <Label className="text-xs sm:text-sm">Fulfillment Warehouse</Label>
              <Select value={warehouseId} onValueChange={setWarehouseId}>
                <SelectTrigger className="h-10 sm:h-10 w-full min-w-0">
                  <SelectValue placeholder={warehousesLoading ? "Loading…" : "Select warehouse"} />
                </SelectTrigger>
                <SelectContent className="max-h-60">
                  {warehousesLoading ? (
                    <div className="flex items-center gap-2 px-2 py-1.5 text-muted-foreground">
                      <Loader2 className="h-3 w-3 animate-spin" /> Loading…
                    </div>
                  ) : (warehouses ?? []).length === 0 ? (
                    <div className="px-2 py-1.5 text-muted-foreground">No warehouses configured</div>
                  ) : (
                    (warehouses ?? []).map((w) => (
                      <SelectItem key={w.id} value={String(w.id)}>
                        {w.name} ({w.code})
                      </SelectItem>
                    ))
                  )}
                </SelectContent>
              </Select>
            </div>

            <div className="grid gap-1 sm:gap-1.5 min-w-0">
              <Label className="text-xs sm:text-sm">Order Date *</Label>
              <Input
                type="date"
                value={orderDate}
                onChange={(e) => setOrderDate(e.target.value)}
                className="h-10 sm:h-10 w-full min-w-0"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-3 sm:gap-4">
            <div className="grid gap-1 sm:gap-1.5 min-w-0">
              <Label className="text-xs sm:text-sm">Expected Delivery Date</Label>
              <Input
                type="date"
                value={expectedDeliveryDate}
                onChange={(e) => setExpectedDeliveryDate(e.target.value)}
                className="h-10 sm:h-10 w-full min-w-0"
              />
            </div>

            <div className="grid gap-1 sm:gap-1.5 min-w-0">
              <Label className="text-xs sm:text-sm">Reference / PO Number</Label>
              <Input
                placeholder="e.g. PO-2081-042 or Quotation # Ref"
                value={reference}
                onChange={(e) => setReference(e.target.value)}
                className="h-10 sm:h-10 w-full min-w-0"
              />
            </div>
          </div>

          {/* Order Items */}
          <div className="space-y-2 pt-1 border-t min-w-0">
            <div className="flex items-center justify-between gap-2">
              <Label className="text-base font-semibold">Order Items</Label>
            </div>

            {/* Desktop header row */}
            <div className="hidden md:grid md:grid-cols-[minmax(0,3fr)_64px_72px_88px_48px_48px_32px] gap-2 items-center text-[10px] font-medium text-muted-foreground uppercase tracking-wider px-2 mb-1">
              <div className="min-w-0">Item</div>
              <div className="min-w-0 text-center">UOM</div>
              <div className="min-w-0 text-right">Qty</div>
              <div className="min-w-0 text-right">Unit Price</div>
              <div className="min-w-0 text-right">Disc %</div>
              <div className="min-w-0 text-right">VAT %</div>
              <div className="min-w-0" />
            </div>

            <div className="space-y-2">
              {lines.map((l) => (
                <div key={l.key}>
                  {/* Mobile card */}
                  <div className="md:hidden rounded-lg border p-3 space-y-3 bg-card">
                    <div className="space-y-2">
                      <div className="grid grid-cols-2 gap-2">
                        <div className="grid gap-1 min-w-0">
                          <Label className="text-[10px] text-muted-foreground">Item</Label>
                          <Select
                            value={l.itemId ? String(l.itemId) : ""}
                            onValueChange={(v) => selectItem(l.key, Number(v))}
                          >
                            <SelectTrigger className="h-10 w-full min-w-0 text-xs sm:text-sm">
                              <SelectValue placeholder={itemsLoading ? "Loading…" : "Select Item"} />
                            </SelectTrigger>
                            <SelectContent className="max-h-60">
                              {itemsLoading ? (
                                <div className="flex items-center gap-2 px-2 py-1.5 text-muted-foreground">
                                  <Loader2 className="h-3 w-3 animate-spin" /> Loading…
                                </div>
                              ) : items.length === 0 ? (
                                <div className="px-2 py-1.5 text-muted-foreground">No items yet</div>
                              ) : (
                                items.map((it) => (
                                  <SelectItem key={it.id} value={String(it.id)}>
                                    {it.sku} — {it.nameEn}
                                  </SelectItem>
                                ))
                              )}
                            </SelectContent>
                          </Select>
                        </div>
                        <div className="grid gap-1 min-w-0">
                          <Label className="text-[10px] text-muted-foreground">UOM</Label>
                          <Input
                            placeholder="UOM"
                            value={l.uomCode}
                            onChange={(e) => updateLine(l.key, { uomCode: e.target.value })}
                            className="h-10 w-full min-w-0 text-xs sm:text-sm"
                          />
                        </div>
                      </div>

                      <div className="grid grid-cols-3 gap-2">
                        <div className="grid gap-1 min-w-0 text-right">
                          <Label className="text-[10px] text-muted-foreground">Qty</Label>
                          <Input
                            type="number"
                            min="0"
                            step="any"
                            inputMode="decimal"
                            value={l.quantity}
                            onChange={(e) => updateLine(l.key, { quantity: e.target.value })}
                            className="h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                          />
                        </div>
                        <div className="grid gap-1 min-w-0 text-right">
                          <Label className="text-[10px] text-muted-foreground">Unit Price</Label>
                          <Input
                            type="number"
                            min="0"
                            step="any"
                            value={l.unitPrice}
                            onChange={(e) => updateLine(l.key, { unitPrice: Number(e.target.value) })}
                            className="h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                          />
                        </div>
                        <div className="grid gap-1 min-w-0 text-right">
                          <Label className="text-[10px] text-muted-foreground">Disc %</Label>
                          <Input
                            type="number"
                            min="0"
                            max="100"
                            value={l.discountPercentage ?? 0}
                            onChange={(e) => updateLine(l.key, { discountPercentage: Number(e.target.value) })}
                            className="h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                          />
                        </div>
                        <div className="grid gap-1 min-w-0 text-right">
                          <Label className="text-[10px] text-muted-foreground">VAT %</Label>
                          <Input
                            type="number"
                            min="0"
                            max="100"
                            value={l.taxRate ?? 13}
                            onChange={(e) => updateLine(l.key, { taxRate: Number(e.target.value) })}
                            className="h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                          />
                        </div>
                      </div>
                    </div>

                    <div className="flex items-end justify-between gap-2 pt-1">
                      <Button
                        size="icon"
                        variant="ghost"
                        className="h-8 w-8 shrink-0 text-muted-foreground hover:text-red-600 disabled:opacity-50 disabled:pointer-events-none"
                        onClick={() => setLines((ls) => ls.filter((x) => x.key !== l.key))}
                        disabled={lines.length === 1}
                        aria-label="Remove line"
                      >
                        <Trash2 className="h-4 w-4" />
                      </Button>
                    </div>
                  </div>

                  {/* Desktop row */}
                  <div className="hidden md:grid md:grid-cols-[minmax(0,3fr)_64px_72px_88px_48px_48px_32px] gap-2 items-center min-w-0">
                    <div className="min-w-0">
                      <Select
                        value={l.itemId ? String(l.itemId) : ""}
                        onValueChange={(v) => selectItem(l.key, Number(v))}
                      >
                        <SelectTrigger className="h-10 sm:h-10 w-full min-w-0 text-xs sm:text-sm">
                          <SelectValue placeholder={itemsLoading ? "Loading…" : "Select Item"} />
                        </SelectTrigger>
                        <SelectContent className="max-h-60">
                          {itemsLoading ? (
                            <div className="flex items-center gap-2 px-2 py-1.5 text-muted-foreground">
                              <Loader2 className="h-3 w-3 animate-spin" /> Loading…
                            </div>
                          ) : items.length === 0 ? (
                            <div className="px-2 py-1.5 text-muted-foreground">No items yet</div>
                          ) : (
                            items.map((it) => (
                              <SelectItem key={it.id} value={String(it.id)}>
                                {it.sku} — {it.nameEn}
                              </SelectItem>
                            ))
                          )}
                        </SelectContent>
                      </Select>
                    </div>
                    <Input
                      placeholder="UOM"
                      value={l.uomCode}
                      onChange={(e) => updateLine(l.key, { uomCode: e.target.value })}
                      className="h-10 sm:h-10 w-full min-w-0 text-center text-xs sm:text-sm"
                    />
                    <Input
                      type="number"
                      min="0"
                      step="any"
                      inputMode="decimal"
                      value={l.quantity}
                      onChange={(e) => updateLine(l.key, { quantity: e.target.value })}
                      className="h-10 sm:h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                    />
                    <Input
                      type="number"
                      min="0"
                      step="any"
                      value={l.unitPrice}
                      onChange={(e) => updateLine(l.key, { unitPrice: Number(e.target.value) })}
                      className="h-10 sm:h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                    />
                    <Input
                      type="number"
                      min="0"
                      max="100"
                      value={l.discountPercentage ?? 0}
                      onChange={(e) => updateLine(l.key, { discountPercentage: Number(e.target.value) })}
                      className="h-10 sm:h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                    />
                    <Input
                      type="number"
                      min="0"
                      max="100"
                      value={l.taxRate ?? 13}
                      onChange={(e) => updateLine(l.key, { taxRate: Number(e.target.value) })}
                      className="h-10 sm:h-10 w-full min-w-0 text-right tabular-nums text-xs sm:text-sm"
                    />
                    <div className="flex justify-center min-w-0">
                      <Button
                        size="icon"
                        variant="ghost"
                        className="h-8 w-8 shrink-0 text-muted-foreground hover:text-red-600 disabled:opacity-50 disabled:pointer-events-none"
                        onClick={() => setLines((ls) => ls.filter((x) => x.key !== l.key))}
                        disabled={lines.length === 1}
                        aria-label="Remove line"
                      >
                        <Trash2 className="h-4 w-4" />
                      </Button>
                    </div>
                  </div>
                </div>
              ))}
            </div>

            {/* Add Line button pinned at bottom of items list */}
            <div className="flex items-center justify-between gap-2 pt-1">
              <Button
                size="sm"
                variant="outline"
                onClick={() => setLines((ls) => [...ls, emptyLine(nextKey.current++)])}
                className="min-h-[40px] text-xs sm:text-sm"
              >
                <Plus className="mr-1.5 h-3.5 w-3.5" />Add line
              </Button>
            </div>

            {/* Calculations & Order Totals */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4 pt-3 border-t min-w-0">
              <div className="space-y-1 min-w-0">
                <Label className="text-xs sm:text-sm">Notes / Delivery Remarks</Label>
                <Input
                  placeholder="e.g. Deliver via freight, payment upon delivery"
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  className="h-10 sm:h-10 w-full min-w-0"
                />
              </div>

              <div className="rounded-lg border bg-muted/30 p-3 sm:p-4 space-y-1.5 text-xs sm:text-sm min-w-0">
                <div className="flex justify-between text-muted-foreground">
                  <span>Gross Subtotal:</span>
                  <span className="font-mono tabular-nums">{money(subtotal)}</span>
                </div>
                {totalDiscount > 0 && (
                  <div className="flex justify-between text-muted-foreground">
                    <span>Discount:</span>
                    <span className="font-mono tabular-nums text-emerald-600">-{money(totalDiscount)}</span>
                  </div>
                )}
                <div className="flex justify-between text-muted-foreground">
                  <span>{isCompanyVatRegistered ? "Taxable Subtotal:" : "Subtotal (Non-VAT):"}</span>
                  <span className="font-mono tabular-nums">{money(taxableSubtotal)}</span>
                </div>
                <div className="flex justify-between text-muted-foreground">
                  <span>{isCompanyVatRegistered ? "VAT (13%):" : "Tax (Non-VAT / PAN):"}</span>
                  <span className="font-mono tabular-nums">{money(totalTax)}</span>
                </div>
                <div className="flex justify-between font-bold text-sm text-foreground pt-1.5 border-t">
                  <span>Grand Total:</span>
                  <span className="font-mono text-base tabular-nums">{money(grandTotal)}</span>
                </div>
              </div>
            </div>
          </div>

          {error ? <p className="text-sm text-red-600 font-medium">{error}</p> : null}
        </div>

        {/* Pinned Footer */}
        <DialogFooter className="shrink-0 sticky bottom-0 z-20 border-t bg-background px-3 py-2.5 sm:px-6 sm:py-4 flex flex-col sm:flex-row sm:items-center sm:justify-end gap-2">
          <Button
            variant="outline"
            onClick={() => onOpenChange(false)}
            className="w-full sm:w-auto h-10 sm:h-10 whitespace-nowrap min-w-[0]"
          >
            Cancel
          </Button>
          <Button
            onClick={submit}
            disabled={!canSubmit}
            className="w-full sm:w-auto h-10 sm:h-10 whitespace-nowrap min-w-[0] bg-blue-600 text-white hover:bg-blue-700 disabled:bg-blue-600/50 disabled:text-white"
          >
            {isLoading ? "Saving…" : "Create Sales Order"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
