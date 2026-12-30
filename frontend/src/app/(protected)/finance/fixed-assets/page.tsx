"use client";

import * as React from "react";
import {
  Building2,
  Calculator,
  ChevronDown,
  ChevronUp,
  Coins,
  FileSpreadsheet,
  Layers,
  Pencil,
  Plus,
  Printer,
  RotateCcw,
  Search,
  ShieldCheck,
  Trash2,
  TrendingDown,
} from "lucide-react";
import { toast } from "sonner";
import { ListPageHeader } from "@/components/common/list-page-header";
import { TableEmptyRow, TableSkeletonRows } from "@/components/common/table-state";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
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
import { Textarea } from "@/components/ui/textarea";
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { formatDate, formatMoney } from "@/lib/format";
import { todayISO } from "@/lib/nepali-date";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  ASSET_PURCHASE_SOURCES,
  ASSET_PURCHASE_SOURCE_LABELS,
  BOOK_DEPRECIATION_METHODS,
  DEPRECIATION_POOLS,
  DEPRECIATION_POOL_LABELS,
  exportAnnex5Excel,
  useCreateFixedAssetMutation,
  useDisposeFixedAssetMutation,
  useGetAnnex5ScheduleQuery,
  useGetDepreciationRunsQuery,
  useGetDepreciationScheduleQuery,
  useGetFixedAssetsQuery,
  usePostDepreciationMutation,
  useUndoDepreciationMutation,
  useUpdateFixedAssetMutation,
  type AssetPurchaseSource,
  type BookDepreciationMethod,
  type DepreciationPool,
  type FixedAssetItem,
} from "@/services/fixed-asset.service";

export default function FixedAssetsPage() {
  const selectedCompany = useSelectedCompany();
  const activeFiscalYear = useSelectedFiscalYear();

  const [activeTab, setActiveTab] = React.useState("register");
  const [poolFilter, setPoolFilter] = React.useState<string>("ALL");
  const [search, setSearch] = React.useState("");
  const [selectedFyCode, setSelectedFyCode] = React.useState<string>("");
  const [annex5FiscalYearId, setAnnex5FiscalYearId] = React.useState<number | undefined>(
    undefined
  );

  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(
    selectedCompany?.id ?? 0,
    { skip: !selectedCompany?.id }
  );

  const effectiveFyCode = React.useMemo(() => {
    if (selectedFyCode) return selectedFyCode;
    const matchedFy = fiscalYears.find((fy) => fy.id === activeFiscalYear?.id);
    return matchedFy?.code ?? fiscalYears[0]?.code ?? undefined;
  }, [selectedFyCode, activeFiscalYear?.id, fiscalYears]);

  const effectiveAnnex5FyId = annex5FiscalYearId ?? activeFiscalYear?.id ?? fiscalYears[0]?.id;

  const { data: assets = [], isLoading: loadingAssets, isError: assetsError, error: assetsErr } =
    useGetFixedAssetsQuery(
      poolFilter !== "ALL" ? { pool: poolFilter as DepreciationPool } : undefined
    );

  const { data: schedule = [], isLoading: loadingSchedule } =
    useGetDepreciationScheduleQuery(
      effectiveFyCode ? { fiscalYearCode: effectiveFyCode } : undefined,
      { skip: activeTab !== "depreciation" }
    );

  const { data: depRuns = [], isLoading: loadingRuns } =
    useGetDepreciationRunsQuery(undefined, { skip: activeTab !== "depreciation" });

  const { data: annex5, isLoading: loadingAnnex5 } = useGetAnnex5ScheduleQuery(
    effectiveAnnex5FyId ? { fiscalYearId: effectiveAnnex5FyId } : undefined,
    { skip: activeTab !== "annex5" }
  );

  const [createAsset, { isLoading: creating }] = useCreateFixedAssetMutation();
  const [updateAsset, { isLoading: updating }] = useUpdateFixedAssetMutation();
  const [disposeAsset, { isLoading: disposing }] = useDisposeFixedAssetMutation();
  const [postDepreciation, { isLoading: postingDep }] = usePostDepreciationMutation();
  const [undoDepreciation, { isLoading: undoingDep }] = useUndoDepreciationMutation();

  // Add Asset Dialog State
  const [addOpen, setAddOpen] = React.useState(false);
  const [showMoreDetails, setShowMoreDetails] = React.useState(false);
  const [assetCode, setAssetCode] = React.useState("");
  const [assetName, setAssetName] = React.useState("");
  const [pool, setPool] = React.useState<DepreciationPool>("BLOCK_B");
  const [purchaseSource, setPurchaseSource] =
    React.useState<AssetPurchaseSource>("OPENING_BALANCE");
  const [originalCost, setOriginalCost] = React.useState("");
  const [purchaseDate, setPurchaseDate] = React.useState(() => todayISO());
  const [inUseDate, setInUseDate] = React.useState(() => todayISO());
  const [bookMethod, setBookMethod] = React.useState<BookDepreciationMethod>("WDV");
  const [bookRate, setBookRate] = React.useState("25");
  const [usefulLifeYears, setUsefulLifeYears] = React.useState("5");
  const [salvageValue, setSalvageValue] = React.useState("0");
  const [linkedPurchaseBillId, setLinkedPurchaseBillId] = React.useState("");
  const [linkedLoanId, setLinkedLoanId] = React.useState("");
  const [description, setDescription] = React.useState("");

  // Edit Asset Dialog State
  const [editTarget, setEditTarget] = React.useState<FixedAssetItem | null>(null);
  const [editName, setEditName] = React.useState("");
  const [editInUseDate, setEditInUseDate] = React.useState("");
  const [editBookMethod, setEditBookMethod] = React.useState<BookDepreciationMethod>("WDV");
  const [editBookRate, setEditBookRate] = React.useState("0");
  const [editSalvageValue, setEditSalvageValue] = React.useState("0");
  const [editUsefulLife, setEditUsefulLife] = React.useState("");
  const [editDescription, setEditDescription] = React.useState("");

  // Dispose / Sell-Scrap Dialog State
  const [disposeTarget, setDisposeTarget] = React.useState<FixedAssetItem | null>(null);
  const [disposalDate, setDisposalDate] = React.useState(() => todayISO());
  const [disposalProceeds, setDisposalProceeds] = React.useState("0");
  const [disposalNotes, setDisposalNotes] = React.useState("");

  const kpis = React.useMemo(() => {
    const active = assets.filter((a) => a.status === "ACTIVE");
    const totalCost = active.reduce((sum, a) => sum + Number(a.originalCost || 0), 0);
    const totalAccumDep = active.reduce(
      (sum, a) => sum + Number(a.accumulatedDepreciation || 0),
      0
    );
    const totalBookValue = active.reduce((sum, a) => sum + Number(a.currentWdv || 0), 0);
    return {
      totalCost,
      totalAccumDep,
      totalBookValue,
      activeCount: active.length,
    };
  }, [assets]);

  const filteredAssets = React.useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return assets;
    return assets.filter(
      (a) =>
        a.assetCode.toLowerCase().includes(q) ||
        a.name.toLowerCase().includes(q) ||
        DEPRECIATION_POOL_LABELS[a.pool].short.toLowerCase().includes(q)
    );
  }, [assets, search]);

  const handleOpenAdd = () => {
    const today = todayISO();
    setAssetCode(`FA-${String(assets.length + 1).padStart(3, "0")}`);
    setAssetName("");
    setPool("BLOCK_B");
    setPurchaseSource("OPENING_BALANCE");
    setOriginalCost("");
    setPurchaseDate(today);
    setInUseDate(today);
    setBookMethod("WDV");
    setBookRate("25");
    setUsefulLifeYears("5");
    setSalvageValue("0");
    setLinkedPurchaseBillId("");
    setLinkedLoanId("");
    setDescription("");
    setShowMoreDetails(false);
    setAddOpen(true);
  };

  const handlePoolChange = (nextPool: DepreciationPool) => {
    setPool(nextPool);
    if (nextPool === "BLOCK_E") {
      setBookMethod("SLM");
      const life = Number(usefulLifeYears) || 5;
      setBookRate(life > 0 ? (100 / life).toFixed(2) : "20");
    } else {
      setBookMethod("WDV");
      setBookRate(String(DEPRECIATION_POOL_LABELS[nextPool].defaultRate));
    }
  };

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const cost = Number(originalCost);
    if (!assetCode.trim() || !assetName.trim() || !Number.isFinite(cost) || cost <= 0) {
      toast.error("Provide asset code, name, and positive cost");
      return;
    }
    const parsedRate = Number(bookRate);
    const parsedSalvage = Number(salvageValue);
    const parsedLife = Number(usefulLifeYears);

    try {
      await createAsset({
        assetCode: assetCode.trim().toUpperCase(),
        name: assetName.trim(),
        description: description.trim() || undefined,
        pool,
        purchaseDate,
        inUseDate: inUseDate || purchaseDate,
        originalCost: cost,
        salvageValue: Number.isFinite(parsedSalvage) ? parsedSalvage : 0,
        usefulLifeYears:
          pool === "BLOCK_E" || showMoreDetails
            ? Number.isFinite(parsedLife) && parsedLife > 0
              ? parsedLife
              : undefined
            : undefined,
        purchaseSource,
        linkedPurchaseBillId:
          linkedPurchaseBillId.trim() !== "" ? Number(linkedPurchaseBillId) : undefined,
        linkedLoanId: linkedLoanId.trim() !== "" ? Number(linkedLoanId) : undefined,
        bookDepreciationMethod: bookMethod,
        bookDepreciationRate: Number.isFinite(parsedRate) ? parsedRate : undefined,
      }).unwrap();
      toast.success("Fixed asset registered");
      setAddOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to create fixed asset"));
    }
  };

  const openEdit = (asset: FixedAssetItem) => {
    setEditTarget(asset);
    setEditName(asset.name);
    setEditInUseDate(asset.inUseDate ?? asset.purchaseDate);
    setEditBookMethod(asset.bookDepreciationMethod ?? "WDV");
    setEditBookRate(
      asset.bookDepreciationRate != null
        ? String(asset.bookDepreciationRate)
        : (asset.depreciationRate * 100).toFixed(2)
    );
    setEditSalvageValue(String(asset.salvageValue ?? 0));
    setEditUsefulLife(asset.usefulLifeYears != null ? String(asset.usefulLifeYears) : "");
    setEditDescription(asset.description ?? "");
  };

  const handleEditSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editTarget || !editName.trim()) return;
    try {
      await updateAsset({
        id: editTarget.id,
        body: {
          name: editName.trim(),
          description: editDescription.trim() || undefined,
          inUseDate: editInUseDate || undefined,
          bookDepreciationMethod: editBookMethod,
          bookDepreciationRate: Number(editBookRate) || 0,
          salvageValue: Number(editSalvageValue) || 0,
          usefulLifeYears: editUsefulLife.trim() !== "" ? Number(editUsefulLife) : undefined,
        },
      }).unwrap();
      toast.success(`Asset ${editTarget.assetCode} updated`);
      setEditTarget(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to update fixed asset"));
    }
  };

  const openDispose = (asset: FixedAssetItem) => {
    setDisposeTarget(asset);
    setDisposalDate(todayISO());
    setDisposalProceeds("0");
    setDisposalNotes("");
  };

  const handleDisposeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!disposeTarget) return;
    try {
      await disposeAsset({
        id: disposeTarget.id,
        body: {
          disposalDate,
          disposalProceeds: Number(disposalProceeds) || 0,
          notes: disposalNotes.trim() || undefined,
        },
      }).unwrap();
      toast.success(`Asset ${disposeTarget.assetCode} marked as DISPOSED`);
      setDisposeTarget(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to dispose fixed asset"));
    }
  };

  const handlePostDepreciation = async () => {
    try {
      const res = await postDepreciation(
        effectiveFyCode ? { fiscalYearCode: effectiveFyCode } : undefined
      ).unwrap();
      if (!res.voucherId) {
        toast.info("No depreciation amount due for the selected period.");
      } else {
        toast.success(
          `Depreciation posted (${res.voucherNumber ?? "Voucher #" + res.voucherId}): ${formatMoney(res.totalDepreciation)}`
        );
      }
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to post depreciation"));
    }
  };

  const handleUndoRun = async (runId: number) => {
    try {
      await undoDepreciation(runId).unwrap();
      toast.success(`Depreciation run #${runId} reversed`);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to reverse depreciation run"));
    }
  };

  return (
    <div className="space-y-6 p-4 sm:p-6">
      <ListPageHeader
        title="Fixed Assets &amp; Depreciation"
        description="Track property, plant, equipment, and Nepal Income Tax Act Schedule 2 (Pools A–E) depreciation."
        actions={
          <Button onClick={handleOpenAdd}>
            <Plus className="mr-1.5 h-4 w-4" />
            Add asset
          </Button>
        }
      />

      {/* 4 KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle className="text-sm font-medium">Total Cost</CardTitle>
            <Coins className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold font-mono">{formatMoney(kpis.totalCost)}</div>
            <p className="text-xs text-muted-foreground mt-1">Original cost of active assets</p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle className="text-sm font-medium">Accumulated Depreciation</CardTitle>
            <TrendingDown className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold font-mono">
              {formatMoney(kpis.totalAccumDep)}
            </div>
            <p className="text-xs text-muted-foreground mt-1">Cumulative posted depreciation</p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle className="text-sm font-medium">Net Book Value (WDV)</CardTitle>
            <Layers className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold font-mono text-primary">
              {formatMoney(kpis.totalBookValue)}
            </div>
            <p className="text-xs text-muted-foreground mt-1">Carrying written-down value</p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle className="text-sm font-medium">Active Assets</CardTitle>
            <Building2 className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold font-mono">{kpis.activeCount}</div>
            <p className="text-xs text-muted-foreground mt-1">Currently in service</p>
          </CardContent>
        </Card>
      </div>

      {assetsError && (
        <Card className="border-destructive/50 bg-destructive/5 p-4">
          <p className="text-sm text-destructive">
            {getApiErrorMessage(assetsErr, "Failed to load fixed assets")}
          </p>
        </Card>
      )}

      <Tabs value={activeTab} onValueChange={setActiveTab} className="space-y-4">
        <TabsList className="print:hidden">
          <TabsTrigger value="register">
            <Building2 className="mr-1.5 h-4 w-4" />
            Register ({assets.length})
          </TabsTrigger>
          <TabsTrigger value="depreciation">
            <Calculator className="mr-1.5 h-4 w-4" />
            Depreciation (Books)
          </TabsTrigger>
          <TabsTrigger value="annex5">
            <ShieldCheck className="mr-1.5 h-4 w-4" />
            Tax depreciation (Annex 5)
          </TabsTrigger>
        </TabsList>

        {/* Register Tab */}
        <TabsContent value="register">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <CardTitle>Fixed Asset Register</CardTitle>
                <CardDescription>
                  Branch-scoped assets with Schedule 2 tax pool classification and book WDV tracking.
                </CardDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <div className="relative w-56">
                  <Search className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
                  <Input
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    placeholder="Search code or name..."
                    className="pl-8 h-9"
                  />
                </div>
                <Select value={poolFilter} onValueChange={setPoolFilter}>
                  <SelectTrigger className="h-9 w-[160px]">
                    <SelectValue placeholder="All Pools" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="ALL">All Pools</SelectItem>
                    {DEPRECIATION_POOLS.map((p) => (
                      <SelectItem key={p} value={p}>
                        {DEPRECIATION_POOL_LABELS[p].short}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </CardHeader>
            <CardContent>
              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Asset</TableHead>
                      <TableHead>Pool</TableHead>
                      <TableHead>In-Use Date</TableHead>
                      <TableHead>Method / Rate</TableHead>
                      <TableHead className="text-right">Cost</TableHead>
                      <TableHead className="text-right">Accum. Dep</TableHead>
                      <TableHead className="text-right">Book Value</TableHead>
                      <TableHead>Status</TableHead>
                      <TableHead className="text-right">Actions</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {loadingAssets ? (
                      <TableSkeletonRows columns={9} />
                    ) : filteredAssets.length === 0 ? (
                      <TableEmptyRow
                        columns={9}
                        title="No fixed assets found"
                        description="Register your first asset using the + Add asset button."
                      />
                    ) : (
                      filteredAssets.map((asset) => {
                        const ratePct =
                          asset.bookDepreciationRate != null
                            ? asset.bookDepreciationRate.toFixed(2)
                            : (Number(asset.depreciationRate || 0) * 100).toFixed(2);
                        const isActive = asset.status === "ACTIVE";
                        return (
                          <TableRow key={asset.id}>
                            <TableCell>
                              <div className="font-medium">{asset.name}</div>
                              <div className="text-xs font-mono text-muted-foreground">
                                {asset.assetCode}
                              </div>
                            </TableCell>
                            <TableCell>
                              <Badge variant="outline" className="text-xs">
                                {DEPRECIATION_POOL_LABELS[asset.pool].short}
                              </Badge>
                            </TableCell>
                            <TableCell className="whitespace-nowrap text-sm">
                              {formatDate(asset.inUseDate ?? asset.purchaseDate)}
                            </TableCell>
                            <TableCell className="text-xs font-mono">
                              {asset.bookDepreciationMethod} · {ratePct}%
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(asset.originalCost)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(asset.accumulatedDepreciation)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-semibold">
                              {formatMoney(asset.currentWdv)}
                            </TableCell>
                            <TableCell>
                              <Badge variant={isActive ? "default" : "secondary"}>
                                {asset.status}
                              </Badge>
                            </TableCell>
                            <TableCell className="text-right whitespace-nowrap">
                              {isActive && (
                                <div className="inline-flex items-center gap-1">
                                  <Button
                                    variant="ghost"
                                    size="sm"
                                    onClick={() => openEdit(asset)}
                                  >
                                    <Pencil className="mr-1 h-3.5 w-3.5" />
                                    Edit
                                  </Button>
                                  <Button
                                    variant="ghost"
                                    size="sm"
                                    className="text-destructive hover:text-destructive"
                                    onClick={() => openDispose(asset)}
                                  >
                                    <Trash2 className="mr-1 h-3.5 w-3.5" />
                                    Sell/Scrap
                                  </Button>
                                </div>
                              )}
                            </TableCell>
                          </TableRow>
                        );
                      })
                    )}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>
        </TabsContent>

        {/* Annex 5 Tax Depreciation Tab */}
        <TabsContent value="annex5">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <CardTitle>Tax Depreciation Schedule (Nepal Income Tax Act — Annex 5 / Schedule 2)</CardTitle>
                <CardDescription>
                  {annex5
                    ? `${annex5.companyName} (PAN: ${annex5.companyPan}) · FY ${annex5.fiscalYearCode || "All"} (${formatDate(annex5.fromDate)} – ${formatDate(annex5.toDate)})`
                    : "Dimishing balance pools A–D and intangible Block E with 100% / 2/3 / 1/3 absorption."}
                </CardDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2 print:hidden">
                {fiscalYears.length > 0 && (
                  <Select
                    value={effectiveAnnex5FyId ? String(effectiveAnnex5FyId) : ""}
                    onValueChange={(v) => setAnnex5FiscalYearId(Number(v))}
                  >
                    <SelectTrigger className="h-9 w-[160px]">
                      <SelectValue placeholder="Fiscal Year" />
                    </SelectTrigger>
                    <SelectContent>
                      {fiscalYears.map((fy) => (
                        <SelectItem key={fy.id} value={String(fy.id)}>
                          FY {fy.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
                <Button variant="outline" size="sm" onClick={() => window.print()}>
                  <Printer className="mr-1.5 h-4 w-4" />
                  Print
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => void exportAnnex5Excel(effectiveAnnex5FyId)}
                >
                  <FileSpreadsheet className="mr-1.5 h-4 w-4" />
                  Export Excel
                </Button>
              </div>
            </CardHeader>
            <CardContent>
              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Pool</TableHead>
                      <TableHead className="text-right">Rate</TableHead>
                      <TableHead className="text-right">Opening WDV</TableHead>
                      <TableHead className="text-right">Additions (100% / 2/3 / 1/3)</TableHead>
                      <TableHead className="text-right">Absorbed</TableHead>
                      <TableHead className="text-right">Disposals</TableHead>
                      <TableHead className="text-right">Dep. Base</TableHead>
                      <TableHead className="text-right">Eligible Dep.</TableHead>
                      <TableHead className="text-right">Unabsorbed</TableHead>
                      <TableHead className="text-right">Closing WDV</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {loadingAnnex5 ? (
                      <TableSkeletonRows columns={10} />
                    ) : !annex5 || annex5.pools.length === 0 ? (
                      <TableEmptyRow
                        columns={10}
                        title="No Annex 5 pool data"
                        description="Register fixed assets to view Nepal Schedule 2 tax depreciation."
                      />
                    ) : (
                      <>
                        {annex5.pools.map((row) => (
                          <TableRow key={row.pool}>
                            <TableCell>
                              <div className="font-medium">
                                {DEPRECIATION_POOL_LABELS[row.pool].short}
                              </div>
                              <div className="text-xs text-muted-foreground max-w-[200px] truncate">
                                {row.poolDescription}
                              </div>
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {row.ratePercent.toFixed(2)}%
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.openingWdv)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs whitespace-nowrap">
                              <div>{formatMoney(row.additionsGross)}</div>
                              <div className="text-[11px] text-muted-foreground">
                                {formatMoney(row.additionsFullTerm)} /{" "}
                                {formatMoney(row.additionsTwoThirds)} /{" "}
                                {formatMoney(row.additionsOneThird)}
                              </div>
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.absorbedAdditions)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.disposals)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.depreciationBase)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-semibold text-primary">
                              {formatMoney(row.eligibleDepreciation)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-muted-foreground">
                              {formatMoney(row.unabsorbedAdditions)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-semibold">
                              {formatMoney(row.closingWdv)}
                            </TableCell>
                          </TableRow>
                        ))}
                        <TableRow className="bg-muted/50 font-semibold">
                          <TableCell colSpan={2}>Total</TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalOpeningWdv)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalAdditionsGross)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalAbsorbedAdditions)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalDisposals)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalDepreciationBase)}
                          </TableCell>
                          <TableCell className="text-right font-mono text-primary">
                            {formatMoney(annex5.totalEligibleDepreciation)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalUnabsorbedAdditions)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalClosingWdv)}
                          </TableCell>
                        </TableRow>
                      </>
                    )}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>
        </TabsContent>

        {/* Depreciation Tab */}
        <TabsContent value="depreciation" className="space-y-4">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <CardTitle>Schedule 2 Pool Depreciation Preview</CardTitle>
                <CardDescription>
                  Preview pool depreciation (Blocks A–E with Shrawan–Poush / Magh–Chaitra / Baisakh–Ashadh mid-year rule) and post to GL.
                </CardDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {fiscalYears.length > 0 && (
                  <Select value={effectiveFyCode ?? ""} onValueChange={setSelectedFyCode}>
                    <SelectTrigger className="h-9 w-[160px]">
                      <SelectValue placeholder="Fiscal Year" />
                    </SelectTrigger>
                    <SelectContent>
                      {fiscalYears.map((fy) => (
                        <SelectItem key={fy.id} value={fy.code}>
                          FY {fy.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
                <Button onClick={handlePostDepreciation} disabled={postingDep}>
                  <Calculator className="mr-1.5 h-4 w-4" />
                  {postingDep ? "Posting..." : "Post depreciation"}
                </Button>
              </div>
            </CardHeader>
            <CardContent>
              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Pool</TableHead>
                      <TableHead className="text-right">Rate</TableHead>
                      <TableHead className="text-right">Opening WDV</TableHead>
                      <TableHead className="text-right">Admissible Additions</TableHead>
                      <TableHead className="text-right">Disposals</TableHead>
                      <TableHead className="text-right">Dep. Base</TableHead>
                      <TableHead className="text-right">Depreciation</TableHead>
                      <TableHead className="text-right">Closing WDV</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {loadingSchedule ? (
                      <TableSkeletonRows columns={8} />
                    ) : schedule.length === 0 ? (
                      <TableEmptyRow columns={8} title="No schedule rows" />
                    ) : (
                      schedule.map((row) => (
                        <TableRow key={row.pool}>
                          <TableCell className="font-medium">
                            <div>{DEPRECIATION_POOL_LABELS[row.pool].short}</div>
                            <div className="text-xs text-muted-foreground">
                              {row.assetCount} asset(s)
                            </div>
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {(Number(row.depreciationRate) * 100).toFixed(2)}%
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(row.openingWdv)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(row.admissibleAdditions)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(row.disposalsDuringYear)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(row.depreciationBase)}
                          </TableCell>
                          <TableCell className="text-right font-mono font-semibold text-primary">
                            {formatMoney(row.depreciationAmount)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(row.closingWdv)}
                          </TableCell>
                        </TableRow>
                      ))
                    )}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Posted Depreciation Runs</CardTitle>
              <CardDescription>
                Per-asset audit trail of posted depreciation vouchers. Undo posts a balanced reversing entry when books are unlocked.
              </CardDescription>
            </CardHeader>
            <CardContent>
              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Asset</TableHead>
                      <TableHead>Fiscal Year</TableHead>
                      <TableHead>Period End</TableHead>
                      <TableHead>Voucher #</TableHead>
                      <TableHead className="text-right">Opening WDV</TableHead>
                      <TableHead className="text-right">Depreciation</TableHead>
                      <TableHead className="text-right">Closing WDV</TableHead>
                      <TableHead>Status</TableHead>
                      <TableHead className="text-right">Action</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {loadingRuns ? (
                      <TableSkeletonRows columns={9} />
                    ) : depRuns.length === 0 ? (
                      <TableEmptyRow
                        columns={9}
                        title="No posted depreciation runs"
                        description="Click Post depreciation above to generate and book fiscal year depreciation."
                      />
                    ) : (
                      depRuns.map((run) => {
                        const reversed = run.status === "REVERSED";
                        return (
                          <TableRow key={run.id} className={reversed ? "opacity-60" : undefined}>
                            <TableCell>
                              <div className="font-medium">
                                {run.assetName ?? `Asset #${run.assetId}`}
                              </div>
                              <div className="text-xs font-mono text-muted-foreground">
                                {run.assetCode ?? ""}
                              </div>
                            </TableCell>
                            <TableCell className="font-mono text-xs">
                              {run.fiscalYearCode || `FY #${run.fiscalYearId}`}
                            </TableCell>
                            <TableCell>{formatDate(run.periodEndDate)}</TableCell>
                            <TableCell className="font-mono text-xs">
                              {run.voucherNumber || "—"}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(run.openingWdv)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-semibold">
                              {formatMoney(run.depreciationAmount)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(run.closingWdv)}
                            </TableCell>
                            <TableCell>
                              <Badge variant={reversed ? "secondary" : "default"}>
                                {run.status}
                              </Badge>
                            </TableCell>
                            <TableCell className="text-right">
                              <Button
                                variant="ghost"
                                size="sm"
                                disabled={reversed || undoingDep}
                                onClick={() => handleUndoRun(run.id)}
                              >
                                <RotateCcw className="mr-1 h-3.5 w-3.5" />
                                Undo
                              </Button>
                            </TableCell>
                          </TableRow>
                        );
                      })
                    )}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>
        </TabsContent>

        {/* Annex 5 Tax Depreciation Tab */}
        <TabsContent value="annex5">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <CardTitle>Tax Depreciation Schedule (Nepal Income Tax Act — Annex 5 / Schedule 2)</CardTitle>
                <CardDescription>
                  {annex5
                    ? `${annex5.companyName} (PAN: ${annex5.companyPan}) · FY ${annex5.fiscalYearCode || "All"} (${formatDate(annex5.fromDate)} – ${formatDate(annex5.toDate)})`
                    : "Dimishing balance pools A–D and intangible Block E with 100% / 2/3 / 1/3 absorption."}
                </CardDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2 print:hidden">
                {fiscalYears.length > 0 && (
                  <Select
                    value={effectiveAnnex5FyId ? String(effectiveAnnex5FyId) : ""}
                    onValueChange={(v) => setAnnex5FiscalYearId(Number(v))}
                  >
                    <SelectTrigger className="h-9 w-[160px]">
                      <SelectValue placeholder="Fiscal Year" />
                    </SelectTrigger>
                    <SelectContent>
                      {fiscalYears.map((fy) => (
                        <SelectItem key={fy.id} value={String(fy.id)}>
                          FY {fy.code}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
                <Button variant="outline" size="sm" onClick={() => window.print()}>
                  <Printer className="mr-1.5 h-4 w-4" />
                  Print
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => void exportAnnex5Excel(effectiveAnnex5FyId)}
                >
                  <FileSpreadsheet className="mr-1.5 h-4 w-4" />
                  Export Excel
                </Button>
              </div>
            </CardHeader>
            <CardContent>
              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Pool</TableHead>
                      <TableHead className="text-right">Rate</TableHead>
                      <TableHead className="text-right">Opening WDV</TableHead>
                      <TableHead className="text-right">Additions (100% / 2/3 / 1/3)</TableHead>
                      <TableHead className="text-right">Absorbed</TableHead>
                      <TableHead className="text-right">Disposals</TableHead>
                      <TableHead className="text-right">Dep. Base</TableHead>
                      <TableHead className="text-right">Eligible Dep.</TableHead>
                      <TableHead className="text-right">Unabsorbed</TableHead>
                      <TableHead className="text-right">Closing WDV</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {loadingAnnex5 ? (
                      <TableSkeletonRows columns={10} />
                    ) : !annex5 || annex5.pools.length === 0 ? (
                      <TableEmptyRow
                        columns={10}
                        title="No Annex 5 pool data"
                        description="Register fixed assets to view Nepal Schedule 2 tax depreciation."
                      />
                    ) : (
                      <>
                        {annex5.pools.map((row) => (
                          <TableRow key={row.pool}>
                            <TableCell>
                              <div className="font-medium">
                                {DEPRECIATION_POOL_LABELS[row.pool].short}
                              </div>
                              <div className="text-xs text-muted-foreground max-w-[200px] truncate">
                                {row.poolDescription}
                              </div>
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {row.ratePercent.toFixed(2)}%
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.openingWdv)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-xs whitespace-nowrap">
                              <div>{formatMoney(row.additionsGross)}</div>
                              <div className="text-[11px] text-muted-foreground">
                                {formatMoney(row.additionsFullTerm)} /{" "}
                                {formatMoney(row.additionsTwoThirds)} /{" "}
                                {formatMoney(row.additionsOneThird)}
                              </div>
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.absorbedAdditions)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.disposals)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.depreciationBase)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-semibold text-primary">
                              {formatMoney(row.eligibleDepreciation)}
                            </TableCell>
                            <TableCell className="text-right font-mono text-muted-foreground">
                              {formatMoney(row.unabsorbedAdditions)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-semibold">
                              {formatMoney(row.closingWdv)}
                            </TableCell>
                          </TableRow>
                        ))}
                        <TableRow className="bg-muted/50 font-semibold">
                          <TableCell colSpan={2}>Total</TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalOpeningWdv)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalAdditionsGross)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalAbsorbedAdditions)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalDisposals)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalDepreciationBase)}
                          </TableCell>
                          <TableCell className="text-right font-mono text-primary">
                            {formatMoney(annex5.totalEligibleDepreciation)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalUnabsorbedAdditions)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(annex5.totalClosingWdv)}
                          </TableCell>
                        </TableRow>
                      </>
                    )}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>
        </TabsContent>
      </Tabs>

      {/* + Add Asset Dialog */}
      <Dialog open={addOpen} onOpenChange={setAddOpen}>
        <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>Add Fixed Asset</DialogTitle>
            <DialogDescription>
              Register a capital asset under Nepal Tax Schedule 2 pools (A–E).
            </DialogDescription>
          </DialogHeader>

          <form onSubmit={handleCreateSubmit} className="space-y-4">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="assetCode">Asset Code *</Label>
                <Input
                  id="assetCode"
                  value={assetCode}
                  onChange={(e) => setAssetCode(e.target.value)}
                  placeholder="e.g., FA-001"
                  required
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="assetName">Asset Name *</Label>
                <Input
                  id="assetName"
                  value={assetName}
                  onChange={(e) => setAssetName(e.target.value)}
                  placeholder="e.g., Delivery Van"
                  required
                />
              </div>

              <div className="space-y-1.5 sm:col-span-2">
                <Label htmlFor="taxPool">Tax Pool (Schedule 2) *</Label>
                <Select
                  value={pool}
                  onValueChange={(v) => handlePoolChange(v as DepreciationPool)}
                >
                  <SelectTrigger id="taxPool">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {DEPRECIATION_POOLS.map((p) => (
                      <SelectItem key={p} value={p}>
                        {DEPRECIATION_POOL_LABELS[p].label}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="purchaseSource">Source *</Label>
                <Select
                  value={purchaseSource}
                  onValueChange={(v) => setPurchaseSource(v as AssetPurchaseSource)}
                >
                  <SelectTrigger id="purchaseSource">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {ASSET_PURCHASE_SOURCES.map((src) => (
                      <SelectItem key={src} value={src}>
                        {ASSET_PURCHASE_SOURCE_LABELS[src]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="originalCost">Cost (NPR) *</Label>
                <Input
                  id="originalCost"
                  type="number"
                  step="0.01"
                  min="0.01"
                  value={originalCost}
                  onChange={(e) => setOriginalCost(e.target.value)}
                  placeholder="0.00"
                  required
                />
              </div>

              <div className="space-y-1.5">
                <Label>Acquisition Date *</Label>
                <NepaliDatePicker
                  value={purchaseDate}
                  onChange={(d) => {
                    setPurchaseDate(d);
                    setInUseDate(d);
                  }}
                  locale="en"
                />
              </div>

              <div className="space-y-1.5">
                <Label>In-Use Date *</Label>
                <NepaliDatePicker
                  value={inUseDate}
                  onChange={setInUseDate}
                  locale="en"
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="bookMethod">Book Method</Label>
                <Select
                  value={bookMethod}
                  onValueChange={(v) => setBookMethod(v as BookDepreciationMethod)}
                >
                  <SelectTrigger id="bookMethod">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {BOOK_DEPRECIATION_METHODS.map((m) => (
                      <SelectItem key={m} value={m}>
                        {m === "WDV" ? "WDV (Written Down Value)" : "SLM (Straight-Line)"}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="bookRate">Book Rate (%)</Label>
                <Input
                  id="bookRate"
                  type="number"
                  step="0.01"
                  min="0"
                  value={bookRate}
                  onChange={(e) => setBookRate(e.target.value)}
                />
              </div>
            </div>

            {pool === "BLOCK_E" && (
              <div className="space-y-1.5">
                <Label htmlFor="intangibleLife">Useful Life (Years) *</Label>
                <Input
                  id="intangibleLife"
                  type="number"
                  min="1"
                  step="1"
                  value={usefulLifeYears}
                  onChange={(e) => setUsefulLifeYears(e.target.value)}
                />
              </div>
            )}

            {/* Progressive Disclosure: More details */}
            <div className="rounded-lg border p-3 space-y-3">
              <button
                type="button"
                className="flex w-full items-center justify-between text-sm font-medium text-left"
                onClick={() => setShowMoreDetails((prev) => !prev)}
              >
                <span>More details (Salvage value, Linked bill / loan, Notes)</span>
                {showMoreDetails ? (
                  <ChevronUp className="h-4 w-4 text-muted-foreground" />
                ) : (
                  <ChevronDown className="h-4 w-4 text-muted-foreground" />
                )}
              </button>

              {showMoreDetails && (
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 pt-1">
                  <div className="space-y-1.5">
                    <Label htmlFor="salvageValue">Salvage Value (NPR)</Label>
                    <Input
                      id="salvageValue"
                      type="number"
                      step="0.01"
                      min="0"
                      value={salvageValue}
                      onChange={(e) => setSalvageValue(e.target.value)}
                    />
                  </div>

                  {pool !== "BLOCK_E" && (
                    <div className="space-y-1.5">
                      <Label htmlFor="usefulLifeOpt">Useful Life (Years)</Label>
                      <Input
                        id="usefulLifeOpt"
                        type="number"
                        min="1"
                        step="1"
                        value={usefulLifeYears}
                        onChange={(e) => setUsefulLifeYears(e.target.value)}
                      />
                    </div>
                  )}

                  <div className="space-y-1.5">
                    <Label htmlFor="linkedBillId">Linked Purchase Bill ID</Label>
                    <Input
                      id="linkedBillId"
                      type="number"
                      min="1"
                      value={linkedPurchaseBillId}
                      onChange={(e) => setLinkedPurchaseBillId(e.target.value)}
                      placeholder="Optional bill ID"
                    />
                  </div>

                  <div className="space-y-1.5">
                    <Label htmlFor="linkedLoanId">Linked Loan ID</Label>
                    <Input
                      id="linkedLoanId"
                      type="number"
                      min="1"
                      value={linkedLoanId}
                      onChange={(e) => setLinkedLoanId(e.target.value)}
                      placeholder="Optional loan ID"
                    />
                  </div>

                  <div className="space-y-1.5 sm:col-span-2">
                    <Label htmlFor="assetDesc">Description / Notes</Label>
                    <Textarea
                      id="assetDesc"
                      rows={2}
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                      placeholder="Serial number, location, or invoice reference..."
                    />
                  </div>
                </div>
              )}
            </div>

            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setAddOpen(false)}
                disabled={creating}
              >
                Cancel
              </Button>
              <Button type="submit" disabled={creating}>
                {creating ? "Saving..." : "Register asset"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Edit Asset Dialog */}
      <Dialog
        open={editTarget !== null}
        onOpenChange={(open) => {
          if (!open) setEditTarget(null);
        }}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Edit Asset · {editTarget?.assetCode}</DialogTitle>
            <DialogDescription>
              Update asset name, in-use date, book depreciation settings, or description.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleEditSubmit} className="space-y-4">
            <div className="space-y-1.5">
              <Label htmlFor="editAssetName">Name *</Label>
              <Input
                id="editAssetName"
                value={editName}
                onChange={(e) => setEditName(e.target.value)}
                required
              />
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div className="space-y-1.5 sm:col-span-2">
                <Label>In-Use Date</Label>
                <NepaliDatePicker
                  value={editInUseDate}
                  onChange={setEditInUseDate}
                  locale="en"
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="editBookMethod">Book Method</Label>
                <Select
                  value={editBookMethod}
                  onValueChange={(v) => setEditBookMethod(v as BookDepreciationMethod)}
                >
                  <SelectTrigger id="editBookMethod">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {BOOK_DEPRECIATION_METHODS.map((m) => (
                      <SelectItem key={m} value={m}>
                        {m}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="editBookRate">Book Rate (%)</Label>
                <Input
                  id="editBookRate"
                  type="number"
                  step="0.01"
                  min="0"
                  value={editBookRate}
                  onChange={(e) => setEditBookRate(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="editSalvage">Salvage Value</Label>
                <Input
                  id="editSalvage"
                  type="number"
                  step="0.01"
                  min="0"
                  value={editSalvageValue}
                  onChange={(e) => setEditSalvageValue(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="editLife">Useful Life (Years)</Label>
                <Input
                  id="editLife"
                  type="number"
                  min="1"
                  step="1"
                  value={editUsefulLife}
                  onChange={(e) => setEditUsefulLife(e.target.value)}
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="editDesc">Description</Label>
              <Textarea
                id="editDesc"
                rows={2}
                value={editDescription}
                onChange={(e) => setEditDescription(e.target.value)}
              />
            </div>

            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setEditTarget(null)}
                disabled={updating}
              >
                Cancel
              </Button>
              <Button type="submit" disabled={updating}>
                {updating ? "Saving..." : "Save changes"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Dispose / Sell-Scrap Dialog */}
      <Dialog
        open={disposeTarget !== null}
        onOpenChange={(open) => {
          if (!open) setDisposeTarget(null);
        }}
      >
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle>Sell / Scrap Asset · {disposeTarget?.assetCode}</DialogTitle>
            <DialogDescription>
              Mark {disposeTarget?.name} as DISPOSED and record sale or scrap proceeds.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleDisposeSubmit} className="space-y-4">
            <div className="space-y-1.5">
              <Label>Disposal Date *</Label>
              <NepaliDatePicker
                value={disposalDate}
                onChange={setDisposalDate}
                locale="en"
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="disposalProceeds">Proceeds (NPR)</Label>
              <Input
                id="disposalProceeds"
                type="number"
                step="0.01"
                min="0"
                value={disposalProceeds}
                onChange={(e) => setDisposalProceeds(e.target.value)}
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="disposalNotes">Notes</Label>
              <Textarea
                id="disposalNotes"
                rows={2}
                value={disposalNotes}
                onChange={(e) => setDisposalNotes(e.target.value)}
                placeholder="Buyer details or scrap memo..."
              />
            </div>
            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setDisposeTarget(null)}
                disabled={disposing}
              >
                Cancel
              </Button>
              <Button type="submit" variant="destructive" disabled={disposing}>
                {disposing ? "Disposing..." : "Confirm disposal"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
