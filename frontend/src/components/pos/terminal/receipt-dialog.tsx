"use client";
/* eslint-disable @next/next/no-img-element -- Print/thermal receipt template requires native <img> for reliable browser printing and PDF export */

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
import {
  companyInvoiceSettingsService,
  type CompanyInvoiceSettings,
  type InvoiceFormat,
  type PaperSize,
} from "@/services/company-invoice-settings.service";
import { formatPosCurrency as currency } from "@/lib/pos-format";
import { amountToWords } from "@/lib/sales-format";
import {
  PrintPortal,
  paperSizeToPrintVariant,
  usePrintDocument,
} from "@/components/print/print-portal";
import {
  InvoiceDocument,
  type InvoiceDocumentData,
} from "@/components/invoice/InvoiceDocument";
import { cn } from "@/lib/utils";

interface ReceiptDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  receipt: PosReceipt | null;
}

function formatScheduleTag(format: InvoiceFormat): string {
  switch (format) {
    case "SCHEDULE_5":
      return "Schedule - 5";
    case "SCHEDULE_5KHA":
      return "Schedule - 5kha";
    case "SCHEDULE_6":
      return "Schedule - 6";
    default:
      return "Schedule - 5";
  }
}

/**
 * The post-sale receipt.
 *
 * Loads company invoice settings to apply branding, IRD schedule resolution,
 * QR / amount-in-words toggles, and configured POS paper size (80mm, 58mm, A4, A5).
 */
export function ReceiptDialog({ open, onOpenChange, receipt }: ReceiptDialogProps) {
  const selectedCompany = useSelectedCompany();
  const selectedFiscalYear = useSelectedFiscalYear();
  const { data: fullCompany } = useGetCompanyQuery(selectedCompany?.id ?? 0, {
    skip: !selectedCompany?.id,
  });

  const [invoiceSettings, setInvoiceSettings] =
    React.useState<CompanyInvoiceSettings | null>(null);
  const { triggerPrint, isPrinting } = usePrintDocument();

  React.useEffect(() => {
    if (!open || !selectedCompany?.id) return;
    let cancelled = false;
    companyInvoiceSettingsService
      .getSettings(selectedCompany.id)
      .then((settings) => {
        if (!cancelled) setInvoiceSettings(settings);
      })
      .catch(() => {
        if (!cancelled) setInvoiceSettings(null);
      });
    return () => {
      cancelled = true;
    };
  }, [open, selectedCompany?.id]);

  const lockedPaperSize =
    (receipt?.transaction.printPaperSize as PaperSize | undefined) || null;
  const posPaperSize: PaperSize =
    lockedPaperSize ?? invoiceSettings?.posPaperSize ?? "THERMAL_80MM";
  const printVariant = paperSizeToPrintVariant(posPaperSize);

  const handlePrint = React.useCallback(() => {
    triggerPrint({ variant: printVariant, delayMs: 80 });
  }, [triggerPrint, printVariant]);

  React.useEffect(() => {
    if (!open) return;
    const handler = (event: KeyboardEvent) => {
      if (event.key.toLowerCase() === "p" && !event.metaKey && !event.ctrlKey) {
        event.preventDefault();
        handlePrint();
      }
    };
    window.addEventListener("keydown", handler);
    return () => window.removeEventListener("keydown", handler);
  }, [open, handlePrint]);

  if (!receipt) return null;
  const { transaction, sessionNumber, registerCode, registerName } = receipt;
  const fyQueryValue =
    transaction.fiscalYearId != null
      ? String(transaction.fiscalYearId)
      : selectedFiscalYear?.name ?? "";

  const resolvedFormat = companyInvoiceSettingsService.resolveFormat(
    invoiceSettings,
    transaction.customerPanNumber ?? null,
    transaction.isTaxInvoice ? "TAX_INVOICE" : "POS_RECEIPT",
    transaction.totalAmount,
  );

  const primaryColor =
    invoiceSettings?.primaryColor &&
    /^#[0-9A-Fa-f]{6}$/.test(invoiceSettings.primaryColor)
      ? invoiceSettings.primaryColor
      : "#1E40AF";
  const showQr = invoiceSettings?.showQrCode ?? true;
  const showWords = invoiceSettings?.showAmountWords ?? true;
  const footerMessage = invoiceSettings?.footerMessage?.trim() || null;
  const logoUrl = invoiceSettings?.logoUrl?.trim() || null;
  const receiptStatusUpper = (transaction.status ?? "COMPLETED").toUpperCase();
  const isReceiptIssued = !["DRAFT", "CANCELLED", "VOID"].includes(receiptStatusUpper);
  const showReceiptStampAndSig =
    isReceiptIssued &&
    Boolean(invoiceSettings?.stampOnReceipts) &&
    Boolean(invoiceSettings?.stampImageUrl || invoiceSettings?.signatureImageUrl);
  const receiptStampHeightClass =
    invoiceSettings?.stampSignatureSize === "SMALL"
      ? "h-7 max-w-[80px]"
      : invoiceSettings?.stampSignatureSize === "LARGE"
        ? "h-14 max-w-[130px]"
        : "h-10 max-w-[100px]";

  const is58mm = posPaperSize === "THERMAL_58MM";
  const isSheetPaper = posPaperSize === "A4" || posPaperSize === "A5";

  const qrValue = fullCompany?.panNumber
    ? `https://taxpayer.ird.gov.np/verify?pan=${fullCompany.panNumber}&bill=${transaction.transactionNumber}${fyQueryValue ? `&fy=${fyQueryValue}` : ""}`
    : `${fullCompany?.companyName || "ERP"}|${transaction.transactionNumber}|${transaction.totalAmount}|${transaction.transactionDateNp}`;

  const docTitle = !fullCompany?.vatRegistered
    ? "नगद बिल (CASH BILL)"
    : transaction.isTaxInvoice
      ? "कर बिजक (TAX INVOICE)"
      : "संक्षिप्त कर बिजक (ABBREVIATED TAX INVOICE)";

  const sheetData: InvoiceDocumentData = {
    invoiceNumber: transaction.transactionNumber ?? "",
    status: isReceiptIssued ? "ISSUED" : receiptStatusUpper,
    sellerName: fullCompany?.companyName || selectedCompany?.name || "Company",
    sellerAddress: fullCompany?.address || "Nepal",
    sellerPan: fullCompany?.panNumber ?? null,
    buyerName: transaction.customerName || "Walk-in Customer",
    buyerPan: transaction.customerPanNumber ?? null,
    buyerAddress: transaction.deliveryAddress ?? null,
    invoiceDateBs: transaction.transactionDateNp,
    invoiceDateAd: transaction.transactionDate,
    transactionDate: transaction.transactionDate,
    transactionDateNp: transaction.transactionDateNp,
    fiscalYear: selectedFiscalYear?.name ?? null,
    paymentMethod: transaction.paymentMethod
      ? POS_PAYMENT_METHOD_LABELS[transaction.paymentMethod]
      : "Cash",
    lines: transaction.lines.map((line, idx) => ({
      lineNumber: idx + 1,
      hsCode: null,
      itemCode: line.itemCode || `ITEM-${line.itemId}`,
      itemName: line.itemName,
      uomCode: line.uomCode,
      quantity: line.quantity,
      unitPrice: line.unitPrice,
      lineAmount: line.lineAmount,
      discountPercentage: line.discountPercentage ?? null,
    })),
    subtotal: transaction.subtotalAmount,
    discountAmount: transaction.discountAmount ?? null,
    exemptAmount: transaction.exemptAmount ?? null,
    taxableAmount: transaction.taxableAmount,
    vatAmount: transaction.vatAmount,
    total: transaction.totalAmount,
    currency: transaction.currency || "NPR",
    qrPayload: qrValue,
    documentTitle: docTitle,
  };

  const renderThermalSlip = (forPrint: boolean) => (
    <div
      id={forPrint ? undefined : "pos-thermal-receipt"}
      className={cn(
        "mx-auto font-mono leading-tight",
        is58mm
          ? "w-full max-w-[58mm] text-[10px] space-y-2"
          : "w-full max-w-[80mm] text-[11px] space-y-2.5",
        forPrint
          ? "bg-white text-black p-0"
          : "border rounded-md p-3 bg-background text-foreground",
      )}
      style={
        !forPrint
          ? { borderColor: primaryColor, borderTopWidth: "3px" }
          : { borderTop: `2px solid ${primaryColor}`, paddingTop: "4px" }
      }
    >
      <div className="text-center space-y-0.5">
        {logoUrl && (
          <div className="flex justify-center pb-1">
            <img
              src={logoUrl}
              alt="Company logo"
              className={cn("object-contain", is58mm ? "h-8" : "h-10")}
            />
          </div>
        )}
        {selectedCompany && (
          <>
            <p
              className={cn(
                "font-bold uppercase tracking-wide",
                is58mm ? "text-xs" : "text-sm",
              )}
              style={!forPrint ? { color: primaryColor } : undefined}
            >
              {fullCompany?.companyName || selectedCompany.name}
            </p>
            {fullCompany?.panNumber && (
              <p className="text-[10px] text-muted-foreground">
                TPIN/PAN: {fullCompany.panNumber}
              </p>
            )}
            {fullCompany?.address && (
              <p className="text-[10px] text-muted-foreground">
                {fullCompany.address}
              </p>
            )}
            {fullCompany?.phone && (
              <p className="text-[10px] text-muted-foreground">
                Tel: {fullCompany.phone}
              </p>
            )}
            <Separator
              className="my-1.5"
              style={{ borderColor: primaryColor }}
            />
          </>
        )}

        <p className="font-bold text-[11px] tracking-wider uppercase">
          {docTitle}
        </p>
        <p className="text-[9.5px] text-muted-foreground">
          {formatScheduleTag(resolvedFormat)}
        </p>

        {transaction.printCount && transaction.printCount > 1 && (
          <p className="text-[10px] font-bold text-red-600 print:text-black uppercase tracking-wider">
            प्रतिलिपि / COPY (Copy #{transaction.printCount - 1})
          </p>
        )}

        {transaction.transactionNumber?.startsWith("OFF-REC") && (
          <div className="my-1">
            <Badge
              variant="outline"
              className="border-amber-500/50 bg-amber-50 text-amber-700 text-[9px]"
            >
              अफलाइन बिजक (OFFLINE RECEIPT - PENDING SYNC)
            </Badge>
          </div>
        )}

        <p className={cn("font-bold pt-0.5", is58mm ? "text-xs" : "text-sm")}>
          {transaction.transactionNumber}
        </p>
        <p className="text-[10px] text-muted-foreground">
          Date: {transaction.transactionDateNp} ({transaction.transactionDate})
        </p>
        <p className="text-[10px] text-muted-foreground">
          Counter: {registerName} ({registerCode}) · Shift: {sessionNumber}
        </p>
        <p className="text-[10px] text-muted-foreground">
          Cashier: {transaction.cashierName}
        </p>
        {transaction.customerName &&
          transaction.customerName !== "Walk-in Customer" && (
            <div className="mt-1 border-t border-dashed pt-1 text-left text-[10px]">
              <p>
                Buyer:{" "}
                <span className="font-semibold">{transaction.customerName}</span>
              </p>
              {transaction.customerPanNumber && (
                <p>Buyer PAN: {transaction.customerPanNumber}</p>
              )}
            </div>
          )}
      </div>

      <Separator className="border-dashed" />

      {/* Compact stacked monospace line items (58mm/57mm & 80mm compatible) */}
      <ul className="space-y-1.5 divide-y divide-dashed">
        {transaction.lines.map((line) => (
          <li key={line.id} className="pt-1 first:pt-0 space-y-0.5">
            <div className="font-semibold break-words leading-snug">
              {line.itemName}
            </div>
            <div className="flex justify-between gap-2 text-[10px]">
              <span className="text-muted-foreground">
                {line.quantity} {line.uomCode} × {currency(line.unitPrice)}
              </span>
              <span className="shrink-0 font-medium">
                {currency(line.lineAmount)}
              </span>
            </div>
          </li>
        ))}
      </ul>

      <Separator className="border-dashed" />

      <div className="space-y-0.5 text-[10px]">
        <div className="flex justify-between">
          <span className="text-muted-foreground">Subtotal</span>
          <span>{currency(transaction.subtotalAmount)}</span>
        </div>
        {transaction.discountAmount != null && transaction.discountAmount > 0 && (
          <div className="flex justify-between text-emerald-600">
            <span>Discount</span>
            <span>-{currency(transaction.discountAmount)}</span>
          </div>
        )}
        <div className="flex justify-between">
          <span className="text-muted-foreground">Taxable Amount</span>
          <span>{currency(transaction.taxableAmount)}</span>
        </div>
        <div className="flex justify-between">
          <span className="text-muted-foreground">
            {transaction.vatAmount > 0
              ? "VAT (13%)"
              : fullCompany?.vatRegistered
                ? "Tax (Zero-Rated / Exempt)"
                : "Tax (Non-VAT 0%)"}
          </span>
          <span>{currency(transaction.vatAmount)}</span>
        </div>
      </div>

      <div
        className={cn(
          "flex justify-between font-bold border-y py-1",
          is58mm ? "text-xs" : "text-sm",
        )}
        style={{
          borderColor: primaryColor,
          color: forPrint ? undefined : primaryColor,
        }}
      >
        <span>Grand Total</span>
        <span>{currency(transaction.totalAmount)}</span>
      </div>

      {transaction.paymentMethod && (
        <div className="space-y-0.5 text-[10px]">
          <div className="flex justify-between">
            <span className="text-muted-foreground">
              Payment: {POS_PAYMENT_METHOD_LABELS[transaction.paymentMethod]}
            </span>
            <span>
              {currency(transaction.amountTendered ?? transaction.totalAmount)}
            </span>
          </div>
          {transaction.changeAmount != null && transaction.changeAmount > 0 && (
            <div className="flex justify-between font-semibold">
              <span>Change Due</span>
              <span>{currency(transaction.changeAmount)}</span>
            </div>
          )}
        </div>
      )}

      {showWords && (
        <div className="border-t border-dashed pt-1 text-[9.5px] leading-snug">
          <span className="font-semibold">In Words: </span>
          <span className="italic capitalize">
            {amountToWords(transaction.totalAmount, transaction.currency || "NPR")}
          </span>
        </div>
      )}

      {showQr && (
        <div className="flex flex-col items-center justify-center pt-1.5 pb-0.5">
          <div className="bg-white p-1 rounded border border-border">
            <QRCodeSVG
              value={qrValue}
              size={is58mm ? 54 : 68}
              level="M"
            />
          </div>
          <p className="text-[9px] text-muted-foreground mt-1">
            Scan to verify at IRD Portal
          </p>
        </div>
      )}

      {showReceiptStampAndSig && (
        <div className="pt-2 border-t border-dashed flex flex-col items-center gap-1">
          <div className="flex items-end justify-center gap-2">
            {invoiceSettings?.stampImageUrl && (
              <img
                src={invoiceSettings.stampImageUrl}
                alt="Company stamp"
                className={cn("object-contain mix-blend-multiply print:mix-blend-multiply", receiptStampHeightClass)}
              />
            )}
            {invoiceSettings?.signatureImageUrl && (
              <img
                src={invoiceSettings.signatureImageUrl}
                alt="Authorized signature"
                className={cn("object-contain mix-blend-multiply print:mix-blend-multiply", receiptStampHeightClass)}
              />
            )}
          </div>
          <span className="text-[8.5px] text-muted-foreground">Authorized Stamp / Signature</span>
        </div>
      )}

      <p className="text-center text-[10px] text-muted-foreground pt-1 border-t border-dashed">
        {footerMessage || "** Thank You, Visit Again! **"}
      </p>
    </div>
  );

  const renderSheetReceipt = (forPrint: boolean) => (
    <div id={forPrint ? undefined : "pos-thermal-receipt"} className="space-y-2">
      <InvoiceDocument
        data={sheetData}
        format={resolvedFormat}
        settings={invoiceSettings}
        paperSize={posPaperSize}
        companyName={fullCompany?.companyName || selectedCompany?.name}
        companyAddress={fullCompany?.address ?? null}
        printCount={Math.max(0, (transaction.printCount ?? 1) - 1)}
        documentCategory="RECEIPT"
        forPrint={forPrint}
      />
      <div className="flex flex-wrap justify-between gap-2 text-[11px] text-muted-foreground border rounded px-3 py-1.5">
        <span>
          Counter: {registerName} ({registerCode}) · Shift: {sessionNumber} · Cashier:{" "}
          {transaction.cashierName}
        </span>
        {transaction.paymentMethod && (
          <span>
            Tendered: {currency(transaction.amountTendered ?? transaction.totalAmount)}
            {transaction.changeAmount != null && transaction.changeAmount > 0
              ? ` · Change: ${currency(transaction.changeAmount)}`
              : ""}
          </span>
        )}
      </div>
    </div>
  );

  return (
    <>
      <Dialog open={open} onOpenChange={onOpenChange}>
        <DialogContent
          className={cn(
            "max-h-[92vh] overflow-y-auto",
            isSheetPaper ? "sm:max-w-3xl" : "sm:max-w-md",
          )}
        >
          <DialogHeader className="no-print">
            <DialogTitle className="flex items-center gap-2 text-emerald-600">
              <CheckCircle2 className="h-5 w-5" />
              Sale complete
            </DialogTitle>
            {lockedPaperSize && (
              <p className="text-[11px] text-muted-foreground">
                Reprint locked to original format ({is58mm ? "58mm" : posPaperSize === "THERMAL_80MM" ? "80mm" : posPaperSize})
              </p>
            )}
          </DialogHeader>

          {isSheetPaper ? renderSheetReceipt(false) : renderThermalSlip(false)}

          <div className="flex gap-2 no-print">
            <Button
              variant="outline"
              className="flex-1"
              disabled={isPrinting}
              onClick={handlePrint}
            >
              <Printer className="mr-2 h-4 w-4" />
              Print Slip ({is58mm ? "58mm" : posPaperSize === "THERMAL_80MM" ? "80mm" : posPaperSize})
            </Button>
            <Button
              className="flex-1"
              autoFocus
              onClick={() => onOpenChange(false)}
            >
              New sale
            </Button>
          </div>
        </DialogContent>
      </Dialog>

      <PrintPortal variant={printVariant} enabled={open && !!receipt}>
        {isSheetPaper ? renderSheetReceipt(true) : renderThermalSlip(true)}
      </PrintPortal>
    </>
  );
}
