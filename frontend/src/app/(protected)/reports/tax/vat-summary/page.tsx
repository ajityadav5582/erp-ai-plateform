"use client";

import * as React from "react";
import Link from "next/link";
import {
  FileSpreadsheet,
  Printer,
  Calendar,
  AlertCircle,
  Loader2,
  Scale,
  RefreshCw,
} from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetCompanyFiscalYearsQuery, useGetCompanyQuery } from "@/services/company.service";
import { useGetVatSummaryQuery } from "@/services/report.service";
import { axiosInstance } from "@/services/http-client";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ConsolidatedBranchToggle,
  ReportErrorBanner,
  useReportBranchScope,
} from "@/components/common/branch-scope-status";
import { BranchSelect } from "@/components/common/branch-select";
import { TableSkeletonRows, TableEmptyRow } from "@/components/common/table-state";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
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
  TableFooter,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { formatMoney } from "@/lib/format";

export default function VatSummaryByBsMonthPage() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const companyId = selectedCompany?.id ?? 0;
  const isCompanyVatRegistered = Boolean(
    selectedCompany?.vatRegistered ?? fiscalSelection?.vatRegistered
  );

  const {
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const [selectedBranchOverride, setSelectedBranchOverride] = React.useState<number | undefined>(
    undefined
  );
  const resolvedBranchId = effectiveIncludeAllBranches
    ? undefined
    : selectedBranchOverride ?? effectiveBranchId;

  const { data: companyDetail } = useGetCompanyQuery(companyId, {
    skip: !companyId,
  });
  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(companyId, {
    skip: !companyId,
  });

  const [selectedFiscalYearId, setSelectedFiscalYearId] = React.useState<number | undefined>(
    fiscalSelection?.fiscalYearId ?? undefined
  );

  React.useEffect(() => {
    if (selectedFiscalYearId) return;
    if (fiscalSelection?.fiscalYearId) {
      setSelectedFiscalYearId(fiscalSelection.fiscalYearId);
      return;
    }
    const activeFy = fiscalYears.find((fy) => fy.active) ?? fiscalYears[0];
    if (activeFy) {
      setSelectedFiscalYearId(activeFy.id);
    }
  }, [fiscalYears, fiscalSelection?.fiscalYearId, selectedFiscalYearId]);

  const queryParams = React.useMemo(
    () => ({
      fiscalYearId: selectedFiscalYearId,
      branchId: resolvedBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [selectedFiscalYearId, resolvedBranchId, effectiveIncludeAllBranches]
  );

  const canQuery = Boolean(
    companyId && selectedFiscalYearId && (effectiveIncludeAllBranches || resolvedBranchId)
  );

  const { data, isLoading, isFetching, isError, error, refetch } = useGetVatSummaryQuery(
    queryParams,
    { skip: !canQuery }
  );

  const [isExportingExcel, setIsExportingExcel] = React.useState(false);

  const handleExportExcel = async () => {
    if (!canQuery) {
      toast.error("Please select an active fiscal year and branch before exporting.");
      return;
    }
    setIsExportingExcel(true);
    try {
      const params: Record<string, string | boolean> = {};
      if (selectedFiscalYearId) params.fiscalYearId = String(selectedFiscalYearId);
      if (resolvedBranchId) params.branchId = String(resolvedBranchId);
      if (effectiveIncludeAllBranches) params.includeAllBranches = true;

      const response = await axiosInstance.get("/api/v1/reports/tax/vat-summary/export", {
        params,
        responseType: "blob",
      });

      const blob = response.data as Blob;
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      const fyTag = (data?.fiscalYearCode ?? "fy").replace(/[^a-zA-Z0-9_-]/g, "-");
      a.download = `vat-summary-${fyTag}.xlsx`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      window.URL.revokeObjectURL(url);
      toast.success("VAT Summary Excel downloaded successfully");
    } catch (err) {
      toast.error("Failed to export Excel", {
        description: getApiErrorMessage(err, "Network error"),
      });
    } finally {
      setIsExportingExcel(false);
    }
  };

  const handlePrint = () => {
    window.print();
  };

  const selectedFyObj = fiscalYears.find((fy) => fy.id === selectedFiscalYearId);
  const companyDisplayName = data?.companyName || companyDetail?.companyName || selectedCompany?.name || "—";
  const panDisplay = data?.panNumber || companyDetail?.panNumber || "—";
  const periodDisplay =
    data?.periodRangeBs ||
    (selectedFyObj?.startDateBs && selectedFyObj?.endDateBs
      ? `${selectedFyObj.startDateBs} to ${selectedFyObj.endDateBs}`
      : selectedFyObj?.code ?? "Selected Fiscal Year");

  const months = data?.months ?? [];
  const totals = data?.totals;

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Official Print Header */}
      <div className="hidden border-b pb-4 text-center print:block">
        <p className="text-xs uppercase tracking-wider text-muted-foreground">
          Government of Nepal • Inland Revenue Department
        </p>
        <h1 className="mt-1 text-xl font-bold text-foreground">
          VAT Summary by BS Month (कर सारांश प्रतिवेदन)
        </h1>
        <p className="mt-1 text-xs font-medium text-foreground">
          Company: {companyDisplayName} | PAN: {panDisplay} | Period: {periodDisplay}
        </p>
        <p className="text-[10px] text-muted-foreground">
          Printed on {new Date().toLocaleDateString()}
        </p>
      </div>

      {/* Screen Header */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between print:hidden">
        <div className="space-y-1.5">
          <div className="flex flex-wrap items-center gap-2">
            <Scale className="size-6 text-primary" />
            <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
              VAT Summary by BS Month
            </h1>
            <Badge variant="default" className="text-xs font-semibold">
              IRD Fiscal Rollup
            </Badge>
            <BranchScopeBadge
              activeBranchId={resolvedBranchId ?? null}
              activeBranchName={activeBranchName}
              isConsolidated={effectiveIncludeAllBranches}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-sm text-muted-foreground">
            <span className="font-medium text-foreground">{companyDisplayName}</span>
            {" · "}PAN:{" "}
            <span className="font-mono font-medium text-foreground">{panDisplay}</span>
            {" · "}BS Period:{" "}
            <span className="font-medium text-foreground">{periodDisplay}</span>
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={() => refetch()}
            disabled={!canQuery || isFetching}
            className="gap-1.5"
          >
            <RefreshCw className={`size-4 ${isFetching ? "animate-spin" : ""}`} />
            Refresh
          </Button>
          <Button
            variant="outline"
            size="sm"
            onClick={handlePrint}
            disabled={!data}
            className="gap-1.5"
          >
            <Printer className="size-4" />
            Print
          </Button>
          <Button
            size="sm"
            onClick={handleExportExcel}
            disabled={!data || isExportingExcel}
            className="gap-1.5 shadow-sm"
          >
            {isExportingExcel ? (
              <Loader2 className="size-4 animate-spin" />
            ) : (
              <FileSpreadsheet className="size-4" />
            )}
            {isExportingExcel ? "Exporting..." : "Excel"}
          </Button>
        </div>
      </div>

      {/* Filters Toolbar */}
      <div className="flex flex-col gap-3 rounded-xl border border-border bg-card p-3 shadow-sm sm:flex-row sm:items-center sm:justify-between print:hidden">
        <div className="flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-2">
            <Calendar className="size-4 text-primary" />
            <span className="text-xs font-semibold text-foreground">Fiscal Year:</span>
            <Select
              value={selectedFiscalYearId ? String(selectedFiscalYearId) : ""}
              onValueChange={(val) => setSelectedFiscalYearId(Number(val))}
            >
              <SelectTrigger className="h-9 w-48">
                <SelectValue placeholder="Select fiscal year" />
              </SelectTrigger>
              <SelectContent>
                {fiscalYears.map((fy) => (
                  <SelectItem key={fy.id} value={String(fy.id)}>
                    {fy.code} {fy.active ? "(Active)" : ""}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          {isCompanyWideAdmin && (
            <>
              <div className="w-56">
                <BranchSelect
                  value={resolvedBranchId}
                  onChange={(branchId) => {
                    setIncludeAllBranches(false);
                    setSelectedBranchOverride(branchId);
                  }}
                  placeholder="Branch scope..."
                  disabled={effectiveIncludeAllBranches}
                  className="h-9 w-full"
                />
              </div>
              <ConsolidatedBranchToggle
                checked={includeAllBranches}
                onCheckedChange={(checked) => {
                  setIncludeAllBranches(checked);
                  if (checked) {
                    setSelectedBranchOverride(undefined);
                  }
                }}
              />
            </>
          )}
        </div>

        <Link
          href="/reports/vat/annex-10"
          className="text-xs font-medium text-primary hover:underline"
        >
          Open Monthly Annex-10 Worksheet →
        </Link>
      </div>

      {!effectiveIncludeAllBranches && !resolvedBranchId && (
        <BranchRequiredBanner description="Select an active branch from the header switcher (or toggle All Branches if permitted) to load the VAT Summary report." />
      )}

      {isError && canQuery && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load VAT Summary by BS Month report."
          onRetry={refetch}
        />
      )}

      {!isCompanyVatRegistered && (
        <div className="flex flex-col justify-between gap-3 rounded-xl border border-amber-500/40 bg-amber-500/10 p-3.5 text-xs text-amber-950 dark:text-amber-100 sm:flex-row sm:items-center print:hidden">
          <div className="flex items-start gap-3">
            <AlertCircle className="mt-0.5 size-5 shrink-0 text-amber-600 dark:text-amber-400" />
            <div className="space-y-0.5">
              <p className="font-semibold text-amber-800 dark:text-amber-300">
                Notice: Statutory VAT Summary applies to VAT-Registered Businesses
              </p>
              <p className="text-muted-foreground">
                This company is currently configured as PAN-only. Non-VAT taxpayers do not remit monthly VAT returns to IRD.
              </p>
            </div>
          </div>
          <Link
            href="/reports/vat/sales-book?mode=general"
            className="inline-flex shrink-0 items-center justify-center rounded-lg border border-border bg-background px-3 py-1.5 text-xs font-semibold text-foreground hover:bg-muted"
          >
            Open General Sales Register
          </Link>
        </div>
      )}

      {/* Main Summary Table Card */}
      <div className="overflow-hidden rounded-xl border border-border bg-card shadow-sm print:border print:shadow-none">
        <Table>
          <TableHeader className="bg-muted/40">
            <TableRow>
              <TableHead className="whitespace-nowrap font-semibold">MONTH (BS)</TableHead>
              <TableHead className="whitespace-nowrap text-right font-semibold">TOTAL SALES</TableHead>
              <TableHead className="whitespace-nowrap text-right font-semibold">TAXABLE SALES</TableHead>
              <TableHead className="whitespace-nowrap text-right font-semibold">OUTPUT VAT</TableHead>
              <TableHead className="whitespace-nowrap text-right font-semibold">TOTAL PURCHASES</TableHead>
              <TableHead className="whitespace-nowrap text-right font-semibold">TAXABLE PURCHASES</TableHead>
              <TableHead className="whitespace-nowrap text-right font-semibold">INPUT VAT</TableHead>
              <TableHead className="whitespace-nowrap text-right font-semibold">
                VAT PAYABLE (+) / REFUNDABLE (-)
              </TableHead>
            </TableRow>
          </TableHeader>

          <TableBody>
            {isLoading || isFetching ? (
              <TableSkeletonRows columns={8} rows={6} />
            ) : months.length === 0 ? (
              <TableEmptyRow
                icon={Scale}
                columns={8}
                title="No VAT summary data"
                description="Select a fiscal year and branch scope to view monthly BS VAT totals."
              />
            ) : (
              months.map((row) => {
                const net = Number(row.netVatPayable ?? 0);
                const netFormatted =
                  net > 0 ? `+${formatMoney(net)}` : formatMoney(net);
                return (
                  <TableRow
                    key={`${row.nepaliYear}-${row.nepaliMonth}`}
                    className="transition-colors hover:bg-muted/50"
                  >
                    <TableCell className="whitespace-nowrap font-medium text-foreground">
                      <div>{row.monthBs}</div>
                      <div className="text-[11px] font-normal text-muted-foreground print:hidden">
                        {row.startDateAd} to {row.endDateAd}
                      </div>
                    </TableCell>
                    <TableCell className="text-right font-mono text-sm tabular-nums">
                      {formatMoney(row.totalSales)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-sm tabular-nums">
                      {formatMoney(row.taxableSales)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-sm tabular-nums">
                      {formatMoney(row.outputVat)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-sm tabular-nums">
                      {formatMoney(row.totalPurchases)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-sm tabular-nums">
                      {formatMoney(row.taxablePurchases)}
                    </TableCell>
                    <TableCell className="text-right font-mono text-sm tabular-nums">
                      {formatMoney(row.inputVat)}
                    </TableCell>
                    <TableCell
                      className={`text-right font-mono text-sm font-semibold tabular-nums ${
                        net > 0
                          ? "text-amber-700 dark:text-amber-400"
                          : net < 0
                          ? "text-emerald-700 dark:text-emerald-400"
                          : "text-muted-foreground"
                      }`}
                    >
                      {netFormatted}
                    </TableCell>
                  </TableRow>
                );
              })
            )}
          </TableBody>

          {totals && months.length > 0 && (
            <TableFooter className="bg-muted/40 font-bold">
              <TableRow>
                <TableCell className="font-bold text-foreground">Total</TableCell>
                <TableCell className="text-right font-mono text-sm font-bold tabular-nums">
                  {formatMoney(totals.totalSales)}
                </TableCell>
                <TableCell className="text-right font-mono text-sm font-bold tabular-nums">
                  {formatMoney(totals.taxableSales)}
                </TableCell>
                <TableCell className="text-right font-mono text-sm font-bold tabular-nums">
                  {formatMoney(totals.outputVat)}
                </TableCell>
                <TableCell className="text-right font-mono text-sm font-bold tabular-nums">
                  {formatMoney(totals.totalPurchases)}
                </TableCell>
                <TableCell className="text-right font-mono text-sm font-bold tabular-nums">
                  {formatMoney(totals.taxablePurchases)}
                </TableCell>
                <TableCell className="text-right font-mono text-sm font-bold tabular-nums">
                  {formatMoney(totals.inputVat)}
                </TableCell>
                <TableCell
                  className={`text-right font-mono text-sm font-bold tabular-nums ${
                    Number(totals.netVatPayable ?? 0) > 0
                      ? "text-amber-700 dark:text-amber-400"
                      : Number(totals.netVatPayable ?? 0) < 0
                      ? "text-emerald-700 dark:text-emerald-400"
                      : "text-foreground"
                  }`}
                >
                  {Number(totals.netVatPayable ?? 0) > 0
                    ? `+${formatMoney(totals.netVatPayable)}`
                    : formatMoney(totals.netVatPayable)}
                </TableCell>
              </TableRow>
            </TableFooter>
          )}
        </Table>
      </div>

      <p className="text-xs text-muted-foreground">
        Positive net VAT is payable to IRD by the 25th of the following month. Negative is carried forward as credit.
      </p>
    </div>
  );
}
