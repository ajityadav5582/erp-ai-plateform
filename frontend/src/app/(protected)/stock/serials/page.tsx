"use client";

import { useState } from "react";
import Link from "next/link";
import { ArrowLeft, Barcode, RefreshCw } from "lucide-react";
import {
  useGetSerialNumbersQuery,
  type ItemSerialStatus,
} from "@/services/stock.service";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatMoney } from "@/lib/sales-format";

const STATUS_BADGE: Record<ItemSerialStatus, string> = {
  IN_STOCK: "bg-emerald-100 text-emerald-800 hover:bg-emerald-100",
  SOLD: "bg-blue-100 text-blue-800 hover:bg-blue-100",
  RETURNED: "bg-amber-100 text-amber-800 hover:bg-amber-100",
  WRITTEN_OFF: "bg-red-100 text-red-800 hover:bg-red-100",
};

export default function SerialNumbersPage() {
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState<string>("ALL");

  const {
    data: serials = [],
    isLoading,
    isFetching,
    refetch,
  } = useGetSerialNumbersQuery({
    ...(status !== "ALL" ? { status: status as ItemSerialStatus } : {}),
    ...(search.trim() ? { q: search.trim() } : {}),
  });

  return (
    <div className="container mx-auto space-y-6 py-6 px-4 max-w-7xl">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-3">
          <Button variant="ghost" size="icon" asChild>
            <Link href="/stock">
              <ArrowLeft className="size-4" />
            </Link>
          </Button>
          <div>
            <h1 className="text-xl font-semibold tracking-tight flex items-center gap-2">
              <Barcode className="size-5 text-primary" />
              Serial Numbers &amp; Warranty
            </h1>
            <p className="text-xs text-muted-foreground">
              Opt-in serialized unit register tracking stock status, sale dates, and warranty expiry dates.
            </p>
          </div>
        </div>

        <Button
          variant="outline"
          size="sm"
          onClick={() => refetch()}
          disabled={isFetching}
        >
          <RefreshCw className={`mr-1.5 size-3.5 ${isFetching ? "animate-spin" : ""}`} />
          Refresh
        </Button>
      </div>

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <Input
          placeholder="Search serial / IMEI number..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="h-9 max-w-xs text-xs font-mono"
        />
        <Select value={status} onValueChange={setStatus}>
          <SelectTrigger className="h-9 w-44 text-xs">
            <SelectValue placeholder="All statuses" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="ALL">All Statuses</SelectItem>
            <SelectItem value="IN_STOCK">In Stock</SelectItem>
            <SelectItem value="SOLD">Sold</SelectItem>
            <SelectItem value="RETURNED">Returned</SelectItem>
            <SelectItem value="WRITTEN_OFF">Written Off</SelectItem>
          </SelectContent>
        </Select>
      </div>

      <div className="rounded-lg border overflow-x-auto bg-card">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Serial Number</TableHead>
              <TableHead>Item</TableHead>
              <TableHead>Status</TableHead>
              <TableHead className="text-right">Unit Cost</TableHead>
              <TableHead>Sold Date</TableHead>
              <TableHead>Warranty Until</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading ? (
              <TableRow>
                <TableCell colSpan={6} className="text-center py-8 text-xs text-muted-foreground">
                  Loading serial numbers...
                </TableCell>
              </TableRow>
            ) : serials.length === 0 ? (
              <TableRow>
                <TableCell colSpan={6} className="text-center py-8 text-xs text-muted-foreground">
                  No serial numbers matched the current filters.
                </TableCell>
              </TableRow>
            ) : (
              serials.map((row) => (
                <TableRow key={row.id}>
                  <TableCell className="font-mono text-xs font-medium">
                    {row.serialNumber}
                  </TableCell>
                  <TableCell className="text-xs">
                    {row.itemCode} — {row.itemName}
                  </TableCell>
                  <TableCell>
                    <Badge className={`text-[10px] ${STATUS_BADGE[row.status]}`}>
                      {row.status}
                    </Badge>
                  </TableCell>
                  <TableCell className="text-right font-mono text-xs">
                    {formatMoney(row.unitCost, "NPR")}
                  </TableCell>
                  <TableCell className="text-xs">{row.soldAt ?? "—"}</TableCell>
                  <TableCell className="text-xs font-medium">
                    {row.warrantyUntil ?? "—"}
                  </TableCell>
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
      </div>
    </div>
  );
}

