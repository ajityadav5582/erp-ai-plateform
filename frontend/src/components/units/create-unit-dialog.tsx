"use client";

import { useEffect, useMemo } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Loader2, Ruler, Link2 } from "lucide-react";
import { toast } from "sonner";
import {
  useCreateUnitMutation,
  useGetActiveUnitsQuery,
  UNIT_DIMENSIONS,
  UNIT_DIMENSION_LABELS,
  DEFAULT_DECIMAL_BY_DIMENSION,
} from "@/services/unit.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useSelectedCompany } from "@/config/company-context";

import {
  Dialog,
  DialogContent,
  DialogDescription,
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
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Separator } from "@/components/ui/separator";

const createUnitSchema = z.object({
  name: z
    .string()
    .min(1, "Unit name is required")
    .max(100, "Unit name must not exceed 100 characters"),
  code: z
    .string()
    .min(1, "Unit code is required")
    .max(32, "Unit code must not exceed 32 characters")
    .regex(
      /^[A-Za-z0-9][A-Za-z0-9_\-/]*$/,
      "Code may contain only letters, digits, spaces, and the characters _ - /"
    ),
  dimension: z.enum(UNIT_DIMENSIONS, {
    errorMap: () => ({ message: "Select the quantity this unit measures" }),
  }),
  symbol: z
    .string()
    .max(16, "Symbol must not exceed 16 characters")
    .optional()
    .or(z.literal("")),
  decimalScale: z
    .string()
    .regex(/^\d{1}$/, "Enter a whole number of decimal places (0-6)")
    .refine((v) => Number(v) <= 6, "Decimal scale must not exceed 6 digits"),
  // Base unit conversion (optional)
  baseUnitId: z.number().nullable().optional(),
  conversionFactor: z
    .string()
    .optional()
    .refine((v) => !v || (!Number.isNaN(Number(v)) && Number(v) > 0), "Conversion factor must be a positive number"),
});

type CreateUnitFormValues = z.infer<typeof createUnitSchema>;

interface CreateUnitDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function CreateUnitDialog({ open, onOpenChange }: CreateUnitDialogProps) {
  const [createUnit, { isLoading }] = useCreateUnitMutation();
  const selectedCompany = useSelectedCompany();
  const { data: activeUnits } = useGetActiveUnitsQuery();

  const form = useForm<CreateUnitFormValues>({
    resolver: zodResolver(createUnitSchema),
    defaultValues: {
      name: "",
      code: "",
      dimension: undefined as unknown as CreateUnitFormValues["dimension"],
      symbol: "",
      decimalScale: "0",
      baseUnitId: undefined,
      conversionFactor: undefined,
    },
  });

  // Watch dimension to auto-set decimal scale default
  const watchedDimension = form.watch("dimension");
  const watchedBaseUnitId = form.watch("baseUnitId");

  // Auto-set decimal scale when dimension changes
  useEffect(() => {
    if (watchedDimension && DEFAULT_DECIMAL_BY_DIMENSION[watchedDimension] !== undefined) {
      const defaultDecimals = DEFAULT_DECIMAL_BY_DIMENSION[watchedDimension];
      form.setValue("decimalScale", String(defaultDecimals), { shouldValidate: true });
    }
  }, [watchedDimension, form]);

  // Reset form when dialog closes
  useEffect(() => {
    if (!open) {
      form.reset({
        name: "",
        code: "",
        dimension: undefined as unknown as CreateUnitFormValues["dimension"],
        symbol: "",
        decimalScale: "0",
        baseUnitId: undefined,
        conversionFactor: undefined,
      });
    }
  }, [open, form]);

  // Filter compatible base units (same dimension)
  const compatibleBaseUnits = useMemo(() => {
    if (!watchedDimension) return [];
    return (activeUnits ?? []).filter(
      (u) => u.dimension === watchedDimension && u.isActive
    );
  }, [activeUnits, watchedDimension]);

  // Clear base unit selection when dimension changes
  useEffect(() => {
    if (watchedDimension) {
      form.setValue("baseUnitId", undefined, { shouldValidate: false });
      form.setValue("conversionFactor", undefined, { shouldValidate: false });
    }
  }, [watchedDimension, form]);

  const onSubmit = async (values: CreateUnitFormValues) => {
    if (!selectedCompany) {
      toast.error("No company selected", {
        description: "Select a company from the header before creating a unit.",
      });
      return;
    }

    try {
      const result = await createUnit({
        name: values.name,
        code: values.code,
        dimension: values.dimension,
        symbol: values.symbol || undefined,
        decimalScale: Number(values.decimalScale),
        baseUnitId: values.baseUnitId ?? undefined,
        conversionFactor: values.conversionFactor ? Number(values.conversionFactor) : undefined,
      }).unwrap();

      toast.success(`Unit "${result.name}" created successfully!`, {
        description: `Code: ${result.code}`,
      });
      await new Promise((resolve) => setTimeout(resolve, 300));
      onOpenChange(false);
      form.reset();
    } catch (err) {
      toast.error("Failed to create unit", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-xl">
        <DialogHeader>
          <div className="flex items-center gap-2">
            <div className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <Ruler className="size-5" />
            </div>
            <div>
              <DialogTitle>Add New Unit</DialogTitle>
              <DialogDescription>
                Create a unit of measure. The unit will be scoped to the company
                selected in the header.
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        <Form {...form}>
          <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-4 py-2">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <FormField
                control={form.control}
                name="name"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Unit Name *</FormLabel>
                    <FormControl>
                      <Input placeholder="Kilogram" disabled={isLoading} {...field} />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />

              <FormField
                control={form.control}
                name="code"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Unit Code *</FormLabel>
                    <FormControl>
                      <Input placeholder="KG" disabled={isLoading} {...field} />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />
            </div>

            <FormField
              control={form.control}
              name="dimension"
              render={({ field }) => (
                <FormItem>
                  <FormLabel>Dimension *</FormLabel>
                  <Select
                    value={field.value ?? ""}
                    onValueChange={field.onChange}
                    disabled={isLoading}
                  >
                    <FormControl>
                      <SelectTrigger>
                        <SelectValue placeholder="Select dimension" />
                      </SelectTrigger>
                    </FormControl>
                    <SelectContent>
                      {UNIT_DIMENSIONS.map((dimension) => (
                        <SelectItem key={dimension} value={dimension}>
                          {UNIT_DIMENSION_LABELS[dimension]}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <FormMessage />
                  <p className="text-xs text-muted-foreground">
                    The quantity this unit measures. Units of different dimensions can
                    never be added to or compared against each other.
                  </p>
                </FormItem>
              )}
            />
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <FormField
                control={form.control}
                name="symbol"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Symbol</FormLabel>
                    <FormControl>
                      <Input placeholder="kg" disabled={isLoading} {...field} />
                    </FormControl>
                    <FormMessage />
                  </FormItem>
                )}
              />

              <FormField
                control={form.control}
                name="decimalScale"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel>Decimal Places *</FormLabel>
                    <FormControl>
                      <Input
                        type="number"
                        min={0}
                        max={6}
                        step={1}
                        placeholder="0"
                        disabled={isLoading}
                        {...field}
                      />
                    </FormControl>
                    <FormMessage />
                    <p className="text-xs text-muted-foreground">
                      How many decimal places a quantity in this unit may carry. Use 0 for
                      pieces and boxes, 2 or 3 for kilograms and litres.
                    </p>
                  </FormItem>
                )}
              />
            </div>

            {/* Base Unit Conversion Section */}
            <div className="space-y-3 border-t border-border/40 pt-3">
              <div className="flex items-center justify-between">
                <h4 className="text-sm font-medium text-foreground">
                  Base Unit Conversion (Optional)
                </h4>
                <p className="text-xs text-muted-foreground">
                  Define how this unit converts to a standard base unit
                </p>
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <FormField
                  control={form.control}
                  name="baseUnitId"
                  render={({ field }) => (
                    <FormItem>
                      <FormLabel>Reference / Base Unit</FormLabel>
                      <Select
                        value={field.value?.toString() ?? ""}
                        onValueChange={(v) =>
                          field.onChange(v ? parseInt(v, 10) : undefined)
                        }
                        disabled={isLoading || compatibleBaseUnits.length === 0}
                      >
                        <FormControl>
                          <SelectTrigger>
                            <SelectValue placeholder="Select base unit (same dimension)" />
                          </SelectTrigger>
                        </FormControl>
                        <SelectContent>
                          {compatibleBaseUnits.map((unit) => (
                            <SelectItem key={unit.id} value={unit.id.toString()}>
                              {unit.name} ({unit.code}) — {unit.symbol ?? "no symbol"}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                      {compatibleBaseUnits.length === 0 && (
                        <p className="text-xs text-muted-foreground mt-1">
                          No other active units in this dimension yet. Create a base unit first.
                        </p>
                      )}
                      <FormMessage />
                    </FormItem>
                  )}
                />

                <FormField
                  control={form.control}
                  name="conversionFactor"
                  render={({ field }) => (
                    <FormItem>
                      <div className="flex items-center justify-between">
                        <FormLabel>Conversion Ratio</FormLabel>
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon"
                          onClick={() => {
                            if (watchedBaseUnitId) {
                              const baseUnit = compatibleBaseUnits.find(
                                (u) => u.id === watchedBaseUnitId
                              );
                              if (baseUnit) {
                                const suggestions: Record<string, number> = {
                                  KG: 1000,
                                  G: 1,
                                  LTR: 1000,
                                  ML: 1,
                                  MTR: 100,
                                  CM: 1,
                                  DOZEN: 12,
                                  PKT: 1,
                                };
                                const suggested = suggestions[baseUnit.code.toUpperCase()] ?? 1;
                                form.setValue("conversionFactor", String(suggested), {
                                  shouldValidate: true,
                                });
                              }
                            }
                          }}
                          disabled={isLoading || !watchedBaseUnitId}
                        >
                          <Link2 className="size-3.5" />
                        </Button>
                      </div>
                      <FormControl>
                        <Input
                          type="number"
                          min="0.000001"
                          step="0.000001"
                          placeholder="e.g., 1000 (1 KG = 1000 G)"
                          disabled={isLoading || !watchedBaseUnitId}
                          {...field}
                        />
                      </FormControl>
                      <FormMessage />
                      <p className="text-xs text-muted-foreground">
                        1 [Selected Base Unit] = [This Value] [This Unit]. E.g., if base is KG
                        and this unit is G, enter 1000 (1 KG = 1000 G).
                      </p>
                    </FormItem>
                  )}
                />
              </div>

              {watchedBaseUnitId && (
                <div className="rounded-lg bg-muted/50 p-3 text-xs text-muted-foreground">
                  <p>
                    <strong>Example:</strong> If you set this unit as <code className="px-1 bg-background">
                      {form.getValues("code").toUpperCase() || "UNIT"}
                    </code> with base unit{" "}
                    <code className="px-1 bg-background">
                      {compatibleBaseUnits.find((u) => u.id === watchedBaseUnitId)?.code ||
                        "BASE"}
                    </code> and ratio{" "}
                    <code className="px-1 bg-background">
                      {form.getValues("conversionFactor") || "?"}
                    </code>, then 1 base = X this unit.
                  </p>
                </div>
              )}
            </div>

            <DialogFooter className="pt-4">
              <Button type="button" variant="outline" onClick={() => onOpenChange(false)} disabled={isLoading}>
                Cancel
              </Button>
              <Button type="submit" disabled={isLoading || !selectedCompany}>
                {isLoading && <Loader2 className="mr-2 size-4 animate-spin" />}
                {isLoading ? "Creating..." : "Create Unit"}
              </Button>
            </DialogFooter>
          </form>
        </Form>
      </DialogContent>
    </Dialog>
  );
}