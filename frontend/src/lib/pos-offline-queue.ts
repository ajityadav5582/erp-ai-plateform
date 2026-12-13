import type { CheckoutRequest, PosReceipt, PosTransaction, PosTransactionLine } from "@/services/pos-transaction.service";

export interface OfflineTransactionRecord {
  id?: number;
  tempReceiptNumber: string;
  companyId: number;
  /** Branch the sale was completed in; used to prevent cross-branch sync attribution. */
  branchId?: number | null;
  payload: CheckoutRequest;
  receipt: PosReceipt;
  createdAt: string;
  status: "PENDING" | "SYNCING" | "FAILED" | "SYNCED";
  errorMessage?: string;
  retryCount: number;
}

const DB_NAME = "erp_pos_offline_db";
const DB_VERSION = 1;
const STORE_NAME = "offline_transactions";

/**
 * Initializes and opens the IndexedDB database for offline POS transactions.
 */
export function initPosOfflineDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof window === "undefined" || !window.indexedDB) {
      reject(new Error("IndexedDB is not available in this environment"));
      return;
    }

    const request = window.indexedDB.open(DB_NAME, DB_VERSION);

    request.onupgradeneeded = (event) => {
      const db = (event.target as IDBOpenDBRequest).result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        const store = db.createObjectStore(STORE_NAME, { keyPath: "id", autoIncrement: true });
        store.createIndex("tempReceiptNumber", "tempReceiptNumber", { unique: true });
        store.createIndex("companyId", "companyId", { unique: false });
        store.createIndex("status", "status", { unique: false });
        store.createIndex("createdAt", "createdAt", { unique: false });
      }
    };

    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

/**
 * Generates an offline receipt sequence number according to Nepal POS audit guidelines.
 * Format: OFF-REC-{branchCode}-{base36Timestamp}-{rand3}
 */
export function generateOfflineReceiptNumber(branchId?: number | null): string {
  const branchTag = branchId != null ? `BR${branchId}` : "HQ";
  const timeTag = Date.now().toString(36).toUpperCase();
  const randTag = Math.floor(100 + Math.random() * 900);
  return `OFF-REC-${branchTag}-${timeTag}-${randTag}`;
}

/**
 * Builds a local, frozen PosReceipt snapshot so the customer receives an immediate printed slip
 * even while the POS terminal is offline.
 */
export function buildOfflineReceipt(params: {
  payload: CheckoutRequest;
  tempReceiptNumber: string;
  companyId: number;
  branchId?: number | null;
  companyName?: string;
  cashierName?: string;
  registerCode?: string;
  registerName?: string;
  sessionNumber?: string;
}): PosReceipt {
  const now = new Date().toISOString();
  const today = now.slice(0, 10);

  let subtotal = 0;
  const vatTotal = 0;
  const taxableTotal = 0;
  const exemptTotal = 0;

  const lines: PosTransactionLine[] = params.payload.lines.map((reqLine, idx) => {
    const qty = reqLine.quantity;
    const discPct = reqLine.discountPercentage ?? 0;
    const unitPrice = 0; // will reflect whatever is priced or updated
    const lineGross = unitPrice * qty;
    const lineDiscount = lineGross * (discPct / 100);
    const lineAmount = lineGross - lineDiscount;
    subtotal += lineAmount;

    return {
      id: idx + 1,
      lineNumber: idx + 1,
      itemId: reqLine.itemId,
      itemCode: `ITEM-${reqLine.itemId}`,
      itemName: `Item #${reqLine.itemId}`,
      barcode: null,
      uomCode: "PCS",
      quantity: qty,
      unitPrice,
      discountPercentage: discPct,
      lineAmount,
      vatType: "TAXABLE",
      vatRate: 13,
      vatAmount: 0,
      description: null,
    };
  });

  const totalAmount = subtotal + vatTotal;

  const transaction: PosTransaction = {
    id: 0, // local temporary ID
    tenantId: 1,
    companyId: params.companyId,
    transactionNumber: params.tempReceiptNumber,
    sessionId: params.payload.sessionId,
    registerId: 1,
    fiscalYearId: null,
    branchId: params.branchId ?? null,
    transactionDate: today,
    transactionDateNp: today,
    customerId: params.payload.customerId ?? null,
    customerCode: null,
    customerName: params.payload.customerName || "Walk-in Customer",
    customerPanNumber: params.payload.customerPanNumber ?? null,
    cashierId: "offline-cashier",
    cashierName: params.cashierName || "Offline Cashier",
    warehouseId: 1,
    warehouseCode: "MAIN",
    warehouseName: "Main Store",
    currency: "NPR",
    subtotalAmount: subtotal,
    discountAmount: params.payload.discountAmount ?? 0,
    serviceChargeAmount: params.payload.serviceChargeAmount ?? 0,
    taxableAmount: taxableTotal,
    exemptAmount: exemptTotal,
    zeroRatedAmount: 0,
    vatAmount: vatTotal,
    totalAmount: totalAmount,
    paymentMethod: params.payload.paymentMethod,
    paymentReference: params.payload.paymentReference ?? null,
    amountTendered: params.payload.amountTendered ?? totalAmount,
    changeAmount: Math.max(0, (params.payload.amountTendered ?? totalAmount) - totalAmount),
    status: "COMPLETED",
    completedAt: now,
    voidedAt: null,
    voidedBy: null,
    voidReason: null,
    isTaxInvoice: false,
    cbmsSynced: false,
    cbmsRetryCount: 0,
    notes: params.payload.notes ? `[OFFLINE] ${params.payload.notes}` : "[OFFLINE RECEIPT - PENDING SYNC]",
    lines,
    printCount: 1,
    version: 0,
  };

  return {
    transaction,
    sessionNumber: params.sessionNumber || "OFFLINE-SESS",
    registerCode: params.registerCode || "REG-OFFLINE",
    registerName: params.registerName || "Terminal Offline",
  };
}

/**
 * Enqueues a completed offline transaction into IndexedDB for automatic cloud sync.
 */
export async function enqueueOfflineTransaction(
  record: Omit<OfflineTransactionRecord, "id" | "status" | "retryCount">
): Promise<OfflineTransactionRecord> {
  const db = await initPosOfflineDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readwrite");
    const store = tx.objectStore(STORE_NAME);
    const item: OfflineTransactionRecord = {
      ...record,
      status: "PENDING",
      retryCount: 0,
    };
    const req = store.add(item);
    req.onsuccess = () => {
      resolve({ ...item, id: req.result as number });
    };
    req.onerror = () => reject(req.error);
  });
}

/**
 * Retrieves all pending offline transactions waiting to be synced to the backend.
 */
export async function getPendingOfflineTransactions(companyId?: number): Promise<OfflineTransactionRecord[]> {
  try {
    const db = await initPosOfflineDb();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, "readonly");
      const store = tx.objectStore(STORE_NAME);
      const req = store.getAll();
      req.onsuccess = () => {
        const records = (req.result as OfflineTransactionRecord[]) || [];
        const pending = records.filter(
          (r) => (r.status === "PENDING" || r.status === "FAILED") &&
                 (companyId == null || r.companyId === companyId)
        );
        resolve(pending);
      };
      req.onerror = () => reject(req.error);
    });
  } catch {
    return [];
  }
}

/**
 * Returns count of pending offline transactions.
 */
export async function getPendingOfflineCount(companyId?: number): Promise<number> {
  const pending = await getPendingOfflineTransactions(companyId);
  return pending.length;
}

/**
 * Updates status of an offline transaction to SYNCED.
 */
export async function markOfflineTransactionSynced(id: number): Promise<void> {
  const db = await initPosOfflineDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readwrite");
    const store = tx.objectStore(STORE_NAME);
    const getReq = store.get(id);
    getReq.onsuccess = () => {
      const record = getReq.result as OfflineTransactionRecord | undefined;
      if (record) {
        record.status = "SYNCED";
        store.put(record);
      }
      resolve();
    };
    getReq.onerror = () => reject(getReq.error);
  });
}

/**
 * Updates status of an offline transaction to FAILED with error message and incremented retry count.
 */
export async function markOfflineTransactionFailed(id: number, errorMessage: string): Promise<void> {
  const db = await initPosOfflineDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readwrite");
    const store = tx.objectStore(STORE_NAME);
    const getReq = store.get(id);
    getReq.onsuccess = () => {
      const record = getReq.result as OfflineTransactionRecord | undefined;
      if (record) {
        record.status = "FAILED";
        record.errorMessage = errorMessage;
        record.retryCount = (record.retryCount ?? 0) + 1;
        store.put(record);
      }
      resolve();
    };
    getReq.onerror = () => reject(getReq.error);
  });
}

/**
 * Cleans up synced records older than 7 days from IndexedDB.
 */
export async function clearSyncedOfflineTransactions(): Promise<void> {
  try {
    const db = await initPosOfflineDb();
    const tx = db.transaction(STORE_NAME, "readwrite");
    const store = tx.objectStore(STORE_NAME);
    const req = store.getAll();
    req.onsuccess = () => {
      const records = (req.result as OfflineTransactionRecord[]) || [];
      const cutoff = Date.now() - 7 * 24 * 60 * 60 * 1000;
      records.forEach((r) => {
        if (r.status === "SYNCED" && r.id && new Date(r.createdAt).getTime() < cutoff) {
          store.delete(r.id);
        }
      });
    };
  } catch {
    // ignore
  }
}

