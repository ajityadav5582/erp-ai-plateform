"use client";

import * as React from "react";
import {
  FileSpreadsheet,
  FileDown,
  Printer,
  FileText,
  ChevronDown,
  Loader2,
  Copy,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";

export interface ReportExportDropdownItem {
  key: string;
  label: string;
  description?: string;
  icon?: React.ReactNode;
  onClick: () => void;
  disabled?: boolean;
}

export interface ReportExportDropdownProps {
  onExportExcel?: () => void;
  onExportCsv?: () => void;
  onExportPdf?: () => void;
  onPrint?: () => void;
  onCopyData?: () => void;
  extraItems?: ReportExportDropdownItem[];
  label?: string;
  isExportingExcel?: boolean;
  isExportingPdf?: boolean;
  disabled?: boolean;
}

export function ReportExportDropdown({
  onExportExcel,
  onExportCsv,
  onExportPdf,
  onPrint,
  onCopyData,
  extraItems,
  label = "Export",
  isExportingExcel = false,
  isExportingPdf = false,
  disabled = false,
}: ReportExportDropdownProps) {
  const isBusy = isExportingExcel || isExportingPdf;

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button
          variant="outline"
          size="sm"
          disabled={disabled || isBusy}
          className="h-10 gap-2 px-3.5 text-xs sm:text-sm font-medium border-border/80 shadow-xs"
        >
          {isBusy ? (
            <Loader2 className="size-4 animate-spin text-primary" />
          ) : (
            <FileDown className="size-4 text-primary" />
          )}
          <span>{label}</span>
          <ChevronDown className="size-3.5 text-muted-foreground" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="w-56 text-xs sm:text-sm">
        {onExportExcel && (
          <DropdownMenuItem
            onClick={onExportExcel}
            disabled={isExportingExcel}
            className="flex items-center gap-2 py-2 cursor-pointer"
          >
            <FileSpreadsheet className="size-4 text-emerald-600 dark:text-emerald-400" />
            <div className="flex flex-col">
              <span className="font-medium">Excel Spreadsheet</span>
              <span className="text-[10px] text-muted-foreground">Download as .xlsx</span>
            </div>
          </DropdownMenuItem>
        )}

        {onExportCsv && (
          <DropdownMenuItem
            onClick={onExportCsv}
            className="flex items-center gap-2 py-2 cursor-pointer"
          >
            <FileText className="size-4 text-blue-600 dark:text-blue-400" />
            <div className="flex flex-col">
              <span className="font-medium">CSV File</span>
              <span className="text-[10px] text-muted-foreground">Comma-separated values</span>
            </div>
          </DropdownMenuItem>
        )}

        {onExportPdf && (
          <DropdownMenuItem
            onClick={onExportPdf}
            disabled={isExportingPdf}
            className="flex items-center gap-2 py-2 cursor-pointer"
          >
            <FileDown className="size-4 text-rose-600 dark:text-rose-400" />
            <div className="flex flex-col">
              <span className="font-medium">PDF Document</span>
              <span className="text-[10px] text-muted-foreground">Official IRD format</span>
            </div>
          </DropdownMenuItem>
        )}

        {extraItems && extraItems.length > 0 && (
          <>
            {(onExportExcel || onExportCsv || onExportPdf) && <DropdownMenuSeparator />}
            {extraItems.map((item) => (
              <DropdownMenuItem
                key={item.key}
                onClick={item.onClick}
                disabled={item.disabled}
                className="flex items-center gap-2 py-2 cursor-pointer"
              >
                {item.icon ?? <FileDown className="size-4 text-primary" />}
                <div className="flex flex-col">
                  <span className="font-medium">{item.label}</span>
                  {item.description && (
                    <span className="text-[10px] text-muted-foreground">{item.description}</span>
                  )}
                </div>
              </DropdownMenuItem>
            ))}
          </>
        )}

        {(onExportExcel || onExportCsv || onExportPdf || (extraItems && extraItems.length > 0)) && (onPrint || onCopyData) && (
          <DropdownMenuSeparator />
        )}

        {onPrint && (
          <DropdownMenuItem
            onClick={onPrint}
            className="flex items-center gap-2 py-2 cursor-pointer"
          >
            <Printer className="size-4 text-foreground/70" />
            <div className="flex flex-col">
              <span className="font-medium">Print Report</span>
              <span className="text-[10px] text-muted-foreground">Printer or Save as PDF</span>
            </div>
          </DropdownMenuItem>
        )}

        {onCopyData && (
          <DropdownMenuItem
            onClick={onCopyData}
            className="flex items-center gap-2 py-2 cursor-pointer"
          >
            <Copy className="size-4 text-foreground/70" />
            <div className="flex flex-col">
              <span className="font-medium">Copy JSON</span>
              <span className="text-[10px] text-muted-foreground">Copy raw data to clipboard</span>
            </div>
          </DropdownMenuItem>
        )}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

