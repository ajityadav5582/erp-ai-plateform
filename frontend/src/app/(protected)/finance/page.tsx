"use client";

import * as React from "react";
import Link from "next/link";
import {
  BookOpen,
  FileSpreadsheet,
  Receipt,
  Scale,
  Settings,
  ArrowRight,
  Landmark,
  Coins,
  Plus,
} from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { ListPageHeader } from "@/components/common/list-page-header";
import { useGetFinanceConfigQuery, useGetAccountsQuery } from "@/services/finance.service";

export default function FinanceDashboardPage() {
  const { data: config } = useGetFinanceConfigQuery();
  const { data: accounts } = useGetAccountsQuery();

  const bankAccounts = React.useMemo(
    () => accounts?.filter((a) => a.isBankAccount) ?? [],
    [accounts]
  );
  const cashAccounts = React.useMemo(
    () => accounts?.filter((a) => a.isCashAccount) ?? [],
    [accounts]
  );

  const navigationCards = [
    {
      title: "खाता सूची (Chart of Accounts)",
      description: "Manage 5-tier account hierarchy (Assets, Liabilities, Equity, Revenue, Expense) and sub-accounts.",
      href: "/finance/chart-of-accounts",
      icon: BookOpen,
      color: "text-blue-600 bg-blue-50 border-blue-200 dark:bg-blue-950/40 dark:border-blue-900/60 dark:text-blue-400",
      stats: `${accounts?.length ?? 0} Accounts`,
    },
    {
      title: "गोश्वारा भौचर (Journal Vouchers)",
      description: "Create and post balanced double-entry vouchers (JV, PV, RV, Contra) with dual AD/BS dates.",
      href: "/finance/vouchers",
      icon: Receipt,
      color: "text-emerald-600 bg-emerald-50 border-emerald-200 dark:bg-emerald-950/40 dark:border-emerald-900/60 dark:text-emerald-400",
      stats: "Double-Entry Ledger Posting",
    },
    {
      title: "खाता खाता (General Ledger)",
      description: "View chronological transactions and running debit/credit balances for any account.",
      href: "/finance/ledger",
      icon: FileSpreadsheet,
      color: "text-purple-600 bg-purple-50 border-purple-200 dark:bg-purple-950/40 dark:border-purple-900/60 dark:text-purple-400",
      stats: "Real-time Statement",
    },
    {
      title: "बैंक हिसाब मिलान (Bank Reconciliation)",
      description: "Reconcile GL bank and cash balances against bank statements under Nepal Accounting Standards (NAS/NFRS).",
      href: "/finance/reconciliation",
      icon: Landmark,
      color: "text-cyan-600 bg-cyan-50 border-cyan-200 dark:bg-cyan-950/40 dark:border-cyan-900/60 dark:text-cyan-400",
      stats: `${bankAccounts.length} Bank Account${bankAccounts.length === 1 ? "" : "s"}`,
    },
    {
      title: "ऋण तथा सापटी (Loans & Borrowings)",
      description: "Manage bank term loans, hire purchase, interest-only loans, overdrafts, and EMI amortization schedules.",
      href: "/finance/loans",
      icon: Coins,
      color: "text-indigo-600 bg-indigo-50 border-indigo-200 dark:bg-indigo-950/40 dark:border-indigo-900/60 dark:text-indigo-400",
      stats: "EMI & Schedule Engine",
    },
    {
      title: "वित्तीय विवरण (Financial Reports)",
      description: "Generate Trial Balance, Profit & Loss Statement, Balance Sheet, and Cash Flow compliant with NFRS/NAS.",
      href: "/finance/reports",
      icon: Scale,
      color: "text-amber-600 bg-amber-50 border-amber-200 dark:bg-amber-950/40 dark:border-amber-900/60 dark:text-amber-400",
      stats: "Trial Balance, P&L, Balance Sheet",
    },
    {
      title: "लेखा सेटिङ (Finance Configuration)",
      description: "Map default GL accounts for automated postings from Sales, Procurement, and POS.",
      href: "/finance/config",
      icon: Settings,
      color: "text-slate-600 bg-slate-50 border-slate-200 dark:bg-slate-900/40 dark:border-slate-800 dark:text-slate-400",
      stats: config?.autoPostSalesInvoices ? "Auto-posting Active" : "Manual Posting",
    },
  ];

  return (
    <div className="space-y-6 p-4 sm:p-6">
      <ListPageHeader
        title="लेखा तथा वित्त (Finance & Accounts)"
        description="Complete Double-Entry Accounting System compliant with Nepalese Accounting Standards (NAS/NFRS) & Inland Revenue Department (IRD)."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Link href="/finance/chart-of-accounts">
              <Button variant="outline" size="sm" className="h-9">
                <BookOpen className="mr-1.5 h-4 w-4 text-muted-foreground" />
                खाता सूची (CoA)
              </Button>
            </Link>
            <Link href="/finance/vouchers/new">
              <Button size="sm" className="h-9 bg-primary hover:bg-primary/90">
                <Plus className="mr-1.5 h-4 w-4" />
                नयाँ भौचर (New Voucher)
              </Button>
            </Link>
          </div>
        }
      />

      {/* Quick summary stats */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <Card className="border-l-4 border-l-blue-500 shadow-sm transition-all hover:shadow">
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle className="text-sm font-medium">कुल सक्रिय खाता (Active Accounts)</CardTitle>
            <BookOpen className="h-4 w-4 text-muted-foreground" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold font-mono tracking-tight">{accounts?.length ?? 0}</div>
            <p className="text-xs text-muted-foreground mt-1">Across 5 Master Root Groups (NFRS)</p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-emerald-500 shadow-sm transition-all hover:shadow">
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle className="text-sm font-medium">बैंक खाताहरू (Bank Accounts)</CardTitle>
            <Landmark className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold font-mono tracking-tight">{bankAccounts.length}</div>
            <p className="text-xs text-muted-foreground mt-1 truncate">
              {bankAccounts.map((b) => b.name).slice(0, 2).join(", ") || "No bank accounts"}
            </p>
          </CardContent>
        </Card>

        <Card className="border-l-4 border-l-amber-500 shadow-sm transition-all hover:shadow sm:col-span-2 lg:col-span-1">
          <CardHeader className="flex flex-row items-center justify-between pb-2">
            <CardTitle className="text-sm font-medium">नगद खाताहरू (Cash Accounts)</CardTitle>
            <Coins className="h-4 w-4 text-amber-600 dark:text-amber-400" />
          </CardHeader>
          <CardContent>
            <div className="text-2xl font-bold font-mono tracking-tight">{cashAccounts.length}</div>
            <p className="text-xs text-muted-foreground mt-1 truncate">
              {cashAccounts.map((c) => c.name).slice(0, 2).join(", ") || "No cash accounts"}
            </p>
          </CardContent>
        </Card>
      </div>

      {/* Navigation Hub */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {navigationCards.map((card) => {
          const Icon = card.icon;
          return (
            <Card
              key={card.href}
              className="group flex flex-col justify-between border transition-all duration-200 hover:border-primary/50 hover:shadow-md"
            >
              <CardHeader className="p-5 pb-3">
                <div className="flex items-center justify-between">
                  <div className={`p-2.5 rounded-lg border ${card.color}`}>
                    <Icon className="h-5 w-5" />
                  </div>
                  <span className="text-[11px] font-semibold px-2.5 py-0.5 rounded-full bg-secondary text-secondary-foreground">
                    {card.stats}
                  </span>
                </div>
                <CardTitle className="mt-3 text-base sm:text-lg font-semibold group-hover:text-primary transition-colors">
                  {card.title}
                </CardTitle>
                <CardDescription className="line-clamp-2 text-xs sm:text-sm text-muted-foreground mt-1">
                  {card.description}
                </CardDescription>
              </CardHeader>
              <CardContent className="p-5 pt-0">
                <Link href={card.href} className="w-full">
                  <Button
                    variant="outline"
                    size="sm"
                    className="w-full justify-between group-hover:border-primary group-hover:bg-primary/5 group-hover:text-primary"
                  >
                    <span>खोल्नुहोस् (Open)</span>
                    <ArrowRight className="h-4 w-4 text-muted-foreground group-hover:text-primary transition-colors" />
                  </Button>
                </Link>
              </CardContent>
            </Card>
          );
        })}
      </div>
    </div>
  );
}
