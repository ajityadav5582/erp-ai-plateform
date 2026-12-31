"use client";

import * as React from "react";
import Link from "next/link";
import {
  ArrowRight,
  Banknote,
  CalendarCheck2,
  Coins,
  Settings,
  Users,
} from "lucide-react";
import { ListPageHeader } from "@/components/common/list-page-header";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { formatMoney } from "@/lib/format";
import { adToBs, BS_MONTH_NAMES_EN, todayISO } from "@/lib/nepali-date";
import { useHrAccess } from "@/hooks/use-hr-access";
import {
  useGetEmployeesQuery,
  useGetLoansQuery,
  useGetPayrollConfigQuery,
  useGetPayrollRunsQuery,
} from "@/services/hr.service";

export default function HrOverviewPage() {
  const { canViewHr, canManageHr } = useHrAccess();
  const currentBs = React.useMemo(() => adToBs(todayISO()), []);

  const { data: employees = [], isLoading: loadingEmp } = useGetEmployeesQuery(
    undefined,
    { skip: !canViewHr }
  );
  const { data: loans = [], isLoading: loadingLoans } = useGetLoansQuery(
    undefined,
    { skip: !canViewHr }
  );
  const { data: runs = [], isLoading: loadingRuns } = useGetPayrollRunsQuery(
    { bsYear: currentBs.year, bsMonth: currentBs.month },
    { skip: !canViewHr }
  );
  const { data: config } = useGetPayrollConfigQuery(undefined, {
    skip: !canViewHr,
  });

  if (!canViewHr) {
    return (
      <div className="p-6">
        <Card>
          <CardHeader>
            <CardTitle>HR &amp; Payroll</CardTitle>
            <CardDescription>
              You do not have permission to view HR &amp; Payroll records.
            </CardDescription>
          </CardHeader>
        </Card>
      </div>
    );
  }

  const activeEmployees = employees.filter((e) => e.status === "ACTIVE").length;
  const pendingLoans = loans.filter(
    (l) => l.status === "REQUESTED" || l.status === "APPROVED"
  );
  const activeLoans = loans.filter((l) => l.status === "DISBURSED");
  const latestRun = runs[0] ?? null;

  return (
    <div className="space-y-6 p-4 sm:p-6 lg:p-8">
      <ListPageHeader
        title="HR & Payroll"
        description={`Current BS Period: ${currentBs.year} ${BS_MONTH_NAMES_EN[currentBs.month]}`}
        actions={
          canManageHr ? (
            <div className="flex flex-wrap gap-2">
              <Button variant="outline" asChild>
                <Link href="/hr/settings">
                  <Settings className="mr-2 h-4 w-4" />
                  Payroll Settings
                </Link>
              </Button>
              <Button asChild>
                <Link href="/hr/payroll-runs">
                  <Banknote className="mr-2 h-4 w-4" />
                  Payroll Runs
                </Link>
              </Button>
            </div>
          ) : null
        }
      />

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardHeader className="pb-2">
            <CardDescription>Active Employees</CardDescription>
            <CardTitle className="text-2xl">
              {loadingEmp ? "…" : activeEmployees}
            </CardTitle>
          </CardHeader>
          <CardContent className="text-xs text-muted-foreground">
            {employees.length} total employee records
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <CardDescription>Advances &amp; Loans</CardDescription>
            <CardTitle className="text-2xl">
              {loadingLoans ? "…" : activeLoans.length}
            </CardTitle>
          </CardHeader>
          <CardContent className="text-xs text-muted-foreground">
            {pendingLoans.length} awaiting approval / disbursement
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <CardDescription>
              {BS_MONTH_NAMES_EN[currentBs.month]} {currentBs.year} Payroll
            </CardDescription>
            <CardTitle className="text-2xl">
              {loadingRuns
                ? "…"
                : latestRun
                  ? formatMoney(latestRun.totalNet, "NPR")
                  : "Not Created"}
            </CardTitle>
          </CardHeader>
          <CardContent className="flex items-center gap-2 text-xs text-muted-foreground">
            {latestRun ? (
              <>
                <Badge variant="outline">{latestRun.status}</Badge>
                <span>{latestRun.runNumber}</span>
              </>
            ) : (
              <span>Start a draft run for this month</span>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <CardDescription>Statutory Setup</CardDescription>
            <CardTitle className="text-lg">
              {config?.enableSsf ? "SSF Enabled" : config?.enableEpf ? "EPF Enabled" : "Custom"}
            </CardTitle>
          </CardHeader>
          <CardContent className="text-xs text-muted-foreground">
            {config?.salaryExpenseAccountId && config?.salaryPayableAccountId
              ? "GL accounts mapped"
              : "Map GL accounts in Settings before approval"}
          </CardContent>
        </Card>
      </div>

      <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
        {[
          {
            title: "Employees",
            desc: "Manage staff profiles, PAN/SSF details, salary structures, and ERP user links.",
            href: "/hr/employees",
            icon: Users,
          },
          {
            title: "Attendance & Leave",
            desc: "Enter monthly present days, unpaid leave, and overtime hours or import CSV.",
            href: "/hr/attendance",
            icon: CalendarCheck2,
          },
          {
            title: "Advances & Loans",
            desc: "Request, approve, and disburse staff advances with EMI recovery schedules.",
            href: "/hr/loans",
            icon: Coins,
          },
          {
            title: "Payroll Runs",
            desc: "Calculate SST/TDS & SSF, approve accrual JVs, and disburse net salaries.",
            href: "/hr/payroll-runs",
            icon: Banknote,
          },
          {
            title: "Payroll Settings",
            desc: "Configure statutory rates, GL account mappings, salary heads, and FY tax slabs.",
            href: "/hr/settings",
            icon: Settings,
          },
        ].map((item) => (
          <Card key={item.href} className="flex flex-col justify-between">
            <CardHeader>
              <div className="flex items-center gap-2">
                <item.icon className="h-5 w-5 text-primary" />
                <CardTitle className="text-base">{item.title}</CardTitle>
              </div>
              <CardDescription>{item.desc}</CardDescription>
            </CardHeader>
            <CardContent>
              <Button variant="outline" size="sm" asChild>
                <Link href={item.href}>
                  Open
                  <ArrowRight className="ml-2 h-3.5 w-3.5" />
                </Link>
              </Button>
            </CardContent>
          </Card>
        ))}
      </div>
    </div>
  );
}
