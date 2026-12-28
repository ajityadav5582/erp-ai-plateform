"use client";

import { useEffect, useState } from "react";
import { Loader2, Plus, Scale, X } from "lucide-react";
import { toast } from "sonner";
import {
  useAllocateLandedCostsMutation,
  type GoodsReceipt,
  type LandedCostAllocationMethod,
} from "@/services/goods-receipt.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatMoney } from "@/lib/procurement-format";

import { Button } from "@/components/ui/button";
import {
  Dialog,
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

interface AllocateLandedCostsDialogProps {
  receipt: GoodsReceipt | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onAllocated?: () => void;
}

export function AllocateLandedCostsDialog({
  receipt,
  open,
  onOpenChange,
  onAllocated,
}: AllocateLandedCostsDialogProps) {
  const [method, setMethod] = useState<LandedCostAllocationMethod>("BY_AMOUNT");
  const [charges, setCharges] = useState<
    Array<{ id: string; chargeType: string; amount: string; referenceNumber: string }>
  >([{ id: "lc-1", chargeType: "FREIGHT", amount: "", referenceNumber: "" }]);
  const [lineDims, setLineDims] = useState<Record<number, { volumeCbm: string; weightKg: string }>>({});

  const [allocate, { isLoading }] = useAllocateLandedCostsMutation();

  useEffect(() => {
    if (open && receipt) {
      setMethod("BY_AMOUNT");
      setCharges([{ id: `lc-${Date.now()}`, chargeType: "FREIGHT", amount: "", referenceNumber: "" }]);
      setLineDims(
        Object.fromEntries(
          receipt.lines.map((l) => [
            l.id,
            {
              volumeCbm: l.volumeCbm && l.volumeCbm > 0 ? String(l.volumeCbm) : "",
              weightKg: l.weightKg && l.weightKg > 0 ? String(l.weightKg) : "",
            },
          ])
        )
      );
    }
  }, [open, receipt]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!receipt) return;

    const validExpenses = charges
      .map((c) => ({
        chargeType: c.chargeType.trim() || "FREIGHT",
        amount: Number(c.amount),
        ...(c.referenceNumber.trim() ? { referenceNumber: c.referenceNumber.trim() } : {}),
      }))
      .filter((c) => Number.isFinite(c.amount) && c.amount > 0);

    if (validExpenses.length === 0) {
      toast.error("Enter at least one landed cost amount greater than zero");
      return;
    }

    const lineDimensions =
      method === "BY_VOLUME" || method === "BY_WEIGHT"
        ? receipt.lines.map((l) => {
            const dim = lineDims[l.id];
            return {
              goodsReceiptLineId: l.id,
              lineNumber: l.lineNumber,
              volumeCbm: dim?.volumeCbm ? Number(dim.volumeCbm) : 0,
              weightKg: dim?.weightKg ? Number(dim.weightKg) : 0,
            };
          })
        : undefined;

    try {
      const resp = await allocate({
        goodsReceiptId: receipt.id,
        allocationMethod: method,
        expenses: validExpenses,
        lineDimensions,
      }).unwrap();

      toast.success(
        `Allocated ${formatMoney(resp.totalLandedCostAllocated, receipt.currency)} (${method})`,
        { description: `Updated stock cost for ${receipt.grnNumber}.` }
      );
      onAllocated?.();
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to allocate landed costs", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2 text-base">
            <Scale className="size-4 text-primary" />
            Allocate Landed Costs — {receipt?.grnNumber}
          </DialogTitle>
          <DialogDescription className="text-xs">
            Split freight, clearing, or insurance across received lines and update warehouse stock unit cost.
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <Label className="text-xs font-medium">Allocation Method</Label>
            <Select value={method} onValueChange={(v) => setMethod(v as LandedCostAllocationMethod)}>
              <SelectTrigger className="h-9 text-xs">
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
            <Label className="text-xs font-medium">Extra Charges</Label>
            {charges.map((ch, idx) => (
              <div key={ch.id} className="grid grid-cols-1 gap-2 sm:grid-cols-[1fr_7rem_1fr_auto] items-center">
                <Select
                  value={ch.chargeType}
                  onValueChange={(v) =>
                    setCharges((prev) => prev.map((r, i) => (i === idx ? { ...r, chargeType: v } : r)))
                  }
                >
                  <SelectTrigger className="h-8 text-xs">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="FREIGHT">Sea / Air Freight</SelectItem>
                    <SelectItem value="CLEARING">Clearing Agent</SelectItem>
                    <SelectItem value="INSURANCE">Insurance</SelectItem>
                    <SelectItem value="OTHER">Other Charge</SelectItem>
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
                    setCharges((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, amount: e.target.value } : r))
                    )
                  }
                />
                <Input
                  placeholder="Bill / Ref No."
                  className="h-8 text-xs"
                  value={ch.referenceNumber}
                  onChange={(e) =>
                    setCharges((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, referenceNumber: e.target.value } : r))
                    )
                  }
                />
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-8"
                  disabled={charges.length <= 1}
                  onClick={() => setCharges((prev) => prev.filter((_, i) => i !== idx))}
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
                setCharges((prev) => [
                  ...prev,
                  { id: `lc-${Date.now()}`, chargeType: "CLEARING", amount: "", referenceNumber: "" },
                ])
              }
            >
              <Plus className="mr-1 size-3" /> Add Charge
            </Button>
          </div>

          {receipt && (method === "BY_VOLUME" || method === "BY_WEIGHT") && (
            <div className="space-y-2 rounded-md border p-3 bg-muted/20">
              <Label className="text-xs font-medium">
                {method === "BY_VOLUME" ? "Line Volumes (CBM)" : "Line Weights (kg)"}
              </Label>
              <div className="divide-y text-xs">
                {receipt.lines.map((l) => (
                  <div key={l.id} className="py-2 flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <p className="font-medium truncate">{l.itemName}</p>
                      <p className="text-[11px] text-muted-foreground">
                        Qty: {l.receivedQuantity} {l.uomCode}
                      </p>
                    </div>
                    <Input
                      type="number"
                      min="0"
                      step="0.0001"
                      placeholder={method === "BY_VOLUME" ? "CBM" : "kg"}
                      className="h-8 w-28 text-right text-xs font-mono shrink-0"
                      value={
                        method === "BY_VOLUME"
                          ? (lineDims[l.id]?.volumeCbm ?? "")
                          : (lineDims[l.id]?.weightKg ?? "")
                      }
                      onChange={(e) =>
                        setLineDims((prev) => ({
                          ...prev,
                          [l.id]: {
                            volumeCbm:
                              method === "BY_VOLUME" ? e.target.value : (prev[l.id]?.volumeCbm ?? ""),
                            weightKg:
                              method === "BY_WEIGHT" ? e.target.value : (prev[l.id]?.weightKg ?? ""),
                          },
                        }))
                      }
                    />
                  </div>
                ))}
              </div>
            </div>
          )}

          <DialogFooter>
            <Button type="button" variant="outline" size="sm" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" size="sm" disabled={isLoading}>
              {isLoading && <Loader2 className="mr-1.5 size-3.5 animate-spin" />}
              Allocate Landed Costs
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
