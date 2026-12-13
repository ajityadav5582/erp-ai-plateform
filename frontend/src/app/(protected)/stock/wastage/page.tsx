"use client";

import * as React from "react";
import {
  Plus,
  Search,
  XCircle,
  Trash2,
  Save,
  Loader2,
  AlertCircle,
  ChevronDown,
  ChevronUp,
} from "lucide-react";
import {
  useRecordKitchenWastage,
} from "@/services/kitchen.service";
import { useGetWarehousesQuery, useGetWarehousesByBranchQuery } from "@/services/warehouse.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { useGetActiveUnitsQuery } from "@/services/unit.service";
import { useSelectedFiscalYear } from "@/config/company-context";
import { useAppSelector } from "@/store/hooks";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Textarea } from "@/components/ui/textarea";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import { cn } from "@/lib/utils";

const WASTAGE_REASONS = [
  { value: "SPOILAGE", label: "Spoilage" },
  { value: "PREP_ERROR", label: "Preparation Error" },
  { value: "EXPIRED", label: "Expired" },
  { value: "DROPPED_SPILL", label: "Dropped / Spill" },
  { value: "QUALITY_REJECT", label: "Quality Reject" },
  { value: "OTHER", label: "Other" },
] as const;

interface WastageLine {
  id: string;
  itemId: number | null;
  unitId: number | null;
  quantity: string;
  costPrice: number;
}

function formatCurrency(amount: number): string {
  return new Intl.NumberFormat("en-US", {
    style: "currency",
    currency: "USD",
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(amount);
}

export default function KitchenWastagePage() {
  const branchId = useAppSelector((state) => state.branch.activeBranchId);
  const branchName = useAppSelector((state) => state.branch.activeBranchName);
  const fiscalYear = useSelectedFiscalYear();
  const fiscalYearId = fiscalYear?.id ?? null;

  const { data: warehousesData } = useGetWarehousesByBranchQuery(branchId ?? 0, {
    skip: !branchId,
  });
  const { data: itemsData } = useGetActiveItemsQuery({ size: 200 });
  const { data: unitsData } = useGetActiveUnitsQuery();

  const [recordWastage, { isLoading }] = useRecordKitchenWastage();
  const [lines, setLines] = React.useState<WastageLine[]>([
    { id: crypto.randomUUID(), itemId: null, unitId: null, quantity: "", costPrice: 0 },
  ]);
  const [wastageDate, setWastageDate] = React.useState(() => new Date().toISOString().split("T")[0]);
  const [reason, setReason] = React.useState<string>("SPOILAGE");
  const [notes, setNotes] = React.useState("");
  const [selectedWarehouseId, setSelectedWarehouseId] = React.useState<number | null>(null);
  const [isSubmitting, setIsSubmitting] = React.useState(false);

  const totalEstimatedCost = React.useMemo(() => {
    return lines.reduce((sum, line) => {
      const qty = parseFloat(line.quantity) || 0;
      return sum + qty * line.costPrice;
    }, 0);
  }, [lines]);

  const handleAddLine = () => {
    setLines((prev) => [
      ...prev,
      { id: crypto.randomUUID(), itemId: null, unitId: null, quantity: "", costPrice: 0 },
    ]);
  };

  const handleRemoveLine = (id: string) => {
    if (lines.length <= 1) return;
    setLines((prev) => prev.filter((line) => line.id !== id));
  };

  const handleItemChange = (lineId: string, itemId: number) => {
    const item = items.find((i) => i.id === itemId);
    if (!item) return;

    setLines((prev) =>
      prev.map((line) => {
        if (line.id !== lineId) return line;
        const costPrice = item.purchasePrice ?? 0;
        return {
          ...line,
          itemId,
          unitId: item.uomId ?? null,
          costPrice,
        };
      })
    );
  };

  const handleUnitChange = (lineId: string, unitId: number) => {
    setLines((prev) =>
      prev.map((line) => (line.id === lineId ? { ...line, unitId } : line))
    );
  };

  const handleQuantityChange = (lineId: string, quantity: string) => {
    setLines((prev) =>
      prev.map((line) => (line.id === lineId ? { ...line, quantity } : line))
    );
  };

  const validateForm = () => {
    if (!branchId) {
      toast.error("Please select a branch first");
      return false;
    }
    if (!fiscalYearId) {
      toast.error("No fiscal year selected");
      return false;
    }
    if (!selectedWarehouseId) {
      toast.error("Please select a warehouse");
      return false;
    }
    if (!wastageDate) {
      toast.error("Please select a wastage date");
      return false;
    }
    if (!reason) {
      toast.error("Please select a reason");
      return false;
    }
    if (lines.length === 0) {
      toast.error("Add at least one ingredient line");
      return false;
    }
    for (const line of lines) {
      if (!line.itemId) {
        toast.error("All lines must have an item selected");
        return false;
      }
      if (!line.unitId) {
        toast.error("All lines must have a unit selected");
        return false;
      }
      const qty = parseFloat(line.quantity);
      if (isNaN(qty) || qty <= 0) {
        toast.error("All quantities must be greater than 0");
        return false;
      }
    }
    return true;
  };

  const handleSubmit = async () => {
    if (!validateForm()) return;

    setIsSubmitting(true);
    try {
      const payload = {
        branchId: branchId!,
        warehouseId: selectedWarehouseId!,
        fiscalYearId: fiscalYearId!,
        wastageDate: wastageDate!,
        reason,
        notes: notes.trim() || undefined,
        lines: lines.map((line) => ({
          itemId: line.itemId!,
          unitId: line.unitId!,
          quantity: parseFloat(line.quantity),
        })),
      };

      const result = await recordWastage(payload).unwrap();
      const refNumber = (result as { referenceNumber?: string }).referenceNumber;
      toast.success(refNumber ? `Wastage recorded: ${refNumber}` : "Wastage recorded successfully");

      setLines([{ id: crypto.randomUUID(), itemId: null, unitId: null, quantity: "", costPrice: 0 }]);
      setWastageDate(new Date().toISOString().split("T")[0]);
      setReason("SPOILAGE");
      setNotes("");
      setSelectedWarehouseId(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to record wastage"));
    } finally {
      setIsSubmitting(false);
    }
  };

  const warehouses = warehousesData ?? [];
  const items = itemsData?.content ?? [];

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Kitchen Wastage"
        description="Record spoiled, expired, or spilled kitchen ingredients and deduct from branch inventory"
      />

      <Card>
        <CardHeader>
          <CardTitle>Record Wastage</CardTitle>
        </CardHeader>
        <CardContent className="space-y-6">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <Label htmlFor="branch" className="block text-sm font-medium mb-1">
                Branch
              </Label>
              <Input
                id="branch"
                value={branchName ?? "—"}
                disabled
                className="bg-muted"
              />
            </div>
            <div>
              <Label htmlFor="warehouse" className="block text-sm font-medium mb-1">
                Warehouse
              </Label>
              <Select
                value={selectedWarehouseId?.toString() ?? ""}
                onValueChange={(v) => setSelectedWarehouseId(v ? parseInt(v, 10) : null)}
                disabled={!branchId}
              >
                <SelectTrigger>
                  <SelectValue placeholder="Select warehouse" />
                </SelectTrigger>
                <SelectContent>
                  {warehouses.map((wh) => (
                    <SelectItem key={wh.id} value={wh.id.toString()}>
                      {wh.name} ({wh.code})
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label htmlFor="wastageDate" className="block text-sm font-medium mb-1">
                Wastage Date
              </Label>
              <Input
                id="wastageDate"
                type="date"
                value={wastageDate}
                onChange={(e) => setWastageDate(e.target.value)}
                max={new Date().toISOString().split("T")[0]}
              />
            </div>
            <div>
              <Label htmlFor="reason" className="block text-sm font-medium mb-1">
                Reason
              </Label>
              <Select value={reason} onValueChange={setReason}>
                <SelectTrigger>
                  <SelectValue placeholder="Select reason" />
                </SelectTrigger>
                <SelectContent>
                  {WASTAGE_REASONS.map((r) => (
                    <SelectItem key={r.value} value={r.value}>
                      {r.label}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>

          <div>
            <Label htmlFor="notes" className="block text-sm font-medium mb-1">
              Notes
            </Label>
            <Textarea
              id="notes"
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Optional notes about this wastage..."
              rows={2}
            />
          </div>

          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-semibold">Ingredients</h3>
              <Button variant="outline" size="sm" onClick={handleAddLine}>
                <Plus className="mr-1 h-4 w-4" />
                Add Line
              </Button>
            </div>

            <div className="overflow-x-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead className="w-[30%]">Item</TableHead>
                    <TableHead className="w-[15%]">Unit (UOM)</TableHead>
                    <TableHead className="w-[12%] text-right">Quantity</TableHead>
                    <TableHead className="w-[18%] text-right">Est. Cost Impact</TableHead>
                    <TableHead className="w-[10%] text-center">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {lines.map((line, index) => (
                    <TableRow key={line.id}>
                      <TableCell>
                        <Select
                          value={line.itemId?.toString() ?? ""}
                          onValueChange={(v) => handleItemChange(line.id, v ? parseInt(v, 10) : 0)}
                        >
                          <SelectTrigger>
                            <SelectValue placeholder="Select item" />
                          </SelectTrigger>
                          <SelectContent>
                            {items.map((item) => (
                              <SelectItem key={item.id} value={item.id.toString()}>
                                {item.nameEn} ({item.sku})
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </TableCell>
                      <TableCell>
                        <Select
                          value={line.unitId?.toString() ?? ""}
                          onValueChange={(v) => handleUnitChange(line.id, v ? parseInt(v, 10) : 0)}
                          disabled={!line.itemId}
                        >
                          <SelectTrigger>
                            <SelectValue placeholder="Select unit" />
                          </SelectTrigger>
                          <SelectContent>
                            {(unitsData ?? []).map((unit) => (
                              <SelectItem key={unit.id} value={unit.id.toString()}>
                                {unit.name} ({unit.code})
                              </SelectItem>
                            ))}
                          </SelectContent>
                        </Select>
                      </TableCell>
                      <TableCell className="text-right">
                        <Input
                          type="number"
                          step="0.001"
                          min="0.001"
                          value={line.quantity}
                          onChange={(e) => handleQuantityChange(line.id, e.target.value)}
                          className="w-full text-right"
                          placeholder="Qty"
                        />
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {formatCurrency((parseFloat(line.quantity) || 0) * line.costPrice)}
                      </TableCell>
                      <TableCell className="text-center">
                        <Button
                          variant="ghost"
                          size="icon"
                          onClick={() => handleRemoveLine(line.id)}
                          disabled={lines.length <= 1}
                          className="text-destructive hover:text-destructive"
                        >
                          <Trash2 className="h-4 w-4" />
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>

            <div className="flex justify-end gap-4 pt-4 border-t">
              <div className="flex items-center gap-2 text-right">
                <span className="text-sm text-muted-foreground">Total Estimated Cost:</span>
                <span className="text-lg font-semibold font-mono">{formatCurrency(totalEstimatedCost)}</span>
              </div>
              <Button
                size="lg"
                onClick={handleSubmit}
                disabled={isSubmitting || isLoading}
              >
                {isSubmitting || isLoading ? (
                  <>
                    <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                    Recording...
                  </>
                ) : (
                  <>
                    <Save className="mr-2 h-4 w-4" />
                    Record Wastage
                  </>
                )}
              </Button>
            </div>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}