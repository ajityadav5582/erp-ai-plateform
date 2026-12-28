"use client";
/* eslint-disable @next/next/no-img-element -- Print/PDF invoice template requires native <img> for reliable browser printing and PDF export */

import * as React from "react";
import { QRCodeSVG } from "qrcode.react";
import {
  formatMoney,
  formatQty,
  formatDate,
  formatDateTime,
  amountToWords,
} from "@/lib/sales-format";
import { formatCompanyPrintAddress } from "@/components/print/print-document-header";
import { PrintSignatureBlock } from "@/components/print/print-signature-block";
import { cn } from "@/lib/utils";
import type { Company } from "@/services/company.service";
import type {
  CompanyInvoiceSettings,
  InvoiceFormat,
  LayoutTemplate,
  PaperSize,
} from "@/services/company-invoice-settings.service";

export interface InvoiceDocumentData {
  invoiceNumber: string;
  sellerName: string;
  sellerAddress: string;
  sellerPan: string | null;
  buyerName: string;
  buyerPan: string | null;
  buyerAddress: string | null;
  invoiceDateBs: string;
  invoiceDateAd: string;
  transactionDate?: string | null;
  transactionDateNp?: string | null;
  fiscalYear: string | null;
  paymentMethod: string | null;
  issuedBy?: string | null;
  status?: string | null;
  totalPrintCount?: number | null;
  firstPrintedAt?: string | null;
  billFormat?: InvoiceFormat | string | null;
  originalInvoiceNumber?: string | null;
  originalInvoiceDateAd?: string | null;
  originalInvoiceDateNp?: string | null;
  documentReason?: string | null;
  stampImageUrl?: string | null;
  signatureImageUrl?: string | null;
  stampSignatureSize?: string | null;
  stampOnInvoices?: boolean;
  stampOnReceipts?: boolean;
  stampOnNotes?: boolean;
  lines: Array<{
    lineNumber: number;
    hsCode: string | null;
    itemCode: string;
    itemName: string;
    uomCode: string;
    quantity: number;
    unitPrice: number;
    lineAmount: number;
    discountPercentage: number | null;
    vatType?: string | null;
    vatRate?: number | null;
    vatAmount?: number | null;
    exciseAmount?: number | null;
    batchNumber?: string | null;
    expiryDate?: string | null;
    serialNumber?: string | null;
    warrantyUntil?: string | null;
  }>;
  subtotal: number;
  exciseAmount?: number | null;
  discountAmount: number | null;
  exemptAmount: number | null;
  taxableAmount: number;
  vatAmount: number;
  total: number;
  currency: string | null;
  qrPayload: string | null;
  documentTitle: string;
}

export interface InvoiceDocumentProps {
  data: InvoiceDocumentData;
  format: InvoiceFormat;
  settings: CompanyInvoiceSettings | null;
  paperSize?: PaperSize;
  companyName?: string | null;
  companyAddress?: string | null;
  municipalityName?: string | null;
  districtName?: string | null;
  forPrint?: boolean;
  printCount?: number;
  documentCategory?: "INVOICE" | "RECEIPT" | "NOTE";
}

function normalizeHexColor(color?: string | null): string {
  if (color && /^#[0-9A-Fa-f]{6}$/.test(color.trim())) {
    return color.trim();
  }
  return "#1E40AF";
}

function parseHexRgb(hex: string): { r: number; g: number; b: number } {
  const clean = hex.replace("#", "");
  return {
    r: parseInt(clean.slice(0, 2), 16),
    g: parseInt(clean.slice(2, 4), 16),
    b: parseInt(clean.slice(4, 6), 16),
  };
}

function hexToRgba(hex: string, alpha: number): string {
  const { r, g, b } = parseHexRgb(hex);
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

function darkenHex(hex: string, factor = 0.65): string {
  const { r, g, b } = parseHexRgb(hex);
  const toHex = (n: number) =>
    Math.max(0, Math.min(255, Math.round(n * factor)))
      .toString(16)
      .padStart(2, "0");
  return `#${toHex(r)}${toHex(g)}${toHex(b)}`;
}

function getContrastTextColor(hex: string): string {
  const { r, g, b } = parseHexRgb(hex);
  const luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255;
  return luminance > 0.62 ? "#0F172A" : "#FFFFFF";
}

function normalizeLayoutTemplate(template?: string | null): LayoutTemplate {
  switch (template) {
    case "BANNER_GRADIENT":
      return "BANNER_GRADIENT";
    case "MINIMAL":
      return "MINIMAL";
    case "BANNER_SOLID":
    default:
      return "BANNER_SOLID";
  }
}

/**
 * Renders a Nepal IRD-compliant invoice document.
 *
 * Mandatory IRD fields (locked, always rendered across all layouts & paper sizes):
 * - Seller / buyer name, address & PAN
 * - Invoice number & fiscal year
 * - BS & AD dates
 * - Item breakdown (qty, rate, discount, tax)
 * - Tax summary (gross, discount, exempt, taxable, VAT 13%, grand total)
 * - Amount in words (when showAmountWords)
 * - QR code (when showQrCode)
 * - Signature area & VAT Act 2052 legal notice
 */
export function InvoiceDocument({
  data,
  format,
  settings,
  paperSize = "A4",
  companyName,
  companyAddress,
  municipalityName,
  districtName,
  forPrint = false,
  printCount = 0,
  documentCategory,
}: InvoiceDocumentProps) {
  const currency = data.currency ?? "NPR";
  const showQr = settings?.showQrCode ?? true;
  const showWords = settings?.showAmountWords ?? true;
  const effectiveFormat: InvoiceFormat =
    data.billFormat === "SCHEDULE_5" ||
    data.billFormat === "SCHEDULE_5KHA" ||
    data.billFormat === "SCHEDULE_6"
      ? data.billFormat
      : format;
  const isVatInclusive = effectiveFormat === "SCHEDULE_5KHA";
  const isAbbreviated = effectiveFormat === "SCHEDULE_6";
  const isCreditNote = Boolean(data.originalInvoiceNumber);
  const resolvedCategory = documentCategory ?? (isCreditNote ? "NOTE" : "INVOICE");
  const normalizedStatus = (data.status ?? "").toUpperCase();
  const isIssuedForStamp =
    normalizedStatus === "ISSUED" ||
    normalizedStatus === "PAID" ||
    normalizedStatus === "PARTIALLY_PAID" ||
    normalizedStatus === "PARTIAL";
  const placementAllowed =
    resolvedCategory === "NOTE"
      ? Boolean(data.stampOnNotes ?? settings?.stampOnNotes)
      : resolvedCategory === "RECEIPT"
        ? Boolean(data.stampOnReceipts ?? settings?.stampOnReceipts)
        : Boolean(data.stampOnInvoices ?? settings?.stampOnInvoices);
  const resolvedStampUrl =
    isIssuedForStamp && placementAllowed
      ? (data.stampImageUrl ?? settings?.stampImageUrl ?? null)
      : null;
  const resolvedSignatureUrl =
    isIssuedForStamp && placementAllowed
      ? (data.signatureImageUrl ?? settings?.signatureImageUrl ?? null)
      : null;
  const resolvedStampSize =
    data.stampSignatureSize ?? settings?.stampSignatureSize ?? "MEDIUM";
  const showStampAndSignature =
    isIssuedForStamp &&
    placementAllowed &&
    Boolean(resolvedStampUrl || resolvedSignatureUrl);
  const thermalStampHeightClass =
    resolvedStampSize === "SMALL"
      ? "h-6 max-w-[68px]"
      : resolvedStampSize === "LARGE"
        ? "h-12 max-w-[110px]"
        : "h-9 max-w-[90px]";

  const primaryColor = normalizeHexColor(settings?.primaryColor);
  const contrastText = getContrastTextColor(primaryColor);
  const layoutTemplate = normalizeLayoutTemplate(settings?.layoutTemplate);
  const isMinimal = layoutTemplate === "MINIMAL";
  const isGradient = layoutTemplate === "BANNER_GRADIENT";

  const isThermal = paperSize === "THERMAL_80MM" || paperSize === "THERMAL_58MM";
  const is58mm = paperSize === "THERMAL_58MM";
  const isA5 = paperSize === "A5";

  const formatLabel = (() => {
    switch (effectiveFormat) {
      case "SCHEDULE_5":
        return "Schedule - 5";
      case "SCHEDULE_5KHA":
        return "Schedule - 5ख";
      case "SCHEDULE_6":
        return "Schedule - 6";
      default:
        return "Schedule - 5";
    }
  })();

  const documentSubtitle = isCreditNote
    ? `${formatLabel} / क्रेडिट नोट (Credit Note)`
    : isAbbreviated
      ? `${formatLabel} (Abbreviated Tax Invoice)`
      : isVatInclusive
        ? `${formatLabel} (VAT Inclusive / अनुसूची ५ख) / कर बीजक`
        : `${formatLabel} / कर बीजक`;

  const displayDocumentTitle = React.useMemo(() => {
    const raw = data.documentTitle || "Tax Invoice";
    if (isCreditNote) {
      return raw.includes("क्रेडिट नोट") ? raw : `${raw} / क्रेडिट नोट`;
    }
    if (isAbbreviated) {
      return raw.includes("संक्षिप्त कर बीजक") ? raw : `${raw} / संक्षिप्त कर बीजक`;
    }
    return raw.includes("कर बीजक") ? raw : `${raw} / कर बीजक`;
  }, [data.documentTitle, isCreditNote, isAbbreviated]);

  const schedule5KhaTotals = React.useMemo(() => {
    let totalInclVatGross = 0;
    let totalInclVatNet = 0;
    for (const l of data.lines) {
      const rate =
        l.vatRate ??
        (l.vatType === "EXEMPT" || l.vatType === "ZERO_RATED" || l.vatType === "EXPORT"
          ? 0
          : data.vatAmount > 0
            ? 13
            : 0);
      const mult = 1 + rate / 100;
      const unitIncl = l.unitPrice * mult;
      const grossIncl = l.quantity * unitIncl;
      const netIncl = l.vatAmount != null ? l.lineAmount + l.vatAmount : l.lineAmount * mult;
      totalInclVatGross += grossIncl;
      totalInclVatNet += netIncl;
    }
    if (data.lines.length === 0) {
      totalInclVatGross = data.total;
      totalInclVatNet = data.total;
    }
    const discountInclVat = Math.max(0, totalInclVatGross - totalInclVatNet);
    return {
      totalInclVatGross,
      discountInclVat,
      netAmount: data.total,
    };
  }, [data.lines, data.total, data.vatAmount]);

  const resolvedSellerName = (companyName ?? data.sellerName).trim();
  const resolvedPan = data.sellerPan ?? null;
  const headerCompany: Partial<Company> | null = resolvedPan
    ? { panNumber: resolvedPan }
    : null;
  const resolvedAddress =
    formatCompanyPrintAddress({
      explicitAddress: companyAddress ?? data.sellerAddress,
      company: headerCompany,
      municipalityName: municipalityName ?? null,
      districtName: districtName ?? null,
    }) || data.sellerAddress;

  const isDraft = data.status === "DRAFT";
  const isCancelled = data.status === "CANCELLED";
  const isDraftNumber = !data.invoiceNumber || data.invoiceNumber === "Draft" || data.invoiceNumber.startsWith("DRAFT-");
  const displayInvoiceNumber = isDraft && isDraftNumber ? "No. assigned when issued" : data.invoiceNumber;
  const totalPrints = data.totalPrintCount ?? (printCount > 0 ? printCount + 1 : 0);
  const printedSummary =
    totalPrints <= 0
      ? "Not yet"
      : `${totalPrints === 1 ? "1 time" : `${totalPrints} times`}${
          data.firstPrintedAt ? ` (1st: ${formatDateTime(data.firstPrintedAt)})` : ""
        }`;
  const issuedByDisplay = isDraft ? "Not yet issued" : data.issuedBy || "—";
  const transactionDateAdValue = data.transactionDate ?? data.invoiceDateAd;
  const transactionDateDisplay = transactionDateAdValue
    ? (transactionDateAdValue.includes("T") ? formatDateTime(transactionDateAdValue) : formatDate(transactionDateAdValue))
    : formatDate(data.invoiceDateAd);
  const transactionDateBsDisplay = data.transactionDateNp ?? data.invoiceDateBs;

  const isReprint = printCount > 0;
  const copyBadge = isDraft
    ? "DRAFT (Not Issued)"
    : isCancelled
      ? "CANCELLED / VOID"
      : isReprint
        ? `प्रतिलिपि (Copy of Original - ${printCount})`
        : "सक्कल (ORIGINAL)";

  const bannerBackgroundStyle: React.CSSProperties = forPrint
    ? isMinimal
      ? {
          borderTop: `3px solid ${primaryColor}`,
          borderBottom: `2px solid ${primaryColor}`,
        }
      : isGradient
        ? {
            background: `linear-gradient(135deg, ${hexToRgba(primaryColor, 0.14)} 0%, ${hexToRgba(primaryColor, 0.04)} 100%)`,
            borderTop: `4px solid ${primaryColor}`,
            borderBottom: `2px solid ${primaryColor}`,
          }
        : {
            backgroundColor: hexToRgba(primaryColor, 0.1),
            borderTop: `4px solid ${primaryColor}`,
            borderBottom: `2px solid ${primaryColor}`,
          }
    : isMinimal
      ? {
          borderTop: `3px solid ${primaryColor}`,
          borderBottom: `2px solid ${primaryColor}`,
        }
      : isGradient
        ? {
            background: `linear-gradient(135deg, ${primaryColor} 0%, ${darkenHex(primaryColor, 0.65)} 100%)`,
            color: contrastText,
          }
        : {
            backgroundColor: primaryColor,
            color: contrastText,
          };

  const accentBorderStyle: React.CSSProperties = {
    borderColor: hexToRgba(primaryColor, 0.4),
  };

  const tableHeaderStyle: React.CSSProperties = {
    backgroundColor: hexToRgba(primaryColor, isMinimal ? 0.06 : 0.12),
    borderColor: hexToRgba(primaryColor, 0.45),
  };

  const totalsHighlightStyle: React.CSSProperties = {
    backgroundColor: hexToRgba(primaryColor, isMinimal ? 0.07 : 0.14),
    borderTop: `2px solid ${primaryColor}`,
    color: forPrint ? undefined : primaryColor,
  };

  if (isThermal) {
    return (
      <div
        className={cn(
          "print-invoice relative mx-auto font-sans",
          is58mm ? "w-full max-w-[58mm] text-[10px]" : "w-full max-w-[80mm] text-[11px]",
          forPrint
            ? "bg-white text-black p-1 space-y-2"
            : "border rounded-md bg-background text-foreground shadow-xs overflow-hidden",
        )}
        style={!forPrint ? { borderColor: primaryColor } : undefined}
      >
        {(isDraft || isCancelled) && (
          <div className="pointer-events-none absolute inset-0 z-10 flex items-center justify-center overflow-hidden">
            <span className="-rotate-30 select-none text-2xl font-black uppercase tracking-widest text-destructive/15">
              {isDraft ? "DRAFT" : "CANCELLED"}
            </span>
          </div>
        )}
        {/* Thermal Branded Header */}
        <div
          className={cn(
            "text-center space-y-0.5",
            is58mm ? "p-2" : "p-2.5",
            isMinimal ? "bg-transparent" : "",
          )}
          style={bannerBackgroundStyle}
        >
          {settings?.logoUrl && (
            <div className="flex justify-center pb-1">
              <img
                src={settings.logoUrl}
                alt="Company logo"
                className={cn(
                  "object-contain",
                  is58mm ? "h-8" : "h-10",
                  !isMinimal && "bg-white/95 rounded px-1.5 py-0.5",
                )}
              />
            </div>
          )}
          <h2
            className={cn(
              "font-bold uppercase tracking-wide leading-tight",
              is58mm ? "text-xs" : "text-sm",
            )}
            style={isMinimal ? { color: primaryColor } : undefined}
          >
            {resolvedSellerName}
          </h2>
          {resolvedAddress && (
            <p className="text-[9.5px] leading-tight opacity-90">{resolvedAddress}</p>
          )}
          {resolvedPan && (
            <p className="text-[10px] font-semibold font-mono">
              PAN / VAT: {resolvedPan}
            </p>
          )}
          <div className="pt-1 flex flex-col items-center gap-0.5">
            <span
              className={cn(
                "inline-block font-bold uppercase tracking-wider px-2 py-0.5 rounded-xs",
                is58mm ? "text-[10px]" : "text-[11px]",
              )}
              style={
                isMinimal || forPrint
                  ? {
                      color: forPrint ? undefined : primaryColor,
                      border: `1px solid ${primaryColor}`,
                    }
                  : {
                      border: `1px solid ${hexToRgba(contrastText, 0.55)}`,
                    }
              }
            >
              {displayDocumentTitle}
            </span>
            <span className="text-[9px] opacity-90">{documentSubtitle}</span>
            <span className="text-[9px] font-bold uppercase tracking-wider">
              {copyBadge}
            </span>
          </div>
        </div>

        {/* Thermal Body */}
        <div className={cn(is58mm ? "p-2 space-y-2" : "p-2.5 space-y-2.5")}>
          {/* Mandatory Invoice & Date Metadata */}
          <div
            className="space-y-0.5 pb-1.5 border-b border-dashed"
            style={accentBorderStyle}
          >
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Invoice No:</span>
              <span className="font-mono font-bold text-right break-all">
                {displayInvoiceNumber}
              </span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Fiscal Year:</span>
              <span>{data.fiscalYear || "—"}</span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Date (B.S.):</span>
              <span>{data.invoiceDateBs}</span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Invoice Date:</span>
              <span>{formatDate(data.invoiceDateAd)}</span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Txn Date (B.S./A.D.):</span>
              <span>{transactionDateBsDisplay} / {transactionDateDisplay}</span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Payment Mode:</span>
              <span>{data.paymentMethod || "Credit"}</span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Issued By:</span>
              <span className="text-right break-words">{issuedByDisplay}</span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold">Printed:</span>
              <span className="text-right break-words">{printedSummary}</span>
            </div>
            {data.originalInvoiceNumber && (
              <>
                <div className="flex justify-between gap-1 pt-0.5 border-t border-dashed" style={accentBorderStyle}>
                  <span className="font-semibold">Orig. Bill No:</span>
                  <span className="font-mono font-semibold text-right break-all">{data.originalInvoiceNumber}</span>
                </div>
                <div className="flex justify-between gap-1">
                  <span className="font-semibold">Orig. Bill Date:</span>
                  <span className="text-right">
                    {data.originalInvoiceDateNp ? `${data.originalInvoiceDateNp} BS` : "—"}
                    {data.originalInvoiceDateAd ? ` (${formatDate(data.originalInvoiceDateAd)})` : ""}
                  </span>
                </div>
              </>
            )}
            {data.documentReason && (
              <div className="flex justify-between gap-1">
                <span className="font-semibold">Reason:</span>
                <span className="text-right break-words">{data.documentReason}</span>
              </div>
            )}
          </div>

          {/* Mandatory Buyer Block */}
          <div
            className="space-y-0.5 pb-1.5 border-b border-dashed"
            style={accentBorderStyle}
          >
            <div className="flex justify-between gap-1">
              <span className="font-semibold shrink-0">Buyer:</span>
              <span className="font-medium text-right break-words min-w-0">
                {data.buyerName}
              </span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold shrink-0">Buyer PAN:</span>
              <span className="font-mono font-semibold text-right">
                {data.buyerPan || "Consumer (Non-PAN)"}
              </span>
            </div>
            <div className="flex justify-between gap-1">
              <span className="font-semibold shrink-0">Address:</span>
              <span className="text-right break-words min-w-0">
                {data.buyerAddress || "Nepal"}
              </span>
            </div>
          </div>

          {/* Mandatory Item Breakdown (compact thermal stacked rows, zero horizontal overflow) */}
          <div className="space-y-1.5">
            <div
              className="flex justify-between font-bold px-1 py-0.5 rounded-xs border-y"
              style={tableHeaderStyle}
            >
              <span>{isVatInclusive ? "Item / Qty × Rate (incl. VAT)" : "Item / Qty × Rate"}</span>
              <span>{isVatInclusive ? "Amt (incl. VAT)" : "Taxable"}</span>
            </div>
            <div className="divide-y divide-dashed" style={accentBorderStyle}>
              {data.lines.map((l) => {
                const rate =
                  l.vatRate ??
                  (l.vatType === "EXEMPT" || l.vatType === "ZERO_RATED" || l.vatType === "EXPORT"
                    ? 0
                    : data.vatAmount > 0
                      ? 13
                      : 0);
                const mult = 1 + rate / 100;
                const displayUnitPrice = isVatInclusive ? l.unitPrice * mult : l.unitPrice;
                const gross = l.quantity * displayUnitPrice;
                const displayLineAmount = isVatInclusive
                  ? (l.vatAmount != null ? l.lineAmount + l.vatAmount : l.lineAmount * mult)
                  : l.lineAmount;
                return (
                  <div key={l.lineNumber} className="py-1 space-y-0.5">
                    <div className="font-medium leading-tight break-words">
                      {l.lineNumber}. {l.itemCode} — {l.itemName}
                    </div>
                    {(l.batchNumber || l.serialNumber) && (
                      <div className="text-[9px] text-muted-foreground font-mono break-words">
                        {l.batchNumber && (
                          <span>
                            Batch: {l.batchNumber}
                            {l.expiryDate ? ` • Exp: ${l.expiryDate}` : ""}
                          </span>
                        )}
                        {l.batchNumber && l.serialNumber && " | "}
                        {l.serialNumber && (
                          <span>
                            S/N: {l.serialNumber}
                            {l.warrantyUntil ? ` • Warranty until: ${l.warrantyUntil}` : ""}
                          </span>
                        )}
                      </div>
                    )}
                    <div className="flex justify-between gap-1 text-[9.5px] text-muted-foreground">
                      <span>
                        HS: {l.hsCode || "—"} | {formatQty(l.quantity)} {l.uomCode} ×{" "}
                        {formatMoney(displayUnitPrice)}
                      </span>
                      <span className="font-mono shrink-0">
                        {formatMoney(gross)}
                      </span>
                    </div>
                    <div className="flex justify-between gap-1 text-[9.5px]">
                      <span className="text-muted-foreground">
                        Disc: {l.discountPercentage ? `${l.discountPercentage}%` : "0%"}
                      </span>
                      <span className="font-mono font-semibold text-foreground shrink-0">
                        {formatMoney(displayLineAmount)}
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Totals */}
          <div
            className="pt-1.5 border-t border-dashed space-y-0.5"
            style={accentBorderStyle}
          >
            {isVatInclusive ? (
              <>
                <div className="flex justify-between gap-1">
                  <span className="text-muted-foreground">Total incl. VAT:</span>
                  <span className="font-mono">
                    {formatMoney(schedule5KhaTotals.totalInclVatGross, currency)}
                  </span>
                </div>
                {schedule5KhaTotals.discountInclVat > 0.005 && (
                  <div className="flex justify-between gap-1">
                    <span className="text-muted-foreground">Discount:</span>
                    <span className="font-mono">
                      -{formatMoney(schedule5KhaTotals.discountInclVat, currency)}
                    </span>
                  </div>
                )}
                <div className="flex justify-between gap-1">
                  <span className="text-muted-foreground">VAT 13% (included):</span>
                  <span className="font-mono">{formatMoney(data.vatAmount, currency)}</span>
                </div>
                <div
                  className="flex justify-between gap-1 px-1.5 py-1 mt-1 font-bold rounded-xs"
                  style={totalsHighlightStyle}
                >
                  <span>Net Amount:</span>
                  <span className="font-mono">{formatMoney(data.total, currency)}</span>
                </div>
              </>
            ) : (
              <>
                <div className="flex justify-between gap-1">
                  <span className="text-muted-foreground">Gross Amt:</span>
                  <span className="font-mono">
                    {formatMoney(data.subtotal + (data.discountAmount ?? 0), currency)}
                  </span>
                </div>
                {(data.discountAmount ?? 0) > 0 && (
                  <div className="flex justify-between gap-1">
                    <span className="text-muted-foreground">Discount:</span>
                    <span className="font-mono">
                      -{formatMoney(data.discountAmount ?? 0, currency)}
                    </span>
                  </div>
                )}
                {(data.exciseAmount ?? 0) > 0 && (
                  <div className="flex justify-between gap-1">
                    <span className="text-muted-foreground">Excise Duty:</span>
                    <span className="font-mono">
                      {formatMoney(data.exciseAmount ?? 0, currency)}
                    </span>
                  </div>
                )}
                {(data.exemptAmount ?? 0) > 0 && (
                  <div className="flex justify-between gap-1">
                    <span className="text-muted-foreground">Exempt:</span>
                    <span className="font-mono">
                      {formatMoney(data.exemptAmount ?? 0, currency)}
                    </span>
                  </div>
                )}
                <div className="flex justify-between gap-1">
                  <span className="text-muted-foreground">Taxable Amt:</span>
                  <span className="font-mono">
                    {formatMoney(data.taxableAmount ?? data.subtotal, currency)}
                  </span>
                </div>
                <div className="flex justify-between gap-1">
                  <span className="text-muted-foreground">VAT 13%:</span>
                  <span className="font-mono">{formatMoney(data.vatAmount, currency)}</span>
                </div>
                <div
                  className="flex justify-between gap-1 px-1.5 py-1 mt-1 font-bold rounded-xs"
                  style={totalsHighlightStyle}
                >
                  <span>Grand Total:</span>
                  <span className="font-mono">{formatMoney(data.total, currency)}</span>
                </div>
              </>
            )}
          </div>

          {/* Amount in Words */}
          {showWords && (
            <div
              className="pt-1.5 border-t border-dashed text-[9.5px]"
              style={accentBorderStyle}
            >
              <span className="font-semibold">In Words: </span>
              <span className="italic capitalize">
                {amountToWords(data.total, currency)}
              </span>
            </div>
          )}

          {/* QR Verification */}
          {showQr && !isDraft && data.qrPayload && (
            <div
              className="pt-1.5 border-t border-dashed flex flex-col items-center text-center gap-1"
              style={accentBorderStyle}
            >
              <div className="border p-1 bg-white rounded-xs">
                <QRCodeSVG
                  value={data.qrPayload}
                  size={is58mm ? 52 : 60}
                  level="M"
                />
              </div>
              <p className="text-[9px] font-semibold">Verified Digital Invoice (IRD)</p>
            </div>
          )}

          {/* Thermal Signature Area */}
          <div
            className="pt-3 border-t border-dashed grid grid-cols-2 gap-2 text-center text-[9px] items-end"
            style={accentBorderStyle}
          >
            <div className="pt-3 border-t border-foreground/40">Customer Sig.</div>
            <div className="flex flex-col items-center">
              {showStampAndSignature && (
                <div className="flex items-end justify-center gap-1 pb-1">
                  {resolvedStampUrl && (
                    <img
                      src={resolvedStampUrl}
                      alt="Company stamp"
                      className={cn("object-contain mix-blend-multiply print:mix-blend-multiply", thermalStampHeightClass)}
                    />
                  )}
                  {resolvedSignatureUrl && (
                    <img
                      src={resolvedSignatureUrl}
                      alt="Authorized signature"
                      className={cn("object-contain mix-blend-multiply print:mix-blend-multiply", thermalStampHeightClass)}
                    />
                  )}
                </div>
              )}
              <div className="w-full pt-3 border-t border-foreground/40">Authorized Sig.</div>
            </div>
          </div>

          {/* Footer Message & Mandatory Legal Text */}
          {settings?.footerMessage && (
            <div
              className="text-[9.5px] text-center font-medium pt-1.5 border-t border-dashed"
              style={accentBorderStyle}
            >
              {settings.footerMessage}
            </div>
          )}
          <div className="text-[8.5px] text-center text-muted-foreground pt-1 leading-tight">
            Issued electronically pursuant to Sec. 14Ka of VAT Act, 2052.
          </div>
        </div>
      </div>
    );
  }

  // A4 / A5 Sheet Layout
  return (
    <div
      className={cn(
        "print-invoice relative",
        isA5 && "max-w-[148mm] mx-auto",
        forPrint
          ? "bg-white text-black space-y-4 text-xs"
          : cn(
              "border rounded-lg bg-background text-foreground overflow-hidden",
              isA5 ? "text-xs" : "text-xs sm:text-sm",
            ),
      )}
      style={!forPrint ? { borderColor: primaryColor } : undefined}
    >
      {(isDraft || isCancelled) && (
        <div className="pointer-events-none absolute inset-0 z-10 flex items-center justify-center overflow-hidden">
          <span className="-rotate-30 select-none text-4xl sm:text-5xl font-black uppercase tracking-widest text-destructive/15">
            {isDraft ? "DRAFT — NOT A TAX INVOICE" : "CANCELLED / VOID"}
          </span>
        </div>
      )}
      {/* Branded Header Bar / Banner */}
      <div
        className={cn(
          isA5 ? "p-3.5 space-y-2.5" : "p-4 sm:p-5 space-y-3",
        )}
        style={bannerBackgroundStyle}
      >
        <div className="flex flex-wrap items-center justify-between gap-2 text-xs pb-1.5 border-b border-current/20">
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-semibold uppercase tracking-wider opacity-95">
              {documentSubtitle}
            </span>
            {data.fiscalYear && (
              <span className="font-medium opacity-90">
                {data.fiscalYear.startsWith("FY")
                  ? data.fiscalYear
                  : `FY: ${data.fiscalYear}`}
              </span>
            )}
          </div>
          <span
            className={cn(
              "shrink-0 whitespace-nowrap px-2 py-0.5 rounded font-bold uppercase text-[11px] border",
              isMinimal
                ? isDraft || isCancelled
                  ? "bg-destructive/10 text-destructive border-destructive/30"
                  : isReprint
                    ? "bg-amber-100 text-amber-800 border-amber-300"
                    : "bg-emerald-100 text-emerald-800 border-emerald-300"
                : "bg-white/15 border-current/40",
            )}
          >
            {copyBadge}
          </span>
        </div>

        <div className="text-center space-y-1">
          {settings?.logoUrl && (
            <div className="flex justify-center pb-1">
              <img
                src={settings.logoUrl}
                alt="Company logo"
                className={cn(
                  "h-12 object-contain",
                  !isMinimal && "bg-white/95 rounded px-2 py-1",
                )}
              />
            </div>
          )}
          <h1
            className={cn(
              "font-bold uppercase tracking-tight",
              isA5 ? "text-base" : "text-lg sm:text-xl",
            )}
            style={isMinimal && !forPrint ? { color: primaryColor } : undefined}
          >
            {resolvedSellerName}
          </h1>
          {resolvedAddress && (
            <p className="text-xs opacity-90">{resolvedAddress}</p>
          )}
          {resolvedPan && (
            <p className="text-xs font-semibold">
              PAN / VAT No:{" "}
              <span className="font-mono text-sm tracking-wider">
                {resolvedPan}
              </span>
            </p>
          )}
          <div className="pt-1.5">
            <span
              className="inline-block px-4 py-1 border-2 font-bold text-xs sm:text-sm tracking-widest uppercase rounded-xs"
              style={
                isMinimal || forPrint
                  ? { borderColor: primaryColor, color: forPrint ? undefined : primaryColor }
                  : { borderColor: hexToRgba(contrastText, 0.75) }
              }
            >
              {displayDocumentTitle}
            </span>
          </div>
        </div>
      </div>

      {/* Document Body */}
      <div className={cn(isA5 ? "p-4 space-y-3" : "p-5 sm:p-6 space-y-4")}>
        {/* Meta details: Invoice #, Date, Buyer */}
        <div
          className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-1 text-xs"
          style={accentBorderStyle}
        >
          <div className="space-y-1 min-w-0">
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Invoice No:</span>
              <span className="font-mono font-bold text-sm whitespace-nowrap">
                {displayInvoiceNumber}
              </span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Fiscal Year:</span>
              <span className="font-medium">{data.fiscalYear || "—"} (आ.व.)</span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Invoice Date (B.S.):</span>
              <span>{data.invoiceDateBs} वि.सं.</span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Invoice Date (A.D.):</span>
              <span>{formatDate(data.invoiceDateAd)}</span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Txn Date (B.S.):</span>
              <span>{transactionDateBsDisplay} वि.सं.</span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Txn Date (A.D.):</span>
              <span>{transactionDateDisplay}</span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Payment Mode:</span>
              <span className="font-medium">{data.paymentMethod || "Credit"}</span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Issued By:</span>
              <span className="font-medium break-words min-w-0">{issuedByDisplay}</span>
            </div>
            <div className="flex gap-2">
              <span className="font-semibold w-28 shrink-0">Printed:</span>
              <span className="break-words min-w-0">{printedSummary}</span>
            </div>
            {data.originalInvoiceNumber && (
              <>
                <div className="flex gap-2 pt-1 border-t" style={accentBorderStyle}>
                  <span className="font-semibold w-28 shrink-0">Original Bill No:</span>
                  <span className="font-mono font-bold whitespace-nowrap">{data.originalInvoiceNumber}</span>
                </div>
                <div className="flex gap-2">
                  <span className="font-semibold w-28 shrink-0">Original Bill Date:</span>
                  <span>
                    {data.originalInvoiceDateNp ? `${data.originalInvoiceDateNp} वि.सं.` : "—"}
                    {data.originalInvoiceDateAd ? ` (${formatDate(data.originalInvoiceDateAd)})` : ""}
                  </span>
                </div>
              </>
            )}
            {data.documentReason && (
              <div className="flex gap-2">
                <span className="font-semibold w-28 shrink-0">Reason (कारण):</span>
                <span className="break-words min-w-0">{data.documentReason}</span>
              </div>
            )}
          </div>

          <div
            className="space-y-1 bg-muted/30 p-2.5 rounded border text-xs min-w-0"
            style={accentBorderStyle}
          >
            <div className="flex gap-1.5">
              <span className="font-semibold w-20 shrink-0">Buyer:</span>
              <span className="font-medium text-foreground break-words min-w-0">
                {data.buyerName}
              </span>
            </div>
            <div className="flex gap-1.5">
              <span className="font-semibold w-20 shrink-0">Buyer PAN:</span>
              <span className="font-mono font-bold tracking-wider">
                {data.buyerPan || "Consumer (Non-PAN)"}
              </span>
            </div>
            <div className="flex gap-1.5">
              <span className="font-semibold w-20 shrink-0">Address:</span>
              <span className="break-words min-w-0">
                {data.buyerAddress || "Nepal"}
              </span>
            </div>
          </div>
        </div>

        {/* Line Items Table */}
        <div className={cn(forPrint ? "pt-1" : "overflow-x-auto pt-1")}>
          <table
            className={cn(
              "w-full border-collapse border",
              forPrint && isA5 ? "text-[10px]" : "text-xs",
            )}
            style={accentBorderStyle}
          >
            <thead>
              <tr
                className="text-center font-semibold"
                style={tableHeaderStyle}
              >
                <th className={cn("border", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>S.N.</th>
                <th className={cn("border", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>HS Code</th>
                <th className={cn("border text-left", forPrint ? "px-1.5 py-1" : "px-2 py-1.5")} style={accentBorderStyle}>
                  Description of Goods / Services
                </th>
                <th className={cn("border", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>UOM</th>
                <th className={cn("border text-right", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>Qty</th>
                <th className={cn("border text-right", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                  {isVatInclusive ? "Rate (incl. VAT)" : "Rate"}
                </th>
                <th className={cn("border text-right", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                  {isVatInclusive ? "Amount (incl. VAT)" : "Amount"}
                </th>
                <th className={cn("border text-right", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>Disc %</th>
                <th className={cn("border text-right", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                  {isVatInclusive ? "Total (incl. VAT)" : "Taxable Amt"}
                </th>
              </tr>
            </thead>
            <tbody>
              {data.lines.map((l) => {
                const rate =
                  l.vatRate ??
                  (l.vatType === "EXEMPT" || l.vatType === "ZERO_RATED" || l.vatType === "EXPORT"
                    ? 0
                    : data.vatAmount > 0
                      ? 13
                      : 0);
                const mult = 1 + rate / 100;
                const displayUnitPrice = isVatInclusive ? l.unitPrice * mult : l.unitPrice;
                const gross = l.quantity * displayUnitPrice;
                const displayLineAmount = isVatInclusive
                  ? (l.vatAmount != null ? l.lineAmount + l.vatAmount : l.lineAmount * mult)
                  : l.lineAmount;
                return (
                  <tr key={l.lineNumber}>
                    <td className={cn("border text-center", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {l.lineNumber}
                    </td>
                    <td className={cn("border text-center font-mono text-[11px]", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {l.hsCode || "—"}
                    </td>
                    <td className={cn("border text-left font-medium break-words", forPrint ? "px-1.5 py-1" : "px-2 py-1.5")} style={accentBorderStyle}>
                      <div>{l.itemCode} — {l.itemName}</div>
                      {(l.batchNumber || l.serialNumber) && (
                        <div className="text-[10px] font-normal text-muted-foreground font-mono mt-0.5">
                          {l.batchNumber && (
                            <span>
                              Batch: {l.batchNumber}
                              {l.expiryDate ? ` • Exp: ${l.expiryDate}` : ""}
                            </span>
                          )}
                          {l.batchNumber && l.serialNumber && " | "}
                          {l.serialNumber && (
                            <span>
                              S/N: {l.serialNumber}
                              {l.warrantyUntil ? ` • Warranty until: ${l.warrantyUntil}` : ""}
                            </span>
                          )}
                        </div>
                      )}
                    </td>
                    <td className={cn("border text-center", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {l.uomCode}
                    </td>
                    <td className={cn("border text-right font-mono", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {formatQty(l.quantity)}
                    </td>
                    <td className={cn("border text-right font-mono", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {formatMoney(displayUnitPrice)}
                    </td>
                    <td className={cn("border text-right font-mono", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {formatMoney(gross)}
                    </td>
                    <td className={cn("border text-right font-mono", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {l.discountPercentage ? `${l.discountPercentage}%` : "—"}
                    </td>
                    <td className={cn("border text-right font-mono font-medium", forPrint ? "px-1 py-1" : "px-1.5 py-1.5 whitespace-nowrap")} style={accentBorderStyle}>
                      {formatMoney(displayLineAmount)}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>

        {/* Calculations & Totals */}
        <div className="print-totals-block grid grid-cols-1 md:grid-cols-12 gap-4 pt-1">
          {/* Left side: Amount in Words & QR Code */}
          <div
            className="md:col-span-7 flex flex-col justify-between p-2.5 rounded border bg-muted/10 text-xs min-w-0"
            style={accentBorderStyle}
          >
            <div>
              {showWords && (
                <>
                  <p className="font-semibold mb-1">In Words (अक्षरेपी):</p>
                  <p className="italic font-medium text-foreground capitalize">
                    {amountToWords(data.total, currency)}
                  </p>
                </>
              )}
            </div>
            {showQr && !isDraft && data.qrPayload && (
              <div
                className="pt-2 border-t mt-2 flex items-center gap-3 text-[11px] text-muted-foreground"
                style={accentBorderStyle}
              >
                <div className="border p-1 bg-white inline-block rounded shadow-xs shrink-0">
                  <QRCodeSVG value={data.qrPayload} size={64} level="M" />
                </div>
                <div className="space-y-0.5 min-w-0">
                  <p className="font-semibold text-foreground">
                    Verified Digital Invoice (Nepal IRD)
                  </p>
                  <p className="font-mono text-[10px] break-all text-muted-foreground/80 leading-tight">
                    {data.qrPayload}
                  </p>
                </div>
              </div>
            )}
          </div>

          {/* Right side: Calculations */}
          <div
            className="md:col-span-5 border rounded overflow-hidden text-xs divide-y divide-muted min-w-0"
            style={accentBorderStyle}
          >
            {isVatInclusive ? (
              <>
                <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                  <span className="text-muted-foreground">Total incl. VAT (कर सहित जम्मा):</span>
                  <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                    {formatMoney(schedule5KhaTotals.totalInclVatGross, currency)}
                  </span>
                </div>
                {schedule5KhaTotals.discountInclVat > 0.005 && (
                  <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                    <span className="text-muted-foreground">Discount (छुट रकम):</span>
                    <span className="font-mono font-medium text-emerald-600 shrink-0 whitespace-nowrap">
                      -{formatMoney(schedule5KhaTotals.discountInclVat, currency)}
                    </span>
                  </div>
                )}
                <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                  <span className="text-muted-foreground">VAT 13% (included) (अन्तर्निहित मु.अ.कर):</span>
                  <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                    {formatMoney(data.vatAmount, currency)}
                  </span>
                </div>
                <div
                  className="flex items-center justify-between gap-2 px-2.5 py-2 font-bold text-sm"
                  style={totalsHighlightStyle}
                >
                  <span>Net Amount (जम्मा रकम):</span>
                  <span className="font-mono text-base shrink-0 whitespace-nowrap">
                    {formatMoney(data.total, currency)}
                  </span>
                </div>
              </>
            ) : (
              <>
                <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                  <span className="text-muted-foreground">Gross Amount (कुल रकम):</span>
                  <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                    {formatMoney(data.subtotal + (data.discountAmount ?? 0), currency)}
                  </span>
                </div>
                {(data.discountAmount ?? 0) > 0 && (
                  <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                    <span className="text-muted-foreground">Discount (छुट रकम):</span>
                    <span className="font-mono font-medium text-emerald-600 shrink-0 whitespace-nowrap">
                      -{formatMoney(data.discountAmount ?? 0, currency)}
                    </span>
                  </div>
                )}
                {(data.exciseAmount ?? 0) > 0 && (
                  <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                    <span className="text-muted-foreground">Excise Duty (अन्तःशुल्क):</span>
                    <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                      {formatMoney(data.exciseAmount ?? 0, currency)}
                    </span>
                  </div>
                )}
                {(data.exemptAmount ?? 0) > 0 && (
                  <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                    <span className="text-muted-foreground">Exempt Sales (कर छुट रकम):</span>
                    <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                      {formatMoney(data.exemptAmount ?? 0, currency)}
                    </span>
                  </div>
                )}
                <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                  <span className="text-muted-foreground">Taxable Sales (करयोग्य रकम):</span>
                  <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                    {formatMoney(data.taxableAmount ?? data.subtotal, currency)}
                  </span>
                </div>
                <div className="flex items-center justify-between gap-2 px-2.5 py-1.5">
                  <span className="text-muted-foreground">VAT 13% (मू.अ.कर):</span>
                  <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                    {formatMoney(data.vatAmount, currency)}
                  </span>
                </div>
                <div
                  className="flex items-center justify-between gap-2 px-2.5 py-2 font-bold text-sm"
                  style={totalsHighlightStyle}
                >
                  <span>Grand Total (जम्मा रकम):</span>
                  <span className="font-mono text-base shrink-0 whitespace-nowrap">
                    {formatMoney(data.total, currency)}
                  </span>
                </div>
              </>
            )}
          </div>
        </div>

        <PrintSignatureBlock
          signatories={[
            { label: "Customer / Received By", nepaliLabel: "बुझिलिनेको दस्तखत" },
            {
              label: "For Seller / Authorized Signature",
              nepaliLabel: "फाँटवाला / अख्तियार प्राप्त दस्तखत",
            },
          ]}
          stampImageUrl={resolvedStampUrl}
          signatureImageUrl={resolvedSignatureUrl}
          stampSignatureSize={resolvedStampSize}
          showStampAndSignature={showStampAndSignature}
        />

        {settings?.footerMessage && (
          <div
            className="text-[10px] text-center text-muted-foreground pt-2 border-t"
            style={accentBorderStyle}
          >
            {settings.footerMessage}
          </div>
        )}

        {/* Footer legal text */}
        <div
          className="text-[10px] text-center text-muted-foreground pt-2 border-t"
          style={accentBorderStyle}
        >
          This tax invoice is issued electronically and maintained pursuant to Section 14Ka of the Value Added Tax Act, 2052.
        </div>
      </div>
    </div>
  );
}
