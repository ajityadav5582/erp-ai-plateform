"use client";

import { useEffect, useId } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2, Package, X, Check, ChevronLeft, ChevronRight } from "lucide-react";
import { toast } from "sonner";
import { useCreateItemMutation } from "@/services/item.service";
import { useSaveRecipeMutation } from "@/services/recipe.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useSelectedCompany } from "@/config/company-context";
import {
  getDefaultItemFormValues,
  itemFormDefaults,
  itemFormSchema,
  toCreateItemRequest,
  type ItemFormValues,
} from "@/components/items/item-form";
import { ItemFormFields } from "@/components/items/item-form-fields";
import { type RecipeIngredientRow } from "@/components/items/recipe-builder-section";

import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Form } from "@/components/ui/form";
import { Button } from "@/components/ui/button";
import { Separator } from "@/components/ui/separator";

interface CreateItemDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function CreateItemDialog({ open, onOpenChange }: CreateItemDialogProps) {
  const [createItem, { isLoading: isCreatingItem }] = useCreateItemMutation();
  const [saveRecipe, { isLoading: isSavingRecipe }] = useSaveRecipeMutation();
  const selectedCompany = useSelectedCompany();

  const form = useForm<ItemFormValues>({
    resolver: zodResolver(itemFormSchema),
    defaultValues: getDefaultItemFormValues(selectedCompany?.businessType),
  });

  // Re-seed with company-adapted defaults when opened; reset when closed.
  useEffect(() => {
    if (open) {
      form.reset(getDefaultItemFormValues(selectedCompany?.businessType));
    } else {
      form.reset(itemFormDefaults);
    }
  }, [open, selectedCompany?.businessType, form]);

  const onInvalid = (errors: Record<string, unknown>) => {
    const errorCount = Object.keys(errors).length;
    if (errorCount > 0) {
      toast.error("Please fill in all required fields marked with * before submitting.", {
        description: `Please verify: ${Object.keys(errors).join(", ")}`,
      });
    }
  };

  const formId = useId();

  const isLoading = isCreatingItem || isSavingRecipe;

  const onSubmit = async (values: ItemFormValues) => {
    if (!selectedCompany) {
      toast.error("No company selected", {
        description: "Select a company from the header before creating an item.",
      });
      return;
    }

    try {
      const result = await createItem(toCreateItemRequest(values)).unwrap();

      if (values.itemType === "FINISHED_GOODS" && values.recipeRows) {
        try {
          const recipeRows: RecipeIngredientRow[] = JSON.parse(values.recipeRows);
          const validRows = recipeRows.filter((r) => r.ingredientItemId > 0 && r.netQty > 0);
          if (validRows.length > 0) {
            await saveRecipe({
              finishedItemId: result.id,
              code: `RCP-${result.sku}`,
              name: `${result.nameEn} Recipe`,
              yieldQty: Number(values.yieldQty) || 1,
              yieldUomId: Number(values.yieldUomId) || Number(values.uomId),
              lines: validRows.map((row, idx) => ({
                ingredientItemId: row.ingredientItemId,
                netQty: row.netQty,
                uomId: row.uomId,
                wastagePct: row.wastagePct,
                sortOrder: idx + 1,
                notes: undefined,
              })),
            }).unwrap();
            toast.success("Recipe saved successfully!");
          }
        } catch (recipeErr) {
          toast.error("Item created but failed to save recipe", {
            description: getApiErrorMessage(recipeErr),
          });
        }
      } else {
        toast.success(`Item "${result.nameEn}" created successfully!`, {
          description: `SKU: ${result.sku}`,
        });
      }

      form.reset(getDefaultItemFormValues(selectedCompany?.businessType));
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to create item", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="w-full max-w-[96vw] sm:max-w-[520px] md:max-w-[720px] lg:max-w-[900px] xl:max-w-[1000px] max-h-[95vh] overflow-hidden">
        <DialogHeader className="flex-shrink-0 px-4 py-3 sm:px-6 sm:py-4 border-b border-border/60">
          <div className="flex items-center gap-3">
            <div className="flex size-10 items-center justify-center rounded-xl bg-primary/10 text-primary shrink-0">
              <Package className="size-5" />
            </div>
            <div className="min-w-0">
              <DialogTitle className="text-lg sm:text-xl font-bold truncate">Add New Item</DialogTitle>
              <DialogDescription className="text-xs text-muted-foreground">
                Create a goods or service item tailored for your business. Scoped to the selected company.
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        <div className="flex-1 overflow-y-auto p-4 sm:p-6" style={{ maxHeight: 'calc(95vh - 180px)' }}>
          <Form {...form}>
            <form id={formId} onSubmit={form.handleSubmit(onSubmit, onInvalid)} className="space-y-4">
              <ItemFormFields
                control={form.control}
                watch={form.watch}
                setValue={form.setValue}
                disabled={isLoading}
              />
            </form>
          </Form>
        </div>

        <DialogFooter className="flex-shrink-0 sticky bottom-0 z-10 -mx-4 -mb-4 sm:-mx-6 sm:-mb-6 bg-background/95 backdrop-blur-sm border-t border-border/80 px-4 py-3 sm:px-6 sm:py-4 gap-2 sm:gap-3 flex-col sm:flex-row justify-end gap-3">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => onOpenChange(false)}
            disabled={isLoading}
            className="w-full sm:w-auto"
          >
            <X className="mr-2 size-4" />
            Cancel
          </Button>
          <Button type="submit" form={formId} size="sm" disabled={isLoading || !selectedCompany} className="shadow-xs w-full sm:w-auto">
            {isLoading && <Loader2 className="mr-2 size-4 animate-spin" />}
            {isLoading ? "Creating..." : "Create Item"}
            <Check className="ml-2 size-4" />
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}