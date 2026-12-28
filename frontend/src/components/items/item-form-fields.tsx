"use client";

import { useState } from "react";
import * as React from "react";
import type { Control, UseFormSetValue, UseFormWatch } from "react-hook-form";
import {
  Barcode,
  ChevronDown,
  Layers,
  Loader2,
  Package,
  Plus,
  Sparkles,
  Tag,
  UtensilsCrossed,
  Wrench,
  Zap,
  AlertTriangle,
} from "lucide-react";
import {
  TAXABILITY_TYPES,
  TAXABILITY_LABELS,
  EXCISE_TYPES,
  useGenerateInStoreBarcodeMutation,
} from "@/services/item.service";
import { useGetCurrentCompanyQuery } from "@/services/company.service";
import { useGetActiveCategoriesQuery } from "@/services/category.service";
import { useGetActiveUnitsQuery, type Unit } from "@/services/unit.service";
import {
  useGetActiveBrandsQuery,
  useCreateBrandMutation,
} from "@/services/brand.service";
import { useSelectedCompany } from "@/config/company-context";

import {
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/components/ui/form";
import { Input } from "@/components/ui/input";
import { Checkbox } from "@/components/ui/checkbox";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import { type ItemFormValues } from "@/components/items/item-form";
import { RecipeBuilderSection, type RecipeIngredientRow } from "@/components/items/recipe-builder-section";

const NO_CATEGORY = "__none__";
const NO_BRAND = "__none__";

interface UomSelectFieldProps {
  control: Control<ItemFormValues>;
  units: Unit[];
  disabled: boolean;
}

function UomSelectField({ control, units, disabled }: UomSelectFieldProps) {
  const [searchQuery, setSearchQuery] = useState("");
  const filteredUnits = units.filter(
    (unit) =>
      unit.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
      unit.code.toLowerCase().includes(searchQuery.toLowerCase())
  );

  return (
    <FormField
      control={control}
      name="uomId"
      render={({ field }) => (
        <FormItem>
          <FormLabel className="text-xs font-medium">
            Unit of Measure (UOM) <span className="text-destructive">*</span>
          </FormLabel>
          <Select
            value={field.value ?? ""}
            onValueChange={field.onChange}
            disabled={disabled}
          >
            <FormControl>
              <SelectTrigger className="h-9 text-xs">
                <SelectValue placeholder="Select Unit (Pcs, Plate, Kg, Strip, Box…)" />
              </SelectTrigger>
            </FormControl>
            <SelectContent className="max-h-56">
              <div className="p-2 border-b border-border">
                <Input
                  type="search"
                  placeholder="Search units..."
                  className="h-8 text-xs"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  onKeyDown={(e) => e.stopPropagation()}
                />
              </div>
              {filteredUnits.map((unit) => (
                <SelectItem key={unit.id} value={String(unit.id)}>
                  {unit.name} ({unit.code})
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          <FormMessage />
        </FormItem>
      )}
    />
  );
}

interface ItemFormFieldsProps {
  control: Control<ItemFormValues>;
  watch: UseFormWatch<ItemFormValues>;
  setValue?: UseFormSetValue<ItemFormValues>;
  disabled: boolean;
  isEdit?: boolean;
}

export function ItemFormFields({
  control,
  watch,
  setValue,
  disabled,
  isEdit = false,
}: ItemFormFieldsProps) {
  const { data: categories = [] } = useGetActiveCategoriesQuery();
  const { data: brands = [], isLoading: isLoadingBrands } = useGetActiveBrandsQuery();
  const [createBrand, { isLoading: isCreatingBrand }] = useCreateBrandMutation();
  const { data: units = [] } = useGetActiveUnitsQuery();
  const [generateBarcode, { isLoading: isGeneratingBarcode }] = useGenerateInStoreBarcodeMutation();
  const { data: currentCompany } = useGetCurrentCompanyQuery();
  const selectedCompany = useSelectedCompany();
  const businessType = selectedCompany?.businessType?.toUpperCase();
  const exciseEnabled = Boolean(currentCompany?.exciseEnabled);

  // Simple collapsible for advanced / extra options
  const [showMore, setShowMore] = useState(isEdit);
  const [isAddBrandOpen, setIsAddBrandOpen] = useState(false);
  const [newBrandName, setNewBrandName] = useState("");
  const [newBrandCode, setNewBrandCode] = useState("");

  const currentType = watch("itemType") ?? "GOODS";
  const initialType = React.useMemo(() => watch("itemType") ?? "GOODS", [watch]);
  const initialTracked = React.useMemo(() => watch("isInventoryTracked") ?? false, [watch]);
  const initialManufactured = React.useMemo(() => watch("isManufactured") ?? false, [watch]);

  const _taxabilityType = watch("taxabilityType");
  const currentExciseType = watch("exciseType") ?? "NONE";
  const showExciseInTaxSection = exciseEnabled || currentExciseType !== "NONE";
  const isInventoryTracked = watch("isInventoryTracked");
  const isBatchTracked = watch("isBatchTracked");
  const isSerialTracked = watch("isSerialTracked");
  const isSellable = watch("isSellable");
  const _isPurchasable = watch("isPurchasable");
  const sellingPrice = watch("sellingPrice");
  const yieldQty = watch("yieldQty");
  const yieldUomId = watch("yieldUomId");

  // Recipe ingredient rows from form state (for FINISHED_GOODS)
  const recipeRowsStr = watch("recipeRows") ?? "";
  const recipeRows: RecipeIngredientRow[] = React.useMemo(() => {
    try {
      return recipeRowsStr ? JSON.parse(recipeRowsStr) : [];
    } catch {
      return [];
    }
  }, [recipeRowsStr]);

  const setRecipeRows = (rows: RecipeIngredientRow[]) => {
    if (setValue) {
      setValue("recipeRows", JSON.stringify(rows), { shouldValidate: false });
    }
  };

  // Show "Raw Material" / "Kitchen Dish" options if company is hospitality, sweets, or manufacturing
  const showRawMaterialOption =
    businessType === "RESTAURANT" ||
    businessType === "CAFE" ||
    businessType === "HOTEL" ||
    businessType === "SWEETS_RETAIL" ||
    businessType === "MANUFACTURING";

  // Simple item type selection handler
  const handleSelectType = (type: "GOODS" | "SERVICE" | "RAW_MATERIAL" | "FINISHED_GOODS") => {
    if (!setValue || disabled) return;

    if (type === "SERVICE") {
      setValue("itemType", "SERVICE");
      setValue("isPurchasable", true);
      setValue("isSellable", true);
      setValue("isInventoryTracked", false);
      setValue("isBatchTracked", false);
      setValue("isExpiryTracked", false);
      setValue("isSerialTracked", false);
      setValue("warrantyMonths", "0");
      setValue("isComponent", false);
      setValue("isManufactured", false);
    } else if (type === "RAW_MATERIAL") {
      setValue("itemType", "RAW_MATERIAL");
      setValue("isPurchasable", true);
      setValue("isSellable", false);
      setValue("isInventoryTracked", true);
      setValue("isComponent", true);
      setValue("isManufactured", false);
      setValue("isBatchTracked", false);
      setValue("isExpiryTracked", false);
      setValue("isSerialTracked", false);
      setValue("warrantyMonths", "0");
    } else if (type === "FINISHED_GOODS") {
      setValue("itemType", "FINISHED_GOODS");
      setValue("isPurchasable", false);
      setValue("isSellable", true);
      setValue("isInventoryTracked", false);
      setValue("isComponent", false);
      setValue("isManufactured", true);
      setValue("isBatchTracked", false);
      setValue("isExpiryTracked", false);
      setValue("isSerialTracked", false);
      setValue("warrantyMonths", "0");
    } else {
      // Standard Product (GOODS)
      setValue("itemType", "GOODS");
      setValue("isPurchasable", true);
      setValue("isSellable", true);
      setValue("isInventoryTracked", true);
      setValue("isComponent", false);
      setValue("isManufactured", showRawMaterialOption);
    }
  };

  const handleGenerateSku = () => {
    if (!setValue || disabled) return;
    const prefix =
      currentType === "SERVICE"
        ? "SRV"
        : currentType === "RAW_MATERIAL"
        ? "RAW"
        : "ITM";
    const randomSuffix = Math.floor(1000 + Math.random() * 9000);
    setValue("sku", `${prefix}-${randomSuffix}`);
  };

  const handleCreateBrandInline = async () => {
    if (!newBrandName.trim()) {
      toast.error("Brand name is required");
      return;
    }

    try {
      const created = await createBrand({
        name: newBrandName.trim(),
        code: newBrandCode.trim() || undefined,
      }).unwrap();

      toast.success(`Brand "${created.name}" created!`);
      if (setValue) {
        setValue("brandId", String(created.id));
      }
      setNewBrandName("");
      setNewBrandCode("");
      setIsAddBrandOpen(false);
    } catch (err) {
      toast.error("Failed to create brand", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <div className="space-y-4">
      {/* ---------------- 1. Simple Item Type Selection ---------------- */}
      <div className="space-y-1.5">
        <label className="text-xs font-semibold text-muted-foreground uppercase tracking-wide">
          What are you adding? (सामानको प्रकार)
        </label>
        <div className={`grid grid-cols-2 gap-2 ${showRawMaterialOption ? "sm:grid-cols-4" : "sm:grid-cols-3"}`}>
          {/* Option 1: Product / Good */}
          <button
            type="button"
            disabled={disabled}
            onClick={() => handleSelectType("GOODS")}
            className={`flex items-center gap-2 p-2.5 rounded-lg border text-left transition-all ${
              currentType === "GOODS"
                ? "border-primary bg-primary/10 text-primary font-medium ring-1 ring-primary shadow-xs"
                : "border-border/80 hover:bg-muted/50 text-foreground"
            }`}
          >
            <Package className="size-4 shrink-0 text-primary" />
            <div className="min-w-0">
              <span className="text-xs font-semibold block leading-tight">Product (सामान)</span>
              <span className="text-[10px] text-muted-foreground block truncate">Purchased & sold merchandise</span>
            </div>
          </button>

          {/* Option 2: Kitchen / Prepared Dish (Shown for Hospitality / Sweets / Manufacturing) */}
          {showRawMaterialOption && (
            <button
              type="button"
              disabled={disabled}
              onClick={() => handleSelectType("FINISHED_GOODS")}
              className={`flex items-center gap-2 p-2.5 rounded-lg border text-left transition-all ${
                currentType === "FINISHED_GOODS"
                  ? "border-primary bg-primary/10 text-primary font-medium ring-1 ring-primary shadow-xs"
                  : "border-border/80 hover:bg-muted/50 text-foreground"
              }`}
            >
              <UtensilsCrossed className="size-4 shrink-0 text-amber-600" />
              <div className="min-w-0">
                <span className="text-xs font-semibold block leading-tight">Kitchen / Dish (तयारी परिकार)</span>
                <span className="text-[10px] text-muted-foreground block truncate">Dishes, sweets, tea made in kitchen</span>
              </div>
            </button>
          )}

          {/* Option 3: Service */}
          <button
            type="button"
            disabled={disabled}
            onClick={() => handleSelectType("SERVICE")}
            className={`flex items-center gap-2 p-2.5 rounded-lg border text-left transition-all ${
              currentType === "SERVICE"
                ? "border-primary bg-primary/10 text-primary font-medium ring-1 ring-primary shadow-xs"
                : "border-border/80 hover:bg-muted/50 text-foreground"
            }`}
          >
            <Zap className="size-4 shrink-0 text-amber-500" />
            <div className="min-w-0">
              <span className="text-xs font-semibold block leading-tight">Service (सेवा)</span>
              <span className="text-[10px] text-muted-foreground block truncate">Labour, delivery, fee</span>
            </div>
          </button>

          {/* Option 4: Raw Material (Shown for Kitchen / Manufacturing) */}
          {showRawMaterialOption && (
            <button
              type="button"
              disabled={disabled}
              onClick={() => handleSelectType("RAW_MATERIAL")}
              className={`flex items-center gap-2 p-2.5 rounded-lg border text-left transition-all ${
                currentType === "RAW_MATERIAL"
                  ? "border-primary bg-primary/10 text-primary font-medium ring-1 ring-primary shadow-xs"
                  : "border-border/80 hover:bg-muted/50 text-foreground"
              }`}
            >
              <Wrench className="size-4 shrink-0 text-emerald-600" />
              <div className="min-w-0">
                <span className="text-xs font-semibold block leading-tight">Raw Material (कच्चा पदार्थ)</span>
                <span className="text-[10px] text-muted-foreground block truncate">Kitchen / recipe ingredient</span>
              </div>
            </button>
          )}
        </div>
      </div>

      {/* Type Transition Warning Notice */}
      {isEdit && currentType !== initialType && (
        <div className="mt-3 p-3 rounded-lg bg-amber-50 border border-amber-200">
          <div className="flex items-start gap-2">
            <AlertTriangle className="size-4 shrink-0 text-amber-600 mt-0.5" />
            <div className="text-xs text-amber-800">
              {(() => {
                const typeLabels: Record<string, string> = {
                  GOODS: "Product",
                  SERVICE: "Service",
                  RAW_MATERIAL: "Raw Material",
                  FINISHED_GOODS: "Kitchen / Dish",
                };
                return (
                  <>
                    <strong>{typeLabels[initialType] || initialType}</strong> to <strong>{typeLabels[currentType] || currentType}</strong>.
                  </>
                );
              })()}
              {currentType === "SERVICE" && (
                <>
                  <br />
                  <span className="font-medium">Warning:</span> Switching to Service will disable stock tracking. This is only allowed if the item has no stock movements, recipes, or stock on hand.
                </>
              )}
              {(currentType === "FINISHED_GOODS" && initialType !== "FINISHED_GOODS") && (
                <>
                  <br />
                  <span className="font-medium">Note:</span> This item will be marked as manufactured and require a recipe.
                </>
              )}
              {(initialType === "FINISHED_GOODS" && currentType !== "FINISHED_GOODS") && (
                <>
                  <br />
                  <span className="font-medium">Warning:</span> Switching away from Kitchen/Dish will remove its recipe and manufacturing flag. Active recipes will be deactivated.
                </>
              )}
              {Boolean(watch("isInventoryTracked")) === false && Boolean(initialTracked) === true && (
                <>
                  <br />
                  <span className="font-medium">Warning:</span> Disabling stock tracking is only allowed if the item has zero stock on hand across all warehouses.
                </>
              )}
              {Boolean(watch("isManufactured")) === false && Boolean(initialManufactured) === true && (
                <>
                  <br />
                  <span className="font-medium">Warning:</span> Disabling manufacturing is only allowed if there are no active recipes for this item.
                </>
              )}
            </div>
          </div>
        </div>
      )}

      {/* ---------------- 2. Basic Information ---------------- */}
      <div className="rounded-xl border border-border/80 bg-card p-4 space-y-3 shadow-xs">
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
          {/* Item Name */}
          <FormField
            control={control}
            name="nameEn"
            render={({ field }) => (
              <FormItem className="sm:col-span-2">
                <FormLabel className="text-xs font-medium">
                  Item Name <span className="text-destructive">*</span>
                </FormLabel>
                <FormControl>
                  <Input
                    placeholder="e.g. Paracetamol 500mg, Chicken Momo, Basmati Rice 25kg, Asian Paints 4L"
                    disabled={disabled}
                    className="h-9"
                    autoFocus={!isEdit}
                    {...field}
                  />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />

          {/* Item Code / SKU */}
          <FormField
            control={control}
            name="sku"
            render={({ field }) => (
              <FormItem>
                <div className="flex items-center justify-between">
                  <FormLabel className="text-xs font-medium">
                    Item Code / SKU <span className="text-destructive">*</span>
                  </FormLabel>
                  <button
                    type="button"
                    onClick={handleGenerateSku}
                    disabled={disabled}
                    className="flex items-center gap-1 text-[11px] text-primary hover:underline font-medium"
                  >
                    <Sparkles className="size-3" />
                    Auto-generate
                  </button>
                </div>
                <FormControl>
                  <Input
                    placeholder="e.g. ITM-1001"
                    disabled={disabled}
                    className="h-9 font-mono text-xs uppercase"
                    {...field}
                  />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />

          {/* Primary Unit (UOM) */}
          <UomSelectField control={control} units={units} disabled={disabled} />

          {/* Category */}
          <FormField
            control={control}
            name="categoryId"
            render={({ field }) => (
              <FormItem>
                <FormLabel className="text-xs font-medium text-muted-foreground">
                  Category (Optional)
                </FormLabel>
                <Select
                  value={field.value ?? NO_CATEGORY}
                  onValueChange={(val) =>
                    field.onChange(val === NO_CATEGORY ? "" : val)
                  }
                  disabled={disabled}
                >
                  <FormControl>
                    <SelectTrigger className="h-9 text-xs">
                      <SelectValue placeholder="Select Category (Beverages, Food, Medicine…)" />
                    </SelectTrigger>
                  </FormControl>
                  <SelectContent className="max-h-56">
                    <SelectItem value={NO_CATEGORY}>
                      <span className="text-muted-foreground">None (No Category)</span>
                    </SelectItem>
                    {categories.map((cat) => (
                      <SelectItem key={cat.id} value={String(cat.id)}>
                        {cat.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                <FormMessage />
              </FormItem>
            )}
          />

          {/* Barcode (Optional) */}
          <FormField
            control={control}
            name="barcode"
            render={({ field }) => (
              <FormItem>
                <FormLabel className="text-xs font-medium text-muted-foreground flex items-center gap-1">
                  <Barcode className="size-3 text-primary" />
                  Barcode / EAN (Optional)
                </FormLabel>
                <div className="flex items-center gap-1.5">
                  <FormControl>
                    <Input
                      placeholder="Scan or generate 20... EAN-13"
                      disabled={disabled}
                      className="h-9 font-mono text-xs flex-1"
                      {...field}
                    />
                  </FormControl>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={disabled || isGeneratingBarcode}
                    onClick={async () => {
                      try {
                        const res = await generateBarcode().unwrap();
                        field.onChange(res.barcode);
                        setValue?.("barcode", res.barcode, { shouldDirty: true, shouldValidate: true });
                        toast.success(`Generated EAN-13 barcode: ${res.barcode}`);
                      } catch (err) {
                        toast.error("Failed to generate barcode", {
                          description: getApiErrorMessage(err),
                        });
                      }
                    }}
                    className="h-9 px-2.5 text-xs shrink-0"
                    title="Generate unique non-reusable 20... EAN-13 in-store barcode"
                  >
                    {isGeneratingBarcode ? (
                      <Loader2 className="size-3.5 animate-spin" />
                    ) : (
                      <>
                        <Sparkles className="size-3.5 mr-1 text-primary" />
                        Generate
                      </>
                    )}
                  </Button>
                </div>
                <FormMessage />
              </FormItem>
            )}
          />
        </div>
      </div>

      {/* ---------------- 3. Pricing & Taxes ---------------- */}
      <div className="rounded-xl border border-border/80 bg-card p-4 space-y-3 shadow-xs">
        <label className="text-xs font-semibold text-muted-foreground uppercase tracking-wide block">
          Pricing & Tax (मूल्य तथा कर)
        </label>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5">
          {/* Selling Price (Only if sellable) */}
          {isSellable && (
            <FormField
              control={control}
              name="sellingPrice"
              render={({ field }) => (
                <FormItem>
                  <div className="flex items-center justify-between">
                    <FormLabel className="text-xs font-medium">
                      Selling Price (NPR) <span className="text-destructive">*</span>
                    </FormLabel>
                    <FormField
                      control={control}
                      name="isVatInclusive"
                      render={({ field: vatField }) => (
                        <div className="flex items-center gap-1">
                          <Checkbox
                            id="vat-inc-simple"
                            checked={vatField.value}
                            onCheckedChange={vatField.onChange}
                            disabled={disabled}
                            className="size-3.5"
                          />
                          <label
                            htmlFor="vat-inc-simple"
                            className="text-[11px] text-muted-foreground cursor-pointer"
                          >
                            VAT Inc.
                          </label>
                        </div>
                      )}
                    />
                  </div>
                  <FormControl>
                    <Input
                      type="number"
                      min={0}
                      step="0.01"
                      placeholder="0.00"
                      disabled={disabled}
                      className="h-9"
                      {...field}
                    />
                  </FormControl>
                  <FormMessage />
                </FormItem>
              )}
            />
          )}

          {/* Cost / Purchase Price */}
          <FormField
            control={control}
            name="purchasePrice"
            render={({ field }) => (
              <FormItem>
                <FormLabel className="text-xs font-medium text-muted-foreground">
                  Purchase Cost (NPR - Optional)
                </FormLabel>
                <FormControl>
                  <Input
                    type="number"
                    min={0}
                    step="0.01"
                    placeholder="0.00"
                    disabled={disabled}
                    className="h-9"
                    {...field}
                  />
                </FormControl>
                <FormMessage />
              </FormItem>
            )}
          />

          {/* VAT Treatment */}
          <FormField
            control={control}
            name="taxabilityType"
            render={({ field }) => (
              <FormItem>
                <FormLabel className="text-xs font-medium">
                  VAT Treatment <span className="text-destructive">*</span>
                </FormLabel>
                <Select
                  value={field.value ?? "TAXABLE"}
                  onValueChange={(val) => {
                    field.onChange(val);
                    if (val === "EXEMPT" || val === "ZERO_RATED") {
                      setValue?.("vatRate", "0");
                    } else if (val === "TAXABLE") {
                      setValue?.("vatRate", "13");
                    }
                  }}
                  disabled={disabled}
                >
                  <FormControl>
                    <SelectTrigger className="h-9 text-xs">
                      <SelectValue placeholder="Select VAT treatment" />
                    </SelectTrigger>
                  </FormControl>
                  <SelectContent>
                    {TAXABILITY_TYPES.map((type) => (
                      <SelectItem key={type} value={type}>
                        {TAXABILITY_LABELS[type]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                <FormMessage />
              </FormItem>
            )}
          />
        </div>

        {/* Excise Duty (अन्तःशुल्क) */}
        {showExciseInTaxSection && (
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5 pt-3 border-t border-border/60">
            <FormField
              control={control}
              name="exciseType"
              render={({ field }) => (
                <FormItem>
                  <FormLabel className="text-xs font-medium">
                    Excise Duty Type (अन्तःशुल्क)
                  </FormLabel>
                  <Select
                    value={field.value ?? "NONE"}
                    onValueChange={(val) => {
                      field.onChange(val);
                      if (val === "NONE") {
                        setValue?.("exciseRate", "");
                        setValue?.("exciseAmount", "");
                      } else if (val === "PERCENTAGE") {
                        setValue?.("exciseAmount", "");
                      } else if (val === "SPECIFIC_AMOUNT") {
                        setValue?.("exciseRate", "");
                      }
                    }}
                    disabled={disabled}
                  >
                    <FormControl>
                      <SelectTrigger className="h-9 text-xs">
                        <SelectValue placeholder="Select excise type" />
                      </SelectTrigger>
                    </FormControl>
                    <SelectContent>
                      {EXCISE_TYPES.map((type) => (
                        <SelectItem key={type} value={type}>
                          {type === "NONE"
                            ? "None (NONE)"
                            : type === "PERCENTAGE"
                              ? "Percentage % (PERCENT)"
                              : "Fixed Rs/Unit (PER_UNIT)"}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <FormMessage />
                </FormItem>
              )}
            />

            {currentExciseType === "PERCENTAGE" && (
              <FormField
                control={control}
                name="exciseRate"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel className="text-xs font-medium">
                      Excise Rate (%) <span className="text-destructive">*</span>
                    </FormLabel>
                    <FormControl>
                      <Input
                        type="number"
                        min={0}
                        max={100}
                        step="0.01"
                        placeholder="e.g. 10.00"
                        disabled={disabled}
                        className="h-9 font-mono"
                        {...field}
                      />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />
            )}

            {currentExciseType === "SPECIFIC_AMOUNT" && (
              <FormField
                control={control}
                name="exciseAmount"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel className="text-xs font-medium">
                      Excise Rs / Unit <span className="text-destructive">*</span>
                    </FormLabel>
                    <FormControl>
                      <Input
                        type="number"
                        min={0}
                        step="0.0001"
                        placeholder="e.g. 25.00"
                        disabled={disabled}
                        className="h-9 font-mono"
                        {...field}
                      />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />
            )}
          </div>
        )}
      </div>

      {/* ---------------- Recipe / BOM Builder (Auto-expanded for Kitchen/Dish) ---------------- */}
      {currentType === "FINISHED_GOODS" && (
        <RecipeBuilderSection
          rows={recipeRows}
          onChange={setRecipeRows}
          sellingPrice={Number(sellingPrice) || 0}
          yieldQty={Number(yieldQty) || 1}
          yieldUomId={yieldUomId ? Number(yieldUomId) : undefined}
          onYieldChange={(qty, uomId) => {
            if (setValue) {
              setValue("yieldQty", String(qty));
              setValue("yieldUomId", String(uomId));
            }
          }}
          disabled={disabled}
        />
      )}

      {/* ---------------- 4. More Options (Collapsible) ---------------- */}
      <div className="rounded-xl border border-border/80 bg-card overflow-hidden shadow-xs">
        <button
          type="button"
          onClick={() => setShowMore(!showMore)}
          className="flex w-full items-center justify-between p-3 text-left text-xs font-semibold text-foreground hover:bg-muted/40 transition-colors"
        >
          <div className="flex items-center gap-2">
            <Layers className="size-4 text-primary" />
            <span>Additional Details & Tracking (थप विवरण - ऐच्छिक)</span>
          </div>
          <ChevronDown
            className={`size-4 text-muted-foreground transition-transform duration-200 ${
              showMore ? "rotate-180" : ""
            }`}
          />
        </button>

        {showMore && (
          <div className="border-t border-border/60 p-4 space-y-4 bg-muted/10">
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5">
              {/* Brand with inline quick add */}
              <FormField
                control={control}
                name="brandId"
                render={({ field }) => (
                  <FormItem>
                    <div className="flex items-center justify-between">
                      <FormLabel className="text-xs font-medium text-muted-foreground flex items-center gap-1">
                        <Tag className="size-3 text-primary" />
                        Brand (ब्रान्ड)
                      </FormLabel>
                      <button
                        type="button"
                        onClick={() => setIsAddBrandOpen(true)}
                        disabled={disabled}
                        className="flex items-center gap-1 text-[11px] text-primary hover:underline font-medium"
                      >
                        <Plus className="size-3" />
                        New
                      </button>
                    </div>
                    <Select
                      value={field.value || NO_BRAND}
                      onValueChange={(val) => field.onChange(val === NO_BRAND ? "" : val)}
                      disabled={disabled || isLoadingBrands}
                    >
                      <FormControl>
                        <SelectTrigger className="h-9 text-xs">
                          <SelectValue placeholder="Select Brand" />
                        </SelectTrigger>
                      </FormControl>
                      <SelectContent className="max-h-56">
                        <SelectItem value={NO_BRAND}>
                          <span className="text-muted-foreground">None</span>
                        </SelectItem>
                        {brands.map((b) => (
                          <SelectItem key={b.id} value={String(b.id)}>
                            {b.name}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                    <FormMessage />
                  </FormItem>
                )}
              />

              {/* Maximum Retail Price (MRP) */}
              <FormField
                control={control}
                name="mrp"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel className="text-xs font-medium text-muted-foreground">
                      MRP (अधिकतम खुद्रा मूल्य)
                    </FormLabel>
                    <FormControl>
                      <Input
                        type="number"
                        min={0}
                        step="0.01"
                        placeholder="0.00"
                        disabled={disabled}
                        className="h-9"
                        {...field}
                      />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />

              {/* Nepali Name */}
              <FormField
                control={control}
                name="nameNp"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel className="text-xs font-medium text-muted-foreground">
                      Nepali Name (नेपाली नाम)
                    </FormLabel>
                    <FormControl>
                      <Input
                        placeholder="वैकल्पिक नेपाली नाम"
                        disabled={disabled}
                        className="h-9"
                        {...field}
                      />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />
            </div>

            {/* Usage & Tracking Checkboxes */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2 border-t border-border/60">
              <FormField
                control={control}
                name="isSellable"
                render={({ field }) => (
                  <FormItem className="flex items-start gap-2.5 space-y-0 rounded-lg border border-border/70 bg-card p-2.5">
                    <FormControl className="mt-0.5">
                      <Checkbox
                        checked={field.value}
                        onCheckedChange={field.onChange}
                        disabled={disabled}
                      />
                    </FormControl>
                    <div>
                      <FormLabel className="text-xs font-medium cursor-pointer block leading-tight">
                        Can be Sold / Available in POS (बिक्री तथा POS मा उपलब्ध)
                      </FormLabel>
                      <span className="text-[10px] text-muted-foreground block mt-0.5">
                        Item appears in billing, invoices & POS catalog
                      </span>
                    </div>
                  </FormItem>
                )}
              />

              <FormField
                control={control}
                name="isPurchasable"
                render={({ field }) => (
                  <FormItem className="flex items-start gap-2.5 space-y-0 rounded-lg border border-border/70 bg-card p-2.5">
                    <FormControl className="mt-0.5">
                      <Checkbox
                        checked={field.value}
                        onCheckedChange={(checked) => {
                          const val = Boolean(checked);
                          field.onChange(val);
                          if (!val && setValue) {
                            setValue("isInventoryTracked", false);
                          }
                        }}
                        disabled={disabled}
                      />
                    </FormControl>
                    <div>
                      <FormLabel className="text-xs font-medium cursor-pointer block leading-tight">
                        Purchasable from Suppliers (सप्लायरबाट खरिद गरिने)
                      </FormLabel>
                      <span className="text-[10px] text-muted-foreground block mt-0.5">
                        Uncheck for items prepared in-house (dishes, sweets)
                      </span>
                    </div>
                  </FormItem>
                )}
              />

              {currentType !== "SERVICE" && currentType !== "FINISHED_GOODS" && (
                <>
                  <FormField
                    control={control}
                    name="isInventoryTracked"
                    render={({ field }) => (
                      <FormItem className="flex items-start gap-2.5 space-y-0 rounded-lg border border-border/70 bg-card p-2.5">
                        <FormControl className="mt-0.5">
                          <Checkbox
                            checked={field.value}
                            onCheckedChange={field.onChange}
                            disabled={disabled}
                          />
                        </FormControl>
                        <div>
                          <FormLabel className="text-xs font-medium cursor-pointer block leading-tight">
                            Track Stock Balance (स्टक मौज्दात राख्ने)
                          </FormLabel>
                          <span className="text-[10px] text-muted-foreground block mt-0.5">
                            Deducts physical warehouse stock on sale
                          </span>
                        </div>
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={control}
                    name="isBatchTracked"
                    render={({ field }) => (
                      <FormItem className="flex items-start gap-2.5 space-y-0 rounded-lg border border-border/70 bg-card p-2.5">
                        <FormControl className="mt-0.5">
                          <Checkbox
                            checked={field.value}
                            onCheckedChange={(checked) => {
                              const val = Boolean(checked);
                              field.onChange(val);
                              if (val) {
                                setValue?.("isSerialTracked", false);
                                setValue?.("warrantyMonths", "0");
                              } else {
                                setValue?.("isExpiryTracked", false);
                              }
                            }}
                            disabled={disabled || !isInventoryTracked || Boolean(isSerialTracked)}
                          />
                        </FormControl>
                        <div className="space-y-1.5 flex-1">
                          <div>
                            <FormLabel className="text-xs font-medium cursor-pointer block leading-tight">
                              Track Batch &amp; Expiry — FEFO (ब्याच तथा म्याद)
                            </FormLabel>
                            <span className="text-[10px] text-muted-foreground block mt-0.5">
                              Picks earliest expiry first &amp; blocks expired stock
                            </span>
                          </div>
                          {Boolean(isBatchTracked) && (
                            <FormField
                              control={control}
                              name="isExpiryTracked"
                              render={({ field: expField }) => (
                                <FormItem className="flex items-center gap-2 space-y-0 pt-1 border-t border-border/50">
                                  <FormControl>
                                    <Checkbox
                                      checked={expField.value}
                                      onCheckedChange={expField.onChange}
                                      disabled={disabled || !isInventoryTracked}
                                    />
                                  </FormControl>
                                  <FormLabel className="text-[11px] font-normal cursor-pointer">
                                    Require expiry date on goods receipt
                                  </FormLabel>
                                </FormItem>
                              )}
                            />
                          )}
                        </div>
                      </FormItem>
                    )}
                  />

                  {currentType !== "RAW_MATERIAL" && (
                    <FormField
                      control={control}
                      name="isSerialTracked"
                      render={({ field }) => (
                        <FormItem className="flex items-start gap-2.5 space-y-0 rounded-lg border border-border/70 bg-card p-2.5 sm:col-span-2">
                          <FormControl className="mt-0.5">
                            <Checkbox
                              checked={field.value}
                              onCheckedChange={(checked) => {
                                const val = Boolean(checked);
                                field.onChange(val);
                                if (val) {
                                  setValue?.("isBatchTracked", false);
                                  setValue?.("isExpiryTracked", false);
                                } else {
                                  setValue?.("warrantyMonths", "0");
                                }
                              }}
                              disabled={disabled || !isInventoryTracked || Boolean(isBatchTracked)}
                            />
                          </FormControl>
                          <div className="flex-1 space-y-2">
                            <div>
                              <FormLabel className="text-xs font-medium cursor-pointer block leading-tight">
                                Track Serial Numbers &amp; Warranty (सिरियल नम्बर / IMEI)
                              </FormLabel>
                              <span className="text-[10px] text-muted-foreground block mt-0.5">
                                Mutually exclusive with Batch tracking — records unit S/N &amp; warranty on bills
                              </span>
                            </div>
                            {Boolean(isSerialTracked) && (
                              <FormField
                                control={control}
                                name="warrantyMonths"
                                render={({ field: warField }) => (
                                  <FormItem className="max-w-48">
                                    <FormLabel className="text-[11px] font-medium text-muted-foreground">
                                      Warranty (months)
                                    </FormLabel>
                                    <FormControl>
                                      <Input
                                        type="number"
                                        min={0}
                                        step={1}
                                        placeholder="12"
                                        disabled={disabled}
                                        className="h-8 text-xs"
                                        {...warField}
                                      />
                                    </FormControl>
                                    <FormMessage />
                                  </FormItem>
                                )}
                              />
                            )}
                          </div>
                        </FormItem>
                      )}
                    />
                  )}
                </>
              )}
            </div>

            {/* Excise Duty fallback when company does not have self-release enabled globally */}
            {!showExciseInTaxSection && (
              <div className="pt-2 border-t border-border/60">
                <FormField
                  control={control}
                  name="exciseType"
                  render={({ field }) => (
                    <FormItem className="max-w-xs">
                      <FormLabel className="text-xs font-medium text-muted-foreground">
                        Excise Duty (अन्तःशुल्क — Optional)
                      </FormLabel>
                      <Select
                        value={field.value ?? "NONE"}
                        onValueChange={(val) => {
                          field.onChange(val);
                          if (val === "NONE") {
                            setValue?.("exciseRate", "");
                            setValue?.("exciseAmount", "");
                          }
                        }}
                        disabled={disabled}
                      >
                        <FormControl>
                          <SelectTrigger className="h-9 text-xs">
                            <SelectValue placeholder="None" />
                          </SelectTrigger>
                        </FormControl>
                        <SelectContent>
                          {EXCISE_TYPES.map((type) => (
                            <SelectItem key={type} value={type}>
                              {type === "NONE"
                                ? "None (NONE)"
                                : type === "PERCENTAGE"
                                  ? "Percentage % (PERCENT)"
                                  : "Fixed Rs/Unit (PER_UNIT)"}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                      <FormMessage />
                    </FormItem>
                  )}
                />
              </div>
            )}

            {/* Description */}
            <FormField
              control={control}
              name="descriptionEn"
              render={({ field }) => (
                <FormItem>
                  <FormLabel className="text-xs font-medium text-muted-foreground">
                    Description / Notes
                  </FormLabel>
                  <FormControl>
                    <Input
                      placeholder="Optional remarks or specifications"
                      disabled={disabled}
                      className="h-9"
                      {...field}
                    />
                  </FormControl>
                  <FormMessage />
                </FormItem>
              )}
            />
          </div>
        )}
      </div>

      {/* ---------------- Inline Brand Creation Dialog ---------------- */}
      <Dialog open={isAddBrandOpen} onOpenChange={setIsAddBrandOpen}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <div className="flex items-center gap-2">
              <div className="flex size-8 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <Tag className="size-4" />
              </div>
              <div>
                <DialogTitle>Add New Brand</DialogTitle>
                <DialogDescription>
                  Create a brand name for your items.
                </DialogDescription>
              </div>
            </div>
          </DialogHeader>

          <div className="space-y-3 py-2">
            <div className="space-y-1.5">
              <label className="text-xs font-medium text-foreground">
                Brand Name <span className="text-destructive">*</span>
              </label>
              <Input
                placeholder="e.g. Dabur, Samsung, Curex, Wai Wai"
                value={newBrandName}
                onChange={(e) => setNewBrandName(e.target.value)}
                disabled={isCreatingBrand}
                autoFocus
              />
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-medium text-muted-foreground">
                Brand Code (Optional)
              </label>
              <Input
                placeholder="e.g. DBR, SMSG"
                value={newBrandCode}
                onChange={(e) => setNewBrandCode(e.target.value)}
                disabled={isCreatingBrand}
                className="font-mono text-xs uppercase"
              />
            </div>
          </div>

          <DialogFooter className="gap-2 sm:gap-0">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => setIsAddBrandOpen(false)}
              disabled={isCreatingBrand}
            >
              Cancel
            </Button>
            <Button
              type="button"
              size="sm"
              onClick={handleCreateBrandInline}
              disabled={isCreatingBrand || !newBrandName.trim()}
            >
              {isCreatingBrand && <Loader2 className="mr-1.5 size-3.5 animate-spin" />}
              Create Brand
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
