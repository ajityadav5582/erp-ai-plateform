"use client";

import * as React from "react";
import Link from "next/link";
import { QRCodeSVG } from "qrcode.react";
import {
  AlertTriangle,
  CheckCircle2,
  ExternalLink,
  Landmark,
  Loader2,
  QrCode,
  RefreshCw,
  Smartphone,
  Wallet,
} from "lucide-react";
import { toast } from "sonner";

import { getEnv } from "@/config/env";
import { getApiErrorMessage } from "@/services/error-handler";
import {
  type EnabledPaymentProviderSummary,
  type PaymentIntentResponse,
  type PaymentProviderType,
  type PaymentSourceType,
  type PaymentStatus,
  useConfirmManualPaymentMutation,
  useGetEnabledProvidersForBranchQuery,
  useInitiatePaymentMutation,
  useLazyGetPaymentStatusQuery,
  useRecheckPaymentMutation,
} from "@/services/payment-config.service";

import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

export interface PaymentCheckoutModalProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  companyId: number;
  branchId?: number | null;
  amount: number;
  sourceType: PaymentSourceType;
  sourceId?: number | null;
  description?: string;
  onConfirmed: (result: {
    status: PaymentStatus;
    provider: PaymentProviderType;
    internalRef: string;
    providerRef: string | null;
  }) => void;
}

const PROVIDER_META: Record<
  PaymentProviderType,
  { label: string; icon: typeof Wallet }
> = {
  FONEPAY: { label: "Fonepay QR", icon: QrCode },
  ESEWA: { label: "eSewa", icon: Wallet },
  KHALTI: { label: "Khalti", icon: Smartphone },
  BANK_TRANSFER: { label: "Bank Transfer", icon: Landmark },
};

function makeIdempotencyKey(sourceType: PaymentSourceType, sourceId?: number | null): string {
  const suffix =
    typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
      ? crypto.randomUUID().slice(0, 12)
      : `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  return `${sourceType}-${sourceId ?? "DRAFT"}-${suffix}`;
}

const ESEWA_FORM_FIELD_ORDER = [
  "amount",
  "tax_amount",
  "total_amount",
  "transaction_uuid",
  "product_code",
  "product_service_charge",
  "product_delivery_charge",
  "success_url",
  "failure_url",
  "signed_field_names",
  "signature",
] as const;

function parseRawQueryParamsPreservingPlus(query: string): Record<string, string> {
  const fields: Record<string, string> = {};
  if (!query) return fields;
  for (const part of query.split("&")) {
    if (!part) continue;
    const eqIdx = part.indexOf("=");
    const rawKey = eqIdx >= 0 ? part.slice(0, eqIdx) : part;
    const rawVal = eqIdx >= 0 ? part.slice(eqIdx + 1) : "";
    const key = decodeURIComponent(rawKey);
    const val = decodeURIComponent(rawVal.replace(/\+/g, "%2B"));
    fields[key] = val;
  }
  return fields;
}

function submitEsewaPostForm(
  redirectUrl: string,
  formFields?: Record<string, string> | null
) {
  if (typeof document === "undefined") return;
  const qIdx = redirectUrl.indexOf("?");
  const actionUrl = qIdx >= 0 ? redirectUrl.slice(0, qIdx) : redirectUrl;
  const fallbackQueryFields =
    qIdx >= 0 ? parseRawQueryParamsPreservingPlus(redirectUrl.slice(qIdx + 1)) : {};

  const mergedFields: Record<string, string> = {
    ...fallbackQueryFields,
    ...(formFields ?? {}),
  };
  if (mergedFields.product_service_charge === undefined) {
    mergedFields.product_service_charge = "0";
  }
  if (mergedFields.product_delivery_charge === undefined) {
    mergedFields.product_delivery_charge = "0";
  }

  const form = document.createElement("form");
  form.method = "POST";
  form.action = actionUrl;
  form.target = "_blank";
  form.style.display = "none";

  const appended = new Set<string>();
  for (const key of ESEWA_FORM_FIELD_ORDER) {
    if (mergedFields[key] !== undefined) {
      const input = document.createElement("input");
      input.type = "hidden";
      input.name = key;
      input.value = mergedFields[key]!;
      form.appendChild(input);
      appended.add(key);
    }
  }
  for (const [key, val] of Object.entries(mergedFields)) {
    if (!appended.has(key) && val !== undefined) {
      const input = document.createElement("input");
      input.type = "hidden";
      input.name = key;
      input.value = val;
      form.appendChild(input);
    }
  }

  document.body.appendChild(form);
  form.submit();
  document.body.removeChild(form);
}

function openGatewayCheckout(
  provider: PaymentProviderType,
  redirectUrl: string | null | undefined,
  formFields?: Record<string, string> | null
) {
  if (typeof window === "undefined" || !redirectUrl) return;
  if (provider === "ESEWA" || redirectUrl.includes("/api/epay/main/v2/form")) {
    submitEsewaPostForm(redirectUrl, formFields);
    return;
  }
  window.open(redirectUrl, "_blank", "noopener,noreferrer");
}

export function PaymentCheckoutModal({
  open,
  onOpenChange,
  companyId,
  branchId,
  amount,
  sourceType,
  sourceId,
  description,
  onConfirmed,
}: PaymentCheckoutModalProps) {
  const {
    data: enabledProviders = [],
    isLoading: loadingProviders,
  } = useGetEnabledProvidersForBranchQuery(
    { companyId, branchId: branchId ?? undefined },
    { skip: !open || companyId <= 0 }
  );

  const [selectedProvider, setSelectedProvider] =
    React.useState<PaymentProviderType | null>(null);
  const [intent, setIntent] = React.useState<PaymentIntentResponse | null>(null);
  const [liveStatus, setLiveStatus] = React.useState<PaymentStatus | null>(null);
  const [secondsLeft, setSecondsLeft] = React.useState<number>(300);
  const [manualRef, setManualRef] = React.useState("");
  const [errorText, setErrorText] = React.useState<string | null>(null);

  const [initiatePayment, { isLoading: initiating }] = useInitiatePaymentMutation();
  const [fetchStatus] = useLazyGetPaymentStatusQuery();
  const [recheckPayment, { isLoading: rechecking }] = useRecheckPaymentMutation();
  const [confirmManualPayment, { isLoading: confirmingManual }] =
    useConfirmManualPaymentMutation();

  const notifiedRef = React.useRef<string | null>(null);

  React.useEffect(() => {
    setIntent(null);
    setLiveStatus(null);
    setSecondsLeft(300);
    setManualRef("");
    setErrorText(null);
    notifiedRef.current = null;
  }, [amount, companyId, branchId]);

  React.useEffect(() => {
    if (!open) {
      setSelectedProvider(null);
      setIntent(null);
      setLiveStatus(null);
      setSecondsLeft(300);
      setManualRef("");
      setErrorText(null);
      notifiedRef.current = null;
      return;
    }
    if (enabledProviders.length > 0 && !selectedProvider) {
      setSelectedProvider(enabledProviders[0]!.provider);
    }
  }, [open, enabledProviders, selectedProvider]);

  const activeSummary: EnabledPaymentProviderSummary | undefined = React.useMemo(
    () => enabledProviders.find((p) => p.provider === selectedProvider),
    [enabledProviders, selectedProvider]
  );

  const startInitiation = React.useCallback(
    async (provider: PaymentProviderType) => {
      if (!companyId || amount <= 0) {
        setErrorText("Payable amount must be greater than NPR 0.00 to initiate gateway payment.");
        return;
      }
      setErrorText(null);
      setLiveStatus(null);
      notifiedRef.current = null;
      try {
        const apiBase = getEnv().API_BASE_URL.replace(/\/+$/, "");
        const esewaWebhook = `${apiBase}/integration/payments/webhooks/esewa`;
        const res = await initiatePayment({
          companyId,
          payload: {
            branchId: branchId ?? null,
            provider,
            sourceType,
            sourceId: sourceId ?? null,
            amount,
            currency: "NPR",
            idempotencyKey: makeIdempotencyKey(sourceType, sourceId),
            description: description || `${sourceType} payment`,
            ...(provider === "ESEWA"
              ? {
                  returnUrl: esewaWebhook,
                  failureUrl: `${esewaWebhook}/failed`,
                }
              : provider === "KHALTI"
                ? {
                    returnUrl: `${apiBase}/integration/payments/webhooks/khalti`,
                  }
                : {}),
          },
        }).unwrap();
        setIntent(res);
        setLiveStatus(res.status);
        if (res.expiresAt) {
          const remaining = Math.max(
            0,
            Math.floor((new Date(res.expiresAt).getTime() - Date.now()) / 1000)
          );
          setSecondsLeft(remaining > 0 ? remaining : 300);
        } else {
          setSecondsLeft(300);
        }
        if (
          (provider === "ESEWA" || provider === "KHALTI") &&
          res.qrMode !== "STATIC_QR" &&
          res.redirectUrl
        ) {
          openGatewayCheckout(provider, res.redirectUrl, res.formFields);
        }
      } catch (err) {
        const msg = getApiErrorMessage(err, "Failed to initiate payment");
        setErrorText(msg);
      }
    },
    [amount, branchId, companyId, description, initiatePayment, sourceId, sourceType]
  );

  const isManualFlow =
    activeSummary?.qrMode === "STATIC_QR" ||
    selectedProvider === "BANK_TRANSFER";

  const isDynamicApiFlow =
    Boolean(intent) &&
    !isManualFlow &&
    liveStatus !== "CONFIRMED" &&
    liveStatus !== "FAILED" &&
    liveStatus !== "EXPIRED" &&
    secondsLeft > 0;

  React.useEffect(() => {
    if (!open || !isDynamicApiFlow) return;
    const timer = window.setInterval(() => {
      setSecondsLeft((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [open, isDynamicApiFlow]);

  React.useEffect(() => {
    if (!open || !intent || !isDynamicApiFlow) return;
    const poll = window.setInterval(async () => {
      try {
        const res = await fetchStatus(
          { internalRef: intent.internalRef, companyId },
          false
        ).unwrap();
        setLiveStatus(res.status);
        if (
          res.status === "CONFIRMED" &&
          notifiedRef.current !== res.internalRef
        ) {
          notifiedRef.current = res.internalRef;
          toast.success("Payment confirmed!");
          onConfirmed({
            status: res.status,
            provider: res.provider,
            internalRef: res.internalRef,
            providerRef: res.providerRef,
          });
        }
      } catch {
        // Silent retry on next poll tick
      }
    }, 2500);
    return () => window.clearInterval(poll);
  }, [companyId, fetchStatus, intent, isDynamicApiFlow, onConfirmed, open]);

  const handleSelectProvider = (provider: PaymentProviderType) => {
    setSelectedProvider(provider);
    setIntent(null);
    setLiveStatus(null);
    setManualRef("");
    setErrorText(null);
    notifiedRef.current = null;
  };

  const handleManualConfirm = async () => {
    if (manualRef.trim().length < 4) {
      toast.error("Enter at least the last 4–6 digits of the transaction reference");
      return;
    }
    let activeIntent = intent;
    try {
      if (!activeIntent && selectedProvider) {
        activeIntent = await initiatePayment({
          companyId,
          payload: {
            branchId: branchId ?? null,
            provider: selectedProvider,
            sourceType,
            sourceId: sourceId ?? null,
            amount,
            currency: "NPR",
            idempotencyKey: makeIdempotencyKey(sourceType, sourceId),
            description: description || `${sourceType} manual settlement`,
          },
        }).unwrap();
        setIntent(activeIntent);
      }
      if (!activeIntent) return;
      const confirmed = await confirmManualPayment({
        internalRef: activeIntent.internalRef,
        reference: manualRef.trim(),
        amount: amount.toFixed(2),
        companyId,
      }).unwrap();
      setLiveStatus(confirmed.status);
      if (confirmed.status === "CONFIRMED") {
        notifiedRef.current = confirmed.internalRef;
        toast.success("Payment confirmed!");
        onConfirmed({
          status: confirmed.status,
          provider: confirmed.provider,
          internalRef: confirmed.internalRef,
          providerRef: confirmed.providerRef,
        });
      }
    } catch (err) {
      toast.error("Manual confirmation failed", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleRecheck = async () => {
    if (!intent) return;
    setErrorText(null);
    try {
      const res = await recheckPayment({
        internalRef: intent.internalRef,
        companyId,
      }).unwrap();
      setLiveStatus(res.status);
      if (res.status === "CONFIRMED") {
        if (notifiedRef.current !== res.internalRef) {
          notifiedRef.current = res.internalRef;
          toast.success("Payment confirmed!");
          onConfirmed({
            status: res.status,
            provider: res.provider,
            internalRef: res.internalRef,
            providerRef: res.providerRef,
          });
        }
      } else if (res.status === "EXPIRED") {
        setSecondsLeft(0);
        toast.warning("Payment intent expired.");
      } else if (res.status === "FAILED") {
        setErrorText("Payment was marked FAILED by the gateway.");
      } else {
        toast.info("Payment is still pending confirmation at the gateway.");
      }
    } catch (err) {
      setErrorText(getApiErrorMessage(err, "Failed to re-check payment status"));
    }
  };

  const canManualRecheck =
    Boolean(intent) &&
    (liveStatus === "INITIATED" || liveStatus === "PENDING");

  const isExpired =
    liveStatus === "EXPIRED" || (Boolean(intent) && !isManualFlow && secondsLeft <= 0);
  const mins = String(Math.floor(secondsLeft / 60)).padStart(2, "0");
  const secs = String(secondsLeft % 60).padStart(2, "0");

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>Digital Payment Checkout</DialogTitle>
          <DialogDescription>
            Pay NPR {amount.toFixed(2)} using an enabled Nepal payment gateway.
          </DialogDescription>
        </DialogHeader>

        {loadingProviders ? (
          <div className="flex items-center justify-center py-8">
            <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
          </div>
        ) : amount <= 0 ? (
          <div className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800 space-y-1">
            <div className="flex items-center gap-2 font-semibold">
              <AlertTriangle className="h-4 w-4" />
              Payable Amount Must Exceed Zero
            </div>
            <p className="text-xs">
              Digital gateway payments require a payable amount greater than NPR 0.00.
            </p>
          </div>
        ) : enabledProviders.length === 0 ? (
          <div className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800 space-y-1">
            <div className="flex items-center gap-2 font-semibold">
              <AlertTriangle className="h-4 w-4" />
              No payment gateway configured for this branch
            </div>
              <p className="text-xs">
                Configure and enable eSewa, Khalti, Fonepay QR, or Bank Transfer under{" "}
                <Link
                  href={`/companies/${companyId}/settings?tab=payments`}
                  onClick={() => onOpenChange(false)}
                  className="font-medium underline underline-offset-2 hover:text-amber-950"
                >
                  Company Settings → Payment Gateways
                </Link>
                , or record a manual Trace ID / Reference.
              </p>
          </div>
        ) : (
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-2">
              {enabledProviders.map((p) => {
                const meta = PROVIDER_META[p.provider];
                const Icon = meta.icon;
                const active = selectedProvider === p.provider;
                return (
                  <Button
                    key={p.provider}
                    type="button"
                    variant={active ? "default" : "outline"}
                    className="h-12 justify-start gap-2"
                    onClick={() => handleSelectProvider(p.provider)}
                  >
                    <Icon className="h-4 w-4 shrink-0" />
                    <span className="truncate text-xs font-semibold">{meta.label}</span>
                  </Button>
                );
              })}
            </div>

            {errorText && (
              <div className="rounded-md border border-destructive/40 bg-destructive/10 p-2.5 text-xs text-destructive">
                {errorText}
              </div>
            )}

            {liveStatus === "CONFIRMED" && (
              <div className="flex items-center justify-center gap-2 rounded-lg border border-emerald-300 bg-emerald-50 p-4 text-emerald-800 font-semibold">
                <CheckCircle2 className="h-5 w-5" />
                Paid ✓
              </div>
            )}

            {selectedProvider === "FONEPAY" &&
              activeSummary?.qrMode === "DYNAMIC_API" &&
              liveStatus !== "CONFIRMED" && (
                <div className="rounded-lg border p-4 text-center space-y-3">
                  {!intent ? (
                    <Button
                      type="button"
                      onClick={() => void startInitiation("FONEPAY")}
                      disabled={initiating}
                      className="w-full"
                    >
                      {initiating && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                      Generate Dynamic QR (NPR {amount.toFixed(2)})
                    </Button>
                  ) : isExpired ? (
                    <div className="space-y-3">
                      <p className="text-sm font-medium text-amber-700">
                        Dynamic QR expired after 5 minutes.
                      </p>
                      <Button
                        type="button"
                        onClick={() => void startInitiation("FONEPAY")}
                        disabled={initiating}
                      >
                        <RefreshCw className="mr-2 h-4 w-4" />
                        Regenerate QR
                      </Button>
                    </div>
                  ) : (
                    <>
                      {intent.qrPayload && (
                        <div className="inline-flex rounded-lg bg-white p-3 shadow-xs border">
                          <QRCodeSVG value={intent.qrPayload} size={200} />
                        </div>
                      )}
                      <div className="flex items-center justify-center gap-2 text-xs text-muted-foreground">
                        <Badge variant="outline" className="font-mono">
                          Expires in {mins}:{secs}
                        </Badge>
                        <span>Waiting for payment confirmation…</span>
                      </div>
                      <div className="text-[11px] font-mono text-muted-foreground">
                        Ref: {intent.internalRef}
                      </div>
                      {canManualRecheck && (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => void handleRecheck()}
                          disabled={rechecking}
                        >
                          <RefreshCw
                            className={`mr-1.5 h-3.5 w-3.5 ${rechecking ? "animate-spin" : ""}`}
                          />
                          {rechecking ? "Re-checking..." : "Re-check Status"}
                        </Button>
                      )}
                    </>
                  )}
                </div>
              )}

            {(selectedProvider === "ESEWA" || selectedProvider === "KHALTI") &&
              activeSummary?.qrMode !== "STATIC_QR" &&
              liveStatus !== "CONFIRMED" && (
                <div className="rounded-lg border p-4 space-y-3 text-center">
                  {!intent ? (
                    <Button
                      type="button"
                      onClick={() => void startInitiation(selectedProvider)}
                      disabled={initiating}
                      className="w-full"
                    >
                      {initiating && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                      Pay with {PROVIDER_META[selectedProvider].label} (NPR {amount.toFixed(2)})
                    </Button>
                  ) : (
                    <>
                      <p className="text-xs text-muted-foreground">
                        Complete payment in the {PROVIDER_META[selectedProvider].label} checkout window. Polling status automatically…
                      </p>
                      {intent.redirectUrl && (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() =>
                            openGatewayCheckout(
                              selectedProvider,
                              intent.redirectUrl,
                              intent.formFields
                            )
                          }
                        >
                          <ExternalLink className="mr-1.5 h-3.5 w-3.5" />
                          Reopen {PROVIDER_META[selectedProvider].label} Checkout
                        </Button>
                      )}
                      <div className="text-[11px] font-mono text-muted-foreground">
                        Ref: {intent.internalRef} · Status: {liveStatus ?? "PENDING"}
                      </div>
                      {canManualRecheck && (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => void handleRecheck()}
                          disabled={rechecking}
                        >
                          <RefreshCw
                            className={`mr-1.5 h-3.5 w-3.5 ${rechecking ? "animate-spin" : ""}`}
                          />
                          {rechecking ? "Re-checking..." : "Re-check Status"}
                        </Button>
                      )}
                    </>
                  )}
                </div>
              )}

            {isManualFlow && activeSummary && liveStatus !== "CONFIRMED" && (
              <div className="rounded-lg border p-4 space-y-3">
                {activeSummary.bankName && (
                  <div className="rounded-md bg-muted/40 p-3 text-xs space-y-1">
                    <div className="font-semibold">{activeSummary.bankName}</div>
                    <div>Account Name: {activeSummary.bankAccountName}</div>
                    <div className="font-mono">A/C #: {activeSummary.bankAccountNumber}</div>
                  </div>
                )}

                {activeSummary.staticQrPayload && (
                  <div className="flex flex-col items-center gap-2">
                    <div className="inline-flex rounded-lg bg-white p-2.5 border">
                      <QRCodeSVG value={activeSummary.staticQrPayload} size={170} />
                    </div>
                    <span className="text-[11px] text-muted-foreground">
                      Scan static QR to pay NPR {amount.toFixed(2)}
                    </span>
                  </div>
                )}

                <div className="space-y-1.5">
                  <Label htmlFor="manual-ref-input">Last 4–6 digits of Ref *</Label>
                  <Input
                    id="manual-ref-input"
                    value={manualRef}
                    onChange={(e) => setManualRef(e.target.value)}
                    placeholder="e.g., 847291"
                  />
                </div>

                <Button
                  type="button"
                  className="w-full"
                  onClick={() => void handleManualConfirm()}
                  disabled={confirmingManual || initiating || manualRef.trim().length < 4}
                >
                  {(confirmingManual || initiating) && (
                    <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                  )}
                  Confirm Payment
                </Button>
              </div>
            )}
          </div>
        )}

        <DialogFooter>
          <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
            Close
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
