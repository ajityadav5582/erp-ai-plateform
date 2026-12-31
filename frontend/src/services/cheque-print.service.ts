import { api } from "./api";
import { axiosInstance } from "./http-client";

export type ChequeDateFormat = "DDMMYYYY" | "BS" | "AD" | "DUAL";

export interface ChequePrintTemplate {
  id: number;
  bankName: string;
  templateName: string;
  pageWidthMm: number;
  pageHeightMm: number;
  dateFormat: ChequeDateFormat;
  dateXMm: number;
  dateYMm: number;
  payeeXMm: number;
  payeeYMm: number;
  payeeWidthMm: number;
  amountWordsLine1XMm: number;
  amountWordsLine1YMm: number;
  amountWordsLine1WidthMm: number;
  amountWordsLine2XMm: number;
  amountWordsLine2YMm: number;
  amountFiguresXMm: number;
  amountFiguresYMm: number;
  acPayeeXMm: number;
  acPayeeYMm: number;
  isDefault: boolean;
  isActive: boolean;
  updatedAt: string;
}

export interface SaveChequeTemplateRequest {
  bankName: string;
  templateName: string;
  pageWidthMm: number;
  pageHeightMm: number;
  dateFormat: ChequeDateFormat;
  dateXMm: number;
  dateYMm: number;
  payeeXMm: number;
  payeeYMm: number;
  payeeWidthMm: number;
  amountWordsLine1XMm: number;
  amountWordsLine1YMm: number;
  amountWordsLine1WidthMm: number;
  amountWordsLine2XMm: number;
  amountWordsLine2YMm: number;
  amountFiguresXMm: number;
  amountFiguresYMm: number;
  acPayeeXMm: number;
  acPayeeYMm: number;
  isDefault?: boolean;
  isActive?: boolean;
}

const BASE_URL = "/finance/cheques";

export const chequePrintApi = api.injectEndpoints({
  endpoints: (build) => ({
    getChequeTemplates: build.query<ChequePrintTemplate[], void>({
      query: () => ({
        url: `${BASE_URL}/templates`,
        method: "GET",
      }),
      providesTags: ["FinanceConfig"],
    }),

    createChequeTemplate: build.mutation<ChequePrintTemplate, SaveChequeTemplateRequest>({
      query: (data) => ({
        url: `${BASE_URL}/templates`,
        method: "POST",
        data,
      }),
      invalidatesTags: ["FinanceConfig"],
    }),

    updateChequeTemplate: build.mutation<
      ChequePrintTemplate,
      { id: number; data: SaveChequeTemplateRequest }
    >({
      query: ({ id, data }) => ({
        url: `${BASE_URL}/templates/${id}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: ["FinanceConfig"],
    }),

    setDefaultChequeTemplate: build.mutation<ChequePrintTemplate, number>({
      query: (id) => ({
        url: `${BASE_URL}/templates/${id}/default`,
        method: "POST",
      }),
      invalidatesTags: ["FinanceConfig"],
    }),
  }),
});

export const {
  useGetChequeTemplatesQuery,
  useCreateChequeTemplateMutation,
  useUpdateChequeTemplateMutation,
  useSetDefaultChequeTemplateMutation,
} = chequePrintApi;

async function fetchAndOpenPdf(
  url: string,
  params: Record<string, string | number | boolean | undefined>,
  filename: string
): Promise<void> {
  const response = await axiosInstance.get<Blob>(url, {
    params,
    responseType: "blob",
  });
  const blob = response.data;
  if (blob.type === "application/json") {
    const txt = await blob.text();
    const parsed = JSON.parse(txt);
    throw new Error(parsed.message || parsed.error || "Failed to render Cheque PDF");
  }
  const objectUrl = window.URL.createObjectURL(blob);
  const opened = window.open(objectUrl, "_blank", "noopener,noreferrer");
  if (!opened) {
    const link = document.createElement("a");
    link.href = objectUrl;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  }
  setTimeout(() => window.URL.revokeObjectURL(objectUrl), 60_000);
}

export async function openPdcChequePdf(params: {
  pdcId: number;
  templateId?: number;
  acPayee?: boolean;
  payee?: string;
}): Promise<void> {
  await fetchAndOpenPdf(
    `${BASE_URL}/pdc/${params.pdcId}/print-pdf`,
    {
      templateId: params.templateId,
      acPayee: params.acPayee ?? true,
      payee: params.payee?.trim() || undefined,
    },
    `cheque-pdc-${params.pdcId}.pdf`
  );
}

export async function openChequePreviewPdf(params: {
  templateId?: number;
  payee?: string;
  amount?: number;
  date?: string;
  acPayee?: boolean;
}): Promise<void> {
  await fetchAndOpenPdf(
    `${BASE_URL}/preview-pdf`,
    {
      templateId: params.templateId,
      payee: params.payee?.trim() || undefined,
      amount: params.amount,
      date: params.date || undefined,
      acPayee: params.acPayee ?? true,
    },
    "cheque-calibration-preview.pdf"
  );
}
