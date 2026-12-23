"use client";

import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useAppSelector } from "@/store/hooks";
import { readActiveFiscalSelection } from "@/services/business-context";
import { getApiErrorMessage } from "@/services/error-handler";
import { toast } from "sonner";
import { Loader2 } from "lucide-react";

import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Switch } from "@/components/ui/switch";
import {
  Form,
  FormControl,
  FormField,
  FormItem,
  FormLabel,
  FormMessage,
} from "@/components/ui/form";
import { cn } from "@/lib/utils";
import { companyInvoiceSettingsService, type CompanyInvoiceSettings, type InvoiceFormat } from "@/services/company-invoice-settings.service";
import { InvoiceDocument, type InvoiceDocumentData } from "@/components/invoice/InvoiceDocument";
import { useActiveCompanyPrintContext, formatCompanyPrintAddress } from "@/components/print/print-document-header";

const schema = z.object({
  defaultFormat: z.enum(["SCHEDULE_5", "SCHEDULE_5KHA", "SCHEDULE_6"]),
  layoutTemplate: z.string().min(1, "Layout template is required"),
  primaryColor: z.string().regex(/^#[0-9A-Fa-f]{6}$/, "Must be a valid hex color"),
  logoUrl: z.string().nullable().optional(),
  footerMessage: z.string().nullable().optional(),
  showQrCode: z.boolean(),
  showAmountWords: z.boolean(),
  abbreviatedLimit: z.number().nonnegative("Limit must be non-negative"),
});

type FormValues = z.infer<typeof schema>;

const FORMAT_OPTIONS: { value: InvoiceFormat; label: string; description: string }[] = [
  {
    value: "SCHEDULE_5",
    label: "Schedule 5",
    description: "Full tax invoice (default for credit/debit notes & B2B)",
  },
  {
    value: "SCHEDULE_5KHA",
    label: "Schedule 5kha",
    description: "Variant of Schedule 5",
  },
  {
    value: "SCHEDULE_6",
    label: "Schedule 6",
    description: "Abbreviated invoice for small cash sales <= limit",
  },
];

const LAYOUT_OPTIONS = [
  { value: "BANNER_SOLID", label: "Solid Banner" },
  { value: "BANNER_GRADIENT", label: "Gradient Banner" },
  { value: "MINIMAL", label: "Minimal" },
];

export default function InvoiceDesignSettingsPage() {
  const selection = readActiveFiscalSelection();
  const companyId = selection?.companyId || 0;
  const companyName = selection?.companyName || "Active Company";
  const tenantId = useAppSelector((s) => s.auth.tenantId);
  const activeCompanyCtx = useActiveCompanyPrintContext();

  const [isLoading, setIsLoading] = useState(false);
  const [previewSettings, setPreviewSettings] = useState<CompanyInvoiceSettings | null>(null);

  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      defaultFormat: "SCHEDULE_5",
      layoutTemplate: "BANNER_SOLID",
      primaryColor: "#1E40AF",
      logoUrl: null,
      footerMessage: null,
      showQrCode: true,
      showAmountWords: true,
      abbreviatedLimit: 10000,
    },
  });

  useEffect(() => {
    if (companyId > 0 && !!tenantId) {
      setIsLoading(true);
      companyInvoiceSettingsService
        .getSettings(companyId)
        .then((settings) => {
          if (settings) {
            setPreviewSettings(settings);
            form.reset({
              defaultFormat: settings.defaultFormat,
              layoutTemplate: settings.layoutTemplate,
              primaryColor: settings.primaryColor,
              logoUrl: settings.logoUrl ?? null,
              footerMessage: settings.footerMessage ?? null,
              showQrCode: settings.showQrCode,
              showAmountWords: settings.showAmountWords,
              abbreviatedLimit: Number(settings.abbreviatedLimit),
            });
          }
        })
        .catch((err) => {
          console.warn("Failed to load invoice settings:", getApiErrorMessage(err));
        })
        .finally(() => setIsLoading(false));
    }
  }, [companyId, tenantId, form]);

  const onSubmit = (values: FormValues) => {
    setIsLoading(true);
    companyInvoiceSettingsService
      .updateSettings(companyId, values)
      .then((saved) => {
        setPreviewSettings(saved);
        toast.success("Invoice design settings saved");
      })
      .catch((err) => {
        toast.error("Failed to save settings", {
          description: getApiErrorMessage(err),
        });
      })
      .finally(() => setIsLoading(false));
  };

  // Demo invoice data for the live preview
  const demoData: InvoiceDocumentData = {
    invoiceNumber: "INV-2024-000123",
    sellerName: activeCompanyCtx.company?.companyName || companyName,
    sellerAddress: formatCompanyPrintAddress({
      explicitAddress: activeCompanyCtx.company?.address,
      company: activeCompanyCtx.company,
      municipalityName: activeCompanyCtx.municipalityName,
      districtName: activeCompanyCtx.districtName,
    }) || "Kathmandu, Nepal",
    sellerPan: activeCompanyCtx.company?.panNumber || "601234567",
    buyerName: "Retail Customer",
    buyerPan: null,
    buyerAddress: "Nepal",
    invoiceDateBs: "2081-05-15",
    invoiceDateAd: "2024-08-30",
    fiscalYear: activeCompanyCtx.fiscalYearName || "2081/82",
    paymentMethod: "Cash",
    lines: [
      {
        lineNumber: 1,
        hsCode: "1006.30",
        itemCode: "RICE-001",
        itemName: "Basmati Rice 5kg",
        uomCode: "KG",
        quantity: 2,
        unitPrice: 450,
        lineAmount: 900,
        discountPercentage: null,
      },
      {
        lineNumber: 2,
        hsCode: "8504.40",
        itemCode: "ACC-002",
        itemName: "Mobile Charger",
        uomCode: "PCS",
        quantity: 1,
        unitPrice: 550,
        lineAmount: 550,
        discountPercentage: 10,
      },
    ],
    subtotal: 1395,
    discountAmount: 55,
    exemptAmount: 0,
    taxableAmount: 1395,
    vatAmount: 181.35,
    total: 1576.35,
    currency: "NPR",
    qrPayload: "https://crm.ird.gov.np/v1/verify?invoice=INV-2024-000123",
    documentTitle: "Tax Invoice",
  };

  const resolvedFormat = companyInvoiceSettingsService.resolveFormat(
    previewSettings,
    demoData.buyerPan,
    demoData.documentTitle,
    demoData.total,
  );

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-12">
        <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-semibold">Invoice Design Settings</h1>
          <p className="text-sm text-muted-foreground">
            Configure dynamic IRD bill design for {companyName}
          </p>
        </div>
      </div>

      <div className="grid lg:grid-cols-3 gap-6">
        {/* Settings Form */}
        <div className="lg:col-span-2 space-y-6">
          <Card>
            <CardHeader>
              <CardTitle>IRD Bill Design Configuration</CardTitle>
            </CardHeader>
            <CardContent>
              <Form {...form}>
                <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-6">
                  <FormField
                    control={form.control}
                    name="defaultFormat"
                    render={({ field }) => (
                      <FormItem>
                        <FormLabel>Default Format</FormLabel>
                        <FormControl>
                          <div className="flex gap-2">
                            {FORMAT_OPTIONS.map((opt) => (
                              <label
                                key={opt.value}
                                className={cn(
                                  "flex items-center gap-2 rounded border px-3 py-2 text-sm font-medium transition-all",
                                  field.value === opt.value
                                    ? "bg-primary text-primary-foreground border-primary"
                                    : "bg-muted text-muted-foreground border-border hover:bg-muted/80",
                                )}
                              >
                                <input
                                  type="radio"
                                  value={opt.value}
                                  checked={field.value === opt.value}
                                  onChange={(e) => field.onChange(e.target.value as InvoiceFormat)}
                                  className="h-4 w-4 shrink-0"
                                />
                                <div>
                                  <div className="font-medium">{opt.label}</div>
                                  <div
                                    className={cn(
                                      "text-xs",
                                      field.value === opt.value
                                        ? "text-primary-foreground/80"
                                        : "text-muted-foreground",
                                    )}
                                  >
                                    {opt.description}
                                  </div>
                                </div>
                              </label>
                            ))}
                          </div>
                        </FormControl>
                        <FormMessage />
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={form.control}
                    name="layoutTemplate"
                    render={({ field }) => (
                      <FormItem>
                        <FormLabel>Layout Template</FormLabel>
                        <FormControl>
                          <div className="flex gap-2">
                            {LAYOUT_OPTIONS.map((opt) => (
                              <label
                                key={opt.value}
                                className={cn(
                                  "flex items-center gap-2 rounded border px-3 py-2 text-sm font-medium transition-all",
                                  field.value === opt.value
                                    ? "bg-primary text-primary-foreground border-primary"
                                    : "bg-muted text-muted-foreground border-border hover:bg-muted/80",
                                )}
                              >
                                <input
                                  type="radio"
                                  value={opt.value}
                                  checked={field.value === opt.value}
                                  onChange={(e) => field.onChange(e.target.value)}
                                  className="h-4 w-4 shrink-0"
                                />
                                {opt.label}
                              </label>
                            ))}
                          </div>
                        </FormControl>
                        <FormMessage />
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={form.control}
                    name="primaryColor"
                    render={({ field }) => (
                      <FormItem>
                        <FormLabel>Primary Brand Color</FormLabel>
                        <FormControl>
                          <div className="flex items-center gap-3">
                            <input
                              type="color"
                              value={field.value}
                              onChange={(e) => field.onChange(e.target.value)}
                              className="h-10 w-12 rounded cursor-pointer border-0 bg-transparent"
                            />
                            <Input {...field} className="w-24" />
                          </div>
                        </FormControl>
                        <FormMessage />
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={form.control}
                    name="logoUrl"
                    render={({ field }) => (
                      <FormItem>
                        <FormLabel>Logo URL</FormLabel>
                        <FormControl>
                          <Input
                            {...field}
                            placeholder="https://example.com/logo.png"
                            value={field.value ?? ""}
                          />
                        </FormControl>
                        <FormMessage />
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={form.control}
                    name="footerMessage"
                    render={({ field }) => (
                      <FormItem>
                        <FormLabel>Footer Message</FormLabel>
                        <FormControl>
                          <textarea
                            {...field}
                            rows={2}
                            placeholder="Thank you for your business..."
                            value={field.value ?? ""}
                            className="w-full"
                          />
                        </FormControl>
                        <FormMessage />
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={form.control}
                    name="abbreviatedLimit"
                    render={({ field }) => (
                      <FormItem>
                        <FormLabel>Abbreviated Invoice Limit (Schedule 6)</FormLabel>
                        <FormControl>
                          <Input
                            type="number"
                            {...field}
                            placeholder="10000"
                          />
                        </FormControl>
                        <p className="text-xs text-muted-foreground">
                          Schedule 6 applies only for totals at or below this limit.
                        </p>
                        <FormMessage />
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={form.control}
                    name="showQrCode"
                    render={({ field }) => (
                      <FormItem className="flex items-center justify-between rounded-lg border p-4">
                        <div className="space-y-0.5">
                          <FormLabel>Show QR Code</FormLabel>
                          <p className="text-sm text-muted-foreground">
                            Display IRD verification QR code on invoice.
                          </p>
                        </div>
                        <FormControl>
                          <Switch checked={field.value} onCheckedChange={field.onChange} />
                        </FormControl>
                      </FormItem>
                    )}
                  />

                  <FormField
                    control={form.control}
                    name="showAmountWords"
                    render={({ field }) => (
                      <FormItem className="flex items-center justify-between rounded-lg border p-4">
                        <div className="space-y-0.5">
                          <FormLabel>Show Amount in Words</FormLabel>
                          <p className="text-sm text-muted-foreground">
                            Display total amount in words (अक्षरेपी).
                          </p>
                        </div>
                        <FormControl>
                          <Switch checked={field.value} onCheckedChange={field.onChange} />
                        </FormControl>
                      </FormItem>
                    )}
                  />

                  <div className="flex items-center gap-3">
                    <Button type="submit" disabled={isLoading}>
                      {isLoading ? (
                        <>
                          <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                          Saving...
                        </>
                      ) : (
                        "Save Settings"
                      )}
                    </Button>
                  </div>
                </form>
              </Form>
            </CardContent>
          </Card>
        </div>

        {/* Live Preview */}
        <div className="lg:col-span-1 space-y-6">
          <Card>
            <CardHeader>
              <CardTitle>Live Preview</CardTitle>
            </CardHeader>
            <CardContent className="p-0">
              <div className="p-4 border border-border rounded-lg bg-background max-h-[70vh] overflow-y-auto">
                <div className="text-xs font-semibold mb-2">
                  Preview format: <span className="font-mono text-primary">{resolvedFormat}</span>
                </div>
                <InvoiceDocument
                  data={demoData}
                  format={resolvedFormat}
                  settings={previewSettings}
                  companyName={demoData.sellerName}
                  companyAddress={demoData.sellerAddress}
                  municipalityName={activeCompanyCtx.municipalityName ?? null}
                  districtName={activeCompanyCtx.districtName ?? null}
                />
              </div>
            </CardContent>
          </Card>

          <div className="text-xs text-muted-foreground space-y-2">
            <p>
              <strong>Mandatory IRD fields (locked):</strong> seller/buyer name &
              address & PAN; invoice number; BS & AD dates; item breakdown (qty,
              rate, discount, tax); amount in words; QR code; signature area.
            </p>
            <p>
              <strong>Format override rules:</strong> Credit/Debit Notes and
              invoices with buyer PAN always resolve to Schedule 5. Schedule 6
              applies only when selected and total &lt;= abbreviated limit.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
