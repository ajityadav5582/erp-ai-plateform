"use client";

import * as React from "react";
import {
  Bike,
  Building2,
  ChefHat,
  Clock,
  ShoppingBag,
  Users,
  UtensilsCrossed,
} from "lucide-react";
import type { HospitalityBreakdown } from "@/services/pos-analytics.service";
import { formatPosMoney, formatPosPercent } from "@/lib/pos-format";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";

interface HospitalityLensCardProps {
  hospitality: HospitalityBreakdown | null | undefined;
  businessType: string | null | undefined;
  currency: string;
  isLoading: boolean;
}

function channelMeta(type: string) {
  switch (type) {
    case "DELIVERY":
      return { label: "Delivery", Icon: Bike, color: "bg-amber-500" };
    case "TAKEAWAY":
      return { label: "Takeaway", Icon: ShoppingBag, color: "bg-blue-500" };
    default:
      return { label: "Dine-In", Icon: UtensilsCrossed, color: "bg-emerald-500" };
  }
}

export function HospitalityLensCard({
  hospitality,
  businessType,
  currency,
  isLoading,
}: HospitalityLensCardProps) {
  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base font-semibold">
              <ChefHat className="size-4 text-primary" />
              <span>Hospitality Floor, Kitchen &amp; Channels</span>
            </CardTitle>
            <CardDescription className="text-xs">
              Dine-In / Takeaway / Delivery mix, live table occupancy, turn speed, and KDS station load ({businessType || "Hospitality"}).
            </CardDescription>
          </div>
          {hospitality?.tableFloor && (
            <span className="inline-flex items-center gap-1.5 rounded-md bg-muted px-2.5 py-1 text-[11px] font-medium text-foreground tabular-nums">
              <Clock className="size-3 text-primary" />
              Avg table turn:{" "}
              {hospitality.tableFloor.avgDiningMinutes != null
                ? `${hospitality.tableFloor.avgDiningMinutes} min`
                : "N/A"}
            </span>
          )}
        </div>
      </CardHeader>

      <CardContent className="p-4">
        {isLoading ? (
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <Skeleton className="h-36 w-full rounded-lg" />
            <Skeleton className="h-36 w-full rounded-lg" />
            <Skeleton className="h-36 w-full rounded-lg" />
          </div>
        ) : !hospitality ? (
          <p className="py-6 text-center text-xs text-muted-foreground">
            Hospitality telemetry unavailable.
          </p>
        ) : (
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
            {/* 1. Order Channel Mix + Hotel Room Charges */}
            <div className="space-y-3 rounded-lg border border-border/60 bg-muted/15 p-3.5">
              <p className="text-xs font-semibold text-foreground">
                Order Channels &amp; Partners
              </p>

              {hospitality.channels.length === 0 ? (
                <p className="text-xs text-muted-foreground">No hospitality orders yet.</p>
              ) : (
                <div className="space-y-2.5">
                  {hospitality.channels.map((ch) => {
                    const meta = channelMeta(ch.orderType);
                    return (
                      <div key={ch.orderType} className="space-y-1 text-xs">
                        <div className="flex items-center justify-between gap-2">
                          <span className="inline-flex items-center gap-1.5 font-medium text-foreground">
                            <meta.Icon className="size-3.5 text-muted-foreground" />
                            {meta.label} ({ch.billCount})
                          </span>
                          <span className="font-semibold tabular-nums text-foreground">
                            {formatPosMoney(ch.salesAmount, currency)}
                          </span>
                        </div>
                        <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
                          <div
                            className={`h-full rounded-full ${meta.color}`}
                            style={{ width: `${Math.max(ch.sharePercent, 2)}%` }}
                          />
                        </div>
                        <div className="flex justify-between text-[10px] text-muted-foreground tabular-nums">
                          <span>{formatPosPercent(ch.sharePercent)} share</span>
                          {ch.serviceChargeAmount > 0 && (
                            <span>Svc {formatPosMoney(ch.serviceChargeAmount, currency)}</span>
                          )}
                          {ch.deliveryChargeAmount > 0 && (
                            <span>Del {formatPosMoney(ch.deliveryChargeAmount, currency)}</span>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              {hospitality.deliveryPartners.length > 0 && (
                <div className="border-t border-border/50 pt-2">
                  <p className="mb-1 text-[11px] font-medium text-muted-foreground">
                    Delivery Partners
                  </p>
                  {hospitality.deliveryPartners.map((p) => (
                    <div
                      key={p.deliveryPartner}
                      className="flex items-center justify-between text-[11px] tabular-nums"
                    >
                      <span>
                        {p.deliveryPartner} ({p.billCount})
                      </span>
                      <span className="font-semibold">
                        {formatPosMoney(p.salesAmount, currency)}
                      </span>
                    </div>
                  ))}
                </div>
              )}

              {hospitality.hotelRoomCharges && (
                <div className="rounded-md border border-purple-500/30 bg-purple-500/10 p-2 text-[11px]">
                  <div className="flex items-center justify-between font-semibold text-purple-800 dark:text-purple-200">
                    <span className="inline-flex items-center gap-1">
                      <Building2 className="size-3" /> Room Charges
                    </span>
                    <span className="tabular-nums">
                      {formatPosMoney(hospitality.hotelRoomCharges.roomChargeAmount, currency)}
                    </span>
                  </div>
                  <p className="mt-0.5 text-[10px] text-purple-700/80 dark:text-purple-300/80">
                    {hospitality.hotelRoomCharges.roomChargeCount} folios across{" "}
                    {hospitality.hotelRoomCharges.distinctRooms} rooms
                  </p>
                </div>
              )}
            </div>

            {/* 2. Live Floor Status & Waiters */}
            <div className="space-y-3 rounded-lg border border-border/60 bg-muted/15 p-3.5">
              <div className="flex items-center justify-between">
                <p className="text-xs font-semibold text-foreground">
                  Floor &amp; Table Snapshot
                </p>
                <span className="text-[10px] text-muted-foreground tabular-nums">
                  {hospitality.tableFloor.totalTables} tables · {hospitality.tableFloor.totalSeats} seats
                </span>
              </div>

              <div className="grid grid-cols-3 gap-2 text-center">
                <div className="rounded-md border border-emerald-500/30 bg-emerald-500/10 p-2">
                  <p className="text-sm font-bold tabular-nums text-emerald-700 dark:text-emerald-300">
                    {hospitality.tableFloor.freeTables}
                  </p>
                  <p className="text-[10px] text-muted-foreground">Free</p>
                </div>
                <div className="rounded-md border border-amber-500/30 bg-amber-500/10 p-2">
                  <p className="text-sm font-bold tabular-nums text-amber-700 dark:text-amber-300">
                    {hospitality.tableFloor.occupiedTables + hospitality.tableFloor.orderedTables}
                  </p>
                  <p className="text-[10px] text-muted-foreground">Dining</p>
                </div>
                <div className="rounded-md border border-blue-500/30 bg-blue-500/10 p-2">
                  <p className="text-sm font-bold tabular-nums text-blue-700 dark:text-blue-300">
                    {hospitality.tableFloor.billingTables + hospitality.tableFloor.cleaningTables}
                  </p>
                  <p className="text-[10px] text-muted-foreground">Bill / Clean</p>
                </div>
              </div>

              {hospitality.waiters.length > 0 && (
                <div className="space-y-1.5 border-t border-border/50 pt-2">
                  <p className="flex items-center gap-1 text-[11px] font-medium text-muted-foreground">
                    <Users className="size-3" /> Top Waiters / Captains
                  </p>
                  {hospitality.waiters.map((w) => (
                    <div
                      key={w.waiterName}
                      className="flex items-center justify-between text-[11px] tabular-nums"
                    >
                      <span className="truncate font-medium text-foreground">
                        {w.waiterName}
                      </span>
                      <span className="text-muted-foreground">
                        {w.kotCount} KOT ({w.servedCount} served)
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* 3. Kitchen Stations & Modifiers */}
            <div className="space-y-3 rounded-lg border border-border/60 bg-muted/15 p-3.5">
              <p className="text-xs font-semibold text-foreground">
                KDS Station Load &amp; Add-ons
              </p>

              {hospitality.kitchenStations.length === 0 ? (
                <p className="text-xs text-muted-foreground">
                  No kitchen tickets fired in this window.
                </p>
              ) : (
                <div className="divide-y divide-border/50 rounded-md border border-border/60 bg-background">
                  {hospitality.kitchenStations.map((st) => (
                    <div
                      key={st.station}
                      className="flex items-center justify-between gap-2 px-3 py-2 text-xs"
                    >
                      <div>
                        <p className="font-semibold text-foreground">{st.station}</p>
                        <p className="text-[10px] text-muted-foreground tabular-nums">
                          {st.totalQuantity} items ({st.orderLineCount} lines)
                          {st.activePendingLines > 0
                            ? ` · ${st.activePendingLines} live queue`
                            : ""}
                        </p>
                      </div>
                      <div className="text-right tabular-nums">
                        <p className="text-[10px] text-muted-foreground">Modifiers</p>
                        <p className="font-semibold text-foreground">
                          {formatPosMoney(st.modifierRevenue, currency)}
                        </p>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
