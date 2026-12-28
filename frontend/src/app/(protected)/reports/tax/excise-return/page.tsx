"use client";

import * as React from "react";
import { Download, Loader2, RefreshCw, ShieldCheck } from "lucide-react";
import { toast } from "sonner";
import { useSelectedCompany } from "@/config/company-context";
import { useGetCurrentCompanyQuery } from "@/services/company.service";
import { readActiveFiscalSelection } from "@/services/business-context";
import {
  useGetExciseWorksheetQuery,
  useGetExciseSalesRegisterQuery,
  useGetExcisePurchaseRegisterQuery,
} from "@/services/report.service";
import { useAppSelector } from "@/store/hooks";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ReportErrorBanner,
} from "@/components/common/branch-scope-status";
import { safeAdToBsISO, todayISO } from "@/lib/nepali-date";
import { formatMoney } from "@/lib/format";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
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

const NEPALI_MONTHS = [
  { id: 1, name: "Baisakh (बैशाख)" },
  { id: 2, name: "Jestha (जेठ)" },
  { id: 3, name: "Ashadh (असार)" },
  { id: 4, name: "Shrawan (साउन)" },
  { id: 5, name: "Bhadra (भदौ)" },
  { id: 6, name: "Ashwin (असोज)" },
  { id: 7, name: "Kartik (कार्तिक)" },
  { id: 8, name: "Mangsir (मंसिर)" },
  { id: 9, name: "Poush (पुस)" },
  { id: 10, name: "Magh (माघ)" },
  { id: 11, name: "Falgun (फागुन)" },
  { id: 12, name: "Chaitra (चैत)" },
];

function getInitialBsPeriod(): { year: number; month: number } {
  const bsToday = safeAdToBsISO(todayISO());
  if (bsToday && /^\d{4}-\d{2}-\d{2}$/.test(bsToday)) {
    return {
      year: Number(bsToday.slice(0, 4)),
      month: Number(bsToday.slice(5, 7)),
    };
  }
  return { year: 2083, month: 4 };
}

function csvEscape(val: unknown): string {
  const s = val == null ? "" : String(val);
  if (/[,"\n]/.test(s)) {
    return `"${s.replace(/"/g, '""')}"`;
  }
  return s;
}

export default function ExciseReturnPage() {
  const selectedCompany = useSelectedCompany();
  const { data: currentCompany } = useGetCurrentCompanyQuery();
  const fiscalSelection = readActiveFiscalSelection();
  const { activeBranchId, activeBranchName } = useAppSelector((state) => state.branch);
  const companyId = selectedCompany?.id ?? currentCompany?.id;
  const fiscalYearId = fiscalSelection?.fiscalYearId;

  const initialPeriod = React.useMemo(() => getInitialBsPeriod(), []);
  const [bsYearInput, setBsYearInput] = React.useState<string>(
    String(initialPeriod.year)
  );
  const [bsMonth, setBsMonth] = React.useState<number>(initialPeriod.month);
  const [activeRegister, setActiveRegister] = React.useState<
    "sales" | "purchases"
  >("sales");

  const parsedYear =
    bsYearInput.trim().length === 4 && /^\d{4}$/.test(bsYearInput.trim())
      ? Number(bsYearInput.trim())
      : undefined;

  const queryParams = React.useMemo(
    () => ({
      fiscalYearId: fiscalYearId ?? undefined,
      bsYear: parsedYear,
      bsMonth,
    }),
    [fiscalYearId, parsedYear, bsMonth]
  );

  const skipQuery = !companyId || !activeBranchId;

  const {
    data: worksheet,
    isLoading: worksheetLoading,
    isError: worksheetError,
    error: worksheetErrObj,
    refetch: refetchWorksheet,
  } = useGetExciseWorksheetQuery(queryParams, { skip: skipQuery });

  const {
    data: salesRegister,
    isLoading: salesLoading,
    refetch: refetchSales,
  } = useGetExciseSalesRegisterQuery(queryParams, { skip: skipQuery });

  const {
    data: purchaseRegister,
    isLoading: purchaseLoading,
    refetch: refetchPurchases,
  } = useGetExcisePurchaseRegisterQuery(queryParams, { skip: skipQuery });

  const handleRefresh = () => {
    refetchWorksheet();
    refetchSales();
    refetchPurchases();
  };

  const handleExportCsv = () => {
    if (!worksheet) {
      toast.error("Excise worksheet data is not loaded yet");
      return;
    }

    const lines: string[] = [];
    lines.push("Schedule 4-Nga (अनुसूची ४ङ) Monthly Excise Return Worksheet");
    lines.push(
      `Company,${csvEscape(worksheet.companyName)},PAN,${csvEscape(worksheet.panNumber)},Excise Licence,${csvEscape(worksheet.exciseLicenseNo ?? "—")}`
    );
    lines.push(
      `Period,BS ${worksheet.bsYear}-${String(worksheet.bsMonth).padStart(2, "0")} (${worksheet.nepaliMonthName}),AD Range,${worksheet.periodStartDate} to ${worksheet.periodEndDate}`
    );
    lines.push("");
    lines.push("Item,Amount (NPR)");
    lines.push(`Excisable Sales Value,${worksheet.excisableSalesValue}`);
    lines.push(`Output Excise Duty (Debit),${worksheet.outputExciseDebit}`);
    lines.push(`Export Sales Value (Zero Excise),${worksheet.exportSalesValue}`);
    lines.push(`Excisable Purchase Value,${worksheet.excisePurchaseValue}`);
    lines.push(
      `Claimable Input Excise Credit (claim_back = true),${worksheet.inputExciseCredit}`
    );
    lines.push(
      `Capitalized Input Excise (claim_back = false),${worksheet.capitalizedExciseAmount}`
    );
    lines.push(`Credit Brought Forward,${worksheet.creditBroughtForward}`);
    lines.push(`Total Available Credit,${worksheet.totalAvailableCredit}`);
    lines.push(`Net Excise Payable,${worksheet.netExcisePayable}`);
    lines.push(`Credit Carried Forward,${worksheet.creditCarriedForward}`);

    if (salesRegister && salesRegister.rows.length > 0) {
      lines.push("");
      lines.push("Schedule 4-Gha (अनुसूची ४घ) Excise Sales Register");
      lines.push(
        "Invoice #,Date (BS),Date (AD),Buyer,Buyer PAN,Export,Excisable Value,Export Value,Excise Duty,VAT 13%,Total"
      );
      for (const r of salesRegister.rows) {
        lines.push(
          [
            csvEscape(r.invoiceNumber),
            csvEscape(r.invoiceDateNp),
            csvEscape(r.invoiceDateAd),
            csvEscape(r.buyerName),
            csvEscape(r.buyerPan),
            r.exportSale ? "YES" : "NO",
            r.excisableValue,
            r.exportValue,
            r.exciseAmount,
            r.vatAmount,
            r.totalAmount,
          ].join(",")
        );
      }
    }

    if (purchaseRegister && purchaseRegister.rows.length > 0) {
      lines.push("");
      lines.push("Schedule 4-Ga (अनुसूची ४ग) Excise Purchase Register");
      lines.push(
        "Invoice #,Date (BS),Date (AD),Supplier,Supplier PAN,Item Code,Item Name,Purchase Value,Excise,Claim Back,Claimable Credit,Capitalized"
      );
      for (const r of purchaseRegister.rows) {
        lines.push(
          [
            csvEscape(r.invoiceNumber),
            csvEscape(r.invoiceDateNp),
            csvEscape(r.invoiceDateAd),
            csvEscape(r.supplierName),
            csvEscape(r.supplierPan),
            csvEscape(r.itemCode),
            csvEscape(r.itemName),
            r.purchaseValue,
            r.exciseAmount,
            r.claimBack ? "YES" : "NO",
            r.claimableExciseCredit,
            r.capitalizedExcise,
          ].join(",")
        );
      }
    }

    const blob = new Blob([lines.join("\n")], {
      type: "text/csv;charset=utf-8;",
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `excise-return-${worksheet.bsYear}-${String(worksheet.bsMonth).padStart(2, "0")}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-6 p-4 sm:p-6 max-w-7xl mx-auto">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex items-center gap-2 flex-wrap">
            <ShieldCheck className="size-5 text-primary" />
            <h1 className="text-xl sm:text-2xl font-bold tracking-tight">
              Excise Return Worksheet (Schedule 4ङ)
            </h1>
            {worksheet?.exciseEnabled ? (
              <Badge variant="default">Self-Release Active</Badge>
            ) : (
              <Badge variant="secondary">Excise Off in Settings</Badge>
            )}
          </div>
          <p className="text-xs sm:text-sm text-muted-foreground mt-1">
            अन्तःशुल्क स्वयम् निष्कासन विवरण — Monthly Schedule 4ङ summary with Schedule 4घ Sales &amp; Schedule 4ग Purchase registers.
          </p>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <BranchScopeBadge
            activeBranchId={activeBranchId}
            activeBranchName={activeBranchName}
            fallbackLabel="Select Branch"
          />
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={handleRefresh}
            disabled={worksheetLoading}
          >
            <RefreshCw className="size-3.5 mr-1.5" />
            Refresh
          </Button>
          <Button
            type="button"
            size="sm"
            onClick={handleExportCsv}
            disabled={!worksheet}
          >
            <Download className="size-3.5 mr-1.5" />
            Export CSV
          </Button>
        </div>
      </div>

      {!activeBranchId && (
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing the Excise Return Worksheet." />
      )}
      {worksheetError && activeBranchId && (
        <ReportErrorBanner
          error={worksheetErrObj}
          fallbackMessage="Could not load Excise Return Worksheet for the selected branch."
          onRetry={handleRefresh}
        />
      )}

      {/* Filter Bar */}
      <Card>
        <CardContent className="pt-5">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 items-end">
            <div className="space-y-1.5">
              <label
                htmlFor="excise-bs-year"
                className="text-xs font-medium text-muted-foreground"
              >
                BS Year (वि.सं. वर्ष)
              </label>
              <Input
                id="excise-bs-year"
                value={bsYearInput}
                onChange={(e) => setBsYearInput(e.target.value)}
                placeholder="e.g. 2083"
                maxLength={4}
                className="h-9 font-mono"
              />
            </div>
            <div className="space-y-1.5">
              <label
                htmlFor="excise-bs-month"
                className="text-xs font-medium text-muted-foreground"
              >
                BS Month (महिना)
              </label>
              <Select
                value={String(bsMonth)}
                onValueChange={(val) => setBsMonth(Number(val))}
              >
                <SelectTrigger id="excise-bs-month" className="h-9">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {NEPALI_MONTHS.map((m) => (
                    <SelectItem key={m.id} value={String(m.id)}>
                      {m.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="text-xs text-muted-foreground space-y-0.5">
              <div>
                <span className="font-semibold text-foreground">
                  Excise Licence:{" "}
                </span>
                <span className="font-mono">
                  {worksheet?.exciseLicenseNo || "Not set"}
                </span>
              </div>
              {worksheet && (
                <div>
                  <span className="font-semibold text-foreground">
                    AD Period:{" "}
                  </span>
                  <span className="font-mono">
                    {worksheet.periodStartDate} to {worksheet.periodEndDate}
                  </span>
                </div>
              )}
            </div>
          </div>
        </CardContent>
      </Card>

      {/* Schedule 4ङ Worksheet Summary */}
      {worksheetLoading ? (
        <div className="flex items-center justify-center py-10 text-muted-foreground gap-2 text-sm">
          <Loader2 className="size-4 animate-spin" />
          Computing Schedule 4ङ worksheet…
        </div>
      ) : worksheet ? (
        <Card>
          <CardHeader>
            <CardTitle className="text-base">
              Schedule 4ङ Summary — {worksheet.nepaliMonthName} {worksheet.bsYear}
            </CardTitle>
            <CardDescription>
              {worksheet.companyName} (PAN: {worksheet.panNumber})
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
              <div className="rounded-lg border p-3.5">
                <p className="text-xs text-muted-foreground">
                  Excisable Sales Value
                </p>
                <p className="text-lg font-bold font-mono mt-1">
                  {formatMoney(worksheet.excisableSalesValue)}
                </p>
                <p className="text-[11px] text-muted-foreground mt-0.5">
                  Export Sales (0 excise):{" "}
                  {formatMoney(worksheet.exportSalesValue)}
                </p>
              </div>
              <div className="rounded-lg border p-3.5">
                <p className="text-xs text-muted-foreground">
                  Output Excise Debit
                </p>
                <p className="text-lg font-bold font-mono text-amber-600 mt-1">
                  {formatMoney(worksheet.outputExciseDebit)}
                </p>
              </div>
              <div className="rounded-lg border p-3.5">
                <p className="text-xs text-muted-foreground">
                  Input Excise Credit (Claim Back)
                </p>
                <p className="text-lg font-bold font-mono text-emerald-600 mt-1">
                  {formatMoney(worksheet.inputExciseCredit)}
                </p>
                <p className="text-[11px] text-muted-foreground mt-0.5">
                  Capitalized (non-claimable):{" "}
                  {formatMoney(worksheet.capitalizedExciseAmount)}
                </p>
              </div>
              <div className="rounded-lg border bg-muted/30 p-3.5">
                <p className="text-xs text-muted-foreground">
                  {worksheet.netExcisePayable > 0
                    ? "Net Excise Payable"
                    : "Credit Carried Forward"}
                </p>
                <p className="text-lg font-bold font-mono text-primary mt-1">
                  {formatMoney(
                    worksheet.netExcisePayable > 0
                      ? worksheet.netExcisePayable
                      : worksheet.creditCarriedForward
                  )}
                </p>
                <p className="text-[11px] text-muted-foreground mt-0.5">
                  Brought Forward: {formatMoney(worksheet.creditBroughtForward)}
                </p>
              </div>
            </div>
          </CardContent>
        </Card>
      ) : null}

      {/* Registers Switcher */}
      <Card>
        <CardHeader className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div>
            <CardTitle className="text-base">
              {activeRegister === "sales"
                ? "Schedule 4घ — Excise Sales Register"
                : "Schedule 4ग — Excise Purchase Register"}
            </CardTitle>
            <CardDescription>
              {activeRegister === "sales"
                ? "Issued sales invoices carrying self-release excise duty or zero-rated export supplies."
                : "Supplier purchase bills with excise duty showing claimable credit vs capitalized cost."}
            </CardDescription>
          </div>
          <div className="flex gap-2">
            <Button
              type="button"
              size="sm"
              variant={activeRegister === "sales" ? "default" : "outline"}
              onClick={() => setActiveRegister("sales")}
            >
              Schedule 4घ (Sales)
            </Button>
            <Button
              type="button"
              size="sm"
              variant={activeRegister === "purchases" ? "default" : "outline"}
              onClick={() => setActiveRegister("purchases")}
            >
              Schedule 4ग (Purchases)
            </Button>
          </div>
        </CardHeader>
        <CardContent>
          {activeRegister === "sales" ? (
            salesLoading ? (
              <div className="flex items-center gap-2 py-6 text-sm text-muted-foreground">
                <Loader2 className="size-4 animate-spin" /> Loading Schedule 4घ…
              </div>
            ) : !salesRegister || salesRegister.rows.length === 0 ? (
              <p className="text-sm text-muted-foreground py-6 text-center">
                No excisable or export sales recorded in this BS month.
              </p>
            ) : (
              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Invoice #</TableHead>
                      <TableHead>Date (BS / AD)</TableHead>
                      <TableHead>Buyer &amp; PAN</TableHead>
                      <TableHead className="text-right">Excisable Val.</TableHead>
                      <TableHead className="text-right">Export Val.</TableHead>
                      <TableHead className="text-right">Excise Debit</TableHead>
                      <TableHead className="text-right">VAT 13%</TableHead>
                      <TableHead className="text-right">Total</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {salesRegister.rows.map((r) => (
                      <TableRow key={r.invoiceId}>
                        <TableCell className="font-mono font-medium">
                          {r.invoiceNumber}
                        </TableCell>
                        <TableCell className="text-xs whitespace-nowrap">
                          {r.invoiceDateNp} BS ({r.invoiceDateAd})
                        </TableCell>
                        <TableCell className="text-xs">
                          <div className="font-medium">{r.buyerName}</div>
                          <div className="font-mono text-muted-foreground">
                            {r.buyerPan || "Non-PAN"}
                          </div>
                        </TableCell>
                        <TableCell className="text-right font-mono">
                          {formatMoney(r.excisableValue)}
                        </TableCell>
                        <TableCell className="text-right font-mono">
                          {formatMoney(r.exportValue)}
                        </TableCell>
                        <TableCell className="text-right font-mono font-semibold">
                          {formatMoney(r.exciseAmount)}
                        </TableCell>
                        <TableCell className="text-right font-mono">
                          {formatMoney(r.vatAmount)}
                        </TableCell>
                        <TableCell className="text-right font-mono font-semibold">
                          {formatMoney(r.totalAmount)}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>
            )
          ) : purchaseLoading ? (
            <div className="flex items-center gap-2 py-6 text-sm text-muted-foreground">
              <Loader2 className="size-4 animate-spin" /> Loading Schedule 4ग…
            </div>
          ) : !purchaseRegister || purchaseRegister.rows.length === 0 ? (
            <p className="text-sm text-muted-foreground py-6 text-center">
              No purchase invoices with excise duty recorded in this BS month.
            </p>
          ) : (
            <div className="overflow-x-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Bill #</TableHead>
                    <TableHead>Date (BS / AD)</TableHead>
                    <TableHead>Supplier</TableHead>
                    <TableHead>Item</TableHead>
                    <TableHead className="text-right">Purchase Val.</TableHead>
                    <TableHead className="text-right">Excise</TableHead>
                    <TableHead className="text-center">Claim Back</TableHead>
                    <TableHead className="text-right">Credit</TableHead>
                    <TableHead className="text-right">Capitalized</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {purchaseRegister.rows.map((r, idx) => (
                    <TableRow key={`${r.invoiceId}-${idx}`}>
                      <TableCell className="font-mono font-medium">
                        {r.invoiceNumber}
                      </TableCell>
                      <TableCell className="text-xs whitespace-nowrap">
                        {r.invoiceDateNp} BS ({r.invoiceDateAd})
                      </TableCell>
                      <TableCell className="text-xs">
                        <div className="font-medium">{r.supplierName}</div>
                        <div className="font-mono text-muted-foreground">
                          {r.supplierPan || "—"}
                        </div>
                      </TableCell>
                      <TableCell className="text-xs">
                        {r.itemCode} — {r.itemName}
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {formatMoney(r.purchaseValue)}
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {formatMoney(r.exciseAmount)}
                      </TableCell>
                      <TableCell className="text-center">
                        <Badge variant={r.claimBack ? "default" : "secondary"}>
                          {r.claimBack ? "Claim" : "Capitalize"}
                        </Badge>
                      </TableCell>
                      <TableCell className="text-right font-mono text-emerald-600 font-semibold">
                        {formatMoney(r.claimableExciseCredit)}
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {formatMoney(r.capitalizedExcise)}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
