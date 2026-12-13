"use client";

import * as React from "react";
import { BarChart3, Clock, Lock } from "lucide-react";
import type {
  HourlyPeakBucket,
  SalesTrendBucket,
} from "@/services/pos-analytics.service";
import { formatPosMoney } from "@/lib/pos-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface SalesHourlyChartsProps {
  salesTrendSeries: SalesTrendBucket[];
  hourlyPeakSeries: HourlyPeakBucket[];
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

export function SalesHourlyCharts({
  salesTrendSeries,
  hourlyPeakSeries,
  currency,
  authorized,
  isLoading,
}: SalesHourlyChartsProps) {
  const [hoveredBucket, setHoveredBucket] = React.useState<SalesTrendBucket | null>(null);
  const [hoveredHour, setHoveredHour] = React.useState<HourlyPeakBucket | null>(null);

  const maxSales = React.useMemo(() => {
    let max = 0;
    for (const b of salesTrendSeries) {
      max = Math.max(max, b.grossSales, b.netSales, b.returnsAmount);
    }
    return max > 0 ? max : 1;
  }, [salesTrendSeries]);

  const { maxHourlySales, peakHour } = React.useMemo(() => {
    let max = 0;
    let best: HourlyPeakBucket | null = null;
    for (const h of hourlyPeakSeries) {
      if (h.netSales > max) {
        max = h.netSales;
        best = h;
      }
    }
    return { maxHourlySales: max > 0 ? max : 1, peakHour: best };
  }, [hourlyPeakSeries]);

  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
      {/* Sales Trend Chart (2 cols) */}
      <Card className="border-border/80 shadow-sm lg:col-span-2">
        <CardHeader className="border-b border-border/60 pb-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <CardTitle className="flex items-center gap-2 text-base font-semibold">
                <BarChart3 className="size-4 text-primary" />
                <span>Sales &amp; Return Trend</span>
              </CardTitle>
              <CardDescription className="text-xs">
                Net sales vs. gross sales &amp; credit returns across buckets ({currency}).
              </CardDescription>
            </div>
            <div className="flex items-center gap-3 text-[11px] text-muted-foreground">
              <span className="inline-flex items-center gap-1">
                <span className="size-2.5 rounded-sm bg-emerald-500" /> Net Sales
              </span>
              <span className="inline-flex items-center gap-1">
                <span className="size-2.5 rounded-sm bg-slate-300 dark:bg-slate-600" /> Gross
              </span>
              <span className="inline-flex items-center gap-1">
                <span className="size-2.5 rounded-sm bg-rose-500" /> Returns
              </span>
            </div>
          </div>
        </CardHeader>

        <CardContent className="p-4">
          {isLoading ? (
            <Skeleton className="h-56 w-full rounded-lg" />
          ) : !authorized ? (
            <div className="flex h-56 items-center justify-center gap-2 text-xs text-muted-foreground">
              <Lock className="size-4" />
              <span>POS transaction permission required for sales trends.</span>
            </div>
          ) : salesTrendSeries.length === 0 ? (
            <div className="flex h-56 items-center justify-center text-xs text-muted-foreground">
              No sales recorded in the selected date window.
            </div>
          ) : (
            <div className="space-y-3">
              <div className="h-52 w-full overflow-x-auto">
                <div
                  className="flex h-full min-w-[420px] items-end gap-1.5 pb-6 pt-2"
                  onMouseLeave={() => setHoveredBucket(null)}
                >
                  {salesTrendSeries.map((b) => {
                    const grossH = Math.max(
                      b.grossSales > 0 ? 4 : 0,
                      Math.round((b.grossSales / maxSales) * 100)
                    );
                    const netH = Math.max(
                      b.netSales > 0 ? 4 : 0,
                      Math.round((Math.max(0, b.netSales) / maxSales) * 100)
                    );
                    const retH = Math.max(
                      b.returnsAmount > 0 ? 4 : 0,
                      Math.round((b.returnsAmount / maxSales) * 100)
                    );
                    const isSelected = hoveredBucket?.key === b.key;

                    return (
                      <div
                        key={b.key}
                        onMouseEnter={() => setHoveredBucket(b)}
                        className={cn(
                          "group relative flex h-full flex-1 flex-col items-center justify-end rounded-md px-0.5 transition-colors",
                          isSelected && "bg-muted/50"
                        )}
                      >
                        <div className="flex h-full w-full max-w-[36px] items-end justify-center gap-0.5">
                          <div
                            className="w-1/2 rounded-t bg-slate-300/90 transition-all dark:bg-slate-600"
                            style={{ height: `${grossH}%` }}
                            title={`Gross: ${formatPosMoney(b.grossSales, currency)}`}
                          />
                          <div
                            className="w-1/2 rounded-t bg-emerald-500 transition-all group-hover:bg-emerald-400"
                            style={{ height: `${netH}%` }}
                            title={`Net: ${formatPosMoney(b.netSales, currency)}`}
                          />
                          {b.returnsAmount > 0 && (
                            <div
                              className="w-1/4 rounded-t bg-rose-500 transition-all"
                              style={{ height: `${retH}%` }}
                              title={`Returns: ${formatPosMoney(b.returnsAmount, currency)}`}
                            />
                          )}
                        </div>
                        <span className="mt-1.5 max-w-full truncate text-[10px] text-muted-foreground">
                          {b.label}
                        </span>
                      </div>
                    );
                  })}
                </div>
              </div>

              {hoveredBucket ? (
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border/70 bg-muted/30 px-3 py-2 text-xs tabular-nums">
                  <span className="font-semibold text-foreground">{hoveredBucket.label}</span>
                  <div className="flex flex-wrap items-center gap-4 text-muted-foreground">
                    <span>
                      Net:{" "}
                      <strong className="text-emerald-600 dark:text-emerald-400">
                        {formatPosMoney(hoveredBucket.netSales, currency)}
                      </strong>
                    </span>
                    <span>
                      Gross: <strong>{formatPosMoney(hoveredBucket.grossSales, currency)}</strong>
                    </span>
                    <span>
                      Bills: <strong>{hoveredBucket.billCount}</strong>
                    </span>
                    <span>
                      ATV: <strong>{formatPosMoney(hoveredBucket.avgTicketValue, currency)}</strong>
                    </span>
                  </div>
                </div>
              ) : (
                <p className="text-[11px] text-muted-foreground">
                  Hover over any period bar to inspect gross/net sales, bill count, and average ticket value.
                </p>
              )}
            </div>
          )}
        </CardContent>
      </Card>

      {/* Hourly Peak Curve (1 col) */}
      <Card className="border-border/80 shadow-sm">
        <CardHeader className="border-b border-border/60 pb-3">
          <div className="flex items-center justify-between gap-2">
            <div>
              <CardTitle className="flex items-center gap-2 text-base font-semibold">
                <Clock className="size-4 text-amber-600 dark:text-amber-400" />
                <span>Peak Hours</span>
              </CardTitle>
              <CardDescription className="text-xs">
                Intraday rush curve by completed hour.
              </CardDescription>
            </div>
            {peakHour && peakHour.billCount > 0 && (
              <span className="rounded-full bg-amber-500/15 px-2 py-0.5 text-[11px] font-semibold text-amber-700 dark:text-amber-300 tabular-nums">
                Peak {peakHour.hourLabel} ({peakHour.billCount})
              </span>
            )}
          </div>
        </CardHeader>

        <CardContent className="p-4">
          {isLoading ? (
            <Skeleton className="h-56 w-full rounded-lg" />
          ) : !authorized ? (
            <div className="flex h-56 items-center justify-center gap-2 text-xs text-muted-foreground">
              <Lock className="size-4" />
              <span>Transaction permission required.</span>
            </div>
          ) : hourlyPeakSeries.every((h) => h.billCount === 0) ? (
            <div className="flex h-56 items-center justify-center text-xs text-muted-foreground">
              No timestamped checkouts in this window.
            </div>
          ) : (
            <div className="space-y-3">
              <div
                className="flex h-44 items-end gap-0.5 pt-2"
                onMouseLeave={() => setHoveredHour(null)}
              >
                {hourlyPeakSeries.map((h) => {
                  const pct =
                    h.netSales > 0
                      ? Math.max(6, Math.round((h.netSales / maxHourlySales) * 100))
                      : 2;
                  const isPeak = peakHour?.hourOfDay === h.hourOfDay && h.billCount > 0;
                  return (
                    <div
                      key={h.hourOfDay}
                      onMouseEnter={() => setHoveredHour(h)}
                      className="flex h-full flex-1 flex-col items-center justify-end"
                      title={`${h.hourLabel} · ${h.billCount} bills · ${formatPosMoney(h.netSales, currency)}`}
                    >
                      <div
                        className={cn(
                          "w-full rounded-t transition-all",
                          h.billCount === 0
                            ? "bg-muted"
                            : isPeak
                              ? "bg-amber-500"
                              : "bg-primary/75 hover:bg-primary"
                        )}
                        style={{ height: `${pct}%` }}
                      />
                    </div>
                  );
                })}
              </div>

              <div className="flex justify-between text-[10px] text-muted-foreground tabular-nums">
                <span>00:00</span>
                <span>06:00</span>
                <span>12:00</span>
                <span>18:00</span>
                <span>23:00</span>
              </div>

              <div className="rounded-lg border border-border/70 bg-muted/30 px-2.5 py-1.5 text-[11px] tabular-nums text-muted-foreground">
                {hoveredHour ? (
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold text-foreground">{hoveredHour.hourLabel}</span>
                    <span>
                      {hoveredHour.billCount} bills ·{" "}
                      <strong className="text-foreground">
                        {formatPosMoney(hoveredHour.netSales, currency)}
                      </strong>
                    </span>
                  </div>
                ) : peakHour && peakHour.billCount > 0 ? (
                  <div className="flex items-center justify-between gap-2">
                    <span>Top hour {peakHour.hourLabel}</span>
                    <strong className="text-foreground">
                      {formatPosMoney(peakHour.netSales, currency)} ({peakHour.billCount} bills)
                    </strong>
                  </div>
                ) : (
                  <span>Hover an hour bar for traffic details.</span>
                )}
              </div>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
