"use client";

import * as React from "react";
import { CheckCircle2, Printer } from "lucide-react";
import { QRCodeSVG } from "qrcode.react";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Separator } from "@/components/ui/separator";
import { Badge } from "@/components/ui/badge";
import {
  POS_PAYMENT_METHOD_LABELS,
  type PosReceipt,
} from "@/services/pos-transaction.service";
import { useSelectedCompany, useSelectedFiscalYear } from "@/config/company-context";
import { useGetCompanyQuery } from "@/services/company.service";
import { formatPosCurrency as currency } from "@/lib/pos-format";

interface ReceiptDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  receipt: PosReceipt | null;
}

/**
 * The post-sale receipt.
 *
 * Shows the frozen transaction snapshot plus the session and register context,
 * exactly what a printed slip carries. `window.print()` prints just the dialog
 * on a desktop terminal; on a phone the same view is the customer's copy.
 */
export function ReceiptDialog({ open, onOpenChange, receipt }: ReceiptDialogProps) {
  const selectedCompany = useSelectedCompany();
  const selectedFiscalYear = useSelectedFiscalYear();
  const { data: fullCompany } = useGetCompanyQuery(selectedCompany?.id ?? 0, {
    skip: !selectedCompany?.id,
  });

  React.useEffect(() => {
    if (!open) return;
    const handler = (event: KeyboardEvent) => {
      if (event.key.toLowerCase() === "p" && !event.metaKey && !event.ctrlKey) {
        event.preventDefault();
        window.print();
      }
    };
    window.addEventListener("keydown", handler);
    return () => window.removeEventListener("keydown", handler);
  }, [open]);

  if (!receipt) return null;
  const { transaction, sessionNumber, registerCode, registerName } = receipt;
  const fyQueryValue =
    transaction.fiscalYearId != null
      ? String(transaction.fiscalYearId)
      : selectedFiscalYear?.name ?? "";

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader className="print:hidden">
          <DialogTitle className="flex items-center gap-2 text-emerald-600">
            <CheckCircle2 className="h-5 w-5" />
            Sale complete
          </DialogTitle>
        </DialogHeader>

        <div id="pos-thermal-receipt" className="space-y-3 text-sm">
          <div className="text-center">
            {selectedCompany && (
              <>
                <p className="text-base font-bold uppercase">{fullCompany?.companyName || selectedCompany.name}</p>
                {fullCompany?.panNumber && (
                  <p className="font-mono text-xs text-muted-foreground">TPIN/PAN: {fullCompany.panNumber}</p>
                )}
                {fullCompany?.address && (
                  <p className="text-xs text-muted-foreground">{fullCompany.address}</p>
                )}
                {fullCompany?.phone && (
                  <p className="text-xs text-muted-foreground">Tel: {fullCompany.phone}</p>
                )}
                <Separator className="my-2" />
              </>
            )}
            <p className="font-semibold text-xs tracking-wider uppercase">
              {!fullCompany?.vatRegistered
                ? "नगद बिल (CASH BILL)"
                : transaction.isTaxInvoice
                ? "कर बिजक (TAX INVOICE)"
                : "संक्षिप्त कर बिजक (ABBREVIATED TAX INVOICE)"}
            </p>
            {transaction.printCount && transaction.printCount > 1 && (
              <p className="text-xs font-bold text-red-600 print:text-black uppercase tracking-wider">
                प्रतिलिपि / COPY (Copy #{transaction.printCount - 1})
              </p>
            )}
            {transaction.transactionNumber?.startsWith("OFF-REC") && (
              <div className="my-1">
                <Badge variant="outline" className="border-amber-500/50 bg-amber-50 text-amber-700 text-[10px]">
                  अफलाइन बिजक (OFFLINE RECEIPT - PENDING CLOUD SYNC)
                </Badge>
              </div>
            )}
            <p className="text-base font-bold font-mono">{transaction.transactionNumber}</p>
            <p className="text-xs text-muted-foreground">
              Date: {transaction.transactionDateNp} ({transaction.transactionDate})
            </p>
            <p className="text-xs text-muted-foreground">
              Counter: {registerName} ({registerCode}) · Shift: {sessionNumber}
            </p>
            <p className="text-xs text-muted-foreground">
              Cashier: {transaction.cashierName}
            </p>
            {transaction.customerName && transaction.customerName !== "Walk-in Customer" && (
              <div className="mt-1 border-t border-dashed pt-1 text-left text-xs">
                <p>Buyer: <span className="font-medium">{transaction.customerName}</span></p>
                {transaction.customerPanNumber && (
                  <p className="font-mono">Buyer PAN: {transaction.customerPanNumber}</p>
                )}
              </div>
            )}
          </div>

          <Separator />

          <ul className="space-y-1">
            {transaction.lines.map((line) => (
              <li key={line.id} className="flex justify-between gap-2">
                <span className="min-w-0 truncate">
                  {line.quantity} {line.uomCode} × {line.itemName}
                </span>
                <span className="shrink-0">{currency(line.lineAmount)}</span>
              </li>
            ))}
          </ul>

          <Separator />

          <div className="flex justify-between text-xs">
            <span className="text-muted-foreground">Subtotal</span>
            <span>{currency(transaction.subtotalAmount)}</span>
          </div>
          {transaction.discountAmount != null && transaction.discountAmount > 0 && (
            <div className="flex justify-between text-xs text-emerald-600">
              <span>Discount</span>
              <span>-{currency(transaction.discountAmount)}</span>
            </div>
          )}
          <div className="flex justify-between text-xs">
            <span className="text-muted-foreground">Taxable Amount</span>
            <span>{currency(transaction.taxableAmount)}</span>
          </div>
          <div className="flex justify-between text-xs">
            <span className="text-muted-foreground">
              {transaction.vatAmount > 0
                ? "VAT (13%)"
                : fullCompany?.vatRegistered
                ? "Tax (Zero-Rated / Exempt)"
                : "Tax (Non-VAT 0%)"}
            </span>
            <span>{currency(transaction.vatAmount)}</span>
          </div>
          <div className="flex justify-between text-base font-bold border-t border-b border-dashed py-1">
            <span>Grand Total</span>
            <span>{currency(transaction.totalAmount)}</span>
          </div>

          {transaction.paymentMethod && (
            <div className="space-y-0.5 text-xs">
              <div className="flex justify-between">
                <span className="text-muted-foreground">
                  Payment: {POS_PAYMENT_METHOD_LABELS[transaction.paymentMethod]}
                </span>
                <span>{currency(transaction.amountTendered ?? transaction.totalAmount)}</span>
              </div>
              {transaction.changeAmount != null && transaction.changeAmount > 0 && (
                <div className="flex justify-between font-medium">
                  <span>Change Due</span>
                  <span>{currency(transaction.changeAmount)}</span>
                </div>
              )}
            </div>
          )}

          {/* IRD Verification QR Code */}
          <div className="flex flex-col items-center justify-center pt-2 pb-1">
            <div className="bg-white p-1 rounded border border-border print:border-black/30 shadow-2xs">
              <QRCodeSVG
                value={
                  fullCompany?.panNumber
                    ? `https://taxpayer.ird.gov.np/verify?pan=${fullCompany.panNumber}&bill=${transaction.transactionNumber}${fyQueryValue ? `&fy=${fyQueryValue}` : ""}`
                    : `${fullCompany?.companyName || "ERP"}|${transaction.transactionNumber}|${transaction.totalAmount}|${transaction.transactionDateNp}`
                }
                size={72}
                level="M"
              />
            </div>
            <p className="text-[10px] text-muted-foreground mt-1 font-mono">
              Scan to verify at IRD Portal
            </p>
          </div>

          <p className="text-center text-xs text-muted-foreground pt-1">
            ** Thank You, Visit Again! **
          </p>
        </div>

        <div className="flex gap-2 print:hidden">
          <Button variant="outline" className="flex-1" onClick={() => window.print()}>
            <Printer className="mr-2 h-4 w-4" />
            Print Slip
          </Button>
          <Button className="flex-1" autoFocus onClick={() => onOpenChange(false)}>
            New sale
          </Button>
        </div>

        <style jsx global>{`
          @media print {
            body * {
              visibility: hidden;
            }
            #pos-thermal-receipt,
            #pos-thermal-receipt * {
              visibility: visible;
            }
            #pos-thermal-receipt {
              position: absolute;
              left: 0;
              top: 0;
              width: 80mm;
              max-width: 80mm;
              margin: 0;
              padding: 4mm;
              font-family: monospace;
              font-size: 11px;
              color: #000;
              background: #fff;
            }
          }
        `}</style>
      </DialogContent>
    </Dialog>
  );
}
