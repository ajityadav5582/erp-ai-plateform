"use client";

import * as React from "react";
import Link from "next/link";
import {
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Clock,
  CreditCard,
  PackageX,
  Truck,
} from "lucide-react";
import type { ProcurementExceptionsResponse } from "@/services/procurement-analytics.service";
import { formatDate, formatMoney } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";

interface ProcurementExceptionsPanelProps {
  data: ProcurementExceptionsResponse | undefined;
  isLoading: boolean;
}

type ExceptionTab = "deliveries" | "bills" | "stock" | "approvals";

export function ProcurementExceptionsPanel({
  data,
  isLoading,
}: ProcurementExceptionsPanelProps) {
  const [tab, setTab] = React.useState<ExceptionTab>("deliveries");

  const overdueDeliveries = data?.overdueDeliveries ?? [];
  const overdueInvoices = data?.overdueInvoices ?? [];
  const failedStockPosts = data?.failedStockPosts ?? [];
  const agingApprovals = data?.agingApprovals ?? [];

  const totalAlerts =
    overdueDeliveries.length +
    overdueInvoices.length +
    failedStockPosts.length +
    agingApprovals.length;

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <AlertTriangle className="size-4 text-amber-600 dark:text-amber-400" />
              <span>Operational Exceptions & Risk Watch</span>
              {!isLoading && totalAlerts > 0 && (
                <span className="rounded-full bg-amber-500/15 px-2 py-0.5 text-xs font-semibold text-amber-700 dark:text-amber-300">
                  {totalAlerts}
                </span>
              )}
            </CardTitle>
            <CardDescription className="text-xs">
              Live bottlenecks requiring immediate procurement, warehouse, or AP follow-up.
            </CardDescription>
          </div>

          <Tabs
            value={tab}
            onValueChange={(val) => setTab(val as ExceptionTab)}
            className="w-full sm:w-auto"
          >
            <TabsList className="flex h-auto w-full flex-wrap sm:w-auto">
              <TabsTrigger value="deliveries" className="text-xs">
                Late POs ({overdueDeliveries.length})
              </TabsTrigger>
              <TabsTrigger value="bills" className="text-xs">
                Overdue Bills ({overdueInvoices.length})
              </TabsTrigger>
              <TabsTrigger value="stock" className="text-xs">
                Stock Posts ({failedStockPosts.length})
              </TabsTrigger>
              <TabsTrigger value="approvals" className="text-xs">
                Aging PRs ({agingApprovals.length})
              </TabsTrigger>
            </TabsList>
          </Tabs>
        </div>
      </CardHeader>

      <CardContent className="p-0">
        {isLoading ? (
          <div className="space-y-3 p-4">
            <Skeleton className="h-12 w-full" />
            <Skeleton className="h-12 w-full" />
          </div>
        ) : (
          <>
            {tab === "deliveries" && (
              <div className="divide-y divide-border/60">
                {overdueDeliveries.length === 0 ? (
                  <EmptyException icon={Truck} label="No overdue PO deliveries." />
                ) : (
                  overdueDeliveries.map((po) => (
                    <div
                      key={po.id}
                      className="flex flex-col justify-between gap-2 p-4 hover:bg-muted/30 sm:flex-row sm:items-center"
                    >
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                            {po.poNumber}
                          </span>
                          <span className="rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800 dark:text-amber-300">
                            {po.daysOverdue}d overdue
                          </span>
                          <span className="text-xs font-medium text-foreground">
                            {po.supplierName}
                          </span>
                        </div>
                        <div className="text-xs text-muted-foreground">
                          Expected: {formatDate(po.expectedDeliveryDate)} · Ordered:{" "}
                          {formatDate(po.orderDate)} · Status: {po.status}
                        </div>
                      </div>
                      <div className="flex items-center justify-between gap-4 sm:justify-end">
                        <div className="text-left sm:text-right">
                          <div className="font-mono text-xs font-semibold text-foreground">
                            {formatMoney(po.outstandingAmount, po.currency)}
                          </div>
                          <span className="text-[11px] text-muted-foreground">
                            Outstanding of {formatMoney(po.totalAmount, po.currency)}
                          </span>
                        </div>
                        <Button asChild size="sm" variant="outline" className="h-8 gap-1 text-xs">
                          <Link href="/purchase-orders">
                            <span>Receive</span>
                            <ArrowRight className="size-3" />
                          </Link>
                        </Button>
                      </div>
                    </div>
                  ))
                )}
              </div>
            )}

            {tab === "bills" && (
              <div className="divide-y divide-border/60">
                {overdueInvoices.length === 0 ? (
                  <EmptyException icon={CreditCard} label="No overdue supplier bills." />
                ) : (
                  overdueInvoices.map((inv) => (
                    <div
                      key={inv.id}
                      className="flex flex-col justify-between gap-2 p-4 hover:bg-muted/30 sm:flex-row sm:items-center"
                    >
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                            {inv.invoiceNumber}
                          </span>
                          <span className="rounded bg-destructive/10 px-1.5 py-0.5 text-[10px] font-semibold text-destructive">
                            {inv.daysOverdue}d past due
                          </span>
                          <span className="text-xs font-medium text-foreground">
                            {inv.supplierName}
                          </span>
                        </div>
                        <div className="text-xs text-muted-foreground">
                          Due: {formatDate(inv.dueDate)} · Billed: {formatDate(inv.invoiceDate)}
                        </div>
                      </div>
                      <div className="flex items-center justify-between gap-4 sm:justify-end">
                        <div className="text-left sm:text-right">
                          <div className="font-mono text-xs font-semibold text-destructive">
                            {formatMoney(inv.balanceAmount, inv.currency)}
                          </div>
                          <span className="text-[11px] text-muted-foreground">
                            of {formatMoney(inv.totalAmount, inv.currency)}
                          </span>
                        </div>
                        <Button asChild size="sm" variant="outline" className="h-8 gap-1 text-xs">
                          <Link href="/purchase-invoices">
                            <span>Settle</span>
                            <ArrowRight className="size-3" />
                          </Link>
                        </Button>
                      </div>
                    </div>
                  ))
                )}
              </div>
            )}

            {tab === "stock" && (
              <div className="divide-y divide-border/60">
                {failedStockPosts.length === 0 ? (
                  <EmptyException
                    icon={PackageX}
                    label="All goods receipts and purchase returns synced to Inventory."
                  />
                ) : (
                  failedStockPosts.map((item) => (
                    <div
                      key={`${item.documentType}-${item.id}`}
                      className="flex flex-col justify-between gap-2 p-4 hover:bg-muted/30 sm:flex-row sm:items-center"
                    >
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                            {item.documentNumber}
                          </span>
                          <span className="rounded bg-rose-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-rose-700 dark:text-rose-300">
                            {item.documentType === "GOODS_RECEIPT" ? "GRN" : "Debit Note"} ·{" "}
                            {item.stockPostStatus}
                          </span>
                          <span className="text-xs font-medium text-foreground">
                            {item.supplierName}
                          </span>
                        </div>
                        <div className="text-xs text-muted-foreground">
                          Date: {formatDate(item.documentDate)}
                          {item.warehouseName && ` · Warehouse: ${item.warehouseName}`}
                          {item.stockPostError && ` · Error: ${item.stockPostError}`}
                        </div>
                      </div>
                      <Button asChild size="sm" variant="outline" className="h-8 gap-1 text-xs self-start sm:self-auto">
                        <Link
                          href={
                            item.documentType === "GOODS_RECEIPT"
                              ? "/goods-receipts"
                              : "/purchase-returns"
                          }
                        >
                          <span>Retry Sync</span>
                          <ArrowRight className="size-3" />
                        </Link>
                      </Button>
                    </div>
                  ))
                )}
              </div>
            )}

            {tab === "approvals" && (
              <div className="divide-y divide-border/60">
                {agingApprovals.length === 0 ? (
                  <EmptyException
                    icon={Clock}
                    label="No submitted requisitions waiting for approval."
                  />
                ) : (
                  agingApprovals.map((pr) => (
                    <div
                      key={pr.id}
                      className="flex flex-col justify-between gap-2 p-4 hover:bg-muted/30 sm:flex-row sm:items-center"
                    >
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-mono text-xs font-semibold text-foreground sm:text-sm">
                            {pr.prNumber}
                          </span>
                          <span className="rounded bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800 dark:text-amber-300">
                            Waiting {pr.daysWaiting}d
                          </span>
                          <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground">
                            {pr.priority}
                          </span>
                        </div>
                        <div className="text-xs text-muted-foreground">
                          {pr.branchId ? `Branch #${pr.branchId}` : "Company-wide"}
                        </div>
                      </div>
                      <div className="flex items-center justify-between gap-4 sm:justify-end">
                        <div className="font-mono text-xs font-semibold text-foreground">
                          {formatMoney(pr.estimatedTotalAmount, pr.currency)}
                        </div>
                        <Button asChild size="sm" variant="outline" className="h-8 gap-1 text-xs">
                          <Link href="/purchase-requisitions">
                            <span>Decide</span>
                            <ArrowRight className="size-3" />
                          </Link>
                        </Button>
                      </div>
                    </div>
                  ))
                )}
              </div>
            )}
          </>
        )}
      </CardContent>
    </Card>
  );
}

function EmptyException({
  icon: Icon,
  label,
}: {
  icon: React.ElementType;
  label: string;
}) {
  return (
    <div className="flex flex-col items-center justify-center p-8 text-center text-muted-foreground">
      <CheckCircle2 className="size-9 text-emerald-500/60" />
      <p className="mt-2 inline-flex items-center gap-1.5 text-xs font-medium text-foreground">
        <Icon className="size-3.5 text-muted-foreground" />
        <span>{label}</span>
      </p>
    </div>
  );
}
