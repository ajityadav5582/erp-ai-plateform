"use client";
/* eslint-disable @next/next/no-img-element -- Print document header requires native <img> for reliable browser printing and PDF export */

import * as React from "react";
import {
  useGetCompanyFiscalYearsQuery,
  useGetCurrentCompanyQuery,
  type Company,
} from "@/services/company.service";
import {
  useGetDistrictByIdQuery,
  useGetLocalLevelsByDistrictQuery,
} from "@/services/geography.service";
import { cn } from "@/lib/utils";

export function formatCompanyPrintAddress(options: {
  explicitAddress?: string | null;
  company?: Partial<Company> | null;
  municipalityName?: string | null;
  districtName?: string | null;
}): string {
  const { explicitAddress, company, municipalityName, districtName } = options;

  if (explicitAddress?.trim()) {
    return explicitAddress.trim();
  }
  if (!company) {
    return "";
  }

  const parts: string[] = [];
  if (company.address?.trim()) {
    parts.push(company.address.trim());
  } else {
    if (company.toleStreet?.trim()) {
      parts.push(company.toleStreet.trim());
    }
    if (company.wardNo?.trim()) {
      const ward = company.wardNo.trim();
      parts.push(ward.toLowerCase().startsWith("ward") ? ward : `Ward ${ward}`);
    }
  }

  const municipalityOrCity = municipalityName?.trim() || company.city?.trim() || "";
  if (municipalityOrCity) {
    if (!parts.join(", ").toLowerCase().includes(municipalityOrCity.toLowerCase())) {
      parts.push(municipalityOrCity);
    }
  }

  if (districtName?.trim()) {
    const district = districtName.trim();
    if (!parts.join(", ").toLowerCase().includes(district.toLowerCase())) {
      parts.push(district);
    }
  }

  return parts.join(", ");
}

export interface PrintDocumentHeaderProps {
  company?: Partial<Company> | null;
  companyName?: string | null;
  companyAddress?: string | null;
  municipalityName?: string | null;
  districtName?: string | null;
  panNumber?: string | null;
  vatNumber?: string | null;
  phone?: string | null;
  email?: string | null;
  documentTitle: string;
  documentSubtitle?: string | null;
  fiscalYear?: string | null;
  copyCount?: number;
  copyBadgeText?: string | null;
  variant?: "a4" | "thermal";
  primaryColor?: string | null;
  logoUrl?: string | null;
  className?: string;
}

export function PrintDocumentHeader({
  company,
  companyName,
  companyAddress,
  municipalityName,
  districtName,
  panNumber,
  vatNumber,
  phone,
  email,
  documentTitle,
  documentSubtitle,
  fiscalYear,
  copyCount,
  copyBadgeText,
  variant = "a4",
  primaryColor,
  logoUrl,
  className,
}: PrintDocumentHeaderProps) {
  const resolvedName =
    companyName?.trim() ||
    company?.legalName?.trim() ||
    company?.companyName?.trim() ||
    "";

  const resolvedAddress = formatCompanyPrintAddress({
    explicitAddress: companyAddress,
    company,
    municipalityName,
    districtName,
  });

  const resolvedPan =
    panNumber?.trim() ||
    company?.panNumber?.trim() ||
    vatNumber?.trim() ||
    company?.vatRegistrationNumber?.trim() ||
    "";

  const resolvedPhone = phone?.trim() || company?.phone?.trim() || "";
  const resolvedEmail = email?.trim() || company?.email?.trim() || "";

  const isReprint = (copyCount ?? 0) > 0;
  const resolvedBadge =
    copyBadgeText ??
    (copyCount !== undefined
      ? isReprint
        ? `प्रतिलिपि (Copy of Original - Print #${copyCount})`
        : "सक्कल (ORIGINAL)"
      : null);

  const accentColor =
    primaryColor && /^#[0-9A-Fa-f]{6}$/.test(primaryColor.trim())
      ? primaryColor.trim()
      : null;

  if (variant === "thermal") {
    return (
      <div
        className={cn("text-center space-y-0.5 pb-2 border-b border-dashed", className)}
        style={accentColor ? { borderColor: accentColor, borderTop: `2px solid ${accentColor}`, paddingTop: "4px" } : undefined}
      >
        {logoUrl && (
          <div className="flex justify-center pb-1">
            <img src={logoUrl} alt="Company logo" className="h-8 object-contain" />
          </div>
        )}
        {resolvedName && (
          <h2 className="text-sm font-bold uppercase tracking-wide">{resolvedName}</h2>
        )}
        {resolvedAddress && <p className="text-[10px] leading-tight">{resolvedAddress}</p>}
        {resolvedPan && (
          <p className="text-[10px] font-semibold font-mono">PAN/VAT: {resolvedPan}</p>
        )}
        {(resolvedPhone || resolvedEmail) && (
          <p className="text-[10px]">
            {[resolvedPhone ? `Tel: ${resolvedPhone}` : "", resolvedEmail]
              .filter(Boolean)
              .join(" · ")}
          </p>
        )}
        <p className="pt-1 text-[11px] font-bold uppercase">{documentTitle}</p>
        {documentSubtitle && <p className="text-[10px]">{documentSubtitle}</p>}
        {resolvedBadge && (
          <p className="text-[10px] font-bold uppercase tracking-wider">{resolvedBadge}</p>
        )}
      </div>
    );
  }

  return (
    <div
      className={cn("space-y-3", className)}
      style={accentColor ? { borderTop: `3px solid ${accentColor}`, paddingTop: "8px" } : undefined}
    >
      {(documentSubtitle || resolvedBadge || fiscalYear) && (
        <div
          className="flex flex-wrap items-center justify-between gap-2 text-xs pb-1 border-b"
          style={accentColor ? { borderColor: accentColor } : undefined}
        >
          <div className="flex flex-wrap items-center gap-2 text-muted-foreground">
            {documentSubtitle && (
              <span className="font-semibold uppercase tracking-wider">
                {documentSubtitle}
              </span>
            )}
            {fiscalYear && (
              <span className="font-medium text-foreground">
                {fiscalYear.startsWith("FY") ? fiscalYear : `FY: ${fiscalYear}`}
              </span>
            )}
          </div>
          {resolvedBadge && (
            <span
              className={cn(
                "shrink-0 whitespace-nowrap px-2 py-0.5 rounded font-bold uppercase text-[11px] border",
                isReprint
                  ? "bg-amber-100 text-amber-800 border-amber-300"
                  : "bg-emerald-100 text-emerald-800 border-emerald-300"
              )}
            >
              {resolvedBadge}
            </span>
          )}
        </div>
      )}

      <div className="text-center space-y-0.5 pt-1">
        {logoUrl && (
          <div className="flex justify-center pb-1">
            <img src={logoUrl} alt="Company logo" className="h-12 object-contain" />
          </div>
        )}
        {resolvedName && (
          <h1 className="text-lg sm:text-xl font-bold uppercase tracking-tight">
            {resolvedName}
          </h1>
        )}
        {resolvedAddress && (
          <p className="text-xs text-muted-foreground">{resolvedAddress}</p>
        )}
        {resolvedPan && (
          <p className="text-xs font-semibold">
            PAN / VAT No:{" "}
            <span className="font-mono text-sm tracking-wider">{resolvedPan}</span>
          </p>
        )}
        {(resolvedPhone || resolvedEmail) && (
          <p className="text-[11px] text-muted-foreground">
            {[resolvedPhone ? `Phone: ${resolvedPhone}` : "", resolvedEmail ? `Email: ${resolvedEmail}` : ""]
              .filter(Boolean)
              .join(" · ")}
          </p>
        )}
        <div className="pt-2">
          <span
            className="inline-block px-4 py-1 border-2 border-foreground font-bold text-sm tracking-widest uppercase"
            style={accentColor ? { borderColor: accentColor } : undefined}
          >
            {documentTitle}
          </span>
        </div>
      </div>
    </div>
  );
}

export function useActiveCompanyPrintContext(enabled = true) {
  const { data: company } = useGetCurrentCompanyQuery(undefined, { skip: !enabled });
  const companyId = company?.id;
  const districtId = company?.districtId ?? undefined;

  const { data: districtData } = useGetDistrictByIdQuery(districtId!, {
    skip: !enabled || !districtId,
  });
  const { data: localLevels = [] } = useGetLocalLevelsByDistrictQuery(districtId!, {
    skip: !enabled || !districtId,
  });
  const { data: fiscalYears = [] } = useGetCompanyFiscalYearsQuery(companyId!, {
    skip: !enabled || !companyId,
  });

  const municipalityName = React.useMemo(() => {
    if (!company) return null;
    return (
      localLevels.find(
        (l) =>
          l.id === company.localLevelId ||
          l.municipalityId === String(company.localLevelId ?? "")
      )?.name ??
      company.city ??
      null
    );
  }, [company, localLevels]);

  const fiscalYearName = React.useMemo(() => {
    const active = fiscalYears.find((fy) => fy.active) ?? fiscalYears[0];
    return active?.name ?? active?.code ?? null;
  }, [fiscalYears]);

  return {
    company: company ?? null,
    municipalityName,
    districtName: districtData?.districtName ?? null,
    fiscalYearName,
  };
}
