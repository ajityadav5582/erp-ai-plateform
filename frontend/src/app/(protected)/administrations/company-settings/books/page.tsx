"use client";

import * as React from "react";
import { useSearchParams } from "next/navigation";
import { Loader2, Save, ShieldCheck } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { CompanyBooksDatesFields } from "@/components/companies/company-books-dates-fields";
import { readActiveFiscalSelection } from "@/services/business-context";
import { useGetCompanyQuery, useUpdateCompanyMutation } from "@/services/company.service";
import { getApiErrorMessage } from "@/services/error-handler";

export default function BooksSettingsPage() {
  const searchParams = useSearchParams();
  const queryCompanyId = Number(searchParams?.get("companyId")) || null;
  const selection = readActiveFiscalSelection();
  const companyId = queryCompanyId || selection?.companyId || 0;

  const { data: company, isLoading } = useGetCompanyQuery(companyId, { skip: !companyId });
  const [updateCompany, { isLoading: isSaving }] = useUpdateCompanyMutation();

  const [booksStartDate, setBooksStartDate] = React.useState("");
  const [booksLockDate, setBooksLockDate] = React.useState("");
  const [error, setError] = React.useState<string | null>(null);

  React.useEffect(() => {
    if (company) {
      setBooksStartDate(company.booksStartDate ?? "");
      setBooksLockDate(company.booksLockDate ?? "");
    }
  }, [company]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!companyId) return;

    if (booksStartDate && booksLockDate && booksLockDate < booksStartDate) {
      const msg = `Books Lock Date (${booksLockDate}) cannot be earlier than Books Start Date (${booksStartDate}).`;
      setError(msg);
      toast.error(msg);
      return;
    }

    try {
      await updateCompany({
        id: companyId,
        data: {
          booksStartDate: booksStartDate || undefined,
          booksLockDate: booksLockDate || undefined,
          clearBooksStartDate: !booksStartDate && Boolean(company?.booksStartDate),
          clearBooksLockDate: !booksLockDate && Boolean(company?.booksLockDate),
        },
      }).unwrap();
      toast.success("Books start and lock dates updated successfully.");
    } catch (err) {
      const msg = getApiErrorMessage(err, "Failed to update books date settings");
      setError(msg);
      toast.error("Cannot save books date settings", { description: msg });
    }
  };

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-12">
        <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
      </div>
    );
  }

  return (
    <div className="container mx-auto max-w-4xl p-4 sm:p-6 space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight flex items-center gap-2">
          <ShieldCheck className="size-6 text-primary" />
          Company Settings — Books &amp; Lock Dates
        </h1>
        <p className="text-muted-foreground text-sm">
          Configure accounting books start and lock boundaries for {company?.companyName || selection?.companyName || "Active Company"}.
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Accounting Period &amp; Billing Boundaries</CardTitle>
          <CardDescription>
            Nepal IRD chronological billing enforcement prevents backdating invoices prior to the Books Start Date or on/before the Books Lock Date.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={handleSave} className="space-y-4">
            <CompanyBooksDatesFields
              booksStartDate={booksStartDate}
              booksLockDate={booksLockDate}
              onBooksStartDateChange={setBooksStartDate}
              onBooksLockDateChange={setBooksLockDate}
            />

            {error && (
              <div className="rounded-md border border-destructive/30 bg-destructive/10 p-3 text-xs text-destructive">
                {error}
              </div>
            )}

            <div className="flex justify-end">
              <Button type="submit" disabled={isSaving || !companyId}>
                {isSaving ? <Loader2 className="mr-2 size-4 animate-spin" /> : <Save className="mr-2 size-4" />}
                Save Date Controls
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>
    </div>
  );
}
