"use client";

import * as React from "react";
import { BarChart3 } from "lucide-react";
import type { SpendFlowBucket } from "@/services/procurement-analytics.service";
import { formatMoney } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface SpendFlowTrendChartProps {
  series: SpendFlowBucket[];
  currency: string;
  isLoading: boolean;
}

type SeriesKey =
  | "poCommitted"
  | "grnReceived"
  | "invoicedSpend"
  | "paymentsDisbursed";

const SERIES_META: {
  key: SeriesKey;
  label: string;
  color: string;
  dotClass: string;
}[] = [
  {
    key: "poCommitted",
    label: "PO Committed",
    color: "#0284c7",
    dotClass: "bg-sky-600",
  },
  {
    key: "grnReceived",
    label: "GRN Received",
    color: "#0d9488",
    dotClass: "bg-teal-600",
  },
  {
    key: "invoicedSpend",
    label: "Invoiced (AP)",
    color: "#2457c5",
    dotClass: "bg-blue-700",
  },
  {
    key: "paymentsDisbursed",
    label: "Payments Paid",
    color: "#059669",
    dotClass: "bg-emerald-600",
  },
];

function formatCompactMoney(amount: number): string {
  if (amount === 0) return "0";
  const abs = Math.abs(amount);
  if (abs >= 1_000_000) return `${(amount / 1_000_000).toFixed(1)}M`;
  if (abs >= 1_000) return `${(amount / 1_000).toFixed(1)}k`;
  return String(Math.round(amount));
}

export function SpendFlowTrendChart({
  series,
  currency,
  isLoading,
}: SpendFlowTrendChartProps) {
  const [visibleSeries, setVisibleSeries] = React.useState<Set<SeriesKey>>(
    () => new Set(["poCommitted", "grnReceived", "invoicedSpend", "paymentsDisbursed"])
  );
  const [hoveredIndex, setHoveredIndex] = React.useState<number | null>(null);

  const toggleSeries = (key: SeriesKey) => {
    setVisibleSeries((prev) => {
      const next = new Set(prev);
      if (next.has(key) && next.size > 1) {
        next.delete(key);
      } else {
        next.add(key);
      }
      return next;
    });
  };

  const activeKeys = React.useMemo(
    () => SERIES_META.filter((m) => visibleSeries.has(m.key)),
    [visibleSeries]
  );

  const maxValue = React.useMemo(() => {
    let max = 0;
    for (const bucket of series) {
      for (const m of activeKeys) {
        const val = Number(bucket[m.key] ?? 0);
        if (val > max) max = val;
      }
    }
    return max > 0 ? max * 1.12 : 100;
  }, [series, activeKeys]);

  const width = 760;
  const height = 270;
  const padLeft = 56;
  const padRight = 18;
  const padTop = 18;
  const padBottom = 46;
  const plotW = width - padLeft - padRight;
  const plotH = height - padTop - padBottom;

  const yTicks = [0, 0.25, 0.5, 0.75, 1];
  const groupCount = Math.max(series.length, 1);
  const slotWidth = plotW / groupCount;
  const groupInnerWidth = Math.min(slotWidth * 0.76, 56);
  const barWidth = Math.max(4, groupInnerWidth / Math.max(activeKeys.length, 1) - 2);

  const hoveredBucket =
    hoveredIndex != null && series[hoveredIndex] ? series[hoveredIndex] : null;

  // Trend polyline follows Invoiced Spend (or first active series if Invoiced hidden)
  const lineKey: SeriesKey = visibleSeries.has("invoicedSpend")
    ? "invoicedSpend"
    : activeKeys[0]!.key;

  const trendPoints = React.useMemo(() => {
    if (series.length < 2) return "";
    return series
      .map((bucket, idx) => {
        const cx = padLeft + idx * slotWidth + slotWidth / 2;
        const val = Number(bucket[lineKey] ?? 0);
        const cy = padTop + plotH - (val / maxValue) * plotH;
        return `${cx.toFixed(1)},${cy.toFixed(1)}`;
      })
      .join(" ");
  }, [series, slotWidth, plotH, maxValue, lineKey]);

  return (
    <Card className="border-border/80 shadow-sm lg:col-span-2">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <BarChart3 className="size-4 text-primary" />
              <span>Procure-to-Pay Spend Flow ({currency})</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Periodic comparison of PO commitments, goods receipts, supplier bills, and cash payments.
            </CardDescription>
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            {SERIES_META.map((item) => {
              const active = visibleSeries.has(item.key);
              return (
                <button
                  key={item.key}
                  type="button"
                  onClick={() => toggleSeries(item.key)}
                  className={cn(
                    "inline-flex items-center gap-1.5 rounded-md border px-2 py-1 text-[11px] font-medium transition-colors",
                    active
                      ? "border-border bg-muted/60 text-foreground"
                      : "border-transparent bg-muted/20 text-muted-foreground opacity-55 hover:opacity-85"
                  )}
                >
                  <span className={cn("size-2 rounded-full", item.dotClass)} />
                  <span>{item.label}</span>
                </button>
              );
            })}
          </div>
        </div>
      </CardHeader>

      <CardContent className="relative pt-4">
        {isLoading ? (
          <Skeleton className="h-[270px] w-full rounded-lg" />
        ) : series.length === 0 ? (
          <div className="flex h-[270px] flex-col items-center justify-center text-center text-sm text-muted-foreground">
            <BarChart3 className="mb-2 size-8 opacity-30" />
            <p>No procurement flow recorded in this period.</p>
          </div>
        ) : (
          <div className="relative w-full">
            <svg
              viewBox={`0 0 ${width} ${height}`}
              className="h-auto w-full overflow-visible select-none"
              role="img"
              aria-label="Procurement spend flow trend chart"
            >
              {/* Horizontal Gridlines & Y-axis ticks */}
              {yTicks.map((ratio) => {
                const y = padTop + plotH - ratio * plotH;
                const tickVal = ratio * maxValue;
                return (
                  <g key={ratio}>
                    <line
                      x1={padLeft}
                      x2={width - padRight}
                      y1={y}
                      y2={y}
                      stroke="currentColor"
                      strokeOpacity={ratio === 0 ? 0.22 : 0.1}
                      strokeDasharray={ratio === 0 ? undefined : "3 3"}
                    />
                    <text
                      x={padLeft - 8}
                      y={y + 3.5}
                      textAnchor="end"
                      className="fill-muted-foreground text-[10px] font-mono"
                    >
                      {formatCompactMoney(tickVal)}
                    </text>
                  </g>
                );
              })}

              {/* Grouped Period Bars */}
              {series.map((bucket, idx) => {
                const slotStart = padLeft + idx * slotWidth;
                const centerX = slotStart + slotWidth / 2;
                const totalBarsWidth =
                  activeKeys.length * barWidth + (activeKeys.length - 1) * 2;
                const barsStartX = centerX - totalBarsWidth / 2;
                const isHovered = hoveredIndex === idx;

                return (
                  <g
                    key={bucket.bucketKey}
                    onMouseEnter={() => setHoveredIndex(idx)}
                    onMouseLeave={() => setHoveredIndex(null)}
                    className="cursor-pointer"
                  >
                    {/* Hover column highlight */}
                    <rect
                      x={slotStart + 2}
                      y={padTop}
                      width={Math.max(slotWidth - 4, 8)}
                      height={plotH}
                      rx={4}
                      fill="currentColor"
                      fillOpacity={isHovered ? 0.06 : 0}
                    />

                    {activeKeys.map((meta, barIdx) => {
                      const rawVal = Number(bucket[meta.key] ?? 0);
                      const barH = Math.max(0, (rawVal / maxValue) * plotH);
                      const x = barsStartX + barIdx * (barWidth + 2);
                      const y = padTop + plotH - barH;
                      return (
                        <rect
                          key={meta.key}
                          x={x}
                          y={y}
                          width={barWidth}
                          height={barH}
                          rx={2}
                          fill={meta.color}
                          fillOpacity={isHovered ? 1 : 0.85}
                        />
                      );
                    })}

                    {/* X-axis label (primary + optional secondary AD/BS hint) */}
                    {(series.length <= 12 || idx % Math.ceil(series.length / 8) === 0) && (
                      <text
                        x={centerX}
                        y={padTop + plotH + 16}
                        textAnchor="middle"
                        className="fill-foreground text-[10px] font-medium"
                      >
                        {bucket.label.length > 12
                          ? bucket.label.slice(0, 12)
                          : bucket.label}
                      </text>
                    )}
                    {series.length <= 12 &&
                      bucket.secondaryLabel &&
                      bucket.secondaryLabel !== bucket.label && (
                        <text
                          x={centerX}
                          y={padTop + plotH + 29}
                          textAnchor="middle"
                          className="fill-muted-foreground text-[9px]"
                        >
                          {bucket.secondaryLabel}
                        </text>
                      )}
                  </g>
                );
              })}

              {/* Overlaid Trend Polyline */}
              {trendPoints && (
                <polyline
                  fill="none"
                  stroke="#f59e0b"
                  strokeWidth={2}
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  points={trendPoints}
                  className="pointer-events-none"
                />
              )}
              {series.length >= 2 &&
                series.map((bucket, idx) => {
                  const cx = padLeft + idx * slotWidth + slotWidth / 2;
                  const val = Number(bucket[lineKey] ?? 0);
                  const cy = padTop + plotH - (val / maxValue) * plotH;
                  return (
                    <circle
                      key={`pt-${bucket.bucketKey}`}
                      cx={cx}
                      cy={cy}
                      r={hoveredIndex === idx ? 4.5 : 2.8}
                      fill="#f59e0b"
                      stroke="white"
                      strokeWidth={1.2}
                      className="pointer-events-none"
                    />
                  );
                })}
            </svg>

            {/* Interactive Hover Summary Footer / Tooltip Strip */}
            <div className="mt-2 min-h-[40px] rounded-lg border border-border/60 bg-muted/30 px-3 py-2 text-xs">
              {hoveredBucket ? (
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="font-semibold text-foreground">
                    {hoveredBucket.label}{" "}
                    {hoveredBucket.secondaryLabel !== hoveredBucket.label && (
                      <span className="font-normal text-muted-foreground">
                        ({hoveredBucket.secondaryLabel})
                      </span>
                    )}
                  </div>
                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1 font-mono text-[11px]">
                    <span className="text-sky-700 dark:text-sky-400">
                      PO: {formatMoney(hoveredBucket.poCommitted, currency)}
                    </span>
                    <span className="text-teal-700 dark:text-teal-400">
                      GRN: {formatMoney(hoveredBucket.grnReceived, currency)}
                    </span>
                    <span className="text-blue-700 dark:text-blue-400">
                      Inv: {formatMoney(hoveredBucket.invoicedSpend, currency)}
                    </span>
                    <span className="text-emerald-700 dark:text-emerald-400">
                      Paid: {formatMoney(hoveredBucket.paymentsDisbursed, currency)}
                    </span>
                    {hoveredBucket.returnsPosted > 0 && (
                      <span className="text-rose-700 dark:text-rose-400">
                        Ret: {formatMoney(hoveredBucket.returnsPosted, currency)}
                      </span>
                    )}
                  </div>
                </div>
              ) : (
                <div className="flex items-center justify-between text-muted-foreground">
                  <span>
                    Hover over any period bar above to inspect exact commitment, receipt, billing, and payment figures.
                  </span>
                  <span className="hidden items-center gap-1.5 sm:inline-flex">
                    <span className="size-2 rounded-full bg-amber-500" />
                    <span>Trend line tracks {SERIES_META.find((m) => m.key === lineKey)?.label}</span>
                  </span>
                </div>
              )}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
