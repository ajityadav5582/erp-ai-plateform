"use client";

import * as React from "react";
import {
  RotateCcw,
  Search,
  AlertCircle,
  Loader2,
  Receipt,
  ArrowRight,
} from "lucide-react";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogFooter,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import {
  useLazyLookupTransactionForReturnQuery,
  useProcessPosReturnMutation,
  type PosTransaction,
} from "@/services/pos-transaction.service";
import { toast } from "sonner";
import { getApiErrorMessage } from "@/services/error-handler";

interface PosReturnDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function PosReturnDialog({ open, onOpenChange }: PosReturnDialogProps) {
  const [searchTerm, setSearchTerm] = React.useState("");
  const [reason, setReason] = React.useState("Customer Counter Return");
  const [lookedUpTx, setLookedUpTx] = React.useState<PosTransaction | null>(null);

  const [lookupTx, { isLoading: isLookingUp }] = useLazyLookupTransactionForReturnQuery();
  const [processReturn, { isLoading: isProcessing }] = useProcessPosReturnMutation();

  React.useEffect(() => {
    if (open) {
      setSearchTerm("");
      setReason("Customer Counter Return");
      setLookedUpTx(null);
    }
  }, [open]);

  const handleLookup = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    if (!searchTerm.trim()) {
      toast.error("Please enter a transaction number or scan barcode");
      return;
    }
    try {
      const result = await lookupTx(searchTerm.trim()).unwrap();
      setLookedUpTx(result);
    } catch (err) {
      setLookedUpTx(null);
      toast.error("Transaction not found", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleConfirmReturn = async () => {
    if (!lookedUpTx) return;
    if (!reason.trim()) {
      toast.error("A return reason is required under Nepal VAT rules");
      return;
    }

    try {
      const res = await processReturn({
        transactionId: lookedUpTx.id,
        reason: reason.trim(),
      }).unwrap();

      toast.success("POS Return processed successfully!", {
        description: `Credit Note ${res.creditNoteNumber} issued. Refund amount: NPR ${Number(res.totalAmount).toLocaleString()}`,
      });
      onOpenChange(false);
    } catch (err) {
      toast.error("Failed to process return", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const isReturnable = lookedUpTx && lookedUpTx.status === "COMPLETED";

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2">
            <RotateCcw className="h-5 w-5 text-primary" />
            Quick Bill Return & Refund (काउन्टर बिल फिर्ता)
          </DialogTitle>
        </DialogHeader>

        <div className="space-y-4 py-2">
          {/* Search bar */}
          <form onSubmit={handleLookup} className="flex gap-2">
            <div className="relative flex-1">
              <Search className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
              <Input
                placeholder="Scan receipt barcode or enter Bill # (e.g. POS-2083-0001)..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                className="pl-8 text-xs sm:text-sm"
                autoFocus
              />
            </div>
            <Button type="submit" disabled={isLookingUp} size="sm" className="gap-1">
              {isLookingUp ? <Loader2 className="h-4 w-4 animate-spin" /> : <ArrowRight className="h-4 w-4" />}
              Lookup
            </Button>
          </form>

          {/* Looked up bill details */}
          {lookedUpTx && (
            <div className="rounded-lg border bg-muted/30 p-3 space-y-3 text-xs">
              <div className="flex items-center justify-between pb-2 border-b">
                <div>
                  <span className="font-mono font-bold text-sm text-primary">
                    {lookedUpTx.transactionNumber}
                  </span>
                  <p className="text-[11px] text-muted-foreground">
                    Date: {lookedUpTx.transactionDate} {lookedUpTx.transactionDateNp ? `(${lookedUpTx.transactionDateNp})` : ""}
                  </p>
                </div>
                <Badge
                  variant={lookedUpTx.status === "COMPLETED" ? "default" : "destructive"}
                  className="text-[11px]"
                >
                  {lookedUpTx.status}
                </Badge>
              </div>

              <div className="grid grid-cols-2 gap-2 text-[11px]">
                <div>
                  <span className="text-muted-foreground">Customer:</span>{" "}
                  <span className="font-semibold">{lookedUpTx.customerName || "Walk-in Customer"}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Payment:</span>{" "}
                  <span className="font-semibold">{lookedUpTx.paymentMethod || "CASH"}</span>
                </div>
                <div>
                  <span className="text-muted-foreground">Total Bill:</span>{" "}
                  <span className="font-mono font-bold text-primary">
                    NPR {Number(lookedUpTx.totalAmount).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                  </span>
                </div>
                <div>
                  <span className="text-muted-foreground">VAT Amount:</span>{" "}
                  <span className="font-mono">
                    NPR {Number(lookedUpTx.vatAmount || 0).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                  </span>
                </div>
              </div>

              {/* Items Table */}
              <div className="rounded border overflow-hidden">
                <Table>
                  <TableHeader>
                    <TableRow className="bg-muted/50 text-[10px]">
                      <TableHead className="h-7">Item</TableHead>
                      <TableHead className="h-7 text-right">Qty</TableHead>
                      <TableHead className="h-7 text-right">Rate</TableHead>
                      <TableHead className="h-7 text-right">Total</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {lookedUpTx.lines.map((l, i) => (
                      <TableRow key={i} className="text-[11px]">
                        <TableCell className="py-1 font-medium">{l.itemName}</TableCell>
                        <TableCell className="py-1 text-right font-mono">{l.quantity}</TableCell>
                        <TableCell className="py-1 text-right font-mono">{Number(l.unitPrice).toFixed(2)}</TableCell>
                        <TableCell className="py-1 text-right font-mono font-semibold">
                          {(Number(l.quantity) * Number(l.unitPrice)).toFixed(2)}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>

              {!isReturnable && (
                <div className="rounded p-2 bg-destructive/10 text-destructive flex items-center gap-2 text-xs">
                  <AlertCircle className="h-4 w-4 flex-shrink-0" />
                  <span>This transaction cannot be returned because it is already {lookedUpTx.status}.</span>
                </div>
              )}

              {isReturnable && (
                <div className="space-y-1.5 pt-1">
                  <Label htmlFor="return-reason" className="text-xs">
                    Return Reason (Legally required under Nepal VAT Rule 17)
                  </Label>
                  <Input
                    id="return-reason"
                    value={reason}
                    onChange={(e) => setReason(e.target.value)}
                    placeholder="e.g. Defective item returned by customer"
                    className="text-xs h-8"
                  />
                </div>
              )}
            </div>
          )}

          {!lookedUpTx && !isLookingUp && (
            <div className="text-center py-8 text-muted-foreground space-y-1">
              <Receipt className="h-8 w-8 mx-auto opacity-40" />
              <p className="text-xs font-medium">Scan or enter bill number to initiate counter return</p>
              <p className="text-[11px] opacity-75">
                Restocks inventory and automatically generates an IRD-compliant Credit Note
              </p>
            </div>
          )}
        </div>

        <DialogFooter className="gap-2 sm:gap-0">
          <Button variant="outline" size="sm" onClick={() => onOpenChange(false)} disabled={isProcessing}>
            Cancel
          </Button>
          <Button
            type="button"
            size="sm"
            variant="destructive"
            onClick={handleConfirmReturn}
            disabled={!isReturnable || isProcessing}
            className="gap-1 font-semibold"
          >
            {isProcessing ? <Loader2 className="h-4 w-4 animate-spin" /> : <RotateCcw className="h-4 w-4" />}
            Confirm Return & Refund
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

