"use client";

import * as React from "react";
import type { BusinessType } from "@/services/company.service";

/**
 * localStorage key under which the active company + fiscal year selection is
 * persisted so it survives page reloads and is restored by the app shell.
 */
export const ACTIVE_FISCAL_SELECTION_STORAGE_KEY = "erpai.activeFiscalSelection";
export const ACTIVE_FISCAL_SELECTION_CHANGED_EVENT = "erpai:activeFiscalSelectionChanged";

/** Notify same-tab listeners when `ACTIVE_FISCAL_SELECTION_STORAGE_KEY` changes. */
export function dispatchActiveFiscalSelectionChanged(): void {
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent(ACTIVE_FISCAL_SELECTION_CHANGED_EVENT));
  }
}

/** Clear the persisted company + fiscal year selection and notify same-tab listeners. */
export function clearActiveFiscalSelection(): void {
  if (typeof window !== "undefined") {
    window.localStorage.removeItem(ACTIVE_FISCAL_SELECTION_STORAGE_KEY);
    dispatchActiveFiscalSelectionChanged();
  }
}

export interface ActiveFiscalSelection {
  companyId: number;
  fiscalYearId: number;
  companyName: string;
  fiscalYearName: string;
  businessType: BusinessType | null;
  enabledModules?: string[];
  vatRegistered?: boolean | null;
}

export function readActiveFiscalSelection(): ActiveFiscalSelection | null {
  if (typeof window === "undefined") return null;
  try {
    const raw = window.localStorage.getItem(ACTIVE_FISCAL_SELECTION_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<ActiveFiscalSelection>;
    if (!parsed || typeof parsed !== "object" || !parsed.companyId || !parsed.fiscalYearId) {
      return null;
    }
    return {
      companyId: parsed.companyId,
      fiscalYearId: parsed.fiscalYearId,
      companyName: parsed.companyName ?? "Selected company",
      fiscalYearName: parsed.fiscalYearName ?? "Active fiscal year",
      businessType: parsed.businessType ?? null,
      enabledModules: parsed.enabledModules,
      vatRegistered: parsed.vatRegistered,
    };
  } catch {
    return null;
  }
}

/**
 * Shape of the active company selection carried by the app shell header.
 *
 * The selected company is chosen by the user in the header/sidebar and is
 * the implicit context for all company-scoped operations (e.g. creating or
 * updating categories) instead of requiring a per-form company dropdown.
 */
export interface CompanyContextValue {
  /** The currently selected company id, or null while loading/none selected. */
  company: {
    id: number;
    name: string;
    businessType: BusinessType | null;
    vatRegistered?: boolean | null;
  } | null;
  /** The currently selected fiscal year metadata, or null while loading/none selected. */
  fiscalYear: {
    id: number;
    name: string;
    locked: boolean;
    active: boolean;
  } | null;
}

const CompanyContext = React.createContext<CompanyContextValue | null>(null);

/**
 * Provides the currently selected company and fiscal year to descendant components.
 *
 * Must be mounted inside `AppLayout` so that every page rendered within the
 * app shell has access to the header-selected company and fiscal year.
 */
export function CompanyProvider({
  company,
  fiscalYear = null,
  children,
}: {
  company: CompanyContextValue["company"];
  fiscalYear?: CompanyContextValue["fiscalYear"];
  children: React.ReactNode;
}) {
  const value = React.useMemo<CompanyContextValue>(
    () => ({ company, fiscalYear }),
    [company, fiscalYear]
  );

  return (
    <CompanyContext.Provider value={value}>{children}</CompanyContext.Provider>
  );
}

/**
 * Reads the currently selected company from the app shell header.
 *
 * @throws {Error} if used outside of a `CompanyProvider`.
 */
export function useCompanyContext(): CompanyContextValue {
  const ctx = React.useContext(CompanyContext);
  if (!ctx) {
    throw new Error("useCompanyContext must be used within a <CompanyProvider>");
  }
  return ctx;
}

/** Convenience accessor for the selected company id (or null). */
export function useSelectedCompany() {
  return useCompanyContext().company;
}

/** Convenience accessor for the selected fiscal year (or null). */
export function useSelectedFiscalYear() {
  return useCompanyContext().fiscalYear;
}
