"use client";

import * as React from "react";
import { Barcode, Info, Loader2, Printer } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import {
  generateBarcodeLabelsPdf,
  type BarcodeLabelPaperFormat,
  type ItemListResponse,
} from "@/services/item.service";
import { useGetStockOnHandQuery } from "@/services/stock.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useAppDispatch } from "@/store/hooks";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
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
import { Badge } from "@/components/ui/badge";

interface PrintBarcodeLabelsDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  items: ItemListResponse[];
  onPrinted?: () => void;
}

export function PrintBarcodeLabelsDialog({
  open,
  onOpenChange,
  items,
  onPrinted,
}: PrintBarcodeLabelsDialogProps) {
  const dispatch = useAppDispatch();
  const [paperFormat, setPaperFormat] =
    React.useState<BarcodeLabelPaperFormat>("A4_24UP");
  const [defaultQty, setDefaultQty] = React.useState<number>(1);
  const [onePerStockUnit, setOnePerStockUnit] = React.useState(false);
  const [includePriceWithVat, setIncludePriceWithVat] = React.useState(true);
  const [autoGenerateMissing, setAutoGenerateMissing] = React.useState(true);
  const [perItemQty, setPerItemQty] = React.useState<Record<number, number>>({});
  const [isGenerating, setIsGenerating] = React.useState(false);

  const { data: stockPage } = useGetStockOnHandQuery(
    { page: 0, size: 500, inStockOnly: true },
    { skip: !open || !onePerStockUnit }
  );

  const stockByItemId = React.useMemo(() => {
    const map = new Map<number, number>();
    for (const row of stockPage?.content ?? []) {
      const prev = map.get(row.itemId) ?? 0;
      map.set(row.itemId, prev + Math.max(0, Number(row.onHand) || 0));
    }
    return map;
  }, [stockPage]);

  React.useEffect(() => {
    if (!open) return;
    const next: Record<number, number> = {};
    for (const item of items) {
      if (onePerStockUnit) {
        const stockQty = Math.floor(stockByItemId.get(item.id) ?? 0);
        next[item.id] = Math.max(1, stockQty);
      } else {
        next[item.id] = Math.max(1, defaultQty || 1);
      }
    }
    setPerItemQty(next);
  }, [open, items, onePerStockUnit, defaultQty, stockByItemId]);

  const missingBarcodeCount = React.useMemo(
    () => items.filter((i) => !i.barcode || !i.barcode.trim()).length,
    [items]
  );

  const totalLabels = React.useMemo(
    () =>
      items.reduce(
        (sum, item) => sum + Math.max(1, perItemQty[item.id] ?? defaultQty ?? 1),
        0
      ),
    [items, perItemQty, defaultQty]
  );

  const handleGeneratePdf = async () => {
    if (items.length === 0) {
      toast.error("Select at least one item first");
      return;
    }
    if (missingBarcodeCount > 0 && !autoGenerateMissing) {
      toast.error(
        `${missingBarcodeCount} selected item(s) have no barcode. Enable "Create barcodes for items that have none" or assign barcodes first.`
      );
      return;
    }

    setIsGenerating(true);
    try {
      const blob = await generateBarcodeLabelsPdf({
        items: items.map((item) => ({
          itemId: item.id,
          quantity: Math.max(1, perItemQty[item.id] ?? defaultQty ?? 1),
        })),
        paperFormat,
        includePriceWithVat,
        autoGenerateMissing,
      });

      const url = URL.createObjectURL(blob);
      const opened = window.open(url, "_blank", "noopener,noreferrer");
      if (!opened) {
        const link = document.createElement("a");
        link.href = url;
        link.download = `barcode-labels-${paperFormat.toLowerCase()}.pdf`;
        document.body.appendChild(link);
        link.click();
        link.remove();
      }
      setTimeout(() => URL.revokeObjectURL(url), 60_000);

      if (autoGenerateMissing && missingBarcodeCount > 0) {
        dispatch(api.util.invalidateTags(["Item"]));
      }
      toast.success(`Generated PDF with ${totalLabels} barcode label(s)`);
      onPrinted?.();
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to generate barcode labels PDF", {
        description: getApiErrorMessage(err),
      });
    } finally {
      setIsGenerating(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2">
            <Barcode className="size-5 text-primary" />
            Print Barcode Labels
          </DialogTitle>
          <DialogDescription>
            Generate print-ready EAN-13 barcode sticker labels for{" "}
            <span className="font-medium text-foreground">
              {items.length} selected item{items.length === 1 ? "" : "s"}
            </span>
            .
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-4 py-1">
          {/* Paper Format */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="space-y-1.5">
              <Label htmlFor="label-paper-format" className="text-xs font-semibold">
                Paper Format
              </Label>
              <select
                id="label-paper-format"
                value={paperFormat}
                onChange={(e) =>
                  setPaperFormat(e.target.value as BarcodeLabelPaperFormat)
                }
                disabled={isGenerating}
                className="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                <option value="A4_24UP">
                  A4 sticker sheet — 24 labels (70×37 mm)
                </option>
                <option value="ROLL_50X25">Thermal roll (50×25 mm)</option>
              </select>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="labels-per-item" className="text-xs font-semibold">
                Labels per item
              </Label>
              <Input
                id="labels-per-item"
                type="number"
                min={1}
                max={500}
                value={defaultQty}
                disabled={onePerStockUnit || isGenerating}
                onChange={(e) =>
                  setDefaultQty(Math.max(1, Number(e.target.value) || 1))
                }
                className="h-10 font-mono"
              />
            </div>
          </div>

          {/* Options */}
          <div className="space-y-2.5 rounded-lg border bg-muted/20 p-3.5 text-sm">
            <label className="flex items-center gap-2.5 cursor-pointer">
              <Checkbox
                checked={onePerStockUnit}
                onCheckedChange={(v) => setOnePerStockUnit(Boolean(v))}
                disabled={isGenerating}
              />
              <span className="text-xs sm:text-sm font-medium">
                One per unit in stock (defaults to 1 when stock is 0)
              </span>
            </label>

            <label className="flex items-center gap-2.5 cursor-pointer">
              <Checkbox
                checked={includePriceWithVat}
                onCheckedChange={(v) => setIncludePriceWithVat(Boolean(v))}
                disabled={isGenerating}
              />
              <span className="text-xs sm:text-sm font-medium">
                Show price (incl. 13% VAT if company is VAT-registered)
              </span>
            </label>

            <label className="flex items-center gap-2.5 cursor-pointer">
              <Checkbox
                checked={autoGenerateMissing}
                onCheckedChange={(v) => setAutoGenerateMissing(Boolean(v))}
                disabled={isGenerating}
              />
              <span className="text-xs sm:text-sm font-medium">
                Create <code className="font-mono text-xs">20...</code> EAN-13 barcodes for items that have none
                {missingBarcodeCount > 0 && (
                  <Badge variant="secondary" className="ml-2 text-[11px]">
                    {missingBarcodeCount} missing
                  </Badge>
                )}
              </span>
            </label>
          </div>

          {/* Selected Items & Quantities */}
          <div className="rounded-lg border max-h-56 overflow-y-auto divide-y">
            {items.map((item) => {
              const qty = perItemQty[item.id] ?? defaultQty ?? 1;
              const stockQty = stockByItemId.get(item.id);
              return (
                <div
                  key={item.id}
                  className="flex items-center justify-between gap-3 px-3 py-2 text-xs"
                >
                  <div className="min-w-0 flex-1">
                    <p className="font-medium truncate">{item.nameEn}</p>
                    <p className="text-muted-foreground font-mono truncate">
                      {item.sku} · {item.barcode || "No barcode yet (will generate 20...)"}
                      {onePerStockUnit && stockQty !== undefined
                        ? ` · In stock: ${stockQty}`
                        : ""}
                    </p>
                  </div>
                  <Input
                    type="number"
                    min={1}
                    max={500}
                    value={qty}
                    disabled={isGenerating}
                    onChange={(e) => {
                      const v = Math.max(1, Number(e.target.value) || 1);
                      setPerItemQty((prev) => ({ ...prev, [item.id]: v }));
                    }}
                    className="h-8 w-20 text-right font-mono shrink-0"
                    aria-label={`Label quantity for ${item.nameEn}`}
                  />
                </div>
              );
            })}
          </div>

          {/* Scale Print Guidance */}
          <div className="flex items-start gap-2 rounded-lg border border-blue-500/20 bg-blue-500/10 p-3 text-xs text-blue-900 dark:text-blue-200">
            <Info className="size-4 shrink-0 mt-0.5" />
            <span>
              <strong>Print at 100% scale (Actual Size):</strong> Do not select &ldquo;Fit to page&rdquo; in your browser print dialog so{" "}
              {paperFormat === "A4_24UP" ? "70×37 mm A4 sticker sheets" : "50×25 mm thermal labels"} align cleanly.
            </span>
          </div>
        </div>

        <DialogFooter className="gap-2">
          <Button
            type="button"
            variant="outline"
            onClick={() => onOpenChange(false)}
            disabled={isGenerating}
          >
            Cancel
          </Button>
          <Button
            type="button"
            onClick={handleGeneratePdf}
            disabled={isGenerating || items.length === 0}
            className="gap-1.5"
          >
            {isGenerating ? (
              <>
                <Loader2 className="size-4 animate-spin" />
                Generating PDF…
              </>
            ) : (
              <>
                <Printer className="size-4" />
                Generate PDF ({totalLabels} label{totalLabels === 1 ? "" : "s"})
              </>
            )}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
