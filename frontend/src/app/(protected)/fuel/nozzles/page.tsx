"use client";

import * as React from "react";
import {
  CheckCircle2,
  Droplets,
  Fuel,
  Gauge,
  Pencil,
  Plus,
  RefreshCw,
  X,
} from "lucide-react";
import { toast } from "sonner";
import {
  useCreateFuelNozzleMutation,
  useCreateFuelTankMutation,
  useGetFuelNozzlesQuery,
  useGetFuelTanksQuery,
  useUpdateFuelNozzleMutation,
  useUpdateFuelTankMutation,
  type FuelNozzleResponse,
  type FuelTankResponse,
} from "@/services/fuel.service";
import { useGetActiveWarehousesQuery } from "@/services/warehouse.service";
import { useGetActiveItemsQuery } from "@/services/item.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useHasPermission } from "@/hooks/use-permission";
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
  DialogClose,
  DialogContent,
  DialogDescription,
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
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";

function fmtQty(n: number | null | undefined, digits = 3) {
  if (n == null) return "—";
  return Number(n).toLocaleString("en-NP", {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function fmtMoney(n: number | null | undefined) {
  if (n == null) return "—";
  return `NPR ${Number(n).toLocaleString("en-NP", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;
}

export default function FuelNozzlesPage() {
  const {
    activeBranchId,
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const canAdjustInventory = useHasPermission("INVENTORY_ADJUST");
  const scopeMissing = !effectiveIncludeAllBranches && !activeBranchId;
  const canWrite =
    !effectiveIncludeAllBranches && activeBranchId != null && canAdjustInventory;

  const scopeParams = React.useMemo(
    () => ({
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [effectiveBranchId, effectiveIncludeAllBranches]
  );

  const {
    data: tanks = [],
    isLoading: tanksLoading,
    error: tanksError,
    refetch: refetchTanks,
  } = useGetFuelTanksQuery(scopeParams, { skip: scopeMissing });

  const {
    data: nozzles = [],
    isLoading: nozzlesLoading,
    error: nozzlesError,
    refetch: refetchNozzles,
  } = useGetFuelNozzlesQuery(scopeParams, { skip: scopeMissing });

  const { data: allActiveWarehouses = [] } = useGetActiveWarehousesQuery(
    undefined,
    { skip: !canWrite }
  );
  const { data: itemsPage } = useGetActiveItemsQuery(
    { size: 200 },
    { skip: !canWrite }
  );

  const branchWarehouses = React.useMemo(() => {
    if (!activeBranchId) return allActiveWarehouses;
    return allActiveWarehouses.filter(
      (w) => w.branchId == null || w.branchId === activeBranchId
    );
  }, [allActiveWarehouses, activeBranchId]);

  const activeItems = React.useMemo(
    () => itemsPage?.content ?? [],
    [itemsPage]
  );

  const [createTank, { isLoading: creatingTank }] = useCreateFuelTankMutation();
  const [updateTank, { isLoading: updatingTank }] = useUpdateFuelTankMutation();
  const [createNozzle, { isLoading: creatingNozzle }] =
    useCreateFuelNozzleMutation();
  const [updateNozzle, { isLoading: updatingNozzle }] =
    useUpdateFuelNozzleMutation();

  const [activeTab, setActiveTab] = React.useState<"nozzles" | "tanks">(
    "nozzles"
  );

  // Tank modal state
  const [tankModalOpen, setTankModalOpen] = React.useState(false);
  const [editingTank, setEditingTank] =
    React.useState<FuelTankResponse | null>(null);
  const [tankCode, setTankCode] = React.useState("");
  const [tankName, setTankName] = React.useState("");
  const [tankFuelItemId, setTankFuelItemId] = React.useState("");
  const [tankWarehouseId, setTankWarehouseId] = React.useState("");
  const [tankCapacity, setTankCapacity] = React.useState("");
  const [tankActive, setTankActive] = React.useState(true);

  // Nozzle modal state
  const [nozzleModalOpen, setNozzleModalOpen] = React.useState(false);
  const [editingNozzle, setEditingNozzle] =
    React.useState<FuelNozzleResponse | null>(null);
  const [nozzleCode, setNozzleCode] = React.useState("");
  const [nozzleName, setNozzleName] = React.useState("");
  const [nozzleDispenser, setNozzleDispenser] = React.useState("");
  const [nozzleTankId, setNozzleTankId] = React.useState("");
  const [nozzleMeter, setNozzleMeter] = React.useState("0");
  const [nozzlePrice, setNozzlePrice] = React.useState("");
  const [nozzleActive, setNozzleActive] = React.useState(true);

  const activeTanks = React.useMemo(
    () => tanks.filter((t) => t.isActive),
    [tanks]
  );

  const totalCapacity = React.useMemo(
    () => tanks.reduce((sum, t) => sum + Number(t.capacityLiters ?? 0), 0),
    [tanks]
  );

  const totalLiveStock = React.useMemo(
    () => tanks.reduce((sum, t) => sum + Number(t.liveStockLiters ?? 0), 0),
    [tanks]
  );

  const activeNozzlesCount = React.useMemo(
    () => nozzles.filter((n) => n.isActive).length,
    [nozzles]
  );

  const openCreateTank = () => {
    setEditingTank(null);
    setTankCode(`TNK-${tanks.length + 1}`);
    setTankName("");
    setTankFuelItemId(activeItems[0] ? String(activeItems[0].id) : "");
    setTankWarehouseId(
      branchWarehouses[0] ? String(branchWarehouses[0].id) : ""
    );
    setTankCapacity("10000");
    setTankActive(true);
    setTankModalOpen(true);
  };

  const openEditTank = (tank: FuelTankResponse) => {
    setEditingTank(tank);
    setTankCode(tank.code);
    setTankName(tank.name);
    setTankFuelItemId(String(tank.fuelItemId));
    setTankWarehouseId(String(tank.warehouseId));
    setTankCapacity(String(tank.capacityLiters));
    setTankActive(Boolean(tank.isActive));
    setTankModalOpen(true);
  };

  const handleSaveTank = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!tankCode.trim() || !tankName.trim()) {
      toast.error("Tank code and name are required.");
      return;
    }
    if (!tankFuelItemId || !tankWarehouseId) {
      toast.error("Select both a fuel item and storage warehouse.");
      return;
    }
    const capacity = Number(tankCapacity);
    if (!Number.isFinite(capacity) || capacity <= 0) {
      toast.error("Capacity must be greater than zero.");
      return;
    }

    const body = {
      branchId: editingTank ? editingTank.branchId : activeBranchId,
      code: tankCode.trim().toUpperCase(),
      name: tankName.trim(),
      fuelItemId: Number(tankFuelItemId),
      warehouseId: Number(tankWarehouseId),
      capacityLiters: capacity,
      isActive: tankActive,
    };

    try {
      if (editingTank) {
        await updateTank({ id: editingTank.id, body }).unwrap();
        toast.success(`Updated tank ${body.code}.`);
      } else {
        await createTank(body).unwrap();
        toast.success(`Created tank ${body.code}.`);
      }
      setTankModalOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to save fuel tank."));
    }
  };

  const handleNozzleTankChange = (nextTankId: string) => {
    setNozzleTankId(nextTankId);
    if (!editingNozzle) {
      const tank = tanks.find((t) => t.id === Number(nextTankId));
      const matchedItem = tank
        ? activeItems.find((item) => item.id === tank.fuelItemId)
        : undefined;
      if (matchedItem?.sellingPrice != null && !nozzlePrice) {
        setNozzlePrice(String(matchedItem.sellingPrice));
      }
    }
  };

  const openCreateNozzle = () => {
    const defaultTank = activeTanks[0] ?? tanks[0] ?? null;
    const matchedItem = defaultTank
      ? activeItems.find((item) => item.id === defaultTank.fuelItemId)
      : undefined;

    setEditingNozzle(null);
    setNozzleCode(`NZL-${nozzles.length + 1}`);
    setNozzleName("");
    setNozzleDispenser("");
    setNozzleTankId(defaultTank ? String(defaultTank.id) : "");
    setNozzleMeter("0");
    setNozzlePrice(
      matchedItem?.sellingPrice != null ? String(matchedItem.sellingPrice) : ""
    );
    setNozzleActive(true);
    setNozzleModalOpen(true);
  };

  const openEditNozzle = (nozzle: FuelNozzleResponse) => {
    setEditingNozzle(nozzle);
    setNozzleCode(nozzle.code);
    setNozzleName(nozzle.name);
    setNozzleDispenser(nozzle.dispenserName ?? "");
    setNozzleTankId(String(nozzle.tankId));
    setNozzleMeter(String(nozzle.currentMeterReading));
    setNozzlePrice(String(nozzle.unitPrice));
    setNozzleActive(Boolean(nozzle.isActive));
    setNozzleModalOpen(true);
  };

  const handleSaveNozzle = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!nozzleCode.trim() || !nozzleName.trim()) {
      toast.error("Nozzle code and name are required.");
      return;
    }
    if (!nozzleTankId) {
      toast.error("Select a linked underground tank.");
      return;
    }
    const meterReading = Number(nozzleMeter);
    const unitPrice = Number(nozzlePrice);
    if (!Number.isFinite(meterReading) || meterReading < 0) {
      toast.error("Meter reading must be zero or positive.");
      return;
    }
    if (!Number.isFinite(unitPrice) || unitPrice <= 0) {
      toast.error("Unit price must be greater than zero.");
      return;
    }

    const linkedTank = tanks.find((t) => t.id === Number(nozzleTankId));
    const body = {
      branchId: editingNozzle ? editingNozzle.branchId : activeBranchId,
      code: nozzleCode.trim().toUpperCase(),
      name: nozzleName.trim(),
      dispenserName: nozzleDispenser.trim() || undefined,
      tankId: Number(nozzleTankId),
      fuelItemId: linkedTank?.fuelItemId ?? editingNozzle?.fuelItemId ?? null,
      currentMeterReading: meterReading,
      unitPrice,
      isActive: nozzleActive,
    };

    try {
      if (editingNozzle) {
        await updateNozzle({ id: editingNozzle.id, body }).unwrap();
        toast.success(`Updated nozzle ${body.code}.`);
      } else {
        await createNozzle(body).unwrap();
        toast.success(`Created nozzle ${body.code}.`);
      }
      setNozzleModalOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to save fuel nozzle."));
    }
  };

  const combinedError = nozzlesError ?? tanksError;
  const savingTank = creatingTank || updatingTank;
  const savingNozzle = creatingNozzle || updatingNozzle;

  return (
    <div className="space-y-6 p-4 sm:p-6">
      {/* Page Header */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">
            Fuel Tanks &amp; Nozzles
          </h1>
          <p className="text-sm text-muted-foreground">
            Configure underground storage tanks, dispenser nozzles, opening
            meter readings, and live fuel selling rates.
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
              refetchNozzles();
            }}
          >
            <RefreshCw className="mr-1.5 h-4 w-4" />
            Refresh
          </Button>
          {activeTab === "tanks" ? (
            <Button size="sm" onClick={openCreateTank} disabled={!canWrite}>
              <Plus className="mr-1.5 h-4 w-4" />
              New Tank
            </Button>
          ) : (
            <Button
              size="sm"
              onClick={openCreateNozzle}
              disabled={!canWrite || tanks.length === 0}
              title={
                tanks.length === 0
                  ? "Create an underground tank before adding nozzles"
                  : undefined
              }
            >
              <Plus className="mr-1.5 h-4 w-4" />
              New Nozzle
            </Button>
          )}
        </div>
      </div>

      {scopeMissing && <BranchRequiredBanner />}
      {combinedError && (
        <ReportErrorBanner
          error={combinedError}
          onRetry={() => {
            refetchTanks();
            refetchNozzles();
          }}
        />
      )}

      {!scopeMissing && (
        <>
          {/* Summary KPI Strip */}
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            <Card>
              <CardContent className="p-4">
                <p className="text-xs font-medium text-muted-foreground">
                  Active Tanks
                </p>
                <p className="mt-1 text-2xl font-bold tabular-nums">
                  {activeTanks.length}
                </p>
              </CardContent>
            </Card>
            <Card>
              <CardContent className="p-4">
                <p className="text-xs font-medium text-muted-foreground">
                  Active Nozzles
                </p>
                <p className="mt-1 text-2xl font-bold tabular-nums">
                  {activeNozzlesCount}
                </p>
              </CardContent>
            </Card>
            <Card>
              <CardContent className="p-4">
                <p className="text-xs font-medium text-muted-foreground">
                  Total Tank Capacity
                </p>
                <p className="mt-1 text-2xl font-bold font-mono tabular-nums">
                  {fmtQty(totalCapacity, 0)} L
                </p>
              </CardContent>
            </Card>
            <Card>
              <CardContent className="p-4">
                <p className="text-xs font-medium text-muted-foreground">
                  Live Fuel Book Stock
                </p>
                <p className="mt-1 text-2xl font-bold font-mono tabular-nums text-primary">
                  {fmtQty(totalLiveStock, 1)} L
                </p>
              </CardContent>
            </Card>
          </div>

          <Tabs
            value={activeTab}
            onValueChange={(v) => setActiveTab(v as "nozzles" | "tanks")}
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <TabsList>
                <TabsTrigger value="nozzles" className="gap-1.5">
                  <Gauge className="h-4 w-4" />
                  Fuel Nozzles ({nozzles.length})
                </TabsTrigger>
                <TabsTrigger value="tanks" className="gap-1.5">
                  <Droplets className="h-4 w-4" />
                  Underground Tanks ({tanks.length})
                </TabsTrigger>
              </TabsList>
              {activeTab === "nozzles" && tanks.length === 0 && !tanksLoading && (
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => {
                    setActiveTab("tanks");
                    if (canWrite) openCreateTank();
                  }}
                  disabled={!canWrite}
                >
                  <Plus className="mr-1.5 h-3.5 w-3.5" />
                  Add First Tank
                </Button>
              )}
            </div>

            {/* Fuel Nozzles Tab */}
            <TabsContent value="nozzles" className="mt-4">
              <Card>
                <CardHeader className="flex flex-row items-center justify-between gap-2 pb-3">
                  <div className="flex items-center gap-2">
                    <Gauge className="h-5 w-5 text-primary" />
                    <CardTitle className="text-base">
                      Dispenser Nozzles
                    </CardTitle>
                  </div>
                </CardHeader>
                <CardContent className="p-0">
                  {nozzlesLoading ? (
                    <div className="py-10 text-center text-sm text-muted-foreground">
                      Loading fuel nozzles...
                    </div>
                  ) : nozzles.length === 0 ? (
                    <div className="px-4 py-10 text-center text-sm text-muted-foreground space-y-2">
                      <p>
                        {tanks.length === 0
                          ? "Create an underground fuel tank first, then link dispenser nozzles to it."
                          : "No fuel nozzles configured for this branch yet."}
                      </p>
                      {canWrite && (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={
                            tanks.length === 0
                              ? openCreateTank
                              : openCreateNozzle
                          }
                        >
                          <Plus className="mr-1.5 h-3.5 w-3.5" />
                          {tanks.length === 0 ? "New Tank" : "New Nozzle"}
                        </Button>
                      )}
                    </div>
                  ) : (
                    <>
                      {/* Mobile Cards */}
                      <div className="divide-y sm:hidden">
                        {nozzles.map((nozzle) => (
                          <div key={nozzle.id} className="p-4 space-y-2 text-xs">
                            <div className="flex items-start justify-between gap-2">
                              <div className="min-w-0">
                                <div className="font-semibold text-sm truncate">
                                  {nozzle.code} · {nozzle.name}
                                </div>
                                <div className="text-muted-foreground truncate">
                                  {nozzle.dispenserName || "Dispenser"} ·{" "}
                                  {nozzle.tankCode ?? `#${nozzle.tankId}`} (
                                  {nozzle.fuelItemName ?? "Fuel"})
                                </div>
                                {effectiveIncludeAllBranches && (
                                  <div className="text-muted-foreground">
                                    Branch:{" "}
                                    {nozzle.branchName ?? `#${nozzle.branchId}`}
                                  </div>
                                )}
                              </div>
                              <Badge
                                variant={
                                  nozzle.isActive ? "default" : "secondary"
                                }
                                className="shrink-0"
                              >
                                {nozzle.isActive ? "Active" : "Inactive"}
                              </Badge>
                            </div>
                            <div className="flex items-center justify-between pt-1">
                              <div className="space-y-0.5">
                                <span className="text-muted-foreground block">
                                  Meter:{" "}
                                  <span className="font-mono font-medium text-foreground tabular-nums">
                                    {fmtQty(nozzle.currentMeterReading)} L
                                  </span>
                                </span>
                                <span className="text-muted-foreground block">
                                  Rate:{" "}
                                  <span className="font-mono font-semibold text-foreground tabular-nums">
                                    {fmtMoney(nozzle.unitPrice)} / L
                                  </span>
                                </span>
                              </div>
                              <Button
                                size="sm"
                                variant="outline"
                                disabled={!canAdjustInventory}
                                onClick={() => openEditNozzle(nozzle)}
                              >
                                <Pencil className="mr-1 h-3.5 w-3.5" />
                                Edit
                              </Button>
                            </div>
                          </div>
                        ))}
                      </div>

                      {/* Desktop Table */}
                      <div className="hidden sm:block">
                        <Table>
                          <TableHeader>
                            <TableRow>
                              <TableHead>Nozzle</TableHead>
                              {effectiveIncludeAllBranches && (
                                <TableHead>Branch</TableHead>
                              )}
                              <TableHead>Dispenser</TableHead>
                              <TableHead>Linked Tank &amp; Fuel</TableHead>
                              <TableHead className="text-right">
                                Meter Reading (L)
                              </TableHead>
                              <TableHead className="text-right">
                                Unit Price
                              </TableHead>
                              <TableHead>Status</TableHead>
                              <TableHead className="text-right">
                                Action
                              </TableHead>
                            </TableRow>
                          </TableHeader>
                          <TableBody>
                            {nozzles.map((nozzle) => (
                              <TableRow key={nozzle.id}>
                                <TableCell>
                                  <div className="font-medium">
                                    {nozzle.code}
                                  </div>
                                  <div className="text-xs text-muted-foreground">
                                    {nozzle.name}
                                  </div>
                                </TableCell>
                                {effectiveIncludeAllBranches && (
                                  <TableCell className="text-xs">
                                    {nozzle.branchName ??
                                      `#${nozzle.branchId}`}
                                  </TableCell>
                                )}
                                <TableCell className="text-sm">
                                  {nozzle.dispenserName || "—"}
                                </TableCell>
                                <TableCell>
                                  <div className="text-sm font-medium">
                                    {nozzle.tankCode ?? `#${nozzle.tankId}`} ·{" "}
                                    {nozzle.tankName ?? ""}
                                  </div>
                                  <div className="text-xs text-muted-foreground">
                                    {nozzle.fuelItemName ??
                                      `Item #${nozzle.fuelItemId}`}
                                    {nozzle.fuelItemSku
                                      ? ` (${nozzle.fuelItemSku})`
                                      : ""}
                                  </div>
                                </TableCell>
                                <TableCell className="text-right font-mono text-sm tabular-nums">
                                  {fmtQty(nozzle.currentMeterReading)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-sm font-semibold tabular-nums">
                                  {fmtMoney(nozzle.unitPrice)}
                                </TableCell>
                                <TableCell>
                                  <Badge
                                    variant={
                                      nozzle.isActive ? "default" : "secondary"
                                    }
                                  >
                                    {nozzle.isActive ? "Active" : "Inactive"}
                                  </Badge>
                                </TableCell>
                                <TableCell className="text-right">
                                  <Button
                                    size="sm"
                                    variant="outline"
                                    disabled={!canAdjustInventory}
                                    onClick={() => openEditNozzle(nozzle)}
                                  >
                                    <Pencil className="mr-1 h-3.5 w-3.5" />
                                    Edit
                                  </Button>
                                </TableCell>
                              </TableRow>
                            ))}
                          </TableBody>
                        </Table>
                      </div>
                    </>
                  )}
                </CardContent>
              </Card>
            </TabsContent>

            {/* Underground Tanks Tab */}
            <TabsContent value="tanks" className="mt-4">
              <Card>
                <CardHeader className="flex flex-row items-center gap-2 pb-3">
                  <Droplets className="h-5 w-5 text-primary" />
                  <CardTitle className="text-base">
                    Underground Storage Tanks
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-0">
                  {tanksLoading ? (
                    <div className="py-10 text-center text-sm text-muted-foreground">
                      Loading underground tanks...
                    </div>
                  ) : tanks.length === 0 ? (
                    <div className="px-4 py-10 text-center text-sm text-muted-foreground space-y-2">
                      <p>No underground fuel tanks configured yet.</p>
                      {canWrite && (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={openCreateTank}
                        >
                          <Plus className="mr-1.5 h-3.5 w-3.5" />
                          New Tank
                        </Button>
                      )}
                    </div>
                  ) : (
                    <>
                      {/* Mobile Cards */}
                      <div className="divide-y sm:hidden">
                        {tanks.map((tank) => (
                          <div key={tank.id} className="p-4 space-y-2 text-xs">
                            <div className="flex items-start justify-between gap-2">
                              <div className="min-w-0">
                                <div className="font-semibold text-sm truncate">
                                  {tank.code} · {tank.name}
                                </div>
                                <div className="text-muted-foreground truncate">
                                  {tank.fuelItemName ??
                                    `Item #${tank.fuelItemId}`}{" "}
                                  · {tank.warehouseName ?? `WH #${tank.warehouseId}`}
                                </div>
                                {effectiveIncludeAllBranches && (
                                  <div className="text-muted-foreground">
                                    Branch:{" "}
                                    {tank.branchName ?? `#${tank.branchId}`}
                                  </div>
                                )}
                              </div>
                              <Badge
                                variant={tank.isActive ? "default" : "secondary"}
                                className="shrink-0"
                              >
                                {tank.isActive ? "Active" : "Inactive"}
                              </Badge>
                            </div>
                            <div className="flex items-center justify-between pt-1">
                              <div className="space-y-0.5">
                                <span className="text-muted-foreground block">
                                  Capacity:{" "}
                                  <span className="font-mono font-medium text-foreground tabular-nums">
                                    {fmtQty(tank.capacityLiters, 0)} L
                                  </span>
                                </span>
                                <span className="text-muted-foreground block">
                                  Live Stock:{" "}
                                  <span className="font-mono font-semibold text-foreground tabular-nums">
                                    {fmtQty(tank.liveStockLiters)} L
                                  </span>
                                </span>
                              </div>
                              <Button
                                size="sm"
                                variant="outline"
                                disabled={!canAdjustInventory}
                                onClick={() => openEditTank(tank)}
                              >
                                <Pencil className="mr-1 h-3.5 w-3.5" />
                                Edit
                              </Button>
                            </div>
                          </div>
                        ))}
                      </div>

                      {/* Desktop Table */}
                      <div className="hidden sm:block">
                        <Table>
                          <TableHeader>
                            <TableRow>
                              <TableHead>Tank</TableHead>
                              {effectiveIncludeAllBranches && (
                                <TableHead>Branch</TableHead>
                              )}
                              <TableHead>Fuel Item</TableHead>
                              <TableHead>Warehouse</TableHead>
                              <TableHead className="text-right">
                                Capacity (L)
                              </TableHead>
                              <TableHead className="text-right">
                                Live Stock (L)
                              </TableHead>
                              <TableHead className="text-right">
                                Last Dip (L)
                              </TableHead>
                              <TableHead>Status</TableHead>
                              <TableHead className="text-right">
                                Action
                              </TableHead>
                            </TableRow>
                          </TableHeader>
                          <TableBody>
                            {tanks.map((tank) => (
                              <TableRow key={tank.id}>
                                <TableCell>
                                  <div className="font-medium">{tank.code}</div>
                                  <div className="text-xs text-muted-foreground">
                                    {tank.name}
                                  </div>
                                </TableCell>
                                {effectiveIncludeAllBranches && (
                                  <TableCell className="text-xs">
                                    {tank.branchName ?? `#${tank.branchId}`}
                                  </TableCell>
                                )}
                                <TableCell>
                                  <div className="text-sm font-medium">
                                    {tank.fuelItemName ??
                                      `Item #${tank.fuelItemId}`}
                                  </div>
                                  <div className="text-xs text-muted-foreground">
                                    {tank.fuelItemSku ?? ""}
                                  </div>
                                </TableCell>
                                <TableCell className="text-sm">
                                  {tank.warehouseName ?? `#${tank.warehouseId}`}
                                </TableCell>
                                <TableCell className="text-right font-mono text-sm tabular-nums">
                                  {fmtQty(tank.capacityLiters, 0)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-sm font-semibold tabular-nums">
                                  {fmtQty(tank.liveStockLiters)}
                                </TableCell>
                                <TableCell className="text-right font-mono text-sm text-muted-foreground tabular-nums">
                                  {tank.lastDipLiters != null
                                    ? fmtQty(tank.lastDipLiters)
                                    : "—"}
                                </TableCell>
                                <TableCell>
                                  <Badge
                                    variant={
                                      tank.isActive ? "default" : "secondary"
                                    }
                                  >
                                    {tank.isActive ? "Active" : "Inactive"}
                                  </Badge>
                                </TableCell>
                                <TableCell className="text-right">
                                  <Button
                                    size="sm"
                                    variant="outline"
                                    disabled={!canAdjustInventory}
                                    onClick={() => openEditTank(tank)}
                                  >
                                    <Pencil className="mr-1 h-3.5 w-3.5" />
                                    Edit
                                  </Button>
                                </TableCell>
                              </TableRow>
                            ))}
                          </TableBody>
                        </Table>
                      </div>
                    </>
                  )}
                </CardContent>
              </Card>
            </TabsContent>
          </Tabs>
        </>
      )}

      {/* Create / Edit Tank Dialog */}
      <Dialog open={tankModalOpen} onOpenChange={setTankModalOpen}>
        <DialogContent
          showCloseButton={false}
          className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl"
        >
          <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex min-w-0 flex-1 items-start gap-3">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary mt-0.5">
                  <Droplets className="size-4" />
                </div>
                <div className="min-w-0 flex-1 space-y-0.5 text-left">
                  <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                    {editingTank
                      ? `Edit Tank (${editingTank.code})`
                      : "New Underground Tank"}
                  </DialogTitle>
                  <DialogDescription className="text-xs sm:text-sm text-muted-foreground text-left">
                    Link an underground fuel tank to an inventory item and
                    branch warehouse.
                  </DialogDescription>
                </div>
              </div>
              <DialogClose asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-8 shrink-0 -mr-1 -mt-1 text-muted-foreground hover:text-foreground"
                  aria-label="Close"
                >
                  <X className="size-4" />
                </Button>
              </DialogClose>
            </div>
          </DialogHeader>

          <form
            id="save-fuel-tank-form"
            onSubmit={handleSaveTank}
            className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-4 sm:px-6 space-y-4 text-sm"
          >
            <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
              <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                Tank Identity &amp; Links
              </h4>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label htmlFor="tank-code">Tank Code *</Label>
                  <Input
                    id="tank-code"
                    value={tankCode}
                    onChange={(e) => setTankCode(e.target.value.toUpperCase())}
                    placeholder="e.g. TNK-MS-1"
                    disabled={Boolean(editingTank)}
                    className="w-full min-w-0 font-mono"
                    required
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="tank-name">Tank Name *</Label>
                  <Input
                    id="tank-name"
                    value={tankName}
                    onChange={(e) => setTankName(e.target.value)}
                    placeholder="e.g. Underground Petrol Tank #1"
                    className="w-full min-w-0"
                    required
                  />
                </div>
                <div className="space-y-1.5">
                  <Label>Fuel Item *</Label>
                  <Select
                    value={tankFuelItemId}
                    onValueChange={setTankFuelItemId}
                  >
                    <SelectTrigger className="w-full min-w-0">
                      <SelectValue placeholder="Select fuel item" />
                    </SelectTrigger>
                    <SelectContent>
                      {activeItems.map((item) => (
                        <SelectItem key={item.id} value={String(item.id)}>
                          {item.nameEn} ({item.sku})
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
                <div className="space-y-1.5">
                  <Label>Storage Warehouse *</Label>
                  <Select
                    value={tankWarehouseId}
                    onValueChange={setTankWarehouseId}
                  >
                    <SelectTrigger className="w-full min-w-0">
                      <SelectValue placeholder="Select warehouse" />
                    </SelectTrigger>
                    <SelectContent>
                      {branchWarehouses.map((wh) => (
                        <SelectItem key={wh.id} value={String(wh.id)}>
                          {wh.name} ({wh.code})
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
              </div>
            </div>

            <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
              <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                Capacity &amp; Status
              </h4>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 items-center">
                <div className="space-y-1.5">
                  <Label htmlFor="tank-capacity">Capacity (Liters) *</Label>
                  <Input
                    id="tank-capacity"
                    type="number"
                    min="1"
                    step="0.001"
                    value={tankCapacity}
                    onChange={(e) => setTankCapacity(e.target.value)}
                    placeholder="10000"
                    className="w-full min-w-0 text-right font-mono tabular-nums"
                    required
                  />
                </div>
                {editingTank && (
                  <label className="flex items-center gap-2.5 pt-4 sm:pt-5 text-sm font-medium cursor-pointer">
                    <Checkbox
                      checked={tankActive}
                      onCheckedChange={(v) => setTankActive(Boolean(v))}
                    />
                    <span>Tank Active</span>
                  </label>
                )}
              </div>
            </div>
          </form>

          <div className="shrink-0 border-t bg-background px-4 py-3 sm:px-6">
            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setTankModalOpen(false)}
                disabled={savingTank}
                className="w-full sm:w-auto"
              >
                Cancel
              </Button>
              <Button
                type="submit"
                form="save-fuel-tank-form"
                disabled={savingTank}
                className="w-full sm:w-auto gap-1.5"
              >
                <CheckCircle2 className="h-4 w-4" />
                {savingTank
                  ? "Saving..."
                  : editingTank
                  ? "Update Tank"
                  : "Create Tank"}
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>

      {/* Create / Edit Nozzle Dialog */}
      <Dialog open={nozzleModalOpen} onOpenChange={setNozzleModalOpen}>
        <DialogContent
          showCloseButton={false}
          className="flex flex-col w-[calc(100vw-1rem)] sm:w-full max-w-2xl sm:max-w-2xl max-h-[92dvh] sm:max-h-[85vh] p-0 gap-0 overflow-hidden overflow-x-hidden rounded-xl"
        >
          <DialogHeader className="shrink-0 border-b px-4 py-3 sm:px-6 sm:py-4">
            <div className="flex items-start justify-between gap-3">
              <div className="flex min-w-0 flex-1 items-start gap-3">
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary mt-0.5">
                  <Fuel className="size-4" />
                </div>
                <div className="min-w-0 flex-1 space-y-0.5 text-left">
                  <DialogTitle className="text-base sm:text-lg font-semibold leading-snug text-left">
                    {editingNozzle
                      ? `Edit Nozzle (${editingNozzle.code})`
                      : "New Dispenser Nozzle"}
                  </DialogTitle>
                  <DialogDescription className="text-xs sm:text-sm text-muted-foreground text-left">
                    Assign a pump nozzle to a tank and set its meter reading and
                    unit selling price.
                  </DialogDescription>
                </div>
              </div>
              <DialogClose asChild>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-8 shrink-0 -mr-1 -mt-1 text-muted-foreground hover:text-foreground"
                  aria-label="Close"
                >
                  <X className="size-4" />
                </Button>
              </DialogClose>
            </div>
          </DialogHeader>

          <form
            id="save-fuel-nozzle-form"
            onSubmit={handleSaveNozzle}
            className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden px-4 py-4 sm:px-6 space-y-4 text-sm"
          >
            <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
              <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                Nozzle &amp; Tank Link
              </h4>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <Label htmlFor="nozzle-code">Nozzle Code *</Label>
                  <Input
                    id="nozzle-code"
                    value={nozzleCode}
                    onChange={(e) =>
                      setNozzleCode(e.target.value.toUpperCase())
                    }
                    placeholder="e.g. NZL-P1"
                    disabled={Boolean(editingNozzle)}
                    className="w-full min-w-0 font-mono"
                    required
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="nozzle-name">Nozzle Name *</Label>
                  <Input
                    id="nozzle-name"
                    value={nozzleName}
                    onChange={(e) => setNozzleName(e.target.value)}
                    placeholder="e.g. Petrol Nozzle 1"
                    className="w-full min-w-0"
                    required
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="nozzle-dispenser">
                    Dispenser / Island (Optional)
                  </Label>
                  <Input
                    id="nozzle-dispenser"
                    value={nozzleDispenser}
                    onChange={(e) => setNozzleDispenser(e.target.value)}
                    placeholder="e.g. Dispenser Island A"
                    className="w-full min-w-0"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label>Linked Underground Tank *</Label>
                  <Select
                    value={nozzleTankId}
                    onValueChange={handleNozzleTankChange}
                  >
                    <SelectTrigger className="w-full min-w-0">
                      <SelectValue placeholder="Select underground tank" />
                    </SelectTrigger>
                    <SelectContent>
                      {tanks.map((tank) => (
                        <SelectItem key={tank.id} value={String(tank.id)}>
                          {tank.code} · {tank.name} (
                          {tank.fuelItemName ?? `Item #${tank.fuelItemId}`})
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
              </div>
            </div>

            <div className="rounded-lg border bg-card p-3 sm:p-4 space-y-3">
              <h4 className="text-[11px] font-semibold tracking-wider text-muted-foreground uppercase">
                Meter &amp; Selling Rate
              </h4>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 items-center">
                <div className="space-y-1.5">
                  <Label htmlFor="nozzle-meter">
                    Current Meter Reading (L) *
                  </Label>
                  <Input
                    id="nozzle-meter"
                    type="number"
                    min="0"
                    step="0.001"
                    value={nozzleMeter}
                    onChange={(e) => setNozzleMeter(e.target.value)}
                    placeholder="0.000"
                    className="w-full min-w-0 text-right font-mono tabular-nums"
                    required
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="nozzle-price">Unit Price (NPR / L) *</Label>
                  <Input
                    id="nozzle-price"
                    type="number"
                    min="0.01"
                    step="0.01"
                    value={nozzlePrice}
                    onChange={(e) => setNozzlePrice(e.target.value)}
                    placeholder="165.00"
                    className="w-full min-w-0 text-right font-mono tabular-nums"
                    required
                  />
                </div>
                {editingNozzle && (
                  <label className="flex items-center gap-2.5 pt-2 text-sm font-medium cursor-pointer sm:col-span-2">
                    <Checkbox
                      checked={nozzleActive}
                      onCheckedChange={(v) => setNozzleActive(Boolean(v))}
                    />
                    <span>Nozzle Active</span>
                  </label>
                )}
              </div>
            </div>
          </form>

          <div className="shrink-0 border-t bg-background px-4 py-3 sm:px-6">
            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setNozzleModalOpen(false)}
                disabled={savingNozzle}
                className="w-full sm:w-auto"
              >
                Cancel
              </Button>
              <Button
                type="submit"
                form="save-fuel-nozzle-form"
                disabled={savingNozzle}
                className="w-full sm:w-auto gap-1.5"
              >
                <CheckCircle2 className="h-4 w-4" />
                {savingNozzle
                  ? "Saving..."
                  : editingNozzle
                  ? "Update Nozzle"
                  : "Create Nozzle"}
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
