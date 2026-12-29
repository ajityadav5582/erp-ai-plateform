"use client";

import { useMemo } from "react";
import { XCircle } from "lucide-react";
import {
  useGetRequisitionQuery,
  formatRequisitionStatus,
  type Requisition,
} from "@/services/purchase-requisition.service";
import { useGetBranchesQuery } from "@/services/branch.service";
import {
  RequisitionLineStatusBadge,
  RequisitionPriorityBadge,
  RequisitionStatusBadge,
} from "@/components/requisitions/requisition-status-badge";

import {
  Sheet,
  SheetContent,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Button } from "@/components/ui/button";

interface RequisitionDetailsSheetProps {
  requisitionId: number | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

function formatMoney(value: number, currency: string): string {
  return `${currency} ${Number(value).toLocaleString(undefined, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;
}

function formatQuantity(value: number): string {
  return Number(value).toLocaleString(undefined, {
    maximumFractionDigits: 6,
  });
}

function formatTimestamp(value: string | null): string {
  if (!value) return "—";
  return new Date(value).toLocaleString();
}

function DetailRow({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-3 py-2 text-sm border-b last:border-b-0">
      <span className="font-medium text-muted-foreground min-w-0 truncate">{label}</span>
      <span className="text-right font-medium text-foreground tabular-nums min-w-0 overflow-hidden">
        {value}
      </span>
    </div>
  );
}

/**
 * Read-only view of a requisition.
 * Pinned header with always-visible close button, scrollable body, sticky tabs,
 * clean key-value summary rows, and zero horizontal overflow on mobile.
 */
export function RequisitionDetailsSheet({
  requisitionId,
  open,
  onOpenChange,
}: RequisitionDetailsSheetProps) {
  const { data, isLoading, error } = useGetRequisitionQuery(requisitionId ?? 0, {
    skip: !requisitionId || !open,
  });

  const { data: branchData } = useGetBranchesQuery(
    { page: 0, size: 100, status: "ACTIVE", sort: "branchName,asc" },
    { skip: !open }
  );
  const branchNameById = useMemo(
    () =>
      new Map(
        (branchData?.content ?? []).map((branch) => [branch.id, branch.branchName])
      ),
    [branchData]
  );

  const requisition = data as Requisition | undefined;
  const branchName = requisition
    ? branchNameById.get(requisition.branchId)
    : undefined;

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent
        showCloseButton={false}
        className="flex w-full flex-col overflow-hidden sm:max-w-xl max-h-[90dvh]"
      >
        {/* Pinned Header */}
        <div className="shrink-0 sticky top-0 z-30 border-b border-border bg-background px-4 py-3 sm:px-6 sm:py-4">
          <div className="flex items-center justify-between gap-2 pr-4">
            <div className="min-w-0 flex-1 items-center gap-2 pr-4 text-left">
              <SheetTitle className="truncate text-base font-semibold sm:text-lg leading-none">
                {requisition?.prNumber ?? "Requisition"}
              </SheetTitle>
              <SheetDescription className="mt-0.5 truncate text-xs sm:text-sm">
                {requisition
                  ? `Raised on ${requisition.requestDate}${
                      requisition.requestDateNp
                        ? ` (${requisition.requestDateNp} BS)`
                        : ""
                    } · ${branchName ?? `Branch #${requisition.branchId}`}`
                  : "Loading requisition details..."}
              </SheetDescription>
            </div>
            <Button
              type="button"
              variant="ghost"
              size="icon"
              className="h-9 w-9 shrink-0 rounded-md border border-input flex items-center justify-center hover:bg-muted text-muted-foreground hover:text-foreground"
              onClick={() => onOpenChange(false)}
              aria-label="Close"
            >
              <XCircle className="size-4" />
            </Button>
          </div>
        </div>

        {/* Scrollable Body */}
        <div className="flex-1 min-h-0 overflow-y-auto overflow-x-hidden px-4 py-3 sm:px-6 sm:py-4 space-y-3">
          {isLoading && (
            <div className="space-y-3">
              <div className="h-5 w-48 animate-pulse rounded bg-muted" />
              <div className="h-4 w-64 animate-pulse rounded bg-muted" />
              <div className="h-28 w-full animate-pulse rounded bg-muted" />
              <div className="h-64 w-full animate-pulse rounded bg-muted" />
            </div>
          )}

          {error && (
            <p className="text-sm text-destructive">
              Could not load this requisition.
            </p>
          )}

          {requisition && (
            <>
              <div className="mb-4 flex flex-wrap gap-2">
                <RequisitionStatusBadge status={requisition.status} />
                <RequisitionPriorityBadge priority={requisition.priority} />
              </div>

              <Tabs defaultValue="lines">
                <TabsList
                  className="sticky top-0 z-20 w-full mb-2 bg-background pb-1 border-b border-border/50"
                >
                  <TabsTrigger value="lines" className="flex-1">
                    Lines
                  </TabsTrigger>
                  <TabsTrigger value="approvals" className="flex-1">
                    Approvals
                  </TabsTrigger>
                  <TabsTrigger value="history" className="flex-1">
                    History
                  </TabsTrigger>
                </TabsList>

                <TabsContent value="lines" className="mt-4 space-y-4">
                  <div className="divide-y divide-border/60 rounded-lg border bg-card p-3 sm:p-4">
                    <DetailRow label="Currency" value={requisition.currency} />
                    <DetailRow
                      label="Estimated Total"
                      value={formatMoney(
                        requisition.estimatedTotalAmount,
                        requisition.currency
                      )}
                    />
                    <DetailRow
                      label="Approved Total"
                      value={formatMoney(
                        requisition.approvedTotalAmount,
                        requisition.currency
                      )}
                    />
                    <DetailRow
                      label="Ordered Total"
                      value={formatMoney(
                        requisition.orderedTotalAmount,
                        requisition.currency
                      )}
                    />
                    <DetailRow
                      label="Outstanding"
                      value={formatMoney(
                        requisition.outstandingValue,
                        requisition.currency
                      )}
                    />
                    <DetailRow
                      label="Required By"
                      value={requisition.requiredByDate ?? "—"}
                    />
                    {requisition.justification && (
                      <DetailRow
                        label="Justification"
                        value={requisition.justification}
                      />
                    )}
                    {requisition.warehouseName && (
                      <DetailRow
                        label="Receiving Warehouse"
                        value={`${requisition.warehouseName} (${requisition.warehouseCode})`}
                      />
                    )}
                  </div>

                  <div className="overflow-hidden rounded-lg border border-border">
                    <Table>
                      <TableHeader className="bg-muted/40">
                        <TableRow>
                          <TableHead>#</TableHead>
                          <TableHead>Item</TableHead>
                          <TableHead className="text-right">Requested</TableHead>
                          <TableHead className="text-right">Approved</TableHead>
                          <TableHead className="text-right">Ordered</TableHead>
                          <TableHead>Status</TableHead>
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {requisition.lines.map((line) => (
                          <TableRow key={line.id}>
                            <TableCell className="text-sm text-muted-foreground">
                              {line.lineNumber}
                            </TableCell>
                            <TableCell>
                              <p className="font-medium text-foreground">
                                {line.itemName}
                              </p>
                              <p className="text-xs text-muted-foreground">
                                {line.itemCode} · {line.uomCode}
                              </p>
                            </TableCell>
                            <TableCell className="text-right text-sm">
                              {formatQuantity(line.requestedQuantity)}
                            </TableCell>
                            <TableCell className="text-right text-sm">
                              {formatQuantity(line.approvedQuantity)}
                            </TableCell>
                            <TableCell className="text-right text-sm">
                              {formatQuantity(line.orderedQuantity)}
                            </TableCell>
                            <TableCell>
                              <RequisitionLineStatusBadge status={line.status} />
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </div>
                </TabsContent>

                <TabsContent value="approvals" className="mt-4 space-y-3">
                  {requisition.approvals.length === 0 ? (
                    <p className="py-8 text-center text-sm text-muted-foreground">
                      Not submitted yet. The approval chain is built when the
                      requisition is submitted.
                    </p>
                  ) : (
                    requisition.approvals.map((step) => (
                      <div
                        key={step.id}
                        className="rounded-lg border border-border p-3"
                      >
                        <div className="flex items-center justify-between">
                          <p className="text-sm font-medium text-foreground">
                            Step {step.sequenceNo}:{" "}
                            {step.approverRole ?? `User #${step.approverId}`}
                          </p>
                          <span className="text-xs font-medium text-muted-foreground">
                            {step.action.replace(/_/g, " ")}
                          </span>
                        </div>
                        {step.amountThreshold !== null && (
                          <p className="mt-1 text-xs text-muted-foreground">
                            Applies from{" "}
                            {formatMoney(step.amountThreshold, requisition.currency)}
                          </p>
                        )}
                        {step.actedAt && (
                          <p className="mt-1 text-xs text-muted-foreground">
                            Decided by {step.actedBy} on{" "}
                            {formatTimestamp(step.actedAt)}
                          </p>
                        )}
                        {step.comments && (
                          <p className="mt-2 rounded bg-muted/50 p-2 text-xs text-foreground">
                            {step.comments}
                          </p>
                        )}
                      </div>
                    ))
                  )}
                </TabsContent>

                <TabsContent value="history" className="mt-4 space-y-3">
                  {requisition.statusHistory.length === 0 ? (
                    <p className="py-8 text-center text-sm text-muted-foreground">
                      No transitions recorded yet.
                    </p>
                  ) : (
                    requisition.statusHistory.map((entry) => (
                      <div
                        key={entry.id}
                        className="border-l-2 border-border pl-3"
                      >
                        <p className="text-sm text-foreground">
                          {entry.fromStatus
                            ? `${formatRequisitionStatus(entry.fromStatus)} → ${formatRequisitionStatus(entry.toStatus)}`
                            : `Created as ${formatRequisitionStatus(entry.toStatus)}`}
                        </p>
                        <p className="text-xs text-muted-foreground">
                          {formatTimestamp(entry.changedAt)}
                          {entry.changedBy ? ` by ${entry.changedBy}` : ""}
                        </p>
                        {entry.reason && (
                          <p className="mt-1 text-xs text-muted-foreground">
                            {entry.reason}
                          </p>
                        )}
                      </div>
                    ))
                  )}
                </TabsContent>
              </Tabs>
            </>
          )}
        </div>
      </SheetContent>
    </Sheet>
  );
}
