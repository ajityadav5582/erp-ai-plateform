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
import {
  useGetTaxInvoiceViewQuery,
  useReprintInvoiceMutation,
  type TaxInvoiceView,
} from "@/services/sales-invoice.service";
import { useGetCurrentCompanyQuery } from "@/services/company.service";
import {
  companyInvoiceSettingsService,
  type CompanyInvoiceSettings,
  type InvoiceFormat,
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

interface TaxInvoiceViewDialogProps {
  invoiceId: number | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

const PAPER_SWITCH_OPTIONS: { value: PaperSize; label: string }[] = [
  { value: "A4", label: "A4" },
  { value: "A5", label: "A5" },
  { value: "THERMAL_80MM", label: "80mm" },
];

function formatPaperSizeLabel(size: string): string {
  switch (size) {
    case "A4":
      return "A4";
    case "A5":
      return "A5";
    case "THERMAL_80MM":
      return "80mm";
    default:
      return size;
  }
}

function formatScheduleLabel(format: InvoiceFormat): string {
  switch (format) {
    case "SCHEDULE_5":
      return "Schedule - 5 / अनुसूची ५";
    case "SCHEDULE_5KHA":
      return "Schedule - 5ख / अनुसूची ५ख";
    case "SCHEDULE_6":
      return "Schedule - 6 / अनुसूची ६";
    default:
      return "Schedule - 5 / अनुसूची ५";
  }
}

function toInvoiceDocumentData(
  view: TaxInvoiceView,
  fallbackFiscalYear?: string | null,
  overrides?: { printCount?: number | null; firstPrintedAt?: string | null },
): InvoiceDocumentData {
  const baseTitle = view.documentTitle || "Tax Invoice";
  const localizedTitle =
    baseTitle === "Abbreviated Tax Invoice"
      ? `${baseTitle} / संक्षिप्त कर बीजक`
      : baseTitle.includes("क्रेडिट") || baseTitle.includes("कर बीजक")
        ? baseTitle
        : `${baseTitle} / कर बीजक`;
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
    paymentMethod: view.paymentMethod || "Credit",
    issuedBy: view.issuedBy ?? null,
    status: view.status,
    totalPrintCount: overrides?.printCount ?? view.printCount ?? 0,
    firstPrintedAt: overrides?.firstPrintedAt ?? view.firstPrintedAt ?? null,
    billFormat: view.billFormat ?? null,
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
      exciseAmount: l.exciseAmount ?? 0,
      batchNumber: l.batchNumber ?? null,
      expiryDate: l.expiryDate ?? null,
      serialNumber: l.serialNumber ?? null,
      warrantyUntil: l.warrantyUntil ?? null,
    })),
    subtotal: view.subtotal,
    exciseAmount: view.exciseAmount ?? 0,
    discountAmount: view.discountAmount ?? null,
    exemptAmount: view.exemptAmount ?? null,
    taxableAmount: view.taxableAmount ?? view.subtotal,
    vatAmount: view.vatAmount,
    total: view.total,
    currency: view.currency ?? "NPR",
    qrPayload: view.qrPayload || null,
    documentTitle: localizedTitle,
  };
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
  const [reprintInvoice] = useReprintInvoiceMutation();

  const [invoiceSettings, setInvoiceSettings] =
    React.useState<CompanyInvoiceSettings | null>(null);
  const [selectedPaperSize, setSelectedPaperSize] =
    React.useState<PaperSize>("A4");
  const [copyNumber, setCopyNumber] = React.useState(0);
  const [livePrintCount, setLivePrintCount] = React.useState(0);
  const [liveFirstPrintedAt, setLiveFirstPrintedAt] = React.useState<string | null>(null);
  const [lockedPaperSize, setLockedPaperSize] = React.useState<PaperSize | null>(null);
  const printingLockRef = React.useRef(false);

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
    if (!printingLockRef.current) {
      setCopyNumber(data?.printCount ?? 0);
      setLivePrintCount(data?.printCount ?? 0);
      setLiveFirstPrintedAt(data?.firstPrintedAt ?? null);
      const savedSize = data?.printPaperSize as PaperSize | undefined;
      if ((data?.printCount ?? 0) >= 1 && savedSize) {
        setLockedPaperSize(savedSize);
        setSelectedPaperSize(savedSize);
      } else {
        setLockedPaperSize(null);
      }
    }
  }, [invoiceId, data?.printCount, data?.firstPrintedAt, data?.printPaperSize]);

  React.useEffect(() => {
    if (!open || !currentCompany?.id) return;
    let cancelled = false;
    companyInvoiceSettingsService
      .getSettings(currentCompany.id)
      .then((settings) => {
        if (cancelled) return;
        setInvoiceSettings(settings);
        const savedSize = data?.printPaperSize as PaperSize | undefined;
        if ((data?.printCount ?? 0) >= 1 && savedSize) {
          setSelectedPaperSize(savedSize);
        } else {
          const preferred = settings?.salesPaperSize ?? settings?.defaultPaperSize ?? "A4";
          setSelectedPaperSize(preferred === "THERMAL_58MM" ? "THERMAL_80MM" : preferred);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setInvoiceSettings(null);
          if (!lockedPaperSize) {
            setSelectedPaperSize("A4");
          }
        }
      });
    return () => {
      cancelled = true;
    };
  }, [open, currentCompany?.id, data?.printCount, data?.printPaperSize, lockedPaperSize]);

  const resolvedFormat = React.useMemo<InvoiceFormat>(() => {
    if (!data) return "SCHEDULE_5";
    if (
      data.billFormat === "SCHEDULE_5" ||
      data.billFormat === "SCHEDULE_5KHA" ||
      data.billFormat === "SCHEDULE_6"
    ) {
      return data.billFormat;
    }
    if (
      data.documentTitle === "Abbreviated Tax Invoice" &&
      !(data.buyerPan && data.buyerPan.trim())
    ) {
      return "SCHEDULE_6";
    }
    return companyInvoiceSettingsService.resolveFormat(
      invoiceSettings,
      data.buyerPan ?? null,
      data.documentTitle ?? "TAX_INVOICE",
      data.total ?? null,
    );
  }, [invoiceSettings, data]);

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

  const invoiceDocumentData = React.useMemo(() => {
    if (!data) return null;
    return toInvoiceDocumentData(
      data,
      readActiveFiscalSelection()?.fiscalYearName ?? null,
      { printCount: livePrintCount, firstPrintedAt: liveFirstPrintedAt },
    );
  }, [data, livePrintCount, liveFirstPrintedAt]);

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
  const canOfficialPrint = Boolean(data && !isDraft && !isCancelled);
  const isPaperSizeLocked = Boolean(
    lockedPaperSize || livePrintCount >= 1 || (data?.printCount ?? 0) >= 1,
  );
  const effectivePaperSize = lockedPaperSize ?? selectedPaperSize;

  const printVariant = paperSizeToPrintVariant(effectivePaperSize);

  const handlePrint = async () => {
    if (!canOfficialPrint) return;
    let activeCopy = copyNumber;
    let resolvedVariant = printVariant;
    printingLockRef.current = true;
    if (invoiceId) {
      try {
        const res = await reprintInvoice({
          id: invoiceId,
          paperSize: effectivePaperSize,
        }).unwrap();
        activeCopy = res.copyNumber;
        setCopyNumber(res.copyNumber);
        setLivePrintCount(res.printCount);
        if (res.firstPrintedAt) {
          setLiveFirstPrintedAt(res.firstPrintedAt);
        }
        if (res.printPaperSize) {
          const locked = res.printPaperSize as PaperSize;
          setLockedPaperSize(locked);
          setSelectedPaperSize(locked);
          resolvedVariant = paperSizeToPrintVariant(locked);
        }
      } catch {
        printingLockRef.current = false;
        return;
      }
    }
    triggerPrint({
      variant: resolvedVariant,
      delayMs: 80,
      onAfterPrint: () => {
        printingLockRef.current = false;
        setCopyNumber(activeCopy + 1);
      },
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
                  {isDraft
                    ? "Draft Invoice Preview (Not Issued)"
                    : isCancelled
                      ? "Cancelled Invoice View (Void)"
                      : `Nepal IRD Tax Invoice (${formatScheduleLabel(resolvedFormat)})`}
                </DialogTitle>
                <DialogDescription>
                  {isDraft
                    ? "Preview only. Official sequential numbering and printing are enabled once issued."
                    : isCancelled
                      ? "Voided invoice cannot be officially printed."
                      : "Official legal tax invoice format compliant with Nepal VAT Act, 2052."}
                </DialogDescription>
              </div>
              <div className="flex flex-wrap items-center gap-2 shrink-0">
                <div className="flex flex-col items-end gap-1">
                  <div
                    className="inline-flex items-center rounded-md border bg-muted/50 p-0.5"
                    role="group"
                    aria-label="Paper size"
                  >
                    {PAPER_SWITCH_OPTIONS.map((opt) => (
                      <button
                        key={opt.value}
                        type="button"
                        disabled={isPaperSizeLocked}
                        onClick={() => {
                          if (!isPaperSizeLocked) {
                            setSelectedPaperSize(opt.value);
                          }
                        }}
                        className={cn(
                          "rounded px-2.5 py-1 text-xs font-medium transition-colors disabled:cursor-not-allowed",
                          effectivePaperSize === opt.value
                            ? "bg-background text-foreground shadow-xs"
                            : "text-muted-foreground hover:text-foreground disabled:opacity-50",
                        )}
                      >
                        {opt.label}
                      </button>
                    ))}
                  </div>
                  {isPaperSizeLocked && (
                    <span className="text-[11px] text-muted-foreground">
                      Reprint locked to original format ({formatPaperSizeLabel(effectivePaperSize)})
                    </span>
                  )}
                </div>
                {canOfficialPrint && (
                  <Button
                    onClick={handlePrint}
                    size="sm"
                    className="gap-1.5 shrink-0"
                    disabled={isLoading || !invoiceDocumentData || isPrinting}
                  >
                    <Printer className="h-4 w-4" />
                    Print Invoice
                  </Button>
                )}
              </div>
            </div>
          </DialogHeader>

          {isLoading ? (
            <div className="flex flex-col items-center justify-center p-12 text-muted-foreground gap-3">
              <Loader2 className="h-8 w-8 animate-spin text-primary" />
              <p>Loading legal tax invoice details…</p>
            </div>
          ) : error || !invoiceDocumentData ? (
            <div className="p-8 text-center text-red-600">
              Failed to load tax invoice. Please check the network connection.
            </div>
          ) : (
            <InvoiceDocument
              data={invoiceDocumentData}
              format={resolvedFormat}
              settings={invoiceSettings}
              paperSize={selectedPaperSize}
              companyName={data?.sellerName}
              companyAddress={resolvedAddress}
              municipalityName={municipalityName}
              districtName={districtData?.districtName ?? null}
              printCount={copyNumber}
              documentCategory="INVOICE"
            />
          )}
        </DialogContent>
      </Dialog>

      <PrintPortal variant={printVariant} enabled={open && canOfficialPrint && !!invoiceDocumentData}>
        {invoiceDocumentData && (
          <InvoiceDocument
            data={invoiceDocumentData}
            format={resolvedFormat}
            settings={invoiceSettings}
            paperSize={selectedPaperSize}
            companyName={data?.sellerName}
            companyAddress={resolvedAddress}
            municipalityName={municipalityName}
            districtName={districtData?.districtName ?? null}
            printCount={copyNumber}
            documentCategory="INVOICE"
            forPrint
          />
        )}
      </PrintPortal>
    </>
  );
}
