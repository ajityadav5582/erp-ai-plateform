"use client";

import * as React from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import {
  ArrowLeft,
  Plus,
  Trash2,
  Receipt,
  Scale,
  CheckCircle2,
  AlertTriangle,
  Save,
  Send,
} from "lucide-react";
import {
  useCreateJournalVoucherMutation,
  useGetAccountsQuery,
  type JournalVoucherType,
  type SubledgerType,
  VOUCHER_TYPES,
  VOUCHER_TYPE_LABELS,
  SUBLEDGER_TYPES,
} from "@/services/finance.service";
import { NepaliDatePicker } from "@/components/ui/nepali-date-picker";
import { safeAdToBs, todayISO, formatBs } from "@/lib/nepali-date";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";

interface LineDraft {
  id: string;
  accountId: number | undefined;
  debitAmount: number;
  creditAmount: number;
  subledgerType: SubledgerType;
  subledgerId?: number;
  narration: string;
  referenceNo?: string;
}

export default function NewJournalVoucherPage() {
  const router = useRouter();

  // Form State
  const [voucherType, setVoucherType] = React.useState<JournalVoucherType>("JOURNAL");
  const [voucherDate, setVoucherDate] = React.useState<string>(() => todayISO());
  const [referenceNumber, setReferenceNumber] = React.useState("");
  const [narration, setNarration] = React.useState("");

  // Lines State
  const [lines, setLines] = React.useState<LineDraft[]>([
    {
      id: "1",
      accountId: undefined,
      debitAmount: 0,
      creditAmount: 0,
      subledgerType: "NONE",
      narration: "",
      referenceNo: "",
    },
    {
      id: "2",
      accountId: undefined,
      debitAmount: 0,
      creditAmount: 0,
      subledgerType: "NONE",
      narration: "",
      referenceNo: "",
    },
  ]);

  // Queries
  const { data: accounts } = useGetAccountsQuery({ activeOnly: true });

  // Mutation
  const [createVoucher, { isLoading: submitting }] = useCreateJournalVoucherMutation();

  // BS Date Display
  const bsDate = React.useMemo(() => {
    const bs = safeAdToBs(voucherDate);
    return bs ? formatBs(bs) : "";
  }, [voucherDate]);

  // Totals & Balance Calculations
  const totalDebit = React.useMemo(
    () => lines.reduce((sum, l) => sum + (Number(l.debitAmount) || 0), 0),
    [lines]
  );
  const totalCredit = React.useMemo(
    () => lines.reduce((sum, l) => sum + (Number(l.creditAmount) || 0), 0),
    [lines]
  );
  const diff = Math.abs(totalDebit - totalCredit);
  const isBalanced = diff < 0.001 && totalDebit > 0;

  const handleAddLine = () => {
    setLines((prev) => [
      ...prev,
      {
        id: String(Date.now()),
        accountId: undefined,
        debitAmount: 0,
        creditAmount: 0,
        subledgerType: "NONE",
        narration: narration || "",
        referenceNo: "",
      },
    ]);
  };

  const handleRemoveLine = (index: number) => {
    if (lines.length <= 2) {
      toast.error("Double-entry voucher requires at least two lines");
      return;
    }
    setLines((prev) => prev.filter((_, i) => i !== index));
  };

  const updateLine = (index: number, updates: Partial<Omit<LineDraft, "id">>) => {
    setLines((prev) => {
      const next = [...prev];
      const current = next[index];
      if (current) {
        next[index] = { ...current, ...updates };
      }
      return next;
    });
  };

  const handleSubmit = async (postImmediately: boolean) => {
    if (!voucherDate) {
      toast.error("भौचर मिति चयन गर्नुहोस् (Voucher date is required)");
      return;
    }
    if (!narration.trim()) {
      toast.error("मुख्य भौचर विवरण / कैफियत अनिवार्य छ (Narration is required)");
      return;
    }

    // Validate lines
    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      if (!line) continue;
      if (!line.accountId) {
        toast.error(`लाइन ${i + 1} मा खाता छान्नुहोस् (Select account for line ${i + 1})`);
        return;
      }
      if (line.debitAmount <= 0 && line.creditAmount <= 0) {
        toast.error(`लाइन ${i + 1} मा डेबिट वा क्रेडिट रकम प्रविष्ट गर्नुहोस्`);
        return;
      }
      if (line.debitAmount > 0 && line.creditAmount > 0) {
        toast.error(`लाइन ${i + 1} मा डेबिट र क्रेडिट दुवै हुन सक्दैन (Line cannot have both Dr and Cr)`);
        return;
      }
    }

    if (postImmediately && !isBalanced) {
      toast.error(
        `भौचर सन्तुलित छैन - कुल डेबिट (रु. ${totalDebit.toFixed(2)}) र कुल क्रेडिट (रु. ${totalCredit.toFixed(2)}) बराबर हुनुपर्छ। फरक: रु. ${diff.toFixed(2)}`
      );
      return;
    }

    try {
      const result = await createVoucher({
        body: {
          voucherType,
          voucherDate,
          narration: narration.trim(),
          referenceNumber: referenceNumber.trim() || undefined,
          sourceReference: referenceNumber.trim() || undefined,
          lines: lines.map((l) => ({
            accountId: l.accountId!,
            debitAmount: Number(l.debitAmount) || 0,
            creditAmount: Number(l.creditAmount) || 0,
            subledgerType: l.subledgerType,
            subledgerId: l.subledgerId,
            narration: l.narration.trim() || narration.trim(),
            referenceNo: l.referenceNo?.trim() || undefined,
          })),
        },
        postImmediately,
      }).unwrap();

      toast.success(
        postImmediately
          ? `भौचर ${result.voucherNumber} खातामा प्रविष्टि भयो (Voucher posted successfully)`
          : `ड्राफ्ट भौचर ${result.voucherNumber} सुरक्षित भयो (Draft voucher saved)`
      );
      router.push("/finance/vouchers");
    } catch (err) {
      toast.error(getApiErrorMessage(err, "Failed to create journal voucher"));
    }
  };

  return (
    <div className="space-y-6 max-w-6xl mx-auto p-4 sm:p-6 pb-20">
      {/* Top Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b pb-4">
        <div className="flex items-center gap-3">
          <Link href="/finance/vouchers">
            <Button variant="ghost" size="icon" className="h-9 w-9">
              <ArrowLeft className="h-5 w-5" />
            </Button>
          </Link>
          <div>
            <h1 className="text-xl sm:text-2xl font-bold tracking-tight flex items-center gap-2">
              <Receipt className="h-5 w-5 text-primary" />
              नयाँ गोश्वारा भौचर (New Journal Voucher)
            </h1>
            <p className="text-xs sm:text-sm text-muted-foreground mt-0.5">
              Standard double-entry voucher with debit/credit balance enforcement and dual calendar (AD/BS).
            </p>
          </div>
        </div>

        {/* Balance Status Indicator */}
        <div className="flex items-center gap-2 self-start sm:self-auto">
          {isBalanced ? (
            <Badge className="bg-emerald-100 text-emerald-800 border-emerald-300 py-1.5 px-3 text-xs dark:bg-emerald-950/60 dark:text-emerald-300 dark:border-emerald-800">
              <CheckCircle2 className="w-3.5 h-3.5 mr-1 text-emerald-600 dark:text-emerald-400" />
              भौचर सन्तुलित छ (Balanced)
            </Badge>
          ) : (
            <Badge variant="outline" className="bg-rose-50 text-rose-800 border-rose-300 py-1.5 px-3 text-xs dark:bg-rose-950/60 dark:text-rose-300 dark:border-rose-800">
              <AlertTriangle className="w-3.5 h-3.5 mr-1 text-rose-600 dark:text-rose-400" />
              फरक: रु. {diff.toFixed(2)} (Diff)
            </Badge>
          )}
        </div>
      </div>

      {/* Voucher Header Info Card */}
      <Card className="shadow-sm">
        <CardContent className="pt-6 space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <div className="space-y-2">
              <Label className="text-xs sm:text-sm font-medium">भौचर प्रकार (Voucher Type) *</Label>
              <Select
                value={voucherType}
                onValueChange={(val: JournalVoucherType) => setVoucherType(val)}
              >
                <SelectTrigger className="h-9 text-xs sm:text-sm">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {VOUCHER_TYPES.map((t) => (
                    <SelectItem key={t} value={t}>
                      {VOUCHER_TYPE_LABELS[t]}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <Label className="text-xs sm:text-sm font-medium">भौचर मिति (Date) *</Label>
                {bsDate && (
                  <span className="text-xs font-semibold text-primary font-mono">
                    {bsDate} BS
                  </span>
                )}
              </div>
              <NepaliDatePicker
                value={voucherDate}
                onChange={(adISO) => setVoucherDate(adISO)}
              />
            </div>

            <div className="space-y-2 sm:col-span-2 lg:col-span-1">
              <Label className="text-xs sm:text-sm font-medium">सन्दर्भ नम्बर (Reference / Cheque / Bill #)</Label>
              <Input
                placeholder="उदा. CHQ-49210 वा INV-991"
                value={referenceNumber}
                onChange={(e) => setReferenceNumber(e.target.value)}
                className="h-9 text-xs sm:text-sm"
              />
            </div>
          </div>

          <div className="space-y-2">
            <Label className="text-xs sm:text-sm font-medium">भौचर कैफियत / समग्र विवरण (Main Narration) *</Label>
            <Textarea
              placeholder="उदा. Being office rent paid for the month of Mangsir via Cheque #49210"
              value={narration}
              onChange={(e) => setNarration(e.target.value)}
              rows={2}
              className="text-xs sm:text-sm resize-none"
            />
          </div>
        </CardContent>
      </Card>

      {/* Double-Entry Line Items Card */}
      <Card className="shadow-sm">
        <CardHeader className="border-b bg-muted/20 p-4 pb-3">
          <div className="flex items-center justify-between">
            <CardTitle className="text-sm font-semibold flex items-center gap-2">
              <Scale className="h-4 w-4 text-primary" />
              लेखा प्रविष्टि लाइनहरू (Double-Entry Line Items)
            </CardTitle>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleAddLine}
              className="h-8 text-xs"
            >
              <Plus className="h-3.5 w-3.5 mr-1" />
              लाइन थप्नुहोस् (Add Line)
            </Button>
          </div>
        </CardHeader>
        <CardContent className="p-0">
          {/* Mobile Card View (< md screens) */}
          <div className="block md:hidden divide-y">
            {lines.map((line, idx) => (
              <div key={line.id} className="p-4 space-y-3 bg-card">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold text-muted-foreground">
                    लाइन #{idx + 1}
                  </span>
                  {lines.length > 2 && (
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => handleRemoveLine(idx)}
                      className="h-7 px-2 text-rose-600 hover:text-rose-700 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-xs"
                    >
                      <Trash2 className="h-3.5 w-3.5 mr-1" />
                      हटाउनुहोस्
                    </Button>
                  )}
                </div>

                <div className="space-y-1.5">
                  <Label className="text-xs">खाता (Account Particulars) *</Label>
                  <Select
                    value={line.accountId ? String(line.accountId) : ""}
                    onValueChange={(val) =>
                      updateLine(idx, { accountId: Number(val) })
                    }
                  >
                    <SelectTrigger className="h-9 text-xs">
                      <SelectValue placeholder="खाता छान्नुहोस् (Select Account)" />
                    </SelectTrigger>
                    <SelectContent className="max-h-60">
                      {accounts?.map((acc) => (
                        <SelectItem key={acc.id} value={String(acc.id)}>
                          <span className="font-mono text-[11px] text-muted-foreground mr-1">
                            [{acc.code}]
                          </span>
                          {acc.name}
                          {acc.nameNepali ? ` (${acc.nameNepali})` : ""}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>

                <div className="grid grid-cols-2 gap-2">
                  <div className="space-y-1">
                    <Label className="text-xs text-emerald-700 dark:text-emerald-400">डेबिट रु. (Dr)</Label>
                    <Input
                      type="number"
                      step="0.01"
                      min="0"
                      value={line.debitAmount || ""}
                      onChange={(e) => {
                        const val = parseFloat(e.target.value) || 0;
                        updateLine(idx, {
                          debitAmount: val,
                          creditAmount: val > 0 ? 0 : line.creditAmount,
                        });
                      }}
                      placeholder="0.00"
                      className="h-9 text-xs text-right font-mono"
                    />
                  </div>
                  <div className="space-y-1">
                    <Label className="text-xs text-rose-700 dark:text-rose-400">क्रेडिट रु. (Cr)</Label>
                    <Input
                      type="number"
                      step="0.01"
                      min="0"
                      value={line.creditAmount || ""}
                      onChange={(e) => {
                        const val = parseFloat(e.target.value) || 0;
                        updateLine(idx, {
                          creditAmount: val,
                          debitAmount: val > 0 ? 0 : line.debitAmount,
                        });
                      }}
                      placeholder="0.00"
                      className="h-9 text-xs text-right font-mono"
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  <div className="space-y-1">
                    <Label className="text-xs">उप-खाता (Subledger)</Label>
                    <Select
                      value={line.subledgerType}
                      onValueChange={(val: SubledgerType) =>
                        updateLine(idx, { subledgerType: val })
                      }
                    >
                      <SelectTrigger className="h-8 text-xs">
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        {SUBLEDGER_TYPES.map((st) => (
                          <SelectItem key={st} value={st}>
                            {st}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </div>
                  <div className="space-y-1">
                    <Label className="text-xs">लाइन कैफियत</Label>
                    <Input
                      placeholder="कैफियत..."
                      value={line.narration}
                      onChange={(e) => updateLine(idx, { narration: e.target.value })}
                      className="h-8 text-xs"
                    />
                  </div>
                </div>
              </div>
            ))}
          </div>

          {/* Desktop Table View (>= md screens) */}
          <div className="hidden md:block overflow-x-auto">
            <Table>
              <TableHeader>
                <TableRow className="bg-muted/40 text-xs">
                  <TableHead className="w-[40px]">#</TableHead>
                  <TableHead className="w-[280px]">खाता (Account Particulars) *</TableHead>
                  <TableHead className="w-[140px]">उप-खाता (Subledger)</TableHead>
                  <TableHead>लाइन कैफियत (Line Narration)</TableHead>
                  <TableHead className="w-[140px] text-right">डेबिट रु. (Debit)</TableHead>
                  <TableHead className="w-[140px] text-right">क्रेडिट रु. (Credit)</TableHead>
                  <TableHead className="w-[50px]"></TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {lines.map((line, idx) => (
                  <TableRow key={line.id} className="text-xs hover:bg-muted/20">
                    <TableCell className="text-muted-foreground font-mono">{idx + 1}</TableCell>
                    <TableCell>
                      <Select
                        value={line.accountId ? String(line.accountId) : ""}
                        onValueChange={(val) =>
                          updateLine(idx, { accountId: Number(val) })
                        }
                      >
                        <SelectTrigger className="h-8 text-xs">
                          <SelectValue placeholder="खाता छान्नुहोस् (Select Account)" />
                        </SelectTrigger>
                        <SelectContent className="max-h-60">
                          {accounts?.map((acc) => (
                            <SelectItem key={acc.id} value={String(acc.id)}>
                              <span className="font-mono text-[11px] text-muted-foreground mr-1">
                                [{acc.code}]
                              </span>
                              {acc.name}
                              {acc.nameNepali ? ` (${acc.nameNepali})` : ""}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    </TableCell>
                    <TableCell>
                      <Select
                        value={line.subledgerType}
                        onValueChange={(val: SubledgerType) =>
                          updateLine(idx, { subledgerType: val })
                        }
                      >
                        <SelectTrigger className="h-8 text-xs">
                          <SelectValue />
                        </SelectTrigger>
                        <SelectContent>
                          {SUBLEDGER_TYPES.map((st) => (
                            <SelectItem key={st} value={st}>
                              {st}
                            </SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    </TableCell>
                    <TableCell>
                      <Input
                        placeholder="लाइन कैफियत..."
                        value={line.narration}
                        onChange={(e) => updateLine(idx, { narration: e.target.value })}
                        className="h-8 text-xs"
                      />
                    </TableCell>
                    <TableCell>
                      <Input
                        type="number"
                        step="0.01"
                        min="0"
                        value={line.debitAmount || ""}
                        onChange={(e) => {
                          const val = parseFloat(e.target.value) || 0;
                          updateLine(idx, {
                            debitAmount: val,
                            creditAmount: val > 0 ? 0 : line.creditAmount,
                          });
                        }}
                        placeholder="0.00"
                        className="h-8 text-xs text-right font-mono"
                      />
                    </TableCell>
                    <TableCell>
                      <Input
                        type="number"
                        step="0.01"
                        min="0"
                        value={line.creditAmount || ""}
                        onChange={(e) => {
                          const val = parseFloat(e.target.value) || 0;
                          updateLine(idx, {
                            creditAmount: val,
                            debitAmount: val > 0 ? 0 : line.debitAmount,
                          });
                        }}
                        placeholder="0.00"
                        className="h-8 text-xs text-right font-mono"
                      />
                    </TableCell>
                    <TableCell>
                      {lines.length > 2 && (
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          onClick={() => handleRemoveLine(idx)}
                          className="h-7 w-7 p-0 text-muted-foreground hover:text-rose-600"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </Button>
                      )}
                    </TableCell>
                  </TableRow>
                ))}

                {/* Totals Summary Row */}
                <TableRow className="bg-muted/40 font-semibold text-xs border-t-2">
                  <TableCell colSpan={4} className="text-right">
                    कुल जम्मा रकम (Total Amount NPR):
                  </TableCell>
                  <TableCell className="text-right font-mono text-sm font-bold text-foreground">
                    {totalDebit.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </TableCell>
                  <TableCell className="text-right font-mono text-sm font-bold text-foreground">
                    {totalCredit.toLocaleString("en-US", {
                      minimumFractionDigits: 2,
                      maximumFractionDigits: 2,
                    })}
                  </TableCell>
                  <TableCell></TableCell>
                </TableRow>

                {/* Balance Diff Row */}
                {!isBalanced && (
                  <TableRow className="bg-rose-50 text-rose-800 dark:bg-rose-950/40 dark:text-rose-300 text-xs font-semibold">
                    <TableCell colSpan={4} className="text-right">
                      सन्तुलन फरक रकम (Difference / Out of Balance):
                    </TableCell>
                    <TableCell colSpan={2} className="text-center font-mono font-bold text-rose-700 dark:text-rose-400">
                      रु. {diff.toFixed(2)}
                    </TableCell>
                    <TableCell></TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </div>
        </CardContent>

        {/* Mobile Total Bar (visible on < md screens) */}
        <div className="block md:hidden border-t bg-muted/30 p-4 space-y-2">
          <div className="flex justify-between text-xs">
            <span className="text-muted-foreground">कुल डेबिट (Dr):</span>
            <span className="font-mono font-bold text-emerald-700 dark:text-emerald-400">
              रु. {totalDebit.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
            </span>
          </div>
          <div className="flex justify-between text-xs">
            <span className="text-muted-foreground">कुल क्रेडिट (Cr):</span>
            <span className="font-mono font-bold text-rose-700 dark:text-rose-400">
              रु. {totalCredit.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
            </span>
          </div>
          {!isBalanced && (
            <div className="flex justify-between text-xs font-bold text-rose-600 dark:text-rose-400 pt-1 border-t">
              <span>फरक (Difference):</span>
              <span className="font-mono">रु. {diff.toFixed(2)}</span>
            </div>
          )}
        </div>
      </Card>

      {/* Action Footer */}
      <div className="flex flex-col-reverse sm:flex-row items-center justify-between gap-3 pt-2">
        <Link href="/finance/vouchers" className="w-full sm:w-auto">
          <Button variant="outline" type="button" className="w-full sm:w-auto">
            रद्द गर्नुहोस् (Cancel)
          </Button>
        </Link>

        <div className="flex flex-col sm:flex-row items-center gap-2 sm:gap-3 w-full sm:w-auto">
          <Button
            type="button"
            variant="outline"
            onClick={() => handleSubmit(false)}
            disabled={submitting}
            className="w-full sm:w-auto"
          >
            <Save className="h-4 w-4 mr-1.5" />
            {submitting ? "सुरक्षित हुँदैछ..." : "ड्राफ्ट सुरक्षित (Save Draft)"}
          </Button>
          <Button
            type="button"
            onClick={() => handleSubmit(true)}
            disabled={submitting || !isBalanced}
            className="bg-emerald-600 hover:bg-emerald-700 text-white w-full sm:w-auto"
          >
            <Send className="h-4 w-4 mr-1.5" />
            {submitting ? "प्रविष्टि हुँदैछ..." : "खातामा प्रविष्टि (Post to Ledger)"}
          </Button>
        </div>
      </div>
    </div>
  );
}
