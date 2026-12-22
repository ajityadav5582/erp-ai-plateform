import { axiosInstance } from "./http-client";

export type InvoiceFormat = "SCHEDULE_5" | "SCHEDULE_5KHA" | "SCHEDULE_6";

export interface CompanyInvoiceSettings {
  id: number;
  tenantId: number;
  companyId: number;
  defaultFormat: InvoiceFormat;
  layoutTemplate: string;
  primaryColor: string;
  logoUrl: string | null;
  footerMessage: string | null;
  showQrCode: boolean;
  showAmountWords: boolean;
  abbreviatedLimit: number;
  updatedAt: string;
}

export interface UpdateCompanyInvoiceSettingsRequest {
  defaultFormat?: InvoiceFormat;
  layoutTemplate?: string;
  primaryColor?: string;
  logoUrl?: string | null;
  footerMessage?: string | null;
  showQrCode?: boolean;
  showAmountWords?: boolean;
  abbreviatedLimit?: number;
}

const BASE_URL = "/api/v1/identity/company-invoice-settings";

export const companyInvoiceSettingsService = {
  async getSettings(_companyId: number): Promise<CompanyInvoiceSettings | null> {
    try {
      const res = await axiosInstance.get<CompanyInvoiceSettings>(BASE_URL);
      return res.data;
    } catch (e: unknown) {
      const err = e as { response?: { status?: number } };
      if (err?.response?.status === 404) return null;
      throw e;
    }
  },

  async updateSettings(_companyId: number, payload: UpdateCompanyInvoiceSettingsRequest): Promise<CompanyInvoiceSettings> {
    const res = await axiosInstance.put<CompanyInvoiceSettings>(BASE_URL, payload);
    return res.data;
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
