"use client";

import { useEffect, useMemo, useState } from "react";
import {
  AlertTriangle,
  Calendar,
  CalendarDays,
  Check,
  CheckCircle2,
  FolderLock,
  Loader2,
  Lock,
  Plus,
  RefreshCw,
  Unlock,
} from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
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
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { YearEndClosingDialog } from "@/components/finance/year-end-closing-dialog";
import { ACTIVE_FISCAL_SELECTION_STORAGE_KEY } from "@/config/company-context";
import { useAppDispatch } from "@/store/hooks";
import { api } from "@/services/api";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  type Company,
  type CompanyFiscalYear,
  useActivateCompanyFiscalYearMutation,
  useCreateCompanyFiscalYearMutation,
  useGetCompaniesQuery,
  useGetCompanyFiscalYearsQuery,
  useGetMasterFiscalYearsQuery,
  useLockCompanyFiscalYearMutation,
  useUnlockCompanyFiscalYearMutation,
} from "@/services/company.service";

interface CompanyFiscalYearsPanelProps {
  companyId: number;
  company?: Company;
  onActivated?: (fiscalYear: CompanyFiscalYear) => void;
}

export function CompanyFiscalYearsPanel({
  companyId,
  company: propCompany,
  onActivated,
}: CompanyFiscalYearsPanelProps) {
  const dispatch = useAppDispatch();
  const { data: companies = [] } = useGetCompaniesQuery();
  const company = useMemo(
    () => propCompany ?? companies.find((c) => c.id === companyId),
    [propCompany, companies, companyId]
  );

  const {
    data: years = [],
    isLoading: isLoadingYears,
    isError: isYearsError,
    refetch: refetchYears,
    isFetching: isFetchingYears,
  } = useGetCompanyFiscalYearsQuery(companyId, {
    skip: !Number.isFinite(companyId),
  });

  const {
    data: masterFiscalYears = [],
    isLoading: isLoadingMasterYears,
  } = useGetMasterFiscalYearsQuery();

  const [createFiscalYear, { isLoading: isCreating }] =
    useCreateCompanyFiscalYearMutation();
  const [activateFiscalYear, { isLoading: isActivating }] =
    useActivateCompanyFiscalYearMutation();
  const [lockFiscalYear, { isLoading: isLocking }] =
    useLockCompanyFiscalYearMutation();
  const [unlockFiscalYear, { isLoading: isUnlocking }] =
    useUnlockCompanyFiscalYearMutation();

  const [isAddDialogOpen, setIsAddDialogOpen] = useState(false);
  const [closingYear, setClosingYear] = useState<CompanyFiscalYear | null>(null);
  const [closingDialogOpen, setClosingDialogOpen] = useState(false);

  // Form State
  const [masterFiscalYearId, setMasterFiscalYearId] = useState("");
  const [name, setName] = useState("");
  const [startDateBs, setStartDateBs] = useState("");
  const [endDateBs, setEndDateBs] = useState("");
  const [startDateAd, setStartDateAd] = useState("");
  const [endDateAd, setEndDateAd] = useState("");
  const [formError, setFormError] = useState<string | null>(null);

  const activeYear = useMemo(() => years.find((y) => y.active), [years]);

  // Sync active fiscal year selection with localStorage
  useEffect(() => {
    if (activeYear && company) {
      const stored = window.localStorage.getItem(ACTIVE_FISCAL_SELECTION_STORAGE_KEY);
      let needsUpdate = true;
      if (stored) {
        try {
          const parsed = JSON.parse(stored);
          if (parsed.companyId === companyId && parsed.fiscalYearId === activeYear.id) {
            needsUpdate = false;
          }
        } catch {
          // parse error, update
        }
      }
      if (needsUpdate) {
        window.localStorage.setItem(
          ACTIVE_FISCAL_SELECTION_STORAGE_KEY,
          JSON.stringify({
            companyId,
            fiscalYearId: activeYear.id,
            companyName: company.companyName,
            fiscalYearName: activeYear.name,
            businessType: company.businessType ?? null,
          })
        );
        window.dispatchEvent(new Event("storage"));
      }
    }
  }, [activeYear, company, companyId]);

  const handleSelectMasterFiscalYear = (masterIdStr: string) => {
    setMasterFiscalYearId(masterIdStr);
    const selected = masterFiscalYears.find((item) => item.id === Number(masterIdStr));
    if (!selected) return;

    setName(selected.name);
    setStartDateBs(selected.startDateBs);
    setEndDateBs(selected.endDateBs);
    setStartDateAd(selected.startDateAd);
    setEndDateAd(selected.endDateAd);
  };

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);

    if (!name.trim()) {
      setFormError("Fiscal year name is required.");
      return;
    }

    if (!masterFiscalYearId) {
      setFormError("Please select a master fiscal year template.");
      return;
    }

    const calendarType = company?.fiscalYearType ?? "NEPALI_BS";

    try {
      await createFiscalYear({
        companyId,
        data: {
          masterFiscalYearId: Number(masterFiscalYearId),
          name: name.trim(),
          startDateBs: startDateBs.trim(),
          endDateBs: endDateBs.trim(),
          startDateAd: startDateAd.trim(),
          endDateAd: endDateAd.trim(),
          calendarType,
        },
      }).unwrap();

      toast.success(`Fiscal year "${name}" created successfully.`);
      setIsAddDialogOpen(false);
      setMasterFiscalYearId("");
      setName("");
      setStartDateBs("");
      setEndDateBs("");
      setStartDateAd("");
      setEndDateAd("");
    } catch (cause) {
      setFormError(getApiErrorMessage(cause, "Failed to create fiscal year"));
    }
  };

  const handleActivate = async (fiscalYear: CompanyFiscalYear) => {
    try {
      const activated = await activateFiscalYear({
        companyId,
        fiscalYearId: fiscalYear.id,
      }).unwrap();

      window.localStorage.setItem(
        ACTIVE_FISCAL_SELECTION_STORAGE_KEY,
        JSON.stringify({
          companyId,
          fiscalYearId: activated.id,
          companyName: company?.companyName,
          fiscalYearName: activated.name,
          businessType: company?.businessType ?? null,
        })
      );
      dispatch(api.util.resetApiState());
      window.dispatchEvent(new Event("storage"));

      toast.success(`Fiscal year "${activated.name}" is now the active accounting period.`);
      if (onActivated) {
        onActivated(activated);
      }
    } catch (cause) {
      toast.error(getApiErrorMessage(cause, "Failed to activate fiscal year"));
    }
  };

  const handleLock = async (fiscalYearId: number) => {
    try {
      await lockFiscalYear({ companyId, fiscalYearId }).unwrap();
      toast.success("Fiscal year period locked against retrospective entries and backdating.");
    } catch (cause) {
      toast.error(getApiErrorMessage(cause, "Failed to lock fiscal year"));
    }
  };

  const handleUnlock = async (fiscalYearId: number) => {
    try {
      await unlockFiscalYear({ companyId, fiscalYearId }).unwrap();
      toast.success("Fiscal year period unlocked.");
    } catch (cause) {
      toast.error(getApiErrorMessage(cause, "Failed to unlock fiscal year"));
    }
  };

  return (
    <div className="space-y-6">
      {/* ---------------- 1. Active Period Hero Banner ---------------- */}
      {activeYear ? (
        <div className="relative overflow-hidden rounded-2xl border border-emerald-500/20 bg-gradient-to-r from-emerald-500/10 via-emerald-500/5 to-transparent p-5 sm:p-6 shadow-xs">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-4">
              <div className="flex size-12 shrink-0 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-600 dark:text-emerald-400">
                <Calendar className="size-6" />
              </div>
              <div className="space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <h3 className="text-xl font-bold tracking-tight text-foreground">
                    {activeYear.name}
                  </h3>
                  <Badge className="bg-emerald-600 hover:bg-emerald-700 text-white gap-1 text-xs">
                    <CheckCircle2 className="size-3" />
                    Active Period (सक्रिय अवधि)
                  </Badge>
                  {activeYear.locked ? (
                    <Badge variant="outline" className="border-amber-500 text-amber-700 dark:text-amber-400 gap-1 text-xs">
                      <Lock className="size-3" />
                      Locked (बन्द)
                    </Badge>
                  ) : (
                    <Badge variant="outline" className="border-emerald-300 text-emerald-700 dark:text-emerald-400 gap-1 text-xs">
                      <Unlock className="size-3" />
                      Open for Postings (प्रविष्टि खुला)
                    </Badge>
                  )}
                </div>
                <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground pt-1">
                  <span>
                    <strong>Bikram Sambat:</strong> {activeYear.startDateBs ?? "—"} ~ {activeYear.endDateBs ?? "—"} BS
                  </span>
                  <span className="hidden sm:inline">•</span>
                  <span>
                    <strong>Gregorian (AD):</strong> {activeYear.startDateAd ?? "—"} ~ {activeYear.endDateAd ?? "—"} AD
                  </span>
                </div>
              </div>
            </div>

            {/* Quick Hero Actions */}
            <div className="flex flex-wrap items-center gap-2 self-start sm:self-auto">
              {!activeYear.locked ? (
                <>
                  <Button
                    size="sm"
                    variant="outline"
                    className="border-emerald-500/30 text-emerald-700 dark:text-emerald-300 hover:bg-emerald-500/10 text-xs"
                    onClick={() => {
                      setClosingYear(activeYear);
                      setClosingDialogOpen(true);
                    }}
                  >
                    <FolderLock className="mr-1.5 size-3.5" />
                    Year-End Closing (हिसाब मिलान)
                  </Button>
                  <Button
                    size="sm"
                    variant="ghost"
                    className="text-xs text-muted-foreground hover:text-amber-700 dark:hover:text-amber-400 hover:bg-amber-500/10"
                    disabled={isLocking}
                    onClick={() => handleLock(activeYear.id)}
                  >
                    <Lock className="mr-1.5 size-3.5" />
                    Lock Period
                  </Button>
                </>
              ) : (
                <Button
                  size="sm"
                  variant="outline"
                  className="border-amber-500/30 text-amber-700 dark:text-amber-400 hover:bg-amber-500/10 text-xs"
                  disabled={isUnlocking}
                  onClick={() => handleUnlock(activeYear.id)}
                >
                  <Unlock className="mr-1.5 size-3.5" />
                  Unlock Period
                </Button>
              )}
            </div>
          </div>
        </div>
      ) : (
        <div className="rounded-xl border border-dashed border-amber-300 bg-amber-50/50 p-4 text-xs text-amber-800 dark:border-amber-900/50 dark:bg-amber-950/20 dark:text-amber-300 flex items-center gap-3">
          <AlertTriangle className="size-5 shrink-0 text-amber-600" />
          <div>
            <p className="font-semibold">No active fiscal year selected</p>
            <p className="text-muted-foreground">
              Vouchers, invoices, and stock movements require an active fiscal year. Select a period below.
            </p>
          </div>
        </div>
      )}

      {/* ---------------- 2. Fiscal Periods Management Card ---------------- */}
      <Card className="shadow-xs border-border/80">
        <CardHeader className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 pb-4 border-b border-border/60">
          <div>
            <div className="flex items-center gap-2">
              <CardTitle className="text-lg font-semibold flex items-center gap-2">
                <CalendarDays className="size-5 text-primary" />
                Accounting Periods & Fiscal Years (आर्थिक वर्षहरू)
              </CardTitle>
              <Badge variant="secondary" className="font-mono text-xs">
                {years.length}
              </Badge>
            </div>
            <CardDescription className="text-xs pt-1">
              General ledger postings, sales registers, VAT returns, and stock ledgers are scoped to the active period.
            </CardDescription>
          </div>

          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => refetchYears()}
              disabled={isFetchingYears}
              className="h-8 gap-1 text-xs"
            >
              <RefreshCw className={`size-3.5 ${isFetchingYears ? "animate-spin" : ""}`} />
              Refresh
            </Button>
            <Button
              type="button"
              size="sm"
              onClick={() => {
                setFormError(null);
                setIsAddDialogOpen(true);
              }}
              className="h-8 gap-1.5 text-xs shadow-xs"
            >
              <Plus className="size-3.5" />
              Add Fiscal Year
            </Button>
          </div>
        </CardHeader>

        <CardContent className="p-0">
          {isLoadingYears ? (
            <div className="flex h-48 items-center justify-center">
              <Loader2 className="size-7 animate-spin text-muted-foreground" />
            </div>
          ) : isYearsError ? (
            <div className="p-6 text-center text-sm text-destructive">
              Failed to load fiscal years for this company.
              <Button variant="link" size="sm" onClick={() => refetchYears()} className="block mx-auto mt-2">
                Try again
              </Button>
            </div>
          ) : years.length === 0 ? (
            <div className="p-8 text-center space-y-3">
              <div className="mx-auto flex size-12 items-center justify-center rounded-xl bg-muted text-muted-foreground">
                <Calendar className="size-6" />
              </div>
              <h4 className="text-sm font-semibold">No fiscal years configured</h4>
              <p className="text-xs text-muted-foreground max-w-sm mx-auto">
                Click &quot;Add Fiscal Year&quot; to set up the accounting calendar for this company.
              </p>
              <Button size="sm" onClick={() => setIsAddDialogOpen(true)}>
                <Plus className="mr-1 size-3.5" />
                Create Fiscal Year
              </Button>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <Table>
                <TableHeader className="bg-muted/40">
                  <TableRow>
                    <TableHead className="font-semibold text-xs">Fiscal Year</TableHead>
                    <TableHead className="font-semibold text-xs">Calendar Span (BS)</TableHead>
                    <TableHead className="font-semibold text-xs">Calendar Span (AD)</TableHead>
                    <TableHead className="font-semibold text-xs">Status</TableHead>
                    <TableHead className="text-right font-semibold text-xs">Actions</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {years.map((year) => {
                    const isCurrent = year.active;
                    return (
                      <TableRow
                        key={year.id}
                        className={`transition-colors hover:bg-muted/40 ${
                          isCurrent ? "bg-primary/[0.03] font-medium" : ""
                        }`}
                      >
                        {/* Name & Code */}
                        <TableCell>
                          <div className="flex items-center gap-2">
                            <span className="font-semibold text-foreground text-sm">
                              {year.name}
                            </span>
                            {year.code && (
                              <span className="rounded bg-muted px-1.5 py-0.5 font-mono text-[11px] text-muted-foreground border">
                                {year.code}
                              </span>
                            )}
                          </div>
                        </TableCell>

                        {/* BS Date */}
                        <TableCell className="font-mono text-xs text-muted-foreground">
                          {year.startDateBs && year.endDateBs ? (
                            <span>
                              {year.startDateBs} ~ {year.endDateBs}
                            </span>
                          ) : (
                            "—"
                          )}
                        </TableCell>

                        {/* AD Date */}
                        <TableCell className="font-mono text-xs text-muted-foreground">
                          {year.startDateAd && year.endDateAd ? (
                            <span>
                              {year.startDateAd} ~ {year.endDateAd}
                            </span>
                          ) : (
                            "—"
                          )}
                        </TableCell>

                        {/* Status Badges */}
                        <TableCell>
                          <div className="flex items-center gap-1.5">
                            {isCurrent && (
                              <Badge className="bg-emerald-600 hover:bg-emerald-700 text-white text-[11px] font-medium gap-1 py-0 px-2">
                                <Check className="size-3" /> Active
                              </Badge>
                            )}
                            {year.locked ? (
                              <Badge
                                variant="outline"
                                className="border-amber-500/50 bg-amber-500/10 text-amber-700 dark:text-amber-400 text-[11px] font-medium gap-1 py-0 px-2"
                              >
                                <Lock className="size-3" /> Locked
                              </Badge>
                            ) : (
                              <Badge
                                variant="secondary"
                                className="text-muted-foreground text-[11px] font-normal gap-1 py-0 px-2"
                              >
                                <Unlock className="size-3 text-muted-foreground/70" /> Open
                              </Badge>
                            )}
                          </div>
                        </TableCell>

                        {/* Action Buttons */}
                        <TableCell className="text-right">
                          <div className="flex items-center justify-end gap-1.5">
                            {/* Activate Button */}
                            {!isCurrent && (
                              <Button
                                size="sm"
                                variant="outline"
                                disabled={isActivating || year.locked}
                                onClick={() => handleActivate(year)}
                                className="h-7 text-xs px-2.5"
                                title={year.locked ? "Cannot activate locked period" : "Make active"}
                              >
                                Set Active
                              </Button>
                            )}

                            {/* Year-End Closing */}
                            {!year.locked && (
                              <Button
                                size="sm"
                                variant="ghost"
                                onClick={() => {
                                  setClosingYear(year);
                                  setClosingDialogOpen(true);
                                }}
                                className="h-7 text-xs px-2 text-primary hover:bg-primary/10 gap-1"
                                title="Year-end Closing & Retained Earnings"
                              >
                                <FolderLock className="size-3" />
                                <span className="hidden lg:inline">Close</span>
                              </Button>
                            )}

                            {/* Lock / Unlock */}
                            {year.locked ? (
                              <Button
                                size="sm"
                                variant="ghost"
                                disabled={isUnlocking}
                                onClick={() => handleUnlock(year.id)}
                                className="h-7 text-xs px-2 text-amber-700 dark:text-amber-400 hover:bg-amber-500/10"
                                title="Unlock period for postings"
                              >
                                <Unlock className="size-3.5" />
                              </Button>
                            ) : (
                              <Button
                                size="sm"
                                variant="ghost"
                                disabled={isLocking}
                                onClick={() => handleLock(year.id)}
                                className="h-7 text-xs px-2 text-muted-foreground hover:text-amber-700 hover:bg-amber-500/10"
                                title="Lock period against backdated edits"
                              >
                                <Lock className="size-3.5" />
                              </Button>
                            )}
                          </div>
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

      {/* ---------------- 3. Add Fiscal Year Dialog ---------------- */}
      <Dialog open={isAddDialogOpen} onOpenChange={setIsAddDialogOpen}>
        <DialogContent className="sm:max-w-xl max-h-[90vh] overflow-y-auto">
          <DialogHeader>
            <div className="flex items-center gap-2.5">
              <div className="flex size-9 items-center justify-center rounded-xl bg-primary/10 text-primary">
                <Calendar className="size-5" />
              </div>
              <div>
                <DialogTitle className="text-base font-bold">New Fiscal Year Calendar</DialogTitle>
                <DialogDescription className="text-xs">
                  Select a standardized Nepal or Gregorian master fiscal year to auto-populate dates.
                </DialogDescription>
              </div>
            </div>
          </DialogHeader>

          <form onSubmit={handleCreateSubmit} className="space-y-4 py-2">
            {formError && (
              <div className="rounded-lg border border-destructive/20 bg-destructive/10 p-3 text-xs text-destructive">
                {formError}
              </div>
            )}

            {/* Master Fiscal Year Quick Selector */}
            <div className="space-y-1.5">
              <Label htmlFor="master-fy" className="text-xs font-medium">
                Standard Nepal Master Fiscal Year
              </Label>
              <select
                id="master-fy"
                value={masterFiscalYearId}
                onChange={(e) => handleSelectMasterFiscalYear(e.target.value)}
                disabled={isLoadingMasterYears || isCreating}
                className="h-9 w-full rounded-lg border border-input bg-card px-3 text-xs shadow-xs outline-none focus-visible:ring-[2px] focus-visible:ring-ring"
              >
                <option value="">
                  {isLoadingMasterYears ? "Loading master templates…" : "-- Select Master Template (e.g. 2082/83) --"}
                </option>
                {masterFiscalYears.map((mfy) => (
                  <option key={mfy.id} value={String(mfy.id)}>
                    {mfy.name} ({mfy.startDateBs} ~ {mfy.endDateBs} BS)
                  </option>
                ))}
              </select>
              <p className="text-[11px] text-muted-foreground">
                Selecting a master template automatically fills the official government dates below.
              </p>
            </div>

            {/* Fiscal Year Name */}
            <div className="space-y-1.5">
              <Label htmlFor="fy-name" className="text-xs font-medium">
                Display Name <span className="text-destructive">*</span>
              </Label>
              <Input
                id="fy-name"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. FY 2082/83"
                disabled={isCreating}
                required
                className="text-xs"
              />
            </div>

            {/* Date Span Grids */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-1">
              <div className="space-y-1.5">
                <Label htmlFor="fy-start-bs" className="text-xs font-medium">
                  Start Date (Bikram Sambat - BS) <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="fy-start-bs"
                  value={startDateBs}
                  onChange={(e) => setStartDateBs(e.target.value)}
                  placeholder="YYYY-MM-DD (e.g. 2082-04-01)"
                  disabled={isCreating}
                  required
                  className="font-mono text-xs"
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="fy-end-bs" className="text-xs font-medium">
                  End Date (Bikram Sambat - BS) <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="fy-end-bs"
                  value={endDateBs}
                  onChange={(e) => setEndDateBs(e.target.value)}
                  placeholder="YYYY-MM-DD (e.g. 2083-03-31)"
                  disabled={isCreating}
                  required
                  className="font-mono text-xs"
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="fy-start-ad" className="text-xs font-medium">
                  Start Date (Gregorian - AD) <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="fy-start-ad"
                  type="date"
                  value={startDateAd}
                  onChange={(e) => setStartDateAd(e.target.value)}
                  disabled={isCreating}
                  required
                  className="text-xs"
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="fy-end-ad" className="text-xs font-medium">
                  End Date (Gregorian - AD) <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="fy-end-ad"
                  type="date"
                  value={endDateAd}
                  onChange={(e) => setEndDateAd(e.target.value)}
                  disabled={isCreating}
                  required
                  className="text-xs"
                />
              </div>
            </div>

            <DialogFooter className="pt-2 gap-2 sm:gap-0">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => setIsAddDialogOpen(false)}
                disabled={isCreating}
              >
                Cancel
              </Button>
              <Button type="submit" size="sm" disabled={isCreating || !name.trim()}>
                {isCreating && <Loader2 className="mr-1.5 size-3.5 animate-spin" />}
                Create Fiscal Year
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* ---------------- 4. Integrated Year-End Closing Dialog ---------------- */}
      <YearEndClosingDialog
        open={closingDialogOpen}
        onOpenChange={setClosingDialogOpen}
        companyId={companyId}
        fiscalYear={closingYear}
        onSuccess={() => refetchYears()}
      />
    </div>
  );
}

