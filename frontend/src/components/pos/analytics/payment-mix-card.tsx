"use client";

import * as React from "react";
import { CreditCard, Lock } from "lucide-react";
import type { PaymentMethodBreakdownRow } from "@/services/pos-analytics.service";
import { POS_PAYMENT_METHOD_LABELS, type PosPaymentMethod } from "@/services/pos-transaction.service";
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

interface PaymentMixCardProps {
  paymentMix: PaymentMethodBreakdownRow[];
  currency: string;
  authorized: boolean;
  isLoading: boolean;
}

const TENDER_BAR_COLORS: Record<string, string> = {
  CASH: "bg-emerald-500",
  DIGITAL_WALLET: "bg-blue-500",
  CARD: "bg-indigo-500",
  CREDIT: "bg-amber-500",
  ROOM_CHARGE: "bg-purple-500",
  BANK_TRANSFER: "bg-cyan-500",
  CHEQUE: "bg-slate-500",
  SPLIT: "bg-pink-500",
  OTHER: "bg-muted-foreground",
};

function labelForMethod(method: string): string {
  return (
    POS_PAYMENT_METHOD_LABELS[method as PosPaymentMethod] ??
    method.replace(/_/g, " ")
  );
}

export function PaymentMixCard({
  paymentMix,
  currency,
  authorized,
  isLoading,
}: PaymentMixCardProps) {
  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <CardTitle className="flex items-center gap-2 text-base font-semibold">
          <CreditCard className="size-4 text-primary" />
          <span>Payment Tender Mix</span>
        </CardTitle>
        <CardDescription className="text-xs">
          Completed tender share (split bills attributed to Cash &amp; QR/Wallet legs, {currency}).
        </CardDescription>
      </CardHeader>

      <CardContent className="p-4">
        {isLoading ? (
          <div className="space-y-3">
            <Skeleton className="h-8 w-full" />
            <Skeleton className="h-8 w-full" />
            <Skeleton className="h-8 w-full" />
          </div>
        ) : !authorized ? (
          <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
            <Lock className="size-4" />
            <span>POS transaction permission required.</span>
          </div>
        ) : paymentMix.length === 0 ? (
          <p className="py-8 text-center text-xs text-muted-foreground">
            No completed payments in this window.
          </p>
        ) : (
          <div className="space-y-3">
            {/* Stacked horizontal mix strip */}
            <div className="flex h-3 w-full overflow-hidden rounded-full bg-muted">
              {paymentMix.map((row) => (
                <div
                  key={row.paymentMethod}
                  className={cn(
                    "h-full transition-all",
                    TENDER_BAR_COLORS[row.paymentMethod] ?? "bg-slate-400"
                  )}
                  style={{ width: `${Math.max(row.sharePercent, 1)}%` }}
                  title={`${labelForMethod(row.paymentMethod)}: ${formatPosPercent(row.sharePercent)}`}
                />
              ))}
            </div>

            <div className="divide-y divide-border/50 rounded-lg border border-border/60">
              {paymentMix.map((row) => (
                <div
                  key={row.paymentMethod}
                  className="flex items-center justify-between gap-3 px-3 py-2 text-xs"
                >
                  <div className="flex min-w-0 items-center gap-2">
                    <span
                      className={cn(
                        "size-2.5 shrink-0 rounded-full",
                        TENDER_BAR_COLORS[row.paymentMethod] ?? "bg-slate-400"
                      )}
                    />
                    <span className="truncate font-medium text-foreground">
                      {labelForMethod(row.paymentMethod)}
                    </span>
                    <span className="shrink-0 text-[10px] text-muted-foreground tabular-nums">
                      ({row.billCount})
                    </span>
                  </div>
                  <div className="flex shrink-0 items-center gap-3 tabular-nums">
                    <span className="text-[11px] text-muted-foreground">
                      {formatPosPercent(row.sharePercent)}
                    </span>
                    <span className="font-semibold text-foreground">
                      {formatPosMoney(row.amount, currency)}
                    </span>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
