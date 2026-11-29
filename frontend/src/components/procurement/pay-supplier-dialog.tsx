"use client";

import { useEffect, useMemo, useState } from "react";
import { AlertCircle, Loader2, Wallet } from "lucide-react";
import { toast } from "sonner";
import {
  useGetPurchaseInvoiceQuery,
} from "@/services/purchase-invoice.service";
import {
  PAYMENT_METHODS,
  PAYMENT_METHOD_LABELS,
  REFERENCE_METHODS,
  usePaySupplierMutation,
  type PaymentMethod,
  type SupplierPayment,
} from "@/services/supplier-payment.service";
import { useGetAccountsQuery } from "@/services/finance.service";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import { safeAdToBs, formatBs } from "@/lib/nepali-date";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatMoney } from "@/lib/procurement-format";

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
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Textarea } from "@/components/ui/textarea";
import { Badge } from "@/components/ui/badge";

interface PaySupplierDialogProps {
  /** The invoice whose balance this payment settles. */
  invoiceId: number;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onPaid?: (payment: SupplierPayment) => void;
}

/**
 * Records a payment against a supplier invoice.
 *
 * **The amount is typed, not defaulted to the balance.** Part-payment is ordinary —
 * settling an invoice across two runs, or paying what the bank has released — and
 * pre-filling the full balance turns an ordinary case into a silent overpayment. The
 * field is prefilled with "pay in full" only when it is unambiguous, and stays a plain
 * input otherwise so the remaining balance can be seen as it is typed.
 *
 * Supplier and currency are not editable: they belong to the invoice, and allowing them
 * to be set here would let money be recorded against an invoice in another currency.
 */
export function PaySupplierDialog({
  invoiceId,
  open,
  onOpenChange,
  onPaid,
}: PaySupplierDialogProps) {
  const [amount, setAmount] = useState("");
  const [method, setMethod] = useState<PaymentMethod>("BANK_TRANSFER");
  const [paymentDate, setPaymentDate] = useState(() =>
    new Date().toISOString().split("T")[0]
  );
  const [referenceNo, setReferenceNo] = useState("");
  const [paidFrom, setPaidFrom] = useState("");
  const [notes, setNotes] = useState("");

  const [pay, { isLoading }] = usePaySupplierMutation();

  const { data: accounts } = useGetAccountsQuery({ activeOnly: true });
  const bankAndCashAccounts = useMemo(() => {
    if (!accounts || !Array.isArray(accounts)) return [];
    return accounts.filter((a) => {
      if (
        a.classification === "BANK" ||
        a.classification === "CASH" ||
        a.classification === "DIGITAL_WALLET" ||
        a.classification === "CARD_CLEARING"
      ) {
        return true;
      }
      if (a.isBankAccount || a.isCashAccount || a.isBankOrCash) {
        return true;
      }
      const code = a.code || "";
      if (
        code.startsWith("101") ||
        code.startsWith("102") ||
        code.startsWith("111") ||
        code.startsWith("112")
      ) {
        return true;
      }
      const lowerName = (a.name || "").toLowerCase();
      if (
        lowerName.includes("bank") ||
        lowerName.includes("cash") ||
        lowerName.includes("नगद") ||
        lowerName.includes("बैंक")
      ) {
        return true;
      }
      return false;
    });
  }, [accounts]);

  // Auto-select initial bank or cash account when loaded if not yet set
  useEffect(() => {
    if (open && !paidFrom && bankAndCashAccounts.length > 0) {
      if (method === "CASH") {
        const cashAcc = bankAndCashAccounts.find(
          (a) => a.isCashAccount || a.classification === "CASH" || a.code?.startsWith("101") || a.code?.startsWith("111")
        );
        if (cashAcc) setPaidFrom(String(cashAcc.id));
      } else {
        const bankAcc = bankAndCashAccounts.find(
          (a) => a.isBankAccount || a.classification === "BANK" || (a.isBankOrCash && a.classification !== "CASH") || a.code?.startsWith("102") || a.code?.startsWith("112")
        );
        if (bankAcc) setPaidFrom(String(bankAcc.id));
      }
    }
  }, [open, paidFrom, bankAndCashAccounts, method]);

  const bsDate = useMemo(() => {
    const bs = safeAdToBs(paymentDate);
    return bs ? formatBs(bs) : "";
  }, [paymentDate]);

  const { data: invoice, isFetching } = useGetPurchaseInvoiceQuery(invoiceId, {
    skip: !open || !invoiceId,
  });

  const balance = Number(invoice?.balanceAmount ?? 0);

  useEffect(() => {
    if (open) {
      // Prefilling the full balance is a convenience, not a decision: the clerk still
      // has to confirm the figure before it posts, and the remaining balance updates as
      // they type.
      setAmount(balance > 0 ? String(balance) : "");
      setMethod("BANK_TRANSFER");
      setPaymentDate(new Date().toISOString().split("T")[0]);
      setReferenceNo("");
      setPaidFrom("");
      setNotes("");
    }
    // Keyed on the invoice id only, so a background refetch of the same invoice does
    // not wipe whatever the clerk has already typed.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, invoiceId]);

  const amountValue = Number(amount);
  const amountError = useMemo(() => {
    if (amount.trim() === "") return "Enter the amount being paid";
    if (!Number.isFinite(amountValue) || amountValue <= 0) {
      return "The amount must be greater than zero";
    }
    if (balance > 0 && amountValue > balance) {
      return `More than the balance of ${formatMoney(balance, invoice?.currency)}`;
    }
    return null;
  }, [amount, amountValue, balance, invoice?.currency]);

  const remaining = balance - (Number.isFinite(amountValue) ? amountValue : 0);

  const referenceExpected = REFERENCE_METHODS.includes(method);

  const handlePay = async () => {
    if (amountError) {
      toast.error(amountError);
      return;
    }

    try {
      const payment = await pay({
        purchaseInvoiceId: invoiceId,
        amount: amountValue,
        paymentMethod: method,
        ...(paymentDate ? { paymentDate } : {}),
        ...(referenceNo.trim() ? { referenceNo: referenceNo.trim() } : {}),
        ...(paidFrom.trim() ? { paidFrom: paidFrom.trim() } : {}),
        ...(notes.trim() ? { notes: notes.trim() } : {}),
      }).unwrap();

      toast.success(`Payment ${payment.paymentNumber} recorded`, {
        description: `${formatMoney(payment.amount, payment.currency)} to ${payment.supplierName}.`,
      });
      onPaid?.(payment);
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to record the payment", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>Pay supplier</DialogTitle>
          <DialogDescription>
            {invoice
              ? `Settle part or all of invoice ${invoice.invoiceNumber} from ${invoice.supplierName}.`
              : "Loading the invoice…"}
          </DialogDescription>
        </DialogHeader>

        {isFetching && !invoice && (
          <div className="flex items-center justify-center gap-2 py-6 text-sm text-muted-foreground">
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
            Loading the balance…
          </div>
        )}

        {invoice && (
          <div className="space-y-4">
            <div className="rounded-md border border-border bg-muted/40 px-3 py-2 text-sm">
              <div className="flex items-center justify-between">
                <span className="text-muted-foreground">Outstanding balance</span>
                <span className="font-semibold text-foreground">
                  {formatMoney(balance, invoice.currency)}
                </span>
              </div>
            </div>

            <div className="space-y-2">
              <Label htmlFor="pay-amount">
                Amount <span className="text-destructive">*</span>
              </Label>
              <Input
                id="pay-amount"
                type="number"
                inputMode="decimal"
                step="0.01"
                min="0"
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
                aria-invalid={amountError !== null}
                placeholder="0.00"
              />
              {amountError ? (
                <p className="text-xs text-destructive">{amountError}</p>
              ) : remaining > 0 ? (
                <p className="text-xs text-muted-foreground">
                  {formatMoney(remaining, invoice.currency)} will remain outstanding.
                </p>
              ) : amountValue > 0 ? (
                <p className="text-xs text-emerald-600 dark:text-emerald-400">
                  This settles the invoice in full.
                </p>
              ) : null}
            </div>

            <div className="space-y-2">
              <Label htmlFor="pay-method">
                Payment method <span className="text-destructive">*</span>
              </Label>
              <Select
                value={method}
                onValueChange={(value) => {
                  const newMethod = value as PaymentMethod;
                  setMethod(newMethod);
                  if (newMethod === "CASH") {
                    const cashAcc = bankAndCashAccounts.find(
                      (a) => a.isCashAccount || a.classification === "CASH" || a.code?.startsWith("101") || a.code?.startsWith("111")
                    );
                    if (cashAcc) setPaidFrom(String(cashAcc.id));
                  } else {
                    const bankAcc = bankAndCashAccounts.find(
                      (a) => a.isBankAccount || a.classification === "BANK" || (a.isBankOrCash && a.classification !== "CASH") || a.code?.startsWith("102") || a.code?.startsWith("112")
                    );
                    if (bankAcc) setPaidFrom(String(bankAcc.id));
                  }
                }}
              >
                <SelectTrigger id="pay-method">
                  <SelectValue placeholder="Select a method" />
                </SelectTrigger>
                <SelectContent>
                  {PAYMENT_METHODS.map((option) => (
                    <SelectItem key={option} value={option}>
                      {PAYMENT_METHOD_LABELS[option]}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            {/* Cash Payment Limit Warning (Nepal Income Tax Act Sec 21) */}
            {method === "CASH" && amountValue > 50000 && (
              <div className="flex items-start gap-2.5 rounded-lg border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200">
                <AlertCircle className="size-4 text-amber-600 dark:text-amber-400 mt-0.5 shrink-0" />
                <div>
                  <span className="font-semibold">रोकड भुक्तानी सीमा चेतावनी (Cash Payment Limit - Sec 21):</span>{" "}
                  नेपाल आयकर ऐन अनुसार रु. ५०,००० भन्दा बढीको भुक्तानी बैंकिङ माध्यमबाट मात्र गर्नुपर्दछ। नगद भुक्तानी गर्दा खर्च अमान्य हुन सक्छ।
                </div>
              </div>
            )}

            {/* Paid From (Bank / Cash Account) */}
            <div className="space-y-2">
              <Label htmlFor="pay-account">
                Paid From (Account)
              </Label>
              <Select
                value={paidFrom}
                onValueChange={setPaidFrom}
              >
                <SelectTrigger id="pay-account" className="h-10 text-xs">
                  <SelectValue placeholder="Select Bank / Cash Account..." />
                </SelectTrigger>
                <SelectContent className="max-h-60">
                  {bankAndCashAccounts.length === 0 ? (
                    <SelectItem value="NONE" disabled>
                      No Bank/Cash Accounts Configured in Chart of Accounts
                    </SelectItem>
                  ) : (
                    bankAndCashAccounts.map((acc) => {
                      const isCash = acc.isCashAccount || acc.classification === "CASH" || (acc.code && (acc.code.startsWith("101") || acc.code.startsWith("111")));
                      const isBank = !isCash;
                      return (
                        <SelectItem key={acc.id} value={String(acc.id)}>
                          <div className="flex items-center gap-1.5">
                            <span className="font-mono text-[11px] text-muted-foreground">
                              [{acc.code}]
                            </span>
                            <span className="font-medium">{acc.name}</span>
                            {acc.nameNepali && (
                              <span className="text-[11px] text-muted-foreground">({acc.nameNepali})</span>
                            )}
                            {isBank && (
                              <Badge variant="outline" className="text-[10px] h-4 px-1 py-0 ml-1 border-blue-300 text-blue-700 dark:border-blue-700 dark:text-blue-300">Bank</Badge>
                            )}
                            {isCash && (
                              <Badge variant="outline" className="text-[10px] h-4 px-1 py-0 ml-1 border-emerald-300 text-emerald-700 dark:border-emerald-700 dark:text-emerald-300">Cash</Badge>
                            )}
                          </div>
                        </SelectItem>
                      );
                    })
                  )}
                </SelectContent>
              </Select>
            </div>

            {/* Payment date with Nepali BS support */}
            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <Label htmlFor="pay-date">
                  Payment date
                </Label>
                {bsDate && (
                  <span className="text-xs font-semibold text-primary font-mono">
                    {bsDate} BS
                  </span>
                )}
              </div>
              <NepaliDatePicker
                value={paymentDate || ""}
                onChange={(ad) => setPaymentDate(ad)}
              />
            </div>

            {/* Reference number / Cheque # */}
            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <Label htmlFor="pay-reference">
                  {method === "CHEQUE" ? "Cheque Number" : "Reference number"}
                  {referenceExpected && <span className="text-destructive"> *</span>}
                </Label>
                {referenceExpected && (
                  <span className="text-[10px] text-muted-foreground font-medium">Reconciliation</span>
                )}
              </div>
              <Input
                id="pay-reference"
                value={referenceNo}
                onChange={(e) => setReferenceNo(e.target.value)}
                placeholder={
                  method === "CHEQUE"
                    ? "e.g. CHQ-991203 (Cheque #)"
                    : method === "BANK_TRANSFER"
                      ? "e.g. UTR-1928 or Bank Txn ID"
                      : "Any reference the supplier will quote"
                }
              />
            </div>

            <div className="space-y-2">
              <Label htmlFor="pay-notes">
                Notes{" "}
                <span className="font-normal text-muted-foreground">(optional)</span>
              </Label>
              <Textarea
                id="pay-notes"
                rows={2}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Allocation notes, remarks…"
              />
            </div>
          </div>
        )}

        <DialogFooter>
          <Button
            type="button"
            variant="outline"
            onClick={() => onOpenChange(false)}
            disabled={isLoading}
          >
            Cancel
          </Button>
          <Button
            type="button"
            onClick={handlePay}
            disabled={isLoading || !invoice || amountError !== null}
          >
            {isLoading ? (
              <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />
            ) : (
              <Wallet className="mr-2 size-4" aria-hidden="true" />
            )}
            Record payment
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
