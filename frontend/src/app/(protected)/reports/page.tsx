"use client";

import * as React from "react";
import Link from "next/link";
import {
  FileText,
  Receipt,
  ShoppingCart,
  Boxes,
  FileSpreadsheet,
  BarChart3,
  ShieldCheck,
  ArrowRight,
  Clock,
  CreditCard,
  TrendingUp,
  Search,
  Building2,
  Package,
  Layers,
  Scale,
  X,
} from "lucide-react";
import { useSelectedCompany } from "@/config/company-context";
import { readActiveFiscalSelection } from "@/services/business-context";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";

interface ReportCardItem {
  id: string;
  title: string;
  subtitleNp: string;
  description: string;
  category: "tax" | "sales" | "procurement" | "pos" | "inventory";
  href: string;
  icon: React.ElementType;
  badge?: string;
  badgeVariant?: "default" | "secondary" | "outline" | "destructive";
  format?: string;
  requiresVat?: boolean;
}

const REPORT_DIRECTORY: ReportCardItem[] = [
  // --- Statutory & Tax Compliance ---
  {
    id: "annex-10",
    title: "VAT Return (Annex 10)",
    subtitleNp: "मूल्य अभिवृद्धि कर विवरण (अनुसूची १०)",
    description: "Official monthly reconciliation of Sales Output VAT vs Purchase Input VAT with payable/credit position.",
    category: "tax",
    href: "/reports/vat/annex-10",
    icon: Scale,
    badge: "IRD Statutory",
    badgeVariant: "default",
    format: "Screen & PDF Export",
    requiresVat: true,
  },
  {
    id: "vat-summary",
    title: "VAT Summary by BS Month",
    subtitleNp: "मासिक भ्याट सारांश (आर्थिक वर्ष)",
    description: "Fiscal-year rollup showing monthly BS Sales, Purchases, Output VAT, Input VAT, and Net VAT Payable/Refundable.",
    category: "tax",
    href: "/reports/tax/vat-summary",
    icon: Scale,
    badge: "IRD Fiscal Rollup",
    badgeVariant: "default",
    format: "Screen, Excel & Print",
    requiresVat: true,
  },
  {
    id: "sales-book",
    title: "VAT Sales Book (Annex 5)",
    subtitleNp: "बिक्री खाता (अनुसूची ५)",
    description: "Official statutory tax invoice register detailing bill numbers, customer PAN, gross sales, taxable sales, and 13% VAT.",
    category: "tax",
    href: "/reports/vat/sales-book?mode=vat",
    icon: Receipt,
    badge: "IRD Statutory (VAT)",
    badgeVariant: "default",
    format: "Screen, CSV & Print",
    requiresVat: true,
  },
  {
    id: "purchase-book",
    title: "VAT Purchase Book (Annex 7)",
    subtitleNp: "खरिद खाता (अनुसूची ७)",
    description: "Itemized local & import purchase book with supplier PAN, taxable amounts, and claimable input VAT.",
    category: "tax",
    href: "/reports/vat/purchase-book",
    icon: FileSpreadsheet,
    badge: "IRD Statutory",
    badgeVariant: "default",
    format: "Excel Export & Screen",
    requiresVat: true,
  },
  {
    id: "credit-notes",
    title: "Credit Note Register (Annex 6)",
    subtitleNp: "क्रेडिट नोट दर्ता (अनुसूची ६)",
    description: "Sales returns register linking credit note numbers to original tax invoices with CBMS sync status.",
    category: "tax",
    href: "/reports/vat/credit-notes",
    icon: FileText,
    badge: "IRD Statutory",
    badgeVariant: "default",
    format: "Screen & CSV",
    requiresVat: true,
  },
  {
    id: "excise-return",
    title: "Excise Return Worksheet (Schedule 4ङ)",
    subtitleNp: "अन्तःशुल्क विवरण तथा दर्ता (अनुसूची ४ग / ४घ / ४ङ)",
    description: "Monthly self-release excise return worksheet with output excise debit, export sales, purchase claim-back credit, and registers.",
    category: "tax",
    href: "/reports/tax/excise-return",
    icon: ShieldCheck,
    badge: "Excise Statutory",
    badgeVariant: "default",
    format: "Screen & CSV Export",
  },
  {
    id: "ird-audit-pack",
    title: "IRD Audit Pack (One Lakh, Annex 13, Confirmation)",
    subtitleNp: "रु १ लाख माथि पक्ष, अनुसूची-१३ र मौज्दात प्रमाणीकरण",
    description: "Annual IRD compliance pack: parties above NPR 1,00,000, Annexure 13 summary with PAN merging, and A4 PDF Balance Confirmation letters.",
    category: "tax",
    href: "/reports/tax/ird-audit",
    icon: FileText,
    badge: "IRD Audit",
    badgeVariant: "default",
    format: "Excel, CSV & PDF Letters",
  },

  // --- Sales & Revenue Operations ---
  {
    id: "general-sales-register",
    title: "General Sales Register (PAN)",
    subtitleNp: "सामान्य बिक्री खाता (आयकर प्रयोजन)",
    description: "Itemized sales register for PAN-only & non-VAT businesses recording customer bills, gross revenue, and turnover for Income Tax.",
    category: "sales",
    href: "/reports/vat/sales-book?mode=general",
    icon: FileText,
    badge: "PAN / Income Tax",
    badgeVariant: "secondary",
    format: "Screen, CSV & Print",
  },
  {
    id: "sales-register",
    title: "Sales Register (VAT-201)",
    subtitleNp: "बिक्री दर्ता तथा विश्लेषण",
    description: "Period aggregate summary of taxable, exempt, zero-rated sales, and net output VAT payable.",
    category: "sales",
    href: "/sales-register",
    icon: BarChart3,
    badge: "Revenue",
    badgeVariant: "secondary",
    format: "Periodic Summary",
    requiresVat: true,
  },
  {
    id: "sales-invoices",
    title: "Sales Invoices Ledger",
    subtitleNp: "बिक्री बिल खाता",
    description: "Complete list of issued tax invoices, payment statuses, line items, and customer balances.",
    category: "sales",
    href: "/sales-invoices",
    icon: FileText,
    badge: "Billing",
    badgeVariant: "outline",
    format: "Real-time Ledger",
  },
  {
    id: "sales-orders",
    title: "Sales Orders Pipeline",
    subtitleNp: "बिक्री अर्डर प्रतिवेदन",
    description: "Customer orders tracking from confirmation to dispatch, delivery notes, and invoicing.",
    category: "sales",
    href: "/sales-orders",
    icon: ShoppingCart,
    badge: "Operations",
    badgeVariant: "outline",
    format: "Pipeline",
  },

  // --- Procurement & Supplier Operations ---
  {
    id: "purchase-invoices",
    title: "Purchase Invoices & Bills",
    subtitleNp: "सप्लायर बिल तथा खरिद खाता",
    description: "Verified supplier invoices, payment terms, input tax deductions, and pending settlements.",
    category: "procurement",
    href: "/purchase-invoices",
    icon: FileText,
    badge: "Accounts Payable",
    badgeVariant: "secondary",
    format: "Ledger",
  },
  {
    id: "goods-receipts",
    title: "Goods Receipts (GRN) Ledger",
    subtitleNp: "दाखिला फारम प्रतिवेदन",
    description: "Inward warehouse receipts, supplier dispatch notes, and 3-way matching records.",
    category: "procurement",
    href: "/goods-receipts",
    icon: Boxes,
    badge: "Warehouse",
    badgeVariant: "outline",
    format: "Receiving Log",
  },
  {
    id: "supplier-payments",
    title: "Supplier Payments & Disbursals",
    subtitleNp: "सप्लायर भुक्तानी विवरण",
    description: "Historical payment records, cheque/bank transfer tracking, and outstanding supplier liabilities.",
    category: "procurement",
    href: "/supplier-payments",
    icon: CreditCard,
    badge: "Treasury",
    badgeVariant: "outline",
    format: "Disbursements",
  },

  // --- Point of Sale (POS) & Cashier Operations ---
  {
    id: "pos-sessions",
    title: "Cashier Shifts & Session Summaries",
    subtitleNp: "क्यासियर सिफ्ट तथा ब्यालेन्स",
    description: "Daily shift opening float, cash sales, expected cash, counted closing cash, and cash variance (X/Z Report).",
    category: "pos",
    href: "/pos/sessions",
    icon: Clock,
    badge: "POS Shifts",
    badgeVariant: "secondary",
    format: "Z-Report / Shift",
  },
  {
    id: "pos-transactions",
    title: "POS Transactions Ledger",
    subtitleNp: "काउन्टर कारोबार विवरण",
    description: "Retail transactions ledger with breakdowns by payment method (Cash, Card, QR, Credit).",
    category: "pos",
    href: "/pos/transactions",
    icon: Receipt,
    badge: "Transactions",
    badgeVariant: "outline",
    format: "Transaction Log",
  },
  {
    id: "pos-auditor",
    title: "Tax Auditor Dossier & CBMS Logs",
    subtitleNp: "कर अधिकृत अडिट तथा सिबीएमएस",
    description: "Official IRD audit inspection suite: voided bills log, audit trail, and 1-click Dossier ZIP download.",
    category: "pos",
    href: "/pos/auditor",
    icon: ShieldCheck,
    badge: "Tax Inspector",
    badgeVariant: "default",
    format: "Audit Dossier ZIP",
  },

  // --- Inventory & Warehouse Management ---
  {
    id: "stock-on-hand",
    title: "Stock on Hand Balance",
    subtitleNp: "हाल मौज्दात प्रतिवेदन",
    description: "Current physical stock quantities per warehouse, allocated reserves, and net available units.",
    category: "inventory",
    href: "/stock",
    icon: Package,
    badge: "Inventory",
    badgeVariant: "secondary",
    format: "Real-time Stock",
  },
  {
    id: "stock-ledger",
    title: "Stock Card (Item Ledger)",
    subtitleNp: "स्टक खाता (वस्तु अनुसार)",
    description: "Chronological inward/outward movement history with running balance for any individual SKU.",
    category: "inventory",
    href: "/stock/ledger",
    icon: Layers,
    badge: "Traceability",
    badgeVariant: "outline",
    format: "Item Stock Card",
  },
  {
    id: "stock-valuation",
    title: "Inventory Asset Valuation",
    subtitleNp: "स्टक मूल्यांकन प्रतिवेदन",
    description: "Total inventory capital value computed against purchase cost prices per warehouse.",
    category: "inventory",
    href: "/stock/valuation",
    icon: TrendingUp,
    badge: "Financial Asset",
    badgeVariant: "outline",
    format: "Asset Valuation",
  },
  {
    id: "stock-summary",
    title: "Stock Movement Summary",
    subtitleNp: "स्टक आवतजावत सारांश",
    description: "Period-wide opening stock, total receipts, total issues, and closing stock balances.",
    category: "inventory",
    href: "/stock/summary",
    icon: BarChart3,
    badge: "Inventory Period",
    badgeVariant: "outline",
    format: "Periodic Flow",
  },
  {
    id: "low-stock",
    title: "Low Stock & Reorder Alerts",
    subtitleNp: "न्यूनतम स्टक तथा खरिद अलर्ट",
    description: "Items at or below safety reorder threshold with suggested replenishment quantities.",
    category: "inventory",
    href: "/stock/low-stock",
    icon: Boxes,
    badge: "Supply Chain",
    badgeVariant: "outline",
    format: "Actionable Alert",
  },
  {
    id: "stock-aging",
    title: "Stock Aging Analysis",
    subtitleNp: "स्टक पुरानापन विश्लेषण",
    description: "Inventory aging buckets (fresh, aging, slow, dead stock) showing idle capital and holding duration.",
    category: "inventory",
    href: "/stock/aging",
    icon: Clock,
    badge: "Inventory Age",
    badgeVariant: "outline",
    format: "Aging Buckets",
  },
  {
    id: "stock-negative",
    title: "Negative Stock Audit",
    subtitleNp: "ऋणात्मक स्टक अडिट",
    description: "Data-quality audit listing any warehouse stock balances that have dropped below zero.",
    category: "inventory",
    href: "/stock/negative",
    icon: Scale,
    badge: "Data Quality",
    badgeVariant: "secondary",
    format: "Exception Log",
  },
];

const CATEGORIES = [
  { id: "all", label: "All", fullLabel: "All Reports", icon: Layers, count: 20 },
  { id: "tax", label: "Tax", fullLabel: "Statutory IRD Tax", icon: Scale, count: 4 },
  { id: "sales", label: "Sales", fullLabel: "Sales & Revenue", icon: TrendingUp, count: 3 },
  { id: "procurement", label: "Procure", fullLabel: "Procurement & Payables", icon: ShoppingCart, count: 3 },
  { id: "pos", label: "POS", fullLabel: "POS & Cashier", icon: Receipt, count: 3 },
  { id: "inventory", label: "Stock", fullLabel: "Inventory & Warehouses", icon: Package, count: 7 },
];

export default function ReportsHubPage() {
  const selectedCompany = useSelectedCompany();
  const fiscalSelection = readActiveFiscalSelection();
  const [searchTerm, setSearchTerm] = React.useState("");
  const [activeCategory, setActiveCategory] = React.useState("all");

  const isCompanyVatRegistered = Boolean(selectedCompany?.vatRegistered ?? fiscalSelection?.vatRegistered);

  const availableReports = React.useMemo(() => {
    return REPORT_DIRECTORY.filter((report) => isCompanyVatRegistered || !report.requiresVat);
  }, [isCompanyVatRegistered]);

  const dynamicCategories = React.useMemo(() => {
    return CATEGORIES.map((cat) => ({
      ...cat,
      fullLabel:
        cat.id === "tax" && !isCompanyVatRegistered
          ? "TDS & Tax Compliance"
          : cat.fullLabel,
      count:
        cat.id === "all"
          ? availableReports.length
          : availableReports.filter((r) => r.category === cat.id).length,
    })).filter((cat) => cat.count > 0);
  }, [isCompanyVatRegistered, availableReports]);

  const filteredReports = React.useMemo(() => {
    return availableReports.filter((report) => {
      const matchesCategory =
        activeCategory === "all" || report.category === activeCategory;
      const matchesSearch =
        !searchTerm.trim() ||
        report.title.toLowerCase().includes(searchTerm.toLowerCase()) ||
        report.subtitleNp.toLowerCase().includes(searchTerm.toLowerCase()) ||
        report.description.toLowerCase().includes(searchTerm.toLowerCase());
      return matchesCategory && matchesSearch;
    });
  }, [activeCategory, searchTerm, availableReports]);

  return (
    <div className="flex flex-1 flex-col space-y-6 sm:space-y-8 p-4 sm:p-6 lg:p-8">
      {/* Header Banner */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b border-border/80 pb-5 sm:pb-6">
        <div className="flex items-start sm:items-center gap-3.5 sm:gap-4">
          <div className="flex size-11 sm:size-12 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary shadow-xs">
            <BarChart3 className="size-5 sm:size-6" />
          </div>
          <div className="space-y-1">
            <h1 className="text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
              Reporting Center (प्रतिवेदन केन्द्र)
            </h1>
            <p className="text-xs sm:text-sm text-muted-foreground line-clamp-1 sm:line-clamp-none max-w-3xl">
              {isCompanyVatRegistered
                ? "Consolidated statutory IRD VAT returns, tax sales books, procurement ledgers, POS cash audits, and stock valuation."
                : "General sales registers, income tax turnover ledgers, procurement bills, TDS withholding, and stock valuation."}
            </p>
          </div>
        </div>

        {selectedCompany && (
          <div className="flex items-center gap-2 rounded-full border border-border/70 bg-card px-3 py-1.5 shadow-2xs self-start sm:self-auto shrink-0">
            <Building2 className="size-3.5 text-primary" />
            <div className="text-xs">
              <span className="font-semibold text-foreground">{selectedCompany.name}</span>
              {selectedCompany.businessType && (
                <span className="text-muted-foreground ml-1 hidden sm:inline">({selectedCompany.businessType})</span>
              )}
              <span className="text-muted-foreground ml-1 hidden md:inline">
                • {isCompanyVatRegistered ? "VAT Registered" : "PAN Only"}
              </span>
              {fiscalSelection?.fiscalYearId && (
                <span className="text-emerald-600 dark:text-emerald-400 font-medium ml-1.5 hidden md:inline">
                  • FY Active
                </span>
              )}
            </div>
          </div>
        )}
      </div>

      {/* PAN Non-VAT Guidance Banner */}
      {!isCompanyVatRegistered && (
        <div className="flex items-start sm:items-center gap-3 rounded-xl border border-blue-500/30 bg-blue-500/5 p-3 sm:p-4 text-xs text-blue-950 dark:text-blue-100">
          <ShieldCheck className="h-5 w-5 text-blue-600 dark:text-blue-400 shrink-0" />
          <div className="space-y-0.5">
            <p className="font-semibold text-blue-800 dark:text-blue-300">
              Active Company Mode: PAN Only / Non-VAT (गैर-भ्याट करदाता)
            </p>
            <p className="text-muted-foreground">
              Statutory VAT returns (Annex 10) and VAT annexure registers (Annex 5, 7, 9) are hidden for operational clarity. All sales bills appear under General Sales Register for Income Tax reporting.
            </p>
          </div>
        </div>
      )}

      {/* Featured Quick Access Grid - 2 cols on mobile, 4 cols on desktop */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-4">
        {isCompanyVatRegistered ? (
          <>
            {/* VAT Return Card */}
            <Link href="/reports/vat/annex-10" className="group">
              <Card className="h-full border-primary/25 bg-primary/[0.03] transition-all hover:border-primary/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="default" className="text-[10px] px-1.5 py-0">Statutory</Badge>
                    <Scale className="size-3.5 sm:size-4 text-primary" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-primary transition-colors truncate">
                    VAT Return (Annex 10)
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Monthly Net VAT position with official PDF filing export.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-primary gap-1">
                    Open Annex 10 <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>

            {/* Sales Book Card */}
            <Link href="/reports/vat/sales-book?mode=vat" className="group">
              <Card className="h-full transition-all hover:border-emerald-500/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="outline" className="text-[10px] px-1.5 py-0">Annex 5</Badge>
                    <Receipt className="size-3.5 sm:size-4 text-emerald-600 dark:text-emerald-400" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-emerald-600 transition-colors truncate">
                    VAT Sales Book
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Tax invoice register with buyer PAN, taxable sales, and 13% VAT.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-emerald-600 dark:text-emerald-400 gap-1">
                    View Sales Book <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>

            {/* Purchase Book Card */}
            <Link href="/reports/vat/purchase-book" className="group">
              <Card className="h-full transition-all hover:border-blue-500/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="outline" className="text-[10px] px-1.5 py-0">Annex 7</Badge>
                    <FileSpreadsheet className="size-3.5 sm:size-4 text-blue-600 dark:text-blue-400" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-blue-600 transition-colors truncate">
                    VAT Purchase Book
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Itemized local & import purchase book with Excel export.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-blue-600 dark:text-blue-400 gap-1">
                    View Purchases <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>

            {/* Stock Valuation Card */}
            <Link href="/stock/valuation" className="group">
              <Card className="h-full transition-all hover:border-purple-500/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="outline" className="text-[10px] px-1.5 py-0">Inventory</Badge>
                    <TrendingUp className="size-3.5 sm:size-4 text-purple-600 dark:text-purple-400" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-purple-600 transition-colors truncate">
                    Stock Valuation
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Real-time asset valuation computed from physical on-hand units.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-purple-600 dark:text-purple-400 gap-1">
                    Check Valuation <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>
          </>
        ) : (
          <>
            {/* General Sales Register Card */}
            <Link href="/reports/vat/sales-book?mode=general" className="group">
              <Card className="h-full border-blue-500/25 bg-blue-500/[0.03] transition-all hover:border-blue-500/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="default" className="text-[10px] px-1.5 py-0 bg-blue-600">Income Tax</Badge>
                    <FileText className="size-3.5 sm:size-4 text-blue-600 dark:text-blue-400" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-blue-600 transition-colors truncate">
                    General Sales Register
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Turnover and settled customer bills for annual Income Tax reporting.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-blue-600 dark:text-blue-400 gap-1">
                    Open Register <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>

            {/* Purchase Bills Card */}
            <Link href="/purchase-invoices" className="group">
              <Card className="h-full transition-all hover:border-emerald-500/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="outline" className="text-[10px] px-1.5 py-0">Payables</Badge>
                    <ShoppingCart className="size-3.5 sm:size-4 text-emerald-600 dark:text-emerald-400" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-emerald-600 transition-colors truncate">
                    Purchase Invoices
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Supplier raw material bills, expenses, and pending payables.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-emerald-600 dark:text-emerald-400 gap-1">
                    View Invoices <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>

            {/* e-TDS Register Card */}
            <Link href="/reports/tax/tds-register" className="group">
              <Card className="h-full transition-all hover:border-amber-500/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="outline" className="text-[10px] px-1.5 py-0">Withholding</Badge>
                    <Receipt className="size-3.5 sm:size-4 text-amber-600 dark:text-amber-400" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-amber-600 transition-colors truncate">
                    e-TDS Register
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Rent and service withholding tax deductions and deposit ledger.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-amber-600 dark:text-amber-400 gap-1">
                    Open TDS Register <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>

            {/* Stock Valuation Card */}
            <Link href="/stock/valuation" className="group">
              <Card className="h-full transition-all hover:border-purple-500/50 hover:shadow-xs">
                <CardHeader className="p-3 sm:p-4 pb-1 sm:pb-2">
                  <div className="flex items-center justify-between">
                    <Badge variant="outline" className="text-[10px] px-1.5 py-0">Inventory</Badge>
                    <TrendingUp className="size-3.5 sm:size-4 text-purple-600 dark:text-purple-400" />
                  </div>
                  <CardTitle className="text-xs sm:text-sm font-semibold mt-1 group-hover:text-purple-600 transition-colors truncate">
                    Stock Valuation
                  </CardTitle>
                </CardHeader>
                <CardContent className="p-3 sm:p-4 pt-1">
                  <p className="text-[11px] sm:text-xs text-muted-foreground line-clamp-2">
                    Real-time asset valuation of kitchen stock and raw materials.
                  </p>
                  <div className="mt-2 sm:mt-3 flex items-center text-[11px] sm:text-xs font-semibold text-purple-600 dark:text-purple-400 gap-1">
                    Check Valuation <ArrowRight className="size-3 group-hover:translate-x-0.5 transition-transform" />
                  </div>
                </CardContent>
              </Card>
            </Link>
          </>
        )}
      </div>

      {/* Filter and Search Bar */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-3 bg-card p-2.5 sm:p-3 rounded-xl border border-border/80 shadow-2xs">
        {/* Category Pills (Horizontal scroll on mobile) */}
        <div className="flex items-center gap-1 overflow-x-auto pb-1 md:pb-0 scrollbar-none">
          {dynamicCategories.map((cat) => {
            const Icon = cat.icon;
            const isActive = activeCategory === cat.id;
            return (
              <Button
                key={cat.id}
                type="button"
                variant={isActive ? "default" : "ghost"}
                size="sm"
                onClick={() => setActiveCategory(cat.id)}
                className={`h-7 sm:h-8 gap-1.5 text-xs font-medium rounded-lg shrink-0 ${
                  isActive ? "shadow-2xs font-semibold" : "text-muted-foreground hover:text-foreground"
                }`}
              >
                <Icon className="size-3.5" />
                <span className="sm:hidden">{cat.label}</span>
                <span className="hidden sm:inline">{cat.fullLabel}</span>
                <span className={`text-[10px] px-1.5 py-0.2 rounded-full ${isActive ? "bg-primary-foreground/20 text-primary-foreground" : "bg-muted text-muted-foreground"}`}>
                  {cat.count}
                </span>
              </Button>
            );
          })}
        </div>

        {/* Search Input with Clear Button */}
        <div className="relative w-full md:w-64 shrink-0">
          <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 size-3.5 text-muted-foreground pointer-events-none" />
          <Input
            placeholder="Search report name or keyword..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="h-8 pl-8 pr-7 text-xs bg-background/50 focus:bg-background"
          />
          {searchTerm && (
            <button
              type="button"
              onClick={() => setSearchTerm("")}
              className="absolute right-2 top-1/2 -translate-y-1/2 size-4 text-muted-foreground hover:text-foreground flex items-center justify-center rounded-full"
              aria-label="Clear search"
            >
              <X className="size-3" />
            </button>
          )}
        </div>
      </div>

      {/* Directory Grid - 1 col on small mobile, 2 cols on tablet, 3-4 cols on laptop/desktop */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-4 gap-4 sm:gap-5">
        {filteredReports.map((report) => {
          const Icon = report.icon;
          return (
            <Link
              key={report.id}
              href={report.href}
              className="group block focus:outline-hidden"
            >
              <Card className="h-full flex flex-col justify-between border-border/80 bg-card hover:border-primary/50 hover:bg-muted/10 hover:shadow-md transition-all rounded-xl">
                <CardHeader className="p-4 sm:p-5 pb-2">
                  <div className="flex items-center justify-between gap-2 mb-2">
                    <div className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary group-hover:scale-105 transition-transform">
                      <Icon className="size-4.5" />
                    </div>
                    {report.badge && (
                      <Badge variant={report.badgeVariant ?? "secondary"} className="text-xs px-2 py-0.5">
                        {report.badge}
                      </Badge>
                    )}
                  </div>
                  <CardTitle className="text-sm sm:text-base font-semibold text-foreground group-hover:text-primary transition-colors">
                    {report.title}
                  </CardTitle>
                  <p className="text-xs font-medium text-muted-foreground truncate">
                    {report.subtitleNp}
                  </p>
                </CardHeader>

                <CardContent className="p-4 sm:p-5 pt-1 flex-1 flex flex-col justify-between">
                  <CardDescription className="text-xs sm:text-sm text-muted-foreground leading-relaxed line-clamp-2">
                    {report.description}
                  </CardDescription>

                  <div className="mt-3.5 pt-3 border-t border-border/60 flex items-center justify-between text-xs text-muted-foreground">
                    <span className="font-mono text-xs text-muted-foreground/80">
                      {report.format}
                    </span>
                    <span className="flex items-center gap-1 font-semibold text-primary group-hover:translate-x-0.5 transition-transform">
                      Open <ArrowRight className="size-3.5" />
                    </span>
                  </div>
                </CardContent>
              </Card>
            </Link>
          );
        })}
      </div>

      {filteredReports.length === 0 && (
        <div className="text-center py-12 rounded-xl border border-dashed bg-muted/10">
          <FileText className="size-8 mx-auto text-muted-foreground/50 mb-2" />
          <h3 className="text-sm font-semibold text-foreground">No reports match your search</h3>
          <p className="text-xs text-muted-foreground mt-1">
            Try adjusting your search query or selecting a different category filter.
          </p>
        </div>
      )}
    </div>
  );
}
