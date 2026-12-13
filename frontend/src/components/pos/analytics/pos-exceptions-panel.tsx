"use client";

import * as React from "react";
import Link from "next/link";
import {
  AlertTriangle,
  ArrowRight,
  Ban,
  CheckCircle2,
  Clock,
  Lock,
  RefreshCw,
  UploadCloud,
  Wallet,
} from "lucide-react";
import { toast } from "sonner";
import type { PosExceptionsResponse } from "@/services/pos-analytics.service";
import { useSyncPosTransactionMutation } from "@/services/pos-cbms.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  formatPosDateTime,
  formatPosMoney,
  formatPosVariance,
} from "@/lib/pos-format";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

type ExceptionTab = "cbms" | "variances" | "stale" | "voids";

interface PosExceptionsPanelProps {
  exceptions?: PosExceptionsResponse;
  currency: string;
  isLoading: boolean;
}

export function PosExceptionsPanel({
  exceptions,
  currency,
  isLoading,
}: PosExceptionsPanelProps) {
  const [tab, setTab] = React.useState<ExceptionTab>("cbms");
  const [syncTx, { isLoading: isSyncing }] = useSyncPosTransactionMutation();
  const [syncingId, setSyncingId] = React.useState<number | null>(null);

  const auth = exceptions?.authorizedSections;
  const cbmsPending = exceptions?.cbmsPending ?? [];
  const cashVariances = exceptions?.cashVariances ?? [];
  const staleSessions = exceptions?.staleSessions ?? [];
  const voidsAndReturns = exceptions?.recentVoidsAndReturns ?? [];

  const handleSync = async (txId: number) => {
    setSyncingId(txId);
    try {
      const res = await syncTx(txId).unwrap();
      if (res.success) {
        toast.success(res.message || "Transaction synced with CBMS.");
      } else {
        toast.error(res.message || "CBMS sync returned an error.");
      }
    } catch (error) {
      toast.error(getApiErrorMessage(error) || "Failed to trigger CBMS sync.");
    } finally {
      setSyncingId(null);
    }
  };

  const tabs: Array<{ key: ExceptionTab; label: string; count: number }> = [
    { key: "cbms", label: "CBMS Backlog", count: cbmsPending.length },
    { key: "variances", label: "Cash Variances", count: cashVariances.length },
    { key: "stale", label: "Stale Shifts", count: staleSessions.length },
    { key: "voids", label: "Voids & Returns", count: voidsAndReturns.length },
  ];

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <AlertTriangle className="size-4 text-amber-600 dark:text-amber-400" />
              <span>Operational Exceptions &amp; Controls</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Stuck CBMS bills, closed drawer cash variances, long-open registers (&ge;14h), and void/return log.
            </CardDescription>
          </div>
          <Link
            href="/pos/transactions"
            className="inline-flex items-center gap-1 text-xs font-medium text-primary hover:underline"
          >
            <span>Transactions</span>
            <ArrowRight className="size-3" />
          </Link>
        </div>

        <div className="mt-2.5 flex flex-wrap gap-1.5">
          {tabs.map((t) => (
            <button
              key={t.key}
              type="button"
              onClick={() => setTab(t.key)}
              className={cn(
                "inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
                tab === t.key
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/60 text-muted-foreground hover:bg-muted hover:text-foreground"
              )}
            >
              <span>{t.label}</span>
              <span
                className={cn(
                  "rounded-full px-1.5 py-0.2 text-[10px] font-semibold tabular-nums",
                  tab === t.key
                    ? "bg-primary-foreground/20 text-primary-foreground"
                    : t.count > 0
                      ? "bg-amber-500/20 text-amber-700 dark:text-amber-300"
                      : "bg-background/80 text-muted-foreground"
                )}
              >
                {t.count}
              </span>
            </button>
          ))}
        </div>
      </CardHeader>

      <CardContent className="p-0">
        {isLoading ? (
          <div className="space-y-2.5 p-4">
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
          </div>
        ) : tab === "cbms" ? (
          !auth?.transactions ? (
            <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
              <Lock className="size-4" />
              <span>Transaction permission required.</span>
            </div>
          ) : cbmsPending.length === 0 ? (
            <div className="flex flex-col items-center justify-center p-8 text-center">
              <CheckCircle2 className="size-8 text-emerald-500/70" />
              <p className="mt-2 text-xs font-medium text-foreground">
                No completed or returned bills waiting on IRD/CBMS sync.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-border/60">
              {cbmsPending.map((item) => (
                <div
                  key={item.transactionId}
                  className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <UploadCloud className="size-3.5 shrink-0 text-amber-600" />
                      <span className="font-mono text-xs font-semibold text-foreground">
                        {item.transactionNumber || `#${item.transactionId}`}
                      </span>
                      <span className="rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-medium text-amber-700 dark:text-amber-300">
                        Retries: {item.retryCount}
                      </span>
                    </div>
                    <p className="mt-0.5 truncate text-[11px] text-muted-foreground">
                      {item.transactionDate}
                      {item.cbmsResponse ? ` · ${item.cbmsResponse}` : ""}
                    </p>
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <span className="text-xs font-bold tabular-nums text-foreground">
                      {formatPosMoney(item.totalAmount, currency)}
                    </span>
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={isSyncing && syncingId === item.transactionId}
                      onClick={() => void handleSync(item.transactionId)}
                      className="h-7 gap-1 px-2 text-[11px]"
                    >
                      <RefreshCw
                        className={cn(
                          "size-3",
                          isSyncing && syncingId === item.transactionId && "animate-spin"
                        )}
                      />
                      <span>Sync</span>
                    </Button>
                  </div>
                </div>
              ))}
            </div>
          )
        ) : tab === "variances" ? (
          !auth?.sessions ? (
            <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
              <Lock className="size-4" />
              <span>Session permission required.</span>
            </div>
          ) : cashVariances.length === 0 ? (
            <div className="flex flex-col items-center justify-center p-8 text-center">
              <Wallet className="size-8 text-emerald-500/70" />
              <p className="mt-2 text-xs font-medium text-foreground">
                No cash drawer over/short variances in closed shifts.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-border/60">
              {cashVariances.map((v) => {
                const negative = v.cashVariance < 0;
                return (
                  <div
                    key={v.sessionId}
                    className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
                  >
                    <div className="min-w-0">
                      <p className="text-xs font-semibold text-foreground">
                        {v.registerName} ·{" "}
                        <span className="font-mono">{v.sessionNumber}</span>
                      </p>
                      <p className="text-[11px] text-muted-foreground tabular-nums">
                        {v.cashierName} · Closed {formatPosDateTime(v.closedAt)} · Exp{" "}
                        {formatPosMoney(v.expectedCash, currency)} / Counted{" "}
                        {formatPosMoney(v.closingCashAmount, currency)}
                      </p>
                    </div>
                    <span
                      className={cn(
                        "shrink-0 rounded px-2 py-0.5 text-xs font-bold tabular-nums",
                        negative
                          ? "bg-rose-500/15 text-rose-700 dark:text-rose-300"
                          : "bg-amber-500/15 text-amber-700 dark:text-amber-300"
                      )}
                    >
                      {formatPosVariance(v.cashVariance)}
                    </span>
                  </div>
                );
              })}
            </div>
          )
        ) : tab === "stale" ? (
          !auth?.sessions ? (
            <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
              <Lock className="size-4" />
              <span>Session permission required.</span>
            </div>
          ) : staleSessions.length === 0 ? (
            <div className="flex flex-col items-center justify-center p-8 text-center">
              <Clock className="size-8 text-emerald-500/70" />
              <p className="mt-2 text-xs font-medium text-foreground">
                No open sessions exceeding 14 hours.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-border/60">
              {staleSessions.map((s) => (
                <div
                  key={s.sessionId}
                  className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
                >
                  <div className="min-w-0">
                    <p className="text-xs font-semibold text-foreground">
                      {s.registerName} ·{" "}
                      <span className="font-mono">{s.sessionNumber}</span>
                    </p>
                    <p className="text-[11px] text-muted-foreground">
                      {s.cashierName} · Opened {formatPosDateTime(s.openedAt)} ({s.openHours}h open)
                    </p>
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <span className="text-xs font-bold tabular-nums text-foreground">
                      {formatPosMoney(s.grossSales, currency)}
                    </span>
                    <Button asChild size="sm" variant="outline" className="h-7 px-2 text-[11px]">
                      <Link href="/pos/sessions">Close</Link>
                    </Button>
                  </div>
                </div>
              ))}
            </div>
          )
        ) : !auth?.transactions ? (
          <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>Transaction permission required.</span>
          </div>
        ) : voidsAndReturns.length === 0 ? (
          <div className="flex flex-col items-center justify-center p-8 text-center">
            <Ban className="size-8 text-emerald-500/70" />
            <p className="mt-2 text-xs font-medium text-foreground">
              No recent voided bills or sales returns.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-border/60">
            {voidsAndReturns.map((r) => (
              <div
                key={r.transactionId}
                className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <span
                      className={cn(
                        "rounded px-1.5 py-0.5 text-[10px] font-semibold",
                        r.status === "CREDIT_NOTE"
                          ? "bg-orange-500/15 text-orange-700 dark:text-orange-300"
                          : "bg-rose-500/15 text-rose-700 dark:text-rose-300"
                      )}
                    >
                      {r.status === "CREDIT_NOTE" ? "RETURN" : "VOID"}
                    </span>
                    <span className="font-mono text-xs font-semibold text-foreground">
                      {r.transactionNumber || `#${r.transactionId}`}
                    </span>
                  </div>
                  <p className="mt-0.5 truncate text-[11px] text-muted-foreground">
                    {r.transactionDate} · {r.cashierName}
                    {r.reason ? ` · ${r.reason}` : ""}
                  </p>
                </div>
                <span className="shrink-0 text-xs font-bold tabular-nums text-foreground">
                  {formatPosMoney(r.totalAmount, currency)}
                </span>
              </div>
            ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
