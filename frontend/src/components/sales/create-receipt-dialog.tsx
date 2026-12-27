"use client";

import * as React from "react";
import {
  Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription, DialogFooter,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import { Checkbox } from "@/components/ui/checkbox";
import {
  Select, SelectContent, SelectItem, SelectTrigger, SelectValue,
} from "@/components/ui/select";
import { Receipt, Loader2, AlertCircle, Sparkles } from "lucide-react";
import {
  useCreateReceiptMutation,
  type CreateReceiptRequest,
  type PaymentMethod,
  PAYMENT_METHODS,
  PAYMENT_METHOD_LABELS,
} from "@/services/customer-receipt.service";
import { useGetOutstandingInvoicesQuery, type SalesInvoice } from "@/services/sales-invoice.service";
import { useGetActiveCustomersQuery } from "@/services/customer.service";
import { formatMoney, formatDate } from "@/lib/sales-format";
import { formatBsLong } from "@/lib/nepali-date";
import { getApiErrorMessage } from "@/services/error-handler";

interface CreateReceiptDialogProps {
  invoice?: SalesInvoice | null;
  defaultCustomerId?: number | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onSuccess?: () => void;
}

export function CreateReceiptDialog({
  invoice,
  defaultCustomerId,
  open,
  onOpenChange,
  onSuccess,
}: CreateReceiptDialogProps) {
  const [createReceipt, { isLoading }] = useCreateReceiptMutation();
  const { data: outstandingInvoices = [], isLoading: invoicesLoading } =
    useGetOutstandingInvoicesQuery(undefined, { skip: !open });
  const { data: customers = [], isLoading: customersLoading } =
    useGetActiveCustomersQuery(undefined, { skip: !open || !!invoice });

  const [customerId, setCustomerId] = React.useState("");
  const [amount, setAmount] = React.useState("");
  const [manualAllocations, setManualAllocations] = React.useState<Record<number, string>>({});
  const [autoAllocate, setAutoAllocate] = React.useState(false);
  const [paymentMethod, setPaymentMethod] = React.useState<PaymentMethod>("BANK_TRANSFER");
  const [receiptDate, setReceiptDate] = React.useState(() => new Date().toISOString().slice(0, 10));
  const [chequeDate, setChequeDate] = React.useState("");
  const [reference, setReference] = React.useState("");
  const [notes, setNotes] = React.useState("");
  const [error, setError] = React.useState<string | null>(null);

  React.useEffect(() => {
    if (!open) return;
    setError(null);
    setReceiptDate(new Date().toISOString().slice(0, 10));
    setChequeDate("");
    setReference("");
    setNotes("");
    setPaymentMethod("BANK_TRANSFER");
    setAutoAllocate(false);
    if (invoice) {
      setCustomerId(String(invoice.customerId));
      setAmount(String(invoice.balanceAmount));
      setManualAllocations({ [invoice.id]: String(invoice.balanceAmount) });
    } else {
      setCustomerId(defaultCustomerId ? String(defaultCustomerId) : "");
      setAmount("");
      setManualAllocations({});
    }
  }, [open, invoice, defaultCustomerId]);

  const selectedCustomerId = (invoice?.customerId ?? Number(customerId)) || undefined;
  const customerInvoices = React.useMemo(() => (outstandingInvoices ?? [])
    .filter((row) => selectedCustomerId === row.customerId
      && (row.status === "ISSUED" || row.status === "PARTIALLY_PAID")
      && Number(row.balanceAmount) > 0)
    .sort((a, b) => {
      if (a.dueDate && b.dueDate && a.dueDate !== b.dueDate) return a.dueDate.localeCompare(b.dueDate);
      if (a.dueDate && !b.dueDate) return -1;
      if (!a.dueDate && b.dueDate) return 1;
      return a.invoiceDate.localeCompare(b.invoiceDate) || a.id - b.id;
    }), [outstandingInvoices, selectedCustomerId]);

  const amountValue = Number(amount) || 0;
  const fifoAllocations = React.useMemo(() => {
    let remaining = amountValue;
    const result: Record<number, number> = {};
    for (const row of customerInvoices) {
      if (remaining <= 0) break;
      const allocation = Math.min(remaining, Number(row.balanceAmount));
      if (allocation > 0) result[row.id] = allocation;
      remaining -= allocation;
    }
    return result;
  }, [amountValue, customerInvoices]);

  const manualAllocationsKey = JSON.stringify(manualAllocations);
  const liveAmounts = React.useMemo(() => {
    const parsedManual: Record<string, string> = manualAllocationsKey
      ? JSON.parse(manualAllocationsKey)
      : {};
    const currentAllocations = autoAllocate
      ? Object.values(fifoAllocations)
      : Object.values(parsedManual).map((value) => Number(value) || 0);
    const totalAllocated = currentAllocations.reduce((sum, value) => sum + value, 0);
    return { totalAllocated, unallocated: Math.max(0, amountValue - totalAllocated) };
  }, [autoAllocate, fifoAllocations, manualAllocationsKey, amountValue]);

  const isPostDated = paymentMethod === "CHEQUE" && !!chequeDate && chequeDate > receiptDate;

  const handleSubmit = async () => {
    setError(null);
    if (!selectedCustomerId) return setError("Please select a customer.");
    if (amountValue <= 0) return setError("Receipt amount must be greater than zero.");
    if (liveAmounts.totalAllocated > amountValue + 0.00001) {
      return setError("Total allocations cannot exceed the receipt amount.");
    }
    if (paymentMethod === "CHEQUE" && !chequeDate) return setError("Cheque date is required.");

    const allocations = autoAllocate ? [] : Object.entries(manualAllocations)
      .map(([id, value]) => ({ invoiceId: Number(id), allocatedAmount: Number(value) || 0 }))
      .filter((row) => row.allocatedAmount > 0);
    if (!autoAllocate && allocations.some((row) => {
      const target = customerInvoices.find((item) => item.id === row.invoiceId);
      return !target || row.allocatedAmount > target.balanceAmount;
    })) return setError("An allocation cannot exceed that invoice's balance.");

    const payload: CreateReceiptRequest = {
      customerId: selectedCustomerId,
      amount: amountValue,
      paymentMethod,
      receiptDate,
      reference: reference || undefined,
      notes: notes || undefined,
      allocations,
      autoAllocate: autoAllocate || undefined,
      chequeDate: paymentMethod === "CHEQUE" ? chequeDate : undefined,
      isPostDated: paymentMethod === "CHEQUE" ? isPostDated : undefined,
    };

    try {
      await createReceipt(payload).unwrap();
      onOpenChange(false);
      onSuccess?.();
    } catch (err: unknown) {
      setError(getApiErrorMessage(err));
    }
  };

  const setAllocation = (id: number, value: string) => {
    setAutoAllocate(false);
    setManualAllocations((current) => ({ ...current, [id]: value }));
  };

  const applyFullAllocation = (row: SalesInvoice) => {
    setAutoAllocate(false);
    const fullStr = String(row.balanceAmount);
    const nextAllocations = { ...manualAllocations, [row.id]: fullStr };
    setManualAllocations(nextAllocations);
    const nextTotal = Object.values(nextAllocations).reduce(
      (sum, val) => sum + (Number(val) || 0),
      0,
    );
    const currentAmt = Number(amount) || 0;
    if (!amount || currentAmt <= 0 || currentAmt < nextTotal) {
      setAmount(String(Number(nextTotal.toFixed(2))));
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-5xl max-h-[92vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2">
            <Receipt className="h-5 w-5 text-primary" /> Record Customer Receipt
          </DialogTitle>
          <DialogDescription>
            Allocate a receipt across open invoices, apply FIFO, or keep it as an unallocated customer advance.
          </DialogDescription>
        </DialogHeader>

        <div className="grid gap-4 text-sm py-2">
          {!invoice && (
            <div className="grid gap-1.5">
              <Label>Customer</Label>
              <Select value={customerId} onValueChange={(value) => {
                setCustomerId(value);
                setManualAllocations({});
                setAutoAllocate(false);
              }}>
                <SelectTrigger><SelectValue placeholder={customersLoading ? "Loading customers…" : "Select customer"} /></SelectTrigger>
                <SelectContent>
                  {customers.map((customer) => (
                    <SelectItem key={customer.id} value={String(customer.id)}>
                      {customer.name} ({customer.code})
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          )}

          {invoice && (
            <div className="rounded-md border bg-muted/40 p-3 text-xs flex justify-between">
              <span className="font-semibold">{invoice.customerName} ({invoice.customerCode})</span>
              <span>Starting invoice: {invoice.invoiceNumber}</span>
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 items-end">
            <div className="grid gap-1.5">
              <Label>Receipt Amount (NPR)</Label>
              <Input type="number" min="0.01" step="0.01" value={amount}
                onChange={(event) => setAmount(event.target.value)} placeholder="0.00" />
            </div>
            <div className="grid gap-1.5">
              <Label>Payment Method</Label>
              <Select value={paymentMethod} onValueChange={(value: PaymentMethod) => setPaymentMethod(value)}>
                <SelectTrigger><SelectValue /></SelectTrigger>
                <SelectContent>
                  {PAYMENT_METHODS.map((method) => <SelectItem key={method} value={method}>{PAYMENT_METHOD_LABELS[method]}</SelectItem>)}
                </SelectContent>
              </Select>
            </div>
            <div className="grid gap-1.5">
              <Label>Receipt Date (AD)</Label>
              <Input type="date" value={receiptDate} onChange={(event) => setReceiptDate(event.target.value)} />
              {receiptDate && <span className="text-[11px] text-muted-foreground">{formatBsLong(receiptDate)} BS</span>}
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3">
            <label className="flex items-center gap-2">
              <Checkbox checked={autoAllocate} onCheckedChange={(checked) => setAutoAllocate(checked === true)}
                disabled={!selectedCustomerId || customerInvoices.length === 0} />
              <span className="font-medium">Auto-Allocate (FIFO)</span>
            </label>
            <Button type="button" variant="outline" size="sm" onClick={() => {
              setAutoAllocate(false);
              setManualAllocations({});
            }}>
              Keep full amount as advance
            </Button>
          </div>

          {selectedCustomerId && (
            <div className="rounded-md border overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full min-w-[820px] text-xs">
                  <thead className="bg-muted/60">
                    <tr>
                      <th className="text-left p-2">Invoice #</th>
                      <th className="text-left p-2">Date (BS / AD)</th>
                      <th className="text-left p-2">Due Date</th>
                      <th className="text-right p-2">Total</th>
                      <th className="text-right p-2">Balance Due</th>
                      <th className="text-left p-2 min-w-36">Allocate</th>
                    </tr>
                  </thead>
                  <tbody>
                    {invoicesLoading ? (
                      <tr><td colSpan={6} className="p-4 text-center text-muted-foreground"><Loader2 className="inline size-4 animate-spin mr-2" />Loading invoices…</td></tr>
                    ) : customerInvoices.length === 0 ? (
                      <tr><td colSpan={6} className="p-4 text-center text-muted-foreground">No open invoices. This receipt will remain a customer advance.</td></tr>
                    ) : customerInvoices.map((row) => {
                      const value = autoAllocate ? (fifoAllocations[row.id] ?? 0) : (Number(manualAllocations[row.id]) || 0);
                      return (
                        <tr key={row.id} className="border-t">
                          <td className="p-2 font-mono font-semibold">{row.invoiceNumber}</td>
                          <td className="p-2">
                            <div>{row.invoiceDateNp || "—"} BS</div>
                            <div className="text-muted-foreground">{formatDate(row.invoiceDate)} AD</div>
                          </td>
                          <td className="p-2">
                            {row.dueDate ? <><div>{formatBsLong(row.dueDate)} BS</div><div className="text-muted-foreground">{formatDate(row.dueDate)} AD</div></> : "—"}
                          </td>
                          <td className="p-2 text-right">{formatMoney(row.totalAmount, row.currency)}</td>
                          <td className="p-2 text-right font-medium">{formatMoney(row.balanceAmount, row.currency)}</td>
                          <td className="p-2">
                            <div className="flex items-center gap-2">
                              <Input type="number" min="0" max={row.balanceAmount} step="0.01"
                                value={value || ""} disabled={autoAllocate}
                                onChange={(event) => setAllocation(row.id, event.target.value)} />
                              <Button type="button" variant="ghost" size="sm" className="h-8 px-2"
                                disabled={autoAllocate}
                                onClick={() => applyFullAllocation(row)}>Full</Button>
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          <div className="grid grid-cols-3 gap-2 rounded-md bg-muted/40 p-3 text-xs">
            <div><span className="block text-muted-foreground">Total Received</span><strong>{formatMoney(amountValue)}</strong></div>
            <div><span className="block text-muted-foreground">Total Allocated</span><strong>{formatMoney(liveAmounts.totalAllocated)}</strong></div>
            <div><span className="block text-muted-foreground">Unallocated Advance</span><strong className="text-emerald-700">{formatMoney(liveAmounts.unallocated)}</strong></div>
          </div>

          {paymentMethod === "CHEQUE" && (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="grid gap-1.5">
                <Label>Cheque Number</Label>
                <Input value={reference} onChange={(event) => setReference(event.target.value)} placeholder="Cheque number" />
              </div>
              <div className="grid gap-1.5">
                <Label>Cheque Date (AD)</Label>
                <Input type="date" value={chequeDate} onChange={(event) => setChequeDate(event.target.value)} />
                {chequeDate && <span className="text-[11px] text-muted-foreground">{formatBsLong(chequeDate)} BS</span>}
              </div>
              {isPostDated && <Badge className="sm:col-span-2 w-fit bg-amber-100 text-amber-800 hover:bg-amber-100">
                Will save as Pending Clearance until cleared
              </Badge>}
            </div>
          )}

          {paymentMethod !== "CHEQUE" && (
            <div className="grid grid-cols-2 gap-3">
              <div className="grid gap-1.5">
                <Label>Reference / Transaction ID</Label>
                <Input value={reference} onChange={(event) => setReference(event.target.value)} placeholder="Bank, card, or wallet reference" />
              </div>
              <div className="grid gap-1.5">
                <Label>Notes (Optional)</Label>
                <Input value={notes} onChange={(event) => setNotes(event.target.value)} placeholder="Receipt notes" />
              </div>
            </div>
          )}
          {paymentMethod === "CHEQUE" && (
            <div className="grid gap-1.5"><Label>Notes (Optional)</Label>
              <Input value={notes} onChange={(event) => setNotes(event.target.value)} placeholder="Receipt notes" />
            </div>
          )}

          {!selectedCustomerId && !invoice && <p className="text-xs text-muted-foreground">Choose a customer to load open invoices or record an advance.</p>}
          {error && <p className="text-sm text-red-600 font-medium"><AlertCircle className="inline size-4 mr-1" />{error}</p>}
        </div>

        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>Cancel</Button>
          <Button onClick={handleSubmit} disabled={isLoading || amountValue <= 0 || !selectedCustomerId
            || liveAmounts.totalAllocated > amountValue + 0.00001
            || (paymentMethod === "CHEQUE" && !chequeDate)}>
            {isLoading ? "Posting…" : <><Sparkles className="mr-1 size-4" />Confirm Receipt</>}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
