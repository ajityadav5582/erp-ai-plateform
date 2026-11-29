"use client";

import * as React from "react";
import Link from "next/link";
import {
  Plus,
  Receipt,
  CheckCircle2,
  XCircle,
  Clock,
  Eye,
  AlertTriangle,
  RotateCcw,
  MoreVertical,
  Calendar,
} from "lucide-react";
import {
  useGetJournalVouchersQuery,
  usePostJournalVoucherMutation,
  useCancelJournalVoucherMutation,
  useReverseJournalVoucherMutation,
  type JournalVoucher,
  type JournalVoucherType,
  type JournalVoucherStatus,
  VOUCHER_TYPES,
  VOUCHER_TYPE_LABELS,
  VOUCHER_STATUSES,
  VOUCHER_STATUS_LABELS,
} from "@/services/finance.service";
import { ListPageHeader } from "@/components/common/list-page-header";
import { ListToolbar } from "@/components/common/list-toolbar";
import { ListPagination } from "@/components/common/list-pagination";
import {
  TableEmptyRow,
  TableSkeletonRows,
} from "@/components/common/table-state";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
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
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogFooter,
} from "@/components/ui/dialog";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";

const COLUMNS = 7;

export default function JournalVouchersPage() {
  const [page, setPage] = React.useState(0);
  const [pageSize, setPageSize] = React.useState(15);
  const [selectedType, setSelectedType] = React.useState<string>("ALL");
  const [selectedStatus, setSelectedStatus] = React.useState<string>("ALL");
  const [searchTerm, setSearchTerm] = React.useState("");

  // Modals
  const [viewVoucher, setViewVoucher] = React.useState<JournalVoucher | null>(null);
  const [cancelModalVoucher, setCancelModalVoucher] = React.useState<JournalVoucher | null>(null);
  const [cancelReason, setCancelReason] = React.useState("");
  const [reverseModalVoucher, setReverseModalVoucher] = React.useState<JournalVoucher | null>(null);
  const [reverseReason, setReverseReason] = React.useState("");
  const [reversalDate, setReversalDate] = React.useState(new Date().toISOString().split("T")[0]);

  // Queries
  const {
    data: voucherData,
    isLoading,
    isFetching,
    refetch,
  } = useGetJournalVouchersQuery({
    page,
    size: pageSize,
    voucherType: selectedType === "ALL" ? undefined : (selectedType as JournalVoucherType),
    status: selectedStatus === "ALL" ? undefined : (selectedStatus as JournalVoucherStatus),
  });

  // Mutations
  const [postVoucher, { isLoading: posting }] = usePostJournalVoucherMutation();
  const [cancelVoucher, { isLoading: cancelling }] = useCancelJournalVoucherMutation();
  const [reverseVoucher, { isLoading: reversing }] = useReverseJournalVoucherMutation();

  const handlePost = async (voucher: JournalVoucher) => {
    try {
      await postVoucher(voucher.id).unwrap();
      toast.success(`भौचर ${voucher.voucherNumber} खातामा प्रविष्टि भयो (Voucher posted to GL)`);
      if (viewVoucher?.id === voucher.id) {
        setViewVoucher(null);
      }
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to post voucher"));
    }
  };

  const handleCancel = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!cancelModalVoucher) return;
    if (!cancelReason.trim()) {
      toast.error("Cancellation reason is mandatory for audit compliance");
      return;
    }
    try {
      await cancelVoucher({
        id: cancelModalVoucher.id,
        reason: cancelReason.trim(),
      }).unwrap();
      toast.success(`भौचर ${cancelModalVoucher.voucherNumber} रद्द गरियो (Voucher cancelled)`);
      setCancelModalVoucher(null);
      setCancelReason("");
      if (viewVoucher?.id === cancelModalVoucher.id) {
        setViewVoucher(null);
      }
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to cancel voucher"));
    }
  };

  const handleReverse = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reverseModalVoucher) return;
    if (!reverseReason.trim()) {
      toast.error("उल्टो गर्नुको कारण अनिवार्य छ (Reversal reason is mandatory for audit trail compliance)");
      return;
    }
    try {
      const res = await reverseVoucher({
        id: reverseModalVoucher.id,
        body: {
          reversalDate: reversalDate || undefined,
          reason: reverseReason.trim(),
        },
      }).unwrap();
      toast.success(
        `भौचर ${reverseModalVoucher.voucherNumber} को उल्टो भौचर ${res.voucherNumber} सिर्जना भयो (Reversal voucher posted)`
      );
      setReverseModalVoucher(null);
      setReverseReason("");
      if (viewVoucher?.id === reverseModalVoucher.id) {
        setViewVoucher(null);
      }
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to reverse voucher"));
    }
  };

  const getStatusBadge = (status: JournalVoucherStatus) => {
    switch (status) {
      case "POSTED":
        return (
          <Badge className="bg-emerald-100 text-emerald-800 hover:bg-emerald-100 border-emerald-200 dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800">
            <CheckCircle2 className="w-3 h-3 mr-1" />
            Posted
          </Badge>
        );
      case "DRAFT":
        return (
          <Badge variant="outline" className="text-amber-700 bg-amber-50 border-amber-200 dark:bg-amber-950/60 dark:text-amber-300 dark:border-amber-800">
            <Clock className="w-3 h-3 mr-1" />
            Draft
          </Badge>
        );
      case "CANCELLED":
        return (
          <Badge variant="destructive" className="bg-rose-100 text-rose-800 hover:bg-rose-100 border-rose-200 dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800">
            <XCircle className="w-3 h-3 mr-1" />
            Cancelled
          </Badge>
        );
    }
  };

  const getTypeBadge = (type: JournalVoucherType) => {
    switch (type) {
      case "JOURNAL":
        return <Badge variant="secondary" className="font-medium text-xs">JV (गोश्वारा)</Badge>;
      case "PAYMENT":
        return <Badge variant="outline" className="border-rose-300 text-rose-700 bg-rose-50/50 dark:bg-rose-950/30 dark:text-rose-300">PV (भुक्तानी)</Badge>;
      case "RECEIPT":
        return <Badge variant="outline" className="border-emerald-300 text-emerald-700 bg-emerald-50/50 dark:bg-emerald-950/30 dark:text-emerald-300">RV (रसिद)</Badge>;
      case "CONTRA":
        return <Badge variant="outline" className="border-blue-300 text-blue-700 bg-blue-50/50 dark:bg-blue-950/30 dark:text-blue-300">CV (कन्ट्रा)</Badge>;
    }
  };

  const filteredVouchers = (voucherData?.content ?? []).filter((v) => {
    if (!searchTerm.trim()) return true;
    const term = searchTerm.toLowerCase();
    return (
      v.voucherNumber.toLowerCase().includes(term) ||
      (v.narration && v.narration.toLowerCase().includes(term)) ||
      (v.voucherDateNp && v.voucherDateNp.includes(term)) ||
      (v.referenceNumber && v.referenceNumber.toLowerCase().includes(term))
    );
  });

  return (
    <div className="space-y-4 p-4 sm:p-6">
      {/* Page Header */}
      <ListPageHeader
        title="गोश्वारा भौचरहरू (Journal Vouchers)"
        description="Double-entry accounting journal vouchers with Nepalese Bikram Sambat (BS) & Gregorian (AD) dual calendar support."
        count={voucherData?.totalElements}
        countLabel="Vouchers"
        actions={
          <Link href="/finance/vouchers/new">
            <Button className="bg-primary hover:bg-primary/90 h-9">
              <Plus className="mr-1.5 h-4 w-4" />
              नयाँ भौचर (New Voucher)
            </Button>
          </Link>
        }
      />

      {/* Standard ListToolbar */}
      <ListToolbar
        searchValue={searchTerm}
        onSearchChange={setSearchTerm}
        searchPlaceholder="भौचर नम्बर वा विवरण खोज्नुहोस्..."
        isFetching={isFetching}
        onRefresh={refetch}
      >
        <div className="flex flex-wrap items-center gap-2">
          <Select
            value={selectedType}
            onValueChange={(val) => {
              setSelectedType(val);
              setPage(0);
            }}
          >
            <SelectTrigger className="h-9 w-full sm:w-[180px] text-xs">
              <SelectValue placeholder="भौचर प्रकार (Type)" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="ALL">सबै प्रकार (All Types)</SelectItem>
              {VOUCHER_TYPES.map((t) => (
                <SelectItem key={t} value={t}>
                  {VOUCHER_TYPE_LABELS[t]}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          <Select
            value={selectedStatus}
            onValueChange={(val) => {
              setSelectedStatus(val);
              setPage(0);
            }}
          >
            <SelectTrigger className="h-9 w-full sm:w-[160px] text-xs">
              <SelectValue placeholder="स्थिति (Status)" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="ALL">सबै स्थिति (All Status)</SelectItem>
              {VOUCHER_STATUSES.map((s) => (
                <SelectItem key={s} value={s}>
                  {VOUCHER_STATUS_LABELS[s]}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
      </ListToolbar>

      {/* Mobile Card List View (visible on < md screens) */}
      <div className="grid grid-cols-1 gap-3 md:hidden">
        {isLoading || isFetching ? (
          <div className="p-8 text-center text-sm text-muted-foreground animate-pulse">
            भौचर विवरण लोड हुँदैछ (Loading vouchers)...
          </div>
        ) : filteredVouchers.length === 0 ? (
          <Card className="p-6 text-center text-muted-foreground">
            <Receipt className="mx-auto h-8 w-8 text-muted-foreground/60 mb-2" />
            <p className="font-semibold text-foreground">कुनै भौचर फेला परेन (No vouchers found)</p>
            <p className="text-xs text-muted-foreground mt-1">
              नयाँ भौचर थप्न वा खोजी सर्त परिवर्तन गर्न सक्नुहुन्छ।
            </p>
          </Card>
        ) : (
          filteredVouchers.map((v) => (
            <Card key={v.id} className="p-4 space-y-3 border shadow-sm">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <span className="font-mono text-sm font-bold text-foreground">
                    {v.voucherNumber}
                  </span>
                  {v.isAutoGenerated && (
                    <span className="block text-[10px] text-muted-foreground font-normal">
                      Auto-posted
                    </span>
                  )}
                </div>
                <div className="flex items-center gap-1.5">
                  {getTypeBadge(v.voucherType)}
                  {getStatusBadge(v.status)}
                </div>
              </div>

              <div className="text-xs text-muted-foreground space-y-1">
                <div className="flex items-center gap-1 text-foreground font-medium">
                  <Calendar className="h-3.5 w-3.5 text-muted-foreground" />
                  <span>{v.voucherDateNp ? `${v.voucherDateNp} BS` : "-"}</span>
                  <span className="font-mono text-[11px] text-muted-foreground">({v.voucherDate} AD)</span>
                </div>
                {v.narration && (
                  <p className="line-clamp-2 text-foreground/80 pt-0.5">{v.narration}</p>
                )}
              </div>

              <div className="flex items-center justify-between pt-2 border-t">
                <div>
                  <span className="text-[10px] uppercase text-muted-foreground block">रकम (NPR)</span>
                  <span className="font-mono text-sm font-bold text-foreground">
                    रु. {v.totalDebit.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </span>
                </div>

                <div className="flex items-center gap-1.5">
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => setViewVoucher(v)}
                    className="h-8 text-xs px-2.5"
                  >
                    <Eye className="h-3.5 w-3.5 mr-1" />
                    विवरण
                  </Button>
                  <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                      <Button variant="ghost" size="sm" className="h-8 w-8 p-0">
                        <MoreVertical className="h-4 w-4" />
                      </Button>
                    </DropdownMenuTrigger>
                    <DropdownMenuContent align="end">
                      <DropdownMenuItem onClick={() => setViewVoucher(v)}>
                        <Eye className="mr-2 h-4 w-4" /> विवरण हेर्नुहोस् (View)
                      </DropdownMenuItem>
                      {v.status === "DRAFT" && (
                        <DropdownMenuItem onClick={() => handlePost(v)}>
                          <CheckCircle2 className="mr-2 h-4 w-4 text-emerald-600" />
                          खातामा पोस्ट गर्नुहोस् (Post)
                        </DropdownMenuItem>
                      )}
                      {v.status === "POSTED" && (
                        <>
                          {v.sourceModule !== "REVERSAL" && !v.voucherNumber.startsWith("REV-") && (
                            <DropdownMenuItem onClick={() => setReverseModalVoucher(v)}>
                              <RotateCcw className="mr-2 h-4 w-4 text-indigo-600" />
                              उल्टो भौचर (Reverse)
                            </DropdownMenuItem>
                          )}
                          <DropdownMenuSeparator />
                          <DropdownMenuItem
                            onClick={() => setCancelModalVoucher(v)}
                            className="text-rose-600 focus:text-rose-600"
                          >
                            <AlertTriangle className="mr-2 h-4 w-4" />
                            रद्द गर्नुहोस् (Cancel)
                          </DropdownMenuItem>
                        </>
                      )}
                    </DropdownMenuContent>
                  </DropdownMenu>
                </div>
              </div>
            </Card>
          ))
        )}
      </div>

      {/* Desktop Vouchers Table (hidden on < md screens) */}
      <div className="hidden md:block overflow-x-auto rounded-md border bg-card shadow-sm">
        <Table>
          <TableHeader>
            <TableRow className="bg-muted/40">
              <TableHead className="w-[180px]">भौचर नम्बर (Voucher #)</TableHead>
              <TableHead className="w-[120px]">प्रकार (Type)</TableHead>
              <TableHead className="w-[180px]">मिति (Date AD / BS)</TableHead>
              <TableHead>विवरण (Narration)</TableHead>
              <TableHead className="text-right w-[140px]">रकम (Amount NPR)</TableHead>
              <TableHead className="w-[110px]">स्थिति (Status)</TableHead>
              <TableHead className="text-right w-[90px]">कार्य</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading || isFetching ? (
              <TableSkeletonRows columns={COLUMNS} rows={6} />
            ) : filteredVouchers.length === 0 ? (
              <TableEmptyRow
                icon={Receipt}
                title="कुनै भौचर फेला परेन (No vouchers found)"
                description="नयाँ भौचर थप्न वा खोजी सर्त परिवर्तन गर्न सक्नुहुन्छ।"
                columns={COLUMNS}
              />
            ) : (
              filteredVouchers.map((v) => (
                <TableRow key={v.id} className="hover:bg-muted/30 transition-colors">
                  <TableCell className="font-mono text-sm font-semibold">
                    {v.voucherNumber}
                    {v.isAutoGenerated && (
                      <span className="block text-[10px] text-muted-foreground font-normal">
                        Auto-posted
                      </span>
                    )}
                  </TableCell>
                  <TableCell>{getTypeBadge(v.voucherType)}</TableCell>
                  <TableCell>
                    <div className="text-xs font-medium text-foreground">
                      {v.voucherDateNp ? `${v.voucherDateNp} BS` : "-"}
                    </div>
                    <div className="text-[11px] text-muted-foreground font-mono">
                      {v.voucherDate} AD
                    </div>
                  </TableCell>
                  <TableCell className="max-w-[280px] truncate text-sm">
                    {v.narration || "-"}
                  </TableCell>
                  <TableCell className="text-right font-mono font-semibold">
                    {v.totalDebit.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </TableCell>
                  <TableCell>{getStatusBadge(v.status)}</TableCell>
                  <TableCell className="text-right">
                    <DropdownMenu>
                      <DropdownMenuTrigger asChild>
                        <Button variant="ghost" size="sm" className="h-8 w-8 p-0">
                          <MoreVertical className="h-4 w-4" />
                        </Button>
                      </DropdownMenuTrigger>
                      <DropdownMenuContent align="end">
                        <DropdownMenuItem onClick={() => setViewVoucher(v)}>
                          <Eye className="mr-2 h-4 w-4" /> विवरण हेर्नुहोस् (View)
                        </DropdownMenuItem>
                        {v.status === "DRAFT" && (
                          <DropdownMenuItem onClick={() => handlePost(v)}>
                            <CheckCircle2 className="mr-2 h-4 w-4 text-emerald-600" />
                            खातामा पोस्ट गर्नुहोस् (Post)
                          </DropdownMenuItem>
                        )}
                        {v.status === "POSTED" && (
                          <>
                            {v.sourceModule !== "REVERSAL" && !v.voucherNumber.startsWith("REV-") && (
                              <DropdownMenuItem onClick={() => setReverseModalVoucher(v)}>
                                <RotateCcw className="mr-2 h-4 w-4 text-indigo-600" />
                                उल्टो भौचर (Reverse)
                              </DropdownMenuItem>
                            )}
                            <DropdownMenuSeparator />
                            <DropdownMenuItem
                              onClick={() => setCancelModalVoucher(v)}
                              className="text-rose-600 focus:text-rose-600"
                            >
                              <AlertTriangle className="mr-2 h-4 w-4" />
                              रद्द गर्नुहोस् (Cancel)
                            </DropdownMenuItem>
                          </>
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

      {/* Pagination */}
      {voucherData && (
        <ListPagination
          page={page}
          pageSize={pageSize}
          totalPages={voucherData.totalPages ?? 1}
          totalElements={voucherData.totalElements ?? 0}
          itemLabel="vouchers"
          isFetching={isFetching}
          onPageChange={setPage}
          onPageSizeChange={(newSize) => {
            setPageSize(newSize);
            setPage(0);
          }}
        />
      )}

      {/* View Voucher Modal */}
      <Dialog open={!!viewVoucher} onOpenChange={(open) => !open && setViewVoucher(null)}>
        <DialogContent className="max-w-2xl sm:max-w-3xl max-h-[90vh] overflow-y-auto">
          {viewVoucher && (
            <div className="space-y-5">
              <DialogHeader>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <DialogTitle className="flex items-center gap-2 text-lg">
                    <Receipt className="h-5 w-5 text-primary" />
                    {viewVoucher.voucherNumber}
                  </DialogTitle>
                  <div className="flex items-center gap-2">
                    {getTypeBadge(viewVoucher.voucherType)}
                    {getStatusBadge(viewVoucher.status)}
                  </div>
                </div>
              </DialogHeader>

              {/* Voucher Meta */}
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-3 p-3 bg-muted/30 rounded-lg text-xs">
                <div>
                  <span className="text-muted-foreground block">नेपाली मिति (BS Date):</span>
                  <span className="font-semibold">{viewVoucher.voucherDateNp || "-"} BS</span>
                </div>
                <div>
                  <span className="text-muted-foreground block">अंग्रेजी मिति (AD Date):</span>
                  <span className="font-semibold">{viewVoucher.voucherDate} AD</span>
                </div>
                <div>
                  <span className="text-muted-foreground block">सन्दर्भ नं (Ref No):</span>
                  <span className="font-semibold">{viewVoucher.referenceNumber || "-"}</span>
                </div>
              </div>

              {/* Narration */}
              <div className="p-3 bg-slate-50 dark:bg-slate-900/50 border rounded-md text-xs">
                <span className="font-semibold text-foreground block mb-0.5">कैफियत / विवरण (Narration):</span>
                <span className="text-muted-foreground">{viewVoucher.narration}</span>
              </div>

              {/* Cancellation Reason if cancelled */}
              {viewVoucher.status === "CANCELLED" && (
                <div className="p-3 bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 rounded-md text-xs text-rose-800 dark:text-rose-200">
                  <span className="font-semibold block mb-0.5">रद्द गरिएको कारण (Cancellation Reason):</span>
                  <span>{viewVoucher.cancellationReason}</span>
                  {viewVoucher.cancelledAt && (
                    <span className="block mt-1 text-[11px] text-rose-600 dark:text-rose-400">
                      Cancelled at: {new Date(viewVoucher.cancelledAt).toLocaleString()}
                    </span>
                  )}
                </div>
              )}

              {/* Line items table with responsive overflow wrapper */}
              <div className="border rounded-md overflow-x-auto">
                <Table className="min-w-[500px]">
                  <TableHeader>
                    <TableRow className="bg-muted/40 text-xs">
                      <TableHead className="w-[40px]">क्र.सं.</TableHead>
                      <TableHead>खाता विवरण (Account Particulars)</TableHead>
                      <TableHead>लाइन विवरण (Line Narration)</TableHead>
                      <TableHead className="text-right w-[120px]">डेबिट रु. (Dr)</TableHead>
                      <TableHead className="text-right w-[120px]">क्रेडिट रु. (Cr)</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {viewVoucher.lines?.map((line, idx) => (
                      <TableRow key={line.id || idx} className="text-xs">
                        <TableCell className="text-muted-foreground">{idx + 1}</TableCell>
                        <TableCell>
                          <div className="font-semibold">
                            {line.accountName || `Account #${line.accountId}`}
                          </div>
                          {line.accountCode && (
                            <span className="font-mono text-[11px] text-muted-foreground">
                              {line.accountCode}
                            </span>
                          )}
                          {line.subledgerType && line.subledgerType !== "NONE" && (
                            <Badge variant="outline" className="ml-2 text-[10px] h-4">
                              {line.subledgerType} #{line.subledgerId}
                            </Badge>
                          )}
                        </TableCell>
                        <TableCell className="text-muted-foreground">
                          {line.narration || "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono font-medium">
                          {line.debitAmount > 0
                            ? line.debitAmount.toLocaleString("en-US", {
                                minimumFractionDigits: 2,
                                maximumFractionDigits: 2,
                              })
                            : "-"}
                        </TableCell>
                        <TableCell className="text-right font-mono font-medium">
                          {line.creditAmount > 0
                            ? line.creditAmount.toLocaleString("en-US", {
                                minimumFractionDigits: 2,
                                maximumFractionDigits: 2,
                              })
                            : "-"}
                        </TableCell>
                      </TableRow>
                    ))}
                    <TableRow className="bg-muted/30 font-bold text-xs">
                      <TableCell colSpan={3} className="text-right">
                        कुल जम्मा (Total):
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {viewVoucher.totalDebit.toLocaleString("en-US", {
                          minimumFractionDigits: 2,
                          maximumFractionDigits: 2,
                        })}
                      </TableCell>
                      <TableCell className="text-right font-mono">
                        {viewVoucher.totalCredit.toLocaleString("en-US", {
                          minimumFractionDigits: 2,
                          maximumFractionDigits: 2,
                        })}
                      </TableCell>
                    </TableRow>
                  </TableBody>
                </Table>
              </div>

              {/* Actions */}
              <DialogFooter className="flex flex-col sm:flex-row items-center justify-between gap-2 pt-2">
                <div className="flex flex-wrap items-center gap-2 w-full sm:w-auto">
                  {viewVoucher.status === "POSTED" && (
                    <>
                      {viewVoucher.sourceModule !== "REVERSAL" && !viewVoucher.voucherNumber.startsWith("REV-") && (
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setReverseModalVoucher(viewVoucher)}
                          className="border-indigo-300 text-indigo-700 hover:bg-indigo-50 dark:border-indigo-700 dark:text-indigo-300 dark:hover:bg-indigo-950/50"
                        >
                          <RotateCcw className="w-3.5 h-3.5 mr-1" />
                          उल्टो भौचर (Reverse)
                        </Button>
                      )}
                      <Button
                        variant="destructive"
                        size="sm"
                        onClick={() => setCancelModalVoucher(viewVoucher)}
                      >
                        भौचर रद्द गर्नुहोस् (Cancel)
                      </Button>
                    </>
                  )}
                  {viewVoucher.status === "DRAFT" && (
                    <Button
                      variant="default"
                      size="sm"
                      onClick={() => handlePost(viewVoucher)}
                      disabled={posting}
                      className="bg-emerald-600 hover:bg-emerald-700 text-white"
                    >
                      {posting ? "प्रविष्टि हुँदैछ..." : "खातामा प्रविष्टि गर्नुहोस् (Post)"}
                    </Button>
                  )}
                </div>
                <Button variant="outline" size="sm" onClick={() => setViewVoucher(null)} className="w-full sm:w-auto">
                  बन्द गर्नुहोस् (Close)
                </Button>
              </DialogFooter>
            </div>
          )}
        </DialogContent>
      </Dialog>

      {/* Cancel Voucher Modal */}
      <Dialog open={!!cancelModalVoucher} onOpenChange={(open) => !open && setCancelModalVoucher(null)}>
        <DialogContent className="max-w-md sm:max-w-lg">
          <form onSubmit={handleCancel}>
            <DialogHeader>
              <DialogTitle className="flex items-center gap-2 text-rose-700 dark:text-rose-400">
                <AlertTriangle className="h-5 w-5" />
                भौचर रद्द पुष्टिकरण (Confirm Voucher Cancellation)
              </DialogTitle>
            </DialogHeader>
            <div className="space-y-4 py-4">
              <p className="text-xs text-muted-foreground leading-relaxed">
                In compliance with Nepalese Accounting Standards (NAS/NFRS), posted vouchers are never deleted. Cancelling this voucher will mark it as CANCELLED and immediately reverse its impact from all General Ledger account statements.
              </p>
              <div className="space-y-2">
                <Label className="text-xs font-semibold">
                  रद्द गर्नुको कारण (Cancellation Reason) *
                </Label>
                <Input
                  placeholder="उदा.間違えた प्रविष्टि वा भूल सुधार (Error in account or duplicate entry)"
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  required
                />
              </div>
            </div>
            <DialogFooter className="flex flex-col sm:flex-row gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setCancelModalVoucher(null)}
              >
                फिर्ता (Back)
              </Button>
              <Button
                type="submit"
                variant="destructive"
                disabled={cancelling}
              >
                {cancelling ? "रद्द हुँदैछ..." : "रद्द निश्चित गर्नुहोस् (Confirm Cancel)"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Reverse Voucher Modal */}
      <Dialog open={!!reverseModalVoucher} onOpenChange={(open) => !open && setReverseModalVoucher(null)}>
        <DialogContent className="max-w-md sm:max-w-lg">
          <form onSubmit={handleReverse}>
            <DialogHeader>
              <DialogTitle className="flex items-center gap-2 text-indigo-700 dark:text-indigo-400">
                <RotateCcw className="h-5 w-5" />
                उल्टो भौचर पुष्टिकरण (Journal Voucher Reversal - NAS 1 & NAS 8)
              </DialogTitle>
            </DialogHeader>
            <div className="space-y-4 py-4">
              <div className="rounded-md bg-indigo-50 dark:bg-indigo-950/40 p-3 text-xs text-indigo-900 dark:text-indigo-200 border border-indigo-200 dark:border-indigo-800">
                <p className="font-semibold mb-1">
                  भौचर नं {reverseModalVoucher?.voucherNumber} को उल्टो प्रविष्टि (Inverted Entry):
                </p>
                <p>
                  यस कार्यले साविक भौचरका सम्पूर्ण डेबिटलाई क्रेडिट र क्रेडिटलाई डेबिट गरी नयाँ पोस्टेड उल्टो भौचर सिर्जना गर्दछ।
                </p>
              </div>
              <div className="space-y-2">
                <Label className="text-xs font-semibold">
                  उल्टो भौचर मिति (Reversal Date AD) *
                </Label>
                <Input
                  type="date"
                  value={reversalDate}
                  onChange={(e) => setReversalDate(e.target.value)}
                  required
                />
              </div>
              <div className="space-y-2">
                <Label className="text-xs font-semibold">
                  उल्टो गर्नुको कारण (Reversal Reason) *
                </Label>
                <Input
                  placeholder="उदा. दोहोरो प्रविष्टि वा भूल सुधार (Duplicate entry / audit correction)"
                  value={reverseReason}
                  onChange={(e) => setReverseReason(e.target.value)}
                  required
                />
              </div>
            </div>
            <DialogFooter className="flex flex-col sm:flex-row gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setReverseModalVoucher(null)}
              >
                फिर्ता (Back)
              </Button>
              <Button
                type="submit"
                className="bg-indigo-600 hover:bg-indigo-700 text-white"
                disabled={reversing}
              >
                {reversing ? "सिर्जना हुँदैछ..." : "उल्टो भौचर पोस्ट गर्नुहोस् (Confirm Reversal)"}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
