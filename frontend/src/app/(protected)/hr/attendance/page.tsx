"use client";

import * as React from "react";
import { Save, Upload } from "lucide-react";
import { toast } from "sonner";
import { ListPageHeader } from "@/components/common/list-page-header";
import { TableEmptyRow, TableSkeletonRows } from "@/components/common/table-state";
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
import { Textarea } from "@/components/ui/textarea";
import { useHrAccess } from "@/hooks/use-hr-access";
import { adToBs, BS_MONTH_NAMES_EN, todayISO } from "@/lib/nepali-date";
import { useGetBranchesQuery } from "@/services/branch.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  useGetAttendanceSummariesQuery,
  useGetEmployeesQuery,
  useImportAttendanceCsvMutation,
  useUpsertAttendanceSummaryMutation,
} from "@/services/hr.service";

const ALL = "__ALL__";

interface DraftRow {
  presentDays: string;
  paidLeaveDays: string;
  unpaidLeaveDays: string;
  overtimeHours: string;
}

export default function HrAttendancePage() {
  const { canViewHr, canManageAttendance } = useHrAccess();
  const currentBs = React.useMemo(() => adToBs(todayISO()), []);
  const [bsYear, setBsYear] = React.useState(currentBs.year);
  const [bsMonth, setBsMonth] = React.useState(currentBs.month);
  const [branchFilter, setBranchFilter] = React.useState(ALL);

  const { data: branchesPage } = useGetBranchesQuery({ size: 100 });
  const branches = branchesPage?.content ?? [];
  const branchIdParam = branchFilter !== ALL ? Number(branchFilter) : undefined;

  const { data: employees = [], isLoading: loadingEmp } = useGetEmployeesQuery(
    { branchId: branchIdParam, status: "ACTIVE" },
    { skip: !canViewHr }
  );
  const { data: summaries = [], isLoading: loadingAtt } = useGetAttendanceSummariesQuery(
    { bsYear, bsMonth, branchId: branchIdParam },
    { skip: !canViewHr }
  );

  const [upsertSummary, { isLoading: saving }] = useUpsertAttendanceSummaryMutation();
  const [importCsv, { isLoading: importing }] = useImportAttendanceCsvMutation();

  const [drafts, setDrafts] = React.useState<Record<number, DraftRow>>({});
  const [csvOpen, setCsvOpen] = React.useState(false);
  const [csvText, setCsvText] = React.useState(
    "employeeCode,presentDays,paidLeaveDays,unpaidLeaveDays,overtimeHours\n"
  );

  React.useEffect(() => {
    const byEmp = new Map(summaries.map((s) => [s.employeeId, s]));
    const next: Record<number, DraftRow> = {};
    for (const emp of employees) {
      const existing = byEmp.get(emp.id);
      next[emp.id] = {
        presentDays: existing ? String(existing.presentDays) : "26",
        paidLeaveDays: existing ? String(existing.paidLeaveDays) : "0",
        unpaidLeaveDays: existing ? String(existing.unpaidLeaveDays) : "0",
        overtimeHours: existing ? String(existing.overtimeHours) : "0",
      };
    }
    setDrafts(next);
  }, [employees, summaries]);

  const handleSaveRow = async (employeeId: number, empBranchId: number | null) => {
    const row = drafts[employeeId];
    if (!row) return;
    try {
      await upsertSummary({
        branchId: branchIdParam ?? empBranchId,
        employeeId,
        bsYear,
        bsMonth,
        presentDays: Number(row.presentDays || 0),
        paidLeaveDays: Number(row.paidLeaveDays || 0),
        unpaidLeaveDays: Number(row.unpaidLeaveDays || 0),
        overtimeHours: Number(row.overtimeHours || 0),
      }).unwrap();
      toast.success("Attendance summary saved");
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const handleImportCsv = async () => {
    try {
      const res = await importCsv({
        bsYear,
        bsMonth,
        branchId: branchIdParam,
        csvContent: csvText,
      }).unwrap();
      toast.success(`Imported ${res.processedCount} attendance records`);
      setCsvOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Attendance & Leave"
        description={`Monthly attendance summary for ${BS_MONTH_NAMES_EN[bsMonth]} ${bsYear} BS`}
        count={employees.length}
        countLabel="Active Staff"
        actions={
          canManageAttendance ? (
            <Button variant="outline" onClick={() => setCsvOpen(true)}>
              <Upload className="mr-2 h-4 w-4" />
              Import CSV
            </Button>
          ) : null
        }
      />

      <Card>
        <CardContent className="pt-6 space-y-4">
          <div className="flex flex-wrap items-center gap-3">
            <div className="w-28">
              <Label className="text-xs">BS Year</Label>
              <Input
                type="number"
                min={2075}
                max={2095}
                value={bsYear}
                onChange={(e) => setBsYear(Number(e.target.value || currentBs.year))}
              />
            </div>
            <div className="w-44">
              <Label className="text-xs">BS Month</Label>
              <Select value={String(bsMonth)} onValueChange={(v) => setBsMonth(Number(v))}>
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  {BS_MONTH_NAMES_EN.slice(1).map((name, idx) => (
                    <SelectItem key={idx + 1} value={String(idx + 1)}>
                      {idx + 1}. {name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="w-56">
              <Label className="text-xs">Branch</Label>
              <Select value={branchFilter} onValueChange={setBranchFilter}>
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value={ALL}>All Branches</SelectItem>
                  {branches.map((b) => (
                    <SelectItem key={b.id} value={String(b.id)}>
                      {b.branchName}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>

          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Code</TableHead>
                <TableHead>Employee</TableHead>
                <TableHead className="w-32">Present Days</TableHead>
                <TableHead className="w-32">Paid Leave</TableHead>
                <TableHead className="w-32">Unpaid Leave</TableHead>
                <TableHead className="w-32">Overtime Hrs</TableHead>
                <TableHead className="text-right">Save</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {loadingEmp || loadingAtt ? (
                <TableSkeletonRows columns={7} rows={5} />
              ) : employees.length === 0 ? (
                <TableEmptyRow columns={7} title="No active employees found for this scope." />
              ) : (
                employees.map((emp) => {
                  const row = drafts[emp.id] ?? {
                    presentDays: "26",
                    paidLeaveDays: "0",
                    unpaidLeaveDays: "0",
                    overtimeHours: "0",
                  };
                  return (
                    <TableRow key={emp.id}>
                      <TableCell className="font-mono text-xs">{emp.employeeCode}</TableCell>
                      <TableCell className="font-medium">{emp.fullName}</TableCell>
                      <TableCell>
                        <Input
                          type="number"
                          step="0.5"
                          min={0}
                          value={row.presentDays}
                          disabled={!canManageAttendance}
                          onChange={(e) =>
                            setDrafts((prev) => ({
                              ...prev,
                              [emp.id]: { ...row, presentDays: e.target.value },
                            }))
                          }
                        />
                      </TableCell>
                      <TableCell>
                        <Input
                          type="number"
                          step="0.5"
                          min={0}
                          value={row.paidLeaveDays}
                          disabled={!canManageAttendance}
                          onChange={(e) =>
                            setDrafts((prev) => ({
                              ...prev,
                              [emp.id]: { ...row, paidLeaveDays: e.target.value },
                            }))
                          }
                        />
                      </TableCell>
                      <TableCell>
                        <Input
                          type="number"
                          step="0.5"
                          min={0}
                          value={row.unpaidLeaveDays}
                          disabled={!canManageAttendance}
                          onChange={(e) =>
                            setDrafts((prev) => ({
                              ...prev,
                              [emp.id]: { ...row, unpaidLeaveDays: e.target.value },
                            }))
                          }
                        />
                      </TableCell>
                      <TableCell>
                        <Input
                          type="number"
                          step="0.5"
                          min={0}
                          value={row.overtimeHours}
                          disabled={!canManageAttendance}
                          onChange={(e) =>
                            setDrafts((prev) => ({
                              ...prev,
                              [emp.id]: { ...row, overtimeHours: e.target.value },
                            }))
                          }
                        />
                      </TableCell>
                      <TableCell className="text-right">
                        {canManageAttendance && (
                          <Button
                            size="sm"
                            variant="outline"
                            disabled={saving}
                            onClick={() => handleSaveRow(emp.id, emp.branchId)}
                          >
                            <Save className="mr-1.5 h-3.5 w-3.5" />
                            Save
                          </Button>
                        )}
                      </TableCell>
                    </TableRow>
                  );
                })
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <Dialog open={csvOpen} onOpenChange={setCsvOpen}>
        <DialogContent className="max-w-xl">
          <DialogHeader>
            <DialogTitle>Import Monthly Attendance CSV</DialogTitle>
            <DialogDescription>
              Columns: <code>employeeCode,presentDays,paidLeaveDays,unpaidLeaveDays,overtimeHours</code>
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-3 py-2">
            <Input
              type="file"
              accept=".csv,text/csv"
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (!file) return;
                file.text().then((text) => setCsvText(text));
              }}
            />
            <Textarea
              rows={8}
              className="font-mono text-xs"
              value={csvText}
              onChange={(e) => setCsvText(e.target.value)}
            />
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setCsvOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleImportCsv} disabled={importing || !csvText.trim()}>
              {importing ? "Importing…" : "Import Attendance"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
