"use client";

import * as React from "react";
import { LayoutGrid, Table as TableIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export type ReportViewMode = "table" | "cards";

export interface ReportViewToggleProps {
  value: ReportViewMode;
  onChange: (mode: ReportViewMode) => void;
  className?: string;
  rowCount?: number;
}

export function ReportViewToggle({
  value,
  onChange,
  className,
  rowCount,
}: ReportViewToggleProps) {
  return (
    <div
      className={cn(
        "inline-flex items-center gap-1 rounded-lg border border-border/80 bg-muted/40 p-1 text-xs sm:text-sm print:hidden shadow-2xs",
        className
      )}
      role="group"
      aria-label="View Mode"
    >
      <Button
        type="button"
        variant="ghost"
        size="sm"
        onClick={() => onChange("table")}
        className={cn(
          "h-8 px-2.5 text-xs sm:text-sm font-medium gap-1.5 transition-all rounded-md",
          value === "table"
            ? "bg-background text-foreground shadow-xs font-semibold"
            : "text-muted-foreground hover:text-foreground"
        )}
        title="Dense Table View (Desktop & Tablet)"
      >
        <TableIcon className="size-4" />
        <span className="hidden sm:inline">Table</span>
      </Button>

      <Button
        type="button"
        variant="ghost"
        size="sm"
        onClick={() => onChange("cards")}
        className={cn(
          "h-8 px-2.5 text-xs sm:text-sm font-medium gap-1.5 transition-all rounded-md",
          value === "cards"
            ? "bg-background text-foreground shadow-xs font-semibold"
            : "text-muted-foreground hover:text-foreground"
        )}
        title="Touch-friendly Card View (Mobile & Tablet)"
      >
        <LayoutGrid className="size-4" />
        <span className="hidden sm:inline">Cards</span>
      </Button>

      {rowCount !== undefined && (
        <span className="text-xs text-muted-foreground px-2 hidden md:inline border-l border-border/60">
          {rowCount} {rowCount === 1 ? "row" : "rows"}
        </span>
      )}
    </div>
  );
}

