"use client";

import * as React from "react";
import {
  Save,
  Loader2,
  AlertCircle,
  ChevronDown,
  ChevronUp,
  HelpCircle,
} from "lucide-react";
import {
  useRecordBatchPrep,
} from "@/services/kitchen.service";
import { useGetWarehousesByBranchQuery } from "@/services/warehouse.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { useGetActiveUnitsQuery } from "@/services/unit.service";
import { useGetRecipeByItemQuery } from "@/services/recipe.service";
import { useSelectedFiscalYear } from "@/config/company-context";
import { useAppSelector } from "@/store/hooks";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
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

interface BatchPrepForm {
  finishedItemId: number | null;
  producedQty: string;
  unitId: number | null;
  notes: string;
}

function formatNumber(amount: number): string {
  return new Intl.NumberFormat("en-US", {
    minimumFractionDigits: 3,
    maximumFractionDigits: 3,
  }).format(amount);
}

export default function BatchPrepPage() {
  const branchId = useAppSelector((state) => state.branch.activeBranchId);
  const branchName = useAppSelector((state) => state.branch.activeBranchName);
  const fiscalYear = useSelectedFiscalYear();
  const fiscalYearId = fiscalYear?.id ?? null;

  const { data: warehousesData } = useGetWarehousesByBranchQuery(branchId ?? 0, {
    skip: !branchId,
  });
  const { data: itemsData } = useGetActiveItemsQuery({ size: 200 });
  const { data: unitsData } = useGetActiveUnitsQuery();

  const [recordBatchPrep, { isLoading }] = useRecordBatchPrep();
  const [form, setForm] = React.useState<BatchPrepForm>({
    finishedItemId: null,
    producedQty: "",
    unitId: null,
    notes: "",
  });
  const [prepDate, setPrepDate] = React.useState(() => new Date().toISOString().split("T")[0]);
  const [selectedWarehouseId, setSelectedWarehouseId] = React.useState<number | null>(null);
  const [isSubmitting, setIsSubmitting] = React.useState(false);

  const items = itemsData?.content ?? [];
  const manufacturedItems = items.filter((item) => item.isManufactured);

  const { data: recipe, isLoading: recipeLoading } = useGetRecipeByItemQuery(
    form.finishedItemId ?? 0,
    { skip: !form.finishedItemId }
  );

  const explodedIngredients = React.useMemo(() => {
    if (!recipe || !recipe.lines.length || !form.producedQty) return [];
    const producedQty = parseFloat(form.producedQty);
    if (isNaN(producedQty) || producedQty <= 0 || !recipe.yieldQty || recipe.yieldQty <= 0) return [];

    const factor = producedQty / recipe.yieldQty;
    return recipe.lines.map((line) => ({
      ...line,
      requiredQty: line.netQty * factor,
      requiredQtyWithWastage: line.netQty * factor * (1 + (line.wastagePct ?? 0) / 100),
    }));
  }, [recipe, form.producedQty]);

  const handleSubmit = async () => {
    if (!branchId) {
      toast.error("Please select a branch first");
      return;
    }
    if (!fiscalYearId) {
      toast.error("No fiscal year selected");
      return;
    }
    if (!selectedWarehouseId) {
      toast.error("Please select a warehouse");
      return;
    }
    if (!form.finishedItemId) {
      toast.error("Please select a sub-recipe item");
      return;
    }
    if (!recipe) {
      toast.error("No active recipe found for the selected item");
      return;
    }
    const producedQty = parseFloat(form.producedQty);
    if (isNaN(producedQty) || producedQty <= 0) {
      toast.error("Produced quantity must be greater than 0");
      return;
    }
    if (!form.unitId) {
      toast.error("Please select a unit");
      return;
    }
    if (!prepDate) {
      toast.error("Please select a prep date");
      return;
    }

    setIsSubmitting(true);
    try {
      const payload = {
        branchId,
        warehouseId: selectedWarehouseId,
        fiscalYearId: fiscalYearId!,
        prepDate,
        finishedItemId: form.finishedItemId,
        producedQty,
        unitId: form.unitId,
        notes: form.notes.trim() || undefined,
      };

      const result = await recordBatchPrep(payload).unwrap();
      const refNumber = (result as { referenceNumber?: string }).referenceNumber;
      toast.success(refNumber ? `Batch prep recorded: ${refNumber}` : "Batch prep recorded successfully");

      setForm({ finishedItemId: null, producedQty: "", unitId: null, notes: "" });
      setPrepDate(new Date().toISOString().split("T")[0]);
      setSelectedWarehouseId(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to record batch prep"));
    } finally {
      setIsSubmitting(false);
    }
  };

  const warehouses = warehousesData ?? [];

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Daily Batch Prep"
        description="Produce sub-recipes and prep batches while deducting exploded raw ingredients"
      />

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="lg:col-span-2 space-y-6">
          <Card>
            <CardHeader>
              <CardTitle>Record Batch Prep</CardTitle>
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
                  <Label htmlFor="prepDate" className="block text-sm font-medium mb-1">
                    Prep Date
                  </Label>
                  <Input
                    id="prepDate"
                    type="date"
                    value={prepDate}
                    onChange={(e) => setPrepDate(e.target.value)}
                    max={new Date().toISOString().split("T")[0]}
                  />
                </div>
                <div>
                  <Label htmlFor="finishedItem" className="block text-sm font-medium mb-1">
                    Sub-Recipe Item
                  </Label>
                  <Select
                    value={form.finishedItemId?.toString() ?? ""}
                    onValueChange={(v) =>
                      setForm((prev) => ({ ...prev, finishedItemId: v ? parseInt(v, 10) : null, unitId: null }))
                    }
                  >
                    <SelectTrigger>
                      <SelectValue placeholder="Select sub-recipe item" />
                    </SelectTrigger>
                    <SelectContent>
                      {manufacturedItems.map((item) => (
                        <SelectItem key={item.id} value={item.id.toString()}>
                          {item.nameEn} ({item.sku})
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
              </div>

              <div className="grid gap-4 sm:grid-cols-3">
                <div>
                  <Label htmlFor="producedQty" className="block text-sm font-medium mb-1">
                    Produced Quantity
                  </Label>
                  <Input
                    id="producedQty"
                    type="number"
                    step="0.001"
                    min="0.001"
                    value={form.producedQty}
                    onChange={(e) => setForm((prev) => ({ ...prev, producedQty: e.target.value }))}
                    className="text-right"
                    placeholder="Qty"
                  />
                </div>
                <div>
                  <Label htmlFor="unit" className="block text-sm font-medium mb-1">
                    Unit (UOM)
                  </Label>
                  <Select
                    value={form.unitId?.toString() ?? ""}
                    onValueChange={(v) => setForm((prev) => ({ ...prev, unitId: v ? parseInt(v, 10) : null }))}
                    disabled={!form.finishedItemId}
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
                </div>
              </div>

              <div>
                <Label htmlFor="notes" className="block text-sm font-medium mb-1">
                  Notes
                </Label>
                <Textarea
                  id="notes"
                  value={form.notes}
                  onChange={(e) => setForm((prev) => ({ ...prev, notes: e.target.value }))}
                  placeholder="Optional notes about this batch prep..."
                  rows={2}
                />
              </div>

              <Button
                size="lg"
                onClick={handleSubmit}
                disabled={isSubmitting || isLoading}
                className="w-full sm:w-auto"
              >
                {isSubmitting || isLoading ? (
                  <>
                    <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                    Recording...
                  </>
                ) : (
                  <>
                    <Save className="mr-2 h-4 w-4" />
                    Record Batch Prep
                  </>
                )}
              </Button>
            </CardContent>
          </Card>
        </div>

        <div className="space-y-6">
          <Card>
            <CardHeader>
              <div className="flex items-center justify-between">
                <CardTitle className="text-lg">Ingredient Consumption Preview</CardTitle>
                {recipeLoading && <Loader2 className="h-4 w-4 animate-spin" />}
              </div>
              <CardDescription>
                Raw ingredients that will be consumed based on the active recipe for the selected item.
              </CardDescription>
            </CardHeader>
            <CardContent>
              {form.finishedItemId && !recipe && !recipeLoading ? (
                <div className="text-center py-8 text-muted-foreground">
                  <AlertCircle className="mx-auto h-8 w-8 mb-2 text-amber-500" />
                  <p className="text-sm">No active recipe found for this item.</p>
                  <p className="text-xs mt-1">Create a recipe in Master Data &gt; Recipes first.</p>
                </div>
              ) : explodedIngredients.length > 0 ? (
                <div className="overflow-x-auto">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead className="w-[40%]">Ingredient</TableHead>
                        <TableHead className="w-[20%] text-right">Required Qty</TableHead>
                        <TableHead className="w-[15%]">Unit</TableHead>
                        <TableHead className="w-[15%] text-right">Wastage %</TableHead>
                        <TableHead className="w-[10%] text-right">Total</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {explodedIngredients.map((ing) => (
                        <TableRow key={ing.ingredientItemId}>
                          <TableCell className="font-medium">{ing.ingredientItemName}</TableCell>
                          <TableCell className="text-right font-mono">{formatNumber(ing.requiredQty)}</TableCell>
                          <TableCell>{ing.uomCode}</TableCell>
                          <TableCell className="text-right font-mono">
                            {ing.wastagePct !== null && ing.wastagePct !== undefined
                              ? formatNumber(ing.wastagePct) + "%"
                              : "—"}
                          </TableCell>
                          <TableCell className="text-right font-mono font-semibold">
                            {formatNumber(ing.requiredQtyWithWastage)}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </div>
              ) : form.finishedItemId && recipeLoading ? (
                <div className="text-center py-8">
                  <Loader2 className="mx-auto h-8 w-8 animate-spin text-primary" />
                  <p className="mt-2 text-sm text-muted-foreground">Loading recipe...</p>
                </div>
              ) : (
                <div className="text-center py-8 text-muted-foreground">
                  <HelpCircle className="mx-auto h-8 w-8 mb-2" />
                  <p className="text-sm">Select a sub-recipe item and enter quantity to preview consumption.</p>
                </div>
              )}
            </CardContent>
          </Card>

          {recipe && (
            <Card className="border-primary/20 bg-primary/5">
              <CardHeader>
                <CardTitle className="text-lg flex items-center gap-2">
                  <ChevronDown className="h-4 w-4" />
                  Active Recipe Details
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-3 text-sm">
                <div className="grid gap-2 sm:grid-cols-2 text-muted-foreground">
                  <div>
                    <span className="font-medium">Recipe:</span> {recipe.name} ({recipe.code})
                  </div>
                  <div>
                    <span className="font-medium">Yield:</span> {formatNumber(recipe.yieldQty)} {recipe.yieldUomCode}
                  </div>
                  <div className="sm:col-span-2">
                    <span className="font-medium">Lines:</span> {recipe.lines.length} ingredient(s)
                  </div>
                  {recipe.notes && (
                    <div className="sm:col-span-2">
                      <span className="font-medium">Notes:</span> {recipe.notes}
                    </div>
                  )}
                </div>
              </CardContent>
            </Card>
          )}
        </div>
      </div>
    </div>
  );
}