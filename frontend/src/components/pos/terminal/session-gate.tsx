"use client";

import * as React from "react";
import { DoorOpen, Loader2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { useGetPosRegistersQuery } from "@/services/pos-register.service";
import { useOpenPosSessionMutation } from "@/services/pos-session.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useAppSelector } from "@/store/hooks";
import { useSelectedCompany } from "@/config/company-context";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { toast } from "sonner";

function stationStorageKey(companyId?: number | null, branchId?: number | null): string {
  return `pos_station_register_id.${companyId ?? "default"}.${branchId ?? "none"}`;
}

export function SessionGate() {
  const selectedCompany = useSelectedCompany();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const {
    data: registers,
    isLoading,
    isError,
    error,
    refetch,
  } = useGetPosRegistersQuery(
    { status: "ACTIVE", size: 100 },
    { skip: !activeBranchId }
  );
  const [openSession, { isLoading: isOpening }] = useOpenPosSessionMutation();

  const [registerId, setRegisterId] = React.useState<string>("");
  const [openingCash, setOpeningCash] = React.useState("0");

  const registerList = React.useMemo(() => registers?.content ?? [], [registers]);
  const storageKey = stationStorageKey(selectedCompany?.id, activeBranchId);

  // Restore saved station register scoped to the current (company, activeBranch)
  React.useEffect(() => {
    if (!activeBranchId) {
      setRegisterId("");
      return;
    }
    const saved = typeof window !== "undefined" ? localStorage.getItem(storageKey) : null;
    if (saved && registerList.some((r) => String(r.id) === saved)) {
      setRegisterId(saved);
    } else if (registerList.length === 1 && registerList[0]) {
      setRegisterId(String(registerList[0].id));
    } else {
      setRegisterId("");
    }
  }, [activeBranchId, storageKey, registerList]);

  const handleRegisterChange = (val: string) => {
    setRegisterId(val);
    try {
      localStorage.setItem(storageKey, val);
    } catch {
      // ignore
    }
  };

  const onSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!activeBranchId) {
      toast.error("Select an active branch before opening a POS session.");
      return;
    }
    if (!registerId) {
      toast.error("Select a register first.");
      return;
    }
    try {
      await openSession({
        registerId: Number(registerId),
        openingCashAmount: Number(openingCash) || 0,
      }).unwrap();
      try {
        localStorage.setItem(storageKey, registerId);
      } catch {
        // ignore
      }
      toast.success("Session opened. Ready to sell.");
    } catch (error) {
      toast.error(getApiErrorMessage(error) || "Could not open the session.");
    }
  };

  if (!activeBranchId) {
    return (
      <div className="mx-auto max-w-md space-y-4 py-6">
        <BranchRequiredBanner description="Select an active branch from the header switcher before picking a POS register or opening a cashier shift." />
      </div>
    );
  }

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-10">
        <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-md rounded-lg border p-6 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <DoorOpen className="h-5 w-5 text-primary" />
          <h1 className="text-lg font-semibold">Open a session</h1>
        </div>
        <BranchScopeBadge
          activeBranchId={activeBranchId}
          activeBranchName={activeBranchName}
          fallbackLabel="Select Branch"
        />
      </div>
      <p className="text-sm text-muted-foreground">
        Sales can only be rung on an open session. Pick a register in the active branch and count the opening cash.
      </p>

      {isError && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load registers for this branch."
          onRetry={() => void refetch()}
        />
      )}

      <form onSubmit={onSubmit} className="space-y-4">
        <div className="space-y-2">
          <Label htmlFor="register">Register</Label>
          <Select value={registerId} onValueChange={handleRegisterChange}>
            <SelectTrigger id="register" className="h-12">
              <SelectValue placeholder="Select a register" />
            </SelectTrigger>
            <SelectContent>
              {registerList.map((register) => (
                <SelectItem key={register.id} value={String(register.id)}>
                  {register.registerName} ({register.registerCode}) — {register.warehouseName}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          {registerList.length === 0 && (
            <p className="text-xs text-muted-foreground">
              No active registers in this branch. Create or activate a register for {activeBranchName || "this branch"} first.
            </p>
          )}
        </div>

        <div className="space-y-2">
          <Label htmlFor="opening-cash">Opening cash</Label>
          <Input
            id="opening-cash"
            type="number"
            min={0}
            step="0.01"
            value={openingCash}
            onChange={(event) => setOpeningCash(event.target.value)}
            className="h-12 text-lg"
          />
        </div>

        <Button type="submit" className="h-12 w-full" disabled={isOpening || !registerId}>
          {isOpening && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
          Open session
        </Button>
      </form>
    </div>
  );
}
