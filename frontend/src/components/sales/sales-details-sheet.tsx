"use client";

import * as React from "react";
import { XCircle } from "lucide-react";
import {
  Sheet,
  SheetContent,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export interface DetailField {
  label: string;
  value: React.ReactNode;
  /** Render full-width (spans across) for long values like notes, address, terms. */
  full?: boolean;
}

export interface DetailLine {
  key: string;
  cells: React.ReactNode[];
}

export interface SalesDetailsSheetProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  subtitle?: string;
  badge?: React.ReactNode;
  fields: DetailField[];
  lines?: {
    headers: string[];
    rows: DetailLine[];
    footer?: React.ReactNode;
  };
  actions?: React.ReactNode;
}

/**
 * Mobile-responsive details sheet shared across sales modules.
 * Pinned header with always-visible close button, scrollable body, sticky tabs,
 * clean key-value summary rows, and a compact pinned action footer.
 */
export function SalesDetailsSheet({
  open,
  onOpenChange,
  title,
  subtitle,
  badge,
  fields,
  lines,
  actions,
}: SalesDetailsSheetProps) {
  const hasLines = Boolean(lines && lines.rows.length > 0);
  const regularFields = fields.filter((f) => !f.full);
  const fullFields = fields.filter((f) => f.full);

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent
        showCloseButton={false}
        className="flex w-full flex-col overflow-hidden sm:max-w-xl max-h-[90dvh]"
      >
        {/* Pinned Header */}
        <div className="shrink-0 sticky top-0 z-30 border-b border-border bg-background px-4 py-3 sm:px-6 sm:py-4">
          <div className="flex items-center justify-between gap-2 pr-4">
            <div className="min-w-0 flex-1 items-center gap-2 pr-4 text-left">
              <SheetTitle className="truncate text-base font-semibold sm:text-lg leading-none">
                {title}
              </SheetTitle>
              {subtitle ? (
                <SheetDescription className="mt-0.5 truncate text-xs sm:text-sm">
                  {subtitle}
                </SheetDescription>
              ) : null}
              {badge ? (
                <div className="mt-1 flex items-center gap-1">
                  {badge}
                </div>
              ) : null}
            </div>
            <Button
              type="button"
              variant="ghost"
              size="icon"
              className="h-9 w-9 shrink-0 rounded-md border border-input flex items-center justify-center hover:bg-muted text-muted-foreground hover:text-foreground"
              onClick={() => onOpenChange(false)}
              aria-label="Close"
            >
              <XCircle className="size-4" />
            </Button>
          </div>
        </div>

        {/* Scrollable Body */}
        <div className="flex-1 min-h-0 overflow-y-auto overflow-x-hidden px-4 py-3 sm:px-6 sm:py-4 space-y-3">
          {hasLines ? (
            <Tabs defaultValue="summary" className="w-full">
              <TabsList
                className="sticky top-0 z-20 grid w-full grid-cols-2 mb-2 bg-background pb-1 border-b border-border/50"
              >
                <TabsTrigger value="summary">Summary</TabsTrigger>
                <TabsTrigger value="lines">
                  Items ({lines?.rows.length ?? 0})
                </TabsTrigger>
              </TabsList>

              <TabsContent value="summary" className="space-y-3 pt-1">
                <div className="divide-y divide-border/60 rounded-lg border bg-card p-3 sm:p-4">
                  {regularFields.map((f, i) => (
                    <div
                      key={i}
                      className="flex items-start justify-between gap-3 py-2 text-sm border-b last:border-b-0"
                    >
                      <span className="shrink-0 text-muted-foreground min-w-0 truncate">
                        {f.label}
                      </span>
                      <span className="text-right font-medium text-foreground tabular-nums min-w-0 break-words">
                        {f.value ?? "—"}
                      </span>
                    </div>
                  ))}
                </div>

                {fullFields.map((f, i) => (
                  <div key={i} className="space-y-1.5">
                    <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                      {f.label}
                    </span>
                    <div className="rounded-lg border bg-muted/30 p-3 text-xs leading-relaxed text-foreground whitespace-pre-wrap break-words">
                      {f.value ?? "—"}
                    </div>
                  </div>
                ))}
              </TabsContent>

              <TabsContent value="lines" className="space-y-3 pt-1">
                <div className="overflow-x-auto rounded-lg border border-border bg-card">
                  <Table>
                    <TableHeader className="bg-muted/50">
                      <TableRow>
                        {lines?.headers.map((h, i) => (
                          <TableHead
                            key={i}
                            className={cn(
                              "text-xs font-semibold uppercase tracking-wider text-muted-foreground py-2.5 px-3",
                              i > 1 && "text-right"
                            )}
                          >
                            {h}
                          </TableHead>
                        ))}
                      </TableRow>
                    </TableHeader>
                    <TableBody>
                      {lines?.rows.map((row) => (
                        <TableRow key={row.key} className="hover:bg-muted/30">
                          {row.cells.map((cell, i) => (
                            <TableCell
                              key={i}
                              className={cn(
                                "py-2.5 px-3 text-xs sm:text-sm",
                                i > 1 && "text-right tabular-nums",
                                i === 0 && "font-medium text-foreground"
                              )}
                            >
                              {cell}
                            </TableCell>
                          ))}
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </div>

                {lines?.footer ? (
                  <div className="rounded-lg border bg-muted/20 p-3 text-xs font-medium text-foreground sm:text-sm">
                    {lines.footer}
                  </div>
                ) : null}
              </TabsContent>
            </Tabs>
          ) : (
            <div className="space-y-4">
              <div className="divide-y divide-border/60 rounded-lg border bg-card p-3 sm:p-4">
                {regularFields.map((f, i) => (
                  <div
                    key={i}
                    className="flex items-start justify-between gap-3 py-2 text-sm border-b last:border-b-0"
                  >
                    <span className="shrink-0 text-muted-foreground min-w-0 truncate">
                      {f.label}
                    </span>
                    <span className="text-right font-medium text-foreground tabular-nums min-w-0 break-words">
                      {f.value ?? "—"}
                    </span>
                  </div>
                ))}
              </div>

              {fullFields.map((f, i) => (
                <div key={i} className="space-y-1.5">
                  <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                    {f.label}
                  </span>
                  <div className="rounded-lg border bg-muted/30 p-3 text-xs leading-relaxed text-foreground whitespace-pre-wrap break-words">
                    {f.value ?? "—"}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Pinned Footer */}
        {actions ? (
          <div className="shrink-0 sticky bottom-0 z-30 border-t border-border bg-background px-4 py-3 sm:px-6">
            <div className="grid grid-cols-2 gap-2 sm:flex sm:flex-wrap sm:items-center sm:justify-end">
              {actions}
            </div>
          </div>
        ) : null}
      </SheetContent>
    </Sheet>
  );
}
