"use client";

import * as React from "react";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Printer, Loader2 } from "lucide-react";
import { QRCodeSVG } from "qrcode.react";
import {
  useGetTaxInvoiceViewQuery,
  type TaxInvoiceView,
} from "@/services/sales-invoice.service";
import {
  useGetCurrentCompanyQuery,
  type Company,
} from "@/services/company.service";
import {
  companyInvoiceSettingsService,
  type InvoiceFormat,
} from "@/services/company-invoice-settings.service";
import {
  useGetDistrictByIdQuery,
  useGetLocalLevelsByDistrictQuery,
} from "@/services/geography.service";
import { PrintPortal, usePrintDocument } from "@/components/print/print-portal";
import { PrintDocumentHeader } from "@/components/print/print-document-header";
import { PrintSignatureBlock } from "@/components/print/print-signature-block";
import { formatMoney, formatQty, formatDate, amountToWords } from "@/lib/sales-format";
import { readActiveFiscalSelection } from "@/services/business-context";

interface TaxInvoiceViewDialogProps {
  invoiceId: number | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

function formatScheduleLabel(format: InvoiceFormat): string {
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

interface Schedule5InvoiceSheetProps {
  data: TaxInvoiceView;
  company?: Partial<Company> | null;
  municipalityName?: string | null;
  districtName?: string | null;
  printCount: number;
  forPrint?: boolean;
  documentSubtitle?: string | null;
}

function Schedule5InvoiceSheet({
  data,
  company,
  municipalityName,
  districtName,
  printCount,
  forPrint = false,
  documentSubtitle,
}: Schedule5InvoiceSheetProps) {
  const currency = data.currency ?? "NPR";

  return (
    <div
      className={
        forPrint
          ? "print-tax-invoice bg-white text-black space-y-4 text-xs"
          : "print-tax-invoice border p-5 sm:p-6 rounded-lg bg-background text-foreground space-y-4 text-xs sm:text-sm"
      }
    >
      <PrintDocumentHeader
        company={company}
        companyName={data.sellerName}
        companyAddress={data.sellerAddress}
        municipalityName={municipalityName}
        districtName={districtName}
        panNumber={data.sellerPan ?? company?.panNumber ?? null}
        documentTitle={`${data.documentTitle} / कर बीजक`}
        documentSubtitle={documentSubtitle ?? "Schedule - 5 (Related to Rule 17(1))"}
        copyCount={printCount}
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
            <span className="font-medium">{data.fiscalYear || readActiveFiscalSelection()?.fiscalYearName || "—"} (आ.व.)</span>
          </div>
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Date (B.S.):</span>
            <span>{data.invoiceDateNp} वि.सं.</span>
          </div>
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Date (A.D.):</span>
            <span>{formatDate(data.invoiceDateAd.toString())}</span>
          </div>
          <div className="flex gap-2">
            <span className="font-semibold w-24 shrink-0">Payment Mode:</span>
            <span className="font-medium">{data.paymentMethod || "Credit"}</span>
          </div>
        </div>

        <div className="space-y-1 bg-muted/30 p-2.5 rounded border text-xs min-w-0">
          <div className="flex gap-1.5">
            <span className="font-semibold w-20 shrink-0">Buyer:</span>
            <span className="font-medium text-foreground break-words min-w-0">{data.buyerName}</span>
          </div>
          <div className="flex gap-1.5">
            <span className="font-semibold w-20 shrink-0">Buyer PAN:</span>
            <span className="font-mono font-bold tracking-wider">
              {data.buyerPan || "Consumer (Non-PAN)"}
            </span>
          </div>
          <div className="flex gap-1.5">
            <span className="font-semibold w-20 shrink-0">Address:</span>
            <span className="break-words min-w-0">{data.buyerAddress || "Nepal"}</span>
          </div>
        </div>
      </div>

      {/* Line Items Table */}
      <div className={forPrint ? "pt-2" : "overflow-x-auto pt-2"}>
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
                  <td className="border border-foreground/30 px-2 py-1.5 text-left font-medium">
                    {l.itemCode} — {l.itemName}
                  </td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-center whitespace-nowrap">{l.uomCode}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">{formatQty(l.quantity)}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">{formatMoney(l.unitPrice)}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">{formatMoney(gross)}</td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono whitespace-nowrap">
                    {l.discountPercentage ? `${l.discountPercentage}%` : "—"}
                  </td>
                  <td className="border border-foreground/30 px-1.5 py-1.5 text-right font-mono font-medium whitespace-nowrap">
                    {formatMoney(l.lineAmount)}
                  </td>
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
            <p className="font-semibold mb-1">In Words (अक्षरेपी):</p>
            <p className="italic font-medium text-foreground capitalize">
              {amountToWords(data.total, currency)}
            </p>
          </div>
          {data.qrPayload && (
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

      {/* Footer legal text */}
      <div className="text-[10px] text-center text-muted-foreground pt-2 border-t">
        This tax invoice is issued electronically and maintained pursuant to Section 14Ka of the Value Added Tax Act, 2052.
      </div>
    </div>
  );
}

export function TaxInvoiceViewDialog({
  invoiceId,
  open,
  onOpenChange,
}: TaxInvoiceViewDialogProps) {
  const { data, isLoading, error } = useGetTaxInvoiceViewQuery(invoiceId!, {
    skip: !open || !invoiceId,
  });
  const { data: currentCompany } = useGetCurrentCompanyQuery(undefined, {
    skip: !open,
  });

  const [resolvedFormat, setResolvedFormat] = React.useState<InvoiceFormat>("SCHEDULE_5");

  React.useEffect(() => {
    if (!data || !currentCompany) return;
    companyInvoiceSettingsService.getSettings(currentCompany.id!).then((s) => {
      const resolved = companyInvoiceSettingsService.resolveFormat(
        s,
        data.buyerPan ?? null,
        data.documentTitle ?? "TAX_INVOICE",
        data.total ?? null,
      );
      setResolvedFormat(resolved);
    });
  }, [data, currentCompany]);
  const districtId = currentCompany?.districtId ?? undefined;
  const { data: districtData } = useGetDistrictByIdQuery(districtId!, {
    skip: !open || !districtId,
  });
  const { data: localLevels = [] } = useGetLocalLevelsByDistrictQuery(districtId!, {
    skip: !open || !districtId,
  });

  const [printCount, setPrintCount] = React.useState(0);
  const { triggerPrint, isPrinting } = usePrintDocument();

  React.useEffect(() => {
    setPrintCount(0);
  }, [invoiceId]);

  const municipalityName = React.useMemo(() => {
    if (!currentCompany) return null;
    return (
      localLevels.find(
        (l) =>
          l.id === currentCompany.localLevelId ||
          l.municipalityId === String(currentCompany.localLevelId ?? "")
      )?.name ??
      currentCompany.city ??
      null
    );
  }, [currentCompany, localLevels]);

  const handlePrint = () => {
    triggerPrint({
      variant: "a4-portrait",
      delayMs: 80,
      onAfterPrint: () => setPrintCount((prev) => prev + 1),
    });
  };

  if (!open || !invoiceId) return null;

  return (
    <>
      <Dialog open={open} onOpenChange={onOpenChange}>
        <DialogContent className="w-full max-w-[calc(100%-2rem)] sm:max-w-3xl lg:max-w-4xl max-h-[92vh] overflow-y-auto p-4 sm:p-6">
          <DialogHeader className="no-print pr-8">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="min-w-0">
                  <DialogTitle className="text-lg flex items-center gap-2">
                    <Printer className="h-5 w-5 shrink-0 text-primary" />
                    Nepal IRD Tax Invoice ({formatScheduleLabel(resolvedFormat)} / अनुसूची ५)
                  </DialogTitle>
                <DialogDescription>
                  Official legal tax invoice format compliant with Nepal VAT Act, 2052.
                </DialogDescription>
              </div>
              <Button
                onClick={handlePrint}
                size="sm"
                className="gap-1.5 shrink-0"
                disabled={isLoading || !data || isPrinting}
              >
                <Printer className="h-4 w-4" />
                Print Invoice
              </Button>
            </div>
          </DialogHeader>

          {isLoading ? (
            <div className="flex flex-col items-center justify-center p-12 text-muted-foreground gap-3">
              <Loader2 className="h-8 w-8 animate-spin text-primary" />
              <p>Loading legal tax invoice details…</p>
            </div>
          ) : error || !data ? (
            <div className="p-8 text-center text-red-600">
              Failed to load tax invoice. Please check the network connection.
            </div>
          ) : (
            <Schedule5InvoiceSheet
              data={data}
              company={currentCompany}
              municipalityName={municipalityName}
              districtName={districtData?.districtName ?? null}
              printCount={printCount}
              documentSubtitle={
                resolvedFormat === "SCHEDULE_6"
                  ? `${formatScheduleLabel(resolvedFormat)} (Abbreviated)`
                  : `${formatScheduleLabel(resolvedFormat)} (Related to Rule 17(1))`
              }
            />
          )}
        </DialogContent>
      </Dialog>

      <PrintPortal variant="a4-portrait" enabled={open && !!data}>
        {data && (
          <Schedule5InvoiceSheet
            data={data}
            company={currentCompany}
            municipalityName={municipalityName}
            districtName={districtData?.districtName ?? null}
            printCount={printCount}
            forPrint
            documentSubtitle={
              resolvedFormat === "SCHEDULE_6"
                ? `${formatScheduleLabel(resolvedFormat)} (Abbreviated)`
                : `${formatScheduleLabel(resolvedFormat)} (Related to Rule 17(1))`
            }
          />
        )}
      </PrintPortal>
    </>
  );
}
