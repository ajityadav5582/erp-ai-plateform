"use client";

import * as React from "react";
import {
  Download,
  Filter,
  X,
  ChevronDown,
  ChevronUp,
  AlertTriangle,
  TrendingUp,
  TrendingDown,
} from "lucide-react";
import {
  useGetTvaVarianceReportQuery,
  type TvaVarianceLineDto,
  type TvaVarianceQueryParams,
} from "@/services/kitchen.service";
import { useGetWarehousesByBranchQuery } from "@/services/warehouse.service";
import { useGetActiveCategoriesQuery } from "@/services/category.service";
import { useSelectedFiscalYear } from "@/config/company-context";
import { useAppSelector } from "@/store/hooks";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Checkbox,
} from "@/components/ui/checkbox";
import { toast } from "sonner";
import { cn } from "@/lib/utils";

const COLUMNS = [
  { key: "item", label: "Item (Code + Name)", width: "w-[220px]" },
  { key: "category", label: "Category", width: "w-[120px]" },
  { key: "uom", label: "UOM", width: "w-[60px]" },
  { key: "opening", label: "Opening", width: "w-[90px]" },
  { key: "purchasesIn", label: "Purchases In", width: "w-[90px]" },
  { key: "posRecipe", label: "POS Recipe", width: "w-[90px]" },
  { key: "batchPrep", label: "Batch Prep", width: "w-[90px]" },
  { key: "theoreticalUsage", label: "Theoretical Usage", width: "w-[110px]" },
  { key: "recordedWastage", label: "Recorded Wastage", width: "w-[110px]" },
  { key: "physicalShrinkage", label: "Physical Shrinkage", width: "w-[110px]" },
  { key: "closing", label: "Closing", width: "w-[90px]" },
  { key: "actualUsage", label: "Actual Usage", width: "w-[90px]" },
  { key: "totalVarianceQty", label: "Total Variance Qty", width: "w-[110px]" },
  { key: "variancePercent", label: "Variance %", width: "w-[90px]" },
  { key: "totalVarianceCost", label: "Total Variance Cost", width: "w-[120px]" },
] as const;

function formatNumber(value: number | null | undefined, decimals = 3): string {
  if (value === null || value === undefined || isNaN(value)) return "—";
  return new Intl.NumberFormat("en-US", {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  }).format(value);
}

function formatCurrency(value: number | null | undefined, currencyCode = "NPR"): string {
  if (value === null || value === undefined || isNaN(value)) return "—";
  return new Intl.NumberFormat("en-US", {
    style: "currency",
    currency: currencyCode,
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(value);
}

function formatPercent(value: number | null | undefined): string {
  if (value === null || value === undefined || isNaN(value)) return "—";
  return new Intl.NumberFormat("en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(value) + "%";
}

function getMonthStart(): string {
  const now = new Date();
  const result = new Date(now.getFullYear(), now.getMonth(), 1).toISOString().split("T")[0];
  return result ?? "";
}

function getToday(): string {
  const result = new Date().toISOString().split("T")[0];
  return result ?? "";
}

export default function TvaVariancePage() {
  const branchId = useAppSelector((state) => state.branch.activeBranchId);
  const branchName = useAppSelector((state) => state.branch.activeBranchName);
  const fiscalYear = useSelectedFiscalYear();
  const fiscalYearId = fiscalYear?.id ?? null;

  const { data: warehousesData } = useGetWarehousesByBranchQuery(branchId ?? 0, {
    skip: !branchId,
  });
  const { data: categoriesData } = useGetActiveCategoriesQuery();

  const [fromDate, setFromDate] = React.useState(getMonthStart());
  const [toDate, setToDate] = React.useState(getToday());
  const [selectedWarehouseId, setSelectedWarehouseId] = React.useState<number | null>(null);
  const [selectedCategoryId, setSelectedCategoryId] = React.useState<number | null>(null);
  const [onlyWithVariance, setOnlyWithVariance] = React.useState(false);

  const queryParams = React.useMemo((): TvaVarianceQueryParams | undefined => {
    if (!branchId || !fiscalYearId) return undefined;
    return {
      branchId,
      warehouseId: selectedWarehouseId ?? undefined,
      fiscalYearId,
      fromDate: fromDate + "T00:00:00.000Z",
      toDate: toDate + "T23:59:59.999Z",
      categoryId: selectedCategoryId ?? undefined,
      onlyWithVariance,
    };
  }, [branchId, fiscalYearId, selectedWarehouseId, selectedCategoryId, fromDate, toDate, onlyWithVariance]);

  const { data: report, isLoading, isFetching, refetch } = useGetTvaVarianceReportQuery(
    queryParams as TvaVarianceQueryParams,
    { skip: !queryParams }
  );

  const warehouses = warehousesData ?? [];
  const categories = categoriesData ?? [];

  const handleRefresh = () => {
    refetch();
  };

  const handleExportCsv = () => {
    if (!report?.lines?.length) {
      toast.error("No data to export");
      return;
    }

    const headers = COLUMNS.map((c) => c.label).join(",");
    const rows = report.lines.map((line) => [
      `"${line.itemCode} - ${line.itemName}"`,
      `"${line.categoryName ?? "—"}"`,
      `"${line.baseUomCode}"`,
      formatNumber(line.openingQty),
      formatNumber(line.purchasesInQty),
      formatNumber(line.theoreticalPosQty),
      formatNumber(line.theoreticalPrepQty),
      formatNumber(line.theoreticalUsageQty),
      formatNumber(line.recordedWastageQty),
      formatNumber(line.actualShrinkageQty),
      formatNumber(line.closingQty),
      formatNumber(line.actualUsageQty),
      formatNumber(line.totalVarianceQty),
      formatPercent(line.variancePercent),
      formatCurrency(line.totalVarianceCost, report.currencyCode),
    ].join(","));

    const csv = [headers, ...rows].join("\n");
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.setAttribute("download", `tva-variance-report-${fromDate}-to-${toDate}.csv`);
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.URL.revokeObjectURL(url);
    toast.success("CSV exported successfully");
  };

  const hasVariance = (line: TvaVarianceLineDto) => line.totalVarianceQty !== 0;

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <ListPageHeader
          title="Theoretical vs Actual Variance Report"
          description="Compare theoretical recipe & prep ingredient consumption against recorded wastage and physical stock shrinkage"
        />
        <div className="flex items-center gap-2">
          <Button variant="outline" onClick={handleRefresh} disabled={isFetching}>
            <ChevronDown className="mr-1 h-4 w-4" />
            Refresh
          </Button>
          <Button onClick={handleExportCsv} disabled={!report?.lines?.length || isFetching}>
            <Download className="mr-1 h-4 w-4" />
            Export CSV
          </Button>
        </div>
      </div>

      <Card>
        <CardHeader>
          <div className="flex flex-wrap items-center justify-between gap-4">
            <CardTitle className="text-lg">Filters</CardTitle>
            <Button variant="ghost" size="sm" onClick={handleRefresh} disabled={isFetching}>
              <Filter className="mr-1 h-4 w-4" />
              Apply
            </Button>
          </div>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-6">
            <div>
              <Label htmlFor="branch" className="block text-sm font-medium mb-1">
                Branch
              </Label>
              <Input
                id="branch"
                value={branchName ?? "—"}
                disabled
                className="bg-muted"
              />
            </div>
            <div>
              <Label htmlFor="warehouse" className="block text-sm font-medium mb-1">
                Warehouse
              </Label>
              <Select
                value={selectedWarehouseId?.toString() ?? "ALL"}
                onValueChange={(v) => setSelectedWarehouseId(v === "ALL" ? null : parseInt(v, 10))}
                disabled={!branchId}
              >
                <SelectTrigger>
                  <SelectValue placeholder="All Branch Warehouses" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="ALL">All Branch Warehouses</SelectItem>
                  {warehouses.map((wh) => (
                    <SelectItem key={wh.id} value={wh.id.toString()}>
                      {wh.name} ({wh.code})
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label htmlFor="fiscalYear" className="block text-sm font-medium mb-1">
                Fiscal Year
              </Label>
              <Input
                id="fiscalYear"
                value={fiscalYear?.name ?? "—"}
                disabled
                className="bg-muted"
              />
            </div>
            <div>
              <Label htmlFor="fromDate" className="block text-sm font-medium mb-1">
                From Date
              </Label>
              <Input
                id="fromDate"
                type="date"
                value={fromDate}
                onChange={(e) => setFromDate(e.target.value)}
                max={toDate}
              />
            </div>
            <div>
              <Label htmlFor="toDate" className="block text-sm font-medium mb-1">
                To Date
              </Label>
              <Input
                id="toDate"
                type="date"
                value={toDate}
                onChange={(e) => setToDate(e.target.value)}
                min={fromDate}
                max={getToday()}
              />
            </div>
            <div>
              <Label htmlFor="category" className="block text-sm font-medium mb-1">
                Category
              </Label>
              <Select
                value={selectedCategoryId?.toString() ?? "ALL"}
                onValueChange={(v) => setSelectedCategoryId(v === "ALL" ? null : parseInt(v, 10))}
              >
                <SelectTrigger>
                  <SelectValue placeholder="All Categories" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="ALL">All Categories</SelectItem>
                  {categories.map((cat) => (
                    <SelectItem key={cat.id} value={cat.id.toString()}>
                      {cat.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>

          <div className="mt-4 flex items-center gap-4">
            <div className="flex items-center gap-2">
              <Checkbox
                id="onlyWithVariance"
                checked={onlyWithVariance}
                onCheckedChange={setOnlyWithVariance}
              />
              <Label htmlFor="onlyWithVariance" className="text-sm font-medium cursor-pointer">
                Only items with variance
              </Label>
            </div>
            {isFetching && (
              <span className="text-sm text-muted-foreground">
                <span className="inline-flex items-center gap-1">
                  <ChevronDown className="h-3 w-3 animate-spin" />
                  Loading...
                </span>
              </span>
            )}
          </div>
        </CardContent>
      </Card>

      {report && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Card>
            <CardContent className="pt-6">
              <div className="text-sm text-muted-foreground">Theoretical Food Cost</div>
              <div className="mt-1 text-2xl font-bold text-foreground">
                {formatCurrency(report.totalTheoreticalCost, report.currencyCode)}
              </div>
              <div className="text-xs text-muted-foreground mt-1">
                Based on POS recipes + batch prep
              </div>
            </CardContent>
          </Card>
          <Card>
            <CardContent className="pt-6">
              <div className="text-sm text-muted-foreground">Actual Food Cost</div>
              <div className="mt-1 text-2xl font-bold text-foreground">
                {formatCurrency(report.totalActualCost, report.currencyCode)}
              </div>
              <div className="text-xs text-muted-foreground mt-1">
                Opening + Purchases - Closing
              </div>
            </CardContent>
          </Card>
          <Card>
            <CardContent className="pt-6">
              <div className="text-sm text-muted-foreground">Recorded Kitchen Wastage</div>
              <div className="mt-1 text-2xl font-bold text-amber-600">
                {formatCurrency(report.totalRecordedWastageCost, report.currencyCode)}
              </div>
              <div className="text-xs text-muted-foreground mt-1">
                Explained variance (recorded)
              </div>
            </CardContent>
          </Card>
          <Card>
            <CardContent className="pt-6">
              <div className="text-sm text-muted-foreground">Unexplained Shrinkage</div>
              <div className="mt-1 flex items-center gap-2">
                <span className="text-2xl font-bold text-destructive">
                  {formatCurrency(report.totalUnexplainedVarianceCost, report.currencyCode)}
                </span>
                <span
                  className={cn(
                    "px-2 py-0.5 text-xs font-semibold rounded-full",
                    report.overallVariancePercent > 0
                      ? "bg-destructive/10 text-destructive"
                      : report.overallVariancePercent < 0
                      ? "bg-green/10 text-green"
                      : "bg-muted text-muted-foreground"
                  )}
                >
                  {report.overallVariancePercent > 0 ? "+" : ""}
                  {formatPercent(report.overallVariancePercent)}
                </span>
              </div>
              <div className="text-xs text-muted-foreground mt-1">
                Unaccounted loss/gain
              </div>
            </CardContent>
          </Card>
        </div>
      )}

      <Card>
        <CardHeader>
          <div className="flex items-center justify-between">
            <CardTitle className="text-lg">Variance Ledger</CardTitle>
            {report && (
              <span className="text-sm text-muted-foreground">
                {report.lines.length} item(s) · {report.currencyCode}
              </span>
            )}
          </div>
        </CardHeader>
        <CardContent>
          {isLoading ? (
            <div className="text-center py-12">
              <ChevronDown className="mx-auto h-8 w-8 animate-spin text-primary" />
              <p className="mt-2 text-sm text-muted-foreground">Loading variance report...</p>
            </div>
          ) : report ? (
            <div className="overflow-x-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    {COLUMNS.map((col) => (
                      <TableHead key={col.key} className={cn("text-right font-medium", col.width)}>
                        {col.key === "item" || col.key === "category" || col.key === "uom"
                          ? col.label
                          : col.label}
                      </TableHead>
                    ))}
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {report.lines.length === 0 ? (
                    <TableRow>
                      <TableCell colSpan={COLUMNS.length} className="text-center py-8 text-muted-foreground">
                        No variance data found for the selected filters.
                      </TableCell>
                    </TableRow>
                  ) : (
                    report.lines.map((line) => {
                      const hasPosVariance = line.totalVarianceQty > 0;
                      const hasNegVariance = line.totalVarianceQty < 0;
                      return (
                        <TableRow
                          key={line.itemId}
                          className={cn(
                            hasPosVariance && "bg-destructive/5",
                            hasNegVariance && "bg-amber/5"
                          )}
                        >
                          <TableCell className="font-medium">
                            <div>{line.itemName} ({line.itemCode})</div>
                          </TableCell>
                          <TableCell>{line.categoryName || "—"}</TableCell>
                          <TableCell className="font-mono">{line.baseUomCode}</TableCell>
                          <TableCell className="text-right font-mono">{formatNumber(line.openingQty)}</TableCell>
                          <TableCell className="text-right font-mono">{formatNumber(line.purchasesInQty)}</TableCell>
                          <TableCell className="text-right font-mono">{formatNumber(line.theoreticalPosQty)}</TableCell>
                          <TableCell className="text-right font-mono">{formatNumber(line.theoreticalPrepQty)}</TableCell>
                          <TableCell className="text-right font-mono font-semibold">{formatNumber(line.theoreticalUsageQty)}</TableCell>
                          <TableCell className="text-right font-mono text-amber-600">{formatNumber(line.recordedWastageQty)}</TableCell>
                          <TableCell className="text-right font-mono text-amber-600">{formatNumber(line.actualShrinkageQty)}</TableCell>
                          <TableCell className="text-right font-mono">{formatNumber(line.closingQty)}</TableCell>
                          <TableCell className="text-right font-mono font-semibold">{formatNumber(line.actualUsageQty)}</TableCell>
                          <TableCell className={cn("text-right font-mono font-semibold", hasPosVariance && "text-destructive", hasNegVariance && "text-amber-600")}>
                            {line.totalVarianceQty > 0 ? "+" : ""}{formatNumber(line.totalVarianceQty)}
                          </TableCell>
                          <TableCell className={cn("text-right font-mono", hasPosVariance && "text-destructive", hasNegVariance && "text-amber-600")}>
                            {formatPercent(line.variancePercent)}
                          </TableCell>
                          <TableCell className={cn("text-right font-mono font-semibold", hasPosVariance && "text-destructive", hasNegVariance && "text-amber-600")}>
                            {formatCurrency(line.totalVarianceCost, report.currencyCode)}
                          </TableCell>
                        </TableRow>
                      );
                    })
                  )}
                </TableBody>
              </Table>
            </div>
          ) : (
            <div className="text-center py-12 text-muted-foreground">
              <p>Select filters and click Apply to load the variance report.</p>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}