import { api } from "./api";

export interface KitchenWastageLinePayload {
  itemId: number;
  unitId: number;
  quantity: number;
}

export interface KitchenWastagePayload {
  branchId: number;
  warehouseId: number;
  fiscalYearId: number;
  wastageDate: string;
  reason: string;
  notes?: string;
  lines: KitchenWastageLinePayload[];
}

export interface BatchPrepPayload {
  branchId: number;
  warehouseId: number;
  fiscalYearId: number;
  prepDate: string;
  finishedItemId: number;
  producedQty: number;
  unitId: number;
  notes?: string;
}

export interface TvaVarianceLineDto {
  itemId: number;
  itemCode: string;
  itemName: string;
  categoryName: string | null;
  baseUomCode: string;
  openingQty: number;
  purchasesInQty: number;
  theoreticalPosQty: number;
  theoreticalPrepQty: number;
  theoreticalUsageQty: number;
  recordedWastageQty: number;
  actualShrinkageQty: number;
  closingQty: number;
  actualUsageQty: number;
  totalVarianceQty: number;
  unexplainedVarianceQty: number;
  variancePercent: number;
  unitCost: number;
  theoreticalCost: number;
  actualCost: number;
  recordedWastageCost: number;
  unexplainedVarianceCost: number;
  totalVarianceCost: number;
}

export interface TvaVarianceReportResponse {
  branchId: number;
  branchName: string;
  warehouseId: number;
  fiscalYearId: number;
  fromDate: string;
  toDate: string;
  currencyCode: string;
  totalTheoreticalCost: number;
  totalActualCost: number;
  totalRecordedWastageCost: number;
  totalUnexplainedVarianceCost: number;
  overallVariancePercent: number;
  lines: TvaVarianceLineDto[];
}

export interface TvaVarianceQueryParams {
  branchId: number;
  warehouseId?: number | null;
  fiscalYearId: number;
  fromDate: string;
  toDate: string;
  categoryId?: number | null;
  onlyWithVariance?: boolean;
}

export const kitchenApi = api.injectEndpoints({
  endpoints: (build) => ({
    recordKitchenWastage: build.mutation<unknown, KitchenWastagePayload>({
      query: (body) => ({ url: "/inventory/wastage", method: "POST", data: body }),
    }),
    recordBatchPrep: build.mutation<unknown, BatchPrepPayload>({
      query: (body) => ({ url: "/inventory/batch-prep", method: "POST", data: body }),
    }),
    getTvaVarianceReport: build.query<TvaVarianceReportResponse, TvaVarianceQueryParams>({
      query: (params) => ({
        url: "/inventory/reports/tva-variance",
        method: "GET",
        params,
      }),
      providesTags: ["Item"],
    }),
  }),
});

export const {
  useRecordKitchenWastageMutation: useRecordKitchenWastage,
  useRecordBatchPrepMutation: useRecordBatchPrep,
  useGetTvaVarianceReportQuery,
} = kitchenApi;