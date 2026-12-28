"use client";

import * as React from "react";
import { Banknote, CreditCard, Loader2, Wallet } from "lucide-react";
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
import {
  POS_PAYMENT_METHODS,
  POS_PAYMENT_METHOD_LABELS,
  type PosInvoiceType,
  type PosPaymentMethod,
} from "@/services/pos-transaction.service";
import { useGetActiveCustomersQuery } from "@/services/customer.service";
import { formatPosCurrency } from "@/lib/pos-format";
import { computeNepalTax } from "@/lib/pos-tax";
import { useSelectedCompany } from "@/config/company-context";
import { useAppSelector } from "@/store/hooks";
import { useGetPosCompanyConfigQuery } from "@/services/company-config.service";
import { cn } from "@/lib/utils";

const WALK_IN = "walk-in";
const ABBREVIATED_MAX_GRAND_TOTAL = 10000;

interface SettlementDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  total: number;
  subtotal?: number;
  vatTotal?: number;
  nonTaxableAmount?: number;
  hasExciseItem?: boolean;
  isSubmitting: boolean;
  onConfirm: (payment: {
    paymentMethod: PosPaymentMethod;
    amountTendered?: number;
    paymentReference?: string;
    customerId?: number;
    customerName?: string;
    customerPanNumber?: string;
    discountAmount?: number;
    invoiceType?: PosInvoiceType;
  }) => void;
}

export function SettlementDialog({
  open,
  onOpenChange,
  total,
  subtotal,
  vatTotal: _vatTotal,
  nonTaxableAmount,
  hasExciseItem = false,
  isSubmitting,
  onConfirm,
}: SettlementDialogProps) {
  const { data: customers, isLoading: customersLoading } = useGetActiveCustomersQuery(undefined, { skip: !open });
  const [method, setMethod] = React.useState<PosPaymentMethod>("CASH");
  const [tendered, setTendered] = React.useState("");
  const [reference, setReference] = React.useState("");
  const [customerId, setCustomerId] = React.useState(WALK_IN);
  const [customerPan, setCustomerPan] = React.useState("");
  const [discount, setDiscount] = React.useState(0);
  const [nonTaxable, setNonTaxable] = React.useState(0);
  const [customerSearch, setCustomerSearch] = React.useState("");
  const [invoiceType, setInvoiceType] = React.useState<PosInvoiceType>("ABBREVIATED_TAX_INVOICE");

  const selectedCompany = useSelectedCompany();
  const tenantId = useAppSelector((s) => s.auth.tenantId);
  const companyId = selectedCompany?.id;

  const { data: posConfig } = useGetPosCompanyConfigQuery(
    { tenantId: tenantId ?? "", companyId: companyId ?? 0 },
    { skip: !companyId || !tenantId || !open }
  );

  const availableMethods = React.useMemo(() => {
    if (!posConfig?.enabledPaymentMethods) {
      return POS_PAYMENT_METHODS;
    }
    const enabled = (posConfig.enabledPaymentMethods as string)
      .split(",")
      .map((s: string) => s.trim().toUpperCase());
    const filtered = POS_PAYMENT_METHODS.filter((m) => enabled.includes(m));
    return filtered.length > 0 ? filtered : POS_PAYMENT_METHODS;
  }, [posConfig?.enabledPaymentMethods]);

  const isVatApplicable = Boolean(selectedCompany?.vatRegistered);
  const baseSubtotal = subtotal ?? total;

  React.useEffect(() => {
    if (open) {
      setMethod(availableMethods[0] || "CASH");
      setTendered("");
      setReference("");
      setCustomerId(WALK_IN);
      setCustomerPan("");
      setDiscount(0);
      setNonTaxable(!isVatApplicable ? baseSubtotal : (nonTaxableAmount ?? 0));
      setCustomerSearch("");
    }
  }, [open, isVatApplicable, baseSubtotal, nonTaxableAmount, availableMethods]);

  React.useEffect(() => {
    if (!availableMethods.includes(method)) {
      setMethod(availableMethods[0] || "CASH");
    }
  }, [availableMethods, method]);

  const isWalkIn = customerId === WALK_IN;
  const customerList = React.useMemo(() => customers ?? [], [customers]);
  const selectedCustomer = customerList.find((c) => String(c.id) === customerId);

  const filteredCustomers = React.useMemo(() => {
    if (!customerSearch.trim()) return customerList.slice(0, 50);
    const q = customerSearch.toLowerCase().trim();
    return customerList.filter(
      (c) =>
        c.name.toLowerCase().includes(q) ||
        (c.panNumber && c.panNumber.includes(q)) ||
        (c.phone && c.phone.includes(q))
    ).slice(0, 50);
  }, [customerList, customerSearch]);

  const tax = computeNepalTax(baseSubtotal, discount, nonTaxable, isVatApplicable ? 0.13 : 0);
  const isCashRoundingEnabled = posConfig?.cashRounding ?? true;
  const rawDue = tax.taxable + tax.vat + tax.nonTaxable;
  const effectiveDue = isCashRoundingEnabled && method === "CASH" ? Math.round(rawDue) : Math.round(rawDue * 100) / 100;
  const roundOff = Math.round((effectiveDue - rawDue) * 100) / 100;

  const hasValidBuyerPan = customerPan.trim().length === 9;
  const exceedsAbbreviatedCap = effectiveDue > ABBREVIATED_MAX_GRAND_TOTAL;
  const abbreviatedBlockedReason = !isVatApplicable
    ? null
    : exceedsAbbreviatedCap && hasExciseItem
    ? "Grand total exceeds Rs 10,000 and cart contains excise item(s)."
    : exceedsAbbreviatedCap
    ? "Grand total exceeds Rs 10,000 limit."
    : hasExciseItem
    ? "Cart contains an item subject to excise duty."
    : null;
  const mustIssueFullTaxInvoice = isVatApplicable && (exceedsAbbreviatedCap || Boolean(hasExciseItem) || hasValidBuyerPan);

  React.useEffect(() => {
    if (!isVatApplicable) {
      setInvoiceType("PAN_INVOICE");
      return;
    }
    if (mustIssueFullTaxInvoice) {
      setInvoiceType("TAX_INVOICE");
    } else if (open) {
      setInvoiceType((prev) => (prev === "PAN_INVOICE" ? "ABBREVIATED_TAX_INVOICE" : prev));
    }
  }, [open, isVatApplicable, mustIssueFullTaxInvoice]);

  React.useEffect(() => {
    if (open) {
      if (!isVatApplicable) {
        setInvoiceType("PAN_INVOICE");
      } else {
        setInvoiceType(
          total > ABBREVIATED_MAX_GRAND_TOTAL || hasExciseItem ? "TAX_INVOICE" : "ABBREVIATED_TAX_INVOICE"
        );
      }
    }
  }, [open, isVatApplicable, total, hasExciseItem]);

  const tenderedValue = Number(tendered);
  const hasTendered = tendered.trim() !== "" && Number.isFinite(tenderedValue);
  const change = hasTendered ? Math.max(tenderedValue - effectiveDue, 0) : 0;
  const isShort = hasTendered && tenderedValue < effectiveDue;
  const isCreditBlocked = method === "CREDIT" && isWalkIn;

  const submit = React.useCallback(() => {
    onConfirm({
      paymentMethod: method,
      amountTendered: method === "CASH" && hasTendered ? tenderedValue : undefined,
      paymentReference: reference.trim() || undefined,
      customerId: isWalkIn ? undefined : selectedCustomer?.id,
      customerName: isWalkIn ? undefined : selectedCustomer?.name,
      customerPanNumber: customerPan.trim() || undefined,
      discountAmount: discount > 0 ? discount : undefined,
      invoiceType,
    });
  }, [
    onConfirm,
    method,
    hasTendered,
    tenderedValue,
    reference,
    isWalkIn,
    selectedCustomer,
    customerPan,
    discount,
    invoiceType,
  ]);

  // Hotkeys
  React.useEffect(() => {
    if (!open) return;
    const handler = (e: KeyboardEvent) => {
      if (e.key === "F1") { e.preventDefault(); setMethod("CASH"); }
      else if (e.key === "F2") { e.preventDefault(); setMethod("DIGITAL_WALLET"); }
      else if (e.key === "F3") { e.preventDefault(); setMethod("CARD"); }
      else if (e.key === "F4") { e.preventDefault(); setMethod("OTHER"); }
      else if (e.key === "Enter" && !isSubmitting && !isShort) { e.preventDefault(); submit(); }
    };
    window.addEventListener("keydown", handler);
    return () => window.removeEventListener("keydown", handler);
  }, [open, isSubmitting, isShort, submit]);

  const isTaxInvoice = isVatApplicable && invoiceType === "TAX_INVOICE";

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>Settlement</DialogTitle>
          <DialogDescription>
            {!isVatApplicable
              ? "Cash Invoice / Bill (नगद बिल - Non-VAT Business)"
              : isTaxInvoice
              ? "Tax Invoice (कर बिजक)"
              : "Abbreviated Tax Invoice (संक्षिप्त कर बिजक)"}
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-4">
          {isVatApplicable && (
            <div className="space-y-2 rounded-lg border bg-muted/20 p-3">
              <Label className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                Invoice Type (IRD Nepal)
              </Label>
              <div className="grid grid-cols-2 gap-2">
                <Button
                  type="button"
                  size="sm"
                  variant={invoiceType === "ABBREVIATED_TAX_INVOICE" ? "default" : "outline"}
                  disabled={mustIssueFullTaxInvoice}
                  onClick={() => setInvoiceType("ABBREVIATED_TAX_INVOICE")}
                  className="text-xs"
                >
                  Abbreviated Tax Invoice
                </Button>
                <Button
                  type="button"
                  size="sm"
                  variant={invoiceType === "TAX_INVOICE" ? "default" : "outline"}
                  onClick={() => setInvoiceType("TAX_INVOICE")}
                  className="text-xs"
                >
                  Tax Invoice
                </Button>
              </div>
              {abbreviatedBlockedReason && (
                <p className="text-[11px] text-amber-700 dark:text-amber-300 font-medium">
                  Switched to full Tax Invoice automatically: {abbreviatedBlockedReason} Please enter buyer details / PAN if applicable.
                </p>
              )}
            </div>
          )}
          {/* Customer */}
          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <Label>Customer</Label>
              {customerList.length > 10 && (
                <input
                  type="text"
                  placeholder="Filter name/phone/PAN..."
                  value={customerSearch}
                  onChange={(e) => setCustomerSearch(e.target.value)}
                  className="h-6 text-xs px-2 border rounded bg-background"
                />
              )}
            </div>
            <Select
              value={customerId}
              onValueChange={(value) => {
                setCustomerId(value);
                const customer = customerList.find((c) => String(c.id) === value);
                setCustomerPan(customer?.panNumber ?? "");
              }}
            >
              <SelectTrigger>
                <SelectValue placeholder={customersLoading ? "Loading…" : "Walk-in customer"} />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value={WALK_IN}>Walk-in customer</SelectItem>
                {filteredCustomers.map((customer) => (
                  <SelectItem key={customer.id} value={String(customer.id)}>
                    {customer.name}
                    {customer.phone ? ` · ${customer.phone}` : ""}
                    {customer.panNumber ? ` (PAN: ${customer.panNumber})` : ""}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <Label htmlFor="customer-pan">Buyer PAN (9 digits)</Label>
              {abbreviatedBlockedReason && !customerPan && (
                <span className="text-[11px] font-semibold text-amber-600 dark:text-amber-400">
                  Full Tax Invoice required
                </span>
              )}
            </div>
            <Input
              id="customer-pan"
              value={customerPan}
              onChange={(e) => setCustomerPan(e.target.value.replace(/\D/g, ""))}
              placeholder="123456789"
              maxLength={9}
              className={customerPan && customerPan.length !== 9 ? "border-amber-500 focus-visible:ring-amber-500" : ""}
            />
            {customerPan && customerPan.length !== 9 && (
              <p className="text-[11px] text-amber-600 dark:text-amber-400">
                Nepal IRD PAN must be exactly 9 numeric digits ({customerPan.length}/9 entered).
              </p>
            )}
          </div>

          {/* Method selector */}
          <div className="grid grid-cols-2 gap-2">
            {availableMethods.map((option) => (
              <Button
                key={option}
                type="button"
                variant={method === option ? "default" : "outline"}
                className={cn(
                  "h-14 flex-col gap-1 transition-all",
                  method === option
                    ? "bg-primary text-primary-foreground shadow-sm"
                    : "border-border bg-card hover:bg-accent hover:text-accent-foreground text-foreground"
                )}
                onClick={() => setMethod(option)}
              >
                {option === "CASH" ? <Banknote className="h-5 w-5" /> : option === "CARD" ? <CreditCard className="h-5 w-5" /> : <Wallet className="h-5 w-5" />}
                <span className="text-xs font-semibold">{POS_PAYMENT_METHOD_LABELS[option]}</span>
              </Button>
            ))}
          </div>

          {/* Tax breakdown */}
          <div className="rounded-lg border bg-muted/30 p-3 text-sm">
            <div className="flex justify-between"><span>Gross Total</span><span>{formatPosCurrency(tax.grossTotal)}</span></div>
            <div className="flex justify-between"><span>Discount</span><span>{formatPosCurrency(tax.discount)}</span></div>
            <div className="flex justify-between"><span>Non-Taxable</span><span>{formatPosCurrency(tax.nonTaxable)}</span></div>
            {isVatApplicable ? (
              tax.taxable > 0 ? (
                <>
                  <div className="flex justify-between"><span>Taxable (13% base)</span><span>{formatPosCurrency(tax.taxable)}</span></div>
                  <div className="flex justify-between"><span>Nepal VAT (13%)</span><span>{formatPosCurrency(tax.vat)}</span></div>
                </>
              ) : (
                <div className="flex justify-between text-sky-400">
                  <span>Tax</span><span>Zero-Rated / Exempt (0%)</span>
                </div>
              )
            ) : (
              <div className="flex justify-between text-muted-foreground">
                <span>Tax</span><span>Non-VAT / Cash Bill (PAN Only 0%)</span>
              </div>
            )}
            <div className="flex justify-between"><span>Round-off</span><span>{formatPosCurrency(roundOff)}</span></div>
            <div className="flex justify-between font-bold"><span>Grand Net Payable</span><span>{formatPosCurrency(effectiveDue)}</span></div>
          </div>

          {/* Discount / non-taxable inputs */}
          <div className="grid grid-cols-2 gap-2">
            <div className="space-y-1">
              <Label htmlFor="discount">Discount</Label>
              <Input id="discount" type="number" min={0} value={discount} onChange={(e) => setDiscount(Number(e.target.value) || 0)} />
            </div>
            <div className="space-y-1">
              <Label htmlFor="nontax">Non-Taxable</Label>
              <Input id="nontax" type="number" min={0} value={nonTaxable} onChange={(e) => setNonTaxable(Number(e.target.value) || 0)} />
            </div>
          </div>

          {method === "CASH" && (
            <div className="space-y-2">
              <Label htmlFor="tendered">Cash tendered</Label>
              <Input
                id="tendered"
                type="number"
                min={0}
                step="0.01"
                value={tendered}
                onChange={(e) => setTendered(e.target.value)}
                placeholder={tax.grandTotal.toFixed(2)}
                className="h-12 text-lg"
              />
              <div className="flex flex-wrap gap-2">
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  onClick={() => setTendered(tax.grandTotal.toFixed(2))}
                >
                  Exact (Rs {tax.grandTotal.toFixed(2)})
                </Button>
                {/* Nepali quick currency note adders */}
                {[50, 100, 500, 1000].map((amt) => (
                  <Button
                    key={amt}
                    type="button"
                    variant="outline"
                    size="sm"
                    className="font-mono text-xs border-border bg-card hover:bg-accent hover:text-accent-foreground text-foreground font-medium"
                    onClick={() => {
                      const cur = Number(tendered) || 0;
                      setTendered(String(cur + amt));
                    }}
                  >
                    +{amt}
                  </Button>
                ))}
                {/* Dynamic round-up options */}
                {tax.grandTotal > 0 && Math.ceil(tax.grandTotal / 500) * 500 > tax.grandTotal && (
                  <Button
                    type="button"
                    variant="secondary"
                    size="sm"
                    onClick={() => setTendered(String(Math.ceil(tax.grandTotal / 500) * 500))}
                  >
                    Rs {Math.ceil(tax.grandTotal / 500) * 500}
                  </Button>
                )}
                {tax.grandTotal > 0 && Math.ceil(tax.grandTotal / 1000) * 1000 > tax.grandTotal && (
                  <Button
                    type="button"
                    variant="secondary"
                    size="sm"
                    onClick={() => setTendered(String(Math.ceil(tax.grandTotal / 1000) * 1000))}
                  >
                    Rs {Math.ceil(tax.grandTotal / 1000) * 1000}
                  </Button>
                )}
              </div>
              {hasTendered && (
                <p className={isShort ? "text-sm text-destructive" : "text-sm text-emerald-600"}>
                  {isShort ? `Short by ${formatPosCurrency(total - tenderedValue)}` : `Change due ${formatPosCurrency(change)}`}
                </p>
              )}
            </div>
          )}

          {method !== "CASH" && (
            <div className="space-y-2">
              <Label htmlFor="reference">Reference (approval code / txn id)</Label>
              <Input id="reference" value={reference} onChange={(e) => setReference(e.target.value)} placeholder="Optional" />
            </div>
          )}

          {method === "CREDIT" && (
            <div className={cn("rounded-lg p-3 text-xs border space-y-1.5", isWalkIn ? "bg-red-500/10 border-red-500/30 text-red-700 dark:text-red-300" : "bg-blue-500/10 border-blue-500/30 text-blue-700 dark:text-blue-300")}>
              <div className="font-semibold flex items-center gap-1.5">
                <span>Credit Sale (उधारो बिक्री)</span>
              </div>
              {isWalkIn ? (
                <p>⚠️ Please select a registered customer above. Credit sales cannot be issued to anonymous walk-in customers.</p>
              ) : (
                <div className="space-y-0.5">
                  <p>Customer: <span className="font-semibold">{selectedCustomer?.name}</span></p>
                  {selectedCustomer?.creditLimit !== undefined && (
                    <p>Credit Limit: <span className="font-mono font-semibold">NPR {Number(selectedCustomer.creditLimit || 0).toLocaleString()}</span></p>
                  )}
                  <p className="text-[11px] opacity-80">This bill will be recorded against the customer&apos;s Accounts Receivable balance.</p>
                </div>
              )}
            </div>
          )}

          {method === "DIGITAL_WALLET" && (
            <div className="rounded-lg border p-3 text-center text-sm text-muted-foreground">
              Dynamic QR for Rs {tax.grandTotal.toFixed(2)} (counter + bill trace) would render here.
            </div>
          )}
        </div>

        <DialogFooter>
          <Button
            type="button"
            variant="outline"
            className="border-border hover:bg-accent hover:text-accent-foreground"
            onClick={() => onOpenChange(false)}
            disabled={isSubmitting}
          >
            Cancel
          </Button>
          <Button type="button" onClick={submit} disabled={isSubmitting || isShort || isCreditBlocked} className="bg-primary text-primary-foreground font-semibold">
            {isSubmitting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
            Complete sale
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
