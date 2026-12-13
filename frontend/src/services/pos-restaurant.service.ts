import { api } from "./api";
import { getApiErrorMessage } from "./error-handler";

export interface PosTable {
  id: number;
  tableNumber: string;
  capacity: number;
  section: string | null;
  branchId?: number | null;
  status: "FREE" | "OCCUPIED" | "ORDERED" | "RESERVED" | "BILLING" | "CLEANING";
  currentSessionId: number | null;
}

export interface TableSession {
  id: number;
  tableId: number;
  status: string;
}

export interface KitchenOrder {
  id: number;
  kotNumber?: string | null;
  tableId: number | null;
  sessionId: number | null;
  orderType?: string | null;
  tokenNumber?: string | null;
  deliveryPartner?: string | null;
  customerPhone?: string | null;
  status: "PENDING" | "PREPARING" | "READY" | "SERVED" | "CANCELLED";
  course: number;
  firedAt: string;
  notes: string | null;
  waiter: string | null;
}

export interface KitchenOrderLine {
  itemId: number;
  itemCode?: string | null;
  itemName?: string | null;
  quantity: number;
  notes?: string | null;
  course?: number;
  station?: string | null;
  modifiers?: string | null;
  modifierPrice?: number | null;
}

export interface KitchenTicketLine {
  itemId: number;
  itemCode: string | null;
  itemName: string;
  quantity: number;
  station: string | null;
  modifiers: string | null;
  modifierPrice: number | null;
  notes: string | null;
  course: number;
}

export interface KitchenTicketResponse {
  orderId: number;
  kotNumber: string;
  tableId: number | null;
  tableNumber: string | null;
  section: string | null;
  waiter: string | null;
  orderType: string;
  tokenNumber?: string | null;
  deliveryPartner?: string | null;
  customerPhone?: string | null;
  firedAt: string;
  status: KitchenOrder["status"];
  course: number;
  notes: string | null;
  lines: KitchenTicketLine[];
}

export interface RestaurantModifierOption {
  name: string;
  priceDelta: number;
}

export interface RestaurantModifierPreset {
  groupName: string;
  multiple: boolean;
  options: RestaurantModifierOption[];
}

export interface CreatePosTableRequest {
  tableNumber: string;
  capacity: number;
  section?: string | null;
  branchId?: number | null;
}

export interface UpdatePosTableRequest {
  tableNumber?: string | null;
  capacity?: number | null;
  section?: string | null;
  branchId?: number | null;
}

export interface TableBillLineItem {
  itemId: number;
  itemCode: string;
  itemName: string;
  uomCode: string;
  quantity: number;
  unitPrice: number;
  lineAmount: number;
  notes: string | null;
  station?: string | null;
  modifiers?: string | null;
  modifierPrice?: number | null;
  taxabilityType?: string | null;
}

export interface TableBillSummaryResponse {
  tableId: number;
  tableNumber: string;
  section: string | null;
  sessionId: number | null;
  waiter: string | null;
  openedAt: string | null;
  kotCount: number;
  lines: TableBillLineItem[];
  subtotal: number;
  serviceChargePercent?: number;
  serviceChargeAmount?: number;
  vatRate?: number;
  vatAmount?: number;
  totalAmount?: number;
}

export interface FireGeneralKitchenOrderDetails {
  tableId?: number | null;
  orderType?: string | null;
  tokenNumber?: string | null;
  deliveryPartner?: string | null;
  customerPhone?: string | null;
}

export const posRestaurantApi = api.injectEndpoints({
  endpoints: (build) => ({
    listPosTables: build.query<PosTable[], number | null | void>({
      query: (branchId) => ({
        url: "/pos/restaurant/tables",
        method: "GET",
        params: branchId != null ? { branchId } : undefined,
      }),
      providesTags: ["PosRestaurant"],
    }),

    createPosTable: build.mutation<PosTable, CreatePosTableRequest>({
      query: (data) => ({
        url: "/pos/restaurant/tables",
        method: "POST",
        data,
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    updatePosTable: build.mutation<PosTable, { tableId: number; data: UpdatePosTableRequest }>({
      query: ({ tableId, data }) => ({
        url: `/pos/restaurant/tables/${tableId}`,
        method: "PUT",
        data,
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    deletePosTable: build.mutation<void, number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}`,
        method: "DELETE",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    bootstrapPosTables: build.mutation<PosTable[], number | null | void>({
      query: (branchId) => ({
        url: "/pos/restaurant/tables/bootstrap",
        method: "POST",
        data: null,
        params: branchId != null ? { branchId } : undefined,
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    getPosTableCurrentBill: build.query<TableBillSummaryResponse, number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}/current-bill`,
        method: "GET",
      }),
      providesTags: (_res, _err, tableId) => [
        { type: "PosRestaurant", id: `bill-${tableId}` },
        "PosRestaurant",
      ],
    }),

    transferPosTable: build.mutation<void, { fromTableId: number; toTableId: number }>({
      query: ({ fromTableId, toTableId }) => ({
        url: `/pos/restaurant/tables/${fromTableId}/transfer/${toTableId}`,
        method: "POST",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    mergePosTables: build.mutation<void, { fromTableId: number; intoTableId: number }>({
      query: ({ fromTableId, intoTableId }) => ({
        url: `/pos/restaurant/tables/${fromTableId}/merge/${intoTableId}`,
        method: "POST",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    occupyPosTable: build.mutation<TableSession, number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}/occupy`,
        method: "POST",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    freePosTable: build.mutation<void, number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}/free`,
        method: "POST",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    openPosTableSession: build.mutation<TableSession, number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}/sessions`,
        method: "POST",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    fireKitchenOrder: build.mutation<
      KitchenOrder,
      { tableId: number; waiter: string | null; lines: unknown[] }
    >({
      query: ({ tableId, waiter, lines }) => ({
        url: `/pos/restaurant/tables/${tableId}/kitchen-orders`,
        method: "POST",
        data: lines,
        params: { waiter: waiter || undefined },
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    fireGeneralKitchenOrder: build.mutation<
      KitchenOrder,
      {
        waiter: string | null;
        lines: unknown[];
        details?: FireGeneralKitchenOrderDetails;
      }
    >({
      query: ({ waiter, lines, details }) => ({
        url: "/pos/restaurant/kitchen-orders",
        method: "POST",
        data: lines,
        params: {
          tableId: details?.tableId || undefined,
          waiter: waiter || undefined,
          orderType: details?.orderType || undefined,
          tokenNumber: details?.tokenNumber || undefined,
          deliveryPartner: details?.deliveryPartner || undefined,
          customerPhone: details?.customerPhone || undefined,
        },
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    listAllKitchenOrders: build.query<KitchenOrder[], string | void>({
      query: (station) => ({
        url: "/pos/restaurant/kitchen-orders",
        method: "GET",
        params: { station: station && station !== "ALL" ? station : undefined },
      }),
      providesTags: ["PosRestaurant"],
    }),

    listKitchenOrderLines: build.query<
      KitchenOrderLine[],
      { orderId: number; station?: string }
    >({
      query: ({ orderId, station }) => ({
        url: `/pos/restaurant/kitchen-orders/${orderId}/lines`,
        method: "GET",
        params: { station: station && station !== "ALL" ? station : undefined },
      }),
      providesTags: ["PosRestaurant"],
    }),

    getKitchenTicket: build.query<KitchenTicketResponse, number>({
      query: (orderId) => ({
        url: `/pos/restaurant/kitchen-orders/${orderId}/ticket`,
        method: "GET",
      }),
      providesTags: (_res, _err, orderId) => [
        { type: "PosRestaurant", id: `ticket-${orderId}` },
        "PosRestaurant",
      ],
    }),

    getPosModifierPresets: build.query<RestaurantModifierPreset[], void>({
      query: () => ({
        url: "/pos/restaurant/modifier-presets",
        method: "GET",
      }),
      providesTags: ["PosRestaurant"],
    }),

    updateKitchenOrderStatus: build.mutation<
      KitchenOrder,
      { orderId: number; status: KitchenOrder["status"] }
    >({
      query: ({ orderId, status }) => ({
        url: `/pos/restaurant/kitchen-orders/${orderId}/status`,
        method: "PATCH",
        data: null,
        params: { status },
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    listTableKitchenOrders: build.query<KitchenOrder[], number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}/kitchen-orders`,
        method: "GET",
      }),
      providesTags: (_res, _err, tableId) => [
        { type: "PosRestaurant", id: `orders-${tableId}` },
        "PosRestaurant",
      ],
    }),

    markPosTableOrdered: build.mutation<PosTable, number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}/ordered`,
        method: "POST",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),

    markPosTableCleaning: build.mutation<PosTable, number>({
      query: (tableId) => ({
        url: `/pos/restaurant/tables/${tableId}/cleaning`,
        method: "POST",
      }),
      invalidatesTags: ["PosRestaurant"],
    }),
  }),
});

export const {
  useListPosTablesQuery,
  useCreatePosTableMutation,
  useUpdatePosTableMutation,
  useDeletePosTableMutation,
  useBootstrapPosTablesMutation,
  useGetPosTableCurrentBillQuery,
  useTransferPosTableMutation,
  useMergePosTablesMutation,
  useOccupyPosTableMutation,
  useFreePosTableMutation,
  useOpenPosTableSessionMutation,
  useFireKitchenOrderMutation,
  useFireGeneralKitchenOrderMutation,
  useListAllKitchenOrdersQuery,
  useListKitchenOrderLinesQuery,
  useGetKitchenTicketQuery,
  useGetPosModifierPresetsQuery,
  useUpdateKitchenOrderStatusMutation,
  useListTableKitchenOrdersQuery,
  useMarkPosTableOrderedMutation,
  useMarkPosTableCleaningMutation,
} = posRestaurantApi;

function wrapServiceError(err: unknown): Error {
  const message = getApiErrorMessage(err);
  const apiErr = err as { status?: number; data?: unknown };
  return Object.assign(new Error(message), {
    status: apiErr?.status,
    data: apiErr?.data,
    response:
      apiErr?.data !== undefined
        ? { status: apiErr.status, data: apiErr.data }
        : undefined,
  });
}

async function getStore() {
  const { store } = await import("@/store");
  return store;
}

async function unwrapCall<T>(promise: { unwrap: () => Promise<T> }): Promise<{ data: T }> {
  try {
    const data = await promise.unwrap();
    return { data };
  } catch (err) {
    throw wrapServiceError(err);
  }
}

export const posRestaurantService = {
  listTables: async (branchId?: number | null) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.listPosTables.initiate(branchId, {
          forceRefetch: true,
          subscribe: false,
        })
      )
    );
  },
  createTable: async (data: CreatePosTableRequest) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.createPosTable.initiate(data))
    );
  },
  updateTable: async (tableId: number, data: UpdatePosTableRequest) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.updatePosTable.initiate({ tableId, data })
      )
    );
  },
  deleteTable: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.deletePosTable.initiate(tableId))
    );
  },
  bootstrapTables: async (branchId?: number | null) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.bootstrapPosTables.initiate(branchId))
    );
  },
  getTableCurrentBill: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.getPosTableCurrentBill.initiate(tableId, {
          forceRefetch: true,
          subscribe: false,
        })
      )
    );
  },
  transferTable: async (fromTableId: number, toTableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.transferPosTable.initiate({ fromTableId, toTableId })
      )
    );
  },
  mergeTables: async (fromTableId: number, intoTableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.mergePosTables.initiate({ fromTableId, intoTableId })
      )
    );
  },
  occupy: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.occupyPosTable.initiate(tableId))
    );
  },
  free: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.freePosTable.initiate(tableId))
    );
  },
  openSession: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.openPosTableSession.initiate(tableId))
    );
  },
  fireKitchenOrder: async (
    tableId: number,
    waiter: string | null,
    lines: unknown[]
  ) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.fireKitchenOrder.initiate({ tableId, waiter, lines })
      )
    );
  },
  fireGeneralKitchenOrder: async (
    waiter: string | null,
    lines: unknown[],
    details?: FireGeneralKitchenOrderDetails
  ) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.fireGeneralKitchenOrder.initiate({
          waiter,
          lines,
          details,
        })
      )
    );
  },
  listAllKitchenOrders: async (station?: string) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.listAllKitchenOrders.initiate(station, {
          forceRefetch: true,
          subscribe: false,
        })
      )
    );
  },
  listKitchenOrderLines: async (orderId: number, station?: string) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.listKitchenOrderLines.initiate(
          { orderId, station },
          { forceRefetch: true, subscribe: false }
        )
      )
    );
  },
  getKitchenTicket: async (orderId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.getKitchenTicket.initiate(orderId, {
          forceRefetch: true,
          subscribe: false,
        })
      )
    );
  },
  getModifierPresets: async () => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.getPosModifierPresets.initiate(undefined, {
          forceRefetch: true,
          subscribe: false,
        })
      )
    );
  },
  updateKitchenOrderStatus: async (
    orderId: number,
    status: KitchenOrder["status"]
  ) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.updateKitchenOrderStatus.initiate({
          orderId,
          status,
        })
      )
    );
  },
  listKitchenOrders: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(
        posRestaurantApi.endpoints.listTableKitchenOrders.initiate(tableId, {
          forceRefetch: true,
          subscribe: false,
        })
      )
    );
  },
  markOrdered: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.markPosTableOrdered.initiate(tableId))
    );
  },
  markCleaning: async (tableId: number) => {
    const store = await getStore();
    return unwrapCall(
      store.dispatch(posRestaurantApi.endpoints.markPosTableCleaning.initiate(tableId))
    );
  },
};
