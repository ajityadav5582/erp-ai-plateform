"use client";

import { useEffect, useMemo, useState } from "react";
import { useForm, useWatch } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useAppSelector } from "@/store/hooks";
import { useIsAdmin } from "@/hooks/use-permission";
import { readActiveFiscalSelection } from "@/services/business-context";
import { getApiErrorMessage } from "@/services/error-handler";
import { toast } from "sonner";
import { Loader2, Printer } from "lucide-react";

import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Switch } from "@/components/ui/switch";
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
} from "@/components/ui/form";
import { cn } from "@/lib/utils";
import {
  companyInvoiceSettingsService,
  DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS,
  PAPER_SIZE_OPTIONS,
  type CompanyInvoiceSettings,
  type InvoiceFormat,
  type PaperSize,
} from "@/services/company-invoice-settings.service";
import { InvoiceDocument, type InvoiceDocumentData } from "@/components/invoice/InvoiceDocument";
import { CompanyStampSignatureSettings } from "@/components/companies/company-stamp-signature-settings";
import { useActiveCompanyPrintContext, formatCompanyPrintAddress } from "@/components/print/print-document-header";

const paperSizeEnum = z.enum(["A4", "A5", "THERMAL_80MM", "THERMAL_58MM"]);

const schema = z.object({
  defaultFormat: z.enum(["SCHEDULE_5", "SCHEDULE_5KHA", "SCHEDULE_6"]),
  layoutTemplate: z.enum(["BANNER_SOLID", "BANNER_GRADIENT", "MINIMAL"]),
  primaryColor: z.string().regex(/^#[0-9A-Fa-f]{6}$/, "Must be a valid hex color"),
  logoUrl: z.string().nullable().optional(),
  footerMessage: z.string().max(255, "Footer message must be 255 characters or less").nullable().optional(),
  showQrCode: z.boolean(),
  showAmountWords: z.boolean(),
  abbreviatedLimit: z.number().nonnegative("Limit must be non-negative"),
  defaultPaperSize: paperSizeEnum,
  salesPaperSize: paperSizeEnum,
  posPaperSize: paperSizeEnum,
  fuelPaperSize: paperSizeEnum,
  autoPrintPos: z.boolean(),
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
] as const;

const PREVIEW_PAPER_OPTIONS: { value: PaperSize; label: string }[] = [
  { value: "A4", label: "A4" },
  { value: "THERMAL_80MM", label: "80mm" },
  { value: "THERMAL_58MM", label: "58mm (57mm)" },
];

export default function InvoiceDesignSettingsPage() {
  const selection = readActiveFiscalSelection();
  const companyId = selection?.companyId || 0;
  const companyName = selection?.companyName || "Active Company";
  const tenantId = useAppSelector((s) => s.auth.tenantId);
  const isAdmin = useIsAdmin();
  const activeCompanyCtx = useActiveCompanyPrintContext();

  const [isFetching, setIsFetching] = useState(false);
  const [isSaving, setIsSaving] = useState(false);
  const [savedSettings, setSavedSettings] = useState<CompanyInvoiceSettings | null>(null);
  const [previewPaperSize, setPreviewPaperSize] = useState<PaperSize>("A4");

  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      defaultFormat: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.defaultFormat,
      layoutTemplate: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.layoutTemplate,
      primaryColor: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.primaryColor,
      logoUrl: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.logoUrl,
      footerMessage: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.footerMessage,
      showQrCode: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.showQrCode,
      showAmountWords: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.showAmountWords,
      abbreviatedLimit: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.abbreviatedLimit,
      defaultPaperSize: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.defaultPaperSize,
      salesPaperSize: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.salesPaperSize,
      posPaperSize: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.posPaperSize,
      fuelPaperSize: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.fuelPaperSize,
      autoPrintPos: DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.autoPrintPos,
    },
  });

  const watchedValues = useWatch({ control: form.control });

  useEffect(() => {
    if (companyId > 0 && !!tenantId) {
      setIsFetching(true);
      companyInvoiceSettingsService
        .getSettings(companyId)
        .then((settings) => {
          if (settings) {
            setSavedSettings(settings);
            const normalizedLayout =
              settings.layoutTemplate === "BANNER_GRADIENT" ||
              settings.layoutTemplate === "MINIMAL"
                ? settings.layoutTemplate
                : "BANNER_SOLID";
            form.reset({
              defaultFormat: settings.defaultFormat,
              layoutTemplate: normalizedLayout,
              primaryColor: settings.primaryColor,
              logoUrl: settings.logoUrl ?? null,
              footerMessage: settings.footerMessage ?? null,
              showQrCode: settings.showQrCode,
              showAmountWords: settings.showAmountWords,
              abbreviatedLimit: Number(settings.abbreviatedLimit),
              defaultPaperSize: settings.defaultPaperSize ?? "A4",
              salesPaperSize: settings.salesPaperSize ?? "A4",
              posPaperSize: settings.posPaperSize ?? "THERMAL_80MM",
              fuelPaperSize: settings.fuelPaperSize ?? "THERMAL_80MM",
              autoPrintPos: settings.autoPrintPos ?? false,
            });
          }
        })
        .catch((err) => {
          console.warn("Failed to load invoice settings:", getApiErrorMessage(err));
        })
        .finally(() => setIsFetching(false));
    }
  }, [companyId, tenantId, form]);

  const onSubmit = (values: FormValues) => {
    setIsSaving(true);
    companyInvoiceSettingsService
      .updateSettings(companyId, {
        ...values,
        logoUrl: values.logoUrl?.trim() ? values.logoUrl.trim() : null,
        footerMessage: values.footerMessage?.trim() ? values.footerMessage.trim() : null,
      })
      .then((saved) => {
        setSavedSettings(saved);
        toast.success("Invoice design settings saved");
      })
      .catch((err) => {
        toast.error("Failed to save settings", {
          description: getApiErrorMessage(err),
        });
      })
      .finally(() => setIsSaving(false));
  };

  const livePreviewSettings: CompanyInvoiceSettings = useMemo(
    () => ({
      id: savedSettings?.id ?? 0,
      tenantId: savedSettings?.tenantId ?? Number(tenantId ?? 0),
      companyId: savedSettings?.companyId ?? companyId,
      defaultFormat: (watchedValues.defaultFormat ?? "SCHEDULE_5") as InvoiceFormat,
      layoutTemplate: watchedValues.layoutTemplate ?? "BANNER_SOLID",
      primaryColor: watchedValues.primaryColor ?? "#1E40AF",
      logoUrl: watchedValues.logoUrl ?? null,
      footerMessage: watchedValues.footerMessage ?? null,
      showQrCode: watchedValues.showQrCode ?? true,
      showAmountWords: watchedValues.showAmountWords ?? true,
      abbreviatedLimit: Number(watchedValues.abbreviatedLimit ?? 10000),
      defaultPaperSize: (watchedValues.defaultPaperSize ?? "A4") as PaperSize,
      salesPaperSize: (watchedValues.salesPaperSize ?? "A4") as PaperSize,
      posPaperSize: (watchedValues.posPaperSize ?? "THERMAL_80MM") as PaperSize,
      fuelPaperSize: (watchedValues.fuelPaperSize ?? "THERMAL_80MM") as PaperSize,
      autoPrintPos: watchedValues.autoPrintPos ?? false,
      stampImageUrl: savedSettings?.stampImageUrl ?? null,
      signatureImageUrl: savedSettings?.signatureImageUrl ?? null,
      stampSignatureSize: savedSettings?.stampSignatureSize ?? "MEDIUM",
      stampOnInvoices: savedSettings?.stampOnInvoices ?? false,
      stampOnReceipts: savedSettings?.stampOnReceipts ?? false,
      stampOnNotes: savedSettings?.stampOnNotes ?? false,
      stampUpdatedBy: savedSettings?.stampUpdatedBy ?? null,
      stampUpdatedAt: savedSettings?.stampUpdatedAt ?? null,
      updatedAt: savedSettings?.updatedAt ?? new Date().toISOString(),
    }),
    [savedSettings, tenantId, companyId, watchedValues],
  );

  // Demo invoice data for the live preview
  const demoData: InvoiceDocumentData = {
    invoiceNumber: "INV-2024-000123",
    status: "ISSUED",
    sellerName: activeCompanyCtx.company?.companyName || companyName,
    sellerAddress:
      formatCompanyPrintAddress({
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
        lineAmount: 495,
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
    livePreviewSettings,
    demoData.buyerPan,
    demoData.documentTitle,
    demoData.total,
  );

  if (isFetching) {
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
            Configure dynamic IRD bill design and paper defaults for {companyName}
          </p>
        </div>
      </div>

      <div className="grid xl:grid-cols-12 gap-6 items-start">
        {/* Settings Form */}
        <div className="xl:col-span-7 space-y-6">
          <Form {...form}>
            <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-6">
              <Card>
                <CardHeader>
                  <CardTitle>IRD Bill Design Configuration</CardTitle>
                  <CardDescription>
                    Customize invoice format, visual branding, and IRD compliance options.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-6">
                  <FormField
                    control={form.control}
                    name="defaultFormat"
                    render={({ field }) => (
                      <FormItem>
                        <FormLabel>Default Format</FormLabel>
                        <FormControl>
                          <div className="grid sm:grid-cols-3 gap-2">
                            {FORMAT_OPTIONS.map((opt) => (
                              <label
                                key={opt.value}
                                className={cn(
                                  "flex items-start gap-2 rounded-md border px-3 py-2.5 text-sm font-medium cursor-pointer transition-all",
                                  field.value === opt.value
                                    ? "bg-primary text-primary-foreground border-primary"
                                    : "bg-muted/50 text-foreground border-border hover:bg-muted",
                                )}
                              >
                                <input
                                  type="radio"
                                  value={opt.value}
                                  checked={field.value === opt.value}
                                  onChange={(e) => field.onChange(e.target.value as InvoiceFormat)}
                                  className="h-4 w-4 mt-0.5 shrink-0"
                                />
                                <div>
                                  <div className="font-medium">{opt.label}</div>
                                  <div
                                    className={cn(
                                      "text-xs font-normal",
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
                          <div className="flex flex-wrap gap-2">
                            {LAYOUT_OPTIONS.map((opt) => (
                              <label
                                key={opt.value}
                                className={cn(
                                  "flex items-center gap-2 rounded-md border px-3 py-2 text-sm font-medium cursor-pointer transition-all",
                                  field.value === opt.value
                                    ? "bg-primary text-primary-foreground border-primary"
                                    : "bg-muted/50 text-foreground border-border hover:bg-muted",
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

                  <div className="grid sm:grid-cols-2 gap-4">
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
                                className="h-9 w-11 rounded cursor-pointer border border-input bg-transparent p-0.5"
                              />
                              <Input {...field} className="w-28 font-mono" />
                            </div>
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
                              value={field.value}
                              onChange={(e) =>
                                field.onChange(
                                  e.target.value === "" ? 0 : Number(e.target.value),
                                )
                              }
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
                  </div>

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
                            className="flex min-h-[68px] w-full rounded-md border border-input bg-transparent px-3 py-2 text-sm shadow-xs placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50"
                          />
                        </FormControl>
                        <FormMessage />
                      </FormItem>
                    )}
                  />

                  <div className="grid sm:grid-cols-2 gap-4">
                    <FormField
                      control={form.control}
                      name="showQrCode"
                      render={({ field }) => (
                        <FormItem className="flex items-center justify-between rounded-lg border p-4">
                          <div className="space-y-0.5 pr-3">
                            <FormLabel>Show QR Code</FormLabel>
                            <p className="text-xs text-muted-foreground">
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
                          <div className="space-y-0.5 pr-3">
                            <FormLabel>Show Amount in Words</FormLabel>
                            <p className="text-xs text-muted-foreground">
                              Display total amount in words (अक्षरेपी).
                            </p>
                          </div>
                          <FormControl>
                            <Switch checked={field.value} onCheckedChange={field.onChange} />
                          </FormControl>
                        </FormItem>
                      )}
                    />
                  </div>
                </CardContent>
              </Card>

              {/* Paper & Printer Defaults */}
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2">
                    <Printer className="h-4 w-4 text-primary" />
                    Paper &amp; Printer Defaults
                  </CardTitle>
                  <CardDescription>
                    Set default paper sizes per channel (A4, A5, 80mm, or 58mm/57mm thermal) and POS auto-print behavior.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-5">
                  <div className="grid sm:grid-cols-3 gap-4">
                    <FormField
                      control={form.control}
                      name="salesPaperSize"
                      render={({ field }) => (
                        <FormItem>
                          <FormLabel>Sales Paper Size</FormLabel>
                          <Select value={field.value} onValueChange={field.onChange}>
                            <FormControl>
                              <SelectTrigger>
                                <SelectValue placeholder="Select paper size" />
                              </SelectTrigger>
                            </FormControl>
                            <SelectContent>
                              {PAPER_SIZE_OPTIONS.map((opt) => (
                                <SelectItem key={opt.value} value={opt.value}>
                                  {opt.label}
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                          <FormMessage />
                        </FormItem>
                      )}
                    />

                    <FormField
                      control={form.control}
                      name="posPaperSize"
                      render={({ field }) => (
                        <FormItem>
                          <FormLabel>POS Paper Size</FormLabel>
                          <Select value={field.value} onValueChange={field.onChange}>
                            <FormControl>
                              <SelectTrigger>
                                <SelectValue placeholder="Select paper size" />
                              </SelectTrigger>
                            </FormControl>
                            <SelectContent>
                              {PAPER_SIZE_OPTIONS.map((opt) => (
                                <SelectItem key={opt.value} value={opt.value}>
                                  {opt.label}
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                          <FormMessage />
                        </FormItem>
                      )}
                    />

                    <FormField
                      control={form.control}
                      name="fuelPaperSize"
                      render={({ field }) => (
                        <FormItem>
                          <FormLabel>Fuel Paper Size</FormLabel>
                          <Select value={field.value} onValueChange={field.onChange}>
                            <FormControl>
                              <SelectTrigger>
                                <SelectValue placeholder="Select paper size" />
                              </SelectTrigger>
                            </FormControl>
                            <SelectContent>
                              {PAPER_SIZE_OPTIONS.map((opt) => (
                                <SelectItem key={opt.value} value={opt.value}>
                                  {opt.label}
                                </SelectItem>
                              ))}
                            </SelectContent>
                          </Select>
                          <FormMessage />
                        </FormItem>
                      )}
                    />
                  </div>

                  <FormField
                    control={form.control}
                    name="autoPrintPos"
                    render={({ field }) => (
                      <FormItem className="flex items-center justify-between rounded-lg border p-4">
                        <div className="space-y-0.5 pr-4">
                          <FormLabel>Auto-print POS</FormLabel>
                          <p className="text-sm text-muted-foreground">
                            Automatically trigger thermal receipt print immediately after POS checkout.
                          </p>
                        </div>
                        <FormControl>
                          <Switch checked={field.value} onCheckedChange={field.onChange} />
                        </FormControl>
                      </FormItem>
                    )}
                  />

                  <div className="flex items-center gap-3 pt-1">
                    <Button type="submit" disabled={isSaving}>
                      {isSaving ? (
                        <>
                          <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                          Saving...
                        </>
                      ) : (
                        "Save Settings"
                      )}
                    </Button>
                  </div>
                </CardContent>
              </Card>
            </form>
          </Form>

          {companyId > 0 && (
            <CompanyStampSignatureSettings
              companyId={companyId}
              companyName={companyName}
              isAdmin={isAdmin}
              initialSettings={savedSettings}
              onSettingsUpdated={setSavedSettings}
            />
          )}
        </div>

        {/* Live Preview */}
        <div className="xl:col-span-5 space-y-4">
          <Card>
            <CardHeader className="space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <CardTitle>Live Preview</CardTitle>
                <div
                  className="inline-flex items-center rounded-md border bg-muted/50 p-0.5"
                  role="group"
                  aria-label="Preview paper size"
                >
                  {PREVIEW_PAPER_OPTIONS.map((opt) => (
                    <button
                      key={opt.value}
                      type="button"
                      onClick={() => setPreviewPaperSize(opt.value)}
                      className={cn(
                        "rounded px-2.5 py-1 text-xs font-medium transition-colors",
                        previewPaperSize === opt.value
                          ? "bg-background text-foreground shadow-xs"
                          : "text-muted-foreground hover:text-foreground",
                      )}
                    >
                      {opt.label}
                    </button>
                  ))}
                </div>
              </div>
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                <span>
                  Format: <span className="font-mono font-semibold text-primary">{resolvedFormat}</span>
                </span>
                <span>
                  Paper:{" "}
                  <span className="font-mono font-semibold text-foreground">
                    {PREVIEW_PAPER_OPTIONS.find((p) => p.value === previewPaperSize)?.label ?? previewPaperSize}
                  </span>
                </span>
              </div>
            </CardHeader>
            <CardContent className="p-0">
              <div className="p-4 border-t border-border bg-muted/20 max-h-[75vh] overflow-y-auto">
                <InvoiceDocument
                  data={demoData}
                  format={resolvedFormat}
                  settings={livePreviewSettings}
                  paperSize={previewPaperSize}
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
              <strong>Mandatory IRD fields (locked):</strong> seller/buyer name &amp;
              address &amp; PAN; invoice number; BS &amp; AD dates; item breakdown (qty,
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
