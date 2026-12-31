"use client";

import { useMemo, useState } from "react";
import { toast } from "sonner";
import {
  Building2,
  CheckCircle2,
  Copy,
  CreditCard,
  Eye,
  EyeOff,
  FlaskConical,
  Landmark,
  Loader2,
  Play,
  QrCode,
  ShieldCheck,
  Smartphone,
  Wallet,
} from "lucide-react";

import { getEnv } from "@/config/env";
import { useAppSelector } from "@/store/hooks";
import { getApiErrorMessage } from "@/services/error-handler";
import { useGetBranchesQuery } from "@/services/branch.service";
import {
  type PaymentConfigResponse,
  type PaymentIntentResponse,
  type PaymentMode,
  type PaymentProviderType,
  type PaymentQrMode,
  useGetPaymentConfigsQuery,
  useRunSmokeTestMutation,
  useSavePaymentConfigMutation,
  useTestPaymentConfigMutation,
} from "@/services/payment-config.service";

import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import { Switch } from "@/components/ui/switch";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Textarea } from "@/components/ui/textarea";

interface ProviderCardMeta {
  provider: PaymentProviderType;
  title: string;
  subtitle: string;
  clearingLabel: string;
  icon: typeof Wallet;
}

const PROVIDERS: ProviderCardMeta[] = [
  {
    provider: "ESEWA",
    title: "eSewa",
    subtitle: "Nepal digital wallet & ePay merchant checkout",
    clearingLabel: "1021 — Fonepay QR / Digital Wallet Clearing",
    icon: Wallet,
  },
  {
    provider: "KHALTI",
    title: "Khalti",
    subtitle: "Khalti ePayment v2 wallet & mobile banking",
    clearingLabel: "1021 — Fonepay QR / Digital Wallet Clearing",
    icon: Smartphone,
  },
  {
    provider: "FONEPAY",
    title: "Fonepay QR",
    subtitle: "Interoperable NepalPay / Fonepay dynamic & static QR",
    clearingLabel: "1021 — Fonepay QR / Digital Wallet Clearing",
    icon: QrCode,
  },
  {
    provider: "BANK_TRANSFER",
    title: "Bank Transfer",
    subtitle: "Direct corporate bank deposit & static QR instructions",
    clearingLabel: "1020 — Bank Account (Primary)",
    icon: Landmark,
  },
];

type CardBadgeStatus = "NOT_CONFIGURED" | "SANDBOX" | "LIVE" | "LIVE_VERIFIED";

function resolveStatusBadge(cfg: PaymentConfigResponse | undefined): CardBadgeStatus {
  if (!cfg) return "NOT_CONFIGURED";
  if (cfg.mode === "LIVE" && cfg.lastVerifiedAt) return "LIVE_VERIFIED";
  if (cfg.mode === "LIVE") return "LIVE";
  return "SANDBOX";
}

function renderStatusBadge(status: CardBadgeStatus) {
  switch (status) {
    case "LIVE_VERIFIED":
      return (
        <Badge className="bg-emerald-100 text-emerald-800 border-emerald-200">
          <CheckCircle2 className="mr-1 h-3.5 w-3.5" />
          Live Verified
        </Badge>
      );
    case "LIVE":
      return <Badge className="bg-blue-100 text-blue-800 border-blue-200">Live</Badge>;
    case "SANDBOX":
      return <Badge className="bg-amber-100 text-amber-800 border-amber-200">Sandbox</Badge>;
    default:
      return <Badge variant="secondary">Not Configured</Badge>;
  }
}

export interface PaymentGatewaysManagerProps {
  companyId: number;
  companyName?: string;
  embedded?: boolean;
}

export function PaymentGatewaysManager({
  companyId,
  companyName = "Active Company",
  embedded = false,
}: PaymentGatewaysManagerProps) {
  const tenantId = useAppSelector((s) => s.auth.tenantId);

  const [scopeBranchId, setScopeBranchId] = useState<number | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [activeProvider, setActiveProvider] = useState<PaymentProviderType>("ESEWA");

  const [drawerBranchId, setDrawerBranchId] = useState<number | null>(null);
  const [mode, setMode] = useState<PaymentMode>("SANDBOX");
  const [qrMode, setQrMode] = useState<PaymentQrMode>("DYNAMIC_API");
  const [merchantCode, setMerchantCode] = useState("");
  const [terminalId, setTerminalId] = useState("");
  const [apiUsername, setApiUsername] = useState("");
  const [secretKey, setSecretKey] = useState("");
  const [showSecret, setShowSecret] = useState(false);
  const [staticQrPayload, setStaticQrPayload] = useState("");
  const [bankName, setBankName] = useState("");
  const [bankAccountName, setBankAccountName] = useState("");
  const [bankAccountNumber, setBankAccountNumber] = useState("");
  const [enabled, setEnabled] = useState(false);
  const [sandboxDefaultsApplied, setSandboxDefaultsApplied] = useState(false);
  const [smokeResult, setSmokeResult] = useState<PaymentIntentResponse | null>(null);

  const { data: branchesPage } = useGetBranchesQuery(
    { size: 100 },
    { skip: companyId <= 0 }
  );
  const branches = useMemo(() => branchesPage?.content ?? [], [branchesPage]);

  const {
    data: configs = [],
    isLoading,
    refetch,
  } = useGetPaymentConfigsQuery(
    {
      tenantId: tenantId ?? undefined,
      companyId,
      branchId: scopeBranchId,
    },
    { skip: companyId <= 0 }
  );

  const [savePaymentConfig, { isLoading: saving }] = useSavePaymentConfigMutation();
  const [testPaymentConfig, { isLoading: testing }] = useTestPaymentConfigMutation();
  const [runSmokeTest, { isLoading: smoking }] = useRunSmokeTestMutation();

  const resolveEffectiveConfig = (
    provider: PaymentProviderType,
    branchId: number | null
  ): PaymentConfigResponse | undefined => {
    if (branchId !== null) {
      const branchMatch = configs.find(
        (c) => c.provider === provider && c.branchId === branchId
      );
      if (branchMatch) return branchMatch;
    }
    return configs.find((c) => c.provider === provider && c.branchId === null);
  };

  const resolveExactConfig = (
    provider: PaymentProviderType,
    branchId: number | null
  ): PaymentConfigResponse | undefined => {
    return configs.find(
      (c) => c.provider === provider && (c.branchId ?? null) === branchId
    );
  };

  const populateFormFromConfig = (
    provider: PaymentProviderType,
    branchId: number | null
  ) => {
    const existing = resolveExactConfig(provider, branchId);
    setMode(existing?.mode ?? "SANDBOX");
    setQrMode(
      existing?.qrMode ??
        (provider === "BANK_TRANSFER" ? "NOT_APPLICABLE" : "DYNAMIC_API")
    );
    setMerchantCode(existing?.merchantCode ?? "");
    setTerminalId(existing?.terminalId ?? "");
    setApiUsername(existing?.apiUsername ?? "");
    setSecretKey("");
    setShowSecret(false);
    setStaticQrPayload(existing?.staticQrPayload ?? "");
    setBankName(existing?.bankName ?? "");
    setBankAccountName(existing?.bankAccountName ?? "");
    setBankAccountNumber(existing?.bankAccountNumber ?? "");
    setEnabled(existing?.enabled ?? false);
    setSandboxDefaultsApplied(false);
    setSmokeResult(null);
  };

  const openDrawer = (provider: PaymentProviderType) => {
    setActiveProvider(provider);
    setDrawerBranchId(scopeBranchId);
    populateFormFromConfig(provider, scopeBranchId);
    setDrawerOpen(true);
  };

  const handleDrawerBranchChange = (value: string) => {
    const nextBranchId = value === "COMPANY_DEFAULT" ? null : Number(value);
    setDrawerBranchId(nextBranchId);
    populateFormFromConfig(activeProvider, nextBranchId);
  };

  const isLiveMode = mode === "LIVE";

  const clearSandboxPresetValues = () => {
    let cleared = sandboxDefaultsApplied;
    if (merchantCode.trim().toUpperCase() === "EPAYTEST") {
      setMerchantCode("");
      cleared = true;
    }
    if (secretKey === "8gBm/:&EnhH.1/q") {
      setSecretKey("");
      cleared = true;
    }
    if (bankName.includes("(Test)")) {
      setBankName("");
      cleared = true;
    }
    if (bankAccountName.includes("(Test)")) {
      setBankAccountName("");
      cleared = true;
    }
    if (bankAccountNumber === "0001010100001 (Test)") {
      setBankAccountNumber("");
      cleared = true;
    }
    if (sandboxDefaultsApplied && activeProvider === "FONEPAY") {
      setMerchantCode("");
      setTerminalId("");
      setApiUsername("");
      setSecretKey("");
    }
    setSandboxDefaultsApplied(false);
    return cleared;
  };

  const websiteOrigin = useMemo(() => {
    if (typeof window !== "undefined" && window.location?.origin) {
      return window.location.origin;
    }
    return getEnv().NEXT_PUBLIC_APP_URL.replace(/\/+$/, "");
  }, []);

  const handleKhaltiModeChange = (nextMode: PaymentMode) => {
    if (nextMode === mode) return;
    setMode(nextMode);
    if (nextMode === "LIVE") {
      setEnabled(false);
      setSecretKey("");
      setShowSecret(false);
      toast.warning(
        "Switched Khalti to Live Production. Sandbox values cleared and checkout reset OFF — paste your live_secret_key from admin.khalti.com."
      );
    }
  };

  const handleModeSwitch = (checkedLive: boolean) => {
    const nextMode: PaymentMode = checkedLive ? "LIVE" : "SANDBOX";
    setMode(nextMode);
    if (nextMode === "LIVE") {
      setEnabled(false);
      if (clearSandboxPresetValues()) {
        toast.warning(
          "Cleared sandbox preset values. Enter your live production credentials before saving."
        );
      }
    }
  };

  const handleFillSandboxDefaults = () => {
    if (isLiveMode) return;
    setMode("SANDBOX");
    setSandboxDefaultsApplied(true);

    if (activeProvider === "ESEWA") {
      setQrMode("DYNAMIC_API");
      setMerchantCode("EPAYTEST");
      setSecretKey("8gBm/:&EnhH.1/q");
      toast.success(
        "Populated official eSewa sandbox defaults (EPAYTEST). Click Save Settings to apply."
      );
    } else if (activeProvider === "KHALTI") {
      setQrMode("DYNAMIC_API");
      toast.info(
        "Paste your Khalti Sandbox Secret Key from test-admin.khalti.com (keys are per-merchant)."
      );
    } else if (activeProvider === "FONEPAY") {
      setQrMode("DYNAMIC_API");
      toast.info(
        "Switched Fonepay QR to Dynamic QR (API). Enter your Fonepay sandbox Merchant ID, API Username, and Secret Key."
      );
    } else if (activeProvider === "BANK_TRANSFER") {
      setBankName("Nabil Bank Ltd. (Test)");
      setBankAccountName(`${companyName} (Test)`);
      setBankAccountNumber("0001010100001 (Test)");
      toast.success("Populated harmless Bank Transfer (Test) defaults. Click Save Settings to apply.");
    }
  };

  const activeConfig = resolveExactConfig(activeProvider, drawerBranchId);
  const activeMeta = PROVIDERS.find((p) => p.provider === activeProvider)!;

  const webhookUrl = useMemo(() => {
    const apiBase = getEnv().API_BASE_URL.replace(/\/+$/, "");
    return `${apiBase}/integration/payments/webhooks/${activeProvider.toLowerCase()}`;
  }, [activeProvider]);

  const handleCopyWebhook = async () => {
    try {
      await navigator.clipboard.writeText(webhookUrl);
      toast.success("Webhook URL copied");
    } catch {
      toast.error("Unable to copy URL");
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!companyId) return;
    if (
      activeProvider === "KHALTI" &&
      isLiveMode &&
      !secretKey.trim() &&
      (!activeConfig || activeConfig.mode !== "LIVE" || !activeConfig.hasSecretKey)
    ) {
      toast.error(
        "Paste your production live_secret_key from admin.khalti.com before saving Live Production mode."
      );
      return;
    }
    if (
      isLiveMode &&
      (merchantCode.trim().toUpperCase() === "EPAYTEST" ||
        secretKey === "8gBm/:&EnhH.1/q" ||
        bankName.includes("(Test)") ||
        bankAccountName.includes("(Test)") ||
        bankAccountNumber.includes("(Test)"))
    ) {
      toast.error("Cannot save sandbox/test preset values while Live Production Mode is ON.");
      return;
    }

    try {
      await savePaymentConfig({
        tenantId: tenantId ?? undefined,
        companyId,
        payload: {
          branchId: drawerBranchId,
          provider: activeProvider,
          mode,
          qrMode: activeProvider === "BANK_TRANSFER" ? "NOT_APPLICABLE" : qrMode,
          merchantCode: merchantCode.trim() || null,
          terminalId: terminalId.trim() || null,
          apiUsername: apiUsername.trim() || null,
          secretKey: secretKey.trim() || null,
          staticQrPayload: staticQrPayload.trim() || null,
          bankName: bankName.trim() || null,
          bankAccountName: bankAccountName.trim() || null,
          bankAccountNumber: bankAccountNumber.trim() || null,
          enabled,
        },
      }).unwrap();
      setSecretKey("");
      toast.success(`${activeMeta.title} configuration saved`);
      await refetch();
    } catch (err) {
      toast.error("Failed to save gateway configuration", {
        description: getApiErrorMessage(err),
      });
    }
  };

  const handleTestConnection = async () => {
    if (!activeConfig) {
      toast.error("Save configuration first before testing");
      return;
    }
    try {
      await testPaymentConfig({
        id: activeConfig.id,
        tenantId: tenantId ?? undefined,
        companyId,
      }).unwrap();
      toast.success("Gateway configuration validated");
      await refetch();
    } catch (err) {
      toast.error("Validation failed", { description: getApiErrorMessage(err) });
    }
  };

  const handleSmokeTest = async () => {
    if (!activeConfig) {
      toast.error("Save configuration first before running live test");
      return;
    }
    try {
      const result = await runSmokeTest({
        id: activeConfig.id,
        tenantId: tenantId ?? undefined,
        companyId,
      }).unwrap();
      setSmokeResult(result);
      toast.success(`Smoke test created: ${result.internalRef} (NPR ${result.amount})`);
    } catch (err) {
      toast.error("Smoke test failed", { description: getApiErrorMessage(err) });
    }
  };

  if (!companyId) {
    return (
      <Card>
        <CardContent className="py-10 text-center text-sm text-muted-foreground">
          Select an active company first to configure payment gateways.
        </CardContent>
      </Card>
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          {embedded ? (
            <h2 className="text-xl font-semibold tracking-tight flex items-center gap-2">
              <CreditCard className="size-5 text-primary" />
              Payment Gateways
            </h2>
          ) : (
            <h1 className="text-2xl font-semibold tracking-tight">Payment Gateways</h1>
          )}
          <p className="text-sm text-muted-foreground">
            Centralized eSewa, Khalti, Fonepay QR, and Bank Transfer settings for {companyName}
          </p>
        </div>

        <div className="flex items-center gap-2">
          <Building2 className="h-4 w-4 text-muted-foreground" />
          <Select
            value={scopeBranchId === null ? "COMPANY_DEFAULT" : String(scopeBranchId)}
            onValueChange={(v) =>
              setScopeBranchId(v === "COMPANY_DEFAULT" ? null : Number(v))
            }
          >
            <SelectTrigger className="w-[240px]">
              <SelectValue placeholder="Configuration Scope" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="COMPANY_DEFAULT">Company Default (All Branches)</SelectItem>
              {branches.map((b) => (
                <SelectItem key={b.id} value={String(b.id)}>
                  {b.branchName}
                  {b.branchCode ? ` (${b.branchCode})` : ""}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
      </div>

      {isLoading ? (
        <div className="flex items-center justify-center py-12">
          <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {PROVIDERS.map((meta) => {
            const Icon = meta.icon;
            const cfg = resolveEffectiveConfig(meta.provider, scopeBranchId);
            const exactForScope = resolveExactConfig(meta.provider, scopeBranchId);
            const status = resolveStatusBadge(cfg);

            return (
              <Card
                key={meta.provider}
                role="button"
                tabIndex={0}
                onClick={() => openDrawer(meta.provider)}
                onKeyDown={(e) => {
                  if (e.key === "Enter" || e.key === " ") {
                    e.preventDefault();
                    openDrawer(meta.provider);
                  }
                }}
                className="cursor-pointer transition-colors hover:border-primary/60 hover:bg-muted/20"
              >
                <CardHeader className="flex flex-row items-start justify-between gap-3 pb-3">
                  <div className="flex items-start gap-3">
                    <div className="flex size-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
                      <Icon className="h-5 w-5" />
                    </div>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <CardTitle className="text-base">{meta.title}</CardTitle>
                        {meta.provider === "FONEPAY" && cfg && (
                          <Badge variant="outline" className="text-[11px]">
                            {cfg.qrMode === "STATIC_QR"
                              ? "Static QR (Fallback)"
                              : "Dynamic QR (API)"}
                          </Badge>
                        )}
                      </div>
                      <CardDescription className="mt-1">{meta.subtitle}</CardDescription>
                    </div>
                  </div>
                  {renderStatusBadge(status)}
                </CardHeader>

                <CardContent className="flex flex-wrap items-center justify-between gap-2 border-t pt-3 text-xs text-muted-foreground">
                  <div className="flex items-center gap-2">
                    <span
                      className={`inline-block size-2 rounded-full ${
                        cfg?.enabled ? "bg-emerald-500" : "bg-muted-foreground/40"
                      }`}
                    />
                    <span>{cfg?.enabled ? "Enabled at checkout" : "Disabled"}</span>
                    {scopeBranchId !== null && !exactForScope && cfg && (
                      <Badge variant="outline" className="text-[10px]">
                        Inherited from Company Default
                      </Badge>
                    )}
                  </div>
                  <span className="font-mono">
                    {meta.provider === "BANK_TRANSFER" ? "Account 1020" : "Account 1021"}
                  </span>
                </CardContent>
              </Card>
            );
          })}
        </div>
      )}

      <Sheet open={drawerOpen} onOpenChange={setDrawerOpen}>
        <SheetContent side="right" className="w-full sm:max-w-lg overflow-y-auto p-6">
          <SheetHeader className="pb-4 border-b">
            <div className="flex items-center justify-between gap-2 pr-6">
              <SheetTitle className="flex items-center gap-2">
                <CreditCard className="h-5 w-5 text-primary" />
                {activeMeta.title} Settings
              </SheetTitle>
              {activeConfig?.lastVerifiedAt && (
                <Badge className="bg-emerald-100 text-emerald-800 border-emerald-200">
                  Live Verified ✓
                </Badge>
              )}
            </div>
            <SheetDescription>{activeMeta.subtitle}</SheetDescription>
          </SheetHeader>

          <form onSubmit={handleSave} className="space-y-5 py-4">
            <div className="space-y-1.5">
              <Label>Configuration Scope (Branch Override)</Label>
              <Select
                value={drawerBranchId === null ? "COMPANY_DEFAULT" : String(drawerBranchId)}
                onValueChange={handleDrawerBranchChange}
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="COMPANY_DEFAULT">Company Default (All Branches)</SelectItem>
                  {branches.map((b) => (
                    <SelectItem key={b.id} value={String(b.id)}>
                      {b.branchName}
                      {b.branchCode ? ` (${b.branchCode})` : ""}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            {activeProvider !== "KHALTI" && (
              <>
                <div className="flex items-center justify-between rounded-lg border p-3.5">
                  <div className="space-y-0.5">
                    <Label>Live Production Mode</Label>
                    <p className="text-xs text-muted-foreground">
                      {isLiveMode
                        ? "Live gateway endpoints active (checkout toggle resets OFF on switch)."
                        : "Sandbox mode active for safe integration testing."}
                    </p>
                  </div>
                  <Switch checked={isLiveMode} onCheckedChange={handleModeSwitch} />
                </div>

                {!isLiveMode && (
                  <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-dashed bg-muted/30 px-3.5 py-2.5">
                    <div className="text-xs text-muted-foreground">
                      Need quick sandbox values for testing?
                    </div>
                    <Button
                      type="button"
                      variant="secondary"
                      size="sm"
                      disabled={isLiveMode}
                      onClick={handleFillSandboxDefaults}
                    >
                      <FlaskConical className="mr-1.5 h-3.5 w-3.5" />
                      Fill Sandbox Defaults
                    </Button>
                  </div>
                )}
              </>
            )}

            {activeProvider === "ESEWA" && (
              <>
                <div className="space-y-1.5">
                  <Label htmlFor="esewa-product-code">Product Code (Merchant Code) *</Label>
                  <Input
                    id="esewa-product-code"
                    value={merchantCode}
                    onChange={(e) => setMerchantCode(e.target.value)}
                    placeholder="e.g., EPAYTEST"
                  />
                </div>
                <SecretKeyField
                  id="esewa-secret"
                  value={secretKey}
                  onChange={setSecretKey}
                  show={showSecret}
                  onToggleShow={() => setShowSecret((v) => !v)}
                  hasSecretKey={activeConfig?.hasSecretKey ?? false}
                  masked={activeConfig?.secretKeyMasked ?? null}
                />
              </>
            )}

            {activeProvider === "KHALTI" && (
              <div className="space-y-4">
                <div className="space-y-1.5">
                  <Label>Khalti Environment Mode (Mutually Exclusive)</Label>
                  <Tabs
                    value={mode}
                    onValueChange={(v) => handleKhaltiModeChange(v as PaymentMode)}
                  >
                    <TabsList className="grid w-full grid-cols-2">
                      <TabsTrigger value="SANDBOX">Sandbox (Testing)</TabsTrigger>
                      <TabsTrigger value="LIVE">Live Production</TabsTrigger>
                    </TabsList>
                  </Tabs>
                </div>

                {/* Sandbox Section — disabled/greyed out when Live Production is selected */}
                <div
                  aria-disabled={isLiveMode}
                  className={`rounded-lg border p-3.5 space-y-2.5 transition-opacity ${
                    isLiveMode
                      ? "opacity-50 pointer-events-none select-none bg-muted/20"
                      : "border-amber-300 bg-amber-50/40"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold">Sandbox (Testing)</span>
                    <Badge variant={isLiveMode ? "secondary" : "outline"}>
                      {isLiveMode ? "Disabled" : "Active"}
                    </Badge>
                  </div>
                  {!isLiveMode && (
                    <>
                      <div className="grid grid-cols-1 gap-1.5 text-[11px] font-mono bg-background/80 rounded border p-2.5">
                        <div>
                          <span className="text-muted-foreground">API Base URL: </span>
                          https://dev.khalti.com/api/v2/
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">Initiate: </span>
                          https://dev.khalti.com/api/v2/epayment/initiate/
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">Lookup: </span>
                          https://dev.khalti.com/api/v2/epayment/lookup/
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">return_url: </span>
                          {webhookUrl}
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">website_url: </span>
                          {websiteOrigin}
                        </div>
                        <div>
                          <span className="text-muted-foreground">Clearing Account: </span>
                          1021 — Fonepay QR / Digital Wallet Clearing
                        </div>
                      </div>
                      <div className="rounded border border-amber-200 bg-amber-50 p-2.5 text-xs text-amber-900 space-y-1">
                        <div className="font-semibold">Official Khalti Sandbox Credentials</div>
                        <div>
                          Merchant Dashboard:{" "}
                          <a
                            href="https://develop-admin.khalti.com"
                            target="_blank"
                            rel="noopener noreferrer"
                            className="font-medium underline underline-offset-2"
                          >
                            https://develop-admin.khalti.com
                          </a>{" "}
                          (Login OTP: <span className="font-mono font-semibold">987654</span>)
                        </div>
                        <div>
                          Test Khalti IDs: <span className="font-mono">9800000000</span>–
                          <span className="font-mono">9800000005</span>
                        </div>
                        <div>
                          Test MPIN: <span className="font-mono font-semibold">1111</span> | Test
                          OTP: <span className="font-mono font-semibold">987654</span>
                        </div>
                      </div>
                    </>
                  )}
                </div>

                {/* Live Production Section — disabled/greyed out when Sandbox is selected */}
                <div
                  aria-disabled={!isLiveMode}
                  className={`rounded-lg border p-3.5 space-y-2.5 transition-opacity ${
                    !isLiveMode
                      ? "opacity-50 pointer-events-none select-none bg-muted/20"
                      : "border-blue-300 bg-blue-50/40"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold">Live Production</span>
                    <Badge variant={!isLiveMode ? "secondary" : "outline"}>
                      {!isLiveMode ? "Disabled" : "Active"}
                    </Badge>
                  </div>
                  {isLiveMode && (
                    <>
                      <div className="grid grid-cols-1 gap-1.5 text-[11px] font-mono bg-background/80 rounded border p-2.5">
                        <div>
                          <span className="text-muted-foreground">API Base URL: </span>
                          https://khalti.com/api/v2/
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">Initiate: </span>
                          https://khalti.com/api/v2/epayment/initiate/
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">Lookup: </span>
                          https://khalti.com/api/v2/epayment/lookup/
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">return_url: </span>
                          {webhookUrl}
                        </div>
                        <div className="truncate">
                          <span className="text-muted-foreground">website_url: </span>
                          {websiteOrigin}
                        </div>
                        <div>
                          <span className="text-muted-foreground">Clearing Account: </span>
                          1021 — Fonepay QR / Digital Wallet Clearing
                        </div>
                      </div>
                      <p className="text-xs text-muted-foreground">
                        Paste your production <code className="font-mono">live_secret_key</code> from{" "}
                        <a
                          href="https://admin.khalti.com"
                          target="_blank"
                          rel="noopener noreferrer"
                          className="font-medium underline underline-offset-2 hover:text-foreground"
                        >
                          admin.khalti.com
                        </a>
                        .
                      </p>
                    </>
                  )}
                </div>

                <SecretKeyField
                  id="khalti-secret"
                  value={secretKey}
                  onChange={setSecretKey}
                  show={showSecret}
                  onToggleShow={() => setShowSecret((v) => !v)}
                  hasSecretKey={
                    activeConfig?.mode === mode && (activeConfig?.hasSecretKey ?? false)
                  }
                  masked={activeConfig?.mode === mode ? (activeConfig?.secretKeyMasked ?? null) : null}
                />
              </div>
            )}

            {activeProvider === "FONEPAY" && (
              <>
                <div className="space-y-1.5">
                  <Label>QR Mode</Label>
                  <Tabs
                    value={qrMode}
                    onValueChange={(v) => setQrMode(v as PaymentQrMode)}
                  >
                    <TabsList className="grid w-full grid-cols-2">
                      <TabsTrigger value="DYNAMIC_API">Dynamic QR (API)</TabsTrigger>
                      <TabsTrigger value="STATIC_QR">Static QR (Fallback)</TabsTrigger>
                    </TabsList>
                  </Tabs>
                </div>

                {qrMode === "DYNAMIC_API" ? (
                  <>
                    {!isLiveMode && (
                      <p className="text-xs text-muted-foreground">
                        Dynamic QR (API) ready for Fonepay sandbox values — enter your sandbox
                        Merchant ID, optional Terminal ID, API Username, and Secret Key.
                      </p>
                    )}
                    <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                      <div className="space-y-1.5">
                        <Label htmlFor="fonepay-merchant">Merchant ID *</Label>
                        <Input
                          id="fonepay-merchant"
                          value={merchantCode}
                          onChange={(e) => setMerchantCode(e.target.value)}
                          placeholder="Merchant Code"
                        />
                      </div>
                      <div className="space-y-1.5">
                        <Label htmlFor="fonepay-terminal">Terminal ID</Label>
                        <Input
                          id="fonepay-terminal"
                          value={terminalId}
                          onChange={(e) => setTerminalId(e.target.value)}
                          placeholder="Terminal ID"
                        />
                      </div>
                    </div>
                    <div className="space-y-1.5">
                      <Label htmlFor="fonepay-username">API Username *</Label>
                      <Input
                        id="fonepay-username"
                        value={apiUsername}
                        onChange={(e) => setApiUsername(e.target.value)}
                        placeholder="Fonepay API username"
                      />
                    </div>
                    <SecretKeyField
                      id="fonepay-secret"
                      value={secretKey}
                      onChange={setSecretKey}
                      show={showSecret}
                      onToggleShow={() => setShowSecret((v) => !v)}
                      hasSecretKey={activeConfig?.hasSecretKey ?? false}
                      masked={activeConfig?.secretKeyMasked ?? null}
                    />
                  </>
                ) : (
                  <div className="space-y-1.5">
                    <Label htmlFor="fonepay-static-qr">Static QR Payload *</Label>
                    <Textarea
                      id="fonepay-static-qr"
                      rows={4}
                      value={staticQrPayload}
                      onChange={(e) => setStaticQrPayload(e.target.value)}
                      placeholder="Paste EMVCo / Fonepay static QR string..."
                    />
                  </div>
                )}
              </>
            )}

            {activeProvider === "BANK_TRANSFER" && (
              <>
                <div className="space-y-1.5">
                  <Label htmlFor="bank-name">Bank Name *</Label>
                  <Input
                    id="bank-name"
                    value={bankName}
                    onChange={(e) => setBankName(e.target.value)}
                    placeholder="e.g., Nabil Bank Ltd."
                  />
                </div>
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div className="space-y-1.5">
                    <Label htmlFor="bank-acc-name">Account Name *</Label>
                    <Input
                      id="bank-acc-name"
                      value={bankAccountName}
                      onChange={(e) => setBankAccountName(e.target.value)}
                      placeholder="Company legal name"
                    />
                  </div>
                  <div className="space-y-1.5">
                    <Label htmlFor="bank-acc-no">Account Number *</Label>
                    <Input
                      id="bank-acc-no"
                      value={bankAccountNumber}
                      onChange={(e) => setBankAccountNumber(e.target.value)}
                      placeholder="0190..."
                    />
                  </div>
                </div>
                <div className="space-y-1.5">
                  <Label htmlFor="bank-static-qr">Static QR Payload (Optional)</Label>
                  <Textarea
                    id="bank-static-qr"
                    rows={3}
                    value={staticQrPayload}
                    onChange={(e) => setStaticQrPayload(e.target.value)}
                    placeholder="Optional corporate NepalPay QR payload..."
                  />
                </div>
              </>
            )}

            <div className="space-y-1.5">
              <Label>Settlement / Clearing Account (Read-only)</Label>
              <Input
                readOnly
                value={
                  activeConfig?.clearingAccountId
                    ? `${activeMeta.clearingLabel} (ID #${activeConfig.clearingAccountId})`
                    : activeMeta.clearingLabel
                }
                className="bg-muted font-mono text-xs"
              />
            </div>

            <div className="space-y-1.5">
              <Label>Webhook Callback URL</Label>
              <div className="flex gap-2">
                <Input readOnly value={webhookUrl} className="bg-muted font-mono text-xs" />
                <Button type="button" variant="outline" size="icon" onClick={handleCopyWebhook}>
                  <Copy className="h-4 w-4" />
                </Button>
              </div>
            </div>

            <div className="flex items-center justify-between rounded-lg border p-3.5">
              <div className="space-y-0.5">
                <Label>Enable for Checkout</Label>
                <p className="text-xs text-muted-foreground">
                  Show {activeMeta.title} in POS, Sales Invoices, and Customer Receipts.
                </p>
              </div>
              <Switch checked={enabled} onCheckedChange={setEnabled} />
            </div>

            {activeConfig?.lastVerifiedAt && (
              <div className="flex items-center gap-2 rounded-md border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">
                <ShieldCheck className="h-4 w-4 shrink-0" />
                <span>
                  Live Verified ✓ on{" "}
                  {new Date(activeConfig.lastVerifiedAt).toLocaleString()}
                </span>
              </div>
            )}

            {smokeResult && (
              <div className="rounded-md border bg-muted/40 p-3 text-xs space-y-1">
                <div className="font-semibold">
                  Smoke Test Created: <span className="font-mono">{smokeResult.internalRef}</span>
                </div>
                <div>
                  Status: <Badge variant="outline">{smokeResult.status}</Badge> · NPR{" "}
                  {smokeResult.amount.toFixed(2)}
                </div>
                {smokeResult.redirectUrl && (
                  <div className="truncate text-muted-foreground">
                    Redirect: {smokeResult.redirectUrl}
                  </div>
                )}
              </div>
            )}

            <div className="flex flex-wrap items-center gap-2 pt-2 border-t">
              <Button type="submit" disabled={saving}>
                {saving && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Save Settings
              </Button>
              <Button
                type="button"
                variant="outline"
                onClick={handleTestConnection}
                disabled={testing || !activeConfig}
              >
                {testing && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Test Connection
              </Button>
              <Button
                type="button"
                variant="secondary"
                onClick={handleSmokeTest}
                disabled={smoking || !activeConfig}
              >
                {smoking ? (
                  <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                ) : (
                  <Play className="mr-2 h-4 w-4" />
                )}
                Verify / Smoke Test (NPR 10)
              </Button>
            </div>
          </form>
        </SheetContent>
      </Sheet>
    </div>
  );
}

function SecretKeyField({
  id,
  value,
  onChange,
  show,
  onToggleShow,
  hasSecretKey,
  masked,
}: {
  id: string;
  value: string;
  onChange: (val: string) => void;
  show: boolean;
  onToggleShow: () => void;
  hasSecretKey: boolean;
  masked: string | null;
}) {
  return (
    <div className="space-y-1.5">
      <div className="flex items-center justify-between">
        <Label htmlFor={id}>Secret Key</Label>
        {hasSecretKey && masked && (
          <span className="font-mono text-xs text-muted-foreground">Stored: {masked}</span>
        )}
      </div>
      <div className="relative">
        <Input
          id={id}
          type={show ? "text" : "password"}
          value={value}
          onChange={(e) => onChange(e.target.value)}
          placeholder={hasSecretKey ? "Leave blank to keep existing key" : "Enter gateway secret key"}
        />
        <button
          type="button"
          className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted-foreground"
          onClick={onToggleShow}
        >
          {show ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
        </button>
      </div>
      {hasSecretKey && (
        <p className="text-xs text-muted-foreground">Leave blank to keep existing key.</p>
      )}
    </div>
  );
}
