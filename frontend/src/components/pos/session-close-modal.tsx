"use client";

import * as React from "react";
import {
  Banknote,
  Coins,
  Calculator,
  CheckCircle2,
  AlertTriangle,
  Info,
  Loader2,
  Receipt,
  FileText,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Badge } from "@/components/ui/badge";
import { Separator } from "@/components/ui/separator";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { toast } from "sonner";
import {
  useClosePosSessionMutation,
  type PosSession,
} from "@/services/pos-session.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatPosCurrency as currency } from "@/lib/pos-format";

interface DenominationCounts {
  note1000: number;
  note500: number;
  note100: number;
  note50: number;
  note20: number;
  note10: number;
  note5: number;
  coins: number;
}

const INITIAL_COUNTS: DenominationCounts = {
  note1000: 0,
  note500: 0,
  note100: 0,
  note50: 0,
  note20: 0,
  note10: 0,
  note5: 0,
  coins: 0,
};

const DENOMINATIONS: Array<{ key: keyof Omit<DenominationCounts, "coins">; value: number; label: string }> = [
  { key: "note1000", value: 1000, label: "Rs. 1,000" },
  { key: "note500", value: 500, label: "Rs. 500" },
  { key: "note100", value: 100, label: "Rs. 100" },
  { key: "note50", value: 50, label: "Rs. 50" },
  { key: "note20", value: 20, label: "Rs. 20" },
  { key: "note10", value: 10, label: "Rs. 10" },
  { key: "note5", value: 5, label: "Rs. 5" },
];

export interface SessionCloseModalProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  session: PosSession | null;
  onClosed?: (closedSession: PosSession) => void;
}

export function SessionCloseModal({
  open,
  onOpenChange,
  session,
  onClosed,
}: SessionCloseModalProps) {
  const [closeSession, { isLoading }] = useClosePosSessionMutation();

  const [mode, setMode] = React.useState<"denominations" | "direct">("denominations");
  const [counts, setCounts] = React.useState<DenominationCounts>(INITIAL_COUNTS);
  const [directAmount, setDirectAmount] = React.useState<string>("");
  const [closeNotes, setCloseNotes] = React.useState<string>("");

  const sessionId = session?.id;

  // Reset form when opened for a new session (keyed on sessionId so background polling doesn't clear counts)
  React.useEffect(() => {
    if (open && sessionId != null) {
      setCounts(INITIAL_COUNTS);
      setDirectAmount("");
      setCloseNotes("");
      setMode("denominations");
    }
  }, [open, sessionId]);

  if (!session) return null;

  const expectedCash = (session.openingCashAmount ?? 0) + (session.totalCashSales ?? 0);

  // Compute calculated cash from denominations
  const denominationTotal =
    (counts.note1000 || 0) * 1000 +
    (counts.note500 || 0) * 500 +
    (counts.note100 || 0) * 100 +
    (counts.note50 || 0) * 50 +
    (counts.note20 || 0) * 20 +
    (counts.note10 || 0) * 10 +
    (counts.note5 || 0) * 5 +
    (Number(counts.coins) || 0);

  const countedCash = mode === "denominations" ? denominationTotal : Number(directAmount) || 0;
  const variance = countedCash - expectedCash;
  const hasVariance = Math.abs(variance) > 0.005;
  const isShortage = variance < -0.005;
  const _isOverage = variance > 0.005;

  const handleCountChange = (key: keyof DenominationCounts, value: string) => {
    const num = Math.max(0, parseInt(value, 10) || 0);
    setCounts((prev) => ({ ...prev, [key]: num }));
  };

  const handleCoinsChange = (value: string) => {
    const num = Math.max(0, parseFloat(value) || 0);
    setCounts((prev) => ({ ...prev, coins: num }));
  };

  const handleCloseSession = async (e: React.FormEvent) => {
    e.preventDefault();

    let combinedNotes = closeNotes.trim();
    if (mode === "denominations" && denominationTotal > 0) {
      const breakdown = [
        counts.note1000 > 0 ? `1000×${counts.note1000}` : null,
        counts.note500 > 0 ? `500×${counts.note500}` : null,
        counts.note100 > 0 ? `100×${counts.note100}` : null,
        counts.note50 > 0 ? `50×${counts.note50}` : null,
        counts.note20 > 0 ? `20×${counts.note20}` : null,
        counts.note10 > 0 ? `10×${counts.note10}` : null,
        counts.note5 > 0 ? `5×${counts.note5}` : null,
        counts.coins > 0 ? `Coins: Rs.${counts.coins}` : null,
      ]
        .filter(Boolean)
        .join(", ");

      const denomHeader = `[Cash Count: ${breakdown}]`;
      combinedNotes = combinedNotes ? `${denomHeader} - ${combinedNotes}` : denomHeader;
    }

    try {
      const res = await closeSession({
        id: session.id,
        body: {
          closingCashAmount: countedCash,
          closeNotes: combinedNotes || undefined,
        },
      }).unwrap();

      toast.success(
        hasVariance
          ? `Shift closed with ${isShortage ? "shortage" : "overage"} of ${currency(Math.abs(variance))}`
          : "Shift closed successfully with balanced cash drawer!"
      );
      onOpenChange(false);
      onClosed?.(res);
    } catch (err) {
      toast.error(getApiErrorMessage(err) || "Failed to close session.");
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-xl max-h-[92vh] overflow-y-auto p-4 sm:p-6">
        <DialogHeader>
          <div className="flex items-center justify-between gap-2 pr-6">
            <div className="flex items-center gap-2">
              <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <Receipt className="h-5 w-5" />
              </div>
              <div>
                <DialogTitle className="text-lg">Close Cash Register Shift</DialogTitle>
                <DialogDescription className="text-xs">
                  {session.sessionNumber} · {session.registerName} · {session.cashierName}
                </DialogDescription>
              </div>
            </div>
            <Badge variant="outline" className="border-emerald-500/30 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
              Shift Active
            </Badge>
          </div>
        </DialogHeader>

        <form onSubmit={handleCloseSession} className="space-y-4 pt-1">
          {/* Shift Financial Overview Cards */}
          <div className="grid grid-cols-3 gap-2 rounded-lg border bg-muted/30 p-2.5 text-center">
            <div className="border-r pr-1">
              <span className="text-[11px] text-muted-foreground block">Opening Float</span>
              <span className="text-sm font-semibold">{currency(session.openingCashAmount ?? 0)}</span>
            </div>
            <div className="border-r px-1">
              <span className="text-[11px] text-muted-foreground block">Cash Sales</span>
              <span className="text-sm font-semibold text-emerald-600 dark:text-emerald-400">
                +{currency(session.totalCashSales ?? 0)}
              </span>
            </div>
            <div className="pl-1">
              <span className="text-[11px] text-muted-foreground block font-medium">Expected Drawer</span>
              <span className="text-sm font-bold text-primary">{currency(expectedCash)}</span>
            </div>
          </div>

          {/* Non-Cash informational strip */}
          <div className="flex flex-wrap items-center justify-between gap-2 px-1 text-xs text-muted-foreground">
            <span>
              Card Sales: <strong className="text-foreground">{currency(session.totalCardSales ?? 0)}</strong>
            </span>
            <span>
              QR / Wallet: <strong className="text-foreground">{currency(session.totalWalletSales ?? 0)}</strong>
            </span>
            <span>
              Total Bills: <strong className="text-foreground">{session.totalTransactions ?? 0}</strong>
            </span>
          </div>

          <Separator />

          {/* Counting Mode Tabs */}
          <Tabs value={mode} onValueChange={(v) => setMode(v as "denominations" | "direct")}>
            <TabsList className="grid w-full grid-cols-2">
              <TabsTrigger value="denominations" className="text-xs sm:text-sm">
                <Banknote className="mr-1.5 h-3.5 w-3.5" />
                Physical Note Counting
              </TabsTrigger>
              <TabsTrigger value="direct" className="text-xs sm:text-sm">
                <Calculator className="mr-1.5 h-3.5 w-3.5" />
                Direct Total
              </TabsTrigger>
            </TabsList>

            {/* Tab 1: Denominations Grid */}
            <TabsContent value="denominations" className="space-y-3 pt-2">
              <div className="rounded-lg border bg-card p-3">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                  {DENOMINATIONS.map((d) => {
                    const count = counts[d.key];
                    const lineSubtotal = (count || 0) * d.value;
                    return (
                      <div
                        key={d.key}
                        className="flex items-center justify-between gap-2 rounded-md border bg-muted/20 px-2.5 py-1.5"
                      >
                        <div className="flex items-center gap-1.5 w-24">
                          <Banknote className="h-3.5 w-3.5 text-muted-foreground" />
                          <span className="text-xs font-semibold">{d.label}</span>
                        </div>
                        <div className="flex items-center gap-1.5">
                          <span className="text-xs text-muted-foreground">×</span>
                          <Input
                            type="number"
                            min={0}
                            className="h-8 w-16 text-center text-xs font-medium"
                            value={count === 0 ? "" : count}
                            placeholder="0"
                            onChange={(e) => handleCountChange(d.key, e.target.value)}
                          />
                        </div>
                        <span className="w-16 text-right text-xs font-medium text-foreground">
                          {currency(lineSubtotal)}
                        </span>
                      </div>
                    );
                  })}

                  {/* Coins / Loose Change */}
                  <div className="flex items-center justify-between gap-2 rounded-md border bg-muted/20 px-2.5 py-1.5 sm:col-span-2">
                    <div className="flex items-center gap-1.5 w-32">
                      <Coins className="h-3.5 w-3.5 text-amber-500" />
                      <span className="text-xs font-semibold">Coins / Change</span>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <span className="text-xs text-muted-foreground">Rs.</span>
                      <Input
                        type="number"
                        min={0}
                        step="0.01"
                        className="h-8 w-24 text-center text-xs font-medium"
                        value={counts.coins === 0 ? "" : counts.coins}
                        placeholder="0.00"
                        onChange={(e) => handleCoinsChange(e.target.value)}
                      />
                    </div>
                    <span className="w-16 text-right text-xs font-medium text-foreground">
                      {currency(Number(counts.coins) || 0)}
                    </span>
                  </div>
                </div>
              </div>
            </TabsContent>

            {/* Tab 2: Direct Total Input */}
            <TabsContent value="direct" className="space-y-3 pt-2">
              <div className="rounded-lg border bg-card p-4 space-y-2">
                <Label htmlFor="direct-cash-input" className="text-xs font-medium">
                  Counted Cash in Drawer (NPR)
                </Label>
                <div className="relative">
                  <Input
                    id="direct-cash-input"
                    type="number"
                    min={0}
                    step="0.01"
                    className="h-11 pl-12 text-base font-semibold"
                    placeholder="0.00"
                    value={directAmount}
                    onChange={(e) => setDirectAmount(e.target.value)}
                    autoFocus
                  />
                  <div className="absolute left-3 top-1/2 -translate-y-1/2 text-sm text-muted-foreground font-semibold">
                    Rs.
                  </div>
                </div>
                <p className="text-[11px] text-muted-foreground">
                  Enter the lump sum cash counted from the drawer or cash counter machine.
                </p>
              </div>
            </TabsContent>
          </Tabs>

          {/* Drawer Reconciliation & Variance Card */}
          <div
            className={`rounded-lg border p-3 transition-colors ${
              !hasVariance
                ? "bg-emerald-500/10 border-emerald-500/30 text-emerald-800 dark:text-emerald-300"
                : isShortage
                ? "bg-red-500/10 border-red-500/30 text-red-800 dark:text-red-300"
                : "bg-amber-500/10 border-amber-500/30 text-amber-800 dark:text-amber-300"
            }`}
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                {!hasVariance ? (
                  <CheckCircle2 className="h-5 w-5 text-emerald-600 dark:text-emerald-400 shrink-0" />
                ) : isShortage ? (
                  <AlertTriangle className="h-5 w-5 text-red-600 dark:text-red-400 shrink-0" />
                ) : (
                  <Info className="h-5 w-5 text-amber-600 dark:text-amber-400 shrink-0" />
                )}
                <div>
                  <div className="text-xs font-semibold">
                    {!hasVariance
                      ? "Drawer Balanced"
                      : isShortage
                      ? `Cash Shortage: -${currency(Math.abs(variance))}`
                      : `Cash Overage: +${currency(variance)}`}
                  </div>
                  <div className="text-[11px] opacity-90">
                    {!hasVariance
                      ? "Counted drawer cash matches expected sales exactly."
                      : isShortage
                      ? "Physical cash is less than expected. An expense journal voucher will be auto-posted."
                      : "Physical cash exceeds expected. An income journal voucher will be auto-posted."}
                  </div>
                </div>
              </div>

              <div className="text-right shrink-0">
                <span className="text-[10px] uppercase font-bold tracking-wider opacity-75 block">Counted Total</span>
                <span className="text-base font-bold">{currency(countedCash)}</span>
              </div>
            </div>
          </div>

          {/* Handover / Close Notes */}
          <div className="space-y-1.5">
            <Label htmlFor="close-notes" className="text-xs font-medium flex items-center gap-1.5">
              <FileText className="h-3.5 w-3.5 text-muted-foreground" />
              Handover / Shift Close Notes (Optional)
            </Label>
            <Textarea
              id="close-notes"
              placeholder="e.g. Handed over cash to evening cashier Ram. Rs. 20 discrepancy noted..."
              value={closeNotes}
              onChange={(e) => setCloseNotes(e.target.value)}
              className="h-16 text-xs resize-none"
            />
          </div>

          <DialogFooter className="gap-2 sm:gap-0 pt-2">
            <Button
              type="button"
              variant="outline"
              onClick={() => onOpenChange(false)}
              disabled={isLoading}
              className="text-xs"
            >
              Cancel
            </Button>
            <Button
              type="submit"
              disabled={isLoading || (countedCash === 0 && expectedCash > 0 && !directAmount && denominationTotal === 0)}
              className="text-xs font-semibold"
            >
              {isLoading ? (
                <>
                  <Loader2 className="mr-1.5 h-3.5 w-3.5 animate-spin" />
                  Closing Shift…
                </>
              ) : (
                <>
                  <Receipt className="mr-1.5 h-3.5 w-3.5" />
                  Confirm & Print Z-Report
                </>
              )}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
