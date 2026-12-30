"use client";

import * as React from "react";
import Link from "next/link";
import {
  AlertTriangle,
  Building2,
  CalendarClock,
  CheckCircle2,
  Download,
  Eye,
  FileSpreadsheet,
  Landmark,
  Percent,
  Plus,
  Search,
  Wallet,
} from "lucide-react";
import { toast } from "sonner";
import { ListPageHeader } from "@/components/common/list-page-header";
import { TableEmptyRow, TableSkeletonRows } from "@/components/common/table-state";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Checkbox } from "@/components/ui/checkbox";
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
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { formatDate, formatMoney } from "@/lib/format";
import { todayISO } from "@/lib/nepali-date";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useGetAccountsQuery } from "@/services/finance.service";
import {
  DISBURSEMENT_MODES,
  DISBURSEMENT_MODE_LABELS,
  LENDER_TYPES,
  LENDER_TYPE_LABELS,
  LOAN_STATUSES,
  LOAN_TYPES,
  LOAN_TYPE_LABELS,
  exportLoansReportExcel,
  isTdsDefaultForLender,
  previewLoanEmi,
  useBookYearEndInterestMutation,
  useCreateLoanMutation,
  useGetLoansQuery,
  useGetLoansSummaryReportQuery,
  useGetYearEndInterestQuery,
  type DisbursementMode,
  type LenderType,
  type LoanItem,
  type LoanStatus,
  type LoanType,
} from "@/services/loan.service";

interface LoanFormState {
  lenderType: LenderType;
  lenderName: string;
  lenderPan: string;
  loanNumber: string;
  loanType: LoanType;
  disbursementMode: DisbursementMode;
  principalAmount: string;
  outstandingPrincipal: string;
  sanctionedLimit: string;
  processingFee: string;
  baseRate: string;
  premiumRate: string;
  tenureMonths: string;
  instalmentsPaidOpening: string;
  disbursementDate: string;
  firstDueDate: string;
  emiOverride: string;
  withholdTdsOnInterest: boolean;
  tdsRate: string;
  bankAccountId: string;
  ledgerAccountId: string;
  linkedPurchaseBillId: string;
  notes: string;
}

function buildInitialForm(): LoanFormState {
  const today = todayISO();
  return {
    lenderType: "BANK",
    lenderName: "",
    lenderPan: "",
    loanNumber: "",
    loanType: "TERM_EMI",
    disbursementMode: "BANK_CASH",
    principalAmount: "",
    outstandingPrincipal: "",
    sanctionedLimit: "",
    processingFee: "0",
    baseRate: "8.50",
    premiumRate: "3.00",
    tenureMonths: "60",
    instalmentsPaidOpening: "0",
    disbursementDate: today,
    firstDueDate: "",
    emiOverride: "",
    withholdTdsOnInterest: false,
    tdsRate: "0",
    bankAccountId: "",
    ledgerAccountId: "",
    linkedPurchaseBillId: "",
    notes: "",
  };
}

export default function LoansPage() {
  const [activeTab, setActiveTab] = React.useState("loans");
  const [statusFilter, setStatusFilter] = React.useState<"ALL" | LoanStatus>("ALL");
  const [typeFilter, setTypeFilter] = React.useState<"ALL" | LoanType>("ALL");
  const [searchTerm, setSearchTerm] = React.useState("");
  const [createOpen, setCreateOpen] = React.useState(false);
  const [form, setForm] = React.useState<LoanFormState>(() => buildInitialForm());

  const selectedCompany = useSelectedCompany();
  const selectedFiscalYear = useSelectedFiscalYear();
  const companyId = selectedCompany?.id ?? null;
  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(companyId ?? 0, {
    skip: !companyId,
  });
  const defaultFy =
    fiscalYears.find((y) => y.id === selectedFiscalYear?.id) ??
    fiscalYears.find((y) => y.active) ??
    fiscalYears[0] ??
    null;

  const [fiscalYearOverrideId, setFiscalYearOverrideId] = React.useState<number | undefined>(
    undefined
  );
  const effectiveFiscalYearId = fiscalYearOverrideId ?? defaultFy?.id;

  const { data, isLoading, isFetching, isError, error, refetch } = useGetLoansQuery({
    status: statusFilter === "ALL" ? undefined : statusFilter,
    loanType: typeFilter === "ALL" ? undefined : typeFilter,
  });

  const {
    data: yearEndData,
    isLoading: yearEndLoading,
    isError: isYearEndError,
    error: yearEndError,
  } = useGetYearEndInterestQuery(
    effectiveFiscalYearId ? { fiscalYearId: effectiveFiscalYearId } : undefined,
    { skip: activeTab !== "year-end" }
  );

  const {
    data: summaryReport,
    isLoading: reportLoading,
  } = useGetLoansSummaryReportQuery(
    effectiveFiscalYearId ? { fiscalYearId: effectiveFiscalYearId } : undefined,
    { skip: activeTab !== "report" }
  );

  const { data: accounts } = useGetAccountsQuery();
  const [createLoan, { isLoading: creating }] = useCreateLoanMutation();
  const [bookYearEndInterest, { isLoading: bookingInterest }] =
    useBookYearEndInterestMutation();

  const bankOrCashAccounts = React.useMemo(
    () => (accounts ?? []).filter((a) => Boolean(a.isBankOrCash) && a.isActive),
    [accounts]
  );

  const liabilityAccounts = React.useMemo(
    () => (accounts ?? []).filter((a) => a.rootType === "LIABILITY" && a.isActive),
    [accounts]
  );

  const loans = React.useMemo(() => {
    const items = data?.loans ?? [];
    const q = searchTerm.trim().toLowerCase();
    if (!q) return items;
    return items.filter(
      (loan) =>
        loan.loanNumber.toLowerCase().includes(q) ||
        loan.lenderName.toLowerCase().includes(q) ||
        (loan.lenderPan ?? "").toLowerCase().includes(q)
    );
  }, [data?.loans, searchTerm]);

  const summary = data?.summary;

  const parsedPrincipal = Number(form.principalAmount) || 0;
  const parsedBaseRate = Number(form.baseRate) || 0;
  const parsedPremiumRate = Number(form.premiumRate) || 0;
  const totalAnnualRate = Math.max(0, parsedBaseRate + parsedPremiumRate);
  const parsedTenure = Number(form.tenureMonths) || 0;
  const computedEmiPreview = previewLoanEmi(
    form.loanType,
    parsedPrincipal,
    totalAnnualRate,
    parsedTenure
  );

  const handleLenderTypeChange = (nextType: LenderType) => {
    const defaultTds = isTdsDefaultForLender(nextType);
    setForm((prev) => ({
      ...prev,
      lenderType: nextType,
      withholdTdsOnInterest: defaultTds,
      tdsRate: defaultTds ? "15" : "0",
    }));
  };

  const handleOpenCreate = () => {
    setForm(buildInitialForm());
    setCreateOpen(true);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!form.lenderName.trim()) {
      toast.error("Lender name is required");
      return;
    }
    if (!Number.isFinite(parsedPrincipal) || parsedPrincipal <= 0) {
      toast.error("Principal amount must be greater than zero");
      return;
    }
    if (
      (form.loanType === "TERM_EMI" || form.loanType === "HIRE_PURCHASE") &&
      (!Number.isFinite(parsedTenure) || parsedTenure <= 0)
    ) {
      toast.error("Tenure months must be positive for Term / Hire Purchase loans");
      return;
    }

    try {
      const emiVal = Number(form.emiOverride);
      const outstandingVal = form.outstandingPrincipal.trim()
        ? Number(form.outstandingPrincipal)
        : undefined;
      const sanctionedVal = form.sanctionedLimit.trim()
        ? Number(form.sanctionedLimit)
        : undefined;
      const feeVal = Number(form.processingFee) || 0;

      await createLoan({
        loanNumber: form.loanNumber.trim() || undefined,
        lenderType: form.lenderType,
        lenderName: form.lenderName.trim(),
        lenderPan: form.lenderPan.trim() || undefined,
        loanType: form.loanType,
        disbursementMode: form.disbursementMode,
        bankAccountId: form.bankAccountId ? Number(form.bankAccountId) : undefined,
        ledgerAccountId: form.ledgerAccountId ? Number(form.ledgerAccountId) : undefined,
        linkedPurchaseBillId: form.linkedPurchaseBillId
          ? Number(form.linkedPurchaseBillId)
          : undefined,
        principalAmount: parsedPrincipal,
        outstandingPrincipal: outstandingVal,
        sanctionedLimit: sanctionedVal,
        processingFee: feeVal,
        baseRate: parsedBaseRate,
        premiumRate: parsedPremiumRate,
        annualInterestRate: Math.round(totalAnnualRate * 10000) / 10000,
        tenureMonths: form.loanType === "OVERDRAFT" ? 0 : parsedTenure,
        instalmentsPaidOpening:
          form.disbursementMode === "OPENING_BALANCE"
            ? Number(form.instalmentsPaidOpening) || 0
            : 0,
        disbursementDate: form.disbursementDate,
        firstDueDate: form.firstDueDate.trim() || undefined,
        emiAmount: Number.isFinite(emiVal) && emiVal > 0 ? emiVal : undefined,
        withholdTdsOnInterest: form.withholdTdsOnInterest,
        tdsRate: form.withholdTdsOnInterest ? Number(form.tdsRate) || 15 : 0,
        notes: form.notes.trim() || undefined,
      }).unwrap();

      toast.success("Loan created successfully");
      setCreateOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to create loan"));
    }
  };

  const handleBookInterest = async (loanIds?: number[]) => {
    const fyId = yearEndData?.fiscalYearId ?? effectiveFiscalYearId;
    if (!fyId) {
      toast.error("Please select a fiscal year first");
      return;
    }
    try {
      await bookYearEndInterest({ fiscalYearId: fyId, loanIds }).unwrap();
      toast.success("Year-end accrued interest & 1 Shrawan auto-reversal booked");
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to book year-end interest"));
    }
  };

  const renderProgress = (loan: LoanItem) => {
    if (loan.loanType === "OVERDRAFT") {
      return <span className="text-xs text-muted-foreground">Revolving</span>;
    }
    if (!loan.tenureMonths || loan.tenureMonths <= 0) {
      return <span className="text-xs text-muted-foreground">—</span>;
    }
    const pct = Math.min(
      100,
      Math.round((loan.instalmentsPaidTotal / loan.tenureMonths) * 100)
    );
    return (
      <div className="min-w-[90px] space-y-1">
        <div className="flex items-center justify-between text-xs font-mono">
          <span>
            {loan.instalmentsPaidTotal}/{loan.tenureMonths}
          </span>
          <span className="text-muted-foreground">{pct}%</span>
        </div>
        <div className="h-1.5 w-full rounded-full bg-secondary overflow-hidden">
          <div
            className="h-full bg-primary transition-all"
            style={{ width: `${pct}%` }}
          />
        </div>
      </div>
    );
  };

  return (
    <div className="space-y-6 p-4 sm:p-6">
      <ListPageHeader
        title="Loans & Borrowings"
        description="Manage term loans (EMI), hire purchase, interest-only facilities, overdrafts, and Ashadh year-end interest accruals."
        count={loans.length}
        countLabel="Loans"
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              className="h-9"
              onClick={() => void exportLoansReportExcel(effectiveFiscalYearId)}
            >
              <Download className="mr-1.5 h-4 w-4" />
              Export
            </Button>
            <Button size="sm" className="h-9" onClick={handleOpenCreate}>
              <Plus className="mr-1.5 h-4 w-4" />
              Add loan
            </Button>
          </div>
        }
      />

      <Tabs value={activeTab} onValueChange={setActiveTab} className="space-y-4">
        <TabsList>
          <TabsTrigger value="loans">
            <Wallet className="mr-1.5 h-4 w-4" />
            Loans ({loans.length})
          </TabsTrigger>
          <TabsTrigger value="year-end">
            <CalendarClock className="mr-1.5 h-4 w-4" />
            Year-end interest
          </TabsTrigger>
          <TabsTrigger value="report">
            <FileSpreadsheet className="mr-1.5 h-4 w-4" />
            Summary Report
          </TabsTrigger>
        </TabsList>

        {/* Tab 1: Loans List */}
        <TabsContent value="loans" className="space-y-6">
          {/* 4 KPI Cards */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Card className="border-l-4 border-l-blue-500 shadow-sm">
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardTitle className="text-sm font-medium">Owed on Loans</CardTitle>
                <Wallet className="h-4 w-4 text-blue-600 dark:text-blue-400" />
              </CardHeader>
              <CardContent>
                <div className="text-2xl font-bold font-mono tracking-tight">
                  {formatMoney(summary?.totalOwed ?? 0, "NPR")}
                </div>
                <p className="mt-1 text-xs text-muted-foreground">
                  Active principal outstanding
                </p>
              </CardContent>
            </Card>

            <Card className="border-l-4 border-l-emerald-500 shadow-sm">
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardTitle className="text-sm font-medium">Monthly Instalments</CardTitle>
                <Landmark className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
              </CardHeader>
              <CardContent>
                <div className="text-2xl font-bold font-mono tracking-tight">
                  {formatMoney(summary?.monthlyInstalments ?? 0, "NPR")}
                </div>
                <p className="mt-1 text-xs text-muted-foreground">
                  Combined scheduled EMI outflow
                </p>
              </CardContent>
            </Card>

            <Card className="border-l-4 border-l-rose-500 shadow-sm">
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardTitle className="text-sm font-medium">Overdue</CardTitle>
                <AlertTriangle className="h-4 w-4 text-rose-600 dark:text-rose-400" />
              </CardHeader>
              <CardContent>
                <div className="text-2xl font-bold font-mono tracking-tight">
                  {summary?.overdueCount ?? 0}
                </div>
                <p className="mt-1 text-xs text-muted-foreground">
                  Active facilities with past-due instalments
                </p>
              </CardContent>
            </Card>

            <Card className="border-l-4 border-l-amber-500 shadow-sm">
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <CardTitle className="text-sm font-medium">Next Instalment</CardTitle>
                <CalendarClock className="h-4 w-4 text-amber-600 dark:text-amber-400" />
              </CardHeader>
              <CardContent>
                <div className="text-2xl font-bold font-mono tracking-tight">
                  {summary?.nextInstalment
                    ? formatMoney(summary.nextInstalment.amount, "NPR")
                    : "—"}
                </div>
                <p className="mt-1 text-xs text-muted-foreground truncate">
                  {summary?.nextInstalment
                    ? `${formatDate(summary.nextInstalment.dueDate)} · ${summary.nextInstalment.lenderName}`
                    : "No upcoming instalments"}
                </p>
              </CardContent>
            </Card>
          </div>

          {/* Filter Toolbar */}
          <Card className="p-4">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div className="relative flex-1 max-w-sm">
                <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  value={searchTerm}
                  onChange={(e) => setSearchTerm(e.target.value)}
                  placeholder="Search loan # or lender..."
                  className="pl-9 h-9"
                />
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <Select
                  value={typeFilter}
                  onValueChange={(v) => setTypeFilter(v as "ALL" | LoanType)}
                >
                  <SelectTrigger className="h-9 w-[170px] text-xs">
                    <SelectValue placeholder="Loan Type" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="ALL">All Types</SelectItem>
                    {LOAN_TYPES.map((t) => (
                      <SelectItem key={t} value={t}>
                        {LOAN_TYPE_LABELS[t]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>

                <Select
                  value={statusFilter}
                  onValueChange={(v) => setStatusFilter(v as "ALL" | LoanStatus)}
                >
                  <SelectTrigger className="h-9 w-[140px] text-xs">
                    <SelectValue placeholder="Status" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="ALL">All Statuses</SelectItem>
                    {LOAN_STATUSES.map((s) => (
                      <SelectItem key={s} value={s}>
                        {s}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>
          </Card>

          {isError && (
            <Card className="border-destructive/50 bg-destructive/5 p-4 flex items-center justify-between gap-4">
              <p className="text-sm text-destructive">
                {getApiErrorMessage(error, "Unable to load loans")}
              </p>
              <Button variant="outline" size="sm" onClick={() => void refetch()}>
                Retry
              </Button>
            </Card>
          )}

          {/* Mobile Cards (< md) */}
          <div className="grid grid-cols-1 gap-3 md:hidden">
            {isLoading || isFetching ? (
              <Card className="p-6 text-center text-sm text-muted-foreground">
                Loading loans...
              </Card>
            ) : loans.length === 0 ? (
              <Card className="p-6 text-center text-muted-foreground">
                <Building2 className="mx-auto mb-2 h-8 w-8 opacity-60" />
                <p className="font-medium text-foreground">No loans found</p>
                <p className="mt-1 text-xs">
                  Click &ldquo;Add loan&rdquo; to record a term loan, hire purchase, or overdraft.
                </p>
              </Card>
            ) : (
              loans.map((loan) => (
                <Card key={loan.id} className="p-4 space-y-3">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <Link
                        href={`/finance/loans/${loan.id}`}
                        className="font-mono text-sm font-bold text-primary hover:underline"
                      >
                        {loan.loanNumber}
                      </Link>
                      <p className="text-sm font-medium text-foreground">
                        {loan.lenderName}
                      </p>
                      <p className="text-xs text-muted-foreground">
                        {LENDER_TYPE_LABELS[loan.lenderType]}
                      </p>
                    </div>
                    <div className="flex flex-col items-end gap-1">
                      <Badge variant={loan.status === "ACTIVE" ? "default" : "secondary"}>
                        {loan.status}
                      </Badge>
                      {loan.overdue && (
                        <Badge variant="destructive" className="text-[10px]">
                          Overdue
                        </Badge>
                      )}
                    </div>
                  </div>

                  <div className="grid grid-cols-2 gap-2 text-xs pt-2 border-t">
                    <div>
                      <span className="text-muted-foreground block">Rate</span>
                      <span className="font-mono font-medium">
                        {loan.annualInterestRate.toFixed(2)}% ({loan.baseRate.toFixed(2)}% +{" "}
                        {loan.premiumRate.toFixed(2)}%)
                      </span>
                    </div>
                    <div>
                      <span className="text-muted-foreground block">EMI</span>
                      <span className="font-mono font-medium">
                        {formatMoney(loan.emiAmount, loan.currencyCode)}
                      </span>
                    </div>
                    <div>
                      <span className="text-muted-foreground block">Next Due</span>
                      <span>{formatDate(loan.nextDueDate)}</span>
                    </div>
                    <div>
                      <span className="text-muted-foreground block">Owed</span>
                      <span className="font-mono font-bold">
                        {formatMoney(loan.outstandingPrincipal, loan.currencyCode)}
                      </span>
                    </div>
                  </div>

                  <div className="flex items-center justify-between pt-2 border-t">
                    {renderProgress(loan)}
                    <Link href={`/finance/loans/${loan.id}`}>
                      <Button variant="outline" size="sm">
                        <Eye className="mr-1.5 h-3.5 w-3.5" />
                        Details
                      </Button>
                    </Link>
                  </div>
                </Card>
              ))
            )}
          </div>

          {/* Desktop Table (md+) */}
          <Card className="hidden md:block overflow-hidden">
            <div className="overflow-x-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Loan # / Lender</TableHead>
                    <TableHead>Type</TableHead>
                    <TableHead>Rate (Base + Spread)</TableHead>
                    <TableHead className="text-right">EMI</TableHead>
                    <TableHead>Progress</TableHead>
                    <TableHead>Next Due</TableHead>
                    <TableHead className="text-right">Owed</TableHead>
                    <TableHead className="w-[90px] text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {isLoading || isFetching ? (
                    <TableSkeletonRows columns={8} rows={5} />
                  ) : loans.length === 0 ? (
                    <TableEmptyRow
                      columns={8}
                      title="No loans recorded"
                      description='Click "+ Add loan" to record your first borrowing facility.'
                    />
                  ) : (
                    loans.map((loan) => (
                      <TableRow key={loan.id} className="hover:bg-muted/40">
                        <TableCell>
                          <div className="flex flex-col">
                            <div className="flex items-center gap-2">
                              <Link
                                href={`/finance/loans/${loan.id}`}
                                className="font-mono font-semibold text-primary hover:underline"
                              >
                                {loan.loanNumber}
                              </Link>
                              <Badge
                                variant={loan.status === "ACTIVE" ? "outline" : "secondary"}
                                className="text-[10px]"
                              >
                                {loan.status}
                              </Badge>
                              {loan.withholdTdsOnInterest && (
                                <Badge variant="secondary" className="text-[10px]">
                                  TDS {loan.tdsRate}%
                                </Badge>
                              )}
                            </div>
                            <span className="text-sm font-medium text-foreground">
                              {loan.lenderName}
                            </span>
                            <span className="text-xs text-muted-foreground">
                              {LENDER_TYPE_LABELS[loan.lenderType]}
                            </span>
                          </div>
                        </TableCell>
                        <TableCell>
                          <span className="text-xs font-medium">
                            {LOAN_TYPE_LABELS[loan.loanType]}
                          </span>
                        </TableCell>
                        <TableCell className="font-mono text-xs">
                          <div className="font-semibold text-foreground">
                            {loan.annualInterestRate.toFixed(2)}% p.a.
                          </div>
                          <div className="text-muted-foreground">
                            {loan.baseRate.toFixed(2)}% + {loan.premiumRate.toFixed(2)}%
                          </div>
                        </TableCell>
                        <TableCell className="text-right font-mono text-sm">
                          {loan.loanType === "OVERDRAFT"
                            ? "—"
                            : formatMoney(loan.emiAmount, loan.currencyCode)}
                        </TableCell>
                        <TableCell>{renderProgress(loan)}</TableCell>
                        <TableCell>
                          <div className="flex items-center gap-1.5">
                            <span className="text-xs">{formatDate(loan.nextDueDate)}</span>
                            {loan.overdue && (
                              <Badge variant="destructive" className="text-[10px]">
                                Overdue
                              </Badge>
                            )}
                          </div>
                        </TableCell>
                        <TableCell className="text-right font-mono font-semibold">
                          {formatMoney(loan.outstandingPrincipal, loan.currencyCode)}
                        </TableCell>
                        <TableCell className="text-right">
                          <Link href={`/finance/loans/${loan.id}`}>
                            <Button variant="ghost" size="sm">
                              <Eye className="mr-1 h-4 w-4" />
                              View
                            </Button>
                          </Link>
                        </TableCell>
                      </TableRow>
                    ))
                  )}
                </TableBody>
              </Table>
            </div>
          </Card>
        </TabsContent>

        {/* Tab 2: Year-End Interest */}
        <TabsContent value="year-end" className="space-y-4">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <CardTitle>Ashadh Year-End Accrued Interest</CardTitle>
                <CardDescription>
                  Actual/365 accrued interest from last payment date to Ashadh end, with automatic 1 Shrawan reversal.
                </CardDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {fiscalYears.length > 0 && (
                  <Select
                    value={effectiveFiscalYearId ? String(effectiveFiscalYearId) : ""}
                    onValueChange={(v) => setFiscalYearOverrideId(Number(v))}
                  >
                    <SelectTrigger className="h-9 w-[170px] text-xs">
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
                <Button
                  size="sm"
                  disabled={
                    bookingInterest ||
                    !yearEndData ||
                    yearEndData.pendingCount === 0
                  }
                  onClick={() => void handleBookInterest()}
                >
                  <CheckCircle2 className="mr-1.5 h-4 w-4" />
                  {bookingInterest ? "Booking..." : "Book interest (All pending)"}
                </Button>
              </div>
            </CardHeader>
            <CardContent className="space-y-4">
              {isYearEndError && (
                <div className="rounded-md border border-destructive/50 bg-destructive/5 p-3 text-sm text-destructive">
                  {getApiErrorMessage(yearEndError, "Unable to compute year-end interest")}
                </div>
              )}

              {yearEndData && (
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-4">
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">Ashadh End Date</span>
                    <span className="font-mono font-semibold">
                      {formatDate(yearEndData.periodEndDate)}
                    </span>
                  </div>
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">1 Shrawan Reversal</span>
                    <span className="font-mono font-semibold">
                      {formatDate(yearEndData.reversalDate)}
                    </span>
                  </div>
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">Total Accrued</span>
                    <span className="font-mono font-bold text-primary">
                      {formatMoney(yearEndData.totalAccruedInterest, "NPR")}
                    </span>
                  </div>
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">Booking Status</span>
                    <span className="text-sm font-semibold">
                      {yearEndData.bookedCount} Booked · {yearEndData.pendingCount} Pending
                    </span>
                  </div>
                </div>
              )}

              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Loan # / Lender</TableHead>
                      <TableHead className="text-right">Outstanding</TableHead>
                      <TableHead className="text-right">Rate</TableHead>
                      <TableHead>Last Payment / Disb.</TableHead>
                      <TableHead>Ashadh End</TableHead>
                      <TableHead className="text-right">Days</TableHead>
                      <TableHead className="text-right">Accrued Interest</TableHead>
                      <TableHead>Status</TableHead>
                      <TableHead className="text-right">Action</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {yearEndLoading ? (
                      <TableSkeletonRows columns={9} rows={4} />
                    ) : !yearEndData || yearEndData.items.length === 0 ? (
                      <TableEmptyRow
                        columns={9}
                        title="No active loans eligible for year-end accrual"
                        description="Active loans with outstanding principal on or before Ashadh end will appear here."
                      />
                    ) : (
                      yearEndData.items.map((item) => (
                        <TableRow key={item.loanId}>
                          <TableCell>
                            <Link
                              href={`/finance/loans/${item.loanId}`}
                              className="font-mono font-semibold text-primary hover:underline block"
                            >
                              {item.loanNumber}
                            </Link>
                            <span className="text-xs text-muted-foreground">
                              {item.lenderName}
                            </span>
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(item.outstandingPrincipal, "NPR")}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {item.annualInterestRate.toFixed(2)}%
                          </TableCell>
                          <TableCell className="whitespace-nowrap text-xs">
                            {formatDate(item.fromDate)}
                          </TableCell>
                          <TableCell className="whitespace-nowrap text-xs">
                            {formatDate(item.toDate)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {item.daysAccrued}
                          </TableCell>
                          <TableCell className="text-right font-mono font-semibold">
                            {formatMoney(item.accruedInterest, "NPR")}
                          </TableCell>
                          <TableCell>
                            <Badge variant={item.booked ? "default" : "secondary"}>
                              {item.booked ? "Booked" : "Pending"}
                            </Badge>
                          </TableCell>
                          <TableCell className="text-right">
                            <Button
                              size="sm"
                              variant={item.booked ? "ghost" : "outline"}
                              disabled={
                                item.booked || bookingInterest || item.accruedInterest <= 0
                              }
                              onClick={() => void handleBookInterest([item.loanId])}
                            >
                              {item.booked ? "Booked" : "Book interest"}
                            </Button>
                          </TableCell>
                        </TableRow>
                      ))
                    )}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>
        </TabsContent>

        {/* Tab 3: Summary Report (Short-Term vs Long-Term Split) */}
        <TabsContent value="report" className="space-y-4">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <CardTitle>Loans Summary Report (Short-Term vs. Long-Term Split)</CardTitle>
                <CardDescription>
                  Balance Sheet maturity split: principal due within 12 months + all overdrafts vs. remaining long-term principal.
                </CardDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {fiscalYears.length > 0 && (
                  <Select
                    value={effectiveFiscalYearId ? String(effectiveFiscalYearId) : ""}
                    onValueChange={(v) => setFiscalYearOverrideId(Number(v))}
                  >
                    <SelectTrigger className="h-9 w-[170px] text-xs">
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
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => void exportLoansReportExcel(effectiveFiscalYearId)}
                >
                  <Download className="mr-1.5 h-4 w-4" />
                  Export Excel
                </Button>
              </div>
            </CardHeader>
            <CardContent className="space-y-4">
              {summaryReport && (
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-4">
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">Closing Balance</span>
                    <span className="font-mono text-lg font-bold">
                      {formatMoney(summaryReport.totalClosingBalance, "NPR")}
                    </span>
                  </div>
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">
                      Short-Term (&lt;12m / OD)
                    </span>
                    <span className="font-mono text-lg font-bold text-amber-600 dark:text-amber-400">
                      {formatMoney(summaryReport.totalShortTerm, "NPR")}
                    </span>
                  </div>
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">
                      Long-Term (&gt;12m)
                    </span>
                    <span className="font-mono text-lg font-bold text-blue-600 dark:text-blue-400">
                      {formatMoney(summaryReport.totalLongTerm, "NPR")}
                    </span>
                  </div>
                  <div className="rounded-lg border p-3">
                    <span className="text-xs text-muted-foreground block">Interest / TDS</span>
                    <span className="font-mono text-sm font-semibold">
                      {formatMoney(summaryReport.totalInterest, "NPR")} /{" "}
                      {formatMoney(summaryReport.totalTds, "NPR")}
                    </span>
                  </div>
                </div>
              )}

              <div className="overflow-x-auto">
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Loan # / Lender</TableHead>
                      <TableHead>Type</TableHead>
                      <TableHead className="text-right">Opening</TableHead>
                      <TableHead className="text-right">Received</TableHead>
                      <TableHead className="text-right">Repaid</TableHead>
                      <TableHead className="text-right">Interest</TableHead>
                      <TableHead className="text-right">TDS</TableHead>
                      <TableHead className="text-right">Closing</TableHead>
                      <TableHead className="text-right">Short-Term</TableHead>
                      <TableHead className="text-right">Long-Term</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {reportLoading ? (
                      <TableSkeletonRows columns={10} rows={4} />
                    ) : !summaryReport || summaryReport.rows.length === 0 ? (
                      <TableEmptyRow
                        columns={10}
                        title="No loan report rows"
                        description="No loans found for the selected scope."
                      />
                    ) : (
                      summaryReport.rows.map((r) => (
                        <TableRow key={r.loanId}>
                          <TableCell>
                            <Link
                              href={`/finance/loans/${r.loanId}`}
                              className="font-mono font-semibold text-primary hover:underline block"
                            >
                              {r.loanNumber}
                            </Link>
                            <span className="text-xs text-muted-foreground">
                              {r.lenderName}
                            </span>
                          </TableCell>
                          <TableCell className="text-xs">
                            {LOAN_TYPE_LABELS[r.loanType]}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(r.openingBalance)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(r.receivedAmount)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(r.principalRepaid)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(r.interestAmount)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(r.tdsAmount)}
                          </TableCell>
                          <TableCell className="text-right font-mono font-semibold">
                            {formatMoney(r.closingBalance)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(r.shortTermBalance)}
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {formatMoney(r.longTermBalance)}
                          </TableCell>
                        </TableRow>
                      ))
                    )}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>
        </TabsContent>
      </Tabs>

      {/* + Add Loan Dialog */}
      <Dialog open={createOpen} onOpenChange={setCreateOpen}>
        <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>Add Loan / Borrowing Facility</DialogTitle>
            <DialogDescription>
              Configure lender, Base Rate + Spread, tenure, and Nepal Income Tax Act §88 TDS withholding.
            </DialogDescription>
          </DialogHeader>

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="lenderType">Lender Type</Label>
                <Select
                  value={form.lenderType}
                  onValueChange={(v) => handleLenderTypeChange(v as LenderType)}
                >
                  <SelectTrigger id="lenderType">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {LENDER_TYPES.map((lt) => (
                      <SelectItem key={lt} value={lt}>
                        {LENDER_TYPE_LABELS[lt]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="lenderName">Lender Name *</Label>
                <Input
                  id="lenderName"
                  required
                  value={form.lenderName}
                  onChange={(e) => setForm((p) => ({ ...p, lenderName: e.target.value }))}
                  placeholder="e.g., Nabil Bank Ltd."
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="loanType">Loan Type</Label>
                <Select
                  value={form.loanType}
                  onValueChange={(v) => setForm((p) => ({ ...p, loanType: v as LoanType }))}
                >
                  <SelectTrigger id="loanType">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {LOAN_TYPES.map((lt) => (
                      <SelectItem key={lt} value={lt}>
                        {LOAN_TYPE_LABELS[lt]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="disbursementMode">Disbursement Mode</Label>
                <Select
                  value={form.disbursementMode}
                  onValueChange={(v) =>
                    setForm((p) => ({ ...p, disbursementMode: v as DisbursementMode }))
                  }
                >
                  <SelectTrigger id="disbursementMode">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {DISBURSEMENT_MODES.map((dm) => (
                      <SelectItem key={dm} value={dm}>
                        {DISBURSEMENT_MODE_LABELS[dm]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="principalAmount">Principal Amount (NPR) *</Label>
                <Input
                  id="principalAmount"
                  type="number"
                  step="0.01"
                  min="0.01"
                  required
                  value={form.principalAmount}
                  onChange={(e) =>
                    setForm((p) => ({ ...p, principalAmount: e.target.value }))
                  }
                  placeholder="1000000.00"
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="tenureMonths">
                  Tenure (Months){form.loanType === "OVERDRAFT" ? " (N/A)" : " *"}
                </Label>
                <Input
                  id="tenureMonths"
                  type="number"
                  min="0"
                  disabled={form.loanType === "OVERDRAFT"}
                  value={form.loanType === "OVERDRAFT" ? "0" : form.tenureMonths}
                  onChange={(e) =>
                    setForm((p) => ({ ...p, tenureMonths: e.target.value }))
                  }
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="baseRate">Base Rate (% p.a.)</Label>
                <Input
                  id="baseRate"
                  type="number"
                  step="0.0001"
                  min="0"
                  value={form.baseRate}
                  onChange={(e) => setForm((p) => ({ ...p, baseRate: e.target.value }))}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="premiumRate">Spread / Premium (% p.a.)</Label>
                <Input
                  id="premiumRate"
                  type="number"
                  step="0.0001"
                  min="0"
                  value={form.premiumRate}
                  onChange={(e) =>
                    setForm((p) => ({ ...p, premiumRate: e.target.value }))
                  }
                />
              </div>

              <div className="space-y-1.5">
                <Label>Disbursement Date *</Label>
                <NepaliDatePicker
                  value={form.disbursementDate}
                  onChange={(v) => setForm((p) => ({ ...p, disbursementDate: v }))}
                  locale="en"
                />
              </div>

              <div className="space-y-1.5">
                <Label>First Due Date (Optional)</Label>
                <NepaliDatePicker
                  value={form.firstDueDate}
                  onChange={(v) => setForm((p) => ({ ...p, firstDueDate: v }))}
                  locale="en"
                  placeholder="Default: +1 month"
                />
              </div>

              {form.loanType === "OVERDRAFT" && (
                <div className="space-y-1.5">
                  <Label htmlFor="sanctionedLimit">Sanctioned Limit (NPR)</Label>
                  <Input
                    id="sanctionedLimit"
                    type="number"
                    step="0.01"
                    min="0"
                    value={form.sanctionedLimit}
                    onChange={(e) =>
                      setForm((p) => ({ ...p, sanctionedLimit: e.target.value }))
                    }
                  />
                </div>
              )}

              {form.disbursementMode === "OPENING_BALANCE" && (
                <>
                  <div className="space-y-1.5">
                    <Label htmlFor="outstandingPrincipal">Current Outstanding Principal</Label>
                    <Input
                      id="outstandingPrincipal"
                      type="number"
                      step="0.01"
                      min="0"
                      value={form.outstandingPrincipal}
                      onChange={(e) =>
                        setForm((p) => ({ ...p, outstandingPrincipal: e.target.value }))
                      }
                      placeholder="Defaults to principal"
                    />
                  </div>
                  <div className="space-y-1.5">
                    <Label htmlFor="instalmentsPaidOpening">Instalments Already Paid</Label>
                    <Input
                      id="instalmentsPaidOpening"
                      type="number"
                      min="0"
                      value={form.instalmentsPaidOpening}
                      onChange={(e) =>
                        setForm((p) => ({ ...p, instalmentsPaidOpening: e.target.value }))
                      }
                    />
                  </div>
                </>
              )}

              {form.disbursementMode === "STRAIGHT_TO_SUPPLIER" && (
                <div className="space-y-1.5">
                  <Label htmlFor="linkedPurchaseBillId">
                    Linked Purchase Bill ID (Optional)
                  </Label>
                  <Input
                    id="linkedPurchaseBillId"
                    type="number"
                    min="1"
                    value={form.linkedPurchaseBillId}
                    onChange={(e) =>
                      setForm((p) => ({ ...p, linkedPurchaseBillId: e.target.value }))
                    }
                    placeholder="Purchase invoice ID to settle"
                  />
                </div>
              )}

              {form.disbursementMode === "BANK_CASH" && (
                <div className="space-y-1.5">
                  <Label htmlFor="bankAccountId">Deposit Bank / Cash Account</Label>
                  <Select
                    value={form.bankAccountId || "AUTO"}
                    onValueChange={(v) =>
                      setForm((p) => ({ ...p, bankAccountId: v === "AUTO" ? "" : v }))
                    }
                  >
                    <SelectTrigger id="bankAccountId">
                      <SelectValue placeholder="Default Company Bank Account" />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="AUTO">Default Bank Account</SelectItem>
                      {bankOrCashAccounts.map((acc) => (
                        <SelectItem key={acc.id} value={String(acc.id)}>
                          {acc.code} - {acc.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
              )}

              <div className="space-y-1.5">
                <Label htmlFor="ledgerAccountId">Loan Liability Account (Optional)</Label>
                <Select
                  value={form.ledgerAccountId || "AUTO"}
                  onValueChange={(v) =>
                    setForm((p) => ({ ...p, ledgerAccountId: v === "AUTO" ? "" : v }))
                  }
                >
                  <SelectTrigger id="ledgerAccountId">
                    <SelectValue placeholder="Auto-resolve Borrowing Account" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="AUTO">Auto-resolve Borrowing Account</SelectItem>
                    {liabilityAccounts.map((acc) => (
                      <SelectItem key={acc.id} value={String(acc.id)}>
                        {acc.code} - {acc.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>

            {/* Live Rate & EMI Preview Box */}
            <div className="rounded-lg border bg-muted/40 p-3.5 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div className="space-y-0.5">
                <div className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
                  <Percent className="h-3.5 w-3.5" />
                  Effective Rate &amp; Live EMI Preview
                </div>
                <div className="text-sm font-mono font-semibold">
                  {totalAnnualRate.toFixed(4)}% p.a. ({parsedBaseRate.toFixed(2)}% +{" "}
                  {parsedPremiumRate.toFixed(2)}%)
                </div>
                <div className="text-lg font-mono font-bold text-primary">
                  {form.loanType === "OVERDRAFT"
                    ? "Revolving Overdraft (No fixed EMI)"
                    : `Estimated EMI: ${formatMoney(computedEmiPreview, "NPR")}/mo`}
                </div>
              </div>

              <div className="w-full sm:w-44 space-y-1">
                <Label htmlFor="emiOverride" className="text-xs">
                  Bank Letter EMI Override
                </Label>
                <Input
                  id="emiOverride"
                  type="number"
                  step="0.01"
                  min="0"
                  placeholder={computedEmiPreview.toFixed(2)}
                  value={form.emiOverride}
                  onChange={(e) =>
                    setForm((p) => ({ ...p, emiOverride: e.target.value }))
                  }
                />
              </div>
            </div>

            {/* TDS Auto-Toggle Section */}
            <div className="rounded-lg border p-3.5 space-y-3">
              <div className="flex items-start justify-between gap-4">
                <div className="flex items-start gap-2.5">
                  <Checkbox
                    id="withholdTdsOnInterest"
                    checked={form.withholdTdsOnInterest}
                    onCheckedChange={(checked) => {
                      const enabled = Boolean(checked);
                      setForm((p) => ({
                        ...p,
                        withholdTdsOnInterest: enabled,
                        tdsRate: enabled ? (Number(p.tdsRate) > 0 ? p.tdsRate : "15") : "0",
                      }));
                    }}
                  />
                  <div className="space-y-0.5">
                    <Label htmlFor="withholdTdsOnInterest" className="cursor-pointer font-medium">
                      Withhold TDS on Interest Payments
                    </Label>
                    <p className="text-xs text-muted-foreground">
                      {form.lenderType === "BANK" || form.lenderType === "BFI"
                        ? "Exempt (0%) by default for Nepal Bank / BFI lenders under Income Tax Act §88(4)(b)."
                        : "15% TDS required by default for Person / Company / Owner lenders under §88(1)."}
                    </p>
                  </div>
                </div>

                {form.withholdTdsOnInterest && (
                  <div className="w-24 shrink-0 space-y-1">
                    <Label htmlFor="tdsRate" className="text-xs">
                      TDS %
                    </Label>
                    <Input
                      id="tdsRate"
                      type="number"
                      step="0.01"
                      min="0"
                      max="100"
                      value={form.tdsRate}
                      onChange={(e) => setForm((p) => ({ ...p, tdsRate: e.target.value }))}
                    />
                  </div>
                )}
              </div>
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="lenderPan">Lender PAN (Optional)</Label>
                <Input
                  id="lenderPan"
                  value={form.lenderPan}
                  onChange={(e) => setForm((p) => ({ ...p, lenderPan: e.target.value }))}
                />
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="processingFee">Processing Fee (NPR)</Label>
                <Input
                  id="processingFee"
                  type="number"
                  step="0.01"
                  min="0"
                  value={form.processingFee}
                  onChange={(e) =>
                    setForm((p) => ({ ...p, processingFee: e.target.value }))
                  }
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="notes">Notes (Optional)</Label>
              <Input
                id="notes"
                value={form.notes}
                onChange={(e) => setForm((p) => ({ ...p, notes: e.target.value }))}
                placeholder="Sanction letter reference or collateral notes"
              />
            </div>

            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setCreateOpen(false)}
                disabled={creating}
              >
                Cancel
              </Button>
              <Button type="submit" disabled={creating}>
                {creating ? "Creating..." : "Create loan"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
