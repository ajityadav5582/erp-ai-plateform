"use client";

import * as React from "react";
import { createPortal } from "react-dom";
import { cn } from "@/lib/utils";
import type { PaperSize } from "@/services/company-invoice-settings.service";

export type PrintVariant =
  | "a4-portrait"
  | "a4-landscape"
  | "a5-portrait"
  | "thermal-80mm"
  | "thermal-58mm";

export function paperSizeToPrintVariant(paperSize?: PaperSize | null): PrintVariant {
  switch (paperSize) {
    case "A5":
      return "a5-portrait";
    case "THERMAL_80MM":
      return "thermal-80mm";
    case "THERMAL_58MM":
      return "thermal-58mm";
    case "A4":
    default:
      return "a4-portrait";
  }
}

export interface PrintTriggerOptions {
  variant?: PrintVariant;
  delayMs?: number;
  onBeforePrint?: () => void;
  onAfterPrint?: () => void;
}

export function usePrintDocument() {
  const [isPrinting, setIsPrinting] = React.useState(false);
  const timeoutRef = React.useRef<ReturnType<typeof setTimeout> | null>(null);
  const afterPrintCbRef = React.useRef<(() => void) | undefined>(undefined);
  const cleanupRef = React.useRef<(() => void) | null>(null);

  const cleanup = React.useCallback(() => {
    if (timeoutRef.current) {
      clearTimeout(timeoutRef.current);
      timeoutRef.current = null;
    }
    if (typeof document !== "undefined") {
      document.body.removeAttribute("data-printing");
      document.body.removeAttribute("data-print-variant");
    }
    setIsPrinting(false);
    const cb = afterPrintCbRef.current;
    afterPrintCbRef.current = undefined;
    cb?.();
  }, []);

  React.useEffect(() => {
    cleanupRef.current = cleanup;
  }, [cleanup]);

  React.useEffect(() => {
    return () => {
      if (timeoutRef.current) {
        clearTimeout(timeoutRef.current);
      }
      if (typeof document !== "undefined") {
        document.body.removeAttribute("data-printing");
        document.body.removeAttribute("data-print-variant");
      }
    };
  }, []);

  const triggerPrint = React.useCallback(
    (options?: PrintTriggerOptions) => {
      if (typeof window === "undefined" || typeof document === "undefined") {
        return;
      }

      if (timeoutRef.current) {
        clearTimeout(timeoutRef.current);
        timeoutRef.current = null;
      }

      const variant: PrintVariant = options?.variant ?? "a4-portrait";
      afterPrintCbRef.current = options?.onAfterPrint;

      options?.onBeforePrint?.();
      setIsPrinting(true);
      document.body.setAttribute("data-printing", "true");
      document.body.setAttribute("data-print-variant", variant);

      const handleAfterPrint = () => {
        window.removeEventListener("afterprint", handleAfterPrint);
        cleanupRef.current?.();
      };
      window.addEventListener("afterprint", handleAfterPrint);

      const delay = options?.delayMs ?? 80;
      timeoutRef.current = setTimeout(() => {
        timeoutRef.current = null;
        window.print();
      }, delay);
    },
    []
  );

  return { triggerPrint, isPrinting };
}

export interface PrintPortalProps {
  variant?: PrintVariant;
  enabled?: boolean;
  className?: string;
  children: React.ReactNode;
}

export function PrintPortal({
  variant = "a4-portrait",
  enabled = true,
  className,
  children,
}: PrintPortalProps) {
  const [mounted, setMounted] = React.useState(false);

  React.useEffect(() => {
    setMounted(true);
  }, []);

  if (!mounted || !enabled || typeof document === "undefined") {
    return null;
  }

  return createPortal(
    <div
      className={cn("print-portal-root", className)}
      data-print-variant={variant}
      aria-hidden="true"
    >
      <div className="print-sheet">{children}</div>
    </div>,
    document.body
  );
}
