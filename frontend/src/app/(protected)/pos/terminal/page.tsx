"use client";

import * as React from "react";
import RestaurantPosTerminalPage from "@/app/(protected)/pos/restaurant/page";
import { Loader2, ParkingMeter, Play, RotateCcw, ShoppingCart, Wifi, WifiOff, RefreshCw } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Sheet, SheetContent, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { toast } from "sonner";
import { useIsMobile } from "@/hooks/use-mobile";
import { usePosCart, type CartLine } from "@/hooks/use-pos-cart";
import { useSelectedCompany } from "@/config/company-context";
import { usePosCapabilities } from "@/config/pos-capabilities";
import { usePosOfflineSync } from "@/hooks/use-pos-offline-sync";
import {
  enqueueOfflineTransaction,
  generateOfflineReceiptNumber,
  buildOfflineReceipt,
} from "@/lib/pos-offline-queue";
import { useLazyScanPosItemQuery } from "@/services/pos-scan.service";
import { useGetMyOpenPosSessionsQuery } from "@/services/pos-session.service";
import {
  useGetParkedPosTransactionsQuery,
  useCheckoutMutation,
  useParkTransactionMutation,
  useGetPosReceiptQuery,
  type PosInvoiceType,
  type PosPaymentMethod,
  type PosReceipt,
  type CheckoutRequest,
} from "@/services/pos-transaction.service";
import { getApiErrorMessage } from "@/services/error-handler";
import { SessionGate } from "@/components/pos/terminal/session-gate";
import { ScanField } from "@/components/pos/terminal/scan-field";
import { QuickItemsTerminal } from "@/components/pos/terminal/quick-items-terminal";
import { CartPanel } from "@/components/pos/terminal/cart-panel";
import { SettlementDialog } from "@/components/pos/terminal/settlement-dialog";
import { ReceiptDialog } from "@/components/pos/terminal/receipt-dialog";
import { PosReturnDialog } from "@/components/pos/terminal/pos-return-dialog";
import type { PosQuickItem } from "@/services/pos-quick-item.service";
import { formatPosCurrency as currency } from "@/lib/pos-format";
import { cn } from "@/lib/utils";

/**
 * The POS terminal — mobile first.
 *
 * On a phone the layout is a single column: session bar, scan field, quick-item
 * grid, and a sticky total bar that opens the cart as a bottom sheet. On a
 * desktop the cart becomes a permanent side panel. Both share one cart hook and
 * one set of dialogs, so the flow is identical on every device.
 *
 * The server is the single writer of money: every scan resolves the price
 * server-side, the cart re-prices through the preview endpoint on each change,
 * and checkout re-prices again before persisting.
 */
export default function PosTerminalPage() {
  const selectedCompany = useSelectedCompany();
  const capabilities = usePosCapabilities();
  const isRestaurantType =
    selectedCompany?.businessType === "RESTAURANT" ||
    selectedCompany?.businessType === "CAFE" ||
    selectedCompany?.businessType === "HOTEL";
  const isMobile = useIsMobile();
  const { data: openSessions, isLoading: isLoadingSessions } = useGetMyOpenPosSessionsQuery();
  const session = openSessions?.[0] ?? null;

  const cart = usePosCart(selectedCompany?.id);
  const previousCompanyIdRef = React.useRef<number | null>(null);
  React.useEffect(() => {
    if (
      previousCompanyIdRef.current !== null &&
      previousCompanyIdRef.current !== (selectedCompany?.id ?? null)
    ) {
       cart.clear();
       setReceiptId(null);
       setIsPaymentOpen(false);
       setIsCartOpen(false);
       setOrderNotes("");
       setScanError(null);
    }
    previousCompanyIdRef.current = selectedCompany?.id ?? null;
  }, [selectedCompany?.id, cart]);
  const [scanItem, scanState] = useLazyScanPosItemQuery();
  const [checkout, checkoutState] = useCheckoutMutation();
  const [parkTransaction, parkState] = useParkTransactionMutation();

  const [isCartOpen, setIsCartOpen] = React.useState(false);
  const [isPaymentOpen, setIsPaymentOpen] = React.useState(false);
  const [isReturnOpen, setIsReturnOpen] = React.useState(false);
  const [receiptId, setReceiptId] = React.useState<number | null>(null);
  const [offlineReceipt, setOfflineReceipt] = React.useState<PosReceipt | null>(null);
  const [orderNotes, setOrderNotes] = React.useState("");
  const [scanError, setScanError] = React.useState<string | null>(null);
  const [idempotencyKey, setIdempotencyKey] = React.useState<string | null>(null);
  const isCheckingOutRef = React.useRef(false);

  const { isOnline, pendingCount, isSyncing, refreshPendingCount, syncPendingTransactions } = usePosOfflineSync({
    companyId: selectedCompany?.id,
  });

  // A new cart is a new logical checkout attempt.
  const cartItemsSignature = React.useMemo(
    () => cart.lines.map((l) => `${l.itemId}:${l.quantity}`).join(","),
    [cart.lines]
  );

  React.useEffect(() => {
    setIdempotencyKey(null);
  }, [cartItemsSignature]);

  React.useEffect(() => {
    if (isPaymentOpen && !idempotencyKey) {
      setIdempotencyKey(crypto.randomUUID());
    }
  }, [isPaymentOpen, idempotencyKey]);
  const { data: receipt } = useGetPosReceiptQuery(receiptId ?? 0, { skip: receiptId === null });

  const { data: parked } = useGetParkedPosTransactionsQuery(undefined, { skip: !session });

  /** Resolves a code to a priced item and adds it to the cart. */
  const handleScan = React.useCallback(
    async (code: string) => {
      setScanError(null);
      try {
        const item = await scanItem(code).unwrap();
        cart.addLine({
          itemId: item.id,
          itemCode: item.sku,
          itemName: item.name,
          uomCode: item.uomCode,
          quantity: 1,
          discountPercentage: 0,
          unitPrice: item.unitPrice,
          vatType: item.vatType,
          vatRate: item.vatRate,
          hasExciseDuty: Boolean(item.hasExciseDuty),
        });
      } catch (error) {
        setScanError(getApiErrorMessage(error) || `Could not resolve '${code}'.`);
      }
    },
    [cart, scanItem]
  );

  /** Tapping a quick item resolves its price through the same scan path. */
  const handleQuickItem = React.useCallback(
    (quickItem: PosQuickItem) => {
      void handleScan(quickItem.itemCode);
    },
    [handleScan]
  );

  const handleCheckout = async (payment: {
    paymentMethod: PosPaymentMethod;
    amountTendered?: number;
    paymentReference?: string;
    customerId?: number;
    customerName?: string;
    customerPanNumber?: string;
    discountAmount?: number;
    invoiceType?: PosInvoiceType;
  }) => {
    if (!session || isCheckingOutRef.current) return;
    isCheckingOutRef.current = true;
    try {
      const checkoutPayload: CheckoutRequest = {
        sessionId: session.id,
        lines: cart.lines.map((line) => ({
          itemId: line.itemId,
          quantity: line.quantity,
          discountPercentage: line.discountPercentage,
          ...(line.freeQty && line.freeQty > 0 ? { freeQty: line.freeQty } : {}),
          ...(line.batchNumber?.trim() ? { batchNumber: line.batchNumber.trim() } : {}),
        })),
        ...payment,
        notes: orderNotes.trim() || undefined,
      };

      if (!isOnline) {
        // Direct offline transaction creation
        const tempSeq = generateOfflineReceiptNumber(session.branchId ?? null);
        const offlineSlip = buildOfflineReceipt({
          payload: checkoutPayload,
          tempReceiptNumber: tempSeq,
          companyId: session.companyId,
          branchId: session.branchId ?? null,
          cashierName: session.cashierName,
          registerCode: session.registerCode,
          registerName: session.registerName,
          sessionNumber: session.sessionNumber,
        });

        await enqueueOfflineTransaction({
          tempReceiptNumber: tempSeq,
          companyId: session.companyId,
          branchId: session.branchId ?? null,
          payload: checkoutPayload,
          receipt: offlineSlip,
          createdAt: new Date().toISOString(),
        });

        await refreshPendingCount();
        cart.clear();
        setIsPaymentOpen(false);
        setIsCartOpen(false);
        setOrderNotes("");
        setOfflineReceipt(offlineSlip);
        toast.warning(`Order recorded in offline mode (${tempSeq}). Slip printed, will auto-sync when online.`);
        return;
      }

      const transaction = await checkout({
        request: checkoutPayload,
        idempotencyKey: idempotencyKey ?? undefined,
      }).unwrap();
      cart.clear();
      setIsPaymentOpen(false);
      setIsCartOpen(false);
      setOrderNotes("");
      setReceiptId(transaction.id);
    } catch (error: unknown) {
      // If network fails during checkout attempt, fall back to offline queue
      const isNetworkError =
        typeof navigator !== "undefined" &&
        (!navigator.onLine || (error as { status?: string })?.status === "FETCH_ERROR");

      if (isNetworkError) {
        const tempSeq = generateOfflineReceiptNumber(session.branchId ?? null);
        const checkoutPayload: CheckoutRequest = {
          sessionId: session.id,
          lines: cart.lines.map((line) => ({
            itemId: line.itemId,
            quantity: line.quantity,
            discountPercentage: line.discountPercentage,
          })),
          ...payment,
          notes: orderNotes.trim() || undefined,
        };
        const offlineSlip = buildOfflineReceipt({
          payload: checkoutPayload,
          tempReceiptNumber: tempSeq,
          companyId: session.companyId,
          branchId: session.branchId ?? null,
          cashierName: session.cashierName,
          registerCode: session.registerCode,
          registerName: session.registerName,
          sessionNumber: session.sessionNumber,
        });

        await enqueueOfflineTransaction({
          tempReceiptNumber: tempSeq,
          companyId: session.companyId,
          branchId: session.branchId ?? null,
          payload: checkoutPayload,
          receipt: offlineSlip,
          createdAt: new Date().toISOString(),
        });

        await refreshPendingCount();
        cart.clear();
        setIsPaymentOpen(false);
        setIsCartOpen(false);
        setOrderNotes("");
        setOfflineReceipt(offlineSlip);
        toast.warning(`Network unreachable. Transaction queued offline (${tempSeq}).`);
      } else {
        toast.error(getApiErrorMessage(error) || "Checkout failed.");
      }
    } finally {
      isCheckingOutRef.current = false;
    }
  };

  const handlePark = async () => {
    if (!session) return;
    try {
      await parkTransaction({
        sessionId: session.id,
        lines: cart.lines.map((line) => ({
          itemId: line.itemId,
          quantity: line.quantity,
          discountPercentage: line.discountPercentage,
          ...(line.freeQty && line.freeQty > 0 ? { freeQty: line.freeQty } : {}),
          ...(line.batchNumber?.trim() ? { batchNumber: line.batchNumber.trim() } : {}),
        })),
      }).unwrap();
      cart.clear();
      setIsCartOpen(false);
      toast.success("Cart parked. Resume it any time from the parked list.");
    } catch (error) {
      toast.error(getApiErrorMessage(error) || "Could not park the cart.");
    }
  };

  /** Loads a parked cart back into the working cart (resume). */
  const handleResume = (transactionId: number) => {
    const target = parked?.content.find((t) => t.id === transactionId);
    if (!target) return;
    const lines: CartLine[] = target.lines.map((line) => ({
      itemId: line.itemId,
      itemCode: line.itemCode,
      itemName: line.itemName,
      uomCode: line.uomCode,
      quantity: line.quantity,
      discountPercentage: line.discountPercentage,
      unitPrice: line.unitPrice,
      vatType: line.vatType,
      vatRate: line.vatRate,
    }));
    cart.loadLines(lines);
    toast.success(`Resumed cart with ${lines.length} item(s).`);
  };

  // Cashier hotkeys: F2 pay, F4 park, F8 clear. Function keys never collide
  // with typing and the scan field keeps focus, so these fire mid-scan. The
  // latest park/clear handlers are read through a ref so the listener binds
  // once per session instead of re-subscribing on every cart change.
  const hotkeyActions = React.useRef({ park: handlePark, clear: cart.clear });
  React.useEffect(() => {
    hotkeyActions.current = { park: handlePark, clear: cart.clear };
  });

  React.useEffect(() => {
    if (!session) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (isPaymentOpen || receiptId !== null || cart.lines.length === 0) return;
      if (event.key === "F2") {
        event.preventDefault();
        setIsPaymentOpen(true);
      } else if (event.key === "F4") {
        event.preventDefault();
        void hotkeyActions.current.park();
      } else if (event.key === "F8") {
        event.preventDefault();
        hotkeyActions.current.clear();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [session, isPaymentOpen, receiptId, cart.lines.length]);

  if (isRestaurantType) {
    return <RestaurantPosTerminalPage />;
  }

  if (isLoadingSessions) {
    return (
      <div className="flex items-center justify-center py-20">
        <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
      </div>
    );
  }

  if (!session) {
    return (
      <div className="p-4">
        <SessionGate />
      </div>
    );
  }

  const cartActions = (
    <>
      <Button
        className="h-12 w-full"
        disabled={cart.lines.length === 0 || checkoutState.isLoading}
        onClick={() => setIsPaymentOpen(true)}
        title="Pay (F2)"
      >
        {checkoutState.isLoading && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
        Charge {currency(cart.preview.total)}
      </Button>
      <Button
        variant="outline"
        className="h-12 w-full"
        disabled={cart.lines.length === 0 || parkState.isLoading}
        onClick={handlePark}
        title="Park cart (F4)"
      >
        <ParkingMeter className="mr-2 h-4 w-4" />
        Park cart
      </Button>
    </>
  );

  return (
    <div className="flex h-[calc(100dvh-4rem)] flex-col lg:h-[calc(100dvh-4rem)] lg:flex-row">
      {/* Main column: session bar, scan, quick grid */}
      <div className="flex-1 space-y-4 overflow-y-auto p-4 pb-28 lg:pb-4">
        <header className="rounded-lg border bg-card p-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-sm font-semibold">{session.registerName}</p>
              <p className="text-xs text-muted-foreground">
                Session {session.sessionNumber} · {session.cashierName}
              </p>
            </div>
            <div className="flex items-center gap-3">
              {isOnline ? (
                <Badge variant="outline" className="gap-1 border-emerald-500/30 bg-emerald-50 text-emerald-700 dark:bg-emerald-950/30 dark:text-emerald-400">
                  <Wifi className="h-3 w-3" />
                  <span className="text-xs">Online</span>
                </Badge>
              ) : (
                <Badge variant="outline" className="gap-1 border-amber-500/40 bg-amber-50 text-amber-700 dark:bg-amber-950/30 dark:text-amber-400">
                  <WifiOff className="h-3 w-3" />
                  <span className="text-xs">Offline</span>
                </Badge>
              )}
              {pendingCount > 0 && (
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => void syncPendingTransactions()}
                  disabled={isSyncing || !isOnline}
                  className="gap-1 text-xs h-8 border-amber-500/40 text-amber-700 bg-amber-50/50 hover:bg-amber-100 dark:bg-amber-950/20"
                >
                  <RefreshCw className={cn("h-3 w-3", isSyncing && "animate-spin")} />
                  Sync ({pendingCount})
                </Button>
              )}
              <Button
                variant="outline"
                size="sm"
                onClick={() => setIsReturnOpen(true)}
                className="gap-1.5 text-xs h-8 border-destructive/30 text-destructive hover:bg-destructive/10"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Bill Return (बिल फिर्ता)
              </Button>
              <div className="text-right">
                <p className="text-xs text-muted-foreground">Session sales</p>
                <p className="text-sm font-bold">{currency(session.grossSales)}</p>
              </div>
            </div>
          </div>
        </header>

        {capabilities.barcodeScanning && (
          <ScanField
            onScan={(code) => void handleScan(code)}
            error={scanError}
            onClearError={() => setScanError(null)}
          />
        )}

        {capabilities.productGrid && (
          <QuickItemsTerminal
            registerId={session.registerId}
            onSelect={handleQuickItem}
            disabled={scanState.isLoading}
          />
        )}

        {capabilities.orderTypes && (
          <div className="space-y-1">
            <label className="text-xs font-medium text-muted-foreground" htmlFor="order-notes">
              Order notes
            </label>
            <input
              id="order-notes"
              value={orderNotes}
              onChange={(event) => setOrderNotes(event.target.value)}
              placeholder="Dine-in / takeaway notes"
              className="h-9 w-full rounded-md border bg-background px-3 text-sm"
            />
          </div>
        )}

        {parked && parked.content.length > 0 && (
          <section className="rounded-lg border p-3">
            <h2 className="mb-2 text-sm font-semibold">Parked carts</h2>
            <ul className="space-y-1">
              {parked.content.map((transaction) => (
                <li key={transaction.id} className="flex items-center justify-between gap-2">
                  <span className="text-sm text-muted-foreground">
                    {transaction.lines.length} item(s) · {currency(transaction.totalAmount)}
                  </span>
                  <Button size="sm" variant="secondary" onClick={() => void handleResume(transaction.id)}>
                    <Play className="mr-1 h-3 w-3" />
                    Resume
                  </Button>
                </li>
              ))}
            </ul>
          </section>
        )}
      </div>

      {/* Desktop: permanent cart panel */}
      {!isMobile && (
        <aside className="w-96 shrink-0 overflow-y-auto border-l bg-card p-4">
          <CartPanel
            lines={cart.lines}
            preview={cart.preview}
            isPreviewing={cart.isPreviewing}
            onQuantityChange={cart.setQuantity}
            onDiscountChange={cart.setDiscount}
            onFreeQtyChange={cart.setFreeQty}
            onBatchNumberChange={cart.setBatchNumber}
            onRemove={cart.removeLine}
            onClear={cart.clear}
            actions={cartActions}
          />
        </aside>
      )}

      {/* Mobile: sticky total bar + cart bottom sheet */}
      {isMobile && (
        <>
          <div className="fixed inset-x-0 bottom-0 z-30 border-t bg-card p-3 pb-[max(0.75rem,env(safe-area-inset-bottom))]">
            <Button
              className="h-12 w-full"
              disabled={cart.lines.length === 0}
              onClick={() => setIsCartOpen(true)}
            >
              <ShoppingCart className="mr-2 h-5 w-5" />
              View cart ({cart.lines.length}) · {currency(cart.preview.total)}
            </Button>
          </div>

          <Sheet open={isCartOpen} onOpenChange={setIsCartOpen}>
            <SheetContent side="bottom" className="max-h-[85dvh] overflow-y-auto">
              <SheetHeader>
                <SheetTitle>Cart</SheetTitle>
              </SheetHeader>
              <div className="mt-4">
                <CartPanel
                  lines={cart.lines}
                  preview={cart.preview}
                  isPreviewing={cart.isPreviewing}
                  onQuantityChange={cart.setQuantity}
                  onDiscountChange={cart.setDiscount}
                  onFreeQtyChange={cart.setFreeQty}
                  onBatchNumberChange={cart.setBatchNumber}
                  onRemove={cart.removeLine}
                  onClear={cart.clear}
                  actions={cartActions}
                />
              </div>
            </SheetContent>
          </Sheet>
        </>
      )}

      <SettlementDialog
        open={isPaymentOpen}
        onOpenChange={setIsPaymentOpen}
        total={cart.preview.total}
        subtotal={cart.preview.subtotal}
        vatTotal={cart.preview.vatTotal}
        hasExciseItem={cart.lines.some((l) => Boolean(l.hasExciseDuty))}
        nonTaxableAmount={
          cart.lines
            .filter((l) => l.vatType === "EXEMPT" || l.vatType === "ZERO_RATED" || l.vatRate === 0)
            .reduce((sum, l) => sum + (l.unitPrice * l.quantity * (1 - l.discountPercentage / 100)), 0)
        }
        isSubmitting={checkoutState.isLoading}
        onConfirm={(payment) => void handleCheckout(payment)}
      />

      <PosReturnDialog
        open={isReturnOpen}
        onOpenChange={setIsReturnOpen}
      />

      <ReceiptDialog
        open={receiptId !== null || offlineReceipt !== null}
        onOpenChange={(open) => {
          if (!open) {
            setReceiptId(null);
            setOfflineReceipt(null);
          }
        }}
        receipt={offlineReceipt ?? ((receipt as PosReceipt | undefined) ?? null)}
      />
    </div>
  );
}
