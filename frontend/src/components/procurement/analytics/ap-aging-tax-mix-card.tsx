"use client";

import * as React from "react";
import Link from "next/link";
import { ArrowRight, Lock, Scale } from "lucide-react";
import type {
  ApAgingBucket,
  TaxAndSettlementSummary,
} from "@/services/procurement-analytics.service";
import { formatMoney } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface ApAgingTaxMixCardProps {
  apAging: ApAgingBucket[];
  taxAndSettlement: TaxAndSettlementSummary | undefined;
  currency: string;
  invoicesAuthorized: boolean;
  isLoading: boolean;
}

const AGING_COLORS: Record<string, string> = {
  CURRENT: "bg-emerald-500",
  "1_30": "bg-sky-500",
  "31_60": "bg-amber-500",
  "61_90": "bg-orange-500",
  "91_180": "bg-rose-500",
  "180_PLUS": "bg-red-700",
  "90_PLUS": "bg-rose-600",
};

export function ApAgingTaxMixCard({
  apAging,
  taxAndSettlement,
  currency,
  invoicesAuthorized,
  isLoading,
}: ApAgingTaxMixCardProps) {
  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="flex flex-row items-start justify-between gap-2 border-b border-border/60 pb-3">
        <div>
          <CardTitle className="flex items-center gap-2 text-base font-semibold">
            <Scale className="size-4 text-primary" />
            <span>AP Aging, Tax & Payment Mix ({currency})</span>
          </CardTitle>
          <CardDescription className="text-xs">
            Live payables aging distribution plus period TDS, VAT category mix, and payment channels.
          </CardDescription>
        </div>
        <Link
          href="/reports/aging/payables"
          className="inline-flex shrink-0 items-center gap-1 text-xs font-medium text-primary hover:underline"
        >
          <span>Full Report</span>
          <ArrowRight className="size-3" />
        </Link>
      </CardHeader>

      <CardContent className="space-y-5 pt-4">
        {isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-20 w-full rounded-lg" />
            <Skeleton className="h-24 w-full rounded-lg" />
          </div>
        ) : !invoicesAuthorized && !taxAndSettlement?.authorized ? (
          <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>Requires invoice or payment view permission.</span>
          </div>
        ) : (
          <>
            {/* Live AP Aging Buckets */}
            {invoicesAuthorized && (
              <div className="space-y-2.5">
                <div className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                  Accounts Payable Aging
                </div>
                <div className="flex h-3 w-full overflow-hidden rounded-full bg-muted">
                  {apAging.map((b) =>
                    b.sharePercent > 0 ? (
                      <div
                        key={b.bucketKey}
                        title={`${b.label}: ${formatMoney(b.amount, currency)} (${b.sharePercent}%)`}
                        className={cn(
                          "h-full transition-all",
                          AGING_COLORS[b.bucketKey] ?? "bg-primary"
                        )}
                        style={{ width: `${b.sharePercent}%` }}
                      />
                    ) : null
                  )}
                </div>

                <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-6">
                  {apAging.map((b) => (
                    <div
                      key={b.bucketKey}
                      className="rounded-lg border border-border/60 bg-muted/20 p-2"
                    >
                      <div className="flex items-center gap-1.5 text-[11px] text-muted-foreground">
                        <span
                          className={cn(
                            "size-2 rounded-full",
                            AGING_COLORS[b.bucketKey] ?? "bg-primary"
                          )}
                        />
                        <span className="truncate">{b.label}</span>
                      </div>
                      <div className="mt-1 truncate font-mono text-xs font-semibold text-foreground">
                        {formatMoney(b.amount, currency)}
                      </div>
                      <div className="text-[10px] text-muted-foreground">
                        {b.invoiceCount} bills · {b.sharePercent}%
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* TDS, Invoice Source Split, VAT Categories & Payment Methods */}
            {taxAndSettlement?.authorized && (
              <div className="grid grid-cols-1 gap-4 border-t border-border/60 pt-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <div className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                    Billing & Tax Breakdown
                  </div>
                  <div className="space-y-1.5 text-xs">
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">
                        GRN-Matched ({taxAndSettlement.receiptBackedInvoiceCount})
                      </span>
                      <span className="font-mono font-medium">
                        {formatMoney(taxAndSettlement.receiptBackedInvoiceAmount, currency)}
                      </span>
                    </div>
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">
                        Direct Expenses ({taxAndSettlement.directInvoiceCount})
                      </span>
                      <span className="font-mono font-medium">
                        {formatMoney(taxAndSettlement.directInvoiceAmount, currency)}
                      </span>
                    </div>
                    <div className="flex justify-between border-t border-border/50 pt-1.5">
                      <span className="font-medium text-foreground">TDS Withheld</span>
                      <span className="font-mono font-semibold text-primary">
                        {formatMoney(taxAndSettlement.tdsWithheldTotal, currency)}
                      </span>
                    </div>
                    {taxAndSettlement.taxCategories.map((cat) => (
                      <div
                        key={cat.taxCategory}
                        className="flex justify-between text-[11px] text-muted-foreground"
                      >
                        <span>{cat.taxCategory}</span>
                        <span className="font-mono">
                          {formatMoney(cat.lineAmount, currency)} (VAT{" "}
                          {formatMoney(cat.taxAmount, currency)})
                        </span>
                      </div>
                    ))}
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                    Payment Method Mix
                  </div>
                  {taxAndSettlement.paymentMethods.length === 0 ? (
                    <p className="text-xs text-muted-foreground">
                      No supplier payments posted in this period.
                    </p>
                  ) : (
                    <div className="space-y-2">
                      {taxAndSettlement.paymentMethods.map((pm) => (
                        <div key={pm.paymentMethod} className="space-y-1 text-xs">
                          <div className="flex justify-between">
                            <span className="font-medium text-foreground">
                              {pm.paymentMethod.replace(/_/g, " ")} ({pm.paymentCount})
                            </span>
                            <span className="font-mono text-foreground">
                              {formatMoney(pm.amount, currency)} ({pm.sharePercent}%)
                            </span>
                          </div>
                          <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
                            <div
                              className="h-full rounded-full bg-emerald-600"
                              style={{ width: `${pm.sharePercent}%` }}
                            />
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            )}
          </>
        )}
      </CardContent>
    </Card>
  );
}
