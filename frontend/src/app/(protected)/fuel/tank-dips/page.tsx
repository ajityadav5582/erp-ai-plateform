"use client";

import * as React from "react";
import { CheckCircle2, Droplets, Plus, RefreshCw } from "lucide-react";
import { toast } from "sonner";
import {
  useGetFuelTanksQuery,
  useGetFuelTankDipsQuery,
  useRecordFuelTankDipMutation,
  usePostFuelTankDipAdjustmentMutation,
} from "@/services/fuel.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatBs, safeAdToBs } from "@/lib/nepali-date";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ConsolidatedBranchToggle,
  ReportErrorBanner,
  useReportBranchScope,
} from "@/components/common/branch-scope-status";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Checkbox } from "@/components/ui/checkbox";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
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

function fmtQty(n: number | null | undefined, digits = 3) {
  if (n == null) return "—";
  return Number(n).toLocaleString("en-NP", {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function fmtDualDate(adIso: string | null | undefined) {
  if (!adIso) return "—";
  const bs = safeAdToBs(adIso);
  return bs ? `${formatBs(bs)} BS (${adIso})` : adIso;
}

export default function FuelTankDipsPage() {
  const {
    activeBranchId,
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const scopeMissing = !effectiveIncludeAllBranches && !activeBranchId;

  const scopeParams = React.useMemo(
    () => ({
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [effectiveBranchId, effectiveIncludeAllBranches]
  );

  const { data: tanks = [], refetch: refetchTanks } = useGetFuelTanksQuery(scopeParams, {
    skip: scopeMissing,
  });
  const {
    data: dips = [],
    isLoading,
    error,
    refetch,
  } = useGetFuelTankDipsQuery(scopeParams, { skip: scopeMissing });

  const [recordDip, { isLoading: recording }] = useRecordFuelTankDipMutation();
  const [postAdjustment, { isLoading: posting }] = usePostFuelTankDipAdjustmentMutation();

  const [modalOpen, setModalOpen] = React.useState(false);
  const [tankId, setTankId] = React.useState("");
  const [dipDate, setDipDate] = React.useState(() => new Date().toISOString().slice(0, 10));
  const [dipMm, setDipMm] = React.useState("1450");
  const [physicalLiters, setPhysicalLiters] = React.useState("");
  const [waterLevelMm, setWaterLevelMm] = React.useState("0");
  const [temperatureC, setTemperatureC] = React.useState("25");
  const [notes, setNotes] = React.useState("");
  const [postImmediately, setPostImmediately] = React.useState(false);

  const selectedTank = React.useMemo(
    () => tanks.find((t) => t.id === Number(tankId)) ?? null,
    [tanks, tankId]
  );

  const previewVariance = React.useMemo(() => {
    if (!selectedTank || physicalLiters.trim() === "") return null;
    const phys = Number(physicalLiters);
    if (!Number.isFinite(phys)) return null;
    return phys - Number(selectedTank.liveStockLiters ?? 0);
  }, [selectedTank, physicalLiters]);

  const openModal = () => {
    const first = tanks[0];
    setTankId(first ? String(first.id) : "");
    setDipDate(new Date().toISOString().slice(0, 10));
    setDipMm("1450");
    setPhysicalLiters(first ? String(first.liveStockLiters) : "");
    setWaterLevelMm("0");
    setTemperatureC("25");
    setNotes("");
    setPostImmediately(false);
    setModalOpen(true);
  };

  const handleRecordDip = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!tankId) {
      toast.error("Select an underground tank.");
      return;
    }
    try {
      await recordDip({
        tankId: Number(tankId),
        dipDate,
        dipMm: Number(dipMm),
        physicalLiters: Number(physicalLiters),
        waterLevelMm: waterLevelMm ? Number(waterLevelMm) : undefined,
        temperatureC: temperatureC ? Number(temperatureC) : undefined,
        notes: notes.trim() || undefined,
        postAdjustment: postImmediately,
      }).unwrap();
      toast.success(
        postImmediately
          ? "Tank dip recorded and inventory variance posted."
          : "Tank dip recorded as draft."
      );
      setModalOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to record tank dip."));
    }
  };

  const handlePostExisting = async (dipId: number) => {
    try {
      await postAdjustment(dipId).unwrap();
      toast.success("Inventory variance adjustment posted.");
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to post dip adjustment."));
    }
  };

  const canWrite = !effectiveIncludeAllBranches && activeBranchId != null;

  return (
    <div className="space-y-6 p-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">
            Underground Tank Dip Reconciliation
          </h1>
          <p className="text-sm text-muted-foreground">
            Compare physical dip-stick readings against live book inventory and post evaporation/shrinkage adjustments.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <BranchScopeBadge
            activeBranchId={activeBranchId}
            activeBranchName={activeBranchName}
            isConsolidated={effectiveIncludeAllBranches}
          />
          {isCompanyWideAdmin && (
            <ConsolidatedBranchToggle
              checked={includeAllBranches}
              onCheckedChange={setIncludeAllBranches}
            />
          )}
          <Button
            variant="outline"
            size="sm"
            onClick={() => {
              refetchTanks();
              refetch();
            }}
          >
            <RefreshCw className="mr-1.5 h-4 w-4" />
            Refresh
          </Button>
          <Button size="sm" onClick={openModal} disabled={!canWrite || tanks.length === 0}>
            <Plus className="mr-1.5 h-4 w-4" />
            Record Tank Dip
          </Button>
        </div>
      </div>

      {scopeMissing && <BranchRequiredBanner />}
      {error && <ReportErrorBanner error={error} onRetry={refetch} />}

      {!scopeMissing && (
        <Card>
          <CardHeader className="flex flex-row items-center gap-2 pb-3">
            <Droplets className="h-5 w-5 text-primary" />
            <CardTitle className="text-base">Dip Readings &amp; Variance Log</CardTitle>
          </CardHeader>
          <CardContent className="p-0">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Dip Date (BS / AD)</TableHead>
                  {effectiveIncludeAllBranches && <TableHead>Branch</TableHead>}
                  <TableHead>Tank</TableHead>
                  <TableHead className="text-right">Dip (mm)</TableHead>
                  <TableHead className="text-right">Physical (L)</TableHead>
                  <TableHead className="text-right">Book Stock (L)</TableHead>
                  <TableHead className="text-right">Variance (L)</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Action</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading ? (
                  <TableRow>
                    <TableCell colSpan={9} className="py-8 text-center text-muted-foreground">
                      Loading dip reconciliation history...
                    </TableCell>
                  </TableRow>
                ) : dips.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={9} className="py-8 text-center text-muted-foreground">
                      No tank dip readings recorded yet.
                    </TableCell>
                  </TableRow>
                ) : (
                  dips.map((dip) => {
                    const variance = Number(dip.varianceLiters ?? 0);
                    const varianceClass =
                      Math.abs(variance) < 0.001
                        ? "text-muted-foreground"
                        : variance < 0
                        ? "text-rose-600 font-semibold"
                        : "text-emerald-600 font-semibold";
                    return (
                      <TableRow key={dip.id}>
                        <TableCell className="text-xs font-medium">
                          {fmtDualDate(dip.dipDate)}
                        </TableCell>
                        {effectiveIncludeAllBranches && (
                          <TableCell className="text-xs">{dip.branchName ?? `#${dip.branchId}`}</TableCell>
                        )}
                        <TableCell>
                          <div className="font-medium">{dip.tankName ?? `#${dip.tankId}`}</div>
                          <div className="text-xs text-muted-foreground">
                            {dip.tankCode} · {dip.fuelItemName ?? ""}
                          </div>
                        </TableCell>
                        <TableCell className="text-right font-mono text-sm">
                          {fmtQty(dip.dipMm, 2)}
                        </TableCell>
                        <TableCell className="text-right font-mono text-sm">
                          {fmtQty(dip.physicalLiters)}
                        </TableCell>
                        <TableCell className="text-right font-mono text-sm">
                          {fmtQty(dip.bookLiters)}
                        </TableCell>
                        <TableCell className={`text-right font-mono text-sm ${varianceClass}`}>
                          {variance > 0 ? "+" : ""}
                          {fmtQty(variance)}
                        </TableCell>
                        <TableCell>
                          <Badge variant={dip.status === "POSTED" ? "default" : "secondary"}>
                            {dip.status}
                          </Badge>
                        </TableCell>
                        <TableCell className="text-right">
                          {dip.status === "DRAFT" ? (
                            <Button
                              size="sm"
                              variant="outline"
                              disabled={!canWrite || posting}
                              onClick={() => handlePostExisting(dip.id)}
                            >
                              <CheckCircle2 className="mr-1 h-3.5 w-3.5" />
                              Post Adjustment
                            </Button>
                          ) : (
                            <span className="text-xs text-muted-foreground">
                              {dip.stockAdjustmentId ? `Adj #${dip.stockAdjustmentId}` : "Matched"}
                            </span>
                          )}
                        </TableCell>
                      </TableRow>
                    );
                  })
                )}
              </TableBody>
            </Table>
          </CardContent>
        </Card>
      )}

      <Dialog open={modalOpen} onOpenChange={setModalOpen}>
        <DialogContent className="sm:max-w-lg">
          <DialogHeader>
            <DialogTitle>Record Underground Tank Dip</DialogTitle>
          </DialogHeader>
          <form onSubmit={handleRecordDip} className="space-y-4">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label>Underground Tank</Label>
                <Select value={tankId} onValueChange={setTankId} required>
                  <SelectTrigger>
                    <SelectValue placeholder="Select tank" />
                  </SelectTrigger>
                  <SelectContent>
                    {tanks.map((t) => (
                      <SelectItem key={t.id} value={String(t.id)}>
                        {t.code} · {t.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
              <div className="space-y-1.5">
                <Label>Dip Date (AD)</Label>
                <Input
                  type="date"
                  value={dipDate}
                  onChange={(e) => setDipDate(e.target.value)}
                  required
                />
              </div>
            </div>

            {selectedTank && (
              <div className="rounded-md border bg-muted/40 px-3 py-2 text-xs flex items-center justify-between">
                <span>
                  Current Warehouse Book Stock ({selectedTank.fuelItemName ?? selectedTank.code}):
                </span>
                <span className="font-mono font-semibold">
                  {fmtQty(selectedTank.liveStockLiters)} L
                </span>
              </div>
            )}

            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label>Dip Rod Level (mm)</Label>
                <Input
                  type="number"
                  step="0.01"
                  min="0"
                  value={dipMm}
                  onChange={(e) => setDipMm(e.target.value)}
                  required
                />
              </div>
              <div className="space-y-1.5">
                <Label>Physical Liters (Calibrated)</Label>
                <Input
                  type="number"
                  step="0.001"
                  min="0"
                  value={physicalLiters}
                  onChange={(e) => setPhysicalLiters(e.target.value)}
                  required
                />
              </div>
            </div>

            {previewVariance !== null && (
              <div className="rounded-md border px-3 py-2 text-xs flex items-center justify-between">
                <span>Estimated Evaporation / Shrinkage Variance:</span>
                <span
                  className={
                    previewVariance < 0
                      ? "font-mono font-semibold text-rose-600"
                      : previewVariance > 0
                      ? "font-mono font-semibold text-emerald-600"
                      : "font-mono text-muted-foreground"
                  }
                >
                  {previewVariance > 0 ? "+" : ""}
                  {fmtQty(previewVariance)} L
                </span>
              </div>
            )}

            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label>Water Level (mm)</Label>
                <Input
                  type="number"
                  step="0.01"
                  min="0"
                  value={waterLevelMm}
                  onChange={(e) => setWaterLevelMm(e.target.value)}
                />
              </div>
              <div className="space-y-1.5">
                <Label>Fuel Temperature (°C)</Label>
                <Input
                  type="number"
                  step="0.1"
                  value={temperatureC}
                  onChange={(e) => setTemperatureC(e.target.value)}
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <Label>Notes</Label>
              <Input
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Morning dip check / evaporation log"
              />
            </div>

            <label className="flex items-center gap-2 text-sm cursor-pointer">
              <Checkbox
                checked={postImmediately}
                onCheckedChange={(v) => setPostImmediately(Boolean(v))}
              />
              <span>Post variance directly as Stock Adjustment</span>
            </label>

            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setModalOpen(false)}>
                Cancel
              </Button>
              <Button type="submit" disabled={recording}>
                Save Dip Reading
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}

