"use client";

import * as React from "react";
import { Building2, Calendar, Layers } from "lucide-react";
import { Button } from "@/components/ui/button";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import type { AnalyticsGranularity } from "@/services/procurement-analytics.service";
import { cn } from "@/lib/utils";

export type ProcurementPeriodPreset =
  | "last-30"
  | "bs-month"
  | "last-6-months"
  | "fy"
  | "custom";

export interface ProcurementAnalyticsFiltersProps {
  preset: ProcurementPeriodPreset;
  onPresetSelect: (preset: Exclude<ProcurementPeriodPreset, "custom">) => void;
  from: string;
  to: string;
  onFromChange: (adDate: string) => void;
  onToChange: (adDate: string) => void;
  granularity: AnalyticsGranularity;
  onGranularityChange: (granularity: AnalyticsGranularity) => void;
  canViewCompanyWide: boolean;
  companyWide: boolean;
  onCompanyWideChange: (companyWide: boolean) => void;
  activeBranchName: string | null;
  activeBranchId: number | null;
  availableCurrencies: string[];
  chartCurrency: string;
  onCurrencyChange: (currency: string) => void;
}

const PRESETS: { value: Exclude<ProcurementPeriodPreset, "custom">; label: string }[] = [
  { value: "last-30", label: "Last 30d" },
  { value: "bs-month", label: "This BS Month" },
  { value: "last-6-months", label: "6 Months" },
  { value: "fy", label: "Current FY" },
];

const GRANULARITIES: { value: AnalyticsGranularity; label: string }[] = [
  { value: "BS_MONTH", label: "BS Month" },
  { value: "AD_MONTH", label: "AD Month" },
  { value: "WEEK", label: "Weekly" },
];

export function ProcurementAnalyticsFilters({
  preset,
  onPresetSelect,
  from,
  to,
  onFromChange,
  onToChange,
  granularity,
  onGranularityChange,
  canViewCompanyWide,
  companyWide,
  onCompanyWideChange,
  activeBranchName,
  activeBranchId,
  availableCurrencies,
  chartCurrency,
  onCurrencyChange,
}: ProcurementAnalyticsFiltersProps) {
  return (
    <div className="flex flex-col gap-3 rounded-xl border border-border/80 bg-card p-3.5 shadow-xs">
      <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
        {/* Period Presets + Custom AD/BS Range */}
        <div className="flex flex-wrap items-center gap-1.5">
          <span className="mr-1 flex items-center gap-1 text-xs font-medium text-muted-foreground">
            <Calendar className="size-3.5" />
            <span>Period:</span>
          </span>
          {PRESETS.map((item) => {
            const active = preset === item.value;
            return (
              <Button
                key={item.value}
                type="button"
                size="sm"
                variant={active ? "default" : "outline"}
                onClick={() => onPresetSelect(item.value)}
                className={cn(
                  "h-7 px-2.5 text-xs font-medium",
                  !active && "text-muted-foreground hover:text-foreground"
                )}
              >
                {item.label}
              </Button>
            );
          })}
        </div>

        {/* Date Pickers */}
        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-1.5">
            <span className="text-xs text-muted-foreground">From</span>
            <NepaliDatePicker
              value={from}
              onChange={onFromChange}
              placeholder="Start date"
              className="h-8 w-[180px] text-xs"
            />
          </div>
          <div className="flex items-center gap-1.5">
            <span className="text-xs text-muted-foreground">To</span>
            <NepaliDatePicker
              value={to}
              onChange={onToChange}
              placeholder="End date"
              className="h-8 w-[180px] text-xs"
            />
          </div>
        </div>
      </div>

      {/* Bottom Control Row: Granularity, Branch/All-Branches Toggle, Chart Currency */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/60 pt-2.5">
        <div className="flex flex-wrap items-center gap-3">
          {/* Granularity Selector */}
          <div className="flex items-center gap-1 rounded-lg border border-border bg-muted/40 p-0.5">
            <span className="px-2 text-[11px] font-medium text-muted-foreground">
              Bucket:
            </span>
            {GRANULARITIES.map((g) => {
              const active = granularity === g.value;
              return (
                <button
                  key={g.value}
                  type="button"
                  onClick={() => onGranularityChange(g.value)}
                  className={cn(
                    "rounded-md px-2.5 py-1 text-xs font-medium transition-colors",
                    active
                      ? "bg-background text-foreground shadow-2xs"
                      : "text-muted-foreground hover:text-foreground"
                  )}
                >
                  {g.label}
                </button>
              );
            })}
          </div>

          {/* Currency selector when multiple currencies exist */}
          {availableCurrencies.length > 1 && (
            <div className="flex items-center gap-1 rounded-lg border border-border bg-muted/40 p-0.5">
              <span className="px-2 text-[11px] font-medium text-muted-foreground">
                Chart Currency:
              </span>
              {availableCurrencies.map((curr) => {
                const active = chartCurrency === curr;
                return (
                  <button
                    key={curr}
                    type="button"
                    onClick={() => onCurrencyChange(curr)}
                    className={cn(
                      "rounded-md px-2 py-1 font-mono text-xs font-medium transition-colors",
                      active
                        ? "bg-primary text-primary-foreground shadow-2xs"
                        : "text-muted-foreground hover:text-foreground"
                    )}
                  >
                    {curr}
                  </button>
                );
              })}
            </div>
          )}
        </div>

        {/* Company-Wide vs Selected Branch Toggle (Only for Owners / Tenant Admins) */}
        {canViewCompanyWide && (
          <div className="flex items-center gap-1 rounded-lg border border-border bg-muted/40 p-0.5">
            <button
              type="button"
              disabled={!activeBranchId}
              onClick={() => onCompanyWideChange(false)}
              className={cn(
                "inline-flex items-center gap-1.5 rounded-md px-2.5 py-1 text-xs font-medium transition-colors",
                !companyWide
                  ? "bg-background text-foreground shadow-2xs"
                  : "text-muted-foreground hover:text-foreground disabled:opacity-50"
              )}
            >
              <Building2 className="size-3.5" />
              <span>
                {activeBranchName
                  ? activeBranchName
                  : activeBranchId
                    ? `Branch #${activeBranchId}`
                    : "Selected Branch"}
              </span>
            </button>
            <button
              type="button"
              onClick={() => onCompanyWideChange(true)}
              className={cn(
                "inline-flex items-center gap-1.5 rounded-md px-2.5 py-1 text-xs font-medium transition-colors",
                companyWide
                  ? "bg-primary text-primary-foreground shadow-2xs"
                  : "text-muted-foreground hover:text-foreground"
              )}
            >
              <Layers className="size-3.5" />
              <span>All Branches</span>
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
