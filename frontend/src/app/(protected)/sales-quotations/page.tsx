"use client";

import * as React from "react";
import { useSearchParams, useRouter } from "next/navigation";
import {
  Plus,
  MoreVertical,
  Eye,
  Send,
  CheckCircle,
  XCircle,
  ArrowRightCircle,
  ChevronLeft,
  ChevronRight,
} from "lucide-react";
import {
  useGetQuotationsQuery,
  useSendQuotationMutation,
  useAcceptQuotationMutation,
  useRejectQuotationMutation,
  useConvertToOrderMutation,
  type SalesQuotation,
} from "@/services/sales-quotation.service";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";
import { ListPageHeader } from "@/components/common/list-page-header";
import { SalesQuotationStatusBadge } from "@/components/sales/sales-status-badge";
import { SalesDetailsSheet, type DetailField } from "@/components/sales/sales-details-sheet";
import { CreateQuotationDialog } from "@/components/sales/create-quotation-dialog";
import { formatMoney, formatDate } from "@/lib/sales-format";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { TableSkeletonRows, TableEmptyRow } from "@/components/common/table-state";

export default function SalesQuotationsPage() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const page = Number(searchParams.get("page") ?? "0");
  const [createOpen, setCreateOpen] = React.useState(false);
  const [selected, setSelected] = React.useState<SalesQuotation | null>(null);

  const { data, isLoading, isFetching } = useGetQuotationsQuery({ page, size: 20, sort: "createdAt,desc" });
  const [sendQuotation] = useSendQuotationMutation();
  const [acceptQuotation] = useAcceptQuotationMutation();
  const [rejectQuotation] = useRejectQuotationMutation();
  const [convertToOrder, { isLoading: isConverting }] = useConvertToOrderMutation();

  const quotations = data?.content ?? [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 1;
  const safeTotalPages = Math.max(totalPages, 1);

  const handleSend = async (id: number) => {
    try {
      await sendQuotation(id).unwrap();
      toast.success("Quotation marked as sent to customer");
      setSelected(null);
    } catch (err) {
      toast.error("Failed to mark quotation as sent", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleAccept = async (id: number) => {
    try {
      await acceptQuotation(id).unwrap();
      toast.success("Quotation accepted by customer");
      setSelected(null);
    } catch (err) {
      toast.error("Failed to accept quotation", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleReject = async (id: number) => {
    const reason = window.prompt("Reason for rejecting quotation (optional):") ?? "Customer declined";
    try {
      await rejectQuotation({ id, reason }).unwrap();
      toast.success("Quotation marked as rejected");
      setSelected(null);
    } catch (err) {
      toast.error("Failed to reject quotation", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleConvert = async (q: SalesQuotation) => {
    try {
      const createdOrder = await convertToOrder(q.id).unwrap();
      toast.success(`Converted to Sales Order ${createdOrder.soNumber}`);
      setSelected(null);
      router.push(`/sales-orders`);
    } catch (err) {
      toast.error("Failed to convert quotation to sales order", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const fields: DetailField[] = selected
    ? [
        { label: "Quotation #", value: selected.quotationNumber },
        { label: "Customer", value: `${selected.customerName} (${selected.customerCode})` },
        { label: "Buyer PAN", value: selected.customerPanNumber ?? "—" },
        { label: "Date", value: formatDate(selected.quotationDate) },
        { label: "Valid Until", value: selected.validUntilDate ? formatDate(selected.validUntilDate) : "—" },
        { label: "Status", value: selected.status },
        { label: "Gross Subtotal", value: formatMoney(selected.subtotalAmount, selected.currency) },
        { label: "Discount", value: formatMoney(selected.discountAmount, selected.currency) },
        { label: "VAT (13%)", value: formatMoney(selected.taxAmount, selected.currency) },
        { label: "Total Amount", value: formatMoney(selected.totalAmount, selected.currency) },
        { label: "Converted Order ID", value: selected.salesOrderId ? `#${selected.salesOrderId}` : "—" },
        ...(selected.notes ? [{ label: "Remarks", value: selected.notes, full: true }] : []),
      ]
    : [];

  const firstRowOnPage = totalElements === 0 ? 0 : page * 20 + 1;
  const lastRowOnPage = Math.min((page + 1) * 20, totalElements);
  const isFirstPage = page <= 0;
  const isLastPage = page >= safeTotalPages - 1;

  return (
    <div className="space-y-4 p-4">
      {/* Header: no subheading, title + count badge + New Quotation button */}
      <ListPageHeader
        title="Sales Quotations & Estimates"
        count={totalElements}
        countLabel="Quotations"
        actions={
          <Button
            onClick={() => setCreateOpen(true)}
            className="h-10 w-full sm:w-auto whitespace-nowrap"
          >
            <Plus className="mr-1 h-4 w-4" />New Quotation
          </Button>
        }
      />

      {/* Mobile cards */}
      <div className="md:hidden space-y-3">
        {isLoading || isFetching ? (
          <div className="h-32 flex flex-col items-center justify-center gap-2">
            <TableSkeletonRows columns={2} />
          </div>
        ) : quotations.length === 0 ? (
          <div className="h-64 flex flex-col items-center justify-center gap-2">
            <div className="flex size-12 items-center justify-center rounded-full bg-muted">
              <Plus className="size-6 text-muted-foreground" />
            </div>
            <p className="text-base font-semibold text-foreground">No quotations yet</p>
            <p className="text-sm text-muted-foreground max-w-sm">
              Raise a quotation or price estimate to share with prospective buyers.
            </p>
          </div>
        ) : (
          quotations.map((q) => (
            <Card
              key={q.id}
              className="rounded-lg border bg-card p-3 space-y-2 cursor-pointer"
              onClick={() => setSelected(q)}
            >
              <div className="flex items-start justify-between gap-2 min-w-0">
                <span className="font-mono font-medium text-primary text-sm truncate min-w-0">
                  {q.quotationNumber}
                </span>
                <SalesQuotationStatusBadge status={q.status} />
              </div>
              <div className="flex items-center gap-1 text-sm text-muted-foreground truncate min-w-0">
                <span className="font-medium truncate min-w-0">{q.customerName}</span>
                <span className="text-muted-foreground">·</span>
                <span className="font-mono truncate min-w-0">{q.customerCode}</span>
              </div>
              <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground min-w-0">
                <div className="flex items-center gap-2 min-w-0">
                  <span className="font-medium text-foreground">{formatDate(q.quotationDate)}</span>
                  <span className="text-muted-foreground">·</span>
                  <span className="text-muted-foreground">
                    {q.validUntilDate ? formatDate(q.validUntilDate) : "—"}
                  </span>
                </div>
                <span className="font-mono font-semibold tabular-nums min-w-0 text-right">
                  {formatMoney(q.totalAmount, q.currency)}
                </span>
              </div>
            </Card>
          ))
        )}
      </div>

      {/* Desktop table */}
      <div className="hidden md:block overflow-x-auto rounded-xl border border-border bg-card shadow-sm">
        <div className="rounded-md border">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Quotation #</TableHead>
                <TableHead>Customer</TableHead>
                <TableHead>Date</TableHead>
                <TableHead>Valid Until</TableHead>
                <TableHead>Status</TableHead>
                <TableHead className="text-right">Total (NPR)</TableHead>
                <TableHead className="w-10" />
              </TableRow>
            </TableHeader>
            <TableBody>
              {isLoading || isFetching ? (
                <TableSkeletonRows columns={7} />
              ) : quotations.length === 0 ? (
                <TableEmptyRow
                  columns={7}
                  title="No quotations issued yet"
                  description="Raise a quotation or price estimate to share with prospective buyers."
                />
              ) : (
                quotations.map((q) => (
                  <TableRow key={q.id}>
                    <TableCell className="font-medium">{q.quotationNumber}</TableCell>
                    <TableCell>
                      {q.customerName}
                      <span className="block text-xs text-muted-foreground">{q.customerCode}</span>
                    </TableCell>
                    <TableCell>{formatDate(q.quotationDate)}</TableCell>
                    <TableCell>{q.validUntilDate ? formatDate(q.validUntilDate) : "—"}</TableCell>
                    <TableCell>
                <span className="shrink-0 whitespace-nowrap">
                  <SalesQuotationStatusBadge status={q.status} />
                </span>
                    </TableCell>
                    <TableCell className="text-right font-medium tabular-nums">
                      {formatMoney(q.totalAmount, q.currency)}
                    </TableCell>
                    <TableCell>
                      <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                          <Button variant="ghost" size="icon">
                            <MoreVertical className="h-4 w-4" />
                          </Button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end">
                          <DropdownMenuItem onClick={() => setSelected(q)}>
                            <Eye className="mr-2 h-4 w-4" />View Details
                          </DropdownMenuItem>

                          {q.status === "DRAFT" && (
                            <DropdownMenuItem onClick={() => handleSend(q.id)}>
                              <Send className="mr-2 h-4 w-4" />Mark as Sent
                            </DropdownMenuItem>
                          )}

                          {(q.status === "DRAFT" || q.status === "SENT") && (
                            <DropdownMenuItem onClick={() => handleAccept(q.id)}>
                              <CheckCircle className="mr-2 h-4 w-4 text-emerald-600" />Mark Accepted
                            </DropdownMenuItem>
                          )}

                          {(q.status === "DRAFT" || q.status === "SENT" || q.status === "ACCEPTED") && (
                            <DropdownMenuItem
                              className="font-medium text-primary"
                              onClick={() => handleConvert(q)}
                              disabled={isConverting}
                            >
                              <ArrowRightCircle className="mr-2 h-4 w-4" />Convert to Sales Order
                            </DropdownMenuItem>
                          )}

                          {q.status !== "CONVERTED" && q.status !== "REJECTED" && (
                            <DropdownMenuItem
                              className="text-red-600"
                              onClick={() => handleReject(q.id)}
                            >
                              <XCircle className="mr-2 h-4 w-4" />Mark Rejected
                            </DropdownMenuItem>
                          )}
                        </DropdownMenuContent>
                      </DropdownMenu>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </div>
      </div>

      {/* Clean footer / pagination bar */}
      {totalElements > 0 && (
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 border-t border-border px-3 py-2.5 sm:px-4 text-xs sm:text-sm text-muted-foreground">
          <div className="tabular-nums font-medium text-foreground">
            Showing {firstRowOnPage}–{lastRowOnPage} of {totalElements} quotations
          </div>
          <div className="flex items-center justify-between sm:justify-end gap-2">
            <span className="whitespace-nowrap">
              Page {page + 1} of {safeTotalPages}
            </span>
            <div className="flex items-center gap-1">
              <Button
                variant="outline"
                size="icon"
                className="h-8 w-8 rounded-md border flex items-center justify-center disabled:opacity-40"
                onClick={() => isFirstPage || isFetching ? undefined : router.push(`/sales-quotations?page=${page - 1}`)}
                disabled={isFirstPage || isFetching}
                aria-label="Previous page"
              >
                <ChevronLeft className="size-4" />
              </Button>
              <Button
                variant="outline"
                size="icon"
                className="h-8 w-8 rounded-md border flex items-center justify-center disabled:opacity-40"
                onClick={() => isLastPage || isFetching ? undefined : router.push(`/sales-quotations?page=${page + 1}`)}
                disabled={isLastPage || isFetching}
                aria-label="Next page"
              >
                <ChevronRight className="size-4" />
              </Button>
            </div>
          </div>
        </div>
      )}

      <CreateQuotationDialog
        open={createOpen}
        onOpenChange={setCreateOpen}
      />

      <SalesDetailsSheet
        open={!!selected}
        onOpenChange={(o) => !o && setSelected(null)}
        title={selected ? `Quotation ${selected.quotationNumber}` : ""}
        subtitle={selected ? `${selected.customerName} (${selected.customerCode})` : "Formal price quotation & estimate"}
        badge={selected ? <SalesQuotationStatusBadge status={selected.status} /> : null}
        actions={
          selected ? (
            <>
              {selected.status === "DRAFT" && (
                <Button variant="outline" onClick={() => handleSend(selected.id)} className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap">
                  <Send className="mr-1.5 h-3.5 w-3.5" />Mark Sent
                </Button>
              )}
              {(selected.status === "DRAFT" || selected.status === "SENT") && (
                <Button variant="outline" className="text-emerald-600 hover:text-emerald-700 hover:bg-emerald-50 h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap" onClick={() => handleAccept(selected.id)}>
                  <CheckCircle className="mr-1.5 h-3.5 w-3.5" />Accept
                </Button>
              )}
              {(selected.status === "DRAFT" || selected.status === "SENT" || selected.status === "ACCEPTED") && (
                <Button
                  onClick={() => handleConvert(selected)}
                  disabled={isConverting}
                  className="h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap bg-blue-600 text-white hover:bg-blue-700 disabled:bg-blue-600/50 disabled:text-white"
                >
                  <ArrowRightCircle className="mr-1.5 h-4 w-4" />Convert to Order
                </Button>
              )}
              {selected.status !== "CONVERTED" && selected.status !== "REJECTED" && (
                <Button
                  variant="outline"
                  className="text-red-600 hover:text-red-700 hover:bg-red-50 h-9 sm:h-10 text-xs sm:text-sm whitespace-nowrap border-red-200"
                  onClick={() => handleReject(selected.id)}
                >
                  <XCircle className="mr-1.5 h-3.5 w-3.5" />Reject
                </Button>
              )}
            </>
          ) : null
        }
        fields={fields}
        lines={
          selected
            ? {
                headers: ["Item", "Qty", "Rate", "Disc %", "VAT %", "Net Total"],
                rows: selected.lines.map((l) => ({
                  key: String(l.id),
                  cells: [
                    `${l.itemCode} — ${l.itemName}`,
                    `${l.quantity} ${l.uomCode}`,
                    formatMoney(l.unitPrice, selected.currency),
                    l.discountPercentage ? `${l.discountPercentage}%` : "—",
                    `${l.taxRate}%`,
                    formatMoney(l.lineAmount, selected.currency),
                  ],
                })),
              }
            : undefined
        }
      />
    </div>
  );
}
