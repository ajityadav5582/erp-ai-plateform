"use client";

import * as React from "react";
import { AlertCircle, AlertTriangle, Building2, RefreshCw } from "lucide-react";
import { getApiErrorMessage } from "@/services/error-handler";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";

interface BranchScopeBadgeProps {
  activeBranchId: number | null;
  activeBranchName?: string | null;
  fallbackLabel?: string;
}

export function BranchScopeBadge({
  activeBranchId,
  activeBranchName,
  fallbackLabel = "All Branches / No Branch Selected",
}: BranchScopeBadgeProps) {
  return (
    <Badge variant="outline" className="w-fit gap-1.5 text-xs font-medium print:hidden">
      <Building2 className="h-3.5 w-3.5 text-muted-foreground" />
      <span>
        {activeBranchId
          ? `Branch: ${activeBranchName || `#${activeBranchId}`}`
          : fallbackLabel}
      </span>
    </Badge>
  );
}

interface BranchRequiredBannerProps {
  title?: string;
  description?: string;
}

export function BranchRequiredBanner({
  title = "Active Branch Required",
  description = "Select an active branch from the header switcher before viewing or exporting this branch-scoped report.",
}: BranchRequiredBannerProps) {
  return (
    <Card className="p-4 border-amber-500/40 bg-amber-500/10 flex items-start gap-3 print:hidden">
      <AlertTriangle className="h-5 w-5 text-amber-600 shrink-0 mt-0.5" />
      <div className="space-y-1">
        <p className="text-sm font-semibold text-foreground">{title}</p>
        <p className="text-xs text-muted-foreground">{description}</p>
      </div>
    </Card>
  );
}

interface ReportErrorBannerProps {
  error?: unknown;
  fallbackMessage?: string;
  onRetry?: () => void;
}

export function ReportErrorBanner({
  error,
  fallbackMessage = "Could not load report data for the selected branch.",
  onRetry,
}: ReportErrorBannerProps) {
  const message = getApiErrorMessage(error, fallbackMessage);
  return (
    <Card className="p-4 border-destructive/40 bg-destructive/5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 print:hidden">
      <div className="flex items-start gap-2.5 text-destructive">
        <AlertCircle className="h-5 w-5 shrink-0 mt-0.5" />
        <div>
          <p className="text-sm font-semibold">Failed to load report</p>
          <p className="text-xs">{message}</p>
        </div>
      </div>
      {onRetry && (
        <Button type="button" variant="outline" size="sm" onClick={onRetry}>
          <RefreshCw className="h-3.5 w-3.5 mr-1.5" />
          Retry
        </Button>
      )}
    </Card>
  );
}
