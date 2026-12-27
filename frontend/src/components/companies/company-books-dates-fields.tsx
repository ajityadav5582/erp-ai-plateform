"use client";

import * as React from "react";
import { CalendarClock, Info, Loader2, Lock, Save, ShieldAlert, X } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { useIsAdmin } from "@/hooks/use-permission";
import { formatBsLong, safeAdToBsISO } from "@/lib/nepali-date";

interface CompanyBooksDatesFieldsProps {
  booksStartDate: string;
  booksLockDate: string;
  onBooksStartDateChange: (value: string) => void;
  onBooksLockDateChange: (value: string) => void;
  clearBooksStartDate?: boolean;
  clearBooksLockDate?: boolean;
  onClearBooksStartDateChange?: (clear: boolean) => void;
  onClearBooksLockDateChange?: (clear: boolean) => void;
  lockDateReadOnly?: boolean;
  onSave?: () => void;
  onCancel?: () => void;
  isSaving?: boolean;
}

export function CompanyBooksDatesFields({
  booksStartDate,
  booksLockDate,
  onBooksStartDateChange,
  onBooksLockDateChange,
  clearBooksStartDate = false,
  clearBooksLockDate = false,
  onClearBooksStartDateChange,
  onClearBooksLockDateChange,
  lockDateReadOnly,
  onSave,
  onCancel,
  isSaving = false,
}: CompanyBooksDatesFieldsProps) {
  const isAdmin = useIsAdmin();
  const effectiveLockReadOnly = lockDateReadOnly ?? !isAdmin;

  const startBs = safeAdToBsISO(booksStartDate);
  const lockBs = safeAdToBsISO(booksLockDate);

  const handleStartDateInput = (value: string) => {
    onBooksStartDateChange(value);
    onClearBooksStartDateChange?.(value === "");
  };

  const handleLockDateInput = (value: string) => {
    onBooksLockDateChange(value);
    onClearBooksLockDateChange?.(value === "");
  };

  const handleClearStartDate = () => {
    onBooksStartDateChange("");
    onClearBooksStartDateChange?.(true);
  };

  const handleClearLockDate = () => {
    onBooksLockDateChange("");
    onClearBooksLockDateChange?.(true);
  };

  return (
    <div className="space-y-5">
      <div className="space-y-4 rounded-xl border bg-muted/20 p-4 sm:p-5">
        <div className="space-y-1">
          <h4 className="text-sm font-semibold flex items-center gap-2">
            <Lock className="size-4 text-primary shrink-0" />
            <span>Books &amp; Accounting Date Controls (Nepal IRD)</span>
          </h4>
          <p className="text-xs text-muted-foreground leading-relaxed">
            Set optional billing date guardrails for this company. Sales invoices cannot be dated before Books Start Date or on or before Books Lock Date.
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {/* Books Start Date */}
          <div className="space-y-2 rounded-lg border bg-card p-3.5 sm:p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <Label htmlFor="booksStartDate" className="text-sm font-semibold">
                Books Start Date (AD)
              </Label>
              {booksStartDate ? (
                <Badge
                  variant="secondary"
                  className="max-w-full truncate text-[11px] font-medium bg-emerald-500/10 text-emerald-700 dark:text-emerald-300 border-emerald-500/20"
                >
                  From {booksStartDate}
                  {startBs ? ` (BS ${startBs})` : ""}
                </Badge>
              ) : clearBooksStartDate ? (
                <Badge variant="outline" className="text-[11px] text-amber-700 dark:text-amber-300 border-amber-500/30">
                  Will clear on save
                </Badge>
              ) : (
                <Badge variant="outline" className="text-[11px] text-muted-foreground">
                  No start date set
                </Badge>
              )}
            </div>

            <div className="flex items-center gap-2">
              <Input
                id="booksStartDate"
                type="date"
                value={booksStartDate}
                onChange={(e) => handleStartDateInput(e.target.value)}
                className="h-11 min-h-[44px] flex-1 text-base sm:text-sm"
              />
              {booksStartDate && (
                <Button
                  type="button"
                  variant="outline"
                  onClick={handleClearStartDate}
                  className="h-11 min-h-[44px] shrink-0 px-3 text-xs font-medium"
                  aria-label="Clear Books Start Date"
                >
                  <X className="size-4 mr-1" />
                  Clear
                </Button>
              )}
            </div>

            <div className="space-y-1 text-xs">
              <p className="font-medium text-foreground/90 flex items-center gap-1.5">
                <CalendarClock className="size-3.5 text-muted-foreground shrink-0" />
                <span>
                  {startBs
                    ? `BS: ${formatBsLong(booksStartDate)} (${startBs})`
                    : "Bikram Sambat preview appears once an AD date is selected."}
                </span>
              </p>
              <p className="text-[11px] text-muted-foreground leading-relaxed">
                Blocks creating or issuing invoices dated before your opening books cut-off date.
              </p>
            </div>
          </div>

          {/* Books Lock Date */}
          <div className="space-y-2 rounded-lg border bg-card p-3.5 sm:p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <Label htmlFor="booksLockDate" className="text-sm font-semibold">
                Books Lock Date (AD)
              </Label>
              {booksLockDate ? (
                <Badge
                  variant="secondary"
                  className="max-w-full truncate text-[11px] font-medium bg-amber-500/15 text-amber-800 dark:text-amber-300 border-amber-500/25"
                >
                  Locked through {booksLockDate}
                  {lockBs ? ` (BS ${lockBs})` : ""}
                </Badge>
              ) : clearBooksLockDate ? (
                <Badge variant="outline" className="text-[11px] text-amber-700 dark:text-amber-300 border-amber-500/30">
                  Will clear on save
                </Badge>
              ) : (
                <Badge variant="outline" className="text-[11px] text-muted-foreground">
                  No lock date set
                </Badge>
              )}
            </div>

            <div className="flex items-center gap-2">
              <Input
                id="booksLockDate"
                type="date"
                value={booksLockDate}
                disabled={effectiveLockReadOnly}
                min={booksStartDate || undefined}
                onChange={(e) => handleLockDateInput(e.target.value)}
                className="h-11 min-h-[44px] flex-1 text-base sm:text-sm"
              />
              {booksLockDate && !effectiveLockReadOnly && (
                <Button
                  type="button"
                  variant="outline"
                  onClick={handleClearLockDate}
                  className="h-11 min-h-[44px] shrink-0 px-3 text-xs font-medium"
                  aria-label="Clear Books Lock Date"
                >
                  <X className="size-4 mr-1" />
                  Clear
                </Button>
              )}
            </div>

            <div className="space-y-1 text-xs">
              <p className="font-medium text-foreground/90 flex items-center gap-1.5">
                <CalendarClock className="size-3.5 text-muted-foreground shrink-0" />
                <span>
                  {lockBs
                    ? `BS: ${formatBsLong(booksLockDate)} (${lockBs})`
                    : "Bikram Sambat preview appears once an AD date is selected."}
                </span>
              </p>
              <p className="text-[11px] text-muted-foreground leading-relaxed">
                Closes finalized tax/audit periods — new or draft invoices must be dated strictly after this date.
              </p>
            </div>
          </div>
        </div>

        {effectiveLockReadOnly ? (
          <div className="rounded-lg border border-amber-500/25 bg-amber-500/10 p-3 text-xs text-amber-900 dark:text-amber-200 flex items-start gap-2.5">
            <ShieldAlert className="size-4 shrink-0 mt-0.5" />
            <div className="space-y-0.5">
              <p className="font-semibold">Books Lock Date is read-only for your account</p>
              <p>
                Only administrators (<code className="font-mono">ADMIN</code>, <code className="font-mono">OWNER</code>, <code className="font-mono">TENANT_ADMIN</code>, or <code className="font-mono">SUPER_ADMIN</code>) can change or clear the Books Lock Date.
              </p>
            </div>
          </div>
        ) : (
          <div className="rounded-lg border border-blue-500/20 bg-blue-500/10 p-3 text-xs text-blue-900 dark:text-blue-200 flex items-start gap-2.5">
            <Info className="size-4 shrink-0 mt-0.5" />
            <span>
              Books Lock Date changes are restricted to administrators (<code className="font-mono">ADMIN</code>, <code className="font-mono">OWNER</code>, <code className="font-mono">TENANT_ADMIN</code>, <code className="font-mono">SUPER_ADMIN</code>) and apply immediately to draft creation and invoice issuance for this company.
            </span>
          </div>
        )}
      </div>

      {(onSave || onCancel) && (
        <div className="sticky bottom-0 z-30 -mx-4 sm:mx-0 bg-background/95 backdrop-blur border-t p-3 md:static md:border-0 md:bg-transparent md:p-0 flex flex-col-reverse sm:flex-row sm:justify-end gap-2">
          {onCancel && (
            <Button
              type="button"
              variant="outline"
              onClick={onCancel}
              className="h-11 min-h-[44px] w-full sm:w-auto sm:min-w-24"
            >
              Cancel
            </Button>
          )}
          {onSave && (
            <Button
              type="button"
              onClick={onSave}
              disabled={isSaving}
              className="h-11 min-h-[44px] w-full sm:w-auto sm:min-w-36"
            >
              {isSaving ? (
                <>
                  <Loader2 className="size-4 mr-1.5 animate-spin" />
                  Saving…
                </>
              ) : (
                <>
                  <Save className="size-4 mr-1.5" />
                  Save Changes
                </>
              )}
            </Button>
          )}
        </div>
      )}
    </div>
  );
}
