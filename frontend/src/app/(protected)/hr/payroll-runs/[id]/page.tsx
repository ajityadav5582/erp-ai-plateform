"use client";

import * as React from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import {
  ArrowLeft,
  Building2,
  Calculator,
  CheckCircle2,
  FileDown,
  Landmark,
  Send,
} from "lucide-react";
import { toast } from "sonner";
import { ListPageHeader } from "@/components/common/list-page-header";
import { TableEmptyRow, TableSkeletonRows } from "@/components/common/table-state";
import { ReportExportDropdown } from "@/components/reports/report-export-dropdown";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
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
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Switch } from "@/components/ui/switch";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { useHrAccess } from "@/hooks/use-hr-access";
import { formatMoney } from "@/lib/format";
import { BS_MONTH_NAMES_EN, todayISO } from "@/lib/nepali-date";
import { getApiErrorMessage } from "@/services/error-handler";
import { useGetAccountsQuery } from "@/services/finance.service";
import {
  downloadAllPayslipsPdf,
  downloadPayrollBankTransferExcel,
  downloadPayrollEtdsCsv,
  downloadPayrollSalarySheetExcel,
  downloadPayrollSsfExcel,
  downloadSinglePayslipPdf,
  useApprovePayrollRunMutation,
  useCalculatePayrollRunMutation,
  useDisbursePayrollRunMutation,
  useGetPayrollRunItemsQuery,
  useGetPayrollRunQuery,
} from "@/services/hr.service";

const STEPS = [
  { key: "DRAFT", label: "1. Draft" },
  { key: "CALCULATED", label: "2. Calculate & Review" },
  { key: "APPROVED", label: "3. Approved (Accrual JV)" },
  { key: "DISBURSED", label: "4. Disbursed (Released)" },
] as const;

const DEFAULT_ACCT = "__DEFAULT__";

export default function HrPayrollRunDetailPage() {
  const params = useParams();
  const runId = Number(params?.id);
  const { canViewHr, canManageHr, canApprovePayroll } = useHrAccess();

  const { data: run, isLoading: loadingRun } = useGetPayrollRunQuery(runId, {
    skip: !canViewHr || !runId,
  });
  const { data: items = [], isLoading: loadingItems } = useGetPayrollRunItemsQuery(runId, {
    skip: !canViewHr || !runId,
  });
  const { data: accounts = [] } = useGetAccountsQuery(
    { activeOnly: true },
    { skip: !canApprovePayroll }
  );

  const [calculateRun, { isLoading: calculating }] = useCalculatePayrollRunMutation();
  const [approveRun, { isLoading: approving }] = useApprovePayrollRunMutation();
  const [disburseRun, { isLoading: disbursing }] = useDisbursePayrollRunMutation();

  const [heldEmployeeIds, setHeldEmployeeIds] = React.useState<Set<number>>(new Set());
  const [exportingType, setExportingType] = React.useState<string | null>(null);
  const [disburseOpen, setDisburseOpen] = React.useState(false);
  const [disburseForm, setDisburseForm] = React.useState({
    paymentAccountId: DEFAULT_ACCT,
    paymentReference: "",
    paymentMethod: "BANK_TRANSFER",
    disbursementDate: todayISO(),
  });

  React.useEffect(() => {
    const initialHeld = new Set<number>();
    for (const item of items) {
      if (item.paymentStatus === "ON_HOLD") {
        initialHeld.add(item.employeeId);
      }
    }
    setHeldEmployeeIds(initialHeld);
  }, [items]);

  const toggleHold = (employeeId: number, hold: boolean) => {
    setHeldEmployeeIds((prev) => {
      const next = new Set(prev);
      if (hold) {
        next.add(employeeId);
      } else {
        next.delete(employeeId);
      }
      return next;
    });
  };

  const handleCalculate = async () => {
    try {
      await calculateRun({ id: runId }).unwrap();
      toast.success("Payroll calculated successfully");
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const handleApprove = async () => {
    try {
      await approveRun({ id: runId, postingDate: todayISO() }).unwrap();
      toast.success("Payroll approved & accrual JV event published");
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const handleDisburse = async () => {
    try {
      await disburseRun({
        id: runId,
        data: {
          paymentAccountId:
            disburseForm.paymentAccountId !== DEFAULT_ACCT
              ? Number(disburseForm.paymentAccountId)
              : null,
          paymentReference: disburseForm.paymentReference.trim() || null,
          paymentMethod: disburseForm.paymentMethod,
          disbursementDate: disburseForm.disbursementDate,
          holdEmployeeIds: Array.from(heldEmployeeIds),
        },
      }).unwrap();
      toast.success("Disbursement processed");
      setDisburseOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const paymentAccounts = accounts.filter((a) => a.isBankAccount || a.isCashAccount || a.isBankOrCash);
  const stepIndex = run
    ? STEPS.findIndex((s) => s.key === run.status)
    : 0;
  const hasUnreleasedItems = items.some((i) => i.paymentStatus !== "PAID");
  const exportsDisabled =
    !run || run.status === "DRAFT" || run.status === "CANCELLED" || items.length === 0 || exportingType !== null;

  const runExport = async (key: string, fn: () => Promise<void>) => {
    setExportingType(key);
    try {
      await fn();
    } finally {
      setExportingType(null);
    }
  };

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <div className="flex items-center gap-2">
        <Button variant="ghost" size="sm" asChild>
          <Link href="/hr/payroll-runs">
            <ArrowLeft className="mr-1.5 h-4 w-4" />
            All Payroll Runs
          </Link>
        </Button>
      </div>

      <ListPageHeader
        title={run ? `Payroll Run ${run.runNumber}` : "Payroll Run"}
        description={
          run
            ? `${BS_MONTH_NAMES_EN[run.bsMonth]} ${run.bsYear} BS · Status: ${run.status}`
            : "Loading payroll run..."
        }
        actions={
          run ? (
            <div className="flex flex-wrap gap-2">
              <ReportExportDropdown
                label="Exports"
                disabled={exportsDisabled}
                isExportingPdf={exportingType === "payslips-pdf"}
                isExportingExcel={exportingType !== null && exportingType !== "payslips-pdf"}
                onExportPdf={() =>
                  runExport("payslips-pdf", () => downloadAllPayslipsPdf(run.id, run.runNumber))
                }
                onExportExcel={() =>
                  runExport("salary-sheet", () =>
                    downloadPayrollSalarySheetExcel(run.id, run.runNumber)
                  )
                }
                onExportCsv={() =>
                  runExport("etds", () => downloadPayrollEtdsCsv(run.id, run.runNumber))
                }
                extraItems={[
                  {
                    key: "ssf",
                    label: "SSF Upload Sheet (.xlsx)",
                    description: "31% SSF contribution table",
                    icon: <Building2 className="size-4 text-indigo-600 dark:text-indigo-400" />,
                    onClick: () =>
                      runExport("ssf", () => downloadPayrollSsfExcel(run.id, run.runNumber)),
                  },
                  {
                    key: "bank-transfer",
                    label: "Bank Bulk Transfer (.xlsx)",
                    description: "Excludes ON_HOLD employees",
                    icon: <Landmark className="size-4 text-amber-600 dark:text-amber-400" />,
                    onClick: () =>
                      runExport("bank", () =>
                        downloadPayrollBankTransferExcel(run.id, run.runNumber)
                      ),
                  },
                ]}
              />
              {canManageHr && (run.status === "DRAFT" || run.status === "CALCULATED") && (
                <Button variant="outline" onClick={handleCalculate} disabled={calculating}>
                  <Calculator className="mr-2 h-4 w-4" />
                  {calculating
                    ? "Calculating…"
                    : run.status === "CALCULATED"
                      ? "Recalculate"
                      : "Calculate Payroll"}
                </Button>
              )}
              {canApprovePayroll && run.status === "CALCULATED" && (
                <Button onClick={handleApprove} disabled={approving}>
                  <CheckCircle2 className="mr-2 h-4 w-4" />
                  {approving ? "Approving…" : "Approve & Post Accrual"}
                </Button>
              )}
              {canApprovePayroll &&
                (run.status === "APPROVED" || (run.status === "DISBURSED" && hasUnreleasedItems)) && (
                  <Button onClick={() => setDisburseOpen(true)}>
                    <Send className="mr-2 h-4 w-4" />
                    Disburse Salaries
                  </Button>
                )}
            </div>
          ) : null
        }
      />

      <Card>
        <CardContent className="pt-6">
          <div className="grid gap-2 sm:grid-cols-4">
            {STEPS.map((step, idx) => {
              const active = idx <= (stepIndex >= 0 ? stepIndex : 0);
              return (
                <div
                  key={step.key}
                  className={`rounded-lg border px-3 py-2 text-xs font-medium ${
                    active
                      ? "border-primary bg-primary/10 text-primary"
                      : "border-border text-muted-foreground"
                  }`}
                >
                  {step.label}
                </div>
              );
            })}
          </div>
        </CardContent>
      </Card>

      {run && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
          <Card>
            <CardHeader className="pb-2">
              <CardDescription>Total Gross</CardDescription>
              <CardTitle className="text-xl">{formatMoney(run.totalGross, "NPR")}</CardTitle>
            </CardHeader>
          </Card>
          <Card>
            <CardHeader className="pb-2">
              <CardDescription>Total Deductions</CardDescription>
              <CardTitle className="text-xl">{formatMoney(run.totalDeductions, "NPR")}</CardTitle>
            </CardHeader>
          </Card>
          <Card>
            <CardHeader className="pb-2">
              <CardDescription>Employer SSF</CardDescription>
              <CardTitle className="text-xl">{formatMoney(run.totalEmployerSsf, "NPR")}</CardTitle>
            </CardHeader>
          </Card>
          <Card>
            <CardHeader className="pb-2">
              <CardDescription>TDS + SST</CardDescription>
              <CardTitle className="text-xl">{formatMoney(run.totalTds, "NPR")}</CardTitle>
            </CardHeader>
          </Card>
          <Card>
            <CardHeader className="pb-2">
              <CardDescription>Total Net Pay</CardDescription>
              <CardTitle className="text-xl">{formatMoney(run.totalNet, "NPR")}</CardTitle>
            </CardHeader>
            <CardContent className="text-xs text-muted-foreground">
              {run.accrualJvRef && <div>Accrual Ref: {run.accrualJvRef}</div>}
              {run.disbursementJvRef && <div>Disb Ref: {run.disbursementJvRef}</div>}
            </CardContent>
          </Card>
        </div>
      )}

      <Card>
        <CardHeader>
          <CardTitle>Employee Payroll Breakdown</CardTitle>
          <CardDescription>
            Review calculated statutory deductions, EMI recoveries, and toggle Hold before disbursing.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Employee</TableHead>
                <TableHead className="text-right">Gross</TableHead>
                <TableHead className="text-right">OT / Leave</TableHead>
                <TableHead className="text-right">SSF (Emp/Er)</TableHead>
                <TableHead className="text-right">EPF</TableHead>
                <TableHead className="text-right">TDS + SST</TableHead>
                <TableHead className="text-right">Loan EMI</TableHead>
                <TableHead className="text-right">Net Pay</TableHead>
                <TableHead>Payment Status</TableHead>
                <TableHead className="text-right">Hold Release</TableHead>
                <TableHead className="text-right">Payslip</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {loadingRun || loadingItems ? (
                <TableSkeletonRows columns={11} rows={5} />
              ) : items.length === 0 ? (
                <TableEmptyRow
                  columns={11}
                  title="No calculated items yet. Click 'Calculate Payroll' to generate employee breakdowns."
                />
              ) : (
                items.map((item) => {
                  const isPaid = item.paymentStatus === "PAID";
                  const isHeld = heldEmployeeIds.has(item.employeeId);
                  return (
                    <TableRow key={item.id}>
                      <TableCell>
                        <div className="font-medium">{item.employeeName}</div>
                        <div className="text-xs text-muted-foreground">{item.employeeCode}</div>
                      </TableCell>
                      <TableCell className="text-right">{formatMoney(item.grossPay)}</TableCell>
                      <TableCell className="text-right text-xs">
                        <div>+{formatMoney(item.overtimePay)}</div>
                        <div className="text-muted-foreground">-{formatMoney(item.unpaidLeaveDeduction)}</div>
                      </TableCell>
                      <TableCell className="text-right text-xs">
                        <div>{formatMoney(item.ssfEmployee)}</div>
                        <div className="text-muted-foreground">Er: {formatMoney(item.ssfEmployer)}</div>
                      </TableCell>
                      <TableCell className="text-right">{formatMoney(item.epfEmployee)}</TableCell>
                      <TableCell className="text-right">
                        {formatMoney(item.monthlyTds + item.monthlySst)}
                      </TableCell>
                      <TableCell className="text-right">{formatMoney(item.loanDeduction)}</TableCell>
                      <TableCell className="text-right font-semibold">
                        {formatMoney(item.netPay, "NPR")}
                      </TableCell>
                      <TableCell>
                        <Badge
                          variant={
                            isPaid
                              ? "default"
                              : item.paymentStatus === "ON_HOLD"
                                ? "destructive"
                                : "secondary"
                          }
                        >
                          {item.paymentStatus}
                        </Badge>
                      </TableCell>
                      <TableCell className="text-right">
                        {!isPaid &&
                        canApprovePayroll &&
                        (run?.status === "APPROVED" || run?.status === "DISBURSED") ? (
                          <div className="inline-flex items-center gap-2">
                            <Switch
                              checked={isHeld}
                              onCheckedChange={(checked) => toggleHold(item.employeeId, checked)}
                            />
                            <span className="text-xs text-muted-foreground">
                              {isHeld ? "Hold" : "Pay"}
                            </span>
                          </div>
                        ) : (
                          <span className="text-xs text-muted-foreground">
                            {isPaid ? "Released" : "—"}
                          </span>
                        )}
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          variant="ghost"
                          size="sm"
                          disabled={exportsDisabled}
                          onClick={() =>
                            runExport(`payslip-${item.id}`, () =>
                              downloadSinglePayslipPdf(run!.id, item.id, run?.runNumber)
                            )
                          }
                        >
                          <FileDown className="mr-1 h-3.5 w-3.5" />
                          Payslip
                        </Button>
                      </TableCell>
                    </TableRow>
                  );
                })
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <Dialog open={disburseOpen} onOpenChange={setDisburseOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Disburse Net Salaries</DialogTitle>
            <DialogDescription>
              Posts Dr Salary Payable / Cr Bank or Cash for all non-held employees. Held employees:{" "}
              {heldEmployeeIds.size}.
            </DialogDescription>
          </DialogHeader>
          <div className="grid gap-3 py-2">
            <div className="space-y-1">
              <Label>Disbursement Date</Label>
              <NepaliDatePicker
                value={disburseForm.disbursementDate}
                onChange={(v) => setDisburseForm((f) => ({ ...f, disbursementDate: v }))}
              />
            </div>
            <div className="space-y-1">
              <Label>Payment Account</Label>
              <Select
                value={disburseForm.paymentAccountId}
                onValueChange={(v) => setDisburseForm((f) => ({ ...f, paymentAccountId: v }))}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value={DEFAULT_ACCT}>Use Payroll Default Payment Account</SelectItem>
                  {paymentAccounts.map((a) => (
                    <SelectItem key={a.id} value={String(a.id)}>
                      {a.code} — {a.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label>Payment Method</Label>
                <Select
                  value={disburseForm.paymentMethod}
                  onValueChange={(v) => setDisburseForm((f) => ({ ...f, paymentMethod: v }))}
                >
                  <SelectTrigger><SelectValue /></SelectTrigger>
                  <SelectContent>
                    <SelectItem value="BANK_TRANSFER">Bank Transfer</SelectItem>
                    <SelectItem value="CASH">Cash</SelectItem>
                    <SelectItem value="CHEQUE">Cheque</SelectItem>
                  </SelectContent>
                </Select>
              </div>
              <div className="space-y-1">
                <Label>Bank / Batch Reference</Label>
                <Input
                  value={disburseForm.paymentReference}
                  onChange={(e) => setDisburseForm((f) => ({ ...f, paymentReference: e.target.value }))}
                  placeholder="Optional reference"
                />
              </div>
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setDisburseOpen(false)}>Cancel</Button>
            <Button onClick={handleDisburse} disabled={disbursing}>
              {disbursing ? "Processing…" : "Confirm Disbursement"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}

