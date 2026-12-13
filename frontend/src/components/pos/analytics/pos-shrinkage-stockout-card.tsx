"use client";

import * as React from "react";
import Link from "next/link";
import {
  AlertTriangle,
  ArrowUpRight,
  CheckCircle2,
  Lock,
  ShieldAlert,
} from "lucide-react";
import type {
  ShrinkageRiskAlert,
  StockoutRiskRow,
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

type WatchTab = "shrinkage" | "stockout";

interface PosShrinkageStockoutCardProps {
  shrinkageAlerts: ShrinkageRiskAlert[];
  stockoutRisks: StockoutRiskRow[];
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

function severityClasses(severity: string): string {
  switch (severity) {
    case "CRITICAL":
    case "HIGH":
      return "bg-rose-500/15 text-rose-700 dark:text-rose-300";
    default:
      return "bg-amber-500/15 text-amber-700 dark:text-amber-300";
  }
}

export function PosShrinkageStockoutCard({
  shrinkageAlerts,
  stockoutRisks,
  currency,
  authorized,
  isLoading,
}: PosShrinkageStockoutCardProps) {
  const [tab, setTab] = React.useState<WatchTab>("shrinkage");

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <ShieldAlert className="size-4 text-rose-600 dark:text-rose-400" />
              <span>Shrinkage Signals &amp; Stockout Cover</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Rule-based leakage detection (discounts, cashier voids, cash variance, off-hours, QR drop) and fast-mover stock cover.
            </CardDescription>
          </div>
        </div>

        <div className="mt-2.5 flex flex-wrap gap-1.5">
          <button
            type="button"
            onClick={() => setTab("shrinkage")}
            className={cn(
              "inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
              tab === "shrinkage"
                ? "bg-primary text-primary-foreground shadow-sm"
                : "bg-muted/60 text-muted-foreground hover:bg-muted"
            )}
          >
            <span>Shrinkage &amp; Leakage</span>
            <span
              className={cn(
                "rounded-full px-1.5 py-0.2 text-[10px] font-semibold tabular-nums",
                tab === "shrinkage"
                  ? "bg-primary-foreground/20 text-primary-foreground"
                  : "bg-background text-foreground"
              )}
            >
              {shrinkageAlerts.length}
            </span>
          </button>

          <button
            type="button"
            onClick={() => setTab("stockout")}
            className={cn(
              "inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
              tab === "stockout"
                ? "bg-primary text-primary-foreground shadow-sm"
                : "bg-muted/60 text-muted-foreground hover:bg-muted"
            )}
          >
            <span>Stockout Risks (&le;14d)</span>
            <span
              className={cn(
                "rounded-full px-1.5 py-0.2 text-[10px] font-semibold tabular-nums",
                tab === "stockout"
                  ? "bg-primary-foreground/20 text-primary-foreground"
                  : "bg-background text-foreground"
              )}
            >
              {stockoutRisks.length}
            </span>
          </button>
        </div>
      </CardHeader>

      <CardContent className="p-0">
        {isLoading ? (
          <div className="space-y-3 p-4">
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
          </div>
        ) : !authorized ? (
          <div className="flex items-center justify-center gap-2 py-12 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>POS transaction or session permission required.</span>
          </div>
        ) : tab === "shrinkage" ? (
          shrinkageAlerts.length === 0 ? (
            <div className="flex flex-col items-center justify-center p-8 text-center">
              <CheckCircle2 className="size-8 text-emerald-500/70" />
              <p className="mt-2 text-xs font-medium text-foreground">
                No shrinkage, void spike, off-hours, or drawer-leakage signals detected.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-border/60">
              {shrinkageAlerts.map((alert, idx) => (
                <div
                  key={`${alert.alertType}-${alert.referenceId ?? idx}`}
                  className="flex items-start justify-between gap-3 px-4 py-3 hover:bg-muted/20"
                >
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <AlertTriangle
                        className={cn(
                          "size-3.5 shrink-0",
                          alert.severity === "HIGH"
                            ? "text-rose-600 dark:text-rose-400"
                            : "text-amber-600 dark:text-amber-400"
                        )}
                      />
                      <span
                        className={cn(
                          "rounded px-1.5 py-0.5 text-[10px] font-semibold",
                          severityClasses(alert.severity)
                        )}
                      >
                        {alert.severity}
                      </span>
                      <span className="text-xs font-semibold text-foreground">
                        {alert.title}
                      </span>
                    </div>
                    <p className="text-[11px] text-muted-foreground">
                      {alert.description}
                    </p>
                    <p className="text-[10px] text-muted-foreground">
                      {alert.eventDate || ""}
                      {alert.referenceCode ? ` · ${alert.referenceCode}` : ""}
                    </p>
                  </div>
                  <span className="shrink-0 text-xs font-bold tabular-nums text-foreground">
                    {formatPosMoney(alert.impactAmount, currency)}
                  </span>
                </div>
              ))}
            </div>
          )
        ) : stockoutRisks.length === 0 ? (
          <div className="flex flex-col items-center justify-center p-8 text-center">
            <CheckCircle2 className="size-8 text-emerald-500/70" />
            <p className="mt-2 text-xs font-medium text-foreground">
              Fast-moving POS items have more than 14 days of warehouse cover.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-border/60">
            {stockoutRisks.map((row, idx) => (
              <div
                key={`${row.warehouseId}-${row.itemId ?? idx}`}
                className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
              >
                <div className="min-w-0 space-y-0.5">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span
                      className={cn(
                        "rounded px-1.5 py-0.5 text-[10px] font-semibold",
                        severityClasses(row.severity)
                      )}
                    >
                      {row.daysOfCover != null
                        ? `${row.daysOfCover.toFixed(1)}d cover`
                        : row.severity}
                    </span>
                    <span className="truncate text-xs font-semibold text-foreground">
                      {row.itemName || row.itemCode}
                    </span>
                  </div>
                  <p className="text-[11px] text-muted-foreground tabular-nums">
                    {row.warehouseName} · Stock{" "}
                    <strong className="text-foreground">
                      {row.availableStock} {row.uomCode}
                    </strong>{" "}
                    · Velocity {row.dailyVelocityUnits}/d
                    {row.reorderLevel > 0 ? ` · Reorder ${row.reorderLevel}` : ""}
                  </p>
                </div>
                <Link
                  href="/purchase-requisitions"
                  className="inline-flex shrink-0 items-center gap-1 rounded border border-border px-2 py-1 text-[11px] font-medium text-primary hover:bg-muted"
                >
                  <span>Reorder</span>
                  <ArrowUpRight className="size-3" />
                </Link>
              </div>
            ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
