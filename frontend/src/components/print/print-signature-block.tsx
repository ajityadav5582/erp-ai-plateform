"use client";
/* eslint-disable @next/next/no-img-element -- Print signature/stamp rendering requires native <img> for print preview consistency */

import * as React from "react";
import { cn } from "@/lib/utils";

export interface PrintSignatory {
  label: string;
  nepaliLabel?: string;
  name?: string | null;
}

export const DEFAULT_ERP_SIGNATORIES: PrintSignatory[] = [
  { label: "Prepared By", nepaliLabel: "तयार गर्ने" },
  { label: "Checked By", nepaliLabel: "जाँच गर्ने" },
  { label: "Received By", nepaliLabel: "बुझिलिनेको दस्तखत" },
  { label: "Authorized Signatory", nepaliLabel: "अख्तियार प्राप्त दस्तखत" },
];

export interface PrintSignatureBlockProps {
  signatories?: PrintSignatory[];
  className?: string;
  stampImageUrl?: string | null;
  signatureImageUrl?: string | null;
  stampSignatureSize?: "SMALL" | "MEDIUM" | "LARGE" | string | null;
  showStampAndSignature?: boolean;
}

function resolveImageHeightClass(size?: string | null): string {
  switch (size) {
    case "SMALL":
      return "h-9 max-w-[110px]";
    case "LARGE":
      return "h-20 max-w-[180px]";
    case "MEDIUM":
    default:
      return "h-14 max-w-[140px]";
  }
}

export function PrintSignatureBlock({
  signatories = DEFAULT_ERP_SIGNATORIES,
  className,
  stampImageUrl,
  signatureImageUrl,
  stampSignatureSize = "MEDIUM",
  showStampAndSignature = false,
}: PrintSignatureBlockProps) {
  const colsClass =
    signatories.length <= 2
      ? "grid-cols-2"
      : signatories.length === 3
      ? "grid-cols-3"
      : "grid-cols-2 sm:grid-cols-4";

  const hasAssets = showStampAndSignature && Boolean(stampImageUrl || signatureImageUrl);
  const imgClass = resolveImageHeightClass(stampSignatureSize);
  const lastIndex = signatories.length - 1;

  return (
    <div
      className={cn(
        "print-signature-block grid gap-6 text-xs text-center border-t border-dashed",
        hasAssets ? "pt-4" : "pt-10",
        colsClass,
        className
      )}
    >
      {signatories.map((sig, idx) => {
        const showHere = hasAssets && idx === lastIndex;
        return (
          <div key={`${sig.label}-${idx}`} className="flex flex-col justify-end space-y-1 min-w-0">
            {showHere ? (
              <div className="flex items-end justify-center gap-2 pb-1 min-h-12">
                {stampImageUrl && (
                  <img
                    src={stampImageUrl}
                    alt="Company stamp"
                    className={cn("object-contain mix-blend-multiply print:mix-blend-multiply", imgClass)}
                  />
                )}
                {signatureImageUrl && (
                  <img
                    src={signatureImageUrl}
                    alt="Authorized signature"
                    className={cn("object-contain mix-blend-multiply print:mix-blend-multiply", imgClass)}
                  />
                )}
              </div>
            ) : hasAssets ? (
              <div className="min-h-12" />
            ) : null}
            <div className="w-36 max-w-full border-t border-foreground/40 mx-auto" />
            {sig.nepaliLabel && <p className="font-semibold">{sig.nepaliLabel}</p>}
            <p className={sig.nepaliLabel ? "text-[11px] text-muted-foreground" : "font-semibold"}>
              {sig.nepaliLabel ? `(${sig.label})` : sig.label}
            </p>
            {sig.name && (
              <p className="text-[11px] font-medium truncate">{sig.name}</p>
            )}
          </div>
        );
      })}
    </div>
  );
}
