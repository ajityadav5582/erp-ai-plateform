"use client";

import React from "react";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { setBranchSelection, fetchMyBranches } from "@/store/slices/branch.slice";
import { api } from "@/services/api";

export function BranchSwitcher() {
  const dispatch = useAppDispatch();
  const activeCompanyId = useAppSelector((state) => state.branch.activeCompanyId);
  const activeBranchId = useAppSelector((state) => state.branch.activeBranchId);
  const availableBranches = useAppSelector((state) => state.branch.availableBranches);
  const loading = useAppSelector((state) => state.branch.loading);
  const error = useAppSelector((state) => state.branch.error);

  const handleChange = (event: React.ChangeEvent<HTMLSelectElement>) => {
    const value = event.target.value;
    if (value === "") {
      // No explicit "all branches" option exists; ignore empty selections.
      return;
    }
    const branchId = Number(value);
    if (branchId === activeBranchId) {
      // Selecting the already-active branch must not reset the cache.
      return;
    }
    const branch = availableBranches.find((item) => item.id === branchId);
    dispatch(
      setBranchSelection({
        branchId,
        branchName: branch?.branchName ?? null,
        companyId: activeCompanyId,
      })
    );
    // Branch-scoped cached data from the previous branch must not leak across
    // the switch. Reuse the existing API configuration's cache reset.
    dispatch(api.util.resetApiState());
  };

  if (loading) {
    return (
      <span className="max-w-[92px] truncate text-xs text-slate-300 sm:max-w-none sm:text-sm">
        Loading branches...
      </span>
    );
  }

  if (error) {
    return (
      <div className="flex items-center gap-1.5 text-xs text-red-200 sm:gap-2 sm:text-sm">
        <span className="hidden sm:inline">Branches unavailable</span>
        <button
          type="button"
          className="rounded border border-white/20 px-2 py-1 text-xs text-white hover:bg-white/10"
          onClick={() => void dispatch(fetchMyBranches(activeCompanyId ?? undefined))}
        >
          Retry
        </button>
      </div>
    );
  }

  if (availableBranches.length === 0) {
    return (
      <span className="max-w-[92px] truncate text-xs text-slate-300 sm:max-w-none sm:text-sm">
        No branches
      </span>
    );
  }

  return (
    <label className="flex min-w-0 items-center gap-2 text-sm text-slate-200">
      <span className="hidden sm:inline">Branch</span>
      <select
        value={activeBranchId ?? ""}
        onChange={handleChange}
        aria-label="Active branch"
        className="h-9 max-w-[96px] truncate rounded-md border border-white/20 bg-white/10 px-2 text-xs text-white outline-none focus:border-white/40 sm:max-w-44 sm:text-sm md:max-w-52"
      >
        {activeBranchId === null && (
          <option value="" disabled>
            Select a branch
          </option>
        )}
        {availableBranches.map((branch) => (
          <option key={branch.id} value={branch.id} className="bg-background text-foreground">
            {branch.branchName} ({branch.branchCode})
          </option>
        ))}
      </select>
    </label>
  );
}