"use client";

import * as React from "react";
import { Building2, Lock, Monitor, UserCheck } from "lucide-react";
import type {
  BranchComparisonRow,
  CashierScorecardRow,
  RegisterPerformanceRow,
} from "@/services/pos-analytics.service";
import {
  formatPosMoney,
  formatPosPercent,
  formatPosVariance,
} from "@/lib/pos-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

type LeaderboardTab = "registers" | "cashiers" | "branches";

interface BranchLookupItem {
  id: number;
  branchName: string;
  branchCode?: string;
}

interface RegisterCashierCardProps {
  registers: RegisterPerformanceRow[];
  cashiers: CashierScorecardRow[];
  branches: BranchComparisonRow[];
  availableBranches: BranchLookupItem[];
  companyWide: boolean;
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

export function RegisterCashierCard({
  registers,
  cashiers,
  branches,
  availableBranches,
  companyWide,
  currency,
  authorized,
  isLoading,
}: RegisterCashierCardProps) {
  const [tab, setTab] = React.useState<LeaderboardTab>("registers");

  const branchMap = React.useMemo(() => {
    const map = new Map<number, BranchLookupItem>();
    for (const b of availableBranches) map.set(b.id, b);
    return map;
  }, [availableBranches]);

  const effectiveTab = tab === "branches" && !companyWide ? "registers" : tab;

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <Monitor className="size-4 text-primary" />
              <span>Registers, Cashiers &amp; Branches</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Terminal throughput, cashier void/variance control, and store comparisons ({currency}).
            </CardDescription>
          </div>

          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={() => setTab("registers")}
              className={cn(
                "rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
                effectiveTab === "registers"
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/60 text-muted-foreground hover:bg-muted"
              )}
            >
              Registers ({registers.length})
            </button>
            <button
              type="button"
              onClick={() => setTab("cashiers")}
              className={cn(
                "rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
                effectiveTab === "cashiers"
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/60 text-muted-foreground hover:bg-muted"
              )}
            >
              Cashiers ({cashiers.length})
            </button>
            {companyWide && (
              <button
                type="button"
                onClick={() => setTab("branches")}
                className={cn(
                  "rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
                  effectiveTab === "branches"
                    ? "bg-primary text-primary-foreground shadow-sm"
                    : "bg-muted/60 text-muted-foreground hover:bg-muted"
                )}
              >
                Branches ({branches.length})
              </button>
            )}
          </div>
        </div>
      </CardHeader>

      <CardContent className="p-0">
        {isLoading ? (
          <div className="space-y-3 p-4">
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
          </div>
        ) : !authorized ? (
          <div className="flex items-center justify-center gap-2 py-12 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>Register or transaction view permission required.</span>
          </div>
        ) : effectiveTab === "registers" ? (
          registers.length === 0 ? (
            <p className="py-10 text-center text-xs text-muted-foreground">
              No registers found in the selected scope.
            </p>
          ) : (
            <div className="divide-y divide-border/50">
              {registers.map((reg) => (
                <div
                  key={reg.registerId}
                  className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
                >
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="text-xs font-semibold text-foreground">
                        {reg.registerName}
                      </span>
                      <span className="font-mono text-[10px] text-muted-foreground">
                        {reg.registerCode}
                      </span>
                      {reg.hasOpenSession && (
                        <span className="rounded-full bg-emerald-500/15 px-1.5 py-0.2 text-[10px] font-semibold text-emerald-700 dark:text-emerald-300">
                          OPEN SHIFT
                        </span>
                      )}
                    </div>
                    <p className="mt-0.5 text-[11px] text-muted-foreground tabular-nums">
                      {reg.warehouseName || "Warehouse"} · {reg.billCount} bills · ATV{" "}
                      {formatPosMoney(reg.avgTicketValue, currency)}
                      {reg.voidCount > 0 ? ` · ${reg.voidCount} voids` : ""}
                    </p>
                  </div>
                  <div className="shrink-0 text-right tabular-nums">
                    <p className="text-xs font-bold text-foreground">
                      {formatPosMoney(reg.netSales, currency)}
                    </p>
                    <p className="text-[10px] text-muted-foreground">
                      {formatPosPercent(reg.sharePercent)} share
                    </p>
                  </div>
                </div>
              ))}
            </div>
          )
        ) : effectiveTab === "cashiers" ? (
          cashiers.length === 0 ? (
            <p className="py-10 text-center text-xs text-muted-foreground">
              No cashier sales recorded in this period.
            </p>
          ) : (
            <div className="divide-y divide-border/50">
              {cashiers.map((c) => (
                <div
                  key={c.cashierId}
                  className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <UserCheck className="size-3.5 shrink-0 text-primary" />
                      <span className="truncate text-xs font-semibold text-foreground">
                        {c.cashierName}
                      </span>
                      <span
                        className={cn(
                          "rounded px-1.5 py-0.2 text-[10px] font-semibold",
                          c.voidRatePercent >= 10
                            ? "bg-rose-500/15 text-rose-700 dark:text-rose-300"
                            : "bg-muted text-muted-foreground"
                        )}
                      >
                        {formatPosPercent(c.voidRatePercent)} void
                      </span>
                    </div>
                    <p className="mt-0.5 text-[11px] text-muted-foreground tabular-nums">
                      {c.completedBills} bills · ATV {formatPosMoney(c.avgTicketValue, currency)} ·{" "}
                      {c.sessionsCount} shifts · Variance {formatPosVariance(c.netCashVariance)}
                    </p>
                  </div>
                  <div className="shrink-0 text-right tabular-nums">
                    <p className="text-xs font-bold text-foreground">
                      {formatPosMoney(c.grossSales, currency)}
                    </p>
                    <p className="text-[10px] text-muted-foreground">
                      Disc {formatPosMoney(c.discountAmount, currency)}
                    </p>
                  </div>
                </div>
              ))}
            </div>
          )
        ) : branches.length === 0 ? (
          <p className="py-10 text-center text-xs text-muted-foreground">
            No branch breakdown available.
          </p>
        ) : (
          <div className="divide-y divide-border/50">
            {branches.map((b) => {
              const info = b.branchId != null ? branchMap.get(b.branchId) : undefined;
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
                  className="flex items-center justify-between gap-3 px-4 py-2.5 hover:bg-muted/20"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <Building2 className="size-3.5 shrink-0 text-muted-foreground" />
                      <span className="truncate text-xs font-semibold text-foreground">
                        {label}
                      </span>
                    </div>
                    <p className="mt-0.5 text-[11px] text-muted-foreground tabular-nums">
                      {b.completedBills} bills · ATV {formatPosMoney(b.avgTicketValue, currency)} ·{" "}
                      {b.voidCount} voids · {b.returnCount} returns
                    </p>
                  </div>
                  <div className="shrink-0 text-right tabular-nums">
                    <p className="text-xs font-bold text-foreground">
                      {formatPosMoney(b.netSales, currency)}
                    </p>
                    <p className="text-[10px] text-muted-foreground">
                      {formatPosPercent(b.sharePercent)} share
                    </p>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
