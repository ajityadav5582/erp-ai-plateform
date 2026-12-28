import { api } from "./api";

export interface Company {
  id: number;
  companyCode: string;
  companyName: string;
  panNumber: string | null;
  city: string | null;
  legalName: string | null;
  website: string | null;
  address: string | null;
  phone: string;
  email: string;
  companyType: CompanyType | null;
  businessType: BusinessType | null;
  fiscalYearType: FiscalYearType | null;
  vatRegistered: boolean | null;
  vatRegistrationNumber: string | null;
  vatEffectiveFrom: string | null;
  vatEffectiveTo: string | null;
  wardNo: string | null;
  toleStreet: string | null;
  provinceId?: number | null;
  districtId?: number | null;
  localLevelId?: number | null;
  bankName?: string | null;
  bankAccountName?: string | null;
  bankAccountNumber?: string | null;
  bankBranch?: string | null;
  qrCodeUrl?: string | null;
  booksClosedUpTo?: string | null;
  booksStartDate?: string | null;
  booksLockDate?: string | null;
  exciseEnabled?: boolean | null;
  exciseLicenseNo?: string | null;
  stockValuationMethod?: StockValuationMethod | null;
  stockValuationLockedFyId?: number | null;
  enabledModules?: string[];
  status: "ACTIVE" | "INACTIVE";
}

export type CompanyType =
  | "PRIVATE_LIMITED"
  | "PUBLIC_LIMITED"
  | "SOLE_PROPRIETORSHIP"
  | "NGO_INGO"
  | "TRUST"
  | "COOPERATIVE"
  | "GOVERNMENT_ENTITY";

export type BusinessType =
  | "RESTAURANT"
  | "PETROL_PUMP"
  | "RETAIL"
  | "WHOLESALE_TRADING"
  | "MANUFACTURING"
  | "SERVICES"
  | "CAFE"
  | "HOTEL"
  | "SWEETS_RETAIL"
  | "GENERAL_RETAIL"
  | "GROCERY"
  | "HARDWARE"
  | "SANITARY"
  | "PHARMACY"
  | "CLOTHING"
  | "OTHER";

export interface BusinessTypeOption {
  value: BusinessType;
  label: string;
  group: "Hospitality & Food" | "Fuel & Energy" | "Retail & Wholesale" | "Production & Healthcare" | "Services & Other";
  description: string;
}

export const BUSINESS_TYPE_OPTIONS: readonly BusinessTypeOption[] = [
  {
    value: "RESTAURANT",
    label: "Restaurant",
    group: "Hospitality & Food",
    description: "Table floor view, KOT/KDS kitchen display, recipe BOM, kitchen wastage & batch prep.",
  },
  {
    value: "CAFE",
    label: "Cafe",
    group: "Hospitality & Food",
    description: "Counter & table service, KOT tickets, beverages, modifiers & daily prep batches.",
  },
  {
    value: "HOTEL",
    label: "Hotel",
    group: "Hospitality & Food",
    description: "Room charges, dining outlets, KOT/KDS operations & hospitality ledger billing.",
  },
  {
    value: "SWEETS_RETAIL",
    label: "Sweets Retail",
    group: "Hospitality & Food",
    description: "Batch production, shelf-life tracking & counter POS weighing or packaged sales.",
  },
  {
    value: "PETROL_PUMP",
    label: "Petrol Pump / Fuel Station",
    group: "Fuel & Energy",
    description: "Fuel dispenser nozzles, underground tank dip readings, meter shifts & credit fleet billing.",
  },
  {
    value: "RETAIL",
    label: "Retail",
    group: "Retail & Wholesale",
    description: "Fast barcode counter POS, variants, promotions & multi-branch stock management.",
  },
  {
    value: "WHOLESALE_TRADING",
    label: "Wholesale & Trading",
    group: "Retail & Wholesale",
    description: "B2B sales orders, quotations, batch/credit-limit controls, challans & VAT billing.",
  },
  {
    value: "GENERAL_RETAIL",
    label: "General Retail",
    group: "Retail & Wholesale",
    description: "Standard counter POS billing, barcode scanning & everyday multi-category retail.",
  },
  {
    value: "GROCERY",
    label: "Grocery / Supermarket",
    group: "Retail & Wholesale",
    description: "Fast checkout scanning, expiry/batch tracking & high-volume replenishment.",
  },
  {
    value: "HARDWARE",
    label: "Hardware",
    group: "Retail & Wholesale",
    description: "Unit conversions, bulk & piece sales, contractor credit accounts & warehouse transfers.",
  },
  {
    value: "SANITARY",
    label: "Sanitary",
    group: "Retail & Wholesale",
    description: "Variant/SKU catalogue, showroom quotations & contractor VAT invoicing.",
  },
  {
    value: "CLOTHING",
    label: "Clothing & Apparel",
    group: "Retail & Wholesale",
    description: "Size/color variants, barcode tags & seasonal multi-branch inventory.",
  },
  {
    value: "MANUFACTURING",
    label: "Manufacturing",
    group: "Production & Healthcare",
    description: "Raw-material procurement, production BOM, batch tracking & finished-goods costing.",
  },
  {
    value: "PHARMACY",
    label: "Pharmacy",
    group: "Production & Healthcare",
    description: "Mandatory batch/expiry tracking, FEFO stock control & retail counter POS.",
  },
  {
    value: "SERVICES",
    label: "Services",
    group: "Services & Other",
    description: "Non-inventory service billing, TDS handling, recurring invoices & project receivables.",
  },
  {
    value: "OTHER",
    label: "Other",
    group: "Services & Other",
    description: "General double-entry accounting, IRD VAT/e-TDS compliance & standard inventory.",
  },
];

export const BUSINESS_TYPE_GROUP_ORDER: readonly BusinessTypeOption["group"][] = [
  "Hospitality & Food",
  "Fuel & Energy",
  "Retail & Wholesale",
  "Production & Healthcare",
  "Services & Other",
];

export function getBusinessTypeOption(
  businessType: BusinessType | string | null | undefined
): BusinessTypeOption | undefined {
  if (!businessType) return undefined;
  return BUSINESS_TYPE_OPTIONS.find((opt) => opt.value === businessType);
}

export type FiscalYearType = "NEPALI_BS" | "ENGLISH_AD";
export type StockValuationMethod = "WEIGHTED_AVERAGE" | "FIFO";

export interface CreateCompanyRequest {
  companyName: string;
  panNumber: string;
  city: string;
  phone: string;
  email: string;
  companyType: CompanyType;
  businessType: BusinessType;
  fiscalYearType: FiscalYearType;
  vatRegistered: boolean;
  vatRegistrationNumber?: string;
  vatEffectiveFrom?: string;
  vatEffectiveTo?: string;
  address?: string;
  wardNo?: string;
  toleStreet?: string;
  provinceId?: number;
  districtId?: number;
  localLevelId?: number;
  bankName?: string;
  bankAccountName?: string;
  bankAccountNumber?: string;
  bankBranch?: string;
  qrCodeUrl?: string;
  booksStartDate?: string;
  booksLockDate?: string;
  clearBooksStartDate?: boolean;
  clearBooksLockDate?: boolean;
  exciseEnabled?: boolean;
  exciseLicenseNo?: string;
  stockValuationMethod?: StockValuationMethod;
}

export interface UpdateCompanyRequest {
  companyName?: string;
  panNumber?: string;
  city?: string;
  phone?: string;
  email?: string;
  legalName?: string;
  website?: string;
  address?: string;
  wardNo?: string;
  toleStreet?: string;
  provinceId?: number;
  districtId?: number;
  localLevelId?: number;
  companyType?: CompanyType;
  businessType?: BusinessType;
  fiscalYearType?: FiscalYearType;
  vatRegistered?: boolean;
  vatRegistrationNumber?: string;
  vatEffectiveFrom?: string;
  vatEffectiveTo?: string;
  bankName?: string;
  bankAccountName?: string;
  bankAccountNumber?: string;
  bankBranch?: string;
  qrCodeUrl?: string;
  booksStartDate?: string;
  booksLockDate?: string;
  clearBooksStartDate?: boolean;
  clearBooksLockDate?: boolean;
  exciseEnabled?: boolean;
  exciseLicenseNo?: string;
  stockValuationMethod?: StockValuationMethod;
}

export interface CompanyFiscalYear {
  id: number;
  companyId: number;
  masterFiscalYearId: number | null;
  name: string;
  code: string;
  startDateBs: string | null;
  endDateBs: string | null;
  startDateAd: string | null;
  endDateAd: string | null;
  calendarType: FiscalYearType;
  active: boolean;
  locked?: boolean;
  lockedAt?: string | null;
  lockedBy?: string | null;
}

export interface MasterFiscalYear {
  id: number;
  name: string;
  code: string;
  startDateBs: string;
  endDateBs: string;
  startDateAd: string;
  endDateAd: string;
  displayOrder: number;
}

export interface CreateCompanyFiscalYearRequest {
  masterFiscalYearId: number;
  name: string;
  startDateBs: string;
  endDateBs: string;
  startDateAd: string;
  endDateAd: string;
  calendarType: FiscalYearType;
}

export const companyApi = api.injectEndpoints({
  endpoints: (build) => ({
    getCompanies: build.query<Company[], void>({
      query: () => ({ url: "/identity/companies", method: "GET" }),
      providesTags: ["Company"],
    }),
    getCurrentCompany: build.query<Company, void>({
      query: () => ({ url: "/identity/companies/current", method: "GET" }),
      providesTags: ["Company"],
    }),
    getCompany: build.query<Company, number>({
      query: (id) => ({ url: `/identity/companies/${id}`, method: "GET" }),
      providesTags: (_result, _error, id) => [{ type: "Company", id }],
    }),
    createCompany: build.mutation<Company, CreateCompanyRequest>({
      query: (data) => ({ url: "/identity/companies", method: "POST", data }),
      invalidatesTags: ["Company"],
    }),
    updateCompany: build.mutation<Company, { id: number; data: UpdateCompanyRequest }>({
      query: ({ id, data }) => ({ url: `/identity/companies/${id}`, method: "PUT", data }),
      invalidatesTags: ["Company"],
    }),
    getMasterFiscalYears: build.query<MasterFiscalYear[], void>({
      query: () => ({ url: "/identity/master-fiscal-years", method: "GET" }),
    }),
    getCompanyFiscalYears: build.query<CompanyFiscalYear[], number>({
      query: (companyId) => ({ url: `/identity/companies/${companyId}/fiscal-years`, method: "GET" }),
      providesTags: (_result, _error, companyId) => [{ type: "CompanyFiscalYear", id: companyId }],
    }),
    createCompanyFiscalYear: build.mutation<CompanyFiscalYear, { companyId: number; data: CreateCompanyFiscalYearRequest }>({
      query: ({ companyId, data }) => ({ url: `/identity/companies/${companyId}/fiscal-years`, method: "POST", data }),
      invalidatesTags: (_result, _error, { companyId }) => [{ type: "CompanyFiscalYear", id: companyId }],
    }),
    activateCompanyFiscalYear: build.mutation<CompanyFiscalYear, { companyId: number; fiscalYearId: number }>({
      query: ({ companyId, fiscalYearId }) => ({ url: `/identity/companies/${companyId}/fiscal-years/${fiscalYearId}/activate`, method: "PUT" }),
      invalidatesTags: (_result, _error, { companyId }) => [{ type: "CompanyFiscalYear", id: companyId }],
    }),
    lockCompanyFiscalYear: build.mutation<CompanyFiscalYear, { companyId: number; fiscalYearId: number }>({
      query: ({ companyId, fiscalYearId }) => ({ url: `/identity/companies/${companyId}/fiscal-years/${fiscalYearId}/lock`, method: "PUT" }),
      invalidatesTags: (_result, _error, { companyId }) => [{ type: "CompanyFiscalYear", id: companyId }],
    }),
    unlockCompanyFiscalYear: build.mutation<CompanyFiscalYear, { companyId: number; fiscalYearId: number }>({
      query: ({ companyId, fiscalYearId }) => ({ url: `/identity/companies/${companyId}/fiscal-years/${fiscalYearId}/unlock`, method: "PUT" }),
      invalidatesTags: (_result, _error, { companyId }) => [{ type: "CompanyFiscalYear", id: companyId }],
    }),
  }),
});

export const {
  useGetCompaniesQuery,
  useGetCurrentCompanyQuery,
  useGetCompanyQuery,
  useCreateCompanyMutation,
  useUpdateCompanyMutation,
  useGetMasterFiscalYearsQuery,
  useGetCompanyFiscalYearsQuery,
  useLazyGetCompanyFiscalYearsQuery,
  useCreateCompanyFiscalYearMutation,
  useActivateCompanyFiscalYearMutation,
  useLockCompanyFiscalYearMutation,
  useUnlockCompanyFiscalYearMutation,
} = companyApi;
