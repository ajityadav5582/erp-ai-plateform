"use client";

import * as React from "react";
import {
  AlertTriangle,
  ArrowDownLeft,
  ArrowUpRight,
  Ban,
  Building2,
  CalendarClock,
  CheckCircle2,
  Clock,
  Landmark,
  Plus,
  Printer,
  RotateCcw,
  Search,
  Wallet,
} from "lucide-react";
import { toast } from "sonner";
import { useGetAccountsQuery } from "@/services/finance.service";
import { useGetCustomersQuery } from "@/services/customer.service";
import { useGetSuppliersQuery } from "@/services/supplier.service";
import { openPdcChequePdf, useGetChequeTemplatesQuery } from "@/services/cheque-print.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  useBouncePdcMutation,
  useCancelPdcMutation,
  useClearPdcMutation,
  useCreateStandalonePdcMutation,
  useDepositPdcMutation,
  useGetPdcSummaryQuery,
  useGetPdcsQuery,
  type PdcCheque,
  type PdcDirection,
  type PdcDueFilter,
  type PdcPartyType,
  type PdcStatus,
} from "@/services/pdc.service";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ConsolidatedBranchToggle,
  ReportErrorBanner,
  useReportBranchScope,
} from "@/components/common/branch-scope-status";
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
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { formatMoney } from "@/lib/format";

const DUE_CHIPS: { key: PdcDueFilter; label: string }[] = [
  { key: "ALL", label: "All Dates" },
  { key: "DUE_TODAY", label: "Due Today" },
  { key: "OVERDUE", label: "Overdue" },
  { key: "UPCOMING_7D", label: "Upcoming 7 Days" },
];

export default function PdcRegisterPage() {
  const {
    activeBranchId,
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const canQuery = Boolean(effectiveBranchId || effectiveIncludeAllBranches);

  const [directionTab, setDirectionTab] = React.useState<"ALL" | PdcDirection>("ALL");
  const [statusFilter, setStatusFilter] = React.useState<"ALL" | PdcStatus>("ALL");
  const [dueFilter, setDueFilter] = React.useState<PdcDueFilter>("ALL");
  const [search, setSearch] = React.useState<string>("");
  const [page, setPage] = React.useState<number>(0);

  const [createOpen, setCreateOpen] = React.useState(false);
  const [depositTarget, setDepositTarget] = React.useState<PdcCheque | null>(null);
  const [clearTarget, setClearTarget] = React.useState<PdcCheque | null>(null);
  const [bounceTarget, setBounceTarget] = React.useState<PdcCheque | null>(null);
  const [cancelTarget, setCancelTarget] = React.useState<PdcCheque | null>(null);
  const [printTarget, setPrintTarget] = React.useState<PdcCheque | null>(null);
  const [printTemplateId, setPrintTemplateId] = React.useState<string>("");
  const [printPayee, setPrintPayee] = React.useState<string>("");
  const [printAcPayee, setPrintAcPayee] = React.useState<boolean>(true);
  const [isPrintingCheque, setIsPrintingCheque] = React.useState<boolean>(false);

  const [createForm, setCreateForm] = React.useState<{
    direction: PdcDirection;
    chequeNumber: string;
    chequeDate: string;
    drawerBankName: string;
    bankBranch: string;
    partyType: PdcPartyType;
    partyId: string;
    partyName: string;
    depositAccountId: string;
    amount: string;
    recordDate: string;
    remarks: string;
  }>({
    direction: "RECEIVED",
    chequeNumber: "",
    chequeDate: "",
    drawerBankName: "",
    bankBranch: "",
    partyType: "CUSTOMER",
    partyId: "",
    partyName: "",
    depositAccountId: "",
    amount: "",
    recordDate: "",
    remarks: "",
  });

  const [actionBankId, setActionBankId] = React.useState<string>("");
  const [actionDate, setActionDate] = React.useState<string>("");
  const [actionRemarks, setActionRemarks] = React.useState<string>("");
  const [bounceReason, setBounceReason] = React.useState<string>("");
  const [bounceCharges, setBounceCharges] = React.useState<string>("0");

  const { data: accounts = [] } = useGetAccountsQuery({ activeOnly: true });
  const { data: chequeTemplates = [] } = useGetChequeTemplatesQuery();
  const bankAccounts = React.useMemo(() => {
    const score = (a: (typeof accounts)[number]) => {
      const code = (a.code || "").trim();
      const nameLower = (a.name || "").toLowerCase();
      if (code === "1020") return 0;
      if (!code.startsWith("101") && !nameLower.includes("cash") && (nameLower.includes("bank") || a.classification === "BANK")) {
        return 1;
      }
      if (!code.startsWith("101") && !nameLower.includes("cash")) return 2;
      return 3;
    };
    return accounts
      .filter((a) => Boolean(a.isBankOrCash) && a.isActive)
      .sort((a, b) => score(a) - score(b) || (a.code || "").localeCompare(b.code || ""));
  }, [accounts]);

  const defaultBankAccountId = React.useMemo(
    () => (bankAccounts[0]?.id ? String(bankAccounts[0].id) : ""),
    [bankAccounts]
  );

  const { data: customersPage } = useGetCustomersQuery(
    { page: 0, size: 100 },
    { skip: !createOpen || createForm.partyType !== "CUSTOMER" }
  );
  const { data: suppliersPage } = useGetSuppliersQuery(
    { page: 0, size: 100 },
    { skip: !createOpen || createForm.partyType !== "SUPPLIER" }
  );

  const summaryParams = React.useMemo(
    () => ({
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [effectiveBranchId, effectiveIncludeAllBranches]
  );

  const listParams = React.useMemo(
    () => ({
      direction: directionTab === "ALL" ? undefined : directionTab,
      status: statusFilter === "ALL" ? undefined : statusFilter,
      dueFilter,
      search: search.trim() || undefined,
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
      page,
      size: 20,
    }),
    [
      directionTab,
      statusFilter,
      dueFilter,
      search,
      effectiveBranchId,
      effectiveIncludeAllBranches,
      page,
    ]
  );

  const { data: summary } = useGetPdcSummaryQuery(summaryParams, { skip: !canQuery });
  const {
    data: pdcPage,
    isLoading,
    isFetching,
    isError,
    error,
    refetch,
  } = useGetPdcsQuery(listParams, { skip: !canQuery });

  const [createStandalonePdc, { isLoading: isCreating }] = useCreateStandalonePdcMutation();
  const [depositPdc, { isLoading: isDepositing }] = useDepositPdcMutation();
  const [clearPdc, { isLoading: isClearing }] = useClearPdcMutation();
  const [bouncePdc, { isLoading: isBouncing }] = useBouncePdcMutation();
  const [cancelPdc, { isLoading: isCancelling }] = useCancelPdcMutation();

  const handleOpenCreate = () => {
    setCreateForm({
      direction: "RECEIVED",
      chequeNumber: "",
      chequeDate: "",
      drawerBankName: "",
      bankBranch: "",
      partyType: "CUSTOMER",
      partyId: "",
      partyName: "",
      depositAccountId: defaultBankAccountId,
      amount: "",
      recordDate: "",
      remarks: "",
    });
    setCreateOpen(true);
  };

  const handlePartySelect = (idValue: string) => {
    const numId = Number(idValue);
    if (createForm.partyType === "CUSTOMER") {
      const cust = customersPage?.content.find((c) => c.id === numId);
      setCreateForm((prev) => ({
        ...prev,
        partyId: idValue,
        partyName: cust?.name ?? prev.partyName,
      }));
    } else if (createForm.partyType === "SUPPLIER") {
      const supp = suppliersPage?.content.find((s) => s.id === numId);
      setCreateForm((prev) => ({
        ...prev,
        partyId: idValue,
        partyName: supp?.name ?? prev.partyName,
      }));
    }
  };

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const amountNum = Number(createForm.amount);
    if (!createForm.chequeNumber.trim() || !createForm.chequeDate || !createForm.partyName.trim()) {
      toast.error("Cheque number, cheque date, and party name are required.");
      return;
    }
    if (!Number.isFinite(amountNum) || amountNum <= 0) {
      toast.error("Amount must be greater than zero.");
      return;
    }
    try {
      await createStandalonePdc({
        direction: createForm.direction,
        chequeNumber: createForm.chequeNumber.trim(),
        chequeDate: createForm.chequeDate,
        drawerBankName: createForm.drawerBankName.trim() || undefined,
        bankBranch: createForm.bankBranch.trim() || undefined,
        partyType: createForm.partyType,
        partyId: createForm.partyId ? Number(createForm.partyId) : undefined,
        partyName: createForm.partyName.trim(),
        depositAccountId: createForm.depositAccountId ? Number(createForm.depositAccountId) : undefined,
        amount: amountNum,
        branchId: effectiveBranchId,
        recordDate: createForm.recordDate || undefined,
        remarks: createForm.remarks.trim() || undefined,
      }).unwrap();
      toast.success("Standalone PDC registered and holding JV posted.");
      setCreateOpen(false);
    } catch (err) {
      toast.error("Failed to record PDC", { description: getApiErrorMessage(err) });
    }
  };

  const openDepositModal = (row: PdcCheque) => {
    setActionBankId(row.depositAccountId ? String(row.depositAccountId) : defaultBankAccountId);
    setActionDate("");
    setActionRemarks("");
    setDepositTarget(row);
  };

  const openClearModal = (row: PdcCheque) => {
    setActionBankId(row.depositAccountId ? String(row.depositAccountId) : defaultBankAccountId);
    setActionDate("");
    setActionRemarks("");
    setClearTarget(row);
  };

  const openBounceModal = (row: PdcCheque) => {
    setBounceReason("");
    setBounceCharges("0");
    setActionDate("");
    setBounceTarget(row);
  };

  const openCancelModal = (row: PdcCheque) => {
    setActionRemarks("");
    setActionDate("");
    setCancelTarget(row);
  };

  const openPrintModal = (row: PdcCheque) => {
    const defTpl = chequeTemplates.find((t) => t.isDefault) ?? chequeTemplates[0];
    setPrintTemplateId(defTpl ? String(defTpl.id) : "");
    setPrintPayee(row.payeeName || row.partyName);
    setPrintAcPayee(row.acPayeeOnly ?? true);
    setPrintTarget(row);
  };

  const submitPrintCheque = async () => {
    if (!printTarget) return;
    try {
      setIsPrintingCheque(true);
      await openPdcChequePdf({
        pdcId: printTarget.id,
        templateId: printTemplateId ? Number(printTemplateId) : undefined,
        acPayee: printAcPayee,
        payee: printPayee,
      });
      toast.success(`Cheque ${printTarget.chequeNumber} PDF generated.`);
      setPrintTarget(null);
      refetch();
    } catch (err) {
      toast.error("Failed to print cheque", { description: getApiErrorMessage(err) });
    } finally {
      setIsPrintingCheque(false);
    }
  };

  const submitDeposit = async () => {
    if (!depositTarget) return;
    try {
      await depositPdc({
        id: depositTarget.id,
        data: {
          depositAccountId: actionBankId ? Number(actionBankId) : undefined,
          depositDate: actionDate || undefined,
          remarks: actionRemarks.trim() || undefined,
        },
      }).unwrap();
      toast.success(`Cheque ${depositTarget.chequeNumber} marked as DEPOSITED.`);
      setDepositTarget(null);
    } catch (err) {
      toast.error("Failed to deposit cheque", { description: getApiErrorMessage(err) });
    }
  };

  const submitClear = async () => {
    if (!clearTarget) return;
    try {
      await clearPdc({
        id: clearTarget.id,
        data: {
          depositAccountId: actionBankId ? Number(actionBankId) : undefined,
          clearDate: actionDate || undefined,
          remarks: actionRemarks.trim() || undefined,
        },
      }).unwrap();
      toast.success(`Cheque ${clearTarget.chequeNumber} cleared and GL voucher posted.`);
      setClearTarget(null);
    } catch (err) {
      toast.error("Failed to clear cheque", { description: getApiErrorMessage(err) });
    }
  };

  const submitBounce = async () => {
    if (!bounceTarget || !bounceReason.trim()) {
      toast.error("Bounce reason is required.");
      return;
    }
    const chargesNum = Number(bounceCharges || "0");
    try {
      await bouncePdc({
        id: bounceTarget.id,
        data: {
          bounceReason: bounceReason.trim(),
          bounceCharges: Number.isFinite(chargesNum) && chargesNum >= 0 ? chargesNum : 0,
          bounceDate: actionDate || undefined,
        },
      }).unwrap();
      toast.success(`Cheque ${bounceTarget.chequeNumber} bounced and reversal JV posted.`);
      setBounceTarget(null);
    } catch (err) {
      toast.error("Failed to bounce cheque", { description: getApiErrorMessage(err) });
    }
  };

  const submitCancel = async () => {
    if (!cancelTarget) return;
    try {
      await cancelPdc({
        id: cancelTarget.id,
        data: {
          reason: actionRemarks.trim() || "Cancelled by user",
          cancelDate: actionDate || undefined,
        },
      }).unwrap();
      toast.success(`PDC ${cancelTarget.chequeNumber} cancelled and holding JV reversed.`);
      setCancelTarget(null);
    } catch (err) {
      toast.error("Failed to cancel PDC", { description: getApiErrorMessage(err) });
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <Landmark className="h-7 w-7 text-primary" />
            <h1 className="text-2xl font-bold tracking-tight">
              PDC Register (पछिको मितिको चेक व्यवस्थापन)
            </h1>
            <BranchScopeBadge
              activeBranchId={activeBranchId}
              activeBranchName={activeBranchName}
              isConsolidated={effectiveIncludeAllBranches}
              fallbackLabel="Select Branch"
            />
          </div>
          <p className="text-sm text-muted-foreground mt-1">
            Centralized tracking of Post-Dated Cheques received &amp; issued, maturity alerts, bank deposit/clearance JVs, and bounce reversals.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {isCompanyWideAdmin && (
            <ConsolidatedBranchToggle
              checked={includeAllBranches}
              onCheckedChange={(v) => {
                setIncludeAllBranches(v);
                setPage(0);
              }}
            />
          )}
          <Button variant="outline" size="sm" onClick={() => refetch()} disabled={!canQuery || isFetching}>
            <RotateCcw className={`h-4 w-4 mr-1.5 ${isFetching ? "animate-spin" : ""}`} />
            Refresh
          </Button>
          <Button size="sm" onClick={handleOpenCreate} disabled={!activeBranchId}>
            <Plus className="h-4 w-4 mr-1.5" />
            Record Standalone PDC
          </Button>
        </div>
      </div>

      {!canQuery && (
        <BranchRequiredBanner description="Select an active branch from the header switcher before viewing or managing the PDC Register." />
      )}
      {isError && canQuery && (
        <ReportErrorBanner
          error={error}
          fallbackMessage="Could not load PDC Register entries."
          onRetry={refetch}
        />
      )}

      {summary && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
          <Card className="border-l-4 border-l-amber-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase flex items-center gap-1">
                <Clock className="h-3.5 w-3.5 text-amber-600" /> Due Today
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono">
                {formatMoney(summary.dueTodayAmount)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-muted-foreground">
              {summary.dueTodayCount} cheque(s) maturing today
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-red-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase flex items-center gap-1">
                <AlertTriangle className="h-3.5 w-3.5 text-red-600" /> Overdue
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono text-red-600">
                {formatMoney(summary.overdueAmount)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-muted-foreground">
              {summary.overdueCount} matured cheque(s) pending
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-blue-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase flex items-center gap-1">
                <CalendarClock className="h-3.5 w-3.5 text-blue-600" /> Upcoming 7 Days
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono">
                {formatMoney(summary.upcoming7DaysAmount)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-muted-foreground">
              {summary.upcoming7DaysCount} cheque(s) in next 7 days
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-emerald-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase flex items-center gap-1">
                <ArrowDownLeft className="h-3.5 w-3.5 text-emerald-600" /> Pending Receivable
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono">
                {formatMoney(summary.pendingReceivedAmount)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-muted-foreground">
              {summary.pendingReceivedCount} pending ({summary.depositedCount} deposited)
            </CardContent>
          </Card>

          <Card className="border-l-4 border-l-indigo-500">
            <CardHeader className="pb-2">
              <CardDescription className="text-xs font-semibold uppercase flex items-center gap-1">
                <ArrowUpRight className="h-3.5 w-3.5 text-indigo-600" /> Pending Payable
              </CardDescription>
              <CardTitle className="text-xl font-bold font-mono">
                {formatMoney(summary.pendingIssuedAmount)}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-muted-foreground">
              {summary.pendingIssuedCount} cheque(s) issued
            </CardContent>
          </Card>
        </div>
      )}

      <Card>
        <CardContent className="pt-5 pb-5 space-y-4">
          <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-3">
            <Tabs
              value={directionTab}
              onValueChange={(v) => {
                setDirectionTab(v as "ALL" | PdcDirection);
                setPage(0);
              }}
            >
              <TabsList>
                <TabsTrigger value="ALL">All Cheques</TabsTrigger>
                <TabsTrigger value="RECEIVED">Received (Customer)</TabsTrigger>
                <TabsTrigger value="ISSUED">Issued (Supplier)</TabsTrigger>
              </TabsList>
            </Tabs>

            <div className="flex flex-wrap items-center gap-1.5">
              {DUE_CHIPS.map((chip) => (
                <Button
                  key={chip.key}
                  size="sm"
                  variant={dueFilter === chip.key ? "default" : "outline"}
                  onClick={() => {
                    setDueFilter(chip.key);
                    setPage(0);
                  }}
                >
                  {chip.label}
                </Button>
              ))}
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="relative md:col-span-2">
              <Search className="h-4 w-4 text-muted-foreground absolute left-2.5 top-2.5" />
              <Input
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setPage(0);
                }}
                placeholder="Search by cheque #, party name, or bank name..."
                className="pl-8"
              />
            </div>
            <div>
              <Select
                value={statusFilter}
                onValueChange={(v) => {
                  setStatusFilter(v as "ALL" | PdcStatus);
                  setPage(0);
                }}
              >
                <SelectTrigger>
                  <SelectValue placeholder="Filter status" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="ALL">All Statuses</SelectItem>
                  <SelectItem value="PENDING">PENDING</SelectItem>
                  <SelectItem value="DEPOSITED">DEPOSITED</SelectItem>
                  <SelectItem value="CLEARED">CLEARED</SelectItem>
                  <SelectItem value="BOUNCED">BOUNCED</SelectItem>
                  <SelectItem value="CANCELLED">CANCELLED</SelectItem>
                </SelectContent>
              </Select>
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle className="text-base">Post-Dated Cheques</CardTitle>
          <CardDescription>
            Holding &amp; clearing Journal Vouchers remain synchronized with Customer Receipts, Supplier Payments, and Bank Reconciliation.
          </CardDescription>
        </CardHeader>
        <CardContent>
          {isLoading ? (
            <div className="py-12 text-center text-muted-foreground text-sm">Loading PDC Register...</div>
          ) : !pdcPage || pdcPage.content.length === 0 ? (
            <div className="py-12 text-center text-muted-foreground text-sm">
              No PDC cheques match the current filters.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Cheque # / Bank</TableHead>
                    <TableHead>Cheque Date (BS / AD)</TableHead>
                    <TableHead>Direction</TableHead>
                    <TableHead>Party</TableHead>
                    <TableHead>Source / Vouchers</TableHead>
                    <TableHead className="text-right">Amount</TableHead>
                    <TableHead>Status &amp; Alert</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {pdcPage.content.map((row) => (
                    <TableRow key={row.id}>
                      <TableCell>
                        <div className="font-mono font-semibold text-sm">{row.chequeNumber}</div>
                        <div className="text-xs text-muted-foreground">
                          {row.drawerBankName || "—"}
                          {row.bankBranch ? ` (${row.bankBranch})` : ""}
                        </div>
                        {row.depositAccountName && (
                          <div className="text-[11px] text-blue-700">
                            A/C: {row.depositAccountCode} {row.depositAccountName}
                          </div>
                        )}
                      </TableCell>
                      <TableCell>
                        <div className="font-mono text-xs font-semibold">{row.chequeDateNp} BS</div>
                        <div className="font-mono text-[11px] text-muted-foreground">{row.chequeDate} AD</div>
                      </TableCell>
                      <TableCell>
                        <Badge variant={row.direction === "RECEIVED" ? "secondary" : "outline"}>
                          {row.direction}
                        </Badge>
                      </TableCell>
                      <TableCell>
                        <div className="font-medium text-sm">{row.partyName}</div>
                        <div className="text-xs text-muted-foreground">{row.partyType}</div>
                      </TableCell>
                      <TableCell className="text-xs">
                        <div>{row.sourceType}</div>
                        {row.pdcVoucherNumber && (
                          <div className="font-mono text-[11px] text-muted-foreground">
                            Hold: {row.pdcVoucherNumber}
                          </div>
                        )}
                        {row.clearingVoucherNumber && (
                          <div className="font-mono text-[11px] text-emerald-700">
                            Clear: {row.clearingVoucherNumber}
                          </div>
                        )}
                        {row.bounceVoucherNumber && (
                          <div className="font-mono text-[11px] text-red-700">
                            Rev: {row.bounceVoucherNumber}
                          </div>
                        )}
                      </TableCell>
                      <TableCell className="text-right font-mono font-semibold">
                        <div>{formatMoney(row.amount)}</div>
                        {row.bounceCharges > 0 && (
                          <div className="text-[11px] text-red-600">
                            +{formatMoney(row.bounceCharges)} fee
                          </div>
                        )}
                      </TableCell>
                      <TableCell>
                        <div className="flex flex-col gap-1 items-start">
                          <StatusBadge status={row.status} />
                          <DueAlertBadge alert={row.dueAlertStatus} />
                          {row.bounceReason && (
                            <span className="text-[11px] text-red-600 max-w-[180px] truncate" title={row.bounceReason}>
                              {row.bounceReason}
                            </span>
                          )}
                        </div>
                      </TableCell>
                      <TableCell className="text-right">
                        <div className="flex justify-end flex-wrap gap-1.5">
                          {row.direction === "ISSUED" && row.status !== "CANCELLED" && (
                            <Button size="sm" variant="outline" onClick={() => openPrintModal(row)}>
                              <Printer className="h-3.5 w-3.5 mr-1" />
                              Print Cheque{row.chequePrintedCount > 0 ? ` (${row.chequePrintedCount})` : ""}
                            </Button>
                          )}
                          {row.status === "PENDING" && row.direction === "RECEIVED" && (
                            <Button size="sm" variant="outline" onClick={() => openDepositModal(row)}>
                              <Building2 className="h-3.5 w-3.5 mr-1" />
                              Deposit
                            </Button>
                          )}
                          {(row.status === "PENDING" || row.status === "DEPOSITED") && (
                            <>
                              <Button size="sm" variant="default" onClick={() => openClearModal(row)}>
                                <CheckCircle2 className="h-3.5 w-3.5 mr-1" />
                                Clear
                              </Button>
                              <Button size="sm" variant="destructive" onClick={() => openBounceModal(row)}>
                                <AlertTriangle className="h-3.5 w-3.5 mr-1" />
                                Bounce
                              </Button>
                            </>
                          )}
                          {row.status === "PENDING" && (
                            <Button size="sm" variant="ghost" onClick={() => openCancelModal(row)}>
                              <Ban className="h-3.5 w-3.5 mr-1" />
                              Cancel
                            </Button>
                          )}
                        </div>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          )}

          {pdcPage && pdcPage.totalPages > 1 && (
            <div className="flex items-center justify-between pt-4 text-xs text-muted-foreground">
              <span>
                Page {pdcPage.page + 1} of {pdcPage.totalPages} ({pdcPage.totalElements} entries)
              </span>
              <div className="flex gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={pdcPage.page <= 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={pdcPage.page + 1 >= pdcPage.totalPages}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </Button>
              </div>
            </div>
          )}
        </CardContent>
      </Card>

      <Dialog open={createOpen} onOpenChange={setCreateOpen}>
        <DialogContent className="max-w-xl">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <Wallet className="h-5 w-5" /> Record Standalone PDC
            </DialogTitle>
            <DialogDescription>
              Posts holding GL entry (Dr PDC Receivable 1025 / Cr AR for Received; Dr AP / Cr PDC Payable 2015 for Issued).
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleCreateSubmit} className="space-y-4">
            <div className="grid grid-cols-2 gap-3">
              <div>
                <Label className="text-xs">Direction</Label>
                <Select
                  value={createForm.direction}
                  onValueChange={(v) =>
                    setCreateForm((prev) => ({
                      ...prev,
                      direction: v as PdcDirection,
                      partyType: v === "RECEIVED" ? "CUSTOMER" : "SUPPLIER",
                      partyId: "",
                      partyName: "",
                    }))
                  }
                >
                  <SelectTrigger>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="RECEIVED">RECEIVED (Customer)</SelectItem>
                    <SelectItem value="ISSUED">ISSUED (Supplier)</SelectItem>
                  </SelectContent>
                </Select>
              </div>
              <div>
                <Label className="text-xs">Party Type</Label>
                <Select
                  value={createForm.partyType}
                  onValueChange={(v) =>
                    setCreateForm((prev) => ({
                      ...prev,
                      partyType: v as PdcPartyType,
                      partyId: "",
                      partyName: "",
                    }))
                  }
                >
                  <SelectTrigger>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="CUSTOMER">CUSTOMER</SelectItem>
                    <SelectItem value="SUPPLIER">SUPPLIER</SelectItem>
                    <SelectItem value="OTHER">OTHER</SelectItem>
                  </SelectContent>
                </Select>
              </div>
            </div>

            {createForm.partyType !== "OTHER" && (
              <div>
                <Label className="text-xs">
                  Select {createForm.partyType === "CUSTOMER" ? "Customer" : "Supplier"}
                </Label>
                <Select value={createForm.partyId} onValueChange={handlePartySelect}>
                  <SelectTrigger>
                    <SelectValue placeholder="Choose party (optional if typing custom name)" />
                  </SelectTrigger>
                  <SelectContent>
                    {(createForm.partyType === "CUSTOMER"
                      ? customersPage?.content ?? []
                      : suppliersPage?.content ?? []
                    ).map((p) => (
                      <SelectItem key={p.id} value={String(p.id)}>
                        {p.name} ({p.code})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            )}

            <div className="grid grid-cols-2 gap-3">
              <div>
                <Label className="text-xs">Party Name *</Label>
                <Input
                  value={createForm.partyName}
                  onChange={(e) => setCreateForm((p) => ({ ...p, partyName: e.target.value }))}
                  required
                />
              </div>
              <div>
                <Label className="text-xs">Cheque Number *</Label>
                <Input
                  value={createForm.chequeNumber}
                  onChange={(e) => setCreateForm((p) => ({ ...p, chequeNumber: e.target.value }))}
                  placeholder="e.g. NBL-00412"
                  required
                />
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <Label className="text-xs">Cheque Date (Maturity) *</Label>
                <NepaliDatePicker
                  value={createForm.chequeDate}
                  onChange={(ad) => setCreateForm((p) => ({ ...p, chequeDate: ad }))}
                />
              </div>
              <div>
                <Label className="text-xs">Amount (NPR) *</Label>
                <Input
                  type="number"
                  step="0.01"
                  min="0.01"
                  value={createForm.amount}
                  onChange={(e) => setCreateForm((p) => ({ ...p, amount: e.target.value }))}
                  required
                />
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <Label className="text-xs">Drawer / Issuing Bank Name</Label>
                <Input
                  value={createForm.drawerBankName}
                  onChange={(e) => setCreateForm((p) => ({ ...p, drawerBankName: e.target.value }))}
                  placeholder="e.g. Nabil Bank Ltd."
                />
              </div>
              <div>
                <Label className="text-xs">Deposit / Target Bank Ledger</Label>
                <Select
                  value={createForm.depositAccountId}
                  onValueChange={(v) => setCreateForm((p) => ({ ...p, depositAccountId: v }))}
                >
                  <SelectTrigger>
                    <SelectValue placeholder="Default bank account" />
                  </SelectTrigger>
                  <SelectContent>
                    {bankAccounts.map((acc) => (
                      <SelectItem key={acc.id} value={String(acc.id)}>
                        {acc.code} — {acc.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>

            <div>
              <Label className="text-xs">Remarks</Label>
              <Input
                value={createForm.remarks}
                onChange={(e) => setCreateForm((p) => ({ ...p, remarks: e.target.value }))}
              />
            </div>

            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setCreateOpen(false)}>
                Cancel
              </Button>
              <Button type="submit" disabled={isCreating}>
                {isCreating ? "Saving..." : "Record PDC"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog open={Boolean(depositTarget)} onOpenChange={(o) => !o && setDepositTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Deposit PDC to Bank</DialogTitle>
            <DialogDescription>
              Mark cheque {depositTarget?.chequeNumber} ({formatMoney(depositTarget?.amount ?? 0)}) as DEPOSITED.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4">
            <div>
              <Label className="text-xs">Deposit Bank Account</Label>
              <Select value={actionBankId} onValueChange={setActionBankId}>
                <SelectTrigger>
                  <SelectValue placeholder="Select bank account" />
                </SelectTrigger>
                <SelectContent>
                  {bankAccounts.map((acc) => (
                    <SelectItem key={acc.id} value={String(acc.id)}>
                      {acc.code} — {acc.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label className="text-xs">Deposit Date (defaults to today)</Label>
              <NepaliDatePicker value={actionDate} onChange={(ad) => setActionDate(ad)} />
            </div>
            <div>
              <Label className="text-xs">Remarks / Slip Reference</Label>
              <Input value={actionRemarks} onChange={(e) => setActionRemarks(e.target.value)} />
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setDepositTarget(null)}>Cancel</Button>
            <Button onClick={submitDeposit} disabled={isDepositing}>
              {isDepositing ? "Saving..." : "Confirm Deposit"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={Boolean(clearTarget)} onOpenChange={(o) => !o && setClearTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Clear PDC &amp; Post Bank Voucher</DialogTitle>
            <DialogDescription>
              Posts Bank clearing JV with cheque # {clearTarget?.chequeNumber} as Bank Reconciliation reference.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4">
            <div>
              <Label className="text-xs">Clearing Bank Account</Label>
              <Select value={actionBankId} onValueChange={setActionBankId}>
                <SelectTrigger>
                  <SelectValue placeholder="Select bank account" />
                </SelectTrigger>
                <SelectContent>
                  {bankAccounts.map((acc) => (
                    <SelectItem key={acc.id} value={String(acc.id)}>
                      {acc.code} — {acc.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label className="text-xs">Clearance Date (defaults to today)</Label>
              <NepaliDatePicker value={actionDate} onChange={(ad) => setActionDate(ad)} />
            </div>
            <div>
              <Label className="text-xs">Remarks</Label>
              <Input value={actionRemarks} onChange={(e) => setActionRemarks(e.target.value)} />
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setClearTarget(null)}>Cancel</Button>
            <Button onClick={submitClear} disabled={isClearing}>
              {isClearing ? "Posting..." : "Confirm Clearance"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={Boolean(bounceTarget)} onOpenChange={(o) => !o && setBounceTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Mark PDC as Bounced</DialogTitle>
            <DialogDescription>
              Reverses PDC holding entry for cheque {bounceTarget?.chequeNumber} ({formatMoney(bounceTarget?.amount ?? 0)}).
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4">
            <div>
              <Label className="text-xs">Bounce Reason *</Label>
              <Input
                value={bounceReason}
                onChange={(e) => setBounceReason(e.target.value)}
                placeholder="e.g. Insufficient funds / Signature mismatch"
                required
              />
            </div>
            <div>
              <Label className="text-xs">Bank Bounce Charges (NPR, optional)</Label>
              <Input
                type="number"
                step="0.01"
                min="0"
                value={bounceCharges}
                onChange={(e) => setBounceCharges(e.target.value)}
              />
            </div>
            <div>
              <Label className="text-xs">Bounce Date (defaults to today)</Label>
              <NepaliDatePicker value={actionDate} onChange={(ad) => setActionDate(ad)} />
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setBounceTarget(null)}>Close</Button>
            <Button variant="destructive" onClick={submitBounce} disabled={isBouncing}>
              {isBouncing ? "Reversing..." : "Confirm Bounce"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={Boolean(cancelTarget)} onOpenChange={(o) => !o && setCancelTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Cancel Pending PDC</DialogTitle>
            <DialogDescription>
              Reverses the holding JV for pending cheque {cancelTarget?.chequeNumber}.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4">
            <div>
              <Label className="text-xs">Reason</Label>
              <Input
                value={actionRemarks}
                onChange={(e) => setActionRemarks(e.target.value)}
                placeholder="e.g. Replaced by bank transfer"
              />
            </div>
            <div>
              <Label className="text-xs">Cancel Date (defaults to today)</Label>
              <NepaliDatePicker value={actionDate} onChange={(ad) => setActionDate(ad)} />
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setCancelTarget(null)}>Back</Button>
            <Button variant="destructive" onClick={submitCancel} disabled={isCancelling}>
              {isCancelling ? "Cancelling..." : "Cancel PDC"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={Boolean(printTarget)} onOpenChange={(o) => !o && setPrintTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <Printer className="h-4 w-4" /> Print Issued Cheque ({printTarget?.chequeNumber})
            </DialogTitle>
            <DialogDescription>
              Generates an exact-millimeter PDF cheque leaf for NPR {formatMoney(printTarget?.amount ?? 0)}.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4">
            <div>
              <Label className="text-xs">Bank Cheque Template</Label>
              <Select value={printTemplateId} onValueChange={setPrintTemplateId}>
                <SelectTrigger>
                  <SelectValue placeholder="Select bank template" />
                </SelectTrigger>
                <SelectContent>
                  {chequeTemplates.map((t) => (
                    <SelectItem key={t.id} value={String(t.id)}>
                      {t.bankName} — {t.templateName} {t.isDefault ? "(Default)" : ""}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div>
              <Label className="text-xs">Payee Name on Cheque</Label>
              <Input
                value={printPayee}
                onChange={(e) => setPrintPayee(e.target.value)}
                placeholder="Payee name..."
              />
            </div>
            <label className="flex items-center gap-2 text-sm cursor-pointer select-none">
              <Checkbox
                checked={printAcPayee}
                onCheckedChange={(v) => setPrintAcPayee(Boolean(v))}
              />
              <span>Stamp &ldquo;A/C PAYEE ONLY&rdquo; crossing</span>
            </label>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setPrintTarget(null)}>Close</Button>
            <Button onClick={submitPrintCheque} disabled={isPrintingCheque}>
              <Printer className="h-4 w-4 mr-1.5" />
              {isPrintingCheque ? "Generating PDF..." : "Open Cheque PDF"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}

function StatusBadge({ status }: { status: PdcStatus }) {
  switch (status) {
    case "CLEARED":
      return <Badge className="bg-emerald-600 text-white">CLEARED</Badge>;
    case "DEPOSITED":
      return <Badge className="bg-blue-600 text-white">DEPOSITED</Badge>;
    case "BOUNCED":
      return <Badge variant="destructive">BOUNCED</Badge>;
    case "CANCELLED":
      return <Badge variant="outline">CANCELLED</Badge>;
    default:
      return <Badge variant="secondary">PENDING</Badge>;
  }
}

function DueAlertBadge({ alert }: { alert: string }) {
  switch (alert) {
    case "OVERDUE":
      return (
        <Badge variant="outline" className="border-red-500 text-red-700 bg-red-50 text-[10px]">
          OVERDUE
        </Badge>
      );
    case "DUE_TODAY":
      return (
        <Badge variant="outline" className="border-amber-500 text-amber-700 bg-amber-50 text-[10px]">
          DUE TODAY
        </Badge>
      );
    case "UPCOMING_7D":
      return (
        <Badge variant="outline" className="border-blue-500 text-blue-700 bg-blue-50 text-[10px]">
          DUE IN 7D
        </Badge>
      );
    default:
      return null;
  }
}
