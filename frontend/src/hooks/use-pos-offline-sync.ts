"use client";

import * as React from "react";
import { toast } from "sonner";
import {
  getPendingOfflineTransactions,
  getPendingOfflineCount,
  markOfflineTransactionSynced,
  markOfflineTransactionFailed,
} from "@/lib/pos-offline-queue";
import { useCheckoutMutation } from "@/services/pos-transaction.service";

export interface UsePosOfflineSyncOptions {
  companyId?: number;
  autoSync?: boolean;
}

export function usePosOfflineSync(options: UsePosOfflineSyncOptions = {}) {
  const { companyId, autoSync = true } = options;
  const [isOnline, setIsOnline] = React.useState<boolean>(() => {
    return typeof navigator !== "undefined" ? navigator.onLine : true;
  });
  const [pendingCount, setPendingCount] = React.useState<number>(0);
  const [isSyncing, setIsSyncing] = React.useState<boolean>(false);
  const [checkout] = useCheckoutMutation();

  const refreshPendingCount = React.useCallback(async () => {
    try {
      const count = await getPendingOfflineCount(companyId);
      setPendingCount(count);
    } catch {
      setPendingCount(0);
    }
  }, [companyId]);

  const syncPendingTransactions = React.useCallback(async () => {
    if (isSyncing || typeof navigator === "undefined" || !navigator.onLine) {
      return;
    }

    try {
      setIsSyncing(true);
      const pending = await getPendingOfflineTransactions(companyId);
      if (pending.length === 0) {
        setPendingCount(0);
        return;
      }

      toast.info(`Syncing ${pending.length} offline transaction(s)...`);

      let syncedSuccessCount = 0;
      for (const item of pending) {
        if (!item.id) continue;
        try {
          const res = await checkout({
            request: item.payload,
            idempotencyKey: item.tempReceiptNumber,
          }).unwrap();

          await markOfflineTransactionSynced(item.id);
          syncedSuccessCount++;
          logSyncSuccess(item.tempReceiptNumber, res.transactionNumber ?? String(res.id));
        } catch (err: unknown) {
          const msg = (err as { data?: { message?: string }; message?: string })?.data?.message ||
                      (err as Error)?.message || "Sync failed";
          await markOfflineTransactionFailed(item.id, msg);
        }
      }

      await refreshPendingCount();
      if (syncedSuccessCount > 0) {
        toast.success(`Successfully synced ${syncedSuccessCount} offline receipt(s) to cloud!`);
      }
    } finally {
      setIsSyncing(false);
    }
  }, [isSyncing, companyId, checkout, refreshPendingCount]);

  React.useEffect(() => {
    if (typeof window === "undefined") return;

    const handleOnline = () => {
      setIsOnline(true);
      toast.success("Network connection restored!");
      if (autoSync) {
        void syncPendingTransactions();
      }
    };

    const handleOffline = () => {
      setIsOnline(false);
      toast.warning("Network connection lost. POS running in Offline Mode.");
    };

    window.addEventListener("online", handleOnline);
    window.addEventListener("offline", handleOffline);

    void refreshPendingCount();

    return () => {
      window.removeEventListener("online", handleOnline);
      window.removeEventListener("offline", handleOffline);
    };
  }, [autoSync, refreshPendingCount, syncPendingTransactions]);

  return {
    isOnline,
    pendingCount,
    isSyncing,
    refreshPendingCount,
    syncPendingTransactions,
  };
}

function logSyncSuccess(tempNumber: string, actualNumber: string) {
  if (process.env.NODE_ENV !== "production") {
    // eslint-disable-next-line no-console
    console.info(`[POS Offline Sync] Mapped ${tempNumber} -> ${actualNumber}`);
  }
}

