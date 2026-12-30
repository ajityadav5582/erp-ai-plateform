"use client";

import * as React from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import {
  ArrowLeft,
  CalendarClock,
  CheckCircle2,
  CreditCard,
  FileSpreadsheet,
  FileText,
  History,
  Landmark,
  Pencil,
  Percent,
  PlusCircle,
  Printer,
  RotateCcw,
  ShieldCheck,
  TrendingUp,
  Wallet,
} from "lucide-react";
import { toast } from "sonner";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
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
import { Textarea } from "@/components/ui/textarea";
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
import {
  Tooltip,
  TooltipContent,
  TooltipProvider,
  TooltipTrigger,
} from "@/components/ui/tooltip";
import { useSelectedCompany } from "@/config/company-context";
import { formatDate, formatMoney } from "@/lib/format";
import { todayISO } from "@/lib/nepali-date";
import { useGetCompanyFiscalYearsQuery } from "@/services/company.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useGetAccountsQuery } from "@/services/finance.service";
import {
  DISBURSEMENT_MODE_LABELS,
  LENDER_TYPE_LABELS,
  LOAN_PAYMENT_TYPE_LABELS,
  LOAN_TYPE_LABELS,
  exportLoanStatementExcel,
  previewLoanEmi,
  useCancelLoanPaymentMutation,
  useChangeLoanRateMutation,
  useCloseLoanMutation,
  useGetLoanDetailQuery,
  useGetLoanStatementQuery,
  useRecordLoanPaymentMutation,
  useUpdateLoanMutation,
  type LoanPaymentItem,
  type LoanPaymentType,
} from "@/services/loan.service";

export default function LoanDetailPage() {
  const params = useParams<{ id: string }>();
  const loanId = Number(params?.id);
  const validId = Number.isFinite(loanId) && loanId > 0;

  const [activeTab, setActiveTab] = React.useState("schedule");
  const [statementFiscalYearId, setStatementFiscalYearId] = React.useState<
    number | undefined
  >(undefined);

  const selectedCompany = useSelectedCompany();
  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(
    selectedCompany?.id ?? 0,
    { skip: !selectedCompany?.id }
  );

  const { data, isLoading, isError, error, refetch } = useGetLoanDetailQuery(loanId, {
    skip: !validId,
  });

  const { data: statement, isLoading: statementLoading } = useGetLoanStatementQuery(
    { loanId, fiscalYearId: statementFiscalYearId },
    { skip: !validId || activeTab !== "statement" }
  );

  const { data: accounts } = useGetAccountsQuery();

  const [recordPayment, { isLoading: recordingPayment }] = useRecordLoanPaymentMutation();
  const [cancelPayment, { isLoading: cancellingPayment }] = useCancelLoanPaymentMutation();
  const [changeRate, { isLoading: changingRate }] = useChangeLoanRateMutation();
  const [closeLoan, { isLoading: closingLoan }] = useCloseLoanMutation();
  const [updateLoan, { isLoading: updatingLoan }] = useUpdateLoanMutation();

  // Payment Dialog State
  const [paymentModalOpen, setPaymentModalOpen] = React.useState(false);
  const [paymentType, setPaymentType] = React.useState<LoanPaymentType>("INSTALMENT");
  const [paymentDate, setPaymentDate] = React.useState<string>(() => todayISO());
  const [principalAmount, setPrincipalAmount] = React.useState("0");
  const [interestAmount, setInterestAmount] = React.useState("0");
  const [penalCharges, setPenalCharges] = React.useState("0");
  const [bankAccountId, setBankAccountId] = React.useState("");
  const [bankReference, setBankReference] = React.useState("");

  // Cancel Payment Dialog State
  const [cancelTarget, setCancelTarget] = React.useState<LoanPaymentItem | null>(null);
  const [cancelReason, setCancelReason] = React.useState("");

  // Change Rate Dialog State
  const [rateModalOpen, setRateModalOpen] = React.useState(false);
  const [effectiveDate, setEffectiveDate] = React.useState<string>(() => todayISO());
  const [newBaseRate, setNewBaseRate] = React.useState("0");
  const [newPremiumRate, setNewPremiumRate] = React.useState("0");
  const [rateReason, setRateReason] = React.useState("");

  // Edit Loan Dialog State
  const [editModalOpen, setEditModalOpen] = React.useState(false);
  const [editLenderName, setEditLenderName] = React.useState("");
  const [editLenderPan, setEditLenderPan] = React.useState("");
  const [editSanctionedLimit, setEditSanctionedLimit] = React.useState("");
  const [editNotes, setEditNotes] = React.useState("");
  const [editFirstDueDate, setEditFirstDueDate] = React.useState("");
  const [editTenureMonths, setEditTenureMonths] = React.useState("0");
  const [editWithholdTds, setEditWithholdTds] = React.useState(false);
  const [editTdsRate, setEditTdsRate] = React.useState("0");

  const bankOrCashAccounts = React.useMemo(
    () => (accounts ?? []).filter((a) => Boolean(a.isBankOrCash) && a.isActive),
    [accounts]
  );

  if (!validId) {
    return (
      <div className="p-6 space-y-4">
        <p className="text-sm text-destructive">Invalid loan ID.</p>
        <Link href="/finance/loans">
          <Button variant="outline" size="sm">
            <ArrowLeft className="mr-1.5 h-4 w-4" />
            Back to Loans
          </Button>
        </Link>
      </div>
    );
  }

  if (isLoading) {
    return (
      <div className="p-6 text-sm text-muted-foreground">
        Loading loan details and repayment schedule...
      </div>
    );
  }

  if (isError || !data) {
    return (
      <div className="p-6 space-y-4">
        <Card className="border-destructive/50 bg-destructive/5 p-4">
          <p className="text-sm text-destructive">
            {getApiErrorMessage(error, "Unable to load loan details")}
          </p>
        </Card>
        <div className="flex items-center gap-2">
          <Link href="/finance/loans">
            <Button variant="outline" size="sm">
              <ArrowLeft className="mr-1.5 h-4 w-4" />
              Back to Loans
            </Button>
          </Link>
          <Button size="sm" onClick={() => void refetch()}>
            Retry
          </Button>
        </div>
      </div>
    );
  }

  const { loan, schedule, rateHistory, payments = [] } = data;
  const isActive = loan.status === "ACTIVE";
  const canClose = isActive && Number(loan.outstandingPrincipal) === 0;
  const postedPaymentsCount = payments.filter((p) => p.status === "POSTED").length;
  const financialTermsEditable = postedPaymentsCount === 0;

  const openPaymentModal = (type: LoanPaymentType) => {
    setPaymentType(type);
    setPaymentDate(todayISO());
    setPenalCharges("0");
    setBankReference("");
    setBankAccountId("");

    if (type === "INSTALMENT") {
      const nextLine = schedule.find((s) => s.overdue) ?? schedule[0];
      if (nextLine) {
        setPrincipalAmount(nextLine.principal.toFixed(2));
        setInterestAmount(nextLine.interest.toFixed(2));
      } else {
        setPrincipalAmount(loan.outstandingPrincipal.toFixed(2));
        setInterestAmount("0");
      }
    } else if (type === "EXTRA_REPAYMENT") {
      setPrincipalAmount("0");
      setInterestAmount("0");
    } else {
      setPrincipalAmount("0");
      const monthlyApprox =
        Math.round(((loan.outstandingPrincipal * loan.annualInterestRate) / 1200) * 100) /
        100;
      setInterestAmount(monthlyApprox > 0 ? monthlyApprox.toFixed(2) : "0");
    }

    setPaymentModalOpen(true);
  };

  const openChangeRateModal = () => {
    setEffectiveDate(todayISO());
    setNewBaseRate(loan.baseRate.toFixed(4));
    setNewPremiumRate(loan.premiumRate.toFixed(4));
    setRateReason("");
    setRateModalOpen(true);
  };

  const openEditModal = () => {
    setEditLenderName(loan.lenderName ?? "");
    setEditLenderPan(loan.lenderPan ?? "");
    setEditSanctionedLimit(
      loan.sanctionedLimit != null ? String(loan.sanctionedLimit) : ""
    );
    setEditNotes(loan.notes ?? "");
    setEditFirstDueDate(loan.firstDueDate ?? "");
    setEditTenureMonths(String(loan.tenureMonths ?? 0));
    setEditWithholdTds(Boolean(loan.withholdTdsOnInterest));
    setEditTdsRate(String(loan.tdsRate ?? 0));
    setEditModalOpen(true);
  };

  const parsedPrincipalPay = Number(principalAmount) || 0;
  const parsedInterestPay = Number(interestAmount) || 0;
  const parsedPenalPay = Number(penalCharges) || 0;
  const previewTds =
    loan.withholdTdsOnInterest && parsedInterestPay > 0 && loan.tdsRate > 0
      ? Math.round(((parsedInterestPay * loan.tdsRate) / 100) * 100) / 100
      : 0;
  const previewNetPayout =
    paymentType === "INTEREST_ADDED"
      ? 0
      : Math.max(
          0,
          Math.round(
            (parsedPrincipalPay + parsedInterestPay + parsedPenalPay - previewTds) * 100
          ) / 100
        );

  const parsedNewBase = Number(newBaseRate) || 0;
  const parsedNewPremium = Number(newPremiumRate) || 0;
  const previewNewAnnualRate = Math.max(0, parsedNewBase + parsedNewPremium);
  const previewNewEmi = previewLoanEmi(
    loan.loanType,
    loan.outstandingPrincipal,
    previewNewAnnualRate,
    loan.remainingInstalments
  );

  const handlePaymentSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await recordPayment({
        loanId: loan.id,
        body: {
          paymentType,
          paymentDate,
          principalAmount: paymentType === "INTEREST_ADDED" ? 0 : parsedPrincipalPay,
          interestAmount: parsedInterestPay,
          penalCharges: paymentType === "INTEREST_ADDED" ? 0 : parsedPenalPay,
          bankAccountId: bankAccountId ? Number(bankAccountId) : undefined,
          bankReference: bankReference.trim() || undefined,
        },
      }).unwrap();
      toast.success("Loan payment recorded");
      setPaymentModalOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to record payment"));
    }
  };

  const handleConfirmCancelPayment = async () => {
    if (!cancelTarget) return;
    try {
      await cancelPayment({
        loanId: loan.id,
        paymentId: cancelTarget.id,
        reason: cancelReason.trim() || undefined,
      }).unwrap();
      toast.success(`Payment ${cancelTarget.paymentNumber} cancelled`);
      setCancelTarget(null);
      setCancelReason("");
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to cancel payment"));
    }
  };

  const handleRateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await changeRate({
        loanId: loan.id,
        body: {
          effectiveDate,
          baseRate: parsedNewBase,
          premiumRate: parsedNewPremium,
          annualInterestRate: Math.round(previewNewAnnualRate * 10000) / 10000,
          reason: rateReason.trim() || undefined,
        },
      }).unwrap();
      toast.success("Interest rate updated and EMI recalculated");
      setRateModalOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to update interest rate"));
    }
  };

  const handleCloseLoan = async () => {
    try {
      await closeLoan(loan.id).unwrap();
      toast.success(`Loan ${loan.loanNumber} marked as CLOSED`);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to close loan"));
    }
  };

  const handleEditSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editLenderName.trim()) {
      toast.error("Lender name is required");
      return;
    }
    const parsedSanctionedLimit =
      loan.loanType === "OVERDRAFT" && editSanctionedLimit.trim() !== ""
        ? Number(editSanctionedLimit)
        : undefined;
    const parsedTenure = Number(editTenureMonths);
    const parsedTdsRate = editWithholdTds ? Number(editTdsRate) || 0 : 0;

    try {
      await updateLoan({
        loanId: loan.id,
        body: {
          lenderName: editLenderName.trim(),
          lenderPan: editLenderPan.trim() || undefined,
          notes: editNotes.trim() || undefined,
          sanctionedLimit: parsedSanctionedLimit,
          ...(financialTermsEditable
            ? {
                firstDueDate: editFirstDueDate.trim() || undefined,
                tenureMonths: Number.isFinite(parsedTenure) ? parsedTenure : loan.tenureMonths,
                withholdTdsOnInterest: editWithholdTds,
                tdsRate: parsedTdsRate,
              }
            : {}),
        },
      }).unwrap();
      toast.success("Loan updated successfully");
      setEditModalOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to update loan"));
    }
  };

  return (
    <TooltipProvider>
      <div className="space-y-6 p-4 sm:p-6">
        {/* Header & Actions */}
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div className="space-y-1">
            <div className="flex items-center gap-2 print:hidden">
              <Link href="/finance/loans">
                <Button variant="ghost" size="sm" className="-ml-2">
                  <ArrowLeft className="mr-1 h-4 w-4" />
                  Loans
                </Button>
              </Link>
              <Badge variant={isActive ? "default" : "secondary"}>{loan.status}</Badge>
              {loan.overdue && <Badge variant="destructive">Overdue</Badge>}
            </div>
            <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">
              <span className="font-mono">{loan.loanNumber}</span> · {loan.lenderName}
            </h1>
            <p className="text-sm text-muted-foreground">
              {LENDER_TYPE_LABELS[loan.lenderType]} · {LOAN_TYPE_LABELS[loan.loanType]} ·{" "}
              {DISBURSEMENT_MODE_LABELS[loan.disbursementMode]} · Disbursed{" "}
              {formatDate(loan.disbursementDate)}
            </p>
          </div>

          {isActive && (
            <div className="flex flex-wrap items-center gap-2 print:hidden">
              {loan.loanType !== "OVERDRAFT" && (
                <Button size="sm" onClick={() => openPaymentModal("INSTALMENT")}>
                  <CreditCard className="mr-1.5 h-4 w-4" />
                  Record instalment
                </Button>
              )}
              <Button
                size="sm"
                variant="outline"
                onClick={() => openPaymentModal("EXTRA_REPAYMENT")}
              >
                <PlusCircle className="mr-1.5 h-4 w-4" />
                Extra repayment
              </Button>
              {loan.loanType === "OVERDRAFT" && (
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => openPaymentModal("INTEREST_ADDED")}
                >
                  <TrendingUp className="mr-1.5 h-4 w-4" />
                  Interest added
                </Button>
              )}
              <Button size="sm" variant="outline" onClick={openChangeRateModal}>
                <Percent className="mr-1.5 h-4 w-4" />
                Change rate
              </Button>
              <Button size="sm" variant="outline" onClick={openEditModal}>
                <Pencil className="mr-1.5 h-4 w-4" />
                Edit
              </Button>
              <Tooltip>
                <TooltipTrigger asChild>
                  <span>
                    <Button
                      size="sm"
                      variant={canClose ? "default" : "secondary"}
                      disabled={!canClose || closingLoan}
                      onClick={handleCloseLoan}
                    >
                      <CheckCircle2 className="mr-1.5 h-4 w-4" />
                      {closingLoan ? "Closing..." : "Mark as closed"}
                    </Button>
                  </span>
                </TooltipTrigger>
                {!canClose && (
                  <TooltipContent>
                    Outstanding principal must be 0.00 before closing
                  </TooltipContent>
                )}
              </Tooltip>
            </div>
          )}
        </div>

        {/* Summary Cards */}
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Card>
            <CardHeader className="flex flex-row items-center justify-between pb-2">
              <CardTitle className="text-sm font-medium">Outstanding Principal</CardTitle>
              <Wallet className="h-4 w-4 text-muted-foreground" />
            </CardHeader>
            <CardContent>
              <div className="text-2xl font-bold font-mono">
                {formatMoney(loan.outstandingPrincipal, loan.currencyCode)}
              </div>
              <p className="text-xs text-muted-foreground mt-1">
                Original: {formatMoney(loan.principalAmount, loan.currencyCode)}
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between pb-2">
              <CardTitle className="text-sm font-medium">Interest Rate</CardTitle>
              <Percent className="h-4 w-4 text-muted-foreground" />
            </CardHeader>
            <CardContent>
              <div className="text-2xl font-bold font-mono">
                {loan.annualInterestRate.toFixed(2)}% p.a.
              </div>
              <p className="text-xs text-muted-foreground mt-1">
                Base {loan.baseRate.toFixed(2)}% + Spread {loan.premiumRate.toFixed(2)}%
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between pb-2">
              <CardTitle className="text-sm font-medium">Monthly EMI</CardTitle>
              <Landmark className="h-4 w-4 text-muted-foreground" />
            </CardHeader>
            <CardContent>
              <div className="text-2xl font-bold font-mono">
                {loan.loanType === "OVERDRAFT"
                  ? "Revolving"
                  : formatMoney(loan.emiAmount, loan.currencyCode)}
              </div>
              <p className="text-xs text-muted-foreground mt-1">
                {loan.remainingInstalments} of {loan.tenureMonths} instalments remaining
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between pb-2">
              <CardTitle className="text-sm font-medium">TDS &amp; Next Due</CardTitle>
              <ShieldCheck className="h-4 w-4 text-muted-foreground" />
            </CardHeader>
            <CardContent>
              <div className="text-2xl font-bold font-mono">
                {loan.withholdTdsOnInterest ? `${loan.tdsRate}% TDS` : "0% (Exempt)"}
              </div>
              <p className="text-xs text-muted-foreground mt-1">
                Next due: {formatDate(loan.nextDueDate)}
              </p>
            </CardContent>
          </Card>
        </div>

        {/* Tabs: Repayment Schedule | Payments | Statement | Rate History */}
        <Tabs value={activeTab} onValueChange={setActiveTab} className="space-y-4">
          <TabsList className="print:hidden">
            <TabsTrigger value="schedule">
              <CalendarClock className="mr-1.5 h-4 w-4" />
              Repayment Schedule ({schedule.length})
            </TabsTrigger>
            <TabsTrigger value="payments">
              <CreditCard className="mr-1.5 h-4 w-4" />
              Payments ({payments.length})
            </TabsTrigger>
            <TabsTrigger value="statement">
              <FileText className="mr-1.5 h-4 w-4" />
              Statement
            </TabsTrigger>
            <TabsTrigger value="rates">
              <History className="mr-1.5 h-4 w-4" />
              Rate History ({rateHistory.length})
            </TabsTrigger>
          </TabsList>

          {/* Schedule Tab */}
          <TabsContent value="schedule">
            <Card>
              <CardHeader>
                <CardTitle>Repayment Schedule</CardTitle>
                <CardDescription>
                  Dynamically computed remaining amortization schedule with final-period rounding adjustment.
                </CardDescription>
              </CardHeader>
              <CardContent>
                {schedule.length === 0 ? (
                  <p className="text-sm text-muted-foreground py-6 text-center">
                    {loan.loanType === "OVERDRAFT"
                      ? "Overdraft facilities use day-count interest and have no fixed EMI schedule."
                      : "No remaining instalments scheduled."}
                  </p>
                ) : (
                  <div className="overflow-x-auto">
                    <Table>
                      <TableHeader>
                        <TableRow>
                          <TableHead className="w-[70px]">#</TableHead>
                          <TableHead>Due Date</TableHead>
                          <TableHead className="text-right">Opening Balance</TableHead>
                          <TableHead className="text-right">Interest</TableHead>
                          <TableHead className="text-right">Principal</TableHead>
                          <TableHead className="text-right">EMI</TableHead>
                          <TableHead className="text-right">Closing Balance</TableHead>
                          <TableHead>Status</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {schedule.map((row) => (
                          <TableRow
                            key={row.instalmentNo}
                            className={
                              row.overdue
                                ? "bg-destructive/10 hover:bg-destructive/15"
                                : undefined
                            }
                          >
                            <TableCell className="font-mono font-medium">
                              {row.instalmentNo}
                            </TableCell>
                            <TableCell className="whitespace-nowrap">
                              {formatDate(row.dueDate)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.openingBalance, loan.currencyCode)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.interest, loan.currencyCode)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.principal, loan.currencyCode)}
                            </TableCell>
                            <TableCell className="text-right font-mono font-semibold">
                              {formatMoney(row.emi, loan.currencyCode)}
                            </TableCell>
                            <TableCell className="text-right font-mono">
                              {formatMoney(row.closingBalance, loan.currencyCode)}
                            </TableCell>
                            <TableCell>
                              {row.overdue ? (
                                <Badge variant="destructive" className="text-[10px]">
                                  Overdue
                                </Badge>
                              ) : (
                                <Badge variant="outline" className="text-[10px]">
                                  Upcoming
                                </Badge>
                              )}
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </div>
                )}
              </CardContent>
            </Card>
          </TabsContent>

          {/* Payments Tab */}
          <TabsContent value="payments">
            <Card>
              <CardHeader>
                <CardTitle>Loan Payments &amp; Interest Capitalizations</CardTitle>
                <CardDescription>
                  Sequential LP records with TDS withholding and GL voucher references. Cancelled payments retain an audit trail.
                </CardDescription>
              </CardHeader>
              <CardContent>
                {payments.length === 0 ? (
                  <p className="text-sm text-muted-foreground py-6 text-center">
                    No payments recorded for this loan yet.
                  </p>
                ) : (
                  <div className="overflow-x-auto">
                    <Table>
                      <TableHeader>
                        <TableRow>
                          <TableHead>Payment #</TableHead>
                          <TableHead>Date</TableHead>
                          <TableHead>Type</TableHead>
                          <TableHead className="text-right">Principal</TableHead>
                          <TableHead className="text-right">Interest</TableHead>
                          <TableHead className="text-right">Penal</TableHead>
                          <TableHead className="text-right">TDS</TableHead>
                          <TableHead className="text-right">Net Paid</TableHead>
                          <TableHead>Status</TableHead>
                          <TableHead className="text-right">Action</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {payments.map((p) => {
                          const isCancelled = p.status === "CANCELLED";
                          const disableCancel = isCancelled || p.tdsDeposited;
                          return (
                            <TableRow
                              key={p.id}
                              className={isCancelled ? "opacity-60" : undefined}
                            >
                              <TableCell className="font-mono font-semibold">
                                {p.paymentNumber}
                              </TableCell>
                              <TableCell className="whitespace-nowrap">
                                {formatDate(p.paymentDate)}
                              </TableCell>
                              <TableCell className="text-xs">
                                {LOAN_PAYMENT_TYPE_LABELS[p.paymentType]}
                              </TableCell>
                              <TableCell className="text-right font-mono">
                                {formatMoney(p.principalAmount, loan.currencyCode)}
                              </TableCell>
                              <TableCell className="text-right font-mono">
                                {formatMoney(p.interestAmount, loan.currencyCode)}
                              </TableCell>
                              <TableCell className="text-right font-mono">
                                {formatMoney(p.penalCharges, loan.currencyCode)}
                              </TableCell>
                              <TableCell className="text-right font-mono">
                                {formatMoney(p.tdsAmount, loan.currencyCode)}
                              </TableCell>
                              <TableCell className="text-right font-mono font-semibold">
                                {formatMoney(p.netAmountPaid, loan.currencyCode)}
                              </TableCell>
                              <TableCell>
                                <div className="flex items-center gap-1.5">
                                  <Badge
                                    variant={isCancelled ? "secondary" : "default"}
                                    className="text-[10px]"
                                  >
                                    {p.status}
                                  </Badge>
                                  {p.tdsDeposited && (
                                    <Badge variant="outline" className="text-[10px]">
                                      TDS Deposited
                                    </Badge>
                                  )}
                                </div>
                              </TableCell>
                              <TableCell className="text-right">
                                {p.tdsDeposited ? (
                                  <Tooltip>
                                    <TooltipTrigger asChild>
                                      <span className="inline-block">
                                        <Button
                                          variant="ghost"
                                          size="sm"
                                          disabled
                                          className="text-muted-foreground"
                                        >
                                          <RotateCcw className="mr-1 h-3.5 w-3.5" />
                                          Cancel
                                        </Button>
                                      </span>
                                    </TooltipTrigger>
                                    <TooltipContent>
                                      Cannot cancel after TDS has been deposited to IRD
                                    </TooltipContent>
                                  </Tooltip>
                                ) : (
                                  <Button
                                    variant="ghost"
                                    size="sm"
                                    disabled={disableCancel || cancellingPayment}
                                    onClick={() => {
                                      setCancelTarget(p);
                                      setCancelReason("");
                                    }}
                                  >
                                    <RotateCcw className="mr-1 h-3.5 w-3.5" />
                                    Cancel
                                  </Button>
                                )}
                              </TableCell>
                            </TableRow>
                          );
                        })}
                      </TableBody>
                    </Table>
                  </div>
                )}
              </CardContent>
            </Card>
          </TabsContent>

          {/* Statement Tab */}
          <TabsContent value="statement">
            <Card>
              <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <CardTitle>Loan Account Statement</CardTitle>
                  <CardDescription>
                    Chronological disbursement, payment, capitalization, and reversal ledger with running balance.
                  </CardDescription>
                </div>
                <div className="flex flex-wrap items-center gap-2 print:hidden">
                  {fiscalYears.length > 0 && (
                    <Select
                      value={statementFiscalYearId ? String(statementFiscalYearId) : "ALL"}
                      onValueChange={(v) =>
                        setStatementFiscalYearId(v === "ALL" ? undefined : Number(v))
                      }
                    >
                      <SelectTrigger className="h-9 w-[160px] text-xs">
                        <SelectValue placeholder="All Time" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="ALL">All Time</SelectItem>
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
                    onClick={() => window.print()}
                  >
                    <Printer className="mr-1.5 h-4 w-4" />
                    Print
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() =>
                      void exportLoanStatementExcel(
                        loan.id,
                        loan.loanNumber,
                        statementFiscalYearId
                      )
                    }
                  >
                    <FileSpreadsheet className="mr-1.5 h-4 w-4" />
                    Excel
                  </Button>
                </div>
              </CardHeader>
              <CardContent className="space-y-4">
                {statementLoading ? (
                  <p className="text-sm text-muted-foreground py-6 text-center">
                    Loading statement...
                  </p>
                ) : !statement ? (
                  <p className="text-sm text-muted-foreground py-6 text-center">
                    No statement data available.
                  </p>
                ) : (
                  <>
                    <div className="grid grid-cols-2 gap-3 sm:grid-cols-6">
                      <div className="rounded-lg border p-3">
                        <span className="text-xs text-muted-foreground block">Opening</span>
                        <span className="font-mono font-semibold">
                          {formatMoney(statement.openingBalance, loan.currencyCode)}
                        </span>
                      </div>
                      <div className="rounded-lg border p-3">
                        <span className="text-xs text-muted-foreground block">Received</span>
                        <span className="font-mono font-semibold">
                          {formatMoney(statement.totalReceived, loan.currencyCode)}
                        </span>
                      </div>
                      <div className="rounded-lg border p-3">
                        <span className="text-xs text-muted-foreground block">
                          Principal Repaid
                        </span>
                        <span className="font-mono font-semibold">
                          {formatMoney(statement.totalPrincipalRepaid, loan.currencyCode)}
                        </span>
                      </div>
                      <div className="rounded-lg border p-3">
                        <span className="text-xs text-muted-foreground block">Interest</span>
                        <span className="font-mono font-semibold">
                          {formatMoney(statement.totalInterest, loan.currencyCode)}
                        </span>
                      </div>
                      <div className="rounded-lg border p-3">
                        <span className="text-xs text-muted-foreground block">TDS</span>
                        <span className="font-mono font-semibold">
                          {formatMoney(statement.totalTds, loan.currencyCode)}
                        </span>
                      </div>
                      <div className="rounded-lg border p-3 bg-muted/40">
                        <span className="text-xs text-muted-foreground block">Closing</span>
                        <span className="font-mono font-bold text-primary">
                          {formatMoney(statement.closingBalance, loan.currencyCode)}
                        </span>
                      </div>
                    </div>

                    <div className="overflow-x-auto">
                      <Table>
                        <TableHeader>
                          <TableRow>
                            <TableHead>Date</TableHead>
                            <TableHead>Reference</TableHead>
                            <TableHead>Type</TableHead>
                            <TableHead>Description</TableHead>
                            <TableHead className="text-right">Received</TableHead>
                            <TableHead className="text-right">Principal</TableHead>
                            <TableHead className="text-right">Interest</TableHead>
                            <TableHead className="text-right">TDS</TableHead>
                            <TableHead className="text-right">Running Balance</TableHead>
                          </TableRow>
                        </TableHeader>
                        <TableBody>
                          {statement.lines.length === 0 ? (
                            <TableRow>
                              <TableCell
                                colSpan={9}
                                className="text-center text-sm text-muted-foreground py-6"
                              >
                                No transactions in this period.
                              </TableCell>
                            </TableRow>
                          ) : (
                            statement.lines.map((line, idx) => (
                              <TableRow key={`${line.reference}-${idx}`}>
                                <TableCell className="whitespace-nowrap">
                                  {formatDate(line.date)}
                                </TableCell>
                                <TableCell className="font-mono text-xs font-medium">
                                  {line.reference}
                                </TableCell>
                                <TableCell className="text-xs">{line.entryType}</TableCell>
                                <TableCell className="text-xs text-muted-foreground">
                                  {line.description}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {line.receivedAmount !== 0
                                    ? formatMoney(line.receivedAmount)
                                    : "—"}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {line.principalRepaid !== 0
                                    ? formatMoney(line.principalRepaid)
                                    : "—"}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {line.interestAmount !== 0
                                    ? formatMoney(line.interestAmount)
                                    : "—"}
                                </TableCell>
                                <TableCell className="text-right font-mono">
                                  {line.tdsAmount !== 0 ? formatMoney(line.tdsAmount) : "—"}
                                </TableCell>
                                <TableCell className="text-right font-mono font-semibold">
                                  {formatMoney(line.runningBalance, loan.currencyCode)}
                                </TableCell>
                              </TableRow>
                            ))
                          )}
                        </TableBody>
                      </Table>
                    </div>
                  </>
                )}
              </CardContent>
            </Card>
          </TabsContent>

          {/* Rate History Tab */}
          <TabsContent value="rates">
            <Card>
              <CardHeader>
                <CardTitle>Interest Rate History</CardTitle>
                <CardDescription>
                  Audit log of Base Rate + Spread changes and recalculated EMIs.
                </CardDescription>
              </CardHeader>
              <CardContent>
                <div className="overflow-x-auto">
                  <Table>
                    <TableHeader>
                      <TableRow>
                        <TableHead>Effective Date</TableHead>
                        <TableHead className="text-right">Base Rate</TableHead>
                        <TableHead className="text-right">Spread</TableHead>
                        <TableHead className="text-right">Annual Rate</TableHead>
                        <TableHead className="text-right">EMI</TableHead>
                        <TableHead>Reason</TableHead>
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {rateHistory.map((h) => (
                        <TableRow key={h.id}>
                          <TableCell>{formatDate(h.effectiveDate)}</TableCell>
                          <TableCell className="text-right font-mono">
                            {h.baseRate.toFixed(4)}%
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {h.premiumRate.toFixed(4)}%
                          </TableCell>
                          <TableCell className="text-right font-mono font-semibold">
                            {h.annualInterestRate.toFixed(4)}%
                          </TableCell>
                          <TableCell className="text-right font-mono">
                            {h.recalculatedEmi != null
                              ? formatMoney(h.recalculatedEmi, loan.currencyCode)
                              : "—"}
                          </TableCell>
                          <TableCell className="text-sm text-muted-foreground">
                            {h.reason || "—"}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </div>
              </CardContent>
            </Card>
          </TabsContent>
        </Tabs>

        {/* Record Payment / Interest Added Dialog */}
        <Dialog open={paymentModalOpen} onOpenChange={setPaymentModalOpen}>
          <DialogContent className="max-w-lg">
            <DialogHeader>
              <DialogTitle>{LOAN_PAYMENT_TYPE_LABELS[paymentType]}</DialogTitle>
              <DialogDescription>
                {paymentType === "INTEREST_ADDED"
                  ? "Capitalize accrued interest into outstanding loan principal."
                  : "Record repayment against principal, interest, and optional penal charges."}
              </DialogDescription>
            </DialogHeader>

            <form onSubmit={handlePaymentSubmit} className="space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="space-y-1.5">
                  <Label>Payment Date *</Label>
                  <NepaliDatePicker
                    value={paymentDate}
                    onChange={setPaymentDate}
                    locale="en"
                  />
                </div>

                {paymentType !== "INTEREST_ADDED" && (
                  <div className="space-y-1.5">
                    <Label htmlFor="payPrincipal">Principal (NPR)</Label>
                    <Input
                      id="payPrincipal"
                      type="number"
                      step="0.01"
                      min="0"
                      value={principalAmount}
                      onChange={(e) => setPrincipalAmount(e.target.value)}
                    />
                  </div>
                )}

                <div className="space-y-1.5">
                  <Label htmlFor="payInterest">Interest (NPR)</Label>
                  <Input
                    id="payInterest"
                    type="number"
                    step="0.01"
                    min="0"
                    value={interestAmount}
                    onChange={(e) => setInterestAmount(e.target.value)}
                  />
                </div>

                {paymentType !== "INTEREST_ADDED" && (
                  <>
                    <div className="space-y-1.5">
                      <Label htmlFor="payPenal">Penal Charges (NPR)</Label>
                      <Input
                        id="payPenal"
                        type="number"
                        step="0.01"
                        min="0"
                        value={penalCharges}
                        onChange={(e) => setPenalCharges(e.target.value)}
                      />
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="payBankAccount">Bank / Cash Account</Label>
                      <Select
                        value={bankAccountId || "AUTO"}
                        onValueChange={(v) =>
                          setBankAccountId(v === "AUTO" ? "" : v)
                        }
                      >
                        <SelectTrigger id="payBankAccount">
                          <SelectValue placeholder="Default Bank Account" />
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

                    <div className="space-y-1.5">
                      <Label htmlFor="payBankRef">Bank Reference (Optional)</Label>
                      <Input
                        id="payBankRef"
                        value={bankReference}
                        onChange={(e) => setBankReference(e.target.value)}
                        placeholder="Cheque / ConnectIPS ref"
                      />
                    </div>
                  </>
                )}
              </div>

              <div className="rounded-lg border bg-muted/40 p-3.5 space-y-1 text-sm">
                <div className="flex justify-between">
                  <span className="text-muted-foreground">
                    TDS Withheld ({loan.withholdTdsOnInterest ? `${loan.tdsRate}%` : "0%"})
                  </span>
                  <span className="font-mono">
                    {formatMoney(previewTds, loan.currencyCode)}
                  </span>
                </div>
                <div className="flex justify-between font-semibold">
                  <span>
                    {paymentType === "INTEREST_ADDED"
                      ? "Added to Outstanding Principal"
                      : "Net Bank Payout"}
                  </span>
                  <span className="font-mono text-primary">
                    {paymentType === "INTEREST_ADDED"
                      ? formatMoney(
                          Math.max(0, parsedInterestPay - previewTds),
                          loan.currencyCode
                        )
                      : formatMoney(previewNetPayout, loan.currencyCode)}
                  </span>
                </div>
              </div>

              <DialogFooter>
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setPaymentModalOpen(false)}
                  disabled={recordingPayment}
                >
                  Cancel
                </Button>
                <Button type="submit" disabled={recordingPayment}>
                  {recordingPayment ? "Posting..." : "Post payment"}
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>

        {/* Cancel Payment Confirmation Dialog */}
        <Dialog
          open={cancelTarget !== null}
          onOpenChange={(open) => {
            if (!open) setCancelTarget(null);
          }}
        >
          <DialogContent className="max-w-md">
            <DialogHeader>
              <DialogTitle>Cancel Payment {cancelTarget?.paymentNumber}</DialogTitle>
              <DialogDescription>
                This will mark the payment as CANCELLED, restore outstanding principal, and post a reversing journal voucher.
              </DialogDescription>
            </DialogHeader>
            <div className="space-y-2">
              <Label htmlFor="cancelReason">Reason (Optional)</Label>
              <Input
                id="cancelReason"
                value={cancelReason}
                onChange={(e) => setCancelReason(e.target.value)}
                placeholder="e.g., Duplicate entry or bounced cheque"
              />
            </div>
            <DialogFooter>
              <Button
                variant="outline"
                onClick={() => setCancelTarget(null)}
                disabled={cancellingPayment}
              >
                Keep payment
              </Button>
              <Button
                variant="destructive"
                onClick={handleConfirmCancelPayment}
                disabled={cancellingPayment}
              >
                {cancellingPayment ? "Cancelling..." : "Confirm cancel"}
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>

        {/* Change Rate Dialog */}
        <Dialog open={rateModalOpen} onOpenChange={setRateModalOpen}>
          <DialogContent className="max-w-lg">
            <DialogHeader>
              <DialogTitle>Change Interest Rate</DialogTitle>
              <DialogDescription>
                Update Base Rate + Spread and recalculate EMI for the remaining{" "}
                {loan.remainingInstalments} months.
              </DialogDescription>
            </DialogHeader>

            <form onSubmit={handleRateSubmit} className="space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="space-y-1.5 sm:col-span-2">
                  <Label>Effective Date *</Label>
                  <NepaliDatePicker
                    value={effectiveDate}
                    onChange={setEffectiveDate}
                    locale="en"
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="newBaseRate">New Base Rate (%)</Label>
                  <Input
                    id="newBaseRate"
                    type="number"
                    step="0.0001"
                    min="0"
                    value={newBaseRate}
                    onChange={(e) => setNewBaseRate(e.target.value)}
                  />
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="newPremiumRate">New Spread / Premium (%)</Label>
                  <Input
                    id="newPremiumRate"
                    type="number"
                    step="0.0001"
                    min="0"
                    value={newPremiumRate}
                    onChange={(e) => setNewPremiumRate(e.target.value)}
                  />
                </div>
                <div className="space-y-1.5 sm:col-span-2">
                  <Label htmlFor="rateReason">Reason (Optional)</Label>
                  <Input
                    id="rateReason"
                    value={rateReason}
                    onChange={(e) => setRateReason(e.target.value)}
                    placeholder="e.g., Q3 NRB base rate revision"
                  />
                </div>
              </div>

              <div className="rounded-lg border bg-muted/40 p-3.5 space-y-1 text-sm">
                <div className="flex justify-between">
                  <span className="text-muted-foreground">New Annual Rate</span>
                  <span className="font-mono font-semibold">
                    {previewNewAnnualRate.toFixed(4)}% p.a.
                  </span>
                </div>
                <div className="flex justify-between font-semibold">
                  <span>Recalculated Monthly EMI</span>
                  <span className="font-mono text-primary">
                    {loan.loanType === "OVERDRAFT"
                      ? "Revolving"
                      : formatMoney(previewNewEmi, loan.currencyCode)}
                  </span>
                </div>
              </div>

              <DialogFooter>
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setRateModalOpen(false)}
                  disabled={changingRate}
                >
                  Cancel
                </Button>
                <Button type="submit" disabled={changingRate}>
                  {changingRate ? "Updating..." : "Update rate"}
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>

        {/* Edit Loan Dialog */}
        <Dialog open={editModalOpen} onOpenChange={setEditModalOpen}>
          <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto">
            <DialogHeader>
              <DialogTitle>Edit Loan · {loan.loanNumber}</DialogTitle>
              <DialogDescription>
                Update lender metadata or pre-payment terms. Principal, disbursement details, and interest rate remain locked for audit integrity.
              </DialogDescription>
            </DialogHeader>

            <form onSubmit={handleEditSubmit} className="space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="space-y-1.5 sm:col-span-2">
                  <Label htmlFor="editLenderName">Lender Name *</Label>
                  <Input
                    id="editLenderName"
                    value={editLenderName}
                    onChange={(e) => setEditLenderName(e.target.value)}
                    placeholder="e.g., Nabil Bank Ltd."
                    required
                  />
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="editLenderPan">Lender PAN (Optional)</Label>
                  <Input
                    id="editLenderPan"
                    value={editLenderPan}
                    onChange={(e) => setEditLenderPan(e.target.value)}
                    placeholder="9-digit PAN"
                  />
                </div>

                {loan.loanType === "OVERDRAFT" && (
                  <div className="space-y-1.5">
                    <Label htmlFor="editSanctionedLimit">Sanctioned Limit ({loan.currencyCode})</Label>
                    <Input
                      id="editSanctionedLimit"
                      type="number"
                      step="0.01"
                      min="0"
                      value={editSanctionedLimit}
                      onChange={(e) => setEditSanctionedLimit(e.target.value)}
                    />
                  </div>
                )}
              </div>

              {/* Pre-payment financial terms */}
              <div className="rounded-lg border p-3.5 space-y-3 bg-muted/20">
                <div className="space-y-1">
                  <p className="text-sm font-medium">Schedule &amp; TDS Terms</p>
                  {!financialTermsEditable && (
                    <p className="text-xs text-amber-600 dark:text-amber-400">
                      Locked because {postedPaymentsCount} posted payment{postedPaymentsCount === 1 ? "" : "s"} exist. Use{" "}
                      <span className="font-semibold">Change rate</span> to revise interest or{" "}
                      <span className="font-semibold">Cancel payment</span> in the Payments tab first.
                    </p>
                  )}
                </div>

                <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                  {loan.loanType !== "OVERDRAFT" && (
                    <>
                      <div className="space-y-1.5">
                        <Label>First Due Date</Label>
                        <NepaliDatePicker
                          value={editFirstDueDate}
                          onChange={setEditFirstDueDate}
                          locale="en"
                          disabled={!financialTermsEditable}
                        />
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="editTenureMonths">Tenure (Months)</Label>
                        <Input
                          id="editTenureMonths"
                          type="number"
                          min={loan.instalmentsPaidOpening || 1}
                          step="1"
                          value={editTenureMonths}
                          onChange={(e) => setEditTenureMonths(e.target.value)}
                          disabled={!financialTermsEditable}
                        />
                      </div>
                    </>
                  )}

                  <div className="sm:col-span-2 flex items-start justify-between gap-4 pt-1">
                    <div className="flex items-start gap-2.5">
                      <Checkbox
                        id="editWithholdTds"
                        checked={editWithholdTds}
                        disabled={!financialTermsEditable}
                        onCheckedChange={(checked) => {
                          const enabled = Boolean(checked);
                          setEditWithholdTds(enabled);
                          setEditTdsRate((prev) =>
                            enabled ? (Number(prev) > 0 ? prev : "15") : "0"
                          );
                        }}
                      />
                      <div className="space-y-0.5">
                        <Label htmlFor="editWithholdTds" className="cursor-pointer font-medium">
                          Withhold TDS on Interest
                        </Label>
                        <p className="text-xs text-muted-foreground">
                          Recalculates TDS withholding for future payments.
                        </p>
                      </div>
                    </div>

                    {editWithholdTds && (
                      <div className="w-24 shrink-0 space-y-1">
                        <Label htmlFor="editTdsRate" className="text-xs">
                          TDS %
                        </Label>
                        <Input
                          id="editTdsRate"
                          type="number"
                          step="0.01"
                          min="0"
                          value={editTdsRate}
                          onChange={(e) => setEditTdsRate(e.target.value)}
                          disabled={!financialTermsEditable}
                        />
                      </div>
                    )}
                  </div>
                </div>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="editNotes">Notes (Optional)</Label>
                <Textarea
                  id="editNotes"
                  rows={3}
                  value={editNotes}
                  onChange={(e) => setEditNotes(e.target.value)}
                  placeholder="Agreement references, collateral details, or remarks..."
                />
              </div>

              <DialogFooter>
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setEditModalOpen(false)}
                  disabled={updatingLoan}
                >
                  Cancel
                </Button>
                <Button type="submit" disabled={updatingLoan}>
                  {updatingLoan ? "Saving..." : "Save changes"}
                </Button>
              </DialogFooter>
            </form>
          </DialogContent>
        </Dialog>
      </div>
    </TooltipProvider>
  );
}
