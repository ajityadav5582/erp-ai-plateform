import { axiosInstance } from "./http-client";

export type InvoiceFormat = "SCHEDULE_5" | "SCHEDULE_5KHA" | "SCHEDULE_6";
export type PaperSize = "A4" | "A5" | "THERMAL_80MM" | "THERMAL_58MM";
export type LayoutTemplate = "BANNER_SOLID" | "BANNER_GRADIENT" | "MINIMAL";

export interface CompanyInvoiceSettings {
  id: number;
  tenantId: number;
  companyId: number;
  defaultFormat: InvoiceFormat;
  layoutTemplate: LayoutTemplate | string;
  primaryColor: string;
  logoUrl: string | null;
  footerMessage: string | null;
  showQrCode: boolean;
  showAmountWords: boolean;
  abbreviatedLimit: number;
  defaultPaperSize: PaperSize;
  salesPaperSize: PaperSize;
  posPaperSize: PaperSize;
  fuelPaperSize: PaperSize;
  autoPrintPos: boolean;
  updatedAt: string;
}

export interface UpdateCompanyInvoiceSettingsRequest {
  defaultFormat?: InvoiceFormat;
  layoutTemplate?: LayoutTemplate | string;
  primaryColor?: string;
  logoUrl?: string | null;
  footerMessage?: string | null;
  showQrCode?: boolean;
  showAmountWords?: boolean;
  abbreviatedLimit?: number;
  defaultPaperSize?: PaperSize;
  salesPaperSize?: PaperSize;
  posPaperSize?: PaperSize;
  fuelPaperSize?: PaperSize;
  autoPrintPos?: boolean;
}

export const PAPER_SIZE_OPTIONS: {
  value: PaperSize;
  label: string;
  shortLabel: string;
  description: string;
}[] = [
  {
    value: "A4",
    label: "A4 (210 × 297 mm)",
    shortLabel: "A4",
    description: "Standard full-page laser/inkjet tax invoice",
  },
  {
    value: "A5",
    label: "A5 (148 × 210 mm)",
    shortLabel: "A5",
    description: "Compact half-page office invoice",
  },
  {
    value: "THERMAL_80MM",
    label: "80mm Thermal Roll",
    shortLabel: "80mm",
    description: "Standard 3-inch POS & fuel thermal printer",
  },
  {
    value: "THERMAL_58MM",
    label: "58mm Thermal Roll (57mm compatible)",
    shortLabel: "58mm",
    description: "Compact 2-inch Bluetooth & handheld thermal printer",
  },
];

export const DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS = {
  defaultFormat: "SCHEDULE_5" as InvoiceFormat,
  layoutTemplate: "BANNER_SOLID" as LayoutTemplate,
  primaryColor: "#1E40AF",
  logoUrl: null as string | null,
  footerMessage: null as string | null,
  showQrCode: true,
  showAmountWords: true,
  abbreviatedLimit: 10000,
  defaultPaperSize: "A4" as PaperSize,
  salesPaperSize: "A4" as PaperSize,
  posPaperSize: "THERMAL_80MM" as PaperSize,
  fuelPaperSize: "THERMAL_80MM" as PaperSize,
  autoPrintPos: false,
};

function withSafeDefaults(data: CompanyInvoiceSettings): CompanyInvoiceSettings {
  return {
    ...data,
    defaultFormat: data.defaultFormat ?? DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.defaultFormat,
    layoutTemplate: data.layoutTemplate || DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.layoutTemplate,
    primaryColor: data.primaryColor || DEFAULT_COMPANY_INVOICE_SETTINGS_FIELDS.primaryColor,
    showQrCode: data.showQrCode ?? true,
    showAmountWords: data.showAmountWords ?? true,
    abbreviatedLimit: Number(data.abbreviatedLimit ?? 10000),
    defaultPaperSize: data.defaultPaperSize ?? "A4",
    salesPaperSize: data.salesPaperSize ?? "A4",
    posPaperSize: data.posPaperSize ?? "THERMAL_80MM",
    fuelPaperSize: data.fuelPaperSize ?? "THERMAL_80MM",
    autoPrintPos: data.autoPrintPos ?? false,
  };
}

const BASE_URL = "/identity/company-invoice-settings";

export const companyInvoiceSettingsService = {
  async getSettings(_companyId: number): Promise<CompanyInvoiceSettings | null> {
    try {
      const res = await axiosInstance.get<CompanyInvoiceSettings>(BASE_URL);
      return withSafeDefaults(res.data);
    } catch (e: unknown) {
      const err = e as { response?: { status?: number } };
      if (err?.response?.status === 404) return null;
      throw e;
    }
  },

  async updateSettings(_companyId: number, payload: UpdateCompanyInvoiceSettingsRequest): Promise<CompanyInvoiceSettings> {
    const res = await axiosInstance.put<CompanyInvoiceSettings>(BASE_URL, payload);
    return withSafeDefaults(res.data);
  },

  /**
   * Resolve the effective invoice format applying Nepal IRD override rules.
   * Mirrors CompanyInvoiceSettingsServiceImpl.resolveFormat.
   */
  resolveFormat(
    settings: CompanyInvoiceSettings | null,
    buyerPan: string | null,
    documentType: string,
    totalAmount: number | null,
  ): InvoiceFormat {
    const docType = (documentType ?? "").toUpperCase();
    const hasBuyerPan = buyerPan != null && buyerPan.trim() !== "";
    const isCreditOrDebitNote = docType.includes("CREDIT") || docType.includes("DEBIT");

    if (isCreditOrDebitNote || hasBuyerPan) {
      return "SCHEDULE_5";
    }

    const defaultFormat = settings?.defaultFormat ?? "SCHEDULE_5";

    if (defaultFormat === "SCHEDULE_6") {
      const limit = settings?.abbreviatedLimit ?? 10000;
      if (totalAmount != null && totalAmount <= limit) {
        return "SCHEDULE_6";
      }
    }

    return defaultFormat;
  },
};
