"use client";

import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2, Tag, XCircle } from "lucide-react";
import { toast } from "sonner";
import { useUpdateCategoryMutation, type Category } from "@/services/category.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { ParentCategoryPicker } from "@/components/categories/parent-category-picker";

import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  Form,
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/components/ui/form";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";

const editCategorySchema = z.object({
  name: z
    .string()
    .min(1, "Category name is required")
    .max(255, "Category name must not exceed 255 characters"),
  slug: z
    .string()
    .min(1, "Category slug is required")
    .max(255, "Category slug must not exceed 255 characters")
    .regex(/^[a-z0-9-]+$/, "Category slug must contain only lowercase letters, numbers, and hyphens"),
  description: z
    .string()
    .max(65535, "Description must not exceed 65535 characters")
    .optional()
    .or(z.literal("")),
  // The picker emits number | null so no coercion is needed here.
  parentId: z.number().int().positive().nullable(),
});

type EditCategoryFormValues = z.infer<typeof editCategorySchema>;

interface EditCategoryDialogProps {
  category: Category | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function EditCategoryDialog({ category, open, onOpenChange }: EditCategoryDialogProps) {
  const [updateCategory, { isLoading }] = useUpdateCategoryMutation();

  const form = useForm<EditCategoryFormValues>({
    resolver: zodResolver(editCategorySchema),
    defaultValues: {
      name: "",
      slug: "",
      description: "",
      parentId: null,
    },
  });

  useEffect(() => {
    if (category) {
      form.reset({
        name: category.name,
        slug: category.slug,
        description: category.description || "",
        parentId: category.parentId ?? null,
      });
    }
  }, [category, form]);

  const onSubmit = async (values: EditCategoryFormValues) => {
    if (!category) return;
    try {
      await updateCategory({
        categoryId: category.id,
        data: {
          ...values,
          description: values.description || undefined,
          // null is sent deliberately. An absent parentId means "leave unchanged",
          // an explicit null means "move to root". Normalising null to undefined
          // here would make it impossible to promote a child to a root category.
          parentId: values.parentId ?? null,
        },
      }).unwrap();
      toast.success(`Category "${values.name}" updated successfully!`);
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to update category", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent
        showCloseButton={false}
        className="flex flex-col w-[calc(100vw-1.5rem)] sm:w-full max-w-lg max-h-[90dvh] overflow-hidden overflow-x-hidden"
        style={{ maxWidth: "36rem" }}
      >
        {/* Header */}
        <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
          <div className="flex items-start justify-between gap-3">
            <div className="min-w-0 flex-1 items-start gap-3 pr-10 text-left">
              <div className="flex flex-wrap items-center gap-2">
                <DialogTitle
                  className="flex items-center gap-2 text-base font-semibold leading-tight text-left pr-8 truncate"
                >
                  <Tag className="h-4 w-4 sm:h-5 sm:w-5 text-primary" />
                  Edit Category
                </DialogTitle>
              </div>
            </div>
            <DialogClose asChild>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="size-8 shrink-0 -mr-1 -mt-1 text-muted-foreground hover:text-foreground"
                aria-label="Close"
              >
                <XCircle className="size-4" />
              </Button>
            </DialogClose>
          </div>
        </DialogHeader>

        {/* Scrollable Form Body + pinned footer inside the form so submit works */}
        <Form {...form}>
          <form onSubmit={form.handleSubmit(onSubmit)} className="flex flex-col h-full min-w-0">
            <div className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-3 sm:px-6 sm:py-4 space-y-3 text-sm">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <FormField
                  control={form.control}
                  name="name"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Category Name *</FormLabel>
                      <FormControl>
                        <Input
                          placeholder="Electronics"
                          disabled={isLoading}
                          {...field}
                          className="h-10 min-w-0 w-full"
                        />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />

                <FormField
                  control={form.control}
                  name="slug"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Category Slug *</FormLabel>
                      <FormControl>
                        <Input
                          placeholder="electronics"
                          disabled={isLoading}
                          {...field}
                          className="h-10 min-w-0 w-full"
                        />
                      </FormControl>
                      <FormMessage />
                    </FormItem>
                  )}
                />
              </div>

              <FormField
                control={form.control}
                name="description"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Description</FormLabel>
                    <FormControl>
                      <Input
                        placeholder="Category description"
                        disabled={isLoading}
                        {...field}
                        className="h-10 min-w-0 w-full"
                      />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />

              <FormField
                control={form.control}
                name="parentId"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Parent Category</FormLabel>
                    <FormControl>
                      <ParentCategoryPicker
                        value={field.value ?? null}
                        onChange={field.onChange}
                        disabled={isLoading}
                        excludeCategoryId={category?.id}
                      />
                    </FormControl>
                    <FormMessage />
                    <p className="text-xs text-muted-foreground">
                      Pick &ldquo;No parent (root category)&rdquo; to make this a root category. This category
                      and its sub-categories are not listed.
                    </p>
                  </FormItem>
                )}
              />
            </div>

            {/* Sticky Footer */}
            <DialogFooter className="shrink-0 border-t bg-background px-4 py-2.5 sm:px-6 sm:py-3 flex items-center gap-2 sm:justify-end">
              <Button
                type="button"
                variant="outline"
                onClick={() => onOpenChange(false)}
                disabled={isLoading}
                className="shrink-0 h-9 sm:h-10 px-4 whitespace-nowrap min-w-[0]"
              >
                Cancel
              </Button>
              <Button
                type="submit"
                disabled={isLoading}
                className="flex-1 sm:flex-none h-9 sm:h-10 px-4 sm:px-5 whitespace-nowrap bg-blue-600 text-white hover:bg-blue-700 disabled:bg-blue-600/50 disabled:text-white"
              >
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
