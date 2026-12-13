"use client";

import * as React from "react";
import Link from "next/link";
import { ArrowLeft, RefreshCw, Building2, Calendar, type LucideIcon } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { BranchScopeBadge } from "@/components/common/branch-scope-status";

export interface ReportPageHeaderProps {
  title: string;
  subtitleNp?: string;
  description: string;
  badgeText?: string;
  badgeVariant?: "default" | "secondary" | "outline" | "destructive";
  icon: LucideIcon;
  backHref?: string;
  backLabel?: string;
  companyName?: string | null;
  companyType?: string | null;
  activeBranchId?: number | null;
  activeBranchName?: string | null;
  branchFallbackLabel?: string;
  fiscalYearActive?: boolean;
  onRefresh?: () => void;
  isRefreshing?: boolean;
  actions?: React.ReactNode;
}

export function ReportPageHeader({
  title,
  subtitleNp,
  description,
  badgeText,
  badgeVariant = "default",
  icon: Icon,
  backHref = "/reports",
  backLabel = "Back to Reports",
  companyName,
  companyType,
  activeBranchId,
  activeBranchName,
  branchFallbackLabel,
  fiscalYearActive = false,
  onRefresh,
  isRefreshing = false,
  actions,
}: ReportPageHeaderProps) {
  return (
    <header className="space-y-4 border-b border-border/80 pb-5 sm:pb-6 print:hidden">
      {/* Breadcrumb / Back Link */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Link
          href={backHref}
          className="inline-flex items-center gap-1.5 text-xs sm:text-sm font-medium text-muted-foreground hover:text-foreground transition-colors group py-1"
        >
          <ArrowLeft className="size-4 transition-transform group-hover:-translate-x-0.5" />
          <span>{backLabel}</span>
        </Link>

        <div className="flex flex-wrap items-center gap-2">
          {activeBranchId !== undefined && (
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              fallbackLabel={branchFallbackLabel}
            />
          )}

          {/* Company & Fiscal Year Pill */}
          {companyName && (
            <div className="flex items-center gap-1.5 text-xs sm:text-sm text-muted-foreground bg-muted/50 border border-border/60 rounded-full px-3 py-1 max-w-[240px] sm:max-w-none truncate">
              <Building2 className="size-3.5 shrink-0 text-primary" />
              <span className="font-semibold text-foreground truncate">{companyName}</span>
              {companyType && (
                <span className="hidden sm:inline text-muted-foreground/80">({companyType})</span>
              )}
              {fiscalYearActive && (
                <span className="hidden md:inline-flex items-center gap-1 text-emerald-600 dark:text-emerald-400 font-medium ml-1">
                  <Calendar className="size-3.5" /> FY Active
                </span>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Main Title & Action Row */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        {/* Left: Icon, Titles & Subtitles */}
        <div className="flex items-start sm:items-center gap-3.5 sm:gap-4">
          <div className="flex size-11 sm:size-12 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary shadow-xs">
            <Icon className="size-5 sm:size-6" />
          </div>
          <div className="space-y-1 min-w-0">
            <div className="flex flex-wrap items-center gap-2.5">
              <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl truncate">
                {title}
              </h1>
              {badgeText && (
                <Badge variant={badgeVariant} className="text-xs font-semibold px-2.5 py-0.5">
                  {badgeText}
                </Badge>
              )}
            </div>
            {subtitleNp && (
              <p className="text-sm sm:text-base font-medium text-primary/80 dark:text-primary/90">
                {subtitleNp}
              </p>
            )}
            <p className="text-xs sm:text-sm text-muted-foreground line-clamp-2 max-w-3xl">
              {description}
            </p>
          </div>
        </div>

        {/* Right: Actions & Refresh */}
        <div className="flex items-center gap-2.5 self-start sm:self-auto shrink-0 w-full sm:w-auto justify-end">
          {onRefresh && (
            <Button
              variant="outline"
              size="sm"
              onClick={onRefresh}
              disabled={isRefreshing}
              className="h-10 px-3 sm:px-4 text-xs sm:text-sm shadow-xs"
              title="Refresh report data"
            >
              <RefreshCw className={`size-4 sm:mr-2 ${isRefreshing ? "animate-spin" : ""}`} />
              <span className="hidden sm:inline">Refresh</span>
            </Button>
          )}
          {actions}
        </div>
      </div>
    </header>
  );
}

