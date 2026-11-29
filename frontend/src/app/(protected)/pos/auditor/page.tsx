"use client";

import * as React from "react";
import {
  FileDown,
  FileText,
  Receipt,
  ScrollText,
  Database,
  Loader2,
  ShieldCheck,
  Calendar,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { TableSkeletonRows } from "@/components/common/table-state";
import { toast } from "sonner";
import {
  useGetAuditorBillsQuery,
  useGetAuditorVoidsQuery,
  useGetAuditorAuditTrailQuery,
  useGetAuditorCbmsLogsQuery,
  useDownloadDossierMutation,
} from "@/services/pos-auditor.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { formatPosCurrency as formatCurrency } from "@/lib/pos-format";
import { useSelectedCompany } from "@/config/company-context";
import { ReportPageHeader } from "@/components/reports/report-page-header";

const TABS = [
  { id: "bills", label: "Sales Book Ledger", icon: Receipt },
  { id: "voids", label: "Voided Invoices", icon: FileText },
  { id: "audit-trail", label: "Audit Trail", icon: ScrollText },
  { id: "cbms-logs", label: "CBMS Sync Logs", icon: Database },
  { id: "dossier", label: "Dossier Download", icon: FileDown },
];

export default function PosAuditorPage() {
  const selectedCompany = useSelectedCompany();
  const [activeTab, setActiveTab] = React.useState("bills");
  const [fromDate, setFromDate] = React.useState<string | null>(null);
  const [toDate, setToDate] = React.useState<string | null>(null);
  const [downloadDossier, { isLoading: isDownloading }] = useDownloadDossierMutation();

  const queryParams = {
    companyId: selectedCompany?.id ?? 1,
    from: fromDate ?? undefined,
    to: toDate ?? undefined,
  };

  const handleDownload = async () => {
    try {
      const blob = await downloadDossier(queryParams).unwrap();
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = "tax-inspector-dossier.zip";
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
      toast.success("Tax Inspector Dossier downloaded successfully.");
    } catch (error) {
      toast.error(getApiErrorMessage(error));
    }
  };

  return (
    <div className="flex flex-1 flex-col space-y-6 p-4 sm:p-6 lg:p-8">
      {/* Header */}
      <ReportPageHeader
        title="Tax Auditor Portal"
        subtitleNp="कर अधिकृत अडिट तथा सिबीएमएस"
        description="Official Inland Revenue Department (IRD) tax inspector verification suite: sales registers, voids, and audit logs."
        badgeText="IRD Inspection"
        badgeVariant="default"
        icon={ShieldCheck}
        companyName={selectedCompany?.name}
        companyType={selectedCompany?.businessType}
        actions={
          <Button
            size="sm"
            onClick={handleDownload}
            disabled={isDownloading}
            className="h-10 gap-2 text-xs sm:text-sm font-semibold shadow-xs px-4"
          >
            {isDownloading ? (
              <Loader2 className="size-4 animate-spin" />
            ) : (
              <FileDown className="size-4" />
            )}
            <span>Download Dossier ZIP</span>
          </Button>
        }
      />

      {/* Tabs Bar - Scrollable on mobile */}
      <div className="flex items-center gap-2 overflow-x-auto pb-1 scrollbar-none border-b border-border">
        {TABS.map((tab) => {
          const Icon = tab.icon;
          const isActive = activeTab === tab.id;
          return (
            <Button
              key={tab.id}
              variant={isActive ? "default" : "ghost"}
              size="sm"
              className={`h-9 sm:h-10 gap-2 text-xs sm:text-sm font-medium rounded-lg shrink-0 transition-colors px-3 sm:px-4 ${
                isActive ? "shadow-xs font-semibold" : "text-muted-foreground hover:text-foreground"
              }`}
              onClick={() => setActiveTab(tab.id)}
            >
              <Icon className="size-4" />
              <span>{tab.label}</span>
            </Button>
          );
        })}
      </div>

      {/* Date Filter Bar */}
      {activeTab !== "dossier" && (
        <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-border bg-card p-4 sm:p-5 shadow-xs">
          <div className="flex flex-wrap items-center gap-3 text-xs sm:text-sm">
            <span className="font-medium text-muted-foreground flex items-center gap-1.5 uppercase tracking-wider text-xs">
              <Calendar className="size-4" /> Filter Period:
            </span>
            <div className="flex items-center gap-2">
              <Input
                type="date"
                value={fromDate ?? ""}
                onChange={(e) => setFromDate(e.target.value || null)}
                className="h-9 w-36 sm:w-40 text-xs sm:text-sm"
              />
              <span className="text-muted-foreground text-xs sm:text-sm">to</span>
              <Input
                type="date"
                value={toDate ?? ""}
                onChange={(e) => setToDate(e.target.value || null)}
                className="h-9 w-36 sm:w-40 text-xs sm:text-sm"
              />
            </div>
            {(fromDate || toDate) && (
              <Button
                variant="ghost"
                size="sm"
                onClick={() => {
                  setFromDate(null);
                  setToDate(null);
                }}
                className="h-9 text-xs sm:text-sm px-3 text-muted-foreground hover:text-foreground"
              >
                Clear
              </Button>
            )}
          </div>

          <div className="text-xs text-muted-foreground">
            Scoping: <strong className="text-foreground">{selectedCompany?.name ?? "Company #1"}</strong>
          </div>
        </div>
      )}

      {/* Tab Contents */}
      <div>
        {activeTab === "bills" && (
          <AuditorBillsTab queryParams={queryParams} />
        )}
        {activeTab === "voids" && (
          <AuditorVoidsTab queryParams={queryParams} />
        )}
        {activeTab === "audit-trail" && (
          <AuditorAuditTrailTab queryParams={queryParams} />
        )}
        {activeTab === "cbms-logs" && (
          <AuditorCbmsLogsTab queryParams={queryParams} />
        )}
        {activeTab === "dossier" && (
          <div className="text-center py-12 rounded-xl border border-dashed bg-card/50">
            <div className="flex size-14 items-center justify-center rounded-2xl bg-primary/10 text-primary mx-auto mb-4">
              <FileDown className="size-7" />
            </div>
            <h3 className="mb-1 text-base sm:text-lg font-bold text-foreground">
              Official Tax Inspector Dossier
            </h3>
            <p className="mb-4 text-xs sm:text-sm text-muted-foreground max-w-md mx-auto">
              Download complete statutory inspection archive formatted as a ZIP package containing all verified records:
            </p>
            <div className="max-w-sm mx-auto text-left rounded-lg bg-muted/40 p-3.5 mb-6 text-xs text-muted-foreground space-y-1.5 border">
              <div className="flex items-center gap-2">
                <Badge variant="outline" className="text-[10px]">CSV</Badge>
                <span>Sales Book CSV — all bills with buyer PAN & VAT breakdown</span>
              </div>
              <div className="flex items-center gap-2">
                <Badge variant="outline" className="text-[10px]">CSV</Badge>
                <span>Credit Notes CSV — voided invoices with return amounts</span>
              </div>
              <div className="flex items-center gap-2">
                <Badge variant="outline" className="text-[10px]">CSV</Badge>
                <span>Audit Log CSV — every inspection request and hash</span>
              </div>
            </div>
            <Button
              onClick={handleDownload}
              disabled={isDownloading}
              size="default"
              className="h-10 px-5 text-xs font-semibold shadow-xs"
            >
              {isDownloading ? (
                <Loader2 className="mr-2 size-4 animate-spin" />
              ) : (
                <FileDown className="mr-2 size-4" />
              )}
              Download Dossier Package (.zip)
            </Button>
          </div>
        )}
      </div>
    </div>
  );
}

function AuditorBillsTab({ queryParams }: { queryParams: { companyId: number; from?: string; to?: string } }) {
  const { data, isLoading } = useGetAuditorBillsQuery(queryParams);
  const bills = data?.bills ?? [];
  const gaps = data?.gaps ?? [];

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between text-xs sm:text-sm text-muted-foreground">
        <span>{bills.length} bills · {gaps.length} sequence gaps</span>
        <span className="sm:hidden text-primary font-medium text-xs">Scroll horizontally ➔</span>
      </div>
      <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          {isLoading ? (
            <TableSkeletonRows columns={8} rows={5} />
          ) : (
            <Table className="min-w-[850px] text-sm">
              <TableHeader className="bg-muted/50 sticky top-0 backdrop-blur">
                <TableRow className="border-b border-border">
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Bill No</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Date</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Buyer Name</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">PAN</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Total</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Taxable</TableHead>
                  <TableHead className="text-right font-semibold text-xs uppercase tracking-wider px-4 h-11 w-28 text-amber-600 dark:text-amber-400">VAT (13%)</TableHead>
                  <TableHead className="text-center font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-24">Status</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {bills.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={8} className="h-32 text-center text-muted-foreground">
                      No bills recorded in this period.
                    </TableCell>
                  </TableRow>
                ) : (
                  bills.map((bill) => (
                    <TableRow key={bill.billNumber} className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3.5 px-4 font-mono font-semibold text-foreground">{bill.billNumber}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">{bill.billDate}</TableCell>
                      <TableCell className="py-3.5 px-4 max-w-[180px] truncate font-medium text-foreground">{bill.buyerName}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">{bill.buyerPan || "—"}</TableCell>
                      <TableCell className="py-3.5 px-4 text-right font-semibold text-foreground">{formatCurrency(bill.total)}</TableCell>
                      <TableCell className="py-3.5 px-4 text-right font-medium text-foreground">{formatCurrency(bill.taxable)}</TableCell>
                      <TableCell className="py-3.5 px-4 text-right font-semibold text-amber-600 dark:text-amber-400">{formatCurrency(bill.vat)}</TableCell>
                      <TableCell className="py-3.5 px-4 text-center">
                        {bill.gap ? (
                          <Badge variant="destructive" className="text-xs px-2 py-0.5">GAP</Badge>
                        ) : (
                          <Badge variant="secondary" className="text-xs px-2 py-0.5">{bill.status ?? "OK"}</Badge>
                        )}
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          )}
        </div>
      </div>
    </div>
  );
}

function AuditorVoidsTab({ queryParams }: { queryParams: { companyId: number; from?: string; to?: string } }) {
  const { data, isLoading } = useGetAuditorVoidsQuery(queryParams);
  const voids = data ?? [];

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between text-xs sm:text-sm text-muted-foreground">
        <span>{voids.length} voided invoices / returns</span>
        <span className="sm:hidden text-primary font-medium text-xs">Scroll horizontally ➔</span>
      </div>
      <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          {isLoading ? (
            <TableSkeletonRows columns={8} rows={5} />
          ) : (
            <Table className="min-w-[850px] text-sm">
              <TableHeader className="bg-muted/50 sticky top-0 backdrop-blur">
                <TableRow className="border-b border-border">
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Credit Note No</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Date</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Buyer Name</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">PAN</TableHead>
                  <TableHead className="text-right font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Return Amount</TableHead>
                  <TableHead className="text-right font-semibold text-xs uppercase tracking-wider px-4 h-11 w-28 text-amber-600 dark:text-amber-400">VAT</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Reason</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-36">Cancelled At</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {voids.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={8} className="h-32 text-center text-muted-foreground">
                      No voided bills recorded.
                    </TableCell>
                  </TableRow>
                ) : (
                  voids.map((v) => (
                    <TableRow key={v.creditNoteNo} className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3.5 px-4 font-mono font-semibold text-foreground">{v.creditNoteNo}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">{v.billDate}</TableCell>
                      <TableCell className="py-3.5 px-4 max-w-[180px] truncate font-medium text-foreground">{v.buyerName}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">{v.buyerPan || "—"}</TableCell>
                      <TableCell className="py-3.5 px-4 text-right font-semibold text-foreground">{formatCurrency(v.returnAmount)}</TableCell>
                      <TableCell className="py-3.5 px-4 text-right font-semibold text-amber-600 dark:text-amber-400">{formatCurrency(v.vat)}</TableCell>
                      <TableCell className="py-3.5 px-4 text-muted-foreground truncate max-w-[150px]">{v.reason}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground text-xs">{v.cancelledAt || "—"}</TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          )}
        </div>
      </div>
    </div>
  );
}

function AuditorAuditTrailTab({ queryParams }: { queryParams: { companyId: number; from?: string; to?: string } }) {
  const { data, isLoading } = useGetAuditorAuditTrailQuery(queryParams);
  const logs = data ?? [];

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between text-xs sm:text-sm text-muted-foreground">
        <span>{logs.length} audit log entries</span>
        <span className="sm:hidden text-primary font-medium text-xs">Scroll horizontally ➔</span>
      </div>
      <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          {isLoading ? (
            <TableSkeletonRows columns={7} rows={8} />
          ) : (
            <Table className="min-w-[850px] text-sm">
              <TableHeader className="bg-muted/50 sticky top-0 backdrop-blur">
                <TableRow className="border-b border-border">
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-20">ID</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-36">Time</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">User</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Action</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Entity</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-28">Entity ID</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-36">IP Address</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {logs.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={7} className="h-32 text-center text-muted-foreground">
                      No audit trail logs recorded yet.
                    </TableCell>
                  </TableRow>
                ) : (
                  logs.map((log) => (
                    <TableRow key={log.id} className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">{log.id}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground text-xs">{log.createdAt}</TableCell>
                      <TableCell className="py-3.5 px-4 font-semibold text-foreground">{log.userName}</TableCell>
                      <TableCell className="py-3.5 px-4">
                        <Badge variant="outline" className="text-xs px-2 py-0.5">{log.actionType}</Badge>
                      </TableCell>
                      <TableCell className="py-3.5 px-4 text-muted-foreground font-medium">{log.entityName}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">{log.entityId}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground text-xs">{log.ipAddress}</TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          )}
        </div>
      </div>
    </div>
  );
}

function AuditorCbmsLogsTab({ queryParams }: { queryParams: { companyId: number; from?: string; to?: string } }) {
  const { data, isLoading } = useGetAuditorCbmsLogsQuery(queryParams);
  const logs = data ?? [];

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between text-xs sm:text-sm text-muted-foreground">
        <span>{logs.length} CBMS sync entries</span>
        <span className="sm:hidden text-primary font-medium text-xs">Scroll horizontally ➔</span>
      </div>
      <div className="rounded-xl border border-border bg-card shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          {isLoading ? (
            <TableSkeletonRows columns={6} rows={5} />
          ) : (
            <Table className="min-w-[850px] text-sm">
              <TableHeader className="bg-muted/50 sticky top-0 backdrop-blur">
                <TableRow className="border-b border-border">
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Invoice No</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-24">Code</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11">Response Details</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Sale Time</TableHead>
                  <TableHead className="font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-32">Sync Time</TableHead>
                  <TableHead className="text-center font-semibold text-foreground text-xs uppercase tracking-wider px-4 h-11 w-24">Status</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {logs.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={6} className="h-32 text-center text-muted-foreground">
                      No CBMS sync log entries found.
                    </TableCell>
                  </TableRow>
                ) : (
                  logs.map((log) => (
                    <TableRow key={log.invoiceNumber} className="hover:bg-muted/30 transition-colors">
                      <TableCell className="py-3.5 px-4 font-mono font-semibold text-foreground">{log.invoiceNumber}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground">{log.responseCode}</TableCell>
                      <TableCell className="py-3.5 px-4 max-w-xs truncate text-muted-foreground" title={log.responseBody}>
                        {log.responseBody || "—"}
                      </TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground text-xs">{log.saleTime}</TableCell>
                      <TableCell className="py-3.5 px-4 font-mono text-muted-foreground text-xs">{log.syncTime}</TableCell>
                      <TableCell className="py-3.5 px-4 text-center">
                        <Badge
                          variant={log.status === "FAILED" ? "destructive" : "secondary"}
                          className="text-xs px-2 py-0.5"
                        >
                          {log.status}
                        </Badge>
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          )}
        </div>
      </div>
    </div>
  );
}
