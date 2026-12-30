"use client";

import { Suspense, useEffect, useState, useMemo, useRef, useCallback } from "react";
import { useParams, usePathname, useRouter, useSearchParams } from "next/navigation";
import Link from "next/link";
import { skipToken } from "@reduxjs/toolkit/query";
import {
  Building2,
  MapPin,
  Phone,
  Globe,
  Receipt,
  Calendar,
  Utensils,
  ShieldCheck,
  ChevronLeft,
  Save,
  ExternalLink,
  CheckCircle2,
  Info,
  Loader2,
  CreditCard,
  LayoutDashboard,
  Landmark,
  Lock,
  Plus,
  Store,
  FileText,
  Stamp,
} from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
import { Switch } from "@/components/ui/switch";
import {
  ACTIVE_FISCAL_SELECTION_STORAGE_KEY,
  dispatchActiveFiscalSelectionChanged,
} from "@/config/company-context";
import { api } from "@/services/api";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  useGetCompanyQuery,
  useUpdateCompanyMutation,
  useLazyGetCompanyFiscalYearsQuery,
  useGetCompanyFiscalYearsQuery,
  BUSINESS_TYPE_GROUP_ORDER,
  BUSINESS_TYPE_OPTIONS,
  getBusinessTypeOption,
  type BusinessType,
  type CompanyType,
  type FiscalYearType,
  type StockValuationMethod,
} from "@/services/company.service";
import { useGetAccountsQuery } from "@/services/finance.service";
import {
  useGetProvincesQuery,
  useGetDistrictsByProvinceQuery,
  useGetLocalLevelsByDistrictQuery,
  type ProvinceListResponse,
  type DistrictListResponse,
  type LocalLevelListResponse,
} from "@/services/geography.service";
import { useIsAdmin } from "@/hooks/use-permission";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { setActiveCompanyContext } from "@/store/slices/auth.slice";
import PosRestaurantSettingsTab from "@/components/companies/pos-restaurant-settings-tab";
import { CompanyFiscalYearsPanel } from "@/components/companies/company-fiscal-years-panel";
import { CompanyBooksDatesFields } from "@/components/companies/company-books-dates-fields";
import { CompanyStampSignatureSettings } from "@/components/companies/company-stamp-signature-settings";
import { PaymentGatewaysManager } from "@/components/payments/payment-gateways-manager";

const VALID_SETTINGS_TABS = new Set([
  "profile",
  "address",
  "contact",
  "regional",
  "tax",
  "banking",
  "fiscal",
  "books",
  "pos",
  "invoice-design",
  "stamp-signature",
  "ird",
  "payments",
]);

const SAVEABLE_FORM_TABS = new Set([
  "profile",
  "address",
  "contact",
  "regional",
  "tax",
  "banking",
  "books",
]);

const COMPANY_TYPES: { value: CompanyType; label: string }[] = [
  { value: "PRIVATE_LIMITED", label: "Private Limited (Pvt. Ltd.)" },
  { value: "PUBLIC_LIMITED", label: "Public Limited" },
  { value: "SOLE_PROPRIETORSHIP", label: "Sole Proprietorship" },
  { value: "NGO_INGO", label: "NGO / INGO" },
  { value: "TRUST", label: "Trust" },
  { value: "COOPERATIVE", label: "Cooperative" },
  { value: "GOVERNMENT_ENTITY", label: "Government Entity" },
];

function CompanySettingsContent() {
  const params = useParams();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const router = useRouter();
  const dispatch = useAppDispatch();
  const isAdmin = useIsAdmin();
  const companyId = Number(params?.companyId);
  const tenantId = useAppSelector((s) => s.auth.tenantId);

  const requestedTab = searchParams?.get("tab") ?? "";
  const initialTab = VALID_SETTINGS_TABS.has(requestedTab) ? requestedTab : "profile";
  const [activeTab, setActiveTab] = useState(initialTab);
  const isNavigatingRef = useRef(false);

  useEffect(() => {
    if (isNavigatingRef.current) return;
    const next = searchParams?.get("tab") ?? "";
    const resolved = VALID_SETTINGS_TABS.has(next) ? next : "profile";
    setActiveTab(resolved);
  }, [searchParams]);

  const handleTabChange = useCallback(
    (nextTab: string) => {
      if (isNavigatingRef.current) return;
      if (!VALID_SETTINGS_TABS.has(nextTab)) return;
      setActiveTab(nextTab);
      const nextParams = new URLSearchParams(searchParams?.toString() ?? "");
      nextParams.set("tab", nextTab);
      const qs = nextParams.toString();
      router.replace(qs ? `${pathname}?${qs}` : pathname, { scroll: false });
    },
    [pathname, router, searchParams]
  );

  // Directly fetch target company strictly scoped by route companyId
  const { data: company, isLoading, error: companyLoadError } = useGetCompanyQuery(companyId, {
    skip: !companyId || isNaN(companyId),
  });

  const [updateCompany, { isLoading: isSaving }] = useUpdateCompanyMutation();
  const [fetchFiscalYears, { isLoading: isFetchingFiscalYears }] = useLazyGetCompanyFiscalYearsQuery();
  const { data: coaAccounts } = useGetAccountsQuery(
    { activeOnly: true },
    { skip: activeTab !== "banking" }
  );

  const companyBankAccounts = useMemo(() => {
    if (!coaAccounts || !Array.isArray(coaAccounts)) return [];
    return coaAccounts.filter((a) => {
      if (a.isBankAccount || a.classification === "BANK") return true;
      if (a.isBankOrCash && a.classification !== "CASH") return true;
      const code = a.code || "";
      if (code.startsWith("102") || code.startsWith("112")) return true;
      const lowerName = (a.name || "").toLowerCase();
      return lowerName.includes("bank") || lowerName.includes("बैंक");
    });
  }, [coaAccounts]);

  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [isSelecting, setIsSelecting] = useState(false);
  const [isCurrentlyActive, setIsCurrentlyActive] = useState(false);
  const mobileTabRefs = useRef<Record<string, HTMLButtonElement | null>>({});

  useEffect(() => {
    if (isNavigatingRef.current) return;
    const activeButton = mobileTabRefs.current[activeTab];
    if (activeButton) {
      activeButton.scrollIntoView({ behavior: "smooth", inline: "center", block: "nearest" });
    }
  }, [activeTab]);

  useEffect(() => {
    try {
      const stored = window.localStorage.getItem(ACTIVE_FISCAL_SELECTION_STORAGE_KEY);
      if (stored) {
        const parsed = JSON.parse(stored);
        setIsCurrentlyActive(parsed?.companyId === companyId);
      } else {
        setIsCurrentlyActive(false);
      }
    } catch {
      setIsCurrentlyActive(false);
    }
  }, [companyId]);

  const handleSelectAndProceed = async () => {
    if (!company || isNavigatingRef.current) return;
    setIsSelecting(true);
    let didNavigate = false;
    try {
      const years = await fetchFiscalYears(company.id).unwrap();
      const activeYear = years.find((y) => y.active) || years[0];
      if (activeYear) {
        isNavigatingRef.current = true;
        window.localStorage.setItem(
          ACTIVE_FISCAL_SELECTION_STORAGE_KEY,
          JSON.stringify({
            companyId: company.id,
            fiscalYearId: activeYear.id,
            companyName: company.companyName,
            fiscalYearName: activeYear.name,
            businessType: company.businessType ?? null,
            enabledModules: company.enabledModules,
            vatRegistered: company.vatRegistered,
          })
        );
        dispatch(
          setActiveCompanyContext({
            companyId: company.id,
            businessType: company.businessType ?? null,
          })
        );
        toast.success(`Active company set to ${company.companyName}. Proceeding to dashboard...`);
        didNavigate = true;
        window.location.assign("/");
        return;
      }
      toast.info("No active fiscal year found. Please configure or activate a fiscal year first.");
      handleTabChange("fiscal");
    } catch (err) {
      isNavigatingRef.current = false;
      toast.error(getApiErrorMessage(err, "Failed to load fiscal years"));
      router.push(`/companies/${company.id}/fiscal-years`);
    } finally {
      if (!didNavigate) {
        setIsSelecting(false);
      }
    }
  };

  // Form State
  const [companyName, setCompanyName] = useState("");
  const [legalName, setLegalName] = useState("");
  const [panNumber, setPanNumber] = useState("");
  const [companyType, setCompanyType] = useState<CompanyType | "">("");
  const [businessType, setBusinessType] = useState<BusinessType | "">("");
  const [fiscalYearType, setFiscalYearType] = useState<FiscalYearType | "">("");

  // Geography & Location
  const [provinceId, setProvinceId] = useState<number | null>(null);
  const [districtId, setDistrictId] = useState<number | null>(null);
  const [localLevelId, setLocalLevelId] = useState<number | null>(null);
  const [wardNo, setWardNo] = useState("");
  const [city, setCity] = useState("");
  const [toleStreet, setToleStreet] = useState("");
  const [address, setAddress] = useState("");

  // Contact
  const [phone, setPhone] = useState("");
  const [email, setEmail] = useState("");
  const [website, setWebsite] = useState("");

  // Tax & VAT + Books Dates
  const [vatRegistered, setVatRegistered] = useState(false);
  const [vatRegistrationNumber, setVatRegistrationNumber] = useState("");
  const [vatEffectiveFrom, setVatEffectiveFrom] = useState("");
  const [vatEffectiveTo, setVatEffectiveTo] = useState("");
  const [exciseEnabled, setExciseEnabled] = useState(false);
  const [exciseLicenseNo, setExciseLicenseNo] = useState("");
  const [booksStartDate, setBooksStartDate] = useState("");
  const [booksLockDate, setBooksLockDate] = useState("");
  const [clearBooksStartDate, setClearBooksStartDate] = useState(false);
  const [clearBooksLockDate, setClearBooksLockDate] = useState(false);
  const [stockValuationMethod, setStockValuationMethod] = useState<StockValuationMethod>("WEIGHTED_AVERAGE");

  const { data: companyFiscalYears = [] } = useGetCompanyFiscalYearsQuery(companyId, {
    skip: !Number.isFinite(companyId),
  });
  const activeFiscalYearId = useMemo(() => {
    const active = companyFiscalYears.find((y) => y.active) ?? companyFiscalYears[0];
    return active?.id ?? null;
  }, [companyFiscalYears]);
  const isStockValuationLocked = Boolean(
    company?.stockValuationLockedFyId &&
      activeFiscalYearId &&
      company.stockValuationLockedFyId === activeFiscalYearId
  );

  // Bank & Payment QR
  const [bankName, setBankName] = useState("");
  const [bankAccountName, setBankAccountName] = useState("");
  const [bankAccountNumber, setBankAccountNumber] = useState("");
  const [bankBranch, setBankBranch] = useState("");
  const [qrCodeUrl, setQrCodeUrl] = useState("");

  // Populate state when company data arrives
  useEffect(() => {
    if (company) {
      setCompanyName(company.companyName ?? "");
      setLegalName(company.legalName ?? "");
      setPanNumber(company.panNumber ?? "");
      setCompanyType(company.companyType ?? "");
      setBusinessType(company.businessType ?? "");
      setFiscalYearType(company.fiscalYearType ?? "");

      setProvinceId(company.provinceId != null ? Number(company.provinceId) : null);
      setDistrictId(company.districtId != null ? Number(company.districtId) : null);
      setLocalLevelId(company.localLevelId != null ? Number(company.localLevelId) : null);
      setWardNo(company.wardNo ?? "");
      setCity(company.city ?? "");
      setToleStreet(company.toleStreet ?? "");
      setAddress(company.address ?? "");

      setPhone(company.phone ?? "");
      setEmail(company.email ?? "");
      setWebsite(company.website ?? "");

      setVatRegistered(Boolean(company.vatRegistered));
      setVatRegistrationNumber(company.vatRegistrationNumber ?? "");
      setVatEffectiveFrom(company.vatEffectiveFrom ?? "");
      setVatEffectiveTo(company.vatEffectiveTo ?? "");
      setExciseEnabled(Boolean(company.exciseEnabled));
      setExciseLicenseNo(company.exciseLicenseNo ?? "");
      setBooksStartDate(company.booksStartDate ?? "");
      setBooksLockDate(company.booksLockDate ?? "");
      setClearBooksStartDate(false);
      setClearBooksLockDate(false);
      setStockValuationMethod((company.stockValuationMethod as StockValuationMethod) || "WEIGHTED_AVERAGE");

      setBankName(company.bankName ?? "");
      setBankAccountName(company.bankAccountName ?? "");
      setBankAccountNumber(company.bankAccountNumber ?? "");
      setBankBranch(company.bankBranch ?? "");
      setQrCodeUrl(company.qrCodeUrl ?? "");
    }
  }, [company]);

  // Cascading Geography Queries
  const { data: provinces = [], isLoading: provincesLoading } = useGetProvincesQuery();
  const { data: districts = [], isLoading: districtsLoading } = useGetDistrictsByProvinceQuery(
    provinceId ?? skipToken
  );
  const { data: localLevels = [], isLoading: localLevelsLoading } = useGetLocalLevelsByDistrictQuery(
    districtId ?? skipToken
  );

  const isRestaurantOrHospitality = useMemo(() => {
    return businessType === "RESTAURANT" || businessType === "CAFE" || businessType === "HOTEL";
  }, [businessType]);

  const navGroups = useMemo(() => {
    const groups: {
      label: string;
      items: { key: string; label: string; icon: React.ComponentType<{ className?: string }> }[];
    }[] = [
      {
        label: "GENERAL",
        items: [
          { key: "profile", label: "Company Profile", icon: Building2 },
          { key: "address", label: "Address & Geography", icon: MapPin },
          { key: "contact", label: "Contact Details", icon: Phone },
          { key: "regional", label: "Regional & Calendar", icon: Globe },
        ],
      },
      {
        label: "FINANCIAL & TAX",
        items: [
          { key: "tax", label: "Tax & VAT Registration", icon: Receipt },
          { key: "banking", label: "Bank Details & Payment QR", icon: CreditCard },
          { key: "fiscal", label: "Fiscal Years", icon: Calendar },
          { key: "books", label: "Books & Lock Dates", icon: Lock },
        ],
      },
    ];

    groups.push({
      label: "OPERATIONS",
      items: [
        {
          key: "pos",
          label: isRestaurantOrHospitality ? "POS & Restaurant Setting" : "POS Configuration",
          icon: isRestaurantOrHospitality ? Utensils : Store,
        },
        {
          key: "invoice-design",
          label: "Invoice Design",
          icon: FileText,
        },
        {
          key: "stamp-signature",
          label: "Stamp & Signature",
          icon: Stamp,
        },
      ],
    });

    groups.push({
      label: "INTEGRATIONS",
      items: [
        { key: "ird", label: "IRD / CBMS Billing", icon: ShieldCheck },
        { key: "payments", label: "Payment Gateways", icon: CreditCard },
      ],
    });

    return groups;
  }, [isRestaurantOrHospitality]);

  const handleSave = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    setErrorMessage(null);

    if (!companyName.trim()) {
      setErrorMessage("Company name is required.");
      toast.error("Company name is required.");
      return;
    }

    if (!city.trim()) {
      setErrorMessage("City / Town is required.");
      toast.error("City / Town is required.");
      return;
    }

    if (!phone.trim()) {
      setErrorMessage("Phone number is required.");
      toast.error("Phone number is required.");
      return;
    }

    if (!email.trim()) {
      setErrorMessage("Email address is required.");
      toast.error("Email address is required.");
      return;
    }

    if (panNumber.trim() && !/^\d{9}$/.test(panNumber.trim())) {
      setErrorMessage("Nepal PAN number must be exactly 9 numeric digits.");
      toast.error("Nepal PAN number must be exactly 9 numeric digits.");
      return;
    }

    if (booksStartDate && booksLockDate && booksLockDate < booksStartDate) {
      const msg = `Books Lock Date (${booksLockDate}) cannot be earlier than Books Start Date (${booksStartDate}).`;
      setErrorMessage(msg);
      toast.error(msg);
      return;
    }

    try {
      const updated = await updateCompany({
        id: companyId,
        data: {
          companyName: companyName.trim(),
          legalName: legalName.trim() || undefined,
          panNumber: panNumber.trim() || undefined,
          city: city.trim(),
          wardNo: wardNo.trim() || undefined,
          toleStreet: toleStreet.trim() || undefined,
          address: address.trim() || undefined,
          phone: phone.trim(),
          email: email.trim(),
          website: website.trim() || undefined,
          companyType: companyType ? (companyType as CompanyType) : undefined,
          businessType: businessType ? (businessType as BusinessType) : undefined,
          fiscalYearType: fiscalYearType ? (fiscalYearType as FiscalYearType) : undefined,
          provinceId: provinceId ?? undefined,
          districtId: districtId ?? undefined,
          localLevelId: localLevelId ?? undefined,
          vatRegistered,
          vatRegistrationNumber: vatRegistered && vatRegistrationNumber.trim() ? vatRegistrationNumber.trim() : undefined,
          vatEffectiveFrom: vatRegistered && vatEffectiveFrom ? vatEffectiveFrom : undefined,
          vatEffectiveTo: vatRegistered && vatEffectiveTo ? vatEffectiveTo : undefined,
          exciseEnabled,
          exciseLicenseNo: exciseEnabled && exciseLicenseNo.trim() ? exciseLicenseNo.trim() : undefined,
          booksStartDate: booksStartDate || undefined,
          booksLockDate: booksLockDate || undefined,
          clearBooksStartDate:
            clearBooksStartDate || (!booksStartDate && Boolean(company?.booksStartDate)),
          clearBooksLockDate:
            clearBooksLockDate || (!booksLockDate && Boolean(company?.booksLockDate)),
          stockValuationMethod: !isStockValuationLocked ? stockValuationMethod : undefined,
          bankName: bankName.trim() || undefined,
          bankAccountName: bankAccountName.trim() || undefined,
          bankAccountNumber: bankAccountNumber.trim() || undefined,
          bankBranch: bankBranch.trim() || undefined,
          qrCodeUrl: qrCodeUrl.trim() || undefined,
        },
      }).unwrap();

      try {
        const stored = window.localStorage.getItem(ACTIVE_FISCAL_SELECTION_STORAGE_KEY);
        if (stored) {
          const parsed = JSON.parse(stored);
          if (parsed?.companyId === companyId) {
            window.localStorage.setItem(
              ACTIVE_FISCAL_SELECTION_STORAGE_KEY,
              JSON.stringify({
                ...parsed,
                companyName: updated.companyName,
                businessType: updated.businessType ?? null,
                enabledModules: updated.enabledModules ?? parsed.enabledModules,
                vatRegistered: updated.vatRegistered ?? parsed.vatRegistered,
              })
            );
            dispatch(
              setActiveCompanyContext({
                companyId,
                businessType: updated.businessType ?? null,
              })
            );
            dispatch(api.util.resetApiState());
            dispatchActiveFiscalSelectionChanged();
          }
        }
      } catch {
        // Ignore storage sync failure
      }

      setClearBooksStartDate(false);
      setClearBooksLockDate(false);
      toast.success("Company settings updated successfully!");
    } catch (cause) {
      const msg = getApiErrorMessage(cause);
      setErrorMessage(msg);
      toast.error(msg);
    }
  };

  const selectCls =
    "h-10 w-full rounded-lg border border-input bg-card px-3 text-sm shadow-xs outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50 disabled:opacity-50 disabled:cursor-not-allowed";

  if (isLoading) {
    return (
      <main className="min-h-screen bg-muted/30">
        <div className="mx-auto flex max-w-6xl items-center justify-center px-4 py-32">
          <div className="flex flex-col items-center gap-3">
            <Loader2 className="size-8 animate-spin text-primary" />
            <p className="text-sm font-medium text-muted-foreground">Loading company configuration…</p>
          </div>
        </div>
      </main>
    );
  }

  if (companyLoadError || !company) {
    return (
      <main className="min-h-screen bg-muted/30">
        <div className="mx-auto max-w-2xl px-4 py-20 text-center">
          <Card className="border-destructive/30">
            <CardContent className="pt-8 pb-8 space-y-4">
              <div className="mx-auto flex size-12 items-center justify-center rounded-full bg-destructive/10 text-destructive">
                <ShieldCheck className="size-6" />
              </div>
              <h2 className="text-xl font-semibold">Unable to Load Company</h2>
              <p className="text-sm text-muted-foreground">
                {companyLoadError ? getApiErrorMessage(companyLoadError) : "Company record not found or inaccessible."}
              </p>
              <Button variant="outline" onClick={() => router.push("/companies")}>
                Return to Companies
              </Button>
            </CardContent>
          </Card>
        </div>
      </main>
    );
  }

  return (
    <main className="min-h-screen overflow-x-hidden bg-muted/30 pb-10 md:pb-12">
      <div className="mx-auto max-w-6xl px-4 py-4 sm:px-8 sm:py-8">
        {/* Top Header */}
        <div className="mb-5 flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between border-b pb-4">
          <div className="space-y-1 min-w-0">
            <div className="flex items-center gap-2">
              <Button
                variant="ghost"
                size="sm"
                className="h-9 px-2 text-muted-foreground hover:text-foreground"
                onClick={() => router.push("/companies")}
              >
                <ChevronLeft className="size-4 mr-0.5" />
                Companies
              </Button>
              <span className="text-muted-foreground/40">/</span>
              <span className="text-xs font-medium text-muted-foreground uppercase tracking-wider">
                Settings
              </span>
            </div>
            <div className="flex flex-wrap items-center gap-2 pt-0.5">
              <h1 className="text-xl font-bold tracking-tight sm:text-3xl text-foreground break-words">
                {companyName || company.companyName}
              </h1>
              <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/10 px-2.5 py-0.5 text-xs font-semibold text-emerald-700 dark:text-emerald-400">
                <CheckCircle2 className="size-3" />
                {company.status}
              </span>
              {isCurrentlyActive && (
                <span className="inline-flex items-center gap-1 rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-semibold text-primary">
                  <LayoutDashboard className="size-3" />
                  Active Workspace
                </span>
              )}
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Button
              type="button"
              className="h-11 sm:h-9 gap-1.5 shadow-xs text-xs sm:text-sm"
              onClick={handleSelectAndProceed}
              disabled={isSelecting || isFetchingFiscalYears}
            >
              {isSelecting || isFetchingFiscalYears ? (
                <Loader2 className="size-4 animate-spin" />
              ) : (
                <LayoutDashboard className="size-4" />
              )}
              {isCurrentlyActive ? "Go to Dashboard" : "Select & Go to Dashboard"}
            </Button>
            <Button
              type="button"
              variant={activeTab === "fiscal" ? "secondary" : "outline"}
              className="h-11 sm:h-9 text-xs sm:text-sm"
              onClick={() => handleTabChange("fiscal")}
            >
              <Calendar className="size-4 mr-1.5" />
              Fiscal Years
            </Button>
            {SAVEABLE_FORM_TABS.has(activeTab) && (
              <Button
                variant="outline"
                className="h-11 sm:h-9 text-xs sm:text-sm"
                onClick={handleSave}
                disabled={isSaving}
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
        </div>

        {errorMessage && (
          <div
            role="alert"
            className="mb-5 flex items-start gap-3 rounded-lg border border-destructive/20 bg-destructive/10 p-3.5 text-sm text-destructive"
          >
            <Info className="size-5 shrink-0 mt-0.5" />
            <div className="flex-1 font-medium">{errorMessage}</div>
          </div>
        )}

        {/* Mobile Tab Scroller (< md) */}
        <div className="md:hidden sticky top-0 z-20 mb-5 -mx-4 border-b bg-muted/95 px-4 py-2.5 backdrop-blur overflow-x-auto no-scrollbar">
          <div className="flex items-center gap-2 min-w-max">
            {navGroups.flatMap((group) => group.items).map((item) => {
              const Icon = item.icon;
              const isActive = activeTab === item.key;
              return (
                <button
                  key={item.key}
                  ref={(el) => {
                    mobileTabRefs.current[item.key] = el;
                  }}
                  type="button"
                  onClick={() => handleTabChange(item.key)}
                  aria-current={isActive ? "page" : undefined}
                  className={`inline-flex min-h-[44px] items-center gap-1.5 rounded-full px-3.5 py-2 text-xs font-medium whitespace-nowrap transition-all ${
                    isActive
                      ? "bg-primary text-primary-foreground shadow-xs"
                      : "bg-background border text-muted-foreground hover:bg-muted"
                  }`}
                >
                  <Icon className="size-3.5 shrink-0" />
                  <span>{item.label}</span>
                </button>
              );
            })}
          </div>
        </div>

        {/* Main Content Layout */}
        <div className="flex flex-col gap-6 md:flex-row md:items-start">
          {/* Desktop Navigation Sidebar (md+) */}
          <aside className="hidden md:block w-64 shrink-0">
            <Card className="sticky top-20 shadow-xs">
              <CardContent className="p-3">
                {navGroups.map((group) => (
                  <div key={group.label} className="mb-4 last:mb-0">
                    <p className="px-3 py-1.5 text-[11px] font-bold uppercase tracking-wider text-muted-foreground/80">
                      {group.label}
                    </p>
                    <nav className="space-y-1 mt-1">
                      {group.items.map((item) => {
                        const Icon = item.icon;
                        const isActive = activeTab === item.key;
                        return (
                          <button
                            key={item.key}
                            type="button"
                            onClick={() => handleTabChange(item.key)}
                            className={`flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-left text-sm font-medium transition-colors ${
                              isActive
                                ? "bg-primary text-primary-foreground shadow-xs"
                                : "text-muted-foreground hover:bg-muted hover:text-foreground"
                            }`}
                          >
                            <Icon className="size-4 shrink-0" />
                            <span className="truncate">{item.label}</span>
                          </button>
                        );
                      })}
                    </nav>
                  </div>
                ))}
              </CardContent>
            </Card>
          </aside>

          {/* Settings Panel Content */}
          <section className="flex-1 min-w-0 space-y-4">
            {/* Active Company Context Badge */}
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border bg-card px-3.5 py-2.5 text-xs shadow-2xs">
              <div className="flex flex-wrap items-center gap-2 min-w-0">
                <Building2 className="size-4 text-primary shrink-0" />
                <span className="font-semibold text-foreground truncate">
                  {companyName || company.companyName}
                </span>
                <span className="text-muted-foreground">•</span>
                <span className="font-mono text-muted-foreground">
                  PAN {panNumber || "Not set"}
                </span>
              </div>
              {company.companyCode && (
                <Badge variant="outline" className="font-mono text-[11px]">
                  {company.companyCode}
                </Badge>
              )}
            </div>
            {/* Tab: Company Profile */}
            {activeTab === "profile" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <Building2 className="size-5 text-primary" />
                    Company Profile
                  </CardTitle>
                  <CardDescription>
                    Configure the legal entity, formal registration name, and primary business classification.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-5">
                  <div className="grid gap-4 sm:grid-cols-2">
                    <div className="space-y-1.5 sm:col-span-2">
                      <Label htmlFor="companyName">
                        Display Company Name <span className="text-destructive">*</span>
                      </Label>
                      <Input
                        id="companyName"
                        value={companyName}
                        onChange={(e) => setCompanyName(e.target.value)}
                        placeholder="e.g. Acme Himalayan Traders"
                        maxLength={200}
                        required
                        className="h-10 text-base sm:text-sm"
                      />
                      <p className="text-xs text-muted-foreground">
                        This name is displayed throughout invoices, workspace headers, and reports.
                      </p>
                    </div>

                    <div className="space-y-1.5 sm:col-span-2">
                      <Label htmlFor="legalName">Legal / Registered Name</Label>
                      <Input
                        id="legalName"
                        value={legalName}
                        onChange={(e) => setLegalName(e.target.value)}
                        placeholder="e.g. Acme Himalayan Traders Pvt. Ltd."
                        maxLength={200}
                        className="h-10 text-base sm:text-sm"
                      />
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="panNumber">
                        PAN Number (9 Digits) <span className="text-destructive">*</span>
                      </Label>
                      <Input
                        id="panNumber"
                        value={panNumber}
                        onChange={(e) => setPanNumber(e.target.value.replace(/\D/g, "").slice(0, 9))}
                        placeholder="e.g. 601234567"
                        maxLength={9}
                        className="h-10 font-mono text-base sm:text-sm tracking-wider"
                      />
                      {panNumber.length > 0 && panNumber.length < 9 ? (
                        <p className="text-[11px] text-amber-600 dark:text-amber-400">
                          Nepal PAN must be exactly 9 digits ({panNumber.length}/9 entered)
                        </p>
                      ) : (
                        <p className="text-xs text-muted-foreground">
                          Must match your Permanent Account Number issued by Nepal IRD.
                        </p>
                      )}
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="companyType">
                        Company Type <span className="text-destructive">*</span>
                      </Label>
                      <select
                        id="companyType"
                        className={selectCls}
                        value={companyType}
                        onChange={(e) => setCompanyType(e.target.value as CompanyType | "")}
                      >
                        <option value="" disabled>
                          Select company constitution
                        </option>
                        {COMPANY_TYPES.map((t) => (
                          <option key={t.value} value={t.value}>
                            {t.label}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="space-y-1.5 sm:col-span-2">
                      <Label htmlFor="businessType">
                        Business Type (व्यवसायको प्रकार) <span className="text-destructive">*</span>
                      </Label>
                      <select
                        id="businessType"
                        className={selectCls}
                        value={businessType}
                        onChange={(e) => setBusinessType(e.target.value as BusinessType | "")}
                      >
                        <option value="" disabled>
                          Select business industry
                        </option>
                        {BUSINESS_TYPE_GROUP_ORDER.map((group) => (
                          <optgroup key={group} label={group}>
                            {BUSINESS_TYPE_OPTIONS.filter((opt) => opt.group === group).map((opt) => (
                              <option key={opt.value} value={opt.value}>
                                {opt.label}
                              </option>
                            ))}
                          </optgroup>
                        ))}
                      </select>
                      {getBusinessTypeOption(businessType) && (
                        <p className="text-xs text-muted-foreground mt-1">
                          {getBusinessTypeOption(businessType)?.description}
                        </p>
                      )}
                      {isRestaurantOrHospitality && (
                        <p className="text-xs text-primary font-medium flex items-center gap-1.5 mt-1.5">
                          <Utensils className="size-3.5" />
                          Enables POS, Floor View, Table Management, KOT & KDS, Kitchen Wastage &amp; Batch Prep in navigation.
                        </p>
                      )}
                    </div>
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: Address & Geography */}
            {activeTab === "address" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <MapPin className="size-5 text-primary" />
                    Address & Administrative Geography
                  </CardTitle>
                  <CardDescription>
                    Official registered location according to Nepal administrative divisions (Province, District, Local Level, Ward).
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-5">
                  <div className="grid gap-4 sm:grid-cols-3">
                    <div className="space-y-1.5">
                      <Label htmlFor="province">
                        Province <span className="text-destructive">*</span>
                      </Label>
                      <select
                        id="province"
                        className={selectCls}
                        value={provinceId ?? ""}
                        onChange={(e) => {
                          const val = e.target.value ? Number(e.target.value) : null;
                          setProvinceId(val);
                          setDistrictId(null);
                          setLocalLevelId(null);
                        }}
                        disabled={provincesLoading}
                      >
                        <option value="" disabled>
                          {provincesLoading ? "Loading provinces…" : "Select Province"}
                        </option>
                        {provinces.map((p: ProvinceListResponse) => (
                          <option key={p.id} value={p.id ?? ""}>
                            {p.provinceName} {p.nepaliName ? `(${p.nepaliName})` : ""}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="district">
                        District <span className="text-destructive">*</span>
                      </Label>
                      <select
                        id="district"
                        className={selectCls}
                        value={districtId ?? ""}
                        onChange={(e) => {
                          const val = e.target.value ? Number(e.target.value) : null;
                          setDistrictId(val);
                          setLocalLevelId(null);
                        }}
                        disabled={!provinceId || districtsLoading}
                      >
                        <option value="" disabled>
                          {!provinceId
                            ? "Select province first"
                            : districtsLoading
                            ? "Loading districts…"
                            : "Select District"}
                        </option>
                        {districts.map((d: DistrictListResponse) => (
                          <option key={d.id} value={d.id ?? ""}>
                            {d.districtName} {d.nepaliName ? `(${d.nepaliName})` : ""}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="localLevel">
                        Local Level (Palika) <span className="text-destructive">*</span>
                      </Label>
                      <select
                        id="localLevel"
                        className={selectCls}
                        value={localLevelId ?? ""}
                        onChange={(e) => {
                          const val = e.target.value ? Number(e.target.value) : null;
                          setLocalLevelId(val);
                        }}
                        disabled={!districtId || localLevelsLoading}
                      >
                        <option value="" disabled>
                          {!districtId
                            ? "Select district first"
                            : localLevelsLoading
                            ? "Loading palikas…"
                            : "Select Palika"}
                        </option>
                        {localLevels.map((l: LocalLevelListResponse) => {
                          const palikaId = l.id ?? Number(l.municipalityId);
                          return (
                            <option key={palikaId} value={palikaId}>
                              {l.name} {l.nepaliName ? `(${l.nepaliName})` : ""}
                            </option>
                          );
                        })}
                      </select>
                    </div>
                  </div>

                  <div className="grid gap-4 sm:grid-cols-3">
                    <div className="space-y-1.5">
                      <Label htmlFor="wardNo">Ward No.</Label>
                      <Input
                        id="wardNo"
                        value={wardNo}
                        onChange={(e) => setWardNo(e.target.value)}
                        placeholder="e.g. 4"
                        maxLength={20}
                        className="h-10 text-base sm:text-sm"
                      />
                      <p className="text-[11px] text-muted-foreground">Required for IRD compliance</p>
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="city">
                        City / Town <span className="text-destructive">*</span>
                      </Label>
                      <Input
                        id="city"
                        value={city}
                        onChange={(e) => setCity(e.target.value)}
                        placeholder="e.g. Kathmandu"
                        maxLength={100}
                        required
                        className="h-10 text-base sm:text-sm"
                      />
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="toleStreet">Tole / Street</Label>
                      <Input
                        id="toleStreet"
                        value={toleStreet}
                        onChange={(e) => setToleStreet(e.target.value)}
                        placeholder="e.g. New Road"
                        maxLength={200}
                        className="h-10 text-base sm:text-sm"
                      />
                    </div>
                  </div>

                  <div className="space-y-1.5">
                    <Label htmlFor="address">Full Street Address (Optional)</Label>
                    <Input
                      id="address"
                      value={address}
                      onChange={(e) => setAddress(e.target.value)}
                      placeholder="e.g. Ward No 4, New Road, Kathmandu, Nepal"
                      maxLength={500}
                      className="h-10 text-base sm:text-sm"
                    />
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: Contact Details */}
            {activeTab === "contact" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <Phone className="size-5 text-primary" />
                    Contact Information
                  </CardTitle>
                  <CardDescription>
                    Official communication channels printed on customer receipts and purchase orders.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="grid gap-4 sm:grid-cols-2">
                    <div className="space-y-1.5">
                      <Label htmlFor="phone">
                        Primary Phone Number <span className="text-destructive">*</span>
                      </Label>
                      <Input
                        id="phone"
                        value={phone}
                        onChange={(e) => setPhone(e.target.value)}
                        placeholder="e.g. +977-1-4220000 / 9843000000"
                        maxLength={50}
                        required
                        className="h-10 text-base sm:text-sm"
                      />
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="email">
                        Official Email <span className="text-destructive">*</span>
                      </Label>
                      <Input
                        id="email"
                        type="email"
                        value={email}
                        onChange={(e) => setEmail(e.target.value)}
                        placeholder="e.g. info@company.com"
                        maxLength={255}
                        required
                        className="h-10 text-base sm:text-sm"
                      />
                    </div>

                    <div className="space-y-1.5 sm:col-span-2">
                      <Label htmlFor="website">Website (Optional)</Label>
                      <Input
                        id="website"
                        type="url"
                        value={website}
                        onChange={(e) => setWebsite(e.target.value)}
                        placeholder="e.g. https://www.company.com"
                        maxLength={200}
                        className="h-10 text-base sm:text-sm"
                      />
                    </div>
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: Regional & Calendar */}
            {activeTab === "regional" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <Globe className="size-5 text-primary" />
                    Regional & Localization
                  </CardTitle>
                  <CardDescription>
                    Configure calendar format, currency symbols, and localization standards.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-5">
                  <div className="grid gap-4 sm:grid-cols-2">
                    <div className="space-y-1.5">
                      <Label htmlFor="fiscalYearType">
                        Calendar System <span className="text-destructive">*</span>
                      </Label>
                      <select
                        id="fiscalYearType"
                        className={selectCls}
                        value={fiscalYearType}
                        onChange={(e) => setFiscalYearType(e.target.value as FiscalYearType | "")}
                      >
                        <option value="NEPALI_BS">Nepali Bikram Sambat (BS)</option>
                        <option value="ENGLISH_AD">English Gregorian (AD)</option>
                      </select>
                      <p className="text-xs text-muted-foreground">
                        Default calendar used for fiscal periods and accounting vouchers.
                      </p>
                    </div>

                    <div className="space-y-1.5">
                      <Label>Standard Currency</Label>
                      <Input value="NPR (Rs. / Nepalese Rupee)" disabled className="h-10 bg-muted/60" />
                    </div>

                    <div className="space-y-1.5">
                      <Label>Timezone</Label>
                      <Input value="Asia/Kathmandu (UTC+05:45)" disabled className="h-10 bg-muted/60" />
                    </div>

                    <div className="space-y-1.5">
                      <Label>Country</Label>
                      <Input value="Nepal" disabled className="h-10 bg-muted/60" />
                    </div>
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: Tax & VAT Registration */}
            {activeTab === "tax" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <Receipt className="size-5 text-primary" />
                    Tax & VAT Registration
                  </CardTitle>
                  <CardDescription>
                    Manage VAT registration status, effective periods, and tax invoice compliance.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-5">
                  <div className="flex items-center justify-between rounded-lg border p-4 shadow-2xs">
                    <div className="space-y-0.5">
                      <Label htmlFor="vatRegisteredSwitch" className="text-base font-semibold cursor-pointer">
                        VAT Registered Entity
                      </Label>
                      <p className="text-xs text-muted-foreground">
                        Enable if this company is officially registered for Value Added Tax (VAT 13%) with IRD Nepal.
                      </p>
                    </div>
                    <Switch
                      id="vatRegisteredSwitch"
                      checked={vatRegistered}
                      onCheckedChange={(checked) => {
                        setVatRegistered(checked);
                        if (checked && !vatRegistrationNumber.trim()) {
                          setVatRegistrationNumber(panNumber.trim());
                        }
                      }}
                    />
                  </div>

                  {vatRegistered && (
                    <div className="grid gap-4 rounded-lg border bg-muted/20 p-4 sm:grid-cols-2">
                      <div className="space-y-1.5 sm:col-span-2">
                        <Label htmlFor="vatRegistrationNumber">
                          VAT / PAN Registration Number <span className="text-destructive">*</span>
                        </Label>
                        <Input
                          id="vatRegistrationNumber"
                          value={vatRegistrationNumber}
                          onChange={(e) => setVatRegistrationNumber(e.target.value.trim())}
                          placeholder="e.g. 601234567"
                          maxLength={30}
                          className="h-10 font-mono text-base sm:text-sm"
                        />
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="vatEffectiveFrom">VAT Effective From</Label>
                        <Input
                          id="vatEffectiveFrom"
                          type="date"
                          value={vatEffectiveFrom}
                          onChange={(e) => setVatEffectiveFrom(e.target.value)}
                          className="h-10 text-base sm:text-sm"
                        />
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="vatEffectiveTo">VAT Effective To (Optional)</Label>
                        <Input
                          id="vatEffectiveTo"
                          type="date"
                          value={vatEffectiveTo}
                          onChange={(e) => setVatEffectiveTo(e.target.value)}
                          className="h-10 text-base sm:text-sm"
                        />
                      </div>
                    </div>
                  )}

                  {/* Self-Release Excise Duty (अन्तःशुल्क) */}
                  <div className="space-y-3 rounded-lg border p-4 shadow-2xs">
                    <div className="flex items-center justify-between gap-4">
                      <div className="space-y-0.5">
                        <Label htmlFor="exciseEnabledSwitch" className="text-base font-semibold cursor-pointer">
                          Maker of goods with excise duty (अन्तःशुल्क स्वयम् निष्कासन)
                        </Label>
                        <p className="text-xs text-muted-foreground">
                          Enable for manufacturers/self-release licensees subject to Nepal Excise Rules (Schedule 4ग, 4घ, 4ङ &amp; Schedule 13).
                        </p>
                      </div>
                      <Switch
                        id="exciseEnabledSwitch"
                        checked={exciseEnabled}
                        onCheckedChange={(checked) => {
                          setExciseEnabled(checked);
                        }}
                      />
                    </div>

                    {exciseEnabled && (
                      <div className="space-y-1.5 pt-2 border-t">
                        <Label htmlFor="exciseLicenseNo">Excise Licence No. (अन्तःशुल्क इजाजत नं.)</Label>
                        <Input
                          id="exciseLicenseNo"
                          value={exciseLicenseNo}
                          onChange={(e) => setExciseLicenseNo(e.target.value)}
                          placeholder="e.g. EX-KTM-2081-0045"
                          maxLength={80}
                          className="h-10 font-mono text-base sm:text-sm"
                        />
                        <p className="text-xs text-muted-foreground">
                          Excise duty is calculated before discount and included in the taxable base for 13% VAT (except exports).
                        </p>
                      </div>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border bg-muted/20 p-3.5 text-xs">
                    <div className="space-y-0.5">
                      <p className="font-semibold text-foreground">Books Start &amp; Lock Date Controls</p>
                      <p className="text-muted-foreground">
                        Configure IRD opening and period lock dates under the dedicated Books &amp; Lock Dates tab.
                      </p>
                    </div>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      className="h-9"
                      onClick={() => handleTabChange("books")}
                    >
                      <Lock className="size-3.5 mr-1.5" />
                      Open Books &amp; Lock Dates
                    </Button>
                  </div>

                  <div className="rounded-lg border border-amber-500/20 bg-amber-500/10 p-3.5 text-xs text-amber-800 dark:text-amber-300 space-y-1">
                    <p className="font-semibold flex items-center gap-1.5">
                      <Info className="size-4 shrink-0" />
                      Inland Revenue Department (IRD) Note:
                    </p>
                    <p>
                      Tax invoices generated under VAT registered companies require valid 9-digit PAN/VAT numbers and must sync with the IRD Central Billing Monitoring System (CBMS).
                    </p>
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: Bank Details & Payment QR */}
            {activeTab === "banking" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <Landmark className="size-5 text-primary" />
                    Company Banking & Invoice Payment QR
                  </CardTitle>
                  <CardDescription>
                    Overview of your company&apos;s bank accounts in Finance and the primary bank details printed on customer tax invoices.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-6">
                  {/* Multi-Bank Architecture Panel */}
                  <div className="rounded-xl border border-border/80 bg-muted/20 p-4 space-y-4">
                    <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                      <div>
                        <h4 className="text-sm font-semibold text-foreground flex items-center gap-2">
                          <Building2 className="size-4 text-primary" />
                          Company Bank Accounts (All Active Bank Accounts in Finance)
                        </h4>
                        <p className="text-xs text-muted-foreground mt-0.5">
                          In Antigravity ERP, a company can operate multiple bank accounts (Nabil Bank, Global IME, NIC Asia, etc.) with dedicated ledgers and reconciliation in the Chart of Accounts.
                        </p>
                      </div>
                      <Button asChild variant="outline" size="sm" className="gap-1.5 shrink-0 h-8 text-xs">
                        <Link href="/finance/chart-of-accounts">
                          <Plus className="size-3.5" />
                          Manage / Add Bank Accounts in COA
                          <ExternalLink className="size-3 text-muted-foreground ml-0.5" />
                        </Link>
                      </Button>
                    </div>

                    {/* Table of COA Bank Accounts */}
                    {companyBankAccounts.length === 0 ? (
                      <div className="rounded-lg border border-dashed border-border bg-background/50 p-4 text-center">
                        <p className="text-xs text-muted-foreground">
                          No active bank accounts found in Chart of Accounts yet. Go to{" "}
                          <Link href="/finance/chart-of-accounts" className="text-primary underline font-medium">
                            Finance → Chart of Accounts
                          </Link>{" "}
                          to configure your bank ledger accounts.
                        </p>
                      </div>
                    ) : (
                      <div className="overflow-x-auto rounded-lg border border-border bg-card">
                        <table className="w-full text-left text-xs">
                          <thead className="border-b border-border bg-muted/50 font-medium text-muted-foreground">
                            <tr>
                              <th className="py-2.5 px-3 font-semibold">Account Code</th>
                              <th className="py-2.5 px-3 font-semibold">Bank / Ledger Title</th>
                              <th className="py-2.5 px-3 font-semibold">Nepali Name</th>
                              <th className="py-2.5 px-3 font-semibold">Currency</th>
                              <th className="py-2.5 px-3 font-semibold text-right">Invoice Setting</th>
                            </tr>
                          </thead>
                          <tbody className="divide-y divide-border">
                            {companyBankAccounts.map((acc) => {
                              const isCurrentInvoiceDefault =
                                bankName.trim().length > 0 &&
                                bankName.trim().toLowerCase() === acc.name.trim().toLowerCase();
                              return (
                                <tr key={acc.id} className="hover:bg-muted/30">
                                  <td className="py-2 px-3 font-mono text-muted-foreground font-medium">
                                    [{acc.code}]
                                  </td>
                                  <td className="py-2 px-3 font-semibold text-foreground">
                                    {acc.name}
                                  </td>
                                  <td className="py-2 px-3 text-muted-foreground">
                                    {acc.nameNepali || "—"}
                                  </td>
                                  <td className="py-2 px-3 font-medium">
                                    {acc.currency || "NPR"}
                                  </td>
                                  <td className="py-2 px-3 text-right">
                                    {isCurrentInvoiceDefault ? (
                                      <Badge
                                        variant="outline"
                                        className="border-emerald-300 bg-emerald-50 text-emerald-700 dark:border-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300 text-[10px] h-5"
                                      >
                                        Active On Invoices
                                      </Badge>
                                    ) : (
                                      <Button
                                        type="button"
                                        variant="ghost"
                                        size="sm"
                                        onClick={() => {
                                          setBankName(acc.name);
                                          if (!bankAccountName) setBankAccountName(company?.companyName || "");
                                          toast.success(`Selected "${acc.name}" as primary invoice bank`);
                                        }}
                                        className="h-6 text-[11px] text-primary hover:text-primary/80 px-2"
                                      >
                                        Use on Invoices
                                      </Button>
                                    )}
                                  </td>
                                </tr>
                              );
                            })}
                          </tbody>
                        </table>
                      </div>
                    )}
                  </div>

                  {/* Primary Bank Account & QR Printed on Customer Invoices */}
                  <div className="space-y-4 pt-2">
                    <div>
                      <h4 className="text-sm font-semibold text-foreground flex items-center gap-2">
                        <CreditCard className="size-4 text-primary" />
                        Primary Bank Details Printed on Invoices & Receipts
                      </h4>
                      <p className="text-xs text-muted-foreground mt-0.5">
                        These details appear in the payment footer of customer sales invoices, POS receipts, and quotation documents so clients can wire or scan and pay.
                      </p>
                    </div>

                    <div className="grid gap-4 sm:grid-cols-2">
                      <div className="space-y-1.5">
                        <Label htmlFor="bankName">Primary Bank Name</Label>
                        <Input
                          id="bankName"
                          value={bankName}
                          onChange={(e) => setBankName(e.target.value)}
                          placeholder="e.g. Nabil Bank Ltd, NIC Asia Bank"
                          maxLength={100}
                          className="h-10 text-base sm:text-sm"
                        />
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="bankBranch">Branch</Label>
                        <Input
                          id="bankBranch"
                          value={bankBranch}
                          onChange={(e) => setBankBranch(e.target.value)}
                          placeholder="e.g. New Road, Kathmandu"
                          maxLength={100}
                          className="h-10 text-base sm:text-sm"
                        />
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="bankAccountName">Account Name</Label>
                        <Input
                          id="bankAccountName"
                          value={bankAccountName}
                          onChange={(e) => setBankAccountName(e.target.value)}
                          placeholder="e.g. Himalayan Enterprises Pvt. Ltd."
                          maxLength={150}
                          className="h-10 text-base sm:text-sm"
                        />
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="bankAccountNumber">Account Number</Label>
                        <Input
                          id="bankAccountNumber"
                          value={bankAccountNumber}
                          onChange={(e) => setBankAccountNumber(e.target.value)}
                          placeholder="e.g. 01201017500012"
                          maxLength={50}
                          className="h-10 font-mono text-base sm:text-sm"
                        />
                      </div>

                      <div className="space-y-1.5 sm:col-span-2">
                        <Label htmlFor="qrCodeUrl">Fonepay / Payment QR Image URL</Label>
                        <Input
                          id="qrCodeUrl"
                          type="url"
                          value={qrCodeUrl}
                          onChange={(e) => setQrCodeUrl(e.target.value)}
                          placeholder="https://storage.yourdomain.com/qr/fonepay-qr.png"
                          maxLength={500}
                          className="h-10 text-base sm:text-sm"
                        />
                        <p className="text-xs text-muted-foreground">
                          URL to the company&apos;s dynamic or static payment QR code (Fonepay, NepalPay, SmartQR) printed on invoices.
                        </p>
                      </div>
                    </div>

                    {qrCodeUrl && (
                      <div className="rounded-lg border bg-muted/20 p-4 flex flex-col sm:flex-row items-center gap-4">
                        <div className="size-28 rounded-md border bg-white p-1 flex items-center justify-center shrink-0 overflow-hidden">
                          {/* eslint-disable-next-line @next/next/no-img-element */}
                          <img src={qrCodeUrl} alt="Payment QR Preview" className="size-full object-contain" />
                        </div>
                        <div className="space-y-1 text-center sm:text-left">
                          <h4 className="text-sm font-semibold">Payment QR Code Preview</h4>
                          <p className="text-xs text-muted-foreground">
                            This QR code will be embedded into PDF tax invoices and POS thermal printouts so customers can scan and pay instantly.
                          </p>
                        </div>
                      </div>
                    )}
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: POS & Restaurant Operations */}
            {activeTab === "pos" && (
              <Card>
                <CardHeader>
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                    <div>
                      <CardTitle className="flex items-center gap-2 text-xl">
                        {isRestaurantOrHospitality ? (
                          <Utensils className="size-5 text-primary" />
                        ) : (
                          <Store className="size-5 text-primary" />
                        )}
                        {isRestaurantOrHospitality ? "POS & Restaurant Operations" : "Point of Sale (POS) Settings"}
                      </CardTitle>
                      <CardDescription>
                        {isRestaurantOrHospitality
                          ? "Configure payment channels, cash rounding, service charge, default registers, and restaurant kitchen workflows."
                          : "Configure enabled payment channels, cash rounding, default register terminal, and warehouse stock deduction."}
                      </CardDescription>
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="space-y-4">
                  <PosRestaurantSettingsTab
                    companyId={companyId}
                    tenantId={tenantId}
                    isRestaurantOrHospitality={isRestaurantOrHospitality}
                  />
                </CardContent>
              </Card>
            )}

            {/* Tab: Invoice Design */}
            {activeTab === "invoice-design" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <FileText className="size-5 text-primary" />
                    Invoice Design
                  </CardTitle>
                  <CardDescription>
                    Customize the layout, branding, and print format of your invoices.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="rounded-lg border bg-muted/20 p-5 text-center space-y-3">
                    <div className="mx-auto flex size-12 items-center justify-center rounded-xl bg-primary/10 text-primary">
                      <FileText className="size-6" />
                    </div>
                    <h3 className="text-base font-semibold">Invoice Design Studio</h3>
                    <p className="text-sm text-muted-foreground max-w-md mx-auto">
                      Open the full invoice design editor to configure templates, logos, headers, and footers.
                    </p>
                    <div className="pt-2">
                      <Button
                        type="button"
                        onClick={() => router.push("/settings/invoice-design")}
                      >
                        Open Invoice Design
                        <ExternalLink className="size-3.5 ml-1.5" />
                      </Button>
                    </div>
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: Stamp & Signature */}
            {activeTab === "stamp-signature" && (
              <CompanyStampSignatureSettings
                companyId={companyId}
                companyName={companyName || company.companyName}
                isAdmin={isAdmin}
              />
            )}

            {/* Tab: Fiscal Years */}
            {activeTab === "fiscal" && (
              <CompanyFiscalYearsPanel companyId={companyId} company={company} />
            )}

            {/* Tab: Books & Lock Dates */}
            {activeTab === "books" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <Lock className="size-5 text-primary" />
                    Books &amp; Lock Dates
                  </CardTitle>
                  <CardDescription>
                    Control accounting start cut-offs and lock finalized periods against backdated sales invoices for{" "}
                    <span className="font-medium text-foreground">{companyName || company.companyName}</span>.
                  </CardDescription>
                </CardHeader>
                <CardContent>
                  <CompanyBooksDatesFields
                    booksStartDate={booksStartDate}
                    booksLockDate={booksLockDate}
                    onBooksStartDateChange={setBooksStartDate}
                    onBooksLockDateChange={setBooksLockDate}
                    clearBooksStartDate={clearBooksStartDate}
                    clearBooksLockDate={clearBooksLockDate}
                    onClearBooksStartDateChange={setClearBooksStartDate}
                    onClearBooksLockDateChange={setClearBooksLockDate}
                    lockDateReadOnly={!isAdmin}
                    stockValuationMethod={stockValuationMethod}
                    onStockValuationMethodChange={setStockValuationMethod}
                    stockValuationLocked={isStockValuationLocked}
                    onSave={handleSave}
                    onCancel={() => router.push("/companies")}
                    isSaving={isSaving}
                  />
                </CardContent>
              </Card>
            )}

            {/* Tab: IRD / CBMS Configuration */}
            {activeTab === "ird" && (
              <Card>
                <CardHeader>
                  <CardTitle className="flex items-center gap-2 text-xl">
                    <ShieldCheck className="size-5 text-primary" />
                    IRD / CBMS Billing Configuration
                  </CardTitle>
                  <CardDescription>
                    Configure real-time tax invoice synchronization with the Nepal Inland Revenue Department (IRD) Central Billing Monitoring System.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="rounded-lg border bg-muted/20 p-5 text-center space-y-3">
                    <div className="mx-auto flex size-12 items-center justify-center rounded-xl bg-primary/10 text-primary">
                      <ShieldCheck className="size-6" />
                    </div>
                    <h3 className="text-base font-semibold">Central Billing Monitoring System (CBMS)</h3>
                    <p className="text-sm text-muted-foreground max-w-md mx-auto">
                      Manage API credentials, CBMS portal endpoints, sandbox testing, and digital invoice sign-offs.
                    </p>
                    <div className="pt-2">
                      <Button
                        type="button"
                        onClick={() =>
                          router.push(`/administrations/company-settings/ird?companyId=${companyId}`)
                        }
                      >
                        Open IRD Configuration
                        <ExternalLink className="size-3.5 ml-1.5" />
                      </Button>
                    </div>
                  </div>
                </CardContent>
              </Card>
            )}

            {/* Tab: Payment Gateways */}
            {activeTab === "payments" && (
              <Card>
                <CardContent className="p-6">
                  <PaymentGatewaysManager
                    companyId={companyId}
                    companyName={companyName || company?.companyName || "Active Company"}
                    embedded
                  />
                </CardContent>
              </Card>
            )}

            {/* Bottom Actions for saveable form tabs (except Books tab, which renders its own sticky mobile bar) */}
            {SAVEABLE_FORM_TABS.has(activeTab) && activeTab !== "books" && (
              <div className="sticky bottom-0 z-30 -mx-4 sm:mx-0 bg-background/95 backdrop-blur border-t p-3 md:static md:border-0 md:bg-transparent md:p-0 flex flex-col-reverse sm:flex-row sm:items-center sm:justify-between gap-2.5 pt-3 md:pt-4 md:border-t">
                <Button
                  type="button"
                  variant="ghost"
                  className="hidden md:inline-flex gap-1.5"
                  onClick={handleSelectAndProceed}
                  disabled={isSelecting || isFetchingFiscalYears}
                >
                  {isSelecting || isFetchingFiscalYears ? (
                    <Loader2 className="size-4 animate-spin" />
                  ) : (
                    <LayoutDashboard className="size-4" />
                  )}
                  {isCurrentlyActive ? "Go to Dashboard" : "Select & Go to Dashboard"}
                </Button>
                <div className="flex flex-col-reverse sm:flex-row sm:items-center gap-2 sm:gap-3 w-full md:w-auto sm:justify-end">
                  <Button
                    type="button"
                    variant="outline"
                    className="h-11 min-h-[44px] sm:h-10 w-full sm:w-auto"
                    onClick={() => router.push("/companies")}
                  >
                    Cancel
                  </Button>
                  <Button
                    type="button"
                    className="h-11 min-h-[44px] sm:h-10 w-full sm:w-auto"
                    onClick={handleSave}
                    disabled={isSaving}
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
                </div>
              </div>
            )}
          </section>
        </div>
      </div>
    </main>
  );
}

export default function CompanySettingsPage() {
  return (
    <Suspense
      fallback={
        <main className="min-h-screen bg-muted/30">
          <div className="mx-auto flex max-w-6xl items-center justify-center px-4 py-32">
            <Loader2 className="size-8 animate-spin text-primary" />
          </div>
        </main>
      }
    >
      <CompanySettingsContent />
    </Suspense>
  );
}
