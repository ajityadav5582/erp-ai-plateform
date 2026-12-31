"use client";

import * as React from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowRight, Plus } from "lucide-react";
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
import { useHrAccess } from "@/hooks/use-hr-access";
import { formatMoney } from "@/lib/format";
import { adToBs, BS_MONTH_NAMES_EN, todayISO } from "@/lib/nepali-date";
import { useGetBranchesQuery } from "@/services/branch.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  useCreatePayrollRunMutation,
  useGetPayrollRunsQuery,
} from "@/services/hr.service";
import { useAppSelector } from "@/store/hooks";

const COMPANY_WIDE = "__COMPANY_WIDE__";

export default function HrPayrollRunsPage() {
  const router = useRouter();
  const { canViewHr, canManageHr } = useHrAccess();
  const { activeBranchId, loaded: branchLoaded } = useAppSelector((state) => state.branch);
  const currentBs = React.useMemo(() => adToBs(todayISO()), []);

  const { data: runs = [], isLoading, isError, error: runsError } = useGetPayrollRunsQuery(undefined, {
    skip: !canViewHr || !branchLoaded,
  });
  const { data: branchesPage } = useGetBranchesQuery({ size: 100 });
  const branches = branchesPage?.content ?? [];

  const [createRun, { isLoading: creating }] = useCreatePayrollRunMutation();
  const [createOpen, setCreateOpen] = React.useState(false);
  const [form, setForm] = React.useState({
    bsYear: currentBs.year,
    bsMonth: currentBs.month,
    branchId: COMPANY_WIDE,
  });

  React.useEffect(() => {
    setForm((f) => ({
      ...f,
      branchId: activeBranchId ? String(activeBranchId) : COMPANY_WIDE,
    }));
  }, [activeBranchId]);

  const handleCreate = async () => {
    try {
      const created = await createRun({
        bsYear: form.bsYear,
        bsMonth: form.bsMonth,
        branchId: form.branchId !== COMPANY_WIDE ? Number(form.branchId) : null,
      }).unwrap();
      toast.success(`Draft run ${created.runNumber} created`);
      setCreateOpen(false);
      router.push(`/hr/payroll-runs/${created.id}`);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Payroll Runs"
        description="Calculate monthly salaries, verify SSF/TDS deductions, approve accrual vouchers, and disburse net pay."
        count={runs.length}
        countLabel="Runs"
        actions={
          canManageHr ? (
            <Button onClick={() => setCreateOpen(true)}>
              <Plus className="mr-2 h-4 w-4" />
              New Payroll Run
            </Button>
          ) : null
        }
      />

      <Card>
        <CardContent className="pt-6">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Run #</TableHead>
                <TableHead>BS Month</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Gross</TableHead>
                <TableHead className="text-right">Deductions</TableHead>
                <TableHead className="text-right">TDS + SST</TableHead>
                <TableHead className="text-right">Net Pay</TableHead>
                <TableHead>Approved / Disbursed (BS)</TableHead>
                <TableHead className="text-right">Action</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {!branchLoaded || isLoading ? (
                <TableSkeletonRows columns={9} rows={4} />
              ) : isError ? (
                <TableEmptyRow
                  columns={9}
                  title={`Error: ${getApiErrorMessage(runsError, "Failed to load payroll runs.")}`}
                />
              ) : runs.length === 0 ? (
                <TableEmptyRow columns={9} title="No payroll runs created yet." />
              ) : (
                runs.map((run) => (
                  <TableRow key={run.id}>
                    <TableCell className="font-mono text-xs font-medium">{run.runNumber}</TableCell>
                    <TableCell>
                      {BS_MONTH_NAMES_EN[run.bsMonth]} {run.bsYear}
                    </TableCell>
                    <TableCell>
                      <Badge variant={run.status === "DISBURSED" ? "default" : "secondary"}>
                        {run.status}
                      </Badge>
                    </TableCell>
                    <TableCell className="text-right">{formatMoney(run.totalGross, "NPR")}</TableCell>
                    <TableCell className="text-right">{formatMoney(run.totalDeductions, "NPR")}</TableCell>
                    <TableCell className="text-right">{formatMoney(run.totalTds, "NPR")}</TableCell>
                    <TableCell className="text-right font-semibold">{formatMoney(run.totalNet, "NPR")}</TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      {run.disbursedDateNp
                        ? `Paid: ${run.disbursedDateNp}`
                        : run.approvedDateNp
                          ? `Approved: ${run.approvedDateNp}`
                          : "Pending"}
                    </TableCell>
                    <TableCell className="text-right">
                      <Button variant="ghost" size="sm" asChild>
                        <Link href={`/hr/payroll-runs/${run.id}`}>
                          Open
                          <ArrowRight className="ml-1.5 h-3.5 w-3.5" />
                        </Link>
                      </Button>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <Dialog open={createOpen} onOpenChange={setCreateOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Create Draft Payroll Run</DialogTitle>
            <DialogDescription>
              Select the Bikram Sambat payroll month and optional branch scope.
            </DialogDescription>
          </DialogHeader>
          <div className="grid gap-3 py-2">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label>BS Year</Label>
                <Input
                  type="number"
                  value={form.bsYear}
                  onChange={(e) => setForm((f) => ({ ...f, bsYear: Number(e.target.value || currentBs.year) }))}
                />
              </div>
              <div className="space-y-1">
                <Label>BS Month</Label>
                <Select
                  value={String(form.bsMonth)}
                  onValueChange={(v) => setForm((f) => ({ ...f, bsMonth: Number(v) }))}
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
            <div className="space-y-1">
              <Label>Branch</Label>
              <Select
                value={form.branchId}
                onValueChange={(v) => setForm((f) => ({ ...f, branchId: v }))}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value={COMPANY_WIDE}>All Branches (Company-wide)</SelectItem>
                  {branches.map((b) => (
                    <SelectItem key={b.id} value={String(b.id)}>
                      {b.branchName}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button onClick={handleCreate} disabled={creating}>
              {creating ? "Creating…" : "Create Draft Run"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
