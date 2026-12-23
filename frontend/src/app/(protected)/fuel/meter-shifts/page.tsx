"use client";

import * as React from "react";
import {
  AlertTriangle,
  Calculator,
  CheckCircle2,
  Loader2,
  Plus,
  Printer,
  RefreshCw,
  Save,
  Trash2,
  Truck,
} from "lucide-react";
import { toast } from "sonner";
import {
  useGetFuelMeterShiftsQuery,
  useOpenFuelMeterShiftMutation,
  useSaveFuelNozzleReadingsMutation,
  useAddFuelCreditSlipMutation,
  useDeleteFuelCreditSlipMutation,
  useCloseFuelMeterShiftMutation,
  useGetFuelNozzlesQuery,
  type FuelMeterShiftResponse,
  type FuelShiftName,
} from "@/services/fuel.service";
import { useGetActiveCustomersQuery } from "@/services/customer.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatBs, safeAdToBs } from "@/lib/nepali-date";
import { PrintPortal, paperSizeToPrintVariant, usePrintDocument } from "@/components/print/print-portal";
import {
  PrintDocumentHeader,
  useActiveCompanyPrintContext,
} from "@/components/print/print-document-header";
import {
  companyInvoiceSettingsService,
  type CompanyInvoiceSettings,
} from "@/services/company-invoice-settings.service";
import { PrintSignatureBlock } from "@/components/print/print-signature-block";
import {
  BranchRequiredBanner,
  BranchScopeBadge,
  ConsolidatedBranchToggle,
  ReportErrorBanner,
  useReportBranchScope,
} from "@/components/common/branch-scope-status";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Dialog,
  DialogContent,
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

function fmtQty(n: number | null | undefined, digits = 3) {
  if (n == null) return "0.000";
  return Number(n).toLocaleString("en-NP", {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  });
}

function fmtMoney(n: number | null | undefined) {
  if (n == null) return "0.00";
  return Number(n).toLocaleString("en-NP", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

function fmtDualDate(adIso: string | null | undefined) {
  if (!adIso) return "—";
  const bs = safeAdToBs(adIso);
  return bs ? `${formatBs(bs)} BS (${adIso})` : adIso;
}

interface ReadingDraft {
  closingMeter: string;
  testingLiters: string;
  unitPrice: string;
}

export default function FuelMeterShiftsPage() {
  const {
    activeBranchId,
    activeBranchName,
    isCompanyWideAdmin,
    includeAllBranches,
    setIncludeAllBranches,
    effectiveIncludeAllBranches,
    effectiveBranchId,
  } = useReportBranchScope();

  const scopeMissing = !effectiveIncludeAllBranches && !activeBranchId;

  const scopeParams = React.useMemo(
    () => ({
      branchId: effectiveBranchId,
      includeAllBranches: effectiveIncludeAllBranches,
    }),
    [effectiveBranchId, effectiveIncludeAllBranches]
  );

  const {
    data: shifts = [],
    isLoading,
    error,
    refetch,
  } = useGetFuelMeterShiftsQuery(scopeParams, { skip: scopeMissing });
  const { data: nozzles = [] } = useGetFuelNozzlesQuery(scopeParams, {
    skip: scopeMissing,
  });
  const { data: customers = [] } = useGetActiveCustomersQuery(undefined, {
    skip: scopeMissing,
  });

  const [openShift, { isLoading: opening }] = useOpenFuelMeterShiftMutation();
  const [saveReadings, { isLoading: savingReadings }] = useSaveFuelNozzleReadingsMutation();
  const [addCreditSlip, { isLoading: addingSlip }] = useAddFuelCreditSlipMutation();
  const [deleteCreditSlip] = useDeleteFuelCreditSlipMutation();
  const [closeShift, { isLoading: closing }] = useCloseFuelMeterShiftMutation();

  const [selectedShiftId, setSelectedShiftId] = React.useState<number | null>(null);
  const { triggerPrint, isPrinting } = usePrintDocument();
  const printCtx = useActiveCompanyPrintContext(!scopeMissing);
  const [invoiceSettings, setInvoiceSettings] =
    React.useState<CompanyInvoiceSettings | null>(null);

  React.useEffect(() => {
    const companyId = printCtx.company?.id;
    if (!companyId) return;
    let cancelled = false;
    companyInvoiceSettingsService
      .getSettings(companyId)
      .then((settings) => {
        if (!cancelled) setInvoiceSettings(settings);
      })
      .catch(() => {
        if (!cancelled) setInvoiceSettings(null);
      });
    return () => {
      cancelled = true;
    };
  }, [printCtx.company?.id]);

  const fuelPaperSize = invoiceSettings?.fuelPaperSize ?? "A4";
  const isThermalFuel =
    fuelPaperSize === "THERMAL_80MM" || fuelPaperSize === "THERMAL_58MM";
  const fuelPrintVariant = paperSizeToPrintVariant(fuelPaperSize);

  const customerMap = React.useMemo(() => {
    const map = new Map<number, string>();
    for (const c of customers) {
      map.set(c.id, `${c.name}${c.code ? ` (${c.code})` : ""}`);
    }
    return map;
  }, [customers]);

  const activeShift: FuelMeterShiftResponse | null = React.useMemo(() => {
    if (shifts.length === 0) return null;
    if (selectedShiftId != null) {
      const found = shifts.find((s) => s.id === selectedShiftId);
      if (found) return found;
    }
    return shifts.find((s) => s.status === "OPEN") ?? shifts[0] ?? null;
  }, [shifts, selectedShiftId]);

  const [drafts, setDrafts] = React.useState<Record<number, ReadingDraft>>({});
  const [isReadingsDirty, setIsReadingsDirty] = React.useState(false);
  const [cashCollected, setCashCollected] = React.useState("0");
  const [digitalCollected, setDigitalCollected] = React.useState("0");
  const [closingNotes, setClosingNotes] = React.useState("");
  const [closeConfirmVisible, setCloseConfirmVisible] = React.useState(false);

  const hydratedShiftKeyRef = React.useRef<string | null>(null);
  const isReadingsDirtyRef = React.useRef(false);
  const isTenderDirtyRef = React.useRef(false);
  const cashInputRef = React.useRef<HTMLInputElement>(null);
  const goBackBtnRef = React.useRef<HTMLButtonElement>(null);

  const updateReadingDraft = React.useCallback(
    (nozzleId: number, fallbackDraft: ReadingDraft, patch: Partial<ReadingDraft>) => {
      isReadingsDirtyRef.current = true;
      setIsReadingsDirty(true);
      setDrafts((prev) => ({
        ...prev,
        [nozzleId]: { ...(prev[nozzleId] ?? fallbackDraft), ...patch },
      }));
    },
    []
  );

  const updateCashCollected = React.useCallback((value: string) => {
    isTenderDirtyRef.current = true;
    setCashCollected(value);
  }, []);

  const updateDigitalCollected = React.useCallback((value: string) => {
    isTenderDirtyRef.current = true;
    setDigitalCollected(value);
  }, []);

  const updateClosingNotes = React.useCallback((value: string) => {
    isTenderDirtyRef.current = true;
    setClosingNotes(value);
  }, []);

  React.useEffect(() => {
    if (!activeShift) {
      hydratedShiftKeyRef.current = null;
      return;
    }
    const shiftKey = `${activeShift.id}:${activeShift.status}`;
    const isSameShiftState = hydratedShiftKeyRef.current === shiftKey;
    hydratedShiftKeyRef.current = shiftKey;

    if (!isSameShiftState || !isReadingsDirtyRef.current) {
      const nextDrafts: Record<number, ReadingDraft> = {};
      for (const r of activeShift.readings) {
        nextDrafts[r.nozzleId] = {
          closingMeter:
            r.closingMeter != null ? String(r.closingMeter) : String(r.openingMeter),
          testingLiters: String(r.testingLiters ?? 0),
          unitPrice: String(r.unitPrice ?? 0),
        };
      }
      setDrafts(nextDrafts);
      if (!isSameShiftState) {
        isReadingsDirtyRef.current = false;
        setIsReadingsDirty(false);
      }
    } else {
      setDrafts((prev) => {
        const next: Record<number, ReadingDraft> = { ...prev };
        for (const r of activeShift.readings) {
          const existing = next[r.nozzleId];
          next[r.nozzleId] = existing
            ? { ...existing, unitPrice: String(r.unitPrice ?? 0) }
            : {
                closingMeter:
                  r.closingMeter != null ? String(r.closingMeter) : String(r.openingMeter),
                testingLiters: String(r.testingLiters ?? 0),
                unitPrice: String(r.unitPrice ?? 0),
              };
        }
        return next;
      });
    }

    if (!isSameShiftState || !isTenderDirtyRef.current) {
      setCashCollected(String(activeShift.totalCashCollected ?? 0));
      setDigitalCollected(String(activeShift.totalDigitalCollected ?? 0));
      setClosingNotes(activeShift.notes ?? "");
      if (!isSameShiftState) {
        isTenderDirtyRef.current = false;
        setCloseConfirmVisible(false);
      }
    }
  }, [activeShift]);

  const [openModalVisible, setOpenModalVisible] = React.useState(false);
  const [shiftDate, setShiftDate] = React.useState(() => new Date().toISOString().slice(0, 10));
  const [shiftName, setShiftName] = React.useState<FuelShiftName>("MORNING");
  const [attendantName, setAttendantName] = React.useState("");
  const [shiftNotes, setShiftNotes] = React.useState("");

  const [slipNo, setSlipNo] = React.useState("");
  const [slipCustomerId, setSlipCustomerId] = React.useState("");
  const [slipVehicleNo, setSlipVehicleNo] = React.useState("");
  const [slipDriver] = React.useState("");
  const [slipFuelItemId, setSlipFuelItemId] = React.useState("");
  const [slipLiters, setSlipLiters] = React.useState("");
  const [slipPrice, setSlipPrice] = React.useState("");

  const fuelOptions = React.useMemo(() => {
    const map = new Map<number, { id: number; name: string; unitPrice: number }>();
    for (const n of nozzles) {
      if (!map.has(n.fuelItemId)) {
        map.set(n.fuelItemId, {
          id: n.fuelItemId,
          name: n.fuelItemName ?? `Item #${n.fuelItemId}`,
          unitPrice: Number(n.unitPrice ?? 0),
        });
      }
    }
    return Array.from(map.values());
  }, [nozzles]);

  React.useEffect(() => {
    const firstFuel = fuelOptions[0];
    if (!slipFuelItemId && firstFuel) {
      setSlipFuelItemId(String(firstFuel.id));
      setSlipPrice(String(firstFuel.unitPrice));
    }
    const firstCustomer = customers[0];
    if (!slipCustomerId && firstCustomer) {
      setSlipCustomerId(String(firstCustomer.id));
    }
  }, [fuelOptions, customers, slipFuelItemId, slipCustomerId]);

  const computedReadings = React.useMemo(() => {
    if (!activeShift) return [];
    return activeShift.readings.map((r) => {
      const d = drafts[r.nozzleId];
      const closingNum = Number(d?.closingMeter ?? r.closingMeter ?? r.openingMeter);
      const testingNum = Number(d?.testingLiters ?? r.testingLiters ?? 0);
      const priceNum = Number(r.unitPrice ?? d?.unitPrice ?? 0);
      const gross = Math.max(0, (Number.isFinite(closingNum) ? closingNum : 0) - Number(r.openingMeter));
      const testing = Number.isFinite(testingNum) ? Math.max(0, testingNum) : 0;
      const net = Math.max(0, gross - testing);
      const amount = net * (Number.isFinite(priceNum) ? priceNum : 0);
      return {
        ...r,
        draftClosing: closingNum,
        draftTesting: testing,
        draftPrice: priceNum,
        calcGross: gross,
        calcNet: net,
        calcAmount: amount,
      };
    });
  }, [activeShift, drafts]);

  const totalGross = computedReadings.reduce((s, r) => s + r.calcGross, 0);
  const totalTesting = computedReadings.reduce((s, r) => s + r.draftTesting, 0);
  const totalNet = computedReadings.reduce((s, r) => s + r.calcNet, 0);
  const totalSales = computedReadings.reduce((s, r) => s + r.calcAmount, 0);
  const totalCredit = activeShift
    ? activeShift.creditSlips.reduce((s, c) => s + Number(c.amount ?? 0), 0)
    : 0;
  const cashNum = Number(cashCollected) || 0;
  const digitalNum = Number(digitalCollected) || 0;
  const expectedCashDigital = Math.max(0, totalSales - totalCredit);
  const enteredCashDigital = cashNum + digitalNum;
  const shortOver = enteredCashDigital + totalCredit - totalSales;
  const hasClosingVariance = Math.abs(shortOver) > 0.01;
  const isZeroCollectionWithExpected =
    cashNum === 0 && digitalNum === 0 && expectedCashDigital > 0;

  const hasInvalidReading = computedReadings.some(
    (r) => Number.isFinite(r.draftClosing) && r.draftClosing < Number(r.openingMeter)
  );

  const slipPreviewAmount = React.useMemo(() => {
    const liters = Number(slipLiters) || 0;
    const price = Number(slipPrice) || 0;
    return liters * price;
  }, [slipLiters, slipPrice]);

  const cashVarianceAbs = Math.abs(shortOver);

  const canWrite =
    !effectiveIncludeAllBranches &&
    activeBranchId != null &&
    activeShift?.status === "OPEN";

  const handleOpenShift = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeBranchId) {
      toast.error("Select an active branch before opening a shift.");
      return;
    }
    try {
      const created = await openShift({
        branchId: activeBranchId,
        shiftDate,
        shiftName,
        attendantName: attendantName.trim() || undefined,
        notes: shiftNotes.trim() || undefined,
      }).unwrap();
      setSelectedShiftId(created.id);
      setOpenModalVisible(false);
      toast.success(`Shift ${created.shiftNumber} opened.`);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to open fuel shift."));
    }
  };

  const buildReadingPayload = () =>
    computedReadings.map((r) => ({
      nozzleId: r.nozzleId,
      closingMeter: r.draftClosing,
      testingLiters: r.draftTesting,
    }));

  const handleSaveReadings = async () => {
    if (!activeShift) return;
    try {
      await saveReadings({
        shiftId: activeShift.id,
        readings: buildReadingPayload(),
      }).unwrap();
      isReadingsDirtyRef.current = false;
      setIsReadingsDirty(false);
      toast.success("Meter readings saved.");
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to save readings."));
    }
  };

  const handleAddCreditSlip = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeShift) return;
    try {
      await addCreditSlip({
        shiftId: activeShift.id,
        body: {
          slipNo: slipNo.trim(),
          customerId: Number(slipCustomerId),
          vehicleNo: slipVehicleNo.trim(),
          driverName: slipDriver.trim() || undefined,
          fuelItemId: Number(slipFuelItemId),
          liters: Number(slipLiters),
          unitPrice: Number(slipPrice),
        },
      }).unwrap();
      setSlipNo("");
      setSlipVehicleNo("");
      setSlipLiters("");
      toast.success("Vehicle credit slip added.");
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to add credit slip."));
    }
  };

  const executeCloseShift = async () => {
    if (!activeShift) return;
    try {
      await closeShift({
        shiftId: activeShift.id,
        body: {
          cashCollected: cashNum,
          digitalCollected: digitalNum,
          readings: buildReadingPayload(),
          notes: closingNotes.trim() || undefined,
        },
      }).unwrap();
      isReadingsDirtyRef.current = false;
      setIsReadingsDirty(false);
      isTenderDirtyRef.current = false;
      setCloseConfirmVisible(false);
      toast.success(`Shift ${activeShift.shiftNumber} closed and posted to Inventory, AR & Finance.`);
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to close fuel shift."));
    }
  };

  const handleCloseShift = async () => {
    if (!activeShift) return;
    setCloseConfirmVisible(true);
  };

  const handlePostAnywayWithVariance = async () => {
    if (hasClosingVariance && !closingNotes.trim()) {
      toast.error("Please enter Closing Remarks before posting a shift with variance.");
      return;
    }
    await executeCloseShift();
  };

  const handleGoBackToCollection = () => {
    setCloseConfirmVisible(false);
    setTimeout(() => {
      cashInputRef.current?.focus();
      cashInputRef.current?.select();
    }, 50);
  };

  return (
    <div className="space-y-6 p-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Meter Shift Closing</h1>
          <p className="text-sm text-muted-foreground">
            Reconcile nozzle closing meters, testing return fuel, vehicle credit slips, and cash/digital collections.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <BranchScopeBadge
            activeBranchId={activeBranchId}
            activeBranchName={activeBranchName}
            isConsolidated={effectiveIncludeAllBranches}
          />
          {isCompanyWideAdmin && (
            <ConsolidatedBranchToggle
              checked={includeAllBranches}
              onCheckedChange={setIncludeAllBranches}
            />
          )}
          <Button variant="outline" size="sm" onClick={() => refetch()}>
            <RefreshCw className="mr-1.5 h-4 w-4" />
            Refresh
          </Button>
          <Button
            variant="outline"
            size="sm"
            disabled={!activeShift || scopeMissing || isPrinting}
            onClick={() => triggerPrint({ variant: fuelPrintVariant, delayMs: 80 })}
          >
            <Printer className="mr-1.5 h-4 w-4" />
            Print Shift Sheet
          </Button>
          <Button
            size="sm"
            disabled={effectiveIncludeAllBranches || !activeBranchId}
            onClick={() => setOpenModalVisible(true)}
          >
            <Plus className="mr-1.5 h-4 w-4" />
            Open New Shift
          </Button>
        </div>
      </div>

      {scopeMissing && <BranchRequiredBanner />}
      {error && <ReportErrorBanner error={error} onRetry={refetch} />}

      {!scopeMissing && activeShift && (
        <div className="space-y-6">
          <Card className="border-primary/20">
            <CardHeader className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between pb-3">
              <div className="flex flex-wrap items-center gap-2">
                <Calculator className="h-5 w-5 text-primary" />
                <CardTitle className="text-base">
                  {activeShift.shiftNumber} · {activeShift.shiftName}
                </CardTitle>
                <Badge variant={activeShift.status === "OPEN" ? "secondary" : "default"}>
                  {activeShift.status}
                </Badge>
              </div>
              <div className="text-xs text-muted-foreground">
                {fmtDualDate(activeShift.shiftDate)}
                {activeShift.attendantName ? ` · Attendant: ${activeShift.attendantName}` : ""}
              </div>
            </CardHeader>
            <CardContent className="grid grid-cols-2 gap-3 sm:grid-cols-5">
              <div className="rounded-md border p-3">
                <div className="text-xs text-muted-foreground">Gross Metered</div>
                <div className="text-lg font-bold font-mono">{fmtQty(totalGross)} L</div>
              </div>
              <div className="rounded-md border p-3">
                <div className="text-xs text-muted-foreground">Testing (Returned)</div>
                <div className="text-lg font-bold font-mono text-amber-600">
                  {fmtQty(totalTesting)} L
                </div>
              </div>
              <div className="rounded-md border p-3">
                <div className="text-xs text-muted-foreground">Net Billable</div>
                <div className="text-lg font-bold font-mono text-primary">
                  {fmtQty(totalNet)} L
                </div>
              </div>
              <div className="rounded-md border p-3">
                <div className="text-xs text-muted-foreground">Total Fuel Sales</div>
                <div className="text-lg font-bold font-mono">NPR {fmtMoney(totalSales)}</div>
              </div>
              <div className="rounded-md border p-3">
                <div className="text-xs text-muted-foreground">Credit Slips</div>
                <div className="text-lg font-bold font-mono">NPR {fmtMoney(totalCredit)}</div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between space-y-0 pb-3">
              <CardTitle className="text-base">Nozzle Meter Readings</CardTitle>
              {canWrite && (
                <Button
                  size="sm"
                  variant="outline"
                  disabled={savingReadings || hasInvalidReading}
                  onClick={handleSaveReadings}
                >
                  <Save className="mr-1.5 h-4 w-4" />
                  Save Readings
                  {isReadingsDirty && (
                    <Badge variant="secondary" className="ml-2 h-6 px-1.5 text-[10px]">
                      Unsaved changes
                    </Badge>
                  )}
                </Button>
              )}
            </CardHeader>
            <CardContent className="p-0">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Nozzle</TableHead>
                    <TableHead>Fuel</TableHead>
                    <TableHead className="text-right">Opening</TableHead>
                    <TableHead className="text-right w-[140px]">Closing</TableHead>
                    <TableHead className="text-right w-[120px]">Testing (L)</TableHead>
                    <TableHead className="text-right">Net Liters</TableHead>
                    <TableHead className="text-right">Rate (NPR)</TableHead>
                    <TableHead className="text-right">Amount (NPR)</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {computedReadings.map((r) => {
                    const draft = drafts[r.nozzleId] ?? {
                      closingMeter: String(r.openingMeter),
                      testingLiters: "0",
                      unitPrice: String(r.unitPrice),
                    };
                    return (
                      <TableRow key={r.id}>
                        <TableCell>
                          <div className="font-medium">{r.nozzleCode} · {r.nozzleName}</div>
                          <div className="text-xs text-muted-foreground">{r.dispenserName ?? r.tankCode}</div>
                        </TableCell>
                        <TableCell className="text-sm">{r.fuelItemName ?? "—"}</TableCell>
                        <TableCell className="text-right font-mono text-sm">
                          {fmtQty(r.openingMeter)}
                        </TableCell>
                        <TableCell className="text-right">
                          {canWrite ? (
                            <Input
                              type="number"
                              step="0.001"
                              onWheel={(e) => e.currentTarget.blur()}
                              className={`h-8 text-right font-mono ${
                                Number.isFinite(r.draftClosing) &&
                                r.draftClosing < Number(r.openingMeter)
                                  ? "border-rose-500 focus:border-rose-500"
                                  : ""
                              }`}
                              value={draft.closingMeter}
                              onChange={(e) =>
                                updateReadingDraft(r.nozzleId, draft, {
                                  closingMeter: e.target.value,
                                })
                              }
                            />
                          ) : (
                            <span className="font-mono text-sm">{fmtQty(r.closingMeter)}</span>
                          )}
                          {Number.isFinite(r.draftClosing) &&
                            r.draftClosing < Number(r.openingMeter) && (
                            <p className="text-[10px] text-rose-600 mt-1 text-right">
                              Closing &lt; Opening
                            </p>
                          )}
                        </TableCell>
                        <TableCell className="text-right">
                          {canWrite ? (
                            <Input
                              type="number"
                              step="0.001"
                              min="0"
                              onWheel={(e) => e.currentTarget.blur()}
                              className="h-8 text-right font-mono"
                              value={draft.testingLiters}
                              onChange={(e) =>
                                updateReadingDraft(r.nozzleId, draft, {
                                  testingLiters: e.target.value,
                                })
                              }
                            />
                          ) : (
                            <span className="font-mono text-sm">{fmtQty(r.testingLiters)}</span>
                          )}
                        </TableCell>
                        <TableCell className="text-right font-mono text-sm font-semibold">
                          {fmtQty(r.calcNet)}
                        </TableCell>
                        <TableCell className="text-right font-mono text-sm">
                          {fmtMoney(r.draftPrice)}
                        </TableCell>
                        <TableCell className="text-right font-mono text-sm font-semibold">
                          {fmtMoney(r.calcAmount)}
                        </TableCell>
                      </TableRow>
                    );
                  })}
                </TableBody>
              </Table>
            </CardContent>
          </Card>

          <div className="grid gap-6 lg:grid-cols-3">
            <Card className="lg:col-span-2">
              <CardHeader className="flex flex-row items-center gap-2 pb-3">
                <Truck className="h-5 w-5 text-primary" />
                <CardTitle className="text-base">Vehicle-Wise Credit Slips (कुप्पन)</CardTitle>
              </CardHeader>
              <CardContent className="space-y-4">
                {canWrite && (
                  <form
                    onSubmit={handleAddCreditSlip}
                    className="grid grid-cols-2 gap-2 sm:grid-cols-6 items-end rounded-md border p-3 bg-muted/20"
                  >
                    <div className="space-y-1">
                      <Label className="text-xs">Slip #</Label>
                      <Input
                        className="h-8"
                        value={slipNo}
                        onChange={(e) => setSlipNo(e.target.value)}
                        placeholder="SLP-101"
                        required
                      />
                    </div>
                    <div className="space-y-1 sm:col-span-2">
                      <Label className="text-xs">Customer Account</Label>
                      <Select value={slipCustomerId} onValueChange={setSlipCustomerId} required>
                        <SelectTrigger className="h-8">
                          <SelectValue placeholder="Customer" />
                        </SelectTrigger>
                        <SelectContent>
                          {customers.map((c) => (
                            <SelectItem key={c.id} value={String(c.id)}>
                              {c.name} ({c.code})
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    </div>
                    <div className="space-y-1">
                      <Label className="text-xs">Vehicle No.</Label>
                      <Input
                        className="h-8"
                        value={slipVehicleNo}
                        onChange={(e) => setSlipVehicleNo(e.target.value)}
                        placeholder="Ba 2 Kha 4412"
                        required
                      />
                    </div>
                    <div className="space-y-1">
                      <Label className="text-xs">Fuel</Label>
                      <Select
                        value={slipFuelItemId}
                        onValueChange={(val) => {
                          setSlipFuelItemId(val);
                          const f = fuelOptions.find((x) => String(x.id) === val);
                          if (f) setSlipPrice(String(f.unitPrice));
                        }}
                        required
                      >
                        <SelectTrigger className="h-8">
                          <SelectValue placeholder="Fuel" />
                        </SelectTrigger>
                        <SelectContent>
                          {fuelOptions.map((f) => (
                            <SelectItem key={f.id} value={String(f.id)}>
                              {f.name}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    </div>
                    <div className="flex gap-1.5 items-end">
                      <div className="space-y-1 flex-1">
                        <Label className="text-xs">Liters</Label>
                        <Input
                          type="number"
                          step="0.001"
                          min="0.001"
                          onWheel={(e) => e.currentTarget.blur()}
                          className="h-8"
                          value={slipLiters}
                          onChange={(e) => setSlipLiters(e.target.value)}
                          required
                        />
                        {slipPreviewAmount > 0 && (
                          <div className="text-[10px] text-muted-foreground mt-0.5">
                            ~ NPR {fmtMoney(slipPreviewAmount)}
                          </div>
                        )}
                      </div>
                      <Button type="submit" size="sm" className="h-8" disabled={addingSlip}>
                        Add
                      </Button>
                    </div>
                  </form>
                )}

                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>Slip #</TableHead>
                      <TableHead>Vehicle / Driver</TableHead>
                      <TableHead>Fuel</TableHead>
                      <TableHead className="text-right">Liters</TableHead>
                      <TableHead className="text-right">Amount (NPR)</TableHead>
                      <TableHead className="text-right">Invoice / Action</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {activeShift.creditSlips.length === 0 ? (
                      <TableRow>
                        <TableCell colSpan={6} className="py-6 text-center text-muted-foreground">
                          No credit slips recorded for this shift.
                        </TableCell>
                      </TableRow>
                    ) : (
                      activeShift.creditSlips.map((slip) => (
                        <TableRow key={slip.id}>
                          <TableCell className="font-medium text-xs">{slip.slipNo}</TableCell>
                          <TableCell>
                            <div className="text-sm font-medium">{slip.vehicleNo}</div>
                            <div className="text-xs text-muted-foreground">
                              {customerMap.get(slip.customerId) ?? `Customer #${slip.customerId}`}
                              {slip.driverName ? ` · ${slip.driverName}` : ""}
                            </div>
                          </TableCell>
                          <TableCell className="text-xs">{slip.fuelItemName ?? `#${slip.fuelItemId}`}</TableCell>
                          <TableCell className="text-right font-mono text-sm">
                            {fmtQty(slip.liters)}
                          </TableCell>
                          <TableCell className="text-right font-mono text-sm font-semibold">
                            {fmtMoney(slip.amount)}
                          </TableCell>
                          <TableCell className="text-right">
                            {slip.salesInvoiceId ? (
                              <Badge variant="outline">Inv #{slip.salesInvoiceId}</Badge>
                            ) : canWrite ? (
                              <Button
                                variant="ghost"
                                size="icon"
                                onClick={() =>
                                  deleteCreditSlip({ shiftId: activeShift.id, slipId: slip.id })
                                }
                              >
                                <Trash2 className="h-4 w-4 text-destructive" />
                              </Button>
                            ) : (
                              "—"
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
              <CardHeader className="pb-3">
                <CardTitle className="text-base">Tender Summary &amp; Closing</CardTitle>
              </CardHeader>
              <CardContent className="space-y-4">
                <div className="space-y-1.5 text-sm">
                  <div className="flex justify-between">
                    <span className="text-muted-foreground">Total Billable Sales:</span>
                    <span className="font-mono font-semibold">NPR {fmtMoney(totalSales)}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-muted-foreground">Less Credit Slips:</span>
                    <span className="font-mono">- NPR {fmtMoney(totalCredit)}</span>
                  </div>
                  <div className="flex justify-between border-t pt-1.5 font-medium">
                    <span>Expected Cash + Digital:</span>
                    <span className="font-mono">
                      NPR {fmtMoney(expectedCashDigital)}
                    </span>
                  </div>
                </div>

                <div className="space-y-3">
                  <div className="space-y-1">
                    <Label>Cash Collected (NPR)</Label>
                    <div className="flex items-end gap-2">
                      <Input
                        ref={cashInputRef}
                        type="number"
                        step="0.01"
                        min="0"
                        onWheel={(e) => e.currentTarget.blur()}
                        disabled={!canWrite}
                        value={cashCollected}
                        onChange={(e) => updateCashCollected(e.target.value)}
                        className="flex-1"
                      />
                      {canWrite && (
                        <Button
                          type="button"
                          size="sm"
                          disabled={!canWrite || expectedCashDigital <= digitalNum}
                          onClick={() =>
                            setCashCollected(
                              String(Math.max(0, expectedCashDigital - digitalNum))
                            )
                          }
                        >
                          Fill Expected
                        </Button>
                      )}
                    </div>
                  </div>
                  <div className="space-y-1">
                    <Label>QR / Card / Digital (NPR)</Label>
                    <Input
                      type="number"
                      step="0.01"
                      min="0"
                      onWheel={(e) => e.currentTarget.blur()}
                      disabled={!canWrite}
                      value={digitalCollected}
                      onChange={(e) => updateDigitalCollected(e.target.value)}
                    />
                  </div>
                  <div className="space-y-1">
                    <Label>Closing Remarks</Label>
                    <Input
                      disabled={!canWrite}
                      value={closingNotes}
                      onChange={(e) => updateClosingNotes(e.target.value)}
                      placeholder="Shift handover notes"
                    />
                  </div>
                </div>

                <div className="rounded-md border p-3 flex items-center justify-between text-sm">
                  <span className="font-medium">Cash Short / Over:</span>
                  <span
                    className={`font-mono font-bold ${
                      shortOver < -0.01 ? "text-rose-600" : "text-emerald-600"
                    }`}
                  >
                    {shortOver > 0 ? "+" : ""}
                    NPR {fmtMoney(shortOver)}
                  </span>
                </div>

                {canWrite && (
                  <Button className="w-full" disabled={closing} onClick={handleCloseShift}>
                    <CheckCircle2 className="mr-2 h-4 w-4" />
                    Close &amp; Post Shift
                  </Button>
                )}
              </CardContent>
            </Card>
          </div>
        </div>
      )}

      {!scopeMissing && (
        <Card>
          <CardHeader className="pb-3">
            <CardTitle className="text-base">Meter Shift History</CardTitle>
          </CardHeader>
          <CardContent className="p-0">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Shift #</TableHead>
                  <TableHead>Date (BS / AD)</TableHead>
                  {effectiveIncludeAllBranches && <TableHead>Branch</TableHead>}
                  <TableHead>Shift / Attendant</TableHead>
                  <TableHead className="text-right">Net Liters</TableHead>
                  <TableHead className="text-right">Total Sales</TableHead>
                  <TableHead className="text-right">Short/Over</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead className="text-right">Inspect</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {isLoading ? (
                  <TableRow>
                    <TableCell colSpan={9} className="py-8 text-center text-muted-foreground">
                      Loading shifts...
                    </TableCell>
                  </TableRow>
                ) : shifts.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={9} className="py-8 text-center text-muted-foreground">
                      No fuel meter shifts yet. Open a new shift above to start shift accounting.
                    </TableCell>
                  </TableRow>
                ) : (
                  shifts.map((s) => (
                    <TableRow
                      key={s.id}
                      className={activeShift?.id === s.id ? "bg-primary/5 border-l-2 border-primary" : undefined}
                    >
                      <TableCell className="font-medium text-xs">{s.shiftNumber}</TableCell>
                      <TableCell className="text-xs">{fmtDualDate(s.shiftDate)}</TableCell>
                      {effectiveIncludeAllBranches && (
                        <TableCell className="text-xs">{s.branchName ?? `#${s.branchId}`}</TableCell>
                      )}
                      <TableCell className="text-xs">
                        {s.shiftName}
                        {s.attendantName ? ` · ${s.attendantName}` : ""}
                      </TableCell>
                      <TableCell className="text-right font-mono text-sm">
                        {fmtQty(s.totalNetLiters)} L
                      </TableCell>
                      <TableCell className="text-right font-mono text-sm font-semibold">
                        NPR {fmtMoney(s.totalSalesAmount)}
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs">
                        NPR {fmtMoney(s.cashShortOver)}
                      </TableCell>
                      <TableCell>
                        <Badge variant={s.status === "OPEN" ? "secondary" : "default"}>
                          {s.status}
                        </Badge>
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => setSelectedShiftId(s.id)}
                        >
                          View
                        </Button>
                        {s.status === "POSTED" && (
                          <Button
                            variant="ghost"
                            size="icon"
                            onClick={(e) => {
                              e.preventDefault();
                              setSelectedShiftId(s.id);
                              triggerPrint({ variant: fuelPrintVariant, delayMs: 80 });
                            }}
                            title="Print shift sheet"
                          >
                            <Printer className="h-4 w-4" />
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
      )}

      <Dialog open={openModalVisible} onOpenChange={setOpenModalVisible}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Open Fuel Meter Shift</DialogTitle>
          </DialogHeader>
          <form onSubmit={handleOpenShift} className="space-y-4">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1.5">
                <Label>Shift Date</Label>
                <Input
                  type="date"
                  value={shiftDate}
                  onChange={(e) => setShiftDate(e.target.value)}
                  required
                />
              </div>
              <div className="space-y-1.5">
                <Label>Shift Name</Label>
                <Select
                  value={shiftName}
                  onValueChange={(v) => setShiftName(v as FuelShiftName)}
                >
                  <SelectTrigger>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="MORNING">Morning</SelectItem>
                    <SelectItem value="EVENING">Evening</SelectItem>
                    <SelectItem value="NIGHT">Night</SelectItem>
                  </SelectContent>
                </Select>
              </div>
            </div>
            <div className="space-y-1.5">
              <Label>Attendant / Pump Operator</Label>
              <Input
                value={attendantName}
                onChange={(e) => setAttendantName(e.target.value)}
                placeholder="Shift attendant name"
              />
            </div>
            <div className="space-y-1.5">
              <Label>Opening Notes</Label>
              <Input
                value={shiftNotes}
                onChange={(e) => setShiftNotes(e.target.value)}
                placeholder="Optional handover notes"
              />
            </div>
            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => setOpenModalVisible(false)}
              >
                Cancel
              </Button>
              <Button type="submit" disabled={opening}>
                Open Shift
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

            <Dialog open={closeConfirmVisible} onOpenChange={setCloseConfirmVisible}>
        <DialogContent
          className="w-[95vw] sm:max-w-lg p-0 overflow-hidden"
          onOpenAutoFocus={(e) => {
            e.preventDefault();
            goBackBtnRef.current?.focus();
          }}
        >
          {/* Header */}
          <div className="px-6 pt-5 pb-4 border-b bg-muted/30">
            <div className="flex items-center gap-2 mb-1">
              {hasClosingVariance || isReadingsDirty || cashVarianceAbs > 500 ? (
                <div className="flex items-center gap-1 px-2 py-0.5 rounded-full bg-amber-100 text-amber-800 text-xs font-medium border border-amber-200 dark:bg-amber-900/30 dark:text-amber-200 dark:border-amber-800">
                  <AlertTriangle className="h-3 w-3" />
                  {isReadingsDirty ? "Unsaved Readings" : cashVarianceAbs > 500 ? "Variance Threshold" : "Review Required"}
                </div>
              ) : (
                <div className="flex items-center gap-1 px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 text-xs font-medium border border-emerald-200 dark:bg-emerald-900/30 dark:text-emerald-200 dark:border-emerald-800">
                  <CheckCircle2 className="h-3 w-3" />
                  Ready to Post
                </div>
              )}
            </div>
            <DialogTitle className="text-lg font-bold leading-none">
              Confirm &amp; Post Shift
            </DialogTitle>
            <p className="text-xs text-muted-foreground mt-0.5 flex items-center gap-1.5 tabular-nums">
              <span className="font-medium">{activeShift?.shiftNumber ?? "—"}</span>
              <span className="text-gray-400">·</span>
              <span>{fmtDualDate(activeShift?.shiftDate ?? "")}</span>
              {activeShift?.attendantName && (
                <>
                  <span className="text-gray-400">·</span>
                  <span>Attendant: {activeShift.attendantName}</span>
                </>
              )}
            </p>
          </div>

          {/* Body */}
          <div className="max-h-[65vh] overflow-y-auto px-6 py-4 space-y-4">
            {/* Alert banners */}
            {isReadingsDirty && (
              <div className="border-l-4 border-amber-500 bg-amber-50/60 rounded-md px-3.5 py-2.5 text-xs text-amber-800 dark:bg-amber-900/20 dark:text-amber-200 dark:border-amber-500">
                Unsaved meter readings will be saved and posted together with this shift.
              </div>
            )}
            {cashVarianceAbs > 500 && (
              <div className="border-l-4 border-rose-500 bg-rose-50/60 rounded-md px-3.5 py-2.5 text-xs text-rose-800 dark:bg-rose-900/20 dark:text-rose-200 dark:border-rose-500">
                Cash variance of <span className="font-bold tabular-nums">NPR {fmtMoney(cashVarianceAbs)}</span> exceeds the NPR 500.00 threshold.
              </div>
            )}
            {isZeroCollectionWithExpected && (
              <div className="border-l-4 border-rose-500 bg-rose-50/60 rounded-md px-3.5 py-2.5 text-xs text-rose-800 dark:bg-rose-900/20 dark:text-rose-200 dark:border-rose-500">
                No cash or digital collection entered. Are you sure you want to close this shift with NPR 0.00 collected?
              </div>
            )}

            {/* Structured financial breakdown card */}
            <Card className="rounded-lg border bg-card divide-y">
              <CardContent className="px-4 py-3 space-y-3">
                {/* Sales & Deductions */}
                <div className="space-y-1.5">
                  <p className="text-[10px] uppercase tracking-wider text-muted-foreground font-semibold">Sales &amp; Deductions</p>
                  <div className="flex items-center justify-between text-sm">
                    <span className="text-muted-foreground">Total Net Liters</span>
                    <span className="font-mono font-medium tabular-nums">{fmtQty(totalNet)} L</span>
                  </div>
                  <div className="flex items-center justify-between text-sm">
                    <span className="text-muted-foreground">Total Meter Sales</span>
                    <span className="font-mono font-medium tabular-nums">NPR {fmtMoney(totalSales)}</span>
                  </div>
                  <div className="flex items-center justify-between text-sm">
                    <span className="text-muted-foreground">Less Credit Slips</span>
                    <span className="font-mono font-medium tabular-nums">- NPR {fmtMoney(totalCredit)}</span>
                  </div>
                </div>

                {/* Expected vs. Collected */}
                <div className="border-t pt-2 space-y-1.5">
                  <p className="text-[10px] uppercase tracking-wider text-muted-foreground font-semibold">Expected vs. Collected</p>
                  <div className="flex items-center justify-between text-sm font-semibold">
                    <span className="text-muted-foreground">Expected Cash + Digital</span>
                    <span className="font-mono tabular-nums">NPR {fmtMoney(expectedCashDigital)}</span>
                  </div>
                  <div className="flex items-center justify-between text-sm">
                    <span className="text-muted-foreground">Actual Cash Collected</span>
                    <span className="font-mono tabular-nums">NPR {fmtMoney(cashNum)}</span>
                  </div>
                  <div className="flex items-center justify-between text-sm">
                    <span className="text-muted-foreground">Digital / QR Collected</span>
                    <span className="font-mono tabular-nums">NPR {fmtMoney(digitalNum)}</span>
                  </div>
                </div>

                {/* Variance row */}
                <div className={`pt-2 border-t ${shortOver < -0.01 ? "bg-rose-50/60 dark:bg-rose-950/30" : "bg-emerald-50/60 dark:bg-emerald-950/30"} rounded-md p-2`}>
                  <div className="flex items-center justify-between text-sm font-bold">
                    <span>Cash Short / Over</span>
                    <Badge
                      variant={shortOver < -0.01 ? "destructive" : "default"}
                      className="text-xs px-2 py-0.5 uppercase tracking-tighter"
                    >
                      {shortOver < -0.01 ? "SHORT" : shortOver > 0.01 ? "OVER" : "BALANCED"}
                    </Badge>
                  </div>
                  <div className="flex items-center justify-between text-sm mt-0.5 tabular-nums">
                    <span className={`font-bold ${shortOver < -0.01 ? "text-rose-600 dark:text-rose-400" : "text-emerald-600 dark:text-emerald-400"}`}>
                      {shortOver > 0 ? "+" : ""}
                      NPR {fmtMoney(shortOver)}
                    </span>
                  </div>
                </div>
              </CardContent>
            </Card>

            {/* Closing Remarks */}
            {hasClosingVariance && (
              <div className="space-y-1.5">
                <Label htmlFor="variance-closing-remarks">
                  Closing Remarks {cashVarianceAbs > 500 ? <span className="text-red-600">*</span> : ""}
                </Label>
                <Input
                  id="variance-closing-remarks"
                  value={closingNotes}
                  onChange={(e) => updateClosingNotes(e.target.value)}
                  placeholder="Explain cash short/over reason or shift note..."
                  className="h-9 text-sm"
                />
                {cashVarianceAbs > 500 && !closingNotes.trim() && (
                  <p className="text-xs text-red-600 dark:text-red-400">
                    Closing Remarks are required when cash variance exceeds NPR 500.00.
                  </p>
                )}
              </div>
            )}
          </div>

          {/* Footer */}
          <div className="px-6 py-4 border-t bg-muted/20 flex items-center justify-end gap-3">
            <Button
              ref={goBackBtnRef}
              type="button"
              variant="outline"
              onClick={handleGoBackToCollection}
            >
              Go Back & Edit
            </Button>
            {hasClosingVariance || cashVarianceAbs > 500 ? (
              <Button
                type="button"
                variant="destructive"
                disabled={
                  closing ||
                  (cashVarianceAbs > 500 && !closingNotes.trim())
                }
                onClick={handlePostAnywayWithVariance}
              >
                {closing ? (
                  <>
                    <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                    Posting...
                  </>
                ) : (
                  "Post Anyway with Variance"
                )}
              </Button>
            ) : (
              <Button
                type="button"
                variant="default"
                disabled={closing}
                onClick={executeCloseShift}
              >
                {closing ? (
                  <>
                    <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                    Posting...
                  </>
                ) : (
                  "Confirm & Post Shift"
                )}
              </Button>
            )}
          </div>
        </DialogContent>
      </Dialog>

      <PrintPortal variant={fuelPrintVariant} enabled={!!activeShift && !scopeMissing}>
        {activeShift && isThermalFuel ? (
          <div className="space-y-2 text-[10px] font-mono text-black bg-white">
            <PrintDocumentHeader
              company={printCtx.company}
              municipalityName={printCtx.municipalityName}
              districtName={printCtx.districtName}
              fiscalYear={printCtx.fiscalYearName}
              documentTitle="Shift Closing Slip"
              documentSubtitle={`Fuel · ${activeShift.branchName ?? activeBranchName ?? "Branch"}`}
              variant="thermal"
              primaryColor={invoiceSettings?.primaryColor}
              logoUrl={invoiceSettings?.logoUrl}
            />

            <div className="space-y-0.5 border-b border-dashed border-slate-400 pb-1.5">
              <div className="flex justify-between">
                <span>Shift #:</span>
                <span className="font-bold">{activeShift.shiftNumber}</span>
              </div>
              <div className="flex justify-between">
                <span>Date:</span>
                <span>{fmtDualDate(activeShift.shiftDate)}</span>
              </div>
              <div className="flex justify-between">
                <span>Slot / Status:</span>
                <span>{activeShift.shiftName} ({activeShift.status})</span>
              </div>
              <div className="flex justify-between">
                <span>Attendant:</span>
                <span>{activeShift.attendantName || "—"}</span>
              </div>
            </div>

            <div className="space-y-1 border-b border-dashed border-slate-400 pb-1.5">
              <div className="font-bold uppercase">Nozzle Readings</div>
              {computedReadings.map((r) => (
                <div key={`th-r-${r.id}`} className="border-b border-dotted border-slate-300 pb-1 last:border-b-0">
                  <div className="font-semibold">
                    {r.nozzleCode} ({r.fuelItemName ?? "Fuel"})
                  </div>
                  <div className="flex justify-between">
                    <span>
                      {fmtQty(r.openingMeter)} → {fmtQty(r.draftClosing)} (Test {fmtQty(r.draftTesting)})
                    </span>
                    <span className="font-semibold">{fmtQty(r.calcNet)} L</span>
                  </div>
                  <div className="flex justify-between">
                    <span>@ NPR {fmtMoney(r.draftPrice)}</span>
                    <span className="font-bold">NPR {fmtMoney(r.calcAmount)}</span>
                  </div>
                </div>
              ))}
              <div className="flex justify-between font-bold pt-1 border-t border-slate-400">
                <span>Net: {fmtQty(totalNet)} L</span>
                <span>NPR {fmtMoney(totalSales)}</span>
              </div>
            </div>

            {activeShift.creditSlips.length > 0 && (
              <div className="space-y-1 border-b border-dashed border-slate-400 pb-1.5">
                <div className="font-bold uppercase">
                  Credit Slips ({activeShift.creditSlips.length})
                </div>
                {activeShift.creditSlips.map((slip) => (
                  <div key={`th-slip-${slip.id}`} className="flex justify-between gap-1">
                    <span className="truncate">
                      {slip.slipNo} · {slip.vehicleNo}
                    </span>
                    <span className="shrink-0">NPR {fmtMoney(slip.amount)}</span>
                  </div>
                ))}
              </div>
            )}

            <div className="space-y-0.5 border-b border-dashed border-slate-400 pb-1.5">
              <div className="font-bold uppercase">Tender Reconciliation</div>
              <div className="flex justify-between">
                <span>Total Sales:</span>
                <span>NPR {fmtMoney(totalSales)}</span>
              </div>
              <div className="flex justify-between">
                <span>Credit Slips:</span>
                <span>- NPR {fmtMoney(totalCredit)}</span>
              </div>
              <div className="flex justify-between">
                <span>Expected Cash+Dig:</span>
                <span>NPR {fmtMoney(expectedCashDigital)}</span>
              </div>
              <div className="flex justify-between">
                <span>Cash Collected:</span>
                <span>NPR {fmtMoney(cashNum)}</span>
              </div>
              <div className="flex justify-between">
                <span>Digital Collected:</span>
                <span>NPR {fmtMoney(digitalNum)}</span>
              </div>
              <div className="flex justify-between font-bold border-t border-slate-400 pt-0.5">
                <span>Short / Over:</span>
                <span>
                  {shortOver > 0 ? "+" : ""}
                  NPR {fmtMoney(shortOver)}
                </span>
              </div>
            </div>

            {closingNotes.trim() && (
              <div className="border-b border-dashed border-slate-400 pb-1">
                <span className="font-bold">Notes: </span>
                <span>{closingNotes.trim()}</span>
              </div>
            )}

            <div className="grid grid-cols-2 gap-2 pt-4 text-center text-[9px]">
              <div className="border-t border-slate-400 pt-1">Attendant</div>
              <div className="border-t border-slate-400 pt-1">Manager</div>
            </div>

            {invoiceSettings?.footerMessage && (
              <div className="text-center text-[9px] pt-1 border-t border-dashed border-slate-400">
                {invoiceSettings.footerMessage}
              </div>
            )}
          </div>
        ) : activeShift ? (
          <div className="space-y-4 text-xs text-black bg-white">
            <PrintDocumentHeader
              company={printCtx.company}
              municipalityName={printCtx.municipalityName}
              districtName={printCtx.districtName}
              fiscalYear={printCtx.fiscalYearName}
              documentTitle="Daily Shift Closing & Reconciliation Sheet"
              documentSubtitle={`Fuel Operations · ${activeShift.branchName ?? activeBranchName ?? "Branch"}`}
              primaryColor={invoiceSettings?.primaryColor}
              logoUrl={invoiceSettings?.logoUrl}
            />

            {/* Shift Metadata Strip */}
            <div className="grid grid-cols-5 gap-2 rounded border border-slate-400 bg-slate-50 p-2.5 text-[11px]">
              <div>
                <div className="text-slate-500">Shift #</div>
                <div className="font-mono font-bold">{activeShift.shiftNumber}</div>
              </div>
              <div>
                <div className="text-slate-500">Date (BS / AD)</div>
                <div className="font-medium">{fmtDualDate(activeShift.shiftDate)}</div>
              </div>
              <div>
                <div className="text-slate-500">Shift Slot</div>
                <div className="font-semibold">{activeShift.shiftName}</div>
              </div>
              <div>
                <div className="text-slate-500">Attendant</div>
                <div className="font-medium">{activeShift.attendantName || "—"}</div>
              </div>
              <div>
                <div className="text-slate-500">Status</div>
                <div className="font-bold uppercase">{activeShift.status}</div>
              </div>
            </div>

            {/* Nozzle Meter Readings Table */}
            <div className="space-y-1">
              <div className="font-bold uppercase tracking-wide text-[11px] border-b border-slate-400 pb-0.5">
                Nozzle Meter Readings
              </div>
              <table className="w-full border-collapse border border-slate-400 text-[11px]">
                <thead>
                  <tr className="bg-slate-100 font-semibold">
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Nozzle</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Fuel</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Opening</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Closing</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Testing (L)</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Net Billable (L)</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Rate (NPR)</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Amount (NPR)</th>
                  </tr>
                </thead>
                <tbody>
                  {computedReadings.map((r) => (
                    <tr key={`print-r-${r.id}`}>
                      <td className="border border-slate-400 px-1.5 py-1 font-medium">
                        {r.nozzleCode} · {r.nozzleName}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1">{r.fuelItemName ?? "—"}</td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtQty(r.openingMeter)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtQty(r.draftClosing)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtQty(r.draftTesting)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                        {fmtQty(r.calcNet)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                        {fmtMoney(r.draftPrice)}
                      </td>
                      <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                        {fmtMoney(r.calcAmount)}
                      </td>
                    </tr>
                  ))}
                  <tr className="bg-slate-100 font-bold">
                    <td colSpan={4} className="border border-slate-400 px-1.5 py-1 text-right">
                      Totals ({fmtQty(totalGross)} L Gross)
                    </td>
                    <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                      {fmtQty(totalTesting)}
                    </td>
                    <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                      {fmtQty(totalNet)}
                    </td>
                    <td className="border border-slate-400 px-1.5 py-1 text-right">—</td>
                    <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                      {fmtMoney(totalSales)}
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>

            {/* Vehicle-Wise Credit Slips Table */}
            <div className="space-y-1">
              <div className="font-bold uppercase tracking-wide text-[11px] border-b border-slate-400 pb-0.5">
                Vehicle-Wise Credit Slips (कुप्पन)
              </div>
              <table className="w-full border-collapse border border-slate-400 text-[11px]">
                <thead>
                  <tr className="bg-slate-100 font-semibold">
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Slip #</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Customer</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Vehicle No.</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-left">Fuel</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Liters</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Amount (NPR)</th>
                    <th className="border border-slate-400 px-1.5 py-1 text-right">Linked Invoice #</th>
                  </tr>
                </thead>
                <tbody>
                  {activeShift.creditSlips.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="border border-slate-400 px-2 py-2 text-center text-slate-600">
                        No credit slips recorded for this shift.
                      </td>
                    </tr>
                  ) : (
                    activeShift.creditSlips.map((slip) => (
                      <tr key={`print-slip-${slip.id}`}>
                        <td className="border border-slate-400 px-1.5 py-1 font-mono">{slip.slipNo}</td>
                        <td className="border border-slate-400 px-1.5 py-1">
                          {customerMap.get(slip.customerId) ?? `Customer #${slip.customerId}`}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1">{slip.vehicleNo}</td>
                        <td className="border border-slate-400 px-1.5 py-1">
                          {slip.fuelItemName ?? `#${slip.fuelItemId}`}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {fmtQty(slip.liters)}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono font-semibold">
                          {fmtMoney(slip.amount)}
                        </td>
                        <td className="border border-slate-400 px-1.5 py-1 text-right font-mono">
                          {slip.salesInvoiceId ? `Inv #${slip.salesInvoiceId}` : "Pending Close"}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            {/* Tender Reconciliation Summary */}
            <div className="print-totals-block grid grid-cols-2 gap-4 pt-1">
              <div className="rounded border border-slate-400 p-2.5 text-[11px] space-y-1">
                <div className="font-bold uppercase tracking-wide border-b border-slate-300 pb-1">
                  Closing Remarks / Handover Notes
                </div>
                <p className="min-h-10 text-slate-800 whitespace-pre-wrap">
                  {closingNotes.trim() || "No remarks recorded."}
                </p>
              </div>
              <div className="rounded border border-slate-400 p-2.5 text-[11px] space-y-1">
                <div className="font-bold uppercase tracking-wide border-b border-slate-300 pb-1">
                  Tender Reconciliation Summary
                </div>
                <div className="flex justify-between">
                  <span>Total Billable Sales:</span>
                  <span className="font-mono font-semibold">NPR {fmtMoney(totalSales)}</span>
                </div>
                <div className="flex justify-between">
                  <span>Less Credit Slips:</span>
                  <span className="font-mono">- NPR {fmtMoney(totalCredit)}</span>
                </div>
                <div className="flex justify-between border-t border-slate-300 pt-1 font-medium">
                  <span>Expected Cash + Digital:</span>
                  <span className="font-mono">NPR {fmtMoney(expectedCashDigital)}</span>
                </div>
                <div className="flex justify-between">
                  <span>Cash Collected:</span>
                  <span className="font-mono">NPR {fmtMoney(cashNum)}</span>
                </div>
                <div className="flex justify-between">
                  <span>QR / Card / Digital Collected:</span>
                  <span className="font-mono">NPR {fmtMoney(digitalNum)}</span>
                </div>
                <div className="flex justify-between border-t border-slate-500 pt-1 font-bold text-xs">
                  <span>Cash Short / Over:</span>
                  <span className="font-mono">
                    {shortOver > 0.01 ? "OVER " : shortOver < -0.01 ? "SHORT " : ""}
                    {shortOver > 0 ? "+" : ""}
                    NPR {fmtMoney(shortOver)}
                  </span>
                </div>
              </div>
            </div>

            <PrintSignatureBlock
              signatories={[
                {
                  label: "Attendant Signature",
                  nepaliLabel: "पम्प अपरेटर दस्तखत",
                  name: activeShift.attendantName,
                },
                { label: "Shift Manager", nepaliLabel: "शिफ्ट म्यानेजर" },
                { label: "Owner / Authorized Signatory", nepaliLabel: "अख्तियार प्राप्त दस्तखत" },
              ]}
            />
            {invoiceSettings?.footerMessage && (
              <div className="text-[10px] text-center text-slate-600 pt-2 border-t border-slate-300">
                {invoiceSettings.footerMessage}
              </div>
            )}
          </div>
        ) : null}
      </PrintPortal>
    </div>
  );
}
