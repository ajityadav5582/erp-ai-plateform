"use client";

import * as React from "react";
import { FileCheck, Lock, Package, ReceiptText } from "lucide-react";
import type {
  ItemSalesRow,
  TaxAndCreditSummary,
} from "@/services/pos-analytics.service";
import { formatPosMoney, formatPosPercent } from "@/lib/pos-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

type ItemsTab = "items" | "taxCredit";

interface TopItemsTaxCardProps {
  topItems: ItemSalesRow[];
  taxAndCredit?: TaxAndCreditSummary;
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

export function TopItemsTaxCard({
  topItems,
  taxAndCredit,
  currency,
  authorized,
  isLoading,
}: TopItemsTaxCardProps) {
  const [tab, setTab] = React.useState<ItemsTab>("items");

  const maxRev = React.useMemo(() => {
    let m = 0;
    for (const r of topItems) m = Math.max(m, r.grossRevenue);
    return m > 0 ? m : 1;
  }, [topItems]);

  const totalTaxBills =
    (taxAndCredit?.taxInvoiceCount ?? 0) + (taxAndCredit?.nonTaxBillCount ?? 0);
  const taxShare =
    totalTaxBills > 0
      ? Math.round(((taxAndCredit?.taxInvoiceCount ?? 0) / totalTaxBills) * 100)
      : 0;

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <Package className="size-4 text-primary" />
              <span>Product Mix &amp; Tax / Credit</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Top revenue SKUs, barcode adoption, B2B VAT invoices, and credit exposure ({currency}).
            </CardDescription>
          </div>
          <div className="flex gap-1.5">
            <button
              type="button"
              onClick={() => setTab("items")}
              className={cn(
                "rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
                tab === "items"
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/60 text-muted-foreground hover:bg-muted"
              )}
            >
              Top Products ({topItems.length})
            </button>
            <button
              type="button"
              onClick={() => setTab("taxCredit")}
              className={cn(
                "rounded-lg px-2.5 py-1 text-xs font-medium transition-colors",
                tab === "taxCredit"
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/60 text-muted-foreground hover:bg-muted"
              )}
            >
              Tax &amp; Credit
            </button>
          </div>
        </div>
      </CardHeader>

      <CardContent className="p-0">
        {isLoading ? (
          <div className="space-y-3 p-4">
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : !authorized ? (
          <div className="flex items-center justify-center gap-2 py-12 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>POS transaction permission required.</span>
          </div>
        ) : tab === "items" ? (
          topItems.length === 0 ? (
            <p className="py-10 text-center text-xs text-muted-foreground">
              No product sales lines in this period.
            </p>
          ) : (
            <div className="divide-y divide-border/50">
              {topItems.map((item, idx) => {
                const widthPct = Math.round((item.grossRevenue / maxRev) * 100);
                return (
                  <div
                    key={item.itemId ?? `${item.itemCode}-${idx}`}
                    className="space-y-1.5 px-4 py-2.5"
                  >
                    <div className="flex items-center justify-between gap-2 text-xs">
                      <div className="min-w-0">
                        <span className="truncate font-semibold text-foreground">
                          {item.itemName || item.itemCode}
                        </span>
                        {item.itemCode && (
                          <span className="ml-1.5 font-mono text-[10px] text-muted-foreground">
                            {item.itemCode}
                          </span>
                        )}
                      </div>
                      <span className="shrink-0 font-bold tabular-nums text-foreground">
                        {formatPosMoney(item.grossRevenue, currency)}
                      </span>
                    </div>

                    <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted/60">
                      <div
                        className="h-full rounded-full bg-primary/80"
                        style={{ width: `${widthPct}%` }}
                      />
                    </div>

                    <div className="flex flex-wrap items-center justify-between gap-2 text-[10px] text-muted-foreground tabular-nums">
                      <span>
                        {item.unitsSold} {item.uomCode} · {item.billCount} bills ·{" "}
                        {formatPosPercent(item.revenueSharePercent)} share
                      </span>
                      <span>
                        Disc {formatPosPercent(item.avgDiscountPercent)} · Scan{" "}
                        {formatPosPercent(item.barcodeRatePercent)}
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          )
        ) : (
          <div className="space-y-4 p-4">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                <span className="flex items-center gap-1.5 text-[11px] font-medium text-muted-foreground">
                  <FileCheck className="size-3.5 text-emerald-600" />
                  VAT Tax Invoices
                </span>
                <p className="mt-1 text-sm font-bold tabular-nums text-foreground">
                  {formatPosMoney(taxAndCredit?.taxInvoiceAmount, currency)}
                </p>
                <p className="text-[10px] text-muted-foreground">
                  {taxAndCredit?.taxInvoiceCount ?? 0} bills ({taxShare}%)
                </p>
              </div>

              <div className="rounded-lg border border-border/60 bg-muted/20 p-3">
                <span className="flex items-center gap-1.5 text-[11px] font-medium text-muted-foreground">
                  <ReceiptText className="size-3.5 text-blue-600" />
                  Sec 15 / Cash Bills
                </span>
                <p className="mt-1 text-sm font-bold tabular-nums text-foreground">
                  {formatPosMoney(taxAndCredit?.nonTaxBillAmount, currency)}
                </p>
                <p className="text-[10px] text-muted-foreground">
                  {taxAndCredit?.nonTaxBillCount ?? 0} bills ({100 - taxShare}%)
                </p>
              </div>

              <div className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3">
                <span className="text-[11px] font-medium text-amber-700 dark:text-amber-300">
                  Credit (उधारो) Sales
                </span>
                <p className="mt-1 text-sm font-bold tabular-nums text-foreground">
                  {formatPosMoney(taxAndCredit?.creditSalesAmount, currency)}
                </p>
                <p className="text-[10px] text-muted-foreground">
                  {taxAndCredit?.creditSalesCount ?? 0} on-account bills
                </p>
              </div>
            </div>

            {taxAndCredit && taxAndCredit.topCreditCustomers.length > 0 && (
              <div className="space-y-1.5">
                <p className="text-xs font-medium text-foreground">
                  Top Credit Customers
                </p>
                <div className="divide-y divide-border/50 rounded-lg border border-border/60">
                  {taxAndCredit.topCreditCustomers.map((c, i) => (
                    <div
                      key={c.customerId ?? `${c.customerName}-${i}`}
                      className="flex items-center justify-between px-3 py-2 text-xs"
                    >
                      <span className="truncate font-medium text-foreground">
                        {c.customerName} ({c.billCount})
                      </span>
                      <span className="font-semibold tabular-nums text-foreground">
                        {formatPosMoney(c.amount, currency)}
                      </span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
