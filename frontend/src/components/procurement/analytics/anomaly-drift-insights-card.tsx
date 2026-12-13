"use client";

import * as React from "react";
import Link from "next/link";
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  CheckCircle2,
  Clock,
  Lock,
  Sparkles,
} from "lucide-react";
import type {
  LeadTimeDriftAlert,
  PriceCreepAlert,
  ProcurementInsightAlert,
} from "@/services/procurement-analytics.service";
import {
  formatDate,
  formatMoney,
  formatPercentage,
  formatQuantity,
} from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

type IntelligenceTab = "insights" | "priceCreep" | "leadDrift";

interface AnomalyDriftInsightsCardProps {
  insightAlerts: ProcurementInsightAlert[];
  priceCreepAlerts: PriceCreepAlert[];
  leadTimeDriftAlerts: LeadTimeDriftAlert[];
  currency: string;
  invoicesAuthorized: boolean;
  leadDriftAuthorized: boolean;
  isLoading: boolean;
}

function severityBadge(severity: string) {
  return severity === "HIGH"
    ? "bg-rose-500/15 text-rose-700 dark:text-rose-300"
    : "bg-amber-500/15 text-amber-700 dark:text-amber-300";
}

export function AnomalyDriftInsightsCard({
  insightAlerts,
  priceCreepAlerts,
  leadTimeDriftAlerts,
  currency,
  invoicesAuthorized,
  leadDriftAuthorized,
  isLoading,
}: AnomalyDriftInsightsCardProps) {
  const [tab, setTab] = React.useState<IntelligenceTab>("insights");

  const tabs: Array<{
    key: IntelligenceTab;
    label: string;
    count: number;
  }> = [
    { key: "insights", label: "Anomalies & Insights", count: insightAlerts.length },
    { key: "priceCreep", label: "Price Creep", count: priceCreepAlerts.length },
    { key: "leadDrift", label: "Lead Drift", count: leadTimeDriftAlerts.length },
  ];

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <Sparkles className="size-4 text-primary" />
              <span>Risk, Price Creep &amp; Lead-Time Watch</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Rule-based spend anomalies, unit inflation (&ge;5%), and supplier delivery drift vs. prior period ({currency}).
            </CardDescription>
          </div>
        </div>

        <div className="mt-2.5 flex flex-wrap gap-1.5">
          {tabs.map((item) => (
            <button
              key={item.key}
              type="button"
              onClick={() => setTab(item.key)}
              className={cn(
                "inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
                tab === item.key
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/60 text-muted-foreground hover:bg-muted hover:text-foreground"
              )}
            >
              <span>{item.label}</span>
              <span
                className={cn(
                  "rounded-full px-1.5 py-0.2 text-[10px] font-semibold tabular-nums",
                  tab === item.key
                    ? "bg-primary-foreground/20 text-primary-foreground"
                    : "bg-background/80 text-foreground"
                )}
              >
                {item.count}
              </span>
            </button>
          ))}
        </div>
      </CardHeader>

      <CardContent className="p-0">
        {isLoading ? (
          <div className="space-y-3 p-4">
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
          </div>
        ) : tab === "insights" ? (
          !invoicesAuthorized ? (
            <div className="flex items-center justify-center gap-2 py-12 text-xs text-muted-foreground">
              <Lock className="size-4" />
              <span>Purchase invoice view permission required for spend insights.</span>
            </div>
          ) : insightAlerts.length === 0 ? (
            <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
              <CheckCircle2 className="size-9 text-emerald-500/60" />
              <p className="mt-2 text-xs font-medium text-foreground">
                No abnormal spend spikes, non-PO concentration, or vendor lock-in detected.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-border/60">
              {insightAlerts.map((alert, idx) => (
                <div
                  key={`${alert.alertType}-${alert.documentId ?? idx}`}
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
                          severityBadge(alert.severity)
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
                    <div className="flex flex-wrap items-center gap-2 text-[10px] text-muted-foreground">
                      {alert.documentDate && (
                        <span>{formatDate(alert.documentDate)}</span>
                      )}
                      {alert.documentNumber && (
                        <Link
                          href="/purchase-invoices"
                          className="inline-flex items-center gap-0.5 font-medium text-primary hover:underline"
                        >
                          <span>{alert.documentNumber}</span>
                          <ArrowUpRight className="size-2.5" />
                        </Link>
                      )}
                    </div>
                  </div>
                  <div className="shrink-0 text-right">
                    <span className="text-xs font-bold tabular-nums text-foreground">
                      {formatMoney(alert.amount, currency)}
                    </span>
                  </div>
                </div>
              ))}
            </div>
          )
        ) : tab === "priceCreep" ? (
          !invoicesAuthorized ? (
            <div className="flex items-center justify-center gap-2 py-12 text-xs text-muted-foreground">
              <Lock className="size-4" />
              <span>Purchase invoice view permission required for price-creep tracking.</span>
            </div>
          ) : priceCreepAlerts.length === 0 ? (
            <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
              <Activity className="size-9 text-emerald-500/60" />
              <p className="mt-2 text-xs font-medium text-foreground">
                No items showed &ge;5% unit price inflation vs. the prior window.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-border/60">
              {priceCreepAlerts.map((item, idx) => (
                <div
                  key={item.itemId ?? `${item.itemCode}-${idx}`}
                  className="flex items-center justify-between gap-3 px-4 py-3 hover:bg-muted/20"
                >
                  <div className="min-w-0 space-y-0.5">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span
                        className={cn(
                          "rounded px-1.5 py-0.5 text-[10px] font-semibold",
                          severityBadge(item.severity)
                        )}
                      >
                        +{formatPercentage(item.changePercent)}
                      </span>
                      <span className="truncate text-xs font-semibold text-foreground">
                        {item.itemName || item.itemCode}
                      </span>
                      {item.itemCode && (
                        <span className="text-[10px] text-muted-foreground">
                          ({item.itemCode})
                        </span>
                      )}
                    </div>
                    <p className="text-[11px] text-muted-foreground tabular-nums">
                      Avg {formatMoney(item.previousAvgPrice, currency)} &rarr;{" "}
                      <span className="font-medium text-foreground">
                        {formatMoney(item.currentAvgPrice, currency)}
                      </span>{" "}
                      / {item.uomCode || "UNIT"} &middot; Qty{" "}
                      {formatQuantity(item.currentQuantity)} &middot;{" "}
                      {item.latestSupplierName || "Supplier"}
                    </p>
                  </div>
                  <div className="shrink-0 text-right">
                    <p className="text-[10px] text-muted-foreground">Cost Impact</p>
                    <p className="text-xs font-bold tabular-nums text-rose-600 dark:text-rose-400">
                      +{formatMoney(item.estimatedCostImpact, currency)}
                    </p>
                  </div>
                </div>
              ))}
            </div>
          )
        ) : !leadDriftAuthorized ? (
          <div className="flex items-center justify-center gap-2 py-12 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>Requires PO and Goods Receipt view permissions.</span>
          </div>
        ) : leadTimeDriftAlerts.length === 0 ? (
          <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
            <Clock className="size-9 text-emerald-500/60" />
            <p className="mt-2 text-xs font-medium text-foreground">
              Supplier lead times and on-time delivery remain stable.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-border/60">
            {leadTimeDriftAlerts.map((row, idx) => (
              <div
                key={row.supplierId ?? `${row.supplierName}-${idx}`}
                className="flex items-center justify-between gap-3 px-4 py-3 hover:bg-muted/20"
              >
                <div className="min-w-0 space-y-0.5">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span
                      className={cn(
                        "rounded px-1.5 py-0.5 text-[10px] font-semibold",
                        severityBadge(row.severity)
                      )}
                    >
                      {row.driftDays != null && row.driftDays > 0
                        ? `+${row.driftDays.toFixed(1)}d`
                        : row.severity}
                    </span>
                    <span className="truncate text-xs font-semibold text-foreground">
                      {row.supplierName}
                    </span>
                    <span className="text-[10px] text-muted-foreground">
                      ({row.deliveryCount} GRNs)
                    </span>
                  </div>
                  <p className="text-[11px] text-muted-foreground tabular-nums">
                    Lead time:{" "}
                    {row.previousAvgLeadDays != null
                      ? `${row.previousAvgLeadDays.toFixed(1)}d`
                      : "N/A"}{" "}
                    &rarr;{" "}
                    <span className="font-medium text-foreground">
                      {row.currentAvgLeadDays.toFixed(1)}d
                    </span>
                  </p>
                </div>
                <div className="shrink-0 text-right tabular-nums">
                  <p className="text-[10px] text-muted-foreground">On-Time</p>
                  <p
                    className={cn(
                      "text-xs font-bold",
                      row.currentOtdPercent != null && row.currentOtdPercent < 80
                        ? "text-rose-600 dark:text-rose-400"
                        : "text-foreground"
                    )}
                  >
                    {row.currentOtdPercent != null
                      ? formatPercentage(row.currentOtdPercent)
                      : "N/A"}
                  </p>
                </div>
              </div>
            ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
