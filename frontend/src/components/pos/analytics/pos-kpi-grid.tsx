"use client";

import * as React from "react";
import {
  Activity,
  Ban,
  BadgePercent,
  Banknote,
  Lock,
  Receipt,
  RotateCcw,
  ShieldCheck,
  TrendingDown,
  TrendingUp,
  UploadCloud,
} from "lucide-react";
import type {
  PosAuthorizedSections,
  PosKpiSummary,
  PosTrendMetric,
} from "@/services/pos-analytics.service";
import { formatPosMoney, formatPosPercent } from "@/lib/pos-format";
import { Card, CardContent } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface PosKpiGridProps {
  kpis?: PosKpiSummary;
  authorized?: PosAuthorizedSections;
  currency: string;
  isLoading: boolean;
  branchReady: boolean;
}

function DeltaPill({
  metric,
  invertPolarity = false,
}: {
  metric?: PosTrendMetric;
  invertPolarity?: boolean;
}) {
  if (!metric || metric.deltaPercent === null || metric.deltaPercent === undefined) {
    return (
      <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground">
        N/A
      </span>
    );
  }
  const delta = metric.deltaPercent;
  const positive = delta > 0;
  const negative = delta < 0;
  const good = invertPolarity ? negative : positive;
  const bad = invertPolarity ? positive : negative;

  return (
    <span
      className={cn(
        "inline-flex items-center gap-0.5 rounded px-1.5 py-0.5 text-[10px] font-semibold tabular-nums",
        good && "bg-emerald-500/15 text-emerald-700 dark:text-emerald-300",
        bad && "bg-rose-500/15 text-rose-700 dark:text-rose-300",
        !good && !bad && "bg-muted text-muted-foreground"
      )}
    >
      {positive ? (
        <TrendingUp className="size-2.5" />
      ) : negative ? (
        <TrendingDown className="size-2.5" />
      ) : null}
      {positive ? "+" : ""}
      {formatPosPercent(delta)}
    </span>
  );
}

export function PosKpiGrid({
  kpis,
  authorized,
  currency,
  isLoading,
  branchReady,
}: PosKpiGridProps) {
  if (!branchReady) return null;

  if (isLoading) {
    return (
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {Array.from({ length: 8 }).map((_, i) => (
          <Card key={i} className="border-border/80">
            <CardContent className="space-y-2 p-4">
              <Skeleton className="h-3.5 w-24" />
              <Skeleton className="h-7 w-32" />
              <Skeleton className="h-3 w-28" />
            </CardContent>
          </Card>
        ))}
      </div>
    );
  }

  const txAllowed = authorized?.transactions ?? false;
  const sessAllowed = authorized?.sessions ?? false;

  const cards = [
    {
      title: "Net POS Sales",
      value: txAllowed ? formatPosMoney(kpis?.netSales.currentValue, currency) : null,
      sub: txAllowed
        ? `Gross ${formatPosMoney(kpis?.grossSales.currentValue, currency)}`
        : "Transaction permission required",
      metric: kpis?.netSales,
      Icon: Banknote,
      accent: "text-emerald-600 dark:text-emerald-400",
      invert: false,
      locked: !txAllowed,
    },
    {
      title: "Completed Bills",
      value: txAllowed
        ? (kpis?.completedBills.currentValue ?? 0).toLocaleString(undefined, {
            maximumFractionDigits: 0,
          })
        : null,
      sub: txAllowed
        ? `Avg Ticket ${formatPosMoney(kpis?.averageTicketValue.currentValue, currency)}`
        : "Transaction permission required",
      metric: kpis?.completedBills,
      Icon: Receipt,
      accent: "text-primary",
      invert: false,
      locked: !txAllowed,
    },
    {
      title: "Live Open Shifts",
      value: sessAllowed ? String(kpis?.activeOpenSessionsCount ?? 0) : null,
      sub: sessAllowed
        ? `Running ${formatPosMoney(kpis?.liveOpenSessionsGrossSales, currency)}`
        : "Session permission required",
      metric: undefined,
      Icon: Activity,
      accent: "text-blue-600 dark:text-blue-400",
      invert: false,
      locked: !sessAllowed,
    },
    {
      title: "VAT Collected (Net)",
      value: txAllowed ? formatPosMoney(kpis?.vatCollected.currentValue, currency) : null,
      sub: txAllowed
        ? `Prev ${formatPosMoney(kpis?.vatCollected.previousValue, currency)}`
        : "Transaction permission required",
      metric: kpis?.vatCollected,
      Icon: ShieldCheck,
      accent: "text-indigo-600 dark:text-indigo-400",
      invert: false,
      locked: !txAllowed,
    },
    {
      title: "Discounts Given",
      value: txAllowed ? formatPosMoney(kpis?.discountAmount.currentValue, currency) : null,
      sub: txAllowed
        ? `${formatPosPercent(kpis?.discountRatePercent)} of subtotal`
        : "Transaction permission required",
      metric: kpis?.discountAmount,
      Icon: BadgePercent,
      accent: "text-amber-600 dark:text-amber-400",
      invert: true,
      locked: !txAllowed,
    },
    {
      title: "Returns & Credit Notes",
      value: txAllowed ? formatPosMoney(kpis?.returnCreditAmount.currentValue, currency) : null,
      sub: txAllowed
        ? `${formatPosPercent(kpis?.returnRatePercent)} return rate`
        : "Transaction permission required",
      metric: kpis?.returnCreditAmount,
      Icon: RotateCcw,
      accent: "text-orange-600 dark:text-orange-400",
      invert: true,
      locked: !txAllowed,
    },
    {
      title: "Voided Transactions",
      value: txAllowed ? formatPosMoney(kpis?.voidedAmount.currentValue, currency) : null,
      sub: txAllowed
        ? `${formatPosPercent(kpis?.voidRatePercent)} void rate`
        : "Transaction permission required",
      metric: kpis?.voidedAmount,
      Icon: Ban,
      accent: "text-rose-600 dark:text-rose-400",
      invert: true,
      locked: !txAllowed,
    },
    {
      title: "CBMS Outbox Pending",
      value: txAllowed ? String(kpis?.cbmsPendingCount ?? 0) : null,
      sub: txAllowed
        ? (kpis?.cbmsPendingCount ?? 0) === 0
          ? "All completed bills synced"
          : "Awaiting IRD CBMS push"
        : "Transaction permission required",
      metric: undefined,
      Icon: UploadCloud,
      accent:
        (kpis?.cbmsPendingCount ?? 0) > 0
          ? "text-amber-600 dark:text-amber-400"
          : "text-emerald-600 dark:text-emerald-400",
      invert: false,
      locked: !txAllowed,
    },
  ];

  return (
    <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
      {cards.map((c) => (
        <Card key={c.title} className="border-border/80 shadow-xs">
          <CardContent className="p-4">
            <div className="flex items-center justify-between gap-2">
              <span className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
                <c.Icon className={cn("size-3.5 shrink-0", c.accent)} />
                <span>{c.title}</span>
              </span>
              {!c.locked && c.metric && (
                <DeltaPill metric={c.metric} invertPolarity={c.invert} />
              )}
            </div>

            {c.locked ? (
              <div className="mt-2.5 flex items-center gap-1.5 text-xs text-muted-foreground">
                <Lock className="size-3.5" />
                <span>Restricted</span>
              </div>
            ) : (
              <>
                <p className="mt-1.5 text-xl font-bold tracking-tight tabular-nums text-foreground">
                  {c.value}
                </p>
                <p className="mt-0.5 text-[11px] text-muted-foreground tabular-nums">
                  {c.sub}
                </p>
              </>
            )}
          </CardContent>
        </Card>
      ))}
    </div>
  );
}
