"use client";

import * as React from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Loader2 } from "lucide-react";
import { readActiveFiscalSelection } from "@/config/company-context";
import { useAppSelector } from "@/store/hooks";

function BooksSettingsRedirectContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const activeCompanyId = useAppSelector((state) => state.auth.activeCompanyId);

  const queryCompanyId = Number(searchParams?.get("companyId")) || null;
  const selection = readActiveFiscalSelection();
  const targetCompanyId = queryCompanyId || activeCompanyId || selection?.companyId || null;

  const destination = targetCompanyId
    ? `/companies/${targetCompanyId}/settings?tab=books`
    : "/companies";

  React.useEffect(() => {
    router.replace(destination);
  }, [router, destination]);

  return (
    <div className="flex min-h-[60vh] flex-col items-center justify-center gap-3 p-6 text-center">
      <Loader2 className="size-7 animate-spin text-primary" />
      <div className="space-y-1">
        <p className="text-sm font-medium text-foreground">Redirecting to Company Settings…</p>
        <p className="text-xs text-muted-foreground">
          Books &amp; Lock Dates are now managed per company under Company Settings.
        </p>
      </div>
      <Link href={destination} className="text-xs font-medium text-primary underline">
        Continue if not redirected automatically
      </Link>
    </div>
  );
}

export default function BooksSettingsRedirectPage() {
  return (
    <React.Suspense
      fallback={
        <div className="flex min-h-[60vh] items-center justify-center p-6">
          <Loader2 className="size-7 animate-spin text-primary" />
        </div>
      }
    >
      <BooksSettingsRedirectContent />
    </React.Suspense>
  );
}
