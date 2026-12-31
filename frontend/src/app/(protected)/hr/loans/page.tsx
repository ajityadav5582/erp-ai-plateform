"use client";

import * as React from "react";
import { CalendarClock, CheckCircle2, Plus, Send } from "lucide-react";
import { toast } from "sonner";
import { ListPageHeader } from "@/components/common/list-page-header";
import { TableEmptyRow, TableSkeletonRows } from "@/components/common/table-state";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent } from "@/components/ui/card";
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
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { useHrAccess } from "@/hooks/use-hr-access";
import { formatDate, formatMoney } from "@/lib/format";
import { adToBs, BS_MONTH_NAMES_EN, todayISO } from "@/lib/nepali-date";
import { getApiErrorMessage } from "@/services/error-handler";
import { useGetAccountsQuery } from "@/services/finance.service";
import {
  type PayrollLoanDto,
  type PayrollLoanInstallmentDto,
  type PayrollLoanType,
  useApproveLoanMutation,
  useDisburseLoanMutation,
  useGetEmployeesQuery,
  useGetLoansQuery,
  useRequestLoanMutation,
  useSkipLoanInstallmentMutation,
} from "@/services/hr.service";

const DEFAULT_ACCT = "__CONFIG_DEFAULT__";

export default function HrLoansPage() {
  const { canViewHr, canManageHr, canApprovePayroll } = useHrAccess();
  const currentBs = React.useMemo(() => adToBs(todayISO()), []);

  const { data: loans = [], isLoading } = useGetLoansQuery(undefined, { skip: !canViewHr });
  const { data: employees = [] } = useGetEmployeesQuery({ status: "ACTIVE" }, { skip: !canViewHr });
  const { data: accounts = [] } = useGetAccountsQuery({ activeOnly: true }, { skip: !canApprovePayroll });

  const [requestLoan, { isLoading: requesting }] = useRequestLoanMutation();
  const [approveLoan, { isLoading: approving }] = useApproveLoanMutation();
  const [disburseLoan, { isLoading: disbursing }] = useDisburseLoanMutation();
  const [skipInstallment, { isLoading: skipping }] = useSkipLoanInstallmentMutation();

  const [reqOpen, setReqOpen] = React.useState(false);
  const [reqForm, setReqForm] = React.useState({
    employeeId: "",
    loanType: "ADVANCE" as PayrollLoanType,
    principalAmount: "",
    interestRate: "0",
    installmentCount: "3",
  });

  const [disburseTarget, setDisburseTarget] = React.useState<PayrollLoanDto | null>(null);
  const [disburseForm, setDisburseForm] = React.useState({
    disbursementDate: todayISO(),
    paymentAccountId: DEFAULT_ACCT,
    startBsYear: currentBs.year,
    startBsMonth: currentBs.month,
  });

  const [scheduleLoan, setScheduleLoan] = React.useState<PayrollLoanDto | null>(null);
  const [skipTarget, setSkipTarget] = React.useState<PayrollLoanInstallmentDto | null>(null);
  const [skipReason, setSkipReason] = React.useState("");

  const activeScheduleLoan = React.useMemo(
    () => (scheduleLoan ? loans.find((l) => l.id === scheduleLoan.id) ?? scheduleLoan : null),
    [loans, scheduleLoan]
  );

  const handleRequest = async () => {
    try {
      await requestLoan({
        employeeId: Number(reqForm.employeeId),
        loanType: reqForm.loanType,
        principalAmount: Number(reqForm.principalAmount),
        interestRate: Number(reqForm.interestRate || 0),
        installmentCount: Math.max(1, Number(reqForm.installmentCount || 1)),
      }).unwrap();
      toast.success("Loan / advance request created");
      setReqOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const handleApprove = async (id: number) => {
    try {
      await approveLoan(id).unwrap();
      toast.success("Loan approved");
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const handleDisburse = async () => {
    if (!disburseTarget) return;
    try {
      await disburseLoan({
        id: disburseTarget.id,
        data: {
          disbursementDate: disburseForm.disbursementDate,
          paymentAccountId:
            disburseForm.paymentAccountId !== DEFAULT_ACCT
              ? Number(disburseForm.paymentAccountId)
              : null,
          startBsYear: disburseForm.startBsYear,
          startBsMonth: disburseForm.startBsMonth,
        },
      }).unwrap();
      toast.success("Loan disbursed & EMI schedule generated");
      setDisburseTarget(null);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const handleSkipInstallment = async () => {
    if (!activeScheduleLoan || !skipTarget) return;
    try {
      await skipInstallment({
        loanId: activeScheduleLoan.id,
        installmentId: skipTarget.id,
        reason: skipReason.trim(),
      }).unwrap();
      toast.success("Installment skipped and extended to end of schedule");
      setSkipTarget(null);
      setSkipReason("");
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const paymentAccounts = accounts.filter((a) => a.isBankAccount || a.isCashAccount || a.isBankOrCash);

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Advances & Loans"
        description="Request, approve, and disburse employee salary advances and EMI loans with automatic payroll recovery."
        count={loans.length}
        countLabel="Records"
        actions={
          canManageHr ? (
            <Button
              onClick={() => {
                setReqForm({
                  employeeId: employees[0] ? String(employees[0].id) : "",
                  loanType: "ADVANCE",
                  principalAmount: "",
                  interestRate: "0",
                  installmentCount: "3",
                });
                setReqOpen(true);
              }}
            >
              <Plus className="mr-2 h-4 w-4" />
              New Request
            </Button>
          ) : null
        }
      />

      <Card>
        <CardContent className="pt-6">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Ref</TableHead>
                <TableHead>Employee</TableHead>
                <TableHead>Type</TableHead>
                <TableHead className="text-right">Principal</TableHead>
                <TableHead className="text-right">Monthly EMI</TableHead>
                <TableHead className="text-right">Outstanding</TableHead>
                <TableHead>Disbursed (BS / AD)</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Workflow</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableSkeletonRows columns={9} rows={4} />
              ) : loans.length === 0 ? (
                <TableEmptyRow columns={9} title="No salary advances or loans recorded." />
              ) : (
                loans.map((loan) => (
                  <TableRow key={loan.id}>
                    <TableCell className="font-mono text-xs">{loan.sourceReference || `#${loan.id}`}</TableCell>
                    <TableCell>
                      <div className="font-medium">{loan.employeeName}</div>
                      <div className="text-xs text-muted-foreground">{loan.employeeCode}</div>
                    </TableCell>
                    <TableCell>
                      <Badge variant="outline">{loan.loanType}</Badge>
                    </TableCell>
                    <TableCell className="text-right">{formatMoney(loan.principalAmount, "NPR")}</TableCell>
                    <TableCell className="text-right">
                      {formatMoney(loan.monthlyEmi, "NPR")}
                      <div className="text-xs text-muted-foreground">{loan.installmentCount} mos</div>
                    </TableCell>
                    <TableCell className="text-right font-medium">
                      {formatMoney(loan.outstandingBalance, "NPR")}
                    </TableCell>
                    <TableCell className="text-xs">
                      <div>{loan.disbursedDateNp || "—"}</div>
                      {loan.disbursedDate && (
                        <div className="text-muted-foreground">{formatDate(loan.disbursedDate)}</div>
                      )}
                    </TableCell>
                    <TableCell>
                      <Badge variant={loan.status === "DISBURSED" ? "default" : "secondary"}>
                        {loan.status}
                      </Badge>
                    </TableCell>
                    <TableCell className="text-right">
                      <div className="flex justify-end gap-1">
                        {canApprovePayroll && loan.status === "REQUESTED" && (
                          <Button
                            size="sm"
                            variant="outline"
                            disabled={approving}
                            onClick={() => handleApprove(loan.id)}
                          >
                            <CheckCircle2 className="mr-1 h-3.5 w-3.5" />
                            Approve
                          </Button>
                        )}
                        {canApprovePayroll && loan.status === "APPROVED" && (
                          <Button
                            size="sm"
                            onClick={() => {
                              setDisburseForm({
                                disbursementDate: todayISO(),
                                paymentAccountId: DEFAULT_ACCT,
                                startBsYear: currentBs.year,
                                startBsMonth: currentBs.month,
                              });
                              setDisburseTarget(loan);
                            }}
                          >
                            <Send className="mr-1 h-3.5 w-3.5" />
                            Disburse
                          </Button>
                        )}
                        {loan.installments.length > 0 && (
                          <Button
                            size="sm"
                            variant="ghost"
                            onClick={() => setScheduleLoan(loan)}
                          >
                            <CalendarClock className="mr-1 h-3.5 w-3.5" />
                            Schedule
                          </Button>
                        )}
                      </div>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <Dialog open={reqOpen} onOpenChange={setReqOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Request Advance / Staff Loan</DialogTitle>
            <DialogDescription>Creates a request pending HR approval and disbursement.</DialogDescription>
          </DialogHeader>
          <div className="grid gap-3 py-2">
            <div className="space-y-1">
              <Label>Employee</Label>
              <Select
                value={reqForm.employeeId}
                onValueChange={(v) => setReqForm((f) => ({ ...f, employeeId: v }))}
              >
                <SelectTrigger><SelectValue placeholder="Select employee" /></SelectTrigger>
                <SelectContent>
                  {employees.map((e) => (
                    <SelectItem key={e.id} value={String(e.id)}>
                      {e.employeeCode} — {e.fullName}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label>Type</Label>
                <Select
                  value={reqForm.loanType}
                  onValueChange={(v) => setReqForm((f) => ({ ...f, loanType: v as PayrollLoanType }))}
                >
                  <SelectTrigger><SelectValue /></SelectTrigger>
                  <SelectContent>
                    <SelectItem value="ADVANCE">Salary Advance</SelectItem>
                    <SelectItem value="LOAN">Staff EMI Loan</SelectItem>
                  </SelectContent>
                </Select>
              </div>
              <div className="space-y-1">
                <Label>Principal (NPR)</Label>
                <Input
                  type="number"
                  min={1}
                  value={reqForm.principalAmount}
                  onChange={(e) => setReqForm((f) => ({ ...f, principalAmount: e.target.value }))}
                />
              </div>
            </div>
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label>Interest Rate (% p.a.)</Label>
                <Input
                  type="number"
                  min={0}
                  step="0.1"
                  value={reqForm.interestRate}
                  onChange={(e) => setReqForm((f) => ({ ...f, interestRate: e.target.value }))}
                />
              </div>
              <div className="space-y-1">
                <Label>Installments (Months)</Label>
                <Input
                  type="number"
                  min={1}
                  value={reqForm.installmentCount}
                  onChange={(e) => setReqForm((f) => ({ ...f, installmentCount: e.target.value }))}
                />
              </div>
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setReqOpen(false)}>Cancel</Button>
            <Button
              onClick={handleRequest}
              disabled={requesting || !reqForm.employeeId || Number(reqForm.principalAmount) <= 0}
            >
              Submit Request
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={Boolean(disburseTarget)} onOpenChange={(o) => !o && setDisburseTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Disburse Loan &amp; Generate EMI Schedule</DialogTitle>
            <DialogDescription>
              Posts Dr Staff Advance Receivable / Cr Bank or Cash and schedules monthly payroll deductions.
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
                <Label>Start Recovery BS Year</Label>
                <Input
                  type="number"
                  value={disburseForm.startBsYear}
                  onChange={(e) =>
                    setDisburseForm((f) => ({ ...f, startBsYear: Number(e.target.value || currentBs.year) }))
                  }
                />
              </div>
              <div className="space-y-1">
                <Label>Start Recovery BS Month</Label>
                <Select
                  value={String(disburseForm.startBsMonth)}
                  onValueChange={(v) => setDisburseForm((f) => ({ ...f, startBsMonth: Number(v) }))}
                >
                  <SelectTrigger><SelectValue /></SelectTrigger>
                  <SelectContent>
                    {BS_MONTH_NAMES_EN.slice(1).map((m, idx) => (
                      <SelectItem key={idx + 1} value={String(idx + 1)}>
                        {idx + 1}. {m}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setDisburseTarget(null)}>Cancel</Button>
            <Button onClick={handleDisburse} disabled={disbursing}>
              {disbursing ? "Disbursing…" : "Disburse Now"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Sheet open={Boolean(activeScheduleLoan)} onOpenChange={(o) => !o && setScheduleLoan(null)}>
        <SheetContent className="sm:max-w-xl overflow-y-auto">
          <SheetHeader>
            <SheetTitle>EMI Installment Schedule</SheetTitle>
            <SheetDescription>
              {activeScheduleLoan?.employeeName} · Outstanding:{" "}
              {formatMoney(activeScheduleLoan?.outstandingBalance, "NPR")}
            </SheetDescription>
          </SheetHeader>
          <div className="mt-4">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>#</TableHead>
                  <TableHead>BS Period</TableHead>
                  <TableHead className="text-right">EMI</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Action</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {activeScheduleLoan?.installments.map((inst) => (
                  <TableRow key={inst.id}>
                    <TableCell>{inst.installmentNo}</TableCell>
                    <TableCell>
                      {BS_MONTH_NAMES_EN[inst.dueBsMonth]} {inst.dueBsYear}
                    </TableCell>
                    <TableCell className="text-right">{formatMoney(inst.totalEmi, "NPR")}</TableCell>
                    <TableCell>
                      <Badge variant={inst.status === "DEDUCTED" ? "default" : "secondary"}>
                        {inst.status}
                      </Badge>
                      {inst.skipReason && (
                        <div className="text-xs text-muted-foreground mt-0.5">{inst.skipReason}</div>
                      )}
                    </TableCell>
                    <TableCell className="text-right">
                      {canApprovePayroll && inst.status === "PENDING" && (
                        <Button
                          size="sm"
                          variant="ghost"
                          onClick={() => {
                            setSkipTarget(inst);
                            setSkipReason("");
                          }}
                        >
                          Skip Month
                        </Button>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </SheetContent>
      </Sheet>

      <Dialog open={Boolean(skipTarget)} onOpenChange={(o) => !o && setSkipTarget(null)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Skip EMI Installment #{skipTarget?.installmentNo}</DialogTitle>
            <DialogDescription>
              This installment will be marked SKIPPED and re-appended at the end of the schedule.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-1 py-2">
            <Label>Reason *</Label>
            <Input
              value={skipReason}
              onChange={(e) => setSkipReason(e.target.value)}
              placeholder="Employee medical leave / hardship deferment"
            />
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setSkipTarget(null)}>Cancel</Button>
            <Button
              onClick={handleSkipInstallment}
              disabled={skipping || !skipReason.trim()}
            >
              Confirm Skip
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}

