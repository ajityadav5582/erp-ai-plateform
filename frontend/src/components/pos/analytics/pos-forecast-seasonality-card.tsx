"use client";

import * as React from "react";
import { Building2, Gauge, Lock, TrendingDown, TrendingUp } from "lucide-react";
import type {
  BranchPosVelocityRow,
  SalesForecastSummary,
} from "@/services/pos-analytics.service";
import { formatPosMoney, formatPosPercent } from "@/lib/pos-format";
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

interface PosForecastSeasonalityCardProps {
  forecast?: SalesForecastSummary;
  branchVelocities: BranchPosVelocityRow[];
  availableBranches: BranchLookupItem[];
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

export function PosForecastSeasonalityCard({
  forecast,
  branchVelocities,
  availableBranches,
  currency,
  authorized,
  isLoading,
}: PosForecastSeasonalityCardProps) {
  const branchMap = React.useMemo(() => {
    const map = new Map<number, BranchLookupItem>();
    for (const b of availableBranches) map.set(b.id, b);
    return map;
  }, [availableBranches]);

  const maxDowAvg = React.useMemo(() => {
    let m = 0;
    for (const d of forecast?.dayOfWeekPattern ?? []) {
      m = Math.max(m, d.avgDailySales);
    }
    return m > 0 ? m : 1;
  }, [forecast?.dayOfWeekPattern]);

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
              <span>Run-Rate Forecast &amp; Weekly Seasonality</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Daily revenue pace, 7/30-day projections, weekday traffic curve, and branch pace ({currency}).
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
              {Array.from({ length: 4 }).map((_, i) => (
                <Skeleton key={i} className="h-20 w-full rounded-lg" />
              ))}
            </div>
            <Skeleton className="h-32 w-full rounded-lg" />
          </div>
        ) : !authorized || !forecast?.authorized ? (
          <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>POS transaction permission required for sales forecasting.</span>
          </div>
        ) : (
          <>
            <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
              <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                <div className="flex items-center justify-between gap-1 text-[11px] font-medium text-muted-foreground">
                  <span>Daily Run Rate</span>
                  {forecast.runRateDeltaPercent != null && (
                    <span
                      className={cn(
                        "inline-flex items-center gap-0.5 rounded px-1 py-0.5 text-[10px] font-semibold",
                        deltaUp &&
                          "bg-emerald-500/15 text-emerald-700 dark:text-emerald-300",
                        deltaDown &&
                          "bg-rose-500/15 text-rose-700 dark:text-rose-300",
                        !deltaUp && !deltaDown && "bg-muted text-muted-foreground"
                      )}
                    >
                      {deltaUp ? (
                        <TrendingUp className="size-2.5" />
                      ) : deltaDown ? (
                        <TrendingDown className="size-2.5" />
                      ) : null}
                      {deltaUp ? "+" : ""}
                      {formatPosPercent(forecast.runRateDeltaPercent)}
                    </span>
                  )}
                </div>
                <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                  {formatPosMoney(forecast.currentDailyRunRate, currency)}
                </p>
                <p className="mt-0.5 text-[10px] text-muted-foreground tabular-nums">
                  Prev {formatPosMoney(forecast.previousDailyRunRate, currency)}/d
                </p>
              </div>

              <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                <span className="text-[11px] font-medium text-muted-foreground">
                  Projected Next 7d
                </span>
                <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                  {formatPosMoney(forecast.projectedNext7DaysSales, currency)}
                </p>
                <p className="mt-0.5 text-[10px] text-muted-foreground">
                  Weekly outlook
                </p>
              </div>

              <div className="rounded-lg border border-primary/25 bg-primary/5 p-3">
                <span className="text-[11px] font-medium text-primary">
                  Projected Next 30d
                </span>
                <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                  {formatPosMoney(forecast.projectedNext30DaysSales, currency)}
                </p>
                <p className="mt-0.5 text-[10px] text-muted-foreground">
                  At current run rate
                </p>
              </div>

              <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                <span className="text-[11px] font-medium text-muted-foreground">
                  Window Net Sales
                </span>
                <p className="mt-1.5 text-sm font-bold tabular-nums text-foreground">
                  {formatPosMoney(forecast.currentPeriodNetSales, currency)}
                </p>
                <p className="mt-0.5 text-[10px] text-muted-foreground tabular-nums">
                  Prev {formatPosMoney(forecast.previousPeriodNetSales, currency)}
                </p>
              </div>
            </div>

            {forecast.dayOfWeekPattern.length > 0 && (
              <div className="space-y-2 rounded-lg border border-border/60 bg-muted/15 p-3">
                <div className="flex items-center justify-between text-xs">
                  <span className="font-medium text-foreground">
                    Day-of-Week Sales Pattern
                  </span>
                  <span className="text-[10px] text-muted-foreground">
                    Avg daily revenue &amp; index vs. baseline (1.0x)
                  </span>
                </div>
                <div className="grid grid-cols-7 gap-2 pt-1">
                  {forecast.dayOfWeekPattern.map((d) => {
                    const barH =
                      d.avgDailySales > 0
                        ? Math.max(8, Math.round((d.avgDailySales / maxDowAvg) * 100))
                        : 3;
                    const hot = d.indexVsAverage >= 1.15;
                    return (
                      <div
                        key={d.dayOfWeek}
                        className="flex flex-col items-center gap-1 text-center"
                        title={`${d.dayLabel}: Avg ${formatPosMoney(d.avgDailySales, currency)} (${d.billCount} bills)`}
                      >
                        <div className="flex h-20 w-full items-end justify-center rounded bg-muted/40 p-1">
                          <div
                            className={cn(
                              "w-full max-w-[26px] rounded-t transition-all",
                              hot ? "bg-emerald-500" : "bg-primary/70"
                            )}
                            style={{ height: `${barH}%` }}
                          />
                        </div>
                        <span className="text-[10px] font-semibold text-foreground">
                          {d.dayLabel}
                        </span>
                        <span className="text-[9px] text-muted-foreground tabular-nums">
                          {d.indexVsAverage > 0 ? `${d.indexVsAverage.toFixed(2)}x` : "—"}
                        </span>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {branchVelocities.length > 0 && (
              <div className="divide-y divide-border/50 rounded-lg border border-border/60">
                {branchVelocities.slice(0, 5).map((b) => {
                  const info =
                    b.branchId != null ? branchMap.get(b.branchId) : undefined;
                  const label =
                    b.branchId == null
                      ? "Company-Level"
                      : info
                        ? info.branchCode
                          ? `${info.branchName} (${info.branchCode})`
                          : info.branchName
                        : `Branch #${b.branchId}`;
                  return (
                    <div
                      key={b.branchId ?? "none"}
                      className="flex items-center justify-between gap-3 px-3 py-2 text-xs"
                    >
                      <div className="min-w-0">
                        <span className="inline-flex items-center gap-1.5 font-medium text-foreground">
                          <Building2 className="size-3.5 text-muted-foreground" />
                          {label}
                        </span>
                        <p className="text-[10px] text-muted-foreground tabular-nums">
                          {formatPosMoney(b.dailyRunRate, currency)}/d ·{" "}
                          {formatPosPercent(b.voidReturnRatePercent)} void/ret ·{" "}
                          {b.cbmsPendingCount} CBMS pending
                        </p>
                      </div>
                      <div className="text-right tabular-nums">
                        <p className="font-semibold text-foreground">
                          30d {formatPosMoney(b.projectedNext30DaysSales, currency)}
                        </p>
                        <p className="text-[10px] text-muted-foreground">
                          {b.completedBills} bills
                        </p>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </>
        )}
      </CardContent>
    </Card>
  );
}
