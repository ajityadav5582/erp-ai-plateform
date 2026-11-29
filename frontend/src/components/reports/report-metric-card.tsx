"use client";

import * as React from "react";
import { type LucideIcon } from "lucide-react";
import { Card, CardContent } from "@/components/ui/card";
import { cn } from "@/lib/utils";

export interface ReportMetricCardProps {
  title: string;
  value: string | number;
  subtitle?: string;
  icon?: LucideIcon;
  variant?: "default" | "primary" | "warning" | "success" | "purple";
  className?: string;
}

const VARIANT_STYLES = {
  default: {
    border: "border-border/70 hover:border-border",
    badge: "bg-muted text-foreground",
    iconBg: "bg-muted text-muted-foreground",
    valueText: "text-foreground",
  },
  primary: {
    border: "border-primary/25 hover:border-primary/50 bg-primary/[0.02]",
    badge: "bg-primary/10 text-primary",
    iconBg: "bg-primary/10 text-primary",
    valueText: "text-primary dark:text-primary-foreground",
  },
  success: {
    border: "border-emerald-500/25 hover:border-emerald-500/50 bg-emerald-500/[0.02]",
    badge: "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400",
    iconBg: "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400",
    valueText: "text-emerald-700 dark:text-emerald-300",
  },
  warning: {
    border: "border-amber-500/25 hover:border-amber-500/50 bg-amber-500/[0.02]",
    badge: "bg-amber-500/10 text-amber-600 dark:text-amber-400",
    iconBg: "bg-amber-500/10 text-amber-600 dark:text-amber-400",
    valueText: "text-amber-700 dark:text-amber-300",
  },
  purple: {
    border: "border-indigo-500/25 hover:border-indigo-500/50 bg-indigo-500/[0.02]",
    badge: "bg-indigo-500/10 text-indigo-600 dark:text-indigo-400",
    iconBg: "bg-indigo-500/10 text-indigo-600 dark:text-indigo-400",
    valueText: "text-indigo-700 dark:text-indigo-300",
  },
};

export function ReportMetricCard({
  title,
  value,
  subtitle,
  icon: Icon,
  variant = "default",
  className,
}: ReportMetricCardProps) {
  const styles = VARIANT_STYLES[variant];

  return (
    <Card
      className={cn(
        "rounded-xl border transition-all duration-200 shadow-xs hover:shadow-md",
        styles.border,
        className
      )}
    >
      <CardContent className="p-4 sm:p-5">
        <div className="flex items-center justify-between gap-2 mb-2 sm:mb-2.5">
          <span className="text-xs sm:text-sm font-medium text-muted-foreground truncate">
            {title}
          </span>
          {Icon && (
            <div className={cn("flex size-8 sm:size-9 items-center justify-center rounded-xl shrink-0 transition-colors", styles.iconBg)}>
              <Icon className="size-4 sm:size-4.5" />
            </div>
          )}
        </div>
        <div className="space-y-1">
          <div className={cn("text-2xl sm:text-3xl font-bold tracking-tight truncate", styles.valueText)}>
            {value}
          </div>
          {subtitle && (
            <p className="text-xs text-muted-foreground truncate">
              {subtitle}
            </p>
          )}
        </div>
      </CardContent>
    </Card>
  );
}

