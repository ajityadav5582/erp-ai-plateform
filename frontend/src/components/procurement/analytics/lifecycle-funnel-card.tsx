"use client";

import * as React from "react";
import { GitMerge, Lock } from "lucide-react";
import type { LifecycleStage } from "@/services/procurement-analytics.service";
import { formatCurrencyTotals } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";

interface LifecycleFunnelCardProps {
  stages: LifecycleStage[];
  isLoading: boolean;
}

const STAGE_BAR_COLORS = [
  "bg-amber-500",
  "bg-emerald-500",
  "bg-sky-600",
  "bg-teal-600",
  "bg-blue-700",
  "bg-indigo-600",
];

export function LifecycleFunnelCard({
  stages,
  isLoading,
}: LifecycleFunnelCardProps) {
  const maxCount = React.useMemo(() => {
    const counts = stages
      .filter((s) => s.authorized)
      .map((s) => s.documentCount);
    return Math.max(1, ...counts);
  }, [stages]);

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <CardTitle className="flex items-center gap-2 text-base font-semibold">
          <GitMerge className="size-4 text-primary" />
          <span>Lifecycle Conversion Funnel</span>
        </CardTitle>
        <CardDescription className="text-xs">
          Period volume, conversion rate, and average stage transition time.
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-3.5 pt-4">
        {isLoading ? (
          <div className="space-y-3">
            {Array.from({ length: 6 }).map((_, idx) => (
              <Skeleton key={idx} className="h-11 w-full rounded-md" />
            ))}
          </div>
        ) : (
          stages.map((stage, idx) => {
            const widthPercent = stage.authorized
              ? Math.max(
                  stage.documentCount > 0 ? 8 : 0,
                  Math.round((stage.documentCount / maxCount) * 100)
                )
              : 0;
            const barClass =
              STAGE_BAR_COLORS[idx % STAGE_BAR_COLORS.length] ?? "bg-primary";

            return (
              <div key={stage.stageKey} className="space-y-1.5">
                <div className="flex items-center justify-between gap-2 text-xs">
                  <div className="flex min-w-0 items-center gap-2">
                    <span className="truncate font-medium text-foreground">
                      {stage.label}
                    </span>
                    {stage.authorized && stage.conversionRatePercent != null && (
                      <span className="rounded bg-muted px-1.5 py-0.5 font-mono text-[10px] font-semibold text-muted-foreground">
                        {stage.conversionRatePercent}%
                      </span>
                    )}
                    {stage.authorized && stage.avgLeadDays != null && (
                      <span className="text-[10px] text-muted-foreground">
                        ~{stage.avgLeadDays}d
                      </span>
                    )}
                  </div>

                  {stage.authorized ? (
                    <div className="shrink-0 text-right font-mono text-xs">
                      <span className="font-semibold text-foreground">
                        {stage.documentCount}
                      </span>
                      {stage.amountByCurrency.length > 0 && (
                        <span className="ml-1.5 text-[10px] text-muted-foreground">
                          ({formatCurrencyTotals(stage.amountByCurrency)})
                        </span>
                      )}
                    </div>
                  ) : (
                    <span className="inline-flex items-center gap-1 text-[10px] text-muted-foreground">
                      <Lock className="size-3" /> Restricted
                    </span>
                  )}
                </div>

                <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className={`h-full rounded-full transition-all duration-300 ${barClass}`}
                    style={{ width: `${widthPercent}%` }}
                  />
                </div>
              </div>
            );
          })
        )}
      </CardContent>
    </Card>
  );
}
