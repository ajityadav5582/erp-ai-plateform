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
  { value: "THERMAL_80MM", label: "80mm" },
  { value: "THERMAL_58MM", label: "58mm" },
];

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

function toInvoiceDocumentData(
  view: TaxInvoiceView,
  fallbackFiscalYear?: string | null,
  overrides?: { printCount?: number | null; firstPrintedAt?: string | null },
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
    transactionDate: view.transactionDate ?? view.issuedAt ?? null,
    fiscalYear: view.fiscalYear || fallbackFiscalYear || null,
    paymentMethod: view.paymentMethod || "Credit",
    issuedBy: view.issuedBy ?? null,
    status: view.status,
    totalPrintCount: overrides?.printCount ?? view.printCount ?? 0,
    firstPrintedAt: overrides?.firstPrintedAt ?? view.firstPrintedAt ?? null,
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
    })),
    subtotal: view.subtotal,
    discountAmount: view.discountAmount ?? null,
    exemptAmount: view.exemptAmount ?? null,
    taxableAmount: view.taxableAmount ?? view.subtotal,
    vatAmount: view.vatAmount,
    total: view.total,
    currency: view.currency ?? "NPR",
    qrPayload: view.qrPayload || null,
    documentTitle: `${view.documentTitle} / कर बीजक`,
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
    }
  }, [invoiceId, data?.printCount, data?.firstPrintedAt]);

  React.useEffect(() => {
    if (!open || !currentCompany?.id) return;
    let cancelled = false;
    companyInvoiceSettingsService
      .getSettings(currentCompany.id)
      .then((settings) => {
        if (cancelled) return;
        setInvoiceSettings(settings);
        setSelectedPaperSize(
          settings?.salesPaperSize ?? settings?.defaultPaperSize ?? "A4",
        );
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

  const resolvedFormat = React.useMemo<InvoiceFormat>(() => {
    if (!data) return "SCHEDULE_5";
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

  const printVariant = paperSizeToPrintVariant(selectedPaperSize);

  const handlePrint = async () => {
    if (!canOfficialPrint) return;
    let activeCopy = copyNumber;
    printingLockRef.current = true;
    if (invoiceId) {
      try {
        const res = await reprintInvoice(invoiceId).unwrap();
        activeCopy = res.copyNumber;
        setCopyNumber(res.copyNumber);
        setLivePrintCount(res.printCount);
        if (res.firstPrintedAt) {
          setLiveFirstPrintedAt(res.firstPrintedAt);
        }
      } catch {
        printingLockRef.current = false;
        return;
      }
    }
    triggerPrint({
      variant: printVariant,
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
                      : `Nepal IRD Tax Invoice (${formatScheduleLabel(resolvedFormat)} / अनुसूची ५)`}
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
                <div
                  className="inline-flex items-center rounded-md border bg-muted/50 p-0.5"
                  role="group"
                  aria-label="Paper size"
                >
                  {(selectedPaperSize === "A5"
                    ? [
                        ...PAPER_SWITCH_OPTIONS,
                        { value: "A5" as PaperSize, label: "A5" },
                      ]
                    : PAPER_SWITCH_OPTIONS
                  ).map((opt) => (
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
            forPrint
          />
        )}
      </PrintPortal>
    </>
  );
}
