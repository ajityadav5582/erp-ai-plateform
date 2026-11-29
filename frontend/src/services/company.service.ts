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
  | "CAFE"
  | "HOTEL"
  | "SWEETS_RETAIL"
  | "GENERAL_RETAIL"
  | "GROCERY"
  | "HARDWARE"
  | "SANITARY"
  | "PHARMACY"
  | "CLOTHING"
  | "SERVICES"
  | "OTHER";

export type FiscalYearType = "NEPALI_BS" | "ENGLISH_AD";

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
