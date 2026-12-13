"use client";

import type { ReactNode } from "react";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import { ItemStatusBadge } from "@/components/items/item-status-badge";
import { Button } from "@/components/ui/button";
import { Separator } from "@/components/ui/separator";
import {
  Package,
  CheckCircle2,
  PauseCircle,
  Pencil,
  Trash2,
  Loader2,
  Barcode,
  Hash,
  Tags,
  Boxes,
  Percent,
  Banknote,
  Tag,
  Pill,
  MapPin,
  ShieldCheck,
} from "lucide-react";
import { toast } from "sonner";
import {
  useGetItemQuery,
  useActivateItemMutation,
  useDeactivateItemMutation,
  formatExciseType,
  formatItemType,
  formatTaxabilityType,
} from "@/services/item.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { RecipeFoodCostCard } from "@/components/items/recipe-food-cost-card";

interface ItemDetailsSheetProps {
  itemId: string | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onEdit: () => void;
  onDelete: () => void;
}

/** Renders a label/value row, or nothing when the value is absent. */
function DetailRow({
  icon,
  label,
  value,
}: {
  icon: ReactNode;
  label: string;
  value: ReactNode;
}) {
  if (value === null || value === undefined || value === "" || value === "—") {
    return null;
  }
  return (
    <div className="flex items-start gap-3">
      <span className="mt-0.5 shrink-0 text-muted-foreground">{icon}</span>
      <span className="text-foreground">
        <span className="text-muted-foreground">{label}: </span>
        {value}
      </span>
    </div>
  );
}

export function ItemDetailsSheet({
  itemId,
  open,
  onOpenChange,
  onEdit,
  onDelete,
}: ItemDetailsSheetProps) {
  const { data: item, isLoading, isError } = useGetItemQuery(itemId ?? "", {
    skip: !itemId || !open,
  });

  const [activateItem, { isLoading: isActivating }] = useActivateItemMutation();
  const [deactivateItem, { isLoading: isDeactivating }] = useDeactivateItemMutation();

  const handleActivate = async () => {
    if (!item) return;
    try {
      await activateItem(item.id).unwrap();
      toast.success(`Item "${item.nameEn}" activated successfully!`);
    } catch (err) {
      toast.error("Failed to activate item", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleDeactivate = async () => {
    if (!item) return;
    try {
      await deactivateItem(item.id).unwrap();
      toast.success(`Item "${item.nameEn}" deactivated.`);
    } catch (err) {
      toast.error("Failed to deactivate item", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const trackingFlags = item
    ? [
        item.isInventoryTracked ? "Inventory tracked" : "Non-inventory",
        item.isBatchTracked ? "Batch tracked" : null,
        item.isExpiryTracked ? "Expiry tracked" : null,
        item.isPrescriptionRequired ? "Rx Prescription Required" : null,
        item.isSerialTracked ? "Serial / IMEI Tracked" : null,
        item.isVatInclusive ? "VAT inclusive" : null,
      ].filter(Boolean)
    : [];

  const operationalRoles = item
    ? [
        item.isPurchasable ? "Purchasable" : null,
        item.isSellable ? "Sellable" : null,
        item.isComponent ? "Recipe / BOM Component" : null,
        item.isManufactured ? "Manufactured Output" : null,
      ].filter(Boolean)
    : [];

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent className="overflow-y-auto sm:max-w-lg md:max-w-xl">
        <SheetHeader className="sticky top-0 z-10 border-b border-border bg-background">
          <SheetTitle>Item Details</SheetTitle>
          <SheetDescription>
            Comprehensive item information and metadata
          </SheetDescription>
        </SheetHeader>

        {isLoading && (
          <div className="flex h-64 items-center justify-center">
            <Loader2 className="size-8 animate-spin text-muted-foreground" />
          </div>
        )}

        {isError && (
          <div className="rounded-md bg-destructive/10 p-4 text-center text-sm text-destructive">
            Failed to load item details.
          </div>
        )}

        {item && (
          <div className="space-y-6">
            {/* Header profile card */}
            <div className="flex items-center gap-4 rounded-xl border border-border bg-card p-4 shadow-sm">
              <div className="flex size-14 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <Package className="size-7" />
              </div>
              <div className="min-w-0 flex-1">
                <h3 className="truncate text-lg font-semibold text-foreground">
                  {item.nameEn}
                </h3>
                <p className="truncate font-mono text-sm text-muted-foreground">
                  {item.sku}
                </p>
                <div className="mt-2 flex flex-wrap items-center gap-1.5">
                  <ItemStatusBadge isActive={item.isActive} />
                  <span className="inline-flex items-center rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-medium text-primary">
                    {formatItemType(item.itemType)}
                  </span>
                  {item.brandName && (
                    <span className="inline-flex items-center rounded-full bg-violet-500/10 px-2.5 py-0.5 text-xs font-medium text-violet-700 dark:text-violet-400">
                      Brand: {item.brandName}
                    </span>
                  )}
                  {item.isPurchasable && (
                    <span className="inline-flex items-center rounded-full bg-blue-500/10 px-2 py-0.5 text-[11px] font-medium text-blue-700 dark:text-blue-400">
                      Purchasable
                    </span>
                  )}
                  {item.isSellable && (
                    <span className="inline-flex items-center rounded-full bg-emerald-500/10 px-2 py-0.5 text-[11px] font-medium text-emerald-700 dark:text-emerald-400">
                      Sellable
                    </span>
                  )}
                  {item.isComponent && (
                    <span className="inline-flex items-center rounded-full bg-amber-500/10 px-2 py-0.5 text-[11px] font-medium text-amber-700 dark:text-amber-400">
                      Ingredient
                    </span>
                  )}
                  {item.isManufactured && (
                    <span className="inline-flex items-center rounded-full bg-purple-500/10 px-2 py-0.5 text-[11px] font-medium text-purple-700 dark:text-purple-400">
                      Manufactured
                    </span>
                  )}
                  {item.isPrescriptionRequired && (
                    <span className="inline-flex items-center rounded-full bg-rose-500/10 px-2 py-0.5 text-[11px] font-semibold text-rose-700 dark:text-rose-400">
                      Rx Required
                    </span>
                  )}
                  {item.isSerialTracked && (
                    <span className="inline-flex items-center rounded-full bg-indigo-500/10 px-2 py-0.5 text-[11px] font-medium text-indigo-700 dark:text-indigo-400">
                      Serial Tracked
                    </span>
                  )}
                </div>
              </div>
            </div>

            {/* Actions Toolbar */}
            <div className="flex items-center gap-2">
              {!item.isActive ? (
                <Button
                  size="sm"
                  variant="outline"
                  className="flex-1 border-emerald-500/30 text-emerald-600 hover:bg-emerald-50 hover:text-emerald-700 dark:hover:bg-emerald-950/30"
                  onClick={handleActivate}
                  disabled={isActivating}
                >
                  {isActivating ? (
                    <Loader2 className="mr-1.5 size-4 animate-spin" />
                  ) : (
                    <CheckCircle2 className="mr-1.5 size-4" />
                  )}
                  Activate
                </Button>
              ) : (
                <Button
                  size="sm"
                  variant="outline"
                  className="flex-1 border-amber-500/30 text-amber-600 hover:bg-amber-50 hover:text-amber-700 dark:hover:bg-amber-950/30"
                  onClick={handleDeactivate}
                  disabled={isDeactivating}
                >
                  {isDeactivating ? (
                    <Loader2 className="mr-1.5 size-4 animate-spin" />
                  ) : (
                    <PauseCircle className="mr-1.5 size-4" />
                  )}
                  Deactivate
                </Button>
              )}

              <Button size="sm" variant="outline" onClick={onEdit}>
                <Pencil className="mr-1.5 size-4" />
                Edit
              </Button>

              <Button size="sm" variant="destructive" onClick={onDelete}>
                <Trash2 className="size-4" />
              </Button>
            </div>

            <Separator />

            {/* Identification */}
            <div className="space-y-3 text-sm">
              <DetailRow
                icon={<Barcode className="size-4" />}
                label="Primary Barcode"
                value={item.barcode}
              />
              {item.additionalBarcodes && item.additionalBarcodes.length > 0 && (
                <div className="flex items-start gap-3">
                  <span className="mt-0.5 shrink-0 text-muted-foreground">
                    <Barcode className="size-4" />
                  </span>
                  <div className="flex-1 min-w-0">
                    <span className="text-muted-foreground">Secondary Barcodes: </span>
                    <div className="mt-1 flex flex-wrap gap-1.5">
                      {item.additionalBarcodes.map((bc) => (
                        <span
                          key={bc}
                          className="font-mono text-xs rounded-md bg-muted px-2 py-0.5 border border-border/80"
                        >
                          {bc}
                        </span>
                      ))}
                    </div>
                  </div>
                </div>
              )}
              <DetailRow icon={<Tag className="size-4" />} label="Brand" value={item.brandName} />
              <DetailRow
                icon={<Pill className="size-4" />}
                label="Generic Formulation (DDA)"
                value={item.genericName}
              />
              <DetailRow
                icon={<MapPin className="size-4" />}
                label="Rack / Shelf Location"
                value={item.rackLocation}
              />
              <DetailRow icon={<Hash className="size-4" />} label="HS Code" value={item.hsCode} />
              <DetailRow
                icon={<Package className="size-4" />}
                label="Nepali name"
                value={item.nameNp}
              />
              <DetailRow
                icon={<Tags className="size-4" />}
                label="Category"
                value={item.categoryName}
              />
              <DetailRow
                icon={<Boxes className="size-4" />}
                label="Primary Unit"
                value={
                  item.uomName
                    ? `${item.uomName}${item.uomCode ? ` (${item.uomCode})` : ""}`
                    : item.uomCode
                }
              />
              {item.secondaryUomCode && (
                <DetailRow
                  icon={<Boxes className="size-4" />}
                  label="Packaging Unit"
                  value={
                    item.secondaryUomName
                      ? `${item.secondaryUomName} (${item.secondaryUomCode})${
                          item.conversionFactor ? ` [1 ${item.secondaryUomCode} = ${item.conversionFactor} ${item.uomCode ?? "units"}]` : ""
                        }`
                      : `${item.secondaryUomCode}${
                          item.conversionFactor ? ` [1 ${item.secondaryUomCode} = ${item.conversionFactor} ${item.uomCode ?? "units"}]` : ""
                        }`
                  }
                />
              )}
              {item.warrantyMonths && item.warrantyMonths > 0 ? (
                <DetailRow
                  icon={<ShieldCheck className="size-4" />}
                  label="Warranty Period"
                  value={`${item.warrantyMonths} Months`}
                />
              ) : null}
              <DetailRow
                icon={<Package className="size-4" />}
                label="Description"
                value={item.descriptionEn}
              />
            </div>

            <Separator />

            {/* Pricing */}
            <div className="space-y-3 text-sm">
              <DetailRow
                icon={<Banknote className="size-4" />}
                label="Retail selling price"
                value={item.sellingPrice}
              />
              <DetailRow
                icon={<Banknote className="size-4" />}
                label="Wholesale price"
                value={item.wholesalePrice}
              />
              <DetailRow
                icon={<Banknote className="size-4" />}
                label="Min price floor"
                value={item.minSellingPrice}
              />
              <DetailRow
                icon={<Banknote className="size-4" />}
                label="Purchase price"
                value={item.purchasePrice}
              />
              <DetailRow icon={<Banknote className="size-4" />} label="MRP" value={item.mrp} />
            </div>

            {/* Recipe Food Cost & Margin - only for manufactured items with recipes */}
            {(item.isManufactured || item.isComponent) && item.sellingPrice && item.sellingPrice > 0 && (
              <>
                <Separator />
                <RecipeFoodCostCard itemId={item.id} sellingPrice={item.sellingPrice} />
              </>
            )}

            <Separator />

            {/* Tax */}
            <div className="space-y-3 text-sm">
              <DetailRow
                icon={<Percent className="size-4" />}
                label="VAT treatment"
                value={formatTaxabilityType(item.taxabilityType)}
              />
              <DetailRow
                icon={<Percent className="size-4" />}
                label="VAT rate"
                value={item.vatRate === null ? null : `${item.vatRate}%`}
              />
              <DetailRow
                icon={<Percent className="size-4" />}
                label="Excise"
                value={
                  item.exciseType && item.exciseType !== "NONE"
                    ? item.exciseType === "PERCENTAGE"
                      ? `${formatExciseType(item.exciseType)} — ${item.exciseRate ?? 0}%`
                      : `${formatExciseType(item.exciseType)} — ${item.exciseAmount ?? 0}`
                    : null
                }
              />
            </div>

            <Separator />

            {/* Inventory */}
            <div className="space-y-3 text-sm">
              <DetailRow
                icon={<Boxes className="size-4" />}
                label="Minimum stock level"
                value={item.minStockLevel}
              />
              <DetailRow
                icon={<Boxes className="size-4" />}
                label="Reorder level"
                value={item.reorderLevel}
              />
              <DetailRow
                icon={<Boxes className="size-4" />}
                label="Reorder quantity"
                value={item.reorderQuantity}
              />
              {trackingFlags.length > 0 && (
                <div className="space-y-1 pt-1">
                  <span className="text-xs font-medium text-muted-foreground">Tracking & Compliance:</span>
                  <div className="flex flex-wrap gap-1.5">
                    {trackingFlags.map((flag) => (
                      <span
                        key={flag}
                        className="inline-flex items-center rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium text-muted-foreground"
                      >
                        {flag}
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {operationalRoles.length > 0 && (
                <div className="space-y-1 pt-1">
                  <span className="text-xs font-medium text-muted-foreground">Business Roles:</span>
                  <div className="flex flex-wrap gap-1.5">
                    {operationalRoles.map((role) => (
                      <span
                        key={role}
                        className="inline-flex items-center rounded-md bg-primary/10 px-2 py-0.5 text-xs font-medium text-primary"
                      >
                        {role}
                      </span>
                    ))}
                  </div>
                </div>
              )}
            </div>

            <Separator />

            {/* Metadata & Timestamps */}
            <div className="space-y-2 rounded-lg bg-muted/50 p-3 text-xs text-muted-foreground">
              <div className="flex justify-between">
                <span>Item ID:</span>
                <span className="font-mono">{item.id}</span>
              </div>
              <div className="flex justify-between">
                <span>Company ID:</span>
                <span>{item.companyId}</span>
              </div>
              <div className="flex justify-between">
                <span>Tenant ID:</span>
                <span>{item.tenantId}</span>
              </div>
              <div className="flex justify-between">
                <span>Version:</span>
                <span>{item.version}</span>
              </div>
              {item.createdAt && (
                <div className="flex justify-between">
                  <span>Created At:</span>
                  <span>{new Date(item.createdAt).toLocaleDateString()}</span>
                </div>
              )}
              {item.updatedAt && (
                <div className="flex justify-between">
                  <span>Updated At:</span>
                  <span>{new Date(item.updatedAt).toLocaleDateString()}</span>
                </div>
              )}
            </div>
          </div>
        )}
      </SheetContent>
    </Sheet>
  );
}
