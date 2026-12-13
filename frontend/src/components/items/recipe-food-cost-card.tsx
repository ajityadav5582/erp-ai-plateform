"use client";

import * as React from "react";
import {
  useGetRecipeByItemQuery,
  type Recipe,
  type RecipeLine,
} from "@/services/recipe.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface RecipeFoodCostCardProps {
  itemId: number;
  sellingPrice: number;
  currencyCode?: string;
  onEditRecipe?: () => void;
}

export function formatCurrency(amount: number, currencyCode = "NPR"): string {
  return new Intl.NumberFormat("en-NP", {
    style: "currency",
    currency: currencyCode,
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(amount);
}

function formatNumber(value: number, decimals = 3): string {
  return new Intl.NumberFormat("en-NP", {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  }).format(value);
}

function formatPercent(value: number): string {
  return new Intl.NumberFormat("en-NP", {
    minimumFractionDigits: 1,
    maximumFractionDigits: 1,
  }).format(value) + "%";
}

function getFoodCostBadgeVariant(pct: number): "default" | "secondary" | "destructive" | "outline" {
  if (pct <= 30) return "default"; // green/optimal
  if (pct <= 35) return "secondary"; // amber/watch
  return "destructive"; // red/high
}

function getFoodCostBadgeLabel(pct: number): string {
  if (pct <= 30) return "Optimal";
  if (pct <= 35) return "Watch";
  return "High";
}

/**
 * Standard unit family conversions (KG/G, L/ML, DOZEN/PCS)
 * Returns multiplier or null if not a standard conversion
 */
function standardUnitConversion(fromCode: string, toCode: string): number | null {
  const from = fromCode.toUpperCase();
  const to = toCode.toUpperCase();

  // Mass: KG <-> G
  if ((from === "KG" || from === "KILOGRAM") && (to === "G" || to === "GRAM")) return 1000;
  if ((from === "G" || from === "GRAM") && (to === "KG" || to === "KILOGRAM")) return 0.001;

  // Volume: L <-> ML
  if ((from === "L" || from === "LTR" || from === "LITER" || from === "LITRE") && 
      (to === "ML" || to === "MILLILITER" || to === "MILLILITRE")) return 1000;
  if ((from === "ML" || from === "MILLILITER" || from === "MILLILITRE") && 
      (to === "L" || to === "LTR" || to === "LITER" || to === "LITRE")) return 0.001;

  // Count: DOZEN <-> PCS
  if ((from === "DOZEN" || from === "DOZ") && (to === "PCS" || to === "PIECE" || to === "PC")) return 12;
  if ((from === "PCS" || from === "PIECE" || from === "PC") && (to === "DOZEN" || to === "DOZ")) return 1 / 12;

  return null;
}

/**
 * Convert quantity from recipe line UOM to ingredient's base UOM using:
 * 1. Item-specific unit conversions
 * 2. Item's secondary UOM conversion factor
 * 3. Standard unit families
 * 4. Falls back to 1:1 with warning
 */
function convertToBaseUom(
  qty: number,
  lineUomCode: string,
  ingredient: { 
    uomCode: string; 
    secondaryUomCode?: string | null; 
    conversionFactor?: number | null;
    unitConversions?: { fromUnitCode: string; toUnitCode: string; conversionFactor: number }[];
  }
): { convertedQty: number; warning: string | null } {
  const toCode = ingredient.uomCode?.toUpperCase() ?? "";
  const fromCode = lineUomCode.toUpperCase();

  // Same unit - no conversion needed
  if (fromCode === toCode) {
    return { convertedQty: qty, warning: null };
  }

  // 1. Try item-specific unit conversions first
  if (ingredient.unitConversions && ingredient.unitConversions.length > 0) {
    // Direct conversion
    const direct = ingredient.unitConversions.find(
      (c) => c.fromUnitCode.toUpperCase() === fromCode && c.toUnitCode.toUpperCase() === toCode
    );
    if (direct) {
      return { convertedQty: qty * direct.conversionFactor, warning: null };
    }
    // Inverse conversion
    const inverse = ingredient.unitConversions.find(
      (c) => c.toUnitCode.toUpperCase() === fromCode && c.fromUnitCode.toUpperCase() === toCode
    );
    if (inverse) {
      return { convertedQty: qty / inverse.conversionFactor, warning: null };
    }
  }

  // 2. Try item's secondary UOM conversion
  const secondaryCode = ingredient.secondaryUomCode?.toUpperCase() ?? "";
  const primaryCode = toCode;
  
  if (secondaryCode && ingredient.conversionFactor && ingredient.conversionFactor > 0) {
    if (fromCode === secondaryCode) {
      return { convertedQty: qty * ingredient.conversionFactor, warning: null };
    }
    if (fromCode === primaryCode) {
      return { convertedQty: qty / ingredient.conversionFactor, warning: null };
    }
  }

  // 3. Standard unit family conversions
  const standardConversion = standardUnitConversion(fromCode, toCode);
  if (standardConversion !== null) {
    return { convertedQty: qty * standardConversion, warning: null };
  }

  // No conversion possible
  return { convertedQty: qty, warning: `Incompatible unit: ${lineUomCode} → ${ingredient.uomCode}` };
}

export function RecipeFoodCostCard({
  itemId,
  sellingPrice,
  currencyCode = "NPR",
  onEditRecipe,
}: RecipeFoodCostCardProps) {
  const { data: recipe, isLoading: recipeLoading } = useGetRecipeByItemQuery(itemId, {
    skip: !itemId,
  });
  const { data: itemsData } = useGetActiveItemsQuery({ size: 500 });

  // Map ingredients to their purchase prices and UOM info
  const ingredientMap = React.useMemo(() => {
    const map = new Map<number, {
      purchasePrice: number;
      uomCode: string;
      secondaryUomCode?: string | null;
      conversionFactor?: number | null;
      unitConversions?: { fromUnitCode: string; toUnitCode: string; conversionFactor: number }[];
    }>();
    itemsData?.content?.forEach((item) => {
      if (item.purchasePrice != null && item.purchasePrice > 0) {
        map.set(item.id, {
          purchasePrice: item.purchasePrice,
          uomCode: item.uomCode ?? "",
          secondaryUomCode: item.secondaryUomCode ?? null,
          conversionFactor: item.conversionFactor ?? null,
          unitConversions: item.unitConversions ?? [],
        });
      }
    });
    return map;
  }, [itemsData]);

  // Calculate costs
  const costData = React.useMemo(() => {
    if (!recipe || !recipe.lines?.length) return null;

    const yieldQty = recipe.yieldQty ?? 1;
    const lines = recipe.lines;
    let totalBatchCost = 0;

    const lineBreakdowns = lines.map((line) => {
      const wastagePct = line.wastagePct ?? 0;
      const effectiveQtyInLineUom = line.netQty * (1 + wastagePct / 100);
      
      const ingredient = ingredientMap.get(line.ingredientItemId);
      const unitCost = ingredient?.purchasePrice ?? 0;
      
      // Convert from recipe line UOM to ingredient's base UOM for cost calculation
      let convertedQty = effectiveQtyInLineUom;
      let uomWarning: string | null = null;
      
      if (ingredient && line.uomCode && line.uomCode !== ingredient.uomCode) {
        const conversion = convertToBaseUom(effectiveQtyInLineUom, line.uomCode, ingredient);
        convertedQty = conversion.convertedQty;
        uomWarning = conversion.warning;
      }
      
      const lineCost = convertedQty * unitCost;
      totalBatchCost += lineCost;

      return {
        ...line,
        effectiveQty: convertedQty,
        effectiveQtyInLineUom,
        unitCost,
        lineCost,
        uomWarning,
        pctOfDish: totalBatchCost > 0 ? (lineCost / totalBatchCost) * 100 : 0,
      };
    });

    const unitFoodCost = totalBatchCost / yieldQty;
    const foodCostPct = sellingPrice > 0 ? (unitFoodCost / sellingPrice) * 100 : 0;
    const grossMarginAmount = sellingPrice - unitFoodCost;
    const grossMarginPct = sellingPrice > 0 ? (grossMarginAmount / sellingPrice) * 100 : 0;

    return {
      totalBatchCost,
      unitFoodCost,
      foodCostPct,
      grossMarginAmount,
      grossMarginPct,
      yieldQty,
      lineBreakdowns,
    };
  }, [recipe, sellingPrice, ingredientMap]);

  if (recipeLoading) {
    return (
      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            Recipe Food Cost
            <Skeleton className="h-4 w-20 animate-pulse" />
          </CardTitle>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 sm:grid-cols-4">
            <Skeleton className="h-20 w-full" />
            <Skeleton className="h-20 w-full" />
            <Skeleton className="h-20 w-full" />
            <Skeleton className="h-20 w-full" />
          </div>
        </CardContent>
      </Card>
    );
  }

  if (!costData) {
    return (
      <Card>
        <CardHeader>
          <CardTitle>Recipe Food Cost</CardTitle>
        </CardHeader>
        <CardContent className="text-center py-8 text-muted-foreground">
          No active recipe found for this item.
        </CardContent>
      </Card>
    );
  }

  const { totalBatchCost, unitFoodCost, foodCostPct, grossMarginAmount, grossMarginPct, yieldQty, lineBreakdowns } = costData;

  return (
    <Card className="border-l-4 border-primary">
      <CardHeader>
        <CardTitle className="flex items-center gap-2 text-lg">
          <span className="relative flex h-8 w-8 items-center justify-center rounded-lg bg-primary/10 text-primary">
            <svg className="size-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <circle cx="12" cy="12" r="10" />
              <path d="M12 6v6l4 2" />
            </svg>
          </span>
          Recipe Food Cost & Margin
        </CardTitle>
      </CardHeader>
      <CardContent className="space-y-6">
        {/* KPI Summary Grid */}
        <div className="grid gap-2.5 sm:grid-cols-2">
          <div className="rounded-xl border border-border bg-card p-2.5">
            <p className="text-xs font-medium text-muted-foreground uppercase tracking-wider">
              Unit Food Cost
            </p>
            <p className="mt-1 text-xl font-bold text-foreground tabular-nums">
              {formatCurrency(unitFoodCost, currencyCode)}
            </p>
            <p className="text-xs text-muted-foreground mt-1">
              Per portion ({formatNumber(yieldQty, 2)} {recipe?.yieldUomCode ?? "units"})
            </p>
          </div>
          <div className="rounded-xl border border-border bg-card p-2.5">
            <p className="text-xs font-medium text-muted-foreground uppercase tracking-wider">
              Menu Selling Price
            </p>
            <p className="mt-1 text-xl font-bold text-foreground tabular-nums">
              {formatCurrency(sellingPrice, currencyCode)}
            </p>
          </div>
          <div className="rounded-xl border border-border bg-card p-2.5">
            <p className="text-xs font-medium text-muted-foreground uppercase tracking-wider">
              Gross Margin
            </p>
            <p className="mt-1 text-xl font-bold text-emerald-600 tabular-nums">
              {formatCurrency(grossMarginAmount, currencyCode)}
            </p>
            <p className="text-xs text-emerald-600 mt-1">
              {formatPercent(grossMarginPct)} margin
            </p>
          </div>
          <div className="rounded-xl border border-border bg-card p-2.5">
            <p className="text-xs font-medium text-muted-foreground uppercase tracking-wider">
              Food Cost %
            </p>
            <div className="mt-1 flex items-center gap-2">
              <span className="text-xl font-bold text-foreground tabular-nums">
                {formatPercent(foodCostPct)}
              </span>
              <Badge variant={getFoodCostBadgeVariant(foodCostPct)} className="text-xs">
                {getFoodCostBadgeLabel(foodCostPct)}
              </Badge>
            </div>
            <p className="text-xs text-muted-foreground mt-1">
              Benchmark: &le;30% optimal &middot; 30-35% watch &middot; &gt;35% high
            </p>
          </div>
        </div>

        {/* Edit Recipe Shortcut */}
        <div>
          {onEditRecipe ? (
            <div className="mt-4 pt-4 border-t border-border">
              <Button
                variant="ghost"
                size="sm"
                onClick={onEditRecipe}
                className="w-full sm:w-auto"
              >
                <svg className="mr-1.5 size-3.5" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7" />
                  <path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15h9a2 2 0 0 0 2-2v-9" />
                </svg>
                Edit Recipe
              </Button>
            </div>
          ) : null}
        </div>

        {/* Ingredient Cost Breakdown Table */}
        <div className="space-y-3">
          <h4 className="text-sm font-semibold text-foreground">Ingredient Cost Breakdown</h4>
          <div className="rounded-lg border border-border overflow-hidden">
            <div className="overflow-x-auto">
              <Table>
                <TableHeader className="bg-muted/40">
                  <TableRow>
                    <TableHead className="w-[35%]">Ingredient</TableHead>
                    <TableHead className="w-[12%] text-right">Net Qty</TableHead>
                    <TableHead className="w-[10%] text-right">Wastage %</TableHead>
                    <TableHead className="w-[15%] text-right">Effective Qty</TableHead>
                    <TableHead className="w-[13%] text-right">Unit Cost</TableHead>
                    <TableHead className="w-[15%] text-right">Line Cost</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {lineBreakdowns.map((line) => (
                    <TableRow key={line.id}>
                      <TableCell className="font-medium">
                        {line.ingredientItemName} ({line.ingredientItemSku})
                      </TableCell>
                      <TableCell className="text-right font-mono">{formatNumber(line.netQty)}</TableCell>
                      <TableCell className="text-right font-mono">
                        {line.wastagePct !== null && line.wastagePct !== undefined
                          ? formatPercent(line.wastagePct)
                          : "—"}
                      </TableCell>
                      <TableCell className="text-right font-mono font-semibold">
                        {formatNumber(line.effectiveQty)}
                        {line.uomWarning && (
                          <span className="ml-1 text-[10px] text-amber-600" title={line.uomWarning}>
                            ⚠
                          </span>
                        )}
                      </TableCell>
                      <TableCell className="text-right font-mono">{formatCurrency(line.unitCost, currencyCode)}</TableCell>
                      <TableCell className="text-right font-mono font-semibold text-primary">
                        {formatCurrency(line.lineCost, currencyCode)}
                      </TableCell>
                    </TableRow>
                  ))}
                  <TableRow className="bg-muted/30 font-semibold">
                    <TableCell>Total Batch Cost</TableCell>
                    <TableCell />
                    <TableCell />
                    <TableCell />
                    <TableCell className="text-right font-mono">{formatCurrency(totalBatchCost, currencyCode)}</TableCell>
                    <TableCell className="text-right font-mono font-semibold text-primary">
                      {formatCurrency(totalBatchCost, currencyCode)}
                    </TableCell>
                  </TableRow>
                </TableBody>
              </Table>
            </div>
          </div>
        </div>
      </CardContent>
    </Card>
  );
}