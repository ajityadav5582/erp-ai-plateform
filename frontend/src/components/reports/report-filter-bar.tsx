"use client";

import * as React from "react";
import { Search, X, Calendar } from "lucide-react";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export interface DatePreset {
  label: string;
  value: string;
}

export interface ReportFilterBarProps {
  searchTerm: string;
  onSearchChange: (value: string) => void;
  searchPlaceholder?: string;
  presets?: DatePreset[];
  activePreset?: string;
  onPresetSelect?: (presetValue: string) => void;
  extraFilters?: React.ReactNode;
  rightSlot?: React.ReactNode;
  className?: string;
}

export function ReportFilterBar({
  searchTerm,
  onSearchChange,
  searchPlaceholder = "Search by bill no, PAN, buyer name...",
  presets,
  activePreset,
  onPresetSelect,
  extraFilters,
  rightSlot,
  className,
}: ReportFilterBarProps) {
  return (
    <div
      className={cn(
        "flex flex-col gap-3 rounded-xl border border-border/80 bg-card p-3 shadow-2xs print:hidden",
        className
      )}
    >
      <div className="flex flex-col md:flex-row items-stretch md:items-center justify-between gap-3">
        {/* Search Input with Instant Clear */}
        <div className="relative flex-1 min-w-[200px]">
          <Search className="absolute left-3 top-1/2 -translate-y-1/2 size-4 text-muted-foreground pointer-events-none" />
          <Input
            type="text"
            placeholder={searchPlaceholder}
            value={searchTerm}
            onChange={(e) => onSearchChange(e.target.value)}
            className="h-9 pl-9 pr-8 text-xs bg-background/50 focus:bg-background"
          />
          {searchTerm && (
            <button
              type="button"
              onClick={() => onSearchChange("")}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 size-4 text-muted-foreground hover:text-foreground flex items-center justify-center rounded-full"
              aria-label="Clear search"
            >
              <X className="size-3" />
            </button>
          )}
        </div>

        {/* Date Presets (Scrollable on small mobile) */}
        {presets && presets.length > 0 && onPresetSelect && (
          <div className="flex items-center gap-1 overflow-x-auto pb-1 md:pb-0 scrollbar-none">
            <span className="text-[11px] font-medium text-muted-foreground flex items-center gap-1 mr-1 shrink-0">
              <Calendar className="size-3" /> Period:
            </span>
            {presets.map((p) => {
              const isActive = activePreset === p.value;
              return (
                <Button
                  key={p.value}
                  type="button"
                  variant={isActive ? "default" : "outline"}
                  size="sm"
                  onClick={() => onPresetSelect(p.value)}
                  className={cn(
                    "h-7 text-xs font-medium px-2.5 shrink-0 rounded-md transition-colors",
                    isActive ? "shadow-2xs" : "text-muted-foreground hover:text-foreground"
                  )}
                >
                  {p.label}
                </Button>
              );
            })}
          </div>
        )}

        {/* View Toggle / Additional slot on Right */}
        {rightSlot && (
          <div className="flex items-center gap-2 self-end md:self-auto shrink-0">
            {rightSlot}
          </div>
        )}
      </div>

      {/* Extra Filters row (e.g. BS Dates, Month selector, Warehouse) */}
      {extraFilters && (
        <div className="flex flex-wrap items-center gap-2.5 pt-2 border-t border-border/60 text-xs">
          {extraFilters}
        </div>
      )}
    </div>
  );
}

