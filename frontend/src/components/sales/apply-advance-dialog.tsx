"use client";

import { useEffect, useMemo, useState } from "react";
import { AlertCircle, CheckCircle2, Coins, Loader2, Sparkles } from "lucide-react";
import { toast } from "sonner";
import type { SalesInvoice } from "@/services/sales-invoice.service";
import {
  useGetReceiptsByCustomerQuery,
  useApplyAdvanceMutation,
  type CustomerReceipt,
} from "@/services/customer-receipt.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatDate, formatMoney } from "@/lib/sales-format";

import { Button } from "@/components/ui/button";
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
import { Textarea } from "@/components/ui/textarea";
import { Badge } from "@/components/ui/badge";
import { Checkbox } from "@/components/ui/checkbox";

interface ApplyAdvanceDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  invoice: SalesInvoice | null;
  onApplied?: () => void;
}

export function ApplyAdvanceDialog({
  open,
  onOpenChange,
  invoice,
  onApplied,
}: ApplyAdvanceDialogProps) {
  const customerId = invoice?.customerId ?? 0;
  const balanceDue = Number(invoice?.balanceAmount ?? 0);

  const {
    data: receiptsData,
    isLoading: receiptsLoading,
  } = useGetReceiptsByCustomerQuery(
    { customerId, size: 50 },
    { skip: !open || !customerId || balanceDue <= 0 }
  );

  // Filter only POSTED receipts with unallocated advance balance > 0
  const availableAdvances = useMemo(() => {
    const list = receiptsData?.content ?? [];
    return list.filter(
      (r) => r.status === "POSTED" && Number(r.unallocatedAmount ?? 0) > 0
    );
  }, [receiptsData]);

  const [selectedReceiptId, setSelectedReceiptId] = useState<number | null>(null);
  const [amountToApply, setAmountToApply] = useState("");
  const [notes, setNotes] = useState("");
  const [autoAllocate, setAutoAllocate] = useState(false);

  const [applyAdvance, { isLoading: isSubmitting }] = useApplyAdvanceMutation();

  // Pick first available advance by default when list arrives
  useEffect(() => {
    if (availableAdvances.length > 0) {
      if (!selectedReceiptId || !availableAdvances.some((a) => a.id === selectedReceiptId)) {
        const first = availableAdvances[0];
        if (first) {
          setSelectedReceiptId(first.id);
          const maxApplicable = Math.min(balanceDue, Number(first.unallocatedAmount ?? 0));
          setAmountToApply(maxApplicable.toFixed(2));
        }
      }
    } else {
      setSelectedReceiptId(null);
      setAmountToApply("");
    }
  }, [availableAdvances, balanceDue, selectedReceiptId]);

  // Selected receipt object
  const selectedReceipt = useMemo(
    () => availableAdvances.find((a) => a.id === selectedReceiptId) ?? null,
    [availableAdvances, selectedReceiptId]
  );

  const unallocatedAvailable = Number(selectedReceipt?.unallocatedAmount ?? 0);
  const maxApplicableAmount = Math.min(balanceDue, unallocatedAvailable);
  const enteredAmountNum = parseFloat(amountToApply) || 0;

  const handleSelectReceipt = (rc: CustomerReceipt) => {
    setSelectedReceiptId(rc.id);
    const maxVal = Math.min(balanceDue, Number(rc.unallocatedAmount ?? 0));
    setAmountToApply(maxVal.toFixed(2));
  };

  const handleMaxApply = () => {
    setAmountToApply(maxApplicableAmount.toFixed(2));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();

    if (!invoice || !selectedReceiptId) return;

    if (enteredAmountNum <= 0) {
      toast.error("Invalid amount", {
        description: "Please enter an amount greater than zero.",
      });
      return;
    }

    if (enteredAmountNum > unallocatedAvailable) {
      toast.error("Amount exceeds advance balance", {
        description: `Cannot apply more than the available advance (NPR ${unallocatedAvailable.toFixed(2)}).`,
      });
      return;
    }

    if (enteredAmountNum > balanceDue) {
      toast.error("Amount exceeds invoice balance", {
        description: `Cannot apply more than the invoice balance due (NPR ${balanceDue.toFixed(2)}).`,
      });
      return;
    }

    try {
      await applyAdvance({
        advanceReceiptId: selectedReceiptId,
        salesInvoiceId: autoAllocate ? undefined : invoice.id,
        amountToApply: enteredAmountNum,
        notes: notes.trim() || undefined,
        autoAllocate,
      }).unwrap();

      toast.success("Customer advance applied successfully!", {
        description: `NPR ${enteredAmountNum.toFixed(2)} from receipt ${selectedReceipt?.receiptNumber} was allocated to invoice ${invoice.invoiceNumber}. (अग्रिम रकम मिलान भयो)`,
      });

      onOpenChange(false);
      onApplied?.();
    } catch (err) {
      toast.error("Failed to apply customer advance", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-xl">
        <DialogHeader>
          <div className="flex items-center gap-2">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
              <Coins className="h-5 w-5" />
            </div>
            <div>
              <DialogTitle className="text-lg">
                Apply Customer Advance / अग्रिम रकम मिलान
              </DialogTitle>
              <DialogDescription className="text-xs">
                Offset outstanding invoice balance using unallocated customer advance deposits.
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        {invoice && (
          <div className="space-y-4 pt-1">
            {/* Invoice summary banner */}
            <div className="rounded-lg border bg-muted/40 p-3 text-xs space-y-1.5">
              <div className="flex items-center justify-between font-medium">
                <span>Invoice: {invoice.invoiceNumber}</span>
                <Badge variant="outline" className="text-xs font-mono">
                  Due: {formatMoney(balanceDue, invoice.currency)}
                </Badge>
              </div>
              <div className="text-muted-foreground flex items-center justify-between">
                <span>Customer: {invoice.customerName}</span>
                <span>Date: {formatDate(invoice.invoiceDate)}</span>
              </div>
            </div>

            {/* Advances list */}
            <div className="space-y-2">
              <Label className="text-xs font-medium">
                Select Advance Receipt / अग्रिम रसिद छान्नुहोस्
              </Label>

              {receiptsLoading ? (
                <div className="flex items-center justify-center py-6 text-muted-foreground text-xs gap-2">
                  <Loader2 className="h-4 w-4 animate-spin" />
                  <span>Loading available customer advances...</span>
                </div>
              ) : availableAdvances.length === 0 ? (
                <div className="rounded-lg border border-dashed p-6 text-center text-xs space-y-1 bg-muted/20">
                  <AlertCircle className="h-6 w-6 text-muted-foreground mx-auto" />
                  <p className="font-medium text-foreground">No Unallocated Advances Available</p>
                  <p className="text-muted-foreground">
                    This customer has no posted advance receipts with unallocated balance.
                  </p>
                </div>
              ) : (
                <div className="space-y-2 max-h-48 overflow-y-auto pr-1">
                  {availableAdvances.map((adv) => {
                    const isSelected = adv.id === selectedReceiptId;
                    const unallocated = Number(adv.unallocatedAmount ?? 0);
                    return (
                      <button
                        key={adv.id}
                        type="button"
                        onClick={() => handleSelectReceipt(adv)}
                        className={`w-full text-left rounded-lg border p-3 text-xs transition-colors flex items-start justify-between gap-3 ${
                          isSelected
                            ? "border-primary bg-primary/5 ring-1 ring-primary"
                            : "hover:bg-muted/50 border-border"
                        }`}
                      >
                        <div className="space-y-1">
                          <div className="flex items-center gap-2">
                            <span className="font-semibold text-foreground">
                              {adv.receiptNumber}
                            </span>
                            <Badge variant="outline" className="text-[10px] font-normal">
                              {adv.paymentMethod}
                            </Badge>
                          </div>
                          <p className="text-[11px] text-muted-foreground">
                            Date: {formatDate(adv.receiptDate)} &bull; Total:{" "}
                            {formatMoney(adv.amount, "NPR")}
                          </p>
                        </div>
                        <div className="text-right">
                          <span className="text-[10px] uppercase tracking-wider text-muted-foreground block">
                            Available
                          </span>
                          <span className="font-semibold text-emerald-600 dark:text-emerald-400">
                            {formatMoney(unallocated, "NPR")}
                          </span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}
            </div>

            {/* Application input form */}
            {selectedReceipt && (
              <form onSubmit={handleSubmit} className="space-y-3 pt-2 border-t">
                <label className="flex items-center gap-2 text-xs">
                  <Checkbox checked={autoAllocate} onCheckedChange={(checked) => setAutoAllocate(checked === true)} />
                  Auto-allocate this advance to the oldest open invoices (FIFO)
                </label>
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between">
                    <Label htmlFor="amount" className="text-xs font-medium">
                      Amount to Apply (NPR) / मिलान गर्ने रकम
                    </Label>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={handleMaxApply}
                      className="h-6 px-2 text-[11px] text-primary gap-1"
                    >
                      <Sparkles className="h-3 w-3" />
                      Set Max ({formatMoney(maxApplicableAmount, "NPR")})
                    </Button>
                  </div>
                  <Input
                    id="amount"
                    type="number"
                    step="0.01"
                    min="0.01"
                    max={maxApplicableAmount}
                    value={amountToApply}
                    onChange={(e) => setAmountToApply(e.target.value)}
                    placeholder="0.00"
                    className="text-sm font-mono"
                    required
                  />
                  {enteredAmountNum > maxApplicableAmount && (
                    <p className="text-[11px] text-destructive flex items-center gap-1">
                      <AlertCircle className="h-3 w-3" />
                      Amount cannot exceed max applicable of {formatMoney(maxApplicableAmount, "NPR")}
                    </p>
                  )}
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="notes" className="text-xs font-medium">
                    Notes / Remarks (Optional)
                  </Label>
                  <Textarea
                    id="notes"
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    placeholder="e.g. Applied against invoice balance as per order agreement..."
                    rows={2}
                    className="text-xs resize-none"
                  />
                </div>

                <DialogFooter className="pt-2">
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => onOpenChange(false)}
                    disabled={isSubmitting}
                  >
                    Cancel
                  </Button>
                  <Button
                    type="submit"
                    disabled={
                      isSubmitting ||
                      !selectedReceiptId ||
                      enteredAmountNum <= 0 ||
                      enteredAmountNum > maxApplicableAmount
                    }
                    className="gap-2"
                  >
                    {isSubmitting ? (
                      <>
                        <Loader2 className="h-4 w-4 animate-spin" />
                        Applying...
                      </>
                    ) : (
                      <>
                        <CheckCircle2 className="h-4 w-4" />
                        Apply Advance
                      </>
                    )}
                  </Button>
                </DialogFooter>
              </form>
            )}
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}

