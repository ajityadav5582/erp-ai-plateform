import { api } from "./api";
import { downloadBackendExport } from "@/lib/export-utils";

export type PayCycle = "MONTHLY" | "WEEKLY" | "BIWEEKLY" | "DAILY_WAGE";
export type AttendanceMode = "MANUAL_SUMMARY" | "DAILY_LOG" | "BIOMETRIC_IMPORT";
export type PayrollRoundingMode = "NEAREST_RUPEE" | "TWO_DECIMALS";
export type ComponentType = "EARNING" | "DEDUCTION";
export type CalculationType = "FIXED" | "PERCENT_OF_BASIC" | "PERCENT_OF_GROSS";
export type EmploymentType = "FULL_TIME" | "PART_TIME" | "CONTRACT" | "DAILY_WAGE";
export type EmployeeStatus = "ACTIVE" | "ON_LEAVE" | "RESIGNED" | "TERMINATED";
export type MaritalStatus = "SINGLE" | "MARRIED";
export type Gender = "MALE" | "FEMALE" | "OTHER";
export type RemoteAreaCategory = "NONE" | "A" | "B" | "C" | "D" | "E";
export type PayrollLoanType = "ADVANCE" | "LOAN";
export type PayrollLoanStatus = "REQUESTED" | "APPROVED" | "DISBURSED" | "CLOSED" | "CANCELLED";
export type LoanInstallmentStatus = "PENDING" | "DEDUCTED" | "SKIPPED" | "PAID_DIRECT";
export type PayrollRunStatus = "DRAFT" | "CALCULATED" | "APPROVED" | "DISBURSED" | "CANCELLED";
export type PayrollItemPaymentStatus = "PENDING" | "ON_HOLD" | "PAID";

export interface PayrollConfigDto {
  id: number | null;
  branchId: number | null;
  payCycle: PayCycle;
  attendanceMode: AttendanceMode;
  enableSsf: boolean;
  ssfEmployeeRate: number;
  ssfEmployerRate: number;
  autoWaiveSstForSsf: boolean;
  enableEpf: boolean;
  epfEmployeeRate: number;
  epfEmployerRate: number;
  enableCit: boolean;
  standardWorkingDays: number;
  overtimeMultiplier: number;
  roundingMode: PayrollRoundingMode;
  salaryExpenseAccountId: number | null;
  employerSsfExpenseAccountId: number | null;
  salaryPayableAccountId: number | null;
  ssfPayableAccountId: number | null;
  tdsPayableAccountId: number | null;
  epfPayableAccountId: number | null;
  citPayableAccountId: number | null;
  advanceReceivableAccountId: number | null;
  defaultPaymentAccountId: number | null;
  companyDefault: boolean;
}

export interface UpsertPayrollConfigRequest {
  branchId?: number | null;
  payCycle: PayCycle;
  attendanceMode: AttendanceMode;
  enableSsf: boolean;
  ssfEmployeeRate: number;
  ssfEmployerRate: number;
  autoWaiveSstForSsf: boolean;
  enableEpf: boolean;
  epfEmployeeRate: number;
  epfEmployerRate: number;
  enableCit: boolean;
  standardWorkingDays: number;
  overtimeMultiplier: number;
  roundingMode: PayrollRoundingMode;
  salaryExpenseAccountId?: number | null;
  employerSsfExpenseAccountId?: number | null;
  salaryPayableAccountId?: number | null;
  ssfPayableAccountId?: number | null;
  tdsPayableAccountId?: number | null;
  epfPayableAccountId?: number | null;
  citPayableAccountId?: number | null;
  advanceReceivableAccountId?: number | null;
  defaultPaymentAccountId?: number | null;
}

export interface PayrollComponentDto {
  id: number;
  code: string;
  name: string;
  componentType: ComponentType;
  calculationType: CalculationType;
  defaultValue: number;
  taxable: boolean;
  ssfBase: boolean;
  showOnPayslip: boolean;
  glAccountId: number | null;
  active: boolean;
}

export interface SavePayrollComponentRequest {
  code: string;
  name: string;
  componentType: ComponentType;
  calculationType: CalculationType;
  defaultValue: number;
  taxable: boolean;
  ssfBase: boolean;
  showOnPayslip: boolean;
  glAccountId?: number | null;
  active?: boolean;
}

export interface SalaryStructureLineDto {
  id: number;
  componentId: number;
  componentCode: string;
  componentName: string;
  componentType: ComponentType;
  calculationType: CalculationType;
  value: number;
  taxable: boolean;
  ssfBase: boolean;
  sortOrder: number;
}

export interface SalaryStructureDto {
  id: number;
  code: string;
  name: string;
  description?: string | null;
  active: boolean;
  lines: SalaryStructureLineDto[];
}

export interface SaveSalaryStructureLineRequest {
  componentId: number;
  overrideCalculationType?: CalculationType | null;
  overrideValue?: number | null;
  sortOrder: number;
}

export interface SaveSalaryStructureRequest {
  code: string;
  name: string;
  description?: string | null;
  active?: boolean;
  lines: SaveSalaryStructureLineRequest[];
}

export interface PayrollTaxSlabDto {
  id: number;
  systemDefault: boolean;
  fiscalYearLabel: string;
  maritalStatus: string;
  minAmount: number;
  maxAmount: number | null;
  taxRate: number;
  sstBand: boolean;
  sortOrder: number;
}

export interface SaveTaxSlabRequest {
  minAmount: number;
  maxAmount: number | null;
  taxRate: number;
  sstBand: boolean;
  sortOrder: number;
}

export interface ReplaceTaxSlabsRequest {
  fiscalYearLabel: string;
  maritalStatus: string;
  fiscalYearId?: number | null;
  slabs: SaveTaxSlabRequest[];
}

export interface EmployeeDto {
  id: number;
  branchId: number | null;
  userId: number | null;
  employeeCode: string;
  fullName: string;
  panNo?: string | null;
  ssfNo?: string | null;
  epfNo?: string | null;
  citNo?: string | null;
  maritalStatus: MaritalStatus;
  gender: Gender;
  disabled: boolean;
  remoteAreaCategory: RemoteAreaCategory;
  employmentType: EmploymentType;
  department?: string | null;
  designation?: string | null;
  bankName?: string | null;
  bankAccountNo?: string | null;
  joinDate: string;
  joinDateNp?: string | null;
  exitDate?: string | null;
  exitDateNp?: string | null;
  status: EmployeeStatus;
  salaryStructureId: number | null;
  baseMonthlySalary: number;
}

export interface CreateEmployeeRequest {
  branchId?: number | null;
  userId?: number | null;
  employeeCode: string;
  fullName: string;
  panNo?: string | null;
  ssfNo?: string | null;
  epfNo?: string | null;
  citNo?: string | null;
  maritalStatus?: MaritalStatus;
  gender?: Gender;
  disabled?: boolean;
  remoteAreaCategory?: RemoteAreaCategory;
  employmentType?: EmploymentType;
  department?: string | null;
  designation?: string | null;
  bankName?: string | null;
  bankAccountNo?: string | null;
  joinDate: string;
  salaryStructureId?: number | null;
  baseMonthlySalary: number;
}

export interface UpdateEmployeeRequest {
  branchId?: number | null;
  userId?: number | null;
  fullName: string;
  panNo?: string | null;
  ssfNo?: string | null;
  epfNo?: string | null;
  citNo?: string | null;
  maritalStatus?: MaritalStatus;
  gender?: Gender;
  disabled?: boolean;
  remoteAreaCategory?: RemoteAreaCategory;
  employmentType?: EmploymentType;
  department?: string | null;
  designation?: string | null;
  bankName?: string | null;
  bankAccountNo?: string | null;
  joinDate: string;
  exitDate?: string | null;
  salaryStructureId?: number | null;
  baseMonthlySalary: number;
}

export interface AttendanceSummaryDto {
  id: number;
  branchId: number | null;
  employeeId: number;
  employeeCode?: string | null;
  employeeName?: string | null;
  fiscalYearId?: number | null;
  bsYear: number;
  bsMonth: number;
  presentDays: number;
  paidLeaveDays: number;
  unpaidLeaveDays: number;
  overtimeHours: number;
}

export interface UpsertAttendanceSummaryRequest {
  branchId?: number | null;
  employeeId: number;
  fiscalYearId?: number | null;
  bsYear: number;
  bsMonth: number;
  presentDays: number;
  paidLeaveDays: number;
  unpaidLeaveDays: number;
  overtimeHours: number;
}

export interface AttendanceCsvImportResponse {
  processedCount: number;
  summaries: AttendanceSummaryDto[];
}

export interface PayrollLoanInstallmentDto {
  id: number;
  loanId: number;
  installmentNo: number;
  dueBsYear: number;
  dueBsMonth: number;
  principalPart: number;
  interestPart: number;
  totalEmi: number;
  status: LoanInstallmentStatus;
  payrollRunItemId?: number | null;
  skipReason?: string | null;
}

export interface PayrollLoanDto {
  id: number;
  branchId: number | null;
  employeeId: number;
  employeeCode?: string | null;
  employeeName?: string | null;
  loanType: PayrollLoanType;
  principalAmount: number;
  interestRate: number;
  installmentCount: number;
  monthlyEmi: number;
  outstandingBalance: number;
  disbursedDate?: string | null;
  disbursedDateNp?: string | null;
  status: PayrollLoanStatus;
  sourceReference?: string | null;
  installments: PayrollLoanInstallmentDto[];
}

export interface RequestLoanCommand {
  branchId?: number | null;
  employeeId: number;
  loanType: PayrollLoanType;
  principalAmount: number;
  interestRate: number;
  installmentCount: number;
}

export interface DisburseLoanRequest {
  disbursementDate?: string;
  paymentAccountId?: number | null;
  startBsYear: number;
  startBsMonth: number;
}

export interface PayrollRunItemLineDto {
  id: number;
  componentCode: string;
  componentName: string;
  componentType: ComponentType;
  amount: number;
}

export interface PayrollRunItemDto {
  id: number;
  branchId: number | null;
  payrollRunId: number;
  employeeId: number;
  employeeCode?: string | null;
  employeeName?: string | null;
  grossPay: number;
  ssfEmployee: number;
  ssfEmployer: number;
  epfEmployee: number;
  epfEmployer: number;
  citDeduction: number;
  taxableAnnualIncome: number;
  monthlyTds: number;
  monthlySst: number;
  loanDeduction: number;
  unpaidLeaveDeduction: number;
  overtimePay: number;
  netPay: number;
  paymentStatus: PayrollItemPaymentStatus;
  paymentMethod?: string | null;
  paidAt?: string | null;
  lines: PayrollRunItemLineDto[];
}

export interface PayrollRunDto {
  id: number;
  branchId: number | null;
  fiscalYearId?: number | null;
  bsYear: number;
  bsMonth: number;
  runNumber: string;
  status: PayrollRunStatus;
  totalGross: number;
  totalDeductions: number;
  totalEmployerSsf: number;
  totalTds: number;
  totalNet: number;
  accrualJvRef?: string | null;
  disbursementJvRef?: string | null;
  approvedBy?: string | null;
  approvedAt?: string | null;
  approvedDateNp?: string | null;
  disbursedBy?: string | null;
  disbursedAt?: string | null;
  disbursedDateNp?: string | null;
}

export interface CreatePayrollRunRequest {
  branchId?: number | null;
  fiscalYearId?: number | null;
  bsYear: number;
  bsMonth: number;
}

export interface DisbursePayrollRunRequest {
  paymentAccountId?: number | null;
  paymentReference?: string | null;
  paymentMethod?: string | null;
  disbursementDate?: string | null;
  holdEmployeeIds?: number[];
}

export const hrApi = api.injectEndpoints({
  endpoints: (build) => ({
    // Config & Rules
    getPayrollConfig: build.query<PayrollConfigDto, { branchId?: number | null } | void>({
      query: (params) => ({
        url: "/hr/config",
        method: "GET",
        params: params && params.branchId ? { branchId: params.branchId } : {},
      }),
      providesTags: ["HR"],
    }),

    upsertPayrollConfig: build.mutation<PayrollConfigDto, UpsertPayrollConfigRequest>({
      query: (data) => ({
        url: "/hr/config",
        method: "PUT",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    getComponents: build.query<PayrollComponentDto[], void>({
      query: () => ({
        url: "/hr/components",
        method: "GET",
      }),
      providesTags: ["HR"],
    }),

    createComponent: build.mutation<PayrollComponentDto, SavePayrollComponentRequest>({
      query: (data) => ({
        url: "/hr/components",
        method: "POST",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    updateComponent: build.mutation<
      PayrollComponentDto,
      { id: number; data: SavePayrollComponentRequest }
    >({
      query: ({ id, data }) => ({
        url: `/hr/components/${id}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    getStructures: build.query<SalaryStructureDto[], void>({
      query: () => ({
        url: "/hr/structures",
        method: "GET",
      }),
      providesTags: ["HR"],
    }),

    createStructure: build.mutation<SalaryStructureDto, SaveSalaryStructureRequest>({
      query: (data) => ({
        url: "/hr/structures",
        method: "POST",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    updateStructure: build.mutation<
      SalaryStructureDto,
      { id: number; data: SaveSalaryStructureRequest }
    >({
      query: ({ id, data }) => ({
        url: `/hr/structures/${id}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    getTaxSlabs: build.query<
      PayrollTaxSlabDto[],
      { fiscalYearLabel?: string; maritalStatus?: string } | void
    >({
      query: (params) => ({
        url: "/hr/tax-slabs",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["HR"],
    }),

    upsertTaxSlabs: build.mutation<PayrollTaxSlabDto[], ReplaceTaxSlabsRequest>({
      query: (data) => ({
        url: "/hr/tax-slabs",
        method: "PUT",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    // Employees
    getEmployees: build.query<
      EmployeeDto[],
      {
        branchId?: number | null;
        department?: string;
        status?: EmployeeStatus;
        search?: string;
      } | void
    >({
      query: (params) => ({
        url: "/hr/employees",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["HR"],
    }),

    getEmployee: build.query<EmployeeDto, number>({
      query: (id) => ({
        url: `/hr/employees/${id}`,
        method: "GET",
      }),
      providesTags: ["HR"],
    }),

    createEmployee: build.mutation<EmployeeDto, CreateEmployeeRequest>({
      query: (data) => ({
        url: "/hr/employees",
        method: "POST",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    updateEmployee: build.mutation<
      EmployeeDto,
      { id: number; data: UpdateEmployeeRequest }
    >({
      query: ({ id, data }) => ({
        url: `/hr/employees/${id}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    updateEmployeeStatus: build.mutation<
      EmployeeDto,
      { id: number; status: EmployeeStatus; exitDate?: string | null }
    >({
      query: ({ id, status, exitDate }) => ({
        url: `/hr/employees/${id}/status`,
        method: "PATCH",
        data: { status, exitDate: exitDate ?? null },
      }),
      invalidatesTags: ["HR"],
    }),

    // Attendance
    getAttendanceSummaries: build.query<
      AttendanceSummaryDto[],
      { bsYear: number; bsMonth: number; branchId?: number | null }
    >({
      query: (params) => ({
        url: "/hr/attendance-summaries",
        method: "GET",
        params,
      }),
      providesTags: ["HR"],
    }),

    upsertAttendanceSummary: build.mutation<
      AttendanceSummaryDto,
      UpsertAttendanceSummaryRequest
    >({
      query: (data) => ({
        url: "/hr/attendance-summaries",
        method: "PUT",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    importAttendanceCsv: build.mutation<
      AttendanceCsvImportResponse,
      { bsYear: number; bsMonth: number; branchId?: number | null; csvContent: string }
    >({
      query: ({ bsYear, bsMonth, branchId, csvContent }) => ({
        url: "/hr/attendance-summaries/import-csv",
        method: "POST",
        params: {
          bsYear,
          bsMonth,
          ...(branchId ? { branchId } : {}),
        },
        headers: { "Content-Type": "text/plain" },
        data: csvContent,
      }),
      invalidatesTags: ["HR"],
    }),

    // Loans / Advances
    getLoans: build.query<
      PayrollLoanDto[],
      { branchId?: number | null; employeeId?: number | null; status?: PayrollLoanStatus } | void
    >({
      query: (params) => ({
        url: "/hr/loans",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["HR"],
    }),

    requestLoan: build.mutation<PayrollLoanDto, RequestLoanCommand>({
      query: (data) => ({
        url: "/hr/loans",
        method: "POST",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    approveLoan: build.mutation<PayrollLoanDto, number>({
      query: (id) => ({
        url: `/hr/loans/${id}/approve`,
        method: "POST",
      }),
      invalidatesTags: ["HR"],
    }),

    disburseLoan: build.mutation<
      PayrollLoanDto,
      { id: number; data: DisburseLoanRequest }
    >({
      query: ({ id, data }) => ({
        url: `/hr/loans/${id}/disburse`,
        method: "POST",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    skipLoanInstallment: build.mutation<
      PayrollLoanDto,
      { loanId: number; installmentId: number; reason: string }
    >({
      query: ({ loanId, installmentId, reason }) => ({
        url: `/hr/loans/${loanId}/installments/${installmentId}/skip`,
        method: "POST",
        data: { reason },
      }),
      invalidatesTags: ["HR"],
    }),

    // Payroll Runs
    getPayrollRuns: build.query<
      PayrollRunDto[],
      {
        branchId?: number | null;
        bsYear?: number;
        bsMonth?: number;
        status?: PayrollRunStatus;
      } | void
    >({
      query: (params) => ({
        url: "/hr/payroll-runs",
        method: "GET",
        params: params ?? {},
      }),
      providesTags: ["HR"],
    }),

    getPayrollRun: build.query<PayrollRunDto, number>({
      query: (id) => ({
        url: `/hr/payroll-runs/${id}`,
        method: "GET",
      }),
      providesTags: ["HR"],
    }),

    createPayrollRun: build.mutation<PayrollRunDto, CreatePayrollRunRequest>({
      query: (data) => ({
        url: "/hr/payroll-runs",
        method: "POST",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    calculatePayrollRun: build.mutation<
      PayrollRunDto,
      { id: number; fiscalYearLabel?: string }
    >({
      query: ({ id, fiscalYearLabel }) => ({
        url: `/hr/payroll-runs/${id}/calculate`,
        method: "POST",
        data: fiscalYearLabel ? { fiscalYearLabel } : {},
      }),
      invalidatesTags: ["HR"],
    }),

    approvePayrollRun: build.mutation<
      PayrollRunDto,
      { id: number; postingDate?: string }
    >({
      query: ({ id, postingDate }) => ({
        url: `/hr/payroll-runs/${id}/approve`,
        method: "POST",
        data: postingDate ? { postingDate } : {},
      }),
      invalidatesTags: ["HR"],
    }),

    disbursePayrollRun: build.mutation<
      PayrollRunDto,
      { id: number; data: DisbursePayrollRunRequest }
    >({
      query: ({ id, data }) => ({
        url: `/hr/payroll-runs/${id}/disburse`,
        method: "POST",
        data,
      }),
      invalidatesTags: ["HR"],
    }),

    getPayrollRunItems: build.query<PayrollRunItemDto[], number>({
      query: (id) => ({
        url: `/hr/payroll-runs/${id}/items`,
        method: "GET",
      }),
      providesTags: ["HR"],
    }),
  }),
});

export const {
  useGetPayrollConfigQuery,
  useUpsertPayrollConfigMutation,
  useGetComponentsQuery,
  useCreateComponentMutation,
  useUpdateComponentMutation,
  useGetStructuresQuery,
  useCreateStructureMutation,
  useUpdateStructureMutation,
  useGetTaxSlabsQuery,
  useUpsertTaxSlabsMutation,
  useGetEmployeesQuery,
  useGetEmployeeQuery,
  useCreateEmployeeMutation,
  useUpdateEmployeeMutation,
  useUpdateEmployeeStatusMutation,
  useGetAttendanceSummariesQuery,
  useUpsertAttendanceSummaryMutation,
  useImportAttendanceCsvMutation,
  useGetLoansQuery,
  useRequestLoanMutation,
  useApproveLoanMutation,
  useDisburseLoanMutation,
  useSkipLoanInstallmentMutation,
  useGetPayrollRunsQuery,
  useGetPayrollRunQuery,
  useCreatePayrollRunMutation,
  useCalculatePayrollRunMutation,
  useApprovePayrollRunMutation,
  useDisbursePayrollRunMutation,
  useGetPayrollRunItemsQuery,
} = hrApi;

function slugRunNumber(runNumber?: string, runId?: number): string {
  return (runNumber || `payroll-${runId ?? "run"}`).replace(/[^A-Za-z0-9._-]+/g, "-");
}

export async function downloadSinglePayslipPdf(
  runId: number,
  itemId: number,
  runNumber?: string
): Promise<void> {
  await downloadBackendExport({
    url: `/hr/payroll-runs/${runId}/payslips/${itemId}/pdf`,
    fallbackFilename: `${slugRunNumber(runNumber, runId)}-payslip-${itemId}.pdf`,
  });
}

export async function downloadAllPayslipsPdf(runId: number, runNumber?: string): Promise<void> {
  await downloadBackendExport({
    url: `/hr/payroll-runs/${runId}/payslips/pdf`,
    fallbackFilename: `${slugRunNumber(runNumber, runId)}-payslips.pdf`,
  });
}

export async function downloadPayrollSalarySheetExcel(
  runId: number,
  runNumber?: string
): Promise<void> {
  await downloadBackendExport({
    url: `/hr/payroll-runs/${runId}/exports/salary-sheet.xlsx`,
    fallbackFilename: `${slugRunNumber(runNumber, runId)}-salary-sheet.xlsx`,
  });
}

export async function downloadPayrollEtdsCsv(runId: number, runNumber?: string): Promise<void> {
  await downloadBackendExport({
    url: `/hr/payroll-runs/${runId}/exports/etds.csv`,
    fallbackFilename: `${slugRunNumber(runNumber, runId)}-etds.csv`,
  });
}

export async function downloadPayrollSsfExcel(runId: number, runNumber?: string): Promise<void> {
  await downloadBackendExport({
    url: `/hr/payroll-runs/${runId}/exports/ssf.xlsx`,
    fallbackFilename: `${slugRunNumber(runNumber, runId)}-ssf-upload.xlsx`,
  });
}

export async function downloadPayrollBankTransferExcel(
  runId: number,
  runNumber?: string
): Promise<void> {
  await downloadBackendExport({
    url: `/hr/payroll-runs/${runId}/exports/bank-transfer.xlsx`,
    fallbackFilename: `${slugRunNumber(runNumber, runId)}-bank-transfer.xlsx`,
  });
}
