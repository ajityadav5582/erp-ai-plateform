"use client";

import * as React from "react";
import { Plus, Trash2, Calculator, AlertTriangle, AlertCircle } from "lucide-react";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { useGetActiveUnitsQuery } from "@/services/unit.service";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { formatCurrency } from "@/components/items/recipe-food-cost-card";
import { cn } from "@/lib/utils";

// Generate UUID with fallback for environments without crypto.randomUUID
function generateId(): string {
  if (typeof window !== "undefined" && window.crypto && window.crypto.randomUUID) {
    return window.crypto.randomUUID();
  }
  // Fallback for environments without crypto.randomUUID
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === "x" ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

export interface RecipeIngredientRow {
  id: string;
  ingredientItemId: number;
  netQty: number;
  uomId: number;
  wastagePct: number;
}

export interface RecipeBuilderSectionProps {
  rows: RecipeIngredientRow[];
  onChange: (rows: RecipeIngredientRow[]) => void;
  sellingPrice?: number;
  yieldQty?: number;
  yieldUomId?: number;
  onYieldChange?: (yieldQty: number, yieldUomId?: number) => void;
  disabled?: boolean;
}

interface IngredientOption {
  id: number;
  name: string;
  sku: string;
  uomId: number;
  uomCode: string;
  purchasePrice: number;
  secondaryUomCode?: string | null;
  conversionFactor?: number | null;
  unitConversions?: { fromUnitId: number; fromUnitCode: string; toUnitId: number; toUnitCode: string; conversionFactor: number }[];
}

interface UnitOption {
  id: number;
  name: string;
  code: string;
  dimension: string;
  symbol: string | null;
}

/**
 * Comprehensive UOM conversion using item's secondary UOM, conversion factor,
 * and item-specific unit conversions. Falls back to standard unit families.
 */
function convertUomToBase(
  qty: number,
  fromUnitCode: string,
  item: IngredientOption,
  allUnits: UnitOption[]
): { convertedQty: number; warning: string | null } {
  const toUnitCode = item.uomCode?.toUpperCase() ?? "";
  const fromCode = fromUnitCode.toUpperCase();

  // Same unit - no conversion needed
  if (fromCode === toUnitCode) {
    return { convertedQty: qty, warning: null };
  }

  // 1. Try item-specific unit conversions first
  if (item.unitConversions && item.unitConversions.length > 0) {
    // Direct conversion
    const direct = item.unitConversions.find(
      (c) => c.fromUnitCode.toUpperCase() === fromCode && c.toUnitCode.toUpperCase() === toUnitCode
    );
    if (direct) {
      return { convertedQty: qty * direct.conversionFactor, warning: null };
    }
    // Inverse conversion
    const inverse = item.unitConversions.find(
      (c) => c.toUnitCode.toUpperCase() === fromCode && c.fromUnitCode.toUpperCase() === toUnitCode
    );
    if (inverse) {
      return { convertedQty: qty / inverse.conversionFactor, warning: null };
    }
  }

  // 2. Try item's secondary UOM conversion
  if (item.secondaryUomCode && item.conversionFactor && item.conversionFactor > 0) {
    const secondaryCode = item.secondaryUomCode.toUpperCase();
    const primaryCode = toUnitCode;
    
    if (fromCode === secondaryCode) {
      return { convertedQty: qty * item.conversionFactor, warning: null };
    }
    if (fromCode === primaryCode) {
      return { convertedQty: qty / item.conversionFactor, warning: null };
    }
  }

  // 3. Standard unit family conversions
  const standardConversion = standardUnitConversion(fromCode, toUnitCode);
  if (standardConversion !== null) {
    return { convertedQty: qty * standardConversion, warning: null };
  }

  // 4. Try to find a conversion path through standard units
  const pathConversion = findConversionPath(fromCode, toUnitCode, allUnits);
  if (pathConversion !== null) {
    return { convertedQty: qty * pathConversion, warning: null };
  }

  // No conversion possible
  return { convertedQty: qty, warning: `Incompatible unit: ${fromUnitCode} → ${toUnitCode}` };
}

/**
 * Standard unit family conversions (KG/G, L/ML, DOZEN/PCS)
 * Returns multiplier or null if not a standard conversion
 */
function standardUnitConversion(fromCode: string, toCode: string): number | null {
  // Mass: KG <-> G
  if ((fromCode === "KG" || fromCode === "KILOGRAM") && (toCode === "G" || toCode === "GRAM")) return 1000;
  if ((fromCode === "G" || fromCode === "GRAM") && (toCode === "KG" || toCode === "KILOGRAM")) return 0.001;

  // Volume: L <-> ML
  if ((fromCode === "L" || fromCode === "LTR" || fromCode === "LITER" || fromCode === "LITRE") && 
      (toCode === "ML" || toCode === "MILLILITER" || toCode === "MILLILITRE")) return 1000;
  if ((fromCode === "ML" || fromCode === "MILLILITER" || fromCode === "MILLILITRE") && 
      (toCode === "L" || toCode === "LTR" || toCode === "LITER" || toCode === "LITRE")) return 0.001;

  // Count: DOZEN <-> PCS
  if ((fromCode === "DOZEN" || fromCode === "DOZ") && (toCode === "PCS" || toCode === "PIECE" || toCode === "PC")) return 12;
  if ((fromCode === "PCS" || fromCode === "PIECE" || fromCode === "PC") && (toCode === "DOZEN" || toCode === "DOZ")) return 1 / 12;

  return null;
}

/**
 * Find conversion path through intermediate standard units
 * e.g., PKT -> G (via item conversion) -> KG (standard) -> target
 */
function findConversionPath(_fromCode: string, _toCode: string, _allUnits: UnitOption[]): number | null {
  // For now, return null - could be extended with graph-based path finding
  return null;
}

/**
 * Get compatible units for an ingredient:
 * - The ingredient's base UOM
 * - The ingredient's secondary UOM (if defined)
 * - Standard units in the same dimension family
 * - Any units with item-specific conversions defined
 */
function getCompatibleUnits(item: IngredientOption, allUnits: UnitOption[]): UnitOption[] {
  const compatible = new Set<number>();
  const baseUomId = item.uomId;

  // Always include base UOM
  compatible.add(baseUomId);

  // Include secondary UOM if defined
  if (item.secondaryUomCode) {
    const secondaryUnit = allUnits.find((u) => u.code.toUpperCase() === item.secondaryUomCode?.toUpperCase());
    if (secondaryUnit) compatible.add(secondaryUnit.id);
  }

  // Include units from item-specific conversions
  if (item.unitConversions) {
    item.unitConversions.forEach((c) => {
      compatible.add(c.fromUnitId);
      compatible.add(c.toUnitId);
    });
  }

  // Include standard units in the same dimension
  const baseUnit = allUnits.find((u) => u.id === baseUomId);
  if (baseUnit?.dimension) {
    allUnits
      .filter((u) => u.dimension === baseUnit.dimension)
      .forEach((u) => compatible.add(u.id));
  }

  // Return unique compatible units
  return allUnits.filter((u) => compatible.has(u.id));
}

export function RecipeBuilderSection({
  rows,
  onChange,
  sellingPrice = 0,
  yieldQty = 1,
  yieldUomId,
  onYieldChange,
  disabled = false,
}: RecipeBuilderSectionProps) {
  const { data: itemsData } = useGetActiveItemsQuery({ size: 500 });
  const { data: unitsData } = useGetActiveUnitsQuery();

  // Filter items that can be used as ingredients (raw materials, components)
  const ingredientItems = React.useMemo(() => {
    const items = itemsData?.content ?? [];
    return items
      .filter((item) => item.isComponent || item.itemType === "RAW_MATERIAL")
      .map((item) => ({
        id: item.id,
        name: item.nameEn,
        sku: item.sku,
        uomId: item.uomId,
        uomCode: item.uomCode ?? "",
        purchasePrice: item.purchasePrice ?? 0,
        secondaryUomCode: item.secondaryUomCode ?? null,
        conversionFactor: item.conversionFactor ?? null,
        unitConversions: item.unitConversions ?? [],
      }));
  }, [itemsData]);

  const allUnits = React.useMemo(() => {
    const units = unitsData ?? [];
    return units.map((u) => ({
      id: u.id,
      name: u.name,
      code: u.code,
      dimension: u.dimension,
      symbol: u.symbol,
    }));
  }, [unitsData]);

  const handleAddRow = () => {
    const newRow: RecipeIngredientRow = {
      id: generateId(),
      ingredientItemId: 0,
      netQty: 0,
      uomId: 0,
      wastagePct: 0,
    };
    onChange([...rows, newRow]);
  };

  const handleRemoveRow = (rowId: string) => {
    onChange(rows.filter((r) => r.id !== rowId));
  };

  const handleIngredientChange = (rowId: string, itemId: number) => {
    const item = ingredientItems.find((i) => i.id === itemId);
    const newRows = rows.map((row) => {
      if (row.id !== rowId) return row;
      return {
        ...row,
        ingredientItemId: itemId,
        uomId: item?.uomId ?? 0,
      };
    });
    onChange(newRows);
  };

  const handleNetQtyChange = (rowId: string, netQty: number) => {
    onChange(rows.map((r) => (r.id === rowId ? { ...r, netQty } : r)));
  };

  const handleUomChange = (rowId: string, uomId: number) => {
    onChange(rows.map((r) => (r.id === rowId ? { ...r, uomId } : r)));
  };

  const handleWastageChange = (rowId: string, wastagePct: number) => {
    onChange(rows.map((r) => (r.id === rowId ? { ...r, wastagePct } : r)));
  };

  // Calculate costs for each row with comprehensive UOM conversion
  const rowCosts = React.useMemo(() => {
    return rows.map((row) => {
      const item = ingredientItems.find((i) => i.id === row.ingredientItemId);
      if (!item) {
        return { item: null, unitCost: 0, effectiveQty: 0, lineCost: 0, convertedQty: 0, hasPurchasePrice: false, uomWarning: null };
      }
      const unitCost = item?.purchasePrice ?? 0;
      const effectiveQty = row.netQty * (1 + (row.wastagePct ?? 0) / 100);
      
      let convertedQty = effectiveQty;
      let uomWarning: string | null = null;
      
      if (row.uomId && row.uomId !== item.uomId && row.netQty > 0) {
        const fromUnit = allUnits.find((u) => u.id === row.uomId);
        const fromUnitCode = fromUnit?.code ?? "";
        
        const conversion = convertUomToBase(row.netQty, fromUnitCode, item, allUnits);
        convertedQty = conversion.convertedQty * (1 + (row.wastagePct ?? 0) / 100);
        uomWarning = conversion.warning;
      }
      
      const lineCost = convertedQty * unitCost;
      return { item, unitCost, effectiveQty, lineCost, convertedQty, hasPurchasePrice: unitCost > 0, uomWarning };
    });
  }, [rows, ingredientItems, allUnits]);

  const totalBatchCost = rowCosts.reduce((sum, r) => sum + r.lineCost, 0);
  const unitFoodCost = totalBatchCost / (yieldQty || 1);
  const foodCostPct = sellingPrice > 0 ? (unitFoodCost / sellingPrice) * 100 : 0;

  if (rows.length === 0) {
    return (
      <Card className="border-dashed">
        <CardContent className="py-8 text-center">
          <div className="flex flex-col items-center gap-3">
            <Calculator className="size-10 text-muted-foreground/50" />
            <div className="text-sm">
              <p className="font-medium text-foreground">No recipe ingredients added yet.</p>
              <p className="text-muted-foreground">
                Click &ldquo;Add Ingredient&rdquo; to start building the recipe.
              </p>
            </div>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleAddRow}
              disabled={disabled}
              className="w-auto"
            >
              <Plus className="mr-1.5 size-4" />
              Add Ingredient
            </Button>
          </div>
        </CardContent>
      </Card>
    );
  }

  return (
    <Card className="border-l-4 border-primary">
      <CardHeader className="pb-2">
        <CardTitle className="flex items-center gap-2 text-base">
          <Calculator className="size-4 text-primary" />
          Recipe / BOM Ingredients
          {rows.length > 0 && (
            <Badge variant="secondary" className="text-xs">
              {rows.length} ingredient(s)
            </Badge>
          )}
        </CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        {/* Recipe Yield Configuration */}
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 p-3 bg-muted/30 rounded-lg border border-border/50">
          <div>
            <Label className="text-xs font-medium text-muted-foreground">Yield Quantity</Label>
            <Input
              type="number"
              step="0.001"
              min="0.001"
              value={yieldQty ?? 1}
              onChange={(e) => onYieldChange?.(parseFloat(e.target.value) || 1, yieldUomId ?? 0)}
              disabled={disabled}
              className="h-8 text-sm text-right mt-1"
              placeholder="e.g., 1"
            />
          </div>
          <div>
            <Label className="text-xs font-medium text-muted-foreground">Yield Unit (UOM)</Label>
            <Select
              value={yieldUomId?.toString() ?? ""}
              onValueChange={(v) => onYieldChange?.(yieldQty ?? 1, v ? parseInt(v, 10) : undefined)}
              disabled={disabled}
            >
              <SelectTrigger className="h-8 text-sm">
                <SelectValue placeholder="Select yield unit" />
              </SelectTrigger>
              <SelectContent>
                {allUnits.map((unit) => (
                  <SelectItem key={unit.id} value={unit.id.toString()}>
                    {unit.name} ({unit.code})
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
        </div>

        {/* Ingredient Rows */}
        <div className="space-y-3">
          {rows.map((row, index) => {
            const costData = rowCosts[index];
            const item = ingredientItems.find((i) => i.id === row.ingredientItemId);
            const compatibleUnits = item ? getCompatibleUnits(item, allUnits) : allUnits;
            return (
              <div
                key={row.id}
                className="flex flex-col gap-2 sm:flex-row sm:items-end rounded-lg border border-border/60 bg-card p-3 shadow-xs overflow-hidden"
              >
                {/* Ingredient Select */}
                <div className="flex-1 min-w-0 sm:w-52">
                  <Label className="text-xs font-medium text-muted-foreground">
                    Ingredient
                  </Label>
                  <Select
                    value={row.ingredientItemId.toString()}
                    onValueChange={(v) =>
                      handleIngredientChange(row.id, v ? parseInt(v, 10) : 0)
                    }
                    disabled={disabled}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Select ingredient" />
                    </SelectTrigger>
                    <SelectContent className="max-h-60">
                      {ingredientItems.map((item) => (
                        <SelectItem key={item.id} value={item.id.toString()}>
                          {item.name} ({item.sku}) — {item.uomCode}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>

                {/* Net Qty */}
                <div className="w-full sm:w-24">
                  <Label className="text-xs font-medium text-muted-foreground">
                    Net Qty
                  </Label>
                  <Input
                    type="number"
                    step="0.001"
                    min="0"
                    value={row.netQty}
                    onChange={(e) => handleNetQtyChange(row.id, parseFloat(e.target.value) || 0)}
                    disabled={disabled || !row.ingredientItemId}
                    className="h-8 text-xs text-right"
                    placeholder="Qty"
                  />
                </div>

                {/* Unit (UOM) - filtered to compatible units */}
                <div className="w-full sm:w-28">
                  <Label className="text-xs font-medium text-muted-foreground">
                    Unit
                    {costData?.uomWarning && (
                      <span className="ml-1" title={costData.uomWarning}>
                        <AlertTriangle className="size-3 text-amber-500" />
                      </span>
                    )}
                  </Label>
                  <Select
                    value={row.uomId.toString()}
                    onValueChange={(v) => handleUomChange(row.id, v ? parseInt(v, 10) : 0)}
                    disabled={disabled || !row.ingredientItemId}
                  >
                    <SelectTrigger className="h-8 text-xs">
                      <SelectValue placeholder="Unit" />
                    </SelectTrigger>
                    <SelectContent>
                      {compatibleUnits.map((unit) => (
                        <SelectItem key={unit.id} value={unit.id.toString()}>
                          {unit.name} ({unit.code})
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  {costData?.uomWarning && (
                    <p className="text-[10px] text-destructive mt-0.5">{costData.uomWarning}</p>
                  )}
                </div>

                {/* Wastage % */}
                <div className="w-full sm:w-20">
                  <Label className="text-xs font-medium text-muted-foreground">
                    Wastage %
                  </Label>
                  <Input
                    type="number"
                    step="0.01"
                    min="0"
                    max="100"
                    value={row.wastagePct ?? 0}
                    onChange={(e) =>
                      handleWastageChange(row.id, parseFloat(e.target.value) || 0)
                    }
                    disabled={disabled || !row.ingredientItemId}
                    className="h-8 text-xs text-right"
                    placeholder="%"
                  />
                </div>

                {/* Est. Cost Preview */}
                <div className="w-full sm:w-32 flex items-end gap-1">
                  <div className="flex-1 min-w-0">
                    <Label className="text-xs font-medium text-muted-foreground">
                      Est. Cost (NPR)
                    </Label>
                    <div className="h-8 flex items-center justify-end px-2 text-xs font-mono text-primary bg-muted/50 rounded border border-border/50 truncate">
                      {costData ? (
                        formatCurrency(costData.lineCost)
                      ) : (
                        "—"
                      )}
                    </div>
                  </div>
                  {/* Warning badge for missing purchase price */}
                  {costData?.item && !costData.hasPurchasePrice && (
                    <Badge variant="outline" className="text-[10px] h-5 shrink-0" title="No purchase cost set for this ingredient">
                      <AlertCircle className="mr-1 size-2.5" />
                      No cost
                    </Badge>
                  )}
                </div>

                {/* Remove Button */}
                <div className="w-full sm:w-10 flex justify-end">
                  <Label className="text-xs font-medium text-muted-foreground invisible">Remove</Label>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    onClick={() => handleRemoveRow(row.id)}
                    disabled={disabled}
                    className="text-destructive hover:text-destructive h-8"
                  >
                    <Trash2 className="size-4" />
                  </Button>
                </div>
              </div>
            );
          })}
        </div>

        {/* Add Ingredient Button */}
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={handleAddRow}
          disabled={disabled}
          className="w-full sm:w-auto"
        >
          <Plus className="mr-1.5 size-4" />
          Add Ingredient
        </Button>

        {/* Cost Summary Footer */}
        {(sellingPrice > 0 || totalBatchCost > 0) && (
          <div className="rounded-lg bg-muted/30 p-3 border border-border/50">
            <div className="grid gap-2 sm:grid-cols-3 text-sm">
              <div className="flex flex-col gap-0.5">
                <span className="text-xs text-muted-foreground">Total Batch Cost</span>
                <span className="font-semibold text-foreground">
                  {formatCurrency(totalBatchCost)}
                </span>
              </div>
              <div className="flex flex-col gap-0.5">
                <span className="text-xs text-muted-foreground">
                  Unit Food Cost (per {yieldQty} yield)
                </span>
                <span className="font-semibold text-foreground">
                  {formatCurrency(unitFoodCost)}
                </span>
              </div>
              {sellingPrice > 0 && (
                <div className="flex flex-col gap-0.5">
                  <span className="text-xs text-muted-foreground">Est. Food Cost %</span>
                  <span
                    className={cn(
                      "font-semibold",
                      foodCostPct <= 30 ? "text-emerald-600" : foodCostPct <= 35 ? "text-amber-600" : "text-destructive"
                    )}
                  >
                    {foodCostPct.toFixed(1)}%
                    <Badge
                      variant={
                        foodCostPct <= 30 ? "default" : foodCostPct <= 35 ? "secondary" : "destructive"
                      }
                      className="ml-1.5 text-[10px]"
                    >
                      {foodCostPct <= 30 ? "Optimal" : foodCostPct <= 35 ? "Watch" : "High"}
                    </Badge>
                  </span>
                </div>
              )}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
}