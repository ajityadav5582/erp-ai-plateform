"use client";

import { useMemo } from "react";
import { useParams, useRouter } from "next/navigation";
import { ArrowLeft, Building2, CalendarDays, LayoutDashboard } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useGetCompaniesQuery } from "@/services/company.service";
import { CompanyFiscalYearsPanel } from "@/components/companies/company-fiscal-years-panel";

export default function CompanyFiscalYearsPage() {
  const router = useRouter();
  const params = useParams<{ companyId: string }>();
  const companyId = Number(params.companyId);
  const { data: companies = [] } = useGetCompaniesQuery();
  const company = useMemo(
    () => companies.find((item) => item.id === companyId),
    [companies, companyId]
  );

  return (
    <main className="min-h-screen bg-muted/30">
      <div className="mx-auto max-w-5xl px-4 py-8 sm:px-8 sm:py-12">
        {/* Navigation Breadcrumbs */}
        <div className="mb-6 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
          <Button
            variant="ghost"
            size="sm"
            className="h-8 -ml-2 text-xs gap-1.5"
            onClick={() => router.push(`/companies/${companyId}/settings?tab=fiscal`)}
          >
            <ArrowLeft className="size-3.5" />
            Back to Company Settings
          </Button>
          <span>/</span>
          <Button
            variant="ghost"
            size="sm"
            className="h-8 text-xs gap-1"
            onClick={() => router.push("/companies")}
          >
            <Building2 className="size-3.5" />
            All Companies
          </Button>
        </div>

        {/* Page Header */}
        <div className="mb-8 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div>
            <div className="mb-3 inline-flex items-center gap-2 rounded-full border bg-background px-3 py-1 text-xs font-medium text-muted-foreground">
              <CalendarDays className="size-3.5 text-primary" />
              Accounting Calendars & Periods
            </div>
            <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-foreground">
              Fiscal Years
            </h1>
            <p className="mt-1 text-sm text-muted-foreground">
              {company?.companyName ?? "Selected Company"} •{" "}
              {company?.fiscalYearType === "NEPALI_BS"
                ? "Bikram Sambat (BS) Calendar"
                : "Gregorian (AD) Calendar"}
            </p>
          </div>
          <Button
            className="gap-2 shrink-0 self-start sm:self-auto shadow-xs"
            onClick={() => window.location.assign("/")}
          >
            <LayoutDashboard className="size-4" />
            Go to Dashboard
          </Button>
        </div>

        {/* Unified Fiscal Years Management Panel */}
        <CompanyFiscalYearsPanel
          companyId={companyId}
          company={company}
          onActivated={() => window.location.assign("/")}
        />
      </div>
    </main>
  );
}
