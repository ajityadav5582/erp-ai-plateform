"use client";

import * as React from "react";
import { Plus, Search } from "lucide-react";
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
import { formatDate, formatMoney } from "@/lib/format";
import { todayISO } from "@/lib/nepali-date";
import { useGetBranchesQuery } from "@/services/branch.service";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  type EmployeeDto,
  type EmployeeStatus,
  type EmploymentType,
  type Gender,
  type MaritalStatus,
  type RemoteAreaCategory,
  useCreateEmployeeMutation,
  useGetEmployeesQuery,
  useGetStructuresQuery,
  useUpdateEmployeeMutation,
  useUpdateEmployeeStatusMutation,
} from "@/services/hr.service";
import { useGetUsersQuery } from "@/services/user.service";

const ALL = "__ALL__";
const NONE = "__NONE__";

export default function HrEmployeesPage() {
  const { canViewHr, canManageHr } = useHrAccess();
  const [search, setSearch] = React.useState("");
  const [branchFilter, setBranchFilter] = React.useState(ALL);
  const [statusFilter, setStatusFilter] = React.useState<string>(ALL);
  const [departmentFilter, setDepartmentFilter] = React.useState("");

  const { data: branchesPage } = useGetBranchesQuery({ size: 100 });
  const branches = branchesPage?.content ?? [];
  const { data: structures = [] } = useGetStructuresQuery(undefined, { skip: !canViewHr });
  const { data: usersPage } = useGetUsersQuery({ size: 200 }, { skip: !canManageHr });
  const erpUsers = usersPage?.content ?? [];

  const { data: employees = [], isLoading } = useGetEmployeesQuery(
    {
      branchId: branchFilter !== ALL ? Number(branchFilter) : undefined,
      department: departmentFilter.trim() || undefined,
      status: statusFilter !== ALL ? (statusFilter as EmployeeStatus) : undefined,
      search: search.trim() || undefined,
    },
    { skip: !canViewHr }
  );

  const [createEmployee, { isLoading: creating }] = useCreateEmployeeMutation();
  const [updateEmployee, { isLoading: updating }] = useUpdateEmployeeMutation();
  const [updateStatus] = useUpdateEmployeeStatusMutation();

  const [dialogOpen, setDialogOpen] = React.useState(false);
  const [editing, setEditing] = React.useState<EmployeeDto | null>(null);
  const [form, setForm] = React.useState({
    employeeCode: "",
    fullName: "",
    branchId: NONE,
    userId: NONE,
    panNo: "",
    ssfNo: "",
    epfNo: "",
    citNo: "",
    maritalStatus: "SINGLE" as MaritalStatus,
    gender: "MALE" as Gender,
    disabled: false,
    remoteAreaCategory: "NONE" as RemoteAreaCategory,
    employmentType: "FULL_TIME" as EmploymentType,
    department: "",
    designation: "",
    bankName: "",
    bankAccountNo: "",
    joinDate: todayISO(),
    salaryStructureId: NONE,
    baseMonthlySalary: "0",
  });

  const openModal = (emp?: EmployeeDto) => {
    if (emp) {
      setEditing(emp);
      setForm({
        employeeCode: emp.employeeCode,
        fullName: emp.fullName,
        branchId: emp.branchId ? String(emp.branchId) : NONE,
        userId: emp.userId ? String(emp.userId) : NONE,
        panNo: emp.panNo ?? "",
        ssfNo: emp.ssfNo ?? "",
        epfNo: emp.epfNo ?? "",
        citNo: emp.citNo ?? "",
        maritalStatus: emp.maritalStatus,
        gender: emp.gender,
        disabled: emp.disabled,
        remoteAreaCategory: emp.remoteAreaCategory,
        employmentType: emp.employmentType,
        department: emp.department ?? "",
        designation: emp.designation ?? "",
        bankName: emp.bankName ?? "",
        bankAccountNo: emp.bankAccountNo ?? "",
        joinDate: emp.joinDate,
        salaryStructureId: emp.salaryStructureId ? String(emp.salaryStructureId) : NONE,
        baseMonthlySalary: String(emp.baseMonthlySalary),
      });
    } else {
      setEditing(null);
      setForm({
        employeeCode: "",
        fullName: "",
        branchId: branches[0] ? String(branches[0].id) : NONE,
        userId: NONE,
        panNo: "",
        ssfNo: "",
        epfNo: "",
        citNo: "",
        maritalStatus: "SINGLE",
        gender: "MALE",
        disabled: false,
        remoteAreaCategory: "NONE",
        employmentType: "FULL_TIME",
        department: "",
        designation: "",
        bankName: "",
        bankAccountNo: "",
        joinDate: todayISO(),
        salaryStructureId: NONE,
        baseMonthlySalary: "0",
      });
    }
    setDialogOpen(true);
  };

  const handleSave = async () => {
    try {
      const common = {
        branchId: form.branchId !== NONE ? Number(form.branchId) : null,
        userId: form.userId !== NONE ? Number(form.userId) : null,
        fullName: form.fullName.trim(),
        panNo: form.panNo.trim() || null,
        ssfNo: form.ssfNo.trim() || null,
        epfNo: form.epfNo.trim() || null,
        citNo: form.citNo.trim() || null,
        maritalStatus: form.maritalStatus,
        gender: form.gender,
        disabled: form.disabled,
        remoteAreaCategory: form.remoteAreaCategory,
        employmentType: form.employmentType,
        department: form.department.trim() || null,
        designation: form.designation.trim() || null,
        bankName: form.bankName.trim() || null,
        bankAccountNo: form.bankAccountNo.trim() || null,
        joinDate: form.joinDate,
        salaryStructureId: form.salaryStructureId !== NONE ? Number(form.salaryStructureId) : null,
        baseMonthlySalary: Number(form.baseMonthlySalary || 0),
      };
      if (editing) {
        await updateEmployee({ id: editing.id, data: common }).unwrap();
        toast.success("Employee updated");
      } else {
        await createEmployee({
          ...common,
          employeeCode: form.employeeCode.trim().toUpperCase(),
        }).unwrap();
        toast.success("Employee created");
      }
      setDialogOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const handleStatusChange = async (emp: EmployeeDto, status: EmployeeStatus) => {
    try {
      await updateStatus({
        id: emp.id,
        status,
        exitDate: status === "RESIGNED" || status === "TERMINATED" ? todayISO() : null,
      }).unwrap();
      toast.success(`Status updated to ${status}`);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  const branchName = (id: number | null) =>
    branches.find((b) => b.id === id)?.branchName ?? (id ? `Branch #${id}` : "Company-wide");

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Employees"
        description="Manage employee compensation, PAN/SSF details, branch assignment, and optional ERP user accounts."
        count={employees.length}
        countLabel="Employees"
        actions={
          canManageHr ? (
            <Button onClick={() => openModal()}>
              <Plus className="mr-2 h-4 w-4" />
              Add Employee
            </Button>
          ) : null
        }
      />

      <Card>
        <CardContent className="pt-6 space-y-4">
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div className="relative">
              <Search className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
              <Input
                className="pl-8"
                placeholder="Search name, code, PAN..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>
            <Select value={branchFilter} onValueChange={setBranchFilter}>
              <SelectTrigger>
                <SelectValue placeholder="All Branches" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value={ALL}>All Branches</SelectItem>
                {branches.map((b) => (
                  <SelectItem key={b.id} value={String(b.id)}>
                    {b.branchName}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
            <Input
              placeholder="Filter department..."
              value={departmentFilter}
              onChange={(e) => setDepartmentFilter(e.target.value)}
            />
            <Select value={statusFilter} onValueChange={setStatusFilter}>
              <SelectTrigger>
                <SelectValue placeholder="All Statuses" />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value={ALL}>All Statuses</SelectItem>
                <SelectItem value="ACTIVE">Active</SelectItem>
                <SelectItem value="ON_LEAVE">On Leave</SelectItem>
                <SelectItem value="RESIGNED">Resigned</SelectItem>
                <SelectItem value="TERMINATED">Terminated</SelectItem>
              </SelectContent>
            </Select>
          </div>

          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Code</TableHead>
                <TableHead>Employee</TableHead>
                <TableHead>Branch / Dept</TableHead>
                <TableHead>Join Date (BS / AD)</TableHead>
                <TableHead className="text-right">Base Salary</TableHead>
                <TableHead>PAN / SSF</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Actions</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading ? (
                <TableSkeletonRows columns={8} rows={5} />
              ) : employees.length === 0 ? (
                <TableEmptyRow columns={8} title="No employees found matching your filters." />
              ) : (
                employees.map((emp) => (
                  <TableRow key={emp.id}>
                    <TableCell className="font-mono text-xs">{emp.employeeCode}</TableCell>
                    <TableCell>
                      <div className="font-medium">{emp.fullName}</div>
                      <div className="text-xs text-muted-foreground">
                        {emp.designation || emp.employmentType}
                        {emp.userId ? ` · ERP User #${emp.userId}` : ""}
                      </div>
                    </TableCell>
                    <TableCell className="text-xs">
                      <div>{branchName(emp.branchId)}</div>
                      {emp.department && (
                        <div className="text-muted-foreground">{emp.department}</div>
                      )}
                    </TableCell>
                    <TableCell className="text-xs">
                      <div>{emp.joinDateNp || "—"}</div>
                      <div className="text-muted-foreground">{formatDate(emp.joinDate)}</div>
                    </TableCell>
                    <TableCell className="text-right font-medium">
                      {formatMoney(emp.baseMonthlySalary, "NPR")}
                    </TableCell>
                    <TableCell className="text-xs text-muted-foreground">
                      <div>PAN: {emp.panNo || "—"}</div>
                      <div>SSF: {emp.ssfNo || "—"}</div>
                    </TableCell>
                    <TableCell>
                      <Badge variant={emp.status === "ACTIVE" ? "default" : "secondary"}>
                        {emp.status}
                      </Badge>
                    </TableCell>
                    <TableCell className="text-right">
                      {canManageHr && (
                        <div className="flex justify-end gap-1">
                          <Button variant="ghost" size="sm" onClick={() => openModal(emp)}>
                            Edit
                          </Button>
                          {emp.status === "ACTIVE" ? (
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => handleStatusChange(emp, "ON_LEAVE")}
                            >
                              Set On Leave
                            </Button>
                          ) : (
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => handleStatusChange(emp, "ACTIVE")}
                            >
                              Activate
                            </Button>
                          )}
                        </div>
                      )}
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </CardContent>
      </Card>

      <Dialog open={dialogOpen} onOpenChange={setDialogOpen}>
        <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle>{editing ? "Edit Employee" : "Add Employee"}</DialogTitle>
            <DialogDescription>
              Maintain core compensation, statutory IDs, and optional ERP user linkage.
            </DialogDescription>
          </DialogHeader>
          <div className="grid gap-3 py-2 sm:grid-cols-2">
            <div className="space-y-1">
              <Label>Employee Code *</Label>
              <Input
                value={form.employeeCode}
                onChange={(e) => setForm((f) => ({ ...f, employeeCode: e.target.value }))}
                disabled={Boolean(editing)}
                placeholder="EMP-001"
              />
            </div>
            <div className="space-y-1">
              <Label>Full Name *</Label>
              <Input
                value={form.fullName}
                onChange={(e) => setForm((f) => ({ ...f, fullName: e.target.value }))}
                placeholder="Sita Sharma"
              />
            </div>
            <div className="space-y-1">
              <Label>Branch</Label>
              <Select
                value={form.branchId}
                onValueChange={(v) => setForm((f) => ({ ...f, branchId: v }))}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value={NONE}>Company-wide</SelectItem>
                  {branches.map((b) => (
                    <SelectItem key={b.id} value={String(b.id)}>
                      {b.branchName}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Join Date (BS / AD) *</Label>
              <NepaliDatePicker
                value={form.joinDate}
                onChange={(v) => setForm((f) => ({ ...f, joinDate: v }))}
              />
            </div>
            <div className="space-y-1">
              <Label>Base Monthly Salary (NPR) *</Label>
              <Input
                type="number"
                min={0}
                step="0.01"
                value={form.baseMonthlySalary}
                onChange={(e) => setForm((f) => ({ ...f, baseMonthlySalary: e.target.value }))}
              />
            </div>
            <div className="space-y-1">
              <Label>Salary Structure</Label>
              <Select
                value={form.salaryStructureId}
                onValueChange={(v) => setForm((f) => ({ ...f, salaryStructureId: v }))}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value={NONE}>Basic Only</SelectItem>
                  {structures.map((s) => (
                    <SelectItem key={s.id} value={String(s.id)}>
                      {s.code} — {s.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Department</Label>
              <Input
                value={form.department}
                onChange={(e) => setForm((f) => ({ ...f, department: e.target.value }))}
              />
            </div>
            <div className="space-y-1">
              <Label>Designation</Label>
              <Input
                value={form.designation}
                onChange={(e) => setForm((f) => ({ ...f, designation: e.target.value }))}
              />
            </div>
            <div className="space-y-1">
              <Label>PAN No.</Label>
              <Input
                value={form.panNo}
                onChange={(e) => setForm((f) => ({ ...f, panNo: e.target.value }))}
              />
            </div>
            <div className="space-y-1">
              <Label>SSF No.</Label>
              <Input
                value={form.ssfNo}
                onChange={(e) => setForm((f) => ({ ...f, ssfNo: e.target.value }))}
              />
            </div>
            <div className="space-y-1">
              <Label>Bank Name</Label>
              <Input
                value={form.bankName}
                onChange={(e) => setForm((f) => ({ ...f, bankName: e.target.value }))}
              />
            </div>
            <div className="space-y-1">
              <Label>Bank Account No.</Label>
              <Input
                value={form.bankAccountNo}
                onChange={(e) => setForm((f) => ({ ...f, bankAccountNo: e.target.value }))}
              />
            </div>
            <div className="space-y-1">
              <Label>Marital Status</Label>
              <Select
                value={form.maritalStatus}
                onValueChange={(v) => setForm((f) => ({ ...f, maritalStatus: v as MaritalStatus }))}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="SINGLE">Single</SelectItem>
                  <SelectItem value="MARRIED">Married</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Gender</Label>
              <Select
                value={form.gender}
                onValueChange={(v) => setForm((f) => ({ ...f, gender: v as Gender }))}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="MALE">Male</SelectItem>
                  <SelectItem value="FEMALE">Female (10% Tax Rebate)</SelectItem>
                  <SelectItem value="OTHER">Other</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Remote Area Category</Label>
              <Select
                value={form.remoteAreaCategory}
                onValueChange={(v) =>
                  setForm((f) => ({ ...f, remoteAreaCategory: v as RemoteAreaCategory }))
                }
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="NONE">None</SelectItem>
                  <SelectItem value="A">Category A (NPR 50,000)</SelectItem>
                  <SelectItem value="B">Category B (NPR 40,000)</SelectItem>
                  <SelectItem value="C">Category C (NPR 30,000)</SelectItem>
                  <SelectItem value="D">Category D (NPR 20,000)</SelectItem>
                  <SelectItem value="E">Category E (NPR 10,000)</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Link ERP User Account (Optional)</Label>
              <Select
                value={form.userId}
                onValueChange={(v) => setForm((f) => ({ ...f, userId: v }))}
              >
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value={NONE}>No ERP Login Linked</SelectItem>
                  {erpUsers.map((u) => (
                    <SelectItem key={u.id} value={String(u.id)}>
                      {u.fullName} ({u.username})
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="flex items-center gap-2 pt-2 sm:col-span-2">
              <Switch
                checked={form.disabled}
                onCheckedChange={(v) => setForm((f) => ({ ...f, disabled: v }))}
              />
              <Label className="text-xs">Eligible for Disability Tax Exemption (+50% first band)</Label>
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setDialogOpen(false)}>
              Cancel
            </Button>
            <Button
              onClick={handleSave}
              disabled={creating || updating || !form.fullName.trim() || (!editing && !form.employeeCode.trim())}
            >
              {editing ? "Save Changes" : "Create Employee"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
