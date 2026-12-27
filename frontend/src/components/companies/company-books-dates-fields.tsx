"use client";

import * as React from "react";
import { Info, Lock, X } from "lucide-react";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { formatBsLong, safeAdToBsISO } from "@/lib/nepali-date";

interface CompanyBooksDatesFieldsProps {
  booksStartDate: string;
  booksLockDate: string;
  onBooksStartDateChange: (value: string) => void;
  onBooksLockDateChange: (value: string) => void;
  lockDateReadOnly?: boolean;
}

export function CompanyBooksDatesFields({
  booksStartDate,
  booksLockDate,
  onBooksStartDateChange,
  onBooksLockDateChange,
  lockDateReadOnly = false,
}: CompanyBooksDatesFieldsProps) {
  const startBs = safeAdToBsISO(booksStartDate);
  const lockBs = safeAdToBsISO(booksLockDate);

  return (
    <div className="space-y-4 rounded-lg border bg-muted/20 p-4">
      <div className="space-y-1">
        <h4 className="text-sm font-semibold flex items-center gap-2">
          <Lock className="size-4 text-primary" />
          Books &amp; Accounting Date Controls (Nepal IRD)
        </h4>
        <p className="text-xs text-muted-foreground">
          Enforce chronological billing compliance. Sales invoices cannot be dated before Books Start Date or on/before Books Lock Date.
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        <div className="space-y-1.5">
          <Label htmlFor="booksStartDate">Books Start Date (AD, Optional)</Label>
          <div className="flex items-center gap-1.5">
            <Input
              id="booksStartDate"
              type="date"
              value={booksStartDate}
              onChange={(e) => onBooksStartDateChange(e.target.value)}
              className="h-10 text-base sm:text-sm"
            />
            {booksStartDate && (
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="h-10 w-10 shrink-0"
                title="Clear Books Start Date"
                onClick={() => onBooksStartDateChange("")}
              >
                <X className="size-4" />
              </Button>
            )}
          </div>
          <p className="text-[11px] text-muted-foreground">
            {startBs ? `Bikram Sambat: ${formatBsLong(booksStartDate)} (${startBs})` : "No opening boundary set."}
          </p>
        </div>

        <div className="space-y-1.5">
          <Label htmlFor="booksLockDate">Books Lock Date (AD, Optional)</Label>
          <div className="flex items-center gap-1.5">
            <Input
              id="booksLockDate"
              type="date"
              value={booksLockDate}
              disabled={lockDateReadOnly}
              min={booksStartDate || undefined}
              onChange={(e) => onBooksLockDateChange(e.target.value)}
              className="h-10 text-base sm:text-sm"
            />
            {booksLockDate && !lockDateReadOnly && (
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="h-10 w-10 shrink-0"
                title="Clear Books Lock Date"
                onClick={() => onBooksLockDateChange("")}
              >
                <X className="size-4" />
              </Button>
            )}
          </div>
          <p className="text-[11px] text-muted-foreground">
            {lockBs
              ? `Bikram Sambat: ${formatBsLong(booksLockDate)} (${lockBs}) — invoices must be strictly after this date.`
              : "No lock date set. Only authorized admins can modify this date."}
          </p>
        </div>
      </div>

      <div className="rounded-md border border-blue-500/20 bg-blue-500/10 p-3 text-xs text-blue-900 dark:text-blue-200 flex items-start gap-2">
        <Info className="size-4 shrink-0 mt-0.5" />
        <span>
          Only authorized administrators (<code className="font-mono">ADMIN</code>, <code className="font-mono">OWNER</code>, <code className="font-mono">TENANT_ADMIN</code>, <code className="font-mono">SUPER_ADMIN</code>) may modify Books Lock Date.
        </span>
      </div>
    </div>
  );
}
