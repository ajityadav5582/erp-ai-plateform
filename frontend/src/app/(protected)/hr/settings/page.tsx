"use client";

import * as React from "react";
import { Plus, Save, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { ListPageHeader } from "@/components/common/list-page-header";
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
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { useHrAccess } from "@/hooks/use-hr-access";
import { formatMoney } from "@/lib/format";
import { useGetBranchesQuery } from "@/services/branch.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { useGetAccountsQuery } from "@/services/finance.service";
import {
  type AttendanceMode,
  type CalculationType,
  type ComponentType,
  type PayCycle,
  type PayrollComponentDto,
  type PayrollRoundingMode,
  type SalaryStructureDto,
  type SaveSalaryStructureLineRequest,
  type SaveTaxSlabRequest,
  useCreateComponentMutation,
  useCreateStructureMutation,
  useGetComponentsQuery,
  useGetPayrollConfigQuery,
  useGetStructuresQuery,
  useGetTaxSlabsQuery,
  useUpdateComponentMutation,
  useUpdateStructureMutation,
  useUpsertPayrollConfigMutation,
  useUpsertTaxSlabsMutation,
} from "@/services/hr.service";

interface ConfigFormState {
  payCycle: PayCycle;
  attendanceMode: AttendanceMode;
  enableSsf: boolean;
  ssfEmployeeRate: string;
  ssfEmployerRate: string;
  autoWaiveSstForSsf: boolean;
  enableEpf: boolean;
  epfEmployeeRate: string;
  epfEmployerRate: string;
  enableCit: boolean;
  standardWorkingDays: string;
  overtimeMultiplier: string;
  roundingMode: PayrollRoundingMode;
  salaryExpenseAccountId: string;
  employerSsfExpenseAccountId: string;
  salaryPayableAccountId: string;
  ssfPayableAccountId: string;
  tdsPayableAccountId: string;
  epfPayableAccountId: string;
  citPayableAccountId: string;
  advanceReceivableAccountId: string;
  defaultPaymentAccountId: string;
}

const NONE_ACCOUNT = "__NONE__";
const COMPANY_DEFAULT_BRANCH = "__COMPANY_DEFAULT__";

export default function HrSettingsPage() {
  const { canViewHr, canManageHr } = useHrAccess();
  const [selectedBranchScope, setSelectedBranchScope] = React.useState<string>(COMPANY_DEFAULT_BRANCH);
  const scopeBranchId =
    selectedBranchScope === COMPANY_DEFAULT_BRANCH ? null : Number(selectedBranchScope);

  const { data: branchesPage } = useGetBranchesQuery({ size: 100 });
  const branches = branchesPage?.content ?? [];
  const { data: accounts = [] } = useGetAccountsQuery({ activeOnly: true });

  const { data: config, isFetching: loadingConfig } = useGetPayrollConfigQuery(
    scopeBranchId ? { branchId: scopeBranchId } : undefined,
    { skip: !canViewHr }
  );
  const [upsertConfig, { isLoading: savingConfig }] = useUpsertPayrollConfigMutation();

  const [form, setForm] = React.useState<ConfigFormState>({
    payCycle: "MONTHLY",
    attendanceMode: "MANUAL_SUMMARY",
    enableSsf: true,
    ssfEmployeeRate: "11.00",
    ssfEmployerRate: "20.00",
    autoWaiveSstForSsf: true,
    enableEpf: false,
    epfEmployeeRate: "10.00",
    epfEmployerRate: "10.00",
    enableCit: false,
    standardWorkingDays: "26",
    overtimeMultiplier: "1.50",
    roundingMode: "NEAREST_RUPEE",
    salaryExpenseAccountId: NONE_ACCOUNT,
    employerSsfExpenseAccountId: NONE_ACCOUNT,
    salaryPayableAccountId: NONE_ACCOUNT,
    ssfPayableAccountId: NONE_ACCOUNT,
    tdsPayableAccountId: NONE_ACCOUNT,
    epfPayableAccountId: NONE_ACCOUNT,
    citPayableAccountId: NONE_ACCOUNT,
    advanceReceivableAccountId: NONE_ACCOUNT,
    defaultPaymentAccountId: NONE_ACCOUNT,
  });

  React.useEffect(() => {
    if (!config) return;
    const toVal = (id: number | null | undefined) => (id ? String(id) : NONE_ACCOUNT);
    setForm({
      payCycle: config.payCycle,
      attendanceMode: config.attendanceMode,
      enableSsf: config.enableSsf,
      ssfEmployeeRate: String(config.ssfEmployeeRate),
      ssfEmployerRate: String(config.ssfEmployerRate),
      autoWaiveSstForSsf: config.autoWaiveSstForSsf,
      enableEpf: config.enableEpf,
      epfEmployeeRate: String(config.epfEmployeeRate),
      epfEmployerRate: String(config.epfEmployerRate),
      enableCit: config.enableCit,
      standardWorkingDays: String(config.standardWorkingDays),
      overtimeMultiplier: String(config.overtimeMultiplier),
      roundingMode: config.roundingMode,
      salaryExpenseAccountId: toVal(config.salaryExpenseAccountId),
      employerSsfExpenseAccountId: toVal(config.employerSsfExpenseAccountId),
      salaryPayableAccountId: toVal(config.salaryPayableAccountId),
      ssfPayableAccountId: toVal(config.ssfPayableAccountId),
      tdsPayableAccountId: toVal(config.tdsPayableAccountId),
      epfPayableAccountId: toVal(config.epfPayableAccountId),
      citPayableAccountId: toVal(config.citPayableAccountId),
      advanceReceivableAccountId: toVal(config.advanceReceivableAccountId),
      defaultPaymentAccountId: toVal(config.defaultPaymentAccountId),
    });
  }, [config]);

  const handleSaveConfig = async () => {
    const parseOptId = (v: string) => (v && v !== NONE_ACCOUNT ? Number(v) : null);
    try {
      await upsertConfig({
        branchId: scopeBranchId,
        payCycle: form.payCycle,
        attendanceMode: form.attendanceMode,
        enableSsf: form.enableSsf,
        ssfEmployeeRate: Number(form.ssfEmployeeRate || 0),
        ssfEmployerRate: Number(form.ssfEmployerRate || 0),
        autoWaiveSstForSsf: form.autoWaiveSstForSsf,
        enableEpf: form.enableEpf,
        epfEmployeeRate: Number(form.epfEmployeeRate || 0),
        epfEmployerRate: Number(form.epfEmployerRate || 0),
        enableCit: form.enableCit,
        standardWorkingDays: Math.max(1, Number(form.standardWorkingDays || 26)),
        overtimeMultiplier: Number(form.overtimeMultiplier || 1.5),
        roundingMode: form.roundingMode,
        salaryExpenseAccountId: parseOptId(form.salaryExpenseAccountId),
        employerSsfExpenseAccountId: parseOptId(form.employerSsfExpenseAccountId),
        salaryPayableAccountId: parseOptId(form.salaryPayableAccountId),
        ssfPayableAccountId: parseOptId(form.ssfPayableAccountId),
        tdsPayableAccountId: parseOptId(form.tdsPayableAccountId),
        epfPayableAccountId: parseOptId(form.epfPayableAccountId),
        citPayableAccountId: parseOptId(form.citPayableAccountId),
        advanceReceivableAccountId: parseOptId(form.advanceReceivableAccountId),
        defaultPaymentAccountId: parseOptId(form.defaultPaymentAccountId),
      }).unwrap();
      toast.success("Payroll settings saved");
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  // Salary Heads (Components)
  const { data: components = [] } = useGetComponentsQuery(undefined, { skip: !canViewHr });
  const [createComponent, { isLoading: creatingComp }] = useCreateComponentMutation();
  const [updateComponent, { isLoading: updatingComp }] = useUpdateComponentMutation();
  const [compDialogOpen, setCompDialogOpen] = React.useState(false);
  const [editingComponent, setEditingComponent] = React.useState<PayrollComponentDto | null>(null);
  const [compForm, setCompForm] = React.useState({
    code: "",
    name: "",
    componentType: "EARNING" as ComponentType,
    calculationType: "FIXED" as CalculationType,
    defaultValue: "0",
    taxable: true,
    ssfBase: false,
    showOnPayslip: true,
    glAccountId: NONE_ACCOUNT,
    active: true,
  });

  const openComponentModal = (comp?: PayrollComponentDto) => {
    if (comp) {
      setEditingComponent(comp);
      setCompForm({
        code: comp.code,
        name: comp.name,
        componentType: comp.componentType,
        calculationType: comp.calculationType,
        defaultValue: String(comp.defaultValue),
        taxable: comp.taxable,
        ssfBase: comp.ssfBase,
        showOnPayslip: comp.showOnPayslip,
        glAccountId: comp.glAccountId ? String(comp.glAccountId) : NONE_ACCOUNT,
        active: comp.active,
      });
    } else {
      setEditingComponent(null);
      setCompForm({
        code: "",
        name: "",
        componentType: "EARNING",
        calculationType: "FIXED",
        defaultValue: "0",
        taxable: true,
        ssfBase: false,
        showOnPayslip: true,
        glAccountId: NONE_ACCOUNT,
        active: true,
      });
    }
    setCompDialogOpen(true);
  };

  const handleSaveComponent = async () => {
    try {
      const payload = {
        code: compForm.code.trim().toUpperCase(),
        name: compForm.name.trim(),
        componentType: compForm.componentType,
        calculationType: compForm.calculationType,
        defaultValue: Number(compForm.defaultValue || 0),
        taxable: compForm.taxable,
        ssfBase: compForm.ssfBase,
        showOnPayslip: compForm.showOnPayslip,
        glAccountId: compForm.glAccountId !== NONE_ACCOUNT ? Number(compForm.glAccountId) : null,
        active: compForm.active,
      };
      if (editingComponent) {
        await updateComponent({ id: editingComponent.id, data: payload }).unwrap();
        toast.success("Salary head updated");
      } else {
        await createComponent(payload).unwrap();
        toast.success("Salary head created");
      }
      setCompDialogOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  // Salary Structures
  const { data: structures = [] } = useGetStructuresQuery(undefined, { skip: !canViewHr });
  const [createStructure, { isLoading: creatingStruct }] = useCreateStructureMutation();
  const [updateStructure, { isLoading: updatingStruct }] = useUpdateStructureMutation();
  const [structDialogOpen, setStructDialogOpen] = React.useState(false);
  const [editingStruct, setEditingStruct] = React.useState<SalaryStructureDto | null>(null);
  const [structForm, setStructForm] = React.useState<{
    code: string;
    name: string;
    description: string;
    active: boolean;
    lines: SaveSalaryStructureLineRequest[];
  }>({
    code: "",
    name: "",
    description: "",
    active: true,
    lines: [],
  });

  const openStructureModal = (s?: SalaryStructureDto) => {
    if (s) {
      setEditingStruct(s);
      setStructForm({
        code: s.code,
        name: s.name,
        description: s.description ?? "",
        active: s.active,
        lines: s.lines.map((l) => ({
          componentId: l.componentId,
          overrideCalculationType: l.calculationType,
          overrideValue: l.value,
          sortOrder: l.sortOrder,
        })),
      });
    } else {
      setEditingStruct(null);
      setStructForm({
        code: "",
        name: "",
        description: "",
        active: true,
        lines: [],
      });
    }
    setStructDialogOpen(true);
  };

  const handleSaveStructure = async () => {
    try {
      const payload = {
        code: structForm.code.trim().toUpperCase(),
        name: structForm.name.trim(),
        description: structForm.description.trim() || null,
        active: structForm.active,
        lines: structForm.lines.map((l, idx) => ({
          componentId: l.componentId,
          overrideCalculationType: l.overrideCalculationType ?? null,
          overrideValue: l.overrideValue ?? null,
          sortOrder: idx + 1,
        })),
      };
      if (editingStruct) {
        await updateStructure({ id: editingStruct.id, data: payload }).unwrap();
        toast.success("Salary structure updated");
      } else {
        await createStructure(payload).unwrap();
        toast.success("Salary structure created");
      }
      setStructDialogOpen(false);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  // Tax Slabs
  const [fiscalYearLabel, setFiscalYearLabel] = React.useState("2083/84");
  const [maritalStatus, setMaritalStatus] = React.useState("ALL");
  const { data: taxSlabs = [] } = useGetTaxSlabsQuery(
    { fiscalYearLabel, maritalStatus },
    { skip: !canViewHr }
  );
  const [upsertTaxSlabs, { isLoading: savingSlabs }] = useUpsertTaxSlabsMutation();
  const [editableSlabs, setEditableSlabs] = React.useState<SaveTaxSlabRequest[]>([]);

  React.useEffect(() => {
    setEditableSlabs(
      taxSlabs.map((s) => ({
        minAmount: s.minAmount,
        maxAmount: s.maxAmount,
        taxRate: s.taxRate,
        sstBand: s.sstBand,
        sortOrder: s.sortOrder,
      }))
    );
  }, [taxSlabs]);

  const isInheritingSystemDefaults = taxSlabs.length > 0 && taxSlabs.every((s) => s.systemDefault);

  const handleSaveSlabs = async () => {
    try {
      await upsertTaxSlabs({
        fiscalYearLabel,
        maritalStatus,
        slabs: editableSlabs.map((s, idx) => ({
          ...s,
          sortOrder: idx + 1,
        })),
      }).unwrap();
      toast.success(`Company tax slabs saved for FY ${fiscalYearLabel} (${maritalStatus})`);
    } catch (err) {
      toast.error(getApiErrorMessage(err));
    }
  };

  if (!canViewHr) {
    return (
      <div className="p-6">
        <Card>
          <CardHeader>
            <CardTitle>Payroll Settings</CardTitle>
            <CardDescription>Access denied.</CardDescription>
          </CardHeader>
        </Card>
      </div>
    );
  }

  const renderAccountSelect = (
    label: string,
    value: string,
    onChange: (val: string) => void
  ) => (
    <div className="space-y-1.5">
      <Label>{label}</Label>
      <Select value={value} onValueChange={onChange} disabled={!canManageHr}>
        <SelectTrigger>
          <SelectValue placeholder="Select GL account" />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value={NONE_ACCOUNT}>— Not Mapped —</SelectItem>
          {accounts.map((acc) => (
            <SelectItem key={acc.id} value={String(acc.id)}>
              {acc.code} — {acc.name}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
    </div>
  );

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="Payroll Settings"
        description="Configure statutory SSF/EPF/CIT rules, GL mappings, salary heads, and fiscal-year income tax slabs."
      />

      <Tabs defaultValue="general" className="space-y-4">
        <TabsList>
          <TabsTrigger value="general">General &amp; Statutory Rules</TabsTrigger>
          <TabsTrigger value="heads">Salary Heads &amp; Templates</TabsTrigger>
          <TabsTrigger value="slabs">Tax Slabs (Fiscal Year)</TabsTrigger>
        </TabsList>

        <TabsContent value="general" className="space-y-6">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <CardTitle>Scope &amp; Pay Rules</CardTitle>
                <CardDescription>
                  Branch overrides fall back to Company Default when not configured separately.
                </CardDescription>
              </div>
              <div className="flex items-center gap-2">
                <Badge variant={scopeBranchId ? "default" : "secondary"}>
                  {config?.companyDefault === false && scopeBranchId
                    ? "Branch Override"
                    : "Company Default"}
                </Badge>
                <Select value={selectedBranchScope} onValueChange={setSelectedBranchScope}>
                  <SelectTrigger className="w-56">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value={COMPANY_DEFAULT_BRANCH}>Company Default (All Branches)</SelectItem>
                    {branches.map((b) => (
                      <SelectItem key={b.id} value={String(b.id)}>
                        Branch: {b.branchName}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
            </CardHeader>
            <CardContent className="space-y-6">
              {loadingConfig ? (
                <p className="text-sm text-muted-foreground">Loading configuration…</p>
              ) : (
                <>
                  <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                    <div className="space-y-1.5">
                      <Label>Pay Cycle</Label>
                      <Select
                        value={form.payCycle}
                        onValueChange={(v) => setForm((f) => ({ ...f, payCycle: v as PayCycle }))}
                        disabled={!canManageHr}
                      >
                        <SelectTrigger>
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="MONTHLY">Monthly (BS Calendar)</SelectItem>
                          <SelectItem value="WEEKLY">Weekly</SelectItem>
                          <SelectItem value="BIWEEKLY">Bi-Weekly</SelectItem>
                          <SelectItem value="DAILY_WAGE">Daily Wage</SelectItem>
                        </SelectContent>
                      </Select>
                    </div>

                    <div className="space-y-1.5">
                      <Label>Attendance Mode</Label>
                      <Select
                        value={form.attendanceMode}
                        onValueChange={(v) =>
                          setForm((f) => ({ ...f, attendanceMode: v as AttendanceMode }))
                        }
                        disabled={!canManageHr}
                      >
                        <SelectTrigger>
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="MANUAL_SUMMARY">Manual Summary</SelectItem>
                          <SelectItem value="DAILY_LOG">Daily Attendance Log</SelectItem>
                          <SelectItem value="BIOMETRIC_IMPORT">Biometric / CSV Import</SelectItem>
                        </SelectContent>
                      </Select>
                    </div>

                    <div className="space-y-1.5">
                      <Label>Rounding Mode</Label>
                      <Select
                        value={form.roundingMode}
                        onValueChange={(v) =>
                          setForm((f) => ({ ...f, roundingMode: v as PayrollRoundingMode }))
                        }
                        disabled={!canManageHr}
                      >
                        <SelectTrigger>
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="NEAREST_RUPEE">Nearest Rupee</SelectItem>
                          <SelectItem value="TWO_DECIMALS">Two Decimals</SelectItem>
                        </SelectContent>
                      </Select>
                    </div>

                    <div className="space-y-1.5">
                      <Label>Standard Working Days / Month</Label>
                      <Input
                        type="number"
                        min={1}
                        max={32}
                        value={form.standardWorkingDays}
                        onChange={(e) =>
                          setForm((f) => ({ ...f, standardWorkingDays: e.target.value }))
                        }
                        disabled={!canManageHr}
                      />
                    </div>

                    <div className="space-y-1.5">
                      <Label>Overtime Multiplier</Label>
                      <Input
                        type="number"
                        step="0.1"
                        min={1}
                        value={form.overtimeMultiplier}
                        onChange={(e) =>
                          setForm((f) => ({ ...f, overtimeMultiplier: e.target.value }))
                        }
                        disabled={!canManageHr}
                      />
                    </div>
                  </div>

                  <div className="grid gap-4 border-t pt-4 md:grid-cols-3">
                    <div className="space-y-3 rounded-lg border p-4">
                      <div className="flex items-center justify-between">
                        <div>
                          <p className="text-sm font-semibold">Social Security Fund (SSF)</p>
                          <p className="text-xs text-muted-foreground">11% Employee / 20% Employer</p>
                        </div>
                        <Switch
                          checked={form.enableSsf}
                          onCheckedChange={(v) => setForm((f) => ({ ...f, enableSsf: v }))}
                          disabled={!canManageHr}
                        />
                      </div>
                      <div className="grid grid-cols-2 gap-2">
                        <div>
                          <Label className="text-xs">Employee %</Label>
                          <Input
                            type="number"
                            step="0.01"
                            value={form.ssfEmployeeRate}
                            onChange={(e) =>
                              setForm((f) => ({ ...f, ssfEmployeeRate: e.target.value }))
                            }
                            disabled={!canManageHr || !form.enableSsf}
                          />
                        </div>
                        <div>
                          <Label className="text-xs">Employer %</Label>
                          <Input
                            type="number"
                            step="0.01"
                            value={form.ssfEmployerRate}
                            onChange={(e) =>
                              setForm((f) => ({ ...f, ssfEmployerRate: e.target.value }))
                            }
                            disabled={!canManageHr || !form.enableSsf}
                          />
                        </div>
                      </div>
                      <div className="flex items-center justify-between pt-1">
                        <Label className="text-xs">Waive 1% SST for SSF staff</Label>
                        <Switch
                          checked={form.autoWaiveSstForSsf}
                          onCheckedChange={(v) =>
                            setForm((f) => ({ ...f, autoWaiveSstForSsf: v }))
                          }
                          disabled={!canManageHr || !form.enableSsf}
                        />
                      </div>
                    </div>

                    <div className="space-y-3 rounded-lg border p-4">
                      <div className="flex items-center justify-between">
                        <div>
                          <p className="text-sm font-semibold">Employee Provident Fund (EPF)</p>
                          <p className="text-xs text-muted-foreground">Karmachari Sanchaya Kosh</p>
                        </div>
                        <Switch
                          checked={form.enableEpf}
                          onCheckedChange={(v) => setForm((f) => ({ ...f, enableEpf: v }))}
                          disabled={!canManageHr}
                        />
                      </div>
                      <div className="grid grid-cols-2 gap-2">
                        <div>
                          <Label className="text-xs">Employee %</Label>
                          <Input
                            type="number"
                            step="0.01"
                            value={form.epfEmployeeRate}
                            onChange={(e) =>
                              setForm((f) => ({ ...f, epfEmployeeRate: e.target.value }))
                            }
                            disabled={!canManageHr || !form.enableEpf}
                          />
                        </div>
                        <div>
                          <Label className="text-xs">Employer %</Label>
                          <Input
                            type="number"
                            step="0.01"
                            value={form.epfEmployerRate}
                            onChange={(e) =>
                              setForm((f) => ({ ...f, epfEmployerRate: e.target.value }))
                            }
                            disabled={!canManageHr || !form.enableEpf}
                          />
                        </div>
                      </div>
                    </div>

                    <div className="space-y-3 rounded-lg border p-4">
                      <div className="flex items-center justify-between">
                        <div>
                          <p className="text-sm font-semibold">Citizen Investment Trust (CIT)</p>
                          <p className="text-xs text-muted-foreground">Voluntary retirement deduction</p>
                        </div>
                        <Switch
                          checked={form.enableCit}
                          onCheckedChange={(v) => setForm((f) => ({ ...f, enableCit: v }))}
                          disabled={!canManageHr}
                        />
                      </div>
                    </div>
                  </div>

                  <div className="space-y-4 border-t pt-4">
                    <div>
                      <h3 className="text-sm font-semibold">GL Account Mapping (Accrual &amp; Disbursement JVs)</h3>
                      <p className="text-xs text-muted-foreground">
                        Used when approving payroll runs, disbursing salaries, and issuing staff loans.
                      </p>
                    </div>
                    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                      {renderAccountSelect("Salary Expense Account", form.salaryExpenseAccountId, (v) =>
                        setForm((f) => ({ ...f, salaryExpenseAccountId: v }))
                      )}
                      {renderAccountSelect(
                        "Employer SSF Expense Account",
                        form.employerSsfExpenseAccountId,
                        (v) => setForm((f) => ({ ...f, employerSsfExpenseAccountId: v }))
                      )}
                      {renderAccountSelect("Salary Payable Account", form.salaryPayableAccountId, (v) =>
                        setForm((f) => ({ ...f, salaryPayableAccountId: v }))
                      )}
                      {renderAccountSelect("SSF Payable Account", form.ssfPayableAccountId, (v) =>
                        setForm((f) => ({ ...f, ssfPayableAccountId: v }))
                      )}
                      {renderAccountSelect("EPF Payable Account", form.epfPayableAccountId, (v) =>
                        setForm((f) => ({ ...f, epfPayableAccountId: v }))
                      )}
                      {renderAccountSelect("CIT Payable Account", form.citPayableAccountId, (v) =>
                        setForm((f) => ({ ...f, citPayableAccountId: v }))
                      )}
                      {renderAccountSelect("TDS Payable Account", form.tdsPayableAccountId, (v) =>
                        setForm((f) => ({ ...f, tdsPayableAccountId: v }))
                      )}
                      {renderAccountSelect(
                        "Staff Advance Receivable Account",
                        form.advanceReceivableAccountId,
                        (v) => setForm((f) => ({ ...f, advanceReceivableAccountId: v }))
                      )}
                      {renderAccountSelect("Default Payment Account (Bank/Cash)", form.defaultPaymentAccountId, (v) =>
                        setForm((f) => ({ ...f, defaultPaymentAccountId: v }))
                      )}
                    </div>
                  </div>

                  {canManageHr && (
                    <div className="flex justify-end">
                      <Button onClick={handleSaveConfig} disabled={savingConfig}>
                        <Save className="mr-2 h-4 w-4" />
                        {savingConfig ? "Saving…" : "Save Payroll Settings"}
                      </Button>
                    </div>
                  )}
                </>
              )}
            </CardContent>
          </Card>
        </TabsContent>

        <TabsContent value="heads" className="space-y-6">
          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <div>
                <CardTitle>Salary Heads (Earnings &amp; Deductions)</CardTitle>
                <CardDescription>
                  Configurable allowances and deductions applied inside salary structures.
                </CardDescription>
              </div>
              {canManageHr && (
                <Button size="sm" onClick={() => openComponentModal()}>
                  <Plus className="mr-2 h-4 w-4" />
                  Add Head
                </Button>
              )}
            </CardHeader>
            <CardContent>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Code</TableHead>
                    <TableHead>Name</TableHead>
                    <TableHead>Type</TableHead>
                    <TableHead>Calculation</TableHead>
                    <TableHead className="text-right">Default Value</TableHead>
                    <TableHead>Taxable / SSF</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {components.length === 0 ? (
                    <TableRow>
                      <TableCell colSpan={8} className="text-center text-muted-foreground py-8">
                        No custom salary heads yet. Basic Salary is always included automatically.
                      </TableCell>
                    </TableRow>
                  ) : (
                    components.map((c) => (
                      <TableRow key={c.id}>
                        <TableCell className="font-mono text-xs">{c.code}</TableCell>
                        <TableCell className="font-medium">{c.name}</TableCell>
                        <TableCell>
                          <Badge variant={c.componentType === "EARNING" ? "default" : "secondary"}>
                            {c.componentType}
                          </Badge>
                        </TableCell>
                        <TableCell>{c.calculationType}</TableCell>
                        <TableCell className="text-right">
                          {c.calculationType === "FIXED"
                            ? formatMoney(c.defaultValue, "NPR")
                            : `${c.defaultValue}%`}
                        </TableCell>
                        <TableCell className="text-xs text-muted-foreground">
                          {c.taxable ? "Taxable" : "Non-taxable"}
                          {c.ssfBase ? " · SSF Base" : ""}
                        </TableCell>
                        <TableCell>
                          <Badge variant={c.active ? "outline" : "secondary"}>
                            {c.active ? "Active" : "Inactive"}
                          </Badge>
                        </TableCell>
                        <TableCell className="text-right">
                          {canManageHr && (
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => openComponentModal(c)}
                            >
                              Edit
                            </Button>
                          )}
                        </TableCell>
                      </TableRow>
                    ))
                  )}
                </TableBody>
              </Table>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <div>
                <CardTitle>Salary Structure Templates</CardTitle>
                <CardDescription>
                  Assign structures to employees to automatically calculate recurring allowances.
                </CardDescription>
              </div>
              {canManageHr && (
                <Button size="sm" onClick={() => openStructureModal()}>
                  <Plus className="mr-2 h-4 w-4" />
                  New Structure
                </Button>
              )}
            </CardHeader>
            <CardContent>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Code</TableHead>
                    <TableHead>Name</TableHead>
                    <TableHead>Components</TableHead>
                    <TableHead>Status</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {structures.length === 0 ? (
                    <TableRow>
                      <TableCell colSpan={5} className="text-center text-muted-foreground py-8">
                        No salary structures created yet.
                      </TableCell>
                    </TableRow>
                  ) : (
                    structures.map((s) => (
                      <TableRow key={s.id}>
                        <TableCell className="font-mono text-xs">{s.code}</TableCell>
                        <TableCell className="font-medium">{s.name}</TableCell>
                        <TableCell className="text-xs text-muted-foreground">
                          {s.lines.length === 0
                            ? "Basic Only"
                            : s.lines.map((l) => `${l.componentCode} (${l.value})`).join(", ")}
                        </TableCell>
                        <TableCell>
                          <Badge variant={s.active ? "outline" : "secondary"}>
                            {s.active ? "Active" : "Inactive"}
                          </Badge>
                        </TableCell>
                        <TableCell className="text-right">
                          {canManageHr && (
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => openStructureModal(s)}
                            >
                              Edit
                            </Button>
                          )}
                        </TableCell>
                      </TableRow>
                    ))
                  )}
                </TableBody>
              </Table>
            </CardContent>
          </Card>
        </TabsContent>

        <TabsContent value="slabs" className="space-y-4">
          <Card>
            <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <div className="flex items-center gap-2">
                  <CardTitle>Progressive Tax Slabs (Nepal Income Tax)</CardTitle>
                  <Badge variant={isInheritingSystemDefaults ? "secondary" : "default"}>
                    {isInheritingSystemDefaults ? "System Default (FY Seeded)" : "Company Override"}
                  </Badge>
                </div>
                <CardDescription>
                  Slabs apply progressively per BS fiscal year. System defaults apply automatically until customized.
                </CardDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <Input
                  className="w-28"
                  value={fiscalYearLabel}
                  onChange={(e) => setFiscalYearLabel(e.target.value)}
                  placeholder="2083/84"
                />
                <Select value={maritalStatus} onValueChange={setMaritalStatus}>
                  <SelectTrigger className="w-36">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="ALL">ALL</SelectItem>
                    <SelectItem value="SINGLE">SINGLE</SelectItem>
                    <SelectItem value="MARRIED">MARRIED</SelectItem>
                  </SelectContent>
                </Select>
              </div>
            </CardHeader>
            <CardContent className="space-y-4">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Order</TableHead>
                    <TableHead>Min Annual (NPR)</TableHead>
                    <TableHead>Max Annual (NPR, blank = unlimited)</TableHead>
                    <TableHead>Tax Rate (%)</TableHead>
                    <TableHead>SST 1% Band</TableHead>
                    <TableHead className="text-right">Action</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {editableSlabs.map((slab, idx) => (
                    <TableRow key={idx}>
                      <TableCell className="w-16">{idx + 1}</TableCell>
                      <TableCell>
                        <Input
                          type="number"
                          value={slab.minAmount}
                          onChange={(e) =>
                            setEditableSlabs((prev) =>
                              prev.map((r, i) =>
                                i === idx ? { ...r, minAmount: Number(e.target.value || 0) } : r
                              )
                            )
                          }
                          disabled={!canManageHr}
                        />
                      </TableCell>
                      <TableCell>
                        <Input
                          type="number"
                          value={slab.maxAmount ?? ""}
                          placeholder="Unlimited"
                          onChange={(e) =>
                            setEditableSlabs((prev) =>
                              prev.map((r, i) =>
                                i === idx
                                  ? {
                                      ...r,
                                      maxAmount: e.target.value === "" ? null : Number(e.target.value),
                                    }
                                  : r
                              )
                            )
                          }
                          disabled={!canManageHr}
                        />
                      </TableCell>
                      <TableCell>
                        <Input
                          type="number"
                          step="0.01"
                          value={slab.taxRate}
                          onChange={(e) =>
                            setEditableSlabs((prev) =>
                              prev.map((r, i) =>
                                i === idx ? { ...r, taxRate: Number(e.target.value || 0) } : r
                              )
                            )
                          }
                          disabled={!canManageHr}
                        />
                      </TableCell>
                      <TableCell>
                        <Switch
                          checked={slab.sstBand}
                          onCheckedChange={(v) =>
                            setEditableSlabs((prev) =>
                              prev.map((r, i) => (i === idx ? { ...r, sstBand: v } : r))
                            )
                          }
                          disabled={!canManageHr}
                        />
                      </TableCell>
                      <TableCell className="text-right">
                        {canManageHr && (
                          <Button
                            variant="ghost"
                            size="icon"
                            onClick={() =>
                              setEditableSlabs((prev) => prev.filter((_, i) => i !== idx))
                            }
                          >
                            <Trash2 className="h-4 w-4 text-destructive" />
                          </Button>
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>

              {canManageHr && (
                <div className="flex justify-between">
                  <Button
                    variant="outline"
                    onClick={() =>
                      setEditableSlabs((prev) => [
                        ...prev,
                        {
                          minAmount: prev.length > 0 ? prev[prev.length - 1]?.maxAmount ?? 0 : 0,
                          maxAmount: null,
                          taxRate: 0,
                          sstBand: prev.length === 0,
                          sortOrder: prev.length + 1,
                        },
                      ])
                    }
                  >
                    <Plus className="mr-2 h-4 w-4" />
                    Add Slab Band
                  </Button>
                  <Button
                    onClick={handleSaveSlabs}
                    disabled={savingSlabs || editableSlabs.length === 0}
                  >
                    <Save className="mr-2 h-4 w-4" />
                    {savingSlabs ? "Saving…" : "Save Company Slabs"}
                  </Button>
                </div>
              )}
            </CardContent>
          </Card>
        </TabsContent>
      </Tabs>

      <Dialog open={compDialogOpen} onOpenChange={setCompDialogOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{editingComponent ? "Edit Salary Head" : "Add Salary Head"}</DialogTitle>
            <DialogDescription>Define an earning or deduction head for payroll.</DialogDescription>
          </DialogHeader>
          <div className="grid gap-3 py-2">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label>Code</Label>
                <Input
                  value={compForm.code}
                  onChange={(e) => setCompForm((f) => ({ ...f, code: e.target.value }))}
                  placeholder="DA"
                />
              </div>
              <div className="space-y-1">
                <Label>Name</Label>
                <Input
                  value={compForm.name}
                  onChange={(e) => setCompForm((f) => ({ ...f, name: e.target.value }))}
                  placeholder="Dearness Allowance"
                />
              </div>
            </div>
            <div className="grid grid-cols-3 gap-3">
              <div className="space-y-1">
                <Label>Type</Label>
                <Select
                  value={compForm.componentType}
                  onValueChange={(v) =>
                    setCompForm((f) => ({ ...f, componentType: v as ComponentType }))
                  }
                >
                  <SelectTrigger><SelectValue /></SelectTrigger>
                  <SelectContent>
                    <SelectItem value="EARNING">Earning</SelectItem>
                    <SelectItem value="DEDUCTION">Deduction</SelectItem>
                  </SelectContent>
                </Select>
              </div>
              <div className="space-y-1">
                <Label>Formula</Label>
                <Select
                  value={compForm.calculationType}
                  onValueChange={(v) =>
                    setCompForm((f) => ({ ...f, calculationType: v as CalculationType }))
                  }
                >
                  <SelectTrigger><SelectValue /></SelectTrigger>
                  <SelectContent>
                    <SelectItem value="FIXED">Fixed Amount</SelectItem>
                    <SelectItem value="PERCENT_OF_BASIC">% of Basic</SelectItem>
                    <SelectItem value="PERCENT_OF_GROSS">% of Gross</SelectItem>
                  </SelectContent>
                </Select>
              </div>
              <div className="space-y-1">
                <Label>Default Value</Label>
                <Input
                  type="number"
                  step="0.01"
                  value={compForm.defaultValue}
                  onChange={(e) => setCompForm((f) => ({ ...f, defaultValue: e.target.value }))}
                />
              </div>
            </div>
            <div className="flex flex-wrap gap-6 pt-2">
              <div className="flex items-center gap-2">
                <Switch
                  checked={compForm.taxable}
                  onCheckedChange={(v) => setCompForm((f) => ({ ...f, taxable: v }))}
                />
                <Label className="text-xs">Taxable</Label>
              </div>
              <div className="flex items-center gap-2">
                <Switch
                  checked={compForm.ssfBase}
                  onCheckedChange={(v) => setCompForm((f) => ({ ...f, ssfBase: v }))}
                />
                <Label className="text-xs">Part of SSF Base</Label>
              </div>
              <div className="flex items-center gap-2">
                <Switch
                  checked={compForm.active}
                  onCheckedChange={(v) => setCompForm((f) => ({ ...f, active: v }))}
                />
                <Label className="text-xs">Active</Label>
              </div>
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setCompDialogOpen(false)}>
              Cancel
            </Button>
            <Button
              onClick={handleSaveComponent}
              disabled={creatingComp || updatingComp || !compForm.code.trim() || !compForm.name.trim()}
            >
              Save Head
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      <Dialog open={structDialogOpen} onOpenChange={setStructDialogOpen}>
        <DialogContent className="max-w-2xl">
          <DialogHeader>
            <DialogTitle>{editingStruct ? "Edit Salary Structure" : "New Salary Structure"}</DialogTitle>
            <DialogDescription>
              Combine salary heads into a reusable template assigned to employees.
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4 py-2">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label>Code</Label>
                <Input
                  value={structForm.code}
                  onChange={(e) => setStructForm((f) => ({ ...f, code: e.target.value }))}
                  placeholder="STANDARD"
                />
              </div>
              <div className="space-y-1">
                <Label>Name</Label>
                <Input
                  value={structForm.name}
                  onChange={(e) => setStructForm((f) => ({ ...f, name: e.target.value }))}
                  placeholder="Standard Full-Time"
                />
              </div>
            </div>
            <div className="space-y-1">
              <Label>Description</Label>
              <Input
                value={structForm.description}
                onChange={(e) => setStructForm((f) => ({ ...f, description: e.target.value }))}
              />
            </div>

            <div className="space-y-2 border-t pt-3">
              <div className="flex items-center justify-between">
                <Label>Structure Lines</Label>
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  disabled={components.length === 0}
                  onClick={() => {
                    const first = components[0];
                    if (!first) return;
                    setStructForm((f) => ({
                      ...f,
                      lines: [
                        ...f.lines,
                        {
                          componentId: first.id,
                          overrideCalculationType: first.calculationType,
                          overrideValue: first.defaultValue,
                          sortOrder: f.lines.length + 1,
                        },
                      ],
                    }));
                  }}
                >
                  <Plus className="mr-1 h-3.5 w-3.5" />
                  Add Line
                </Button>
              </div>
              {structForm.lines.map((line, idx) => (
                <div key={idx} className="grid grid-cols-12 items-center gap-2">
                  <div className="col-span-5">
                    <Select
                      value={String(line.componentId)}
                      onValueChange={(v) => {
                        const comp = components.find((c) => c.id === Number(v));
                        setStructForm((f) => ({
                          ...f,
                          lines: f.lines.map((l, i) =>
                            i === idx
                              ? {
                                  ...l,
                                  componentId: Number(v),
                                  overrideCalculationType: comp?.calculationType ?? l.overrideCalculationType,
                                  overrideValue: comp?.defaultValue ?? l.overrideValue,
                                }
                              : l
                          ),
                        }));
                      }}
                    >
                      <SelectTrigger><SelectValue /></SelectTrigger>
                      <SelectContent>
                        {components.map((c) => (
                          <SelectItem key={c.id} value={String(c.id)}>
                            {c.code} — {c.name}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="col-span-3">
                    <Select
                      value={line.overrideCalculationType ?? "FIXED"}
                      onValueChange={(v) =>
                        setStructForm((f) => ({
                          ...f,
                          lines: f.lines.map((l, i) =>
                            i === idx ? { ...l, overrideCalculationType: v as CalculationType } : l
                          ),
                        }))
                      }
                    >
                      <SelectTrigger><SelectValue /></SelectTrigger>
                      <SelectContent>
                        <SelectItem value="FIXED">Fixed</SelectItem>
                        <SelectItem value="PERCENT_OF_BASIC">% Basic</SelectItem>
                        <SelectItem value="PERCENT_OF_GROSS">% Gross</SelectItem>
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="col-span-3">
                    <Input
                      type="number"
                      step="0.01"
                      value={line.overrideValue ?? 0}
                      onChange={(e) =>
                        setStructForm((f) => ({
                          ...f,
                          lines: f.lines.map((l, i) =>
                            i === idx ? { ...l, overrideValue: Number(e.target.value || 0) } : l
                          ),
                        }))
                      }
                    />
                  </div>
                  <div className="col-span-1 text-right">
                    <Button
                      variant="ghost"
                      size="icon"
                      onClick={() =>
                        setStructForm((f) => ({
                          ...f,
                          lines: f.lines.filter((_, i) => i !== idx),
                        }))
                      }
                    >
                      <Trash2 className="h-4 w-4 text-destructive" />
                    </Button>
                  </div>
                </div>
              ))}
            </div>
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setStructDialogOpen(false)}>
              Cancel
            </Button>
            <Button
              onClick={handleSaveStructure}
              disabled={creatingStruct || updatingStruct || !structForm.code.trim() || !structForm.name.trim()}
            >
              Save Structure
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}

