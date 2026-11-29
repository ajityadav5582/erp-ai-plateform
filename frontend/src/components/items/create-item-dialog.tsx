"use client";

import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2, Package } from "lucide-react";
import { toast } from "sonner";
import { useCreateItemMutation } from "@/services/item.service";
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

interface CreateItemDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function CreateItemDialog({ open, onOpenChange }: CreateItemDialogProps) {
  const [createItem, { isLoading }] = useCreateItemMutation();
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

  const onSubmit = async (values: ItemFormValues) => {
    if (!selectedCompany) {
      toast.error("No company selected", {
        description: "Select a company from the header before creating an item.",
      });
      return;
    }

    try {
      // No companyId in the body: the backend scopes the create to the company
      // carried by the X-Company-Id header.
      const result = await createItem(toCreateItemRequest(values)).unwrap();

      toast.success(`Item "${result.nameEn}" created successfully!`, {
        description: `SKU: ${result.sku}`,
      });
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
      <DialogContent className="max-h-[92vh] w-[96vw] max-w-[96vw] sm:max-w-2xl md:max-w-3xl overflow-y-auto p-4 sm:p-6">
        <DialogHeader>
          <div className="flex items-center gap-2.5">
            <div className="flex size-10 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <Package className="size-5" />
            </div>
            <div>
              <DialogTitle className="text-lg font-bold">Add New Item</DialogTitle>
              <DialogDescription className="text-xs">
                Create a goods or service item tailored for your business. The item will be scoped to the company
                selected in the header.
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
              <Button type="submit" size="sm" disabled={isLoading || !selectedCompany} className="shadow-xs">
                {isLoading && <Loader2 className="mr-2 size-4 animate-spin" />}
                {isLoading ? "Creating..." : "Create Item"}
              </Button>
            </DialogFooter>
          </form>
        </Form>
      </DialogContent>
    </Dialog>
  );
}
