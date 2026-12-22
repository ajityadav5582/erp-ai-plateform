"use client";

import { useEffect, useRef } from "react";
import { useGetActiveWarehousesQuery } from "@/services/warehouse.service";
import { useAppSelector } from "@/store/hooks";

/**
 * Labeled warehouse select shared by the stock reports.
 *
 * Bound to a `number | ""` value so a page can send `warehouseId` only when one
 * is chosen — the backend treats a missing filter as "all warehouses" (scoped
 * strictly to the active branch). Clears any stale warehouse selection when the
 * active branch changes.
 */
export function WarehouseFilter({
  value,
  onChange,
  id = "warehouse-filter",
}: {
  value: number | "";
  onChange: (value: number | "") => void;
  id?: string;
}) {
  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);
  const prevBranchRef = useRef<number | null>(activeBranchId);
  const { data: warehouses } = useGetActiveWarehousesQuery(undefined, {
    skip: !activeBranchId,
  });

  useEffect(() => {
    if (prevBranchRef.current !== activeBranchId) {
      prevBranchRef.current = activeBranchId;
      if (value !== "") {
        onChange("");
      }
    }
  }, [activeBranchId, value, onChange]);

  return (
    <div className="grid gap-1">
      <label htmlFor={id} className="text-sm text-muted-foreground">
        Warehouse
      </label>
      <select
        id={id}
        className="h-9 min-w-48 rounded border border-input bg-background px-2 text-sm"
        value={value}
        onChange={(e) => onChange(e.target.value ? Number(e.target.value) : "")}
      >
        <option value="">All warehouses</option>
        {(warehouses ?? []).map((w) => (
          <option key={w.id} value={w.id}>
            {w.name} ({w.code})
          </option>
        ))}
      </select>
    </div>
  );
}
