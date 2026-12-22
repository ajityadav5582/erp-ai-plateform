"use client";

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
}

export function PrintSignatureBlock({
  signatories = DEFAULT_ERP_SIGNATORIES,
  className,
}: PrintSignatureBlockProps) {
  const colsClass =
    signatories.length <= 2
      ? "grid-cols-2"
      : signatories.length === 3
      ? "grid-cols-3"
      : "grid-cols-2 sm:grid-cols-4";

  return (
    <div
      className={cn(
        "print-signature-block grid gap-6 pt-10 text-xs text-center border-t border-dashed",
        colsClass,
        className
      )}
    >
      {signatories.map((sig, idx) => (
        <div key={`${sig.label}-${idx}`} className="space-y-1 min-w-0">
          <div className="w-36 max-w-full border-t border-foreground/40 mx-auto" />
          {sig.nepaliLabel && <p className="font-semibold">{sig.nepaliLabel}</p>}
          <p className={sig.nepaliLabel ? "text-[11px] text-muted-foreground" : "font-semibold"}>
            {sig.nepaliLabel ? `(${sig.label})` : sig.label}
          </p>
          {sig.name && (
            <p className="text-[11px] font-medium truncate">{sig.name}</p>
          )}
        </div>
      ))}
    </div>
  );
}
