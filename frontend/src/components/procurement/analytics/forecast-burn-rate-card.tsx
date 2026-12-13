"use client";

import * as React from "react";
import { Building2, Gauge, Lock, TrendingDown, TrendingUp } from "lucide-react";
import type {
  BranchBurnRateRow,
  ForecastSummary,
} from "@/services/procurement-analytics.service";
import { formatMoney, formatPercentage } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface BranchLookupItem {
  id: number;
  branchName: string;
  branchCode?: string;
}

interface ForecastBurnRateCardProps {
  forecast?: ForecastSummary;
  branchBurnRates: BranchBurnRateRow[];
  availableBranches: BranchLookupItem[];
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

export function ForecastBurnRateCard({
  forecast,
  branchBurnRates,
  availableBranches,
  currency,
  authorized,
  isLoading,
}: ForecastBurnRateCardProps) {
  const branchMap = React.useMemo(() => {
    const map = new Map<number, BranchLookupItem>();
    for (const b of availableBranches) {
      map.set(b.id, b);
    }
    return map;
  }, [availableBranches]);

  const maxBranchVolume = React.useMemo(() => {
    let max = 0;
    for (const r of branchBurnRates) {
      max = Math.max(
        max,
        r.approvedDemandAmount,
        r.orderedAmount,
        r.billedSpendAmount
      );
    }
    return max;
  }, [branchBurnRates]);

  const deltaUp =
    forecast?.runRateDeltaPercent != null && forecast.runRateDeltaPercent > 0;
  const deltaDown =
    forecast?.runRateDeltaPercent != null && forecast.runRateDeltaPercent < 0;

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <Gauge className="size-4 text-primary" />
              <span>Run-Rate Forecast &amp; Branch Burn</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Daily spend pace, 30/90-day projections, cash commitments, and branch demand-to-bill utilization ({currency}).
            </CardDescription>
          </div>
          {forecast?.authorized && (
            <span className="rounded-md bg-muted px-2 py-0.5 text-[11px] font-medium text-muted-foreground">
              {forecast.windowDays}d baseline
            </span>
          )}
        </div>
      </CardHeader>

      <CardContent className="space-y-4 p-4">
        {isLoading ? (
          <div className="space-y-3">
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
              {Array.from({ length: 4 }).map((_, idx) => (
                <Skeleton key={idx} className="h-20 w-full rounded-lg" />
              ))}
            </div>
            <Skeleton className="h-32 w-full rounded-lg" />
          </div>
        ) : !authorized ? (
          <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>Requires requisition, PO, or invoice view permission.</span>
          </div>
        ) : (
          <>
            {forecast?.authorized ? (
              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
                <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                  <div className="flex items-center justify-between gap-1 text-[11px] font-medium text-muted-foreground">
                    <span>Daily Run Rate</span>
                    {forecast.runRateDeltaPercent != null && (
                      <span
                        className={cn(
                          "inline-flex items-center gap-0.5 rounded px-1 py-0.5 text-[10px] font-semibold",
                          deltaUp &&
                            "bg-amber-500/15 text-amber-700 dark:text-amber-300",
                          deltaDown &&
                            "bg-emerald-500/15 text-emerald-700 dark:text-emerald-300",
                          !deltaUp &&
                            !deltaDown &&
                            "bg-muted text-muted-foreground"
                        )}
                      >
                        {deltaUp ? (
                          <TrendingUp className="size-2.5" />
                        ) : deltaDown ? (
                          <TrendingDown className="size-2.5" />
                        ) : null}
                        {deltaUp ? "+" : ""}
                        {formatPercentage(forecast.runRateDeltaPercent)}
                      </span>
                    )}
                  </div>
                  <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                    {formatMoney(forecast.currentDailyRunRate, currency)}
                  </p>
                  <p className="mt-0.5 text-[10px] text-muted-foreground tabular-nums">
                    Prev {formatMoney(forecast.previousDailyRunRate, currency)}/d
                  </p>
                </div>

                <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                  <span className="text-[11px] font-medium text-muted-foreground">
                    Projected Next 30d
                  </span>
                  <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                    {formatMoney(forecast.projectedNext30DaysSpend, currency)}
                  </p>
                  <p className="mt-0.5 text-[10px] text-muted-foreground">
                    At current pace
                  </p>
                </div>

                <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                  <span className="text-[11px] font-medium text-muted-foreground">
                    Projected Next 90d
                  </span>
                  <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                    {formatMoney(forecast.projectedNext90DaysSpend, currency)}
                  </p>
                  <p className="mt-0.5 text-[10px] text-muted-foreground tabular-nums">
                    Curr spend {formatMoney(forecast.currentPeriodSpend, currency)}
                  </p>
                </div>

                <div className="rounded-lg border border-primary/25 bg-primary/5 p-3">
                  <span className="text-[11px] font-medium text-primary">
                    Near-Term Cash Need
                  </span>
                  <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                    {formatMoney(forecast.nearTermCashCommitment, currency)}
                  </p>
                  <p className="mt-0.5 text-[10px] text-muted-foreground">
                    Open POs + Unpaid AP
                  </p>
                </div>
              </div>
            ) : (
              <div className="flex items-center gap-2 rounded-lg border border-border/60 bg-muted/20 px-3 py-2.5 text-xs text-muted-foreground">
                <Lock className="size-3.5 shrink-0" />
                <span>Purchase invoice view permission required for spend run-rate forecast.</span>
              </div>
            )}

            <div className="space-y-2.5">
              <div className="flex items-center justify-between text-xs">
                <span className="font-medium text-foreground">
                  Branch Demand vs. Ordered vs. Billed
                </span>
                <div className="flex items-center gap-3 text-[10px] text-muted-foreground">
                  <span className="inline-flex items-center gap-1">
                    <span className="size-2 rounded-full bg-slate-400" /> Req
                  </span>
                  <span className="inline-flex items-center gap-1">
                    <span className="size-2 rounded-full bg-blue-500" /> PO
                  </span>
                  <span className="inline-flex items-center gap-1">
                    <span className="size-2 rounded-full bg-emerald-500" /> Billed
                  </span>
                </div>
              </div>

              {branchBurnRates.length === 0 ? (
                <p className="rounded-lg border border-dashed border-border/70 py-6 text-center text-xs text-muted-foreground">
                  No branch procurement activity recorded in this window.
                </p>
              ) : (
                <div className="divide-y divide-border/50 rounded-lg border border-border/60">
                  {branchBurnRates.slice(0, 6).map((row) => {
                    const branchInfo =
                      row.branchId != null ? branchMap.get(row.branchId) : undefined;
                    const branchLabel =
                      row.branchId == null
                        ? "Company-Level / No Branch"
                        : branchInfo
                          ? branchInfo.branchCode
                            ? `${branchInfo.branchName} (${branchInfo.branchCode})`
                            : branchInfo.branchName
                          : `Branch #${row.branchId}`;

                    const reqW =
                      maxBranchVolume > 0
                        ? Math.round((row.approvedDemandAmount / maxBranchVolume) * 100)
                        : 0;
                    const poW =
                      maxBranchVolume > 0
                        ? Math.round((row.orderedAmount / maxBranchVolume) * 100)
                        : 0;
                    const billW =
                      maxBranchVolume > 0
                        ? Math.round((row.billedSpendAmount / maxBranchVolume) * 100)
                        : 0;

                    return (
                      <div
                        key={row.branchId ?? "none"}
                        className="space-y-1.5 px-3 py-2.5"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex min-w-0 items-center gap-1.5">
                            <Building2 className="size-3.5 shrink-0 text-muted-foreground" />
                            <span className="truncate text-xs font-medium text-foreground">
                              {branchLabel}
                            </span>
                          </div>
                          <div className="flex shrink-0 items-center gap-2 text-[11px] tabular-nums">
                            {row.demandUtilizationPercent != null && (
                              <span
                                className={cn(
                                  "rounded px-1.5 py-0.5 text-[10px] font-semibold",
                                  row.demandUtilizationPercent > 105
                                    ? "bg-amber-500/15 text-amber-700 dark:text-amber-300"
                                    : "bg-muted text-muted-foreground"
                                )}
                              >
                                {formatPercentage(row.demandUtilizationPercent)} req burn
                              </span>
                            )}
                            <span className="font-semibold text-foreground">
                              {formatMoney(row.billedSpendAmount, currency)}
                            </span>
                          </div>
                        </div>

                        <div className="space-y-1">
                          <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted/60">
                            <div
                              className="h-full rounded-full bg-slate-400"
                              style={{ width: `${reqW}%` }}
                            />
                          </div>
                          <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted/60">
                            <div
                              className="h-full rounded-full bg-blue-500"
                              style={{ width: `${poW}%` }}
                            />
                          </div>
                          <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted/60">
                            <div
                              className="h-full rounded-full bg-emerald-500"
                              style={{ width: `${billW}%` }}
                            />
                          </div>
                        </div>

                        <div className="flex flex-wrap items-center justify-between gap-2 text-[10px] text-muted-foreground tabular-nums">
                          <span>
                            Req {formatMoney(row.approvedDemandAmount, currency)} · PO{" "}
                            {formatMoney(row.orderedAmount, currency)}
                          </span>
                          <span>
                            Daily {formatMoney(row.dailyRunRate, currency)} · 30d proj{" "}
                            {formatMoney(row.projectedNext30DaysSpend, currency)}
                          </span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </>
        )}
      </CardContent>
    </Card>
  );
}
