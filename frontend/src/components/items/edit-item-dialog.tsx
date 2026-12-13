"use client";

import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2, Package } from "lucide-react";
import { toast } from "sonner";
import { useUpdateItemMutation, type Item } from "@/services/item.service";
import { useGetRecipeByItemQuery, useSaveRecipeMutation } from "@/services/recipe.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  itemFormSchema,
  itemToFormValues,
  toUpdateItemDiff,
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

interface EditItemDialogProps {
  item: Item | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function EditItemDialog({ item, open, onOpenChange }: EditItemDialogProps) {
  const [updateItem, { isLoading: isUpdatingItem }] = useUpdateItemMutation();
  const [saveRecipe, { isLoading: isSavingRecipe }] = useSaveRecipeMutation();
  const { data: existingRecipe, isLoading: isLoadingRecipe } = useGetRecipeByItemQuery(item?.id ?? 0, {
    skip: !item || item.itemType !== "FINISHED_GOODS",
  });

  const form = useForm<ItemFormValues>({
    resolver: zodResolver(itemFormSchema),
    defaultValues: item ? itemToFormValues(item) : undefined,
  });

  // Re-seed the form from the fetched item record each time it is opened.
  useEffect(() => {
    if (item) {
      form.reset(itemToFormValues(item));
    }
  }, [item, form]);

  // Load existing recipe into form state when recipe is loaded
  useEffect(() => {
    if (existingRecipe && existingRecipe.lines?.length > 0) {
      const recipeRows: RecipeIngredientRow[] = existingRecipe.lines.map((line) => ({
        id: crypto.randomUUID(),
        ingredientItemId: line.ingredientItemId,
        netQty: line.netQty,
        uomId: line.uomId,
        wastagePct: line.wastagePct,
      }));
      form.setValue("recipeRows", JSON.stringify(recipeRows), { shouldValidate: false });
      // Load yield fields from existing recipe
      form.setValue("yieldQty", String(existingRecipe.yieldQty ?? 1));
      form.setValue("yieldUomId", String(existingRecipe.yieldUomId ?? ""));
    }
  }, [existingRecipe, form]);

  // Re-seed the form from the fetched item record each time it is opened.
  useEffect(() => {
    if (item) {
      form.reset(itemToFormValues(item));
    }
  }, [item, form]);

  const onInvalid = (errors: Record<string, unknown>) => {
    const errorCount = Object.keys(errors).length;
    if (errorCount > 0) {
      toast.error("Please fill in all required fields marked with * before submitting.", {
        description: `Please verify: ${Object.keys(errors).join(", ")}`,
      });
    }
  };

  const onSubmit = async (values: ItemFormValues) => {
    if (!item) return;

    const { payload, unsavable } = toUpdateItemDiff(values, item);

    if (Object.keys(payload).length === 0) {
      toast.info("No changes to save.");
      onOpenChange(false);
      return;
    }

    try {
      await updateItem({ itemId: item.id, data: payload }).unwrap();
      toast.success(`Item "${values.nameEn}" updated successfully!`);
      // The API has no way to clear an optional number or the category, so a
      // cleared field keeps its previous value. Say so rather than let the
      // user assume the edit landed.
      if (unsavable.length > 0) {
        toast.warning("Some cleared fields were not saved", {
          description: `The API cannot clear ${unsavable.join(", ")}. ${
            unsavable.length === 1 ? "It still has" : "They still have"
          } the previous value.`,
        });
      }
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to update item", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const isLoading = isUpdatingItem || isSavingRecipe;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[92vh] w-[96vw] max-w-[96vw] sm:max-w-2xl md:max-w-3xl overflow-y-auto p-4 sm:p-6">
        <DialogHeader>
          <div className="flex items-center gap-2.5">
            <div className="flex size-10 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <Package className="size-5" />
            </div>
            <div>
              <DialogTitle className="text-lg font-bold">Edit Item</DialogTitle>
              <DialogDescription className="text-xs">
                Update details for {item?.nameEn} ({item?.sku})
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        <Form {...form}>
          <form onSubmit={form.handleSubmit(onSubmit, onInvalid)} className="space-y-4 py-2">
            <ItemFormFields
              control={form.control}
              watch={form.watch}
              setValue={form.setValue}
              disabled={isLoading}
              isEdit={true}
            />

            <DialogFooter className="sticky bottom-0 z-10 -mx-4 -mb-4 sm:-mx-6 sm:-mb-6 bg-background/95 backdrop-blur-xs border-t border-border/80 p-3 sm:p-4 gap-2 sm:gap-3 flex-row justify-end">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => onOpenChange(false)}
                disabled={isLoading}
              >
                Cancel
              </Button>
              <Button type="submit" size="sm" disabled={isLoading} className="shadow-xs">
                {isLoading && <Loader2 className="mr-2 size-4 animate-spin" />}
                {isLoading ? "Saving..." : "Save Changes"}
              </Button>
            </DialogFooter>
          </form>
        </Form>
      </DialogContent>
    </Dialog>
  );
}