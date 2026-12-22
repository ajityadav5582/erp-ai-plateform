"use client";

import * as React from "react";
import { QRCodeSVG } from "qrcode.react";
import {
  formatMoney,
  formatQty,
  formatDate,
  amountToWords,
} from "@/lib/sales-format";
import { PrintDocumentHeader } from "@/components/print/print-document-header";
import { PrintSignatureBlock } from "@/components/print/print-signature-block";
import { cn } from "@/lib/utils";
import type { Company } from "@/services/company.service";
import type { CompanyInvoiceSettings, InvoiceFormat } from "@/services/company-invoice-settings.service";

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
  fiscalYear: string | null;
  paymentMethod: string | null;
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
  }>;
  subtotal: number;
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
  companyName?: string | null;
  companyAddress?: string | null;
  municipalityName?: string | null;
  districtName?: string | null;
  forPrint?: boolean;
  printCount?: number;
}

/**
 * Renders a Nepal IRD-compliant invoice document.
 *
 * Mandatory IRD fields (locked, always rendered):
 * - Seller / buyer name, address & PAN
 * - Invoice number
 * - BS & AD dates
 * - Item breakdown (qty, rate, discount, tax)
 * - Amount in words (when showAmountWords)
 * - QR code (when showQrCode)
 * - Signature area
 *
 * Format-specific behavior:
 * - SCHEDULE_5: Full detail (default for credit/debit notes & B2B)
 * - SCHEDULE_5KHA: Variant of Schedule 5
 * - SCHEDULE_6: Abbreviated (only for small cash sales <= abbreviatedLimit)
 */
export function InvoiceDocument({
  data,
  format,
  settings,
  companyName,
  companyAddress,
  municipalityName,
  districtName,
  forPrint = false,
  printCount = 0,
}: InvoiceDocumentProps) {
  const currency = data.currency ?? "NPR";
  const showQr = settings?.showQrCode ?? true;
  const showWords = settings?.showAmountWords ?? true;
  const isAbbreviated = format === "SCHEDULE_6";

  const formatLabel = (() => {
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
  })();

  const documentSubtitle = isAbbreviated
    ? `${formatLabel} (Abbreviated Tax Invoice)`
    : `${formatLabel} / कर बीजक`;

  const resolvedPan = data.sellerPan ?? null;

  return (
    <div
      className={cn(
        forPrint
          ? "print-invoice bg-white text-black space-y-4 text-xs"
          : "print-invoice border p-5 sm:p-6 rounded-lg bg-background text-foreground space-y-4 text-xs sm:text-sm",
      )}
      const headerCompany: Partial<Company> | null = resolvedPan
        ? { panNumber: resolvedPan }
        : null;

      return (
        <div
          className={cn(
            forPrint
              ? "print-invoice bg-white text-black space-y-4 text-xs"
              : "print-invoice border p-5 sm:p-6 rounded-lg bg-background text-foreground space-y-4 text-xs sm:text-sm",
          )}
        >
          <PrintDocumentHeader
            company={headerCompany}
            companyName={companyName ?? data.sellerName}
            companyAddress={companyAddress ?? data.sellerAddress}
            municipalityName={municipalityName ?? null}
            districtName={districtName ?? null}
            panNumber={resolvedPan}
        phone={null}
        email={null}
        documentTitle={data.documentTitle}
        documentSubtitle={documentSubtitle}
        fiscalYear={data.fiscalYear ?? null}
        copyCount={printCount}
        variant="a4"
      />

      {/* Meta details: Invoice #, Date, Buyer */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-2 border-t text-xs">
        <div className="space-y-1 min-w-0">
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Invoice No:</span>
            <span className="font-mono font-bold text-sm break-all">{data.invoiceNumber}</span>
          </div>
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Fiscal Year:</span>
            <span className="font-medium">{data.fiscalYear || "—"} (आ.व.)</span>
          </div>
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Date (B.S.):</span>
            <span>{data.invoiceDateBs} वि.सं.</span>
          </div>
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Date (A.D.):</span>
            <span>{formatDate(data.invoiceDateAd)}</span>
          </div>
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Payment Mode:</span>
            <span className="font-medium">{data.paymentMethod || "Credit"}</span>
          </div>
        </div>

        <div className="space-y-1 bg-muted/30 p-2.5 rounded border text-xs min-w-0">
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
      <div className={cn(forPrint ? "pt-2" : "overflow-x-auto pt-2")}>
        <table className="w-full border-collapse border border-foreground/30 text-xs">
          <thead>
            <tr className="bg-muted/70 text-center font-semibold">
              <th className="border border-foreground/30 px-1.5 py-1.5 whitespace-nowrap">S.N.</th>
              <th className="border border-foreground/30 px-1.5 py-1.5 whitespace-nowrap">HS Code</th>
              <th className="border border-foreground/30 px-2 py-1.5 text-left">Description of Goods / Services</th>
              <th className="border border-foreground/30 px-1.5 py-1.5 whitespace-nowrap">UOM</th>
              <th className="border border-foreground/30 px-1.5 py-1.5 text-right whitespace-nowrap">Qty</th>
              <th className="border border-foreground/30 px-1.5 py-1.5 text-right whitespace-nowrap">Rate</th>
              <th className="border border-foreground/30 px-1.5 py-1.5 text-right whitespace-nowrap">Amount</th>
              <th className="border border-foreground/30 px-1.5 py-1.5 text-right whitespace-nowrap">Disc %</th>
              <th className="border border-foreground/30 px-1.5 py-1.5 text-right whitespace-nowrap">Taxable Amt</th>
            </tr>
          </thead>
          <tbody>
            {data.lines.map((l) => {
              const gross = l.quantity * l.unitPrice;
              return (
                <tr key={l.lineNumber} className="divide-x divide-foreground/30">
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-center whitespace-nowrap">{l.lineNumber}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-center font-mono text-[11px] whitespace-nowrap">{l.hsCode || "—"}</td>
                  <td className="border border-foreground/30 px-2 py-1.5 text-left font-medium">{l.itemCode} — {l.itemName}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-center whitespace-nowrap">{l.uomCode}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">{formatQty(l.quantity)}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">{formatMoney(l.unitPrice)}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">{formatMoney(gross)}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">{l.discountPercentage ? `${l.discountPercentage}%` : "—"}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono font-medium whitespace-nowrap">{formatMoney(l.lineAmount)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {/* Calculations & Totals */}
      <div className="print-totals-block grid grid-cols-1 md:grid-cols-12 gap-4 pt-1">
        {/* Left side: QR Code & Verification */}
        <div className="md:col-span-7 flex flex-col justify-between p-2 rounded border bg-muted/10 text-xs min-w-0">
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
          {showQr && data.qrPayload && (
            <div className="pt-2 border-t mt-2 flex items-center gap-3 text-[11px] text-muted-foreground">
              <div className="border p-1 bg-white inline-block rounded shadow-xs shrink-0">
                <QRCodeSVG value={data.qrPayload} size={64} level="M" />
              </div>
              <div className="space-y-0.5 min-w-0">
                <p className="font-semibold text-foreground">Verified Digital Invoice (Nepal IRD)</p>
                <p className="font-mono text-[10px] break-all text-muted-foreground/80 leading-tight">{data.qrPayload}</p>
              </div>
            </div>
          )}
        </div>

        {/* Right side: Calculations */}
        <div className="md:col-span-5 border rounded p-2.5 text-xs divide-y divide-muted space-y-1 min-w-0">
          <div className="flex items-center justify-between gap-2 pb-1">
            <span className="text-muted-foreground">Gross Amount (कुल रकम):</span>
            <span className="font-mono font-medium shrink-0 whitespace-nowrap">
              {formatMoney(data.subtotal + (data.discountAmount ?? 0), currency)}
            </span>
          </div>
          {(data.discountAmount ?? 0) > 0 && (
            <div className="flex items-center justify-between gap-2 py-1">
              <span className="text-muted-foreground">Discount (छुट रकम):</span>
              <span className="font-mono font-medium text-emerald-600 shrink-0 whitespace-nowrap">
                -{formatMoney(data.discountAmount ?? 0, currency)}
              </span>
            </div>
          )}
          {(data.exemptAmount ?? 0) > 0 && (
            <div className="flex items-center justify-between gap-2 py-1">
              <span className="text-muted-foreground">Exempt Sales (कर छुट रकम):</span>
              <span className="font-mono font-medium shrink-0 whitespace-nowrap">
                {formatMoney(data.exemptAmount ?? 0, currency)}
              </span>
            </div>
          )}
          <div className="flex items-center justify-between gap-2 py-1">
            <span className="text-muted-foreground">Taxable Sales (करयोग्य रकम):</span>
            <span className="font-mono font-medium shrink-0 whitespace-nowrap">
              {formatMoney(data.taxableAmount ?? data.subtotal, currency)}
            </span>
          </div>
          <div className="flex items-center justify-between gap-2 py-1">
            <span className="text-muted-foreground">VAT 13% (मू.अ.कर):</span>
            <span className="font-mono font-medium shrink-0 whitespace-nowrap">
              {formatMoney(data.vatAmount, currency)}
            </span>
          </div>
          <div className="flex items-center justify-between gap-2 pt-1.5 font-bold text-sm border-t border-foreground/30">
            <span>Grand Total (जम्मा रकम):</span>
            <span className="font-mono text-base shrink-0 whitespace-nowrap">
              {formatMoney(data.total, currency)}
            </span>
          </div>
        </div>
      </div>

      <PrintSignatureBlock
        signatories={[
          { label: "Customer / Received By", nepaliLabel: "बुझिलिनेको दस्तखत" },
          { label: "For Seller / Authorized Signature", nepaliLabel: "फाँटवाला / अख्तियार प्राप्त दस्तखत" },
        ]}
      />

      {settings?.footerMessage && (
        <div className="text-[10px] text-center text-muted-foreground pt-2 border-t">
          {settings.footerMessage}
        </div>
      )}

      {/* Footer legal text */}
      <div className="text-[10px] text-center text-muted-foreground pt-2 border-t">
        This tax invoice is issued electronically and maintained pursuant to Section 14Ka of the Value Added Tax Act, 2052.
      </div>
    </div>
  );
}
