"use client";

import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { axiosInstance } from "@/services/http-client";
import { getApiErrorMessage } from "@/services/error-handler";
import { toast } from "sonner";
import {
  Loader2,
  Banknote,
  CreditCard,
  Wallet,
  Building2,
  Split,
  Percent,
  CheckCircle2,
  Store,
  UtensilsCrossed,
  Printer,
  FileText,
  UserCheck,
  LayoutGrid,
} from "lucide-react";

import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
import { Switch } from "@/components/ui/switch";
import { Input } from "@/components/ui/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Form,
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
  FormDescription,
} from "@/components/ui/form";
import { useGetPosRegistersQuery } from "@/services/pos-register.service";
import { useGetActiveWarehousesQuery } from "@/services/warehouse.service";

export const ALL_PAYMENT_METHODS = [
  { id: "CASH", label: "Cash", nepaliLabel: "नगद", icon: Banknote },
  { id: "CARD", label: "Card", nepaliLabel: "कार्ड", icon: CreditCard },
  { id: "DIGITAL_WALLET", label: "Fonepay / QR", nepaliLabel: "डिजिटल वालेट", icon: Wallet },
  { id: "ROOM_CHARGE", label: "Room Charge", nepaliLabel: "कोठा खाता", icon: Building2 },
  { id: "SPLIT", label: "Split Tender", nepaliLabel: "विभाजित भुक्तानी", icon: Split },
  { id: "CREDIT", label: "Credit (उधारो)", nepaliLabel: "उधारो खाता", icon: FileText },
  { id: "BANK_TRANSFER", label: "Bank Transfer", nepaliLabel: "बैंक ट्रान्सफर", icon: Building2 },
] as const;

const schema = z
  .object({
    enabledPaymentMethods: z.array(z.string()).min(1, "Select at least one payment method"),
    cashRounding: z.boolean(),
    serviceChargePercent: z.coerce
      .number()
      .min(0, "Service charge must be >= 0%")
      .max(100, "Service charge cannot exceed 100%"),
    tipHandling: z.enum(["NONE", "ADD_TO_BILL", "SEPARATE"]),
    defaultRegisterId: z.string().optional(),
    defaultWarehouseId: z.string().optional(),
    dineIn: z.boolean(),
    takeaway: z.boolean(),
    delivery: z.boolean(),
    tableManagement: z.boolean(),
    kot: z.boolean(),
    kds: z.boolean(),
    kitchenPrinter: z.boolean(),
    waiterAssignment: z.boolean(),
    orderNotes: z.boolean(),
  })
  .refine((v) => !(v.kds && !v.kot), {
    message: "KDS requires KOT to be enabled",
    path: ["kds"],
  });

type FormValues = z.infer<typeof schema>;

export interface PosCompanyConfig {
  id: number;
  tenantId: number;
  companyId: number;
  enabledPaymentMethods: string | null;
  cashRounding: boolean;
  serviceChargePercent: number;
  tipHandling: string;
  defaultRegisterId: number | null;
  defaultWarehouseId: number | null;
  priceListId: number | null;
  restaurantSettings: string | null;
}

interface Props {
  companyId: number;
  tenantId: string | number | null;
  isRestaurantOrHospitality?: boolean;
}

export default function PosRestaurantSettingsTab({
  companyId,
  tenantId,
  isRestaurantOrHospitality = true,
}: Props) {
  const queryClient = useQueryClient();

  const { data: registersData } = useGetPosRegistersQuery({ size: 100 });
  const registers = registersData?.content ?? [];

  const { data: warehouses = [] } = useGetActiveWarehousesQuery();

  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      enabledPaymentMethods: ["CASH", "CARD", "DIGITAL_WALLET", "SPLIT"],
      cashRounding: true,
      serviceChargePercent: isRestaurantOrHospitality ? 10 : 0,
      tipHandling: "NONE",
      defaultRegisterId: "none",
      defaultWarehouseId: "none",
      dineIn: true,
      takeaway: true,
      delivery: false,
      tableManagement: true,
      kot: true,
      kds: true,
      kitchenPrinter: false,
      waiterAssignment: true,
      orderNotes: true,
    },
  });

  const {
    data: config,
    isLoading,
    isError,
    error: queryError,
  } = useQuery<PosCompanyConfig | null>({
    queryKey: ["pos-company-config", companyId, tenantId],
    queryFn: async () => {
      try {
        const res = await axiosInstance.get(
          `/pos/company-config?tenantId=${tenantId}&companyId=${companyId}`
        );
        return res.data as PosCompanyConfig;
      } catch (e: unknown) {
        const err = e as { response?: { status?: number } };
        if (err?.response?.status === 404) return null;
        throw e;
      }
    },
    enabled: companyId > 0 && !!tenantId,
  });

  useEffect(() => {
    if (config) {
      let rs: Record<string, boolean> = {};
      try {
        const parsed = config.restaurantSettings ? JSON.parse(config.restaurantSettings) : {};
        rs = parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
      } catch {
        rs = {};
      }

      let parsedMethods: string[] = ["CASH", "CARD", "DIGITAL_WALLET", "SPLIT"];
      if (config.enabledPaymentMethods) {
        parsedMethods = config.enabledPaymentMethods
          .split(",")
          .map((m) => m.trim().toUpperCase())
          .filter(Boolean);
      }

      form.reset({
        enabledPaymentMethods: parsedMethods.length > 0 ? parsedMethods : ["CASH", "CARD", "DIGITAL_WALLET", "SPLIT"],
        cashRounding: config.cashRounding ?? true,
        serviceChargePercent: config.serviceChargePercent != null ? Number(config.serviceChargePercent) : (isRestaurantOrHospitality ? 10 : 0),
        tipHandling: (config.tipHandling as "NONE" | "ADD_TO_BILL" | "SEPARATE") || "NONE",
        defaultRegisterId: config.defaultRegisterId ? String(config.defaultRegisterId) : "none",
        defaultWarehouseId: config.defaultWarehouseId ? String(config.defaultWarehouseId) : "none",
        dineIn: rs.dineIn ?? true,
        takeaway: rs.takeaway ?? true,
        delivery: rs.delivery ?? false,
        tableManagement: rs.tableManagement ?? true,
        kot: rs.kot ?? true,
        kds: rs.kds ?? true,
        kitchenPrinter: rs.kitchenPrinter ?? false,
        waiterAssignment: rs.waiterAssignment ?? true,
        orderNotes: rs.orderNotes ?? true,
      });
    }
  }, [config, form, isRestaurantOrHospitality]);

  const mutation = useMutation({
    mutationFn: async (values: FormValues) => {
      const restaurantSettings = JSON.stringify({
        dineIn: values.dineIn,
        takeaway: values.takeaway,
        delivery: values.delivery,
        tableManagement: values.tableManagement,
        kot: values.kot,
        kds: values.kds,
        kitchenPrinter: values.kitchenPrinter,
        waiterAssignment: values.waiterAssignment,
        orderNotes: values.orderNotes,
      });

      const enabledMethodsStr = values.enabledPaymentMethods.join(",");

      const payload = {
        enabledPaymentMethods: enabledMethodsStr,
        cashRounding: values.cashRounding,
        serviceChargePercent: values.serviceChargePercent,
        tipHandling: values.tipHandling,
        defaultRegisterId:
          values.defaultRegisterId && values.defaultRegisterId !== "none"
            ? Number(values.defaultRegisterId)
            : null,
        defaultWarehouseId:
          values.defaultWarehouseId && values.defaultWarehouseId !== "none"
            ? Number(values.defaultWarehouseId)
            : null,
        priceListId: config?.priceListId ?? null,
        restaurantSettings,
      };

      const res = await axiosInstance.put(
        `/pos/company-config?tenantId=${tenantId}&companyId=${companyId}`,
        payload
      );
      return res.data as PosCompanyConfig;
    },
    onSuccess: () => {
      toast.success("POS company settings saved successfully");
      queryClient.invalidateQueries({ queryKey: ["pos-company-config", companyId, tenantId] });
    },
    onError: (e) => toast.error(getApiErrorMessage(e) || "Failed to save settings"),
  });

  if (isLoading) {
    return (
      <div className="flex items-center justify-center p-8">
        <Loader2 className="h-6 w-6 animate-spin text-primary" />
      </div>
    );
  }

  if (isError) {
    return (
      <div className="p-4 text-sm text-destructive rounded-lg border border-destructive/20 bg-destructive/10">
        {getApiErrorMessage(queryError) || "Failed to load POS settings."}
      </div>
    );
  }

  const onSubmit = (values: FormValues) => mutation.mutate(values);

  const toggle = (name: keyof FormValues, label: string, description?: string, icon?: React.ReactNode) => (
    <FormField
      control={form.control}
      name={name}
      render={({ field }) => (
        <FormItem className="flex items-center justify-between rounded-lg border p-3 hover:bg-muted/30 transition-colors">
          <div className="flex items-center gap-2.5">
            {icon && <div className="text-muted-foreground">{icon}</div>}
            <div>
              <FormLabel className="text-sm font-medium">{label}</FormLabel>
              {description && <p className="text-xs text-muted-foreground">{description}</p>}
            </div>
          </div>
          <FormControl>
            <Switch checked={field.value as boolean} onCheckedChange={field.onChange} />
          </FormControl>
          <FormMessage />
        </FormItem>
      )}
    />
  );

  return (
    <Form {...form}>
      <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-6">
        {/* Section 1: Payment Methods & Cash Rounding */}
        <Card className="shadow-xs border-muted/70">
          <CardHeader className="pb-3">
            <div className="flex items-center gap-2">
              <Banknote className="size-5 text-primary" />
              <CardTitle className="text-base">Payment Methods & Tender Acceptance</CardTitle>
            </div>
            <CardDescription>
              Select which payment methods cashiers can accept in POS registers and terminals.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <FormField
              control={form.control}
              name="enabledPaymentMethods"
              render={({ field }) => (
                <FormItem>
                  <FormLabel className="text-sm font-medium">Accepted Payment Channels</FormLabel>
                  <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-2 pt-1">
                    {ALL_PAYMENT_METHODS.map((method) => {
                      const Icon = method.icon;
                      const isSelected = field.value?.includes(method.id);
                      return (
                        <button
                          key={method.id}
                          type="button"
                          onClick={() => {
                            const cur = field.value || [];
                            if (isSelected) {
                              if (cur.length > 1) {
                                field.onChange(cur.filter((m) => m !== method.id));
                              } else {
                                toast.warning("At least one payment method must remain active.");
                              }
                            } else {
                              field.onChange([...cur, method.id]);
                            }
                          }}
                          className={`flex items-center gap-2 rounded-lg border p-2.5 text-left transition-all ${
                            isSelected
                              ? "border-primary bg-primary/10 text-primary font-medium ring-1 ring-primary/40 shadow-xs"
                              : "border-border text-muted-foreground hover:bg-muted/50"
                          }`}
                        >
                          <Icon className="size-4 shrink-0" />
                          <div className="truncate">
                            <div className="text-xs font-semibold leading-tight">{method.label}</div>
                            <div className="text-[10px] text-muted-foreground">{method.nepaliLabel}</div>
                          </div>
                          {isSelected && <CheckCircle2 className="size-3.5 ml-auto text-primary shrink-0" />}
                        </button>
                      );
                    })}
                  </div>
                  <FormMessage />
                </FormItem>
              )}
            />

            <div className="grid grid-cols-1 md:grid-cols-2 gap-4 pt-2">
              <FormField
                control={form.control}
                name="cashRounding"
                render={({ field }) => (
                  <FormItem className="flex items-center justify-between rounded-lg border p-3">
                    <div>
                      <FormLabel className="text-sm font-medium">Cash Rounding (Nepali Paisa)</FormLabel>
                      <FormDescription className="text-xs">
                        Round physical cash tenders to the nearest Rupee (NPR 1).
                      </FormDescription>
                    </div>
                    <FormControl>
                      <Switch checked={field.value} onCheckedChange={field.onChange} />
                    </FormControl>
                  </FormItem>
                )}
              />

              <FormField
                control={form.control}
                name="tipHandling"
                render={({ field }) => (
                  <FormItem className="flex flex-col justify-between rounded-lg border p-3">
                    <FormLabel className="text-sm font-medium">Tip Handling</FormLabel>
                    <Select value={field.value} onValueChange={field.onChange}>
                      <FormControl>
                        <SelectTrigger className="h-9 mt-1">
                          <SelectValue placeholder="Select tip mode" />
                        </SelectTrigger>
                      </FormControl>
                      <SelectContent>
                        <SelectItem value="NONE">None (No Tip)</SelectItem>
                        <SelectItem value="ADD_TO_BILL">Add to Bill (Taxable Service)</SelectItem>
                        <SelectItem value="SEPARATE">Separate Staff Gratuity</SelectItem>
                      </SelectContent>
                    </Select>
                    <FormMessage />
                  </FormItem>
                )}
              />
            </div>
          </CardContent>
        </Card>

        {/* Section 2: Service Charge & Financial Calculation */}
        <Card className="shadow-xs border-muted/70">
          <CardHeader className="pb-3">
            <div className="flex items-center gap-2">
              <Percent className="size-5 text-primary" />
              <CardTitle className="text-base">Service Charge & Pricing Rules</CardTitle>
            </div>
            <CardDescription>
              Configure the mandatory or optional service charge applied to POS guest orders.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <FormField
                control={form.control}
                name="serviceChargePercent"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel className="text-sm font-medium">Service Charge (%)</FormLabel>
                    <div className="relative mt-1">
                      <Input
                        type="number"
                        step="0.01"
                        min="0"
                        max="100"
                        placeholder="10.00"
                        {...field}
                        className="pr-8"
                      />
                      <span className="absolute right-3 top-1/2 -translate-y-1/2 text-xs text-muted-foreground font-semibold">
                        %
                      </span>
                    </div>
                    <FormDescription className="text-xs">
                      In Nepal hospitality, 10% is standard. Levied prior to 13% VAT calculation.
                    </FormDescription>
                    <FormMessage />
                  </FormItem>
                )}
              />
            </div>
          </CardContent>
        </Card>

        {/* Section 3: Hardware & Outlets Defaults */}
        <Card className="shadow-xs border-muted/70">
          <CardHeader className="pb-3">
            <div className="flex items-center gap-2">
              <Store className="size-5 text-primary" />
              <CardTitle className="text-base">Operational Defaults</CardTitle>
            </div>
            <CardDescription>
              Pre-assign default register terminal and inventory warehouse for quick checkouts.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <FormField
                control={form.control}
                name="defaultRegisterId"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel className="text-sm font-medium">Default POS Register</FormLabel>
                    <Select value={field.value || "none"} onValueChange={field.onChange}>
                      <FormControl>
                        <SelectTrigger className="h-9">
                          <SelectValue placeholder="Select default register" />
                        </SelectTrigger>
                      </FormControl>
                      <SelectContent>
                        <SelectItem value="none">Prompt Cashier at Login</SelectItem>
                        {registers.map((reg) => (
                          <SelectItem key={reg.id} value={String(reg.id)}>
                            {reg.registerName} ({reg.registerCode})
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                    <FormDescription className="text-xs">
                      Default workstation loaded when opening POS terminal.
                    </FormDescription>
                    <FormMessage />
                  </FormItem>
                )}
              />

              <FormField
                control={form.control}
                name="defaultWarehouseId"
                render={({ field }) => (
                  <FormItem>
                    <FormLabel className="text-sm font-medium">Default Stock Warehouse</FormLabel>
                    <Select value={field.value || "none"} onValueChange={field.onChange}>
                      <FormControl>
                        <SelectTrigger className="h-9">
                          <SelectValue placeholder="Select default warehouse" />
                        </SelectTrigger>
                      </FormControl>
                      <SelectContent>
                        <SelectItem value="none">Register Default Warehouse</SelectItem>
                        {warehouses.map((wh) => (
                          <SelectItem key={wh.id} value={String(wh.id)}>
                            {wh.name} {wh.code ? `(${wh.code})` : ""}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                    <FormDescription className="text-xs">
                      Inventory location deducted when POS transactions are finalized.
                    </FormDescription>
                    <FormMessage />
                  </FormItem>
                )}
              />
            </div>
          </CardContent>
        </Card>

        {/* Section 4: Restaurant & Kitchen Workflow (shown for restaurant/hospitality businesses) */}
        {isRestaurantOrHospitality && (
          <Card className="shadow-xs border-muted/70">
            <CardHeader className="pb-3">
              <div className="flex items-center gap-2">
                <UtensilsCrossed className="size-5 text-primary" />
                <CardTitle className="text-base">Restaurant & Kitchen Operations</CardTitle>
              </div>
              <CardDescription>
                Configure dine-in dining, takeaway, delivery, and kitchen order workflow.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="space-y-2">
                <div className="text-xs font-semibold text-muted-foreground uppercase tracking-wider">
                  Order Fulfillment Channels
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
                  {toggle("dineIn", "Dine-in", "Table dining service", <UtensilsCrossed className="size-4" />)}
                  {toggle("takeaway", "Takeaway", "Customer pickup / take-out", <Store className="size-4" />)}
                  {toggle("delivery", "Delivery", "Home delivery orders", <Store className="size-4" />)}
                </div>
              </div>

              <div className="space-y-2 pt-2">
                <div className="text-xs font-semibold text-muted-foreground uppercase tracking-wider">
                  Kitchen & Service Automation
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  {toggle("tableManagement", "Table Management", "Visual floor layout & table occupancy", <LayoutGrid className="size-4" />)}
                  {toggle("kot", "Kitchen Order Tickets (KOT)", "Generate tickets for prep stations", <Printer className="size-4" />)}
                  {toggle("kds", "Kitchen Display Screen (KDS)", "Live cook screen with chime notification", <Printer className="size-4" />)}
                  {toggle("kitchenPrinter", "Physical Kitchen Printer", "Send ESC/POS commands to network printer", <Printer className="size-4" />)}
                  {toggle("waiterAssignment", "Captain & Waiter Assignment", "Track steward per table and bill", <UserCheck className="size-4" />)}
                  {toggle("orderNotes", "Course & Cooking Notes", "E.g., spicy, no onions, allergies", <FileText className="size-4" />)}
                </div>
              </div>
            </CardContent>
          </Card>
        )}

        <div className="flex items-center justify-end gap-3 pt-2">
          <Button type="submit" disabled={mutation.isPending} className="min-w-36">
            {mutation.isPending ? (
              <>
                <Loader2 className="size-4 mr-2 animate-spin" />
                Saving…
              </>
            ) : (
              "Save POS Configuration"
            )}
          </Button>
        </div>
      </form>
    </Form>
  );
}
