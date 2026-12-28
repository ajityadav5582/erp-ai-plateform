"use client";

import * as React from "react";
import Link from "next/link";
import {
  ArrowUpRight,
  Clock,
  CreditCard,
  Inbox,
  Lock,
  RotateCcw,
  ShoppingCart,
  TrendingDown,
  TrendingUp,
  Truck,
  Wallet,
} from "lucide-react";
import type { KpiSummary } from "@/services/procurement-analytics.service";
import type { ProcurementCurrencyAmount } from "@/services/procurement-overview.service";
import { formatCurrencyTotals } from "@/lib/procurement-format";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface ProcurementTrendKpiGridProps {
  kpis: KpiSummary | undefined;
  isLoading: boolean;
  branchReady: boolean;
}

function formatAmounts(
  entries: ProcurementCurrencyAmount[] | undefined,
  emptyFallback = "—"
): string {
  if (!entries || entries.length === 0) return emptyFallback;
  return formatCurrencyTotals(entries);
}

function DeltaBadge({
  deltaPercent,
  invertSentiment = false,
}: {
  deltaPercent: number | null;
  invertSentiment?: boolean;
}) {
  if (deltaPercent == null || !Number.isFinite(deltaPercent)) {
    return (
      <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground">
        No prior baseline
      </span>
    );
  }
  const positive = deltaPercent >= 0;
  const good = invertSentiment ? !positive : positive;
  const Icon = positive ? TrendingUp : TrendingDown;

  return (
    <span
      className={cn(
        "inline-flex items-center gap-0.5 rounded px-1.5 py-0.5 text-[10px] font-semibold",
        deltaPercent === 0
          ? "bg-muted text-muted-foreground"
          : good
            ? "bg-emerald-500/10 text-emerald-700 dark:text-emerald-400"
            : "bg-rose-500/10 text-rose-700 dark:text-rose-400"
      )}
    >
      <Icon className="size-3" />
      {positive ? `+${deltaPercent}%` : `${deltaPercent}%`}
    </span>
  );
}

export function ProcurementTrendKpiGrid({
  kpis,
  isLoading,
  branchReady,
}: ProcurementTrendKpiGridProps) {
  const invoiced = kpis?.invoicedSpend;
  const committed = kpis?.committedPoValue;
  const open = kpis?.openCommitments;
  const payables = kpis?.payablesSnapshot;
  const payments = kpis?.paymentsDisbursed;
  const cycle = kpis?.cycleEfficiency;
  const returns = kpis?.returnsPosted;

  return (
    <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
      {/* 1. Invoiced Spend (Period + MoM Delta) */}
      <Link
        href="/purchase-invoices"
        className="group flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-primary/50 hover:shadow-md"
      >
        <div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-xs font-medium text-muted-foreground">
              Period Spend (Billed)
            </span>
            <div className="flex size-7 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <CreditCard className="size-4" />
            </div>
          </div>
          <div className="mt-2 truncate text-lg font-bold tracking-tight text-foreground sm:text-xl">
            {!branchReady ? (
              "—"
            ) : isLoading ? (
              <Skeleton className="h-7 w-28" />
            ) : invoiced?.authorized ? (
              formatAmounts(invoiced.currentByCurrency, "NPR 0.00")
            ) : (
              <Lock className="size-5 text-muted-foreground/60" />
            )}
          </div>
          {!isLoading && invoiced?.authorized && (
            <div className="mt-1.5 flex items-center gap-1.5">
              <DeltaBadge deltaPercent={invoiced.deltaPercent} />
              <span className="text-[10px] text-muted-foreground">vs prior</span>
            </div>
          )}
        </div>
        <div className="mt-3 flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
          <span>
            {invoiced?.authorized
              ? `${invoiced.currentCount} invoices in window`
              : "Requires invoice view"}
          </span>
          <ArrowUpRight className="size-3.5 opacity-60" />
        </div>
      </Link>

      {/* 2. Open PO Commitments */}
      <Link
        href="/purchase-orders"
        className="group flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-sky-500/50 hover:shadow-md"
      >
        <div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-xs font-medium text-muted-foreground">
              Open PO Commitments
            </span>
            <div className="flex size-7 items-center justify-center rounded-lg bg-sky-500/10 text-sky-600 dark:text-sky-400">
              <ShoppingCart className="size-4" />
            </div>
          </div>
          <div className="mt-2 truncate text-lg font-bold tracking-tight text-foreground sm:text-xl">
            {!branchReady ? (
              "—"
            ) : isLoading ? (
              <Skeleton className="h-7 w-28" />
            ) : open?.authorized ? (
              formatAmounts(open.openCommitmentByCurrency, "NPR 0.00")
            ) : (
              <Lock className="size-5 text-muted-foreground/60" />
            )}
          </div>
          {!isLoading && committed?.authorized && (
            <div className="mt-1.5 flex items-center gap-1.5">
              <DeltaBadge deltaPercent={committed.deltaPercent} />
              <span className="truncate text-[10px] text-muted-foreground">
                PO issued trend
              </span>
            </div>
          )}
        </div>
        <div className="mt-3 flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
          <span className="truncate">
            {open?.authorized
              ? `${open.openOrderCount} awaiting${open.overdueDeliveryCount > 0 ? ` · ${open.overdueDeliveryCount} late` : ""}`
              : "Requires PO view"}
          </span>
          <ArrowUpRight className="size-3.5 shrink-0 opacity-60" />
        </div>
      </Link>

      {/* 3. Payables & Overdue Exposure */}
      <div className="group flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-rose-500/50 hover:shadow-md">
        <div>
          <Link href="/purchase-invoices" className="block focus-visible:outline-none">
            <div className="flex items-center justify-between gap-2">
              <span className="text-xs font-medium text-muted-foreground">
                Unpaid AP Balance
              </span>
              <div className="flex size-7 items-center justify-center rounded-lg bg-rose-500/10 text-rose-600 dark:text-rose-400">
                <Wallet className="size-4" />
              </div>
            </div>
            <div className="mt-2 truncate text-lg font-bold tracking-tight text-foreground sm:text-xl">
              {!branchReady ? (
                "—"
              ) : isLoading ? (
                <Skeleton className="h-7 w-28" />
              ) : payables?.authorized ? (
                formatAmounts(payables.unpaidByCurrency, "NPR 0.00")
              ) : (
                <Lock className="size-5 text-muted-foreground/60" />
              )}
            </div>
            {!isLoading && payables?.authorized && (
              <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
                {payables.overdueCount > 0 ? (
                  <span className="rounded bg-destructive/10 px-1.5 py-0.5 text-[10px] font-semibold text-destructive">
                    {payables.overdueCount} overdue ({formatAmounts(payables.overdueByCurrency)})
                  </span>
                ) : (
                  <span className="rounded bg-emerald-500/10 px-1.5 py-0.5 text-[10px] font-medium text-emerald-700 dark:text-emerald-400">
                    No overdue bills
                  </span>
                )}
              </div>
            )}
          </Link>
          {!isLoading &&
            payables?.authorized &&
            ((payables.over180Count ?? 0) > 0 || (payables.over180ByCurrency?.length ?? 0) > 0) && (
              <Link
                href="/reports/aging/payables"
                className="mt-1.5 inline-flex max-w-full flex-wrap items-center gap-1 rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-900 hover:bg-amber-500/25 dark:text-amber-300"
              >
                <span className="truncate">
                  {formatAmounts(payables.over180ByCurrency)} over 180 days
                </span>
                <span className="shrink-0 underline">• View</span>
              </Link>
            )}
        </div>
        <Link
          href="/purchase-invoices"
          className="mt-3 flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground"
        >
          <span className="truncate">
            {payables?.authorized
              ? `${payables.unpaidCount} open bills`
              : "Requires invoice view"}
          </span>
          <ArrowUpRight className="size-3.5 shrink-0 opacity-60" />
        </Link>
      </div>

      {/* 4. Cash Disbursed & Advances */}
      <Link
        href="/supplier-payments"
        className="group flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-emerald-500/50 hover:shadow-md"
      >
        <div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-xs font-medium text-muted-foreground">
              Payments Disbursed
            </span>
            <div className="flex size-7 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
              <Wallet className="size-4" />
            </div>
          </div>
          <div className="mt-2 truncate text-lg font-bold tracking-tight text-foreground sm:text-xl">
            {!branchReady ? (
              "—"
            ) : isLoading ? (
              <Skeleton className="h-7 w-28" />
            ) : payments?.authorized ? (
              formatAmounts(payments.currentByCurrency, "NPR 0.00")
            ) : (
              <Lock className="size-5 text-muted-foreground/60" />
            )}
          </div>
          {!isLoading && payments?.authorized && (
            <div className="mt-1.5 flex items-center gap-1.5">
              <DeltaBadge deltaPercent={payments.deltaPercent} />
              <span className="text-[10px] text-muted-foreground">
                {payments.currentCount} txns
              </span>
            </div>
          )}
        </div>
        <div className="mt-3 flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
          <span className="truncate">
            {payables?.authorized &&
            payables.unallocatedAdvanceByCurrency.length > 0
              ? `Adv: ${formatAmounts(payables.unallocatedAdvanceByCurrency)}`
              : "No unused advances"}
          </span>
          <ArrowUpRight className="size-3.5 shrink-0 opacity-60" />
        </div>
      </Link>

      {/* 5. Supplier On-Time Delivery & Cycle Time */}
      <Link
        href="/goods-receipts"
        className="group flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-teal-500/50 hover:shadow-md"
      >
        <div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-xs font-medium text-muted-foreground">
              On-Time Delivery
            </span>
            <div className="flex size-7 items-center justify-center rounded-lg bg-teal-500/10 text-teal-600 dark:text-teal-400">
              <Truck className="size-4" />
            </div>
          </div>
          <div className="mt-2 text-lg font-bold tracking-tight text-foreground sm:text-xl">
            {!branchReady ? (
              "—"
            ) : isLoading ? (
              <Skeleton className="h-7 w-20" />
            ) : cycle?.authorized ? (
              cycle.onTimeDeliveryRatePercent != null ? (
                `${cycle.onTimeDeliveryRatePercent}%`
              ) : (
                "—"
              )
            ) : (
              <Lock className="size-5 text-muted-foreground/60" />
            )}
          </div>
          {!isLoading && cycle?.authorized && (
            <div className="mt-1.5 flex items-center gap-1 text-[10px] text-muted-foreground">
              <Clock className="size-3" />
              <span>
                {cycle.avgPoToGrnDays != null
                  ? `Avg lead: ${cycle.avgPoToGrnDays}d`
                  : "Lead time: —"}
              </span>
            </div>
          )}
        </div>
        <div className="mt-3 flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
          <span>
            {cycle?.authorized
              ? `PR→PO: ${cycle.avgPrToPoDays != null ? `${cycle.avgPrToPoDays}d` : "—"}`
              : "Requires GRN view"}
          </span>
          <ArrowUpRight className="size-3.5 opacity-60" />
        </div>
      </Link>

      {/* 6. Approvals SLA & Returns */}
      <Link
        href="/purchase-requisitions"
        className="group flex flex-col justify-between rounded-xl border border-border/80 bg-card p-4 transition-all hover:-translate-y-0.5 hover:border-amber-500/50 hover:shadow-md"
      >
        <div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-xs font-medium text-muted-foreground">
              Approvals & Returns
            </span>
            <div className="flex size-7 items-center justify-center rounded-lg bg-amber-500/10 text-amber-600 dark:text-amber-400">
              {cycle?.authorized ? (
                <Inbox className="size-4" />
              ) : (
                <RotateCcw className="size-4" />
              )}
            </div>
          </div>
          <div className="mt-2 flex items-baseline gap-2 text-lg font-bold tracking-tight text-foreground sm:text-xl">
            {!branchReady ? (
              "—"
            ) : isLoading ? (
              <Skeleton className="h-7 w-20" />
            ) : cycle?.authorized ? (
              <>
                <span>{cycle.pendingApprovalCount} pending</span>
              </>
            ) : (
              <Lock className="size-5 text-muted-foreground/60" />
            )}
          </div>
          {!isLoading && cycle?.authorized && (
            <div className="mt-1.5 text-[10px] text-muted-foreground">
              Avg approval:{" "}
              {cycle.avgApprovalHours != null
                ? `${cycle.avgApprovalHours}h`
                : "—"}
            </div>
          )}
        </div>
        <div className="mt-3 flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground group-hover:text-foreground">
          <span className="truncate">
            {returns?.authorized
              ? `Returns: ${formatAmounts(returns.currentByCurrency, "None")}`
              : "Requisition queue"}
          </span>
          <ArrowUpRight className="size-3.5 shrink-0 opacity-60" />
        </div>
      </Link>
    </div>
  );
}
