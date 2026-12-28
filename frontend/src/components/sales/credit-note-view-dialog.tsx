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
import { useGetReturnPrintViewQuery } from "@/services/sales-return.service";
import type { TaxInvoiceView } from "@/services/sales-invoice.service";
import { useGetCurrentCompanyQuery } from "@/services/company.service";
import {
  companyInvoiceSettingsService,
  type CompanyInvoiceSettings,
  type PaperSize,
} from "@/services/company-invoice-settings.service";
import {
  useGetDistrictByIdQuery,
  useGetLocalLevelsByDistrictQuery,
} from "@/services/geography.service";
import {
  PrintPortal,
  paperSizeToPrintVariant,
  usePrintDocument,
} from "@/components/print/print-portal";
import { formatCompanyPrintAddress } from "@/components/print/print-document-header";
import {
  InvoiceDocument,
  type InvoiceDocumentData,
} from "@/components/invoice/InvoiceDocument";
import { readActiveFiscalSelection } from "@/services/business-context";
import { cn } from "@/lib/utils";

interface CreditNoteViewDialogProps {
  returnId: number | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

const PAPER_SWITCH_OPTIONS: { value: PaperSize; label: string }[] = [
  { value: "A4", label: "A4" },
  { value: "A5", label: "A5" },
  { value: "THERMAL_80MM", label: "80mm" },
];

function toCreditNoteDocumentData(
  view: TaxInvoiceView,
  fallbackFiscalYear?: string | null,
): InvoiceDocumentData {
  return {
    invoiceNumber: view.invoiceNumber,
    sellerName: view.sellerName,
    sellerAddress: view.sellerAddress,
    sellerPan: view.sellerPan || null,
    buyerName: view.buyerName,
    buyerPan: view.buyerPan || null,
    buyerAddress: view.buyerAddress || null,
    invoiceDateBs: view.invoiceDateNp,
    invoiceDateAd: view.invoiceDateAd.toString(),
    transactionDate: view.transactionDate ?? view.invoiceDateAd.toString(),
    transactionDateNp: view.transactionDateNp ?? view.invoiceDateNp,
    fiscalYear: view.fiscalYear || fallbackFiscalYear || null,
    paymentMethod: view.paymentMethod || "Credit Note",
    issuedBy: view.issuedBy ?? null,
    status: view.status,
    totalPrintCount: view.printCount ?? 0,
    firstPrintedAt: view.firstPrintedAt ?? null,
    billFormat: "SCHEDULE_5",
    originalInvoiceNumber: view.originalInvoiceNumber ?? null,
    originalInvoiceDateAd: view.originalInvoiceDateAd ?? null,
    originalInvoiceDateNp: view.originalInvoiceDateNp ?? null,
    documentReason: view.documentReason ?? null,
    stampImageUrl: view.stampImageUrl ?? null,
    signatureImageUrl: view.signatureImageUrl ?? null,
    stampSignatureSize: view.stampSignatureSize ?? null,
    stampOnInvoices: view.stampOnInvoices,
    stampOnReceipts: view.stampOnReceipts,
    stampOnNotes: view.stampOnNotes,
    lines: view.lines.map((l) => ({
      lineNumber: l.lineNumber,
      hsCode: l.hsCode ?? null,
      itemCode: l.itemCode,
      itemName: l.itemName,
      uomCode: l.uomCode,
      quantity: l.quantity,
      unitPrice: l.unitPrice,
      lineAmount: l.lineAmount,
      discountPercentage: l.discountPercentage ?? null,
      vatType: l.vatType,
      vatRate: l.vatRate,
      vatAmount: l.vatAmount,
    })),
    subtotal: view.subtotal,
    discountAmount: view.discountAmount ?? null,
    exemptAmount: view.exemptAmount ?? null,
    taxableAmount: view.taxableAmount ?? view.subtotal,
    vatAmount: view.vatAmount,
    total: view.total,
    currency: view.currency ?? "NPR",
    qrPayload: view.qrPayload || null,
    documentTitle: `${view.documentTitle || "Credit Note"} / क्रेडिट नोट`,
  };
}

export function CreditNoteViewDialog({
  returnId,
  open,
  onOpenChange,
}: CreditNoteViewDialogProps) {
  const { data, isLoading, error } = useGetReturnPrintViewQuery(returnId!, {
    skip: !open || !returnId,
  });
  const { data: currentCompany } = useGetCurrentCompanyQuery(undefined, {
    skip: !open,
  });

  const [invoiceSettings, setInvoiceSettings] =
    React.useState<CompanyInvoiceSettings | null>(null);
  const [selectedPaperSize, setSelectedPaperSize] =
    React.useState<PaperSize>("A4");

  const districtId = currentCompany?.districtId ?? undefined;
  const { data: districtData } = useGetDistrictByIdQuery(districtId!, {
    skip: !open || !districtId,
  });
  const { data: localLevels = [] } = useGetLocalLevelsByDistrictQuery(
    districtId!,
    {
      skip: !open || !districtId,
    },
  );

  const { triggerPrint, isPrinting } = usePrintDocument();

  React.useEffect(() => {
    if (!open || !currentCompany?.id) return;
    let cancelled = false;
    companyInvoiceSettingsService
      .getSettings(currentCompany.id)
      .then((settings) => {
        if (cancelled) return;
        setInvoiceSettings(settings);
        const preferred = settings?.salesPaperSize ?? settings?.defaultPaperSize ?? "A4";
        setSelectedPaperSize(preferred === "THERMAL_58MM" ? "THERMAL_80MM" : preferred);
      })
      .catch(() => {
        if (!cancelled) {
          setInvoiceSettings(null);
          setSelectedPaperSize("A4");
        }
      });
    return () => {
      cancelled = true;
    };
  }, [open, currentCompany?.id]);

  const municipalityName = React.useMemo(() => {
    if (!currentCompany) return null;
    return (
      localLevels.find(
        (l) =>
          l.id === currentCompany.localLevelId ||
          l.municipalityId === String(currentCompany.localLevelId ?? ""),
      )?.name ??
      currentCompany.city ??
      null
    );
  }, [currentCompany, localLevels]);

  const documentData = React.useMemo(() => {
    if (!data) return null;
    return toCreditNoteDocumentData(
      data,
      readActiveFiscalSelection()?.fiscalYearName ?? null,
    );
  }, [data]);

  const resolvedAddress = React.useMemo(() => {
    if (!data) return null;
    return (
      formatCompanyPrintAddress({
        explicitAddress: data.sellerAddress,
        company: currentCompany,
        municipalityName,
        districtName: districtData?.districtName ?? null,
      }) || data.sellerAddress
    );
  }, [data, currentCompany, municipalityName, districtData?.districtName]);

  const isDraft = data?.status === "DRAFT";
  const isCancelled = data?.status === "CANCELLED";
  const canPrint = Boolean(data && !isDraft && !isCancelled);
  const printVariant = paperSizeToPrintVariant(selectedPaperSize);

  const handlePrint = () => {
    if (!canPrint) return;
    triggerPrint({ variant: printVariant, delayMs: 80 });
  };

  if (!open || !returnId) return null;

  return (
    <>
      <Dialog open={open} onOpenChange={onOpenChange}>
        <DialogContent className="w-full max-w-[calc(100%-2rem)] sm:max-w-3xl lg:max-w-4xl max-h-[92vh] overflow-y-auto p-4 sm:p-6">
          <DialogHeader className="no-print pr-8">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="min-w-0">
                <DialogTitle className="text-lg flex items-center gap-2">
                  <Printer className="h-5 w-5 shrink-0 text-primary" />
                  {isDraft
                    ? "Draft Credit Note Preview (Not Posted)"
                    : isCancelled
                      ? "Cancelled Credit Note View (Void)"
                      : "Nepal IRD Credit Note (Schedule - 5 / अनुसूची ५)"}
                </DialogTitle>
                <DialogDescription>
                  {isDraft
                    ? "Preview only. Post the credit note before official printing."
                    : isCancelled
                      ? "Voided credit note cannot be officially printed."
                      : "Credit notes always use Schedule 5 and reference the original Tax Invoice."}
                </DialogDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2 shrink-0">
                <div
                  className="inline-flex items-center rounded-md border bg-muted/50 p-0.5"
                  role="group"
                  aria-label="Paper size"
                >
                  {PAPER_SWITCH_OPTIONS.map((opt) => (
                    <button
                      key={opt.value}
                      type="button"
                      onClick={() => setSelectedPaperSize(opt.value)}
                      className={cn(
                        "rounded px-2.5 py-1 text-xs font-medium transition-colors",
                        selectedPaperSize === opt.value
                          ? "bg-background text-foreground shadow-xs"
                          : "text-muted-foreground hover:text-foreground",
                      )}
                    >
                      {opt.label}
                    </button>
                  ))}
                </div>
                {canPrint && (
                  <Button
                    onClick={handlePrint}
                    size="sm"
                    className="gap-1.5 shrink-0"
                    disabled={isLoading || !documentData || isPrinting}
                  >
                    <Printer className="h-4 w-4" />
                    Print Credit Note
                  </Button>
                )}
              </div>
            </div>
          </DialogHeader>

          {isLoading ? (
            <div className="flex flex-col items-center justify-center p-12 text-muted-foreground gap-3">
              <Loader2 className="h-8 w-8 animate-spin text-primary" />
              <p>Loading credit note details…</p>
            </div>
          ) : error || !documentData ? (
            <div className="p-8 text-center text-red-600">
              Failed to load credit note print view. Please check the network connection.
            </div>
          ) : (
            <InvoiceDocument
              data={documentData}
              format="SCHEDULE_5"
              settings={invoiceSettings}
              paperSize={selectedPaperSize}
              companyName={data?.sellerName}
              companyAddress={resolvedAddress}
              municipalityName={municipalityName}
              districtName={districtData?.districtName ?? null}
              printCount={0}
              documentCategory="NOTE"
            />
          )}
        </DialogContent>
      </Dialog>

      <PrintPortal variant={printVariant} enabled={open && canPrint && !!documentData}>
        {documentData && (
          <InvoiceDocument
            data={documentData}
            format="SCHEDULE_5"
            settings={invoiceSettings}
            paperSize={selectedPaperSize}
            companyName={data?.sellerName}
            companyAddress={resolvedAddress}
            municipalityName={municipalityName}
            districtName={districtData?.districtName ?? null}
            printCount={0}
            documentCategory="NOTE"
            forPrint
          />
        )}
      </PrintPortal>
    </>
  );
}
