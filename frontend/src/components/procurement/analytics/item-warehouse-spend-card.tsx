"use client";

import * as React from "react";
import { Boxes, Lock, Package, Warehouse } from "lucide-react";
import type {
  ItemSpendRow,
  LandedCostSummary,
  WarehouseSpendRow,
} from "@/services/procurement-analytics.service";
import { formatMoney, formatQuantity } from "@/lib/procurement-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Skeleton } from "@/components/ui/skeleton";

interface ItemWarehouseSpendCardProps {
  topItems: ItemSpendRow[];
  warehouses: WarehouseSpendRow[];
  landedCost: LandedCostSummary | undefined;
  currency: string;
  invoicesAuthorized: boolean;
  receiptsAuthorized: boolean;
  isLoading: boolean;
}

type BreakdownTab = "items" | "warehouses" | "landed";

export function ItemWarehouseSpendCard({
  topItems,
  warehouses,
  landedCost,
  currency,
  invoicesAuthorized,
  receiptsAuthorized,
  isLoading,
}: ItemWarehouseSpendCardProps) {
  const [tab, setTab] = React.useState<BreakdownTab>("items");

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <Package className="size-4 text-primary" />
              <span>Items, Warehouses & Landed Cost ({currency})</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Top SKU spend, receiving site volume, and freight/customs cost uplift.
            </CardDescription>
          </div>

          <Tabs
            value={tab}
            onValueChange={(v) => setTab(v as BreakdownTab)}
            className="w-full sm:w-auto"
          >
            <TabsList className="grid w-full grid-cols-3 sm:w-auto">
              <TabsTrigger value="items" className="text-xs">
                Top Items
              </TabsTrigger>
              <TabsTrigger value="warehouses" className="text-xs">
                Warehouses
              </TabsTrigger>
              <TabsTrigger value="landed" className="text-xs">
                Landed Cost
              </TabsTrigger>
            </TabsList>
          </Tabs>
        </div>
      </CardHeader>

      <CardContent className="pt-4">
        {isLoading ? (
          <div className="space-y-3">
            {Array.from({ length: 4 }).map((_, i) => (
              <Skeleton key={i} className="h-12 w-full rounded-lg" />
            ))}
          </div>
        ) : (
          <>
            {tab === "items" && (
              <>
                {!invoicesAuthorized ? (
                  <RestrictedNotice label="Requires purchase invoice view permission." />
                ) : topItems.length === 0 ? (
                  <EmptyNotice label={`No billed items in ${currency} during this period.`} />
                ) : (
                  <div className="divide-y divide-border/60">
                    {topItems.map((item) => (
                      <div
                        key={item.itemId}
                        className="flex items-center justify-between gap-3 py-2.5 first:pt-0 last:pb-0"
                      >
                        <div className="min-w-0">
                          <div className="flex items-center gap-2">
                            <span className="truncate text-sm font-medium text-foreground">
                              {item.itemName}
                            </span>
                            <span className="rounded bg-muted px-1.5 py-0.5 font-mono text-[10px] text-muted-foreground">
                              {item.itemCode}
                            </span>
                          </div>
                          <div className="text-[11px] text-muted-foreground">
                            Qty: {formatQuantity(item.totalQuantity)} {item.uomCode} · Avg:{" "}
                            {formatMoney(item.avgUnitPrice, currency)} · {item.invoiceCount} bills
                          </div>
                        </div>
                        <div className="shrink-0 font-mono text-xs font-semibold text-foreground sm:text-sm">
                          {formatMoney(item.totalSpend, currency)}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </>
            )}

            {tab === "warehouses" && (
              <>
                {!receiptsAuthorized ? (
                  <RestrictedNotice label="Requires goods receipt view permission." />
                ) : warehouses.length === 0 ? (
                  <EmptyNotice label={`No posted receipts in ${currency} during this period.`} />
                ) : (
                  <div className="space-y-3">
                    {warehouses.map((wh) => (
                      <div
                        key={wh.warehouseId ?? wh.warehouseName}
                        className="space-y-1.5 rounded-lg border border-border/60 bg-muted/20 p-3"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex min-w-0 items-center gap-2">
                            <Warehouse className="size-3.5 shrink-0 text-muted-foreground" />
                            <span className="truncate text-sm font-medium text-foreground">
                              {wh.warehouseName}
                            </span>
                            {wh.warehouseCode && (
                              <span className="font-mono text-[10px] text-muted-foreground">
                                {wh.warehouseCode}
                              </span>
                            )}
                          </div>
                          <span className="font-mono text-xs font-semibold text-foreground">
                            {formatMoney(wh.effectiveValue, currency)}
                          </span>
                        </div>
                        <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-muted-foreground">
                          <span>
                            {wh.receiptCount} receipts · Base:{" "}
                            {formatMoney(wh.receivedValue, currency)}
                            {wh.landedCostAllocated > 0 &&
                              ` + Landed: ${formatMoney(wh.landedCostAllocated, currency)}`}
                          </span>
                          <span className="font-mono">{wh.sharePercent}%</span>
                        </div>
                        <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
                          <div
                            className="h-full rounded-full bg-teal-600"
                            style={{
                              width: `${Math.min(100, Math.max(wh.sharePercent > 0 ? 4 : 0, wh.sharePercent))}%`,
                            }}
                          />
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </>
            )}

            {tab === "landed" && (
              <>
                {!receiptsAuthorized || !landedCost?.authorized ? (
                  <RestrictedNotice label="Requires goods receipt view permission." />
                ) : (
                  <div className="space-y-4">
                    <div className="grid grid-cols-3 gap-2.5 rounded-xl border border-border/60 bg-muted/30 p-3 text-center">
                      <div>
                        <div className="text-[11px] text-muted-foreground">Base Goods</div>
                        <div className="mt-1 font-mono text-xs font-semibold text-foreground sm:text-sm">
                          {formatMoney(landedCost.totalBaseGoodsValue, currency)}
                        </div>
                      </div>
                      <div>
                        <div className="text-[11px] text-muted-foreground">Landed Charges</div>
                        <div className="mt-1 font-mono text-xs font-semibold text-foreground sm:text-sm">
                          {formatMoney(landedCost.totalLandedCost, currency)}
                        </div>
                      </div>
                      <div>
                        <div className="text-[11px] text-muted-foreground">Cost Uplift</div>
                        <div className="mt-1 font-mono text-xs font-semibold text-amber-700 dark:text-amber-400 sm:text-sm">
                          {landedCost.upliftPercent != null ? `+${landedCost.upliftPercent}%` : "0%"}
                        </div>
                      </div>
                    </div>

                    {landedCost.charges.length === 0 ? (
                      <EmptyNotice label="No freight, customs, or landed charges allocated in this window." />
                    ) : (
                      <div className="divide-y divide-border/60">
                        {landedCost.charges.map((ch) => (
                          <div
                            key={ch.chargeType}
                            className="flex items-center justify-between py-2 text-xs"
                          >
                            <div className="flex items-center gap-2">
                              <Boxes className="size-3.5 text-muted-foreground" />
                              <span className="font-medium text-foreground">
                                {ch.chargeType}
                              </span>
                              <span className="text-muted-foreground">
                                ({ch.chargeCount} entries)
                              </span>
                            </div>
                            <div className="font-mono font-semibold text-foreground">
                              {formatMoney(ch.totalAmount, currency)}{" "}
                              <span className="font-normal text-muted-foreground">
                                ({ch.sharePercent}%)
                              </span>
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </>
            )}
          </>
        )}
      </CardContent>
    </Card>
  );
}

function RestrictedNotice({ label }: { label: string }) {
  return (
    <div className="flex items-center justify-center gap-2 py-10 text-xs text-muted-foreground">
      <Lock className="size-4" />
      <span>{label}</span>
    </div>
  );
}

function EmptyNotice({ label }: { label: string }) {
  return <div className="py-10 text-center text-xs text-muted-foreground">{label}</div>;
}
