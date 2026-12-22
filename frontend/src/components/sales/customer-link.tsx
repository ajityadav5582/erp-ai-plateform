"use client";

import * as React from "react";
import Link from "next/link";
import {
  ArrowUpRight,
  Building2,
  Eye,
  Loader2,
  Mail,
  MapPin,
  Phone,
  ShieldCheck,
} from "lucide-react";
import { cn } from "@/lib/utils";
import { formatMoney } from "@/lib/sales-format";
import { safeAdToBsISO } from "@/lib/nepali-date";
import {
  useGetCustomerOverviewQuery,
  useGetCustomerStatementQuery,
} from "@/services/customer.service";
import { useReportBranchScope } from "@/components/common/branch-scope-status";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import { Separator } from "@/components/ui/separator";

interface CustomerLinkProps {
  customerId?: number | null;
  name: string;
  code?: string | null;
  showQuickView?: boolean;
  className?: string;
}

export function CustomerLink({
  customerId,
  name,
  code,
  showQuickView = true,
  className,
}: CustomerLinkProps) {
  const [drawerOpen, setDrawerOpen] = React.useState(false);

  if (!customerId || customerId <= 0) {
    return <span className={className}>{name}</span>;
  }

  return (
    <span
      className={cn("inline-flex items-center gap-1.5 min-w-0", className)}
      onClick={(e) => e.stopPropagation()}
    >
      <Link
        href={`/customers/${customerId}`}
        className="font-medium text-primary hover:underline underline-offset-4 truncate"
        title={`Open ${name} 360° Profile`}
      >
        {name}
      </Link>
      {code && (
        <span className="text-[11px] font-mono text-muted-foreground shrink-0">
          ({code})
        </span>
      )}
      {showQuickView && (
        <button
          type="button"
          onClick={(e) => {
            e.preventDefault();
            e.stopPropagation();
            setDrawerOpen(true);
          }}
          className="inline-flex h-5 w-5 shrink-0 items-center justify-center rounded text-muted-foreground hover:bg-muted hover:text-foreground transition-colors"
          title={`Quick view ${name} 360°`}
          aria-label={`Quick view ${name}`}
        >
          <Eye className="h-3.5 w-3.5" />
        </button>
      )}
      {drawerOpen && (
        <CustomerQuickViewDrawer
          customerId={customerId}
          customerName={name}
          open={drawerOpen}
          onOpenChange={setDrawerOpen}
        />
      )}
    </span>
  );
}

function CustomerQuickViewDrawer({
  customerId,
  customerName,
  open,
  onOpenChange,
}: {
  customerId: number;
  customerName: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const { activeBranchId, activeBranchName, effectiveBranchId, effectiveIncludeAllBranches } =
    useReportBranchScope();

  const skip = !open || (!activeBranchId && !effectiveIncludeAllBranches);

  const { data: overview, isLoading: overviewLoading } = useGetCustomerOverviewQuery(
    {
      id: customerId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    { skip }
  );

  const { data: statement, isLoading: statementLoading } = useGetCustomerStatementQuery(
    {
      id: customerId,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    },
    { skip }
  );

  const currency = overview?.currency ?? "NPR";
  const recentLines = React.useMemo(
    () => [...(statement?.lines ?? [])].slice(-6).reverse(),
    [statement]
  );

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" className="w-full sm:max-w-lg overflow-y-auto p-6">
        <SheetHeader className="p-0 pb-3">
          <div className="flex items-start justify-between gap-2 pr-6">
            <div>
              <SheetTitle className="text-lg">
                {overview?.name ?? customerName}
              </SheetTitle>
              <SheetDescription className="flex flex-wrap items-center gap-2 mt-1">
                {overview?.code && (
                  <span className="font-mono text-xs">Code: {overview.code}</span>
                )}
                {overview?.panNumber && (
                  <span className="font-mono text-xs">PAN: {overview.panNumber}</span>
                )}
              </SheetDescription>
            </div>
            {overview && (
              <Badge variant={overview.isActive ? "default" : "secondary"}>
                {overview.isActive ? "Active" : "Inactive"}
              </Badge>
            )}
          </div>
          <div className="flex items-center gap-2 pt-2">
            <Badge variant="outline" className="gap-1 text-xs">
              <Building2 className="h-3 w-3" />
              {effectiveIncludeAllBranches
                ? "Consolidated (All Branches)"
                : `Branch: ${activeBranchName ?? `#${activeBranchId ?? "—"}`}`}
            </Badge>
            {overview?.vatRegistered && (
              <Badge variant="outline" className="gap-1 text-xs">
                <ShieldCheck className="h-3 w-3 text-emerald-600" />
                VAT Registered
              </Badge>
            )}
          </div>
        </SheetHeader>

        <Separator />

        {overviewLoading ? (
          <div className="flex items-center justify-center py-12 text-sm text-muted-foreground">
            <Loader2 className="mr-2 h-4 w-4 animate-spin" />
            Loading Customer 360°…
          </div>
        ) : overview ? (
          <div className="space-y-5">
            <div className="grid grid-cols-2 gap-3 text-sm">
              <div className="rounded-lg border p-3">
                <p className="text-xs text-muted-foreground">Total Invoiced</p>
                <p className="mt-1 font-semibold font-mono">
                  {formatMoney(overview.totalInvoiced, currency)}
                </p>
              </div>
              <div className="rounded-lg border p-3">
                <p className="text-xs text-muted-foreground">Total Received</p>
                <p className="mt-1 font-semibold font-mono text-emerald-700 dark:text-emerald-400">
                  {formatMoney(overview.totalReceived, currency)}
                </p>
              </div>
              <div className="rounded-lg border p-3">
                <p className="text-xs text-muted-foreground">Open Balance</p>
                <p className="mt-1 font-semibold font-mono text-amber-700 dark:text-amber-400">
                  {formatMoney(overview.openBalance, currency)}
                </p>
              </div>
              <div className="rounded-lg border p-3">
                <p className="text-xs text-muted-foreground">Unallocated Advance</p>
                <p className="mt-1 font-semibold font-mono text-sky-700 dark:text-sky-400">
                  {formatMoney(overview.unallocatedAdvance, currency)}
                </p>
              </div>
            </div>

            <div className="rounded-lg border bg-muted/30 p-3 text-xs space-y-1.5">
              <div className="flex justify-between">
                <span className="text-muted-foreground">Pending Cheques</span>
                <span className="font-mono font-medium">
                  {formatMoney(overview.pendingChequesAmount, currency)} ({overview.pendingChequesCount})
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-muted-foreground">Credit Limit</span>
                <span className="font-mono font-medium">
                  {overview.creditLimit && overview.creditLimit > 0
                    ? `${formatMoney(overview.creditLimit, currency)} (Avail: ${formatMoney(
                        overview.availableCredit ?? 0,
                        currency
                      )})`
                    : "No limit"}
                </span>
              </div>
              {overview.phone && (
                <div className="flex items-center gap-1.5 text-muted-foreground pt-1">
                  <Phone className="h-3 w-3" /> <span>{overview.phone}</span>
                </div>
              )}
              {overview.email && (
                <div className="flex items-center gap-1.5 text-muted-foreground">
                  <Mail className="h-3 w-3" /> <span>{overview.email}</span>
                </div>
              )}
              {overview.address && (
                <div className="flex items-center gap-1.5 text-muted-foreground">
                  <MapPin className="h-3 w-3" /> <span>{overview.address}</span>
                </div>
              )}
            </div>

            <div>
              <div className="flex items-center justify-between mb-2">
                <h4 className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                  Recent Ledger Activity
                </h4>
                {statement && (
                  <span className="text-xs font-mono text-muted-foreground">
                    Closing: {formatMoney(statement.closingBalance, currency)}
                  </span>
                )}
              </div>
              {statementLoading ? (
                <p className="text-xs text-muted-foreground py-4">Loading recent entries…</p>
              ) : recentLines.length === 0 ? (
                <p className="text-xs text-muted-foreground py-4 rounded-lg border border-dashed text-center">
                  No ledger entries in current branch scope.
                </p>
              ) : (
                <div className="space-y-2">
                  {recentLines.map((line, idx) => (
                    <div
                      key={`${line.documentType}-${line.documentId}-${idx}`}
                      className="flex items-center justify-between rounded-md border px-3 py-2 text-xs"
                    >
                      <div className="min-w-0 pr-2">
                        <p className="font-mono font-medium truncate">{line.documentNumber}</p>
                        <p className="text-muted-foreground truncate">
                          {safeAdToBsISO(line.date) ?? line.date} · {line.description}
                        </p>
                      </div>
                      <div className="text-right shrink-0 font-mono">
                        {line.debitAmount > 0 ? (
                          <span className="text-foreground">+{formatMoney(line.debitAmount, currency)}</span>
                        ) : (
                          <span className="text-emerald-700 dark:text-emerald-400">
                            -{formatMoney(line.creditAmount, currency)}
                          </span>
                        )}
                        <div className="text-[11px] text-muted-foreground">
                          Bal: {formatMoney(line.runningBalance, currency)}
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        ) : null}

        <div className="pt-4 mt-auto">
          <Button asChild className="w-full" onClick={() => onOpenChange(false)}>
            <Link href={`/customers/${customerId}`}>
              Open Full Customer 360° Profile
              <ArrowUpRight className="ml-2 h-4 w-4" />
            </Link>
          </Button>
        </div>
      </SheetContent>
    </Sheet>
  );
}
